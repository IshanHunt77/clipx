package com.clipsave.app

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.format.DateUtils
import android.view.View
import android.view.WindowInsets
import android.widget.ImageButton
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import android.widget.VideoView

/** Plays one saved video. Tap the picture to show or hide the controls. */
class PlayerActivity : Activity() {
    private lateinit var video: VideoView
    private lateinit var controls: View
    private lateinit var play: ImageButton
    private lateinit var seek: SeekBar
    private val handler = Handler(Looper.getMainLooper())
    private val hide = Runnable { if (video.isPlaying) controls.visibility = View.GONE }
    private val tick = object : Runnable {
        override fun run() {
            if (!seek.isPressed) showPosition(video.currentPosition)
            handler.postDelayed(this, 200)
        }
    }
    private var position = 0
    private var playing = true

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val clip = Gallery.find(this, intent.getLongExtra(EXTRA_ID, -1))
        if (clip == null) {
            Toast.makeText(this, "That video isn't there any more", Toast.LENGTH_SHORT).show()
            finish()
            return
        }
        setContentView(R.layout.activity_player)
        position = savedInstanceState?.getInt("position") ?: 0
        playing = savedInstanceState?.getBoolean("playing") ?: true
        video = findViewById(R.id.video)
        controls = findViewById(R.id.controls)
        play = findViewById(R.id.play)
        seek = findViewById(R.id.seek)

        findViewById<TextView>(R.id.player_who).text = clip.who
        findViewById<View>(R.id.close).setOnClickListener { finish() }
        findViewById<View>(R.id.player_share).setOnClickListener { share(clip) }
        findViewById<View>(R.id.player_delete).setOnClickListener {
            setPlaying(false)
            confirmDelete(clip) { finish() }
        }
        play.setOnClickListener { setPlaying(!video.isPlaying) }
        findViewById<View>(R.id.player_root).setOnClickListener {
            if (controls.visibility == View.VISIBLE) controls.visibility = View.GONE else showControls()
        }
        seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(bar: SeekBar, value: Int, fromUser: Boolean) {
                if (fromUser) {
                    video.seekTo(value)
                    showPosition(value)
                }
            }
            override fun onStartTrackingTouch(bar: SeekBar) = handler.removeCallbacks(hide)
            override fun onStopTrackingTouch(bar: SeekBar) = showControls()
        })
        controls.setOnApplyWindowInsetsListener { v, insets ->
            if (Build.VERSION.SDK_INT >= 30) {
                val i = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                v.setPadding(i.left, i.top, i.right, i.bottom)
            }
            insets
        }

        video.setOnPreparedListener { player ->
            player.isLooping = true
            seek.max = video.duration.coerceAtLeast(1)
            findViewById<TextView>(R.id.total).text = time(video.duration)
        }
        video.setOnErrorListener { _, _, _ ->
            Toast.makeText(this, "Couldn't play this video", Toast.LENGTH_SHORT).show()
            finish()
            true
        }
        video.setVideoURI(clip.uri)
    }

    override fun onStart() {
        super.onStart()
        if (isFinishing) return
        video.seekTo(position.coerceAtLeast(1)) // 0 would leave a paused video black
        setPlaying(playing)
        handler.post(tick)
    }

    override fun onStop() {
        super.onStop()
        handler.removeCallbacksAndMessages(null)
    }

    override fun onPause() {
        super.onPause()
        if (!::video.isInitialized) return
        position = video.currentPosition
        playing = video.isPlaying
        video.pause()
    }

    override fun onResume() {
        super.onResume()
        if (::video.isInitialized) setPlaying(playing)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("position", position)
        outState.putBoolean("playing", playing)
    }

    private fun setPlaying(on: Boolean) {
        playing = on
        if (on) video.start() else video.pause()
        play.setImageResource(if (on) R.drawable.ic_pause else R.drawable.ic_play)
        play.contentDescription = if (on) "Pause" else "Play"
        showControls()
    }

    private fun showControls() {
        controls.visibility = View.VISIBLE
        handler.removeCallbacks(hide)
        handler.postDelayed(hide, 2500)
    }

    private fun showPosition(ms: Int) {
        seek.progress = ms
        findViewById<TextView>(R.id.elapsed).text = time(ms)
    }

    private fun time(ms: Int) = DateUtils.formatElapsedTime(ms.coerceAtLeast(0) / 1000L)

    companion object {
        private const val EXTRA_ID = "id"

        fun intent(context: Context, clip: Clip): Intent =
            Intent(context, PlayerActivity::class.java).putExtra(EXTRA_ID, clip.id)
    }
}
