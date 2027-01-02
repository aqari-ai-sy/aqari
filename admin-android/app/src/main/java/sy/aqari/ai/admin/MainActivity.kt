package sy.aqari.ai.admin

import android.os.Bundle
import android.Manifest
import android.content.pm.PackageManager
import android.media.MediaRecorder
import android.media.MediaPlayer
import java.io.File
import android.content.Intent
import android.net.Uri
import android.graphics.BitmapFactory
import android.util.Base64
import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.runtime.DisposableEffect
import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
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

private val Gold = Color(0xFFD7AD62)
private val GoldDark = Color(0xFF302719)
private val Bg = Color(0xFF0B0C0E)
private val Panel = Color(0xFF131518)
private val Panel2 = Color(0xFF191C20)
private val Muted = Color(0xFF9A9DA3)
private val Green = Color(0xFF65C99A)
private val Red = Color(0xFFE47C7C)
private val Blue = Color(0xFF83B8F2)
private const val API = "https://aqari-backend-b6sk.onrender.com"

private data class Section(
    val id: String, val title: String, val endpoint: String, val responseKey: String,
    val description: String, val editable: Boolean = false, val icon: androidx.compose.ui.graphics.vector.ImageVector = Icons.Default.Dashboard
)

private val sections = listOf(
    Section("stats","نظرة عامة","/api/admin/stats","stats","ملخص سريع لأرقام المنصة وأهم أقسام الإدارة",false,Icons.Default.Dashboard),
    Section("ads","إعلانات الصفحة الرئيسية","/api/admin/ads","ads","إضافة الإعلانات وتعديلها وإيقافها أو حذفها",true,Icons.Default.Campaign),
    Section("popups","النوافذ المنبثقة","/api/admin/popups","popups","إدارة محتوى النوافذ ومواعيد ظهورها",true,Icons.Default.OpenInNew),
    Section("banner","الشريط المتحرك","/api/admin/banner","banner","تعديل النص والألوان وسرعة العرض",true,Icons.Default.ViewCarousel),
    Section("offices","دليل المكاتب العقارية","/api/admin/agencies","agencies","إدارة بيانات المكاتب وظهورها",true,Icons.Default.Business),
    Section("market","إعلانات السوق العقاري","/api/admin/market/properties?status=all","properties","مراجعة العقارات وحالات النشر",true,Icons.Default.HomeWork),
    Section("reverseRequests","طلبات المنافسة والعروض","/api/admin/reverse-requests","requests","متابعة طلبات المشترين وعروض المكاتب",true,Icons.Default.Handshake),
    Section("users","المستخدمون والحسابات","/api/admin/users","users","البحث عن الحسابات وإدارة حالتها",true,Icons.Default.People),
    Section("duplicateAccounts","الحسابات المكررة","/api/admin/duplicate-accounts","devices","اعرض الحسابات المرتبطة بالجهاز أو الشبكة، ثم أرسل تحذيراً أو طبّق الحظر",true,Icons.Default.ContentCopy),
    Section("businessAccounts","الحسابات التجارية","/api/admin/business-accounts","accounts","إدارة الاشتراكات وأكواد التفعيل",true,Icons.Default.Store),
    Section("complaints","الشكاوى والمقترحات","/api/admin/complaints","complaints","متابعة الرسائل والرد عليها",true,Icons.Default.ReportProblem),
    Section("notifications","مركز الإشعارات","/api/admin/notifications","recent","إرسال الإشعارات ومراجعة سجلها",true,Icons.Default.Notifications),
    Section("features","التحكم بالخدمات","/api/admin/features","features","تشغيل الخدمات أو إيقافها",true,Icons.Default.Tune),
    Section("extras","الإضافات والتأثيرات","/api/admin/app-effects","appEffects","إعدادات الموسيقى والتأثيرات",true,Icons.Default.AutoAwesome),
    Section("claddingPrices","أسعار الإكساء","/api/admin/cladding-prices","prices","تحديث أسعار الإكساء بالليرة الجديدة",true,Icons.Default.Construction),
    Section("maintenance","وضع الصيانة","/api/admin/maintenance","maintenance","تشغيل الصيانة وتعديل رسالتها",true,Icons.Default.Build),
    Section("referrals","الإحالات والانتشار","/api/admin/referrals","referrals","إحصاءات الإحالات والزيارات",false,Icons.Default.Share),
    Section("ai","نشاط المساعد الذكي","/api/admin/ai-activity","activities","مراجعة النشاط والتنبيهات",true,Icons.Default.Psychology),
    Section("audit","سجل العمليات","/api/admin/audit","logs","مراجعة الإجراءات الإدارية",false,Icons.Default.History),
    Section("releases","تحديثات التطبيق","/api/admin/releases","releases","إدارة الإصدارات وإشعارات التحديث",true,Icons.Default.SystemUpdate),
    Section("supportChat","محادثات الدعم","/api/admin/support-chats?status=all","threads","صندوق الوارد والمحادثات مع المستخدمين",true,Icons.Default.Chat),
    Section("contactLeads","سجل العملاء المحتملين","/api/admin/contact-leads","leads","متابعة العملاء وطلبات التواصل",true,Icons.Default.PersonSearch),
    Section("exchangeRateNotifications","إشعارات سعر الصرف","/api/admin/exchange-rate-notifications","notifications","جدولة وإدارة إشعارات سعر الصرف",true,Icons.Default.CurrencyExchange),
    Section("accountDowngradeRequests","طلبات تحويل الحسابات","/api/admin/account-downgrade-requests","requests","مراجعة طلبات تحويل الحساب التجاري إلى شخصي",true,Icons.Default.ManageAccounts),
    Section("coBroking","إدارة شبكة التحالفات","/api/admin/co-broking","coBroking","إدارة الشراكات العقارية بين المكاتب",true,Icons.Default.Handshake),
    Section("employees","إدارة الموظفين","/api/admin/employees","employees","إنشاء حسابات الموظفين وإدارة صلاحيات أقسام الإدارة",true,Icons.Default.Badge)
)

private val sectionGroups = listOf(
    "الرئيسية" to listOf("stats"),
    "المحتوى والإعلانات" to listOf("ads","popups","banner","offices","market","reverseRequests"),
    "المستخدمون والحسابات" to listOf("users","duplicateAccounts","businessAccounts"),
    "التواصل والإشعارات" to listOf("complaints","notifications"),
    "الإعدادات والتحكم" to listOf("features","extras","claddingPrices","maintenance"),
    "التقارير والسجلات" to listOf("referrals","ai","audit","releases"),
    "الدعم والإدارة المتقدمة" to listOf("supportChat","contactLeads","exchangeRateNotifications","accountDowngradeRequests","coBroking","employees")
)

private class AdminApi {
    private val client = OkHttpClient.Builder().connectTimeout(25,TimeUnit.SECONDS).readTimeout(60,TimeUnit.SECONDS).writeTimeout(60,TimeUnit.SECONDS).build()
    suspend fun requestBytes(path:String,token:String):ByteArray = withContext(Dispatchers.IO) {
        val request=Request.Builder().url(API+path).header("Authorization","Bearer "+token).get().build()
        client.newCall(request).execute().use { response ->
            if(!response.isSuccessful) throw IllegalStateException("فشل تحميل المرفق ("+response.code+")")
            response.body?.bytes() ?: ByteArray(0)
        }
    }
    suspend fun request(path:String, token:String, method:String="GET", body:JSONObject?=null):JSONObject = withContext(Dispatchers.IO) {
        val builder = Request.Builder().url(API + path).header("Accept","application/json")
        if (token.isNotBlank()) builder.header("Authorization","Bearer " + token)
        when(method) {
            "POST" -> builder.post((body ?: JSONObject()).toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            "PUT" -> builder.put((body ?: JSONObject()).toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            "DELETE" -> builder.delete()
            else -> builder.get()
        }
        client.newCall(builder.build()).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            val json = try { JSONObject(raw) } catch (_:Exception) { JSONObject().put("message",raw) }
            if (!response.isSuccessful) throw IllegalStateException(json.optString("error","فشل الطلب (" + response.code + ")"))
            json
        }
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState:Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("aqari_admin_session",MODE_PRIVATE)
        setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            MaterialTheme(colorScheme=darkColorScheme(primary=Gold,secondary=Color(0xFFF0D49B),background=Bg,surface=Panel,surfaceVariant=Panel2,onPrimary=Bg,onBackground=Color(0xFFF4F0E8),onSurface=Color(0xFFF4F0E8),outline=Color(0xFF292D32))) {
                AdminApp(
                    initialToken = prefs.getString("token","").orEmpty(),
                    initialRememberMe = prefs.getBoolean("remember_admin_session", true)
                ) { token, remember ->
                    prefs.edit()
                        .putString("token", if (remember) token else "")
                        .putBoolean("remember_admin_session", remember)
                        .apply()
                }
            }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AdminApp(initialToken:String, initialRememberMe:Boolean, saveToken:(String,Boolean)->Unit) {
    val context = LocalContext.current
    var token by remember { mutableStateOf(initialToken) }
    var admin by remember { mutableStateOf(JSONObject()) }
    var rememberMe by remember { mutableStateOf(initialRememberMe) }
    var section by remember { mutableStateOf(sections.first()) }
    var refresh by remember { mutableIntStateOf(0) }
    var drawer by remember { mutableStateOf(false) }
    var showAdminBell by remember { mutableStateOf(false) }
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    LaunchedEffect(drawer) { if (drawer) drawerState.open() else drawerState.close() }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var loginError by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val api = remember { AdminApi() }
    val scope = rememberCoroutineScope()
    val visibleSections= remember(admin,token) {
        if(token.isBlank() || !admin.optBoolean("isEmployee")) sections
        else sections.filter { it.id!="employees" && (admin.optJSONObject("permissions")?.optJSONObject(it.id)?.optBoolean("view",false) ?: false) }
    }
    LaunchedEffect(token) {
        if(token.isNotBlank()) {
            try { admin=api.request("/api/admin/me",token).optJSONObject("admin") ?: JSONObject() }
            catch(e:Exception) { token="";admin=JSONObject();saveToken("",rememberMe) }
        } else admin=JSONObject()
    }
    LaunchedEffect(visibleSections) {
        if(visibleSections.isNotEmpty() && visibleSections.none { it.id==section.id }) section=visibleSections.first()
    }

    if (token.isBlank()) {
        LoginPage(username,password,loginError,busy,rememberMe,{rememberMe=it},{username=it},{password=it}) {
            busy=true; loginError=""
            scope.launch {
                try {
                    val result=api.request("/api/admin/login","", "POST",JSONObject().put("username",username.trim()).put("password",password))
                    val newToken=result.optString("token")
                    if(newToken.isBlank()) throw IllegalStateException("لم يصل رمز الدخول من الخادم")
                    token=newToken
                    admin=result.optJSONObject("admin") ?: api.request("/api/admin/me",newToken).optJSONObject("admin") ?: JSONObject()
                    saveToken(newToken,rememberMe); password=""
                } catch(e:Exception) { loginError=e.message ?: "تعذر تسجيل الدخول" }
                finally { busy=false }
            }
        }
    } else {
        ModalNavigationDrawer(
            drawerState=drawerState,
            drawerContent={
                ModalDrawerSheet(modifier=Modifier.width(320.dp),drawerContainerColor=Panel) {
                    Column(Modifier.padding(20.dp)) {
                        Row(verticalAlignment=Alignment.CenterVertically) {
                            Surface(color=GoldDark,shape=RoundedCornerShape(14.dp),modifier=Modifier.size(48.dp)) {
                                Box(contentAlignment=Alignment.Center) { Icon(Icons.Default.HomeWork,null,tint=Gold,modifier=Modifier.size(28.dp)) }
                            }
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text("عقاري AI",color=Gold,fontSize=23.sp,fontWeight=FontWeight.Bold)
                                Text("لوحة الإدارة",color=Muted,fontSize=12.sp)
                            }
                        }
                        Spacer(Modifier.height(16.dp))
                        Text("إدارة كاملة مرتبطة بالموقع والخادم",color=Muted,fontSize=12.sp)
                        Spacer(Modifier.height(12.dp))
                        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick={context.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse("https://github.com/aqari-ai-sy/aqari")))},
                                modifier=Modifier.weight(1f),
                                contentPadding=PaddingValues(horizontal=8.dp,vertical=5.dp)
                            ) { Icon(Icons.Default.Code,null,modifier=Modifier.size(15.dp));Spacer(Modifier.width(4.dp));Text("GitHub",fontSize=11.sp) }
                            OutlinedButton(
                                onClick={context.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse("https://dashboard.render.com/web/srv-dc3rar49v7es73d1p460")))},
                                modifier=Modifier.weight(1f),
                                contentPadding=PaddingValues(horizontal=8.dp,vertical=5.dp)
                            ) { Icon(Icons.Default.Cloud,null,modifier=Modifier.size(15.dp));Spacer(Modifier.width(4.dp));Text("Render",fontSize=11.sp) }
                        }
                    }
                    HorizontalDivider(color=Panel2)
                    LazyColumn(Modifier.weight(1f),contentPadding=PaddingValues(vertical=8.dp)) {
                        sectionGroups.forEach { (groupTitle,ids) ->
                            item(key="group_$groupTitle") {
                                Text(groupTitle,color=Gold,fontSize=11.sp,fontWeight=FontWeight.Bold,modifier=Modifier.padding(start=18.dp,end=18.dp,top=12.dp,bottom=5.dp))
                            }
                            items(ids.mapNotNull { id -> visibleSections.firstOrNull { it.id==id } },key={it.id}) { item ->
                                NavigationDrawerItem(
                                    icon={Icon(item.icon,null,tint=if(section.id==item.id) Gold else Muted)},
                                    label={Text(item.title,fontWeight=if(section.id==item.id) FontWeight.Bold else FontWeight.Normal)},
                                    selected=section.id==item.id,
                                    onClick={section=item;drawer=false},
                                    colors=NavigationDrawerItemDefaults.colors(selectedContainerColor=GoldDark,selectedTextColor=Gold,unselectedTextColor=Color.White),
                                    modifier=Modifier.padding(horizontal=10.dp,vertical=2.dp)
                                )
                            }
                        }
                    }
                    HorizontalDivider(color=Panel2)
                    NavigationDrawerItem(
                        icon={Icon(Icons.Default.Logout,null,tint=Red)},
                        label={Text("تسجيل الخروج",color=Red)},
                        selected=false,
                        onClick={token="";admin=JSONObject();saveToken("",rememberMe);drawer=false},
                        modifier=Modifier.padding(10.dp)
                    )
                }
            }
        ) {
            Scaffold(
                containerColor=Bg,
                topBar={
                    CenterAlignedTopAppBar(
                        title={Column(horizontalAlignment=Alignment.CenterHorizontally) {
                            Text(section.title,color=Color.White,fontSize=16.sp,fontWeight=FontWeight.Bold)
                            Text("عقاري AI · إدارة الموقع",color=Muted,fontSize=10.sp)
                        }},
                        navigationIcon={IconButton(onClick={drawer=true}){Icon(Icons.Default.Menu,null,tint=Gold)}},
                        actions={
                            Row(verticalAlignment=Alignment.CenterVertically) {
                                IconButton(onClick={showAdminBell=true}) { Icon(Icons.Default.Notifications,null,tint=Gold) }
                                IconButton(onClick={refresh++}){Icon(Icons.Default.Refresh,null,tint=Gold)}
                            }
                        },
                        colors=TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor=Panel)
                    )
                }
            ) { padding ->
                SectionPage(section,token,api,refresh,Modifier.padding(padding)) { targetId ->
                    section = sections.firstOrNull { it.id==targetId } ?: section
                }
            }
        }
        if(showAdminBell) AdminBellDialog(token,api,onDismiss={showAdminBell=false},onNavigate={target ->
            section=sections.firstOrNull { it.id==target } ?: section
            showAdminBell=false
            refresh++
        })
    }
}


