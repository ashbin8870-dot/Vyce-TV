package com.cinedrop.app

import com.cinedrop.app.data.remote.BValue
import com.cinedrop.app.data.remote.BencodeDecoder
import com.cinedrop.app.data.remote.MagnetParser
import com.cinedrop.app.data.remote.StremioService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

    @Test
    fun magnetParser_parsesHexAndBase32Hashes() {
        val hexHash = "08ada5a7a6183aae1e09d831df6748d566095a10"
        val magnetHex = "magnet:?xt=urn:btih:$hexHash&dn=Sintel&tr=udp%3A%2F%2Ftracker.opentrackr.org%3A1337%2Fannounce&ws=https%3A%2F%2Fexample.com%2Fsintel.mp4"
        val parsedHex = MagnetParser.parse(magnetHex)
        assertNotNull(parsedHex)
        assertEquals(hexHash, parsedHex!!.infoHashHex)
        assertEquals("Sintel", parsedHex.displayName)
        assertTrue(parsedHex.webSeeds.contains("https://example.com/sintel.mp4"))

        // 32-char Base32 infoHash (Sintel hash in Base32)
        val magnetB32 = "magnet:?xt=urn:btih:BCW2LJ5GDA5K4HQJ3AY56Z2I2VTASWQQ&dn=Base32Test"
        val parsedB32 = MagnetParser.parse(magnetB32)
        assertNotNull(parsedB32)
        assertEquals(hexHash, parsedB32!!.infoHashHex)

        assertNull(MagnetParser.parse("https://example.com/not-a-magnet.mp4"))
    }

    @Test
    fun bencodeDecoder_parsesDictListAndInts() {
        val sample = "d4:infod4:name6:Vysetv6:lengthi1024ee5:peersl3:one3:twoee"
        val decoded = BencodeDecoder.decode(sample.toByteArray(Charsets.UTF_8)) as BValue.BDict
        val info = decoded.entries["info"] as BValue.BDict
        assertEquals("Vysetv", (info.entries["name"] as BValue.BBytes).asUtf8())
        assertEquals(1024L, (info.entries["length"] as BValue.BInt).value)
        val peers = decoded.entries["peers"] as BValue.BList
        assertEquals(2, peers.items.size)
        assertEquals("one", (peers.items[0] as BValue.BBytes).asUtf8())
    }

    @Test
    fun stremioService_normalizesStremioAndManifestUrls() {
        val service = StremioService()
        val (base1, manifest1) = service.normalizeAddonUrls("stremio://v3-cinemeta.strem.io/manifest.json")
        assertEquals("https://v3-cinemeta.strem.io", base1)
        assertEquals("https://v3-cinemeta.strem.io/manifest.json", manifest1)

        val (base2, manifest2) = service.normalizeAddonUrls("https://torrentio.strem.fun/")
        assertEquals("https://torrentio.strem.fun", base2)
        assertEquals("https://torrentio.strem.fun/manifest.json", manifest2)
    }
}
