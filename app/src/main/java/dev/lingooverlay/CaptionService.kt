package dev.lingooverlay

import android.Manifest
import android.app.*
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.media.*
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class CaptionService : Service() {
    private val main = Handler(Looper.getMainLooper())
    private val workers = Executors.newFixedThreadPool(2)
    private val pipeline = CaptionPipeline(SystemClock::elapsedRealtime)
    private var overlay: CaptionOverlay? = null
    private var projection: MediaProjection? = null
    @Volatile private var closed = false
    @Volatile private var lastSound = 0L
    private var lastCaption = 0L
    private var ready = false
    private var displayed = 0
    private var decodeMs = 0L
    private var showingHint = false
    private val callback = object : MediaProjection.Callback() {
        override fun onStop() = finishSession("Sharing ended")
    }

    override fun onBind(intent: Intent?) = null

    override fun dump(fd: java.io.FileDescriptor, writer: java.io.PrintWriter, args: Array<out String>) {
        writer.println("Decoder ready=$ready captions=$displayed lastDecodeMs=$decodeMs")
    }

    @Suppress("DEPRECATION")
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == STOP || intent == null) {
            finishSession("Captions stopped")
            return START_NOT_STICKY
        }
        if (projection != null || closed) return START_NOT_STICKY
        try {
            startForeground(1, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
            val grant = checkNotNull(intent.getParcelableExtra<Intent>("grant"))
            val token = checkNotNull(getSystemService(MediaProjectionManager::class.java)
                .getMediaProjection(Activity.RESULT_OK, grant))
            projection = token
            token.registerCallback(callback, main)
            overlay = CaptionOverlay(this)
            Session.update(true, "Loading offline model…")
            val prefs = getSharedPreferences("style", MODE_PRIVATE)
            val language = prefs.getString("language", "tl") ?: "tl"
            val vocabulary = Vocabulary(prefs.getString("terms", "").orEmpty())
            workers.execute { recognize(language, vocabulary) }
            workers.execute { record(token) }
            main.post(tick)
        } catch (_: Exception) {
            finishSession("Could not start. Check overlay and audio permissions.")
        }
        return START_NOT_STICKY
    }

    private fun notification(): Notification {
        val channel = "captions"
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(channel, "Live captions", NotificationManager.IMPORTANCE_LOW)
        )
        val stop = PendingIntent.getService(this, 1,
            Intent(this, CaptionService::class.java).setAction(STOP), PendingIntent.FLAG_IMMUTABLE)
        val open = PendingIntent.getActivity(this, 0,
            Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(this, channel)
            .setContentTitle("LingoOverlay is listening to playback")
            .setContentText("Audio stays on this device")
            .setSmallIcon(R.drawable.ic_caption)
            .setOngoing(true).setContentIntent(open)
            .addAction(Notification.Action.Builder(null, "Stop captions", stop).build()).build()
    }

    private fun record(token: MediaProjection) {
        var recorder: AudioRecord? = null
        try {
            if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                error("Missing audio permission")
            }
            val config = AudioPlaybackCaptureConfiguration.Builder(token)
                .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
                .addMatchingUsage(AudioAttributes.USAGE_GAME)
                .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN).build()
            val format = AudioFormat.Builder().setSampleRate(CaptionPipeline.RATE)
                .setChannelMask(AudioFormat.CHANNEL_IN_MONO)
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT).build()
            val min = AudioRecord.getMinBufferSize(format.sampleRate, format.channelMask, format.encoding)
            recorder = AudioRecord.Builder().setAudioFormat(format)
                .setAudioPlaybackCaptureConfig(config).setBufferSizeInBytes(maxOf(32000, min * 2)).build()
            if (closed) return
            recorder.startRecording()
            check(recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING)
            val pcm = ShortArray(1600)
            while (!closed) {
                val n = recorder.read(pcm, 0, pcm.size, AudioRecord.READ_NON_BLOCKING)
                check(n >= 0)
                if (n == 0) {
                    Thread.sleep(20)
                    continue
                }
                pipeline.accept(pcm, n)
                if ((0 until n).any { pcm[it] > 150 || pcm[it] < -150 }) {
                    lastSound = SystemClock.elapsedRealtime()
                }
            }
        } catch (_: Exception) {
            main.post { finishSession("Playback capture stopped. Check audio access.") }
        } finally {
            runCatching { recorder?.stop() }
            recorder?.release()
        }
    }

    private fun recognize(language: String, vocabulary: Vocabulary) {
        try {
            DecoderGate.runExclusive {
                if (!closed) runDecoder(language, vocabulary)
            }
        } catch (_: Exception) {
            main.post { finishSession("Recognition stopped. Try starting again.") }
        } catch (_: LinkageError) {
            main.post { finishSession("This phone could not load the decoder.") }
        }
    }

    private fun runDecoder(language: String, vocabulary: Vocabulary) {
        Whisper(assets).use { engine ->
            val captions = Captions()
            main.post {
                if (!closed) {
                    ready = true
                    lastSound = SystemClock.elapsedRealtime()
                    display("Listening for playback…")
                    Session.update(true, "Listening to playback")
                }
            }
            while (!closed) {
                val window = pipeline.pending.poll(400, TimeUnit.MILLISECONDS) ?: continue
                if (closed || !window.fresh(SystemClock.elapsedRealtime())) continue
                val started = SystemClock.elapsedRealtime()
                val raw = engine.transcribe(window.samples, language)
                val duration = SystemClock.elapsedRealtime() - started
                val corrected = vocabulary.correct(raw)
                main.post {
                    if (closed || !window.fresh(SystemClock.elapsedRealtime())) return@post
                    val text = captions.next(corrected, window.endSample, window.sharedAudio)
                    decodeMs = duration
                    if (text.isNotBlank()) {
                        displayed++
                        display(text)
                    }
                }
            }
        }
    }

    private fun display(text: String) {
        lastCaption = SystemClock.elapsedRealtime()
        showingHint = false
        overlay?.show(text)
    }

    private val tick = object : Runnable {
        override fun run() {
            if (closed) return
            if (!Settings.canDrawOverlays(this@CaptionService)) {
                finishSession("Overlay permission was removed")
                return
            }
            val now = SystemClock.elapsedRealtime()
            if (ready && now - lastCaption > 5000) {
                val hint = idleText(now - lastSound)
                if (lastCaption != 0L || showingHint != hint.isNotEmpty()) {
                    overlay?.show(hint)
                    showingHint = hint.isNotEmpty()
                    lastCaption = 0L
                }
            }
            main.postDelayed(this, 500)
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        overlay?.rotate()
    }

    private fun finishSession(message: String) {
        if (closed) return
        closed = true
        main.removeCallbacksAndMessages(null)
        workers.shutdownNow()
        runCatching { overlay?.remove() }
        overlay = null
        projection?.unregisterCallback(callback)
        runCatching { projection?.stop() }
        projection = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        Session.update(false, message)
        stopSelf()
    }

    override fun onDestroy() {
        finishSession("Captions stopped")
        super.onDestroy()
    }

    companion object {
        const val STOP = "dev.lingooverlay.STOP"
    }
}
