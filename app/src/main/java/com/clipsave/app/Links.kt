package com.clipsave.app

/** Finds a downloadable post link inside shared or copied text. */
object Links {
    /** To support another site (such as Instagram reels), add its post-link pattern here. */
    private val supported = listOf(
        Regex("""https?://(?:(?:www|mobile|m)\.)?(?:x|twitter)\.com/(?:i/web|\w+)/status/\d+""", RegexOption.IGNORE_CASE),
    )

    fun find(text: CharSequence?): String? =
        text?.let { t -> supported.firstNotNullOfOrNull { it.find(t)?.value } }

    /** The account in a post link, or null for links like x.com/i/status/1 that don't name one. */
    fun account(link: String): String? =
        link.substringAfter("://").split('/').getOrNull(1)?.takeUnless { it == "i" }
}
