package sy.aqari.admin.v2

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import org.json.JSONArray
import java.io.IOException
import java.util.concurrent.TimeUnit

private const val ADMIN_EXTRA_API="https://aqari-backend-b6sk.onrender.com"
private val AEG=Color(0xFFD7AD62)
private val AEP=Color(0xFF171A1E)
private val AEM=Color(0xFFAAA7A0)
private val AEC=OkHttpClient.Builder().connectTimeout(30,TimeUnit.SECONDS).readTimeout(90,TimeUnit.SECONDS).writeTimeout(60,TimeUnit.SECONDS).callTimeout(120,TimeUnit.SECONDS).retryOnConnectionFailure(true).build()

private suspend fun adminExtraApi(path:String,token:String,method:String="GET",body:JSONObject?=null):JSONObject=withContext(Dispatchers.IO){
 val b=Request.Builder().url(ADMIN_EXTRA_API+path).header("Authorization","Bearer "+token)
 when(method){"POST"->b.post((body?:JSONObject()).toString().toRequestBody("application/json; charset=utf-8".toMediaType()));"DELETE"->b.delete(); "PUT"->b.put((body?:JSONObject()).toString().toRequestBody("application/json; charset=utf-8".toMediaType()))}
 AEC.newCall(b.build()).execute().use{r->val t=r.body?.string().orEmpty();val j=runCatching{JSONObject(t)}.getOrElse{JSONObject().put("error",t)};if(!r.isSuccessful)throw IOException(j.optString("error","تعذر تنفيذ الإجراء"));j}
}
private suspend fun adminExtraUpload(path:String,token:String,bytes:ByteArray):JSONObject=withContext(Dispatchers.IO){
 val req=Request.Builder().url(ADMIN_EXTRA_API+path).header("Authorization","Bearer "+token).put(bytes.toRequestBody("application/vnd.android.package-archive".toMediaType())).build()
 AEC.newCall(req).execute().use{r->val t=r.body?.string().orEmpty();val j=runCatching{JSONObject(t)}.getOrElse{JSONObject().put("error",t)};if(!r.isSuccessful)throw IOException(j.optString("error","فشل رفع ملف APK"));j}
}
private fun org.json.JSONArray?.adminObjects():List<JSONObject> = if(this==null) emptyList() else (0 until length()).mapNotNull{optJSONObject(it)}

