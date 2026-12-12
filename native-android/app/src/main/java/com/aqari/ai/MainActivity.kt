package com.aqari.ai

import android.content.Intent
import android.Manifest
import android.media.MediaRecorder
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.LinearGradient
import android.graphics.Shader
import android.graphics.pdf.PdfDocument
import android.content.ContentValues
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import android.os.Bundle
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Base64
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.compose.BackHandler
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.consume
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.UUID

private val Bg = Color(0xFF0B0C0E)
private val Panel = Color(0xFF15181B)
private val Panel2 = Color(0xFF1D2125)
private val Gold = Color(0xFFD7AD62)
private val GoldLight = Color(0xFFF0D49B)
private val Muted = Color(0xFF9A9DA3)
private val Ink = Color(0xFFF4F0E8)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = android.graphics.Color.rgb(11, 12, 14)
        window.navigationBarColor = android.graphics.Color.rgb(11, 12, 14)
        setContent { AqariApp() }
    }
}

data class ChatLine(val text: String, val fromUser: Boolean, val image: String? = null)
data class ChatSession(val id: String, val title: String, val date: String)
data class AdCampaign(val tag: String, val title: String, val description: String, val buttonText: String, val url: String)
data class ToolItem(val id: String, val title: String, val detail: String, val icon: String)

private val toolItems = listOf(
    ToolItem("card", "بطاقة العقار", "جهّز بطاقة عرض بمعلومات العقار", "▣"),
    ToolItem("compare", "مقارنة العقارات", "قارن السعر والمساحة وسعر المتر", "⇄"),
    ToolItem("calculator", "حاسبة التكاليف", "احسب تقدير الإكساء والاحتياط", "∑"),
    ToolItem("cladding", "حاسبة الإكساء", "قدّر التكلفة حسب مستوى التشطيب", "▧"),
    ToolItem("shares", "حاسبة الأسهم", "حوّل الأسهم إلى مساحة والعكس", "٪"),
    ToolItem("checklist", "قائمة الفحص", "قائمة تدقيق قبل الشراء أو الإيجار", "✓"),
    ToolItem("adgen", "كاتب الإعلانات", "أنشئ إعلاناً عقارياً بثلاث صيغ", "✎"),
    ToolItem("contract", "مسودات العقود", "أنشئ مسودة استرشادية قابلة للمراجعة", "▤"),
    ToolItem("agencies", "دليل المكاتب", "تصفح المكاتب العقارية الموثقة", "▦"),
    ToolItem("exchange", "سعر الصرف", "اعرض آخر الأسعار من المصدر المتصل", "$"),
    ToolItem("myads", "إعلاناتكم", "جهّز رسالة إعلان وأرسلها للدعم", "▣"),
    ToolItem("contact", "تواصل معنا", "قنوات الدعم الرسمية", "☎"),
    ToolItem("profile", "الملف الشخصي", "إدارة حسابك وتسجيل الخروج", "♙")
)

