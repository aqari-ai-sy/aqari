package sy.aqari.ai

import android.Manifest
import android.content.Context
import android.media.*
import android.os.Build
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import okhttp3.*
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import kotlin.math.max

private const val AQARI_LIVE_WS = "wss://aqari-backend-b6sk.onrender.com/live"

@Composable
fun NativeVoiceCall(
    history: List<JSONObject>,
    selectedVoice: String,
    onVoiceChange: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf("جاهز لبدء المكالمة") }
    var connected by remember { mutableStateOf(false) }
    var muted by remember { mutableStateOf(false) }
    var transcript by remember { mutableStateOf("") }
    var permissionGranted by remember { mutableStateOf(false) }
    var startRequested by remember { mutableStateOf(false) }
    var voiceMenuExpanded by remember { mutableStateOf(false) }
    val voiceNames = listOf("Zephyr","Puck","Charon","Kore","Fenrir","Leda","Orus","Aoede","Callirrhoe","Autonoe","Enceladus","Iapetus","Umbriel","Algieba","Despina","Erinome","Algenib","Rasalgethi","Laomedeia","Achernar","Alnilam","Schedar","Gacrux","Pulcherrima","Achird","Zubenelgenubi","Vindemiatrix","Sadachbia","Sadaltager","Sulafat")
    val playbackQueue = remember { Channel<ByteArray>(Channel.UNLIMITED) }
    val audioTrack = remember { mutableStateOf<AudioTrack?>(null) }
    val audioRecord = remember { mutableStateOf<AudioRecord?>(null) }
    val socketState = remember { mutableStateOf<WebSocket?>(null) }
    val micJob = remember { mutableStateOf<Job?>(null) }
    val playbackJob = remember { mutableStateOf<Job?>(null) }
    val http = remember {
        OkHttpClient.Builder()
            .readTimeout(0, TimeUnit.MILLISECONDS)
            .pingInterval(20, TimeUnit.SECONDS)
            .build()
    }

    fun stopAudio() {
        micJob.value?.cancel()
        micJob.value = null
        runCatching { audioRecord.value?.stop() }
        runCatching { audioRecord.value?.release() }
        audioRecord.value = null
        playbackQueue.close()
        playbackJob.value?.cancel()
        playbackJob.value = null
        runCatching { audioTrack.value?.pause(); audioTrack.value?.flush(); audioTrack.value?.stop(); audioTrack.value?.release() }
        audioTrack.value = null
    }

    fun closeCall() {
        connected = false
        runCatching { socketState.value?.close(1000, "user ended call") }
        socketState.value = null
        stopAudio()
        onDismiss()
    }

    fun beginAudio(ws: WebSocket) {
        val minIn = AudioRecord.getMinBufferSize(
            16000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT
        )
        if (minIn <= 0) error("الميكروفون غير مدعوم على هذا الجهاز")
        val recorder = AudioRecord(
            MediaRecorder.AudioSource.VOICE_COMMUNICATION,
            16000,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            max(minIn * 2, 6400)
        )
        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder.release()
            error("تعذر تهيئة الميكروفون")
        }
        val minOut = AudioTrack.getMinBufferSize(
            24000, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT
        )
        if (minOut <= 0) error("مخرج الصوت غير مدعوم")
        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(24000)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(max(minOut * 2, 9600))
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
        if (track.state != AudioTrack.STATE_INITIALIZED) {
            recorder.release()
            track.release()
            error("تعذر تهيئة السماعة")
        }
        audioRecord.value = recorder
        audioTrack.value = track
        track.play()
        recorder.startRecording()
        playbackJob.value = scope.launch(Dispatchers.IO) {
            for (chunk in playbackQueue) {
                val current = audioTrack.value ?: break
                var offset = 0
                while (offset < chunk.size && isActive) {
                    val written = current.write(chunk, offset, chunk.size - offset, AudioTrack.WRITE_BLOCKING)
                    if (written <= 0) break
                    offset += written
                }
            }
        }
        micJob.value = scope.launch(Dispatchers.IO) {
            val buffer = ByteArray(3200) // 100 ms of mono PCM16 at 16 kHz
            while (isActive && connected && !muted) {
                val count = recorder.read(buffer, 0, buffer.size, AudioRecord.READ_BLOCKING)
                if (count > 0) {
                    val chunk = if (count == buffer.size) buffer.copyOf() else buffer.copyOf(count)
                    val payload = JSONObject()
                        .put("type", "audio")
                        .put("data", Base64.encodeToString(chunk, Base64.NO_WRAP))
                    if (!ws.send(payload.toString())) {
                        withContext(Dispatchers.Main) { status = "انقطع إرسال الصوت" }
                        break
                    }
                }
            }
        }
    }

    fun connect() {
        if (startRequested) return
        startRequested = true
        status = "عم نتصل بعقاري AI…"
        val request = Request.Builder().url(AQARI_LIVE_WS).build()
        val listener = object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                socketState.value = webSocket
                val prior = JSONArray()
                history.takeLast(12).forEach { item ->
                    prior.put(JSONObject()
                        .put("role", item.optString("role"))
                        .put("text", item.optString("text")))
                }
                webSocket.send(JSONObject().put("type", "start").put("voice", selectedVoice).put("history", prior).toString())
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                val message = runCatching { JSONObject(text) }.getOrNull() ?: return
                when (message.optString("type")) {
                    "ready" -> scope.launch {
                        connected = true
                        status = "متصل — احكي، عم اسمعك"
                        runCatching { beginAudio(webSocket) }
                            .onFailure { status = "تعذر تشغيل الصوت: ${it.message}"; closeCall() }
                    }
                    "transcript" -> {
                        val who = if (message.optString("speaker") == "user") "أنت" else "عقاري AI"
                        val line = "$who: ${message.optString("text")}"
                        scope.launch { transcript = (transcript + "\n" + line).takeLast(1800) }
                    }
                    "audio" -> {
                        val encoded = message.optString("data")
                        if (encoded.isNotBlank()) {
                            val pcm = runCatching { Base64.decode(encoded, Base64.DEFAULT) }.getOrNull()
                            if (pcm != null && pcm.isNotEmpty()) scope.launch { runCatching { playbackQueue.send(pcm) } }
                        }
                    }
                    "interrupted" -> scope.launch { status = "عم اسمعك…" }
                    "error" -> scope.launch { status = message.optString("message", "حدث خطأ في الاتصال") }
                    "closed" -> scope.launch { connected = false; status = "انتهى اتصال الصوت" }
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                scope.launch { connected = false; status = "فشل الاتصال: ${t.message ?: "خطأ شبكة"}" }
            }
        }
        socketState.value = http.newWebSocket(request, listener)
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        permissionGranted = granted
        if (granted) connect() else status = "لازم تسمح باستخدام الميكروفون"
    }

    LaunchedEffect(Unit) {
        permissionGranted = context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED
    }

    DisposableEffect(Unit) {
        onDispose {
            connected = false
            runCatching { socketState.value?.close(1000, "screen closed") }
            micJob.value?.cancel()
            runCatching { audioRecord.value?.stop(); audioRecord.value?.release() }
            playbackJob.value?.cancel()
            playbackQueue.close()
            runCatching { audioTrack.value?.stop(); audioTrack.value?.release() }
            http.dispatcher.executorService.shutdown()
            http.connectionPool.evictAll()
        }
    }

    Dialog(onDismissRequest = { closeCall() }) {
        Surface(
            color = Color(0xFF17191D),
            shape = RoundedCornerShape(28.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text("✧", color = Color(0xFFD7AD62), fontSize = 58.sp)
                Text("مكالمة صوتية مباشرة", color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.Bold)
                Text(status, color = Color(0xFFD7AD62), fontSize = 14.sp)
                Box {
                    OutlinedButton(onClick = { if (!startRequested) voiceMenuExpanded = true }, enabled = !startRequested, modifier = Modifier.fillMaxWidth()) {
                        Text("صوت المساعد: $selectedVoice", color = Color(0xFFD7AD62))
                    }
                    DropdownMenu(expanded = voiceMenuExpanded, onDismissRequest = { voiceMenuExpanded = false }) {
                        voiceNames.forEach { name ->
                            DropdownMenuItem(text = { Text(name, color = if (name == selectedVoice) Color(0xFFD7AD62) else Color.White) }, onClick = { onVoiceChange(name); voiceMenuExpanded = false })
                        }
                    }
                }
                Surface(color = Color(0xFF0B0C0E), shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                    Text(
                        transcript.ifBlank { "احكي بشكل طبيعي… رح يرد عليك عقاري AI بصوت." },
                        color = Color.White,
                        modifier = Modifier.heightIn(min = 90.dp, max = 180.dp).verticalScroll(rememberScrollState()).padding(14.dp),
                        fontSize = 13.sp
                    )
                }
                if (!startRequested) {
                    Button(onClick = {
                        if (permissionGranted) connect()
                        else permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD7AD62)), modifier = Modifier.fillMaxWidth()) {
                        Text("ابدأ المحادثة الصوتية", color = Color(0xFF0B0C0E), fontWeight = FontWeight.Bold)
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(
                        onClick = {
                            muted = !muted
                            if (muted) socketState.value?.send(JSONObject().put("type", "audio-end").toString())
                            else {
                                micJob.value?.cancel()
                                val ws = socketState.value
                                val rec = audioRecord.value
                                if (ws != null && rec != null && connected) {
                                    micJob.value = scope.launch(Dispatchers.IO) {
                                        val buffer = ByteArray(3200)
                                        while (isActive && connected && !muted) {
                                            val n = rec.read(buffer, 0, buffer.size, AudioRecord.READ_BLOCKING)
                                            if (n > 0) ws.send(JSONObject().put("type","audio").put("data",Base64.encodeToString(buffer.copyOf(n),Base64.NO_WRAP)).toString())
                                        }
                                    }
                                }
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(if (muted) Icons.Default.MicOff else Icons.Default.Mic, null)
                        Spacer(Modifier.width(6.dp))
                        Text(if (muted) "تشغيل الميكروفون" else "كتم الميكروفون")
                    }
                    Button(
                        onClick = { closeCall() },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF5A2929)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.CallEnd, null)
                        Spacer(Modifier.width(6.dp))
                        Text("إنهاء")
                    }
                }
            }
        }
    }
}
