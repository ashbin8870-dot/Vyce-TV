package com.cinedrop.app.data.remote

import com.cinedrop.app.data.model.M3uChannel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

class M3uParser(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()
) {
    suspend fun fetchAndParse(url: String, sourceName: String): Result<List<M3uChannel>> =
        withContext(Dispatchers.IO) {
            try {
                val request = Request.Builder().url(url.trim()).build()
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        return@withContext Result.failure(IllegalStateException("M3U fetch HTTP ${response.code}"))
                    }
                    val text = response.body?.string().orEmpty()
                    val parsed = parseContent(text, sourceName)
                    if (parsed.isEmpty()) {
                        Result.failure(IllegalStateException("No playable channels found in M3U playlist"))
                    } else {
                        Result.success(parsed)
                    }
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    fun parseContent(rawContent: String, sourceName: String): List<M3uChannel> {
        val lines = rawContent.lines()
        val channels = mutableListOf<M3uChannel>()
        var pendingName: String? = null
        var pendingLogo = ""
        var pendingGroup = "Imported"

        val logoRegex = Regex("""tvg-logo="([^"]*)"""")
        val groupRegex = Regex("""group-title="([^"]*)"""")

        for (rawLine in lines) {
            val line = rawLine.trim()
            if (line.isBlank()) continue
            if (line.startsWith("#EXTINF", ignoreCase = true)) {
                pendingLogo = logoRegex.find(line)?.groupValues?.getOrNull(1).orEmpty()
                pendingGroup = groupRegex.find(line)?.groupValues?.getOrNull(1)
                    ?.takeIf { it.isNotBlank() } ?: "Imported"
                pendingName = line.substringAfterLast(",", "").trim()
                    .ifBlank { "Channel ${channels.size + 1}" }
            } else if (!line.startsWith("#")) {
                if (line.startsWith("http://", ignoreCase = true) ||
                    line.startsWith("https://", ignoreCase = true)
                ) {
                    val safeName = pendingName ?: "Stream ${channels.size + 1}"
                    val id = "m3u_${(sourceName + "_" + safeName + "_" + channels.size).hashCode().toUInt()}"
                    channels.add(
                        M3uChannel(
                            id = id,
                            name = safeName,
                            streamUrl = line,
                            logoUrl = pendingLogo,
                            group = pendingGroup,
                            sourceName = sourceName
                        )
                    )
                    if (channels.size >= 150) break
                }
                pendingName = null
                pendingLogo = ""
                pendingGroup = "Imported"
            }
        }
        return channels
    }
}