@Composable
fun AqariApp() {
    var page by remember { mutableStateOf("home") }
    var drawerOpen by remember { mutableStateOf(false) }
    val drawerSlide by animateFloatAsState(targetValue = if (drawerOpen) 1f else 0f, label = "drawerSlide")
    val drawerBlur by animateDpAsState(targetValue = if (drawerOpen) 12.dp else 0.dp, label = "drawerBlur")
    var exitDialog by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var imageData by remember { mutableStateOf<String?>(null) }
    var audioData by remember { mutableStateOf<String?>(null) }
    var isRecording by remember { mutableStateOf(false) }
    var isVoiceLocked by remember { mutableStateOf(false) }
    var mediaRecorder by remember { mutableStateOf<MediaRecorder?>(null) }
    var recordingFile by remember { mutableStateOf<java.io.File?>(null) }
    var cardImageData by remember { mutableStateOf<String?>(null) }
    var pendingMediaTarget by remember { mutableStateOf("chat") }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("متصل") }
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("aqari_native", android.content.Context.MODE_PRIVATE) }
    var token by remember { mutableStateOf(prefs.getString("token", null)) }
    var phone by remember { mutableStateOf(prefs.getString("phone", null)) }
    var userName by remember { mutableStateOf(prefs.getString("name", null)) }
    var sessionId by remember { mutableStateOf(UUID.randomUUID().toString()) }
    var toolResult by remember { mutableStateOf("") }
    var preferredFontSize by remember { mutableIntStateOf(prefs.getInt("font_size", 14)) }
    val history = remember { mutableStateListOf<ChatLine>() }
    var sessions by remember { mutableStateOf<List<ChatSession>>(emptyList()) }
    var campaigns by remember { mutableStateOf<List<AdCampaign>>(emptyList()) }
    val scope = rememberCoroutineScope()

    fun startVoiceRecording() {
        runCatching {
            if (isRecording) return
            val file = java.io.File(context.cacheDir, "aqari_voice_${System.currentTimeMillis()}.m4a")
            val recorder = MediaRecorder()
            recorder.setAudioSource(MediaRecorder.AudioSource.MIC)
            recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            recorder.setOutputFile(file.absolutePath)
            recorder.prepare()
            recorder.start()
            mediaRecorder = recorder
            recordingFile = file
            audioData = null
            isRecording = true
            isVoiceLocked = false
            status = "جارٍ التسجيل… ارفع إصبعك للإرسال أو اسحب لفوق للقفل"
        }.onFailure { status = "تعذر بدء التسجيل: " + (it.message ?: "خطأ") }
    }
    fun stopVoiceRecording(): String? {
        val recorder = mediaRecorder ?: return null
        var encoded: String? = null
        runCatching {
            recorder.stop()
            val bytes = recordingFile?.readBytes() ?: error("ملف التسجيل غير موجود")
            encoded = "data:audio/mp4;base64," + Base64.encodeToString(bytes, Base64.NO_WRAP)
            audioData = encoded
            status = "تم إرسال التسجيل"
        }.onFailure {
            status = "التسجيل قصير جداً أو تعذر حفظه"
            recordingFile?.delete()
        }
        runCatching { recorder.reset(); recorder.release() }
        mediaRecorder = null
        isRecording = false
        isVoiceLocked = false
        return encoded
    }
    fun cancelVoiceRecording() {
        val recorder = mediaRecorder
        runCatching { if (recorder?.state == MediaRecorder.MEDIA_RECORDER_STATE_RECORDING) recorder.stop() }
        runCatching { recorder?.reset(); recorder?.release() }
        recordingFile?.delete()
        mediaRecorder = null
        audioData = null
        isRecording = false
        isVoiceLocked = false
        status = "تم إلغاء التسجيل وحذفه"
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) startVoiceRecording() else status = "يجب السماح بالوصول إلى المايك لتسجيل رسالة صوتية"
    }

    LaunchedEffect(Unit) {
        runCatching { AqariApi.get("/health") }
            .onSuccess { health -> status = if (health.optBoolean("ok")) "الخادم متصل" else "الخادم غير جاهز" }
            .onFailure { status = "غير متصل" }
        runCatching { AqariApi.get("/api/ads") }.onSuccess { data ->
            val arr = data.optJSONArray("ads") ?: JSONArray()
            campaigns = (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.let { ad ->
                AdCampaign(ad.optString("tag"), ad.optString("title"), ad.optString("description"), ad.optString("button_text"), ad.optString("target_url"))
            } }
        }
    }

    // Refresh public campaigns while the home screen is visible. Both clients
    // read the same Render API/database, so changes appear without an APK update.
    LaunchedEffect(page) {
        while (page == "home") {
            kotlinx.coroutines.delay(15_000)
            runCatching { AqariApi.get("/api/ads") }.onSuccess { data ->
                val arr = data.optJSONArray("ads") ?: JSONArray()
                campaigns = (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.let { ad ->
                    AdCampaign(ad.optString("tag"), ad.optString("title"), ad.optString("description"), ad.optString("button_text"), ad.optString("target_url"))
                } }
            }
        }
    }
    LaunchedEffect(page, token, phone) {
        if (page == "chat" && !token.isNullOrBlank() && !phone.isNullOrBlank()) {
            runCatching { AqariApi.post("/api/get-sessions", AqariApi.obj("phone" to phone), token) }
                .onSuccess { data ->
                    val arr = data.optJSONArray("sessions") ?: JSONArray()
                    sessions = (0 until arr.length()).mapNotNull { i ->
                        val s = arr.optJSONObject(i) ?: return@mapNotNull null
                        ChatSession(s.optString("id"), s.optString("title"), s.optString("date"))
                    }
                }
        }
    }

    fun navigate(id: String) {
        page = id
        drawerOpen = false
        toolResult = ""
    }
    fun runTask(block: suspend () -> String) {
        if (busy) return
        busy = true
        status = "جارٍ التنفيذ…"
        scope.launch {
            val result = runCatching { block() }.getOrElse { "تعذر إتمام العملية: " + (it.message ?: "خطأ غير معروف") }
            toolResult = result
            busy = false
            status = if (result.startsWith("تعذر")) "تحقق من الاتصال" else "متصل"
        }
    }

    fun sendRecordedVoice(encoded: String) {
        if (busy) return
        val outgoing = message.trim()
        val prior = history.toList()
        history.add(ChatLine(outgoing.ifBlank { "رسالة صوتية" }, true, imageData))
        val outgoingImage = imageData
        message = ""
        imageData = null
        audioData = null
        runTask {
            val payload = AqariApi.obj(
                "message" to outgoing, "image" to outgoingImage, "audio" to encoded, "audioMimeType" to "audio/mp4",
                "history" to AqariApi.history(prior), "phone" to phone
            )
            val reply = runCatching {
                AqariApi.post("/api/chat", payload).optString("reply", "ما وصلني جواب")
            }.getOrElse { "تعذر الحصول على رد من المساعد حالياً: " + (it.message ?: "خطأ اتصال") }
            history.add(ChatLine(reply, false))
            if (!token.isNullOrBlank() && !phone.isNullOrBlank()) {
                AqariApi.post("/api/save-chat", AqariApi.obj(
                    "phone" to phone, "sessionId" to sessionId,
                    "title" to (prior.firstOrNull()?.text ?: outgoing.take(45).ifBlank { "محادثة جديدة" }),
                    "history" to AqariApi.history(history)
                ), token)
            }
            reply
        }
    }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) runCatching {
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: error("تعذرت قراءة الصورة")
            val mime = context.contentResolver.getType(uri) ?: "image/jpeg"
            imageData = "data:" + mime + ";base64," + Base64.encodeToString(bytes, Base64.NO_WRAP)
        }.onFailure { status = it.message ?: "تعذر إرفاق الصورة" }
    }
    val cardImagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) runCatching {
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: error("تعذرت قراءة الصورة")
            val mime = context.contentResolver.getType(uri) ?: "image/jpeg"
            cardImageData = "data:" + mime + ";base64," + Base64.encodeToString(bytes, Base64.NO_WRAP)
        }.onFailure { status = it.message ?: "تعذر اختيار صورة البطاقة" }
    }
    val cameraPicker = rememberLauncherForActivityResult(ActivityResultContracts.TakePicturePreview()) { bitmap: Bitmap? ->
        if (bitmap != null) runCatching {
            val stream = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, 88, stream)
            imageData = "data:image/jpeg;base64," + Base64.encodeToString(stream.toByteArray(), Base64.NO_WRAP)
        }.onFailure { status = "تعذر التقاط الصورة" }
    }
    val cameraPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) cameraPicker.launch(null) else status = "يجب السماح باستخدام الكاميرا لالتقاط صورة"
    }
    val mediaPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result.values.any { it }) {
            if (pendingMediaTarget == "card") cardImagePicker.launch("image/*") else imagePicker.launch("image/*")
        } else status = "لم يتم منح صلاحية الصور والوسائط"
    }
    fun requestCamera() {
        if (context.checkSelfPermission(Manifest.permission.CAMERA) == android.content.pm.PackageManager.PERMISSION_GRANTED) cameraPicker.launch(null)
        else cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
    }
    fun requestMediaPicker() {
        val permissions = if (android.os.Build.VERSION.SDK_INT >= 34) arrayOf(
            Manifest.permission.READ_MEDIA_IMAGES,
            Manifest.permission.READ_MEDIA_VIDEO,
            Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
        ) else if (android.os.Build.VERSION.SDK_INT >= 33) arrayOf(
            Manifest.permission.READ_MEDIA_IMAGES,
            Manifest.permission.READ_MEDIA_VIDEO
        ) else arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        if (permissions.any { context.checkSelfPermission(it) == android.content.pm.PackageManager.PERMISSION_GRANTED }) imagePicker.launch("image/*")
        else { pendingMediaTarget = "chat"; mediaPermissionLauncher.launch(permissions) }
    }
    fun requestCardImagePicker() {
        val permissions = if (android.os.Build.VERSION.SDK_INT >= 34) arrayOf(
            Manifest.permission.READ_MEDIA_IMAGES,
            Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
        ) else if (android.os.Build.VERSION.SDK_INT >= 33) arrayOf(Manifest.permission.READ_MEDIA_IMAGES)
        else arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        if (permissions.any { context.checkSelfPermission(it) == android.content.pm.PackageManager.PERMISSION_GRANTED }) cardImagePicker.launch("image/*")
        else { pendingMediaTarget = "card"; mediaPermissionLauncher.launch(permissions) }
    }

    val voicePicker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val spoken = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (!spoken.isNullOrBlank()) message = listOf(message, spoken).filter { it.isNotBlank() }.joinToString(" ")
    }

    val baseDensity = LocalDensity.current
    val preferredFontScale = preferredFontSize.toFloat() / 14f

    BackHandler(enabled = true) {
        when {
            drawerOpen -> drawerOpen = false
            page != "home" -> navigate("home")
            else -> exitDialog = true
        }
    }

    CompositionLocalProvider(LocalDensity provides Density(baseDensity.density, baseDensity.fontScale * preferredFontScale)) {
    MaterialTheme(colorScheme = darkColorScheme(
        background = Bg, surface = Panel, primary = Gold, onPrimary = Bg,
        onBackground = Ink, onSurface = Ink, secondary = GoldLight
    )) {
        Box(Modifier.fillMaxSize().background(Bg).windowInsetsPadding(WindowInsets.safeDrawing)) {
            Column(Modifier.fillMaxSize().blur(drawerBlur)) {
                Row(
                    Modifier.fillMaxWidth().background(Color(0xFF101215)).padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.size(38.dp).background(Gold, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                        Text("ع", color = Bg, fontSize = 22.sp, fontWeight = FontWeight.Black)
                    }
                    Spacer(Modifier.width(9.dp))
                    Column(Modifier.weight(1f)) {
                        Text("عقاري AI", color = GoldLight, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        Text(if (userName.isNullOrBlank()) "المستشار العقاري الذكي" else "أهلاً، " + userName, color = Muted, fontSize = 10.sp)
                    }
                    Text(status, color = if (busy) Gold else Muted, fontSize = 10.sp)
                    IconButton(onClick = { drawerOpen = true }) {
                        Icon(Icons.Default.Menu, "القائمة الجانبية", tint = GoldLight)
                    }
                }

                val gestureModifier = Modifier.fillMaxSize().pointerInput(page, drawerOpen) {
                    var totalDrag = 0f
                    detectHorizontalDragGestures(
                        onHorizontalDrag = { change, amount ->
                            totalDrag += amount
                            change.consume()
                        },
                        onDragEnd = {
                            if (page == "home" && totalDrag < -85f) drawerOpen = true
                            else if (drawerOpen && totalDrag > 85f) drawerOpen = false
                            totalDrag = 0f
                        },
                        onDragCancel = { totalDrag = 0f }
                    )
                }
                Box(gestureModifier) {
                    when (page) {
                        "home" -> HomeScreen(
                            onChat = { navigate("chat") },
                            onTools = { navigate("tools") },
                            onLegal = { navigate("legaltools") },
                            onAccount = { navigate("profile") },
                            campaigns = campaigns,
                            onOpenUrl = { url -> runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url))) }.onFailure { status = "تعذر فتح الرابط" } },
                            onSelect = { navigate(it) }
                        )
                        "chat" -> ChatScreen(
                            history = history, sessions = sessions, loggedIn = !token.isNullOrBlank(),
                            onRefreshSessions = {
                                runTask {
                                    val data = AqariApi.post("/api/get-sessions", AqariApi.obj("phone" to phone), token)
                                    val arr = data.optJSONArray("sessions") ?: JSONArray()
                                    sessions = (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.let { ChatSession(it.optString("id"), it.optString("title"), it.optString("date")) } }
                                    "تم تحديث قائمة المحادثات"
                                }
                            },
                            onOpenSession = { id ->
                                runTask {
                                    val data = AqariApi.post("/api/get-chat", AqariApi.obj("phone" to phone, "sessionId" to id), token)
                                    val arr = data.optJSONArray("history") ?: JSONArray()
                                    history.clear()
                                    for (i in 0 until arr.length()) {
                                        val line = arr.optJSONObject(i) ?: continue
                                        history.add(ChatLine(line.optString("text"), line.optString("role") == "user"))
                                    }
                                    sessionId = id
                                    "تم فتح المحادثة المحفوظة"
                                }
                            },
                            onDeleteSession = { id ->
                                runTask {
                                    AqariApi.post("/api/clear-chat", AqariApi.obj("phone" to phone, "sessionId" to id), token)
                                    sessions = sessions.filterNot { it.id == id }
                                    "تم حذف المحادثة"
                                }
                            },
                            message = message, onMessage = { message = it },
                            imageData = imageData, onPickImage = { requestMediaPicker() },
                            onCamera = { requestCamera() }, onRemoveImage = { imageData = null },
                            audioData = audioData, isRecording = isRecording, isVoiceLocked = isVoiceLocked, onRemoveAudio = { audioData = null },
                            onVoiceStart = {
                                if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED) startVoiceRecording()
                                else audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            },
                            onVoiceRelease = { stopVoiceRecording()?.let { sendRecordedVoice(it) } },
                            onVoiceLock = { if (isRecording) { isVoiceLocked = true; status = "التسجيل مستمر بالخلفية — اضغط إرسال عندما تنتهي" } },
                            onVoiceCancel = { cancelVoiceRecording() },
                            onVoiceSend = { stopVoiceRecording()?.let { sendRecordedVoice(it) } },
                            busy = busy,
                            onNew = { history.clear(); sessionId = UUID.randomUUID().toString(); toolResult = "" },
                            onSend = {
                                if (!busy && (message.isNotBlank() || imageData != null || audioData != null)) {
                                    val outgoing = message.trim()
                                    val outgoingImage = imageData
                                    val outgoingAudio = audioData
                                    val prior = history.toList()
                                    history.add(ChatLine(outgoing.ifBlank { if (outgoingAudio != null) "رسالة صوتية" else "صورة مرفقة" }, true, outgoingImage))
                                    message = ""; imageData = null; audioData = null
                                    runTask {
                                        val payload = AqariApi.obj(
                                            "message" to outgoing, "image" to outgoingImage, "audio" to outgoingAudio, "audioMimeType" to "audio/mp4",
                                            "history" to AqariApi.history(prior), "phone" to phone
                                        )
                                        val reply = runCatching {
                                            AqariApi.post("/api/chat", payload).optString("reply", "ما وصلني جواب")
                                        }.getOrElse { "تعذر الحصول على رد من المساعد حالياً: " + (it.message ?: "خطأ اتصال") }
                                        history.add(ChatLine(reply, false))
                                        if (!token.isNullOrBlank() && !phone.isNullOrBlank()) {
                                            AqariApi.post("/api/save-chat", AqariApi.obj(
                                                "phone" to phone, "sessionId" to sessionId,
                                                "title" to (prior.firstOrNull()?.text ?: outgoing.take(45).ifBlank { "محادثة جديدة" }),
                                                "history" to AqariApi.history(history)
                                            ), token)
                                        }
                                        reply
                                    }
                                }
                            }
                        )
                        "tools", "legaltools" -> ToolsScreen(onSelect = { navigate(it) }, legalOnly = page == "legaltools")
                        "auth" -> AuthScreen(
                            onBack = { navigate("home") },
                            onLogin = { p, pass ->
                                runTask {
                                    val data = AqariApi.post("/api/login", AqariApi.obj("phone" to normalizePhone(p), "password" to pass))
                                    token = data.optString("token"); phone = data.optString("phone"); userName = data.optString("name")
                                    prefs.edit().putString("token", token).putString("phone", phone).putString("name", userName).apply()
                                    navigate("home")
                                    "تم تسجيل الدخول بنجاح"
                                }
                            },
                            onSendOtp = { p ->
                                runTask {
                                    val data = AqariApi.post("/api/send-otp", AqariApi.obj("phone" to normalizePhone(p)))
                                    "تم إرسال رمز التحقق. أدخل الرمز الذي وصلك برسالة." + "\nمعرّف العملية: " + data.optString("verificationId")
                                }
                            },
                            onRegister = { p, otpId, otp, pass, name ->
                                runTask {
                                    val data = AqariApi.post("/api/register", AqariApi.obj(
                                        "phone" to normalizePhone(p), "verificationId" to otpId, "code" to otp,
                                        "password" to pass, "name" to name
                                    ))
                                    token = data.optString("token"); phone = data.optString("phone"); userName = data.optString("name")
                                    prefs.edit().putString("token", token).putString("phone", phone).putString("name", userName).apply()
                                    navigate("home")
                                    "تم إنشاء الحساب بنجاح"
                                }
                            },
                            onResetPassword = { p, otpId, otp, newPassword ->
                                runTask {
                                    val data = AqariApi.post("/api/reset-password", AqariApi.obj(
                                        "phone" to normalizePhone(p), "verificationId" to otpId,
                                        "code" to otp, "newPassword" to newPassword
                                    ))
                                    navigate("auth")
                                    "تم تغيير كلمة المرور بنجاح. سجّل الدخول الآن."
                                }
                            },
                            busy = busy, result = toolResult
                        )
                        "profile" -> ProfileScreen(
                            name = userName, phone = phone, loggedIn = !token.isNullOrBlank(),
                            onLogin = { navigate("auth") },
                            onLogout = {
                                token = null; phone = null; userName = null
                                prefs.edit().clear().apply()
                                "تم تسجيل الخروج"
                            },
                            onUpdateName = { newName, password ->
                                runTask {
                                    val data = AqariApi.post("/api/update-name", AqariApi.obj(
                                        "phone" to phone, "password" to password, "newName" to newName
                                    ), token)
                                    token = data.optString("token", token ?: "")
                                    userName = data.optString("name")
                                    prefs.edit().putString("token", token).putString("name", userName).apply()
                                    "تم تحديث بيانات الحساب"
                                }
                            },
                            busy = busy, result = toolResult, fontSize = preferredFontSize.toFloat(),
                            onFontSizeChange = { value -> preferredFontSize = value.toInt(); prefs.edit().putInt("font_size", value.toInt()).apply() },
                            onAvatarChange = { value -> prefs.edit().putString("avatar", value).apply() }
                        )
                        else -> ToolDetailScreen(
                            id = page, result = toolResult, busy = busy,
                            onBack = { navigate("home") },
                            onSubmit = { fields -> handleTool(page, fields, ::runTask) { toolResult = it } },
                            onOpenChat = { navigate("chat") },
                            onOpenAuth = { navigate("auth") },
                            cardImageData = cardImageData,
                            onPickCardImage = { requestCardImagePicker() },
                            onClearCardImage = { cardImageData = null }
                        )
                    }
                }
            }

            if (drawerOpen || drawerSlide > 0.001f) {
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.62f * drawerSlide)).clickable { drawerOpen = false })
                Column(
                    Modifier.align(Alignment.CenterEnd).fillMaxHeight().width(286.dp)
                        .graphicsLayer { translationX = (1f - drawerSlide) * size.width }
                        .background(Color(0xFF101215)).clickable { }
                        .padding(horizontal = 14.dp, vertical = 16.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 18.dp)) {
                        Box(Modifier.size(42.dp).background(Gold, RoundedCornerShape(13.dp)), contentAlignment = Alignment.Center) {
                            Text("ع", color = Bg, fontSize = 23.sp, fontWeight = FontWeight.Black)
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text("عقاري AI", color = GoldLight, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                            Text("المستشار العقاري الذكي", color = Muted, fontSize = 10.sp)
                        }
                        IconButton(onClick = { drawerOpen = false }) { Icon(Icons.Default.Close, "إغلاق", tint = Muted) }
                    }
                    Text(if (userName.isNullOrBlank()) "حسابي" else userName.orEmpty(), color = Ink, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 8.dp, bottom = 12.dp))
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        items(sidebarItems) { item ->
                            if (item.id.startsWith("_")) {
                                Text(item.title, color = Muted, fontSize = 10.sp, modifier = Modifier.padding(start = 9.dp, top = 13.dp, bottom = 4.dp))
                            } else {
                                Row(
                                    Modifier.fillMaxWidth().background(if (page == item.id) Color(0xFF292319) else Color.Transparent, RoundedCornerShape(11.dp))
                                        .clickable { navigate(item.id) }.padding(horizontal = 11.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(item.icon, color = Gold, fontSize = 17.sp, modifier = Modifier.width(30.dp))
                                    Text(item.title, color = if (page == item.id) GoldLight else Ink, fontSize = 13.sp)
                                }
                            }
                        }
                    }
                }
            }
            if (exitDialog) {
                AlertDialog(
                    onDismissRequest = { exitDialog = false },
                    title = { Text("الخروج من عقاري AI", color = GoldLight) },
                    text = { Text("هل تريد إغلاق التطبيق؟", color = Ink) },
                    confirmButton = {
                        TextButton(onClick = { exitDialog = false; (context as? ComponentActivity)?.finish() }) {
                            Text("خروج", color = GoldLight)
                        }
                    },
                    dismissButton = { TextButton(onClick = { exitDialog = false }) { Text("إلغاء", color = Muted) } },
                    containerColor = Panel
                )
            }
        }
    }
    }
}

