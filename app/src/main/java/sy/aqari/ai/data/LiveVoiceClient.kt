package sy.aqari.ai.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.util.Base64
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

class LiveVoiceClient(
    private val context: Context,
    private val onStatus: (String) -> Unit,
    private val onTranscript: (String) -> Unit,
    private val onError: (String) -> Unit,
    private val onAudioLevel: (Float) -> Unit
) {
    private val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .build()
    private val running = AtomicBoolean(false)
    @Volatile private var muted = false
    @Volatile private var socket: WebSocket? = null
    private var recorder: AudioRecord? = null
    private var player: AudioTrack? = null
    private var captureThread: Thread? = null
    private val inputTranscript = StringBuilder()
    private val outputTranscript = StringBuilder()

    suspend fun start(voice: String) {
        if (running.get()) return
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            onError("يجب السماح باستخدام الميكروفون لبدء المكالمة.")
            return
        }
        onStatus("جار الاتصال بخوادم عقاري AI...")
        val ticket = withContext(Dispatchers.IO) {
            val request = Request.Builder()
                .url("https://aqari-backend-b6sk.onrender.com/api/voice/ticket")
                .header("Origin", "https://aqari-ai-sy.github.io")
                .post(okhttp3.RequestBody.create(null, ByteArray(0)))
                .build()
            client.newCall(request).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                val json = runCatching { JSONObject(raw) }.getOrDefault(JSONObject())
                if (!response.isSuccessful || json.optString("ticket").isBlank()) {
                    throw IllegalStateException(json.optString("error", "تعذر إصدار تذكرة المكالمة الصوتية"))
                }
                json.optString("ticket")
            }
        }
        running.set(true)
        val wsRequest = Request.Builder()
            .url("wss://aqari-backend-b6sk.onrender.com/api/voice/live?ticket=" + java.net.URLEncoder.encode(ticket, "UTF-8"))
            .header("Origin", "https://aqari-ai-sy.github.io")
            .build()
        socket = client.newWebSocket(wsRequest, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                webSocket.send(JSONObject().put("type", "start").put("voice", voice).toString())
                onStatus("تم الاتصال، جار تجهيز الصوت...")
            }
            override fun onMessage(webSocket: WebSocket, text: String) {
                val event = runCatching { JSONObject(text) }.getOrDefault(JSONObject())
                when (event.optString("type")) {
                    "ready" -> {
                        onStatus("متصل — احكي براحتك، فيك تقاطعني بأي لحظة")
                        startAudio()
                    }
                    "gemini" -> handleGemini(event.optJSONObject("message") ?: JSONObject())
                    "error", "upstream-error" -> onError(event.optString("message", "حدث خطأ في المكالمة الصوتية"))
                    "upstream-closed" -> onStatus("انقطع اتصال الصوت. حاول إعادة الاتصال.")
                }
            }
            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                running.set(false)
                releaseAudio()
                onError(t.message ?: "تعذر الاتصال بخدمة الصوت")
            }
            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                running.set(false)
                releaseAudio()
                onStatus("انتهت المكالمة")
            }
        })
    }

    private fun startAudio() {
        try {
            val minIn = AudioRecord.getMinBufferSize(16000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
            val input = AudioRecord(MediaRecorder.AudioSource.VOICE_COMMUNICATION, 16000, AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT, maxOf(minIn, 6400))
            val minOut = AudioTrack.getMinBufferSize(24000, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
            val output = AudioTrack.Builder()
                .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(24000).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setBufferSizeInBytes(maxOf(minOut, 9600))
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
            recorder = input
            player = output
            input.startRecording()
            output.play()
            captureThread = Thread {
                val samples = ShortArray(320)
                while (running.get()) {
                    val count = input.read(samples, 0, samples.size)
                    if (count > 0 && !muted) {
                        var energy = 0.0
                        for (i in 0 until count) {
                            val sample = samples[i].toDouble() / 32768.0
                            energy += sample * sample
                        }
                        val level = kotlin.math.sqrt(energy / count).toFloat().coerceIn(0f, 1f)
                        mainHandler.post { onAudioLevel(level) }
                        val bytes = ByteArray(count * 2)
                        for (i in 0 until count) {
                            bytes[i * 2] = (samples[i].toInt() and 0xff).toByte()
                            bytes[i * 2 + 1] = ((samples[i].toInt() shr 8) and 0xff).toByte()
                        }
                        val encoded = Base64.encodeToString(bytes, Base64.NO_WRAP)
                        socket?.send(JSONObject().put("type", "audio").put("data", encoded).toString())
                    } else {
                        mainHandler.post { onAudioLevel(0f) }
                    }
                }
            }.apply { name = "aqari-live-audio-capture"; start() }
        } catch (error: Exception) {
            onError(error.message ?: "تعذر تشغيل الميكروفون أو مكبر الصوت")
            stop()
        }
    }

    private fun handleGemini(message: JSONObject) {
        val content = message.optJSONObject("serverContent") ?: return
        val input = content.optJSONObject("inputTranscription")?.optString("text").orEmpty()
        if (input.isNotBlank()) synchronized(inputTranscript) {
            inputTranscript.append(input).append(" ")
            onTranscript("أنت: " + inputTranscript.toString().trim())
        }
        val output = content.optJSONObject("outputTranscription")?.optString("text").orEmpty()
        if (output.isNotBlank()) synchronized(outputTranscript) {
            outputTranscript.append(output).append(" ")
            onTranscript((if (inputTranscript.isNotEmpty()) "أنت: " + inputTranscript.toString().trim() + "\n" else "") +
                "عقاري AI: " + outputTranscript.toString().trim())
        }
        val turn = content.optJSONObject("modelTurn")?.optJSONArray("parts")
        if (turn == null) {
            if (content.optBoolean("turnComplete") || content.optBoolean("interrupted")) mainHandler.post { onAudioLevel(0f) }
            return
        }
        for (i in 0 until turn.length()) {
            val part = turn.optJSONObject(i) ?: continue
            val inline = part.optJSONObject("inlineData") ?: continue
            val mime = inline.optString("mimeType")
            val data = inline.optString("data")
            if (mime.contains("audio") && data.isNotBlank()) {
                val pcm = runCatching { Base64.decode(data, Base64.DEFAULT) }.getOrNull() ?: continue
                var energy = 0.0
                var samples = 0
                var index = 0
                while (index + 1 < pcm.size) {
                    val value = ((pcm[index + 1].toInt() shl 8) or (pcm[index].toInt() and 0xff)).toShort().toDouble() / 32768.0
                    energy += value * value
                    samples++
                    index += 2
                }
                if (samples > 0) {
                    val level = kotlin.math.sqrt(energy / samples).toFloat().coerceIn(0f, 1f)
                    mainHandler.post { onAudioLevel(level) }
                }
                player?.write(pcm, 0, pcm.size)
            }
        }
        if (content.optBoolean("turnComplete") || content.optBoolean("interrupted")) mainHandler.post { onAudioLevel(0f) }
        if (content.optBoolean("interrupted")) {
            player?.pause(); player?.flush(); player?.play()
            onStatus("سمعتك — تفضل كمل حديثك")
        }
    }

    fun setMuted(value: Boolean) { muted = value; onStatus(if (value) "الميكروفون مكتوم" else "الميكروفون يعمل") }

    fun stop() {
        if (!running.getAndSet(false)) return
        runCatching { socket?.send(JSONObject().put("type", "close").toString()) }
        runCatching { socket?.close(1000, "Call ended") }
        socket = null
        releaseAudio()
        onStatus("انتهت المكالمة")
    }

    private fun releaseAudio() {
        runCatching { recorder?.stop() }; runCatching { recorder?.release() }; recorder = null
        runCatching { player?.pause() }; runCatching { player?.flush() }; runCatching { player?.release() }; player = null
        captureThread = null
    }
}