@Composable
private fun AdminBellDialog(token:String,api:AdminApi,onDismiss:()->Unit,onNavigate:(String)->Unit) {
    var notifications by remember { mutableStateOf(JSONArray()) }
    var busy by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf("") }
    val scope= rememberCoroutineScope()
    suspend fun load() {
        busy=true;error=""
        try { notifications=api.request("/api/admin/event-notifications",token).optJSONArray("notifications") ?: JSONArray() }
        catch(e:Exception) { error=e.message ?: "تعذر تحميل الإشعارات" }
        finally { busy=false }
    }
    LaunchedEffect(Unit) { load() }
    val unread=(0 until notifications.length()).count { i ->
        val value=notifications.optJSONObject(i)?.opt("read_at")
        value==null || value===JSONObject.NULL
    }
    AlertDialog(
        onDismissRequest=onDismiss,
        containerColor=Panel,
        title={Text("الوارد إلى الإدارة",color=Gold,fontWeight=FontWeight.Bold)},
        text={
            Column(verticalArrangement=Arrangement.spacedBy(8.dp),modifier=Modifier.heightIn(max=520.dp)) {
                Text("تنبيهات الطلبات والتواصل والأحداث الإدارية.",color=Muted,fontSize=11.sp)
                if(busy) LinearProgressIndicator(color=Gold,modifier=Modifier.fillMaxWidth())
                if(error.isNotBlank()) Text(error,color=Red,fontSize=11.sp)
                if(!busy&&notifications.length()==0) Text("لا توجد إشعارات واردة حالياً.",color=Muted)
                LazyColumn(verticalArrangement=Arrangement.spacedBy(8.dp)) {
                    items(notifications.length()) { i ->
                        val n=notifications.optJSONObject(i) ?: JSONObject()
                        val id=n.optString("id")
                        val isRead=n.opt("read_at")!=null&&n.opt("read_at")!==JSONObject.NULL
                        Card(colors=CardDefaults.cardColors(containerColor=Panel2),shape=RoundedCornerShape(12.dp)) {
                            Column(Modifier.fillMaxWidth().padding(11.dp),verticalArrangement=Arrangement.spacedBy(5.dp)) {
                                Text(n.optString("title","تنبيه إداري"),color=Gold,fontWeight=FontWeight.Bold,fontSize=13.sp)
                                Text(n.optString("message"),color=Color.White,fontSize=12.sp)
                                Text(if(isRead) "مقروء" else "غير مقروء",color=if(isRead) Muted else Gold,fontSize=10.sp)
                                OutlinedButton(onClick={
                                    scope.launch { try { if(!isRead) api.request("/api/admin/event-notifications/"+id+"/read",token,"POST",JSONObject());onNavigate(n.optString("target_page")) } catch(e:Exception){error=e.message.orEmpty()} }
                                },modifier=Modifier.fillMaxWidth()) { Text("فتح القسم المرتبط") }
                            }
                        }
                    }
                }
            }
        },
        confirmButton={
            TextButton(onClick={
                scope.launch { try { api.request("/api/admin/event-notifications/read-all",token,"POST",JSONObject());load() } catch(e:Exception){error=e.message.orEmpty()} }
            }) { Text("تحديد الكل كمقروء",color=Gold) }
        },
        dismissButton={TextButton(onClick=onDismiss){Text("إغلاق")}}
    )
}

