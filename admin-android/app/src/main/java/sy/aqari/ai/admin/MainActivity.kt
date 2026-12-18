package sy.aqari.ai.admin

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.util.concurrent.TimeUnit

private val Gold=Color(0xFFD4AF37)
private val Background=Color(0xFF101114)
private val SurfaceDark=Color(0xFF1B1D22)
private val Muted=Color(0xFF9A9DA5)
private const val API_BASE="https://aqari-backend-b6sk.onrender.com"

private data class AdminSection(val id:String,val title:String,val endpoint:String,val icon:androidx.compose.ui.graphics.vector.ImageVector)
private val adminSections=listOf(
 AdminSection("ads","إعلانات الصفحة الرئيسية","/api/admin/ads",Icons.Default.Campaign),
 AdminSection("offices","دليل المكاتب العقارية","/api/admin/agencies",Icons.Default.Business),
 AdminSection("banner","الشريط المتحرك","/api/admin/banner",Icons.Default.ViewCarousel),
 AdminSection("popups","النوافذ المنبثقة","/api/admin/popups",Icons.Default.OpenInNew),
 AdminSection("referrals","الإحالات والانتشار","/api/admin/referrals",Icons.Default.Share),
 AdminSection("users","المستخدمون والحسابات","/api/admin/users?q=",Icons.Default.People),
 AdminSection("duplicateAccounts","الحسابات المكررة","/api/admin/duplicate-accounts",Icons.Default.ContentCopy),
 AdminSection("notifications","مركز الإشعارات","/api/admin/notifications",Icons.Default.Notifications),
 AdminSection("businessAccounts","الحسابات التجارية","/api/admin/business-accounts",Icons.Default.Store),
 AdminSection("market","إعلانات السوق","/api/admin/market/properties?status=all",Icons.Default.HomeWork),
 AdminSection("reverseRequests","طلبات المنافسة والعروض","/api/admin/reverse-requests",Icons.Default.Handshake),
 AdminSection("extras","الإضافات","/api/admin/app-effects",Icons.Default.AutoAwesome),
 AdminSection("ai","سجل الذكاء الاصطناعي","/api/admin/ai-activity",Icons.Default.Psychology),
 AdminSection("features","التحكم بالخدمات","/api/admin/features",Icons.Default.Tune),
 AdminSection("claddingPrices","التحكم بأسعار الإكساء","/api/admin/cladding-prices",Icons.Default.Construction),
 AdminSection("complaints","الشكاوى والمقترحات","/api/admin/complaints",Icons.Default.ReportProblem),
 AdminSection("stats","الإحصائيات العامة","/api/admin/stats",Icons.Default.BarChart),
 AdminSection("maintenance","وضع الصيانة","/api/admin/maintenance",Icons.Default.Build),
 AdminSection("audit","سجل العمليات","/api/admin/audit",Icons.Default.History),
 AdminSection("releases","تحديثات التطبيق","/api/admin/releases",Icons.Default.SystemUpdate)
)

