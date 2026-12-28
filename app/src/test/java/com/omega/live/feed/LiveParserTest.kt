package com.omega.live.feed

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class LiveParserTest {
    @Test
    fun newsKeepsOnlySafeLinks() {
        val feed = """<?xml version="1.0"?><rss version="2.0"><channel><title>x</title>
            <item><title><![CDATA[خبر  أول]]></title><link>https://example.com/1</link></item>
            <item><title>bad</title><link>javascript:alert(1)</link></item>
            <item><title></title><link>https://example.com/3</link></item></channel></rss>"""
        val items = LiveParser.news(feed)
        assertEquals(listOf("خبر أول"), items.map { it.title })
        assertEquals("https://example.com/1", items.single().link)
    }

    @Test
    fun documentsWithEntitiesAreRefused() {
        assertThrows(IllegalArgumentException::class.java) {
            LiveParser.news("""<!DOCTYPE x [<!ENTITY a "b">]><rss><channel/></rss>""")
        }
    }

    @Test
    fun videosAreRead() {
        val feed = """<feed xmlns:yt="http://www.youtube.com/xml/schemas/2015" xmlns="http://www.w3.org/2005/Atom">
            <title>Channel</title><entry><yt:videoId>abcdefghijk</yt:videoId><title>One</title>
            <author><name>Channel</name></author><published>2026-12-01T10:00:00+00:00</published></entry>
            <entry><yt:videoId>../../x</yt:videoId><title>Bad</title></entry></feed>"""
        val video = LiveParser.videos(feed).single()
        assertEquals("abcdefghijk", video.id)
        assertEquals("Channel", video.channel)
    }

    @Test
    fun channelIsFoundInAPage() {
        val id = "UC" + "a".repeat(22)
        assertEquals(id, LiveParser.channelId("""..."externalId":"$id",..."""))
        assertNull(LiveParser.channelId("<html></html>"))
    }

    @Test
    fun teamsHaveTwoNames() {
        assertEquals("الهلال", teamName("Al-Hilal Saudi FC", arabic = true))
        assertEquals("Some Club", teamName("Some Club", arabic = true))
        assertTrue(isTeam("Al-Hilal", "الهلال"))
        assertTrue(isTeam("Al-Hilal", "al hilal"))
        assertFalse(isTeam("Al-Nassr", "الهلال"))
    }

    @Test
    fun matchesWithAndWithoutScore() {
        val json = """{"events":[
            {"strHomeTeam":"A","strAwayTeam":"B","strTimestamp":"2026-12-28T17:00:00","intHomeScore":null,"intAwayScore":null},
            {"strHomeTeam":"C","strAwayTeam":"D","strTimestamp":"2026-12-27T17:00:00","intHomeScore":"2","intAwayScore":"0"},
            {"strHomeTeam":"E","strAwayTeam":"F","strTimestamp":null}]}"""
        val matches = LiveParser.matches(json)
        assertEquals(2, matches.size)
        assertEquals(Instant.parse("2026-12-28T17:00:00Z"), matches[0].start)
        assertFalse(matches[0].hasScore)
        assertTrue(matches[1].hasScore)
        assertEquals(0, matches[1].awayGoals)
        assertTrue(LiveParser.matches("""{"events":null}""").isEmpty())
    }
}
