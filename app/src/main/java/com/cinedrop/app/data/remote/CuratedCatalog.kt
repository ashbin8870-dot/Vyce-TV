package com.cinedrop.app.data.remote

import com.cinedrop.app.data.model.M3uChannel
import com.cinedrop.app.data.model.MediaCategory
import com.cinedrop.app.data.model.MediaItemUi
import com.cinedrop.app.data.model.StreamKind

object CuratedCatalog {

    val openCinemaFilms: List<MediaItemUi> = listOf(
        MediaItemUi(
            id = "cinema_tears_of_steel",
            title = "Tears of Steel",
            subtitle = "Blender Foundation • Sci-Fi Short",
            description = "In a dystopian future Amsterdam, a group of warriors and scientists gather at the Oude Kerk to stage a desperate stand against giant robotic forces.",
            category = MediaCategory.MOVIE,
            posterUrl = "https://mango.blender.org/wp-content/uploads/2013/05/01_thom_celia_bridge.jpg",
            bannerUrl = "https://mango.blender.org/wp-content/uploads/2013/05/01_thom_celia_bridge.jpg",
            streamUrl = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/TearsOfSteel.mp4",
            year = "2012",
            rating = "8.1",
            durationLabel = "12m",
            genres = listOf("Sci-Fi", "Action", "Open Movie"),
            sourceLabel = "Blender Open Movie"
        ),
        MediaItemUi(
            id = "cinema_sintel",
            title = "Sintel",
            subtitle = "Blender Foundation • Fantasy",
            description = "A wandering girl named Sintel embarks on a perilous journey across icy peaks and ancient ruins to rescue a young dragon she once befriended.",
            category = MediaCategory.MOVIE,
            posterUrl = "https://durian.blender.org/wp-content/uploads/2010/06/05.8b_comp_000272.jpg",
            bannerUrl = "https://durian.blender.org/wp-content/uploads/2010/06/05.8b_comp_000272.jpg",
            streamUrl = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/Sintel.mp4",
            year = "2010",
            rating = "8.4",
            durationLabel = "15m",
            genres = listOf("Fantasy", "Adventure", "Animation"),
            sourceLabel = "Blender Open Movie"
        ),
        MediaItemUi(
            id = "cinema_big_buck_bunny",
            title = "Big Buck Bunny",
            subtitle = "Blender Foundation • Comedy",
            description = "A gentle giant rabbit's peaceful forest morning is disrupted by three mischievous rodents, leading to an unforgettable woodland payback.",
            category = MediaCategory.MOVIE,
            posterUrl = "https://peach.blender.org/wp-content/uploads/title_anouncement.jpg",
            bannerUrl = "https://peach.blender.org/wp-content/uploads/title_anouncement.jpg",
            streamUrl = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/BigBuckBunny.mp4",
            year = "2008",
            rating = "7.9",
            durationLabel = "10m",
            genres = listOf("Animation", "Comedy", "4K Master"),
            sourceLabel = "Blender Open Movie"
        ),
        MediaItemUi(
            id = "cinema_elephants_dream",
            title = "Elephants Dream",
            subtitle = "Orange Open Movie • Surreal",
            description = "Proog and Emo navigate a towering, unpredictable clockwork machine where reality shifts with every thought and memory.",
            category = MediaCategory.MOVIE,
            posterUrl = "https://orange.blender.org/wp-content/themes/orange/images/media/gallery/s1_proog.jpg",
            bannerUrl = "https://orange.blender.org/wp-content/themes/orange/images/media/gallery/s1_proog.jpg",
            streamUrl = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ElephantsDream.mp4",
            year = "2006",
            rating = "7.4",
            durationLabel = "11m",
            genres = listOf("Surreal", "Sci-Fi", "Classic"),
            sourceLabel = "Open Cinema"
        ),
        MediaItemUi(
            id = "cinema_bigger_blazes",
            title = "For Bigger Blazes",
            subtitle = "Open Cinema • Showcase Reel",
            description = "High-contrast theatrical showcase reel designed to test HDR luminance, deep obsidian blacks, and crisp surround dynamics.",
            category = MediaCategory.MOVIE,
            posterUrl = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/images/ForBiggerBlazes.jpg",
            bannerUrl = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/images/ForBiggerBlazes.jpg",
            streamUrl = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerBlazes.mp4",
            year = "2015",
            rating = "7.6",
            durationLabel = "15s",
            genres = listOf("Showcase", "HDR Test"),
            sourceLabel = "Open Stream"
        ),
        MediaItemUi(
            id = "cinema_bigger_escapes",
            title = "For Bigger Escapes",
            subtitle = "Open Cinema • Adventure Reel",
            description = "Sweeping aerial landscapes and fast-cut adventure sequences showcasing adaptive bitrate playback in Media3.",
            category = MediaCategory.MOVIE,
            posterUrl = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/images/ForBiggerEscapes.jpg",
            bannerUrl = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/images/ForBiggerEscapes.jpg",
            streamUrl = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerEscapes.mp4",
            year = "2015",
            rating = "7.8",
            durationLabel = "15s",
            genres = listOf("Adventure", "Showcase"),
            sourceLabel = "Open Stream"
        )
    )

