package com.clipsave.app

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.Toast

/** Asks "Save this video?" for a shared link, or for the copied link when opened from the tile. */
class PromptActivity : Activity() {
    private var handled = false
    private var url: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (intent.action == Intent.ACTION_SEND) {
            handled = true
            handle(Links.find(intent.getCharSequenceExtra(Intent.EXTRA_TEXT)), "No X or Instagram video link in what you shared")
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && !handled) {
            handled = true
            handle(clipboardLink(), "Copy a link to an X post or a reel first")
        }
    }

    private fun handle(found: String?, missing: String) {
        url = found
        if (found == null) {
            Toast.makeText(this, missing, Toast.LENGTH_SHORT).show()
            finish()
        } else if (!Prefs(this).askFirst) {
            accept()
        } else {
            ask(found)
        }
    }

    private fun ask(link: String) = showSheet(
        title = "Save this video?",
        text = Links.account(link)?.let { "From @$it" } ?: "From ${Links.site(link)}",
        quiet = "Nah",
        primary = "Yes, save it",
        onQuiet = ::finish,
        onDismiss = ::finish,
        onPrimary = ::accept,
    )

    private fun accept() {
        if (needsNotificationPermission()) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 0)
        } else {
            begin()
        }
    }

    // Downloads work without the permission; the user just won't see progress.
    override fun onRequestPermissionsResult(code: Int, permissions: Array<out String>, results: IntArray) = begin()

    private fun begin() {
        url?.let {
            DownloadService.start(this, it)
            Toast.makeText(this, "On it. Saving in the background", Toast.LENGTH_SHORT).show()
        }
        finish()
    }
}
