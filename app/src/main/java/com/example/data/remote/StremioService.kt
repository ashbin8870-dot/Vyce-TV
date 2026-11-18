package com.example.data.remote

import com.example.data.model.MediaCategory
import com.example.data.model.MediaItemUi
import com.example.data.model.StreamKind
import com.example.data.model.StreamOption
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
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class StremioCatalogDef(
    val type: String,
    val id: String,
    val name: String,
    val supportsSearch: Boolean = false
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
    val catalogs: List<StremioCatalogDef>
) {
    fun supportsResource(resourceName: String, type: String? = null, itemId: String? = null): Boolean {
        val matching = resources.filter { it.name.equals(resourceName, ignoreCase = true) }
        if (matching.isEmpty()) return false
        return matching.any { res ->
            val typeOk = type == null ||
                res.types.isEmpty() ||
                res.types.any { it.equals(type, ignoreCase = true) } ||
                types.any { it.equals(type, ignoreCase = true) }
            val prefixOk = itemId == null ||
                res.idPrefixes.isEmpty() ||
                res.idPrefixes.any { itemId.startsWith(it) }
            typeOk && prefixOk
        }
    }
}

class StremioService(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    fun normalizeAddonUrls(rawUrl: String): Pair<String, String> {
        var clean = rawUrl.trim()
        if (clean.startsWith("stremio://", ignoreCase = true)) {
            clean = "https://" + clean.removePrefix("stremio://")
        } else if (!clean.startsWith("http://", ignoreCase = true) && !clean.startsWith("https://", ignoreCase = true)) {
            clean = "https://$clean"
        }
        val baseUrl = clean
            .removeSuffix("/")
            .removeSuffix("/manifest.json")
            .removeSuffix("/")
        val manifestUrl = "$baseUrl/manifest.json"
        return baseUrl to manifestUrl
    }

    suspend fun fetchManifest(rawUrl: String): Result<StremioManifest> = withContext(Dispatchers.IO) {
        runCatching {
            val (baseUrl, manifestUrl) = normalizeAddonUrls(rawUrl)
            val bodyText = executeGet(manifestUrl)
            val root = json.parseToJsonElement(bodyText).jsonObject

            val id = root.str("id").ifBlank { baseUrl.hashCode().toString() }
            val name = root.str("name").ifBlank { "Stremio Addon" }
            val version = root.str("version").ifBlank { "1.0.0" }
            val description = root.str("description")
            val logoUrl = root.str("logo")

            val types = root["types"]?.asStringList().orEmpty()
            val resources = parseResources(root["resources"], types)
            val catalogs = parseCatalogs(root["catalogs"])

            StremioManifest(
                id = id,
                name = name,
                version = version,
                description = description,
                logoUrl = logoUrl,
                baseUrl = baseUrl,
                manifestUrl = manifestUrl,
                types = types,
                resources = resources,
                catalogs = catalogs
            )
        }
    }

    suspend fun fetchCatalog(
        manifest: StremioManifest,
        catalog: StremioCatalogDef,
        searchQuery: String = ""
    ): Result<List<MediaItemUi>> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanQuery = searchQuery.trim()
            val url = if (cleanQuery.isNotBlank() && catalog.supportsSearch) {
                val encoded = URLEncoder.encode(cleanQuery, "UTF-8").replace("+", "%20")
                "${manifest.baseUrl}/catalog/${catalog.type}/${catalog.id}/search=$encoded.json"
            } else {
                "${manifest.baseUrl}/catalog/${catalog.type}/${catalog.id}.json"
            }

            val bodyText = executeGet(url)
            val root = json.parseToJsonElement(bodyText).jsonObject
            val metas = root["metas"]?.jsonArray.orEmpty()

            metas.mapNotNull { elem ->
                val obj = elem as? JsonObject ?: return@mapNotNull null
                val metaId = obj.str("id").ifBlank { return@mapNotNull null }
                val title = obj.str("name").ifBlank { return@mapNotNull null }
                val metaType = obj.str("type").ifBlank { catalog.type }
                val poster = obj.str("poster")
                val bg = obj.str("background").ifBlank { poster }
                val releaseInfo = obj.str("releaseInfo").ifBlank { obj.str("year") }
                val rating = obj.str("imdbRating")
                val genres = obj["genres"]?.asStringList().orEmpty()
                val description = obj.str("description")
                    .ifBlank { "${manifest.name} • ${catalog.name}" }
                val runtime = obj.str("runtime")

                val category = when (metaType.lowercase()) {
                    "series" -> MediaCategory.SERIES
                    "tv", "channel" -> MediaCategory.LIVE_TV
                    else -> MediaCategory.MOVIE
                }

                MediaItemUi(
                    id = "stremio_${manifest.id}_${metaType}_$metaId",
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
                    imdbId = metaId,
                    stremioType = metaType
                )
            }
        }
    }

    suspend fun fetchStreamsForMedia(
        addons: List<StremioManifest>,
        item: MediaItemUi
    ): List<StreamOption> = coroutineScope {
        val targetId = item.imdbId.ifBlank { item.id }
        val type = item.stremioType.ifBlank {
            if (item.category == MediaCategory.SERIES) "series" else "movie"
        }
        val queryId = if (type == "series" && !targetId.contains(":")) {
            "$targetId:1:1"
        } else {
            targetId
        }

        val compatibleAddons = addons.filter { it.supportsResource("stream", type, targetId) }
        compatibleAddons.map { addon ->
            async(Dispatchers.IO) {
                runCatching {
                    val encodedId = URLEncoder.encode(queryId, "UTF-8").replace("+", "%20")
                    val endpoint = "${addon.baseUrl}/stream/$type/$encodedId.json"
                    val bodyText = executeGet(endpoint)
                    val root = json.parseToJsonElement(bodyText).jsonObject
                    val streams = root["streams"]?.jsonArray.orEmpty()
                    streams.mapIndexedNotNull { idx, element ->
                        parseStreamOption(addon, idx, element)
                    }
                }.getOrDefault(emptyList())
            }
        }.awaitAll().flatten()
    }

    private fun parseStreamOption(
        addon: StremioManifest,
        index: Int,
        element: JsonElement
    ): StreamOption? {
        val obj = element as? JsonObject ?: return null
        val directUrl = obj.str("url")
        val infoHash = obj.str("infoHash").lowercase()
        val externalUrl = obj.str("externalUrl")
        val fileIdx = obj["fileIdx"]?.jsonPrimitive?.intOrNull
        val sources = obj["sources"]?.asStringList().orEmpty()
            .mapNotNull { src ->
                if (src.startsWith("tracker:", ignoreCase = true)) {
                    src.removePrefix("tracker:")
                } else if (src.startsWith("http", ignoreCase = true) || src.startsWith("udp://", ignoreCase = true)) {
                    src
                } else {
                    null
                }
            }

        val name = obj.str("name").ifBlank { addon.name }
        val title = obj.str("title").ifBlank { obj.str("description") }

        return when {
            infoHash.isNotBlank() -> {
                val magnet = MagnetParser.buildMagnetUri(
                    infoHash = infoHash,
                    displayName = title.ifBlank { name },
                    trackers = sources
                )
                StreamOption(
                    id = "${addon.id}_torrent_${infoHash}_$index",
                    title = name,
                    description = title.ifBlank { "BitTorrent P2P Stream ($infoHash)" },
                    kind = StreamKind.TORRENT,
                    url = magnet,
                    infoHash = infoHash,
                    fileIdx = fileIdx,
                    trackers = sources,
                    addonName = addon.name
                )
            }
            directUrl.startsWith("magnet:", ignoreCase = true) -> {
                val parsed = MagnetParser.parse(directUrl)
                StreamOption(
                    id = "${addon.id}_magnet_$index",
                    title = name,
                    description = title.ifBlank { parsed?.displayName ?: "Magnet Torrent Stream" },
                    kind = StreamKind.TORRENT,
                    url = directUrl,
                    infoHash = parsed?.infoHashHex.orEmpty(),
                    fileIdx = fileIdx,
                    trackers = parsed?.trackers.orEmpty() + sources,
                    addonName = addon.name
                )
            }
            directUrl.isNotBlank() -> {
                StreamOption(
                    id = "${addon.id}_direct_$index",
                    title = name,
                    description = title.ifBlank { directUrl },
                    kind = StreamKind.DIRECT_VIDEO,
                    url = directUrl,
                    addonName = addon.name
                )
            }
            externalUrl.isNotBlank() -> {
                StreamOption(
                    id = "${addon.id}_html_$index",
                    title = name,
                    description = title.ifBlank { "Open in HTML5 Web Player" },
                    kind = StreamKind.HTML_PAGE,
                    url = externalUrl,
                    addonName = addon.name
                )
            }
            else -> null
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
            val name = obj.str("name").ifBlank { "$type • $id" }
            val extras = (obj["extra"] as? JsonArray).orEmpty()
            val supportsSearch = extras.any { extra ->
                (extra as? JsonObject)?.str("name").equals("search", ignoreCase = true)
            } || obj["extraSupported"]?.asStringList()?.any { it.equals("search", ignoreCase = true) } == true

            val requiresOtherExtra = extras.any { extra ->
                val eObj = extra as? JsonObject ?: return@any false
                val eName = eObj.str("name")
                val required = eObj["isRequired"]?.jsonPrimitive?.booleanOrNull == true
                required && !eName.equals("search", ignoreCase = true)
            }
            if (requiresOtherExtra) return@mapNotNull null

            StremioCatalogDef(
                type = type,
                id = id,
                name = name,
                supportsSearch = supportsSearch
            )
        }
    }

    private fun executeGet(url: String): String {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "VyseTV/1.0 (Android; Stremio-Compatible)")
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
