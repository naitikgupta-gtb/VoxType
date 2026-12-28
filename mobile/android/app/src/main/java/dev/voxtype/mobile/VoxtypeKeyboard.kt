package dev.voxtype.mobile

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.inputmethodservice.InputMethodService
import android.media.MediaRecorder
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import java.io.File

/**
 * The Voxtype voice key: a slim ember bar that lives on any phone keyboard.
 * Hold the key, talk, let go — the transcript lands in the field you were
 * typing in, and the "Switch" button takes you back to your usual keyboard.
 */
class VoxtypeKeyboard : InputMethodService() {

    private var recorder: MediaRecorder? = null
    private var recording = false
    private lateinit var clip: File
    private lateinit var micButton: Button
    private lateinit var statusLine: TextView
    private val ui = Handler(Looper.getMainLooper())

    override fun onCreate() {
        super.onCreate()
        clip = File(cacheDir, "voxtype-voice-key.m4a")
    }

    override fun onCreateInputView(): View {
        val density = resources.displayMetrics.density
        val pad = (12 * density).toInt()
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(PAPER)
            setPadding(pad, pad / 2, pad, pad / 2)
        }
        val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        micButton = Button(this).apply {
            text = getString(R.string.voice_key_hold)
            isAllCaps = false
            setTextColor(CREAM_TEXT)
            setTextSize(16f)
            setBackgroundResource(R.drawable.pill_button)
            setOnTouchListener { view, event ->
                when (event.actionMasked) {
                    android.view.MotionEvent.ACTION_DOWN -> {
                        view.isPressed = true
                        view.performClick()
                        startRecording()
                        true
                    }
                    android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> {
                        view.isPressed = false
                        stopAndInsert()
                        true
                    }
                    else -> false
                }
            }
        }
        top.addView(micButton, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        top.addView(Button(this, null, android.R.attr.borderlessButtonStyle).apply {
            text = getString(R.string.voice_key_switch)
            isAllCaps = false
            setTextColor(INK)
            setOnClickListener { switchKeyboard() }
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        row.addView(top, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT))
        statusLine = TextView(this).apply {
            text = getString(R.string.voice_key_ready)
            setTextColor(SOFT)
            setTextSize(12f)
            setPadding((4 * density).toInt(), (6 * density).toInt(), 0, 0)
        }
        row.addView(statusLine, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT))
        return row
    }

    private fun startRecording() {
        val key = Transcriber.apiKey(this)
        if (key.isEmpty()) {
            status(getString(R.string.voice_key_need_key))
            return
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            status(getString(R.string.voice_key_need_mic))
            return
        }
        if (recording) return
        try {
            recorder = Transcriber.newRecorder(this, clip)
            recorder?.start()
            recording = true
            micButton.text = getString(R.string.voice_key_release)
            status(getString(R.string.listening))
        } catch (e: Exception) {
            recorder?.release()
            recorder = null
            status(getString(R.string.failed))
            toast("Recorder failed: ${e.message}")
        }
    }

    private fun stopAndInsert() {
        if (!recording) return
        recording = false
        micButton.text = getString(R.string.voice_key_hold)
        val media = recorder
        recorder = null
        try {
            media?.stop()
        } catch (_: Exception) {
            // stop() throws when nothing was captured; the file is unusable either way.
        } finally {
            media?.release()
        }
        status(getString(R.string.transcribing))
        val key = Transcriber.apiKey(this)
        val modelId = Transcriber.model(this)
        Thread {
            try {
                val text = Transcriber.upload(clip, key, modelId)
                ui.post {
                    currentInputConnection?.commitText(text, 1)
                    status(getString(R.string.done))
                }
            } catch (e: Exception) {
                ui.post {
                    status(getString(R.string.failed))
                    toast(e.message ?: "Upload failed")
                }
            }
        }.start()
    }

    private fun switchKeyboard() {
        if (!switchToPreviousInputMethod()) {
            (getSystemService(Context.INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager)
                .showInputMethodPicker()
        }
    }

    private fun status(message: String) {
        statusLine.text = message
    }

    private fun toast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    override fun onDestroy() {
        if (recording) {
            recording = false
            try {
                recorder?.stop()
            } catch (_: Exception) {
            }
        }
        recorder?.release()
        recorder = null
        super.onDestroy()
    }

    companion object {
        private val PAPER = 0xFFFBF1E5.toInt()
        private val CREAM_TEXT = 0xFFFFF7EA.toInt()
        private val INK = 0xFF38251A.toInt()
        private val SOFT = 0xFF8A6F57.toInt()
    }
}
