package com.clipsave.app

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.text.format.DateUtils
import android.webkit.MimeTypeMap
import java.io.File
import java.io.IOException

data class Clip(val id: Long, val name: String, val durationMs: Long) {
    val uri: Uri get() = ContentUris.withAppendedId(Gallery.videos, id)

    val length: String get() = DateUtils.formatElapsedTime(durationMs / 1000)

    /** Files are named account_videoId.mp4. */
    val who: String get() = "@" + name.substringBeforeLast('_')

    /** "X" or "Instagram". */
    val site: String get() = Links.siteOfFile(name)
}

object Gallery {
    val videos: Uri = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
    private val folder = "${Environment.DIRECTORY_MOVIES}/clipX/"
    private val oldFolder = "${Environment.DIRECTORY_MOVIES}/ClipSave/" // used before the rename

    /** Videos this app saved, newest first. Android hides other apps' files without extra permission. */
    fun recent(context: Context): List<Clip> =
        query(context, "${MediaStore.Video.Media.RELATIVE_PATH} IN (?, ?)", arrayOf(folder, oldFolder))

    fun find(context: Context, id: Long): Clip? =
        query(context, "${MediaStore.Video.Media._ID} = ?", arrayOf(id.toString())).firstOrNull()

    private fun query(context: Context, where: String, args: Array<String>): List<Clip> {
        val columns = arrayOf(
            MediaStore.Video.Media._ID, MediaStore.Video.Media.DISPLAY_NAME, MediaStore.Video.Media.DURATION
        )
        return context.contentResolver.query(
            videos, columns, where, args,
            "${MediaStore.Video.Media.DATE_ADDED} DESC, ${MediaStore.Video.Media._ID} DESC"
        )?.use { c ->
            buildList { while (c.moveToNext()) add(Clip(c.getLong(0), c.getString(1).orEmpty(), c.getLong(2))) }
        }.orEmpty()
    }

    /** Copies a finished video into Movies/clipX, where gallery apps pick it up. */
    fun save(context: Context, file: File): Uri {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, file.name)
            put(
                MediaStore.Video.Media.MIME_TYPE,
                MimeTypeMap.getSingleton().getMimeTypeFromExtension(file.extension.lowercase()) ?: "video/mp4"
            )
            put(MediaStore.Video.Media.RELATIVE_PATH, folder)
            put(MediaStore.Video.Media.IS_PENDING, 1)
        }
        val uri = resolver.insert(videos, values)
            ?: throw IOException("Couldn't create the gallery entry")
        try {
            (resolver.openOutputStream(uri) ?: throw IOException("Couldn't write to the gallery")).use { out ->
                file.inputStream().use { it.copyTo(out) }
            }
            resolver.update(uri, ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }, null, null)
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            throw e
        }
        return uri
    }
}
