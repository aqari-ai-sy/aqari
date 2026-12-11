package com.aqari.ai

import android.content.Intent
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
import androidx.compose.foundation.shape.CircleShape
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
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.TimeUnit

private val Bg = Color(0xFF0B0C0E)
private val Panel = Color(0xFF15181B)
private val Panel2 = Color(0xFF1D2125)
private val Gold = Color(0xFFD7AD62)
private val GoldLight = Color(0xFFF0D49B)
private val Muted = Color(0xFF9A9DA3)
private val Ink = Color(0xFFF4F0E8)
private val http = OkHttpClient.Builder().callTimeout(90, TimeUnit.SECONDS).build()

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = android.graphics.Color.rgb(11, 12, 14)
        window.navigationBarColor = android.graphics.Color.rgb(11, 12, 14)
        setContent { AqariApp() }
    }
}

data class ChatLine(val text: String, val fromUser: Boolean, val image: String? = null)

@Composable
fun AqariApp() {
    var page by remember { mutableStateOf("home") }
    var message by remember { mutableStateOf("") }
    var imageData by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("عقاري AI جاهز لمساعدتك") }
    val history = remember { mutableStateListOf<ChatLine>() }
    val context = LocalContext.current

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            runCatching {
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: error("تعذرت قراءة الصورة")
                val mime = context.contentResolver.getType(uri) ?: "image/jpeg"
                imageData = "data:$mime;base64," + Base64.encodeToString(bytes, Base64.NO_WRAP)
            }.onFailure { status = it.message ?: "تعذر إرفاق الصورة" }
        }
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
                Modifier.fillMaxWidth().background(Color(0xFF101215)).padding(horizontal = 18.dp, vertical = 15.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(42.dp).background(Gold, RoundedCornerShape(13.dp)), contentAlignment = Alignment.Center) {
                    Text("ع", color = Bg, fontSize = 23.sp, fontWeight = FontWeight.Black)
                }
                Spacer(Modifier.width(11.dp))
                Column(Modifier.weight(1f)) {
                    Text("عقاري AI", color = GoldLight, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Text("المستشار العقاري الذكي", color = Muted, fontSize = 10.sp)
                }
                Icon(Icons.Default.Circle, contentDescription = null, tint = Color(0xFF76C69A), modifier = Modifier.size(9.dp))
                Spacer(Modifier.width(6.dp))
                Text("متصل", color = Muted, fontSize = 11.sp)
            }
            when (page) {
                "home" -> HomeScreen(onChat = { page = "chat" }, onTools = { page = "tools" })
                "chat" -> ChatScreen(
                    history = history, message = message, onMessage = { message = it },
                    imageData = imageData, onPickImage = { imagePicker.launch("image/*") },
                    onRemoveImage = { imageData = null },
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
                    onSend = {
                        if (!busy && (message.isNotBlank() || imageData != null)) {
                            val outgoing = message.trim()
                            val outgoingImage = imageData
                            history.add(ChatLine(outgoing.ifBlank { "صورة مرفقة" }, true, outgoingImage))
                            message = ""; imageData = null; busy = true; status = "عم يراجع سؤالك…"
                            Thread {
                                val reply = runCatching {
                                    val payload = JSONObject().put("message", outgoing)
                                        .put("image", outgoingImage ?: JSONObject.NULL)
                                        .put("history", JSONArray().apply {
                                            history.dropLast(1).takeLast(20).forEach { line ->
                                                put(JSONObject().put("role", if (line.fromUser) "user" else "assistant").put("text", line.text))
                                            }
                                        })
                                    val request = Request.Builder().url(BuildConfig.API_BASE_URL + "/api/chat")
                                        .post(payload.toString().toRequestBody("application/json".toMediaType())).build()
                                    http.newCall(request).execute().use { response ->
                                        val body = response.body?.string().orEmpty()
                                        if (!response.isSuccessful) error(JSONObject(body).optString("error", "تعذر الاتصال بالخادم"))
                                        JSONObject(body).optString("reply", "ما وصلني جواب")
                                    }
                                }.getOrElse { "تعذر الحصول على رد: ${it.message ?: "تحقق من اتصال الإنترنت"}" }
                                (context as? ComponentActivity)?.runOnUiThread {
                                    history.add(ChatLine(reply, false)); busy = false; status = "عقاري AI جاهز لمساعدتك"
                                }
                            }.start()
                        }
                    }
                )
                else -> ToolsScreen(onBack = { page = "home" }, onOpenChat = { page = "chat" })
            }
            NavigationBar(containerColor = Color(0xFF101215), contentColor = Gold) {
                NavigationBarItem(selected = page == "home", onClick = { page = "home" }, icon = { Icon(Icons.Default.Home, null) }, label = { Text("الرئيسية") })
                NavigationBarItem(selected = page == "chat", onClick = { page = "chat" }, icon = { Icon(Icons.Default.AutoAwesome, null) }, label = { Text("المساعد") })
                NavigationBarItem(selected = page == "tools", onClick = { page = "tools" }, icon = { Icon(Icons.Default.Build, null) }, label = { Text("الأدوات") })
            }
        }
    }
}

