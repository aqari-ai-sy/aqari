package sy.aqari.admin.v2

import android.os.Bundle
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import com.google.firebase.messaging.FirebaseMessaging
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
import java.io.IOException
import java.util.concurrent.TimeUnit

private const val API = "https://aqari-backend-b6sk.onrender.com"
private val Gold = Color(0xFFD7AD62)
private val Background = Color(0xFF0B0C0E)
private val Panel = Color(0xFF171A1E)
private val Muted = Color(0xFFAAA7A0)
private val client = OkHttpClient.Builder().connectTimeout(30, TimeUnit.SECONDS).readTimeout(90, TimeUnit.SECONDS).writeTimeout(60, TimeUnit.SECONDS).callTimeout(120, TimeUnit.SECONDS).retryOnConnectionFailure(true).build()

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("admin_session", MODE_PRIVATE)
        if (android.os.Build.VERSION.SDK_INT >= 33 && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 9002)
        val rememberMe = prefs.getBoolean("remember_me", true)
        setContent { MaterialTheme(colorScheme = darkColorScheme(primary = Gold, background = Background, surface = Panel)) {
            AdminApp(
                initialToken = if (rememberMe) prefs.getString("token", "") ?: "" else "",
                initialRememberMe = rememberMe,
                saveToken = { value, shouldRemember ->
                    prefs.edit().putBoolean("remember_me", shouldRemember).apply()
                    if (shouldRemember) prefs.edit().putString("token", value).apply()
                    else prefs.edit().remove("token").apply()
                },
                clearToken = { prefs.edit().remove("token").apply() }
            )
        } }
    }
}

