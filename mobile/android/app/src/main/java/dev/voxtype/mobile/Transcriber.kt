package dev.voxtype.mobile

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaRecorder
import org.json.JSONObject
import java.io.DataOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.text.Normalizer
import java.util.UUID

/**
 * The shared dictation engine: recorder setup, provider settings and the
 * multipart upload to the OpenAI-compatible transcription endpoint.
 * Used by the app screen and by the Voxtype voice key on the keyboard.
 */
object Transcriber {
    const val ENDPOINT = "https://api.groq.com/openai/v1/audio/transcriptions"
    const val DEFAULT_MODEL = "whisper-large-v3-turbo"
    const val PREFS = "voxtype"
    const val KEY_API = "api_key"
    const val KEY_MODEL = "model"
    const val KEY_HINGLISH = "hinglish"

    /** Style bias so Hindi speech comes out as Hinglish (Roman letters), not Devanagari.
        Short on purpose: long prompts get echoed back on quiet clips. */
    const val HINGLISH_PROMPT =
        "Write Hindi words in Latin letters, like 'kal milte hain', and keep English words in " +
        "normal English spelling."

    fun apiKey(context: Context): String =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_API, "")?.trim() ?: ""

    fun model(context: Context): String =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_MODEL, null)?.trim().takeUnless { it.isNullOrEmpty() } ?: DEFAULT_MODEL

    fun save(context: Context, key: String, model: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_API, key)
            .putString(KEY_MODEL, model)
            .apply()
    }

    /** Hinglish output is on by default; users can turn it off in the app. */
    fun hinglish(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_HINGLISH, true)

    /** A 16 kHz AAC recorder aimed at [output]; call start() after this returns. */
    fun newRecorder(context: Context, output: File): MediaRecorder {
        @Suppress("DEPRECATION")
        val recorder = MediaRecorder()
        recorder.setAudioSource(MediaRecorder.AudioSource.MIC)
        recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
        recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
        recorder.setAudioSamplingRate(16000)
        recorder.setAudioEncodingBitRate(96000)
        recorder.setOutputFile(output.absolutePath)
        recorder.prepare()
        return recorder
    }

    /** Upload the clip and return the transcript. Network call: run off the main thread. */
    fun upload(file: File, key: String, modelId: String, hinglish: Boolean = true): String {
        var text = stripEcho(request(file, key, modelId, if (hinglish) HINGLISH_PROMPT else "", ""))
        if (hinglish) {
            // Whisper often mishears Hindi as Urdu and answers in the Arabic-based
            // script. Ask again pinned to Hindi: the Devanagari reply is spelled
            // out reliably by the converter below.
            if (hasArabicScript(text)) {
                text = stripEcho(request(file, key, modelId, HINGLISH_PROMPT, "hi"))
            }
            // The prompt bias is a nudge, not a guarantee: models still answer in
            // Devanagari often enough, so every Hinglish transcript is rewritten.
            text = romanize(text)
        }
        return text
    }

    /** One multipart call. [language] pins the language; empty means auto-detect. */
    private fun request(file: File, key: String, modelId: String, prompt: String,
                        language: String): String {
        val boundary = "voxtype-" + UUID.randomUUID().toString()
        val connection = URL(ENDPOINT).openConnection() as HttpURLConnection
        connection.requestMethod = "POST"
        connection.doOutput = true
        connection.setRequestProperty("Authorization", "Bearer $key")
        connection.setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")

        DataOutputStream(connection.outputStream).use { body ->
            field(body, boundary, "model", modelId)
            if (prompt.isNotEmpty()) field(body, boundary, "prompt", prompt)
            if (language.isNotEmpty()) field(body, boundary, "language", language)
            filePart(body, boundary, "file", file, "audio/mp4")
            body.writeBytes("--$boundary--\r\n")
            body.flush()
        }

        val code = connection.responseCode
        val stream = if (code in 200..299) connection.inputStream else connection.errorStream
        val response = stream?.bufferedReader()?.use { it.readText() } ?: ""
        if (code !in 200..299) {
            throw Exception("HTTP $code: ${response.take(200)}")
        }
        return JSONObject(response).getString("text")
    }

    private fun field(body: DataOutputStream, boundary: String, name: String, value: String) {
        body.writeBytes("--$boundary\r\n")
        body.writeBytes("Content-Disposition: form-data; name=\"$name\"\r\n\r\n")
        body.writeBytes(value)
        body.writeBytes("\r\n")
    }

    private fun filePart(body: DataOutputStream, boundary: String, name: String, file: File, mime: String) {
        body.writeBytes("--$boundary\r\n")
        body.writeBytes("Content-Disposition: form-data; name=\"$name\"; filename=\"${file.name}\"\r\n")
        body.writeBytes("Content-Type: $mime\r\n\r\n")
        file.inputStream().use { input -> input.copyTo(body) }
        body.writeBytes("\r\n")
    }

    // ------------------------------------------------ model output guards

    /** MediaRecorder amplitude (0..32767) below which a clip counts as silence.
        Speech sampled every 150 ms peaks in the thousands; a muted or dead mic
        never leaves zero. Deliberately well below speech level: wrongly turning
        away a real sentence is worse than one filterable garbage transcript. */
    const val MIN_PEAK = 300

    /** AAC payload rate configured by newRecorder(): 96 kbps = 12,000 bytes/s. */
    private const val BYTES_PER_SECOND = 12000

    /** Clips shorter than roughly a third of a second of AAC are taps, not speech. */
    const val MIN_CLIP_BYTES = 3600

    /** A full second of speech produces this many encoded bytes. When a clip is
        this long and the mic still reported only a faint peak, the device's
        amplitude reporting is unreliable rather than the room being silent —
        transcribe anyway and let the echo filters clean up if needed. */
    private const val LONG_CLIP_BYTES = 4 * MIN_CLIP_BYTES

    /** Amplitude floor for the long-clip escape hatch. */
    private const val FAINT_PEAK = 60

    /** A clip is worth transcribing when it is more than a tap and the mic
        actually captured sound. A peak below 0 means the loudness could not
        be measured — the length check still stands and the echo filters guard
        the text, so unknown loudness passes rather than blocking the user. */
    fun caughtSpeech(peak: Int, file: File): Boolean =
        file.length() >= MIN_CLIP_BYTES &&
        (peak < 0 || peak >= MIN_PEAK ||
         (peak >= FAINT_PEAK && file.length() >= LONG_CLIP_BYTES))

    /** One amplitude sample. maxAmplitude() reports the maximum since the
        previous query, so callers poll this while recording and keep the
        highest value. Only a fallback now: several devices return 0 forever. */
    fun samplePeak(recorder: MediaRecorder?): Int =
        try {
            recorder?.maxAmplitude ?: 0
        } catch (_: Exception) {
            0
        }

    /** Loudness of the recording, measured by decoding the clip's actual audio
        (0..32767, the same scale as MediaRecorder.maxAmplitude). That reading
        stays 0 on some phones no matter what is said — the file itself is the
        only source that tells silence from speech on every device. Returns -1
        when decoding fails, which caughtSpeech treats as "unknown". */
    fun measuredPeak(file: File): Int {
        val extractor = MediaExtractor()
        val codec: MediaCodec
        try {
            extractor.setDataSource(file.absolutePath)
            var trackIndex = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val candidate = extractor.getTrackFormat(i)
                if (candidate.getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true) {
                    trackIndex = i
                    format = candidate
                    break
                }
            }
            if (trackIndex < 0 || format == null) {
                extractor.release()
                return -1
            }
            extractor.selectTrack(trackIndex)
            codec = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!)
            codec.configure(format, null, null, 0)
            codec.start()
        } catch (_: Exception) {
            extractor.release()
            return -1
        }
        var peak = 0
        try {
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            var stalls = 0
            while (!outputDone && stalls < 500) {
                if (!inputDone) {
                    val index = codec.dequeueInputBuffer(10_000)
                    if (index >= 0) {
                        val buffer = codec.getInputBuffer(index)
                        val size = buffer?.let { extractor.readSampleData(it, 0) } ?: -1
                        if (size < 0) {
                            codec.queueInputBuffer(index, 0, 0, 0,
                                MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(index, 0, size, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
                when (val out = codec.dequeueOutputBuffer(info, 10_000)) {
                    MediaCodec.INFO_OUTPUT_FORMAT_CHANGED, MediaCodec.INFO_TRY_AGAIN_LATER -> {
                        stalls += 1
                    }
                    else -> if (out >= 0) {
                        stalls = 0
                        val pcm = codec.getOutputBuffer(out)
                        if (pcm != null) {
                            pcm.order(java.nio.ByteOrder.LITTLE_ENDIAN)
                            val samples = pcm.asShortBuffer()
                            while (samples.hasRemaining()) {
                                val loudness = Math.abs(samples.get().toInt())
                                if (loudness > peak) peak = loudness
                            }
                        }
                        codec.releaseOutputBuffer(out, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                            outputDone = true
                        }
                    }
                }
            }
        } catch (_: Exception) {
            try { codec.stop() } catch (_: Exception) {}
            try { codec.release() } catch (_: Exception) {}
            extractor.release()
            return -1
        }
        try { codec.stop() } catch (_: Exception) {}
        try { codec.release() } catch (_: Exception) {}
        extractor.release()
        return peak
    }

    /** Gate numbers for the status line — seconds of audio and the peak — so a
        wrong rejection can be diagnosed from a screenshot alone. */
    fun gateSummary(peak: Int, file: File): String {
        val loudness = if (peak < 0) "peak unknown" else "peak $peak"
        return String.format(java.util.Locale.US, "%.1fs, %s",
            file.length() / BYTES_PER_SECOND.toFloat(), loudness)
    }

    /** True when any character comes from the Arabic/Urdu script blocks. */
    fun hasArabicScript(text: String?): Boolean =
        text?.any { it in '\u0600'..'\u06FF' || it in '\u0750'..'\u077F' ||
                    it in '\uFB50'..'\uFDFF' || it in '\uFE70'..'\uFEFF' } ?: false

    // Fragments that only ever appear when the model echoes its own instruction
    // prompt back as if it were dictation, plus famous Whisper filler lines on
    // silence. Sentences carrying them are dropped before anything is typed.
    private val ECHO_FRAGMENTS = listOf(
        "never use devanagari", "devanagari script", "normal english spelling",
        "write hindi words", "hindi words in latin", "roman hinglish",
        "i'm not sure what i'm saying", "i am not sure what i'm saying",
        "thank you for watching", "thanks for watching", "subscribe to my channel",
        "as an ai language model", "i'm sorry, but i cannot", "i am sorry, but i cannot",
        // The large models' other favourite filler for silence and short clips
        // is the Indonesian YouTube outro — the one that typed "Terima kasih
        // telah menonton!" over a spoken Hinglish sentence.
        "terima kasih telah menonton", "terima kasih sudah menonton",
        "terima kasih menonton", "jangan lupa like dan subscribe",
        "jangan lupa subscribe", "like and subscribe", "please like and subscribe",
    )

    /** Drop hallucinated sentences so they never reach the text field. */
    fun stripEcho(text: String): String {
        if (text.isBlank()) return text
        return text.split(Regex("(?<=[.!?\u0964])\\s+"))
            .filter { sentence -> ECHO_FRAGMENTS.none { sentence.lowercase().contains(it) } }
            .joinToString(" ").trim()
    }

    // -------------------------------------------------- Devanagari -> Hinglish

    // Spelling follows how people actually type: "kya haal hai", "mujhe lagta
    // hai", "karna", "matlab". English words pass through untouched.

    private val CONSONANTS = mapOf(
        'क' to "k", 'ख' to "kh", 'ग' to "g", 'घ' to "gh", 'ङ' to "n",
        'च' to "ch", 'छ' to "chh", 'ज' to "j", 'झ' to "jh", 'ञ' to "n",
        'ट' to "t", 'ठ' to "th", 'ड' to "d", 'ढ' to "dh", 'ण' to "n",
        'त' to "t", 'थ' to "th", 'द' to "d", 'ध' to "dh", 'न' to "n",
        'प' to "p", 'फ' to "ph", 'ब' to "b", 'भ' to "bh", 'म' to "m",
        'य' to "y", 'र' to "r", 'ल' to "l", 'व' to "v", 'श' to "sh",
        'ष' to "sh", 'स' to "s", 'ह' to "h", 'ळ' to "l", 'ऴ' to "l", 'ऱ' to "r",
        '\u0958' to "k", '\u0959' to "kh", '\u095A' to "g", '\u095B' to "z",
        '\u095C' to "d", '\u095D' to "dh", '\u095E' to "f", '\u095F' to "y",
    )
    private val VOWELS = mapOf(
        'अ' to "a", 'आ' to "aa", 'इ' to "i", 'ई' to "i", 'उ' to "u", 'ऊ' to "u",
        'ऋ' to "ri", 'ॠ' to "ri", 'ए' to "e", 'ऐ' to "ai", 'ओ' to "o", 'औ' to "au",
        'ऍ' to "e", 'ऑ' to "o",
    )
    private val MATRAS = mapOf(
        'ा' to "aa", 'ि' to "i", 'ी' to "i", 'ु' to "u", 'ू' to "u",
        'ृ' to "ri", 'ॄ' to "ri", 'ॢ' to "li", 'े' to "e", 'ै' to "ai",
        'ो' to "o", 'ौ' to "au", 'ॅ' to "e", 'ॆ' to "e", 'ॊ' to "o", 'ॉ' to "o",
    )
    private val CONJUNCTS = linkedMapOf("ज्ञ" to "\u0001", "च्छ" to "\u0002", "क्ष" to "\u0003",
        "श्र" to "\u0004", "त्र" to "\u0005")
    private val TOKENS = mapOf("\u0001" to "gy", "\u0002" to "chh", "\u0003" to "ksh",
        "\u0004" to "shr", "\u0005" to "tr")
    private val DIGITS = mapOf('०' to "0", '१' to "1", '२' to "2", '३' to "3", '४' to "4",
        '५' to "5", '६' to "6", '७' to "7", '८' to "8", '९' to "9")
    private val PUNCTUATION = mapOf('।' to ".", '॥' to ".")
    private val NUKTA_PAIRS = mapOf(
        "क\u093C" to "\u0958", "ख\u093C" to "\u0959", "ग\u093C" to "\u095A",
        "ज\u093C" to "\u095B", "ड\u093C" to "\u095C", "ढ\u093C" to "\u095D",
        "फ\u093C" to "\u095E", "य\u093C" to "\u095F",
    )
    private const val VIRAMA = '्'
    private const val ANUSVARA = 'ं'
    private const val CHANDRABINDU = 'ँ'
    // Consonants whose inherent "a" usually vanishes between two others in
    // speech: "करना" is typed "karna", "मिलना" "milna", "मतलब" "matlab".
    private val SCHWA_SET = "रलनतगटडदबम\u095C\u095D".toSet()
    // A deletion must not smother these: "जगह" stays "jagah", "परहेज" "parhez".
    private val HARD_NEXT = "वयहझ".toSet()

    /** True when any character comes from the Devanagari block. */
    fun hasDevanagari(text: String?): Boolean =
        text?.any { it in '\u0900'..'\u097F' } ?: false

    /** Rewrite Devanagari runs as typed Hinglish; leave everything else alone. */
    fun romanize(text: String): String {
        if (!hasDevanagari(text)) return text
        var source = Normalizer.normalize(text, Normalizer.Form.NFC)
        for ((pair, fused) in NUKTA_PAIRS) source = source.replace(pair, fused)
        val out = StringBuilder()
        val word = StringBuilder()
        for (ch in source) {
            if (ch in '\u0900'..'\u097F' || ch == '\u200C' || ch == '\u200D') {
                word.append(ch)
            } else {
                if (word.isNotEmpty()) out.append(wordToRoman(word.toString()))
                word.setLength(0)
                out.append(ch)
            }
        }
        if (word.isNotEmpty()) out.append(wordToRoman(word.toString()))
        return out.toString()
    }

    private fun wordToRoman(word: String): String {
        var s = word
        for ((sequence, token) in CONJUNCTS) s = s.replace(sequence, token)

        val out = StringBuilder()
        var pending = -1  // Index of the inherent "a" a matra or word end may drop.
        var justDeleted = false
        var i = 0
        while (i < s.length) {
            val ch = s[i]
            when {
                CONSONANTS.containsKey(ch) -> {
                    out.append(CONSONANTS[ch])
                    if (deleteSchwa(s, i, ch, justDeleted)) {
                        pending = -1
                        justDeleted = true
                    } else {
                        out.append("a")
                        pending = out.length - 1
                        justDeleted = false
                    }
                }
                TOKENS.containsKey(ch.toString()) -> {
                    out.append(TOKENS[ch.toString()])
                    out.append("a")
                    pending = out.length - 1
                    justDeleted = false
                }
                ch == VIRAMA -> if (pending >= 0) {
                    out.replace(pending, pending + 1, "")  // Cluster: vowel moves ahead.
                    pending = -1
                }
                MATRAS.containsKey(ch) -> {
                    var sound = MATRAS[ch]!!
                    if (ch == 'ा' && i + 1 < s.length && VOWELS.containsKey(s[i + 1])) {
                        sound = "a"  // "बताओ" reads "batao": long vowel merges into the diphthong.
                    }
                    if (pending >= 0) {
                        out.replace(pending, pending + 1, sound)  // Replaces the inherent "a".
                        pending = -1
                    } else {
                        out.append(sound)
                    }
                    justDeleted = false
                }
                VOWELS.containsKey(ch) -> {
                    out.append(VOWELS[ch])
                    pending = -1
                    justDeleted = false
                }
                ch == ANUSVARA || ch == CHANDRABINDU -> {
                    val nxt = s.getOrNull(i + 1)
                    if (nxt != null && (CONSONANTS.containsKey(nxt) || TOKENS.containsKey(nxt.toString()))) {
                        val core = TOKENS[nxt.toString()] ?: CONSONANTS[nxt]!!
                        out.append(if (core[0] in "pbm") "m" else "n")
                    } else {
                        // Word-final nasal: "me" + n -> "mein", everything else just "n".
                        out.append(if (out.isNotEmpty() && out[out.length - 1] == 'e') "in" else "n")
                        pending = -1
                    }
                }
                ch == 'ः' -> Unit  // Silent in spoken Hindi, so "दुःख" comes out as "dukh".
                ch == '\u200C' || ch == '\u200D' -> Unit  // Joiners glue clusters; never typed.
                DIGITS.containsKey(ch) -> {
                    out.append(DIGITS[ch])
                    pending = -1
                }
                PUNCTUATION.containsKey(ch) -> {
                    out.append(PUNCTUATION[ch])
                    pending = -1
                }
                ch == 'ॐ' -> {
                    out.append("om")
                    pending = -1
                }
                else -> out.append(ch)
            }
            i += 1
        }

        // Spoken Hindi drops the final vowel: "kar" not "kara", "kal" not "kala".
        if (pending >= 0 && pending < out.length && out[pending] == 'a') {
            out.replace(pending, pending + 1, "")
        }
        var roman = out.toString()
        if (roman.endsWith("aa")) roman = roman.substring(0, roman.length - 2) + "a"
        return roman
    }

    /** True when the inherent "a" of s[i] disappears in spoken Hindi. */
    private fun deleteSchwa(s: String, i: Int, ch: Char, justDeleted: Boolean): Boolean {
        if (ch !in SCHWA_SET || justDeleted || i == 0) return false
        val prev = s[i - 1]
        if (prev !in CONSONANTS.keys && prev !in MATRAS.keys &&
            (prev < '\u0001' || prev > '\u0005')) return false
        val nxt = s.getOrNull(i + 1) ?: return false
        if (nxt !in CONSONANTS.keys || nxt in HARD_NEXT) return false
        val nxt2 = s.getOrNull(i + 2)
        return (nxt2 != null && nxt2 in MATRAS.keys) ||
            (nxt2 != null && nxt2 in CONSONANTS.keys && nxt2 !in HARD_NEXT)
    }
}
