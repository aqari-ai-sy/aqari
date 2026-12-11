package com.aqari.ai

import android.content.Intent
import android.graphics.Bitmap
import android.os.Bundle
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Base64
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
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
    var message by remember { mutableStateOf("") }
    var imageData by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("جاهز") }
    var token by remember { mutableStateOf<String?>(null) }
    var phone by remember { mutableStateOf<String?>(null) }
    var userName by remember { mutableStateOf<String?>(null) }
    var sessionId by remember { mutableStateOf(UUID.randomUUID().toString()) }
    var toolResult by remember { mutableStateOf("") }
    val history = remember { mutableStateListOf<ChatLine>() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    fun runTask(block: suspend () -> String) {
        if (busy) return
        busy = true
        status = "جارٍ التنفيذ…"
        scope.launch {
            val result = runCatching { block() }.getOrElse { "تعذر إتمام العملية: ${it.message ?: "خطأ غير معروف"}" }
            toolResult = result
            busy = false
            status = "جاهز"
        }
    }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) runCatching {
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: error("تعذرت قراءة الصورة")
            val mime = context.contentResolver.getType(uri) ?: "image/jpeg"
            imageData = "data:$mime;base64," + Base64.encodeToString(bytes, Base64.NO_WRAP)
        }.onFailure { status = it.message ?: "تعذر إرفاق الصورة" }
    }
    val cameraPicker = rememberLauncherForActivityResult(ActivityResultContracts.TakePicturePreview()) { bitmap: Bitmap? ->
        if (bitmap != null) runCatching {
            val stream = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, 88, stream)
            imageData = "data:image/jpeg;base64," + Base64.encodeToString(stream.toByteArray(), Base64.NO_WRAP)
        }.onFailure { status = "تعذر التقاط الصورة" }
    }
    val voicePicker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val spoken = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (!spoken.isNullOrBlank()) message = listOf(message, spoken).filter { it.isNotBlank() }.joinToString(" ")
    }

    MaterialTheme(colorScheme = darkColorScheme(
        background = Bg, surface = Panel, primary = Gold, onPrimary = Bg,
        onBackground = Ink, onSurface = Ink, secondary = GoldLight
    )) {
        Column(Modifier.fillMaxSize().background(Bg)) {
            Row(
                Modifier.fillMaxWidth().background(Color(0xFF101215)).padding(horizontal = 16.dp, vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(42.dp).background(Gold, RoundedCornerShape(13.dp)), contentAlignment = Alignment.Center) {
                    Text("ع", color = Bg, fontSize = 23.sp, fontWeight = FontWeight.Black)
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("عقاري AI", color = GoldLight, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Text(if (userName.isNullOrBlank()) "المستشار العقاري الذكي" else "أهلاً، $userName", color = Muted, fontSize = 10.sp)
                }
                Text(status, color = Muted, fontSize = 10.sp)
            }

            when (page) {
                "home" -> HomeScreen(onChat = { page = "chat" }, onTools = { page = "tools" }, onAccount = { page = "auth" })
                "chat" -> ChatScreen(
                    history = history, message = message, onMessage = { message = it },
                    imageData = imageData, onPickImage = { imagePicker.launch("image/*") },
                    onCamera = { cameraPicker.launch(null) }, onRemoveImage = { imageData = null },
                    onVoice = {
                        if (SpeechRecognizer.isRecognitionAvailable(context)) {
                            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ar-SY")
                                putExtra(RecognizerIntent.EXTRA_PROMPT, "تحدث الآن")
                            }
                            voicePicker.launch(intent)
                        } else status = "التعرف على الصوت غير متاح على هذا الجهاز"
                    },
                    busy = busy,
                    onNew = { history.clear(); sessionId = UUID.randomUUID().toString(); toolResult = "" },
                    onSend = {
                        if (!busy && (message.isNotBlank() || imageData != null)) {
                            val outgoing = message.trim()
                            val outgoingImage = imageData
                            val prior = history.toList()
                            history.add(ChatLine(outgoing.ifBlank { "صورة مرفقة" }, true, outgoingImage))
                            message = ""; imageData = null
                            runTask {
                                val payload = AqariApi.obj(
                                    "message" to outgoing,
                                    "image" to outgoingImage,
                                    "history" to AqariApi.history(prior),
                                    "phone" to phone
                                )
                                val reply = AqariApi.post("/api/chat", payload).optString("reply", "ما وصلني جواب")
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
                "tools" -> ToolsScreen(onSelect = { page = it })
                "auth" -> AuthScreen(
                    onBack = { page = "profile" },
                    onLogin = { p, pass ->
                        runTask {
                            val data = AqariApi.post("/api/login", AqariApi.obj("phone" to p, "password" to pass))
                            token = data.optString("token")
                            phone = data.optString("phone")
                            userName = data.optString("name").takeIf { it.isNotBlank() && it != "null" }
                            page = "profile"
                            "تم تسجيل الدخول بنجاح"
                        }
                    },
                    onSendOtp = { p ->
                        runTask {
                            val data = AqariApi.post("/api/send-otp", AqariApi.obj("phone" to p))
                            "تم إرسال رمز التحقق. رقم العملية: ${data.optString("verificationId")}"
                        }
                    },
                    onRegister = { p, otpId, otp, pass, name ->
                        runTask {
                            val data = AqariApi.post("/api/register", AqariApi.obj(
                                "phone" to p, "verificationId" to otpId, "code" to otp,
                                "password" to pass, "name" to name
                            ))
                            token = data.optString("token"); phone = data.optString("phone"); userName = data.optString("name")
                            page = "profile"
                            "تم إنشاء الحساب بنجاح"
                        }
                    },
                    busy = busy, result = toolResult
                )
                "profile" -> ProfileScreen(
                    name = userName, phone = phone, loggedIn = !token.isNullOrBlank(),
                    onLogin = { page = "auth" },
                    onLogout = { token = null; phone = null; userName = null; "تم تسجيل الخروج" },
                    onUpdateName = { newName, password ->
                        runTask {
                            val data = AqariApi.post("/api/update-name", AqariApi.obj(
                                "phone" to phone, "password" to password, "newName" to newName
                            ))
                            token = data.optString("token"); userName = data.optString("name")
                            "تم تحديث بيانات الحساب"
                        }
                    },
                    busy = busy, result = toolResult
                )
                else -> ToolDetailScreen(
                    id = page, result = toolResult, busy = busy,
                    onBack = { page = "tools" },
                    onSubmit = { fields -> handleTool(page, fields, ::runTask) { toolResult = it } },
                    onOpenChat = { page = "chat" },
                    onOpenAuth = { page = "auth" }
                )
            }

            NavigationBar(containerColor = Color(0xFF101215), contentColor = Gold) {
                NavigationBarItem(selected = page == "home", onClick = { page = "home" }, icon = { Icon(Icons.Default.Home, null) }, label = { Text("الرئيسية") })
                NavigationBarItem(selected = page == "chat", onClick = { page = "chat" }, icon = { Icon(Icons.Default.AutoAwesome, null) }, label = { Text("المساعد") })
                NavigationBarItem(selected = page == "tools" || page !in listOf("home", "chat", "auth", "profile"), onClick = { page = "tools" }, icon = { Icon(Icons.Default.Build, null) }, label = { Text("الأدوات") })
                NavigationBarItem(selected = page == "profile" || page == "auth", onClick = { page = "profile" }, icon = { Icon(Icons.Default.Person, null) }, label = { Text("حسابي") })
            }
        }
    }
}

@Composable
fun HomeScreen(onChat: () -> Unit, onTools: () -> Unit, onAccount: () -> Unit) {
    LazyColumn(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(13.dp)) {
        item {
            Column(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(22.dp)).padding(22.dp)) {
                Text("SMART REAL ESTATE LEGAL ADVISOR", color = Gold, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(12.dp))
                Text("قبل ما توقّع… خلّي عقاري AI يراجع معك الصورة كاملة.", color = Ink, fontSize = 23.sp, fontWeight = FontWeight.Bold, lineHeight = 34.sp)
                Spacer(Modifier.height(10.dp))
                Text("مستشارك القانوني العقاري الذكي لفهم العقود، مراجعة البنود، وتبسيط الإجراءات.", color = Muted, fontSize = 13.sp, lineHeight = 23.sp)
                Spacer(Modifier.height(17.dp))
                Button(onClick = onChat, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Gold)) { Text("استشر المساعد الذكي ✧", color = Bg, fontWeight = FontWeight.Bold) }
                OutlinedButton(onClick = onTools, modifier = Modifier.fillMaxWidth()) { Text("استكشف كل الأدوات") }
                TextButton(onClick = onAccount, modifier = Modifier.fillMaxWidth()) { Text("تسجيل الدخول / إنشاء حساب", color = GoldLight) }
            }
        }
        item { Text("أدواتك العقارية", color = GoldLight, fontSize = 17.sp, fontWeight = FontWeight.Bold) }
        items(toolItems.take(6)) { item ->
            Row(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(15.dp)).padding(15.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(item.icon, color = Gold, fontSize = 22.sp, modifier = Modifier.width(42.dp))
                Column(Modifier.weight(1f)) {
                    Text(item.title, color = Ink, fontWeight = FontWeight.Bold)
                    Text(item.detail, color = Muted, fontSize = 11.sp)
                }
                IconButton(onClick = onTools) { Icon(Icons.Default.ChevronLeft, null, tint = Gold) }
            }
        }
    }
}

@Composable
fun ChatScreen(
    history: List<ChatLine>, message: String, onMessage: (String) -> Unit,
    imageData: String?, onPickImage: () -> Unit, onCamera: () -> Unit, onRemoveImage: () -> Unit,
    onVoice: () -> Unit, busy: Boolean, onNew: () -> Unit, onSend: () -> Unit
) {
    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 9.dp)) {
        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("✧", color = Gold, fontSize = 24.sp); Spacer(Modifier.width(9.dp))
            Column(Modifier.weight(1f)) { Text("المساعد العقاري الذكي", color = GoldLight, fontWeight = FontWeight.Bold); Text("اسأل عن العقارات والعقود والإجراءات", color = Muted, fontSize = 11.sp) }
            TextButton(onClick = onNew) { Text("محادثة جديدة", color = GoldLight, fontSize = 10.sp) }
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
        if (imageData != null) Row(Modifier.fillMaxWidth().padding(top = 7.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("تم إرفاق صورة", color = GoldLight, modifier = Modifier.weight(1f))
            TextButton(onClick = onRemoveImage) { Text("إزالة", color = Color(0xFFE17C7C)) }
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp).background(Panel2, RoundedCornerShape(22.dp)).padding(5.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onPickImage) { Icon(Icons.Default.AddPhotoAlternate, "المعرض", tint = GoldLight) }
            IconButton(onClick = onCamera) { Icon(Icons.Default.PhotoCamera, "الكاميرا", tint = GoldLight) }
            BasicTextField(value = message, onValueChange = onMessage, modifier = Modifier.weight(1f).padding(vertical = 12.dp), textStyle = androidx.compose.ui.text.TextStyle(color = Ink, fontSize = 14.sp, textAlign = TextAlign.Right), decorationBox = { inner -> Box { if (message.isEmpty()) Text("اسأل عقاري AI…", color = Muted, fontSize = 14.sp); inner() } })
            IconButton(onClick = onVoice) { Icon(Icons.Default.Mic, "إملاء صوتي", tint = GoldLight) }
            IconButton(onClick = onSend, enabled = !busy) { Icon(Icons.Default.Send, "إرسال", tint = Gold) }
        }
    }
}