private suspend fun api(path: String, method: String = "GET", token: String = "", body: JSONObject? = null): JSONObject = withContext(Dispatchers.IO) {
    val builder = Request.Builder().url(API + path)
    if (token.isNotBlank()) builder.header("Authorization", "Bearer $token")
    if (method == "POST") builder.post((body ?: JSONObject()).toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
    client.newCall(builder.build()).execute().use { response ->
        val text = response.body?.string().orEmpty()
        val json = try { JSONObject(text) } catch (_: Exception) { JSONObject().put("error", "استجابة غير مفهومة من الخادم") }
        if (!response.isSuccessful) throw IOException(json.optString("error", "تعذر تنفيذ الطلب"))
        json
    }
}

@Composable
private fun AdminApp(initialToken: String, initialRememberMe: Boolean, saveToken: (String, Boolean)->Unit, clearToken: ()->Unit) {
    var token by remember { mutableStateOf(initialToken) }
    var unreadNotifications by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var rememberMe by remember { mutableStateOf(initialRememberMe) }
    var tab by remember { mutableStateOf("ads") }
    var advancedSection by remember { mutableStateOf("users") }
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val navigationItems = listOf("ads" to "الإعلانات", "offices" to "المكاتب العقارية", "banner" to "الشريط المتحرك", "referrals" to "الإحالات", "users" to "المستخدمون", "business" to "الحسابات التجارية", "codes" to "أكواد التفعيل", "market" to "السوق العقاري", "market_completed" to "العقارات المنجزة", "reverse" to "الطلبات والعروض", "popups" to "النوافذ المنبثقة", "features" to "التحكم بالخدمات", "effects" to "مؤثرات التطبيق", "complaints" to "الشكاوى والمقترحات", "stats" to "الإحصائيات", "notifications" to "الإشعارات", "maintenance" to "وضع الصيانة", "audit" to "سجل العمليات", "releases" to "الإصدارات والتحديثات")
    var ads by remember { mutableStateOf(listOf<JSONObject>()) }
    var offices by remember { mutableStateOf(listOf<JSONObject>()) }
    var banner by remember { mutableStateOf(JSONObject()) }
    var referrals by remember { mutableStateOf(listOf<JSONObject>()) }
    var referralTotals by remember { mutableStateOf(JSONObject()) }
    var editAd by remember { mutableStateOf<JSONObject?>(null) }
    var editOffice by remember { mutableStateOf<JSONObject?>(null) }
    val scope = rememberCoroutineScope()
    val appContext = LocalContext.current
    LaunchedEffect(token) { if (token.isNotBlank()) { runCatching { FirebaseMessaging.getInstance().token.addOnSuccessListener { AdminFcmTokenRegistrar.register(appContext, it) } }; runCatching { val d=api("/api/admin/notifications",token=token); unreadNotifications=d.optJSONObject("totals")?.optInt("unread",0) ?: 0 } } else unreadNotifications=0 }

    fun runTask(task: suspend () -> Unit) {
        scope.launch {
            loading = true; message = ""
            try { task() } catch (e: Exception) { message = e.message ?: "حدث خطأ" }
            finally { loading = false }
        }
    }
    fun logout() { token = ""; clearToken(); message = "" }
    fun refreshAll() = runTask {
        val a = api("/api/admin/ads", token = token)
        val o = api("/api/admin/agencies", token = token)
        val b = api("/api/admin/banner", token = token)
        ads = a.optJSONArray("ads").asObjects()
        offices = o.optJSONArray("agencies").asObjects()
        banner = b.optJSONObject("banner") ?: JSONObject()
        val r = api("/api/admin/referrals", token = token)
        referrals = r.optJSONArray("referrals").asObjects()
        referralTotals = r.optJSONObject("totals") ?: JSONObject()
    }

    LaunchedEffect(token) {
        if (token.isNotBlank()) {
            try {
                val a = api("/api/admin/ads", token = token)
                ads = a.optJSONArray("ads").asObjects()
                val o = api("/api/admin/agencies", token = token)
                offices = o.optJSONArray("agencies").asObjects()
                banner = api("/api/admin/banner", token = token).optJSONObject("banner") ?: JSONObject()
                val r = api("/api/admin/referrals", token = token)
                referrals = r.optJSONArray("referrals").asObjects()
                referralTotals = r.optJSONObject("totals") ?: JSONObject()
            } catch (_: Exception) { logout() }
        }
    }

    Surface(Modifier.fillMaxSize(), color = Background) {
        if (token.isBlank()) {
            Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                Text("AQARI AI", color = Gold, fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
                Spacer(Modifier.height(10.dp))
                Text("إدارة المنصة", color = Color.White, fontSize = 27.sp, fontWeight = FontWeight.Bold)
                Text("لوحة تحكم خاصة وآمنة", color = Muted, fontSize = 13.sp)
                Spacer(Modifier.height(28.dp))
                CardBox {
                    Field("اسم المستخدم", username, { username = it })
                    Field("كلمة المرور", password, { password = it }, secret = true)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = rememberMe, onCheckedChange = { rememberMe = it })
                        Text("تذكرني على هذا الجهاز", color = Color.White, fontSize = 13.sp)
                    }
                    GoldButton("دخول آمن", loading) {
                        runTask {
                            val result = api("/api/admin/login", "POST", body = JSONObject().put("username", username.trim()).put("password", password))
                            token = result.optString("token")
                            if (token.isBlank()) throw IOException("لم تصل جلسة الدخول")
                            saveToken(token, rememberMe); password = ""
                        }
                    }
                }
                Notice(message)
                Text("الاتصال مشفّر عبر HTTPS · الجلسة محفوظة على هذا الجهاز", color = Muted, fontSize = 11.sp)
            }
        } else {
            ModalNavigationDrawer(
                drawerState = drawerState,
                drawerContent = {
                    ModalDrawerSheet {
                        Text("عقاري AI · مركز الإدارة", color = Gold, fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.padding(18.dp))
                        navigationItems.forEach { (id, label) ->
                            NavigationDrawerItem(
                                label = { Text(label) },
                                selected = if (id in listOf("ads","offices","banner","referrals")) tab == id else tab == "advanced" && advancedSection == id,
                                onClick = {
                                    if (id in listOf("ads","offices","banner","referrals")) tab = id
                                    else { tab = "advanced"; advancedSection = id }
                                    if (id == "ads") editAd = null
                                    if (id == "offices") editOffice = null
                                    scope.launch { drawerState.close() }
                                },
                                modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding),
                                colors = NavigationDrawerItemDefaults.colors(selectedContainerColor = Gold.copy(alpha = .18f), selectedTextColor = Gold, unselectedTextColor = Color.White)
                            )
                        }
                    }
                }
            ) {
            Column(Modifier.fillMaxSize()) {
                Row(Modifier.fillMaxWidth().background(Panel).padding(18.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Row(verticalAlignment = Alignment.CenterVertically) { IconButton(onClick = { scope.launch { drawerState.open() } }) { Text("☰", color = Gold, fontSize = 24.sp) }; Column { Text("عقاري AI", color = Gold, fontWeight = FontWeight.Bold, fontSize = 19.sp); Text("مركز الإدارة", color = Muted, fontSize = 12.sp) } }
                    Row(verticalAlignment = Alignment.CenterVertically) { IconButton(onClick = { tab="advanced" }) { Row(verticalAlignment = Alignment.CenterVertically) { Icon(painter = painterResource(id = R.drawable.ic_notification), contentDescription = "الإشعارات", tint = Gold, modifier = Modifier.size(22.dp)); if(unreadNotifications>0) Text(if(unreadNotifications>99) "99+" else unreadNotifications.toString(), color=Gold, fontSize=11.sp, modifier=Modifier.padding(start=4.dp)) } }; TextButton(onClick = { logout() }) { Text("خروج", color = Gold) } }
                }
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(when(tab) { "ads" -> "إعلانات الصفحة الرئيسية"; "offices" -> "دليل المكاتب العقارية"; "referrals" -> "الإحالات والانتشار"; "advanced" -> navigationItems.firstOrNull { it.first == advancedSection }?.second ?: "إدارة المنصة"; else -> "الشريط المتحرك" }, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    TextButton(onClick = { refreshAll() }) { Text("تحديث", color = Gold) }
                }
                Notice(message)
                when(tab) {
                    "ads" -> AdsScreen(ads, editAd, { editAd = it }, { editAd = null }, loading, { payload ->
                        runTask { api("/api/admin/ads", "POST", token, payload); ads = api("/api/admin/ads", token=token).optJSONArray("ads").asObjects(); editAd = null; message = "تم حفظ الإعلان بنجاح" }
                    }, { ad, active -> runTask { api("/api/admin/ads", "POST", token, JSONObject(ad.toString()).put("action","save").put("id",ad.optInt("id")).put("duration_days",ad.optInt("duration_days",30)).put("reset_expiration",false).put("active",active)); ads=api("/api/admin/ads",token=token).optJSONArray("ads").asObjects() } },
                    { id -> runTask { api("/api/admin/ads","POST",token,JSONObject().put("action","delete").put("id",id)); ads=api("/api/admin/ads",token=token).optJSONArray("ads").asObjects(); message="تم حذف الإعلان" } })
                    "offices" -> OfficesScreen(offices, editOffice, { editOffice = it }, { editOffice = null }, loading, token, { officeId, payload ->
                        runTask { api("/api/admin/agencies/$officeId/logo","POST",token,payload); offices=api("/api/admin/agencies",token=token).optJSONArray("agencies").asObjects(); editOffice=offices.firstOrNull { it.optInt("id")==officeId }; message="تم رفع شعار المكتب وحفظه بنجاح" }
                    }, { payload ->
                        runTask { api("/api/admin/agencies","POST",token,payload); offices=api("/api/admin/agencies",token=token).optJSONArray("agencies").asObjects(); editOffice=null; message="تم حفظ بيانات المكتب" }
                    }, { office, patch -> runTask { val merged=JSONObject(office.toString()); val keys=patch.keys(); while(keys.hasNext()){val k=keys.next();merged.put(k,patch.get(k))}; merged.put("action","save"); api("/api/admin/agencies","POST",token,merged); offices=api("/api/admin/agencies",token=token).optJSONArray("agencies").asObjects() } },
                    { id -> runTask { api("/api/admin/agencies","POST",token,JSONObject().put("action","delete").put("id",id)); offices=api("/api/admin/agencies",token=token).optJSONArray("agencies").asObjects(); message="تم حذف المكتب" } })
                    "referrals" -> ReferralsScreen(referrals, referralTotals, loading, { runTask { val r=api("/api/admin/referrals",token=token); referrals=r.optJSONArray("referrals").asObjects(); referralTotals=r.optJSONObject("totals") ?: JSONObject(); message="تم تحديث إحصائيات الإحالات" } })
                    "advanced" -> key(advancedSection) { AdminAdvancedScreen(token, advancedSection) }
                    else -> BannerScreen(banner, loading, { payload -> runTask { val r=api("/api/admin/banner","POST",token,payload); banner=r.optJSONObject("banner") ?: banner; message="تم حفظ الشريط ونشره" } }, { runTask { banner=api("/api/admin/banner",token=token).optJSONObject("banner") ?: JSONObject() } })
                }
            }
            }
        }
    }
}