    val openTorrentStreams: List<MediaItemUi> = listOf(
        MediaItemUi(
            id = "torrent_sintel_cc",
            title = "Sintel (Open BitTorrent Swarm)",
            subtitle = "Magnet + WebSeed • CC-BY",
            description = "Stream Sintel directly via CineDrop's sequential BitTorrent & HTTP WebSeed proxy without waiting for full download.",
            category = MediaCategory.TORRENT,
            posterUrl = "https://durian.blender.org/wp-content/uploads/2010/06/05.8b_comp_000272.jpg",
            bannerUrl = "https://durian.blender.org/wp-content/uploads/2010/06/05.8b_comp_000272.jpg",
            streamUrl = "magnet:?xt=urn:btih:08ada5a7a6183aae1e09d831df6748d566095a10&dn=Sintel&tr=udp%3A%2F%2Fexplodie.org%3A6969&tr=udp%3A%2F%2Ftracker.opentrackr.org%3A1337&ws=https%3A%2F%2Fwebtorrent.io%2Ftorrents%2FSintel%2FSintel.mp4",
            streamKind = StreamKind.TORRENT,
            year = "2010",
            rating = "8.4",
            durationLabel = "15m • P2P",
            genres = listOf("Torrent", "Fantasy", "WebSeed"),
            sourceLabel = "BitTorrent Stream",
            infoHash = "08ada5a7a6183aae1e09d831df6748d566095a10"
        ),
        MediaItemUi(
            id = "torrent_big_buck_bunny_cc",
            title = "Big Buck Bunny (Torrent Stream)",
            subtitle = "Magnet + WebSeed • CC-BY",
            description = "Creative Commons open-source BitTorrent demonstration stream with instant HTTP byte-range seeking.",
            category = MediaCategory.TORRENT,
            posterUrl = "https://peach.blender.org/wp-content/uploads/title_anouncement.jpg",
            bannerUrl = "https://peach.blender.org/wp-content/uploads/title_anouncement.jpg",
            streamUrl = "magnet:?xt=urn:btih:dd8255ecdc7ca55fb0bbf81323d87062db1f6d1c&dn=Big+Buck+Bunny&tr=udp%3A%2F%2Fexplodie.org%3A6969&tr=udp%3A%2F%2Ftracker.opentrackr.org%3A1337&ws=https%3A%2F%2Fcommondatastorage.googleapis.com%2Fgtv-videos-bucket%2Fsample%2FBigBuckBunny.mp4",
            streamKind = StreamKind.TORRENT,
            year = "2008",
            rating = "7.9",
            durationLabel = "10m • P2P",
            genres = listOf("Torrent", "Comedy", "WebSeed"),
            sourceLabel = "BitTorrent Stream",
            infoHash = "dd8255ecdc7ca55fb0bbf81323d87062db1f6d1c"
        )
    )