@Composable
private fun LoginPage(user:String,pass:String,error:String,busy:Boolean,rememberMe:Boolean,onRememberMe:(Boolean)->Unit,onUser:(String)->Unit,onPass:(String)->Unit,onLogin:()->Unit) {
    Box(Modifier.fillMaxSize().background(Bg).padding(22.dp),contentAlignment=Alignment.Center) {
        Column(Modifier.fillMaxWidth().background(Panel,RoundedCornerShape(24.dp)).padding(24.dp),horizontalAlignment=Alignment.CenterHorizontally) {
            Surface(color=GoldDark,shape=RoundedCornerShape(18.dp),modifier=Modifier.size(68.dp)) {
                Box(contentAlignment=Alignment.Center){Icon(Icons.Default.AdminPanelSettings,null,tint=Gold,modifier=Modifier.size(38.dp))}
            }
            Spacer(Modifier.height(14.dp))
            Text("عقاري AI",color=Gold,fontSize=28.sp,fontWeight=FontWeight.Bold)
            Text("لوحة الإدارة",color=Color.White,fontSize=18.sp,fontWeight=FontWeight.SemiBold)
            Text("سجّل الدخول لإدارة المنصة",color=Muted,fontSize=12.sp,modifier=Modifier.padding(top=6.dp,bottom=22.dp))
            OutlinedTextField(user,onUser,label={Text("اسم المستخدم")},singleLine=true,modifier=Modifier.fillMaxWidth())
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(pass,onPass,label={Text("كلمة المرور")},singleLine=true,visualTransformation=PasswordVisualTransformation(),modifier=Modifier.fillMaxWidth())
            Row(Modifier.fillMaxWidth().padding(top=8.dp),verticalAlignment=Alignment.CenterVertically) {
                Checkbox(checked=rememberMe,onCheckedChange=onRememberMe,colors=CheckboxDefaults.colors(checkedColor=Gold))
                Text("تذكرني على هذا الجهاز",color=Muted,fontSize=12.sp)
            }
            if(error.isNotBlank()) Text(error,color=Red,fontSize=12.sp,modifier=Modifier.padding(top=10.dp))
            Spacer(Modifier.height(18.dp))
            Button(onClick=onLogin,enabled=!busy&&user.isNotBlank()&&pass.isNotBlank(),modifier=Modifier.fillMaxWidth().height(52.dp),colors=ButtonDefaults.buttonColors(containerColor=Gold,contentColor=Color.Black)) {
                if(busy) CircularProgressIndicator(modifier=Modifier.size(18.dp),strokeWidth=2.dp,color=Color.Black)
                else Text("دخول آمن",fontWeight=FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun SectionPage(section:Section,token:String,api:AdminApi,refresh:Int,modifier:Modifier=Modifier,onNavigate:(String)->Unit={}) {
    var data by remember(section.id) { mutableStateOf(JSONObject()) }
    var loading by remember(section.id) { mutableStateOf(false) }
    var error by remember(section.id) { mutableStateOf("") }
    var businessCodes by remember(section.id) { mutableStateOf(JSONArray()) }
    var query by remember(section.id) { mutableStateOf("") }
    var leadSource by remember(section.id) { mutableStateOf("") }
    var editor by remember { mutableStateOf<JSONObject?>(null) }
    var editorTitle by remember { mutableStateOf("") }
    var notice by remember { mutableStateOf("") }
    var actionBusy by remember { mutableStateOf(false) }
    val scope= rememberCoroutineScope()

    suspend fun load() {
        loading=true;error=""
        try {
            val path=when(section.id) {
                "users" -> "/api/admin/users?q=" + java.net.URLEncoder.encode(query,"UTF-8")
                "contactLeads" -> "/api/admin/contact-leads" + if(leadSource.isBlank()) "" else "?source="+java.net.URLEncoder.encode(leadSource,"UTF-8")
                else -> section.endpoint
            }
            data=api.request(path,token)
            if(section.id=="businessAccounts") businessCodes=api.request("/api/admin/business-codes",token).optJSONArray("codes") ?: JSONArray()
        } catch(e:Exception) { error=e.message ?: "تعذر تحميل البيانات" }
        finally { loading=false }
    }

    LaunchedEffect(section.id,refresh,query.takeIf { section.id=="users" },leadSource.takeIf { section.id=="contactLeads" }) {
        if(section.id=="users") kotlinx.coroutines.delay(350L)
        load()
    }

    suspend fun send(path:String,body:JSONObject,method:String="POST") {
        actionBusy=true;notice=""
        try {
            val result=api.request(path,token,method,body)
            notice=when {
                path.startsWith("/api/admin/complaints/") && body.optString("admin_reply").isNotBlank() ->
                    if(result.optBoolean("notification_sent")) "تم حفظ الرد وإرسال إشعار لصاحب الشكوى على رقم هاتفه."
                    else "تم حفظ الرد، لكن لم يتوفر رقم هاتف صالح لإرسال الإشعار."
                section.id=="duplicateAccounts" && path.endsWith("/warn") ->
                    "تم إرسال التحذير إلى ${result.optInt("sent_count")} حساب."
                section.id=="duplicateAccounts" && path.endsWith("/control") ->
                    "تم تحديث حالة الحظر للحسابات المرتبطة."
                else -> result.optString("message","تم تنفيذ العملية بنجاح.")
            }
            load()
        } catch(e:Exception) { notice=e.message ?: "تعذر تنفيذ العملية" }
        finally { actionBusy=false }
    }

    val records=remember(data,section.id) { extractRecords(data,section.responseKey) }
    LazyColumn(modifier.fillMaxSize(),contentPadding=PaddingValues(16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
        item {
            Column(verticalArrangement=Arrangement.spacedBy(7.dp)) {
                Text(section.title,color=Gold,fontSize=22.sp,fontWeight=FontWeight.Bold)
                Text(section.description,color=Muted,fontSize=12.sp,lineHeight=18.sp)
                Row(verticalAlignment=Alignment.CenterVertically) {
                    if(section.id!="stats") Text("عدد السجلات: ${records.length()}",color=Muted,fontSize=11.sp,modifier=Modifier.weight(1f))
                    else Spacer(Modifier.weight(1f))
                    if(section.editable && section.id in setOf("ads","offices","popups","market","releases")) {
                        Button(onClick={
                            editor=defaultRecord(section.id)
                            editorTitle="إضافة جديد"
                        },colors=ButtonDefaults.buttonColors(containerColor=Gold,contentColor=Color.Black),contentPadding=PaddingValues(horizontal=14.dp,vertical=8.dp)) {
                            Icon(Icons.Default.Add,null,modifier=Modifier.size(16.dp));Spacer(Modifier.width(5.dp));Text("إضافة")
                        }
                    }
                }
            }
        }
        if(section.id=="stats") item { QuickActionsCard(onNavigate) }
        if(section.id=="users") {
            item {
                OutlinedTextField(query,{query=it},modifier=Modifier.fillMaxWidth(),singleLine=true,label={Text("ابحث بالاسم أو رقم الهاتف")},leadingIcon={Icon(Icons.Default.Search,null)})
            }
        }
        if(section.id=="exchangeRateNotifications") {
            item {
                ExchangeScheduleEditor(data, actionBusy,
                    onSave={enabled,times -> scope.launch { send("/api/admin/exchange-rate-notifications",JSONObject().put("enabled",enabled).put("times",JSONArray(times))) }},
                    onSendNow={scope.launch { send("/api/admin/exchange-rate-notifications/send-now",JSONObject()) }}
                )
            }
        }
        if(section.id=="coBroking") {
            item {
                CoBrokingSettingsEditor(data.optJSONObject("settings") ?: JSONObject(), actionBusy) { enabled,comingSoon,note ->
                    scope.launch { send("/api/admin/co-broking/settings",JSONObject().put("enabled",enabled).put("comingSoon",comingSoon).put("notice",note)) }
                }
            }
        }
        if(section.id=="employees") {
            item { EmployeeManager(data.optJSONArray("employees") ?: JSONArray(),token,api,actionBusy) { scope.launch { load() } } }
        }
        if(section.id=="contactLeads") {
            item {
                val counts=data.optJSONObject("counts") ?: JSONObject()
                Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.weight(1f)){MetricCard("إجمالي الاتصالات",counts.optInt("total").toString())}
                        Box(Modifier.weight(1f)){MetricCard("السوق العقاري",counts.optInt("market").toString())}
                    }
                    MetricCard("اطلب وخليهم يتنافسوا",counts.optInt("reverse_request").toString())
                }
            }
            item {
                EditorCard("تصفية سجل العملاء") {
                    Row(horizontalArrangement=Arrangement.spacedBy(7.dp)) {
                        listOf("" to "كل المصادر","market" to "السوق العقاري","reverse_request" to "اطلب وخليهم يتنافسوا").forEach { (value,label) ->
                            FilterChip(selected=leadSource==value,onClick={leadSource=value},label={Text(label,fontSize=10.sp)})
                        }
                    }
                }
            }
            items(records.length()) { i ->
                val lead=records.optJSONObject(i) ?: JSONObject()
                ContactLeadCard(lead)
            }
        }
        if(section.id=="supportChat") {
            item { SupportCenter(token,api) }
        }
        if(section.id=="accountDowngradeRequests") {
            items(records.length()) { i ->
                val request=records.optJSONObject(i) ?: JSONObject()
                DowngradeRequestCard(request,actionBusy) { decision,note ->
                    scope.launch { send("/api/admin/account-downgrade-requests/"+request.optString("id")+"/review",JSONObject().put("decision",decision).put("note",note)) }
                }
            }
        }
        if(section.id=="notifications") {
            item {
                NotificationComposer(actionBusy) { title,message,audience,phone ->
                    scope.launch { send("/api/admin/notifications/send",JSONObject().put("title",title).put("message",message).put("audience",audience).put("phone",phone)) }
                }
            }
            val settings=data.optJSONArray("settings") ?: JSONArray()
            items(settings.length()) { i ->
                val row=settings.optJSONObject(i) ?: JSONObject()
                ToggleCard(displayName(row.optString("notification_type")),row.optBoolean("enabled")) { enabled ->
                    val map=JSONObject().put(row.optString("notification_type"),enabled)
                    scope.launch { send("/api/admin/notifications/settings",JSONObject().put("settings",map)) }
                }
            }
        }
        if(section.id=="banner" && data.has("banner")) {
            item { BannerEditor(data.optJSONObject("banner") ?: JSONObject(),actionBusy) { body -> scope.launch { send("/api/admin/banner",body) } } }
        }
        if(section.id=="maintenance" && data.has("maintenance")) {
            item { MaintenanceEditor(data.optJSONObject("maintenance") ?: JSONObject(),actionBusy) { body -> scope.launch { send("/api/admin/maintenance",body) } } }
        }
        if(section.id=="claddingPrices" && data.has("prices")) {
            item { CladdingEditor(data.optJSONObject("prices") ?: JSONObject(),actionBusy) { body -> scope.launch { send("/api/admin/cladding-prices",body) } } }
        }
        if(section.id=="duplicateAccounts") {
            item { WarningTemplateEditor(data.optString("warningTemplate"),actionBusy) { value -> scope.launch { send("/api/admin/duplicate-accounts/warning-template",JSONObject().put("message",value),"PUT") } } }
        }
        if(section.id=="ai" && data.has("controls")) {
            item { AiControlsEditor(data.optJSONObject("controls") ?: JSONObject(),actionBusy) { body -> scope.launch { send("/api/admin/ai-controls",body) } } }
            item {
                OutlinedButton(onClick={scope.launch{send("/api/admin/ai-activity/read",JSONObject())}},modifier=Modifier.fillMaxWidth()) { Text("تحديد كل التنبيهات كمقروءة") }
            }
        }
        if(section.id=="extras" && data.has("appEffects")) {
            item {
                JsonSettingsEditor("إعدادات الإضافات والتأثيرات",data.optJSONObject("appEffects") ?: JSONObject(),actionBusy) { body ->
                    scope.launch { send("/api/admin/app-effects",body) }
                }
            }
        }
        if(section.id=="features") {
            items(records.length()) { i ->
                val item=records.optJSONObject(i) ?: JSONObject()
                FeatureCard(item,actionBusy) { body -> scope.launch { send("/api/admin/features",body) } }
            }
        }
        if(section.id=="complaints") {
            items(records.length()) { i ->
                val item=records.optJSONObject(i) ?: JSONObject()
                ComplaintCard(item,actionBusy) { body -> scope.launch { send("/api/admin/complaints/" + item.optString("id"),body) } }
            }
        }
        if(section.id=="stats") {
            val stats=data.optJSONObject("stats")
            if(stats!=null) {
                val flattened=flatten(stats)
                items(flattened) { pair -> MetricCard(displayName(pair.first),pair.second) }
            }
        }
        if(section.id=="businessAccounts") {
            item {
                BusinessCodeCreator(actionBusy) { duration,uses,validity ->
                    scope.launch { send("/api/admin/business-codes",JSONObject().put("duration_days",duration).put("max_uses",uses).put("validity_days",validity)) }
                }
            }
            val codes=businessCodes
            items(codes.length()) { i ->
                val code=codes.optJSONObject(i) ?: JSONObject()
                RecordCard("كود تفعيل",code,section.id,
                    onEdit=null,
                    onDelete={scope.launch{send("/api/admin/business-codes/"+code.optString("id"),JSONObject(),"DELETE")}},
                    onToggle={active->scope.launch{send("/api/admin/business-codes/"+code.optString("id")+"/status",JSONObject().put("active",active))}},
                    onAction=null
                )
            }
        }
        if(loading) item { LoadingCard() }
        if(error.isNotBlank()) item { ErrorCard(error) { scope.launch { load() } } }
        if(notice.isNotBlank()) item { NoticeCard(notice) }
        if(!loading && error.isBlank() && records.length()==0 && section.id !in setOf("banner","maintenance","claddingPrices","extras","ai","notifications","stats","coBroking","exchangeRateNotifications","supportChat","accountDowngradeRequests","contactLeads","employees")) {
            item { EmptyCard("لا توجد سجلات في هذا القسم حالياً.") }
        }
        if(section.id !in setOf("supportChat","accountDowngradeRequests","employees")) {
        items(records.length()) { i ->
            val item=records.optJSONObject(i) ?: JSONObject()
            val recordTitle=recordTitle(section.id,item,i)
            RecordCard(
                recordTitle,item,section.id,
                onEdit=if(section.id in setOf("ads","offices","popups","market","releases")) {
                    { editor=JSONObject(item.toString());editorTitle="تعديل " + recordTitle }
                } else null,
                onDelete=when(section.id) {
                    "ads","offices","popups" -> { { scope.launch {
                        val path=section.endpoint
                        send(path,JSONObject().put("action","delete").put("id",item.opt("id")))
                    } } }
                    "market" -> { { scope.launch { send("/api/admin/market/properties",JSONObject().put("action","delete").put("id",item.opt("id"))) } } }
                    "releases" -> { { scope.launch { send("/api/admin/releases/"+item.optString("id"),JSONObject(),"DELETE") } } }
                    "businessAccounts" -> { { scope.launch { send("/api/admin/business-accounts/"+item.optString("id"),JSONObject(),"DELETE") } } }
                    "employees" -> { { scope.launch { send("/api/admin/employees/"+item.optString("id"),JSONObject(),"DELETE") } } }
                    "coBroking" -> { { scope.launch {
                        val payload=JSONObject().put("type",item.optString("_kind")).put("action","delete")
                        if(item.optString("_kind")=="office") payload.put("phone",item.optString("phone")) else payload.put("id",item.opt("id"))
                        send("/api/admin/co-broking/action",payload)
                    } } }
                    else -> null
                },
                onToggle=if(section.id=="duplicateAccounts" && item.optString("_kind")=="ip") null else when(section.id) {
                    "ads" -> { { active -> scope.launch {
                        val payload=JSONObject(item.toString()).put("action","save").put("active",active).put("reset_expiration",false)
                        send("/api/admin/ads",payload)
                    } } }
                    "offices" -> { { active -> scope.launch {
                        send("/api/admin/agencies",JSONObject(item.toString()).put("action","save").put("is_verified",active))
                    } } }
                    "popups" -> { { active -> scope.launch {
                        send("/api/admin/popups",JSONObject(item.toString()).put("action","save").put("active",active))
                    } } }
                    "users" -> { { active -> scope.launch {
                        val action=if(active) "unblock" else "ban"
                        send("/api/admin/users/"+item.optString("id")+"/status",JSONObject().put("action",action).put("reason","إجراء إداري من تطبيق الإدارة"))
                    } } }
                    "businessAccounts" -> { { active -> scope.launch {
                        val action=if(active) "unblock" else "ban"
                        send("/api/admin/business-accounts/"+item.optString("id")+"/control",JSONObject().put("action",action).put("reason","إجراء إداري من تطبيق الإدارة"))
                    } } }
                    "employees" -> { { active -> scope.launch {
                        send("/api/admin/employees/"+item.optString("id"),JSONObject().put("display_name",item.optString("display_name")).put("permissions",item.optJSONObject("permissions") ?: JSONObject()).put("is_active",active),"PUT")
                    } } }
                    "coBroking" -> { { active -> scope.launch {
                        val payload=JSONObject().put("type",item.optString("_kind")).put("action",if(active) "activate" else "suspend")
                        if(item.optString("_kind")=="office") payload.put("phone",item.optString("phone")).put("reason","قرار إداري من تطبيق الإدارة") else payload.put("id",item.opt("id"))
                        send("/api/admin/co-broking/action",payload)
                    } } }
                    "duplicateAccounts" -> { { active -> scope.launch {
                        val isIp=item.optString("_kind")=="ip"
                        val path=if(isIp) "/api/admin/duplicate-accounts/ip/"+item.optString("ip_hash")+"/control" else "/api/admin/duplicate-accounts/"+item.optString("device_hash")+"/control"
                        val body=if(isIp) JSONObject().put("reason","حظر إداري بسبب مشاركة عنوان الشبكة").put("durationHours",JSONObject.NULL) else JSONObject().put("blocked",active).put("reason","حظر إداري من تطبيق عقاري AI").put("durationHours",JSONObject.NULL)
                        send(path,body)
                    } } }
                    else -> null
                },
                onAction=when(section.id) {
                    "market" -> { { action -> scope.launch {
                        send("/api/admin/market/properties",JSONObject().put("action","status").put("id",item.opt("id")).put("status",action))
                    } } }
                    "releases" -> { { _ -> scope.launch { send("/api/admin/releases/"+item.optString("id")+"/notify",JSONObject()) } } }
                    "reverseRequests" -> { { action -> scope.launch {
                        val parts=action.split("#")
                        val body=JSONObject().put("action",parts[0])
                        if(parts.size>1) body.put("offer_id",parts[1].toLongOrNull() ?: 0)
                        send("/api/admin/reverse-requests/"+item.optString("id")+"/action",body)
                    } } }
                    "duplicateAccounts" -> { { action -> scope.launch {
                        val parts=action.split("#",limit=2)
                        val actionName=parts[0]
                        val durationValue=parts.getOrNull(1).orEmpty()
                        val duration:Any=if(durationValue=="permanent") JSONObject.NULL else durationValue.toIntOrNull() ?: 24
                        val isIp=item.optString("_kind")=="ip"
                        when(actionName) {
                            "block_ip" -> send(
                                "/api/admin/duplicate-accounts/ip/"+item.optString("ip_hash")+"/control",
                                JSONObject().put("reason","حظر إداري بسبب مشاركة عنوان الشبكة").put("durationHours",duration)
                            )
                            "block_device" -> send(
                                "/api/admin/duplicate-accounts/"+item.optString("device_hash")+"/control",
                                JSONObject().put("blocked",true).put("reason","حظر إداري بسبب ارتباط عدة حسابات بالجهاز").put("durationHours",duration)
                            )
                            else -> {
                                val path=if(isIp) "/api/admin/duplicate-accounts/ip/"+item.optString("ip_hash")+"/warn" else "/api/admin/duplicate-accounts/"+item.optString("device_hash")+"/warn"
                                val message=item.optString("_warningTemplate").ifBlank { "تنبيه من إدارة عقاري AI: رصد النظام نشاطاً مشتركاً بين عدة حسابات. يرجى مراجعة سياسة استخدام الحسابات." }
                                send(path,JSONObject().put("message",message))
                            }
                        }
                    } } }
                    "ai" -> { { _ -> scope.launch { send("/api/admin/ai-activity/read",JSONObject()) } } }
                    else -> null
                }
            )
        }
        }
    }

    if(editor!=null) {
        RecordEditorDialog(section.id,editorTitle,editor!!,actionBusy,{editor=null}) { edited ->
            val path=section.endpoint
            val payload=edited.put("action","save")
            scope.launch {
                val endpoint=if(section.id=="releases") "/api/admin/releases" else path
                send(endpoint,payload)
                editor=null
            }
        }
    }
}

@Composable
private fun QuickActionsCard(onNavigate:(String)->Unit) {
    val actions=listOf(
        listOf("ads" to "الإعلانات","popups" to "النوافذ المنبثقة"),
        listOf("users" to "المستخدمون","duplicateAccounts" to "الحسابات المكررة"),
        listOf("complaints" to "الشكاوى","notifications" to "الإشعارات"),
        listOf("market" to "السوق العقاري","offices" to "دليل المكاتب")
    )
    EditorCard("وصول سريع") {
        Text("افتح القسم المطلوب مباشرة دون البحث في القائمة.",color=Muted,fontSize=11.sp)
        actions.forEach { row ->
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                row.forEach { (id,label) ->
                    OutlinedButton(onClick={onNavigate(id)},modifier=Modifier.weight(1f),contentPadding=PaddingValues(horizontal=6.dp,vertical=8.dp)) {
                        Text(label,fontSize=11.sp)
                    }
                }
            }
        }
    }
}

private fun extractRecords(data:JSONObject,key:String):JSONArray {
    if(key=="coBroking") {
        val arr=JSONArray()
        listOf("properties" to "property","requests" to "request","offices" to "office").forEach { (field,kind) ->
            val source=data.optJSONArray(field) ?: JSONArray()
            for(i in 0 until source.length()) {
                val row=JSONObject(source.optJSONObject(i)?.toString() ?: "{}").put("_kind",kind)
                arr.put(row)
            }
        }
        return arr
    }
    if(key=="devices") {
        val arr=JSONArray()
        val a=data.optJSONArray("devices") ?: JSONArray()
        val b=data.optJSONArray("sharedIpCandidates") ?: JSONArray()
        for(i in 0 until a.length()) { val row=a.optJSONObject(i) ?: JSONObject(); row.put("_kind","device"); row.put("_warningTemplate",data.optString("warningTemplate")); arr.put(row) }
        for(i in 0 until b.length()) { val row=b.optJSONObject(i) ?: JSONObject(); row.put("_kind","ip"); row.put("_warningTemplate",data.optString("warningTemplate")); arr.put(row) }
        return arr
    }
    val direct=data.optJSONArray(key)
    if(direct!=null) return direct
    if(key=="recent" && data.optJSONArray("recent")!=null) return data.optJSONArray("recent")!!
    return JSONArray()
}

private fun recordTitle(section:String,o:JSONObject,index:Int):String {
    if(section=="duplicateAccounts") return if(o.optString("_kind")=="ip") "عنوان شبكة مشترك" else "جهاز مشترك"
    if(section=="coBroking") return when(o.optString("_kind")) {
        "property" -> o.optString("title","عقار")+" · #"+o.optString("id")
        "request" -> "طلب شراكة #"+o.optString("id")+" · "+o.optString("property_title")
        else -> o.optString("name","مكتب")+" · "+o.optString("phone")
    }
    val keys=when(section) {
        "ads"->listOf("title","tag")
        "offices"->listOf("name")
        "popups"->listOf("title")
        "users","businessAccounts"->listOf("name","phone")
        "market"->listOf("title")
        "reverseRequests"->listOf("title","buyer_name")
        "complaints"->listOf("subject","name")
        "releases"->listOf("version","title")
        "ai"->listOf("title","owner_name")
        "supportChat"->listOf("user_name","name","subject","last_message")
        "contactLeads"->listOf("name","phone","subject")
        "exchangeRateNotifications"->listOf("title","name","scheduled_at")
        "accountDowngradeRequests"->listOf("user_name","name","phone")
        "coBroking"->listOf("office_name","name","title")
        "employees"->listOf("display_name","username")
        else->listOf("name","title","code","action","message")
    }
    for(k in keys) if(o.has(k)&&o.optString(k).isNotBlank()) return o.optString(k)
    return "سجل " + (index+1)
}

private fun recordSummaryKeys(section:String,item:JSONObject):List<String> {
    val preferred=when(section) {
        "ads" -> listOf("tag","description","button_text","sort_order","duration_days","expires_at")
        "offices" -> listOf("region","address","phone","whatsapp","working_hours","contact_person","is_verified","is_featured")
        "popups" -> listOf("message","page_scope","frequency","delay_seconds","duration_seconds","repeat_interval_seconds")
        "users" -> listOf("phone","account_type","governorate","created_at","last_activity","suspended_until","suspension_reason")
        "businessAccounts" -> listOf("phone","account_type","business_subscription_expires_at","created_at")
        "market" -> listOf("owner_name","owner_phone","property_type","listing_type","governorate","city","price","currency","status","created_at")
        "reverseRequests" -> listOf("buyer_name","buyer_phone","property_type","governorate","city","budget_min","budget_max","currency","status","created_at")
        "complaints" -> listOf("phone","category","status","message","admin_reply","created_at")
        "releases" -> listOf("version","title","notes","published","created_at","download_count")
        "ai" -> listOf("owner_name","action","status","message","created_at")
        "supportChat" -> listOf("user_name","phone","status","last_message","updated_at")
        "contactLeads" -> listOf("phone","email","source","status","created_at")
        "exchangeRateNotifications" -> listOf("buy_rate","sell_rate","scheduled_at","enabled","created_at")
        "accountDowngradeRequests" -> listOf("phone","reason","status","created_at")
        "coBroking" -> listOf("office_name","status","created_at","commission_rate")
        "employees" -> listOf("username","role","is_active","created_at")
        "coBroking" -> if(item.optString("_kind")=="property") listOf("office_name","governorate","city","status","admin_suspended") else if(item.optString("_kind")=="request") listOf("owner_office","requester_name","status","admin_suspended") else listOf("governorate","account_type","property_count","request_count","admin_suspended")
        else -> item.keys().asSequence().filterNot { it in setOf("id","device_hash","ip_hash","token","password","password_hash","secret","html","raw","attachment_data_url") || it.startsWith("_") }.take(6).toList()
    }
    return preferred.filter { item.has(it) && item.opt(it)!=null && item.opt(it)!==JSONObject.NULL }
}

@Composable
private fun RecordCard(title:String,item:JSONObject,section:String,onEdit:(()->Unit)?,onDelete:(()->Unit)?,onToggle:((Boolean)->Unit)?,onAction:((String)->Unit)?) {
    val active=when {
        item.has("is_active")->item.optBoolean("is_active")
        item.has("admin_suspended")->!item.optBoolean("admin_suspended")
        item.has("blocked")->item.optBoolean("blocked")
        item.has("active")->item.optBoolean("active")
        item.has("is_verified")->item.optBoolean("is_verified")
        item.has("is_suspended")->!item.optBoolean("is_suspended")
        else->false
    }
    var confirmDelete by remember(item.optString("id")) { mutableStateOf(false) }
    var showDuplicateBlockDialog by remember(item.optString("id")) { mutableStateOf(false) }
    var blockDuration by remember(item.optString("id")) { mutableStateOf("24") }
    Card(Modifier.fillMaxWidth(),shape=RoundedCornerShape(16.dp),colors=CardDefaults.cardColors(containerColor=Panel)) {
        Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(7.dp)) {
            Row(verticalAlignment=Alignment.Top) {
                Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(3.dp)) {
                    Text(title,color=Color.White,fontSize=15.sp,fontWeight=FontWeight.Bold)
                    val subtitle=when(section) {
                        "users","businessAccounts" -> item.optString("phone")
                        "offices" -> item.optString("region")
                        "ads","popups" -> item.optString("tag")
                        "duplicateAccounts" -> if(item.optString("_kind")=="ip") "نشاط مشترك عبر عنوان شبكة" else "جهاز مستخدم مرتبط بعدة حسابات"
                        else -> listOf("phone","region","status","category").firstNotNullOfOrNull { k -> item.optString(k).takeIf { it.isNotBlank() && it!="null" } }.orEmpty()
                    }
                    if(subtitle.isNotBlank()) Text(subtitle,color=Muted,fontSize=11.sp)
                }
                val state=when {
                    item.has("blocked") -> if(item.optBoolean("blocked")) "محظور" else "غير محظور"
                    item.has("is_suspended") -> if(item.optBoolean("is_suspended")) "موقوف" else "نشط"
                    item.has("active")->if(active)"مفعّل" else "متوقف"
                    item.has("is_verified")->if(active)"موثّق" else "غير موثّق"
                    item.has("status")->displayStatus(item.optString("status"))
                    else->""
                }
                if(state.isNotBlank()) StatusPill(state)
            }
            HorizontalDivider(color=Panel2)
            if(section=="duplicateAccounts") {
                val phones=item.optJSONArray("phones") ?: JSONArray()
                val platforms=item.optJSONArray("platforms") ?: JSONArray()
                val count=item.optInt("phone_count",phones.length())
                InfoValueCard("عدد الحسابات المرتبطة",count.toString(),highlight=true)
                if(phones.length()>0) InfoValueCard("أرقام الحسابات", (0 until phones.length()).joinToString(" · ") { phones.optString(it) })
                if(platforms.length()>0) InfoValueCard("أنواع الأجهزة", (0 until platforms.length()).joinToString(" · ") { platforms.optString(it) })
                val lastSeen=item.optString("last_seen")
                if(lastSeen.isNotBlank() && lastSeen!="null") JsonValueRows("آخر نشاط",lastSeen,"last_seen",0)
                if(item.optBoolean("blocked")) Text("هذا الجهاز محظور حالياً.",color=Red,fontSize=11.sp)
            } else {
                recordSummaryKeys(section,item).forEach { key ->
                    val raw=item.opt(key)
                    when(key) {
                        "image_url","logo_url" -> JsonValueRows(displayName(key),if(item.optString(key).startsWith("http")) "الصورة مضافة" else "غير مضافة",key,0)
                        "target_url","website","facebook_url","instagram_url","map_url" -> JsonValueRows(displayName(key),if(item.optString(key).startsWith("http")) "الرابط مضاف" else "غير محدد",key,0)
                        else -> JsonValueRows(displayName(key),raw,key,0)
                    }
                }
            }
            if(section=="reverseRequests") {
                val offers=item.optJSONArray("offers") ?: JSONArray()
                if(offers.length()>0) {
                    Text("العروض المستلمة · ${offers.length()}",color=Gold,fontSize=12.sp,fontWeight=FontWeight.Bold)
                    for(i in 0 until offers.length()) {
                        val offer=offers.optJSONObject(i) ?: JSONObject()
                        Column(Modifier.fillMaxWidth().background(Panel2,RoundedCornerShape(12.dp)).padding(10.dp),verticalArrangement=Arrangement.spacedBy(4.dp)) {
                            Text(offer.optString("office_name","مكتب عقاري")+" · "+offer.optString("price")+" "+formatValue("currency",offer.opt("currency")),color=Color.White,fontSize=12.sp,fontWeight=FontWeight.SemiBold)
                            Text(offer.optString("description"),color=Muted,fontSize=11.sp)
                            Text("الحالة: "+displayStatus(offer.optString("status")),color=Muted,fontSize=10.sp)
                            Row(horizontalArrangement=Arrangement.spacedBy(2.dp)) {
                                TextButton(onClick={onAction?.invoke("suspend_offer#"+offer.optString("id"))}) { Text("تعليق",fontSize=10.sp) }
                                TextButton(onClick={onAction?.invoke("activate_offer#"+offer.optString("id"))}) { Text("تفعيل",fontSize=10.sp) }
                                TextButton(onClick={onAction?.invoke("reject_offer#"+offer.optString("id"))}) { Text("رفض",fontSize=10.sp) }
                                TextButton(onClick={onAction?.invoke("delete_offer#"+offer.optString("id"))}) { Text("حذف",color=Red,fontSize=10.sp) }
                            }
                        }
                    }
                }
            }
            if(onEdit!=null || onDelete!=null || onToggle!=null || onAction!=null) {
                HorizontalDivider(color=Panel2)
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(7.dp),verticalAlignment=Alignment.CenterVertically) {
                    if(onEdit!=null) OutlinedButton(onClick=onEdit,contentPadding=PaddingValues(horizontal=9.dp,vertical=5.dp)) { Icon(Icons.Default.Edit,null,modifier=Modifier.size(14.dp));Text("تعديل",fontSize=11.sp) }
                    if(onToggle!=null) {
                        if(section=="duplicateAccounts" && !active) {
                            OutlinedButton(onClick={showDuplicateBlockDialog=true},contentPadding=PaddingValues(horizontal=9.dp,vertical=5.dp)) { Text("حظر الجهاز",fontSize=11.sp) }
                        } else {
                            val toggleLabel=when(section) {
                                "duplicateAccounts" -> "رفع الحظر"
                                "users","businessAccounts" -> if(active) "إيقاف الحساب" else "تفعيل الحساب"
                                "ads","popups" -> if(active) "إيقاف" else "نشر"
                                "offices" -> if(active) "إخفاء" else "إظهار"
                                else -> if(active) "إيقاف" else "تفعيل"
                            }
                            OutlinedButton(onClick={onToggle(!active)},contentPadding=PaddingValues(horizontal=9.dp,vertical=5.dp)) { Text(toggleLabel,fontSize=11.sp) }
                        }
                    }
                    if(onDelete!=null) OutlinedButton(onClick={confirmDelete=true},colors=ButtonDefaults.outlinedButtonColors(contentColor=Red),contentPadding=PaddingValues(horizontal=9.dp,vertical=5.dp)) { Icon(Icons.Default.Delete,null,modifier=Modifier.size(14.dp));Text("حذف",fontSize=11.sp) }
                }
                if(onAction!=null) {
                    when(section) {
                        "market" -> Row(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                            listOf("approved" to "نشر","rejected" to "رفض","hidden" to "إخفاء","sold" to "مباع","rented" to "مؤجر").forEach { (v,t) ->
                                TextButton(onClick={onAction(v)}) { Text(t,fontSize=10.sp) }
                            }
                        }
                        "reverseRequests" -> Row(horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                            listOf("close_request" to "إغلاق","suspend_request" to "تعليق","activate_request" to "تفعيل","delete_request" to "حذف الطلب").forEach { (v,t) ->
                                TextButton(onClick={onAction(v)}) { Text(t,fontSize=10.sp) }
                            }
                        }
                        "duplicateAccounts" -> Row(horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                            if(item.optString("_kind")=="ip") TextButton(onClick={showDuplicateBlockDialog=true}) { Text("حظر الحسابات المرتبطة",color=Red,fontSize=10.sp) }
                            TextButton(onClick={onAction("warn")}) { Text("إرسال تحذير للمستخدمين",fontSize=10.sp) }
                        }
                        "users","businessAccounts" -> TextButton(onClick={onAction("suspend")}) { Text("تعليق لمدة 24 ساعة",fontSize=10.sp) }
                        "releases" -> TextButton(onClick={onAction("notify")}) { Text("إرسال إشعار التحديث",fontSize=11.sp) }
                        "ai" -> TextButton(onClick={onAction("read")}) { Text("تحديد كمقروء",fontSize=11.sp) }
                    }
                }
            }
        }
    }
    if(showDuplicateBlockDialog && section=="duplicateAccounts") {
        val durationOptions=listOf("24" to "24 ساعة","168" to "7 أيام","720" to "30 يوماً","permanent" to "دائم")
        val isIp=item.optString("_kind")=="ip"
        AlertDialog(
            onDismissRequest={showDuplicateBlockDialog=false},
            title={Text(if(isIp) "حظر الحسابات المرتبطة بالشبكة" else "حظر الجهاز المشترك",color=Gold,fontWeight=FontWeight.Bold)},
            text={
                Column(verticalArrangement=Arrangement.spacedBy(5.dp)) {
                    Text("اختر مدة الحظر. يمكنك رفع الحظر لاحقاً من بطاقة الجهاز.",color=Muted,fontSize=12.sp,lineHeight=18.sp)
                    durationOptions.forEach { (value,label) ->
                        Row(verticalAlignment=Alignment.CenterVertically) {
                            RadioButton(selected=blockDuration==value,onClick={blockDuration=value})
                            Text(label,color=Color.White,fontSize=12.sp)
                        }
                    }
                }
            },
            confirmButton={
                Button(onClick={
                    onAction?.invoke((if(isIp) "block_ip#" else "block_device#")+blockDuration)
                    showDuplicateBlockDialog=false
                },colors=ButtonDefaults.buttonColors(containerColor=Red,contentColor=Color.White)) { Text("تأكيد الحظر") }
            },
            dismissButton={TextButton(onClick={showDuplicateBlockDialog=false}) { Text("إلغاء",color=Muted) }},
            containerColor=Panel
        )
    }
    if(confirmDelete) {
        AlertDialog(
            onDismissRequest={confirmDelete=false},
            title={Text("تأكيد الحذف",color=Gold,fontWeight=FontWeight.Bold)},
            text={Text("هل تريد حذف «$title»؟ لا يمكن التراجع عن هذه العملية.",color=Color.White)},
            confirmButton={Button(onClick={confirmDelete=false;onDelete?.invoke()},colors=ButtonDefaults.buttonColors(containerColor=Red)){Text("حذف نهائياً",color=Color.White)}},
            dismissButton={TextButton(onClick={confirmDelete=false}){Text("إلغاء",color=Muted)}},
            containerColor=Panel
        )
    }
}

