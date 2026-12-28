package com.omega.live.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReleaseParserTest {
    private val home = "https://github.com/me/app/releases/download/"
    private val sum = "a".repeat(64)

    private fun json(tag: String = "v1.0.16", url: String = "${home}v1.0.16/omega-live.apk", digest: String = "sha256:$sum", name: String = "omega-live.apk") =
        """{"tag_name":"$tag","body":"New things","assets":[{"name":"$name","size":5,"digest":"$digest","browser_download_url":"$url"}]}"""

    @Test
    fun readsARelease() = assertEquals(Release(16, "1.0.16", "New things", "${home}v1.0.16/omega-live.apk", 5, sum), ReleaseParser.parse(json(), home))

    @Test
    fun refusesWhatItCannotTrust() {
        assertNull("another server", ReleaseParser.parse(json(url = "https://example.com/omega-live.apk"), home))
        assertNull("another repository", ReleaseParser.parse(json(url = "https://github.com/you/app/releases/download/v1.0.16/omega-live.apk"), home))
        assertNull("no checksum", ReleaseParser.parse(json(digest = ""), home))
        assertNull("no APK", ReleaseParser.parse(json(name = "notes.txt"), home))
        assertNull("another kind of tag", ReleaseParser.parse(json(tag = "beta"), home))
        assertNull("not JSON", ReleaseParser.parse("<html>", home))
    }
}
