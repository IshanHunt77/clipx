package com.clipsave.app

import android.Manifest
import android.app.Activity
import android.content.ClipboardManager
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
import android.widget.ProgressBar
import android.widget.RadioGroup
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView

class MainActivity : Activity() {
    private lateinit var header: View
    private lateinit var link: EditText
    private lateinit var adapter: ClipAdapter
    private lateinit var tabs: RadioGroup
    private var lastClip: String? = null
    private var clips = emptyList<Clip>()
    private var newestId = 0L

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
        tabs = header.findViewById(R.id.tabs)
        savedInstanceState?.let {
            newestId = it.getLong("newestId")
            tabs.check(it.getInt("tab"))
        }
        tabs.setOnCheckedChangeListener { _, _ -> showClips() }
        header.findViewById<Button>(R.id.download).setOnClickListener { save() }
        link.setOnEditorActionListener { _, _, _ -> save(); true }
        header.findViewById<Switch>(R.id.ask).apply {
            isChecked = Prefs(this@MainActivity).askFirst
            setOnCheckedChangeListener { _, on -> Prefs(this@MainActivity).askFirst = on }
        }

        adapter = ClipAdapter(header, { startActivity(PlayerActivity.intent(this, it)) }, ::showMenu)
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
        outState.putLong("newestId", newestId)
        outState.putInt("tab", tabs.checkedRadioButtonId)
    }

    private fun save() {
        val url = Links.find(link.text)
        if (url == null) {
            Toast.makeText(this, "That isn't a link to an X post or a reel", Toast.LENGTH_SHORT).show()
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
        clips = Gallery.recent(this)
        // A newly saved video brings its own tab forward; deleting one leaves the tab alone.
        clips.firstOrNull()?.takeIf { it.id > newestId }?.let {
            newestId = it.id
            tabs.check(if (it.site == "Instagram") R.id.tab_instagram else R.id.tab_x)
        }
        showClips()
    }

    private fun showClips() {
        val site = if (tabs.checkedRadioButtonId == R.id.tab_instagram) "Instagram" else "X"
        val shown = clips.filter { it.site == site }
        adapter.submit(shown)
        header.findViewById<TextView>(R.id.empty).apply {
            text = "Nothing here yet. On $site, tap Share on a video and pick “Save to clipX”."
            visibility = if (shown.isEmpty()) View.VISIBLE else View.GONE
        }
    }

    private fun showMenu(clip: Clip) = showSheet(
        title = clip.who,
        text = "Saved video, ${clip.length}",
        quiet = "Delete",
        primary = "Share",
        onQuiet = { confirmDelete(clip, ::refresh) },
        onPrimary = { share(clip) },
    )
}

fun Activity.clipboardLink(): String? {
    val clip = getSystemService(ClipboardManager::class.java).primaryClip ?: return null
    return if (clip.itemCount == 0) null else Links.find(clip.getItemAt(0).coerceToText(this))
}

fun Activity.needsNotificationPermission() = Build.VERSION.SDK_INT >= 33 &&
    checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