@Composable
private fun JsonValueRows(label:String,value:Any?,key:String,depth:Int) {
    if(value==null || value===JSONObject.NULL || depth>3) return
    when(value) {
        is JSONObject -> {
            Column(Modifier.fillMaxWidth().padding(vertical=4.dp).background(Panel2,RoundedCornerShape(11.dp)).padding(10.dp),verticalArrangement=Arrangement.spacedBy(5.dp)) {
                Text(label,color=Gold,fontSize=11.sp,fontWeight=FontWeight.SemiBold)
                value.keys().asSequence().filterNot { it in setOf("id","token","password","password_hash","secret","html","raw","device_hash","ip_hash","fcm_token","session_token") || it.startsWith("_") }.forEach { child ->
                    JsonValueRows(displayName(child),value.opt(child),child,depth+1)
                }
            }
        }
        is JSONArray -> {
            Column(Modifier.fillMaxWidth().padding(vertical=4.dp).background(Panel2,RoundedCornerShape(11.dp)).padding(10.dp),verticalArrangement=Arrangement.spacedBy(5.dp)) {
                Text(label+" · "+value.length(),color=Gold,fontSize=11.sp,fontWeight=FontWeight.SemiBold)
                if(value.length()==0) Text("لا توجد عناصر",color=Muted,fontSize=10.sp)
                for(i in 0 until value.length().coerceAtMost(30)) {
                    val child=value.opt(i)
                    if(child is JSONObject) JsonValueRows("عنصر "+(i+1),child,"item",depth+1)
                    else JsonValueRows((i+1).toString(),child,key,depth+1)
                }
                if(value.length()>30) Text("تم عرض أول 30 عنصراً",color=Muted,fontSize=10.sp)
            }
        }
        else -> InfoValueCard(label,formatValue(key,value))
    }
}

private fun editorFieldKeys(section:String,edited:JSONObject):List<String> {
    val preferred=when(section) {
        "ads" -> listOf("title","tag","description","image_url","button_text","target_url","active","sort_order","duration_days")
        "popups" -> listOf("title","message","image_url","button_text","target_url","page_scope","delay_seconds","duration_seconds","repeat_interval_seconds","frequency","active")
        "offices" -> listOf("name","region","address","description","phone","alternate_phone","whatsapp","contact_person","email","working_hours","website","facebook_url","instagram_url","map_url","logo_url","is_verified","is_featured")
        "market" -> listOf("title","property_type","listing_type","governorate","city","address","area_m2","price","description","contact_name","contact_phone","whatsapp","status","featured")
        "releases" -> listOf("version","title","notes","release_type","published")
        else -> edited.keys().asSequence().filterNot { it in setOf("id","token","password","password_hash","created_at","updated_at","released_at","apk_sha256","apk_uploaded_at","download_count","device_hash","ip_hash") || it.startsWith("_") }.toList()
    }
    return preferred.filter { edited.has(it) }
}