@Composable
fun ToolsScreen(onSelect: (String) -> Unit) {
    LazyColumn(Modifier.fillMaxSize().padding(15.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Text("مركز الأدوات العقارية", color = GoldLight, fontSize = 22.sp, fontWeight = FontWeight.Bold); Text("كل الأدوات ظاهرة أمامك، بدون قوائم مخفية.", color = Muted, fontSize = 12.sp) }
        items(toolItems) { item ->
            androidx.compose.foundation.clickable
            Row(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(15.dp)).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(item.icon, color = Gold, fontSize = 23.sp, modifier = Modifier.width(44.dp))
                Column(Modifier.weight(1f)) { Text(item.title, color = Ink, fontWeight = FontWeight.Bold); Text(item.detail, color = Muted, fontSize = 11.sp) }
                Button(onClick = { onSelect(item.id) }, colors = ButtonDefaults.buttonColors(containerColor = Gold), contentPadding = PaddingValues(horizontal = 13.dp, vertical = 7.dp)) { Text("فتح", color = Bg) }
            }
        }
    }
}

@Composable
fun AuthScreen(
    onBack: () -> Unit, onLogin: (String, String) -> Unit,
    onSendOtp: (String) -> Unit, onRegister: (String, String, String, String, String) -> Unit,
    busy: Boolean, result: String
) {
    var mode by remember { mutableStateOf("login") }
    var phone by remember { mutableStateOf("") }; var password by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }; var otpId by remember { mutableStateOf("") }; var otp by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().padding(18.dp)) {
        TextButton(onClick = onBack) { Text("← رجوع", color = GoldLight) }
        Text(if (mode == "login") "تسجيل الدخول" else "إنشاء حساب جديد", color = GoldLight, fontSize = 23.sp, fontWeight = FontWeight.Bold)
        Text("استخدم رقم هاتفك المسجل لدى عقاري AI.", color = Muted, fontSize = 12.sp)
        Spacer(Modifier.height(14.dp))
        AppField("رقم الهاتف مع رمز الدولة", phone, { phone = it })
        if (mode == "register") {
            AppField("الاسم الكامل", name, { name = it })
            AppField("معرّف التحقق (يظهر بعد إرسال الرمز)", otpId, { otpId = it })
            AppField("رمز التحقق", otp, { otp = it })
        }
        AppField("كلمة المرور", password, { password = it }, secret = true)
        if (mode == "login") {
            Button(onClick = { onLogin(phone.trim(), password) }, enabled = !busy && phone.isNotBlank() && password.isNotBlank(), modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Gold)) { Text("دخول", color = Bg) }
            TextButton(onClick = { mode = "register" }, modifier = Modifier.fillMaxWidth()) { Text("إنشاء حساب جديد", color = GoldLight) }
        } else {
            Button(onClick = { onSendOtp(phone.trim()) }, enabled = !busy && phone.isNotBlank(), modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Panel2)) { Text("إرسال رمز التحقق", color = GoldLight) }
            Button(onClick = { onRegister(phone.trim(), otpId.trim(), otp.trim(), password, name.trim()) }, enabled = !busy && phone.isNotBlank() && otpId.isNotBlank() && otp.isNotBlank() && password.length >= 6 && name.isNotBlank(), modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Gold)) { Text("إنشاء الحساب", color = Bg) }
            TextButton(onClick = { mode = "login" }, modifier = Modifier.fillMaxWidth()) { Text("لدي حساب بالفعل", color = GoldLight) }
        }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth(), color = Gold)
        if (result.isNotBlank()) Text(result, color = GoldLight, fontSize = 12.sp, modifier = Modifier.padding(top = 12.dp))
    }
}