    val openHtmlStreams: List<MediaItemUi> = listOf(
        MediaItemUi(
            id = "html_blender_tears",
            title = "Tears of Steel (HTML5 Embed)",
            subtitle = "Interactive HTML5 WebView Player",
            description = "Watch inside CineDrop's hardware-accelerated HTML5 player with automatic video stream detection and one-tap Media3 handoff.",
            category = MediaCategory.HTML_STREAM,
            posterUrl = "https://mango.blender.org/wp-content/uploads/2013/05/01_thom_celia_bridge.jpg",
            bannerUrl = "https://mango.blender.org/wp-content/uploads/2013/05/01_thom_celia_bridge.jpg",
            streamUrl = """
                <!DOCTYPE html>
                <html><head><meta name="viewport" content="width=device-width,initial-scale=1">
                <style>body{margin:0;background:#000000;display:flex;align-items:center;justify-content:center;height:100vh;}
                video{width:100%;height:100%;max-height:100vh;background:#000;}</style></head>
                <body><video controls autoplay playsinline poster="https://mango.blender.org/wp-content/uploads/2013/05/01_thom_celia_bridge.jpg">
                <source src="https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/TearsOfSteel.mp4" type="video/mp4"/>
                </video></body></html>
            """.trimIndent(),
            streamKind = StreamKind.HTML_PAGE,
            year = "2012",
            rating = "8.1",
            durationLabel = "HTML5",
            genres = listOf("HTML5", "WebView", "Embed"),
            sourceLabel = "HTML5 Player"
        ),
        MediaItemUi(
            id = "html_w3c_showcase",
            title = "W3C HTML5 Video Sandbox",
            subtitle = "Public Web Page Stream",
            description = "Loads a live remote HTML5 video page directly inside the WebView stream player with automatic stream extraction.",
            category = MediaCategory.HTML_STREAM,
            posterUrl = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/images/ForBiggerBlazes.jpg",
            bannerUrl = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/images/ForBiggerBlazes.jpg",
            streamUrl = "https://www.w3.org/2010/05/video/mediaevents.html",
            streamKind = StreamKind.HTML_PAGE,
            year = "HTML5",
            rating = "W3C",
            durationLabel = "Web Page",
            genres = listOf("HTML", "Remote Page"),
            sourceLabel = "Web HTML Stream"
        )
    )

    val presetStremioAddons: List<Pair<String, String>> = listOf(
        "Cinemeta (Catalogs)" to "https://v3-cinemeta.strem.io/manifest.json",
        "Public Domain Movies (Streams)" to "https://caching.stremio.net/publicdomainmovies.now.sh/manifest.json",
        "WatchHub (Where to Stream)" to "https://watchhub.strem.io/manifest.json",
        "OpenSubtitles v3 (Subtitles)" to "https://opensubtitles-v3.strem.io/manifest.json",
        "YouTube Channels" to "https://v3-channels.strem.io/manifest.json"
    )

    val builtInLiveChannels: List<M3uChannel> = listOf(
        M3uChannel(
            id = "live_mux_4k",
            name = "Mux Adaptive Cinema HLS",
            streamUrl = "https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8",
            logoUrl = "https://peach.blender.org/wp-content/uploads/title_anouncement.jpg",
            group = "Live Video",
            sourceName = "CineDrop Curated"
        ),
        M3uChannel(
            id = "live_tears_hls",
            name = "Blender Sci-Fi HLS Stream",
            streamUrl = "https://demo.unified-streaming.com/k8s/features/stable/video/tears-of-steel/tears-of-steel.ism/.m3u8",
            logoUrl = "https://mango.blender.org/wp-content/uploads/2013/05/01_thom_celia_bridge.jpg",
            group = "Live Video",
            sourceName = "CineDrop Curated"
        ),
        M3uChannel(
            id = "live_akamai_sintel",
            name = "Akamai Adaptive Test Feed",
            streamUrl = "https://bitdash-a.akamaihd.net/content/sintel/hls/playlist.m3u8",
            logoUrl = "https://durian.blender.org/wp-content/uploads/2010/06/05.8b_comp_000272.jpg",
            group = "Live Video",
            sourceName = "CineDrop Curated"
        ),
        M3uChannel(
            id = "radio_groove_salad",
            name = "SomaFM Groove Salad",
            streamUrl = "https://ice1.somafm.com/groovesalad-128-mp3",
            logoUrl = "https://somafm.com/img3/groovesalad-400.jpg",
            group = "Music & Radio",
            sourceName = "CineDrop Curated"
        ),
        M3uChannel(
            id = "radio_space_station",
            name = "SomaFM Space Station",
            streamUrl = "https://ice1.somafm.com/spacestation-128-mp3",
            logoUrl = "https://somafm.com/img3/spacestation-400.jpg",
            group = "Music & Radio",
            sourceName = "CineDrop Curated"
        ),
        M3uChannel(
            id = "radio_paradise",
            name = "Radio Paradise Main Mix",
            streamUrl = "https://stream.radioparadise.com/aac-128",
            logoUrl = "https://radioparadise.com/apple-touch-icon.png",
            group = "Music & Radio",
            sourceName = "CineDrop Curated"
        )
    )

    val presetM3uPlaylists: List<Pair<String, String>> = listOf(
        "IPTV-Org Science" to "https://iptv-org.github.io/iptv/categories/science.m3u",
        "IPTV-Org Documentary" to "https://iptv-org.github.io/iptv/categories/documentary.m3u",
        "IPTV-Org Movies" to "https://iptv-org.github.io/iptv/categories/movies.m3u",
        "IPTV-Org Music" to "https://iptv-org.github.io/iptv/categories/music.m3u"
    )
}
