package com.clipsave.app

import android.content.ContentProvider
import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.res.AssetFileDescriptor
import android.database.MatrixCursor
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.util.Size
import java.io.FileNotFoundException

/**
 * Hands a saved video to the share screen and the app the user picks. Share screens can't read the
 * gallery entry directly, so without this they show an unnamed, unknown file.
 */
class ClipProvider : ContentProvider() {
    override fun onCreate() = true

    override fun getType(uri: Uri): String = resolver().getType(source(uri)) ?: "video/mp4"

    override fun query(
        uri: Uri, projection: Array<out String>?, selection: String?, args: Array<out String>?, order: String?
    ): MatrixCursor {
        val columns = projection ?: arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)
        val row = columns.map { column ->
            when (column) {
                OpenableColumns.DISPLAY_NAME -> uri.lastPathSegment
                OpenableColumns.SIZE -> resolver().openFileDescriptor(source(uri), "r")?.use { it.statSize }
                DocumentsContract.Document.COLUMN_FLAGS -> DocumentsContract.Document.FLAG_SUPPORTS_THUMBNAIL
                DocumentsContract.Document.COLUMN_MIME_TYPE -> getType(uri)
                else -> null
            }
        }
        return MatrixCursor(columns, 1).apply { addRow(row) }
    }

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        if (mode != "r") throw FileNotFoundException("Read only")
        return resolver().openFileDescriptor(source(uri), "r") ?: throw FileNotFoundException(uri.toString())
    }

    /** Share screens ask for an image version of the video to use as its preview. */
    override fun openTypedAssetFile(uri: Uri, mimeTypeFilter: String, opts: Bundle?): AssetFileDescriptor? {
        if (!mimeTypeFilter.startsWith("image/")) return super.openTypedAssetFile(uri, mimeTypeFilter, opts)
        val thumbnail = resolver().loadThumbnail(source(uri), Size(512, 512), null)
        val pipe = openPipeHelper(uri, "image/jpeg", null, thumbnail) { out, _, _, _, bitmap ->
            // The reader may close early once it has what it needs.
            runCatching {
                ParcelFileDescriptor.AutoCloseOutputStream(out.dup()).use {
                    bitmap?.compress(Bitmap.CompressFormat.JPEG, 90, it)
                }
            }
        }
        return AssetFileDescriptor(pipe, 0, AssetFileDescriptor.UNKNOWN_LENGTH)
    }

    override fun insert(uri: Uri, values: ContentValues?) = null
    override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<out String>?) = 0
    override fun delete(uri: Uri, selection: String?, args: Array<out String>?) = 0

    private fun resolver(): ContentResolver = checkNotNull(context).contentResolver

    private fun source(uri: Uri): Uri {
        val id = uri.pathSegments.firstOrNull()?.toLongOrNull() ?: throw FileNotFoundException(uri.toString())
        return ContentUris.withAppendedId(Gallery.videos, id)
    }

    companion object {
        fun uriFor(context: Context, clip: Clip): Uri = Uri.Builder()
            .scheme(ContentResolver.SCHEME_CONTENT)
            .authority("${context.packageName}.clips")
            .appendPath(clip.id.toString())
            .appendPath(clip.name)
            .build()
    }
}
