package dev.voxtype.mobile

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Typeface
import android.inputmethodservice.InputMethodService
import android.media.MediaRecorder
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import java.io.File

/**
 * The Voxtype voice key: a slim ember bar plus a small built-in keyboard, so
 * a spoken sentence and its corrections live in one place. Hold the key,
 * talk, let go — the transcript lands in the field you were typing in.
 * Spot a mistake? Fix it right there on the keys and hold to talk again.
 * The "Switch" button still hands control back to your usual keyboard.
 */
class VoxtypeKeyboard : InputMethodService() {

    private var recorder: MediaRecorder? = null
    private var recording = false

    // maxAmplitude() reports the maximum since the previous query, so a single
    // query at the end only sees the last moment of the hold — on some devices
    // that window reads near zero even after a full sentence. Poll while
    // recording instead and keep the highest sample.
    private var peakSoFar = 0
    private val peakTick = object : Runnable {
        override fun run() {
            if (!recording) return
            val sample = Transcriber.samplePeak(recorder)
            if (sample > peakSoFar) peakSoFar = sample
            ui.postDelayed(this, 150)
        }
    }
    private lateinit var clip: File
    private lateinit var micButton: Button
    private lateinit var statusLine: TextView
    private lateinit var keyboardPanel: LinearLayout
    private val ui = Handler(Looper.getMainLooper())
    private var shift = false
    private var symbols = false
    private var deleting: Runnable? = null

    override fun onCreate() {
        super.onCreate()
        clip = File(cacheDir, "voxtype-voice-key.m4a")
    }

    override fun onCreateInputView(): View {
        val density = resources.displayMetrics.density
        val pad = (10 * density).toInt()
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(PAPER)
            setPadding(pad, pad / 2, pad, pad / 2)
        }