private data class NavItem(val id: String, val title: String, val icon: String)
private val sidebarItems = listOf(
    NavItem("_main", "القائمة الرئيسية", ""),
    NavItem("home", "الرئيسية", "◈"),
    NavItem("chat", "المساعد الذكي", "✧"),
    NavItem("agencies", "دليل المكاتب", "▦"),
    NavItem("_tools", "مركز الأدوات", ""),
    NavItem("tools", "مركز الأدوات العقارية", "⚒"),
    NavItem("exchange", "سعر الصرف", "$"),
    NavItem("_support", "الدعم والمساعدة", ""),
    NavItem("contact", "تواصل معنا", "☎"),
    NavItem("myads", "إعلاناتكم", "▣"),
    NavItem("_account", "حسابك", ""),
    NavItem("profile", "الملف الشخصي", "♙")
)

private fun normalizePhone(raw: String): String {
    val p = raw.filter { it.isDigit() || it == '+' }
    return when {
        p.startsWith("+9630") -> "+963" + p.drop(5)
        p.startsWith("09") -> "+963" + p.drop(1)
        p.startsWith("9") -> "+963" + p
        !p.startsWith("+") -> "+963" + p
        else -> p
    }
}

@Composable
fun HomeScreen(
    onChat: () -> Unit, onTools: () -> Unit, onLegal: () -> Unit,
    onAccount: () -> Unit, campaigns: List<AdCampaign>, onOpenUrl: (String) -> Unit, onSelect: (String) -> Unit
) {
    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 15.dp, vertical = 13.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Column(Modifier.fillMaxWidth().background(
                androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color(0xFF302515), Panel, Color(0xFF111315))),
                RoundedCornerShape(22.dp)
            ).padding(22.dp)) {
                Text("SMART REAL ESTATE LEGAL ADVISOR", color = Gold, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(12.dp))
                Text("قبل ما توقّع… خلّي عقاري AI يراجع معك الصورة كاملة.", color = Ink, fontSize = 24.sp, fontWeight = FontWeight.Bold, lineHeight = 35.sp)
                Spacer(Modifier.height(10.dp))
                Text("مستشارك العقاري والقانوني الذكي لفهم العقود، مراجعة البنود، تبسيط الإجراءات والتنبيه للمخاطر.", color = Muted, fontSize = 13.sp, lineHeight = 23.sp)
                Spacer(Modifier.height(17.dp))
                Button(onClick = onChat, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Gold)) {
                    Text("استشارة المساعد الذكي ✧", color = Bg, fontWeight = FontWeight.Bold)
                }
                OutlinedButton(onClick = onLegal, modifier = Modifier.fillMaxWidth()) {
                    Text("استكشف الأدوات القانونية", color = GoldLight)
                }
            }
        }
        item { Text("إعلانات مميزة", color = GoldLight, fontSize = 17.sp, fontWeight = FontWeight.Bold) }
        if (campaigns.isEmpty()) {
            item {
                Column(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(15.dp)).padding(16.dp)) {
                    Text("لا توجد إعلانات مميزة حالياً", color = Ink, fontWeight = FontWeight.Bold)
                    Text("ستظهر هنا الإعلانات المميزة عند نشرها على المنصة.", color = Muted, fontSize = 11.sp, modifier = Modifier.padding(top = 5.dp))
                }
            }
        } else {
            items(campaigns) { ad ->
                Column(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(15.dp)).padding(15.dp)) {
                    Text(ad.tag, color = Gold, fontSize = 10.sp)
                    Text(ad.title, color = Ink, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 5.dp))
                    Text(ad.description, color = Muted, fontSize = 12.sp, lineHeight = 20.sp, modifier = Modifier.padding(top = 5.dp))
                    if (ad.url.startsWith("https://") || ad.url.startsWith("http://")) {
                        Button(onClick = { onOpenUrl(ad.url) }, colors = ButtonDefaults.buttonColors(containerColor = Gold), modifier = Modifier.padding(top = 8.dp)) {
                            Text(ad.buttonText.ifBlank { "التفاصيل" }, color = Bg)
                        }
                    }
                }
            }
        }
        item {
            Text("كيف يساعدك عقاري AI؟", color = GoldLight, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                listOf(
                    Triple("⚖", "فهم العقد العقاري", "بسّط صياغة العقد وافهم الالتزامات والحقوق قبل التوقيع."),
                    Triple("⌕", "مراجعة البنود والمخاطر", "اكتشف البنود الغامضة والنقاط التي تحتاج إلى تحقق قانوني."),
                    Triple("▤", "إرشادك في الإجراءات", "اعرف ما الذي ينبغي التحقق منه قبل إتمام أي معاملة عقارية.")
                ).forEach { item ->
                    Row(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(14.dp)).padding(13.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(item.first, color = Gold, fontSize = 22.sp, modifier = Modifier.width(42.dp))
                        Column(Modifier.weight(1f)) {
                            Text(item.second, color = Ink, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            Text(item.third, color = Muted, fontSize = 11.sp, lineHeight = 18.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ChatScreen(
    history: List<ChatLine>, sessions: List<ChatSession>, loggedIn: Boolean,
    onRefreshSessions: () -> Unit, onOpenSession: (String) -> Unit, onDeleteSession: (String) -> Unit,
    message: String, onMessage: (String) -> Unit,
    imageData: String?, onPickImage: () -> Unit, onCamera: () -> Unit, onRemoveImage: () -> Unit,
    audioData: String?, isRecording: Boolean, isVoiceLocked: Boolean, onRemoveAudio: () -> Unit,
    onVoiceStart: () -> Unit, onVoiceRelease: () -> Unit, onVoiceLock: () -> Unit,
    onVoiceCancel: () -> Unit, onVoiceSend: () -> Unit, busy: Boolean, onNew: () -> Unit, onSend: () -> Unit
) {
    var showSessions by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().imePadding().padding(horizontal = 12.dp, vertical = 9.dp)) {
        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("✧", color = Gold, fontSize = 24.sp); Spacer(Modifier.width(9.dp))
            Column(Modifier.weight(1f)) { Text("المساعد العقاري الذكي", color = GoldLight, fontWeight = FontWeight.Bold); Text("اسأل عن العقارات والعقود والإجراءات", color = Muted, fontSize = 11.sp) }
            TextButton(onClick = { showSessions = !showSessions; if (showSessions) onRefreshSessions() }) { Text("المحفوظة", color = GoldLight, fontSize = 10.sp) }
            TextButton(onClick = onNew) { Text("جديدة +", color = GoldLight, fontSize = 10.sp) }
        }
        if (showSessions) {
            Column(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(13.dp)).padding(9.dp)) {
                if (!loggedIn) Text("سجّل الدخول لعرض محادثاتك المحفوظة.", color = Muted, fontSize = 11.sp)
                else if (sessions.isEmpty()) Text("لا توجد محادثات محفوظة بعد.", color = Muted, fontSize = 11.sp)
                sessions.forEach { session ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { onOpenSession(session.id); showSessions = false }, modifier = Modifier.weight(1f)) {
                            Text(session.title, color = Ink, maxLines = 1)
                        }
                        TextButton(onClick = { onDeleteSession(session.id) }) { Text("حذف", color = Color(0xFFE17C7C), fontSize = 10.sp) }
                    }
                }
            }
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth().background(Panel, RoundedCornerShape(18.dp)).padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (history.isEmpty()) item { Text("أهلاً وسهلاً بك! 👋\nأنا مستشارك القانوني العقاري الذكي. فيني ساعدك تفهم العقود والبنود والإجراءات. شو حابب نعمل اليوم؟", color = Ink, modifier = Modifier.fillMaxWidth().padding(8.dp), lineHeight = 25.sp) }
            items(history) { line ->
                Column(Modifier.fillMaxWidth(), horizontalAlignment = if (line.fromUser) Alignment.End else Alignment.Start) {
                    Column(Modifier.widthIn(max = 310.dp).background(if (line.fromUser) Color(0xFF44351E) else Panel2, RoundedCornerShape(15.dp)).padding(13.dp)) {
                        Text(line.text, color = Ink, fontSize = 13.sp, lineHeight = 22.sp)
                        if (line.image != null) Text("📷 صورة مرفقة", color = GoldLight, fontSize = 11.sp)
                    }
                }
            }
            if (busy) item { Text("عقاري AI عم يراجع سؤالك…", color = Gold, fontSize = 12.sp) }
        }
        if (audioData != null) Row(Modifier.fillMaxWidth().padding(top = 7.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("تم تسجيل رسالة صوتية", color = GoldLight, modifier = Modifier.weight(1f))
            TextButton(onClick = onRemoveAudio) { Text("إزالة", color = Color(0xFFE17C7C)) }
        }
        if (isRecording) Text(if (isVoiceLocked) "● التسجيل مستمر — يمكنك رفع إصبعك والضغط على إرسال عند الانتهاء" else "● جارٍ التسجيل… ارفع إصبعك للإرسال أو اسحب لفوق لقفل التسجيل", color = Color(0xFFE17C7C), fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp))
        if (isVoiceLocked) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onVoiceCancel, modifier = Modifier.weight(1f)) { Text("إلغاء وحذف", color = Color(0xFFE17C7C)) }
            Button(onClick = onVoiceSend, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = Gold)) { Text("إرسال الصوت ↑", color = Bg) }
        }
        if (imageData != null) Row(Modifier.fillMaxWidth().padding(top = 7.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("تم إرفاق صورة", color = GoldLight, modifier = Modifier.weight(1f))
            TextButton(onClick = onRemoveImage) { Text("إزالة", color = Color(0xFFE17C7C)) }
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp).background(Panel2, RoundedCornerShape(22.dp)).padding(5.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onPickImage) { Icon(Icons.Default.AddPhotoAlternate, "المعرض", tint = GoldLight) }
            IconButton(onClick = onCamera) { Icon(Icons.Default.PhotoCamera, "الكاميرا", tint = GoldLight) }
            BasicTextField(value = message, onValueChange = onMessage, modifier = Modifier.weight(1f).padding(vertical = 12.dp), textStyle = androidx.compose.ui.text.TextStyle(color = Ink, fontSize = 14.sp, textAlign = TextAlign.Right), decorationBox = { inner -> Box { if (message.isEmpty()) Text("اسأل عقاري AI…", color = Muted, fontSize = 14.sp); inner() } })
            Box(
                Modifier.size(48.dp).pointerInput(isRecording, isVoiceLocked) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        onVoiceStart()
                        var locked = false
                        var cancelled = false
                        do {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            val delta = change.position - down.position
                            if (delta.x < -70f) {
                                cancelled = true
                                onVoiceCancel()
                                change.consume()
                                break
                            }
                            if (delta.y < -70f && !locked) {
                                locked = true
                                onVoiceLock()
                            }
                            val pressed = change.pressed
                            change.consume()
                        } while (pressed)
                        if (!cancelled && !locked) onVoiceRelease()
                    }
                },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.Mic, "اضغط مطولاً للتسجيل", tint = if (isRecording) Color(0xFFE17C7C) else GoldLight, modifier = Modifier.size(24.dp))
            }
            IconButton(onClick = onSend, enabled = !busy) { Icon(Icons.Default.Send, "إرسال", tint = Gold) }
        }
    }
}

