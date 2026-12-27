package com.cinedrop.app.data.remote

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayInputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.InputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.min
import kotlin.random.Random

data class MagnetInfo(
    val infoHashHex: String,
    val infoHashBytes: ByteArray,
    val displayName: String,
    val trackers: List<String>,
    val webSeeds: List<String>,
    val exactLength: Long = 0L
)

data class TorrentFileEntry(
    val index: Int,
    val path: String,
    val length: Long,
    val offset: Long
)

data class ParsedTorrentMetadata(
    val infoHashHex: String,
    val infoHashBytes: ByteArray,
    val name: String,
    val pieceLength: Long,
    val totalSize: Long,
    val files: List<TorrentFileEntry>,
    val trackers: List<String>,
    val webSeeds: List<String>,
    val pieceHashes: List<ByteArray>
)

data class TorrentSessionStatus(
    val active: Boolean = false,
    val title: String = "",
    val infoHash: String = "",
    val stateLabel: String = "Idle",
    val selectedFileName: String = "",
    val peersConnected: Int = 0,
    val totalPeersFound: Int = 0,
    val downloadSpeedBytesPerSec: Long = 0L,
    val bufferedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val localStreamUrl: String = "",
    val errorMessage: String? = null
) {
    val progressFraction: Float
        get() = if (totalBytes > 0L) (bufferedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
}

object MagnetParser {
    private val defaultTrackers = listOf(
        "udp://tracker.opentrackr.org:1337/announce",
        "udp://open.stealth.si:80/announce",
        "udp://tracker.torrent.eu.org:451/announce",
        "udp://explodie.org:6969/announce",
        "https://tracker.tamersunion.org:443/announce"
    )

    fun parse(uriString: String): MagnetInfo? {
        val trimmed = uriString.trim()
        if (!trimmed.startsWith("magnet:?", ignoreCase = true)) return null
        val query = trimmed.substringAfter("?", "")
        if (query.isBlank()) return null

        var infoHashBytes: ByteArray? = null
        var infoHashHex = ""
        var displayName = "Torrent Stream"
        val trackers = mutableListOf<String>()
        val webSeeds = mutableListOf<String>()
        var exactLength = 0L

        query.split("&").forEach { param ->
            val key = param.substringBefore("=").lowercase()
            val rawVal = param.substringAfter("=", "")
            val value = runCatching { URLDecoder.decode(rawVal, "UTF-8") }.getOrDefault(rawVal)
            when (key) {
                "xt" -> {
                    if (value.startsWith("urn:btih:", ignoreCase = true)) {
                        val hashPart = value.substringAfter("urn:btih:", "").trim()
                        val bytes = decodeInfoHash(hashPart)
                        if (bytes != null) {
                            infoHashBytes = bytes
                            infoHashHex = bytes.toHex()
                        }
                    }
                }
                "dn" -> if (value.isNotBlank()) displayName = value
                "tr" -> if (value.isNotBlank()) trackers.add(value)
                "ws" -> if (value.startsWith("http", ignoreCase = true)) webSeeds.add(value)
                "xl" -> exactLength = value.toLongOrNull() ?: 0L
            }
        }

        val finalBytes = infoHashBytes ?: return null
        return MagnetInfo(
            infoHashHex = infoHashHex,
            infoHashBytes = finalBytes,
            displayName = displayName,
            trackers = (trackers + defaultTrackers).distinct(),
            webSeeds = webSeeds.distinct(),
            exactLength = exactLength
        )
    }

    fun buildMagnetUri(
        infoHash: String,
        displayName: String = "",
        trackers: List<String> = emptyList()
    ): String {
        val sb = StringBuilder("magnet:?xt=urn:btih:${infoHash.lowercase()}")
        if (displayName.isNotBlank()) {
            sb.append("&dn=").append(URLEncoder.encode(displayName, "UTF-8"))
        }
        (trackers + defaultTrackers).distinct().take(6).forEach { tr ->
            sb.append("&tr=").append(URLEncoder.encode(tr, "UTF-8"))
        }
        return sb.toString()
    }

    fun decodeInfoHash(raw: String): ByteArray? {
        val clean = raw.trim()
        return when (clean.length) {
            40 -> runCatching {
                ByteArray(20) { i ->
                    clean.substring(i * 2, i * 2 + 2).toInt(16).toByte()
                }
            }.getOrNull()
            32 -> decodeBase32(clean)
            else -> null
        }
    }

    private fun decodeBase32(input: String): ByteArray? {
        val alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"
        val out = ByteArray(20)
        var buffer = 0
        var bitsLeft = 0
        var count = 0
        for (ch in input.uppercase()) {
            val idx = alphabet.indexOf(ch)
            if (idx < 0) return null
            buffer = (buffer shl 5) or idx
            bitsLeft += 5
            if (bitsLeft >= 8) {
                if (count < 20) {
                    out[count++] = ((buffer ushr (bitsLeft - 8)) and 0xFF).toByte()
                }
                bitsLeft -= 8
            }
        }
        return if (count == 20) out else null
    }
}

sealed interface BValue {
    data class BInt(val value: Long) : BValue
    data class BBytes(val bytes: ByteArray) : BValue {
        fun asUtf8(): String = String(bytes, Charsets.UTF_8)
    }
    data class BList(val items: List<BValue>) : BValue
    data class BDict(
        val entries: LinkedHashMap<String, BValue>,
        val rawStart: Int,
        val rawEnd: Int
    ) : BValue
}

object BencodeDecoder {
    fun decode(data: ByteArray): BValue {
        val cursor = IntArray(1) { 0 }
        return readValue(data, cursor)
    }

    private fun readValue(data: ByteArray, cursor: IntArray): BValue {
        if (cursor[0] >= data.size) throw IllegalArgumentException("Unexpected end of bencode")
        return when (val b = data[cursor[0]].toInt().toChar()) {
            'i' -> {
                cursor[0]++
                val endIdx = indexOf(data, cursor[0], 'e'.code.toByte())
                val num = String(data, cursor[0], endIdx - cursor[0], Charsets.US_ASCII).toLong()
                cursor[0] = endIdx + 1
                BValue.BInt(num)
            }
            'l' -> {
                cursor[0]++
                val list = mutableListOf<BValue>()
                while (cursor[0] < data.size && data[cursor[0]] != 'e'.code.toByte()) {
                    list.add(readValue(data, cursor))
                }
                if (cursor[0] >= data.size) throw IllegalArgumentException("Unterminated bencode list")
                cursor[0]++
                BValue.BList(list)
            }
            'd' -> {
                val start = cursor[0]
                cursor[0]++
                val map = LinkedHashMap<String, BValue>()
                while (cursor[0] < data.size && data[cursor[0]] != 'e'.code.toByte()) {
                    val key = (readValue(data, cursor) as? BValue.BBytes)?.asUtf8()
                        ?: throw IllegalArgumentException("Bencode dict key must be bytes")
                    val value = readValue(data, cursor)
                    map[key] = value
                }
                if (cursor[0] >= data.size) throw IllegalArgumentException("Unterminated bencode dict")
                cursor[0]++
                BValue.BDict(map, start, cursor[0])
            }
            in '0'..'9' -> {
                val colonIdx = indexOf(data, cursor[0], ':'.code.toByte())
                val len = String(data, cursor[0], colonIdx - cursor[0], Charsets.US_ASCII).toInt()
                val start = colonIdx + 1
                val end = start + len
                if (end > data.size) throw IllegalArgumentException("Truncated bencode bytes")
                cursor[0] = end
                BValue.BBytes(data.copyOfRange(start, end))
            }
            else -> throw IllegalArgumentException("Unexpected bencode marker '$b'")
        }
    }

    private fun indexOf(data: ByteArray, from: Int, target: Byte): Int {
        for (i in from until data.size) {
            if (data[i] == target) return i
        }
        throw IllegalArgumentException("Missing bencode delimiter")
    }
}

object TorrentFileParser {
    fun parse(torrentBytes: ByteArray): ParsedTorrentMetadata {
        val root = BencodeDecoder.decode(torrentBytes) as? BValue.BDict
            ?: throw IllegalArgumentException("Invalid torrent file")
        val info = root.entries["info"] as? BValue.BDict
            ?: throw IllegalArgumentException("Missing torrent info dictionary")

        val infoRaw = torrentBytes.copyOfRange(info.rawStart, info.rawEnd)
        val infoHashBytes = MessageDigest.getInstance("SHA-1").digest(infoRaw)
        val infoHashHex = infoHashBytes.toHex()

        val name = (info.entries["name"] as? BValue.BBytes)?.asUtf8()?.ifBlank { "Torrent" } ?: "Torrent"
        val pieceLength = (info.entries["piece length"] as? BValue.BInt)?.value ?: 262_144L

        val piecesBytes = (info.entries["pieces"] as? BValue.BBytes)?.bytes ?: ByteArray(0)
        val pieceCount = piecesBytes.size / 20
        val pieceHashes = List(pieceCount) { idx ->
            piecesBytes.copyOfRange(idx * 20, idx * 20 + 20)
        }

        val files = mutableListOf<TorrentFileEntry>()
        var offset = 0L
        val multiFiles = (info.entries["files"] as? BValue.BList)?.items
        if (!multiFiles.isNullOrEmpty()) {
            multiFiles.forEachIndexed { idx, elem ->
                val fDict = elem as? BValue.BDict ?: return@forEachIndexed
                val len = (fDict.entries["length"] as? BValue.BInt)?.value ?: 0L
                val pathParts = (fDict.entries["path"] as? BValue.BList)?.items
                    ?.mapNotNull { (it as? BValue.BBytes)?.asUtf8() }
                    .orEmpty()
                val path = pathParts.joinToString("/").ifBlank { "file_$idx" }
                files.add(TorrentFileEntry(idx, path, len, offset))
                offset += len
            }
        } else {
            val singleLength = (info.entries["length"] as? BValue.BInt)?.value ?: 0L
            files.add(TorrentFileEntry(0, name, singleLength, 0L))
            offset = singleLength
        }

        val trackers = mutableListOf<String>()
        (root.entries["announce"] as? BValue.BBytes)?.asUtf8()?.let { if (it.isNotBlank()) trackers.add(it) }
        (root.entries["announce-list"] as? BValue.BList)?.items?.forEach { tier ->
            (tier as? BValue.BList)?.items?.forEach { tr ->
                (tr as? BValue.BBytes)?.asUtf8()?.let { if (it.isNotBlank()) trackers.add(it) }
            }
        }

        val webSeeds = mutableListOf<String>()
        when (val urlList = root.entries["url-list"]) {
            is BValue.BBytes -> urlList.asUtf8().takeIf { it.startsWith("http", ignoreCase = true) }?.let(webSeeds::add)
            is BValue.BList -> urlList.items.forEach { entry ->
                (entry as? BValue.BBytes)?.asUtf8()?.takeIf { it.startsWith("http", ignoreCase = true) }?.let(webSeeds::add)
            }
            else -> Unit
        }

        return ParsedTorrentMetadata(
            infoHashHex = infoHashHex,
            infoHashBytes = infoHashBytes,
            name = name,
            pieceLength = pieceLength,
            totalSize = offset,
            files = files,
            trackers = trackers.distinct(),
            webSeeds = webSeeds.distinct(),
            pieceHashes = pieceHashes
        )
    }
}

class TorrentStreamEngine(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _status = MutableStateFlow(TorrentSessionStatus())
    val status: StateFlow<TorrentSessionStatus> = _status.asStateFlow()

    private var serverSocket: ServerSocket? = null
    private var sessionJob: Job? = null
    private val peerId: ByteArray = ("-VY1000-" + Random.nextBytes(12).toHex().take(12)).toByteArray(Charsets.US_ASCII)

    private val blockCache = ConcurrentHashMap<Long, ByteArray>()
    private val totalBytesDownloaded = AtomicLong(0L)
    private var activeExternalUrl: String = ""

    fun configureExternalServerUrl(url: String) {
        activeExternalUrl = url.trim().removeSuffix("/")
    }

    suspend fun startSession(
        title: String,
        sourceUrlOrMagnet: String,
        torrentFileBytes: ByteArray? = null,
        preferredFileIdx: Int? = null,
        extraTrackers: List<String> = emptyList()
    ): Result<String> = withContext(Dispatchers.IO) {
        stopSession()

        runCatching {
            val cleanInput = sourceUrlOrMagnet.trim()
            val metadata: ParsedTorrentMetadata?
            val magnet: MagnetInfo?

            if (torrentFileBytes != null) {
                metadata = TorrentFileParser.parse(torrentFileBytes)
                magnet = null
            } else if (cleanInput.startsWith("magnet:?", ignoreCase = true)) {
                metadata = null
                magnet = MagnetParser.parse(cleanInput)
                    ?: error("Invalid magnet URI")
            } else if (cleanInput.matches(Regex("^[a-fA-F0-9]{40}$"))) {
                val hex = cleanInput.lowercase()
                metadata = null
                magnet = MagnetParser.parse(MagnetParser.buildMagnetUri(hex, title, extraTrackers))
            } else if (cleanInput.startsWith("http", ignoreCase = true)) {
                val req = Request.Builder().url(cleanInput).build()
                val bytes = httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) error("HTTP ${resp.code} downloading .torrent")
                    resp.body?.bytes() ?: error("Empty .torrent file")
                }
                metadata = TorrentFileParser.parse(bytes)
                magnet = null
            } else {
                error("Unsupported torrent source")
            }

            val infoHashHex = metadata?.infoHashHex ?: magnet!!.infoHashHex
            val infoHashBytes = metadata?.infoHashBytes ?: magnet!!.infoHashBytes
            val trackers = ((metadata?.trackers ?: magnet!!.trackers) + extraTrackers).distinct()
            val webSeeds = metadata?.webSeeds ?: magnet!!.webSeeds
            val displayTitle = title.ifBlank { metadata?.name ?: magnet?.displayName ?: "Torrent Stream" }

            // Select target file inside torrent
            val selectedFile = selectPlayableFile(metadata?.files.orEmpty(), preferredFileIdx)
            val fileName = selectedFile?.path ?: displayTitle
            val fileLength = selectedFile?.length ?: magnet?.exactLength ?: 0L
            val fileOffset = selectedFile?.offset ?: 0L

            // Check optional external torrent streaming server (TorrServer / Stremio server) if no direct WebSeed
            if (activeExternalUrl.isNotBlank() && webSeeds.isEmpty()) {
                val magnetUri = MagnetParser.buildMagnetUri(infoHashHex, displayTitle, trackers)
                val encodedMagnet = URLEncoder.encode(magnetUri, "UTF-8")
                val externalStream = if (activeExternalUrl.contains("11470")) {
                    "$activeExternalUrl/$infoHashHex/${preferredFileIdx ?: 0}"
                } else {
                    "$activeExternalUrl/stream/video.mp4?link=$encodedMagnet&index=${preferredFileIdx ?: 1}&play"
                }
                _status.value = TorrentSessionStatus(
                    active = true,
                    title = displayTitle,
                    infoHash = infoHashHex,
                    stateLabel = "External Torrent Server",
                    selectedFileName = fileName,
                    totalBytes = fileLength,
                    localStreamUrl = externalStream
                )
                return@runCatching externalStream
            }

            val server = ServerSocket(0, 16, InetAddress.getByName("127.0.0.1"))
            serverSocket = server
            val localUrl = "http://127.0.0.1:${server.localPort}/stream"

            val resolvedWebSeedUrl = resolveWebSeedUrl(webSeeds, metadata, selectedFile)
            val probedSize = if (fileLength > 0L) {
                fileLength
            } else if (!resolvedWebSeedUrl.isNullOrBlank()) {
                probeRemoteContentLength(resolvedWebSeedUrl)
            } else {
                0L
            }

            _status.value = TorrentSessionStatus(
                active = true,
                title = displayTitle,
                infoHash = infoHashHex,
                stateLabel = if (!resolvedWebSeedUrl.isNullOrBlank()) "WebSeed + Swarm" else "Connecting to Trackers…",
                selectedFileName = fileName,
                totalBytes = probedSize,
                localStreamUrl = localUrl
            )

            sessionJob = scope.launch {
                val speedJob = launch {
                    var lastBytes = 0L
                    while (isActive) {
                        delay(1000L)
                        val current = totalBytesDownloaded.get()
                        val delta = (current - lastBytes).coerceAtLeast(0L)
                        lastBytes = current
                        _status.value = _status.value.copy(
                            downloadSpeedBytesPerSec = delta,
                            bufferedBytes = current
                        )
                    }
                }

                // Start P2P tracker discovery & peer connections in background
                val swarmJob = launch {
                    runTrackerAndPeerDiscovery(
                        infoHashBytes = infoHashBytes,
                        trackers = trackers,
                        metadata = metadata,
                        fileOffset = fileOffset,
                        fileLength = probedSize
                    )
                }

                try {
                    while (isActive && !server.isClosed) {
                        val clientSocket = runCatching { server.accept() }.getOrNull() ?: break
                        launch {
                            handleLocalHttpClient(
                                socket = clientSocket,
                                fileName = fileName,
                                fileLength = probedSize,
                                fileOffset = fileOffset,
                                webSeedUrl = resolvedWebSeedUrl,
                                metadata = metadata
                            )
                        }
                    }
                } finally {
                    speedJob.cancel()
                    swarmJob.cancel()
                }
            }

            localUrl
        }
    }

    fun stopSession() {
        sessionJob?.cancel()
        sessionJob = null
        runCatching { serverSocket?.close() }
        serverSocket = null
        blockCache.clear()
        totalBytesDownloaded.set(0L)
        _status.value = TorrentSessionStatus()
    }

    private fun selectPlayableFile(
        files: List<TorrentFileEntry>,
        preferredIdx: Int?
    ): TorrentFileEntry? {
        if (files.isEmpty()) return null
        if (preferredIdx != null) {
            files.firstOrNull { it.index == preferredIdx }?.let { return it }
        }
        val videoExts = setOf(".mp4", ".mkv", ".webm", ".m4v", ".avi", ".mov", ".ts")
        val videoFiles = files.filter { entry ->
            videoExts.any { entry.path.endsWith(it, ignoreCase = true) }
        }
        return (videoFiles.ifEmpty { files }).maxByOrNull { it.length }
    }

    private fun resolveWebSeedUrl(
        webSeeds: List<String>,
        metadata: ParsedTorrentMetadata?,
        selectedFile: TorrentFileEntry?
    ): String? {
        val rawSeed = webSeeds.firstOrNull() ?: return null
        if (metadata == null || metadata.files.size <= 1 || selectedFile == null) {
            return rawSeed
        }
        val base = rawSeed.trimEnd('/')
        return if (base.endsWith(metadata.name)) {
            "$base/${selectedFile.path}"
        } else {
            "$base/${metadata.name}/${selectedFile.path}"
        }
    }

    private fun probeRemoteContentLength(url: String): Long {
        return runCatching {
            val req = Request.Builder().url(url).head().build()
            httpClient.newCall(req).execute().use { resp ->
                resp.header("Content-Length")?.toLongOrNull() ?: 0L
            }
        }.getOrDefault(0L)
    }

    private suspend fun runTrackerAndPeerDiscovery(
        infoHashBytes: ByteArray,
        trackers: List<String>,
        metadata: ParsedTorrentMetadata?,
        fileOffset: Long,
        fileLength: Long
    ) {
        val peers = LinkedHashSet<InetSocketAddress>()
        for (tr in trackers.take(8)) {
            val found = when {
                tr.startsWith("http://", ignoreCase = true) || tr.startsWith("https://", ignoreCase = true) ->
                    announceHttpTracker(tr, infoHashBytes)
                tr.startsWith("udp://", ignoreCase = true) ->
                    announceUdpTracker(tr, infoHashBytes)
                else -> emptyList()
            }
            peers.addAll(found)
            if (found.isNotEmpty()) {
                _status.value = _status.value.copy(
                    totalPeersFound = peers.size,
                    stateLabel = if (_status.value.stateLabel.contains("WebSeed")) "WebSeed + ${peers.size} Peers" else "Swarm: ${peers.size} Peers"
                )
            }
        }

        if (peers.isEmpty() || metadata == null || metadata.pieceLength <= 0L) return

        var connected = 0
        val pieceLen = metadata.pieceLength
        val startPiece = (fileOffset / pieceLen).toInt()
        val endPiece = (((fileOffset + fileLength).coerceAtLeast(1L) - 1L) / pieceLen).toInt()

        for (peer in peers.take(6)) {
            if (!scope.isActive) break
            runCatching {
                Socket().use { sock ->
                    sock.connect(peer, 3500)
                    sock.soTimeout = 5000
                    val out = DataOutputStream(BufferedOutputStream(sock.getOutputStream()))
                    val input = DataInputStream(BufferedInputStream(sock.getInputStream()))

                    // BEP-3 Handshake
                    out.writeByte(19)
                    out.write("BitTorrent protocol".toByteArray(Charsets.US_ASCII))
                    out.write(ByteArray(8))
                    out.write(infoHashBytes)
                    out.write(peerId)
                    out.flush()

                    val pstrlen = input.readUnsignedByte()
                    if (pstrlen != 19) return@use
                    val proto = ByteArray(19)
                    input.readFully(proto)
                    val reserved = ByteArray(8)
                    input.readFully(reserved)
                    val respHash = ByteArray(20)
                    input.readFully(respHash)
                    val respPeer = ByteArray(20)
                    input.readFully(respPeer)

                    if (!respHash.contentEquals(infoHashBytes)) return@use
                    connected++
                    _status.value = _status.value.copy(
                        peersConnected = connected,
                        stateLabel = "P2P Streaming ($connected peers)"
                    )

                    // Send Interested (id = 2)
                    out.writeInt(1)
                    out.writeByte(2)
                    out.flush()

                    // Wait for Unchoke and request sequential pieces
                    var nextPiece = startPiece
                    var nextBlockOffset = 0
                    val blockSize = 16_384
                    var unchoked = false

                    while (scope.isActive && nextPiece <= endPiece) {
                        val msgLen = try {
                            input.readInt()
                        } catch (_: EOFException) {
                            break
                        }
                        if (msgLen == 0) continue
                        val msgId = input.readUnsignedByte()
                        val payloadLen = msgLen - 1
                        when (msgId) {
                            1 -> { // Unchoke
                                unchoked = true
                                sendPieceRequest(out, nextPiece, nextBlockOffset, min(blockSize, (pieceLen - nextBlockOffset).toInt()))
                            }
                            7 -> { // Piece block
                                val pieceIdx = input.readInt()
                                val begin = input.readInt()
                                val dataLen = payloadLen - 8
                                if (dataLen > 0) {
                                    val block = ByteArray(dataLen)
                                    input.readFully(block)
                                    val absOffset = pieceIdx.toLong() * pieceLen + begin.toLong()
                                    if (blockCache.size < 160) {
                                        blockCache[absOffset] = block
                                    }
                                    totalBytesDownloaded.addAndGet(dataLen.toLong())
                                    nextBlockOffset += dataLen
                                    if (nextBlockOffset >= pieceLen) {
                                        nextPiece++
                                        nextBlockOffset = 0
                                    }
                                    if (unchoked && nextPiece <= endPiece) {
                                        sendPieceRequest(out, nextPiece, nextBlockOffset, min(blockSize, (pieceLen - nextBlockOffset).toInt()))
                                    }
                                }
                            }
                            else -> {
                                if (payloadLen > 0) {
                                    val skip = ByteArray(payloadLen)
                                    input.readFully(skip)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun sendPieceRequest(out: DataOutputStream, pieceIndex: Int, offset: Int, length: Int) {
        out.writeInt(13)
        out.writeByte(6)
        out.writeInt(pieceIndex)
        out.writeInt(offset)
        out.writeInt(length)
        out.flush()
    }

    private fun announceHttpTracker(trackerUrl: String, infoHashBytes: ByteArray): List<InetSocketAddress> {
        return runCatching {
            val encodedHash = infoHashBytes.joinToString("") { b ->
                "%${String.format("%02X", b.toInt() and 0xFF)}"
            }
            val encodedPeer = peerId.joinToString("") { b ->
                "%${String.format("%02X", b.toInt() and 0xFF)}"
            }
            val sep = if (trackerUrl.contains("?")) "&" else "?"
            val url = "${trackerUrl}${sep}info_hash=$encodedHash&peer_id=$encodedPeer&port=6881&uploaded=0&downloaded=0&left=1000&compact=1&numwant=30"
            val req = Request.Builder().url(url).build()
            val body = httpClient.newCall(req).execute().use { it.body?.bytes() } ?: return emptyList()
            val dict = BencodeDecoder.decode(body) as? BValue.BDict ?: return emptyList()
            val peersVal = dict.entries["peers"] ?: return emptyList()
            parseCompactOrDictPeers(peersVal)
        }.getOrDefault(emptyList())
    }

    private fun announceUdpTracker(trackerUrl: String, infoHashBytes: ByteArray): List<InetSocketAddress> {
        return runCatching {
            val uri = URI(trackerUrl)
            val host = uri.host ?: return emptyList()
            val port = if (uri.port > 0) uri.port else 6969
            val address = InetAddress.getByName(host)

            DatagramSocket().use { socket ->
                socket.soTimeout = 2500
                val txId = Random.nextInt()

                // 1. Connect request (BEP 15)
                val connectReq = ByteBuffer.allocate(16).apply {
                    putLong(0x41727101980L)
                    putInt(0)
                    putInt(txId)
                }.array()
                socket.send(DatagramPacket(connectReq, connectReq.size, address, port))

                val connectBuf = ByteArray(16)
                val connectResp = DatagramPacket(connectBuf, connectBuf.size)
                socket.receive(connectResp)
                val respBuf = ByteBuffer.wrap(connectBuf)
                val action = respBuf.int
                val respTx = respBuf.int
                if (action != 0 || respTx != txId) return emptyList()
                val connectionId = respBuf.long

                // 2. Announce request
                val annTxId = Random.nextInt()
                val annReq = ByteBuffer.allocate(98).apply {
                    putLong(connectionId)
                    putInt(1)
                    putInt(annTxId)
                    put(infoHashBytes)
                    put(peerId)
                    putLong(0L)
                    putLong(1_000_000L)
                    putLong(0L)
                    putInt(2)
                    putInt(0)
                    putInt(Random.nextInt())
                    putInt(30)
                    putShort(6881.toShort())
                }.array()
                socket.send(DatagramPacket(annReq, annReq.size, address, port))

                val annBuf = ByteArray(1500)
                val annResp = DatagramPacket(annBuf, annBuf.size)
                socket.receive(annResp)
                if (annResp.length < 20) return emptyList()
                val outBuf = ByteBuffer.wrap(annBuf, 0, annResp.length)
                if (outBuf.int != 1 || outBuf.int != annTxId) return emptyList()
                outBuf.position(20)

                val peers = mutableListOf<InetSocketAddress>()
                while (outBuf.remaining() >= 6) {
                    val ipBytes = ByteArray(4)
                    outBuf.get(ipBytes)
                    val pPort = outBuf.short.toInt() and 0xFFFF
                    if (pPort > 0) {
                        peers.add(InetSocketAddress(InetAddress.getByAddress(ipBytes), pPort))
                    }
                }
                peers
            }
        }.getOrDefault(emptyList())
    }

    private fun parseCompactOrDictPeers(value: BValue): List<InetSocketAddress> {
        val result = mutableListOf<InetSocketAddress>()
        when (value) {
            is BValue.BBytes -> {
                val raw = value.bytes
                var i = 0
                while (i + 5 < raw.size) {
                    val ip = InetAddress.getByAddress(raw.copyOfRange(i, i + 4))
                    val port = ((raw[i + 4].toInt() and 0xFF) shl 8) or (raw[i + 5].toInt() and 0xFF)
                    if (port > 0) result.add(InetSocketAddress(ip, port))
                    i += 6
                }
            }
            is BValue.BList -> {
                value.items.forEach { item ->
                    val d = item as? BValue.BDict ?: return@forEach
                    val ipStr = (d.entries["ip"] as? BValue.BBytes)?.asUtf8() ?: return@forEach
                    val port = (d.entries["port"] as? BValue.BInt)?.value?.toInt() ?: return@forEach
                    if (port > 0) {
                        runCatching { result.add(InetSocketAddress(ipStr, port)) }
                    }
                }
            }
            else -> Unit
        }
        return result
    }

    private fun handleLocalHttpClient(
        socket: Socket,
        fileName: String,
        fileLength: Long,
        fileOffset: Long,
        webSeedUrl: String?,
        metadata: ParsedTorrentMetadata?
    ) {
        socket.use { client ->
            val reader = client.getInputStream().bufferedReader(Charsets.US_ASCII)
            val requestLine = reader.readLine() ?: return
            val parts = requestLine.split(" ")
            val method = parts.getOrNull(0)?.uppercase() ?: "GET"

            var rangeHeader: String? = null
            while (true) {
                val line = reader.readLine() ?: break
                if (line.isBlank()) break
                if (line.startsWith("Range:", ignoreCase = true)) {
                    rangeHeader = line.substringAfter(":").trim()
                }
            }

            val out = BufferedOutputStream(client.getOutputStream())
            val mimeType = when {
                fileName.endsWith(".mkv", ignoreCase = true) -> "video/x-matroska"
                fileName.endsWith(".webm", ignoreCase = true) -> "video/webm"
                else -> "video/mp4"
            }

            if (webSeedUrl.isNullOrBlank()) {
                // Serve from cached P2P blocks if available, else wait briefly for piece arrival
                val totalLen = fileLength.coerceAtLeast(1L)
                val (start, end) = parseByteRange(rangeHeader, totalLen)
                val contentLen = (end - start + 1L).coerceAtLeast(0L)
                val statusLine = if (rangeHeader != null) "HTTP/1.1 206 Partial Content" else "HTTP/1.1 200 OK"
                val headers = buildString {
                    append("$statusLine\r\n")
                    append("Content-Type: $mimeType\r\n")
                    append("Accept-Ranges: bytes\r\n")
                    if (fileLength > 0L) {
                        append("Content-Length: $contentLen\r\n")
                        if (rangeHeader != null) {
                            append("Content-Range: bytes $start-$end/$fileLength\r\n")
                        }
                    }
                    append("Connection: close\r\n\r\n")
                }
                out.write(headers.toByteArray(Charsets.US_ASCII))
                if (method != "HEAD") {
                    streamFromPeerCache(out, fileOffset + start, contentLen, metadata)
                }
                out.flush()
                return
            }

            // Proxy Range request through WebSeed with live byte telemetry
            val reqBuilder = Request.Builder().url(webSeedUrl)
            if (method == "HEAD") reqBuilder.head()
            if (!rangeHeader.isNullOrBlank()) reqBuilder.header("Range", rangeHeader)

            try {
                httpClient.newCall(reqBuilder.build()).execute().use { upstream ->
                    val statusCode = upstream.code
                    val statusMsg = if (statusCode == 206) "206 Partial Content" else "$statusCode OK"
                    val headers = buildString {
                        append("HTTP/1.1 $statusMsg\r\n")
                        append("Content-Type: ${upstream.header("Content-Type") ?: mimeType}\r\n")
                        append("Accept-Ranges: bytes\r\n")
                        upstream.header("Content-Length")?.let { append("Content-Length: $it\r\n") }
                        upstream.header("Content-Range")?.let { append("Content-Range: $it\r\n") }
                        append("Connection: close\r\n\r\n")
                    }
                    out.write(headers.toByteArray(Charsets.US_ASCII))
                    if (method != "HEAD") {
                        val stream: InputStream = upstream.body?.byteStream() ?: ByteArrayInputStream(ByteArray(0))
                        val buf = ByteArray(64 * 1024)
                        while (true) {
                            val read = stream.read(buf)
                            if (read <= 0) break
                            out.write(buf, 0, read)
                            totalBytesDownloaded.addAndGet(read.toLong())
                        }
                    }
                    out.flush()
                }
            } catch (_: Exception) {
                // Client disconnected during seek
            }
        }
    }

    private fun streamFromPeerCache(
        out: BufferedOutputStream,
        absStart: Long,
        length: Long,
        metadata: ParsedTorrentMetadata?
    ) {
        var remaining = length
        var pos = absStart
        val emptyDeadlineMs = System.currentTimeMillis() + 6000L
        while (remaining > 0L && sessionJob?.isActive == true) {
            val matchingEntry = blockCache.entries.firstOrNull { (blockStart, bytes) ->
                pos >= blockStart && pos < blockStart + bytes.size
            }
            if (matchingEntry != null) {
                val offsetInBlock = (pos - matchingEntry.key).toInt()
                val avail = matchingEntry.value.size - offsetInBlock
                val toWrite = min(avail.toLong(), remaining).toInt()
                out.write(matchingEntry.value, offsetInBlock, toWrite)
                pos += toWrite
                remaining -= toWrite
            } else {
                if (System.currentTimeMillis() > emptyDeadlineMs && metadata == null) break
                Thread.sleep(60L)
            }
        }
    }

    private fun parseByteRange(rangeHeader: String?, totalLength: Long): Pair<Long, Long> {
        if (rangeHeader.isNullOrBlank() || !rangeHeader.startsWith("bytes=")) {
            return 0L to (totalLength - 1L).coerceAtLeast(0L)
        }
        val spec = rangeHeader.removePrefix("bytes=").substringBefore(",").trim()
        val start = spec.substringBefore("-").toLongOrNull() ?: 0L
        val end = spec.substringAfter("-", "").toLongOrNull() ?: (totalLength - 1L).coerceAtLeast(start)
        return start.coerceAtLeast(0L) to min(end, (totalLength - 1L).coerceAtLeast(start))
    }
}

private fun ByteArray.toHex(): String =
    joinToString("") { "%02x".format(it.toInt() and 0xFF) }
