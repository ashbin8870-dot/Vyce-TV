package com.cinedrop.app.data.firebase

import android.content.Context
import com.cinedrop.app.R
import com.cinedrop.app.data.model.MediaCategory
import com.cinedrop.app.data.model.MediaItemUi
import com.cinedrop.app.data.model.MediaSourceConfig
import com.cinedrop.app.data.model.PartyMessage
import com.cinedrop.app.data.model.PartyStatus
import com.cinedrop.app.data.model.PlaybackState
import com.cinedrop.app.data.model.SourceType
import com.cinedrop.app.data.model.WatchParty
import com.cinedrop.app.data.model.WatchProgress
import com.cinedrop.app.data.model.WatchlistItem
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class VyseRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    private fun sanitizeDocId(raw: String): String {
        val cleaned = raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(100)
        return cleaned.ifBlank { "item_${System.currentTimeMillis()}" }
    }

    suspend fun ensureUserProfile(): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val docPath = "users/$uid"
        return try {
            val docRef = db.collection("users").document(uid)
            val existing = docRef.get().await()
            val displayName = (auth.currentUser?.displayName?.takeIf { it.isNotBlank() } ?: "VyseViewer").take(80)
            val photoUrl = auth.currentUser?.photoUrl?.toString()?.take(500)
            if (!existing.exists()) {
                val payload = buildMap<String, Any> {
                    put("userId", uid)
                    put("displayName", displayName)
                    if (photoUrl != null) put("photoUrl", photoUrl)
                    put("createdAt", FieldValue.serverTimestamp())
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                docRef.set(payload).await()
            } else {
                val updatePayload = buildMap<String, Any> {
                    put("displayName", displayName)
                    if (photoUrl != null) put("photoUrl", photoUrl)
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                docRef.update(updatePayload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    fun observeWatchlist(userId: String): Flow<List<WatchlistItem>> =
        db.collection("users").document(userId).collection("watchlist")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(WatchlistItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == userId) {
                    handleFirestoreError(firestoreError ?: error, OperationType.LIST, "users/$userId/watchlist")
                }
                throw error
            }

    suspend fun toggleWatchlist(item: MediaItemUi, currentlySaved: Boolean): Result<Boolean> {
        val docId = sanitizeDocId(item.id)
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/watchlist/$docId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("watchlist").document(docId)
            docPath = docRef.path
            if (currentlySaved) {
                docRef.delete().await()
                Result.success(false)
            } else {
                val payload = WatchlistItem(
                    mediaId = docId,
                    title = item.title.ifBlank { "Untitled" }.take(200),
                    category = item.category.name,
                    posterUrl = item.posterUrl.take(1000),
                    streamUrl = item.streamUrl.take(1000),
                    subtitle = item.subtitle.take(200)
                ).toCreateMap()
                docRef.set(payload).await()
                Result.success(true)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    fun observeWatchProgress(userId: String): Flow<List<WatchProgress>> =
        db.collection("users").document(userId).collection("watchProgress")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(WatchProgress::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.updatedAt?.seconds ?: 0L }
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == userId) {
                    handleFirestoreError(firestoreError ?: error, OperationType.LIST, "users/$userId/watchProgress")
                }
                throw error
            }

    suspend fun saveWatchProgress(
        mediaId: String,
        title: String,
        category: MediaCategory,
        posterUrl: String,
        streamUrl: String,
        positionMs: Long,
        durationMs: Long
    ): Result<Unit> {
        val docId = sanitizeDocId(mediaId)
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/watchProgress/$docId"
        return try {
            val uid = requireUserId()
            val safePos = positionMs.coerceIn(0L, 86_400_000L)
            val safeDur = durationMs.coerceIn(0L, 86_400_000L)
            val safeTitle = title.ifBlank { "Stream" }.take(200)
            val docRef = db.collection("users").document(uid).collection("watchProgress").document(docId)
            docPath = docRef.path
            val existing = docRef.get().await()
            if (!existing.exists()) {
                val payload = mapOf(
                    "mediaId" to docId,
                    "title" to safeTitle,
                    "category" to category.name,
                    "posterUrl" to posterUrl.take(1000),
                    "streamUrl" to streamUrl.take(1000),
                    "positionMs" to safePos,
                    "durationMs" to safeDur,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            } else {
                docRef.update(
                    mapOf(
                        "title" to safeTitle,
                        "category" to category.name,
                        "posterUrl" to posterUrl.take(1000),
                        "streamUrl" to streamUrl.take(1000),
                        "positionMs" to safePos,
                        "durationMs" to safeDur,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    fun observeSources(userId: String): Flow<List<MediaSourceConfig>> =
        db.collection("users").document(userId).collection("sources")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(MediaSourceConfig::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == userId) {
                    handleFirestoreError(firestoreError ?: error, OperationType.LIST, "users/$userId/sources")
                }
                throw error
            }

    suspend fun addSource(
        name: String,
        sourceType: SourceType,
        url: String,
        channelCount: Int
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/sources"
        return try {
            val uid = requireUserId()
            val cleanName = name.trim().take(120)
            val cleanUrl = url.trim().take(1000)
            require(cleanName.isNotBlank()) { "Source name cannot be empty" }
            require(cleanUrl.isNotBlank()) { "Source URL cannot be empty" }
            val docRef = db.collection("users").document(uid).collection("sources").document()
            docPath = docRef.path
            val payload = mapOf(
                "name" to cleanName,
                "sourceType" to sourceType.name,
                "url" to cleanUrl,
                "channelCount" to channelCount.coerceIn(0, 50000).toLong(),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteSource(sourceId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/sources/$sourceId"
        return try {
            val uid = requireUserId()
            require(sourceId.isNotBlank()) { "Source ID missing" }
            val docRef = db.collection("users").document(uid).collection("sources").document(sourceId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    fun observeMyWatchParties(userId: String): Flow<List<WatchParty>> =
        db.collection("watchParties")
            .whereArrayContains("memberUids", userId)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(WatchParty::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.updatedAt?.seconds ?: 0L }
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == userId) {
                    handleFirestoreError(firestoreError ?: error, OperationType.LIST, "watchParties")
                }
                throw error
            }

    fun observeParty(partyId: String): Flow<WatchParty?> =
        db.collection("watchParties").document(partyId)
            .snapshots()
            .map { snapshot ->
                if (snapshot.exists()) {
                    snapshot.toObject(WatchParty::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                } else null
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                handleFirestoreError(firestoreError ?: error, OperationType.GET, "watchParties/$partyId")
                throw error
            }

    fun observePartyMessages(partyId: String, userId: String): Flow<List<PartyMessage>> =
        db.collection("watchParties").document(partyId).collection("messages")
            .whereArrayContains("memberUids", userId)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(PartyMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedBy { it.createdAt?.seconds ?: 0L }
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                handleFirestoreError(firestoreError ?: error, OperationType.LIST, "watchParties/$partyId/messages")
                throw error
            }

    suspend fun createWatchParty(
        mediaTitle: String,
        streamUrl: String,
        posterUrl: String
    ): Result<WatchParty> {
        val code = generateRoomCode()
        val docPath = "watchParties/$code"
        return try {
            val uid = requireUserId()
            val hostName = (auth.currentUser?.displayName?.takeIf { it.isNotBlank() } ?: "Host").take(80)
            val cleanTitle = mediaTitle.trim().ifBlank { "Watch Party" }.take(200)
            val cleanUrl = streamUrl.trim().take(1000)
            require(cleanUrl.isNotBlank()) { "Playable stream URL is required to host a party" }

            val docRef = db.collection("watchParties").document(code)
            val payload = mapOf(
                "roomCode" to code,
                "hostUid" to uid,
                "hostName" to hostName,
                "mediaTitle" to cleanTitle,
                "streamUrl" to cleanUrl,
                "posterUrl" to posterUrl.take(1000),
                "playbackState" to PlaybackState.PLAYING.name,
                "positionMs" to 0L,
                "partyStatus" to PartyStatus.OPEN.name,
                "memberUids" to listOf(uid),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            val party = WatchParty(
                id = code,
                roomCode = code,
                hostUid = uid,
                hostName = hostName,
                mediaTitle = cleanTitle,
                streamUrl = cleanUrl,
                posterUrl = posterUrl,
                playbackState = PlaybackState.PLAYING.name,
                positionMs = 0L,
                partyStatus = PartyStatus.OPEN.name,
                memberUids = listOf(uid)
            )
            Result.success(party)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun joinWatchParty(rawRoomCode: String): Result<WatchParty> {
        val code = rawRoomCode.trim().uppercase().replace(Regex("[^A-Z0-9]"), "")
        val docPath = "watchParties/$code"
        return try {
            val uid = requireUserId()
            require(code.length in 4..12) { "Enter a valid 4–12 character room code" }
            val docRef = db.collection("watchParties").document(code)
            val snapshot = docRef.get().await()
            val party = snapshot.toObject(WatchParty::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: return Result.failure(IllegalStateException("Room $code not found"))

            if (party.partyStatus == PartyStatus.ENDED.name) {
                return Result.failure(IllegalStateException("Watch Party $code has ended"))
            }

            if (uid !in party.memberUids) {
                if (party.memberUids.size >= 20) {
                    return Result.failure(IllegalStateException("Watch Party $code is full (20/20)"))
                }
                val updatedMembers = party.memberUids + uid
                docRef.update(
                    mapOf(
                        "memberUids" to updatedMembers,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                val joinedName = (auth.currentUser?.displayName?.takeIf { it.isNotBlank() } ?: "Guest").take(80)
                docRef.collection("messages").document().set(
                    mapOf(
                        "senderUid" to uid,
                        "senderName" to joinedName,
                        "text" to "Joined the watch party",
                        "memberUids" to updatedMembers,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                Result.success(party.copy(memberUids = updatedMembers))
            } else {
                Result.success(party)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun syncPartyPlayback(
        partyId: String,
        playbackState: PlaybackState,
        positionMs: Long
    ): Result<Unit> {
        val docPath = "watchParties/$partyId"
        return try {
            requireUserId()
            db.collection("watchParties").document(partyId).update(
                mapOf(
                    "playbackState" to playbackState.name,
                    "positionMs" to positionMs.coerceIn(0L, 86_400_000L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun endOrLeaveParty(party: WatchParty): Result<Unit> {
        val docPath = "watchParties/${party.roomCode}"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("watchParties").document(party.roomCode)
            if (party.hostUid == uid) {
                docRef.update(
                    mapOf(
                        "partyStatus" to PartyStatus.ENDED.name,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else if (uid in party.memberUids) {
                docRef.update(
                    mapOf(
                        "memberUids" to party.memberUids.filter { it != uid },
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun sendPartyMessage(party: WatchParty, text: String): Result<Unit> {
        val docPath = "watchParties/${party.roomCode}/messages"
        return try {
            val uid = requireUserId()
            val cleanText = text.trim().take(500)
            require(cleanText.isNotBlank()) { "Message cannot be empty" }
            val senderName = (auth.currentUser?.displayName?.takeIf { it.isNotBlank() } ?: "Viewer").take(80)
            db.collection("watchParties").document(party.roomCode)
                .collection("messages").document()
                .set(
                    mapOf(
                        "senderUid" to uid,
                        "senderName" to senderName,
                        "text" to cleanText,
                        "memberUids" to party.memberUids,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    private fun generateRoomCode(): String {
        val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        return "VY" + (1..4).map { chars.random() }.joinToString("")
    }
}