private class AdminApi {
 private val client=OkHttpClient.Builder().connectTimeout(25,TimeUnit.SECONDS).readTimeout(45,TimeUnit.SECONDS).writeTimeout(45,TimeUnit.SECONDS).build()
 suspend fun request(path:String,token:String,method:String="GET",body:JSONObject?=null):JSONObject=withContext(Dispatchers.IO) {
  val builder=Request.Builder().url(API_BASE+path).header("Accept","application/json")
  if(token.isNotBlank()) builder.header("Authorization","Bearer $token")
  when(method) {
   "POST"->builder.post((body?:JSONObject()).toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
   "PUT"->builder.put((body?:JSONObject()).toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
   "DELETE"->builder.delete()
   else->builder.get()
  }
  client.newCall(builder.build()).execute().use { response ->
   val raw=response.body?.string().orEmpty()
   val json=try{JSONObject(raw)}catch(_:Exception){JSONObject().put("message",raw)}
   if(!response.isSuccessful) throw IllegalStateException(json.optString("error","فشل الطلب (${response.code})"))
   json
  }
 }
}

class MainActivity:ComponentActivity() {
 override fun onCreate(savedInstanceState:Bundle?) {
  super.onCreate(savedInstanceState)
  val prefs=getSharedPreferences("aqari_admin_session",MODE_PRIVATE)
  setContent {
   MaterialTheme(colorScheme=darkColorScheme(primary=Gold,secondary=Gold,background=Background,surface=SurfaceDark,onPrimary=Color.Black,onBackground=Color.White,onSurface=Color.White)) {
    AdminRoot(prefs.getString("token","").orEmpty(),{v->prefs.edit().putString("token",v).apply()})
   }
  }
 }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AdminRoot(initialToken:String,onToken:(String)->Unit) {
 var token by remember{mutableStateOf(initialToken)}
 var selected by remember{mutableStateOf(adminSections.first())}
 var loginError by remember{mutableStateOf("")}
 var loading by remember{mutableStateOf(false)}
 var username by remember{mutableStateOf("")}
 var password by remember{mutableStateOf("")}
 val api=remember{AdminApi()}
 val scope=rememberCoroutineScope()
 val drawerState=rememberDrawerState(DrawerValue.Closed)
 if(token.isBlank()) {
  LoginScreen(username,password,{username=it},{password=it},loading,loginError) {
   loading=true;loginError=""
   scope.launch {
    try {
     val result=api.request("/api/admin/login","","POST",JSONObject().put("username",username.trim()).put("password",password))
     val newToken=result.optString("token")
     if(newToken.isBlank()) throw IllegalStateException(result.optString("error","بيانات الدخول غير صحيحة"))
     token=newToken;onToken(newToken);password=""
    } catch(e:Exception){loginError=e.message?:"تعذر تسجيل الدخول"} finally{loading=false}
   }
  }
 } else {
  ModalNavigationDrawer(drawerState=drawerState,drawerContent={
   ModalDrawerSheet(modifier=Modifier.width(310.dp),drawerContainerColor=SurfaceDark) {
    Text("عقاري AI",color=Gold,fontSize=25.sp,fontWeight=FontWeight.Bold,modifier=Modifier.padding(20.dp))
    Text("لوحة الإدارة",color=Muted,modifier=Modifier.padding(start=20.dp,bottom=12.dp))
    HorizontalDivider(color=Color.DarkGray)
    LazyColumn {
     items(adminSections){section->
      NavigationDrawerItem(
       icon={Icon(section.icon,null,tint=if(selected.id==section.id) Gold else Muted)},
       label={Text(section.title)},selected=selected.id==section.id,
       onClick={selected=section;scope.launch{drawerState.close()}},
       colors=NavigationDrawerItemDefaults.colors(selectedContainerColor=Color(0xFF38301B),selectedTextColor=Gold,unselectedTextColor=Color.White),
       modifier=Modifier.padding(horizontal=10.dp,vertical=2.dp))
     }
     item {
      NavigationDrawerItem(icon={Icon(Icons.Default.Logout,null,tint=Color(0xFFE57373))},label={Text("تسجيل الخروج",color=Color(0xFFE57373))},selected=false,onClick={token="";onToken("")},modifier=Modifier.padding(10.dp))
     }
    }
   }
  }) {
   Scaffold(containerColor=Background,topBar={
    CenterAlignedTopAppBar(title={Text(selected.title,fontWeight=FontWeight.Bold,color=Color.White,fontSize=18.sp)},
     navigationIcon={IconButton(onClick={scope.launch{drawerState.open()}}){Icon(Icons.Default.Menu,null,tint=Gold)}},
     actions={IconButton(onClick={selected=adminSections.first()}){Icon(Icons.Default.Dashboard,null,tint=Gold)}},
     colors=TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor=SurfaceDark))
   }){padding->SectionScreen(selected,token,api,Modifier.padding(padding))}
  }
 }
}

@Composable
private fun LoginScreen(username:String,password:String,onUser:(String)->Unit,onPass:(String)->Unit,loading:Boolean,error:String,onLogin:()->Unit) {
 Box(Modifier.fillMaxSize().background(Background).padding(24.dp),contentAlignment=Alignment.Center) {
  Column(Modifier.fillMaxWidth().background(SurfaceDark,RoundedCornerShape(24.dp)).padding(24.dp),horizontalAlignment=Alignment.CenterHorizontally) {
   Icon(Icons.Default.AdminPanelSettings,null,tint=Gold,modifier=Modifier.size(54.dp))
   Spacer(Modifier.height(12.dp))
   Text("إدارة عقاري AI",fontSize=25.sp,fontWeight=FontWeight.Bold,color=Gold)
   Text("تسجيل الدخول إلى لوحة التحكم",color=Muted,modifier=Modifier.padding(top=6.dp,bottom=24.dp))
   OutlinedTextField(username,onUser,label={Text("اسم المستخدم")},singleLine=true,modifier=Modifier.fillMaxWidth())
   Spacer(Modifier.height(12.dp))
   OutlinedTextField(password,onPass,label={Text("كلمة المرور")},singleLine=true,modifier=Modifier.fillMaxWidth())
   if(error.isNotBlank()) Text(error,color=Color(0xFFFF7777),modifier=Modifier.padding(top=12.dp))
   Spacer(Modifier.height(20.dp))
   Button(onClick=onLogin,enabled=!loading&&username.isNotBlank()&&password.isNotBlank(),modifier=Modifier.fillMaxWidth(),colors=ButtonDefaults.buttonColors(containerColor=Gold,contentColor=Color.Black)) {
    if(loading) CircularProgressIndicator(modifier=Modifier.size(18.dp),strokeWidth=2.dp,color=Color.Black) else Text("تسجيل الدخول",fontWeight=FontWeight.Bold)
   }
  }
 }
}

@Composable
private fun SectionScreen(section:AdminSection,token:String,api:AdminApi,modifier:Modifier=Modifier) {
 var data by remember(section.id){mutableStateOf(JSONObject())}
 var busy by remember(section.id){mutableStateOf(false)}
 var error by remember(section.id){mutableStateOf("")}
 val scope=rememberCoroutineScope()
 val releaseList=remember(data){data.optJSONArray("releases") ?: data.optJSONObject("data")?.optJSONArray("releases") ?: JSONArray()}
 fun refresh(){busy=true;error="";scope.launch{try{data=api.request(section.endpoint,token)}catch(e:Exception){error=e.message?:"تعذر تحميل البيانات"}finally{busy=false}}}
 LaunchedEffect(section.id){refresh()}
 LazyColumn(modifier.fillMaxSize().padding(16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
  item {
   Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween) {
    Column(Modifier.weight(1f)){Text(section.title,color=Gold,fontSize=21.sp,fontWeight=FontWeight.Bold);Text("إدارة مباشرة عبر خادم عقاري AI",color=Muted,fontSize=12.sp)}
    FilledTonalButton(onClick={refresh()},enabled=!busy){Icon(Icons.Default.Refresh,null);Spacer(Modifier.width(6.dp));Text("تحديث")}
   }
  }
  if(busy)item{LinearProgressIndicator(Modifier.fillMaxWidth(),color=Gold)}
  if(error.isNotBlank())item{AdminCard{Text(error,color=Color(0xFFFF7777));TextButton(onClick={refresh()}){Text("إعادة المحاولة")}}}
  if(section.id=="releases") {
   item{Text("سجل الإصدارات",color=Color.White,fontWeight=FontWeight.Bold,fontSize=17.sp)}
   items(releaseList.length()){index->
    val release=releaseList.optJSONObject(index)?:JSONObject()
    ReleaseCard(release,token,api){refresh()}
   }
  } else {
   item {
    if (data.length() == 0) {
     AdminCard { Text("لا توجد بيانات لعرضها حالياً.", color=Muted) }
    } else {
     JsonDataCards(data)
    }
   }
  }
 }
}


private val arabicFieldNames = mapOf(
 "id" to "الرقم", "name" to "الاسم", "title" to "العنوان", "description" to "الوصف",
 "message" to "الرسالة", "status" to "الحالة", "type" to "النوع", "created_at" to "تاريخ الإنشاء",
 "updated_at" to "آخر تحديث", "phone" to "رقم الهاتف", "email" to "البريد الإلكتروني",
 "username" to "اسم المستخدم", "role" to "الصلاحية", "active" to "مفعّل",
 "enabled" to "مفعّل", "published" to "منشور", "approved" to "مقبول",
 "suspended" to "موقوف", "verified" to "موثّق", "price" to "السعر",
 "currency" to "العملة", "address" to "العنوان", "office_name" to "اسم المكتب",
 "owner_name" to "اسم المالك", "property_title" to "اسم العقار", "property_type" to "نوع العقار",
 "governorate" to "المحافظة", "area" to "المنطقة", "details" to "التفاصيل",
 "version" to "الإصدار", "release_type" to "نوع الإصدار", "notes" to "ملاحظات",
 "apk_filename" to "ملف التطبيق", "apk_size" to "حجم الملف", "download_count" to "مرات التحميل",
 "count" to "العدد", "total" to "الإجمالي", "read" to "مقروء", "read_at" to "تاريخ القراءة",
 "category" to "التصنيف", "subject" to "الموضوع", "admin_reply" to "رد الإدارة",
 "notification_type" to "نوع الإشعار", "recipient_phone" to "رقم المستلم",
 "budget_min" to "أقل ميزانية", "budget_max" to "أعلى ميزانية", "rooms_count" to "عدد الغرف",
 "area_m2" to "المساحة", "payment_method" to "طريقة الدفع", "offers" to "العروض",
 "properties" to "العقارات", "users" to "المستخدمون", "agencies" to "المكاتب",
 "ads" to "الإعلانات", "complaints" to "الشكاوى", "settings" to "الإعدادات",
 "recent" to "أحدث السجلات", "logs" to "سجل العمليات", "requests" to "الطلبات",
 "data" to "البيانات", "results" to "النتائج", "items" to "العناصر",
 "releases" to "الإصدارات", "stats" to "الإحصائيات", "maintenance" to "الصيانة"
)

private fun displayFieldName(key: String): String =
 arabicFieldNames[key] ?: key.replace('_', ' ').replaceFirstChar { it.uppercase() }

@Composable
private fun JsonDataCards(data: JSONObject) {
 val ignored = setOf("token", "access_token", "password", "secret", "authorization", "stack", "html", "raw")
 Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
  val keys = data.keys().asSequence().filter { it !in ignored && !it.startsWith("_") }.toList()
  if (keys.isEmpty() && data.has("_data")) {
   JsonValueCard("البيانات", data.opt("_data"), 0)
  } else {
   keys.forEach { key -> JsonValueCard(displayFieldName(key), data.opt(key), 0) }
  }
 }
}

@Composable
private fun JsonValueCard(label: String, value: Any?, depth: Int) {
 if (depth > 5 || value == null || value === JSONObject.NULL) return
 when (value) {
  is JSONObject -> {
   val keys = value.keys().asSequence().filterNot { it in setOf("token", "password", "secret", "authorization", "stack", "html", "raw") }.toList()
   if (keys.isEmpty()) return
   AdminCard {
    Text(label, color = Gold, fontWeight = FontWeight.Bold, fontSize = 16.sp)
    keys.forEach { key -> JsonValueCard(displayFieldName(key), value.opt(key), depth + 1) }
   }
  }
  is JSONArray -> {
   AdminCard {
    Text(label + " (" + value.length() + ")", color = Gold, fontWeight = FontWeight.Bold, fontSize = 16.sp)
    if (value.length() == 0) Text("لا توجد عناصر حالياً", color = Muted, fontSize = 13.sp)
    for (i in 0 until value.length()) {
     val item = value.opt(i)
     when (item) {
      is JSONObject -> JsonValueCard("عنصر " + (i + 1), item, depth + 1)
      is JSONArray -> JsonValueCard("مجموعة " + (i + 1), item, depth + 1)
      else -> Text("• " + (item?.toString() ?: "—"), color = Color.White, fontSize = 14.sp)
     }
    }
   }
  }
  else -> {
   val raw = value.toString()
   val shown = when {
    value is Boolean -> if (value) "نعم" else "لا"
    raw == "null" || raw.isBlank() -> "—"
    else -> raw
   }
   Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
    Text(label, color = Muted, fontSize = 13.sp, modifier = Modifier.weight(0.9f))
    Text(shown, color = Color.White, fontSize = 14.sp, modifier = Modifier.weight(1.1f))
   }
  }
 }
}

