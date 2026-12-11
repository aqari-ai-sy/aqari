package com.aqari.ai

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.LinearGradient
import android.graphics.Shader
import android.graphics.Typeface
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import android.os.Bundle
import android.util.Base64
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

private val Ink = Color(0xFF0B0C0E)
private val Panel = Color(0xFF131518)
private val Gold = Color(0xFFD7AD62)
private val Muted = Color(0xFF9A9DA3)
private const val ApiBase = "https://aqari-backend-b6sk.onrender.com"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = android.graphics.Color.rgb(11,12,14)
        window.navigationBarColor = android.graphics.Color.rgb(11,12,14)
        val activity = this
        setContent {
            // Keep app content inside Android system-bar safe areas (Android 15+ edge-to-edge).
            Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    AqariTheme { AqariApp(activity) }
                }
            }
        }
    }
}
@Composable
private fun AqariTheme(content: @Composable () -> Unit) {
    val colors = darkColorScheme(
        primary = Gold, onPrimary = Ink, secondary = Gold,
        background = Ink, surface = Panel, onSurface = Color(0xFFF4F0E8),
        onBackground = Color(0xFFF4F0E8), outline = Color(0xFF4A4439)
    )
    MaterialTheme(colorScheme = colors, content = content)
}
private data class AqariPage(val id: String, val title: String, val group: String)
private data class ChatMessage(val role: String, val text: String, val audioData: String? = null)
private val pages = listOf(
    AqariPage("home","الرئيسية","الرئيسية"),
    AqariPage("chat","المساعد الذكي","الرئيسية"),
    AqariPage("agencies","دليل المكاتب","الرئيسية"),
    AqariPage("legaltools","الأدوات القانونية","الرئيسية"),
    AqariPage("tools","كل الأدوات","الأدوات"),
    AqariPage("card","بطاقة العقار","الأدوات"),
    AqariPage("compare","مقارنة العقارات","الأدوات"),
    AqariPage("calculator","حاسبة التكاليف","الأدوات"),
    AqariPage("cladding","حاسبة الإكساء","الأدوات"),
    AqariPage("shares","حاسبة الأسهم","الأدوات"),
    AqariPage("checklist","قائمة الفحص","الأدوات"),
    AqariPage("adgen","كاتب الإعلانات","الأدوات"),
    AqariPage("contract","مسودات العقود","الأدوات"),
    AqariPage("exchange","أسعار الصرف","الأدوات"),
    AqariPage("contact","تواصل معنا","الدعم"),
    AqariPage("myads","إعلاناتكم","الدعم"),
    AqariPage("profile","الملف الشخصي","الحساب")
)
private class AqariApi(context: Context) {
    private val prefs = context.getSharedPreferences("aqari_native", Context.MODE_PRIVATE)
    private val client = OkHttpClient.Builder().connectTimeout(25,TimeUnit.SECONDS).readTimeout(70,TimeUnit.SECONDS).build()
    private val jsonType = "application/json; charset=utf-8".toMediaType()
    private fun normalizePhone(value:String):String {
        var p=value.trim().replace(" ","")
        if(p.startsWith("00963")) p="+"+p.substring(2)
        else if(p.startsWith("963")) p="+"+p
        else if(p.startsWith("+9630")) p="+963"+p.substring(5)
        else if(p.startsWith("09")) p="+963"+p.substring(1)
        else if(p.startsWith("9")) p="+963"+p
        else if(!p.startsWith("+")) p="+963"+p
        return p
    }
    fun phone() = prefs.getString("phone", null)
    fun name() = prefs.getString("name", null)
    fun token() = prefs.getString("token", null)
    fun avatar() = prefs.getString("avatar",null)
    fun saveAvatar(value:String?) { prefs.edit().putString("avatar",value).apply() }
    suspend fun syncAvatar(): String? {
        val data = post("/api/profile/avatar/get", JSONObject().put("phone", phone())).optString("avatarData", "")
        return data.takeIf { it.startsWith("data:image/jpeg;base64,") }?.also { saveAvatar(it) }
    }
    suspend fun uploadAvatar(value:String) {
        post("/api/profile/avatar", JSONObject().put("phone", phone()).put("avatarData", value))
        saveAvatar(value)
    }
    fun signedIn() = !phone().isNullOrBlank() && !token().isNullOrBlank()
    fun fontSize() = prefs.getInt("font_size", 14).coerceIn(12, 34)
    fun saveFontSize(value: Int) { prefs.edit().putInt("font_size", value.coerceIn(12, 34)).apply() }
    fun saveUser(data: JSONObject) {
        prefs.edit().putString("phone",data.optString("phone")).putString("name",data.optString("name"))
            .putString("token",data.optString("token")).apply()
    }
    fun signOut() { prefs.edit().remove("phone").remove("name").remove("token").apply() }
    private fun execute(request: Request): JSONObject {
        try {
            return client.newCall(request).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                val result = try {
                    if (raw.isBlank()) JSONObject() else JSONObject(raw)
                } catch (_: Exception) {
                    JSONObject().put("error", raw.take(240).ifBlank { "استجابة غير مفهومة من الخادم" })
                }
                if (!response.isSuccessful) {
                    throw IllegalStateException(result.optString("error", "تعذر الاتصال بالخادم"))
                }
                result
            }
        } catch (e: java.net.UnknownHostException) {
            throw IllegalStateException("تعذّر الوصول إلى خادم عقاري AI. تحقق من اتصال الإنترنت أو إعدادات DNS ثم حاول مجدداً.", e)
        }
    }
    suspend fun get(path: String): JSONObject = withContext(Dispatchers.IO) {
        execute(Request.Builder().url(ApiBase + path).get().build())
    }
    suspend fun post(path: String, body: JSONObject): JSONObject = withContext(Dispatchers.IO) {
        val builder = Request.Builder().url(ApiBase + path).post(body.toString().toRequestBody(jsonType))
        token()?.takeIf { it.isNotBlank() }?.let { builder.addHeader("Authorization", "Bearer " + it) }
        execute(builder.build())
    }
    suspend fun login(phone: String, password: String) = saveUser(post("/api/login", JSONObject().put("phone",normalizePhone(phone)).put("password",password)))
    suspend fun sendOtp(phone:String):String = post("/api/send-otp",JSONObject().put("phone",normalizePhone(phone))).optString("verificationId")
    suspend fun register(phone:String,verificationId:String,code:String,password:String,name:String) {
        saveUser(post("/api/register",JSONObject().put("phone",normalizePhone(phone)).put("verificationId",verificationId).put("code",code).put("password",password).put("name",name)))
    }
    suspend fun resetPassword(phone:String,verificationId:String,code:String,newPassword:String) {
        post("/api/reset-password",JSONObject().put("phone",normalizePhone(phone)).put("verificationId",verificationId).put("code",code).put("newPassword",newPassword))
    }
    suspend fun updateName(password:String,newName:String) {
        saveUser(post("/api/update-name",JSONObject().put("phone",phone()).put("password",password).put("newName",newName).put("newPhone",phone())))
    }
    suspend fun chat(message: String, history: JSONArray = JSONArray(), imageData:String? = null, audioData:String? = null): String {
        return post("/api/chat", JSONObject().put("message",message).put("image",imageData ?: JSONObject.NULL).put("audio",audioData ?: JSONObject.NULL).put("audioMimeType","audio/mp4").put("phone",phone()).put("history",history)).optString("reply","لم يصل رد من المساعد.")
    }
    suspend fun sessions(): JSONArray = post("/api/get-sessions",JSONObject().put("phone",phone())).optJSONArray("sessions") ?: JSONArray()
    suspend fun getChat(sessionId:String): JSONArray = post("/api/get-chat",JSONObject().put("phone",phone()).put("sessionId",sessionId)).optJSONArray("history") ?: JSONArray()
    suspend fun saveChat(sessionId:String,history:JSONArray,title:String) {
        post("/api/save-chat",JSONObject().put("phone",phone()).put("sessionId",sessionId).put("history",history).put("title",title))
    }
    suspend fun deleteChat(sessionId:String) {
        post("/api/clear-chat",JSONObject().put("phone",phone()).put("sessionId",sessionId))
    }
    suspend fun ads(): JSONArray = get("/api/ads").optJSONArray("ads") ?: JSONArray()
    suspend fun agencies(): JSONArray = get("/api/agencies").optJSONArray("agencies") ?: JSONArray()
    suspend fun rate(): JSONObject = get("/api/get-rate")
    suspend fun generateAd(area:String,specs:String,price:String):String {
        val arr=post("/api/generate-ad",JSONObject().put("area",area).put("specs",specs).put("price",price)).optJSONArray("ads") ?: JSONArray()
        return (0 until arr.length()).joinToString("\n\n") { "النسخة ${it+1}\n${arr.optString(it)}" }
    }
    suspend fun contract(type:String,details:String):String = post("/api/generate-contract",JSONObject().put("type",type).put("details",details)).optString("contract","")
}
@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun AqariApp(context: Context) {
    val api = remember { AqariApi(context) }
    var current by remember { mutableStateOf("home") }
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    var signedIn by remember { mutableStateOf(api.signedIn()) }
    var drawerAvatar by remember { mutableStateOf(api.avatar()) }
    var fontSize by remember { mutableIntStateOf(api.fontSize()) }
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    BackHandler(enabled = current != "home" || drawerState.isOpen) {
        if (drawerState.isOpen) scope.launch { drawerState.close() } else current = "home"
    }
    CompositionLocalProvider(LocalDensity provides Density(density.density, fontSize / 14f)) {
    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(modifier=Modifier.fillMaxHeight(),drawerContainerColor=Panel) {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                Column(Modifier.fillMaxWidth().padding(horizontal=16.dp, vertical=20.dp)) {
                    val logoBitmap=remember(context) {
                        runCatching {
                            val encoded=context.assets.open("aqari-logo.jpg.b64").bufferedReader().use { it.readText() }
                            val bytes=Base64.decode(encoded,Base64.DEFAULT)
                            BitmapFactory.decodeByteArray(bytes,0,bytes.size)?.asImageBitmap()
                        }.getOrNull()
                    }
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        if(logoBitmap!=null) Image(logoBitmap,contentDescription="شعار عقاري AI",modifier=Modifier.size(43.dp).clip(RoundedCornerShape(14.dp)),contentScale=ContentScale.Crop)
                        else Box(Modifier.size(43.dp).clip(RoundedCornerShape(14.dp)).background(Brush.linearGradient(listOf(Color(0xFFF0D49B),Color(0xFFA97832)))),contentAlignment=Alignment.Center) {
                            Text("⌂",color=Ink,fontSize=25.sp,fontWeight=FontWeight.Bold)
                        }
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text("عقاري AI",color=Color(0xFFF4F0E8),fontSize=19.sp,fontWeight=FontWeight.Bold)
                            Text("المستشار العقاري الذكي",color=Muted,fontSize=10.sp)
                        }
                    }
                    Spacer(Modifier.height(18.dp))
                    HorizontalDivider(color=Color(0xFF292D32))
                    Spacer(Modifier.height(14.dp))
                    val bytes=drawerAvatar?.substringAfter(",")?.let{try{Base64.decode(it,Base64.DEFAULT)}catch(_:Exception){null}}
                    val bmp=bytes?.let{BitmapFactory.decodeByteArray(it,0,it.size)}
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        if(bmp!=null) Image(bmp.asImageBitmap(),contentDescription="صورة الحساب",modifier=Modifier.size(42.dp).clip(RoundedCornerShape(50)))
                        else Text("م",color=Gold,fontSize=19.sp,modifier=Modifier.size(42.dp).background(Color(0xFF29231A),RoundedCornerShape(50)))
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(api.name().orEmpty().ifBlank{"حسابي"},color=Color(0xFFF4F0E8),fontSize=13.sp,fontWeight=FontWeight.Bold)
                            Text(if(signedIn) api.phone().orEmpty() else "اضغط لفتح حسابك",color=Muted,fontSize=10.sp)
                        }
                    }
                }
                HorizontalDivider(color=Color(0xFF292D32))
                listOf("الرئيسية","الأدوات","الدعم","الحساب").forEach { group ->
                    val label=when(group) {
                        "الرئيسية" -> "القائمة الرئيسية"
                        "الأدوات" -> "مركز الأدوات"
                        "الدعم" -> "الدعم والمساعدة"
                        else -> "حسابك"
                    }
                    Text(label,color=Color(0xFF747982),fontSize=10.sp,modifier=Modifier.padding(start=22.dp,end=12.dp,top=13.dp,bottom=6.dp))
                    pages.filter { it.group==group }.forEach { page ->
                        NavigationDrawerItem(
                            label={Text(page.title,fontSize=13.sp)},
                            selected=current==page.id,
                            onClick={current=page.id;scope.launch{drawerState.close()}},
                            modifier=Modifier.padding(horizontal=10.dp, vertical=1.dp),
                            colors=NavigationDrawerItemDefaults.colors(
                                selectedContainerColor=Color(0x1FD7AD62L), selectedTextColor=Color(0xFFF0D49B),
                                unselectedTextColor=Color(0xFFB9BBC0)
                            )
                        )
                    }
                }
                }
            }
        }
    ) {
        Scaffold(
            containerColor=Ink,
            contentWindowInsets=WindowInsets(0, 0, 0, 0),
            topBar={
                CenterAlignedTopAppBar(
                    title={Text(pages.firstOrNull{it.id==current}?.title ?: "عقاري AI",fontSize=17.sp,fontWeight=FontWeight.Bold)},
                    navigationIcon={TextButton(onClick={scope.launch{drawerState.open()}}){Text("☰",color=Gold,fontSize=22.sp)}},
                    actions={TextButton(onClick={current=if(signedIn) "profile" else "login";scope.launch{drawerState.close()}}){Text(if(signedIn) "الملف الشخصي" else "دخول",color=Gold,fontSize=12.sp)}},
                    windowInsets=WindowInsets(0, 0, 0, 0),
                    colors=TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor=Ink,titleContentColor=Color.White)
                )
            },
        ) { padding ->
            when(current) {
                "home" -> HomeScreen(Modifier.padding(padding),signedIn,api,scope){current=it}
                "chat" -> ChatScreen(Modifier.padding(padding),api,scope)
                "agencies" -> AgenciesScreen(Modifier.padding(padding),api,scope)
                "exchange" -> RateScreen(Modifier.padding(padding),api,scope)
                "adgen" -> GeneratorScreen(Modifier.padding(padding),api,scope,false)
                "contract" -> GeneratorScreen(Modifier.padding(padding),api,scope,true)
                "profile" -> ProfileScreen(Modifier.padding(padding),api,signedIn,{current="login"},{signedIn=false;drawerAvatar=api.avatar();current="home"},{drawerAvatar=it},fontSize,{fontSize=it;api.saveFontSize(it)})
                "login" -> LoginScreen(Modifier.padding(padding),api,{signedIn=true;current="profile"})
                "contact" -> ContactScreen(Modifier.padding(padding))
                "myads" -> MyAdsScreen(Modifier.padding(padding))
                "cladding" -> CladdingScreen(Modifier.padding(padding))
                "shares" -> SharesScreen(Modifier.padding(padding))
                "calculator" -> CostCalculatorScreen(Modifier.padding(padding))
                "checklist" -> ChecklistScreen(Modifier.padding(padding))
                "compare" -> CompareScreen(Modifier.padding(padding))
                "card" -> PropertyCardScreen(Modifier.padding(padding))
                else -> GenericScreen(Modifier.padding(padding),current){current=it}
            }
        }
    }
    }
}
@Composable
private fun ScreenColumn(modifier:Modifier=Modifier, content:@Composable ColumnScope.()->Unit) {
    Column(modifier.fillMaxSize().background(Ink).verticalScroll(rememberScrollState()).padding(18.dp),content=content)
}
@Composable
private fun GoldCard(title:String, subtitle:String, onClick:()->Unit) {
    Card(Modifier.fillMaxWidth().padding(vertical=6.dp).clickable{onClick()},shape=RoundedCornerShape(17.dp),
        colors=CardDefaults.cardColors(containerColor=Panel),border=androidx.compose.foundation.BorderStroke(1.dp,Color(0xFF39342B))) {
        Column(Modifier.padding(17.dp)) {
            Text(title,color=Gold,fontWeight=FontWeight.Bold,fontSize=15.sp)
            Spacer(Modifier.height(6.dp));Text(subtitle,color=Muted,fontSize=11.sp,lineHeight=18.sp)
        }
    }
}
@Composable
private fun HomeScreen(modifier:Modifier,signedIn:Boolean,api:AqariApi,scope:kotlinx.coroutines.CoroutineScope,onOpen:(String)->Unit) {
    var homepageAds by remember { mutableStateOf(emptyList<JSONObject>()) }
    LaunchedEffect(Unit) {
        runCatching {
            val response=api.ads()
            homepageAds=(0 until response.length()).mapNotNull { response.optJSONObject(it) }
        }
    }
    val context = LocalContext.current
    fun openExternal(url:String) {
        runCatching { context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))) }
    }
    ScreenColumn(modifier) {
        Column(
            Modifier.fillMaxWidth()
                .background(Brush.linearGradient(listOf(Color(0xFF201B13),Color(0xFF171719),Color(0xFF111315))),RoundedCornerShape(24.dp))
                .border(1.dp,Color(0xFF5C482B),RoundedCornerShape(24.dp))
                .padding(22.dp)
        ) {
            Text("SMART REAL ESTATE LEGAL ADVISOR",color=Gold,fontSize=10.sp,letterSpacing=1.2.sp)
            Spacer(Modifier.height(12.dp))
            Text("قبل ما توقّع… خلّي عقاري AI يراجع معك الصورة كاملة.",color=Color(0xFFF4F0E8),fontSize=23.sp,fontWeight=FontWeight.Bold,lineHeight=35.sp)
            Spacer(Modifier.height(10.dp))
            Text("مستشارك القانوني العقاري الذكي لفهم العقود، مراجعة البنود، تبسيط الإجراءات، والتنبيه إلى المخاطر والأسئلة التي تستحق التحقق قبل أي خطوة عقارية.",color=Color(0xFFB9B3A7),fontSize=13.sp,lineHeight=22.sp)
            Spacer(Modifier.height(18.dp))
            Column(verticalArrangement=Arrangement.spacedBy(9.dp)) {
                Button(onClick={onOpen("chat")},modifier=Modifier.fillMaxWidth(),colors=ButtonDefaults.buttonColors(containerColor=Gold,contentColor=Ink)) {
                    Text("استشر المساعد الذكي ✧",fontSize=12.sp)
                }
                OutlinedButton(onClick={onOpen("legaltools")},modifier=Modifier.fillMaxWidth(),colors=ButtonDefaults.outlinedButtonColors(contentColor=Color(0xFFF4F0E8))) {
                    Text("استكشف الأدوات القانونية",fontSize=12.sp)
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        val stats=listOf(
            "استشارات عقارية" to "قانونية وذكية",
            "فهم العقود" to "وتبسيط البنود",
            "أدوات عقارية" to "للحساب والمقارنة",
            "معلومات مالية" to "أسعار صرف محدثة"
        )
        stats.chunked(2).forEach { pair ->
            Row(horizontalArrangement=Arrangement.spacedBy(9.dp),modifier=Modifier.fillMaxWidth()) {
                pair.forEach { (label,value) ->
                    Column(Modifier.weight(1f).background(Panel,RoundedCornerShape(15.dp)).border(1.dp,Color(0xFF292D32),RoundedCornerShape(15.dp)).padding(13.dp)) {
                        Text(label,color=Muted,fontSize=10.sp)
                        Spacer(Modifier.height(8.dp))
                        Text(value,color=Color(0xFFF0D49B),fontSize=14.sp,fontWeight=FontWeight.Bold)
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
        Spacer(Modifier.height(12.dp))
        Text("إعلانات مميزة",color=Color(0xFFF4F0E8),fontSize=17.sp,fontWeight=FontWeight.Bold)
        Text("مساحات إعلانية تظهر لزوار عقاري AI",color=Muted,fontSize=10.sp,modifier=Modifier.padding(top=4.dp,bottom=10.dp))
        homepageAds.forEach { ad ->
            val tag=ad.optString("tag","إعلان")
            val title=ad.optString("title","إعلان")
            val description=ad.optString("description","")
            val action=ad.optString("button_text","اعرف المزيد")
            val url=ad.optString("target_url","")
            Card(Modifier.fillMaxWidth().padding(bottom=9.dp).clickable { openExternal(url) },shape=RoundedCornerShape(16.dp),
                colors=CardDefaults.cardColors(containerColor=Panel),border=androidx.compose.foundation.BorderStroke(1.dp,Color(0xFF39342B))) {
                Column(Modifier.padding(15.dp)) {
                    Text(tag,color=Gold,fontSize=10.sp)
                    Spacer(Modifier.height(7.dp))
                    Text(title,color=Color(0xFFF2E6D0),fontSize=14.sp,fontWeight=FontWeight.Bold)
                    Spacer(Modifier.height(5.dp))
                    Text(description,color=Muted,fontSize=11.sp,lineHeight=18.sp)
                    Spacer(Modifier.height(10.dp))
                    Text(action+" ↗",color=Color(0xFFF0D49B),fontSize=11.sp,fontWeight=FontWeight.Bold)
                }
            }
        }
        Card(Modifier.fillMaxWidth().padding(top=3.dp),shape=RoundedCornerShape(16.dp),
            colors=CardDefaults.cardColors(containerColor=Color(0xFF211B12)),border=androidx.compose.foundation.BorderStroke(1.dp,Color(0xFF66502F))) {
            Column(Modifier.padding(16.dp)) {
                Text("مساحة إعلانية · AQARI AI",color=Gold,fontSize=10.sp)
                Spacer(Modifier.height(6.dp))
                Text("خلّي إعلانك يوصل لعملاء جدد",color=Color(0xFFF2E6D0),fontSize=14.sp,fontWeight=FontWeight.Bold)
                Spacer(Modifier.height(5.dp))
                Text("للعقارات والمتاجر والمطاعم والخدمات — ابعت تفاصيل إعلانك ونتواصل معك.",color=Muted,fontSize=11.sp,lineHeight=18.sp)
                Spacer(Modifier.height(12.dp))
                Button(onClick={onOpen("myads")},colors=ButtonDefaults.buttonColors(containerColor=Gold,contentColor=Ink)) { Text("أضف إعلانك ←",fontSize=11.sp) }
            }
        }
        Spacer(Modifier.height(22.dp))
        Text("كيف يساعدك عقاري AI؟",color=Color(0xFFF4F0E8),fontSize=17.sp,fontWeight=FontWeight.Bold)
        Text("مساحة عملك القانونية العقارية",color=Muted,fontSize=10.sp,modifier=Modifier.padding(top=4.dp,bottom=8.dp))
        GoldCard("⚖ فهم العقد العقاري","بسّط صياغة العقد وافهم الالتزامات والحقوق قبل التوقيع.") { onOpen("contract") }
        GoldCard("⌕ مراجعة البنود والمخاطر","اكتشف البنود الغامضة والنقاط التي تحتاج إلى تحقق قانوني.") { onOpen("chat") }
        GoldCard("▤ تجهيز مسودة عقد","رتّب البيانات الأساسية في مسودة أولية قابلة للمراجعة.") { onOpen("contract") }
    }
}

@Composable
private fun ChatScreen(modifier:Modifier,api:AqariApi,scope:kotlinx.coroutines.CoroutineScope) {
    val context = LocalContext.current
    var input by remember { mutableStateOf("") }
    var imageData by remember { mutableStateOf<String?>(null) }
    var audioData by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf("") }
    var history by remember { mutableStateOf(listOf<ChatMessage>()) }
    var sessions by remember { mutableStateOf(emptyList<Pair<String,String>>()) }
    var sessionId by remember { mutableStateOf("session_" + System.currentTimeMillis()) }
    var busy by remember { mutableStateOf(false) }
    var recording by remember { mutableStateOf(false) }
    var recorder by remember { mutableStateOf<MediaRecorder?>(null) }
    val latestRecorder = rememberUpdatedState(recorder)
    DisposableEffect(Unit) {
        onDispose {
            latestRecorder.value?.let { active ->
                runCatching { active.stop() }
                runCatching { active.release() }
            }
        }
    }
    var recordingFile by remember { mutableStateOf<java.io.File?>(null) }
    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) try {
            val bitmap = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
            if (bitmap != null) {
                val output = java.io.ByteArrayOutputStream()
                bitmap.compress(Bitmap.CompressFormat.JPEG, 82, output)
                imageData = "data:image/jpeg;base64," + Base64.encodeToString(output.toByteArray(), Base64.NO_WRAP)
            }
        } catch (_: Exception) { error = "تعذر فتح الصورة" }
    }
    val cameraPicker = rememberLauncherForActivityResult(ActivityResultContracts.TakePicturePreview()) { bitmap ->
        if (bitmap != null) try {
            val output = java.io.ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, 82, output)
            imageData = "data:image/jpeg;base64," + Base64.encodeToString(output.toByteArray(), Base64.NO_WRAP)
        } catch (_: Exception) { error = "تعذر التقاط الصورة" }
    }
    val cameraPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) cameraPicker.launch(null) else error = "يلزم السماح بالكاميرا لالتقاط صورة."
    }
    val startRecording: () -> Unit = {
        var active: MediaRecorder? = null
        try {
            val file = java.io.File(context.cacheDir, "aqari_voice_${System.currentTimeMillis()}.m4a")
            active = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) MediaRecorder(context) else MediaRecorder()
            active.setAudioSource(MediaRecorder.AudioSource.MIC)
            active.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            active.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            active.setAudioEncodingBitRate(96000)
            active.setAudioSamplingRate(44100)
            active.setOutputFile(file.absolutePath)
            active.prepare()
            active.start()
            recorder = active
            recordingFile = file
            recording = true
            audioData = null
            error = ""
        } catch (e: Exception) {
            runCatching { active?.release() }
            recorder = null
            recording = false
            error = e.message ?: "تعذر بدء التسجيل الصوتي"
        }
    }
    val stopRecording: () -> Unit = {
        try {
            val active = recorder
            val file = recordingFile
            active?.stop()
            active?.release()
            recorder = null
            recording = false
            if (file != null && file.exists() && file.length() > 0L) {
                if (file.length() > 8L * 1024L * 1024L) {
                    error = "المقطع طويل جداً؛ سجّل مقطعاً أقصر."
                    file.delete()
                } else {
                    audioData = "data:audio/mp4;base64," + Base64.encodeToString(file.readBytes(), Base64.NO_WRAP)
                    file.delete()
                    error = ""
                }
            } else {
                file?.delete()
                error = "المقطع الصوتي قصير جداً أو لم يُسجّل."
            }
        } catch (_: Exception) {
            runCatching { recorder?.release() }
            recorder = null
            recording = false
            error = "تعذر إنهاء التسجيل؛ جرّب مرة ثانية."
        }
    }
    val audioPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) startRecording() else error = "يلزم السماح باستخدام الميكروفون لتسجيل رسالة صوتية."
    }
    LaunchedEffect(api.phone()) {
        if (api.signedIn()) try {
            val list = api.sessions()
            sessions = (0 until list.length()).map { val item = list.getJSONObject(it); item.optString("id") to item.optString("title", "محادثة") }
        } catch (_: Exception) { }
    }
    Column(modifier.fillMaxSize().background(Ink).padding(horizontal = 14.dp, vertical = 10.dp).imePadding()) {
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Brush.linearGradient(listOf(Color(0xFF292116), Panel))).border(1.dp, Color(0xFF59472B), RoundedCornerShape(20.dp)).padding(15.dp), verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(44.dp).clip(RoundedCornerShape(15.dp)).background(Gold), contentAlignment = Alignment.Center) { Text("✧", color = Ink, fontSize = 25.sp, fontWeight = FontWeight.Bold) }; Spacer(Modifier.width(11.dp)); Column(Modifier.weight(1f)) { Text("عقاري AI", color = Color(0xFFF4F0E8), fontSize = 17.sp, fontWeight = FontWeight.Bold); Text("مستشارك العقاري والقانوني الذكي", color = Muted, fontSize = 10.sp) }; Text("AI", color = Gold, fontWeight = FontWeight.ExtraBold) }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { history = emptyList(); sessionId = "session_" + System.currentTimeMillis(); imageData = null; audioData = null; error = "" }) { Text("＋ محادثة جديدة", color = Gold) }
            Spacer(Modifier.weight(1f))
            Text(if (api.signedIn()) "حفظ المحادثات مفعّل" else "سجّل الدخول لحفظ محادثاتك", color = Muted, fontSize = 10.sp)
        }
        if (sessions.isNotEmpty()) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            sessions.forEach { (id, title) ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    OutlinedButton(onClick = {
                        scope.launch {
                            try {
                                val arr = api.getChat(id)
                                history = (0 until arr.length()).map { val item = arr.getJSONObject(it); ChatMessage(item.optString("role"), item.optString("text"), item.optString("audio").takeIf { value -> value.isNotBlank() }) }
                                sessionId = id
                                error = ""
                            } catch (e: Exception) { error = e.message ?: "تعذر تحميل المحادثة" }
                        }
                    }, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)) { Text(title.ifBlank { "محادثة" }.take(18), fontSize = 10.sp, color = Gold) }
                    TextButton(onClick = {
                        scope.launch {
                            try {
                                api.deleteChat(id)
                                sessions = sessions.filterNot { it.first == id }
                                if (sessionId == id) {
                                    history = emptyList()
                                    sessionId = "session_" + System.currentTimeMillis()
                                }
                                error = "تم حذف المحادثة"
                            } catch (e: Exception) { error = e.message ?: "تعذر حذف المحادثة" }
                        }
                    }, contentPadding = PaddingValues(horizontal = 5.dp, vertical = 4.dp)) { Text("حذف", color = Color(0xFFE17C7C), fontSize = 10.sp) }
                }
            }
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color(0xFF101214)).border(1.dp, Color(0xFF25292D), RoundedCornerShape(18.dp)).padding(horizontal = 10.dp), verticalArrangement = Arrangement.spacedBy(11.dp), contentPadding = PaddingValues(vertical = 14.dp)) {
            if (history.isEmpty()) item { Column(Modifier.fillMaxWidth().padding(vertical = 25.dp, horizontal = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) { Box(Modifier.size(58.dp).clip(RoundedCornerShape(20.dp)).background(Color(0xFF292116)), contentAlignment = Alignment.Center) { Text("✧", color = Gold, fontSize = 32.sp) }; Spacer(Modifier.height(10.dp)); Text("أهلاً بك في عقاري AI", color = Color(0xFFF4F0E8), fontSize = 17.sp, fontWeight = FontWeight.Bold); Text("اسألني عن العقارات والعقود والملكية والإجراءات القانونية في سوريا.", color = Muted, fontSize = 11.sp, lineHeight = 18.sp, modifier = Modifier.padding(top = 6.dp)); Text("ابدأ بسؤالك… وأنا معك خطوة بخطوة", color = Gold, fontSize = 10.sp, modifier = Modifier.padding(top = 12.dp)) } }
            items(history) { message ->
                Column(Modifier.fillMaxWidth(), horizontalAlignment = if (message.role == "assistant" || message.role == "model") Alignment.Start else Alignment.End) {
                    Text(if (message.role == "assistant" || message.role == "model") "✧ عقاري AI" else "أنت", color = if (message.role == "assistant" || message.role == "model") Gold else Muted, fontSize = 9.sp, modifier = Modifier.padding(horizontal = 5.dp, vertical = 3.dp))
                    Card(colors = CardDefaults.cardColors(containerColor = if (message.role == "assistant" || message.role == "model") Color(0xFF1B1F22) else Color(0xFF332819)), shape = RoundedCornerShape(topStart = 17.dp, topEnd = if (message.role == "assistant" || message.role == "model") 5.dp else 17.dp, bottomEnd = 17.dp, bottomStart = if (message.role == "assistant" || message.role == "model") 17.dp else 5.dp), modifier = Modifier.fillMaxWidth(0.92f).border(1.dp, if (message.role == "assistant" || message.role == "model") Color(0xFF30363B) else Color(0xFF66502F), RoundedCornerShape(17.dp))) {
                        Column(Modifier.padding(13.dp)) {
                            if (message.text.isNotBlank()) Text(message.text, color = Color(0xFFF4F0E8), fontSize = 13.sp, lineHeight = 21.sp)
                            if (message.audioData != null) AudioMessagePlayer(message.audioData)
                        }
                    }
                }
            }
            if (busy) item { Text("عقاري AI يجهّز الرد…", color = Gold, modifier = Modifier.padding(8.dp)) }
        }
        if (error.isNotBlank()) Text(error, color = Color(0xFFFF8A80), fontSize = 11.sp, modifier = Modifier.padding(vertical = 4.dp))
        if (imageData != null) Text("✓ الصورة جاهزة للإرسال", color = Gold, fontSize = 11.sp)
        if (audioData != null) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("🎙 المقطع الصوتي جاهز", color = Gold, fontSize = 12.sp)
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { audioData = null }) { Text("إزالة", color = Muted) }
            }
            AudioMessagePlayer(audioData!!)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedButton(onClick = { imagePicker.launch("image/*") }, modifier = Modifier.weight(1f)) { Text("المعرض", fontSize = 11.sp) }
            OutlinedButton(onClick = {
                if (context.checkSelfPermission(android.Manifest.permission.CAMERA) == android.content.pm.PackageManager.PERMISSION_GRANTED) cameraPicker.launch(null)
                else cameraPermission.launch(android.Manifest.permission.CAMERA)
            }, modifier = Modifier.weight(1f)) { Text("الكاميرا", fontSize = 11.sp) }
            OutlinedButton(onClick = {
                if (recording) stopRecording()
                else if (context.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED) startRecording()
                else audioPermission.launch(android.Manifest.permission.RECORD_AUDIO)
            }, modifier = Modifier.weight(1f), colors = ButtonDefaults.outlinedButtonColors(contentColor = if (recording) Color(0xFFFF8A80) else Gold)) {
                Text(if (recording) "إيقاف التسجيل" else "تسجيل صوت", fontSize = 11.sp)
            }
        }
        OutlinedTextField(input, { input = it }, Modifier.fillMaxWidth().padding(top = 7.dp).clip(RoundedCornerShape(16.dp)), placeholder = { Text("اكتب رسالتك…", color = Muted) }, minLines = 1, maxLines = 4, shape = RoundedCornerShape(16.dp), colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Gold, unfocusedBorderColor = Color(0xFF51432D), focusedContainerColor = Panel, unfocusedContainerColor = Panel))
        Button(onClick = {
            val question = input.trim()
            val sentAudio = audioData
            val sentImage = imageData
            if ((question.isNotBlank() || sentImage != null || sentAudio != null) && !busy && !recording) {
                busy = true
                error = ""
                input = ""
                scope.launch {
                    try {
                        val payload = JSONArray()
                        history.forEach { item -> payload.put(JSONObject().put("role", if (item.role == "assistant" || item.role == "model") "assistant" else "user").put("text", item.text.ifBlank { "رسالة صوتية مرفقة" })) }
                        val prompt = question.ifBlank { if (sentAudio != null) "استمع إلى الرسالة الصوتية المرفقة وأجب عنها." else "حلّل الصورة المرفقة." }
                        val answer = api.chat(prompt, payload, sentImage, sentAudio)
                        val updated = history + ChatMessage("user", if (question.isBlank()) (if (sentAudio != null) "رسالة صوتية" else "صورة مرفقة") else question, sentAudio) + ChatMessage("assistant", answer)
                        history = updated
                        imageData = null
                        audioData = null
                        if (api.signedIn()) {
                            val save = JSONArray()
                            updated.forEach { item ->
                                val entry = JSONObject().put("role", item.role).put("text", item.text)
                                item.audioData?.let { entry.put("audio", it) }
                                save.put(entry)
                            }
                            api.saveChat(sessionId, save, question.ifBlank { "رسالة صوتية" }.take(35))
                            val list = api.sessions()
                            sessions = (0 until list.length()).map { val item = list.getJSONObject(it); item.optString("id") to item.optString("title", "محادثة") }
                        }
                    } catch (e: Exception) { error = e.message ?: "تعذر الاتصال بالمساعد"; input = question }
                    busy = false
                }
            }
        }, enabled = !busy && !recording && (input.isNotBlank() || imageData != null || audioData != null), colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink), modifier = Modifier.fillMaxWidth().padding(top = 7.dp)) {
            Text(if (busy) "جارٍ التفكير…" else "إرسال الرسالة")
        }
    }
}

