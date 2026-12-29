package com.clipsave.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LinksTest {
    @Test fun findsPostLinks() {
        assertEquals("https://x.com/user/status/123", Links.find("https://x.com/user/status/123?s=20&t=abc"))
        assertEquals("https://twitter.com/a_b/status/9", Links.find("Look at this https://twitter.com/a_b/status/9/video/1 wow"))
        assertEquals("https://mobile.twitter.com/a/status/9", Links.find("https://mobile.twitter.com/a/status/9"))
        assertEquals("https://x.com/i/status/77", Links.find("https://x.com/i/status/77"))
        assertEquals("https://x.com/i/web/status/77", Links.find("https://x.com/i/web/status/77"))
    }

    @Test fun ignoresEverythingElse() {
        assertNull(Links.find(null))
        assertNull(Links.find("hello"))
        assertNull(Links.find("https://x.com/user"))
        assertNull(Links.find("https://netflix.com/a/status/1"))
        assertNull(Links.find("https://example.com/x.com/a/status/1"))
    }

    @Test fun findsReels() {
        assertEquals("https://www.instagram.com/reel/C_a-9/", Links.find("https://www.instagram.com/reel/C_a-9/?igsh=abc==") + "/")
        assertEquals("https://instagram.com/reels/Ab1", Links.find("Watch https://instagram.com/reels/Ab1/ now"))
        assertEquals("https://www.instagram.com/p/Ab1", Links.find("https://www.instagram.com/p/Ab1/"))
        assertEquals("https://www.instagram.com/some.one/reel/Ab1", Links.find("https://www.instagram.com/some.one/reel/Ab1/"))
        assertNull(Links.find("https://www.instagram.com/some.one/"))
        assertNull(Links.find("https://www.instagram.com/reels/audio/123/"))
        assertNull(Links.find("https://notinstagram.com/reel/Ab1/"))
    }

    @Test fun namesTheSite() {
        assertEquals("Instagram", Links.site("https://www.instagram.com/reel/Ab1"))
        assertEquals("X", Links.site("https://x.com/a/status/9"))
    }

    @Test fun namesTheSiteOfSavedFiles() {
        assertEquals("X", Links.siteOfFile("SpaceX_1732820284301058052.mp4"))
        assertEquals("X", Links.siteOfFile("a_b_1732820284301058052 (12).mp4"))
        assertEquals("Instagram", Links.siteOfFile("some.one_CDUMkliABpa.mp4"))
        assertEquals("Instagram", Links.siteOfFile("some_one_C-1-2345678 (1).mp4"))
    }

    @Test fun namesTheAccount() {
        assertEquals("some.one", Links.account("https://www.instagram.com/some.one/reel/Ab1"))
        assertNull(Links.account("https://www.instagram.com/reel/Ab1"))
        assertNull(Links.account("https://www.instagram.com/p/Ab1"))
        assertEquals("a_b", Links.account("https://x.com/a_b/status/9"))
        assertNull(Links.account("https://x.com/i/status/9"))
        assertNull(Links.account("https://x.com/i/web/status/9"))
    }
}
