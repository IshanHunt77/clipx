package com.clipsave.app

/** Finds a downloadable post link inside shared or copied text. */
object Links {
    /** To support another site, add its post-link pattern here. */
    private val supported = listOf(
        Regex("""https?://(?:(?:www|mobile|m)\.)?(?:x|twitter)\.com/(?:i/web|\w+)/status/\d+""", RegexOption.IGNORE_CASE),
        // "/reels/audio/…" is a page about a sound, not a video.
        Regex("""https?://(?:www\.)?instagram\.com/(?:[\w.]+/)?(?:reels?/(?!audio/)|p/|tv/)[\w-]+""", RegexOption.IGNORE_CASE),
    )
    private val notAccounts = setOf("i", "reel", "reels", "p", "tv")

    fun find(text: CharSequence?): String? =
        text?.let { t -> supported.firstNotNullOfOrNull { it.find(t)?.value } }

    /** The account in a post link, or null for links like x.com/i/status/1 or a reel's that don't name one. */
    fun account(link: String): String? =
        link.substringAfter("://").split('/').getOrNull(1)?.takeUnless { it.lowercase() in notAccounts }

    /** The site a link is from, as people call it. */
    fun site(link: String): String = if (link.contains("instagram.com/", ignoreCase = true)) "Instagram" else "X"

    /** The site a saved file came from: X video ids are all digits, Instagram's aren't. */
    fun siteOfFile(name: String): String = if (xFile.containsMatchIn(name)) "X" else "Instagram"
    private val xFile = Regex("""_\d+(?: \(\d+\))?\.\w+$""")
}