@Composable
fun ToolsScreen(onSelect: (String) -> Unit, legalOnly: Boolean = false) {
    val items = if (legalOnly) toolItems.filter { it.id in listOf("compare", "checklist", "contract") } else toolItems
    LazyColumn(Modifier.fillMaxSize().padding(15.dp), verticalArrangement = Arrangement.spacedBy(11.dp)) {
        item {
            Text(if (legalOnly) "الأدوات العقارية القانونية" else "مركز الأدوات العقارية", color = GoldLight, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Text(if (legalOnly) "أدوات لمراجعة البنود والتحقق وإعداد المسودات." else "كل أدوات المنصة ظاهرة وقابلة للفتح من هنا.", color = Muted, fontSize = 12.sp)
        }
        items(items) { item ->
            Row(
                Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(15.dp))
                    .clickable { onSelect(item.id) }.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(item.icon, color = Gold, fontSize = 23.sp, modifier = Modifier.width(44.dp))
                Column(Modifier.weight(1f)) {
                    Text(item.title, color = Ink, fontWeight = FontWeight.Bold)
                    Text(item.detail, color = Muted, fontSize = 11.sp)
                }
                Button(onClick = { onSelect(item.id) }, colors = ButtonDefaults.buttonColors(containerColor = Gold), contentPadding = PaddingValues(horizontal = 13.dp, vertical = 7.dp)) {
                    Text("فتح", color = Bg)
                }
            }
        }
    }
}

@Composable
fun AuthScreen(
    onBack: () -> Unit, onLogin: (String, String) -> Unit,
    onSendOtp: (String) -> Unit, onRegister: (String, String, String, String, String) -> Unit,
    onResetPassword: (String, String, String, String) -> Unit,
    busy: Boolean, result: String
) {
    var mode by remember { mutableStateOf("login") }
    var phone by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var otpId by remember { mutableStateOf("") }
    var otp by remember { mutableStateOf("") }
    LaunchedEffect(result) {
        // The website keeps the OTP verification id in memory; mirror that flow
        // natively so users do not have to copy/paste an internal transaction id.
        val marker = "معرّف العملية: "
        if (result.contains(marker)) {
            otpId = result.substringAfter(marker).trim()
        }
        if (result.contains("تم تغيير كلمة المرور")) mode = "login"
    }
    Column(Modifier.fillMaxSize().imePadding().padding(18.dp)) {
        TextButton(onClick = onBack) { Text("← الرئيسية", color = GoldLight) }
        Text(
            when (mode) { "login" -> "تسجيل الدخول"; "register" -> "إنشاء حساب جديد"; else -> "استعادة كلمة المرور" },
            color = GoldLight, fontSize = 23.sp, fontWeight = FontWeight.Bold
        )
        Text("استخدم رقم هاتفك المسجل لدى عقاري AI.", color = Muted, fontSize = 12.sp)
        Spacer(Modifier.height(14.dp))
        AppField("رقم الهاتف مع رمز الدولة", phone, { phone = it })
        when (mode) {
            "login" -> {
                AppField("كلمة المرور", password, { password = it }, secret = true)
                Button(
                    onClick = { onLogin(phone.trim(), password) },
                    enabled = !busy && phone.isNotBlank() && password.isNotBlank(),
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = Gold)
                ) { Text("دخول", color = Bg) }
                TextButton(onClick = { mode = "register" }, modifier = Modifier.fillMaxWidth()) { Text("إنشاء حساب جديد", color = GoldLight) }
                TextButton(onClick = { mode = "forgot" }, modifier = Modifier.fillMaxWidth()) { Text("نسيت كلمة المرور؟", color = GoldLight) }
            }
            "register" -> {
                AppField("الاسم الكامل", name, { name = it })
                // verificationId is stored internally from the send-OTP response; users enter only the six-digit OTP.
                AppField("رمز التحقق", otp, { otp = it })
                AppField("كلمة المرور (6 أحرف على الأقل)", password, { password = it }, secret = true)
                Button(onClick = { onSendOtp(phone.trim()) }, enabled = !busy && phone.isNotBlank(), modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Panel2)) {
                    Text("إرسال رمز التحقق", color = GoldLight)
                }
                Button(
                    onClick = { onRegister(phone.trim(), otpId.trim(), otp.trim(), password, name.trim()) },
                    enabled = !busy && phone.isNotBlank() && otpId.isNotBlank() && otp.isNotBlank() && password.length >= 6 && name.isNotBlank(),
                    modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Gold)
                ) { Text("إنشاء الحساب", color = Bg) }
                TextButton(onClick = { mode = "login" }, modifier = Modifier.fillMaxWidth()) { Text("لدي حساب بالفعل", color = GoldLight) }
            }
            else -> {
                // verificationId is stored internally from the send-OTP response; users enter only the six-digit OTP.
                AppField("رمز التحقق", otp, { otp = it })
                AppField("كلمة المرور الجديدة", password, { password = it }, secret = true)
                Button(onClick = { onSendOtp(phone.trim()) }, enabled = !busy && phone.isNotBlank(), modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Panel2)) {
                    Text("إرسال رمز الاستعادة", color = GoldLight)
                }
                Button(
                    onClick = { onResetPassword(phone.trim(), otpId.trim(), otp.trim(), password) },
                    enabled = !busy && phone.isNotBlank() && otpId.isNotBlank() && otp.isNotBlank() && password.length >= 6,
                    modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Gold)
                ) { Text("تغيير كلمة المرور", color = Bg) }
                TextButton(onClick = { mode = "login" }, modifier = Modifier.fillMaxWidth()) { Text("العودة لتسجيل الدخول", color = GoldLight) }
            }
        }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth(), color = Gold)
        if (result.isNotBlank()) Text(result.substringBefore("\nمعرّف العملية: "), color = GoldLight, fontSize = 12.sp, modifier = Modifier.padding(top = 12.dp))
    }
}

