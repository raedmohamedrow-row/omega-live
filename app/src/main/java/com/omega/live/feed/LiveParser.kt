package com.omega.live.feed

import org.json.JSONObject
import org.w3c.dom.Element
import org.xml.sax.InputSource
import java.io.StringReader
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeParseException
import javax.xml.parsers.DocumentBuilderFactory

class Headline(val title: String, val link: String)

class Match(
    val home: String, val away: String, val start: Instant, val homeGoals: Int?, val awayGoals: Int?,
    val homeBadge: String = "", val awayBadge: String = "") {
    val hasScore get() = homeGoals != null && awayGoals != null
}

class Video(val id: String, val title: String, val channel: String, val published: String)

/** Reads the answers of the live sources. They come from outside, so anything odd is left out. */
object LiveParser {
    private val badgeUrl = Regex("https://([a-z0-9]+\\.)?thesportsdb\\.com/[A-Za-z0-9/._-]+\\.png")
    private val videoId = Regex("[A-Za-z0-9_-]{11}")

    private fun document(text: String): Element {
        // Feeds have no use for these, and they are the way XML files attack their readers.
        require("<!DOCTYPE" !in text && "<!ENTITY" !in text) { "unexpected document type" }
        val factory = DocumentBuilderFactory.newInstance()
        return factory.newDocumentBuilder().parse(InputSource(StringReader(text.trimStart('\uFEFF', ' ', '\n')))).documentElement
    }

    private fun Element.all(tag: String) = getElementsByTagName(tag).let { list -> (0 until list.length).map { list.item(it) as Element } }

    private fun Element.text(tag: String) = all(tag).firstOrNull()?.textContent?.replace(Regex("\\s+"), " ")?.trim().orEmpty()

    fun news(text: String): List<Headline> = document(text).all("item")
        .map { Headline(it.text("title").take(200), it.text("link")) }
        .filter { it.title.isNotEmpty() && it.link.startsWith("https://") }
        .take(20)

    fun videos(text: String): List<Video> = document(text).all("entry").map {
        Video(it.text("yt:videoId"), it.text("title").take(150), it.text("name"), it.text("published"))
    }.filter { videoId.matches(it.id) }

    fun channelId(page: String): String? =
        Regex("\"(?:externalId|channelId)\":\"(UC[A-Za-z0-9_-]{22})\"").find(page)?.groupValues?.get(1)
            ?: Regex("channel_id=(UC[A-Za-z0-9_-]{22})").find(page)?.groupValues?.get(1)

    fun matches(text: String): List<Match> {
        val events = JSONObject(text).optJSONArray("events") ?: return emptyList()
        return (0 until events.length()).mapNotNull { index ->
            val event = events.optJSONObject(index) ?: return@mapNotNull null
            val start = try {
                LocalDateTime.parse(event.optString("strTimestamp").removeSuffix("Z").take(19)).toInstant(ZoneOffset.UTC)
            } catch (e: DateTimeParseException) {
                return@mapNotNull null
            }
            fun goals(key: String) = if (event.isNull(key)) null else event.optString(key).toIntOrNull()
            fun badge(key: String) = event.optString(key).takeIf { badgeUrl.matches(it) }.orEmpty()
            Match(event.optString("strHomeTeam"), event.optString("strAwayTeam"), start, goals("intHomeScore"), goals("intAwayScore"), badge("strHomeTeamBadge"), badge("strAwayTeamBadge"))
                .takeIf { it.home.isNotEmpty() && it.away.isNotEmpty() }
        }
    }
}