        val bar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        micButton = Button(this).apply {
            text = getString(R.string.voice_key_hold)
            isAllCaps = false
            setTextColor(CREAM_TEXT)
            setTextSize(16f)
            setBackgroundResource(R.drawable.pill_button)
            setOnTouchListener { view, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        view.isPressed = true
                        view.performClick()
                        startRecording()
                        true
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        view.isPressed = false
                        stopAndInsert()
                        true
                    }
                    else -> false
                }
            }
        }
        bar.addView(micButton, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        bar.addView(Button(this, null, android.R.attr.borderlessButtonStyle).apply {
            text = getString(R.string.voice_key_switch)
            isAllCaps = false
            setTextColor(INK)
            setOnClickListener { switchKeyboard() }
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT))
        column.addView(bar, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT))

        statusLine = TextView(this).apply {
            text = getString(R.string.voice_key_ready)
            setTextColor(SOFT)
            setTextSize(12f)
            setPadding((4 * density).toInt(), (6 * density).toInt(), 0, (4 * density).toInt())
        }
        column.addView(statusLine, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT))

        keyboardPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
        }
        column.addView(keyboardPanel, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT))
        rebuildKeyboard()
        return column
    }

    // ------------------------------------------------------------- keyboard

    private fun rebuildKeyboard() {
        keyboardPanel.removeAllViews()
        val density = resources.displayMetrics.density
        val keyHeight = (46 * density).toInt()
        val gap = (2 * density).toInt()

        fun row(): LinearLayout = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }

        fun key(parent: LinearLayout, label: String, weight: Float, accent: Boolean = false,
                onClick: () -> Unit) {
            val button = Button(this, null, android.R.attr.borderlessButtonStyle).apply {
                text = label
                isAllCaps = false
                setTextSize(if (label.length == 1 && !accent) 18f else 14f)
                setTypeface(typeface, if (accent) Typeface.BOLD else Typeface.NORMAL)
                setTextColor(if (accent) CREAM_TEXT else INK)
                setBackgroundResource(if (accent) R.drawable.key_accent else R.drawable.key)
                setPadding(0, 0, 0, 0)
                setOnClickListener { onClick() }
            }
            parent.addView(button, LinearLayout.LayoutParams(0, keyHeight, weight).apply {
                setMargins(gap, gap, gap, gap)
            })
        }

        val letterRows = if (symbols) arrayOf("1234567890", "@#₹_&-+()/:", "*\"'!?;=%~") else
            arrayOf("qwertyuiop", "asdfghjkl", "zxcvbnm")

        for (rowIndex in letterRows.indices) {
            val row = row()
            if (!symbols && rowIndex == 2) {
                key(row, if (shift) "ABC" else "abc", 1.5f, true) { shift = !shift; rebuildKeyboard() }
            }
            letterRows[rowIndex].forEach { ch ->
                key(row, if (shift && !symbols) ch.uppercaseChar().toString() else ch.toString(), 1f) {
                    currentInputConnection?.commitText(
                        if (shift && !symbols) ch.uppercaseChar().toString() else ch.toString(), 1)
                    if (shift && !symbols) { shift = false; rebuildKeyboard() }
                }
            }
            if (!symbols && rowIndex == 2) {
                key(row, "⌫", 1.5f, true) { deleteBackwards() }
                attachBackspaceRepeat(row.getChildAt(row.childCount - 1) as Button)
            }
            keyboardPanel.addView(row, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT))
        }

        if (symbols) {
            val row = row()
            key(row, "ABC", 1.5f, true) { symbols = false; rebuildKeyboard() }
            key(row, "123", 1.5f, true) { symbols = true; rebuildKeyboard() }
            keyboardPanel.addView(row, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT))
        }

        val bottom = row()
        if (!symbols) {
            key(bottom, "123", 1.5f, true) { symbols = true; rebuildKeyboard() }
            key(bottom, ",", 1f) { currentInputConnection?.commitText(",", 1) }
            key(bottom, "space", 4f) { currentInputConnection?.commitText(" ", 1) }
            key(bottom, ".", 1f) { currentInputConnection?.commitText(".", 1) }
            key(bottom, "⏎", 1.5f, true) { currentInputConnection?.commitText("\n", 1) }
        } else {
            key(bottom, "-", 1f) { currentInputConnection?.commitText("-", 1) }
            key(bottom, "space", 6f) { currentInputConnection?.commitText(" ", 1) }
            key(bottom, "⌫", 1.5f, true) { deleteBackwards() }
            attachBackspaceRepeat(bottom.getChildAt(bottom.childCount - 1) as Button)
        }
        keyboardPanel.addView(bottom, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT))
    }

    private fun attachBackspaceRepeat(button: Button) {
        button.setOnTouchListener { view, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    view.isPressed = true
                    view.performClick()
                    deleteBackwards()
                    val repeat = object : Runnable {
                        override fun run() {
                            deleteBackwards()
                            ui.postDelayed(this, 60)
                        }
                    }
                    deleting = repeat
                    ui.postDelayed(repeat, 300)
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    view.isPressed = false
                    deleting?.let { ui.removeCallbacks(it) }
                    deleting = null
                    true
                }
                else -> false
            }
        }
    }

    private fun deleteBackwards() {
        currentInputConnection?.deleteSurroundingText(1, 0)
    }

    // --------------------------------------------------------------- voice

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
            peakSoFar = 0
            ui.post(peakTick)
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
        ui.removeCallbacks(peakTick)
        if (!recording) return
        recording = false
        micButton.text = getString(R.string.voice_key_hold)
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
        status(getString(R.string.transcribing))
        val key = Transcriber.apiKey(this)
        val modelId = Transcriber.model(this)
        val romanize = Transcriber.hinglish(this)
        Thread {
            // The gate decodes the clip, so it runs here: MediaRecorder's
            // amplitude reading stays 0 on some devices no matter how loud
            // the room was, and the file's own audio is the truth.
            val peak = maxOf(heldPeak, Transcriber.measuredPeak(clip))
            if (!Transcriber.caughtSpeech(peak, clip)) {
                ui.post {
                    status(getString(R.string.no_speech_detail,
                        Transcriber.gateSummary(peak, clip)))
                }
                return@Thread
            }
            try {
                val text = Transcriber.upload(clip, key, modelId, romanize)
                ui.post {
                    if (text.isNotEmpty()) {
                        currentInputConnection?.commitText(text, 1)
                    }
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
        deleting?.let { ui.removeCallbacks(it) }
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