@Composable
fun ProfileScreen(
    name: String?, phone: String?, loggedIn: Boolean,
    onLogin: () -> Unit, onLogout: () -> Unit, onUpdateName: (String, String) -> Unit,
    busy: Boolean, result: String, fontSize: Float, onFontSizeChange: (Float) -> Unit, onAvatarChange: (String) -> Unit
) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("aqari_native", android.content.Context.MODE_PRIVATE) }
    var newName by remember(name) { mutableStateOf(name.orEmpty()) }
    var password by remember { mutableStateOf("") }
    var avatar by remember { mutableStateOf(prefs.getString("avatar", "م") ?: "م") }
    LazyColumn(Modifier.fillMaxSize().imePadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Text("حسابي", color = GoldLight, fontSize = 23.sp, fontWeight = FontWeight.Bold)
            Text("إدارة بيانات حسابك وتخصيص مظهر التطبيق.", color = Muted, fontSize = 12.sp)
        }
        item {
            Column(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(17.dp)).padding(18.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(62.dp).background(Color(0xFF29231A), RoundedCornerShape(31.dp)), contentAlignment = Alignment.Center) {
                        Text(avatar, color = GoldLight, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.width(13.dp))
                    Column {
                        Text(if (loggedIn) name ?: "مستخدم عقاري AI" else "تصفح دون تسجيل الدخول", color = Ink, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        if (loggedIn) Text(phone.orEmpty(), color = Muted, fontSize = 11.sp)
                    }
                }
                Text("اختر رمز الصورة الشخصية", color = Muted, fontSize = 11.sp, modifier = Modifier.padding(top = 15.dp, bottom = 7.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    listOf("م", "⌂", "⚖", "✦", "🏡").forEach { symbol ->
                        OutlinedButton(onClick = { avatar = symbol; onAvatarChange(symbol) }, contentPadding = PaddingValues(horizontal = 11.dp, vertical = 5.dp)) {
                            Text(symbol, color = if (avatar == symbol) Gold else Ink, fontSize = 17.sp)
                        }
                    }
                }
                if (!loggedIn) {
                    Button(onClick = onLogin, modifier = Modifier.fillMaxWidth().padding(top = 12.dp), colors = ButtonDefaults.buttonColors(containerColor = Gold)) {
                        Text("تسجيل الدخول / إنشاء حساب", color = Bg)
                    }
                }
            }
        }
        if (loggedIn) item {
            Column(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(17.dp)).padding(16.dp)) {
                Text("تعديل بيانات الحساب", color = GoldLight, fontWeight = FontWeight.Bold)
                AppField("الاسم الجديد", newName, { newName = it })
                AppField("كلمة المرور الحالية للتأكيد", password, { password = it }, secret = true)
                Button(
                    onClick = { onUpdateName(newName.trim(), password) },
                    enabled = !busy && newName.length >= 2 && password.isNotBlank(),
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = Gold)
                ) { Text("حفظ التغييرات", color = Bg) }
                TextButton(onClick = onLogout) { Text("تسجيل الخروج", color = Color(0xFFE17C7C)) }
            }
        }
        item {
            Column(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(17.dp)).padding(16.dp)) {
                Text("تخصيص العرض", color = GoldLight, fontWeight = FontWeight.Bold)
                Text("حجم الخط: " + fontSize.toInt() + "px", color = Ink, modifier = Modifier.padding(top = 10.dp))
                Slider(value = fontSize, onValueChange = onFontSizeChange, valueRange = 12f..34f, steps = 21, colors = SliderDefaults.colors(thumbColor = Gold, activeTrackColor = Gold))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("12px", color = Muted, fontSize = 10.sp)
                    Text("34px", color = Muted, fontSize = 10.sp)
                }
                Text("يتم تطبيق حجم الخط وحفظ تفضيلات العرض تلقائياً.", color = Muted, fontSize = 10.sp, modifier = Modifier.padding(top = 5.dp))
            }
        }
        if (busy) item { LinearProgressIndicator(Modifier.fillMaxWidth(), color = Gold) }
        if (result.isNotBlank()) item { Text(result, color = GoldLight, fontSize = 12.sp) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ToolDetailScreen(
    id: String, result: String, busy: Boolean, onBack: () -> Unit,
    onSubmit: (Map<String, String>) -> Unit, onOpenChat: () -> Unit, onOpenAuth: () -> Unit,
    cardImageData: String?, onPickCardImage: () -> Unit, onClearCardImage: () -> Unit
) {
    val title = toolItems.firstOrNull { it.id == id }?.title ?: id
    val values = remember(id) { mutableStateMapOf<String, String>() }
    var rateText by remember { mutableStateOf("") }
    var marketBuy by remember { mutableStateOf("") }
    var marketSell by remember { mutableStateOf("") }
    var cbsBuy by remember { mutableStateOf("") }
    var cbsSell by remember { mutableStateOf("") }
    var rateStatus by remember { mutableStateOf("لم يتم تحديث الأسعار بعد") }
    var contractType by remember(id) { mutableStateOf("عقد مكتب عقاري - إيجار") }
    var claddingLevel by remember(id) { mutableStateOf("1.5") }
    var usdAmount by remember { mutableStateOf("") }
    var sypInput by remember { mutableStateOf("") }
    var agencies by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var agenciesLoading by remember { mutableStateOf(false) }
    var agencyQuery by remember { mutableStateOf("") }
    var localResult by remember(id) { mutableStateOf("") }
    var shareMode by remember { mutableStateOf("area") }
    val checks = listOf(
        "مطابقة هوية المالك وصفته القانونية",
        "الاطلاع على سند الملكية والطابو والقيود",
        "التحقق من الرهون والحجوزات والإشارات",
        "التأكد من المساحة والحدود والوصف",
        "فحص سلامة البناء والرطوبة والتمديدات",
        "مراجعة فواتير الخدمات والالتزامات",
        "توثيق السعر وطريقة الدفع والتسليم",
        "مراجعة العقد مع محامٍ مختص"
    )
    val checked = remember { mutableStateListOf<Boolean>().apply { repeat(checks.size) { add(false) } } }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    LaunchedEffect(id) {
        if (id == "agencies") {
            agenciesLoading = true
            runCatching { AqariApi.get("/api/agencies") }
                .onSuccess { json ->
                    val arr = json.optJSONArray("agencies") ?: JSONArray()
                    agencies = (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i) }
                    localResult = ""
                }
                .onFailure { localResult = it.message ?: "تعذر تحميل دليل المكاتب" }
            agenciesLoading = false
        }
    }

    val formFields: List<Pair<String, String>> = when (id) {
        "adgen" -> listOf("نوع العقار" to "type", "المنطقة" to "area", "المساحة" to "size", "السعر" to "price", "ميزات العقار" to "specs")
        "contract" -> listOf("المدينة / المنطقة (اختياري)" to "region", "التفاصيل والشروط المتفق عليها (اختياري)" to "details")
        "calculator" -> listOf("المساحة بالمتر المربع" to "area", "تكلفة المتر بالدولار" to "rate", "نسبة الاحتياط %" to "extra")
        "cladding" -> listOf("المساحة (م²)" to "area")
        "shares" -> listOf("المساحة الإجمالية (م²)" to "totalArea", "عدد الأسهم الإجمالي" to "totalShares", "القيمة المراد تحويلها" to "value")
        "compare" -> listOf("اسم العقار الأول" to "aName", "سعر العقار الأول" to "aPrice", "مساحة العقار الأول" to "aArea", "اسم العقار الثاني" to "bName", "سعر العقار الثاني" to "bPrice", "مساحة العقار الثاني" to "bArea")
        "card" -> listOf("عنوان العقار" to "title", "المنطقة" to "area", "السعر" to "price", "المساحة (م²)" to "size", "عدد الغرف" to "rooms", "رقم التواصل / المكتب" to "phone", "وصف مختصر" to "details")
        "myads" -> listOf("تفاصيل الإعلان كاملة" to "details")
        else -> emptyList()
    }

    LazyColumn(
        Modifier.fillMaxSize().imePadding().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            TextButton(onClick = onBack) { Text("← الرئيسية", color = GoldLight) }
            Text(title, color = GoldLight, fontSize = 23.sp, fontWeight = FontWeight.Bold)
            Text(when (id) {
                "contract" -> "أنشئ مسودة استرشادية، ثم راجعها مع محامٍ مختص."
                "card" -> "أدخل بيانات العقار وشارك بطاقة معلوماته."
                "agencies" -> "تصفح المكاتب العقارية الموثقة وتواصل معها."
                "exchange" -> "تحديث الأسعار من مصدر المنصة المرتبط."
                else -> "أداة عقارية من منصة عقاري AI."
            }, color = Muted, fontSize = 12.sp, lineHeight = 20.sp)
        }

        when (id) {
            "agencies" -> {
                item {
                    Column(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(17.dp)).padding(14.dp)) {
                        AppField("ابحث باسم المكتب أو المنطقة", agencyQuery, { agencyQuery = it })
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Text(if (agenciesLoading) "جارٍ تحميل الدليل…" else "المكاتب الموثّقة: " + agencies.size, color = Muted, fontSize = 11.sp)
                            TextButton(
                                onClick = {
                                    scope.launch {
                                        agenciesLoading = true
                                        runCatching { AqariApi.get("/api/agencies") }
                                            .onSuccess { json ->
                                                val arr = json.optJSONArray("agencies") ?: JSONArray()
                                                agencies = (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i) }
                                                localResult = ""
                                            }
                                            .onFailure { localResult = it.message ?: "تعذر تحميل الدليل" }
                                        agenciesLoading = false
                                    }
                                },
                                enabled = !agenciesLoading
                            ) { Text("تحديث الدليل ↻", color = GoldLight) }
                        }
                    }
                    if (agenciesLoading) LinearProgressIndicator(Modifier.fillMaxWidth(), color = Gold)
                    if (localResult.isNotBlank()) Text("تعذّر تحميل دليل المكاتب: " + localResult, color = Color(0xFFE17C7C), fontSize = 11.sp)
                }
                val filtered = agencies.filter { agency ->
                    listOf("name", "region", "description", "address", "contact_person", "working_hours")
                        .any { key -> agency.optString(key).contains(agencyQuery.trim(), ignoreCase = true) }
                }
                if (!agenciesLoading && agencies.isEmpty()) item {
                    Column(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(16.dp)).padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("⌂", color = Gold, fontSize = 30.sp)
                        Text(if (localResult.isBlank()) "لا توجد مكاتب منشورة حالياً" else "تعذّر تحميل دليل المكاتب", color = GoldLight, fontWeight = FontWeight.Bold)
                        Text(if (localResult.isBlank()) "سيظهر هنا كل مكتب عقاري موثّق عند إضافته إلى الدليل." else "تحقق من اتصال الإنترنت ثم اضغط تحديث الدليل.", color = Muted, fontSize = 11.sp, textAlign = TextAlign.Center)
                    }
                }
                if (agencies.isNotEmpty() && filtered.isEmpty()) item {
                    Text("ما لقينا مكاتب مطابقة لبحثك. جرّب اسم أو منطقة مختلفة.", color = Muted, fontSize = 12.sp, modifier = Modifier.fillMaxWidth().padding(18.dp), textAlign = TextAlign.Center)
                }
                items(filtered) { agency ->
                    Column(
                        Modifier.fillMaxWidth()
                            .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color(0xFF1B1E20), Color(0xFF131518))), RoundedCornerShape(17.dp))
                            .padding(16.dp)
                    ) {
                        Row(verticalAlignment = Alignment.Top) {
                            Box(Modifier.size(52.dp).background(Color(0xFF302515), RoundedCornerShape(15.dp)), contentAlignment = Alignment.Center) {
                                val logo = agency.optString("logo_url")
                                if (logo.startsWith("https://") || logo.startsWith("http://")) {
                                    coil.compose.AsyncImage(
                                        model = logo,
                                        contentDescription = "شعار " + agency.optString("name"),
                                        modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(15.dp)),
                                        contentScale = androidx.compose.ui.layout.ContentScale.Crop
                                    )
                                } else Text("⌂", color = GoldLight, fontSize = 25.sp)
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(agency.optString("name", "مكتب عقاري"), color = GoldLight, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                Text("⌖ " + agency.optString("region", "المنطقة غير محددة"), color = Gold, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text("✓ موثّق", color = Color(0xFF9BD2AD), fontSize = 10.sp)
                                if (agency.optBoolean("is_featured")) Text("مميز", color = Gold, fontSize = 10.sp, modifier = Modifier.padding(top = 5.dp))
                            }
                        }
                        if (agency.optString("address").isNotBlank()) Text("العنوان: " + agency.optString("address"), color = Muted, fontSize = 11.sp, lineHeight = 18.sp, modifier = Modifier.padding(top = 11.dp))
                        if (agency.optString("description").isNotBlank()) Text(agency.optString("description"), color = Ink, fontSize = 12.sp, lineHeight = 20.sp, modifier = Modifier.padding(top = 8.dp))
                        if (agency.optString("working_hours").isNotBlank()) Text("أوقات الدوام: " + agency.optString("working_hours"), color = Muted, fontSize = 11.sp, modifier = Modifier.padding(top = 7.dp))
                        if (agency.optString("contact_person").isNotBlank()) Text("المسؤول: " + agency.optString("contact_person"), color = Muted, fontSize = 11.sp, modifier = Modifier.padding(top = 5.dp))
                        HorizontalDivider(color = Color(0xFF34383B), modifier = Modifier.padding(vertical = 12.dp))
                        val phoneNumber = agency.optString("phone").trim()
                        val whatsappNumber = agency.optString("whatsapp").ifBlank { phoneNumber }.filter { it.isDigit() }
                        val alternate = agency.optString("alternate_phone").trim()
                        val email = agency.optString("email").trim()
                        val mapUrl = agency.optString("map_url").trim()
                        val website = agency.optString("website").trim()
                        val facebook = agency.optString("facebook_url").trim()
                        val instagram = agency.optString("instagram_url").trim()
                        Text(if (phoneNumber.isNotBlank()) "متاح للتواصل المباشر" else "بيانات التواصل غير متاحة", color = Muted, fontSize = 10.sp)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.padding(top = 8.dp)) {
                            if (phoneNumber.isNotBlank()) OutlinedButton(onClick = {
                                context.startActivity(Intent(Intent.ACTION_DIAL, android.net.Uri.parse("tel:" + phoneNumber)))
                            }, contentPadding = PaddingValues(horizontal = 11.dp, vertical = 5.dp)) { Text("اتصال", color = GoldLight, fontSize = 11.sp) }
                            if (whatsappNumber.isNotBlank()) Button(onClick = {
                                context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://wa.me/" + whatsappNumber)))
                            }, colors = ButtonDefaults.buttonColors(containerColor = Gold), contentPadding = PaddingValues(horizontal = 11.dp, vertical = 5.dp)) { Text("واتساب", color = Bg, fontSize = 11.sp) }
                            if (alternate.isNotBlank()) OutlinedButton(onClick = {
                                context.startActivity(Intent(Intent.ACTION_DIAL, android.net.Uri.parse("tel:" + alternate)))
                            }, contentPadding = PaddingValues(horizontal = 11.dp, vertical = 5.dp)) { Text("رقم إضافي", color = GoldLight, fontSize = 11.sp) }
                            if (email.isNotBlank()) OutlinedButton(onClick = {
                                context.startActivity(Intent(Intent.ACTION_SENDTO, android.net.Uri.parse("mailto:" + email)))
                            }, contentPadding = PaddingValues(horizontal = 11.dp, vertical = 5.dp)) { Text("بريد إلكتروني", color = GoldLight, fontSize = 11.sp) }
                            if (mapUrl.startsWith("https://") || mapUrl.startsWith("http://")) OutlinedButton(onClick = {
                                context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(mapUrl)))
                            }, contentPadding = PaddingValues(horizontal = 11.dp, vertical = 5.dp)) { Text("الخريطة", color = GoldLight, fontSize = 11.sp) }
                            if (website.startsWith("https://") || website.startsWith("http://")) OutlinedButton(onClick = {
                                context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(website)))
                            }, contentPadding = PaddingValues(horizontal = 11.dp, vertical = 5.dp)) { Text("الموقع", color = GoldLight, fontSize = 11.sp) }
                            if (facebook.startsWith("https://") || facebook.startsWith("http://")) OutlinedButton(onClick = {
                                context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(facebook)))
                            }, contentPadding = PaddingValues(horizontal = 11.dp, vertical = 5.dp)) { Text("فيسبوك", color = GoldLight, fontSize = 11.sp) }
                            if (instagram.startsWith("https://") || instagram.startsWith("http://")) OutlinedButton(onClick = {
                                context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(instagram)))
                            }, contentPadding = PaddingValues(horizontal = 11.dp, vertical = 5.dp)) { Text("إنستغرام", color = GoldLight, fontSize = 11.sp) }
                        }
                    }
                }
            }
            "exchange" -> {
                item {
                    Column(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(15.dp)).padding(15.dp)) {
                        Text("أسعار الدولار المباشرة", color = GoldLight, fontWeight = FontWeight.Bold)
                        Text(rateStatus, color = Muted, fontSize = 10.sp, modifier = Modifier.padding(top = 5.dp, bottom = 12.dp))
                        Button(onClick = {
                            scope.launch {
                                rateStatus = "جارٍ تحديث السعر من المصدر المرتبط…"
                                runCatching {
                                    val data = AqariApi.get("/api/get-rate")
                                    fun usd(key: String): JSONObject? {
                                        val arr = data.optJSONArray(key) ?: return null
                                        for (i in 0 until arr.length()) {
                                            val item = arr.optJSONObject(i) ?: continue
                                            if (item.optString("currency") == "USD") return item
                                        }
                                        return null
                                    }
                                    val market = usd("marketRates")
                                    val cbs = usd("cbsRates")
                                    if (market == null && cbs == null) error("لم يرجع المصدر أسعار الدولار")
                                    marketBuy = market?.optString("buy").orEmpty()
                                    marketSell = market?.optString("sell").orEmpty()
                                    cbsBuy = cbs?.optString("buy").orEmpty()
                                    cbsSell = cbs?.optString("sell").orEmpty()
                                    rateStatus = "تم التحديث من خادم عقاري AI"
                                }.onFailure { rateStatus = "تعذر جلب السعر: " + (it.message ?: "خطأ اتصال") }
                            }
                        }, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Gold)) {
                            Text("↻ تحديث السعر", color = Bg)
                        }
                        if (marketBuy.isNotBlank() || cbsBuy.isNotBlank()) {
                            if (marketBuy.isNotBlank()) {
                                Text("💵 سعر السوق", color = Gold, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 13.dp))
                                Text("شراء الدولار: " + marketBuy + " ل.س", color = Ink, modifier = Modifier.padding(top = 5.dp))
                                Text("مبيع الدولار: " + marketSell + " ل.س", color = Ink)
                            }
                            if (cbsBuy.isNotBlank()) {
                                Text("🏛️ المصرف المركزي", color = Gold, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 13.dp))
                                Text("شراء الدولار: " + cbsBuy + " ل.س", color = Ink, modifier = Modifier.padding(top = 5.dp))
                                Text("مبيع الدولار: " + cbsSell + " ل.س", color = Ink)
                            }
                        }
                    }
                }
                item {
                    Column(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(15.dp)).padding(15.dp)) {
                        Text("حاسبة التحويل", color = GoldLight, fontWeight = FontWeight.Bold)
                        AppField("المبلغ بالدولار ($)", usdAmount, { usdAmount = it })
                        val sell = marketSell.replace(",", "").toDoubleOrNull() ?: cbsSell.replace(",", "").toDoubleOrNull() ?: 0.0
                        val convertedSyp = (usdAmount.toDoubleOrNull() ?: 0.0) * sell
                        Text("ما يعادله بالليرة السورية: " + if (sell > 0 && usdAmount.isNotBlank()) String.format("%,.0f", convertedSyp) + " ل.س" else "بانتظار السعر المباشر", color = GoldLight, fontWeight = FontWeight.Bold)
                        AppField("المبلغ بالليرة السورية", sypInput, { sypInput = it })
                        val convertedUsd = (sypInput.toDoubleOrNull() ?: 0.0) / if (sell > 0) sell else 1.0
                        Text("ما يعادله بالدولار: " + if (sell > 0 && sypInput.isNotBlank()) "$" + String.format("%,.2f", convertedUsd) else "بانتظار السعر المباشر", color = GoldLight, fontWeight = FontWeight.Bold)
                        Text("تستخدم الحاسبة سعر مبيع الدولار في السوق عند توفره، وإلا سعر المصرف المركزي.", color = Muted, fontSize = 10.sp, modifier = Modifier.padding(top = 10.dp))
                    }
                }
            }
            "checklist" -> {
                item {
                    Column(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(15.dp)).padding(13.dp)) {
                        checks.forEachIndexed { index, label ->
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable { checked[index] = !checked[index] }.padding(vertical = 5.dp)) {
                                Checkbox(checked = checked[index], onCheckedChange = { checked[index] = it }, colors = CheckboxDefaults.colors(checkedColor = Gold))
                                Text(label, color = Ink, fontSize = 12.sp, lineHeight = 19.sp)
                            }
                        }
                        val done = checked.count { it }
                        Text("أنجزت " + done + " من " + checks.size + " (" + (done * 100 / checks.size) + "%)", color = GoldLight, fontWeight = FontWeight.Bold)
                        LinearProgressIndicator(progress = { done.toFloat() / checks.size }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp), color = Gold, trackColor = Panel2)
                        Text("هذه القائمة للتذكير ولا تغني عن تدقيق المستندات لدى الجهات المختصة.", color = Muted, fontSize = 10.sp, modifier = Modifier.padding(top = 10.dp))
                    }
                }
            }
            "contact" -> {
                item {
                    Column(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(15.dp)).padding(16.dp)) {
                        Text("البريد الإلكتروني", color = GoldLight, fontWeight = FontWeight.Bold)
                        Text("aqariaisy@gmail.com", color = Ink, modifier = Modifier.padding(vertical = 8.dp))
                        Button(onClick = { context.startActivity(Intent(Intent.ACTION_SENDTO).apply { data = android.net.Uri.parse("mailto:aqariaisy@gmail.com") }) }, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Gold)) {
                            Text("إرسال بريد إلكتروني", color = Bg)
                        }
                        OutlinedButton(onClick = { context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://wa.me/963950509594"))) }, modifier = Modifier.fillMaxWidth()) {
                            Text("التواصل عبر واتساب", color = GoldLight)
                        }
                    }
                }
            }
            "shares" -> {
                item {
                    Text("نوع القيمة التي ستدخلها", color = GoldLight, fontWeight = FontWeight.Bold)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = shareMode == "area", onClick = { shareMode = "area" })
                        Text("مساحة بالمتر المربع", color = Ink, fontSize = 12.sp)
                        Spacer(Modifier.width(12.dp))
                        RadioButton(selected = shareMode == "shares", onClick = { shareMode = "shares" })
                        Text("عدد الأسهم", color = Ink, fontSize = 12.sp)
                    }
                }
            }
        }

        if (id == "contract") item {
            Column(Modifier.fillMaxWidth().background(Color(0xFF211D16), RoundedCornerShape(14.dp)).padding(13.dp)) {
                Text("نماذج عقود المكاتب العقارية السورية", color = GoldLight, fontWeight = FontWeight.Bold)
                Text("الصياغة استرشادية وفق إطار القرار 2139 لعام 2010، مع ثلاث نسخ: للطرف الأول والطرف الثاني والمكتب. عمولة الوسيط لا تتجاوز 0.5% للبيع و1% من القيمة الإيجارية السنوية، ويتحملها البائع أو المؤجر فقط، وتحدد النسبة الفعلية بقرار المحافظة. لا تُعد المسودة بديلاً عن النموذج الوزاري المطبوع المعتمد. عقد الإيجار يُراجع لتسجيله لدى الوحدة الإدارية، وعقد البيع لا ينقل الملكية إلا بالتسجيل لدى السجل العقاري.", color = Muted, fontSize = 10.sp, lineHeight = 18.sp, modifier = Modifier.padding(top = 7.dp))
            }
            Column(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(15.dp)).padding(14.dp)) {
                Text("نوع المسودة", color = GoldLight, fontWeight = FontWeight.Bold)
                var expanded by remember { mutableStateOf(false) }
                Box {
                    OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) { Text(contractType, color = Ink) }
                    DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                        listOf("عقد مكتب عقاري - إيجار", "عقد مكتب عقاري - بيع", "اتفاق وعد بالبيع", "عقد استثمار عقاري", "اتفاق تسوية عقارية").forEach { option ->
                            DropdownMenuItem(text = { Text(option) }, onClick = { contractType = option; expanded = false })
                        }
                    }
                }
            }
        }
        if (id == "cladding") item {
            Column(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(14.dp)).padding(13.dp)) {
                Text("تقدير سعر السوق", color = GoldLight, fontWeight = FontWeight.Bold)
                Text("يعتمد التقدير على سعر مرجعي ثابت قدره 100 دولار للمتر، ويتغير حسب مستوى الإكساء.", color = Muted, fontSize = 11.sp, lineHeight = 18.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("1" to "اقتصادي", "1.5" to "متوسط", "2.2" to "جيد", "3" to "ممتاز").forEach { (v, label) ->
                        FilterChip(selected = claddingLevel == v, onClick = { claddingLevel = v }, label = { Text(label) })
                    }
                }
            }
        }
        items(formFields) { field ->
            AppField(field.first, values[field.second].orEmpty(), { values[field.second] = it }, multi = field.second in listOf("details", "specs"))
        }
        if (id == "card") item {
            Column(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(14.dp)).padding(13.dp)) {
                Text("صورة العقار (اختياري)", color = GoldLight, fontWeight = FontWeight.Bold)
                Text(if (cardImageData == null) "لم يتم اختيار صورة بعد." else "تم إرفاق صورة للبطاقة.", color = Muted, fontSize = 11.sp, modifier = Modifier.padding(vertical = 7.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onPickCardImage) { Text("اختيار من المعرض", color = GoldLight) }
                    if (cardImageData != null) TextButton(onClick = onClearCardImage) { Text("إزالة", color = Color(0xFFE17C7C)) }
                }
            }
        }
        if (id == "card") item {
            val previewBitmap = remember(cardImageData) {
                runCatching {
                    val encoded = cardImageData?.substringAfter(",", "") ?: return@runCatching null
                    val bytes = Base64.decode(encoded, Base64.DEFAULT)
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                }.getOrNull()
            }
            Column(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(15.dp)).padding(12.dp)) {
                Text("معاينة بطاقة العقار", color = GoldLight, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 10.dp))
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(17.dp))
                        .border(1.dp, Color(0xFF67502D), RoundedCornerShape(17.dp))
                        .background(Bg)
                ) {
                    if (previewBitmap != null) {
                        Image(
                            bitmap = previewBitmap.asImageBitmap(),
                            contentDescription = "صورة العقار",
                            modifier = Modifier.fillMaxWidth().height(190.dp),
                            contentScale = androidx.compose.ui.layout.ContentScale.Crop
                        )
                    } else {
                        Box(
                            Modifier.fillMaxWidth().height(190.dp).background(
                                androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color(0xFF403625), Color(0xFF17191B)))
                            ),
                            contentAlignment = Alignment.Center
                        ) { Text("🏡", fontSize = 54.sp) }
                    }
                    Column(Modifier.fillMaxWidth().padding(18.dp)) {
                        Text("عقاري AI · فرصة عقارية", color = Gold, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        Text(values["title"].orEmpty().ifBlank { "عنوان العقار" }, color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 5.dp))
                        Text(values["area"].orEmpty().ifBlank { "المدينة والمنطقة" }, color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
                        Text(values["price"].orEmpty().ifBlank { "السعر" }, color = GoldLight, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(9.dp), modifier = Modifier.padding(top = 8.dp)) {
                            Text((values["size"].orEmpty().ifBlank { "—" }) + " م²", color = Ink, fontSize = 11.sp, modifier = Modifier.background(Panel2, RoundedCornerShape(8.dp)).padding(horizontal = 10.dp, vertical = 7.dp))
                            Text((values["rooms"].orEmpty().ifBlank { "—" }) + " غرف", color = Ink, fontSize = 11.sp, modifier = Modifier.background(Panel2, RoundedCornerShape(8.dp)).padding(horizontal = 10.dp, vertical = 7.dp))
                        }
                        Text(values["details"].orEmpty().ifBlank { "وصف العقار" }, color = Muted, fontSize = 12.sp, lineHeight = 21.sp, modifier = Modifier.padding(top = 12.dp))
                        HorizontalDivider(color = Color(0xFF34383B), modifier = Modifier.padding(top = 12.dp, bottom = 10.dp))
                        Text("للتواصل: " + values["phone"].orEmpty().ifBlank { "—" }, color = GoldLight, fontSize = 12.sp)
                    }
                }
                Button(
                    onClick = {
                        runCatching { savePropertyCardPng(context, values.toMap(), cardImageData) }
                            .onSuccess { Toast.makeText(context, it, Toast.LENGTH_LONG).show() }
                            .onFailure { Toast.makeText(context, it.message ?: "تعذر حفظ البطاقة", Toast.LENGTH_LONG).show() }
                    },
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Gold)
                ) { Text("تنزيل البطاقة كصورة PNG", color = Bg, fontWeight = FontWeight.Bold) }
            }
        }

        if (id in listOf("adgen", "contract", "calculator", "cladding", "shares", "compare")) {
            item {
                Button(
                    onClick = {
                        when (id) {
                            "card" -> {
                                localResult = listOf(
                                    values["title"].orEmpty(), values["area"].orEmpty(),
                                    "السعر: " + values["price"].orEmpty(),
                                    "المساحة: " + values["size"].orEmpty() + " م²",
                                    "الغرف: " + values["rooms"].orEmpty(),
                                    "للتواصل: " + values["phone"].orEmpty(),
                                    values["details"].orEmpty()
                                ).filter { it.isNotBlank() }.joinToString("\n")
                            }
                            "shares" -> onSubmit(values.toMap() + ("mode" to shareMode))
                            else -> onSubmit(if (id == "contract") values.toMap() + ("type" to contractType) else if (id == "cladding") values.toMap() + ("base" to "100") + ("level" to claddingLevel) else values.toMap())
                        }
                    },
                    enabled = !busy && (id == "contract" || id == "shares" ||
                        formFields.filter { it.second !in listOf("extra", "price", "details", "region") }.all { values[it.second].orEmpty().isNotBlank() }),
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = Gold)
                ) {
                    Text(when (id) {
                        "adgen" -> "إنشاء الإعلان ✨"
                        "contract" -> "إنشاء مسودة العقد"
                        "compare" -> "قارن البيانات"
                        "calculator", "cladding", "shares" -> "احسب النتيجة"
                        "card" -> "إنشاء معاينة البطاقة"
                        else -> "تنفيذ"
                    }, color = Bg, fontWeight = FontWeight.Bold)
                }
            }
        }
        if (id == "myads") item {
            Button(
                onClick = {
                    val details = values["details"].orEmpty()
                    val url = "https://wa.me/963950509594?text=" + java.net.URLEncoder.encode(details, "UTF-8")
                    context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url)))
                },
                enabled = values["details"].orEmpty().isNotBlank(),
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = Gold)
            ) { Text("إرسال الإعلان عبر واتساب", color = Bg) }
        }
        if (result.isNotBlank() && id == "adgen") item {
            val versions = result.split("\n\n──────────\n\n").filter { it.isNotBlank() }
            Column(verticalArrangement = Arrangement.spacedBy(11.dp)) {
                Text("ثلاث صيغ إعلانية جاهزة", color = GoldLight, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                versions.forEachIndexed { index, version ->
                    Column(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(15.dp)).padding(14.dp)) {
                        Text("النسخة " + (index + 1), color = Gold, fontWeight = FontWeight.Bold)
                        Text(version.substringAfter("\n", version), color = Ink, fontSize = 13.sp, lineHeight = 22.sp, modifier = Modifier.padding(top = 8.dp))
                        Button(onClick = {
                            context.getSystemService(android.content.ClipboardManager::class.java)
                                .setPrimaryClip(android.content.ClipData.newPlainText("إعلان عقاري - النسخة " + (index + 1), version.substringAfter("\n", version)))
                            Toast.makeText(context, "تم نسخ النسخة " + (index + 1), Toast.LENGTH_SHORT).show()
                        }, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Gold)) {
                            Text("نسخ النسخة " + (index + 1), color = Bg)
                        }
                    }
                }
            }
        }
        if (result.isNotBlank() && id != "adgen") item {
            Column(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(14.dp)).padding(14.dp)) {
                Text("النتيجة", color = GoldLight, fontWeight = FontWeight.Bold)
                Text(result, color = Ink, fontSize = 13.sp, lineHeight = 22.sp)
                TextButton(onClick = {
                    context.getSystemService(android.content.ClipboardManager::class.java)
                        .setPrimaryClip(android.content.ClipData.newPlainText("Aqari AI", result))
                }) { Text("نسخ النتيجة", color = GoldLight) }
                if (id == "contract") {
                    Button(onClick = {
                        runCatching { saveContractPdf(context, result) }
                            .onSuccess { Toast.makeText(context, it, Toast.LENGTH_LONG).show() }
                            .onFailure { Toast.makeText(context, it.message ?: "تعذر حفظ PDF", Toast.LENGTH_LONG).show() }
                    }, colors = ButtonDefaults.buttonColors(containerColor = Gold)) { Text("تحميل PDF", color = Bg) }
                }
                if (id == "contract") {
                    Button(onClick = {
                        val send = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, result) }
                        context.startActivity(Intent.createChooser(send, "مشاركة النتيجة"))
                    }, colors = ButtonDefaults.buttonColors(containerColor = Gold)) { Text("مشاركة النتيجة", color = Bg) }
                }
            }
        }
        if (id == "contract") item { Text("تنويه: هذه مسودة استرشادية ولا تغني عن مراجعة محامٍ سوري مختص والتحقق من الملكية والوثائق.", color = Muted, fontSize = 10.sp) }
    }
}

