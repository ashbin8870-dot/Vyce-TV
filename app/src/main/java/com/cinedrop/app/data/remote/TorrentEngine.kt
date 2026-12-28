package com.cinedrop.app.data.remote

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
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
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.ceil
import kotlin.math.max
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

        return parseInfoDict(
            info = info,
            infoHashBytes = infoHashBytes,
            trackers = trackers,
            webSeeds = webSeeds
        )
    }

    fun parseInfoDictBytes(
        expectedInfoHashBytes: ByteArray,
        infoBytes: ByteArray,
        trackers: List<String> = emptyList(),
        webSeeds: List<String> = emptyList()
    ): ParsedTorrentMetadata {
        val digest = MessageDigest.getInstance("SHA-1").digest(infoBytes)
        if (!digest.contentEquals(expectedInfoHashBytes)) {
            throw IllegalArgumentException("Torrent metadata SHA-1 mismatch")
        }
        val info = BencodeDecoder.decode(infoBytes) as? BValue.BDict
            ?: throw IllegalArgumentException("Invalid bencoded torrent info dictionary")
        return parseInfoDict(
            info = info,
            infoHashBytes = expectedInfoHashBytes,
            trackers = trackers,
            webSeeds = webSeeds
        )
    }

    private fun parseInfoDict(
        info: BValue.BDict,
        infoHashBytes: ByteArray,
        trackers: List<String>,
        webSeeds: List<String>
    ): ParsedTorrentMetadata {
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
    private val peerId: ByteArray = ("-CD1000-" + Random.nextBytes(12).toHex().take(12)).toByteArray(Charsets.US_ASCII)

    private val blockCache = ConcurrentHashMap<Long, ByteArray>()
    private val inFlightBlocks = ConcurrentHashMap<Long, Long>()
    private val totalBytesDownloaded = AtomicLong(0L)
    private val requestedAbsOffset = AtomicLong(-1L)
    private val connectedPeerCount = AtomicInteger(0)
    private val activeMetadata = AtomicReference<ParsedTorrentMetadata?>(null)
    private val activeSelectedFile = AtomicReference<TorrentFileEntry?>(null)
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
            var metadata: ParsedTorrentMetadata?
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
                val req = Request.Builder()
                    .url(cleanInput)
                    .header("User-Agent", "CineDrop/1.0.0")
                    .build()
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
            val initialTrackers = ((metadata?.trackers ?: magnet!!.trackers) + extraTrackers).distinct()
            val initialWebSeeds = metadata?.webSeeds ?: magnet!!.webSeeds
            val displayTitle = title.ifBlank { metadata?.name ?: magnet?.displayName ?: "Torrent Stream" }

            // Check optional external torrent streaming server (TorrServer / Stremio server) if no direct WebSeed
            if (activeExternalUrl.isNotBlank() && initialWebSeeds.isEmpty()) {
                val magnetUri = MagnetParser.buildMagnetUri(infoHashHex, displayTitle, initialTrackers)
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
                    selectedFileName = displayTitle,
                    totalBytes = magnet?.exactLength ?: 0L,
                    localStreamUrl = externalStream
                )
                return@runCatching externalStream
            }

            // Resolve .torrent metadata via public cache mirrors when magnet/infoHash has no embedded metadata or webseed
            if (metadata == null && initialWebSeeds.isEmpty()) {
                _status.value = TorrentSessionStatus(
                    active = true,
                    title = displayTitle,
                    infoHash = infoHashHex,
                    stateLabel = "Fetching torrent metadata…",
                    selectedFileName = displayTitle
                )
                metadata = fetchCachedTorrentMetadata(infoHashHex, infoHashBytes)
            }

            val trackers = ((metadata?.trackers.orEmpty()) + initialTrackers).distinct()
            val webSeeds = (initialWebSeeds + metadata?.webSeeds.orEmpty()).distinct()
            val selectedFile = selectPlayableFile(metadata?.files.orEmpty(), preferredFileIdx)
            activeMetadata.set(metadata)
            activeSelectedFile.set(selectedFile)

            val fileName = selectedFile?.path ?: displayTitle
            val fileLength = selectedFile?.length ?: magnet?.exactLength ?: 0L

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
                stateLabel = when {
                    !resolvedWebSeedUrl.isNullOrBlank() -> "WebSeed + Swarm"
                    metadata != null -> "Connecting to swarm…"
                    else -> "Resolving peers & metadata…"
                },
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

                val swarmJob = launch {
                    runTrackerAndPeerDiscovery(
                        infoHashBytes = infoHashBytes,
                        trackers = trackers,
                        preferredFileIdx = preferredFileIdx,
                        initialTrackers = trackers
                    )
                }

                try {
                    while (isActive && !server.isClosed) {
                        val clientSocket = runCatching { server.accept() }.getOrNull() ?: break
                        launch {
                            handleLocalHttpClient(
                                socket = clientSocket,
                                fallbackTitle = displayTitle,
                                fallbackLength = probedSize,
                                preferredFileIdx = preferredFileIdx,
                                webSeedUrl = resolvedWebSeedUrl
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
        inFlightBlocks.clear()
        totalBytesDownloaded.set(0L)
        requestedAbsOffset.set(-1L)
        connectedPeerCount.set(0)
        activeMetadata.set(null)
        activeSelectedFile.set(null)
        _status.value = TorrentSessionStatus()
    }

    private fun fetchCachedTorrentMetadata(
        infoHashHex: String,
        expectedHashBytes: ByteArray
    ): ParsedTorrentMetadata? {
        val upper = infoHashHex.uppercase()
        val cacheClient = httpClient.newBuilder()
            .connectTimeout(3, TimeUnit.SECONDS)
            .readTimeout(4, TimeUnit.SECONDS)
            .build()
        val candidates = listOf(
            "https://itorrents.org/torrent/$upper.torrent",
            "https://torrage.info/torrent.php?h=$upper"
        )
        for (url in candidates) {
            val parsed = runCatching {
                val req = Request.Builder()
                    .url(url)
                    .header("User-Agent", "Mozilla/5.0 (compatible; CineDrop/1.0.0)")
                    .build()
                cacheClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use null
                    val bytes = resp.body?.bytes() ?: return@use null
                    if (bytes.isEmpty()) return@use null
                    val meta = TorrentFileParser.parse(bytes)
                    if (!meta.infoHashBytes.contentEquals(expectedHashBytes)) return@use null
                    meta
                }
            }.getOrNull()
            if (parsed != null) return parsed
        }
        return null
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
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "CineDrop/1.0.0")
                .head()
                .build()
            httpClient.newCall(req).execute().use { resp ->
                resp.header("Content-Length")?.toLongOrNull() ?: 0L
            }
        }.getOrDefault(0L)
    }

    private suspend fun runTrackerAndPeerDiscovery(
        infoHashBytes: ByteArray,
        trackers: List<String>,
        preferredFileIdx: Int?,
        initialTrackers: List<String>
    ) {
        val peerSets = coroutineScope {
            trackers.take(8).map { tr ->
                async(Dispatchers.IO) {
                    when {
                        tr.startsWith("http://", ignoreCase = true) || tr.startsWith("https://", ignoreCase = true) ->
                            announceHttpTracker(tr, infoHashBytes)
                        tr.startsWith("udp://", ignoreCase = true) ->
                            announceUdpTracker(tr, infoHashBytes)
                        else -> emptyList()
                    }
                }
            }.awaitAll()
        }
        val peers = LinkedHashSet<InetSocketAddress>()
        peerSets.forEach { peers.addAll(it) }

        if (peers.isEmpty()) {
            _status.value = _status.value.copy(
                stateLabel = if (_status.value.stateLabel.contains("WebSeed")) _status.value.stateLabel else "No peers reachable from trackers"
            )
            return
        }

        _status.value = _status.value.copy(
            totalPeersFound = peers.size,
            stateLabel = if (_status.value.stateLabel.contains("WebSeed")) "WebSeed + ${peers.size} Peers" else "Swarm: ${peers.size} Peers"
        )

        val queue = peers.take(12).toMutableList()
        val workerLock = Any()

        coroutineScope {
            repeat(4) {
                launch(Dispatchers.IO) {
                    while (isActive) {
                        val nextPeer = synchronized(workerLock) {
                            if (queue.isEmpty()) null else queue.removeAt(0)
                        } ?: break
                        runPeerWorker(
                            peer = nextPeer,
                            infoHashBytes = infoHashBytes,
                            preferredFileIdx = preferredFileIdx,
                            initialTrackers = initialTrackers
                        )
                    }
                }
            }
        }
    }

    private fun runPeerWorker(
        peer: InetSocketAddress,
        infoHashBytes: ByteArray,
        preferredFileIdx: Int?,
        initialTrackers: List<String>
    ) {
        var didIncrementPeer = false
        runCatching {
            Socket().use { sock ->
                sock.connect(peer, 3500)
                sock.soTimeout = 7000
                val out = DataOutputStream(BufferedOutputStream(sock.getOutputStream()))
                val input = DataInputStream(BufferedInputStream(sock.getInputStream()))

                // BEP-3 Handshake with BEP-10 extension bit (reserved[5] = 0x10)
                val myReserved = ByteArray(8).apply { this[5] = 0x10 }
                out.writeByte(19)
                out.write("BitTorrent protocol".toByteArray(Charsets.US_ASCII))
                out.write(myReserved)
                out.write(infoHashBytes)
                out.write(peerId)
                out.flush()

                val pstrlen = input.readUnsignedByte()
                if (pstrlen != 19) return@use
                val proto = ByteArray(19)
                input.readFully(proto)
                val peerReserved = ByteArray(8)
                input.readFully(peerReserved)
                val respHash = ByteArray(20)
                input.readFully(respHash)
                val respPeer = ByteArray(20)
                input.readFully(respPeer)

                if (!respHash.contentEquals(infoHashBytes)) return@use
                val count = connectedPeerCount.incrementAndGet()
                didIncrementPeer = true
                _status.value = _status.value.copy(
                    peersConnected = count,
                    stateLabel = if (activeMetadata.get() == null) "Fetching metadata ($count peers)" else "P2P Streaming ($count peers)"
                )

                val supportsExt = (peerReserved[5].toInt() and 0x10) != 0
                if (supportsExt) {
                    val extHandshake = "d1:md11:ut_metadatai1eee".toByteArray(Charsets.US_ASCII)
                    out.writeInt(2 + extHandshake.size)
                    out.writeByte(20)
                    out.writeByte(0)
                    out.write(extHandshake)
                    out.flush()
                }

                // Send Interested (id = 2)
                out.writeInt(1)
                out.writeByte(2)
                out.flush()

                var peerUtMetadataId: Int? = null
                var peerMetadataSize = 0
                var metadataPieces = arrayOfNulls<ByteArray>(0)
                var unchoked = false
                var pendingDataRequests = 0
                val blockSize = 16_384

                fun maybeQueueBlockRequests() {
                    val meta = activeMetadata.get() ?: return
                    val selFile = activeSelectedFile.get()
                    val fOff = selFile?.offset ?: 0L
                    val fLen = selFile?.length ?: meta.totalSize
                    if (!unchoked || meta.pieceLength <= 0L || fLen <= 0L) return

                    while (pendingDataRequests < 4) {
                        val req = pickNextBlockRequest(meta, fOff, fLen, blockSize) ?: break
                        sendPieceRequest(out, req.first, req.second, req.third)
                        pendingDataRequests++
                    }
                }

                while (sessionJob?.isActive == true) {
                    val msgLen = try {
                        input.readInt()
                    } catch (_: EOFException) {
                        break
                    }
                    if (msgLen == 0) continue
                    if (msgLen < 0 || msgLen > 4 * 1024 * 1024) break
                    val msgId = input.readUnsignedByte()
                    val payloadLen = msgLen - 1
                    when (msgId) {
                        1 -> { // Unchoke
                            unchoked = true
                            maybeQueueBlockRequests()
                        }
                        0 -> { // Choke
                            unchoked = false
                            pendingDataRequests = 0
                        }
                        20 -> { // BEP-10 Extended Message
                            if (payloadLen < 1) continue
                            val extId = input.readUnsignedByte()
                            val extPayload = ByteArray(payloadLen - 1)
                            input.readFully(extPayload)

                            if (extId == 0 && activeMetadata.get() == null) {
                                val dict = runCatching { BencodeDecoder.decode(extPayload) as? BValue.BDict }.getOrNull()
                                val mDict = dict?.entries?.get("m") as? BValue.BDict
                                val remoteUtId = (mDict?.entries?.get("ut_metadata") as? BValue.BInt)?.value?.toInt()
                                val metaSize = (dict?.entries?.get("metadata_size") as? BValue.BInt)?.value?.toInt() ?: 0
                                if (remoteUtId != null && metaSize in 1..(16 * 1024 * 1024)) {
                                    peerUtMetadataId = remoteUtId
                                    peerMetadataSize = metaSize
                                    val countPieces = ceil(metaSize / 16384.0).toInt().coerceAtLeast(1)
                                    metadataPieces = arrayOfNulls(countPieces)
                                    for (p in 0 until countPieces) {
                                        val reqDict = "d8:msg_typei0e5:piecei${p}ee".toByteArray(Charsets.US_ASCII)
                                        out.writeInt(2 + reqDict.size)
                                        out.writeByte(20)
                                        out.writeByte(remoteUtId)
                                        out.write(reqDict)
                                    }
                                    out.flush()
                                }
                            } else if (extId == 1 && peerUtMetadataId != null && activeMetadata.get() == null) {
                                val decoded = runCatching { BencodeDecoder.decode(extPayload) as? BValue.BDict }.getOrNull()
                                val msgType = (decoded?.entries?.get("msg_type") as? BValue.BInt)?.value?.toInt()
                                val pieceIdx = (decoded?.entries?.get("piece") as? BValue.BInt)?.value?.toInt()
                                if (msgType == 1 && pieceIdx != null && pieceIdx in metadataPieces.indices) {
                                    val chunkBytes = extPayload.copyOfRange(decoded.rawEnd, extPayload.size)
                                    metadataPieces[pieceIdx] = chunkBytes
                                    if (metadataPieces.all { it != null }) {
                                        val totalMeta = ByteArray(peerMetadataSize)
                                        var cursor = 0
                                        for (chunk in metadataPieces) {
                                            val c = chunk!!
                                            val copyLen = min(c.size, totalMeta.size - cursor)
                                            if (copyLen > 0) {
                                                System.arraycopy(c, 0, totalMeta, cursor, copyLen)
                                                cursor += copyLen
                                            }
                                        }
                                        runCatching {
                                            val parsedMeta = TorrentFileParser.parseInfoDictBytes(
                                                expectedInfoHashBytes = infoHashBytes,
                                                infoBytes = totalMeta,
                                                trackers = initialTrackers
                                            )
                                            val picked = selectPlayableFile(parsedMeta.files, preferredFileIdx)
                                            if (activeMetadata.compareAndSet(null, parsedMeta)) {
                                                activeSelectedFile.set(picked)
                                                _status.value = _status.value.copy(
                                                    selectedFileName = picked?.path ?: parsedMeta.name,
                                                    totalBytes = picked?.length ?: parsedMeta.totalSize,
                                                    stateLabel = "P2P Streaming (${connectedPeerCount.get()} peers)"
                                                )
                                            }
                                            maybeQueueBlockRequests()
                                        }
                                    }
                                }
                            }
                        }
                        7 -> { // Piece block
                            val meta = activeMetadata.get()
                            val pieceIdx = input.readInt()
                            val begin = input.readInt()
                            val dataLen = payloadLen - 8
                            if (dataLen > 0) {
                                val block = ByteArray(dataLen)
                                input.readFully(block)
                                if (meta != null && meta.pieceLength > 0L) {
                                    val absOffset = pieceIdx.toLong() * meta.pieceLength + begin.toLong()
                                    if (blockCache.size > 384) {
                                        val focus = requestedAbsOffset.get()
                                        val victim = blockCache.keys.maxByOrNull { kotlin.math.abs(it - focus) }
                                        if (victim != null) blockCache.remove(victim)
                                    }
                                    blockCache[absOffset] = block
                                    inFlightBlocks.remove(absOffset)
                                    totalBytesDownloaded.addAndGet(dataLen.toLong())
                                }
                                pendingDataRequests = (pendingDataRequests - 1).coerceAtLeast(0)
                                maybeQueueBlockRequests()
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
        if (didIncrementPeer) {
            val remaining = connectedPeerCount.decrementAndGet().coerceAtLeast(0)
            _status.value = _status.value.copy(peersConnected = remaining)
        }
    }

    private fun pickNextBlockRequest(
        meta: ParsedTorrentMetadata,
        fileOffset: Long,
        fileLength: Long,
        blockSize: Int
    ): Triple<Int, Int, Int>? {
        val pieceLen = meta.pieceLength
        val fileEndAbs = (fileOffset + fileLength).coerceAtMost(meta.totalSize)
        if (pieceLen <= 0L || fileEndAbs <= fileOffset) return null
        val now = System.currentTimeMillis()

        fun isBlockNeeded(abs: Long): Boolean {
            val existing = blockCache.entries.any { (s, b) -> abs >= s && abs < s + b.size }
            if (existing) return false
            val inflightAt = inFlightBlocks[abs]
            return inflightAt == null || (now - inflightAt) > 4000L
        }

        val candidates = mutableListOf<Long>()
        val prio = requestedAbsOffset.get()
        if (prio in fileOffset until fileEndAbs) {
            val aligned = (prio / blockSize) * blockSize
            for (step in 0 until 6) {
                val cand = aligned + step.toLong() * blockSize
                if (cand < fileEndAbs) candidates.add(cand)
            }
        }

        val seqStart = (fileOffset / blockSize) * blockSize
        var scan = max(seqStart, prio.takeIf { it in fileOffset until fileEndAbs } ?: seqStart)
        var guard = 0
        while (scan < fileEndAbs && candidates.size < 16 && guard < 128) {
            if (scan !in candidates) candidates.add(scan)
            scan += blockSize
            guard++
        }

        for (abs in candidates) {
            if (abs < fileOffset || abs >= fileEndAbs) continue
            if (isBlockNeeded(abs)) {
                inFlightBlocks[abs] = now
                val pieceIdx = (abs / pieceLen).toInt()
                val begin = (abs % pieceLen).toInt()
                val maxPieceRemain = (pieceLen - begin).toInt()
                val maxTotalRemain = (fileEndAbs - abs).toInt().coerceAtLeast(1)
                val len = min(blockSize, min(maxPieceRemain, maxTotalRemain))
                if (len > 0) return Triple(pieceIdx, begin, len)
            }
        }
        return null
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
        fallbackTitle: String,
        fallbackLength: Long,
        preferredFileIdx: Int?,
        webSeedUrl: String?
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

            if (webSeedUrl.isNullOrBlank() && activeMetadata.get() == null) {
                val waitDeadline = System.currentTimeMillis() + 4500L
                while (activeMetadata.get() == null && sessionJob?.isActive == true && System.currentTimeMillis() < waitDeadline) {
                    Thread.sleep(60L)
                }
            }

            val meta = activeMetadata.get()
            val selFile = activeSelectedFile.get() ?: selectPlayableFile(meta?.files.orEmpty(), preferredFileIdx)
            val fileName = selFile?.path ?: fallbackTitle
            val fileOffset = selFile?.offset ?: 0L
            val fileLength = selFile?.length ?: meta?.totalSize ?: fallbackLength

            val out = BufferedOutputStream(client.getOutputStream())
            val mimeType = when {
                fileName.endsWith(".mkv", ignoreCase = true) -> "video/x-matroska"
                fileName.endsWith(".webm", ignoreCase = true) -> "video/webm"
                else -> "video/mp4"
            }

            if (webSeedUrl.isNullOrBlank()) {
                val totalLen = fileLength.coerceAtLeast(1L)
                val (start, end) = parseByteRange(rangeHeader, totalLen)
                val contentLen = (end - start + 1L).coerceAtLeast(0L)
                val hasKnownLength = fileLength > 0L
                val statusLine = if (rangeHeader != null && hasKnownLength) "HTTP/1.1 206 Partial Content" else "HTTP/1.1 200 OK"
                val headers = buildString {
                    append("$statusLine\r\n")
                    append("Content-Type: $mimeType\r\n")
                    if (hasKnownLength) {
                        append("Accept-Ranges: bytes\r\n")
                        append("Content-Length: $contentLen\r\n")
                        if (rangeHeader != null) {
                            append("Content-Range: bytes $start-$end/$fileLength\r\n")
                        }
                    }
                    append("Connection: close\r\n\r\n")
                }
                out.write(headers.toByteArray(Charsets.US_ASCII))
                out.flush()
                if (method != "HEAD" && (hasKnownLength || meta != null)) {
                    streamFromPeerCache(out, fileOffset + start, contentLen)
                }
                out.flush()
                return
            }

            // Proxy Range request through WebSeed with live byte telemetry
            val reqBuilder = Request.Builder()
                .url(webSeedUrl)
                .header("User-Agent", "CineDrop/1.0.0")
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
        length: Long
    ) {
        var remaining = length
        var pos = absStart
        var lastProgressMs = System.currentTimeMillis()
        while (remaining > 0L && sessionJob?.isActive == true) {
            requestedAbsOffset.set(pos)
            val matchingEntry = blockCache.entries.firstOrNull { (blockStart, bytes) ->
                pos >= blockStart && pos < blockStart + bytes.size
            }
            if (matchingEntry != null) {
                val offsetInBlock = (pos - matchingEntry.key).toInt()
                val avail = matchingEntry.value.size - offsetInBlock
                val toWrite = min(avail.toLong(), remaining).toInt()
                out.write(matchingEntry.value, offsetInBlock, toWrite)
                out.flush()
                pos += toWrite
                remaining -= toWrite
                lastProgressMs = System.currentTimeMillis()
            } else {
                if (System.currentTimeMillis() - lastProgressMs > 15_000L) break
                Thread.sleep(50L)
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
