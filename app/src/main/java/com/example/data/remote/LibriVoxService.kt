package com.example.data.remote

import com.example.data.model.AudioChapter
import com.example.data.model.MediaCategory
import com.example.data.model.MediaItemUi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import java.util.regex.Pattern

class LibriVoxService(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()
) {
    suspend fun fetchPublicAudiobooks(query: String = ""): Result<List<MediaItemUi>> =
        withContext(Dispatchers.IO) {
            try {
                val url = if (query.isBlank()) {
                    "https://librivox.org/api/feed/audiobooks/?format=json&limit=12&extended=1"
                } else {
                    "https://librivox.org/api/feed/audiobooks/?title=^${java.net.URLEncoder.encode(query.trim(), "UTF-8")}&format=json&limit=12&extended=1"
                }

                val request = Request.Builder()
                    .url(url)
                    .header("Accept", "application/json")
                    .build()

                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        return@withContext Result.failure(IllegalStateException("LibriVox HTTP ${response.code}"))
                    }
                    val body = response.body?.string().orEmpty()
                    val booksObj = JSONObject(body).opt("books")
                    val items = mutableListOf<MediaItemUi>()

                    fun parseBook(book: JSONObject) {
                        val id = book.optString("id")
                        val title = book.optString("title").trim()
                        if (title.isBlank()) return
                        val rawDesc = book.optString("description", "")
                            .replace(Regex("<[^>]*>"), "")
                            .trim()
                        val totalTime = book.optString("totaltime", "")
                        val authorsArr = book.optJSONArray("authors")
                        val authorName = if (authorsArr != null && authorsArr.length() > 0) {
                            val a = authorsArr.optJSONObject(0)
                            listOf(a?.optString("first_name").orEmpty(), a?.optString("last_name").orEmpty())
                                .filter { it.isNotBlank() }
                                .joinToString(" ")
                        } else "Public Domain"

                        val sectionsArr = book.optJSONArray("sections")
                        val chapters = mutableListOf<AudioChapter>()
                        if (sectionsArr != null) {
                            for (s in 0 until minOf(sectionsArr.length(), 20)) {
                                val sec = sectionsArr.optJSONObject(s) ?: continue
                                val listenUrl = sec.optString("listen_url", "")
                                if (listenUrl.startsWith("http")) {
                                    chapters.add(
                                        AudioChapter(
                                            title = sec.optString("title", "Chapter ${s + 1}").ifBlank { "Chapter ${s + 1}" },
                                            streamUrl = listenUrl.replace("http://", "https://"),
                                            durationLabel = sec.optString("playtime", "")
                                        )
                                    )
                                }
                            }
                        }

                        val iaUrl = book.optString("url_iarchive", "")
                        val archiveId = iaUrl.substringAfter("/details/", "").substringBefore("/").trim()
                        val coverUrl = if (archiveId.isNotBlank()) {
                            "https://archive.org/services/img/$archiveId"
                        } else {
                            ""
                        }

                        val firstStream = chapters.firstOrNull()?.streamUrl.orEmpty()
                        items.add(
                            MediaItemUi(
                                id = "audiobook_$id",
                                title = title,
                                subtitle = authorName.ifBlank { "LibriVox" },
                                description = rawDesc.ifBlank { "Public domain audiobook recorded by LibriVox volunteers." },
                                category = MediaCategory.AUDIOBOOK,
                                posterUrl = coverUrl,
                                bannerUrl = coverUrl,
                                streamUrl = firstStream,
                                year = book.optString("copyright_year", ""),
                                rating = "Free",
                                durationLabel = totalTime.ifBlank { "${chapters.size} tracks" },
                                genres = listOf("Audiobook", "Public Domain"),
                                sourceLabel = "LibriVox",
                                chapters = chapters
                            )
                        )
                    }

                    when (booksObj) {
                        is org.json.JSONArray -> {
                            for (i in 0 until booksObj.length()) {
                                booksObj.optJSONObject(i)?.let { parseBook(it) }
                            }
                        }
                        is JSONObject -> {
                            val keys = booksObj.keys()
                            while (keys.hasNext()) {
                                val key = keys.next()
                                booksObj.optJSONObject(key)?.let { parseBook(it) }
                            }
                        }
                    }

                    Result.success(items)
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun fetchChaptersFromRss(rssUrl: String): List<AudioChapter> = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder().url(rssUrl).build()
            client.newCall(request).execute().use { response ->
                val xml = response.body?.string().orEmpty()
                val matcher = Pattern.compile("<enclosure[^>]+url=\"([^\"]+)\"").matcher(xml)
                val list = mutableListOf<AudioChapter>()
                var idx = 1
                while (matcher.find() && idx <= 25) {
                    val url = matcher.group(1)?.replace("http://", "https://").orEmpty()
                    if (url.isNotBlank()) {
                        list.add(AudioChapter("Chapter $idx", url))
                        idx++
                    }
                }
                list
            }
        } catch (_: Exception) {
            emptyList()
        }
    }
}