@Composable
fun HomeScreen(onChat: () -> Unit, onTools: () -> Unit) {
    LazyColumn(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item {
            Column(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(22.dp)).padding(22.dp)) {
                Text("SMART REAL ESTATE LEGAL ADVISOR", color = Gold, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(12.dp))
                Text("قبل ما توقّع… خلّي عقاري AI يراجع معك الصورة كاملة.", color = Ink, fontSize = 23.sp, fontWeight = FontWeight.Bold, lineHeight = 34.sp)
                Spacer(Modifier.height(10.dp))
                Text("مستشارك القانوني العقاري الذكي لفهم العقود، مراجعة البنود، وتبسيط الإجراءات.", color = Muted, fontSize = 13.sp, lineHeight = 23.sp)
                Spacer(Modifier.height(18.dp))
                Button(onClick = onChat, colors = ButtonDefaults.buttonColors(containerColor = Gold), modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(13.dp)) {
                    Text("استشر المساعد الذكي ✧", color = Bg, fontWeight = FontWeight.Bold)
                }
                OutlinedButton(onClick = onTools, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(13.dp), colors = ButtonDefaults.outlinedButtonColors(contentColor = GoldLight)) {
                    Text("استكشف كل الأدوات")
                }
            }
        }
        item { Text("كيف يساعدك عقاري AI؟", color = GoldLight, fontSize = 17.sp, fontWeight = FontWeight.Bold) }
        items(listOf("⚖  فهم العقد العقاري" to "بسّط صياغة العقد وافهم الالتزامات والحقوق.", "⌕  مراجعة البنود والمخاطر" to "اكتشف البنود الغامضة والنقاط التي تحتاج تحققاً.", "▤  تجهيز مسودة عقد" to "رتّب البيانات الأساسية في مسودة أولية.")) { item ->
            Column(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(16.dp)).padding(17.dp)) {
                Text(item.first, color = GoldLight, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Spacer(Modifier.height(6.dp)); Text(item.second, color = Muted, fontSize = 12.sp)
            }
        }
    }
}

@Composable
fun ChatScreen(
    history: List<ChatLine>, message: String, onMessage: (String) -> Unit,
    imageData: String?, onPickImage: () -> Unit, onRemoveImage: () -> Unit,
    onVoice: () -> Unit, busy: Boolean, onSend: () -> Unit
) {
    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 10.dp)) {
        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("✧", color = Gold, fontSize = 24.sp); Spacer(Modifier.width(9.dp))
            Column { Text("المساعد العقاري الذكي", color = GoldLight, fontWeight = FontWeight.Bold); Text("اسأل عن العقارات والعقود والإجراءات", color = Muted, fontSize = 11.sp) }
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth().background(Panel, RoundedCornerShape(18.dp)).padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (history.isEmpty()) item {
                Text("أهلاً وسهلاً بك! 👋\nأنا مستشارك القانوني العقاري الذكي. فيني ساعدك تفهم العقود والبنود والإجراءات. شو حابب نعمل اليوم؟", color = Ink, modifier = Modifier.fillMaxWidth().padding(8.dp), lineHeight = 25.sp)
            }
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
        if (imageData != null) Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("تم إرفاق صورة", color = GoldLight, modifier = Modifier.weight(1f))
            TextButton(onClick = onRemoveImage) { Text("إزالة", color = Color(0xFFE17C7C)) }
        }
        Row(Modifier.fillMaxWidth().padding(top = 9.dp).background(Panel2, RoundedCornerShape(24.dp)).padding(7.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onPickImage) { Icon(Icons.Default.AddPhotoAlternate, "إرفاق صورة", tint = GoldLight) }
            BasicTextField(value = message, onValueChange = onMessage, modifier = Modifier.weight(1f).padding(vertical = 12.dp), textStyle = androidx.compose.ui.text.TextStyle(color = Ink, fontSize = 14.sp, textAlign = TextAlign.Right), decorationBox = { inner ->
                Box { if (message.isEmpty()) Text("اسأل عقاري AI…", color = Muted, fontSize = 14.sp); inner() }
            })
            IconButton(onClick = onVoice) { Icon(Icons.Default.Mic, "إملاء صوتي", tint = GoldLight) }
            IconButton(onClick = onSend, enabled = !busy) { Icon(Icons.Default.Send, "إرسال", tint = Gold) }
        }
    }
}

@Composable
fun ToolsScreen(onBack: () -> Unit, onOpenChat: () -> Unit) {
    val tools = listOf(
        "بطاقة العقار" to "تصميم بطاقة عرض جاهزة للمشاركة",
        "مقارنة العقارات والعقود" to "مقارنة الأسعار والمساحات والبنود",
        "حاسبة التكاليف" to "تقدير تكاليف الإكساء والتجهيز",
        "كاتب الإعلانات" to "إنشاء نص تسويقي للعقار",
        "مسودات العقود" to "إنشاء مسودة أولية قابلة للمراجعة",
        "دليل المكاتب" to "تصفح المكاتب العقارية الموثقة",
        "سعر الصرف" to "متابعة أسعار الصرف من المصدر المرتبط",
        "قائمة الفحص" to "التحقق قبل الشراء أو الاستئجار"
    )
    LazyColumn(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Text("مركز الأدوات العقارية", color = GoldLight, fontSize = 22.sp, fontWeight = FontWeight.Bold); Text("كل الأدوات أمامك مباشرة، بدون قوائم مخفية أو سحب جانبي.", color = Muted, fontSize = 12.sp) }
        items(tools) { tool ->
            Row(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(15.dp)).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Text(tool.first, color = Ink, fontWeight = FontWeight.Bold); Spacer(Modifier.height(4.dp)); Text(tool.second, color = Muted, fontSize = 11.sp) }
                Icon(Icons.Default.ChevronLeft, null, tint = Gold)
            }
        }
        item { Button(onClick = onOpenChat, colors = ButtonDefaults.buttonColors(containerColor = Gold)) { Text("افتح المساعد الذكي", color = Bg) } }
    }
}
