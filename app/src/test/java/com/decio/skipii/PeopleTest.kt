package com.decio.skipii

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** People on a shared phone (People.kt): whose files a store opens, and sessions that never mix. */
class PeopleTest {
    @Test
    fun firstPersonKeepsTheOldFiles() {
        // The single-person app's files are simply the first person's: nothing to migrate.
        assertEquals("resume", People.fileFor(People.MAIN, "resume"))
        assertEquals("account", People.fileFor(People.MAIN, "account"))
        assertEquals("p_pabc_resume", People.fileFor("pabc", "resume"))
        assertEquals("p_guest_search", People.fileFor(People.GUEST, "search"))
    }

    @Test
    fun everyPersonalStoreIsListed() {
        // A store missing here would be shared by everyone (and a guest's would outlive the visit).
        listOf("account", "appearance", "playback", "captions", "sponsorblock", "bells", "feed", "sub_groups",
            "search", "resume", "session", "watched", "recent", "library").forEach { assertTrue(it, it in People.PerPerson) }
        listOf("downloads", "update", "crashes", "people", "live_reminders").forEach { assertFalse(it, it in People.PerPerson) }
    }

    @Test
    fun rotatedCookiesStayWithTheirOwnSession() {
        val omar = AccountJar(null).apply { replace("SAPISID=a; __Secure-1PSIDTS=old-a") }
        val sara = AccountJar(null).apply { replace("SAPISID=b; __Secure-1PSIDTS=old-b") }
        // A late answer to Omar's request (people switched meanwhile) only touches Omar's jar.
        omar.absorbSetCookies(listOf("__Secure-1PSIDTS=new-a; Path=/; Secure"))
        assertTrue("new-a" in omar.cookieHeader())
        assertTrue("old-b" in sara.cookieHeader())
        assertFalse("new-a" in sara.cookieHeader())
    }

    @Test
    fun aSignedOutSessionStaysSignedOut() {
        val jar = AccountJar(null).apply { replace("SAPISID=a") }
        jar.clear()
        jar.absorbSetCookies(listOf("SAPISID=back; Path=/"))
        assertEquals("", jar.cookieHeader())
        assertNull(jar.authorization())
    }

    @Test
    fun brandChannelsAreListedWithTheirPageIds() {
        // Hand-written in the account switcher's shape (no capture of a real account is kept in the repo).
        val json = javaClass.classLoader!!.getResource("accounts_list.json")!!.readText()
        val channels = InnerTube.parseAccountChannels(org.json.JSONObject(json))
        assertEquals(listOf("Sam Example", "Sam's Cooking", "Old Brand"), channels.map { it.name })
        assertNull(channels[0].pageId)
        assertTrue(channels[0].selected)
        assertEquals("@samexample", channels[0].handle)
        assertEquals("https://yt3.ggpht.com/a=s88", channels[0].photo)
        assertEquals("222333", channels[1].pageId)
        assertEquals("@samscooking", channels[1].handle)
        assertEquals("https://yt3.ggpht.com/b=s88", channels[1].photo)
        // The older form: the page id only in the sign-in link.
        assertEquals("444555", channels[2].pageId)
        assertTrue(channels.all { it.googleAccount == "sam@example.com" && it.authUser == 0 })
    }

    @Test
    fun aBrandChannelIsSentWithEveryRequest() {
        val jar = AccountJar(null).apply { replace("SAPISID=a") }
        fun headers() = jar.identify(okhttp3.Request.Builder().url("https://www.youtube.com/")).build().headers
        assertNull(headers()["X-Goog-PageId"])
        assertEquals("0", headers()["X-Goog-AuthUser"])
        jar.useIdentity("222333", 0)
        assertEquals("222333", headers()["X-Goog-PageId"])
        jar.clear()
        assertNull(headers()["X-Goog-PageId"])
    }

    @Test
    fun aGooglePersonIsCalledWhatTheirChannelIsCalled() {
        // A name typed before signing in never hides the channel's (Derek: Google people aren't renamed).
        assertEquals("Sam's Cooking", Person("p1", name = "Typed", googleName = "Sam's Cooking").displayName)
        assertEquals("Typed", Person("p2", name = "Typed").displayName)
    }

    @Test
    fun expiredOrClearedCookiesAreRemoved() {
        val jar = AccountJar(null).apply { replace("SAPISID=keep; OLD1=v1; OLD2=v2; OLD3=v3; KEEP=ok") }
        jar.absorbSetCookies(
            listOf(
                "OLD1=gone; Max-Age=0; Path=/",
                "OLD2=; Path=/",
                "OLD3=gone; Expires=Mon, 01-Jan-1990 00:00:00 GMT; Path=/",
                "KEEP=updated; Expires=Wed, 01-Jan-2030 00:00:00 GMT; Path=/",
            ),
        )
        assertTrue(jar.has("SAPISID"))
        assertFalse(jar.has("OLD1"))
        assertFalse(jar.has("OLD2"))
        assertFalse(jar.has("OLD3"))
        assertTrue("KEEP=updated" in jar.cookieHeader())
    }

    @Test
    fun effectiveGlAndVisitorDataUpdate() {
        val jar = AccountJar(null)
        val region = jar.effectiveGl()
        assertEquals(2, region.length)
        assertTrue(region.all { it in 'A'..'Z' })
        jar.noteVisitorData("CgtFRESH_VISITOR")
        assertEquals("CgtFRESH_VISITOR", jar.visitorData)
        jar.clear()
        assertNull(jar.visitorData)
        assertNull(jar.gl)
    }
}