@Composable fun AdminAdvancedScreen(token:String, initialSection:String="users"){
 val ctx=LocalContext.current;val scope=rememberCoroutineScope();val drawerState= rememberDrawerState(DrawerValue.Closed)
 val sections=listOf("notifications" to "الإشعارات","users" to "المستخدمون","business" to "الحسابات التجارية","codes" to "أكواد التفعيل","market" to "السوق العقاري","market_completed" to "العقارات المنجزة","reverse" to "الطلبات والعروض","popups" to "النوافذ المنبثقة","features" to "التحكم بالخدمات","effects" to "مؤثرات التطبيق","complaints" to "الشكاوى","stats" to "الإحصائيات","maintenance" to "الصيانة","audit" to "سجل العمليات","releases" to "الإصدارات")
 var section by remember(initialSection){mutableStateOf(initialSection)};var page by remember{mutableIntStateOf(0)};var rows by remember{mutableStateOf(listOf<JSONObject>())};var raw by remember{mutableStateOf(JSONObject())};var busy by remember{mutableStateOf(false)};var message by remember{mutableStateOf("")};var query by remember{mutableStateOf("")};var marketStatus by remember{mutableStateOf("pending")}
 var effectsMusic by remember{mutableStateOf(true)};var effectsSnow by remember{mutableStateOf(true)}
 var codeDays by remember{mutableStateOf("30")};var codeUses by remember{mutableStateOf("1")};var codeValidity by remember{mutableStateOf("30")};var newlyCreatedCode by remember{mutableStateOf("")}
 var notificationTitle by remember{mutableStateOf("")};var notificationMessage by remember{mutableStateOf("")};var notificationAudience by remember{mutableStateOf("all")};var notificationPhone by remember{mutableStateOf("")};var reverseView by remember{mutableStateOf("requests")};var reverseSearch by remember{mutableStateOf("")};var maintenanceEnabled by remember{mutableStateOf(false)};var maintenanceMessage by remember{mutableStateOf("")}
 var popupTitle by remember{mutableStateOf("")};var popupMessage by remember{mutableStateOf("")};var popupUrl by remember{mutableStateOf("")};var releaseVersion by remember{mutableStateOf("2.0.0")};var releaseTitle by remember{mutableStateOf("")};var releaseNotes by remember{mutableStateOf("")};var selectedReleaseId by remember{mutableIntStateOf(0)};var apkUri by remember{mutableStateOf<Uri?>(null)}
 val apkPicker=rememberLauncherForActivityResult(ActivityResultContracts.GetContent()){apkUri=it}
 fun refresh(){
  busy=true
  scope.launch{try{
   val response=when(section){
    "notifications"->adminExtraApi("/api/admin/notifications",token)
    "users"->adminExtraApi("/api/admin/users?q="+java.net.URLEncoder.encode(query,"UTF-8"),token)
    "business"->adminExtraApi("/api/admin/business-accounts",token)
    "codes"->adminExtraApi("/api/admin/business-codes",token)
    "market"->adminExtraApi("/api/admin/market/properties?status="+marketStatus,token)
    "market_completed"->{val sold=adminExtraApi("/api/admin/market/properties?status=sold",token);val rented=adminExtraApi("/api/admin/market/properties?status=rented",token);val all=JSONArray();sold.optJSONArray("properties").adminObjects().forEach{all.put(it)};rented.optJSONArray("properties").adminObjects().forEach{all.put(it)};JSONObject().put("properties",all)}
    "reverse"->adminExtraApi("/api/admin/reverse-requests",token)
    "popups"->adminExtraApi("/api/admin/popups",token)
    "features"->adminExtraApi("/api/admin/features",token)
    "effects"->adminExtraApi("/api/admin/app-effects",token)
    "complaints"->adminExtraApi("/api/admin/complaints",token)
    "stats"->adminExtraApi("/api/admin/stats",token)
    "maintenance"->adminExtraApi("/api/admin/maintenance",token)
    "audit"->adminExtraApi("/api/admin/audit",token)
    else->adminExtraApi("/api/admin/releases",token)
   }
   raw=response
   rows=when(section){"notifications"->response.optJSONArray("recent").adminObjects();"users"->response.optJSONArray("users").adminObjects();"business"->response.optJSONArray("accounts").adminObjects();"codes"->response.optJSONArray("codes").adminObjects();"market","market_completed"->response.optJSONArray("properties").adminObjects();"reverse"->response.optJSONArray("requests").adminObjects();"popups"->response.optJSONArray("popups").adminObjects();"features"->response.optJSONArray("features").adminObjects();"complaints"->response.optJSONArray("complaints").adminObjects();"audit"->response.optJSONArray("logs").adminObjects();"releases"->response.optJSONArray("releases").adminObjects();else->emptyList()}
   if(section=="maintenance"){val m=response.optJSONObject("maintenance")?:JSONObject();maintenanceEnabled=m.optBoolean("enabled");maintenanceMessage=m.optString("message")}
   if(section=="effects"){val e=response.optJSONObject("appEffects")?:JSONObject();effectsMusic=e.optBoolean("musicEnabled",true);effectsSnow=e.optBoolean("snowEnabled",true)}
  }catch(e:Exception){message=e.message?:"تعذر تحميل البيانات"};busy=false}
 }
 LaunchedEffect(section,marketStatus){page=0;refresh()}
 val pageSize=12
 val pageCount=maxOf(1,(rows.size+pageSize-1)/pageSize)
 val pageRows=rows.drop(page*pageSize).take(pageSize)
 ModalNavigationDrawer(
  drawerState=drawerState,
  drawerContent={ModalDrawerSheet{
   Text("مركز إدارة عقاري AI",color=AEG,fontWeight=FontWeight.Bold,fontSize=18.sp,modifier=Modifier.padding(16.dp))
   sections.forEach{(id,label)->NavigationDrawerItem(
    label={Text(label)},
    selected=section==id,
    onClick={section=id;scope.launch{drawerState.close()}},
    modifier=Modifier.padding(NavigationDrawerItemDefaults.ItemPadding),
    colors=NavigationDrawerItemDefaults.colors(selectedContainerColor=AEG.copy(alpha=.18f),selectedTextColor=AEG,unselectedTextColor=Color.White)
   )}
  }}
 ){
 Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal=12.dp,vertical=8.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
  Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){IconButton(onClick={scope.launch{drawerState.open()}}){Text("☰",color=AEG,fontSize=24.sp)};Text("إدارة المنصة الشاملة · "+sections.first{it.first==section}.second,color=AEG,fontWeight=FontWeight.Bold,fontSize=18.sp)}
  if(section=="users")OutlinedTextField(query,{query=it},modifier=Modifier.fillMaxWidth(),label={Text("بحث بالاسم أو الهاتف")})
  if(section=="market")Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(5.dp)){listOf("pending","approved","rejected","hidden","sold","rented","all").forEach{v->TextButton(onClick={marketStatus=v}){Text(v,color=if(marketStatus==v)AEG else AEM)}}}
  Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically){Text("عدد السجلات: "+rows.size,color=AEM,fontSize=12.sp);TextButton(onClick={refresh()},enabled=!busy){Text(if(busy)"تحميل…" else "تحديث",color=AEG)}}
  if(message.isNotBlank())Text(message,color=if(message.startsWith("تم"))Color(0xFF8DD3A8) else Color(0xFFFFAAAA),fontSize=12.sp)
  if(rows.size>pageSize)Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically){Text("صفحة ${page+1} من $pageCount · ${rows.size} سجل",color=AEM,fontSize=11.sp);Row{TextButton(onClick={page=(page-1).coerceAtLeast(0)},enabled=page>0){Text("السابق",color=AEG)};TextButton(onClick={page=(page+1).coerceAtMost(pageCount-1)},enabled=page<pageCount-1){Text("التالي",color=AEG)}}}
  if(section=="popups")AdminExtraCard{Text("إنشاء نافذة منبثقة",color=AEG,fontWeight=FontWeight.Bold);AdminExtraField("عنوان النافذة",popupTitle){popupTitle=it};AdminExtraField("نص النافذة",popupMessage,true){popupMessage=it};AdminExtraField("رابط الزر (اختياري)",popupUrl){popupUrl=it};AdminExtraButton("إنشاء النافذة"){if(popupTitle.isBlank())message="أدخل عنوان النافذة." else scope.launch{runCatching{adminExtraApi("/api/admin/popups",token,"POST",JSONObject().put("action","save").put("title",popupTitle).put("message",popupMessage).put("button_text",if(popupUrl.isBlank())"" else "اعرف المزيد").put("target_url",popupUrl).put("page_scope","all").put("delay_seconds",2).put("duration_seconds",10).put("repeat_interval_seconds",20).put("frequency","once_per_session").put("active",true))}.onSuccess{popupTitle="";popupMessage="";popupUrl="";message="تم إنشاء النافذة.";refresh()}.onFailure{message=it.message?:"تعذر إنشاء النافذة"}}}}}
  when(section){
   "notifications"->Column(verticalArrangement=Arrangement.spacedBy(10.dp)){
    AdminExtraCard{
     Text("إرسال إشعار جديد",color=AEG,fontWeight=FontWeight.Bold)
     AdminExtraField("عنوان الإشعار",notificationTitle){notificationTitle=it}
     AdminExtraField("نص الإشعار",notificationMessage,true){notificationMessage=it}
     AdminExtraField("المستلمون: all / personal / business / specific",notificationAudience){notificationAudience=it}
     if(notificationAudience=="specific")AdminExtraField("رقم هاتف المستلم",notificationPhone){notificationPhone=it}
     AdminExtraButton("إرسال الإشعار الآن"){
      scope.launch{runCatching{adminExtraApi("/api/admin/notifications/send",token,"POST",JSONObject().put("title",notificationTitle).put("message",notificationMessage).put("audience",notificationAudience).put("phone",notificationPhone))}.onSuccess{message=it.optString("message","تم إرسال الإشعار.");notificationTitle="";notificationMessage="";refresh()}.onFailure{message=it.message?:"تعذر إرسال الإشعار"}}
     }
    }
    AdminExtraCard{
     Text("التحكم بأنواع الإشعارات",color=AEG,fontWeight=FontWeight.Bold)
     val settings=raw.optJSONArray("settings").adminObjects()
     val patch=remember(raw.toString()){JSONObject()}
     settings.forEach{setting->
      val type=setting.optString("notification_type")
      var enabled by remember(type,setting.optBoolean("enabled")){mutableStateOf(setting.optBoolean("enabled"))}
      Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
       Checkbox(enabled,{enabled=it;patch.put(type,it)})
       Text(when(type){"reverse_offer_received"->"وصول عرض جديد للمشتري";"reverse_offer_accepted"->"قبول عرض المكتب";"reverse_offer_rejected"->"رفض عرض المكتب";"reverse_request_new"->"طلب جديد ضمن المحافظة";"admin_broadcast"->"السماح بالإرسال اليدوي";"ad_approved"->"قبول الإعلان";"ad_rejected"->"رفض الإعلان";"reverse_request_admin_closed"->"إغلاق طلب من الإدارة";"reverse_offer_admin_rejected"->"رفض عرض من الإدارة";"general"->"الإشعارات العامة";else->type},color=Color.White,fontSize=12.sp)
      }
     }
     AdminExtraButton("حفظ إعدادات الإشعارات"){scope.launch{runCatching{adminExtraApi("/api/admin/notifications/settings",token,"POST",JSONObject().put("settings",patch))}.onSuccess{message="تم حفظ إعدادات الإشعارات.";refresh()}.onFailure{message=it.message?:"تعذر حفظ الإعدادات"}}}
    }
    Text("آخر الإشعارات المرسلة",color=AEG,fontWeight=FontWeight.Bold)
    pageRows.forEach{n->AdminExtraCard{Text(n.optString("title"),color=AEG,fontWeight=FontWeight.Bold);Text(n.optString("message"),color=Color.White);Text((n.optString("name","مستخدم")+" · "+n.optString("recipient_phone")+" · "+if(n.isNull("read_at"))"غير مقروء" else "مقروء"),color=AEM,fontSize=11.sp)}}
    if(rows.isEmpty())Text("لا توجد إشعارات مرسلة بعد.",color=AEM)
   }
   "codes"->Column(verticalArrangement=Arrangement.spacedBy(7.dp)){
    AdminExtraCard{Text("إنشاء كود تفعيل تجاري",color=AEG,fontWeight=FontWeight.Bold);AdminExtraField("مدة التفعيل بالأيام",codeDays){codeDays=it};AdminExtraField("عدد مرات الاستخدام",codeUses){codeUses=it};AdminExtraField("صلاحية الكود بالأيام",codeValidity){codeValidity=it};AdminExtraButton("إنشاء الكود ونسخه"){scope.launch{runCatching{adminExtraApi("/api/admin/business-codes",token,"POST",JSONObject().put("duration_days",codeDays.toInt()).put("max_uses",codeUses.toInt()).put("validity_days",codeValidity.toInt()))}.onSuccess{val created=it.optJSONObject("code")?:error("لم يرجع الخادم بيانات الكود");newlyCreatedCode=created.optString("code");if(newlyCreatedCode.isBlank())error("تم الإنشاء دون إرجاع نص الكود");val cm=ctx.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager;cm.setPrimaryClip(android.content.ClipData.newPlainText("كود تفعيل",newlyCreatedCode));rows=listOf(created)+rows.filter{it.optInt("id")!=created.optInt("id")};page=0;message="تم إنشاء الكود ونسخه بنجاح: "+newlyCreatedCode}.onFailure{message=it.message?:"تعذر إنشاء الكود"}}}}
    if(newlyCreatedCode.isNotBlank())AdminExtraCard{Text("الكود الذي تم إنشاؤه",color=AEG,fontWeight=FontWeight.Bold);Text(newlyCreatedCode,color=Color.White,fontSize=20.sp,fontWeight=FontWeight.Bold);AdminExtraButton("نسخ الكود مجدداً"){val cm=ctx.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager;cm.setPrimaryClip(android.content.ClipData.newPlainText("كود تفعيل",newlyCreatedCode));message="تم نسخ الكود مجدداً."}}
   }
   "stats"->AdminExtraCard{Text("الإحصائيات العامة",color=AEG,fontWeight=FontWeight.Bold);Text(raw.optJSONObject("stats")?.toString(2)?:raw.toString(2),color=Color.White,fontSize=11.sp)}
   "maintenance"->AdminExtraCard{Text("وضع الصيانة",color=AEG,fontWeight=FontWeight.Bold);Row(verticalAlignment=Alignment.CenterVertically){Checkbox(maintenanceEnabled,{maintenanceEnabled=it});Text("تفعيل وضع الصيانة",color=Color.White)};AdminExtraField("رسالة الصيانة",maintenanceMessage,true){maintenanceMessage=it};AdminExtraButton("حفظ إعدادات الصيانة"){scope.launch{runCatching{adminExtraApi("/api/admin/maintenance",token,"POST",JSONObject().put("enabled",maintenanceEnabled).put("message",maintenanceMessage))}.onSuccess{message=if(maintenanceEnabled)"تم تفعيل وضع الصيانة." else "تم إيقاف وضع الصيانة."}.onFailure{message=it.message?:"تعذر الحفظ"}}}}
   "releases"->Column(verticalArrangement=Arrangement.spacedBy(8.dp)){AdminExtraCard{Text("إضافة إصدار جديد",color=AEG,fontWeight=FontWeight.Bold);AdminExtraField("رقم الإصدار",releaseVersion){releaseVersion=it};AdminExtraField("عنوان الإصدار",releaseTitle){releaseTitle=it};AdminExtraField("ملاحظات التحديث",releaseNotes,true){releaseNotes=it};AdminExtraButton("حفظ الإصدار"){scope.launch{runCatching{adminExtraApi("/api/admin/releases",token,"POST",JSONObject().put("version",releaseVersion).put("title",releaseTitle).put("notes",releaseNotes).put("release_type","stable").put("published",true))}.onSuccess{selectedReleaseId=it.optJSONObject("release")?.optInt("id")?:0;message="تم حفظ الإصدار. يمكنك إرفاق APK الآن."}.onFailure{message=it.message?:"تعذر حفظ الإصدار"}}}};if(selectedReleaseId>0)AdminExtraCard{Text("ملف APK للإصدار #"+selectedReleaseId,color=AEG);OutlinedButton(onClick={apkPicker.launch("application/vnd.android.package-archive")},modifier=Modifier.fillMaxWidth()){Text(if(apkUri==null)"اختيار ملف APK" else "تم اختيار ملف APK",color=AEG)};AdminExtraButton("رفع ملف APK"){val uri=apkUri;if(uri==null)message="اختر ملف APK أولاً." else scope.launch{runCatching{val bytes=ctx.contentResolver.openInputStream(uri)?.use{it.readBytes()}?:error("تعذر قراءة الملف");if(bytes.size>100*1024*1024)error("الحد الأقصى 100 ميغابايت");adminExtraUpload("/api/admin/releases/"+selectedReleaseId+"/apk",token,bytes)}.onSuccess{message="تم رفع ملف APK بنجاح.";apkUri=null;refresh()}.onFailure{message=it.message?:"فشل رفع APK"}}}}}
   "features"->Column(verticalArrangement=Arrangement.spacedBy(8.dp)){pageRows.forEach{f->var enabled by remember(f.optString("feature_key")){mutableStateOf(f.optBoolean("enabled"))};var note by remember(f.optString("feature_key")){mutableStateOf(f.optString("maintenance_message"))};AdminExtraCard{Text(f.optString("label"),color=AEG,fontWeight=FontWeight.Bold);Row(verticalAlignment=Alignment.CenterVertically){Checkbox(enabled,{enabled=it});Text(if(enabled)"الخدمة تعمل" else "الخدمة متوقفة",color=Color.White)};AdminExtraField("رسالة الصيانة",note,true){note=it};AdminExtraButton("حفظ الخدمة"){scope.launch{runCatching{adminExtraApi("/api/admin/features",token,"POST",JSONObject().put("feature_key",f.optString("feature_key")).put("enabled",enabled).put("maintenance_message",note))}.onSuccess{message="تم حفظ الخدمة.";refresh()}.onFailure{message=it.message?:"تعذر الحفظ"}}}}}}
   "effects"->Column(verticalArrangement=Arrangement.spacedBy(10.dp)){
    AdminExtraCard{
     Text("التحكم عن بُعد بمؤثرات التطبيق",color=AEG,fontWeight=FontWeight.Bold)
     Text("التغييرات تُحفظ على الخادم وتصل إلى التطبيق المثبّت تلقائياً دون تنزيل APK جديد.",color=AEM,fontSize=12.sp)
     Row(verticalAlignment=Alignment.CenterVertically){Checkbox(effectsMusic,{effectsMusic=it});Column{Text("الموسيقى الخلفية",color=Color.White,fontWeight=FontWeight.SemiBold);Text(if(effectsMusic)"السماح بتشغيل الموسيقى" else "إيقاف الموسيقى على كل الأجهزة",color=AEM,fontSize=11.sp)}}
     Divider(color=AEM.copy(alpha=.25f))
     Row(verticalAlignment=Alignment.CenterVertically){Checkbox(effectsSnow,{effectsSnow=it});Column{Text("تأثير الثلج",color=Color.White,fontWeight=FontWeight.SemiBold);Text(if(effectsSnow)"السماح بظهور الثلج" else "إخفاء الثلج على كل الأجهزة",color=AEM,fontSize=11.sp)}}
     AdminExtraButton("حفظ إعدادات التطبيق"){scope.launch{runCatching{adminExtraApi("/api/admin/app-effects",token,"POST",JSONObject().put("musicEnabled",effectsMusic).put("snowEnabled",effectsSnow))}.onSuccess{message="تم حفظ الإعدادات؛ ستصل للأجهزة تلقائياً.";refresh()}.onFailure{message=it.message?:"تعذر حفظ الإعدادات"}}}
    }
   }
   "complaints"->Column(verticalArrangement=Arrangement.spacedBy(8.dp)){pageRows.forEach{c->var reply by remember(c.optInt("id")){mutableStateOf(c.optString("admin_reply"))};var state by remember(c.optInt("id")){mutableStateOf(c.optString("status","new"))};AdminExtraCard{Text(c.optString("subject")+" · #"+c.optInt("id"),color=AEG,fontWeight=FontWeight.Bold);Text((c.optString("name")+" · "+c.optString("phone")+" · "+c.optString("category")),color=AEM,fontSize=11.sp);Text(c.optString("message"),color=Color.White);AdminExtraField("الرد الإداري",reply,true){reply=it};AdminExtraField("الحالة (new / in_progress / resolved / closed)",state){state=it};AdminExtraButton("حفظ الحالة والرد"){scope.launch{runCatching{adminExtraApi("/api/admin/complaints/"+c.optInt("id"),token,"POST",JSONObject().put("status",state).put("admin_reply",reply))}.onSuccess{message="تم تحديث الشكوى.";refresh()}.onFailure{message=it.message?:"تعذر التحديث"}}}}}}
    "reverse"->Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
     Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
      Button(onClick={reverseView="requests"},colors=ButtonDefaults.buttonColors(containerColor=if(reverseView=="requests")AEG else AEP,contentColor=if(reverseView=="requests")Color.Black else Color.White),modifier=Modifier.weight(1f)){Text("طلبات المشترين")}
      Button(onClick={reverseView="offers"},colors=ButtonDefaults.buttonColors(containerColor=if(reverseView=="offers")AEG else AEP,contentColor=if(reverseView=="offers")Color.Black else Color.White),modifier=Modifier.weight(1f)){Text("عروض المكاتب")}
     }
     AdminExtraField("بحث بالاسم أو الهاتف أو رقم الطلب أو المحافظة",reverseSearch){reverseSearch=it}
     val filtered=rows.filter{q->val hay=listOf(q.optString("id"),q.optString("buyer_name"),q.optString("buyer_phone"),q.optString("governorate"),q.optString("property_type")).joinToString(" ").lowercase();reverseSearch.isBlank()||hay.contains(reverseSearch.trim().lowercase())}
     if(reverseView=="requests"){
      filtered.drop(page*pageSize).take(pageSize).forEach{q->AdminExtraCard{
       Text("طلب مشتري #"+q.optInt("id")+" · "+q.optString("request_kind")+" · "+q.optString("property_type"),color=AEG,fontWeight=FontWeight.Bold)
       Text("صاحب الطلب: "+q.optString("buyer_name")+" · "+q.optString("buyer_phone"),color=Color.White)
       Text("المحافظة: "+q.optString("governorate")+" · الحالة: "+q.optString("status")+" · العروض: "+(q.optJSONArray("offers")?.length()?:0),color=AEM)
       Text(q.optString("details"),color=Color.White)
       AdminExtraButton(if(q.optBoolean("admin_suspended"))"إعادة تفعيل الطلب" else "تعليق الطلب"){scope.launch{runCatching{adminExtraApi("/api/admin/reverse-requests/"+q.optInt("id")+"/action",token,"POST",JSONObject().put("action",if(q.optBoolean("admin_suspended"))"activate_request" else "suspend_request"))}.onSuccess{message="تم تحديث الطلب.";refresh()}.onFailure{message=it.message?:"تعذر التنفيذ"}}}
       AdminExtraButton("إغلاق الطلب"){scope.launch{runCatching{adminExtraApi("/api/admin/reverse-requests/"+q.optInt("id")+"/action",token,"POST",JSONObject().put("action","close_request"))}.onSuccess{message="تم إغلاق الطلب.";refresh()}.onFailure{message=it.message?:"تعذر الإغلاق"}}}
       OutlinedButton(onClick={scope.launch{runCatching{adminExtraApi("/api/admin/reverse-requests/"+q.optInt("id")+"/action",token,"POST",JSONObject().put("action","delete_request"))}.onSuccess{message="تم حذف الطلب وعروضه نهائياً.";refresh()}.onFailure{message=it.message?:"تعذر الحذف"}}},modifier=Modifier.fillMaxWidth()){Text("حذف الطلب نهائياً",color=Color(0xFFE59B9B))}
      }}
     }else{
      filtered.drop(page*pageSize).take(pageSize).forEach{q->q.optJSONArray("offers").adminObjects().forEach{o->AdminExtraCard{
       Text("عرض مكتب #"+o.optInt("id")+" · على طلب المشتري #"+q.optInt("id"),color=AEG,fontWeight=FontWeight.Bold)
       Text("المكتب: "+o.optString("office_name")+" · "+o.optString("office_phone"),color=Color.White)
       Text("المشتري: "+q.optString("buyer_name")+" · "+q.optString("buyer_phone")+" · "+q.optString("governorate"),color=AEM)
       Text("السعر: "+o.optString("price")+" "+o.optString("currency")+" · الحالة: "+o.optString("status"),color=Color.White)
       Text(o.optString("description"),color=AEM)
       AdminExtraButton(if(o.optBoolean("admin_suspended"))"إعادة تفعيل العرض" else "تعليق العرض"){scope.launch{runCatching{adminExtraApi("/api/admin/reverse-requests/"+q.optInt("id")+"/action",token,"POST",JSONObject().put("action",if(o.optBoolean("admin_suspended"))"activate_offer" else "suspend_offer").put("offer_id",o.optInt("id")))}.onSuccess{message="تم تحديث العرض.";refresh()}.onFailure{message=it.message?:"تعذر التنفيذ"}}}
       if(o.optString("status")=="pending")OutlinedButton(onClick={scope.launch{runCatching{adminExtraApi("/api/admin/reverse-requests/"+q.optInt("id")+"/action",token,"POST",JSONObject().put("action","reject_offer").put("offer_id",o.optInt("id")))}.onSuccess{message="تم رفض العرض إدارياً.";refresh()}.onFailure{message=it.message?:"تعذر الرفض"}}},modifier=Modifier.fillMaxWidth()){Text("رفض العرض",color=Color(0xFFE59B9B))}
       OutlinedButton(onClick={scope.launch{runCatching{adminExtraApi("/api/admin/reverse-requests/"+q.optInt("id")+"/action",token,"POST",JSONObject().put("action","delete_offer").put("offer_id",o.optInt("id")))}.onSuccess{message="تم حذف العرض من الطرفين.";refresh()}.onFailure{message=it.message?:"تعذر الحذف"}}},modifier=Modifier.fillMaxWidth()){Text("حذف العرض من الطرفين",color=Color(0xFFE59B9B))}
      }}}
     }
     if(filtered.isEmpty())Text("لا توجد سجلات مطابقة.",color=AEM)
    }
   else->Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
    pageRows.forEach{item->val id=item.optInt("id");val heading=when(section){"users"->(item.optString("name")+" · #"+id);"business"->(item.optString("name")+" · #"+id);"codes"->item.optString("code");"market","market_completed"->(item.optString("title")+" · #"+id);"popups"->item.optString("title");"audit"->item.optString("action")+" · #"+id;else->"سجل #"+id}
     val details=when(section){"users"->"الهاتف: "+item.optString("phone")+" · "+if(item.optBoolean("is_suspended"))"موقوف" else "نشط";"business"->"الهاتف: "+item.optString("phone")+" · "+if(item.optBoolean("is_suspended"))"موقوف" else "نشط";"codes"->"المدة: "+item.optInt("duration_days")+" يوم · الاستخدام: "+item.optInt("used_count")+"/"+item.optInt("max_uses");"market","market_completed"->"الحالة: "+item.optString("status")+" · "+item.optString("price")+" "+item.optString("currency")+" · "+item.optString("governorate")+" / "+item.optString("city");"popups"->item.optString("message")+" · "+if(item.optBoolean("active"))"مفعلة" else "متوقفة";"audit"->item.optString("route")+" · HTTP "+item.optInt("status_code")+" · "+item.optString("admin_username");else->item.toString()}
     AdminExtraCard{Text(heading,color=AEG,fontWeight=FontWeight.Bold);Text(details,color=Color.White,fontSize=12.sp)
      when(section){
       "users"->{AdminExtraButton(if(item.optBoolean("is_suspended"))"إلغاء إيقاف الحساب" else "إيقاف الحساب"){scope.launch{runCatching{adminExtraApi("/api/admin/users/"+id+"/status",token,"POST",JSONObject().put("suspended",!item.optBoolean("is_suspended")).put("reason","إجراء إداري من تطبيق الإدارة"))}.onSuccess{message="تم تحديث حالة الحساب.";refresh()}.onFailure{message=it.message?:"تعذر التحديث"}}};AdminExtraButton(if(item.optBoolean("is_business_account"))"إلغاء الصفة التجارية" else "تفعيل حساب تجاري"){scope.launch{runCatching{adminExtraApi("/api/admin/users/"+id+"/business",token,"POST",JSONObject().put("enabled",!item.optBoolean("is_business_account")))}.onSuccess{message="تم تحديث نوع الحساب.";refresh()}.onFailure{message=it.message?:"تعذر التحديث"}}}}
       "business"->{AdminExtraButton(if(item.optBoolean("is_suspended"))"إلغاء الحظر / التعليق" else "حظر الحساب نهائياً"){scope.launch{runCatching{adminExtraApi("/api/admin/business-accounts/"+id+"/control",token,"POST",JSONObject().put("action",if(item.optBoolean("is_suspended"))"unblock" else "ban").put("reason","إجراء إداري"))}.onSuccess{message="تم تحديث الحساب التجاري.";refresh()}.onFailure{message=it.message?:"تعذر التنفيذ"}}};if(!item.optBoolean("is_suspended"))OutlinedButton(onClick={scope.launch{runCatching{adminExtraApi("/api/admin/business-accounts/"+id+"/control",token,"POST",JSONObject().put("action","suspend").put("amount",1).put("unit","days").put("reason","تعليق مؤقت من الإدارة"))}.onSuccess{message="تم تعليق الحساب ليوم واحد.";refresh()}.onFailure{message=it.message?:"تعذر التعليق"}}},modifier=Modifier.fillMaxWidth()){Text("تعليق مؤقت ليوم واحد",color=AEG)};OutlinedButton(onClick={scope.launch{runCatching{adminExtraApi("/api/admin/business-accounts/"+id,token,"DELETE")}.onSuccess{message="تم حذف الحساب التجاري.";refresh()}.onFailure{message=it.message?:"تعذر الحذف"}}},modifier=Modifier.fillMaxWidth()){Text("حذف الحساب التجاري",color=Color(0xFFE59B9B))}}
       "codes"->{AdminExtraButton(if(item.optBoolean("active"))"إيقاف الكود" else "تفعيل الكود"){scope.launch{runCatching{adminExtraApi("/api/admin/business-codes/"+id+"/status",token,"POST",JSONObject().put("active",!item.optBoolean("active")))}.onSuccess{refresh()}.onFailure{message=it.message?:"تعذر التنفيذ"}}};OutlinedButton(onClick={scope.launch{runCatching{adminExtraApi("/api/admin/business-codes/"+id,token,"DELETE")}.onSuccess{message="تم حذف الكود.";refresh()}.onFailure{message=it.message?:"تعذر الحذف"}}},modifier=Modifier.fillMaxWidth()){Text("حذف الكود",color=Color(0xFFE59B9B))}}
       "market","market_completed"->{val actions=if(section=="market_completed") emptyList() else listOf("approved" to "نشر","rejected" to "رفض","hidden" to "إخفاء","sold" to "تم البيع","rented" to "تم التأجير");OutlinedButton(onClick={scope.launch{runCatching{adminExtraApi("/api/admin/market/properties",token,"POST",JSONObject().put("action","moderate").put("id",id))}.onSuccess{message="اكتمل الفحص الذكي.";refresh()}.onFailure{message=it.message?:"تعذر الفحص"}}},modifier=Modifier.fillMaxWidth()){Text("إعادة الفحص بالذكاء الاصطناعي",color=AEG)};actions.forEach{(v,label)->OutlinedButton(onClick={scope.launch{runCatching{adminExtraApi("/api/admin/market/properties",token,"POST",JSONObject().put("action","status").put("id",id).put("status",v))}.onSuccess{message="تم تحديث الإعلان.";refresh()}.onFailure{message=it.message?:"تعذر التحديث"}}},modifier=Modifier.fillMaxWidth()){Text(label,color=AEG)}};OutlinedButton(onClick={scope.launch{runCatching{adminExtraApi("/api/admin/market/properties",token,"POST",JSONObject().put("action","delete").put("id",id))}.onSuccess{message="تم حذف الإعلان.";refresh()}.onFailure{message=it.message?:"تعذر الحذف"}}},modifier=Modifier.fillMaxWidth()){Text("حذف نهائي",color=Color(0xFFE59B9B))}}
       "popups"->{AdminExtraButton(if(item.optBoolean("active"))"إيقاف النافذة" else "تفعيل النافذة"){val patch=JSONObject(item.toString()).put("action","save").put("active",!item.optBoolean("active"));scope.launch{runCatching{adminExtraApi("/api/admin/popups",token,"POST",patch)}.onSuccess{message="تم تحديث النافذة.";refresh()}.onFailure{message=it.message?:"تعذر التنفيذ"}}};OutlinedButton(onClick={scope.launch{runCatching{adminExtraApi("/api/admin/popups",token,"POST",JSONObject().put("action","delete").put("id",id))}.onSuccess{message="تم حذف النافذة.";refresh()}.onFailure{message=it.message?:"تعذر الحذف"}}},modifier=Modifier.fillMaxWidth()){Text("حذف النافذة",color=Color(0xFFE59B9B))}}
      }
     }
    }
    if(rows.isEmpty())Text("لا توجد سجلات في هذا القسم.",color=AEM)
   }
  }
 }

}

@Composable private fun AdminExtraCard(content:@Composable ColumnScope.()->Unit){Column(Modifier.fillMaxWidth().background(AEP,RoundedCornerShape(15.dp)).padding(13.dp),verticalArrangement=Arrangement.spacedBy(8.dp),content=content)}
@Composable private fun AdminExtraField(label:String,value:String,multiline:Boolean=false,onChange:(String)->Unit){OutlinedTextField(value,onChange,label={Text(label)},modifier=Modifier.fillMaxWidth(),singleLine=!multiline,colors=OutlinedTextFieldDefaults.colors(focusedTextColor=Color.White,unfocusedTextColor=Color.White,focusedBorderColor=AEG,unfocusedBorderColor=AEM,focusedLabelColor=AEG,unfocusedLabelColor=AEM))}
@Composable private fun AdminExtraButton(label:String,onClick:()->Unit){Button(onClick=onClick,modifier=Modifier.fillMaxWidth(),colors=ButtonDefaults.buttonColors(containerColor=AEG,contentColor=Color.Black)){Text(label,fontWeight=FontWeight.Bold)}}
