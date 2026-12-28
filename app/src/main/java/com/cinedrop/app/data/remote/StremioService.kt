package com.cinedrop.app.data.remote

import com.cinedrop.app.data.model.MediaCategory
import com.cinedrop.app.data.model.MediaItemUi
import com.cinedrop.app.data.model.StremioMetaDetails
import com.cinedrop.app.data.model.StremioSubtitleTrack
import com.cinedrop.app.data.model.StremioVideoItem
import com.cinedrop.app.data.model.StreamKind
import com.cinedrop.app.data.model.StreamOption
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class StremioCatalogDef(
    val type: String,
    val id: String,
    val name: String,
    val supportsSearch: Boolean = false,
    val isSearchOnly: Boolean = false,
    val defaultExtraPath: String = ""
)

data class StremioResourceDef(
    val name: String,
    val types: List<String> = emptyList(),
    val idPrefixes: List<String> = emptyList()
)

data class StremioManifest(
    val id: String,
    val name: String,
    val version: String,
    val description: String,
    val logoUrl: String,
    val baseUrl: String,
    val manifestUrl: String,
    val types: List<String>,
    val resources: List<StremioResourceDef>,
    val catalogs: List<StremioCatalogDef>,
    val idPrefixes: List<String> = emptyList(),
    val querySuffix: String = "",
    val addonCatalogs: List<StremioCatalogDef> = emptyList(),
    val configurable: Boolean = false,
    val configurationRequired: Boolean = false
) {
    fun buildResourceUrl(path: String): String {
        val cleanBase = baseUrl.trimEnd('/')
        val cleanPath = path.trimStart('/')
        return "$cleanBase/$cleanPath$querySuffix"
    }

    fun supportsResource(resourceName: String, type: String? = null, itemId: String? = null): Boolean {
        val matching = resources.filter { it.name.equals(resourceName, ignoreCase = true) }
        if (matching.isEmpty()) return false
        return matching.any { res ->
            val effectiveTypes = res.types.ifEmpty { types }
            val typeOk = type == null ||
                effectiveTypes.isEmpty() ||
                effectiveTypes.any { it.equals(type, ignoreCase = true) }
            val effectivePrefixes = res.idPrefixes.ifEmpty { idPrefixes }
            val prefixOk = itemId == null ||
                effectivePrefixes.isEmpty() ||
                effectivePrefixes.any { itemId.startsWith(it, ignoreCase = true) }
            typeOk && prefixOk
        }
    }
}

data class StremioAddonCatalogEntry(
    val transportUrl: String,
    val name: String,
    val description: String,
    val logoUrl: String,
    val version: String,
    val types: List<String>,
    val resourceNames: List<String>
)

data class StremioAddonStreamResult(
    val addonId: String,
    val addonName: String,
    val manifestUrl: String,
    val streams: List<StreamOption>,
    val errorMessage: String? = null
)

data class StremioStreamResolution(
    val streams: List<StreamOption>,
    val addonResults: List<StremioAddonStreamResult>
)

