package com.clipsave.app

/** What the main screen shows about the current download. Main thread only. */
object Downloads {
    /** [jobId] is set while a download is running; a null one means [text] is a final error message. */
    class Status(val text: String, val percent: Int = -1, val jobId: Int? = null)

    var status: Status? = null
        private set
    var listener: (() -> Unit)? = null

    fun update(new: Status?) {
        status = new
        listener?.invoke()
    }
}
