package dev.voxtype.mobile

import android.content.Context
import android.media.MediaRecorder
import org.json.JSONObject
import java.io.DataOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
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
    fun upload(file: File, key: String, modelId: String): String {
        val boundary = "voxtype-" + UUID.randomUUID().toString()
        val connection = URL(ENDPOINT).openConnection() as HttpURLConnection
        connection.requestMethod = "POST"
        connection.doOutput = true
        connection.setRequestProperty("Authorization", "Bearer $key")
        connection.setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")

        DataOutputStream(connection.outputStream).use { body ->
            field(body, boundary, "model", modelId)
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
}