@Composable
private fun RecordEditorDialog(section:String,title:String,source:JSONObject,busy:Boolean,onDismiss:()->Unit,onSave:(JSONObject)->Unit) {
    val edited=remember(source) { JSONObject(source.toString()) }
    val keys=editorFieldKeys(section,edited)
    val legacyMarketCurrency=section=="market" && source.optString("currency")!="SYP_NEW"
    var newCurrencyConfirmed by remember(source) { mutableStateOf(!legacyMarketCurrency) }
    var marketPriceChanged by remember(source) { mutableStateOf(!legacyMarketCurrency) }
    AlertDialog(
        onDismissRequest=onDismiss,
        title={Text(title,color=Gold,fontWeight=FontWeight.Bold)},
        text={
            LazyColumn(modifier=Modifier.fillMaxWidth().heightIn(max=540.dp),verticalArrangement=Arrangement.spacedBy(9.dp)) {
                if(section in setOf("ads","popups","offices")) {
                    item { Text("أدخل البيانات الأساسية فقط؛ الحقول مرتبة حسب ما يظهر للمستخدم.",color=Muted,fontSize=11.sp,lineHeight=17.sp) }
                }
                if(legacyMarketCurrency) {
                    item {
                        EditorCard("تحديث العملة") {
                            Text("السعر الحالي محفوظ بعملة سابقة. أدخل السعر الصحيح بالليرة السورية الجديدة ثم أكّد ذلك قبل الحفظ.",color=Red,fontSize=11.sp,lineHeight=18.sp)
                            Row(verticalAlignment=Alignment.CenterVertically) {
                                Checkbox(checked=newCurrencyConfirmed,onCheckedChange={newCurrencyConfirmed=it},colors=CheckboxDefaults.colors(checkedColor=Gold))
                                Text("أؤكد أن السعر الجديد بالليرة السورية الجديدة",color=Color.White,fontSize=11.sp)
                            }
                        }
                    }
                }
                items(keys) { key ->
                    val value=edited.opt(key)
                    if(section=="market" && key=="price") {
                        var text by remember(key) { mutableStateOf(value?.toString().orEmpty()) }
                        OutlinedTextField(text,{text=it;edited.put(key,coerceValue(value,it));if(legacyMarketCurrency)marketPriceChanged=it!=source.optString("price")},label={Text("السعر بالليرة السورية الجديدة")},modifier=Modifier.fillMaxWidth(),singleLine=true)
                    } else if(section=="market" && key=="currency") {
                        Text("العملة المعتمدة: الليرة السورية الجديدة",color=Gold,fontSize=12.sp)
                        edited.put("currency","SYP_NEW")
                    } else if(section=="popups" && key in setOf("page_scope","frequency")) {
                        val options=if(key=="page_scope") listOf(
                            "all" to "كل الصفحات","home" to "الرئيسية","chat" to "المساعد الذكي",
                            "agencies" to "دليل المكاتب","tools" to "الأدوات","myads" to "إعلاناتي","exchange" to "سعر الصرف"
                        ) else listOf(
                            "every_visit" to "في كل زيارة","once_per_session" to "مرة واحدة في الجلسة","once_per_day" to "مرة واحدة يومياً"
                        )
                        var expanded by remember(key) { mutableStateOf(false) }
                        val selected=options.firstOrNull { it.first==value.toString() } ?: options.first()
                        Column(verticalArrangement=Arrangement.spacedBy(4.dp)) {
                            Text(displayName(key),color=Muted,fontSize=11.sp)
                            Box {
                                OutlinedButton(onClick={expanded=true},modifier=Modifier.fillMaxWidth()) {
                                    Text(selected.second,modifier=Modifier.weight(1f),color=Color.White)
                                    Icon(Icons.Default.ArrowDropDown,null,tint=Gold)
                                }
                                DropdownMenu(expanded=expanded,onDismissRequest={expanded=false}) {
                                    options.forEach { (code,label) ->
                                        DropdownMenuItem(text={Text(label)},onClick={edited.put(key,code);expanded=false})
                                    }
                                }
                            }
                        }
                    } else if(value is Boolean) {
                        var checked by remember(key) { mutableStateOf(value) }
                        Row(verticalAlignment=Alignment.CenterVertically) {
                            Text(displayName(key),color=Color.White,modifier=Modifier.weight(1f))
                            Switch(checked,{checked=it;edited.put(key,it)})
                        }
                    } else if(value !is JSONObject && value !is JSONArray) {
                        var text by remember(key) { mutableStateOf(if(value==null||value===JSONObject.NULL) "" else value.toString()) }
                        OutlinedTextField(text,{text=it;edited.put(key,coerceValue(value,text))},label={Text(displayName(key))},modifier=Modifier.fillMaxWidth(),singleLine=key !in setOf("description","message","notes"),minLines=if(key in setOf("description","message","notes")) 2 else 1)
                    }
                }
            }
        },
        confirmButton={
            Button(
                onClick={if(section=="market")edited.put("currency","SYP_NEW");onSave(edited)},
                enabled=!busy && (!legacyMarketCurrency || (newCurrencyConfirmed && marketPriceChanged)),
                colors=ButtonDefaults.buttonColors(containerColor=Gold,contentColor=Color.Black)
            ){Text("حفظ التغييرات")}
        },
        dismissButton={TextButton(onClick=onDismiss){Text("إلغاء")}},
        containerColor=Panel
    )
}
private fun coerceValue(old:Any?,text:String):Any {
    if(old is Int || old is Long) return text.toLongOrNull() ?: 0
    if(old is Double || old is Float) return text.toDoubleOrNull() ?: 0.0
    if(old is Boolean) return text.equals("true",true)
    return text
}

private val bannerColorChoices = listOf(
    "#251b11" to "أسود ذهبي",
    "#090B10" to "أسود داكن",
    "#202A35" to "كحلي",
    "#26352B" to "أخضر داكن",
    "#3A2630" to "عنابي",
    "#F4E7C7" to "عاجي",
    "#FFFFFF" to "أبيض",
    "#D6B45A" to "ذهبي",
    "#E5A15B" to "برتقالي",
    "#5B83B8" to "أزرق"
)

private fun bannerColor(value:String):Color {
    if(value.equals("transparent",true)) return Color.Transparent
    return runCatching { Color(android.graphics.Color.parseColor(value)) }.getOrDefault(Color(0xFF251B11))
}

@Composable
private fun BannerColorPicker(label:String,value:String,allowTransparent:Boolean,onSelect:(String)->Unit) {
    var expanded by remember { mutableStateOf(false) }
    val choices = if(allowTransparent) listOf("transparent" to "شفاف") + bannerColorChoices else bannerColorChoices
    val selectedName = choices.firstOrNull { it.first.equals(value,true) }?.second ?: value
    Column(verticalArrangement=Arrangement.spacedBy(5.dp)) {
        Text(label,color=Muted,fontSize=11.sp,fontWeight=FontWeight.SemiBold)
        Box {
            OutlinedButton(onClick={expanded=true},modifier=Modifier.fillMaxWidth()) {
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                    Surface(color=bannerColor(value),shape=RoundedCornerShape(5.dp),modifier=Modifier.size(22.dp),border=androidx.compose.foundation.BorderStroke(1.dp,Muted)) {}
                    Text(selectedName,modifier=Modifier.weight(1f),color=Color.White)
                    Icon(Icons.Default.ArrowDropDown,null,tint=Gold)
                }
            }
            DropdownMenu(expanded=expanded,onDismissRequest={expanded=false}) {
                choices.forEach { (hex,name) ->
                    DropdownMenuItem(
                        text={
                            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                                Surface(color=bannerColor(hex),shape=RoundedCornerShape(5.dp),modifier=Modifier.size(20.dp),border=androidx.compose.foundation.BorderStroke(1.dp,Muted)) {}
                                Text(name,color=Color.White)
                            }
                        },
                        onClick={onSelect(hex);expanded=false}
                    )
                }
            }
        }
    }
}

@Composable
private fun BannerEditor(value:JSONObject,busy:Boolean,onSave:(JSONObject)->Unit) {
    var message by remember(value) { mutableStateOf(value.optString("message")) }
    var speed by remember(value) { mutableStateOf(value.optString("speed_seconds","20")) }
    var enabled by remember(value) { mutableStateOf(value.optBoolean("enabled")) }
    var bg by remember(value) { mutableStateOf(value.optString("background_color","#251b11")) }
    var fg by remember(value) { mutableStateOf(value.optString("text_color","#f4d99e")) }
    EditorCard("إعدادات الشريط المتحرك") {
        OutlinedTextField(message,{message=it},label={Text("نص الشريط")},modifier=Modifier.fillMaxWidth(),minLines=2)
        OutlinedTextField(speed,{speed=it},label={Text("سرعة الحركة بالثواني")},modifier=Modifier.fillMaxWidth())
        BannerColorPicker("لون خلفية الشريط",bg,true){bg=it}
        BannerColorPicker("لون النص",fg,false){fg=it}
        Column(Modifier.fillMaxWidth().background(Panel2,RoundedCornerShape(12.dp)).padding(12.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
            Text("معاينة مباشرة",color=Muted,fontSize=10.sp)
            Box(Modifier.fillMaxWidth().background(bannerColor(bg),RoundedCornerShape(8.dp)).padding(14.dp)) {
                Text(message.ifBlank { "عقاري AI — المستشار العقاري الذكي" },color=bannerColor(fg),fontWeight=FontWeight.Bold,fontSize=13.sp)
            }
            if(bg=="transparent") Text("الخلفية شفافة وستظهر فوق لون الواجهة.",color=Muted,fontSize=10.sp)
        }
        CheckLine("الشريط مفعّل",enabled){enabled=it}
        SaveButton(busy){onSave(JSONObject().put("message",message).put("speed_seconds",speed.toIntOrNull()?:20).put("enabled",enabled).put("background_color",bg).put("text_color",fg))}
    }
}

@Composable
private fun MaintenanceEditor(value:JSONObject,busy:Boolean,onSave:(JSONObject)->Unit) {
    var enabled by remember(value) { mutableStateOf(value.optBoolean("enabled")) }
    var message by remember(value) { mutableStateOf(value.optString("message")) }
    EditorCard("وضع الصيانة") {
        CheckLine("تفعيل وضع الصيانة",enabled){enabled=it}
        OutlinedTextField(message,{message=it},label={Text("رسالة الصيانة للزوار")},modifier=Modifier.fillMaxWidth(),minLines=3)
        SaveButton(busy){onSave(JSONObject().put("enabled",enabled).put("message",message))}
    }
}

@Composable
private fun CladdingEditor(value:JSONObject,busy:Boolean,onSave:(JSONObject)->Unit) {
    val levels=listOf("ordinary" to "عادي","medium" to "متوسط","premium" to "ممتاز","super_deluxe" to "سوبر ديلوكس")
    val fields=remember(value) { levels.associate { it.first to (value.optJSONObject(it.first) ?: JSONObject()) } }
    val prices=remember(value) { levels.associate { it.first to mutableStateOf(fields[it.first]?.optString("price").orEmpty()) } }
    val confirmed=remember(value) { levels.associate { it.first to mutableStateOf(false) } }
    EditorCard("أسعار الإكساء · الليرة السورية الجديدة فقط") {
        Text(
            "قد تكون الأسعار المحفوظة سابقاً بالدولار أو بالليرة القديمة. أدخل القيمة الصحيحة بالليرة السورية الجديدة لكل مستوى، ثم أكّدها قبل الحفظ.",
            color=Red,fontSize=11.sp,lineHeight=18.sp
        )
        levels.forEach { (key,label) ->
            Text(label,color=Gold,fontWeight=FontWeight.Bold)
            OutlinedTextField(
                prices[key]!!.value,
                { prices[key]!!.value=it; confirmed[key]!!.value=false },
                label={Text("السعر بالليرة السورية الجديدة")},
                modifier=Modifier.fillMaxWidth()
            )
            Row(verticalAlignment=Alignment.CenterVertically) {
                Checkbox(
                    checked=confirmed[key]!!.value,
                    onCheckedChange={confirmed[key]!!.value=it},
                    colors=CheckboxDefaults.colors(checkedColor=Gold)
                )
                Text("أؤكد أن السعر أعلاه بالليرة السورية الجديدة",color=Muted,fontSize=11.sp)
            }
        }
        Button(
            onClick={
                val body=JSONObject()
                levels.forEach { (key,_) ->
                    body.put(key,JSONObject().put("price",prices[key]!!.value.toDoubleOrNull()?:0.0).put("currency","SYP_NEW"))
                }
                onSave(body)
            },
            enabled=!busy && levels.all { (key,_) -> prices[key]!!.value.toDoubleOrNull()?.let { it > 0 } == true && confirmed[key]!!.value },
            modifier=Modifier.fillMaxWidth(),
            colors=ButtonDefaults.buttonColors(containerColor=Gold,contentColor=Color.Black)
        ) {
            if(busy) CircularProgressIndicator(modifier=Modifier.size(18.dp),strokeWidth=2.dp,color=Color.Black)
            else Text("حفظ أسعار الليرة الجديدة")
        }
    }
}
@Composable
private fun AiControlsEditor(value:JSONObject,busy:Boolean,onSave:(JSONObject)->Unit) {
    var edit by remember(value) { mutableStateOf(value.optBoolean("allowEdit")) }
    var delete by remember(value) { mutableStateOf(value.optBoolean("allowDelete")) }
    EditorCard("صلاحيات مهام الذكاء الاصطناعي") {
        CheckLine("السماح بالتعديل",edit){edit=it}
        CheckLine("السماح بالحذف",delete){delete=it}
        SaveButton(busy){onSave(JSONObject().put("allowEdit",edit).put("allowDelete",delete))}
    }
}

@Composable
private fun JsonSettingsEditor(title:String,value:JSONObject,busy:Boolean,onSave:(JSONObject)->Unit) {
    var raw by remember(value) { mutableStateOf(value.toString(2)) }
    EditorCard(title) {
        OutlinedTextField(raw,{raw=it},modifier=Modifier.fillMaxWidth().heightIn(min=160.dp,max=420.dp),label={Text("إعدادات JSON")},minLines=8)
        SaveButton(busy){try{onSave(JSONObject(raw))}catch(_:Exception) {}}
    }
}

@Composable
private fun FeatureCard(value:JSONObject,busy:Boolean,onSave:(JSONObject)->Unit) {
    var enabled by remember(value) { mutableStateOf(value.optBoolean("enabled")) }
    var message by remember(value) { mutableStateOf(value.optString("maintenance_message")) }
    EditorCard(value.optString("label","خدمة")) {
        Text(if(enabled)"الخدمة متاحة" else "الخدمة متوقفة",color=if(enabled) Green else Red)
        CheckLine("تفعيل الخدمة",enabled){enabled=it}
        OutlinedTextField(message,{message=it},label={Text("رسالة الصيانة عند الإيقاف")},modifier=Modifier.fillMaxWidth(),minLines=2)
        SaveButton(busy){onSave(JSONObject().put("feature_key",value.optString("feature_key")).put("enabled",enabled).put("maintenance_message",message))}
    }
}

@Composable
private fun ComplaintCard(value:JSONObject,busy:Boolean,onSave:(JSONObject)->Unit) {
    var status by remember(value) { mutableStateOf(value.optString("status","new")) }
    var reply by remember(value) { mutableStateOf(value.optString("admin_reply")) }
    EditorCard(value.optString("subject","شكوى أو مقترح") + " · #" + value.optString("id")) {
        InfoValueCard("نص الشكوى أو المقترح",value.optString("message").ifBlank { "—" })
        InfoValueCard("صاحب الرسالة",value.optString("name").ifBlank { "—" })
        InfoValueCard("رقم الهاتف",value.optString("phone").ifBlank { "—" })
        Row(horizontalArrangement=Arrangement.spacedBy(5.dp)) {
            listOf("new" to "جديدة","in_progress" to "قيد المعالجة","resolved" to "تمت","closed" to "مغلقة").forEach { (v,l) ->
                FilterChip(selected=status==v,onClick={status=v},label={Text(l,fontSize=10.sp)})
            }
        }
        OutlinedTextField(reply,{reply=it},label={Text("الرد الإداري")},modifier=Modifier.fillMaxWidth(),minLines=2)
        SaveButton(busy){onSave(JSONObject().put("status",status).put("admin_reply",reply))}
    }
}

@Composable
private fun NotificationComposer(busy:Boolean,onSend:(String,String,String,String)->Unit) {
    var title by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var audience by remember { mutableStateOf("all") }
    var phone by remember { mutableStateOf("") }
    EditorCard("إرسال إشعار جديد") {
        OutlinedTextField(title,{title=it},label={Text("عنوان الإشعار")},modifier=Modifier.fillMaxWidth())
        OutlinedTextField(message,{message=it},label={Text("نص الإشعار")},modifier=Modifier.fillMaxWidth(),minLines=3)
        listOf("all" to "الجميع","personal" to "شخصي","business" to "تجاري","specific" to "رقم محدد").forEach { (v,l) ->
            Row(verticalAlignment=Alignment.CenterVertically) {
                RadioButton(audience==v,{audience=v})
                Text(l,color=Color.White,fontSize=12.sp)
            }
        }
        if(audience=="specific") OutlinedTextField(phone,{phone=it},label={Text("رقم الهاتف")},modifier=Modifier.fillMaxWidth())
        SaveButton(busy){onSend(title,message,audience,phone)}
    }
}

@Composable
private fun WarningTemplateEditor(initial:String,busy:Boolean,onSave:(String)->Unit) {
    var value by remember(initial) { mutableStateOf(initial) }
    EditorCard("نموذج تحذير الحسابات المكررة") {
        OutlinedTextField(value,{value=it},label={Text("نص التحذير الذي يصل للمستخدمين")},modifier=Modifier.fillMaxWidth(),minLines=3)
        SaveButton(busy){onSave(value)}
    }
}

@Composable
private fun BusinessCodeCreator(busy:Boolean,onCreate:(Int,Int,Int)->Unit) {
    var duration by remember { mutableStateOf("30") }
    var uses by remember { mutableStateOf("1") }
    var validity by remember { mutableStateOf("30") }
    EditorCard("إنشاء كود تفعيل تجاري") {
        OutlinedTextField(duration,{duration=it},label={Text("مدة التفعيل بالأيام")},modifier=Modifier.fillMaxWidth())
        OutlinedTextField(uses,{uses=it},label={Text("عدد الاستخدامات")},modifier=Modifier.fillMaxWidth())
        OutlinedTextField(validity,{validity=it},label={Text("صلاحية الكود بالأيام")},modifier=Modifier.fillMaxWidth())
        SaveButton(busy){onCreate(duration.toIntOrNull()?:0,uses.toIntOrNull()?:0,validity.toIntOrNull()?:0)}
    }
}

@Composable
private fun ToggleCard(title:String,value:Boolean,onToggle:(Boolean)->Unit) {
    Card(
        modifier=Modifier.fillMaxWidth(),
        shape=RoundedCornerShape(14.dp),
        colors=CardDefaults.cardColors(containerColor=Panel)
    ) {
        Row(
            Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment=Alignment.CenterVertically
        ) {
            Text(title,color=Color.White,modifier=Modifier.weight(1f),fontSize=13.sp,fontWeight=FontWeight.SemiBold)
            Switch(value,onToggle)
        }
    }
}

@Composable
private fun EditorCard(title:String,content:@Composable ColumnScope.()->Unit) {
    Card(Modifier.fillMaxWidth(),shape=RoundedCornerShape(18.dp),colors=CardDefaults.cardColors(containerColor=Panel)) {
        Column(Modifier.padding(15.dp),verticalArrangement=Arrangement.spacedBy(9.dp)) {
            Text(title,color=Gold,fontSize=15.sp,fontWeight=FontWeight.Bold)
            content()
        }
    }
}

@Composable
private fun CheckLine(label:String,checked:Boolean,onChange:(Boolean)->Unit) {
    Row(verticalAlignment=Alignment.CenterVertically) {
        Checkbox(checked,onChange,colors=CheckboxDefaults.colors(checkedColor=Gold))
        Text(label,color=Color.White,fontSize=12.sp)
    }
}

@Composable
private fun SaveButton(busy:Boolean,onClick:()->Unit) {
    Button(onClick=onClick,enabled=!busy,modifier=Modifier.fillMaxWidth(),colors=ButtonDefaults.buttonColors(containerColor=Gold,contentColor=Color.Black)) {
        if(busy) CircularProgressIndicator(modifier=Modifier.size(17.dp),strokeWidth=2.dp,color=Color.Black)
        else { Icon(Icons.Default.Save,null,modifier=Modifier.size(16.dp));Spacer(Modifier.width(6.dp));Text("حفظ ونشر التغييرات",fontWeight=FontWeight.Bold) }
    }
}

@Composable
private fun MetricCard(title:String,value:String) {
    InfoValueCard(title,value,highlight=true)
}

@Composable
private fun InfoValueCard(title:String,value:String,highlight:Boolean=false) {
    Card(
        modifier=Modifier.fillMaxWidth(),
        shape=RoundedCornerShape(14.dp),
        colors=CardDefaults.cardColors(containerColor=Panel2)
    ) {
        Column(
            Modifier.fillMaxWidth().padding(13.dp),
            verticalArrangement=Arrangement.spacedBy(6.dp)
        ) {
            Text(title,color=Muted,fontSize=11.sp,fontWeight=FontWeight.Medium)
            Text(value,color=if(highlight) Gold else Color.White,fontSize=14.sp,fontWeight=FontWeight.SemiBold)
        }
    }
}

@Composable
private fun LoadingCard() {
    Row(Modifier.fillMaxWidth().padding(20.dp),horizontalArrangement=Arrangement.Center,verticalAlignment=Alignment.CenterVertically) {
        CircularProgressIndicator(color=Gold,modifier=Modifier.size(20.dp),strokeWidth=2.dp);Spacer(Modifier.width(10.dp));Text("جارٍ تحميل البيانات...",color=Muted)
    }
}

@Composable
private fun ErrorCard(message:String,onRetry:()->Unit) {
    EditorCard("تعذر تحميل البيانات") { Text(message,color=Red);Button(onClick=onRetry){Text("إعادة المحاولة")} }
}

@Composable
private fun EmptyCard(message:String) {
    EditorCard("لا توجد سجلات") { Text(message,color=Muted) }
}

@Composable
private fun NoticeCard(message:String) {
    EditorCard("نتيجة العملية") { Text(message,color=Color.White,fontSize=12.sp) }
}

@Composable
private fun StatusPill(text:String) {
    val bad=text.contains("محظور")||text.contains("موقوف")||text.contains("مرفوض")||text.contains("مخفي")
    val good=text.contains("منشور")||text.contains("ظاهر")||text.contains("مفعّل")||text.contains("موثّق")||text.contains("نشط")||text.contains("approved")||text.contains("resolved")
    val color=if(bad) Red else if(good) Green else Blue
    Surface(color=color.copy(alpha=0.14f),shape=RoundedCornerShape(30.dp)) {
        Text(text,color=color,fontSize=10.sp,modifier=Modifier.padding(horizontal=9.dp,vertical=5.dp))
    }
}



@Composable
private fun ContactLeadCard(lead:JSONObject) {
    val context=LocalContext.current
    val source=if(lead.optString("source")=="market") "السوق العقاري" else "اطلب وخليهم يتنافسوا"
    val method=if(lead.optString("contact_method")=="call") "ضغط زر الاتصال" else "ضغط زر الواتساب"
    fun dial(phone:String) {
        val normalized=phone.trim().replace(Regex("[^0-9+]"),"").replace(Regex("(?!^)[+]"),"")
        if(normalized.isNotBlank()) context.startActivity(Intent(Intent.ACTION_DIAL,Uri.parse("tel:"+Uri.encode(normalized))))
    }
    EditorCard(lead.optString("subject","تواصل عقاري")+" · #"+lead.optString("id")) {
        Text(source+" · "+method,color=Gold,fontSize=11.sp)
        Text("الزبون: "+lead.optString("customer_name","زائر غير مسجل")+" · "+lead.optString("customer_phone","لم يُسجّل رقم"),color=Color.White,fontSize=12.sp)
        Text("المكتب: "+lead.optString("office_name","غير محدد")+" · "+lead.optString("office_phone","لا يوجد رقم"),color=Muted,fontSize=11.sp)
        val officePhone=lead.optString("office_phone")
        val customerPhone=lead.optString("customer_phone")
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick={dial(officePhone)},enabled=officePhone.isNotBlank(),modifier=Modifier.weight(1f)){Text("اتصال بالمكتب")}
            Button(onClick={dial(customerPhone)},enabled=customerPhone.isNotBlank(),modifier=Modifier.weight(1f),colors=ButtonDefaults.buttonColors(containerColor=Gold,contentColor=Bg)){Text("اتصال بالزبون")}
        }
    }
}

