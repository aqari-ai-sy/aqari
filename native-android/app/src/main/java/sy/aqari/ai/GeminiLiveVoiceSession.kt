package sy.aqari.ai

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import android.util.Base64
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import java.io.Closeable
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.net.URLEncoder
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

/** Native Gemini Live speech-to-speech session. */
class GeminiLiveVoiceSession(
    context: Context,
    private val onStatus: (String) -> Unit,
    private val onTranscript: (String) -> Unit
 ) : Closeable {
    private val appContext = context.applicationContext
    private val api = "https://aqari-backend-b6sk.onrender.com"
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val previousAudioMode = audioManager.mode
    private val previousSpeakerphone = audioManager.isSpeakerphoneOn
    private val client = OkHttpClient.Builder().connectTimeout(45, TimeUnit.SECONDS).readTimeout(0, TimeUnit.MILLISECONDS).build()
    private val running = AtomicBoolean(false)
    private val ready = AtomicBoolean(false)
    private val muted = AtomicBoolean(false)
    private val reconnecting = AtomicBoolean(false)
    private val audioExecutor = Executors.newSingleThreadExecutor()
    private val watchdog = Executors.newSingleThreadScheduledExecutor()
    @Volatile private var watchdogFuture: ScheduledFuture<*>? = null
    @Volatile private var pendingUserText = ""
    @Volatile private var lastAssistantText = ""
    @Volatile private var pendingAudioSeen = false
    @Volatile private var lastOutputAudioAt = 0L
    @Volatile private var silentRetryCount = 0
    @Volatile private var socket: WebSocket? = null
    @Volatile private var transport = "direct"
    @Volatile private var currentModel = "gemini-4-live"
    @Volatile private var sessionHandle: String? = null
    @Volatile private var recorder: AudioRecord? = null
    @Volatile private var player: AudioTrack? = null
    @Volatile private var aec: AcousticEchoCanceler? = null
    @Volatile private var noiseSuppressor: NoiseSuppressor? = null

    fun start() {
        if (!running.compareAndSet(false, true)) return
        onStatus("عم نطلب تصريح اتصال آمن من Gemini…")
        Thread({
            var lastError: Throwable? = null
            try { connectDirect("gemini-4-live"); return@Thread }
            catch (error: Throwable) { lastError = error; closeSocket() }
            if (!running.get()) return@Thread
            currentModel = "gemini-3.8-live"
            onStatus("الاتصال المباشر غير متاح؛ عم نجرب خادم عقاري AI الاحتياطي…")
            try { connectProxy() }
            catch (error: Throwable) {
                lastError = error
                onStatus("تعذر الاتصال بـ Gemini: ${lastError?.message ?: "حاول مرة أخرى"}")
                stop()
            }
        }, "aqari-gemini-live-connect").start()
    }

    private fun requestToken(model: String): String {
        val body = JSONObject().put("model", model).toString().toRequestBody("application/json".toMediaType())
        val request = Request.Builder().url("$api/api/voice/token").post(body).build()
        client.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            val json = runCatching { JSONObject(raw) }.getOrElse { JSONObject() }
            if (!response.isSuccessful) error(json.optString("error").ifBlank { "تعذر الحصول على تصريح صوت" })
            return json.optString("token").takeIf { it.isNotBlank() } ?: error("لم يصل تصريح Gemini")
        }
    }

    private fun connectDirect(model: String, resumeHandle: String? = null, initialGreeting: Boolean = true) {
        currentModel = model
        transport = "direct"
        onStatus("عم نتصل بـ $model…")
        val token = requestToken(model)
        if (!running.get()) error("انتهت المكالمة")
        val latch = CountDownLatch(1)
        val failure = AtomicReference<Throwable?>(null)
        val request = Request.Builder()
            .url("wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContentConstrained?access_token=${URLEncoder.encode(token, "UTF-8")}")
            .build()
        socket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                val generation = JSONObject()
                    .put("responseModalities", org.json.JSONArray().put("AUDIO"))
                    .put("speechConfig", JSONObject().put("voiceConfig", JSONObject().put("prebuiltVoiceConfig", JSONObject().put("voiceName", "Aoede"))))
                val setup = JSONObject().put("setup", JSONObject()
                    .put("model", "models/$model")
                    .put("generationConfig", generation)
                    .put("inputAudioTranscription", JSONObject())
                    .put("outputAudioTranscription", JSONObject())
                    .put("sessionResumption", if (resumeHandle.isNullOrBlank()) JSONObject() else JSONObject().put("handle", resumeHandle))
                    .put("systemInstruction", JSONObject().put("parts", org.json.JSONArray().put(JSONObject().put("text", systemPrompt)))))
                webSocket.send(setup.toString())
            }
            override fun onMessage(webSocket: WebSocket, text: String) {
                handleMessage(text)
                val json = runCatching { JSONObject(text) }.getOrNull()
                if (json?.has("setupComplete") == true) {
                    ready.set(true); latch.countDown(); startAudio()
                    if (resumeHandle.isNullOrBlank() && initialGreeting) sendText("ابدأ بتحية قصيرة باللهجة السورية، وقل للمستخدم إنك جاهز للاستماع.")
                }
                if (json?.has("error") == true && !ready.get()) {
                    failure.set(IllegalStateException(json.optJSONObject("error")?.optString("message") ?: "رفض Gemini الاتصال"))
                    latch.countDown()
                }
            }
            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                failure.set(t); latch.countDown()
                if (socket === webSocket && ready.get() && !reconnecting.get()) onStatus("انقطع اتصال Gemini الصوتي")
            }
            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                if (!ready.get()) { failure.set(IllegalStateException("أغلق Gemini الاتصال ($code)")); latch.countDown() }
                else if (socket === webSocket && running.get() && !reconnecting.get()) onStatus("انتهت جلسة الاتصال")
            }
        })
        if (!latch.await(18, TimeUnit.SECONDS)) { socket?.cancel(); error("انتهت مهلة إعداد Gemini") }
        failure.get()?.let { throw it }
        if (!ready.get()) error("لم تكتمل جلسة Gemini")
    }

    private fun connectProxy(resumeHandle: String? = null, initialGreeting: Boolean = true) {
        if (!running.get()) error("انتهت المكالمة")
        currentModel = currentModel.ifBlank { "gemini-3.8-live" }
        transport = "proxy"
        onStatus("عم نجرب الاتصال الاحتياطي عبر خادم عقاري AI…")
        val latch = CountDownLatch(1)
        val failure = AtomicReference<Throwable?>(null)
        val request = Request.Builder().url("wss://aqari-backend-b6sk.onrender.com/api/voice/live")
            .header("Origin", "https://aqari-ai-sy.github.io").build()
        socket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                webSocket.send(JSONObject().put("type", "start").put("model", currentModel).put("resumeHandle", resumeHandle).toString())
            }
            override fun onMessage(webSocket: WebSocket, text: String) {
                val outer = runCatching { JSONObject(text) }.getOrNull() ?: return
                when (outer.optString("type")) {
                    "ready" -> {
                        ready.set(true); latch.countDown(); currentModel = outer.optString("model", currentModel)
                        onStatus("متصل — احكي براحتك، فيك تقاطعني بأي لحظة")
                        startAudio()
                        if (resumeHandle.isNullOrBlank() && initialGreeting) sendText("ابدأ بتحية قصيرة باللهجة السورية، وقل للمستخدم إنك جاهز للاستماع.")
                    }
                    "gemini" -> handleMessage(outer.optJSONObject("message")?.toString().orEmpty())
                    "error" -> {
                        val message = outer.optString("message", "فشل اتصال Gemini")
                        if (!ready.get()) { failure.set(IllegalStateException(message)); latch.countDown() } else onStatus(message)
                    }
                    "upstream-error" -> onStatus(outer.optString("message", "انقطع اتصال Gemini"))
                }
            }
            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                failure.set(t); latch.countDown()
                if (socket === webSocket && ready.get() && !reconnecting.get()) onStatus("انقطع الاتصال بخادم الصوت")
            }
            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                if (!ready.get()) { failure.set(IllegalStateException("أغلق خادم الصوت الاتصال ($code)")); latch.countDown() }
                else if (socket === webSocket && running.get() && !reconnecting.get()) onStatus("انقطع اتصال الصوت")
            }
        })
        if (!latch.await(45, TimeUnit.SECONDS)) { socket?.cancel(); error("انتهت مهلة خادم الصوت") }
        failure.get()?.let { throw it }
        if (!ready.get()) error("لم تكتمل جلسة الصوت")
    }

    private fun handleMessage(text: String) {
        val json = runCatching { JSONObject(text) }.getOrNull() ?: return
        val newHandle = json.optJSONObject("sessionResumptionUpdate")?.optString("newHandle").orEmpty()
        if (newHandle.isNotBlank()) sessionHandle = newHandle
        if (json.has("goAway")) scheduleResume()
        val content = json.optJSONObject("serverContent") ?: return
        content.optJSONObject("inputTranscription")?.optString("text")?.takeIf { it.isNotBlank() }?.let {
            pendingUserText = mergeText(pendingUserText, it)
            pendingAudioSeen = System.currentTimeMillis() - lastOutputAudioAt < 1500L
            silentRetryCount = 0
            onTranscript("أنت: $it")
            scheduleSilentCheck(12000)
        }
        content.optJSONObject("outputTranscription")?.optString("text")?.takeIf { it.isNotBlank() }?.let {
            lastAssistantText = mergeText(lastAssistantText, it)
            onTranscript("عقاري AI: $it")
        }
        if (content.optBoolean("interrupted")) {
            cancelSilentCheck()
            pendingUserText = ""
            pendingAudioSeen = false
            lastOutputAudioAt = 0L
            audioExecutor.execute { runCatching { player?.pause(); player?.flush(); player?.play() } }
            onStatus("سمعتك — تفضل كمل حديثك")
        } else if (content.optBoolean("turnComplete")) {
            onStatus("تمام، أنا معك…")
            if (pendingUserText.isNotBlank() && !pendingAudioSeen) scheduleSilentCheck(1400)
            else { pendingUserText = ""; cancelSilentCheck() }
            lastOutputAudioAt = 0L
        }
        val parts = content.optJSONObject("modelTurn")?.optJSONArray("parts") ?: return
        for (i in 0 until parts.length()) {
            val encoded = parts.optJSONObject(i)?.optJSONObject("inlineData")?.optString("data").orEmpty()
            if (encoded.length <= 16) continue
            pendingAudioSeen = true
            lastOutputAudioAt = System.currentTimeMillis()
            cancelSilentCheck()
            val pcm = runCatching { Base64.decode(encoded, Base64.DEFAULT) }.getOrNull() ?: continue
            audioExecutor.execute { runCatching { player?.write(pcm, 0, pcm.size) } }
        }
    }

    private fun scheduleResume() {
        val handle = sessionHandle
        if (handle.isNullOrBlank()) {
            onStatus("جلسة Gemini تقترب من نهايتها؛ يلزم إعادة الاتصال.")
            return
        }
        if (!running.get() || !reconnecting.compareAndSet(false, true)) return
        Thread({
            val oldSocket = socket
            val previousTransport = transport
            ready.set(false)
            try {
                if (previousTransport == "direct") {
                    try { connectDirect(currentModel, handle, false) }
                    catch (_: Throwable) { closeSocket(); connectProxy(handle, false) }
                } else {
                    connectProxy(handle, false)
                }
                if (!running.get()) { closeSocket(); return@Thread }
                if (oldSocket != null && oldSocket !== socket) runCatching { oldSocket.close(1000, "Session resumed") }
                onStatus("رجع الاتصال — كمل حديثك")
            } catch (error: Throwable) {
                onStatus("تعذر تجديد جلسة Gemini تلقائياً: ${error.message ?: "أعد الاتصال يدوياً"}")
            } finally {
                reconnecting.set(false)
            }
        }, "aqari-gemini-live-resume").apply { isDaemon = true; start() }
    }

    private fun mergeText(previous: String, next: String): String {
        if (next.isBlank() || next == previous || previous.endsWith(next)) return previous
        return if (next.startsWith(previous)) next else previous + next
    }

    private fun scheduleSilentCheck(delayMs: Long) {
        if (!running.get()) return
        watchdogFuture?.cancel(false)
        watchdogFuture = watchdog.schedule({ recoverSilentTurn() }, delayMs, TimeUnit.MILLISECONDS)
    }

    private fun cancelSilentCheck() {
        watchdogFuture?.cancel(false)
        watchdogFuture = null
    }

    private fun recoverSilentTurn() {
        if (!running.get() || pendingUserText.isBlank() || pendingAudioSeen || reconnecting.get()) return
        if (silentRetryCount < 1) {
            silentRetryCount += 1
            onStatus("ما وصلنا صوت الرد؛ عم نطلب من Gemini يعيد الإجابة…")
            sendText("أجب الآن بصوت مسموع عن آخر طلب للمستخدم وباللهجة السورية. لا تذكر وجود مشكلة تقنية. طلب المستخدم: " + pendingUserText)
            scheduleSilentCheck(8500)
            return
        }
        switchToFallbackModel()
    }

    private fun switchToFallbackModel() {
        val models = listOf("gemini-4-live", "gemini-3.1-flash-live-preview", "gemini-2.5-flash-native-audio-preview-12-2025", "gemini-3.8-live")
        val index = models.indexOf(currentModel).coerceAtLeast(0)
        if (index + 1 >= models.size) {
            onStatus("Gemini لم يُخرج صوتاً بعد محاولات الاستعادة. أنهِ المكالمة وأعد الاتصال.")
            return
        }
        if (!running.get() || !reconnecting.compareAndSet(false, true)) return
        val nextModel = models[index + 1]
        val requestText = pendingUserText
        val oldSocket = socket
        val oldTransport = transport
        ready.set(false)
        onStatus("عم ننتقل تلقائياً إلى نموذج Gemini احتياطي…")
        Thread({
            try {
                if (oldTransport == "direct") {
                    try { connectDirect(nextModel, null, false) }
                    catch (_: Throwable) { closeSocket(); currentModel = nextModel; connectProxy(null, false) }
                } else {
                    currentModel = nextModel
                    connectProxy(null, false)
                }
                if (!running.get()) { closeSocket(); return@Thread }
                if (oldSocket != null && oldSocket !== socket) runCatching { oldSocket.close(1000, "Fallback model selected") }
                pendingAudioSeen = false
                silentRetryCount = 0
                sendText("استكمل المحادثة السابقة. ما سبق أن قلته: " + lastAssistantText.takeLast(800) + ". آخر طلب للمستخدم: " + requestText + ". أجب عنه الآن بصوت واضح ومسموع.")
                scheduleSilentCheck(12000)
            } catch (error: Throwable) {
                onStatus("تعذر تشغيل نموذج Gemini الاحتياطي: " + (error.message ?: "أعد المحاولة"))
            } finally {
                reconnecting.set(false)
            }
        }, "aqari-gemini-live-fallback").apply { isDaemon = true; start() }
    }

    private fun startAudio() {
        if (!running.get()) return
        runCatching {
            audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
            audioManager.isSpeakerphoneOn = true
            if (player == null) {
                val minOut = AudioTrack.getMinBufferSize(24000, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
                player = AudioTrack.Builder()
                    .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                    .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(24000).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                    .setBufferSizeInBytes(maxOf(minOut, 9600)).setTransferMode(AudioTrack.MODE_STREAM).build()
                player?.play()
            }
            if (recorder == null) {
                val minIn = AudioRecord.getMinBufferSize(16000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
                val record = AudioRecord(MediaRecorder.AudioSource.VOICE_COMMUNICATION, 16000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(minIn, 6400))
                recorder = record
                if (AcousticEchoCanceler.isAvailable()) aec = AcousticEchoCanceler.create(record.audioSessionId)?.apply { enabled = true }
                if (NoiseSuppressor.isAvailable()) noiseSuppressor = NoiseSuppressor.create(record.audioSessionId)?.apply { enabled = true }
                record.startRecording()
                Thread({
                    val samples = ShortArray(320)
                    while (running.get() && record.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                        val count = record.read(samples, 0, samples.size, AudioRecord.READ_BLOCKING)
                        if (count > 0 && !muted.get() && ready.get()) {
                            val bytes = ByteBuffer.allocate(count * 2).order(ByteOrder.LITTLE_ENDIAN)
                            for (i in 0 until count) bytes.putShort(samples[i])
                            val encoded = Base64.encodeToString(bytes.array(), Base64.NO_WRAP)
                            val payload = if (transport == "direct") JSONObject().put("realtimeInput", JSONObject().put("audio", JSONObject().put("mimeType", "audio/pcm;rate=16000").put("data", encoded)))
                            else JSONObject().put("type", "audio").put("data", encoded)
                            socket?.send(payload.toString())
                        }
                    }
                }, "aqari-gemini-microphone").apply { isDaemon = true; start() }
            }
            onStatus("متصل — احكي براحتك، فيك تقاطعني بأي لحظة")
        }.onFailure {
            onStatus("تعذر تشغيل الميكروفون: ${it.message}")
            stop()
        }
    }

    fun setMuted(value: Boolean) {
        muted.set(value)
        if (value) {
            val payload = if (transport == "direct") JSONObject().put("realtimeInput", JSONObject().put("audioStreamEnd", true))
            else JSONObject().put("type", "audio-end")
            socket?.send(payload.toString())
        }
    }

    private fun sendText(text: String) {
        val payload = if (transport == "direct") JSONObject().put("realtimeInput", JSONObject().put("text", text))
        else JSONObject().put("type", "text").put("text", text)
        socket?.send(payload.toString())
    }

    private fun closeSocket() {
        try { socket?.close(1000, "retry") } catch (_: Throwable) {}
        socket = null
    }

    fun stop() {
        if (!running.getAndSet(false)) return
        ready.set(false)
        cancelSilentCheck()
        pendingUserText = ""
        watchdog.shutdownNow()
        try { if (transport == "proxy") socket?.send(JSONObject().put("type", "close").toString()) } catch (_: Throwable) {}
        closeSocket()
        try { recorder?.stop() } catch (_: Throwable) {}
        try { recorder?.release() } catch (_: Throwable) {}
        recorder = null
        try { player?.pause(); player?.flush(); player?.stop(); player?.release() } catch (_: Throwable) {}
        player = null
        try { audioManager.isSpeakerphoneOn = previousSpeakerphone; audioManager.mode = previousAudioMode } catch (_: Throwable) {}
        try { aec?.release(); noiseSuppressor?.release() } catch (_: Throwable) {}
        aec = null; noiseSuppressor = null
        audioExecutor.shutdownNow()
    }

    override fun close() = stop()

    companion object {
        private const val systemPrompt = "أنت المساعد الصوتي الرسمي لمنصة عقاري AI، مستشار عقاري وقانوني سوري. تحدث بالعربية السورية الطبيعية والواضحة، بصوت هادئ وودود ومهني. ابدأ بإجابة مباشرة ومختصرة. لا تخترع مواد قانونية أو أسعاراً أو معلومات عن عقار. اسمح للمستخدم بمقاطعتك وتوقف فوراً عند مقاطعته. أجب بصوت Gemini فقط."
    }
}