class StremioService(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build(),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    fun normalizeAddonUrls(rawUrl: String): Pair<String, String> {
        val (baseUrl, manifestUrl, _) = normalizeAddonUrlParts(rawUrl)
        return baseUrl to manifestUrl
    }

    fun normalizeAddonUrlParts(rawUrl: String): Triple<String, String, String> {
        var clean = rawUrl.trim()
        clean = clean.replace(Regex("^stremio://", RegexOption.IGNORE_CASE), "https://")
        if (!clean.startsWith("http://", ignoreCase = true) &&
            !clean.startsWith("https://", ignoreCase = true)
        ) {
            clean = "https://$clean"
        }

        val queryIdx = clean.indexOf('?')
        val pathPart = if (queryIdx >= 0) clean.substring(0, queryIdx) else clean
        val querySuffix = if (queryIdx >= 0) clean.substring(queryIdx) else ""

        var baseUrl = pathPart.trimEnd('/')
        if (baseUrl.endsWith("/manifest.json", ignoreCase = true)) {
            baseUrl = baseUrl.dropLast("/manifest.json".length).trimEnd('/')
        } else if (baseUrl.endsWith("/configure", ignoreCase = true)) {
            baseUrl = baseUrl.dropLast("/configure".length).trimEnd('/')
        }

        val manifestUrl = "$baseUrl/manifest.json$querySuffix"
        return Triple(baseUrl, manifestUrl, querySuffix)
    }

    fun extractAddonImportUrls(rawInput: String): List<String> {
        val trimmed = rawInput.trim()
        if (trimmed.isBlank()) return emptyList()

        if (trimmed.startsWith("[") || trimmed.startsWith("{")) {
            val fromJson = runCatching {
                val root = json.parseToJsonElement(trimmed)
                extractUrlsFromJson(root)
            }.getOrDefault(emptyList())
            if (fromJson.isNotEmpty()) {
                return fromJson
                    .map { normalizeAddonUrls(it).second }
                    .distinct()
            }
        }

        return trimmed
            .split(Regex("\\s+"))
            .map { it.trim().trimEnd(',', ';') }
            .filter { token ->
                token.isNotBlank() &&
                    (token.startsWith("http://", ignoreCase = true) ||
                        token.startsWith("https://", ignoreCase = true) ||
                        token.startsWith("stremio://", ignoreCase = true) ||
                        token.contains("."))
            }
            .map { normalizeAddonUrls(it).second }
            .distinct()
    }

    private fun extractUrlsFromJson(element: JsonElement): List<String> {
        val urls = mutableListOf<String>()
        when (element) {
            is JsonArray -> {
                element.forEach { item ->
                    when (item) {
                        is JsonPrimitive -> item.contentOrNull?.takeIf { it.isNotBlank() }?.let(urls::add)
                        is JsonObject -> {
                            val transport = item.str("transportUrl")
                                .ifBlank { item.str("manifestUrl") }
                                .ifBlank { item.str("url") }
                            if (transport.isNotBlank()) urls.add(transport)
                        }
                        else -> Unit
                    }
                }
            }
            is JsonObject -> {
                val addonsArray = element["addons"] as? JsonArray
                if (addonsArray != null) {
                    urls.addAll(extractUrlsFromJson(addonsArray))
                } else {
                    val transport = element.str("transportUrl")
                        .ifBlank { element.str("manifestUrl") }
                        .ifBlank { element.str("url") }
                    if (transport.isNotBlank()) urls.add(transport)
                }
            }
            else -> Unit
        }
        return urls
    }

    suspend fun fetchManifest(rawUrl: String): Result<StremioManifest> = withContext(ioDispatcher) {
        runCatching {
            val (baseUrl, manifestUrl, querySuffix) = normalizeAddonUrlParts(rawUrl)
            val bodyText = executeGet(manifestUrl)
            val root = json.parseToJsonElement(bodyText).jsonObject
            parseManifestObject(
                root = root,
                baseUrl = baseUrl,
                manifestUrl = manifestUrl,
                querySuffix = querySuffix
            )
        }
    }

    private fun parseManifestObject(
        root: JsonObject,
        baseUrl: String,
        manifestUrl: String,
        querySuffix: String
    ): StremioManifest {
        val id = root.str("id").ifBlank { baseUrl.hashCode().toString() }
        val name = root.str("name").ifBlank { "Stremio Addon" }
        val version = root.str("version").ifBlank { "1.0.0" }
        val description = root.str("description")
        val logoUrl = root.str("logo").ifBlank { root.str("icon") }

        val types = root["types"]?.asStringList().orEmpty()
        val idPrefixes = root["idPrefixes"]?.asStringList().orEmpty()
        val resources = parseResources(root["resources"], types)
        val catalogs = parseCatalogs(root["catalogs"])
        val addonCatalogs = parseCatalogs(root["addonCatalogs"])

        val behaviorHints = root["behaviorHints"] as? JsonObject
        val configurable = behaviorHints?.get("configurable")?.jsonPrimitive?.booleanOrNull == true
        val configurationRequired = behaviorHints?.get("configurationRequired")?.jsonPrimitive?.booleanOrNull == true

        if (resources.isEmpty() && catalogs.isEmpty() && addonCatalogs.isEmpty() && root.str("id").isBlank()) {
            error("Invalid Stremio manifest.json at $manifestUrl")
        }

        return StremioManifest(
            id = id,
            name = name,
            version = version,
            description = description,
            logoUrl = logoUrl,
            baseUrl = baseUrl,
            manifestUrl = manifestUrl,
            types = types,
            resources = resources,
            catalogs = catalogs,
            idPrefixes = idPrefixes,
            querySuffix = querySuffix,
            addonCatalogs = addonCatalogs,
            configurable = configurable,
            configurationRequired = configurationRequired
        )
    }

    suspend fun fetchAddonCatalog(
        manifest: StremioManifest,
        catalog: StremioCatalogDef
    ): Result<List<StremioAddonCatalogEntry>> = withContext(ioDispatcher) {
        runCatching {
            val url = manifest.buildResourceUrl("addon_catalog/${catalog.type}/${catalog.id}.json")
            val bodyText = executeGet(url)
            val root = json.parseToJsonElement(bodyText).jsonObject
            val addons = root["addons"]?.jsonArray.orEmpty()
            addons.mapNotNull { elem ->
                val obj = elem as? JsonObject ?: return@mapNotNull null
                val transportUrl = obj.str("transportUrl").ifBlank { return@mapNotNull null }
                val normalizedTransport = normalizeAddonUrls(transportUrl).second
                val mObj = obj["manifest"] as? JsonObject
                val name = mObj?.str("name").orEmpty().ifBlank { normalizedTransport }
                val description = mObj?.str("description").orEmpty()
                val logoUrl = mObj?.str("logo").orEmpty().ifBlank { mObj?.str("icon").orEmpty() }
                val version = mObj?.str("version").orEmpty().ifBlank { "1.0.0" }
                val types = mObj?.get("types")?.asStringList().orEmpty()
                val resourceNames = parseResources(mObj?.get("resources"), types).map { it.name }.distinct()
                StremioAddonCatalogEntry(
                    transportUrl = normalizedTransport,
                    name = name,
                    description = description,
                    logoUrl = logoUrl,
                    version = version,
                    types = types,
                    resourceNames = resourceNames
                )
            }
        }
    }

    suspend fun fetchCatalog(
        manifest: StremioManifest,
        catalog: StremioCatalogDef,
        searchQuery: String = "",
        skip: Int = 0
    ): Result<List<MediaItemUi>> = withContext(ioDispatcher) {
        runCatching {
            val cleanQuery = searchQuery.trim()
            val encodedType = encodePathPart(catalog.type)
            val encodedCatId = encodePathPart(catalog.id)
            val extraSegments = mutableListOf<String>()
            if (cleanQuery.isNotBlank() && catalog.supportsSearch) {
                extraSegments.add("search=${encodePathPart(cleanQuery)}")
            } else if (catalog.defaultExtraPath.isNotBlank()) {
                extraSegments.add(catalog.defaultExtraPath)
            }
            if (skip > 0) {
                extraSegments.add("skip=$skip")
            }
            val path = if (extraSegments.isNotEmpty()) {
                "catalog/$encodedType/$encodedCatId/${extraSegments.joinToString("&")}.json"
            } else {
                "catalog/$encodedType/$encodedCatId.json"
            }

            val url = manifest.buildResourceUrl(path)
            val bodyText = executeGet(url)
            val root = json.parseToJsonElement(bodyText).jsonObject
            val metas = root["metas"]?.jsonArray.orEmpty()

            metas.mapNotNull { elem ->
                val obj = elem as? JsonObject ?: return@mapNotNull null
                val metaId = obj.str("id").ifBlank { return@mapNotNull null }
                val imdbOrMetaId = obj.str("imdb_id").ifBlank { metaId }
                val title = obj.str("name").ifBlank { return@mapNotNull null }
                val metaType = obj.str("type").ifBlank { catalog.type }
                val poster = obj.str("poster")
                val bg = obj.str("background").ifBlank { poster }
                val releaseInfo = obj.str("releaseInfo").ifBlank { obj.str("year") }
                val rating = obj.str("imdbRating")
                val genres = obj["genres"]?.asStringList().orEmpty()
                    .ifEmpty { obj["genre"]?.asStringList().orEmpty() }
                val description = obj.str("description")
                    .ifBlank { "${manifest.name} • ${catalog.name}" }
                val runtime = obj.str("runtime")
                val inlineStreams = (obj["streams"] as? JsonArray).orEmpty().mapIndexedNotNull { idx, streamElem ->
                    parseStreamOption(manifest, idx, streamElem)
                }

                val category = when (metaType.lowercase()) {
                    "series" -> MediaCategory.SERIES
                    "tv", "channel", "channels" -> MediaCategory.LIVE_TV
                    else -> MediaCategory.MOVIE
                }

                MediaItemUi(
                    id = "stremio_${manifest.id.hashCode().toUInt()}_${metaType}_$metaId",
                    title = title,
                    subtitle = listOfNotNull(
                        manifest.name.takeIf { it.isNotBlank() },
                        releaseInfo.takeIf { it.isNotBlank() },
                        genres.take(2).joinToString(", ").takeIf { it.isNotBlank() }
                    ).joinToString(" • "),
                    description = description,
                    category = category,
                    posterUrl = poster,
                    bannerUrl = bg,
                    year = releaseInfo,
                    rating = rating,
                    durationLabel = runtime,
                    genres = genres,
                    isLive = category == MediaCategory.LIVE_TV,
                    sourceLabel = "Stremio • ${manifest.name}",
                    imdbId = imdbOrMetaId,
                    stremioType = metaType,
                    stremioAddonUrl = manifest.manifestUrl,
                    streams = inlineStreams
                )
            }
        }
    }

    suspend fun fetchMeta(
        addons: List<StremioManifest>,
        item: MediaItemUi
    ): Result<StremioMetaDetails?> = withContext(ioDispatcher) {
        runCatching {
            val targetId = item.imdbId.ifBlank { item.id }
            if (targetId.isBlank()) return@runCatching null
            val type = item.stremioType.ifBlank {
                when (item.category) {
                    MediaCategory.SERIES -> "series"
                    MediaCategory.LIVE_TV -> "tv"
                    else -> "movie"
                }
            }

            val orderedAddons = addons
                .filter { it.supportsResource("meta", type, targetId) }
                .sortedByDescending { it.manifestUrl == item.stremioAddonUrl }

            if (orderedAddons.isEmpty()) return@runCatching null

            val encodedType = encodePathPart(type)
            val encodedId = encodePathPart(targetId)
            for (addon in orderedAddons) {
                val metaObj = runCatching {
                    val endpoint = addon.buildResourceUrl("meta/$encodedType/$encodedId.json")
                    val bodyText = executeGet(endpoint)
                    val root = json.parseToJsonElement(bodyText).jsonObject
                    root["meta"] as? JsonObject
                }.getOrNull() ?: continue

                val videos = (metaObj["videos"] as? JsonArray).orEmpty().mapNotNull { vidElem ->
                    val vObj = vidElem as? JsonObject ?: return@mapNotNull null
                    val vidId = vObj.str("id").ifBlank { return@mapNotNull null }
                    val vidTitle = vObj.str("title").ifBlank { vObj.str("name") }
                        .ifBlank { "Episode" }
                    val season = vObj["season"]?.jsonPrimitive?.intOrNull
                    val episode = vObj["episode"]?.jsonPrimitive?.intOrNull
                    val overview = vObj.str("overview").ifBlank { vObj.str("description") }
                    val thumbnail = vObj.str("thumbnail")
                    val released = vObj.str("released").take(10)
                    val parsedInline = (vObj["streams"] as? JsonArray).orEmpty().mapIndexedNotNull { idx, sElem ->
                        parseStreamOption(addon, idx, sElem)
                    }
                    val synthesizedYtStreams = if (parsedInline.isEmpty() && vidId.startsWith("yt_id:", ignoreCase = true)) {
                        val ytVid = vidId.substringAfterLast(":").trim()
                        if (ytVid.isNotBlank()) {
                            listOf(
                                StreamOption(
                                    id = "${addon.id}_yt_$ytVid",
                                    title = vidTitle,
                                    description = "YouTube Video ($ytVid)",
                                    kind = StreamKind.HTML_PAGE,
                                    url = "https://www.youtube.com/embed/${encodePathPart(ytVid)}?autoplay=1&playsinline=1&rel=0",
                                    addonName = addon.name,
                                    addonId = addon.id,
                                    isYoutube = true
                                )
                            )
                        } else emptyList()
                    } else emptyList()

                    StremioVideoItem(
                        id = vidId,
                        title = vidTitle,
                        season = season,
                        episode = episode,
                        overview = overview,
                        thumbnailUrl = thumbnail,
                        released = released,
                        streams = parsedInline.ifEmpty { synthesizedYtStreams }
                    )
                }

                return@runCatching StremioMetaDetails(
                    id = metaObj.str("imdb_id").ifBlank { metaObj.str("id") }.ifBlank { targetId },
                    type = metaObj.str("type").ifBlank { type },
                    name = metaObj.str("name").ifBlank { item.title },
                    description = metaObj.str("description").ifBlank { item.description },
                    posterUrl = metaObj.str("poster").ifBlank { item.posterUrl },
                    bannerUrl = metaObj.str("background").ifBlank { item.bannerUrl },
                    year = metaObj.str("releaseInfo").ifBlank { metaObj.str("year") }.ifBlank { item.year },
                    rating = metaObj.str("imdbRating").ifBlank { item.rating },
                    runtime = metaObj.str("runtime").ifBlank { item.durationLabel },
                    genres = metaObj["genres"]?.asStringList().orEmpty()
                        .ifEmpty { metaObj["genre"]?.asStringList().orEmpty() }
                        .ifEmpty { item.genres },
                    cast = metaObj["cast"]?.asStringList().orEmpty(),
                    videos = videos
                )
            }
            null
        }
    }

    fun resolveQueryId(
        type: String,
        targetId: String,
        episodeIdOverride: String? = null
    ): String {
        if (!episodeIdOverride.isNullOrBlank()) return episodeIdOverride
        if (targetId.startsWith("yt_id:", ignoreCase = true)) return targetId
        if (!type.equals("series", ignoreCase = true)) return targetId
        if (Regex(":\\d+:\\d+$").containsMatchIn(targetId)) return targetId
        if (targetId.startsWith("kitsu:", ignoreCase = true)) {
            return if (targetId.count { it == ':' } == 1) "$targetId:1" else targetId
        }
        if (targetId.count { it == ':' } <= 1 && !Regex(":\\d+$").containsMatchIn(targetId)) {
            return "$targetId:1:1"
        }
        return targetId
    }

    suspend fun fetchStreamsForMedia(
        addons: List<StremioManifest>,
        item: MediaItemUi,
        episodeIdOverride: String? = null
    ): List<StreamOption> = fetchStreamsDetailed(addons, item, episodeIdOverride).streams

    suspend fun fetchStreamsDetailed(
        addons: List<StremioManifest>,
        item: MediaItemUi,
        episodeIdOverride: String? = null
    ): StremioStreamResolution = coroutineScope {
        val targetId = item.imdbId.ifBlank { item.id }
        val type = item.stremioType.ifBlank {
            when (item.category) {
                MediaCategory.SERIES -> "series"
                MediaCategory.LIVE_TV -> "tv"
                else -> "movie"
            }
        }
        val queryId = resolveQueryId(type, targetId, episodeIdOverride)
        val encodedType = encodePathPart(type)
        val encodedId = encodePathPart(queryId)

        val compatibleAddons = addons.filter {
            it.supportsResource("stream", type, targetId) ||
                (queryId != targetId && it.supportsResource("stream", type, queryId))
        }

        val addonResults = compatibleAddons.map { addon ->
            async(ioDispatcher) {
                val result = runCatching {
                    val endpoint = addon.buildResourceUrl("stream/$encodedType/$encodedId.json")
                    val bodyText = executeGet(endpoint)
                    val root = json.parseToJsonElement(bodyText).jsonObject
                    val streams = root["streams"]?.jsonArray.orEmpty()
                    streams.mapIndexedNotNull { idx, element ->
                        parseStreamOption(addon, idx, element)
                    }
                }
                StremioAddonStreamResult(
                    addonId = addon.id,
                    addonName = addon.name,
                    manifestUrl = addon.manifestUrl,
                    streams = result.getOrDefault(emptyList()),
                    errorMessage = result.exceptionOrNull()?.message
                )
            }
        }.awaitAll()

        StremioStreamResolution(
            streams = addonResults.flatMap { it.streams },
            addonResults = addonResults
        )
    }

    suspend fun fetchSubtitlesForMedia(
        addons: List<StremioManifest>,
        item: MediaItemUi,
        episodeIdOverride: String? = null
    ): List<StremioSubtitleTrack> = coroutineScope {
        val targetId = item.imdbId.ifBlank { item.id }
        if (targetId.isBlank()) return@coroutineScope emptyList()
        val type = item.stremioType.ifBlank {
            when (item.category) {
                MediaCategory.SERIES -> "series"
                MediaCategory.LIVE_TV -> "tv"
                else -> "movie"
            }
        }
        val queryId = resolveQueryId(type, targetId, episodeIdOverride)
        val encodedType = encodePathPart(type)
        val encodedId = encodePathPart(queryId)

        val subtitleAddons = addons.filter {
            it.supportsResource("subtitles", type, targetId) ||
                (queryId != targetId && it.supportsResource("subtitles", type, queryId))
        }

        subtitleAddons.map { addon ->
            async(ioDispatcher) {
                runCatching {
                    val endpoint = addon.buildResourceUrl("subtitles/$encodedType/$encodedId.json")
                    val bodyText = executeGet(endpoint)
                    val root = json.parseToJsonElement(bodyText).jsonObject
                    parseSubtitlesArray(root["subtitles"] as? JsonArray, addon.name)
                }.getOrDefault(emptyList())
            }
        }.awaitAll().flatten().distinctBy { it.url }
    }

    private fun parseStreamOption(
        addon: StremioManifest,
        index: Int,
        element: JsonElement
    ): StreamOption? {
        val obj = element as? JsonObject ?: return null
        val directUrl = obj.str("url")
        val infoHash = obj.str("infoHash").lowercase()
        val ytId = obj.str("ytId")
        val externalUrl = obj.str("externalUrl").ifBlank { obj.str("androidUrl") }
        val fileIdx = obj["fileIdx"]?.jsonPrimitive?.intOrNull
        val sources = obj["sources"]?.asStringList().orEmpty()
            .mapNotNull { src ->
                if (src.startsWith("tracker:", ignoreCase = true)) {
                    src.substring("tracker:".length)
                } else if (src.startsWith("http", ignoreCase = true) || src.startsWith("udp://", ignoreCase = true)) {
                    src
                } else {
                    null
                }
            }

        val behaviorHints = obj["behaviorHints"] as? JsonObject
        val proxyRequestHeaders = ((behaviorHints?.get("proxyHeaders") as? JsonObject)
            ?.get("request") as? JsonObject)
            ?.entries
            ?.mapNotNull { (k, v) ->
                (v as? JsonPrimitive)?.contentOrNull?.let { value -> k to value }
            }
            ?.toMap()
            .orEmpty()
        val filename = behaviorHints?.str("filename").orEmpty()
        val videoSize = behaviorHints?.get("videoSize")?.jsonPrimitive?.longOrNull
        val bingeGroup = behaviorHints?.str("bingeGroup").orEmpty()
        val notWebReady = behaviorHints?.get("notWebReady")?.jsonPrimitive?.booleanOrNull == true
        val inlineSubtitles = parseSubtitlesArray(obj["subtitles"] as? JsonArray, addon.name)

        val rawName = obj.str("name").ifBlank { addon.name }
        val cleanTitle = rawName.lines()
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .joinToString(" • ")
            .ifBlank { addon.name }

        val rawDesc = obj.str("description").ifBlank { obj.str("title") }.ifBlank { filename }
        val sizeSuffix = if (videoSize != null && videoSize > 0L &&
            !rawDesc.contains("GB", ignoreCase = true) &&
            !rawDesc.contains("MB", ignoreCase = true)
        ) {
            formatFileSize(videoSize)
        } else {
            ""
        }
        val combinedDesc = listOf(rawDesc, sizeSuffix)
            .filter { it.isNotBlank() }
            .joinToString(" • ")

        val addonHash = addon.manifestUrl.hashCode().toUInt()

        return when {
            infoHash.isNotBlank() -> {
                val magnet = MagnetParser.buildMagnetUri(
                    infoHash = infoHash,
                    displayName = filename.ifBlank { rawDesc }.ifBlank { cleanTitle },
                    trackers = sources
                )
                StreamOption(
                    id = "${addon.id}_${addonHash}_torrent_${infoHash}_${fileIdx ?: -1}_$index",
                    title = cleanTitle,
                    description = combinedDesc.ifBlank { "BitTorrent P2P Stream ($infoHash)" },
                    kind = StreamKind.TORRENT,
                    url = magnet,
                    infoHash = infoHash,
                    fileIdx = fileIdx,
                    trackers = sources,
                    addonName = addon.name,
                    addonId = addon.id,
                    subtitles = inlineSubtitles,
                    bingeGroup = bingeGroup,
                    filename = filename,
                    videoSizeBytes = videoSize,
                    notWebReady = notWebReady
                )
            }
            directUrl.startsWith("magnet:", ignoreCase = true) -> {
                val parsed = MagnetParser.parse(directUrl)
                StreamOption(
                    id = "${addon.id}_${addonHash}_magnet_$index",
                    title = cleanTitle,
                    description = combinedDesc.ifBlank { parsed?.displayName ?: "Magnet Torrent Stream" },
                    kind = StreamKind.TORRENT,
                    url = directUrl,
                    infoHash = parsed?.infoHashHex.orEmpty(),
                    fileIdx = fileIdx,
                    trackers = (parsed?.trackers.orEmpty() + sources).distinct(),
                    addonName = addon.name,
                    addonId = addon.id,
                    subtitles = inlineSubtitles,
                    bingeGroup = bingeGroup,
                    filename = filename,
                    videoSizeBytes = videoSize,
                    notWebReady = notWebReady
                )
            }
            directUrl.isNotBlank() -> {
                StreamOption(
                    id = "${addon.id}_${addonHash}_direct_$index",
                    title = cleanTitle,
                    description = combinedDesc.ifBlank { directUrl },
                    kind = StreamKind.DIRECT_VIDEO,
                    url = directUrl,
                    addonName = addon.name,
                    addonId = addon.id,
                    requestHeaders = proxyRequestHeaders,
                    subtitles = inlineSubtitles,
                    bingeGroup = bingeGroup,
                    filename = filename,
                    videoSizeBytes = videoSize,
                    notWebReady = notWebReady
                )
            }
            ytId.isNotBlank() -> {
                val embedUrl = "https://www.youtube.com/embed/${encodePathPart(ytId)}?autoplay=1&playsinline=1&rel=0"
                StreamOption(
                    id = "${addon.id}_${addonHash}_yt_${ytId}_$index",
                    title = cleanTitle,
                    description = combinedDesc.ifBlank { "YouTube Video ($ytId)" },
                    kind = StreamKind.HTML_PAGE,
                    url = embedUrl,
                    addonName = addon.name,
                    addonId = addon.id,
                    subtitles = inlineSubtitles,
                    bingeGroup = bingeGroup,
                    isYoutube = true
                )
            }
            externalUrl.isNotBlank() -> {
                StreamOption(
                    id = "${addon.id}_${addonHash}_html_$index",
                    title = cleanTitle,
                    description = combinedDesc.ifBlank { "Open in HTML5 Web Player" },
                    kind = StreamKind.HTML_PAGE,
                    url = externalUrl,
                    addonName = addon.name,
                    addonId = addon.id,
                    requestHeaders = proxyRequestHeaders,
                    subtitles = inlineSubtitles,
                    bingeGroup = bingeGroup
                )
            }
            else -> null
        }
    }

    private fun parseSubtitlesArray(
        arr: JsonArray?,
        addonName: String
    ): List<StremioSubtitleTrack> {
        if (arr == null) return emptyList()
        return arr.mapIndexedNotNull { idx, elem ->
            val sObj = elem as? JsonObject ?: return@mapIndexedNotNull null
            val subUrl = sObj.str("url").ifBlank { return@mapIndexedNotNull null }
            val lang = sObj.str("lang").ifBlank { sObj.str("label") }.ifBlank { "sub" }
            val id = sObj.str("id").ifBlank { "${addonName}_sub_$idx" }
            StremioSubtitleTrack(id = id, url = subUrl, lang = lang)
        }
    }

    private fun parseResources(elem: JsonElement?, fallbackTypes: List<String>): List<StremioResourceDef> {
        val arr = elem as? JsonArray ?: return emptyList()
        return arr.mapNotNull { item ->
            when (item) {
                is JsonPrimitive -> item.contentOrNull?.let {
                    StremioResourceDef(name = it, types = fallbackTypes)
                }
                is JsonObject -> {
                    val resName = item.str("name")
                    if (resName.isBlank()) null else StremioResourceDef(
                        name = resName,
                        types = item["types"]?.asStringList().orEmpty().ifEmpty { fallbackTypes },
                        idPrefixes = item["idPrefixes"]?.asStringList().orEmpty()
                    )
                }
                else -> null
            }
        }
    }

    private fun parseCatalogs(elem: JsonElement?): List<StremioCatalogDef> {
        val arr = elem as? JsonArray ?: return emptyList()
        return arr.mapNotNull { item ->
            val obj = item as? JsonObject ?: return@mapNotNull null
            val type = obj.str("type")
            val id = obj.str("id")
            if (type.isBlank() || id.isBlank()) return@mapNotNull null
            val rawName = obj.str("name")
            val name = rawName.ifBlank {
                when (id.lowercase()) {
                    "top" -> "Popular ${type.replaceFirstChar { it.uppercase() }}"
                    "imdbrating" -> "Featured ${type.replaceFirstChar { it.uppercase() }}"
                    "year" -> "New ${type.replaceFirstChar { it.uppercase() }}"
                    else -> "${type.replaceFirstChar { it.uppercase() }} • $id"
                }
            }
            val extras = (obj["extra"] as? JsonArray).orEmpty()
            val extraSupported = obj["extraSupported"]?.asStringList().orEmpty()
            val extraRequired = obj["extraRequired"]?.asStringList().orEmpty()
            val catalogGenres = obj["genres"]?.asStringList().orEmpty()

            val supportsSearch = extras.any { extra ->
                (extra as? JsonObject)?.str("name").equals("search", ignoreCase = true)
            } || extraSupported.any { it.equals("search", ignoreCase = true) }

            val requiresSearch = extras.any { extra ->
                val eObj = extra as? JsonObject ?: return@any false
                eObj.str("name").equals("search", ignoreCase = true) &&
                    eObj["isRequired"]?.jsonPrimitive?.booleanOrNull == true
            } || extraRequired.any { it.equals("search", ignoreCase = true) }

            val extraOptionsByName = linkedMapOf<String, List<String>>()
            extras.forEach { extra ->
                val eObj = extra as? JsonObject ?: return@forEach
                val eName = eObj.str("name")
                val opts = eObj["options"]?.asStringList().orEmpty().filter { it.isNotBlank() }
                if (eName.isNotBlank() && opts.isNotEmpty()) {
                    extraOptionsByName[eName] = opts
                }
            }
            if ("genre" !in extraOptionsByName && catalogGenres.isNotEmpty()) {
                extraOptionsByName["genre"] = catalogGenres
            }

            val requiredOtherNames = linkedSetOf<String>()
            extras.forEach { extra ->
                val eObj = extra as? JsonObject ?: return@forEach
                val eName = eObj.str("name")
                val required = eObj["isRequired"]?.jsonPrimitive?.booleanOrNull == true
                if (required && eName.isNotBlank() && !eName.equals("search", ignoreCase = true)) {
                    requiredOtherNames.add(eName)
                }
            }
            extraRequired.forEach { reqName ->
                if (reqName.isNotBlank() && !reqName.equals("search", ignoreCase = true)) {
                    requiredOtherNames.add(reqName)
                }
            }

            val defaultExtraPairs = mutableListOf<String>()
            var missingRequiredValue = false
            for (reqName in requiredOtherNames) {
                val matchedKey = extraOptionsByName.keys.firstOrNull { it.equals(reqName, ignoreCase = true) }
                val firstOption = matchedKey?.let { extraOptionsByName[it]?.firstOrNull() }
                if (!firstOption.isNullOrBlank()) {
                    defaultExtraPairs.add("${encodePathPart(reqName)}=${encodePathPart(firstOption)}")
                } else {
                    missingRequiredValue = true
                    break
                }
            }

            if (missingRequiredValue) return@mapNotNull null

            StremioCatalogDef(
                type = type,
                id = id,
                name = name,
                supportsSearch = supportsSearch,
                isSearchOnly = requiresSearch,
                defaultExtraPath = defaultExtraPairs.joinToString("&")
            )
        }
    }

    private fun encodePathPart(raw: String): String =
        URLEncoder.encode(raw, "UTF-8").replace("+", "%20").replace("%3A", ":")

    private fun formatFileSize(bytes: Long): String {
        val gb = bytes / (1024.0 * 1024.0 * 1024.0)
        return if (gb >= 1.0) {
            String.format("%.2f GB", gb)
        } else {
            val mb = bytes / (1024.0 * 1024.0)
            String.format("%.1f MB", mb)
        }
    }

    private fun executeGet(url: String): String {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "CineDrop/1.0.0 (Android; Stremio-Compatible)")
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                error("HTTP ${response.code} from $url")
            }
            return response.body?.string().orEmpty()
        }
    }

    private fun JsonObject.str(key: String): String =
        (this[key] as? JsonPrimitive)?.contentOrNull.orEmpty()

    private fun JsonElement.asStringList(): List<String> =
        (this as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.orEmpty()
}