@Composable
fun AppField(label: String, value: String, onChange: (String) -> Unit, secret: Boolean = false, multi: Boolean = false) {
    Column(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
        Text(label, color = Muted, fontSize = 11.sp, modifier = Modifier.padding(bottom = 5.dp))
        if (secret) {
            var visible by remember { mutableStateOf(false) }
            OutlinedTextField(value = value, onValueChange = onChange, modifier = Modifier.fillMaxWidth(), singleLine = true, visualTransformation = if (visible) androidx.compose.ui.text.input.VisualTransformation.None else androidx.compose.ui.text.input.PasswordVisualTransformation(), trailingIcon = { TextButton(onClick = { visible = !visible }) { Text(if (visible) "إخفاء" else "إظهار") } })
        } else {
            OutlinedTextField(value = value, onValueChange = onChange, modifier = Modifier.fillMaxWidth(), minLines = if (multi) 3 else 1, maxLines = if (multi) 6 else 1, singleLine = !multi)
        }
    }
}


private fun savePropertyCardPng(context: android.content.Context, fields: Map<String, String>, imageData: String?): String {
    val width = 1200
    val height = 1050
    val photoHeight = 440f
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    canvas.drawColor(android.graphics.Color.rgb(17, 19, 21))
    paint.shader = LinearGradient(0f, 0f, width.toFloat(), photoHeight,
        android.graphics.Color.rgb(64, 54, 37), android.graphics.Color.rgb(23, 25, 27), Shader.TileMode.CLAMP)
    canvas.drawRect(0f, 0f, width.toFloat(), photoHeight, paint)
    paint.shader = null
    val encodedPhoto = imageData?.substringAfter(",", "")
    var photoDrawn = false
    if (!encodedPhoto.isNullOrBlank()) {
        runCatching {
            val bytes = Base64.decode(encodedPhoto, Base64.DEFAULT)
            val photo = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            if (photo != null) {
                val targetRatio = width.toFloat() / photoHeight
                val sourceRatio = photo.width.toFloat() / photo.height.toFloat()
                val source = if (sourceRatio > targetRatio) {
                    val cropWidth = (photo.height * targetRatio).toInt()
                    val left = (photo.width - cropWidth) / 2
                    android.graphics.Rect(left, 0, left + cropWidth, photo.height)
                } else {
                    val cropHeight = (photo.width / targetRatio).toInt()
                    val top = (photo.height - cropHeight) / 2
                    android.graphics.Rect(0, top, photo.width, top + cropHeight)
                }
                canvas.drawBitmap(photo, source, RectF(0f, 0f, width.toFloat(), photoHeight), Paint(Paint.ANTI_ALIAS_FLAG).apply { isFilterBitmap = true })
                photo.recycle()
                photoDrawn = true
            }
        }
    }
    if (!photoDrawn) {
        paint.color = android.graphics.Color.rgb(240, 212, 155)
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = 112f
        paint.typeface = Typeface.create("sans-serif", Typeface.NORMAL)
        canvas.drawText("🏡", width / 2f, 275f, paint)
    }
    paint.color = 0x48080A0C
    canvas.drawRect(0f, 0f, width.toFloat(), photoHeight, paint)
    paint.color = android.graphics.Color.rgb(17, 19, 21)
    canvas.drawRect(0f, photoHeight, width.toFloat(), height.toFloat(), paint)

    val padding = 54f
    paint.textAlign = Paint.Align.RIGHT
    paint.typeface = Typeface.create("sans-serif", Typeface.BOLD)
    paint.color = android.graphics.Color.rgb(240, 212, 155)
    paint.textSize = 30f
    canvas.drawText("عقاري AI · فرصة عقارية", width - padding, 500f, paint)
    paint.color = android.graphics.Color.rgb(244, 240, 232)
    paint.textSize = 48f
    canvas.drawText(fields["title"].orEmpty().ifBlank { "عنوان العقار" }.take(32), width - padding, 585f, paint)
    paint.color = android.graphics.Color.rgb(185, 187, 192)
    paint.textSize = 30f
    canvas.drawText(fields["area"].orEmpty().ifBlank { "المدينة والمنطقة" }.take(48), width - padding, 645f, paint)
    paint.color = android.graphics.Color.rgb(240, 212, 155)
    paint.textSize = 42f
    canvas.drawText(fields["price"].orEmpty().ifBlank { "السعر" }.take(35), width - padding, 725f, paint)
    paint.color = android.graphics.Color.rgb(213, 209, 200)
    paint.typeface = Typeface.create("sans-serif", Typeface.NORMAL)
    paint.textSize = 27f
    canvas.drawText((fields["size"].orEmpty().ifBlank { "—" }) + " م²   •   " + (fields["rooms"].orEmpty().ifBlank { "—" }) + " غرف", width - padding, 790f, paint)

    paint.color = android.graphics.Color.rgb(185, 187, 192)
    paint.textSize = 25f
    val words = fields["details"].orEmpty().split(Regex("\\s+"))
    var line = ""
    var y = 860f
    words.forEach { word ->
        val test = if (line.isBlank()) word else "$line $word"
        if (paint.measureText(test) > width - 2 * padding) {
            if (line.isNotBlank() && y <= 960f) canvas.drawText(line, width - padding, y, paint)
            line = word
            y += 42f
        } else line = test
    }
    if (line.isNotBlank() && y <= 960f) canvas.drawText(line, width - padding, y, paint)

    paint.color = android.graphics.Color.rgb(103, 80, 45)
    paint.strokeWidth = 2f
    canvas.drawLine(padding, 990f, width - padding, 990f, paint)
    paint.color = android.graphics.Color.rgb(240, 212, 155)
    paint.textSize = 26f
    canvas.drawText("للتواصل: " + fields["phone"].orEmpty().ifBlank { "—" }, width - padding, 1030f, paint)

    val name = "Aqari_Property_" + System.currentTimeMillis() + ".png"
    val uri: android.net.Uri?
    if (android.os.Build.VERSION.SDK_INT >= 29) {
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, name)
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Aqari AI")
        }
        uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
        if (uri == null) error("تعذر إنشاء ملف الصورة")
        context.contentResolver.openOutputStream(uri)?.use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            ?: error("تعذر حفظ الصورة")
    } else {
        val dir = context.getExternalFilesDir(Environment.DIRECTORY_PICTURES) ?: error("مساحة التخزين غير متاحة")
        val file = java.io.File(dir, name)
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    bitmap.recycle()
    return "تم حفظ بطاقة العقار كصورة PNG في مجلد الصور."
}