@Composable
private fun AudioMessagePlayer(audioData: String) {
    val context = LocalContext.current
    var playing by remember(audioData) { mutableStateOf(false) }
    var player by remember(audioData) { mutableStateOf<MediaPlayer?>(null) }
    var playbackFile by remember(audioData) { mutableStateOf<java.io.File?>(null) }
    val latestPlayer = rememberUpdatedState(player)
    val latestFile = rememberUpdatedState(playbackFile)
    DisposableEffect(audioData) {
        onDispose {
            runCatching { latestPlayer.value?.release() }
            runCatching { latestFile.value?.delete() }
        }
    }
    OutlinedButton(onClick = {
        try {
            if (playing) {
                runCatching { player?.stop() }
                runCatching { player?.release() }
                runCatching { playbackFile?.delete() }
                player = null
                playbackFile = null
                playing = false
            } else {
                val bytes = Base64.decode(audioData.substringAfter(",", audioData), Base64.DEFAULT)
                val file = java.io.File(context.cacheDir, "aqari_play_${audioData.hashCode()}.m4a")
                file.writeBytes(bytes)
                val next = MediaPlayer()
                next.setDataSource(file.absolutePath)
                next.setOnCompletionListener {
                    playing = false
                    player = null
                    playbackFile = null
                    runCatching { next.release() }
                    runCatching { file.delete() }
                }
                next.prepare()
                next.start()
                player = next
                playbackFile = file
                playing = true
            }
        } catch (_: Exception) {
            runCatching { player?.release() }
            runCatching { playbackFile?.delete() }
            player = null
            playbackFile = null
            playing = false
        }
    }) { Text(if (playing) "إيقاف الصوت" else "▶ تشغيل الرسالة الصوتية", color = Gold, fontSize = 11.sp) }
}