@Composable
private fun ReleaseCard(release:JSONObject,token:String,api:AdminApi,onChanged:()->Unit) {
 var deleting by remember{mutableStateOf(false)}
 var message by remember{mutableStateOf("")}
 val scope=rememberCoroutineScope()
 val id=release.optLong("id")
 AdminCard {
  Text("الإصدار ${release.optString("version")}",color=Gold,fontWeight=FontWeight.Bold,fontSize=18.sp)
  Text(release.optString("title"),color=Color.White,fontWeight=FontWeight.SemiBold)
  Text(if(release.optBoolean("published"))"منشور" else "مسودة",color=Muted,fontSize=12.sp)
  if(release.optString("apk_filename").isNotBlank())Text("APK: ${release.optString("apk_filename")}",color=Muted,fontSize=12.sp)
  if(release.optString("notes").isNotBlank())Text(release.optString("notes"),color=Color.LightGray,fontSize=13.sp)
  if(message.isNotBlank())Text(message,color=Color(0xFFFF7777),fontSize=12.sp)
  Spacer(Modifier.height(8.dp))
  Button(onClick={
   deleting=true;message=""
   scope.launch{try{api.request("/api/admin/releases/$id",token,"DELETE");onChanged()}catch(e:Exception){message=e.message?:"فشل الحذف"}finally{deleting=false}}
  },enabled=!deleting,colors=ButtonDefaults.buttonColors(containerColor=Color(0xFF7A2929))){
   if(deleting)CircularProgressIndicator(Modifier.size(16.dp),strokeWidth=2.dp,color=Color.White)else Icon(Icons.Default.Delete,null)
   Spacer(Modifier.width(6.dp));Text("حذف الإصدار")
  }
 }
}

@Composable
private fun AdminCard(content:@Composable ColumnScope.()->Unit) {
 Card(modifier=Modifier.fillMaxWidth(),shape=RoundedCornerShape(18.dp),colors=CardDefaults.cardColors(containerColor=SurfaceDark),elevation=CardDefaults.cardElevation(2.dp)){
  Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(6.dp),content=content)
 }
}
