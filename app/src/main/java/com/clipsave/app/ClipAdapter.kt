package com.clipsave.app

import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.text.format.DateUtils
import android.util.LruCache
import android.util.Size
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import java.util.concurrent.Executors

/** The page: a fixed header followed by a grid of saved videos. */
class ClipAdapter(
    private val header: View,
    private val onOpen: (Clip) -> Unit,
    private val onMore: (Clip, View) -> Unit,
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
    private class Header(view: View) : RecyclerView.ViewHolder(view)
    private class Item(view: View) : RecyclerView.ViewHolder(view) {
        val thumb: ImageView = view.findViewById(R.id.thumb)
        val who: TextView = view.findViewById(R.id.who)
        val length: TextView = view.findViewById(R.id.length)
        val more: View = view.findViewById(R.id.more)
    }

    private val loader = Executors.newFixedThreadPool(2)
    private val main = Handler(Looper.getMainLooper())
    private val thumbs = LruCache<Long, Bitmap>(40)
    private var clips = emptyList<Clip>()

    fun submit(new: List<Clip>) {
        if (new == clips) return
        val old = clips.size
        clips = new
        // Leave the header alone so the link field keeps its focus and text.
        notifyItemRangeRemoved(1, old)
        notifyItemRangeInserted(1, new.size)
    }

    fun close() = loader.shutdownNow()

    override fun getItemCount() = clips.size + 1
    override fun getItemViewType(position: Int) = if (position == 0) 0 else 1

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder =
        if (viewType == 0) Header(header).apply { setIsRecyclable(false) }
        else Item(LayoutInflater.from(parent.context).inflate(R.layout.item_clip, parent, false))

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        if (holder !is Item) return
        val clip = clips[position - 1]
        holder.who.text = clip.who
        holder.length.text = DateUtils.formatElapsedTime(clip.durationMs / 1000)
        holder.itemView.contentDescription = "Play video from ${clip.who}"
        holder.itemView.setOnClickListener { onOpen(clip) }
        holder.itemView.setOnLongClickListener { onMore(clip, holder.more); true }
        holder.more.setOnClickListener { onMore(clip, it) }

        holder.thumb.tag = clip.id
        holder.thumb.setImageBitmap(thumbs[clip.id])
        if (thumbs[clip.id] == null) {
            val resolver = holder.itemView.context.applicationContext.contentResolver
            loader.execute {
                val bitmap = runCatching { resolver.loadThumbnail(clip.uri, Size(512, 512), null) }.getOrNull()
                    ?: return@execute
                main.post {
                    thumbs.put(clip.id, bitmap)
                    if (holder.thumb.tag == clip.id) holder.thumb.setImageBitmap(bitmap)
                }
            }
        }
    }
}
