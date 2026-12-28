package com.omega.live.feed

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class FeedParserTest {
    private fun item(id: String, image: String) = """{"id":"$id","title":"T","author":"A","license":{"name":"CC0","url":"x"},
        "sourcePage":"https://commons.wikimedia.org/x","imageUrl":"$image","thumbUrl":"https://upload.wikimedia.org/t.jpg"}"""

    @Test
    fun shippedFeedParses() {
        FeedParser.wallpapers(File(System.getProperty("omega.data")!!, "wallpapers.json").readText())
    }

    @Test
    fun onlyTrustedEntriesAreKept() {
        val good = item("commons-0123456789ab", "https://upload.wikimedia.org/a.jpg")
        val badHost = item("commons-0123456789ac", "https://evil.example/a.jpg")
        val badId = item("../../x", "https://upload.wikimedia.org/a.jpg")
        val items = FeedParser.wallpapers("""{"schemaVersion":1,"items":[$good,$badHost,$badId,5]}""")
        assertEquals(listOf("commons-0123456789ab"), items.map { it.id })
        assertEquals("CC0", items.single().licenseName)
    }

    @Test
    fun hostCheckIsNotFooledByLookalikes() {
        assertTrue(FeedParser.isTrustedImage("https://images-assets.nasa.gov/image/x/x~orig.jpg"))
        for (url in listOf(
            "http://upload.wikimedia.org/a.jpg", "https://upload.wikimedia.org.evil.example/a.jpg",
            "https://upload.wikimedia.org@evil.example/a.jpg", "file:///data/a.jpg", "not a url",
        )) assertFalse(url, FeedParser.isTrustedImage(url))
    }

    @Test
    fun themeFilesCannotLeaveTheirFolder() {
        val json = """{"schemaVersion":1,"themes":[{"id":"ok","file":"ok.json","sha256":"a"},{"id":"../x","file":"../x.json","sha256":"a"}]}"""
        assertEquals(listOf("ok"), FeedParser.themes(json).map { it.id })
    }

    @Test
    fun newerFeedIsRefused() {
        assertThrows(IllegalArgumentException::class.java) { FeedParser.wallpapers("""{"schemaVersion":9,"items":[]}""") }
    }
}