@Composable
private fun ExchangeScheduleEditor(data:JSONObject,busy:Boolean,onSave:(Boolean,List<String>)->Unit,onSendNow:()->Unit) {
    var enabled by remember(data) { mutableStateOf(data.optJSONObject("settings")?.optBoolean("enabled",false) ?: false) }
    val times= remember(data) { mutableStateListOf<String>().apply {
        val arr=data.optJSONObject("settings")?.optJSONArray("times") ?: JSONArray()
        for(i in 0 until arr.length()) add(arr.optString(i))
    } }
    val lastSent=data.optString("last_sent_key","لم يُرسل تلقائياً بعد")
    EditorCard("جدولة إشعارات سعر الصرف") {
        Text("توقيت دمشق · يمكن تحديد عدة مواعيد يومية لإرسال سعر الشراء والمبيع.",color=Muted,fontSize=11.sp)
        Row(verticalAlignment=Alignment.CenterVertically) {
            Text("تفعيل الإرسال التلقائي",modifier=Modifier.weight(1f),color=Color.White)
            Switch(checked=enabled,onCheckedChange={enabled=it})
        }
        times.forEachIndexed { index,value ->
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value,{times[index]=it},label={Text("موعد "+(index+1)+" (HH:mm)")},singleLine=true,modifier=Modifier.weight(1f))
                OutlinedButton(onClick={times.removeAt(index)},enabled=!busy) { Text("حذف") }
            }
        }
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick={if(times.size<12) times.add("09:00")},enabled=!busy&&times.size<12,modifier=Modifier.weight(1f)){Text("إضافة موعد")}
            Button(onClick={onSave(enabled,times.toList())},enabled=!busy,modifier=Modifier.weight(1f),colors=ButtonDefaults.buttonColors(containerColor=Gold,contentColor=Bg)){Text("حفظ الجدول")}
        }
        OutlinedButton(onClick=onSendNow,enabled=!busy,modifier=Modifier.fillMaxWidth()){Text("إرسال سعر الصرف الآن")}
        Text("آخر إرسال: "+lastSent,color=Muted,fontSize=10.sp)
    }
}

@Composable
private fun CoBrokingSettingsEditor(settings:JSONObject,busy:Boolean,onSave:(Boolean,Boolean,String)->Unit) {
    var enabled by remember(settings) { mutableStateOf(settings.optBoolean("enabled",false)) }
    var comingSoon by remember(settings) { mutableStateOf(settings.optBoolean("comingSoon",false)) }
    var notice by remember(settings) { mutableStateOf(settings.optString("notice")) }
    EditorCard("إعدادات شبكة التحالفات العقارية") {
        Row(verticalAlignment=Alignment.CenterVertically) { Text("تفعيل الشبكة",modifier=Modifier.weight(1f));Switch(enabled,{enabled=it}) }
        Row(verticalAlignment=Alignment.CenterVertically) { Text("عرض قريباً",modifier=Modifier.weight(1f));Switch(comingSoon,{comingSoon=it}) }
        OutlinedTextField(notice,{notice=it},label={Text("رسالة التنبيه")},modifier=Modifier.fillMaxWidth(),minLines=2)
        Button(onClick={onSave(enabled,comingSoon,notice)},enabled=!busy,modifier=Modifier.fillMaxWidth(),colors=ButtonDefaults.buttonColors(containerColor=Gold,contentColor=Bg)){Text("حفظ إعدادات الشبكة")}
    }
}

@Composable
private fun EmployeeCreator(busy:Boolean,onCreate:(String,String,String,JSONObject)->Unit) {
    var username by remember { mutableStateOf("") }
    var displayName by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    val permissions= remember { mutableStateMapOf<String,Boolean>() }
    EditorCard("إنشاء حساب موظف") {
        OutlinedTextField(username,{username=it},label={Text("اسم المستخدم")},singleLine=true,modifier=Modifier.fillMaxWidth())
        OutlinedTextField(displayName,{displayName=it},label={Text("اسم الموظف")},singleLine=true,modifier=Modifier.fillMaxWidth())
        OutlinedTextField(password,{password=it},label={Text("كلمة المرور")},singleLine=true,visualTransformation=PasswordVisualTransformation(),modifier=Modifier.fillMaxWidth())
        Text("الأقسام المسموحة",color=Gold,fontWeight=FontWeight.Bold,fontSize=12.sp)
        sections.filter { it.id !in setOf("employees","coBroking") }.forEach { section ->
            Row(verticalAlignment=Alignment.CenterVertically) {
                Checkbox(checked=permissions[section.id] ?: false,onCheckedChange={permissions[section.id]=it})
                Text(section.title,color=Color.White,fontSize=12.sp)
            }
        }
        Button(onClick={
            val map=JSONObject()
            permissions.forEach { (key,value)->if(value) map.put(key,JSONObject().put("view",true)) }
            onCreate(username.trim(),displayName.trim(),password,map)
            username="";displayName="";password="";permissions.clear()
        },enabled=!busy&&username.isNotBlank()&&password.length>=10,modifier=Modifier.fillMaxWidth(),colors=ButtonDefaults.buttonColors(containerColor=Gold,contentColor=Bg)){Text("إنشاء حساب الموظف")}
    }
}

@Composable
private fun DowngradeRequestCard(request:JSONObject,busy:Boolean,onReview:(String,String)->Unit) {
    var note by remember(request.optString("id")) { mutableStateOf("") }
    val status=request.optString("status")
    EditorCard(request.optString("user_name","طلب تحويل الحساب")+" · #"+request.optString("id")) {
        Text("الهاتف: "+request.optString("phone"),color=Muted,fontSize=11.sp)
        Text("السبب: "+request.optString("reason","لم يذكر"),color=Color.White,fontSize=12.sp)
        Text("الحالة: "+displayStatus(status),color=if(status=="pending") Gold else Muted,fontSize=11.sp)
        if(status=="pending") {
            OutlinedTextField(note,{note=it},label={Text("ملاحظة الإدارة / سبب الرفض")},modifier=Modifier.fillMaxWidth())
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                Button(onClick={onReview("approve",note)},enabled=!busy,modifier=Modifier.weight(1f),colors=ButtonDefaults.buttonColors(containerColor=Gold,contentColor=Bg)){Text("موافقة")}
                Button(onClick={onReview("reject",note)},enabled=!busy,modifier=Modifier.weight(1f),colors=ButtonDefaults.buttonColors(containerColor=Red,contentColor=Bg)){Text("رفض")}
            }
        }
    }
}