@Composable
fun ProfileScreen(
    name: String?, phone: String?, loggedIn: Boolean,
    onLogin: () -> Unit, onLogout: () -> Unit, onUpdateName: (String, String) -> Unit,
    busy: Boolean, result: String
) {
    var newName by remember(name) { mutableStateOf(name.orEmpty()) }
    var password by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().padding(18.dp)) {
        Text("حسابي", color = GoldLight, fontSize = 23.sp, fontWeight = FontWeight.Bold)
        Text("إدارة بيانات حسابك.", color = Muted, fontSize = 12.sp)
        Spacer(Modifier.height(16.dp))
        Column(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(17.dp)).padding(18.dp)) {
            Text(if (loggedIn) name ?: "مستخدم عقاري AI" else "تصفح دون تسجيل الدخول", color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            if (loggedIn) Text(phone.orEmpty(), color = Muted, fontSize = 12.sp)
            Spacer(Modifier.height(12.dp))
            if (!loggedIn) Button(onClick = onLogin, colors = ButtonDefaults.buttonColors(containerColor = Gold)) { Text("تسجيل الدخول / إنشاء حساب", color = Bg) }
            else {
                AppField("الاسم الجديد", newName, { newName = it })
                AppField("كلمة المرور الحالية للتأكيد", password, { password = it }, secret = true)
                Button(onClick = { onUpdateName(newName.trim(), password) }, enabled = !busy && newName.length >= 2 && password.isNotBlank(), colors = ButtonDefaults.buttonColors(containerColor = Gold)) { Text("حفظ التغييرات", color = Bg) }
                TextButton(onClick = onLogout) { Text("تسجيل الخروج", color = Color(0xFFE17C7C)) }
            }
        }
        if (result.isNotBlank()) Text(result, color = GoldLight, modifier = Modifier.padding(top = 12.dp))
    }
}