private fun saveContractPdf(context: android.content.Context, text: String): String {
    val document = PdfDocument()
    val lines = mutableListOf<String>()
    text.lines().forEach { line ->
        if (line.length <= 58) lines.add(line)
        else line.chunked(58).forEach { lines.add(it) }
    }
    val chunks = lines.chunked(36).ifEmpty { listOf(listOf("مسودة عقد عقاري")) }
    chunks.forEachIndexed { index, chunk ->
        val info = PdfDocument.PageInfo.Builder(595, 842, index + 1).create()
        val page = document.startPage(info)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.rgb(35, 35, 35)
            textSize = 13f
            typeface = Typeface.create("sans-serif", Typeface.NORMAL)
            textAlign = Paint.Align.RIGHT
        }
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.rgb(150, 105, 40)
            textSize = 19f
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        page.canvas.drawText("عقاري AI · مسودة استرشادية", 555f, 42f, titlePaint)
        var y = 78f
        chunk.forEach { line ->
            page.canvas.drawText(line, 555f, y, paint)
            y += 19f
        }
        page.canvas.drawText("صفحة " + (index + 1), 555f, 815f, paint)
        document.finishPage(page)
    }
    val name = "Aqari_Contract_" + System.currentTimeMillis() + ".pdf"
    if (android.os.Build.VERSION.SDK_INT >= 29) {
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, name)
            put(MediaStore.Downloads.MIME_TYPE, "application/pdf")
            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/Aqari AI")
        }
        val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: error("تعذر إنشاء ملف PDF")
        context.contentResolver.openOutputStream(uri)?.use { document.writeTo(it) }
            ?: error("تعذر حفظ ملف PDF")
    } else {
        val dir = context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS) ?: error("مساحة التخزين غير متاحة")
        java.io.File(dir, name).outputStream().use { document.writeTo(it) }
    }
    document.close()
    return "تم حفظ مسودة العقد بصيغة PDF."
}

