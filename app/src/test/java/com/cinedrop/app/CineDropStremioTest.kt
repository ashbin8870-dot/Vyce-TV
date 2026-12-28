package com.cinedrop.app

import com.cinedrop.app.data.model.MediaCategory
import com.cinedrop.app.data.model.MediaItemUi
import com.cinedrop.app.data.model.StreamKind
import com.cinedrop.app.data.model.UiState
import com.cinedrop.app.data.remote.InMemoryCineDropStore
import com.cinedrop.app.data.remote.StremioService
import com.cinedrop.app.data.remote.TorrentFileParser
import com.cinedrop.app.data.remote.WatchNowBehavior
import com.cinedrop.app.ui.viewmodel.VyseViewModel
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import java.net.InetSocketAddress
import java.security.MessageDigest

@OptIn(ExperimentalCoroutinesApi::class)
class CineDropStremioTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var server: HttpServer
    private var baseUrl: String = ""

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val port = server.address.port
        baseUrl = "http://127.0.0.1:$port"

        // Addon 1: Catalog + Meta (Series with 2 seasons)
        server.createContext("/catalogaddon/manifest.json") { ex ->
            val body = """
                {
                  "id": "org.test.catalog",
                  "name": "CineCatalog",
                  "version": "1.2.0",
                  "description": "Catalog and series metadata addon",
                  "types": ["movie", "series"],
                  "idPrefixes": ["tt"],
                  "resources": ["catalog", "meta"],
                  "catalogs": [
                    {"type": "series", "id": "featured", "name": "Featured Series", "extra": [{"name": "search"}]}
                  ]
                }
            """.trimIndent()
            ex.respondJson(200, body)
        }
        server.createContext("/catalogaddon/catalog/series/featured.json") { ex ->
            val body = """
                {
                  "metas": [
                    {
                      "id": "tt0903747",
                      "type": "series",
                      "name": "Breaking Bad",
                      "releaseInfo": "2008-2013",
                      "imdbRating": "9.5",
                      "genres": ["Crime", "Drama"]
                    }
                  ]
                }
            """.trimIndent()
            ex.respondJson(200, body)
        }
        server.createContext("/catalogaddon/meta/series/tt0903747.json") { ex ->
            val body = """
                {
                  "meta": {
                    "id": "tt0903747",
                    "type": "series",
                    "name": "Breaking Bad",
                    "description": "High school chemistry teacher...",
                    "videos": [
                      {"id": "tt0903747:1:1", "title": "Pilot", "season": 1, "episode": 1, "released": "2008-01-20"},
                      {"id": "tt0903747:2:5", "title": "Breakage", "season": 2, "episode": 5, "released": "2009-04-05"}
                    ]
                  }
                }
            """.trimIndent()
            ex.respondJson(200, body)
        }

        // Addon 2: Direct HTTP stream with proxyHeaders, inline subtitles, and ytId (Variant A)
        server.createContext("/httpaddon/cfg1/manifest.json") { ex ->
            val body = """
                {
                  "id": "org.test.multiconfig",
                  "name": "DirectStream A",
                  "version": "2.0.0",
                  "types": ["movie", "series"],
                  "resources": [{"name": "stream", "types": ["movie", "series"], "idPrefixes": ["tt"]}],
                  "catalogs": [],
                  "behaviorHints": {"configurable": true}
                }
            """.trimIndent()
            ex.respondJson(200, body)
        }
        server.createContext("/httpaddon/cfg1/stream/series/tt0903747:2:5.json") { ex ->
            val body = """
                {
                  "streams": [
                    {
                      "name": "DirectA\n1080p",
                      "description": "WEB-DL x264",
                      "url": "https://cdn.example.com/bb_s2e5.mp4",
                      "behaviorHints": {
                        "videoSize": 1073741824,
                        "proxyHeaders": {
                          "request": {
                            "Referer": "https://player.example.com/",
                            "User-Agent": "CustomAgent/2.0"
                          }
                        }
                      },
                      "subtitles": [
                        {"id": "inline_en", "url": "https://subs.example.com/bb_en.vtt", "lang": "eng"}
                      ]
                    },
                    {
                      "name": "YouTube Trailer",
                      "ytId": "HhesaQXLuRY"
                    }
                  ]
                }
            """.trimIndent()
            ex.respondJson(200, body)
        }

        // Addon 3: Same manifest.id as Addon 2, DIFFERENT config URL (Variant B - Torrent + External)
        server.createContext("/httpaddon/cfg2/manifest.json") { ex ->
            val body = """
                {
                  "id": "org.test.multiconfig",
                  "name": "TorrentStream B",
                  "version": "2.0.0",
                  "types": ["series"],
                  "resources": ["stream"],
                  "idPrefixes": ["tt"],
                  "catalogs": []
                }
            """.trimIndent()
            ex.respondJson(200, body)
        }
        server.createContext("/httpaddon/cfg2/stream/series/tt0903747:2:5.json") { ex ->
            val body = """
                {
                  "streams": [
                    {
                      "name": "TorrentB\n4K HDR",
                      "title": "S02E05.2160p.mkv",
                      "infoHash": "08ada5a7a6183aae1e09d831df6748d566095a10",
                      "fileIdx": 2,
                      "sources": ["tracker:udp://tracker.opentrackr.org:1337/announce"]
                    },
                    {
                      "name": "Web Mirror",
                      "externalUrl": "https://watch.example.com/bb/2/5"
                    }
                  ]
                }
            """.trimIndent()
            ex.respondJson(200, body)
        }

        // Addon 4: Subtitles addon
        server.createContext("/subsaddon/manifest.json") { ex ->
            val body = """
                {
                  "id": "org.test.subs",
                  "name": "TestSubs",
                  "version": "1.0.0",
                  "types": ["movie", "series"],
                  "resources": ["subtitles"],
                  "idPrefixes": ["tt"],
                  "catalogs": []
                }
            """.trimIndent()
            ex.respondJson(200, body)
        }
        server.createContext("/subsaddon/subtitles/series/tt0903747:2:5.json") { ex ->
            val body = """
                {
                  "subtitles": [
                    {"id": "sub_es", "url": "https://subs.example.com/bb_es.srt", "lang": "spa"}
                  ]
                }
            """.trimIndent()
            ex.respondJson(200, body)
        }

        // Addon 5: Broken stream addon to ensure error isolation
        server.createContext("/brokenaddon/manifest.json") { ex ->
            val body = """
                {
                  "id": "org.test.broken",
                  "name": "BrokenAddon",
                  "version": "1.0.0",
                  "types": ["series"],
                  "resources": ["stream"],
                  "catalogs": []
                }
            """.trimIndent()
            ex.respondJson(200, body)
        }
        server.createContext("/brokenaddon/stream/series/tt0903747:2:5.json") { ex ->
            ex.respondJson(500, """{"error":"upstream failed"}""")
        }

        server.start()
    }

    @After
    fun tearDown() {
        server.stop(0)
        Dispatchers.resetMain()
    }

    @Test
    fun normalizeAndExtractImportUrls_handlesStremioLinksQueriesConfigureAndJson() {
        val service = StremioService()

        // Case-insensitive stremio:// + query preservation
        val (b1, m1) = service.normalizeAddonUrls("STREMIO://addon.example.com/cfg/manifest.json?token=xyz")
        assertEquals("https://addon.example.com/cfg", b1)
        assertEquals("https://addon.example.com/cfg/manifest.json?token=xyz", m1)

        // /configure page URL stripping
        val (b2, m2) = service.normalizeAddonUrls("https://torrentio.strem.fun/providers=yts,eztv/configure")
        assertEquals("https://torrentio.strem.fun/providers=yts,eztv", b2)
        assertEquals("https://torrentio.strem.fun/providers=yts,eztv/manifest.json", m2)

        // Multi-line URLs keeping commas inside provider paths intact
        val multi = service.extractAddonImportUrls(
            """
            https://torrentio.strem.fun/providers=yts,eztv/manifest.json
            stremio://v3-cinemeta.strem.io/manifest.json
            """.trimIndent()
        )
        assertEquals(
            listOf(
                "https://torrentio.strem.fun/providers=yts,eztv/manifest.json",
                "https://v3-cinemeta.strem.io/manifest.json"
            ),
            multi
        )

        // Stremio exported addons.json format
        val jsonExport = """
            [
              {"transportUrl": "https://v3-cinemeta.strem.io/manifest.json", "manifest": {"id": "com.linvo.cinemeta"}},
              {"transportUrl": "https://caching.stremio.net/publicdomainmovies.now.sh/manifest.json", "manifest": {"id": "org.stremio.pubdomainmovies"}}
            ]
        """.trimIndent()
        val fromJson = service.extractAddonImportUrls(jsonExport)
        assertEquals(2, fromJson.size)
        assertEquals("https://caching.stremio.net/publicdomainmovies.now.sh/manifest.json", fromJson[1])
    }

    @Test
    fun multiAddonResolution_fetchesCatalogMetaEpisodesStreamsAndSubtitlesFromDifferentAddons() = runTest {
        val service = StremioService()

        val catAddon = service.fetchManifest("$baseUrl/catalogaddon/manifest.json").getOrThrow()
        val streamAddonA = service.fetchManifest("$baseUrl/httpaddon/cfg1/manifest.json").getOrThrow()
        val streamAddonB = service.fetchManifest("$baseUrl/httpaddon/cfg2/manifest.json").getOrThrow()
        val subsAddon = service.fetchManifest("$baseUrl/subsaddon/manifest.json").getOrThrow()
        val brokenAddon = service.fetchManifest("$baseUrl/brokenaddon/manifest.json").getOrThrow()

        assertTrue(streamAddonA.configurable)
        val allAddons = listOf(catAddon, streamAddonA, streamAddonB, subsAddon, brokenAddon)

        // 1. Fetch catalog
        val catalogItems = service.fetchCatalog(catAddon, catAddon.catalogs.first()).getOrThrow()
        assertEquals(1, catalogItems.size)
        val seriesItem = catalogItems.first()
        assertEquals("Breaking Bad", seriesItem.title)
        assertEquals(MediaCategory.SERIES, seriesItem.category)
        assertEquals("tt0903747", seriesItem.imdbId)

        // 2. Fetch meta with seasons/episodes
        val meta = service.fetchMeta(allAddons, seriesItem).getOrThrow()
        assertNotNull(meta)
        assertEquals(2, meta!!.videos.size)
        assertEquals("tt0903747:2:5", meta.videos[1].id)

        // 3. Query streams across all enabled stream addons for S2E5
        val resolution = service.fetchStreamsDetailed(allAddons, seriesItem, episodeIdOverride = "tt0903747:2:5")
        assertEquals(3, resolution.addonResults.size) // DirectStream A, TorrentStream B, BrokenAddon
        assertEquals(4, resolution.streams.size)

        val directStream = resolution.streams.first { it.addonName == "DirectStream A" && it.kind == StreamKind.DIRECT_VIDEO }
        assertEquals("https://cdn.example.com/bb_s2e5.mp4", directStream.url)
        assertEquals("DirectA • 1080p", directStream.title)
        assertEquals("https://player.example.com/", directStream.requestHeaders["Referer"])
        assertEquals("CustomAgent/2.0", directStream.requestHeaders["User-Agent"])
        assertEquals(1073741824L, directStream.videoSizeBytes)
        assertEquals(1, directStream.subtitles.size)

        val ytStream = resolution.streams.first { it.isYoutube }
        assertEquals(StreamKind.HTML_PAGE, ytStream.kind)
        assertTrue(ytStream.url.contains("youtube.com/embed/HhesaQXLuRY"))

        val torrentStream = resolution.streams.first { it.addonName == "TorrentStream B" && it.kind == StreamKind.TORRENT }
        assertEquals("08ada5a7a6183aae1e09d831df6748d566095a10", torrentStream.infoHash)
        assertEquals(2, torrentStream.fileIdx)

        val brokenResult = resolution.addonResults.first { it.addonName == "BrokenAddon" }
        assertNotNull(brokenResult.errorMessage)
        assertTrue(brokenResult.streams.isEmpty())

        // 4. Query subtitle addon
        val subs = service.fetchSubtitlesForMedia(allAddons, seriesItem, episodeIdOverride = "tt0903747:2:5")
        assertEquals(1, subs.size)
        assertEquals("spa", subs.first().lang)
    }

    @Test
    fun viewModel_importsDistinctConfiguredVariantsTogglesReordersAndRestoresBackup() = runTest {
        val store = InMemoryCineDropStore()
        store.markDefaultsSeeded() // Avoid external network call to Cinemeta in unit test
        val vm = VyseViewModel(
            repository = null,
            currentUserId = "local_test",
            stremioService = StremioService(ioDispatcher = testDispatcher),
            localStore = store
        )
        advanceUntilIdle()

        // Import multiple addons from a multi-line payload (including 2 variants sharing manifest.id)
        vm.importStremioAddons(
            """
            $baseUrl/catalogaddon/manifest.json
            $baseUrl/httpaddon/cfg1/manifest.json
            $baseUrl/httpaddon/cfg2/manifest.json
            $baseUrl/subsaddon/manifest.json
            """.trimIndent()
        )
        advanceUntilIdle()

        assertEquals(4, vm.installedAddons.value.size)
        assertEquals(4, vm.stremioAddons.value.size)

        // Catalog shelf is populated from CineCatalog
        assertEquals(1, vm.stremioCatalogShelves.value.size)
        assertEquals("CineCatalog", vm.stremioCatalogShelves.value.first().addonName)

        // Disable TorrentStream B and verify active manifest list updates
        vm.toggleStremioAddon("$baseUrl/httpaddon/cfg2/manifest.json", enabled = false)
        advanceUntilIdle()
        assertEquals(3, vm.stremioAddons.value.size)

        // Re-enable and reorder DirectStream A up
        vm.toggleStremioAddon("$baseUrl/httpaddon/cfg2/manifest.json", enabled = true)
        vm.moveStremioAddon("$baseUrl/httpaddon/cfg1/manifest.json", -1)
        advanceUntilIdle()
        assertEquals("DirectStream A", vm.installedAddons.value.first().name)

        // Favorites, Watchlist, and WatchProgress local-first persistence
        val media = MediaItemUi(
            id = "stremio_1_series_tt0903747",
            title = "Breaking Bad",
            subtitle = "CineCatalog • 2008-2013",
            description = "Test",
            category = MediaCategory.SERIES,
            posterUrl = "",
            imdbId = "tt0903747",
            stremioType = "series"
        )
        vm.toggleFavorite(media, currentlyFavorite = false)
        vm.toggleWatchlist(media, currentlySaved = false)
        assertEquals(1, (vm.favoritesState.value as UiState.Success).data.size)
        assertEquals(1, (vm.watchlistState.value as UiState.Success).data.size)

        // Open detail & pick S2E5, then verify PlaybackRequest carries headers + subtitles
        vm.openDetail(media)
        advanceUntilIdle()
        val meta = (vm.detailMetaState.value as UiState.Success).data!!
        vm.selectDetailEpisode(meta.videos[1])
        advanceUntilIdle()

        val streams = (vm.detailStreamsState.value as UiState.Success).data
        val directOption = streams.first { it.addonName == "DirectStream A" && it.kind == StreamKind.DIRECT_VIDEO }
        vm.playStreamOption(media, directOption, forceExternal = false)

        val playback = vm.playbackRequest.value
        assertNotNull(playback)
        assertEquals("Breaking Bad (S2E5)", playback!!.title)
        assertEquals("https://cdn.example.com/bb_s2e5.mp4", playback.streamUrl)
        assertEquals("CustomAgent/2.0", playback.httpHeaders["User-Agent"])
        assertEquals(2, playback.subtitles.size) // inline eng + TestSubs spa

        // External player launch
        vm.setPreferExternalPlayer(true)
        vm.playStreamOption(media, directOption, forceExternal = false)
        val ext = vm.externalLaunchRequest.value
        assertNotNull(ext)
        assertEquals("https://cdn.example.com/bb_s2e5.mp4", ext!!.url)
        vm.clearExternalLaunchRequest()

        // Local backup export & restore
        val backupJson = vm.exportBackupJson()
        vm.removeStremioAddon("$baseUrl/httpaddon/cfg2/manifest.json")
        vm.toggleFavorite(media, currentlyFavorite = true)
        advanceUntilIdle()
        assertEquals(3, vm.installedAddons.value.size)
        assertTrue((vm.favoritesState.value as UiState.Success).data.isEmpty())

        vm.restoreBackupJson(backupJson)
        advanceUntilIdle()
        assertEquals(4, vm.installedAddons.value.size)
        assertEquals(1, (vm.favoritesState.value as UiState.Success).data.size)
        assertTrue(vm.settings.value.preferExternalPlayer)
    }

    @Test
    fun resolveQueryId_handlesPrefixesWithoutBreakingEpisodeIds() {
        val service = StremioService()
        assertEquals("tt0903747:1:1", service.resolveQueryId("series", "tt0903747", null))
        assertEquals("tt0903747:2:5", service.resolveQueryId("series", "tt0903747:2:5", null))
        assertEquals("kitsu:123:1", service.resolveQueryId("series", "kitsu:123", null))
        assertEquals("kitsu:123:7", service.resolveQueryId("series", "kitsu:123", "kitsu:123:7"))
        assertEquals("tt0111161", service.resolveQueryId("movie", "tt0111161", null))
        assertEquals("yt_id:UCxyz", service.resolveQueryId("channel", "yt_id:UCxyz", null))
        assertEquals("yt_id:UCxyz:dQw4w9WgXcQ", service.resolveQueryId("series", "yt_id:UCxyz:dQw4w9WgXcQ", null))
    }

    @Test
    fun stremioCatalog_preservesRequiredExtraOptionsAndLoadsMoreThanFourShelves() = runTest {
        server.createContext("/multicatalog/manifest.json") { ex ->
            val body = """
                {
                  "id": "org.test.multicatalog",
                  "name": "MegaCatalog",
                  "version": "1.0.0",
                  "description": "5 catalogs including required extra options and channel",
                  "types": ["movie", "series", "channel"],
                  "resources": ["catalog"],
                  "catalogs": [
                    {
                      "type": "movie",
                      "id": "year",
                      "name": "New Releases",
                      "extraRequired": ["genre"],
                      "extra": [{"name": "genre", "isRequired": true, "options": ["2026", "2025"]}]
                    },
                    {"type": "movie", "id": "cat2", "name": "Catalog 2"},
                    {"type": "movie", "id": "cat3", "name": "Catalog 3"},
                    {"type": "series", "id": "cat4", "name": "Catalog 4"},
                    {"type": "channel", "id": "ch1", "name": ""}
                  ]
                }
            """.trimIndent()
            ex.respondJson(200, body)
        }
        server.createContext("/multicatalog/catalog/movie/year/genre=2026.json") { ex ->
            ex.respondJson(200, """{"metas":[{"id":"tt9001","type":"movie","name":"Year 2026 Hit"}]}""")
        }
        server.createContext("/multicatalog/catalog/movie/cat2.json") { ex ->
            ex.respondJson(200, """{"metas":[{"id":"tt9002","type":"movie","name":"Movie Two"}]}""")
        }
        server.createContext("/multicatalog/catalog/movie/cat3.json") { ex ->
            ex.respondJson(200, """{"metas":[{"id":"tt9003","type":"movie","name":"Movie Three"}]}""")
        }
        server.createContext("/multicatalog/catalog/series/cat4.json") { ex ->
            ex.respondJson(200, """{"metas":[{"id":"tt9004","type":"series","name":"Series Four"}]}""")
        }
        server.createContext("/multicatalog/catalog/channel/ch1.json") { ex ->
            ex.respondJson(200, """{"metas":[{"id":"yt_id:UC123","type":"channel","name":"Blender Studio"}]}""")
        }

        val store = InMemoryCineDropStore()
        store.markDefaultsSeeded()
        val vm = VyseViewModel(
            repository = null,
            currentUserId = "local_test_multi",
            stremioService = StremioService(ioDispatcher = testDispatcher),
            localStore = store
        )
        advanceUntilIdle()

        vm.importStremioAddons("$baseUrl/multicatalog/manifest.json")
        advanceUntilIdle()

        val manifest = vm.stremioAddons.value.single()
        assertEquals(5, manifest.catalogs.size)
        val requiredCat = manifest.catalogs.first { it.id == "year" }
        assertEquals("genre=2026", requiredCat.defaultExtraPath)

        val shelves = vm.stremioCatalogShelves.value
        assertEquals(5, shelves.size)
        assertTrue(shelves.any { it.catalogName == "New Releases" && it.items.first().title == "Year 2026 Hit" })
        val channelShelf = shelves.first { it.catalogType == "channel" }
        assertEquals(MediaCategory.LIVE_TV, channelShelf.items.first().category)
    }

    @Test
    fun youtubeChannel_synthesizesHtmlStreamWhenVideosHaveYtIdWithoutStreams() = runTest {
        server.createContext("/ytaddon/manifest.json") { ex ->
            val body = """
                {
                  "id": "org.test.yt",
                  "name": "YouTube Channels",
                  "version": "1.0.0",
                  "description": "YT channels",
                  "types": ["channel"],
                  "idPrefixes": ["yt_id:"],
                  "resources": ["catalog", "meta"],
                  "catalogs": [{"type": "channel", "id": "featured", "name": ""}]
                }
            """.trimIndent()
            ex.respondJson(200, body)
        }
        server.createContext("/ytaddon/meta/channel/yt_id:UCxyz.json") { ex ->
            val body = """
                {
                  "meta": {
                    "id": "yt_id:UCxyz",
                    "type": "channel",
                    "name": "Creator Channel",
                    "videos": [
                      {"id": "yt_id:UCxyz:dQw4w9WgXcQ", "title": "Creator Episode 1", "season": 1, "episode": 1}
                    ]
                  }
                }
            """.trimIndent()
            ex.respondJson(200, body)
        }

        val service = StremioService(ioDispatcher = testDispatcher)
        val manifest = service.fetchManifest("$baseUrl/ytaddon/manifest.json").getOrThrow()
        val channelItem = MediaItemUi(
            id = "stremio_1_channel_yt_id:UCxyz",
            title = "Creator Channel",
            subtitle = "YouTube Channels",
            description = "",
            category = MediaCategory.LIVE_TV,
            posterUrl = "",
            imdbId = "yt_id:UCxyz",
            stremioType = "channel",
            stremioAddonUrl = manifest.manifestUrl
        )
        val details = service.fetchMeta(listOf(manifest), channelItem).getOrThrow()
        assertNotNull(details)
        assertEquals(1, details!!.videos.size)
        val synthesized = details.videos.first().streams.singleOrNull()
        assertNotNull(synthesized)
        assertTrue(synthesized!!.isYoutube)
        assertEquals(StreamKind.HTML_PAGE, synthesized.kind)
        assertTrue(synthesized.url.contains("youtube.com/embed/dQw4w9WgXcQ"))
    }

    @Test
    fun watchNowAutoPlay_ranksStreamsProvidesFallbackAndPersistsBehavior() = runTest {
        server.createContext("/autorank_meta/manifest.json") { ex ->
            val body = """
                {
                  "id": "org.test.autometa",
                  "name": "AutoMeta",
                  "version": "1.0.0",
                  "description": "Test meta",
                  "types": ["movie"],
                  "idPrefixes": ["tt"],
                  "resources": ["meta", "stream"],
                  "catalogs": []
                }
            """.trimIndent()
            ex.respondJson(200, body)
        }
        server.createContext("/autorank_meta/stream/movie/tt5555555.json") { ex ->
            val body = """
                {
                  "streams": [
                    {"title": "Slow Web Fallback", "ytId": "M7lc1UVf-VE"},
                    {"title": "Direct 720p Backup", "url": "https://cdn.example.com/auto_720p.mp4"},
                    {"title": "Direct 1080p Primary", "url": "https://cdn.example.com/auto_1080p.mp4"}
                  ]
                }
            """.trimIndent()
            ex.respondJson(200, body)
        }

        val store = InMemoryCineDropStore()
        store.markDefaultsSeeded()
        val vm = VyseViewModel(
            repository = null,
            currentUserId = "local_test_auto",
            stremioService = StremioService(ioDispatcher = testDispatcher),
            localStore = store
        )
        advanceUntilIdle()

        assertEquals(WatchNowBehavior.ASK, vm.settings.value.resolvedWatchNowBehavior)
        vm.setWatchNowBehavior(WatchNowBehavior.MANUAL_SELECT)
        assertEquals(WatchNowBehavior.MANUAL_SELECT, store.loadSettings().resolvedWatchNowBehavior)
        val exported = vm.exportBackupJson()
        vm.setWatchNowBehavior(WatchNowBehavior.AUTO_PLAY)
        vm.restoreBackupJson(exported)
        advanceUntilIdle()
        assertEquals(WatchNowBehavior.MANUAL_SELECT, vm.settings.value.resolvedWatchNowBehavior)

        val rankedKinds = vm.rankStreamsForAutoPlay(
            listOf(
                com.cinedrop.app.data.model.StreamOption(id = "yt", title = "YT", kind = StreamKind.HTML_PAGE, isYoutube = true),
                com.cinedrop.app.data.model.StreamOption(id = "p2p", title = "Torrent", kind = StreamKind.TORRENT, infoHash = "08ada5a7a6183aae1e09d831df6748d566095a10"),
                com.cinedrop.app.data.model.StreamOption(id = "mp4", title = "MP4", kind = StreamKind.DIRECT_VIDEO, url = "https://cdn.example.com/v.mp4")
            )
        ).map { it.kind }
        assertEquals(listOf(StreamKind.DIRECT_VIDEO, StreamKind.TORRENT, StreamKind.HTML_PAGE), rankedKinds)

        vm.importStremioAddons("$baseUrl/autorank_meta/manifest.json")
        advanceUntilIdle()

        val item = MediaItemUi(
            id = "stremio_movie_tt5555555",
            title = "Auto Play Movie",
            subtitle = "Test",
            description = "Desc",
            category = MediaCategory.MOVIE,
            posterUrl = "",
            imdbId = "tt5555555",
            stremioType = "movie"
        )
        vm.watchNowAutoPlay(item)
        advanceUntilIdle()

        val firstPlayback = vm.playbackRequest.value
        assertNotNull(firstPlayback)
        assertEquals("https://cdn.example.com/auto_720p.mp4", firstPlayback!!.streamUrl)
        assertEquals(StreamKind.DIRECT_VIDEO, firstPlayback.streamKind)
        assertEquals(2, firstPlayback.fallbackStreams.size)

        vm.tryNextPlaybackSource()
        advanceUntilIdle()
        val secondPlayback = vm.playbackRequest.value
        assertNotNull(secondPlayback)
        assertEquals("https://cdn.example.com/auto_1080p.mp4", secondPlayback!!.streamUrl)
        assertEquals(1, secondPlayback.fallbackStreams.size)
        assertTrue(secondPlayback.fallbackStreams.first().isYoutube)

        vm.tryNextPlaybackSource()
        advanceUntilIdle()
        val thirdPlayback = vm.playbackRequest.value
        assertNotNull(thirdPlayback)
        assertEquals(StreamKind.HTML_PAGE, thirdPlayback!!.streamKind)
        assertTrue(thirdPlayback.fallbackStreams.isEmpty())
    }

    @Test
    fun torrentFileParser_parseInfoDictBytes_verifiesSha1AndExtractsFiles() {
        val dummyPiecesHash = "01234567890123456789"
        val infoBytes = "d6:lengthi1048576e4:name10:sample.mp412:piece lengthi262144e6:pieces20:${dummyPiecesHash}e"
            .toByteArray(Charsets.ISO_8859_1)
        val expectedHash = MessageDigest.getInstance("SHA-1").digest(infoBytes)

        val meta = TorrentFileParser.parseInfoDictBytes(
            expectedInfoHashBytes = expectedHash,
            infoBytes = infoBytes,
            trackers = listOf("udp://tracker.opentrackr.org:1337/announce")
        )
        assertEquals("sample.mp4", meta.name)
        assertEquals(262_144L, meta.pieceLength)
        assertEquals(1, meta.pieceHashes.size)
        assertEquals(1, meta.files.size)
        assertEquals("sample.mp4", meta.files.first().path)
        assertEquals(1_048_576L, meta.files.first().length)

        val wrongHash = expectedHash.copyOf().also { it[0] = (it[0].toInt() xor 0xFF).toByte() }
        try {
            TorrentFileParser.parseInfoDictBytes(wrongHash, infoBytes)
            fail("Expected SHA-1 mismatch exception")
        } catch (_: IllegalArgumentException) {
            // Expected
        }
    }

    private fun com.sun.net.httpserver.HttpExchange.respondJson(status: Int, body: String) {
        val bytes = body.toByteArray(Charsets.UTF_8)
        responseHeaders.add("Content-Type", "application/json")
        sendResponseHeaders(status, bytes.size.toLong())
        responseBody.use { it.write(bytes) }
    }
}
