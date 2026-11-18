package com.example.data.remote

import com.example.data.model.MediaCategory
import com.example.data.model.MediaItemUi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class AniListService(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()
) {
    suspend fun fetchTrendingAnime(searchQuery: String = ""): Result<List<MediaItemUi>> =
        withContext(Dispatchers.IO) {
            try {
                val query = if (searchQuery.isBlank()) {
                    """
                    query {
                      Page(page: 1, perPage: 16) {
                        media(type: ANIME, sort: TRENDING_DESC, isAdult: false) {
                          id
                          title { romaji english }
                          description(asHtml: false)
                          seasonYear
                          averageScore
                          episodes
                          genres
                          coverImage { extraLarge large }
                          bannerImage
                          trailer { id site }
                        }
                      }
                    }
                    """.trimIndent()
                } else {
                    """
                    query (${'$'}search: String) {
                      Page(page: 1, perPage: 16) {
                        media(type: ANIME, search: ${'$'}search, sort: POPULARITY_DESC, isAdult: false) {
                          id
                          title { romaji english }
                          description(asHtml: false)
                          seasonYear
                          averageScore
                          episodes
                          genres
                          coverImage { extraLarge large }
                          bannerImage
                          trailer { id site }
                        }
                      }
                    }
                    """.trimIndent()
                }

                val payloadJson = JSONObject().apply {
                    put("query", query)
                    if (searchQuery.isNotBlank()) {
                        put("variables", JSONObject().apply { put("search", searchQuery.trim()) })
                    }
                }

                val request = Request.Builder()
                    .url("https://graphql.anilist.co")
                    .post(payloadJson.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                    .header("Accept", "application/json")
                    .build()

                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        return@withContext Result.failure(IllegalStateException("AniList HTTP ${response.code}"))
                    }
                    val body = response.body?.string().orEmpty()
                    val root = JSONObject(body)
                    val mediaArray = root.optJSONObject("data")
                        ?.optJSONObject("Page")
                        ?.optJSONArray("media")
                        ?: return@withContext Result.success(emptyList())

                    val items = buildList {
                        for (i in 0 until mediaArray.length()) {
                            val item = mediaArray.optJSONObject(i) ?: continue
                            val id = item.optInt("id")
                            val titleObj = item.optJSONObject("title")
                            val english = titleObj?.optString("english").orEmpty().takeIf { it != "null" && it.isNotBlank() }
                            val romaji = titleObj?.optString("romaji").orEmpty().takeIf { it != "null" && it.isNotBlank() }
                            val title = english ?: romaji ?: "Anime #$id"
                            val rawDesc = item.optString("description", "")
                                .replace(Regex("<[^>]*>"), "")
                                .replace("&quot;", "\"")
                                .replace("&amp;", "&")
                                .trim()
                            val coverObj = item.optJSONObject("coverImage")
                            val poster = coverObj?.optString("extraLarge").orEmpty()
                                .ifBlank { coverObj?.optString("large").orEmpty() }
                            val banner = item.optString("bannerImage", "")
                                .takeIf { it != "null" && it.isNotBlank() }
                                ?: poster
                            val year = item.optInt("seasonYear", 0).takeIf { it > 0 }?.toString().orEmpty()
                            val score = item.optInt("averageScore", 0)
                            val rating = if (score > 0) String.format("%.1f", score / 10.0) else ""
                            val episodes = item.optInt("episodes", 0)
                            val epLabel = if (episodes > 0) "$episodes eps" else "Ongoing"
                            val genresArr = item.optJSONArray("genres")
                            val genres = buildList {
                                if (genresArr != null) {
                                    for (g in 0 until minOf(genresArr.length(), 4)) {
                                        add(genresArr.optString(g))
                                    }
                                }
                            }
                            add(
                                MediaItemUi(
                                    id = "anime_$id",
                                    title = title,
                                    subtitle = listOfNotNull(
                                        genres.firstOrNull(),
                                        epLabel
                                    ).joinToString(" • "),
                                    description = rawDesc.ifBlank { "Discover trending anime series on AniList." },
                                    category = MediaCategory.ANIME,
                                    posterUrl = poster,
                                    bannerUrl = banner,
                                    streamUrl = "",
                                    year = year,
                                    rating = rating,
                                    durationLabel = epLabel,
                                    genres = genres,
                                    sourceLabel = "AniList Live Catalog"
                                )
                            )
                        }
                    }
                    Result.success(items)
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
}
