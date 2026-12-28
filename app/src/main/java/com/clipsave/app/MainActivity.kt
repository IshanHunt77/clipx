package com.clipsave.app

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.text.SpannableString
import android.text.style.ForegroundColorSpan
import android.view.View
import android.view.WindowInsets
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.PopupMenu
import android.widget.ProgressBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView

class MainActivity : Activity() {
    private lateinit var header: View
    private lateinit var link: EditText
    private lateinit var adapter: ClipAdapter
    private var lastClip: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        val list = findViewById<RecyclerView>(R.id.root)
        val columns = (resources.configuration.screenWidthDp / 180).coerceAtLeast(2)
        list.layoutManager = GridLayoutManager(this, columns).apply {
            spanSizeLookup = object : GridLayoutManager.SpanSizeLookup() {
                override fun getSpanSize(position: Int) = if (position == 0) columns else 1
            }
        }
        header = layoutInflater.inflate(R.layout.header, list, false)
        link = header.findViewById(R.id.link)
        lastClip = savedInstanceState?.getString("lastClip")
        savedInstanceState?.getString("link")?.let { link.setText(it) }

        header.findViewById<TextView>(R.id.title).text = SpannableString(getString(R.string.app_name)).apply {
            setSpan(ForegroundColorSpan(getColor(R.color.accent)), length - 1, length, 0)
        }
        header.findViewById<Button>(R.id.download).setOnClickListener { save() }
        link.setOnEditorActionListener { _, _, _ -> save(); true }
        header.findViewById<Switch>(R.id.ask).apply {
            isChecked = Prefs(this@MainActivity).askFirst
            setOnCheckedChangeListener { _, on -> Prefs(this@MainActivity).askFirst = on }
        }

        adapter = ClipAdapter(header, ::open, ::showMenu)
        list.adapter = adapter
        list.itemAnimator = null

        val edge = (14 * resources.displayMetrics.density).toInt()
        list.clipToPadding = false
        list.setPadding(edge, 0, edge, edge)
        list.setOnApplyWindowInsetsListener { v, insets ->
            if (Build.VERSION.SDK_INT >= 30) {
                val i = insets.getInsets(
                    WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout() or WindowInsets.Type.ime()
                )
                v.setPadding(i.left + edge, i.top, i.right + edge, i.bottom + edge)
            }
            insets
        }

        if (needsNotificationPermission()) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 0)
        }
    }

    override fun onStart() {
        super.onStart()
        Downloads.listener = ::showStatus
        showStatus()
        refresh()
    }

    override fun onStop() {
        Downloads.listener = null
        super.onStop()
    }

    override fun onDestroy() {
        adapter.close()
        super.onDestroy()
    }

    /** Android only lets an app read the clipboard while it has focus. */
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus) return
        val url = clipboardLink() ?: return
        if (url != lastClip && url != Prefs(this).lastLink) {
            lastClip = url
            link.setText(url)
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("lastClip", lastClip)
        outState.putString("link", link.text.toString())
    }

    private fun save() {
        val url = Links.find(link.text)
        if (url == null) {
            Toast.makeText(this, "That isn't a link to an X post", Toast.LENGTH_SHORT).show()
            return
        }
        DownloadService.start(this, url)
        link.text.clear()
        link.clearFocus()
        getSystemService(InputMethodManager::class.java)
            .hideSoftInputFromWindow(link.windowToken, 0)
    }

    private fun showStatus() {
        val status = Downloads.status
        val card = header.findViewById<View>(R.id.status)
        val wasRunning = card.tag == true
        card.tag = status?.jobId != null
        card.visibility = if (status == null) View.GONE else View.VISIBLE
        if (wasRunning && status?.jobId == null) refresh()
        if (status == null) return

        header.findViewById<TextView>(R.id.status_text).text = status.text
        header.findViewById<ProgressBar>(R.id.status_bar).apply {
            visibility = if (status.jobId == null) View.GONE else View.VISIBLE
            isIndeterminate = status.percent < 0
            progress = status.percent.coerceAtLeast(0)
        }
        header.findViewById<Button>(R.id.status_action).apply {
            text = if (status.jobId == null) "OK" else "Cancel"
            setOnClickListener {
                if (status.jobId == null) Downloads.update(null) else DownloadService.cancel(this@MainActivity, status.jobId)
            }
        }
    }

    private fun refresh() {
        val clips = Gallery.recent(this)
        adapter.submit(clips)
        header.findViewById<View>(R.id.empty).visibility = if (clips.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun open(clip: Clip) {
        val view = Intent(Intent.ACTION_VIEW).setDataAndType(clip.uri, "video/*")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        try {
            startActivity(view)
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(this, "No video player found", Toast.LENGTH_SHORT).show()
        }
    }

    private fun showMenu(clip: Clip, anchor: View) {
        PopupMenu(this, anchor).apply {
            menu.add("Share").setOnMenuItemClickListener { share(clip); true }
            menu.add("Delete").setOnMenuItemClickListener { confirmDelete(clip); true }
            show()
        }
    }

    private fun share(clip: Clip) {
        val send = Intent(Intent.ACTION_SEND).setType("video/*").putExtra(Intent.EXTRA_STREAM, clip.uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        send.clipData = ClipData.newRawUri(null, clip.uri)
        startActivity(Intent.createChooser(send, null))
    }

    private fun confirmDelete(clip: Clip) {
        AlertDialog.Builder(this)
            .setTitle("Delete this video?")
            .setMessage("It'll be gone from your gallery too.")
            .setPositiveButton("Delete") { _, _ ->
                val deleted = runCatching { contentResolver.delete(clip.uri, null, null) }.isSuccess
                if (!deleted) Toast.makeText(this, "Couldn't delete it", Toast.LENGTH_SHORT).show()
                refresh()
            }
            .setNegativeButton("Keep", null)
            .show()
    }
}

fun Activity.clipboardLink(): String? {
    val clip = getSystemService(ClipboardManager::class.java).primaryClip ?: return null
    return if (clip.itemCount == 0) null else Links.find(clip.getItemAt(0).coerceToText(this))
}

fun Activity.needsNotificationPermission() = Build.VERSION.SDK_INT >= 33 &&
    checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