@Composable
private fun AgenciesScreen(modifier:Modifier,api:AqariApi,scope:kotlinx.coroutines.CoroutineScope) {
    val context=LocalContext.current
    var data by remember{mutableStateOf(emptyList<JSONObject>())};var search by remember{mutableStateOf("")};var error by remember{mutableStateOf("")}
    LaunchedEffect(Unit){try{val a=api.agencies();data=(0 until a.length()).map{a.getJSONObject(it)}}catch(e:Exception){error=e.message?: "تعذر تحميل الدليل"}}
    ScreenColumn(modifier) {
        Text("دليل المكاتب العقارية",color=Gold,fontSize=21.sp,fontWeight=FontWeight.Bold)
        OutlinedTextField(search,{search=it},Modifier.fillMaxWidth().padding(vertical=12.dp),label={Text("ابحث باسم المكتب أو المنطقة")},singleLine=true)
        if(error.isNotBlank()) Text(error,color=Color(0xFFFF8A80))
        val filtered=data.filter{listOf("name","region","description","address","contact_person").any{key->it.optString(key).contains(search,true)}}
        Text("${filtered.size} مكتب",color=Muted,fontSize=11.sp)
        filtered.forEach { a ->
            val phone=a.optString("phone").trim()
            val whatsapp=(a.optString("whatsapp").ifBlank{phone}).filter{it.isDigit()}
            val details=listOf(
                a.optString("region").takeIf{it.isNotBlank()},
                a.optString("address").takeIf{it.isNotBlank()}?.let{"العنوان: $it"},
                a.optString("description").takeIf{it.isNotBlank()},
                a.optString("contact_person").takeIf{it.isNotBlank()}?.let{"المسؤول: $it"},
                a.optString("working_hours").takeIf{it.isNotBlank()}?.let{"الدوام: $it"},
                if(a.optBoolean("is_verified")) "✓ مكتب موثّق" else null
            ).filterNotNull().joinToString("\n")
            GoldCard(a.optString("name","مكتب عقاري"),details) {
                if(phone.isNotBlank()) context.startActivity(Intent(Intent.ACTION_DIAL,Uri.parse("tel:$phone")))
            }
            val buttons=mutableListOf<Pair<String,()->Unit>>()
            if(phone.isNotBlank()) buttons.add("اتصال" to {context.startActivity(Intent(Intent.ACTION_DIAL,Uri.parse("tel:$phone")))})
            if(whatsapp.isNotBlank()) buttons.add("واتساب" to {runCatching{context.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse("https://wa.me/$whatsapp")))}})
            val email=a.optString("email")
            if(email.isNotBlank()) buttons.add("بريد إلكتروني" to {context.startActivity(Intent(Intent.ACTION_SENDTO,Uri.parse("mailto:$email")))})
            val map=a.optString("map_url")
            if(map.isNotBlank()) buttons.add("الخريطة" to {context.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(map)))})
            val website=a.optString("website")
            if(website.isNotBlank()) buttons.add("الموقع" to {context.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(website)))})
            if(buttons.isNotEmpty()) Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                buttons.take(3).forEach { (label,action) -> OutlinedButton(onClick=action,modifier=Modifier.weight(1f)) { Text(label,color=Gold) } }
            }
        }
        if(data.isEmpty()&&error.isBlank()) Text("جارٍ تحميل الدليل أو لا توجد مكاتب منشورة.",color=Muted)
    }
}
@Composable
private fun RateScreen(modifier:Modifier,api:AqariApi,scope:kotlinx.coroutines.CoroutineScope) {
    var data by remember{mutableStateOf<JSONObject?>(null)}
    var error by remember{mutableStateOf("")}
    var usd by remember{mutableStateOf("")}
    var syp by remember{mutableStateOf("")}
    var refreshing by remember{mutableStateOf(false)}
    val market=data?.optJSONArray("marketRates")
    val cbs=data?.optJSONArray("cbsRates")
    fun rate(arr:JSONArray?):JSONObject? { if(arr==null)return null; for(i in 0 until arr.length()){val o=arr.optJSONObject(i);if(o?.optString("currency")=="USD")return o};return null }
    val marketUsd=rate(market);val cbsUsd=rate(cbs)
    val sell=marketUsd?.optDouble("sell",0.0)?.takeIf{it>0}?:cbsUsd?.optDouble("sell",0.0)?.takeIf{it>0}?:0.0
    fun money(v:Double)=String.format(java.util.Locale.US,"%,.0f",v)
    fun refresh(){if(!refreshing){refreshing=true;error="";scope.launch{try{data=api.rate()}catch(e:Exception){error=e.message?:"تعذر تحميل الأسعار"};refreshing=false}}}
    LaunchedEffect(Unit){refresh()}
    ScreenColumn(modifier) {
        Text("أسعار الصرف",color=Gold,fontSize=22.sp,fontWeight=FontWeight.Bold)
        Text("تحديث مباشر من LiraScope عبر خادم عقاري AI.",color=Muted,fontSize=12.sp)
        Button(onClick={refresh()},enabled=!refreshing,colors=ButtonDefaults.buttonColors(containerColor=Gold,contentColor=Ink),modifier=Modifier.fillMaxWidth().padding(top=10.dp)){Text(if(refreshing)"جارٍ التحديث…" else "↻ تحديث الأسعار")}
        if(error.isNotBlank())Text(error,color=Color(0xFFFF8A80))
        if(marketUsd!=null) {
            GoldCard("💵 سعر السوق","شراء الدولار: "+money(marketUsd.optDouble("buy"))+" ل.س\nمبيع الدولار: "+money(marketUsd.optDouble("sell"))+" ل.س"){}
        }
        if(cbsUsd!=null) {
            GoldCard("🏛️ المصرف المركزي","شراء الدولار: "+money(cbsUsd.optDouble("buy"))+" ل.س\nمبيع الدولار: "+money(cbsUsd.optDouble("sell"))+" ل.س"){}
        }
        if(data!=null&&marketUsd==null&&cbsUsd==null)Text("لم يرجع المصدر أسعار الدولار.",color=Muted)
        Text("حاسبة التحويل",color=Gold,fontWeight=FontWeight.Bold,fontSize=18.sp,modifier=Modifier.padding(top=18.dp))
        NumericField(usd,{usd=it},"المبلغ بالدولار")
        ResultCard("ما يعادله بالليرة السورية",if(sell>0&&(usd.toDoubleOrNull()?:-1.0)>=0)money((usd.toDoubleOrNull()?:0.0)*sell)+" ل.س" else "بانتظار سعر المبيع")
        NumericField(syp,{syp=it},"المبلغ بالليرة السورية")
        ResultCard("ما يعادله بالدولار",if(sell>0&&(syp.toDoubleOrNull()?:-1.0)>=0)"$"+String.format(java.util.Locale.US,"%,.2f",(syp.toDoubleOrNull()?:0.0)/sell) else "بانتظار سعر المبيع")
    }
}
@Composable
private fun GeneratorScreen(modifier:Modifier,api:AqariApi,scope:kotlinx.coroutines.CoroutineScope,isContract:Boolean) {
    val context=LocalContext.current
    var type by remember{mutableStateOf(if(isContract)"عقد بيع عقار" else "شقة سكنية")}
    var area by remember{mutableStateOf("")};var size by remember{mutableStateOf("")};var details by remember{mutableStateOf("")};var price by remember{mutableStateOf("")}
    var result by remember{mutableStateOf("")};var error by remember{mutableStateOf("")};var busy by remember{mutableStateOf(false)}
    ScreenColumn(modifier){
        Text(if(isContract)"مسودات العقود" else "مولّد الإعلانات العقارية",color=Gold,fontSize=21.sp,fontWeight=FontWeight.Bold)
        OutlinedTextField(type,{type=it},Modifier.fillMaxWidth().padding(top=12.dp),label={Text(if(isContract)"نوع العقد" else "نوع العقار")})
        if(isContract) {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                listOf("عقد إيجار عقار","عقد بيع عقار","اتفاق وعد بالبيع","عقد استثمار عقاري","اتفاق تسوية عقارية").forEach { option ->
                    FilterChip(selected=type==option,onClick={type=option},label={Text(option,fontSize=10.sp)},colors=FilterChipDefaults.filterChipColors(selectedContainerColor=Color(0xFF3B3020),selectedLabelColor=Gold))
                }
            }
        } else {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                listOf("شقة سكنية","منزل مستقل","محل تجاري","مكتب","أرض").forEach { option ->
                    FilterChip(selected=type==option,onClick={type=option},label={Text(option,fontSize=10.sp)},colors=FilterChipDefaults.filterChipColors(selectedContainerColor=Color(0xFF3B3020),selectedLabelColor=Gold))
                }
            }
        }
        OutlinedTextField(area,{area=it},Modifier.fillMaxWidth().padding(top=8.dp),label={Text("المدينة / المنطقة")})
        if(!isContract) OutlinedTextField(size,{size=it},Modifier.fillMaxWidth().padding(top=8.dp),label={Text("المساحة (مثال: 150 م²)")})
        OutlinedTextField(details,{details=it},Modifier.fillMaxWidth().padding(top=8.dp),label={Text(if(isContract)"التفاصيل والشروط المتفق عليها (اختياري)" else "الميزات والمواصفات")},minLines=4)
        if(!isContract)OutlinedTextField(price,{price=it},Modifier.fillMaxWidth().padding(top=8.dp),label={Text("السعر")})
        Button(onClick={if(!busy){busy=true;error="";scope.launch{try{result=if(isContract)api.contract(type,(if(area.isNotBlank())"المنطقة: $area\n" else "")+details) else api.generateAd(area,"نوع العقار: $type؛ "+(if(size.isNotBlank())"المساحة: $size؛ " else "")+details,price)}catch(e:Exception){error=e.message?: "تعذر إنشاء النص"};busy=false}}},enabled=!busy,modifier=Modifier.fillMaxWidth().padding(top=12.dp),colors=ButtonDefaults.buttonColors(containerColor=Gold,contentColor=Ink)){Text(if(busy)"جارٍ الإنشاء…" else "إنشاء")}
        if(error.isNotBlank())Text(error,color=Color(0xFFFF8A80),modifier=Modifier.padding(top=8.dp))
        if(result.isNotBlank()) {
            GoldCard(if(isContract)"مسودة أولية قابلة للمراجعة" else "الإعلان الناتج",result){}
            OutlinedButton(onClick={
                val clipboard=context.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                clipboard.setPrimaryClip(android.content.ClipData.newPlainText(if(isContract)"مسودة عقد" else "إعلان عقاري",result))
                error="تم نسخ النص إلى الحافظة"
            },modifier=Modifier.fillMaxWidth().padding(top=8.dp)) { Text("نسخ النص",color=Gold) }
        }
    }
}
@Composable
private fun ProfileScreen(modifier:Modifier,api:AqariApi,signedIn:Boolean,onOpenLogin:()->Unit,onSignOut:()->Unit,onAvatarChanged:(String?)->Unit,fontSize:Int,onFontSizeChange:(Int)->Unit) {
    val context=LocalContext.current
    val scope= rememberCoroutineScope()
    var avatarData by remember{mutableStateOf(api.avatar())}
    var newName by remember{mutableStateOf(api.name().orEmpty())}
    var currentPassword by remember{mutableStateOf("")}
    var error by remember{mutableStateOf("")}
    var busy by remember{mutableStateOf(false)}
    LaunchedEffect(signedIn) {
        if(signedIn) try {
            val remoteAvatar=api.syncAvatar()
            if(remoteAvatar!=null) { avatarData=remoteAvatar;onAvatarChanged(remoteAvatar) }
        } catch(e:Exception) { error=e.message ?: "تعذر مزامنة الصورة الشخصية." }
    }
    val avatarPicker=rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if(uri!=null) try {
            val bitmap=context.contentResolver.openInputStream(uri)?.use{BitmapFactory.decodeStream(it)}
            if(bitmap!=null) {
                val scaled=Bitmap.createScaledBitmap(bitmap,512,512,true)
                val out=java.io.ByteArrayOutputStream()
                scaled.compress(Bitmap.CompressFormat.JPEG,82,out)
                val encoded="data:image/jpeg;base64,"+Base64.encodeToString(out.toByteArray(),Base64.NO_WRAP)
                scope.launch {
                    busy=true;error=""
                    try { api.uploadAvatar(encoded);avatarData=encoded;onAvatarChanged(encoded);error="تم رفع الصورة وحفظها على حسابك." }
                    catch(e:Exception) { error=e.message ?: "تعذر رفع الصورة إلى الحساب." }
                    busy=false
                }
            }
        } catch(_:Exception) { error="تعذر تحميل الصورة؛ جرّب صورة ثانية." }
    }
    ScreenColumn(modifier) {
        Text("الملف الشخصي",color=Gold,fontSize=24.sp,fontWeight=FontWeight.Bold)
        if(!signedIn) {
            Card(Modifier.fillMaxWidth().padding(top=14.dp),shape=RoundedCornerShape(24.dp),colors=CardDefaults.cardColors(containerColor=Panel)) {
                Column(Modifier.fillMaxWidth().padding(22.dp),horizontalAlignment=Alignment.CenterHorizontally) {
                    Box(Modifier.size(82.dp).clip(RoundedCornerShape(50)).background(Color(0xFF29231A)),contentAlignment=Alignment.Center) { Text("⌂",color=Gold,fontSize=34.sp,fontWeight=FontWeight.Bold) }
                    Text("مساحتك الشخصية في عقاري AI",color=Color.White,fontSize=18.sp,fontWeight=FontWeight.Bold,modifier=Modifier.padding(top=14.dp))
                    Text("سجّل الدخول لإدارة بياناتك وتفضيلاتك والوصول إلى محادثاتك المحفوظة.",color=Muted,fontSize=12.sp,lineHeight=20.sp,modifier=Modifier.padding(top=6.dp))
                    Button(onClick=onOpenLogin,modifier=Modifier.fillMaxWidth().padding(top=16.dp),colors=ButtonDefaults.buttonColors(containerColor=Gold,contentColor=Ink)) { Text("تسجيل الدخول أو إنشاء حساب") }
                }
            }
        } else {
            Text("إدارة حسابك ومعلوماتك الشخصية",color=Muted,fontSize=12.sp,modifier=Modifier.padding(top=3.dp,bottom=14.dp))
            Card(Modifier.fillMaxWidth(),shape=RoundedCornerShape(24.dp),colors=CardDefaults.cardColors(containerColor=Panel)) {
                Column(Modifier.fillMaxWidth().padding(18.dp),horizontalAlignment=Alignment.CenterHorizontally) {
                    val avatarBytes=avatarData?.substringAfter(",")?.let{try{Base64.decode(it,Base64.DEFAULT)}catch(_:Exception){null}}
                    val avatarBitmap=avatarBytes?.let{BitmapFactory.decodeByteArray(it,0,it.size)}
                    Box(Modifier.size(94.dp).clip(RoundedCornerShape(50)).background(Color(0xFF29231A)),contentAlignment=Alignment.Center) {
                        if(avatarBitmap!=null) Image(avatarBitmap.asImageBitmap(),contentDescription="الصورة الشخصية",modifier=Modifier.fillMaxSize().clip(RoundedCornerShape(50)),contentScale=ContentScale.Crop)
                        else Text(api.name().orEmpty().firstOrNull()?.toString() ?: "م",color=Gold,fontSize=32.sp,fontWeight=FontWeight.Bold)
                    }
                    Text(api.name().orEmpty().ifBlank{"مستخدم عقاري AI"},color=Color.White,fontSize=20.sp,fontWeight=FontWeight.Bold,modifier=Modifier.padding(top=12.dp))
                    Text(api.phone().orEmpty(),color=Muted,fontSize=12.sp,modifier=Modifier.padding(top=3.dp))
                    OutlinedButton(onClick={avatarPicker.launch("image/*")},modifier=Modifier.padding(top=12.dp),colors=ButtonDefaults.outlinedButtonColors(contentColor=Gold)) { Text("تغيير الصورة الشخصية") }
                }
            }
            Text("معلومات الحساب",color=Gold,fontSize=15.sp,fontWeight=FontWeight.Bold,modifier=Modifier.padding(top=20.dp,bottom=8.dp))
            Card(Modifier.fillMaxWidth(),shape=RoundedCornerShape(18.dp),colors=CardDefaults.cardColors(containerColor=Panel)) {
                Column(Modifier.fillMaxWidth().padding(15.dp)) {
                    Text("الاسم الكامل",color=Muted,fontSize=11.sp)
                    OutlinedTextField(newName,{newName=it},Modifier.fillMaxWidth().padding(top=4.dp),singleLine=true,placeholder={Text("اسمك")})
                    Text("رقم الهاتف",color=Muted,fontSize=11.sp,modifier=Modifier.padding(top=12.dp))
                    Text(api.phone().orEmpty(),color=Color.White,fontSize=14.sp,modifier=Modifier.padding(top=5.dp))
                    OutlinedTextField(currentPassword,{currentPassword=it},Modifier.fillMaxWidth().padding(top=10.dp),label={Text("كلمة المرور الحالية لتأكيد التعديل")},visualTransformation=PasswordVisualTransformation(),singleLine=true)
                    Button(onClick={
                        if(!busy) { busy=true;error="";scope.launch {
                            try {
                                if(newName.trim().length<2) throw IllegalArgumentException("اكتب اسماً صحيحاً.")
                                if(currentPassword.isBlank()) throw IllegalArgumentException("أدخل كلمة المرور الحالية لتأكيد التعديل.")
                                api.updateName(currentPassword,newName.trim());newName=api.name().orEmpty();currentPassword="";error="تم تحديث بيانات الحساب بنجاح."
                            } catch(e:Exception) { error=e.message ?: "تعذر تحديث البيانات." }
                            busy=false
                        }}
                    },enabled=!busy,modifier=Modifier.fillMaxWidth().padding(top=10.dp),colors=ButtonDefaults.buttonColors(containerColor=Gold,contentColor=Ink)) { Text(if(busy) "جارٍ الحفظ…" else "حفظ التعديلات") }
                    if(error.isNotBlank()) Text(error,color=if(error.contains("بنجاح")) Gold else Color(0xFFFF8A80),fontSize=12.sp,modifier=Modifier.padding(top=8.dp))
                }
            }
            Text("تفضيلات التطبيق",color=Gold,fontSize=15.sp,fontWeight=FontWeight.Bold,modifier=Modifier.padding(top=20.dp,bottom=8.dp))
            Card(Modifier.fillMaxWidth(),shape=RoundedCornerShape(18.dp),colors=CardDefaults.cardColors(containerColor=Panel)) {
                Column(Modifier.fillMaxWidth().padding(15.dp)) {
                    Text("حجم الخط",color=Color.White,fontWeight=FontWeight.SemiBold)
                    Text("عدّل حجم النص بما يناسب شاشة جهازك.",color=Muted,fontSize=11.sp,modifier=Modifier.padding(top=3.dp))
                    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                        Text("12",color=Muted,fontSize=10.sp)
                        Slider(value=fontSize.toFloat(),onValueChange={onFontSizeChange(it.toInt())},valueRange=12f..34f,steps=21,modifier=Modifier.weight(1f),colors=SliderDefaults.colors(thumbColor=Gold,activeTrackColor=Gold))
                        Text("34",color=Muted,fontSize=10.sp)
                    }
                    Text("الحجم الحالي: " + fontSize + "px",color=Muted,fontSize=11.sp)
                    OutlinedButton(onClick={api.saveFontSize(fontSize)},modifier=Modifier.fillMaxWidth(),colors=ButtonDefaults.outlinedButtonColors(contentColor=Gold)) { Text("حفظ تفضيلات العرض") }
                }
            }
            OutlinedButton(onClick={api.signOut();onSignOut()},modifier=Modifier.fillMaxWidth().padding(top=20.dp),colors=ButtonDefaults.outlinedButtonColors(contentColor=Color(0xFFFF8A80))) { Text("تسجيل الخروج من الحساب") }
        }
    }
}
@Composable
private fun LoginScreen(modifier:Modifier,api:AqariApi,onSignedIn:()->Unit) {
    val scope= rememberCoroutineScope()
    var mode by remember{mutableStateOf("choose")}
    var phone by remember{mutableStateOf("")}
    var password by remember{mutableStateOf("")}
    var confirm by remember{mutableStateOf("")}
    var name by remember{mutableStateOf("")}
    var code by remember{mutableStateOf("")}
    var verificationId by remember{mutableStateOf("")}
    var error by remember{mutableStateOf("")}
    var busy by remember{mutableStateOf(false)}
    ScreenColumn(modifier) {
        Text("الدخول إلى حسابك",color=Gold,fontSize=24.sp,fontWeight=FontWeight.Bold)
        Text("أهلاً بك في عقاري AI",color=Muted,fontSize=12.sp,modifier=Modifier.padding(top=3.dp,bottom=16.dp))
        Card(Modifier.fillMaxWidth(),shape=RoundedCornerShape(24.dp),colors=CardDefaults.cardColors(containerColor=Panel)) {
            Column(Modifier.fillMaxWidth().padding(18.dp)) {
                if(mode=="choose") {
                    Text("كيف تحب نبدأ؟",color=Color.White,fontSize=19.sp,fontWeight=FontWeight.Bold)
                    Text("اختر الخدمة المطلوبة. الملف الشخصي قسم مستقل عن تسجيل الدخول.",color=Muted,fontSize=12.sp,lineHeight=19.sp,modifier=Modifier.padding(top=6.dp,bottom=16.dp))
                    Button(onClick={mode="login";error=""},modifier=Modifier.fillMaxWidth(),colors=ButtonDefaults.buttonColors(containerColor=Gold,contentColor=Ink)) { Text("تسجيل الدخول") }
                    OutlinedButton(onClick={mode="register";error=""},modifier=Modifier.fillMaxWidth().padding(top=8.dp),colors=ButtonDefaults.outlinedButtonColors(contentColor=Gold)) { Text("إنشاء حساب جديد") }
                } else {
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        TextButton(onClick={mode="choose";error=""}) { Text("رجوع",color=Gold) }
                        Spacer(Modifier.width(8.dp))
                        Text(if(mode=="login") "تسجيل الدخول" else if(mode=="register") "إنشاء حساب جديد" else "استعادة كلمة المرور",color=Color.White,fontSize=18.sp,fontWeight=FontWeight.Bold)
                    }
                    NumericField(phone,{phone=it},"رقم الهاتف")
                    if(mode=="register") NumericField(name,{name=it},"الاسم الكامل")
                    OutlinedTextField(password,{password=it},Modifier.fillMaxWidth().padding(vertical=5.dp),label={Text(if(mode=="login") "كلمة المرور" else "كلمة المرور الجديدة")},visualTransformation=PasswordVisualTransformation(),singleLine=true)
                    if(mode!="login") {
                        if(mode=="register") OutlinedTextField(confirm,{confirm=it},Modifier.fillMaxWidth().padding(vertical=5.dp),label={Text("تأكيد كلمة المرور")},visualTransformation=PasswordVisualTransformation(),singleLine=true)
                        Button(onClick={
                            if(!busy) { busy=true;error="";scope.launch {
                                try { verificationId=api.sendOtp(phone);error="تم إرسال رمز التحقق إلى هاتفك." }
                                catch(e:Exception) { error=e.message ?: "تعذر إرسال رمز التحقق." }
                                busy=false
                            }}
                        },enabled=!busy,modifier=Modifier.fillMaxWidth().padding(top=6.dp),colors=ButtonDefaults.buttonColors(containerColor=Panel,contentColor=Gold)) { Text("إرسال رمز التحقق") }
                        NumericField(code,{code=it},"رمز التحقق")
                    }
                    if(mode=="login") TextButton(onClick={mode="forgot";error=""}) { Text("نسيت كلمة المرور؟",color=Gold) }
                    if(error.isNotBlank()) Text(error,color=if(error.startsWith("تم إرسال")) Gold else Color(0xFFFF8A80),fontSize=12.sp,modifier=Modifier.padding(top=6.dp))
                    Button(onClick={
                        if(!busy) { busy=true;error="";scope.launch {
                            try {
                                when(mode) {
                                    "login" -> { api.login(phone,password);onSignedIn() }
                                    "register" -> {
                                        if(password.length<6||password!=confirm||name.trim().length<2) throw IllegalArgumentException("تحقق من الاسم وتطابق كلمتي المرور (6 أحرف على الأقل).")
                                        api.register(phone,verificationId,code,password,name.trim());onSignedIn()
                                    }
                                    else -> {
                                        if(password.length<6) throw IllegalArgumentException("كلمة المرور يجب أن تكون 6 أحرف على الأقل.")
                                        api.resetPassword(phone,verificationId,code,password);mode="login";password="";confirm="";code="";error="تم تغيير كلمة المرور. يمكنك تسجيل الدخول الآن."
                                    }
                                }
                            } catch(e:Exception) { error=e.message ?: "تعذر إتمام العملية." }
                            busy=false
                        }}
                    },enabled=!busy,modifier=Modifier.fillMaxWidth().padding(top=8.dp),colors=ButtonDefaults.buttonColors(containerColor=Gold,contentColor=Ink)) {
                        Text(if(busy) "جارٍ التنفيذ…" else when(mode) { "login" -> "تسجيل الدخول"; "register" -> "إنشاء الحساب"; else -> "تغيير كلمة المرور" })
                    }
                }
            }
        }
    }
}
@Composable
private fun ContactScreen(modifier:Modifier) {
    val context=LocalContext.current
    ScreenColumn(modifier){
        Text("تواصل معنا",color=Gold,fontSize=22.sp,fontWeight=FontWeight.Bold)
        Text("عندك استفسار أو اقتراح أو واجهتك مشكلة؟",color=Muted,fontSize=12.sp)
        Button(onClick={context.startActivity(Intent(Intent.ACTION_SENDTO,Uri.parse("mailto:aqariaisy@gmail.com")))},modifier=Modifier.fillMaxWidth().padding(top=14.dp),colors=ButtonDefaults.buttonColors(containerColor=Gold,contentColor=Ink)){Text("✉ مراسلة البريد الإلكتروني")}
        Button(onClick={context.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse("https://wa.me/963950509594")))},modifier=Modifier.fillMaxWidth().padding(top=8.dp),colors=ButtonDefaults.buttonColors(containerColor=Panel,contentColor=Gold)){Text("☏ واتساب الدعم")}
        Text("aqariaisy@gmail.com",color=Muted,modifier=Modifier.padding(top=12.dp))
        Text("+963950509594",color=Muted)
    }
}
@Composable
private fun MyAdsScreen(modifier:Modifier) {
    val context=LocalContext.current
    var details by remember{mutableStateOf("")}
    ScreenColumn(modifier) {
        Text("إعلاناتكم",color=Gold,fontSize=22.sp,fontWeight=FontWeight.Bold)
        Text("أرسل إعلانك لفريق عقاري AI عبر واتساب، سواء كان عن عقار أو متجر أو خدمة.",color=Muted,fontSize=12.sp)
        OutlinedTextField(details,{details=it},Modifier.fillMaxWidth().padding(top=14.dp),label={Text("تفاصيل الإعلان")},minLines=6)
        Button(onClick={
            val url="https://wa.me/963950509594?text="+Uri.encode("مرحباً، أود إرسال الإعلان التالي إلى عقاري AI:\n\n"+details)
            context.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(url)))
        },enabled=details.trim().isNotEmpty(),modifier=Modifier.fillMaxWidth().padding(top=12.dp),colors=ButtonDefaults.buttonColors(containerColor=Gold,contentColor=Ink)){Text("إرسال الإعلان عبر واتساب")}
    }
}
@Composable
private fun GenericScreen(modifier:Modifier,id:String,onOpen:(String)->Unit) {
    val page=pages.firstOrNull{it.id==id}
    ScreenColumn(modifier){
        Text(page?.title ?: "عقاري AI",color=Gold,fontSize=22.sp,fontWeight=FontWeight.Bold)
        Text("واجهة أندرويد أصلية لهذه الأداة. يجري نقل وظائفها وتفاصيلها من المنصة الحالية مع الحفاظ على نفس الهوية.",color=Muted,fontSize=12.sp,lineHeight=20.sp)
        when(id){
            "legaltools"->{GoldCard("مقارنة العقود والبنود","أداة المقارنة القانونية."){onOpen("compare")};GoldCard("قائمة الفحص","قائمة مراجعة العقار."){onOpen("checklist")};GoldCard("مسودات العقود","أنشئ مسودة عقد."){onOpen("contract")}}
            "tools"->{pages.filter{it.group=="الأدوات"&&it.id!="tools"}.forEach{GoldCard(it.title,"افتح الأداة."){onOpen(it.id)}}}
            else->{GoldCard(page?.title ?: "الأداة","سيتم استكمال الوظيفة الأصلية لهذه الصفحة في مراحل النقل التالية."){}}
        }
    }
}
@Composable
private fun NumericField(value:String,onValueChange:(String)->Unit,label:String) {
    OutlinedTextField(value,onValueChange,Modifier.fillMaxWidth().padding(vertical=5.dp),label={Text(label)},singleLine=true)
}
@Composable
private fun ResultCard(title:String,value:String) { if(value.isNotBlank()) GoldCard(title,value){} }
@Composable
private fun CladdingScreen(modifier:Modifier) {
    var area by remember{mutableStateOf("")}
    var base by remember{mutableStateOf("100")}
    var level by remember{mutableStateOf("1.0")}
    val total=(area.toDoubleOrNull()?:0.0)*(base.toDoubleOrNull()?:0.0)*(level.toDoubleOrNull()?:1.0)
    ScreenColumn(modifier) {
        Text("حاسبة الإكساء التفصيلية",color=Gold,fontSize=22.sp,fontWeight=FontWeight.Bold)
        Text("تقدير أولي حسب المساحة ومستوى التشطيب. عدّل تكلفة المتر وفق أسعار السوق.",color=Muted,fontSize=12.sp)
        NumericField(area,{area=it},"المساحة بالمتر المربع")
        NumericField(base,{base=it},"تكلفة المتر الأساسية بالدولار")
        Text("مستوى الإكساء",color=Muted,modifier=Modifier.padding(top=8.dp))
        listOf("اقتصادي" to "1.0","متوسط" to "1.5","جيد" to "2.2","ممتاز" to "3.0").forEach { (label,value) ->
            Row(verticalAlignment=Alignment.CenterVertically) {
                RadioButton(selected=level==value,onClick={level=value},colors=RadioButtonDefaults.colors(selectedColor=Gold))
                Text(label,color=Color.White)
            }
        }
        ResultCard("التكلفة التقديرية",if((area.toDoubleOrNull()?:0.0)>0&&(base.toDoubleOrNull()?:0.0)>0) "تكلفة المتر التقديرية: "+String.format(java.util.Locale.US,"%,.0f $",(base.toDoubleOrNull()?:0.0)*(level.toDoubleOrNull()?:1.0))+" — الإجمالي: "+String.format(java.util.Locale.US,"%,.0f $",total) else "أدخل مساحة وتكلفة صحيحتين.")
    }
}
@Composable
private fun SharesScreen(modifier:Modifier) {
    var totalArea by remember{mutableStateOf("")}
    var totalShares by remember{mutableStateOf("")}
    var entered by remember{mutableStateOf("")}
    var mode by remember{mutableStateOf("area")}
    val a=totalArea.toDoubleOrNull()?:0.0
    val s=totalShares.toDoubleOrNull()?:0.0
    val v=entered.toDoubleOrNull()?:0.0
    val one=if(s>0)a/s else 0.0
    val result=if(a>0&&s>0&&v>0) "مساحة السهم الواحد: "+String.format(java.util.Locale.US,"%.2f",one)+" م² — النتيجة: "+(if(mode=="area")String.format(java.util.Locale.US,"%.4f",v/one)+" سهم" else String.format(java.util.Locale.US,"%.2f",v*one)+" م²")+" — النسبة: "+String.format(java.util.Locale.US,"%.2f",((if(mode=="area")v else v*one)/a*100))+"%" else ""
    ScreenColumn(modifier) {
        Text("حاسبة الأسهم العقارية",color=Gold,fontSize=22.sp,fontWeight=FontWeight.Bold)
        NumericField(totalArea,{totalArea=it},"المساحة الإجمالية بالمتر")
        NumericField(totalShares,{totalShares=it},"عدد الأسهم الإجمالي")
        NumericField(entered,{entered=it},"أدخل المساحة أو عدد الأسهم")
        Row(verticalAlignment=Alignment.CenterVertically) {
            RadioButton(selected=mode=="area",onClick={mode="area"},colors=RadioButtonDefaults.colors(selectedColor=Gold));Text("تحويل مساحة إلى أسهم",color=Color.White)
        }
        Row(verticalAlignment=Alignment.CenterVertically) {
            RadioButton(selected=mode=="shares",onClick={mode="shares"},colors=RadioButtonDefaults.colors(selectedColor=Gold));Text("تحويل أسهم إلى مساحة",color=Color.White)
        }
        ResultCard("النتيجة",result.ifBlank{"تحقق من القيم المدخلة."})
    }
}
@Composable
private fun CostCalculatorScreen(modifier:Modifier) {
    var area by remember{mutableStateOf("")}
    var cost by remember{mutableStateOf("")}
    var extras by remember{mutableStateOf("0")}
    val base=(area.toDoubleOrNull()?:0.0)*(cost.toDoubleOrNull()?:0.0)
    val total=base*(1+(extras.toDoubleOrNull()?:0.0)/100.0)
    ScreenColumn(modifier) {
        Text("حاسبة التكاليف العقارية",color=Gold,fontSize=22.sp,fontWeight=FontWeight.Bold)
        Text("احسب التكلفة الإجمالية التقديرية بناءً على المساحة وتكلفة المتر والمصاريف الإضافية.",color=Muted,fontSize=12.sp)
        NumericField(area,{area=it},"المساحة بالمتر المربع")
        NumericField(cost,{cost=it},"تكلفة المتر الواحد")
        NumericField(extras,{extras=it},"مصاريف إضافية")
        ResultCard("التكلفة الأساسية",if(base>0)String.format(java.util.Locale.US,"%,.0f $",base) else "أدخل مساحة وتكلفة صحيحتين.")
        if(base>0) ResultCard("الاحتياط ("+(extras.toDoubleOrNull()?:0.0)+"%)",String.format(java.util.Locale.US,"%,.0f $",total-base))
        if(base>0) ResultCard("الإجمالي التقديري",String.format(java.util.Locale.US,"%,.0f $",total))
    }
}
@Composable
private fun ChecklistScreen(modifier:Modifier) {
    val checklistItems=listOf("مطابقة هوية المالك وصفته القانونية","الاطلاع على سند الملكية والطابو والقيود","التحقق من الرهون والحجوزات والإشارات","التأكد من المساحة والحدود والوصف","فحص سلامة البناء والرطوبة والتمديدات","مراجعة فواتير الخدمات والالتزامات","توثيق السعر وطريقة الدفع والتسليم","مراجعة العقد مع محامٍ مختص")
    var checked by remember{mutableStateOf(checklistItems.map{false})}
    val count=checked.count{it}
    ScreenColumn(modifier) {
        Text("قائمة فحص العقار",color=Gold,fontSize=22.sp,fontWeight=FontWeight.Bold)
        Text("علّم على النقاط التي تحققت منها قبل الشراء أو الاستئجار.",color=Muted,fontSize=12.sp)
        LinearProgressIndicator(progress={count.toFloat()/checklistItems.size},modifier=Modifier.fillMaxWidth().padding(vertical=12.dp),color=Gold,trackColor=Panel)
        Text(count.toString()+" من "+checklistItems.size+" نقاط مكتملة",color=Gold,fontSize=12.sp)
        checklistItems.forEachIndexed { index,item ->
            Row(Modifier.fillMaxWidth().clickable{checked=checked.toMutableList().also{it[index]=!it[index]} }.padding(vertical=7.dp),verticalAlignment=Alignment.CenterVertically) {
                Checkbox(checked=checked[index],onCheckedChange={v->checked=checked.toMutableList().also{it[index]=v}},colors=CheckboxDefaults.colors(checkedColor=Gold))
                Text(item,color=Color.White,fontSize=13.sp)
            }
            HorizontalDivider(color=Color(0xFF34383B))
        }
        Text("هذه القائمة للتذكير ولا تغني عن تدقيق المستندات لدى الجهات المختصة.",color=Muted,fontSize=11.sp,modifier=Modifier.padding(top=14.dp))
    }
}
@Composable
private fun CompareScreen(modifier:Modifier) {
    var nameA by remember{mutableStateOf("العقار الأول")}
    var areaA by remember{mutableStateOf("")}
    var priceA by remember{mutableStateOf("")}
    var nameB by remember{mutableStateOf("العقار الثاني")}
    var areaB by remember{mutableStateOf("")}
    var priceB by remember{mutableStateOf("")}
    val aArea=areaA.toDoubleOrNull()?:0.0
    val bArea=areaB.toDoubleOrNull()?:0.0
    val aPrice=priceA.toDoubleOrNull()?:0.0
    val bPrice=priceB.toDoubleOrNull()?:0.0
    val unitA=if(aArea>0)aPrice/aArea else 0.0
    val unitB=if(bArea>0)bPrice/bArea else 0.0
    ScreenColumn(modifier) {
        Text("مقارنة العقارات",color=Gold,fontSize=22.sp,fontWeight=FontWeight.Bold)
        Text("أدخل بيانات عقارين لمعرفة الفرق والسعر التقريبي للمتر.",color=Muted,fontSize=12.sp)
        NumericField(nameA,{nameA=it},"اسم العقار الأول")
        NumericField(priceA,{priceA=it},"سعر العقار الأول")
        NumericField(areaA,{areaA=it},"مساحة العقار الأول")
        HorizontalDivider(color=Color(0xFF34383B),modifier=Modifier.padding(vertical=12.dp))
        NumericField(nameB,{nameB=it},"اسم العقار الثاني")
        NumericField(priceB,{priceB=it},"سعر العقار الثاني")
        NumericField(areaB,{areaB=it},"مساحة العقار الثاني")
        if(aArea>0&&bArea>0&&aPrice>0&&bPrice>0) {
            ResultCard(nameA,String.format(java.util.Locale.US,"%,.0f $ / م²",unitA))
            ResultCard(nameB,String.format(java.util.Locale.US,"%,.0f $ / م²",unitB))
            val best=if(unitA<unitB)nameA else if(unitB<unitA)nameB else "متساويان"
            ResultCard("المقارنة","الأقل قيمة لكل متر: "+best+". لا تعتمد على السعر وحده؛ قارن الموقع والحالة القانونية وجودة البناء أيضاً.")
        }
    }
}
private fun createConceptImage():Bitmap {
    val bitmap=Bitmap.createBitmap(1400,760,Bitmap.Config.ARGB_8888)
    val canvas=Canvas(bitmap)
    val paint=Paint(Paint.ANTI_ALIAS_FLAG)
    paint.shader=LinearGradient(0f,0f,0f,760f,android.graphics.Color.rgb(24,35,49),android.graphics.Color.rgb(224,185,130),Shader.TileMode.CLAMP)
    canvas.drawRect(0f,0f,1400f,760f,paint)
    paint.shader=null
    paint.color=0xFF333B40.toInt()
    for(i in 0..12){val x=i*118-20;val h=100+(i*47%130);canvas.drawRect(x.toFloat(),(430-h).toFloat(),(x+82).toFloat(),430f,paint)}
    paint.color=0xFF252A2C.toInt();canvas.drawRect(265f,300f,1055f,650f,paint)
    paint.color=0xFFD7C6AA.toInt()
    val roof=android.graphics.Path().apply{moveTo(220f,315f);lineTo(650f,105f);lineTo(1100f,315f);close()}
    canvas.drawPath(roof,paint)
    paint.color=0xFF343D42.toInt();canvas.drawRect(355f,365f,575f,545f,paint);canvas.drawRect(635f,365f,855f,545f,paint)
    paint.color=0xFF8DA2A6.toInt();canvas.drawRect(365f,375f,565f,535f,paint);canvas.drawRect(645f,375f,845f,535f,paint)
    paint.color=0xFF263A30.toInt();canvas.drawRect(0f,658f,1400f,760f,paint)
    return bitmap
}
@Composable
private fun PropertyCardScreen(modifier:Modifier) {
    val context=LocalContext.current
    var title by remember{mutableStateOf("")}
    var area by remember{mutableStateOf("")}
    var price by remember{mutableStateOf("")}
    var size by remember{mutableStateOf("")}
    var rooms by remember{mutableStateOf("")}
    var phone by remember{mutableStateOf("")}
    var description by remember{mutableStateOf("")}
    var photo by remember{mutableStateOf<Bitmap?>(null)}
    var exportBitmap by remember{mutableStateOf<Bitmap?>(null)}
    var status by remember{mutableStateOf("")}
    val photoPicker=rememberLauncherForActivityResult(ActivityResultContracts.GetContent()){uri->
        if(uri!=null) {
            try { photo=context.contentResolver.openInputStream(uri)?.use{BitmapFactory.decodeStream(it)} }
            catch(_:Exception){status="تعذر فتح الصورة"}
        }
    }
    val savePicker=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/png")){uri->
        val bitmap=exportBitmap
        if(uri!=null&&bitmap!=null) {
            try {
                context.contentResolver.openOutputStream(uri)?.use{bitmap.compress(Bitmap.CompressFormat.PNG,100,it)}
                status="تم حفظ بطاقة العقار كصورة PNG"
            } catch(e:Exception){status=e.message?:"تعذر حفظ الصورة"}
        }
        exportBitmap=null
    }
    fun createCard():Bitmap {
        val bitmap=Bitmap.createBitmap(1200,1050,Bitmap.Config.ARGB_8888)
        val canvas=Canvas(bitmap)
        val paint=Paint(Paint.ANTI_ALIAS_FLAG)
        paint.shader=LinearGradient(0f,0f,1200f,440f,android.graphics.Color.rgb(64,54,37),android.graphics.Color.rgb(23,25,27),Shader.TileMode.CLAMP)
        canvas.drawRect(0f,0f,1200f,1050f,paint)
        paint.shader=null
        photo?.let{p->
            canvas.drawBitmap(p,android.graphics.Rect(0,0,p.width,p.height),android.graphics.Rect(0,0,1200,440),paint)
            paint.color=0x55080A0C
            canvas.drawRect(0f,0f,1200f,440f,paint)
        }
        paint.textAlign=Paint.Align.RIGHT
        paint.typeface=Typeface.create("sans-serif",Typeface.BOLD)
        paint.color=android.graphics.Color.rgb(240,212,155);paint.textSize=34f
        canvas.drawText("عقاري AI · فرصة عقارية",1146f,500f,paint)
        paint.color=android.graphics.Color.WHITE;paint.textSize=52f
        canvas.drawText(title.ifBlank{"عنوان العقار"},1146f,585f,paint)
        paint.typeface=Typeface.create("sans-serif",Typeface.NORMAL);paint.color=0xFFB9BBC0.toInt();paint.textSize=32f
        canvas.drawText(area.ifBlank{"المدينة والمنطقة"},1146f,645f,paint)
        paint.typeface=Typeface.create("sans-serif",Typeface.BOLD);paint.color=android.graphics.Color.rgb(240,212,155);paint.textSize=44f
        canvas.drawText(price.ifBlank{"السعر"},1146f,725f,paint)
        paint.typeface=Typeface.create("sans-serif",Typeface.NORMAL);paint.color=0xFFD5D1C8.toInt();paint.textSize=28f
        canvas.drawText("المساحة: "+size.ifBlank{"—"}+" م²   •   الغرف: "+rooms.ifBlank{"—"},1146f,790f,paint)
        paint.color=0xFFB9BBC0.toInt();paint.textSize=25f
        canvas.drawText(description.take(65).ifBlank{"وصف العقار"},1146f,860f,paint)
        canvas.drawText("للتواصل: "+phone.ifBlank{"—"},1146f,1030f,paint)
        return bitmap
    }
    ScreenColumn(modifier) {
        Text("مصمّم بطاقة العقار",color=Gold,fontSize=22.sp,fontWeight=FontWeight.Bold)
        Text("أدخل بيانات العقار وشاهد معاينة فورية للبطاقة.",color=Muted,fontSize=12.sp)
        NumericField(title,{title=it},"عنوان العقار")
        NumericField(area,{area=it},"المنطقة")
        NumericField(price,{price=it},"السعر")
        NumericField(size,{size=it},"المساحة (م²)")
        NumericField(rooms,{rooms=it},"عدد الغرف")
        NumericField(phone,{phone=it},"رقم التواصل / المكتب")
        OutlinedTextField(description,{description=it},Modifier.fillMaxWidth().padding(vertical=5.dp),label={Text("وصف مختصر")},minLines=3)
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            Button(onClick={photoPicker.launch("image/*")},modifier=Modifier.weight(1f),colors=ButtonDefaults.buttonColors(containerColor=Panel,contentColor=Gold)){Text("اختيار صورة")}
            Button(onClick={photo=createConceptImage();status="تم إنشاء صورة تصورية محلية"},modifier=Modifier.weight(1f),colors=ButtonDefaults.buttonColors(containerColor=Panel,contentColor=Gold)){Text("صورة تصورية")}
        }
        Card(colors=CardDefaults.cardColors(containerColor=Panel),border=androidx.compose.foundation.BorderStroke(1.dp,Gold),modifier=Modifier.fillMaxWidth().padding(top=12.dp)) {
            Column(Modifier.fillMaxWidth()) {
                if(photo!=null) Image(photo!!.asImageBitmap(),contentDescription="صورة العقار",modifier=Modifier.fillMaxWidth().height(180.dp),contentScale=ContentScale.Crop)
                Column(Modifier.fillMaxWidth().padding(18.dp)) {
                    Text("عقاري AI · فرصة عقارية",color=Gold,fontSize=11.sp)
                    Text(title.ifBlank{"عنوان العقار"},color=Color.White,fontSize=20.sp,fontWeight=FontWeight.Bold,modifier=Modifier.padding(top=8.dp))
                    Text(area.ifBlank{"المدينة والمنطقة"},color=Muted)
                    Text(price.ifBlank{"السعر"},color=Gold,fontSize=18.sp,fontWeight=FontWeight.Bold,modifier=Modifier.padding(top=10.dp))
                    Text("المساحة: "+size.ifBlank{"—"}+" م²   •   الغرف: "+rooms.ifBlank{"—"},color=Muted,fontSize=12.sp)
                    Text(description.ifBlank{"وصف العقار"},color=Color.White,fontSize=12.sp,modifier=Modifier.padding(top=10.dp))
                    Text("للتواصل: "+phone.ifBlank{"—"},color=Gold,fontSize=12.sp,modifier=Modifier.padding(top=12.dp))
                }
            }
        }
        Button(onClick={exportBitmap=createCard();savePicker.launch("aqari-property-card.png")},modifier=Modifier.fillMaxWidth().padding(top=12.dp),colors=ButtonDefaults.buttonColors(containerColor=Gold,contentColor=Ink)){Text("تنزيل البطاقة كصورة PNG")}
        if(status.isNotBlank())Text(status,color=Gold,fontSize=12.sp)
    }
}