@Composable private fun AdsScreen(items: List<JSONObject>, selected: JSONObject?, onEdit:(JSONObject)->Unit, onNew:()->Unit, busy:Boolean, onSave:(JSONObject)->Unit, onToggle:(JSONObject,Boolean)->Unit, onDelete:(Int)->Unit) {
    var tag by remember(selected?.optInt("id") ?: 0) { mutableStateOf(selected?.optString("tag") ?: "إعلان") }
    var title by remember(selected?.optInt("id") ?: 0) { mutableStateOf(selected?.optString("title") ?: "") }
    var description by remember(selected?.optInt("id") ?: 0) { mutableStateOf(selected?.optString("description") ?: "") }
    var button by remember(selected?.optInt("id") ?: 0) { mutableStateOf(selected?.optString("button_text") ?: "اعرف المزيد") }
    var url by remember(selected?.optInt("id") ?: 0) { mutableStateOf(selected?.optString("target_url") ?: "") }
    var order by remember(selected?.optInt("id") ?: 0) { mutableStateOf((selected?.optInt("sort_order") ?: 0).toString()) }
    var durationDays by remember(selected?.optInt("id") ?: 0) { mutableStateOf((selected?.optInt("duration_days")?.takeIf { it > 0 } ?: 30).toString()) }
    var active by remember(selected?.optInt("id") ?: 0) { mutableStateOf(selected?.optBoolean("active",true) ?: true) }
    var pendingDeleteId by remember { mutableStateOf<Int?>(null) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal=16.dp, vertical=8.dp), verticalArrangement=Arrangement.spacedBy(12.dp)) {
        CardBox {
            Text(if(selected==null) "إضافة إعلان جديد" else "تعديل الإعلان #${selected.optInt("id")}", color=Gold, fontWeight=FontWeight.Bold)
            Field("تصنيف الإعلان",tag,{tag=it}); Field("عنوان الإعلان *",title,{title=it})
            Field("الوصف",description,{description=it},multiline=true); Field("نص الزر",button,{button=it})
            Field("رابط الإعلان *",url,{url=it}); Field("ترتيب الظهور",order,{order=it})
            Field("مدة ظهور الإعلان بالأيام (1 - 3650)",durationDays,{durationDays=it})
            if (selected != null && selected.optString("expires_at").isNotBlank() && selected.optString("expires_at") != "null") Text("تاريخ انتهاء الإعلان: ${selected.optString("expires_at")}", color=Muted, fontSize=11.sp)
            Row(verticalAlignment=Alignment.CenterVertically){ Checkbox(active,{active=it}); Text("الإعلان منشور",color=Color.White) }
            GoldButton(if(selected==null)"حفظ الإعلان" else "حفظ التعديلات",busy){ onSave(JSONObject().put("action","save").put("id",selected?.optInt("id")).put("tag",tag).put("title",title).put("description",description).put("button_text",button).put("target_url",url).put("sort_order",order.toIntOrNull()?:0).put("duration_days",durationDays.toIntOrNull()?:30).put("reset_expiration",true).put("active",active)) }
            TextButton(onClick=onNew){Text("إعلان جديد / مسح الحقول",color=Gold)}
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement=Arrangement.SpaceBetween, verticalAlignment=Alignment.CenterVertically) {
            Text("الإعلانات الحالية",color=Color.White,fontWeight=FontWeight.Bold,fontSize=17.sp)
            Text("${items.size} إعلان",color=Gold,fontSize=12.sp)
        }
        if (items.isEmpty()) Text("لا توجد إعلانات مسجلة حالياً.", color=Muted)
        items.forEach { ad ->
            val isActive = ad.optBoolean("active")
            CardBox {
                Row(Modifier.fillMaxWidth(), horizontalArrangement=Arrangement.SpaceBetween, verticalAlignment=Alignment.CenterVertically) {
                    Text(ad.optString("tag","إعلان").takeIf { it.isNotBlank() && it != "null" } ?: "إعلان", color=Gold, fontSize=12.sp, fontWeight=FontWeight.SemiBold)
                    Text(if(isActive) "● نشط" else "● متوقف", color=if(isActive) Color(0xFF8DD3A8) else Color(0xFFE59B9B), fontSize=12.sp, fontWeight=FontWeight.Bold)
                }
                Text(ad.optString("title","إعلان بدون عنوان"), color=Color.White, fontWeight=FontWeight.Bold, fontSize=17.sp)
                Text(ad.optString("description").takeIf { it.isNotBlank() && it != "null" } ?: "لا يوجد وصف مضاف لهذا الإعلان.", color=Muted, fontSize=12.sp)
                Text("الرابط: ${ad.optString("target_url","—")}", color=Muted, fontSize=11.sp)
                Divider(color=Color(0xFF34383D))
                Text("المدة: ${ad.optInt("duration_days",30)} يوم", color=Color.White, fontSize=12.sp)
                Text("تاريخ الانتهاء: ${ad.optString("expires_at").takeIf { it.isNotBlank() && it != "null" } ?: "غير محدد"}", color=Muted, fontSize=11.sp)
                Row(Modifier.fillMaxWidth(), horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick={onEdit(ad)}, modifier=Modifier.weight(1f), enabled=!busy) { Text("تعديل") }
                    Button(onClick={onToggle(ad,!isActive)}, modifier=Modifier.weight(1f), enabled=!busy, colors=ButtonDefaults.buttonColors(containerColor=if(isActive) Color(0xFF8B6B35) else Color(0xFF28734D), contentColor=Color.White)) {
                        Text(if(isActive) "إيقاف الإعلان" else "إعادة نشر الإعلان", fontSize=11.sp)
                    }
                }
                Button(onClick={pendingDeleteId=ad.optInt("id")}, modifier=Modifier.fillMaxWidth(), enabled=!busy, colors=ButtonDefaults.buttonColors(containerColor=Color(0xFF702D32), contentColor=Color.White)) {
                    Text("حذف الإعلان")
                }
            }
        }
    }
    if (pendingDeleteId != null) {
        AlertDialog(
            onDismissRequest = { pendingDeleteId = null },
            title = { Text("تأكيد حذف الإعلان") },
            text = { Text("سيُحذف الإعلان نهائياً من المنصة. لا يمكن التراجع عن هذه العملية.") },
            confirmButton = { TextButton(onClick={ pendingDeleteId?.let(onDelete); pendingDeleteId=null }) { Text("حذف نهائياً", color=Color(0xFFE59B9B)) } },
            dismissButton = { TextButton(onClick={pendingDeleteId=null}) { Text("إلغاء") } },
            containerColor = Panel,
            titleContentColor = Color.White,
            textContentColor = Muted
        )
    }
}
private val officeKeys = listOf(
    "name" to "اسم المكتب *","region" to "المحافظة / المنطقة *","phone" to "رقم التواصل الأساسي *","alternate_phone" to "رقم إضافي","whatsapp" to "واتساب","contact_person" to "اسم المسؤول","address" to "العنوان التفصيلي","email" to "البريد الإلكتروني","website" to "الموقع الإلكتروني","facebook_url" to "فيسبوك","instagram_url" to "إنستغرام","map_url" to "رابط الخريطة","logo_url" to "رابط الشعار (اختياري)","working_hours" to "أوقات الدوام","description" to "نبذة وخدمات المكتب"
)
@Composable private fun OfficesScreen(items:List<JSONObject>, selected:JSONObject?, onEdit:(JSONObject)->Unit, onNew:()->Unit, busy:Boolean, token:String, onUploadLogo:(Int,JSONObject)->Unit, onSave:(JSONObject)->Unit, onPatch:(JSONObject,JSONObject)->Unit, onDelete:(Int)->Unit) {
    val context = LocalContext.current
    var logoBase64 by remember(selected?.optInt("id") ?: 0) { mutableStateOf("") }
    var logoMime by remember(selected?.optInt("id") ?: 0) { mutableStateOf("image/jpeg") }
    var logoBitmap by remember(selected?.optInt("id") ?: 0) { mutableStateOf<android.graphics.Bitmap?>(null) }
    var logoError by remember { mutableStateOf("") }
    val logoPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            try {
                val mime = context.contentResolver.getType(uri)?.lowercase() ?: "image/jpeg"
                if (mime !in listOf("image/jpeg","image/png","image/webp")) throw IOException("اختر صورة JPG أو PNG أو WebP")
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: throw IOException("تعذر قراءة الصورة")
                if (bytes.isEmpty() || bytes.size > 5 * 1024 * 1024) throw IOException("الحد الأقصى لحجم الشعار 5 ميغابايت")
                val bitmap = BitmapFactory.decodeByteArray(bytes,0,bytes.size) ?: throw IOException("ملف الصورة غير صالح")
                logoMime = mime
                logoBase64 = Base64.encodeToString(bytes,Base64.NO_WRAP)
                logoBitmap = bitmap
                logoError = ""
            } catch (e: Exception) { logoError = e.message ?: "تعذر فتح الصورة" }
        }
    }
    val state = remember(selected?.optInt("id") ?: 0, selected?.optString("logo_url") ?: "") { officeKeys.associate { it.first to mutableStateOf(selected?.optString(it.first)?.takeUnless { v -> v=="null" } ?: "") } }
    var verified by remember(selected?.optInt("id") ?: 0) { mutableStateOf(selected?.optBoolean("is_verified",true) ?: true) }
    var featured by remember(selected?.optInt("id") ?: 0) { mutableStateOf(selected?.optBoolean("is_featured",false) ?: false) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal=16.dp, vertical=8.dp)) {
        CardBox {
            Text(if(selected==null)"إضافة مكتب إلى الدليل" else "تعديل المكتب #${selected.optInt("id")}",color=Gold,fontWeight=FontWeight.Bold)
            officeKeys.forEach { (key,label) -> Field(label,state.getValue(key).value,{state.getValue(key).value=it},multiline=key=="description") }
            Text("شعار المكتب",color=Gold,fontWeight=FontWeight.SemiBold)
            Text("اختر صورة من هاتفك. الصيغ المدعومة JPG وPNG وWebP، والحد الأقصى 5 ميغابايت.",color=Muted,fontSize=11.sp)
            if (logoBitmap != null) {
                Image(bitmap=logoBitmap!!.asImageBitmap(),contentDescription="معاينة شعار المكتب",modifier=Modifier.fillMaxWidth().heightIn(max=180.dp),contentScale=ContentScale.Fit)
            } else if (selected?.optString("logo_url").orEmpty().startsWith("http")) {
                Text("يوجد شعار محفوظ حالياً. اختيار صورة جديدة سيستبدله بعد رفعها.",color=Muted,fontSize=11.sp)
            }
            OutlinedButton(onClick={logoPicker.launch("image/*")},modifier=Modifier.fillMaxWidth(),enabled=!busy){Text(if(logoBase64.isBlank()) "اختيار شعار من المعرض" else "اختيار صورة أخرى")}
            if (logoError.isNotBlank()) Text(logoError,color=Color(0xFFE59B9B),fontSize=12.sp)
            if (logoBase64.isNotBlank() && selected != null) {
                GoldButton("رفع الشعار وحفظه",busy) { onUploadLogo(selected.optInt("id"),JSONObject().put("mimeType",logoMime).put("imageData",logoBase64)) }
            } else if (logoBase64.isNotBlank() && selected == null) {
                Text("احفظ المكتب أولاً، ثم افتح تعديله لرفع الشعار.",color=Gold,fontSize=11.sp)
            }
            Row(verticalAlignment=Alignment.CenterVertically){Checkbox(verified,{verified=it});Text("مكتب موثّق ويظهر بالدليل",color=Color.White)}
            Row(verticalAlignment=Alignment.CenterVertically){Checkbox(featured,{featured=it});Text("مكتب مميز",color=Color.White)}
            GoldButton("حفظ المكتب",busy){ val p=JSONObject().put("action","save").put("id",selected?.optInt("id")); officeKeys.forEach{(k,_)->p.put(k,state.getValue(k).value)};p.put("is_verified",verified).put("is_featured",featured);onSave(p) }
            TextButton(onClick=onNew){Text("إضافة مكتب جديد / مسح الحقول",color=Gold)}
        }
        Spacer(Modifier.height(12.dp));Text("المكاتب المسجلة · ${items.size}",color=Color.White,fontWeight=FontWeight.Bold)
        items.forEach { office ->
            ItemCard(office.optString("name"), "${office.optString("region")} · ${office.optString("phone")}\n${office.optString("address")}",office.optBoolean("is_verified"),"تعديل البيانات",{onEdit(office)}) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement=Arrangement.spacedBy(5.dp)) {
                    OutlinedButton(onClick={onPatch(office,JSONObject().put("is_verified",!office.optBoolean("is_verified")))}, modifier=Modifier.weight(1f)){Text(if(office.optBoolean("is_verified"))"إخفاء" else "إظهار", fontSize=10.sp)}
                    OutlinedButton(onClick={onPatch(office,JSONObject().put("is_featured",!office.optBoolean("is_featured")))}, modifier=Modifier.weight(1f)){Text(if(office.optBoolean("is_featured"))"إلغاء التمييز" else "تمييز", fontSize=10.sp)}
                    OutlinedButton(onClick={onDelete(office.optInt("id"))}, modifier=Modifier.weight(1f)){Text("حذف", fontSize=10.sp)}
                }
            }
        }
    }
}