@Composable
fun ToolDetailScreen(
    id: String, result: String, busy: Boolean, onBack: () -> Unit,
    onSubmit: (Map<String, String>) -> Unit, onOpenChat: () -> Unit, onOpenAuth: () -> Unit
) {
    val fields = when (id) {
        "adgen" -> listOf("المنطقة" to "area", "نوع العقار والمساحة والميزات" to "specs", "السعر" to "price")
        "contract" -> listOf("نوع العقد" to "type", "المدينة / المنطقة والشروط والتفاصيل" to "details")
        "calculator" -> listOf("المساحة بالمتر" to "area", "تكلفة المتر" to "rate", "نسبة الاحتياط %" to "extra")
        "cladding" -> listOf("المساحة بالمتر" to "area", "تكلفة المتر الأساسية" to "base", "مستوى الإكساء (1 اقتصادي، 1.5 متوسط، 2.2 جيد، 3 ممتاز)" to "level")
        "shares" -> listOf("المساحة الإجمالية" to "totalArea", "عدد الأسهم الإجمالي" to "totalShares", "القيمة المراد تحويلها" to "value")
        "compare" -> listOf("اسم العقار الأول" to "aName", "سعر العقار الأول" to "aPrice", "مساحة العقار الأول" to "aArea", "اسم العقار الثاني" to "bName", "سعر العقار الثاني" to "bPrice", "مساحة العقار الثاني" to "bArea")
        "card" -> listOf("نوع العقار" to "type", "المنطقة" to "area", "المساحة" to "size", "السعر" to "price", "التفاصيل والميزات" to "details")
        "myads" -> listOf("تفاصيل الإعلان كاملة" to "details")
        else -> emptyList()
    }
    val values = remember(id) { mutableStateMapOf<String, String>() }
    var rateText by remember { mutableStateOf("") }
    var agenciesText by remember { mutableStateOf("") }
    val checks = listOf("مطابقة هوية المالك وصفته القانونية", "الاطلاع على سند الملكية والقيود", "التحقق من الرهون والحجوزات والإشارات", "التأكد من المساحة والحدود والوصف", "فحص سلامة البناء والتمديدات", "مراجعة فواتير الخدمات والالتزامات", "توثيق السعر وطريقة الدفع والتسليم", "مراجعة العقد مع محامٍ مختص")
    val checked = remember { mutableStateListOf<Boolean>().apply { repeat(checks.size) { add(false) } } }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        TextButton(onClick = onBack) { Text("← كل الأدوات", color = GoldLight) }
        Text(toolItems.firstOrNull { it.id == id }?.title ?: "الأداة", color = GoldLight, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        when (id) {
            "agencies" -> {
                Button(onClick = { scope.launch { runCatching { AqariApi.get("/api/agencies").optJSONArray("agencies") ?: JSONArray() }.onSuccess { arr -> agenciesText = (0 until arr.length()).joinToString("\n\n") { i -> val a=arr.getJSONObject(i); "${a.optString("name")}\n${a.optString("region")} • ${a.optString("phone")}\n${a.optString("address")}\n${a.optString("description")}" }.ifBlank { "لا توجد مكاتب موثقة حالياً." } }.onFailure { agenciesText = it.message ?: "تعذر تحميل الدليل" } } }, colors = ButtonDefaults.buttonColors(containerColor = Gold)) { Text("تحميل المكاتب", color = Bg) }
                if (agenciesText.isNotBlank()) Text(agenciesText, color = Ink, lineHeight = 23.sp, modifier = Modifier.padding(top = 12.dp))
            }
            "exchange" -> {
                Button(onClick = { scope.launch { rateText = runCatching { AqariApi.get("/api/get-rate").toString(2) }.getOrElse { it.message ?: "تعذر جلب الأسعار" } } }, colors = ButtonDefaults.buttonColors(containerColor = Gold)) { Text("تحديث سعر الصرف", color = Bg) }
                if (rateText.isNotBlank()) Text(rateText, color = Ink, fontSize = 12.sp, lineHeight = 20.sp, modifier = Modifier.padding(top = 12.dp))
            }
            "checklist" -> {
                checks.forEachIndexed { index, label -> Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(checked = checked[index], onCheckedChange = { checked[index] = it }, colors = CheckboxDefaults.colors(checkedColor = Gold)); Text(label, color = Ink, fontSize = 13.sp) } }
                Text("أنجزت ${checked.count { it }} من ${checks.size} بنود", color = GoldLight, modifier = Modifier.padding(top = 10.dp))
            }
            "contact" -> {
                Text("البريد الإلكتروني: aqariaisy@gmail.com", color = Ink, modifier = Modifier.padding(vertical = 8.dp))
                Button(onClick = { context.startActivity(Intent(Intent.ACTION_SENDTO).apply { data = android.net.Uri.parse("mailto:aqariaisy@gmail.com") }) }, colors = ButtonDefaults.buttonColors(containerColor = Gold)) { Text("إرسال بريد إلكتروني", color = Bg) }
                OutlinedButton(onClick = { context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://wa.me/963950509594"))) }) { Text("التواصل عبر واتساب", color = GoldLight) }
            }
            else -> {
                fields.forEach { (label, key) -> AppField(label, values[key].orEmpty(), { values[key] = it }, multi = key in listOf("details", "specs")) }
                Button(onClick = {
                    if (id == "myads") {
                        val text = values["details"].orEmpty()
                        context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://wa.me/963950509594?text=" + java.net.URLEncoder.encode(text, "UTF-8"))))
                    } else onSubmit(values.toMap())
                }, enabled = !busy && fields.all { (_, key) -> values[key].orEmpty().isNotBlank() || key in listOf("extra", "details", "price") }, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Gold)) {
                    Text(when (id) { "adgen" -> "إنشاء الإعلان"; "contract" -> "إنشاء مسودة العقد"; "compare" -> "قارن العقارين"; "calculator","cladding","shares" -> "احسب النتيجة"; "card" -> "إنشاء بطاقة العقار"; else -> "تنفيذ" }, color = Bg, fontWeight = FontWeight.Bold)
                }
            }
        }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp), color = Gold)
        if (result.isNotBlank()) Column(Modifier.fillMaxWidth().padding(top = 13.dp).background(Panel, RoundedCornerShape(14.dp)).padding(14.dp)) {
            Text("النتيجة", color = GoldLight, fontWeight = FontWeight.Bold)
            Text(result, color = Ink, fontSize = 13.sp, lineHeight = 22.sp)
            TextButton(onClick = { context.getSystemService(android.content.ClipboardManager::class.java).setPrimaryClip(android.content.ClipData.newPlainText("Aqari AI", result)) }) { Text("نسخ النتيجة", color = GoldLight) }
        }
        if (id == "contract") Text("تنويه: هذه مسودة استرشادية ولا تغني عن مراجعة محامٍ سوري مختص والتحقق من الملكية والوثائق.", color = Muted, fontSize = 10.sp, modifier = Modifier.padding(top = 10.dp))
        if (id == "card") Text("هذه بطاقة نصية أولية. تصدير صورة مصممة سيضاف بعد تثبيت الهوية البصرية النهائية.", color = Muted, fontSize = 10.sp)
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