@Composable
private fun SupportCenter(token:String,api:AdminApi) {
    val scope= rememberCoroutineScope()
    val context= LocalContext.current
    var tab by remember { mutableStateOf("current") }
    var filter by remember { mutableStateOf("all") }
    var threads by remember { mutableStateOf(JSONArray()) }
    var archives by remember { mutableStateOf(JSONArray()) }
    var selected by remember { mutableStateOf<JSONObject?>(null) }
    var selectedArchive by remember { mutableStateOf<JSONObject?>(null) }
    var messages by remember { mutableStateOf(JSONArray()) }
    var reply by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var chatStatus by remember { mutableStateOf("open") }
    suspend fun loadThreads() {
        busy=true;error=""
        try { threads=api.request("/api/admin/support-chats?status="+filter,token).optJSONArray("threads") ?: JSONArray() }
        catch(e:Exception){error=e.message ?: "تعذر تحميل المحادثات"}
        finally { busy=false }
    }
    suspend fun loadArchives() {
        busy=true;error=""
        try { archives=api.request("/api/admin/support-chat-archives",token).optJSONArray("archives") ?: JSONArray() }
        catch(e:Exception){error=e.message ?: "تعذر تحميل الأرشيف"}
        finally { busy=false }
    }
    suspend fun openThread(thread:JSONObject) {
        selected=thread;busy=true;error=""
        try {
            val result=api.request("/api/admin/support-chats/"+thread.optString("id")+"/messages",token)
            messages=result.optJSONArray("messages") ?: JSONArray()
            chatStatus=result.optJSONObject("thread")?.optString("status","open") ?: thread.optString("status","open")
        } catch(e:Exception){error=e.message ?: "تعذر فتح المحادثة"}
        finally {busy=false}
    }
    suspend fun sendReply(status:String?=null) {
        val thread=selected ?: return
        if(reply.isBlank() && status==null) return
        busy=true;error=""
        try {
            api.request("/api/admin/support-chats/"+thread.optString("id")+"/reply",token,"POST",JSONObject().put("message",reply.trim()).put("status",status?.let{org.json.JSONObject.wrap(it)} ?: JSONObject.NULL))
            reply=""
            val result=api.request("/api/admin/support-chats/"+thread.optString("id")+"/messages",token)
            messages=result.optJSONArray("messages") ?: JSONArray()
            chatStatus=result.optJSONObject("thread")?.optString("status",chatStatus) ?: chatStatus
            loadThreads()
        } catch(e:Exception){error=e.message ?: "تعذر تنفيذ الإجراء"}
        finally {busy=false}
    }
    var recorder by remember { mutableStateOf<MediaRecorder?>(null) }
    var recording by remember { mutableStateOf(false) }
    var audioFile by remember { mutableStateOf<File?>(null) }
    fun beginAudioRecording() {
        try {
            val file=File(context.cacheDir,"aqari-support-"+System.currentTimeMillis()+".m4a")
            val mediaRecorder=MediaRecorder()
            mediaRecorder.setAudioSource(MediaRecorder.AudioSource.MIC)
            mediaRecorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            mediaRecorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            mediaRecorder.setAudioEncodingBitRate(96000)
            mediaRecorder.setAudioSamplingRate(44100)
            mediaRecorder.setOutputFile(file.absolutePath)
            mediaRecorder.prepare();mediaRecorder.start()
            recorder=mediaRecorder;audioFile=file;recording=true;error=""
        } catch(e:Exception) { recorder?.release();recorder=null;recording=false;error=e.message ?: "تعذر بدء التسجيل" }
    }
    val audioPermission=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if(granted) beginAudioRecording() else error="يلزم السماح باستخدام الميكروفون لتسجيل الرد الصوتي."
    }
    fun stopAndSendAudio() {
        val file=audioFile;val activeRecorder=recorder
        try { activeRecorder?.stop() } catch(e:Exception) { error="التسجيل قصير جداً أو تعذر حفظه." }
        finally { activeRecorder?.release();recorder=null;recording=false }
        if(file!=null&&file.exists()&&file.length()>0) scope.launch {
            val thread=selected ?: return@launch
            busy=true
            try {
                val audioBytes=file.readBytes()
                if(audioBytes.size>5*1024*1024) throw IllegalStateException("الحد الأقصى لحجم التسجيل 5 ميغابايت")
                val media=JSONObject().put("type","audio").put("mime_type","audio/mp4").put("file_name","voice-note.m4a").put("data_base64",Base64.encodeToString(audioBytes,Base64.NO_WRAP))
                api.request("/api/admin/support-chats/"+thread.optString("id")+"/media",token,"POST",JSONObject().put("media",media))
                val result=api.request("/api/admin/support-chats/"+thread.optString("id")+"/messages",token)
                messages=result.optJSONArray("messages") ?: JSONArray()
                loadThreads()
            } catch(e:Exception){error=e.message ?: "تعذر إرسال التسجيل"}
            finally {busy=false;file.delete()}
        }
    }
    val imagePicker= rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if(uri!=null) scope.launch {
            val thread=selected ?: return@launch
            busy=true;error=""
            try {
                val bytes=context.contentResolver.openInputStream(uri)?.use{it.readBytes()} ?: throw IllegalStateException("تعذرت قراءة الصورة")
                if(bytes.size>5*1024*1024) throw IllegalStateException("الحد الأقصى لحجم الصورة 5 ميغابايت")
                val media=JSONObject().put("type","image").put("mime_type",context.contentResolver.getType(uri) ?: "image/jpeg").put("file_name","admin-image").put("data_base64",Base64.encodeToString(bytes,Base64.NO_WRAP))
                api.request("/api/admin/support-chats/"+thread.optString("id")+"/media",token,"POST",JSONObject().put("media",media))
                val result=api.request("/api/admin/support-chats/"+thread.optString("id")+"/messages",token)
                messages=result.optJSONArray("messages") ?: JSONArray()
                loadThreads()
            } catch(e:Exception){error=e.message ?: "تعذر إرسال الصورة"}
            finally {busy=false}
        }
    }
    LaunchedEffect(Unit) { loadThreads() }
    EditorCard("محادثات الدعم المباشر") {
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            Button(onClick={tab="current";scope.launch{loadThreads()}},modifier=Modifier.weight(1f),colors=ButtonDefaults.buttonColors(containerColor=if(tab=="current") Gold else Panel2,contentColor=if(tab=="current") Bg else Color.White)){Text("المحادثات الحالية")}
            Button(onClick={tab="archive";scope.launch{loadArchives()}},modifier=Modifier.weight(1f),colors=ButtonDefaults.buttonColors(containerColor=if(tab=="archive") Gold else Panel2,contentColor=if(tab=="archive") Bg else Color.White)){Text("الأرشيف")}
        }
        if(tab=="current") {
            Row(horizontalArrangement=Arrangement.spacedBy(6.dp),verticalAlignment=Alignment.CenterVertically) {
                listOf("all" to "الكل","open" to "مفتوحة","closed" to "مغلقة").forEach { (value,label) ->
                    FilterChip(selected=filter==value,onClick={filter=value;scope.launch{loadThreads()}},label={Text(label)})
                }
                IconButton(onClick={scope.launch{loadThreads()}}) { Icon(Icons.Default.Refresh,null,tint=Gold) }
            }
            Text("المحادثات غير المقروءة تظهر أولاً وفق ترتيب الخادم.",color=Muted,fontSize=10.sp)
            if(threads.length()==0&&!busy) Text("لا توجد محادثات ضمن هذا الاختيار.",color=Muted)
            for(i in 0 until threads.length()) {
                val thread=threads.optJSONObject(i) ?: JSONObject()
                Card(onClick={scope.launch{openThread(thread)}},modifier=Modifier.fillMaxWidth(),colors=CardDefaults.cardColors(containerColor=Panel2),shape=RoundedCornerShape(13.dp)) {
                    Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(5.dp)) {
                        Row(verticalAlignment=Alignment.CenterVertically) {
                            Text(thread.optString("subject","محادثة دعم")+" · #"+thread.optString("id"),modifier=Modifier.weight(1f),color=Gold,fontWeight=FontWeight.Bold,fontSize=13.sp)
                            StatusPill(if(thread.optBoolean("admin_unread")) "رسالة جديدة" else displayStatus(thread.optString("status")))
                        }
                        Text(thread.optString("user_name","مستخدم")+" · "+thread.optString("user_phone"),color=Muted,fontSize=11.sp)
                        Text(thread.optString("last_message","لا توجد معاينة"),color=Color.White,fontSize=12.sp,maxLines=2)
                        Text(thread.optString("updated_at"),color=Muted,fontSize=9.sp)
                    }
                }
            }
        } else {
            if(archives.length()==0&&!busy) Text("لا توجد محادثات مؤرشفة حتى الآن.",color=Muted)
            for(i in 0 until archives.length()) {
                val archive=archives.optJSONObject(i) ?: JSONObject()
                Card(onClick={
                    scope.launch {
                        busy=true;error=""
                        try { selectedArchive=api.request("/api/admin/support-chat-archives/"+archive.optString("id"),token).optJSONObject("archive") ?: JSONObject() }
                        catch(e:Exception){error=e.message ?: "تعذر فتح الأرشيف"}
                        finally{busy=false}
                    }
                },modifier=Modifier.fillMaxWidth(),colors=CardDefaults.cardColors(containerColor=Panel2),shape=RoundedCornerShape(13.dp)) {
                    Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(5.dp)) {
                        Text(archive.optString("subject","محادثة دعم")+" · #"+archive.optString("original_thread_id"),color=Gold,fontWeight=FontWeight.Bold)
                        Text(archive.optString("user_name","مستخدم")+" · "+archive.optString("user_phone"),color=Muted,fontSize=11.sp)
                        Text(archive.optString("last_message",""),color=Color.White,fontSize=12.sp,maxLines=2)
                        Text("عدد الرسائل: "+archive.optString("message_count")+" · "+archive.optString("archived_at"),color=Muted,fontSize=9.sp)
                    }
                }
            }
        }
        if(busy) LinearProgressIndicator(modifier=Modifier.fillMaxWidth(),color=Gold)
        if(error.isNotBlank()) Text(error,color=Red,fontSize=11.sp)
    }
    if(selected!=null) {
        val thread=selected!!
        AlertDialog(onDismissRequest={selected=null},containerColor=Panel,title={Text(thread.optString("subject","محادثة الدعم")+" · #"+thread.optString("id"),color=Gold)},text={
            Column(Modifier.heightIn(max=520.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                Text(thread.optString("user_name","مستخدم")+" · "+thread.optString("user_phone"),color=Muted,fontSize=10.sp)
                LazyColumn(Modifier.weight(1f,true),verticalArrangement=Arrangement.spacedBy(7.dp)) {
                    items(messages.length()) { i ->
                        val message=messages.optJSONObject(i) ?: JSONObject()
                        SupportMessageBubble(message,token,api)
                    }
                }
                if(chatStatus!="closed") {
                    OutlinedTextField(reply,{reply=it},modifier=Modifier.fillMaxWidth(),label={Text("اكتب ردك للمستخدم")},minLines=2,maxLines=4)
                    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick={imagePicker.launch("image/*")},enabled=!busy&&!recording,modifier=Modifier.weight(1f)){Text("إرفاق صورة")}
                        OutlinedButton(onClick={
                            if(recording) stopAndSendAudio()
                            else if(ContextCompat.checkSelfPermission(context,Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED) beginAudioRecording()
                            else audioPermission.launch(Manifest.permission.RECORD_AUDIO)
                        },enabled=!busy,modifier=Modifier.weight(1f)){Text(if(recording) "إيقاف وإرسال الصوت" else "تسجيل صوتي")}
                        Button(onClick={scope.launch{sendReply()}},enabled=!busy&&reply.isNotBlank(),modifier=Modifier.weight(1f),colors=ButtonDefaults.buttonColors(containerColor=Gold,contentColor=Bg)){Text("إرسال الرد")}
                    }
                } else Text("المحادثة مغلقة. أعد فتحها للرد.",color=Muted,fontSize=11.sp)
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick={scope.launch{sendReply(if(chatStatus=="closed") "open" else "closed")}},enabled=!busy,modifier=Modifier.weight(1f)){Text(if(chatStatus=="closed") "إعادة فتح المحادثة" else "إغلاق المحادثة")}
                    TextButton(onClick={selected=null}){Text("إغلاق البطاقة",color=Gold)}
                }
                if(error.isNotBlank()) Text(error,color=Red,fontSize=10.sp)
            }
        },confirmButton={})
    }
    if(selectedArchive!=null) {
        val archive=selectedArchive!!
        AlertDialog(onDismissRequest={selectedArchive=null},containerColor=Panel,title={Text(archive.optString("subject","محادثة مؤرشفة"),color=Gold)},text={
            Column(Modifier.heightIn(max=500.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                Text("#"+archive.optString("original_thread_id")+" · "+archive.optString("user_name")+" · "+archive.optString("user_phone"),color=Muted,fontSize=10.sp)
                val archivedMessages=archive.optJSONArray("messages") ?: JSONArray()
                LazyColumn(Modifier.weight(1f,true),verticalArrangement=Arrangement.spacedBy(7.dp)) {
                    items(archivedMessages.length()) { i -> SupportMessageBubble(archivedMessages.optJSONObject(i) ?: JSONObject(),token,api) }
                }
            }
        },confirmButton={TextButton(onClick={selectedArchive=null}){Text("إغلاق",color=Gold)}})
    }
}

@Composable
private fun SupportMessageBubble(message:JSONObject,token:String,api:AdminApi) {
    val admin=message.optString("sender_role")=="admin"
    Surface(color=if(admin) GoldDark else Panel2,shape=RoundedCornerShape(12.dp)) {
        Column(Modifier.fillMaxWidth().padding(10.dp),verticalArrangement=Arrangement.spacedBy(5.dp)) {
            Text(if(admin) "إدارة عقاري AI" else "المستخدم",color=Gold,fontSize=10.sp,fontWeight=FontWeight.Bold)
            when(message.optString("message_type")) {
                "image" -> SupportImageAttachment(message.optString("media_id"),token,api)
                "audio" -> SupportAudioAttachment(message.optString("media_id"),token,api)
                else -> Text(message.optString("message"),color=Color.White,fontSize=12.sp)
            }
            Text(message.optString("created_at"),color=Muted,fontSize=9.sp)
        }
    }
}

@Composable
private fun SupportImageAttachment(id:String,token:String,api:AdminApi) {
    var bitmap by remember(id) { mutableStateOf<android.graphics.Bitmap?>(null) }
    var error by remember(id) { mutableStateOf(false) }
    LaunchedEffect(id) {
        if(id.isNotBlank()) try { val bytes=api.requestBytes("/api/admin/support-chat/media/"+id,token);bitmap=BitmapFactory.decodeByteArray(bytes,0,bytes.size) } catch(_:Exception){error=true}
    }
    if(bitmap!=null) Image(bitmap!!.asImageBitmap(),contentDescription="صورة مرفقة",modifier=Modifier.fillMaxWidth().heightIn(max=220.dp))
    else Text(if(error) "تعذر تحميل الصورة المرفقة" else "جاري تحميل الصورة...",color=Muted,fontSize=10.sp)
}



@Composable
private fun SupportAudioAttachment(id:String,token:String,api:AdminApi) {
    val context=LocalContext.current
    var player by remember(id) { mutableStateOf<MediaPlayer?>(null) }
    var ready by remember(id) { mutableStateOf(false) }
    var playing by remember(id) { mutableStateOf(false) }
    var error by remember(id) { mutableStateOf(false) }
    LaunchedEffect(id) {
        if(id.isNotBlank()) try {
            val bytes=api.requestBytes("/api/admin/support-chat/media/"+id,token)
            val file=File(context.cacheDir,"aqari-audio-"+id+".m4a")
            file.writeBytes(bytes)
            val p=MediaPlayer()
            p.setDataSource(file.absolutePath)
            p.setOnPreparedListener { ready=true }
            p.setOnCompletionListener { playing=false;p.seekTo(0) }
            p.prepareAsync();player=p
        } catch(e:Exception){error=true}
    }
    DisposableEffect(id) { onDispose { player?.release();player=null } }
    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
        IconButton(enabled=ready,onClick={
            val p=player ?: return@IconButton
            if(p.isPlaying){p.pause();playing=false}else{p.start();playing=true}
        }) { Icon(if(playing) Icons.Default.Pause else Icons.Default.PlayArrow,null,tint=Gold) }
        Text(when { error->"تعذر تحميل التسجيل الصوتي";ready->"رسالة صوتية";else->"جاري تحميل التسجيل الصوتي..." },color=Color.White,fontSize=11.sp)
    }
}

