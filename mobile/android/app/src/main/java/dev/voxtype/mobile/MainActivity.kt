package dev.voxtype.mobile

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast

/**
 * The mobile home screen: paste a key, pick a model, record and copy — and set
 * up the Voxtype voice key so any app's keyboard gets a hold-to-talk bar.
 * No third-party HTTP client, no analytics, no tracking.
 */
class MainActivity : Activity() {

    private var recording = false
    private var recorder: android.media.MediaRecorder? = null

    // maxAmplitude() reports the maximum since the previous query, so a single
    // query at the end only sees the last moment of the hold — on some devices
    // that window reads near zero even after a full sentence. Poll while
    // recording instead and keep the highest sample.
    private val peakPoller = Handler(Looper.getMainLooper())
    private var peakSoFar = 0
    private val peakTick = object : Runnable {
        override fun run() {
            if (!recording) return
            val sample = Transcriber.samplePeak(recorder)
            if (sample > peakSoFar) peakSoFar = sample
            peakPoller.postDelayed(this, 150)
        }
    }
    private lateinit var clip: java.io.File
    private lateinit var prefs: SharedPreferences

    private lateinit var apiKey: EditText
    private lateinit var model: Spinner
    private lateinit var hinglish: CheckBox
    private lateinit var record: Button
    private lateinit var status: TextView
    private lateinit var transcript: TextView
    private lateinit var copy: Button
    private lateinit var voiceSetup: Button
    private lateinit var voiceState: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        prefs = getSharedPreferences(Transcriber.PREFS, Context.MODE_PRIVATE)
        migrateOldPrefs()

        apiKey = findViewById(R.id.apiKey)
        model = findViewById(R.id.model)
        hinglish = findViewById(R.id.hinglish)
        record = findViewById(R.id.record)
        status = findViewById(R.id.status)
        transcript = findViewById(R.id.transcript)
        copy = findViewById(R.id.copy)
        voiceSetup = findViewById(R.id.voiceSetup)
        voiceState = findViewById(R.id.voiceState)

        model.adapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            listOf("whisper-large-v3-turbo", "whisper-large-v3"),
        )
        apiKey.setText(prefs.getString(Transcriber.KEY_API, ""))
        model.setSelection(maxOf(0, (model.adapter as ArrayAdapter<String>).getPosition(Transcriber.model(this))))
        hinglish.isChecked = Transcriber.hinglish(this)
        hinglish.setOnCheckedChangeListener { _, checked ->
            prefs.edit().putBoolean(Transcriber.KEY_HINGLISH, checked).apply()
        }

        clip = java.io.File(cacheDir, "voxtype-clip.m4a")

        record.setOnClickListener {
            if (recording) stopRecording() else startRecording()
        }
        copy.setOnClickListener { copyTranscript() }
        voiceSetup.setOnClickListener { startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)) }
    }

    override fun onResume() {
        super.onResume()
        refreshVoiceKeyState()
    }

    /** Settings saved before the voice key existed lived in an activity-private file; carry them over. */
    private fun migrateOldPrefs() {
        if (!prefs.getString(Transcriber.KEY_API, "").isNullOrEmpty()) return
        val legacy = getPreferences(Context.MODE_PRIVATE)
        val oldKey = legacy.getString(Transcriber.KEY_API, "") ?: ""
        if (oldKey.isNotEmpty()) {
            Transcriber.save(this, oldKey, legacy.getString(Transcriber.KEY_MODEL, Transcriber.DEFAULT_MODEL)
                ?: Transcriber.DEFAULT_MODEL)
        }
    }

    private fun refreshVoiceKeyState() {
        val manager = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        val enabled = manager.enabledInputMethodList.any { it.packageName == packageName }
        voiceState.text = getString(if (enabled) R.string.voice_key_state_on else R.string.voice_key_state_off)
        voiceSetup.visibility = if (enabled) View.INVISIBLE else View.VISIBLE
    }

    private fun currentKey(): String = apiKey.text.toString().trim()

    private fun startRecording() {
        if (currentKey().isEmpty()) {
            toast(getString(R.string.missing_key))
            return
        }
        if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(android.Manifest.permission.RECORD_AUDIO), 1)
            return
        }
        try {
            val media = Transcriber.newRecorder(this, clip)
            media.start()
            recorder = media
            recording = true
            peakSoFar = 0
            peakPoller.post(peakTick)
            record.text = getString(R.string.stop)
            status.text = getString(R.string.listening)
        } catch (e: Exception) {
            recorder?.release()
            recorder = null
            toast("Recorder failed: ${e.message}")
        }
    }

    private fun stopRecording() {
        peakPoller.removeCallbacks(peakTick)
        recording = false
        record.text = getString(R.string.record)
        val media = recorder
        recorder = null
        val heldPeak = peakSoFar
        try {
            media?.stop()
        } catch (_: Exception) {
            // stop() throws when nothing was captured; the file is unusable either way.
        } finally {
            media?.release()
        }
        status.text = getString(R.string.transcribing)
        val key = currentKey()
        val modelId = model.selectedItem.toString()
        Thread { gateAndTranscribe(key, modelId, heldPeak) }.start()
    }

    /** The speech gate runs off the main thread because it decodes the clip:
        MediaRecorder's amplitude reading stays 0 on some devices no matter
        how loud the room was, so the true level comes from the audio itself. */
    private fun gateAndTranscribe(key: String, modelId: String, heldPeak: Int) {
        val peak = maxOf(heldPeak, Transcriber.measuredPeak(clip))
        if (!Transcriber.caughtSpeech(peak, clip)) {
            // Silence in, garbage out: a quiet clip only produces hallucinated
            // text, so say so instead of typing nonsense. The measured duration
            // and peak make a wrong rejection diagnosable from a screenshot.
            runOnUiThread {
                status.text = getString(R.string.no_speech_detail,
                    Transcriber.gateSummary(peak, clip))
            }
            return
        }
        transcribe(key, modelId)
    }

    private fun transcribe(key: String, modelId: String) {
        try {
            val text = Transcriber.upload(clip, key, modelId, hinglish.isChecked)
            Transcriber.save(this, key, modelId)
            runOnUiThread {
                transcript.text = text
                status.text = getString(R.string.done)
            }
        } catch (e: Exception) {
            runOnUiThread {
                status.text = getString(R.string.failed)
                toast(e.message ?: "Upload failed")
            }
        }
    }

    private fun copyTranscript() {
        val text = transcript.text.toString()
        if (text.isBlank()) {
            toast(getString(R.string.nothing_to_copy))
            return
        }
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("transcript", text))
        toast(getString(R.string.copied))
    }

    private fun toast(message: String) {
        runOnUiThread { Toast.makeText(this, message, Toast.LENGTH_SHORT).show() }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray,
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 1 && grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) {
            startRecording()
        } else {
            toast(getString(R.string.missing_permission))
        }
    }
}