@Composable private fun ReferralsScreen(items: List<JSONObject>, totals: JSONObject, busy: Boolean, onRefresh: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        CardBox {
            Text("إحصائيات الإحالات والانتشار", color=Gold, fontWeight=FontWeight.Bold)
            Text("هذه البيانات خاصة بالإدارة فقط.", color=Muted, fontSize=12.sp)
            Row(Modifier.fillMaxWidth(), horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                Column(Modifier.weight(1f).background(Background, RoundedCornerShape(12.dp)).padding(12.dp)) {
                    Text("زيارات فريدة", color=Muted, fontSize=11.sp)
                    Text(totals.optInt("unique_visits").toString(), color=Color.White, fontSize=24.sp, fontWeight=FontWeight.Bold)
                }
                Column(Modifier.weight(1f).background(Background, RoundedCornerShape(12.dp)).padding(12.dp)) {
                    Text("إجمالي فتح الروابط", color=Muted, fontSize=11.sp)
                    Text(totals.optInt("total_visits").toString(), color=Color.White, fontSize=24.sp, fontWeight=FontWeight.Bold)
                }
            }
            GoldButton("تحديث الإحصائيات", busy, onRefresh)
        }
        Text("المشاركون · ${items.size}", color=Color.White, fontWeight=FontWeight.Bold)
        if (items.isEmpty()) Text("لا توجد إحالات مسجلة حالياً.", color=Muted)
        items.forEach { item ->
            CardBox {
                Text(item.optString("name").takeIf { it.isNotBlank() && it != "null" } ?: "مستخدم بدون اسم", color=Color.White, fontWeight=FontWeight.Bold)
                Text("الهاتف: ${item.optString("phone","—")}", color=Muted, fontSize=12.sp)
                Text("رمز الإحالة: ${item.optString("referral_code","—")}", color=Gold, fontSize=12.sp)
                Row(Modifier.fillMaxWidth(), horizontalArrangement=Arrangement.SpaceBetween) {
                    Text("مرات النسخ: ${item.optInt("share_count")}", color=Muted, fontSize=12.sp)
                    Text("زيارات فريدة: ${item.optInt("unique_visits")}", color=Muted, fontSize=12.sp)
                }
                Text("إجمالي الزيارات: ${item.optInt("total_visits")}", color=Muted, fontSize=12.sp)
                Text("آخر زيارة: ${item.optString("last_visit").takeIf { it.isNotBlank() && it != "null" } ?: "لا يوجد"}", color=Muted, fontSize=11.sp)
            }
        }
    }
}