@Composable
private fun EmployeeManager(employees:JSONArray,token:String,api:AdminApi,busy:Boolean,onRefresh:()->Unit) {
    val scope= rememberCoroutineScope()
    val context= LocalContext.current
    var username by remember { mutableStateOf("") }
    var displayName by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var editId by remember { mutableStateOf<String?>(null) }
    var active by remember { mutableStateOf(true) }
    var permissions by remember { mutableStateOf(JSONObject()) }
    var notice by remember { mutableStateOf("") }
    var credentialText by remember { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    fun reset() { username="";displayName="";password="";editId=null;active=true;permissions=JSONObject();notice="" }
    fun copy(value:String) {
        val clipboard=context.getSystemService(ClipboardManager::class.java)
        clipboard?.setPrimaryClip(ClipData.newPlainText("بيانات موظف عقاري AI",value))
        notice="تم نسخ البيانات."
    }
    EditorCard(if(editId==null) "إنشاء حساب موظف" else "تعديل حساب الموظف") {
        OutlinedTextField(username,{username=it},label={Text("اسم المستخدم")},singleLine=true,enabled=editId==null,modifier=Modifier.fillMaxWidth())
        OutlinedTextField(displayName,{displayName=it},label={Text("اسم الموظف")},singleLine=true,modifier=Modifier.fillMaxWidth())
        OutlinedTextField(password,{password=it},label={Text(if(editId==null) "كلمة المرور (10 أحرف على الأقل)" else "كلمة مرور جديدة (اختياري)")},singleLine=true,visualTransformation=PasswordVisualTransformation(),modifier=Modifier.fillMaxWidth())
        if(editId!=null) Row(verticalAlignment=Alignment.CenterVertically) { Text("الحساب نشط",modifier=Modifier.weight(1f),color=Color.White);Switch(active,{active=it}) }
        Text("الأقسام المسموحة",color=Gold,fontWeight=FontWeight.Bold,fontSize=12.sp)
        sections.filter { it.id!="employees" && it.id!="coBroking" }.forEach { section ->
            val checked=permissions.optJSONObject(section.id)?.optBoolean("view",false) ?: false
            Row(verticalAlignment=Alignment.CenterVertically) {
                Checkbox(checked=checked,onCheckedChange={value ->
                    val updated=JSONObject(permissions.toString())
                    if(value) updated.put(section.id,JSONObject().put("view",true)) else updated.remove(section.id)
                    permissions=updated
                },colors=CheckboxDefaults.colors(checkedColor=Gold))
                Text(section.title,color=Color.White,fontSize=12.sp)
            }
        }
        if(notice.isNotBlank()) Text(notice,color=if(notice.startsWith("تم")) Green else Red,fontSize=11.sp)
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            Button(onClick={
                saving=true;notice=""
                scope.launch {
                    try {
                        if(editId==null) {
                            if(password.length<10) throw IllegalArgumentException("كلمة المرور يجب ألا تقل عن 10 أحرف.")
                            api.request("/api/admin/employees",token,"POST",JSONObject().put("username",username.trim()).put("display_name",displayName.trim()).put("password",password).put("permissions",permissions))
                            credentialText="اسم المستخدم: "+username.trim()+"\nكلمة المرور: "+password+"\nرابط الدخول: https://aqari-backend-b6sk.onrender.com/ops-room-7f2a9c?aqari_admin_event_id=21"
                            notice="تم إنشاء الحساب. انسخ بيانات الدخول واحتفظ بها."
                        } else {
                            val body=JSONObject().put("display_name",displayName.trim()).put("permissions",permissions).put("is_active",active)
                            if(password.isNotBlank()) body.put("password",password)
                            api.request("/api/admin/employees/"+editId,token,"PUT",body)
                            notice="تم حفظ تعديلات الموظف."
                        }
                        val savedNotice=notice
                        reset()
                        notice=savedNotice
                        onRefresh()
                    } catch(e:Exception) { notice=e.message ?: "تعذر حفظ الحساب" }
                    finally { saving=false }
                }
            },enabled=!saving&&!busy&&username.isNotBlank()&&displayName.isNotBlank()&&(editId!=null||password.length>=10),modifier=Modifier.weight(1f),colors=ButtonDefaults.buttonColors(containerColor=Gold,contentColor=Bg)) {
                if(saving) CircularProgressIndicator(Modifier.size(16.dp),strokeWidth=2.dp,color=Bg) else Text(if(editId==null) "إنشاء الموظف" else "حفظ التعديلات")
            }
            OutlinedButton(onClick={reset()},enabled=!saving){Text("تفريغ")}
        }
    }
    if(credentialText.isNotBlank()) EditorCard("بيانات الحساب الجديد — احفظها الآن") {
        Text(credentialText,color=Color.White,fontSize=12.sp)
        Button(onClick={copy(credentialText)},modifier=Modifier.fillMaxWidth(),colors=ButtonDefaults.buttonColors(containerColor=Gold,contentColor=Bg)){Text("نسخ الحساب بالكامل")}
        
    }
    EditorCard("حسابات الموظفين") {
        if(employees.length()==0) Text("لا توجد حسابات موظفين حتى الآن.",color=Muted)
        for(i in 0 until employees.length()) {
            val employee=employees.optJSONObject(i) ?: JSONObject()
            val id=employee.optString("id")
            val isActive=employee.optBoolean("is_active",true)
            Card(Modifier.fillMaxWidth(),colors=CardDefaults.cardColors(containerColor=Panel2),shape=RoundedCornerShape(12.dp)) {
                Column(Modifier.padding(11.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        Text(employee.optString("display_name",employee.optString("username")),modifier=Modifier.weight(1f),color=Gold,fontWeight=FontWeight.Bold)
                        StatusPill(if(isActive) "نشط" else "موقوف")
                    }
                    Text("اسم الدخول: "+employee.optString("username")+" · الصلاحيات: "+(employee.optJSONObject("permissions")?.length() ?: 0),color=Muted,fontSize=10.sp)
                    Row(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(onClick={
                            username=employee.optString("username");displayName=employee.optString("display_name");password=""
                            editId=id;active=isActive;permissions=JSONObject(employee.optJSONObject("permissions")?.toString() ?: "{}")
                        },modifier=Modifier.weight(1f)){Text("تعديل الصلاحيات")}
                        OutlinedButton(onClick={scope.launch {
                            try { api.request("/api/admin/employees/"+id,token,"PUT",JSONObject().put("display_name",employee.optString("display_name")).put("permissions",employee.optJSONObject("permissions") ?: JSONObject()).put("is_active",!isActive));onRefresh() }
                            catch(e:Exception){notice=e.message ?: "تعذر تحديث الحالة"}
                        }},modifier=Modifier.weight(1f)){Text(if(isActive) "إيقاف" else "تفعيل")}
                        IconButton(onClick={scope.launch {
                            try { api.request("/api/admin/employees/"+id,token,"DELETE");onRefresh() }
                            catch(e:Exception){notice=e.message ?: "تعذر حذف الموظف"}
                        }}){Icon(Icons.Default.Delete,null,tint=Red)}
                    }
                }
            }
        }
    }
}


private fun defaultRecord(section:String):JSONObject = when(section) {
    "ads" -> JSONObject().put("tag","إعلان").put("title","").put("description","").put("image_url","").put("button_text","اعرف المزيد").put("target_url","https://").put("active",true).put("sort_order",0).put("duration_days",30)
    "offices" -> JSONObject().put("name","").put("phone","").put("alternate_phone","").put("whatsapp","").put("region","").put("address","").put("contact_person","").put("email","").put("website","").put("facebook_url","").put("instagram_url","").put("map_url","").put("logo_url","").put("working_hours","").put("description","").put("is_verified",true).put("is_featured",false)
    "popups" -> JSONObject().put("title","").put("message","").put("image_url","").put("button_text","اعرف المزيد").put("target_url","").put("page_scope","all").put("delay_seconds",2).put("duration_seconds",10).put("repeat_interval_seconds",20).put("frequency","once_per_session").put("active",true)
    "releases" -> JSONObject().put("version","").put("title","").put("notes","").put("release_type","stable").put("published",true)
    "market" -> JSONObject().put("title","").put("property_type","شقة").put("listing_type","بيع").put("governorate","").put("city","").put("address","").put("area_m2",0).put("price",0).put("currency","SYP_NEW").put("description","").put("contact_name","").put("contact_phone","").put("whatsapp","").put("images",JSONArray())
    else -> JSONObject()
}

private fun flatten(o:JSONObject,prefix:String=""):List<Pair<String,String>> {
    val result=mutableListOf<Pair<String,String>>()
    o.keys().forEach { k ->
        val v=o.opt(k)
        val label=if(prefix.isBlank()) displayName(k) else prefix+" · "+displayName(k)
        if(v is JSONObject) result.addAll(flatten(v,label))
        else if(v !is JSONArray) result.add(label to formatValue(k,v))
    }
    return result
}

private fun displayStatus(s:String):String = when(s) {
    "pending"->"بانتظار المراجعة";"approved"->"منشور";"rejected"->"مرفوض";"hidden"->"مخفي";"sold"->"مباع";"rented"->"مؤجر";"open"->"مفتوح";"closed"->"مغلق";"accepted"->"مقبول";"new"->"جديد";"in_progress"->"قيد المعالجة";"resolved"->"تمت المعالجة";else->s
}

private val labels=mapOf(
    "id" to "المعرّف","name" to "الاسم","title" to "العنوان","description" to "الوصف","message" to "الرسالة",
    "image_url" to "رابط صورة الإعلان","logo_url" to "رابط شعار المكتب","target_url" to "الرابط عند الضغط","button_text" to "نص الزر",
    "sort_order" to "ترتيب الظهور","duration_days" to "مدة العرض بالأيام","page_scope" to "مكان الظهور",
    "delay_seconds" to "تأخير الظهور بالثواني","duration_seconds" to "مدة العرض بالثواني","repeat_interval_seconds" to "الفاصل بين مرات الظهور",
    "frequency" to "تكرار الظهور","page_scope" to "مكان الظهور","account_type" to "نوع الحساب",
    "phone_count" to "عدد الحسابات المرتبطة","phones" to "أرقام الحسابات","platforms" to "أنواع الأجهزة","last_seen" to "آخر نشاط",
    "status" to "الحالة","type" to "النوع","created_at" to "تاريخ الإنشاء","updated_at" to "آخر تحديث",
    "phone" to "الهاتف","alternate_phone" to "هاتف بديل","whatsapp" to "واتساب","email" to "البريد الإلكتروني",
    "username" to "اسم المستخدم","role" to "الصلاحية","active" to "التفعيل","enabled" to "التفعيل",
    "published" to "النشر","approved" to "القبول","verified" to "التوثيق","is_verified" to "التوثيق",
    "is_featured" to "مميّز","is_suspended" to "حالة الحساب","price" to "السعر","currency" to "العملة",
    "address" to "العنوان","office_name" to "اسم المكتب","owner_name" to "اسم المالك","property_title" to "العقار",
    "property_type" to "نوع العقار","governorate" to "المحافظة","region" to "المنطقة","area_m2" to "المساحة م²",
    "details" to "التفاصيل","version" to "الإصدار","release_type" to "نوع الإصدار","notes" to "ملاحظات الإصدار",
    "download_count" to "مرات التحميل","count" to "العدد","total" to "الإجمالي","category" to "التصنيف",
    "subject" to "الموضوع","admin_reply" to "رد الإدارة","recipient_phone" to "رقم المستلم","recipient_name" to "اسم المستلم",
    "buyer_name" to "اسم المشتري","buyer_phone" to "هاتف المشتري","requester_type" to "نوع الحساب","offers" to "العروض",
    "properties" to "العقارات","users" to "المستخدمون","agencies" to "المكاتب","ads" to "الإعلانات",
    "complaints" to "الشكاوى","settings" to "الإعدادات","recent" to "أحدث السجلات","logs" to "سجل العمليات",
    "requests" to "الطلبات","data" to "البيانات","results" to "النتائج","items" to "العناصر","releases" to "الإصدارات",
    "stats" to "الإحصائيات","maintenance" to "الصيانة","tag" to "التصنيف الإعلاني","button_text" to "نص الزر",
    "target_url" to "رابط الوجهة","sort_order" to "ترتيب الظهور","duration_days" to "مدة العرض بالأيام",
    "expires_at" to "تاريخ الانتهاء","contact_person" to "الشخص المسؤول","website" to "الموقع الإلكتروني",
    "facebook_url" to "فيسبوك","instagram_url" to "إنستغرام","map_url" to "رابط الخريطة","working_hours" to "ساعات العمل",
    "last_activity" to "آخر نشاط","business_subscription_expires_at" to "انتهاء الاشتراك التجاري",
    "suspension_reason" to "سبب الإيقاف","suspended_until" to "الإيقاف حتى","account_type" to "نوع الحساب",
    "unique_visits" to "الزيارات الفريدة","total_visits" to "إجمالي الزيارات","unread" to "غير المقروء",
    "action" to "العملية","method" to "طريقة التنفيذ","route" to "المسار","status_code" to "رمز الاستجابة",
    "admin_username" to "المسؤول","ip_address" to "عنوان الشبكة","feature_key" to "معرّف الخدمة",
    "feature" to "الخدمة","label" to "اسم الخدمة","maintenance_message" to "رسالة الصيانة",
    "price_per_meter" to "سعر المتر","level" to "المستوى","property_id" to "رقم العقار",
    "request_id" to "رقم الطلب","offer_id" to "رقم العرض","sort_order" to "ترتيب الظهور",
    "image_url" to "رابط الصورة","page_scope" to "مكان الظهور","delay_seconds" to "تأخير الظهور",
    "duration_seconds" to "مدة الظهور","repeat_interval_seconds" to "فاصل التكرار","frequency" to "تكرار الظهور",
    "background_color" to "لون الخلفية","text_color" to "لون النص","speed_seconds" to "سرعة الحركة",
    "is_business_account" to "حساب تجاري","contact_name" to "اسم جهة التواصل","contact_phone" to "هاتف التواصل"
)

private fun displayName(key:String):String = labels[key] ?: key.replace('_',' ').replaceFirstChar { it.uppercase() }

private fun formatValue(key:String,value:Any?):String {
    if(value==null||value===JSONObject.NULL) return "—"
    if(value is Boolean) return if(value) "نعم" else "لا"
    val raw=value.toString()
    if(raw=="USD") return "عملة سابقة غير معتمدة"
    if(raw=="SYP") return "ليرة سورية"
    if(raw=="SYP_NEW") return "ليرة سورية جديدة"
    if(raw=="SYP_OLD") return "ليرة سورية قديمة"
    if(key=="page_scope") return mapOf("all" to "كل الصفحات","home" to "الرئيسية","chat" to "المساعد الذكي","agencies" to "دليل المكاتب","tools" to "الأدوات","myads" to "إعلاناتي","exchange" to "سعر الصرف")[raw] ?: "كل الصفحات"
    if(key=="frequency") return mapOf("every_visit" to "في كل زيارة","once_per_session" to "مرة واحدة في الجلسة","once_per_day" to "مرة واحدة يومياً")[raw] ?: raw
    if(key=="account_type") return if(raw=="business") "تجاري" else if(raw=="personal") "شخصي" else raw
    return displayStatus(raw)
}
