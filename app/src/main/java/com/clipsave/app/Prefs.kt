package com.clipsave.app

import android.content.Context

class Prefs(context: Context) {
    private val prefs = context.getSharedPreferences("clipsave", Context.MODE_PRIVATE)

    var askFirst: Boolean
        get() = prefs.getBoolean("ask", true)
        set(value) = prefs.edit().putBoolean("ask", value).apply()

    /** The last link sent for download, so it isn't offered again. */
    var lastLink: String?
        get() = prefs.getString("lastLink", null)
        set(value) = prefs.edit().putString("lastLink", value).apply()

    var lastEngineUpdate: Long
        get() = prefs.getLong("engineUpdate", 0)
        set(value) = prefs.edit().putLong("engineUpdate", value).apply()
}