private data class BannerColorOption(val label: String, val value: String)

@Composable private fun BannerColorPicker(label: String, value: String, allowTransparent: Boolean, onChange: (String) -> Unit) {
    val options = remember(allowTransparent) {
        if (allowTransparent) listOf(
            BannerColorOption("شفاف", "transparent"),
            BannerColorOption("أسود فحمي", "#0B0C0E"),
            BannerColorOption("بني داكن", "#251B11"),
            BannerColorOption("ذهبي داكن", "#4A351B"),
            BannerColorOption("رمادي داكن", "#252A30"),
            BannerColorOption("أخضر داكن", "#17352A"),
            BannerColorOption("أزرق داكن", "#17283D"),
            BannerColorOption("أحمر داكن", "#3B1D1D")
        ) else listOf(
            BannerColorOption("أبيض", "#FFFFFF"),
            BannerColorOption("ذهبي فاتح", "#F4D99E"),
            BannerColorOption("عاجي", "#F3E9D2"),
            BannerColorOption("رمادي فاتح", "#D7DCE2"),
            BannerColorOption("أزرق سماوي", "#BFE8FF"),
            BannerColorOption("أخضر فاتح", "#BCE8CC"),
            BannerColorOption("أسود", "#111111")
        )
    }
    var expanded by remember { mutableStateOf(false) }
    val isCustom = options.none { it.value.equals(value, ignoreCase = true) }
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(label, color=Muted, fontSize=12.sp)
        Box {
            OutlinedButton(onClick={expanded=true}, modifier=Modifier.fillMaxWidth()) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement=Arrangement.SpaceBetween, verticalAlignment=Alignment.CenterVertically) {
                    Text(if(isCustom) "لون مخصص · $value" else options.firstOrNull { it.value.equals(value, true) }?.label ?: "اختر لوناً")
                    Box(Modifier.size(22.dp).background(if(value=="transparent") Color.Transparent else runCatching { Color(android.graphics.Color.parseColor(value)) }.getOrDefault(Panel), RoundedCornerShape(6.dp)))
                }
            }
            DropdownMenu(expanded=expanded, onDismissRequest={expanded=false}) {
                options.forEach { option ->
                    DropdownMenuItem(
                        text={ Text(option.label) },
                        onClick={ onChange(option.value); expanded=false }
                    )
                }
                DropdownMenuItem(text={Text("لون مخصص…")}, onClick={onChange(if(isCustom) value else "#D7AD62"); expanded=false})
            }
        }
        if (isCustom) Field("كود اللون المخصص (#RRGGBB)", value, onChange)
    }
}

