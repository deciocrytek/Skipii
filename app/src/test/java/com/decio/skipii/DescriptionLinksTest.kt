package com.decio.skipii

import org.junit.Assert.assertEquals
import org.junit.Test

/** Description links: cut-short addresses shown whole, and where each kind of link goes. */
class DescriptionLinksTest {
    private val current = "dQw4w9WgXcQ"

    @Test fun cutAddressShownWhole() {
        val url = "https://play.google.com/store/apps/details?id=com.example.clock"
        assertEquals(url, shownText("https://play.google.com/store/apps/de...", url))
        assertEquals("sbck.me/lumina", shownText("sbck.me/lumina", "https://sbck.me/lumina"))
        assertEquals("github.com/a/expressive-clock", shownText("github.com/a/expr…", "https://www.github.com/a/expressive-clock"))
        // Words that aren't the address stay as YouTube wrote them.
        assertEquals("01:10", shownText("01:10", "https://www.youtube.com/watch?v=$current&t=70s"))
        assertEquals("#android", shownText("#android", "https://www.youtube.com/hashtag/android"))
    }

    @Test fun targets() {
        assertEquals(LinkTarget.Seek(70_000), linkTarget("https://www.youtube.com/watch?v=$current&t=70s", current))
        assertEquals(LinkTarget.Seek(3_723_000), linkTarget("https://youtu.be/$current?t=1h2m3s", current))
        assertEquals(LinkTarget.Video("abcdefghijk"), linkTarget("https://www.youtube.com/watch?v=abcdefghijk&t=5", current))
        assertEquals(LinkTarget.Video("abcdefghijk"), linkTarget("https://youtube.com/shorts/abcdefghijk", current))
        assertEquals(LinkTarget.Channel("https://www.youtube.com/@mkbhd"), linkTarget("https://www.youtube.com/@mkbhd/videos", current))
        assertEquals(
            LinkTarget.Channel("https://www.youtube.com/channel/UCBJycsmduvYEL83R_U4JriQ"),
            linkTarget("https://www.youtube.com/channel/UCBJycsmduvYEL83R_U4JriQ", current),
        )
        assertEquals(LinkTarget.Search("#android"), linkTarget("https://www.youtube.com/hashtag/android", current))
        assertEquals(LinkTarget.Web("https://sbck.me/remy"), linkTarget("https://sbck.me/remy", current))
        assertEquals(
            LinkTarget.Web("https://example.com/a?b=c"),
            linkTarget("https://www.youtube.com/redirect?event=video_description&q=https%3A%2F%2Fexample.com%2Fa%3Fb%3Dc", current),
        )
        assertEquals(LinkTarget.Web("https://www.youtube.com/playlist?list=PL123"), linkTarget("https://www.youtube.com/playlist?list=PL123", current))
    }

    @Test fun startTimes() {
        assertEquals(70_000L, parseStartTime("70"))
        assertEquals(70_000L, parseStartTime("1m10s"))
        assertEquals(null, parseStartTime("abc"))
    }

    @Test fun vndYouTubeLinks() {
        assertEquals("https://www.youtube.com/watch?v=dQw4w9WgXcQ", fromVndYouTube("vnd.youtube:dQw4w9WgXcQ"))
        assertEquals("https://www.youtube.com/watch?v=dQw4w9WgXcQ&t=30", fromVndYouTube("vnd.youtube://dQw4w9WgXcQ?t=30"))
        assertEquals("https://www.youtube.com/watch?v=dQw4w9WgXcQ", fromVndYouTube("vnd.youtube://www.youtube.com/watch?v=dQw4w9WgXcQ"))
        assertEquals("https://www.youtube.com/watch?v=dQw4w9WgXcQ", fromVndYouTube("vnd.youtube:///watch?v=dQw4w9WgXcQ"))
        assertEquals("https://youtu.be/dQw4w9WgXcQ", fromVndYouTube("vnd.youtube://youtu.be/dQw4w9WgXcQ"))
        assertEquals(null, fromVndYouTube("vnd.youtube:"))
        assertEquals(null, fromVndYouTube("https://www.youtube.com/watch?v=dQw4w9WgXcQ"))
        // What the player then does with it.
        assertEquals(LinkTarget.Video("dQw4w9WgXcQ"), linkTarget(fromVndYouTube("vnd.youtube:dQw4w9WgXcQ")!!, null))
        assertEquals(LinkTarget.Video("dQw4w9WgXcQ"), linkTarget("https://www.youtube.com/embed/dQw4w9WgXcQ", null))
    }

    @Test fun plainDescriptionTimestampsSeek() {
        val d = Description.fromPlain("0:00 Intro\n4:21 Main part https://example.com/1:23\n1:02:33 Outro\n9:99 invalid", current)
        assertEquals(4, d.links.size)
        assertEquals(LinkTarget.Seek(0L), linkTarget(d.links[0].url, current))
        assertEquals(LinkTarget.Seek(261_000L), linkTarget(d.links[1].url, current))
        // A timestamp inside a URL must stay part of the URL, not split into a seek link.
        assertEquals(LinkTarget.Web("https://example.com/1:23"), linkTarget(d.links[2].url, current))
        assertEquals(LinkTarget.Seek(3_753_000L), linkTarget(d.links[3].url, current))
    }
}
