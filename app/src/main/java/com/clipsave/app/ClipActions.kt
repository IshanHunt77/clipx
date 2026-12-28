package com.clipsave.app

import android.app.Activity
import android.content.ClipData
import android.content.Intent
import android.widget.Toast

fun Activity.share(clip: Clip) {
    val uri = ClipProvider.uriFor(this, clip)
    val send = Intent(Intent.ACTION_SEND)
        .setType(contentResolver.getType(uri))
        .putExtra(Intent.EXTRA_STREAM, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    send.clipData = ClipData.newUri(contentResolver, clip.name, uri)
    startActivity(Intent.createChooser(send, null))
}

fun Activity.confirmDelete(clip: Clip, onDeleted: () -> Unit) = showSheet(
    title = "Delete this video?",
    text = "It’ll be gone from your gallery too.",
    quiet = "Keep",
    primary = "Delete",
) {
    val deleted = runCatching { contentResolver.delete(clip.uri, null, null) }.isSuccess
    if (deleted) onDeleted() else Toast.makeText(this, "Couldn't delete it", Toast.LENGTH_SHORT).show()
}