@Composable private fun BannerScreen(data:JSONObject, busy:Boolean, onSave:(JSONObject)->Unit, onRefresh:()->Unit) {
    var message by remember(data.optString("message")) { mutableStateOf(data.optString("message")) }
    var speed by remember(data.optInt("speed_seconds",20).toString()) { mutableStateOf(data.optInt("speed_seconds",20).toString()) }
    var background by remember(data.optString("background_color")) { mutableStateOf(data.optString("background_color","#251b11")) }
    var textColor by remember(data.optString("text_color")) { mutableStateOf(data.optString("text_color","#f4d99e")) }
    var enabled by remember(data.optBoolean("enabled",true)) { mutableStateOf(data.optBoolean("enabled",true)) }
    var validation by remember { mutableStateOf("") }
    val backgroundPreview = if(background=="transparent") Color.Transparent else runCatching { Color(android.graphics.Color.parseColor(background)) }.getOrDefault(Panel)
    val textPreview = runCatching { Color(android.graphics.Color.parseColor(textColor)) }.getOrDefault(Gold)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement=Arrangement.spacedBy(12.dp)) {
        CardBox {
            Text("التحكم بالشريط المتحرك",color=Gold,fontWeight=FontWeight.Bold)
            Field("النص الظاهر للزوار",message,{message=it},multiline=true)
            Field("مدة الحركة بالثواني (5 - 120)",speed,{speed=it})
            BannerColorPicker("لون خلفية الشريط", background, true) { background=it; validation="" }
            BannerColorPicker("لون النص", textColor, false) { textColor=it; validation="" }
            Row(verticalAlignment=Alignment.CenterVertically){Checkbox(enabled,{enabled=it});Text("الشريط مفعّل",color=Color.White)}
            Text("معاينة مباشرة",color=Muted,fontWeight=FontWeight.SemiBold)
            Box(Modifier.fillMaxWidth().background(Panel,RoundedCornerShape(12.dp)).padding(5.dp)) {
                Text(message.ifBlank { "سيظهر نص الشريط هنا" },color=textPreview,modifier=Modifier.fillMaxWidth().background(backgroundPreview,RoundedCornerShape(9.dp)).padding(16.dp),fontWeight=FontWeight.Bold)
            }
            if(validation.isNotBlank()) Text(validation,color=Color(0xFFE59B9B),fontSize=12.sp)
            GoldButton("حفظ ونشر الشريط",busy){
                val validBackground = background=="transparent" || Regex("^#[0-9a-fA-F]{6}$").matches(background)
                val validText = Regex("^#[0-9a-fA-F]{6}$").matches(textColor)
                val validSpeed = (speed.toIntOrNull() ?: 0) in 5..120
                if(message.isBlank() || message.length>240) validation="نص الشريط يجب أن يكون بين 1 و240 حرفاً"
                else if(!validBackground || !validText) validation="تأكد من اختيار لون صحيح أو إدخال كود HEX صالح"
                else if(!validSpeed) validation="مدة الحركة يجب أن تكون بين 5 و120 ثانية"
                else onSave(JSONObject().put("message",message).put("speed_seconds",speed.toIntOrNull()?:20).put("background_color",background).put("text_color",textColor).put("enabled",enabled))
            }
            TextButton(onClick=onRefresh){Text("استعادة الإعدادات المحفوظة",color=Gold)}
        }
    }
}
@Composable private fun ItemCard(title:String, subtitle:String, active:Boolean, editLabel:String, onEdit:()->Unit, actions:@Composable ()->Unit) {
    CardBox {
        Row(Modifier.fillMaxWidth(), horizontalArrangement=Arrangement.spacedBy(10.dp), verticalAlignment=Alignment.Top) {
            Column(Modifier.weight(1f), verticalArrangement=Arrangement.spacedBy(5.dp)) {
                Text(title, color=Color.White, fontWeight=FontWeight.Bold, fontSize=16.sp)
                Text(if(subtitle.isBlank()) "لا توجد تفاصيل إضافية." else subtitle, color=Muted, fontSize=12.sp, lineHeight=19.sp)
            }
            Text(if(active) "موثّق" else "غير موثّق", color=if(active) Color(0xFF8DD3A8) else Color(0xFFE59B9B), fontSize=10.sp, fontWeight=FontWeight.Bold)
        }
        Divider(color=Color(0xFF34383D))
        OutlinedButton(onClick=onEdit, modifier=Modifier.fillMaxWidth()) { Text(editLabel, fontSize=12.sp) }
        actions()
    }
}
@Composable private fun CardBox(content:@Composable ColumnScope.()->Unit) {
    Column(Modifier.fillMaxWidth().background(Panel,RoundedCornerShape(18.dp)).padding(16.dp),verticalArrangement=Arrangement.spacedBy(9.dp),content=content)
}
@Composable private fun Field(label:String,value:String,onValue:(String)->Unit,secret:Boolean=false,multiline:Boolean=false) {
    Column(verticalArrangement=Arrangement.spacedBy(5.dp)) {
        Text(label,color=Muted,fontSize=12.sp)
        OutlinedTextField(value,onValue,modifier=Modifier.fillMaxWidth(),singleLine=!multiline,visualTransformation=if(secret)PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,colors=OutlinedTextFieldDefaults.colors(focusedBorderColor=Gold,unfocusedBorderColor=Color(0xFF42464D),focusedTextColor=Color.White,unfocusedTextColor=Color.White))
    }
}
@Composable private fun GoldButton(label:String,busy:Boolean,onClick:()->Unit) {
    Button(onClick=onClick,enabled=!busy,modifier=Modifier.fillMaxWidth(),colors=ButtonDefaults.buttonColors(containerColor=Gold,contentColor=Color(0xFF17130D))) { if(busy) CircularProgressIndicator(Modifier.size(18.dp),strokeWidth=2.dp) else Text(label,fontWeight=FontWeight.Bold) }
}
@Composable private fun TabButton(label:String,selected:Boolean,modifier:Modifier=Modifier,onClick:()->Unit) {
    Button(onClick=onClick,modifier=modifier,contentPadding=PaddingValues(horizontal=5.dp,vertical=9.dp),colors=ButtonDefaults.buttonColors(containerColor=if(selected)Gold else Panel,contentColor=if(selected)Color.Black else Color.White)){Text(label,fontSize=12.sp)}
}
@Composable private fun Notice(message:String) { if(message.isNotBlank()) Text(message,color=if(message.contains("تم"))Color(0xFF9AD7B0) else Color(0xFFFFAAAA),modifier=Modifier.padding(horizontal=16.dp,vertical=5.dp),fontSize=12.sp) }
private fun JSONArray?.asObjects():List<JSONObject> = if(this==null) emptyList() else (0 until length()).mapNotNull{optJSONObject(it)}