private fun handleTool(id: String, f: Map<String, String>, runTask: (suspend () -> String) -> Unit, setResult: (String) -> Unit) {
    runTask {
        fun n(key: String) = f[key]?.trim()?.replace(",", ".")?.toDoubleOrNull() ?: 0.0
        when (id) {
            "adgen" -> {
                val specs = listOf(("نوع العقار: " + f["type"].orEmpty()), ("المساحة: " + f["size"].orEmpty()), f["specs"].orEmpty(), f["price"].orEmpty().takeIf { it.isNotBlank() }?.let { "السعر: $it" }.orEmpty()).filter { it.isNotBlank() }.joinToString(" • ")
                val data = AqariApi.post("/api/generate-ad", AqariApi.obj("area" to f["area"], "specs" to specs, "price" to f["price"]))
                (data.optJSONArray("ads")?.let { arr -> (0 until arr.length()).joinToString("\n\n──────────\n\n") { arr.optString(it) } } ?: "لم يتم إنشاء الإعلان")
            }
            "contract" -> {
                val data = AqariApi.post("/api/generate-contract", AqariApi.obj("type" to f["type"], "details" to listOf(f["region"].orEmpty(), f["details"].orEmpty()).filter { it.isNotBlank() }.joinToString("\n")))
                data.optString("contract", "تعذر إنشاء المسودة")
            }
            "calculator" -> {
                val total = n("area") * n("rate") * (1 + n("extra") / 100)
                "التكلفة الأساسية: ${"%.2f".format(n("area") * n("rate"))}\nالاحتياط: ${"%.2f".format(total - n("area") * n("rate"))}\nالإجمالي التقديري: ${"%.2f".format(total)}"
            }
            "cladding" -> if (n("area") <= 0) "أدخل مساحة صحيحة." else "التكلفة التقديرية حسب سعر السوق المرجعي: ${"%.2f".format(n("area") * 100 * n("level"))} دولار\nالسعر المرجعي للمتر: ${"%.0f".format(100 * n("level"))} دولار"
            "shares" -> {
                val area = n("totalArea"); val shares = n("totalShares"); val value = n("value")
                if (area <= 0 || shares <= 0 || value <= 0) "أدخل المساحة وعدد الأسهم والقيمة بشكل صحيح." else {
                    val one = area / shares
                    if (f["mode"] == "shares") "مساحة السهم الواحد: ${"%.4f".format(one)} م²\nالمساحة المقابلة: ${"%.4f".format(value * one)} م²\nالنسبة: ${"%.2f".format(value / shares * 100)}%"
                    else "مساحة السهم الواحد: ${"%.4f".format(one)} م²\nعدد الأسهم المقابل: ${"%.4f".format(value / one)} سهم\\nالنسبة: ${"%.2f".format(value / area * 100)}%"
                }
            }
            "compare" -> {
                val a = n("aPrice"); val aa = n("aArea"); val b = n("bPrice"); val ba = n("bArea")
                if (aa <= 0 || ba <= 0) "أدخل مساحة صحيحة للعقارين." else "${f["aName"]}: سعر المتر ${"%.2f".format(a/aa)}\n${f["bName"]}: سعر المتر ${"%.2f".format(b/ba)}\nالفرق بسعر المتر: ${"%.2f".format(kotlin.math.abs(a/aa-b/ba))}"
            }
            "card" -> listOf(f["type"], f["area"], f["size"], f["price"], f["details"]).filter { !it.isNullOrBlank() }.joinToString("\n")
            else -> "تم."
        }
    }
}