private fun handleTool(id: String, f: Map<String, String>, runTask: (suspend () -> String) -> Unit, setResult: (String) -> Unit) {
    runTask {
        fun n(key: String) = f[key]?.trim()?.replace(",", ".")?.toDoubleOrNull() ?: 0.0
        when (id) {
            "adgen" -> {
                val specs = listOf(f["specs"].orEmpty(), f["price"].orEmpty().takeIf { it.isNotBlank() }?.let { "السعر: $it" }.orEmpty()).filter { it.isNotBlank() }.joinToString(" • ")
                val data = AqariApi.post("/api/generate-ad", AqariApi.obj("area" to f["area"], "specs" to specs, "price" to f["price"]))
                (data.optJSONArray("ads")?.let { arr -> (0 until arr.length()).joinToString("\n\n──────────\n\n") { arr.optString(it) } } ?: "لم يتم إنشاء الإعلان")
            }
            "contract" -> {
                val data = AqariApi.post("/api/generate-contract", AqariApi.obj("type" to f["type"], "details" to f["details"]))
                data.optString("contract", "تعذر إنشاء المسودة")
            }
            "calculator" -> {
                val total = n("area") * n("rate") * (1 + n("extra") / 100)
                "التكلفة الأساسية: ${"%.2f".format(n("area") * n("rate"))}\nالاحتياط: ${"%.2f".format(total - n("area") * n("rate"))}\nالإجمالي التقديري: ${"%.2f".format(total)}"
            }
            "cladding" -> "التكلفة التقديرية: ${"%.2f".format(n("area") * n("base") * n("level"))}"
            "shares" -> {
                val area = n("totalArea"); val shares = n("totalShares"); val value = n("value")
                if (area <= 0 || shares <= 0) "أدخل المساحة وعدد الأسهم بشكل صحيح." else "مساحة السهم الواحد: ${"%.4f".format(area / shares)} م²\nما يعادل القيمة المدخلة: ${"%.4f".format(value * area / shares)} م² (إذا كانت القيمة عدد أسهم)."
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
