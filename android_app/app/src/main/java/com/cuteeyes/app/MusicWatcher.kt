package com.cuteeyes.app

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.media.audiofx.Visualizer
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper

/**
 * Watches whether music is playing on the phone (Spotify, YouTube Music, any player),
 * using the notification access IRIS already has. IRIS then puts on headphones.
 *
 * "Dance to the beat" (optional, needs the microphone permission because Android's audio
 * Visualizer asks for it - nothing is recorded or stored): listens to the bass of what the
 * phone is playing and sends IRIS a "beat" for every kick, so it nods in time.
 * Some phones give the Visualizer silence; IRIS then just grooves at a steady tempo.
 */
object MusicWatcher {
    private var ctx: Context? = null
    private var msm: MediaSessionManager? = null
    private val controllers = mutableListOf<MediaController>()
    private val main = Handler(Looper.getMainLooper())
    private var playing = false
    private var visualizer: Visualizer? = null

    private var avg = 0.0
    private var lastBeat = 0L

    private val sessionsListener = MediaSessionManager.OnActiveSessionsChangedListener { list ->
        attach(list ?: emptyList())
    }

    private val callback = object : MediaController.Callback() {
        override fun onPlaybackStateChanged(state: PlaybackState?) = evaluate()
        override fun onSessionDestroyed() = evaluate()
    }

    /** Called when notification access is connected. */
    fun start(context: Context) {
        val app = context.applicationContext
        ctx = app
        if (msm != null) return
        val m = app.getSystemService(MediaSessionManager::class.java) ?: return
        val me = ComponentName(app, IrisNotificationListener::class.java)
        try {
            m.addOnActiveSessionsChangedListener(sessionsListener, me, main)
            msm = m
            attach(m.getActiveSessions(me))
        } catch (e: SecurityException) {
            // notification access not granted (yet)
        }
    }

    fun stop() {
        try {
            msm?.removeOnActiveSessionsChangedListener(sessionsListener)
        } catch (_: Exception) {
        }
        msm = null
        controllers.forEach { it.unregisterCallback(callback) }
        controllers.clear()
        stopBeats()
        if (playing) {
            playing = false
            Iris.onMusic(false)
        }
    }

    val isPlaying: Boolean get() = playing

    /** "Dance to the beat" was switched on/off. */
    fun refresh() {
        stopBeats()
        if (playing) startBeats()
    }

    private fun attach(list: List<MediaController>) {
        controllers.forEach { it.unregisterCallback(callback) }
        controllers.clear()
        for (c in list) {
            c.registerCallback(callback, main)
            controllers.add(c)
        }
        evaluate()
    }

    private fun evaluate() {
        val now = controllers.any { it.playbackState?.state == PlaybackState.STATE_PLAYING }
        if (now == playing) return
        playing = now
        Iris.onMusic(now)
        if (now) startBeats() else stopBeats()
    }

    // ------------------------------------------------------------ beats

    private fun startBeats() {
        val c = ctx ?: return
        if (!Iris.beatSync.value) return
        if (c.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) return
        try {
            val v = Visualizer(0)                         // 0 = everything the phone is playing
            v.setCaptureSize(Visualizer.getCaptureSizeRange()[1].coerceAtMost(1024))
            v.setDataCaptureListener(object : Visualizer.OnDataCaptureListener {
                override fun onWaveFormDataCapture(vis: Visualizer?, waveform: ByteArray?, samplingRate: Int) {}
                override fun onFftDataCapture(vis: Visualizer?, fft: ByteArray?, samplingRate: Int) {
                    if (fft != null) onFft(fft)
                }
            }, Visualizer.getMaxCaptureRate(), false, true)
            v.setEnabled(true)
            visualizer = v
            avg = 0.0
        } catch (e: Exception) {
            visualizer = null                             // not supported on this phone: steady groove instead
        }
    }

    private fun stopBeats() {
        try {
            visualizer?.setEnabled(false)
            visualizer?.release()
        } catch (_: Exception) {
        }
        visualizer = null
    }

    /** Bass energy jumps above its recent average = a beat. */
    private fun onFft(fft: ByteArray) {
        var e = 0.0
        val bins = minOf(8, fft.size / 2 - 1)
        for (k in 1..bins) {
            val re = fft[2 * k].toDouble()
            val im = fft[2 * k + 1].toDouble()
            e += re * re + im * im
        }
        val now = System.currentTimeMillis()
        val isBeat = avg > 0 && e > avg * 1.45 && e > 200 && now - lastBeat > 280
        avg = if (avg == 0.0) e else avg * 0.92 + e * 0.08
        if (isBeat) {
            lastBeat = now
            Iris.sendBeat()
        }
    }
}
