package sy.aqari.ai.v2
import android.os.Bundle
import android.content.Intent
import android.content.Context
import android.content.ClipboardManager
import android.content.ClipData
import android.net.Uri
import android.Manifest
import android.media.MediaRecorder
import android.media.MediaPlayer
import androidx.compose.ui.geometry.Offset
import android.provider.MediaStore
import android.content.ContentValues
import android.os.Build
import android.os.Environment
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.ByteArrayOutputStream
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.util.Base64
import android.widget.Toast
import java.io.File
import java.io.FileOutputStream
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.painterResource
import androidx.compose.animation.core.*
import androidx.compose.foundation.Image
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.window.Dialog
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import com.google.firebase.messaging.FirebaseMessaging
import org.json.JSONArray
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

internal val Ink=Color(0xFF0B0C0E); internal val Panel=Color(0xFF17191D); internal val Gold=Color(0xFFD7AD62); internal val Muted=Color(0xFF9A9DA5)
private const val API="https://aqari-backend-b6sk.onrender.com"
private val AQARI_HTTP=OkHttpClient.Builder().connectTimeout(35,TimeUnit.SECONDS).readTimeout(120,TimeUnit.SECONDS).writeTimeout(60,TimeUnit.SECONDS).callTimeout(150,TimeUnit.SECONDS).retryOnConnectionFailure(true).build()

@Composable
private fun LinkifiedMessage(message: String) {
    val uriHandler = LocalUriHandler.current
    val urlPattern = Regex("https?://[^\\s]+", RegexOption.IGNORE_CASE)
    val annotated = buildAnnotatedString {
        var cursor = 0
        urlPattern.findAll(message).forEach { match ->
            append(message.substring(cursor, match.range.first))
            val raw = match.value
            val url = raw.trimEnd('.', ',', '!', '?', '،', '؛', ':', ')', ']', '}')
            val trailing = raw.substring(url.length)
            if (url.isNotEmpty()) {
                withLink(LinkAnnotation.Url(url, linkInteractionListener = { uriHandler.openUri(url) })) {
                    withStyle(SpanStyle(color = Gold, textDecoration = TextDecoration.Underline)) {
                        append(url)
                    }
                }
                append(trailing)
            } else {
                append(raw)
            }
            cursor = match.range.last + 1
        }
        append(message.substring(cursor))
    }
    Text(annotated, color = Color.White)
}


class MainActivity:ComponentActivity(){
 override fun onCreate(savedInstanceState:Bundle?){
  super.onCreate(savedInstanceState)
  window.statusBarColor=android.graphics.Color.rgb(11,12,14);window.navigationBarColor=android.graphics.Color.rgb(11,12,14)
  AqariNotificationWorker.ensureChannel(this)
  val permissionPrefs=getSharedPreferences("aqari_notifications",0)
  if(android.os.Build.VERSION.SDK_INT>=33 && !permissionPrefs.getBoolean("permission_requested",false)){
   permissionPrefs.edit().putBoolean("permission_requested",true).apply()
   if(checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED)requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS),9001)
  }
  AqariNotificationWorker.schedule(this)
  setContent{AqariApp()}
 }
}
private data class Dest(val title:String,val id:String)
private val nav=listOf(Dest("الرئيسية","home"),Dest("المساعد الذكي","chat"),Dest("دليل المكاتب العقارية","agencies"),Dest("طلبات المشترين وعروض المكاتب","reverseRequests"),Dest("السوق العقاري","publish"),Dest("سعر الصرف","exchange"),Dest("كل الأدوات","tools"),Dest("الأدوات القانونية","legaltools"),Dest("الشكاوى والمقترحات","complaints"),Dest("شارك واربح","referral"),Dest("تحميل التطبيق","appdownload"),Dest("تواصل معنا","contact"),Dest("معلومات التطبيق","about"),Dest("سياسة الخصوصية","privacy"),Dest("سياسة الاستخدام","terms"),Dest("الملف الشخصي","profile"),Dest("الإشعارات","notifications"))
@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun AqariApp(){
 val appContext=LocalContext.current;val prefs=remember{appContext.getSharedPreferences("aqari_session",0)};var page by remember{mutableStateOf("splash")};var drawer by remember{mutableStateOf(false)};var authStart by remember{mutableStateOf("login")};var loggedIn by remember{mutableStateOf(prefs.getString("phone","").orEmpty().isNotBlank())};var unreadNotifications by remember{mutableIntStateOf(0)};var appFontSize by remember{mutableFloatStateOf(prefs.getFloat("font_size",14f))};var remoteMusicEnabled by remember{mutableStateOf(prefs.getBoolean("remote_music_enabled",true))};var remoteSnowEnabled by remember{mutableStateOf(prefs.getBoolean("remote_snow_enabled",true))};var snowVisible by remember{mutableStateOf(prefs.getBoolean("snow_effect_enabled",true))};var musicPlaying by remember{mutableStateOf(false)};var musicPlayer by remember{mutableStateOf<MediaPlayer?>(null)};var showDeviceSetup by remember{mutableStateOf(false)};var deviceMode by remember{mutableStateOf(prefs.getString("device_mode","balanced")?:"balanced")}
 LaunchedEffect(Unit){kotlinx.coroutines.delay(5000);page=if(prefs.getString("phone","").orEmpty().isNotBlank()||prefs.getBoolean("entry_chosen",false))"home" else "auth"}
 LaunchedEffect(page){if(page=="home"&&!prefs.contains("device_mode"))showDeviceSetup=true}
 androidx.compose.runtime.DisposableEffect(Unit){onDispose{runCatching{musicPlayer?.release()};musicPlayer=null}}
 LaunchedEffect(Unit){while(true){runCatching{apiGet("/api/site/config").optJSONObject("appEffects")}.onSuccess{cfg->if(cfg!=null){remoteMusicEnabled=cfg.optBoolean("musicEnabled",true);remoteSnowEnabled=cfg.optBoolean("snowEnabled",true);prefs.edit().putBoolean("remote_music_enabled",remoteMusicEnabled).putBoolean("remote_snow_enabled",remoteSnowEnabled).apply()}};kotlinx.coroutines.delay(30000)}}
 LaunchedEffect(Unit){val phone=prefs.getString("phone","").orEmpty();val token=prefs.getString("token","").orEmpty();if(phone.isNotBlank()&&token.isNotBlank()){runCatching{apiPostAuth("/api/profile/get",JSONObject().put("phone",phone),token)}.onSuccess{val serverName=it.optString("name").trim();if(serverName.isNotBlank())prefs.edit().putString("name",serverName).apply()}}}
 LaunchedEffect(loggedIn){if(loggedIn){runCatching { FirebaseMessaging.getInstance().token.addOnSuccessListener{AqariFcmTokenRegistrar.register(appContext,it)} }}}
 LaunchedEffect(loggedIn,page){
  if(loggedIn){
   runCatching{
    val d=apiGetAuth("/api/notifications",prefs.getString("token","").orEmpty())
    val a=d.optJSONArray("notifications")
    if(a==null) 0 else (0 until a.length()).count{a.optJSONObject(it)?.isNull("read_at")!=false}
   }.onSuccess{unreadNotifications=it}
  }else{
   unreadNotifications=0
  }
 }
 val ds=rememberDrawerState(DrawerValue.Closed);LaunchedEffect(drawer){if(drawer)ds.open()else ds.close()}
 BackHandler(enabled=page!="home"&&page!="splash"||drawer){if(drawer)drawer=false else if(page!="splash")page="home"}
 CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl){
 ModalNavigationDrawer(drawerState=ds,drawerContent={
  ModalDrawerSheet(drawerContainerColor=Panel,modifier=Modifier.width(305.dp)){
   Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom=20.dp)){
    Text("عقاري AI",color=Gold,fontSize=27.sp,fontWeight=FontWeight.Bold,modifier=Modifier.padding(22.dp))
    nav.forEach{d->NavigationDrawerItem(label={Text(d.title,color=Color.White)},selected=page==d.id,onClick={page=d.id;drawer=false},icon={Icon(Icons.Default.ChevronLeft,null,tint=Gold)},colors=NavigationDrawerItemDefaults.colors(selectedContainerColor=Color(0xFF34302A)),modifier=Modifier.padding(horizontal=9.dp))}
   }
  }
 },gesturesEnabled=page!="splash"&&page!="auth"){
 Scaffold(containerColor=Ink,topBar={if(page!="splash"&&page!="auth")CenterAlignedTopAppBar(title={Text("عقاري AI",color=Gold,fontWeight=FontWeight.Bold)},navigationIcon={IconButton(onClick={drawer=true}){Icon(Icons.Default.Menu,null,tint=Gold)}},actions={Row(verticalAlignment=Alignment.CenterVertically){
 IconButton(onClick={
  if(musicPlaying){runCatching{musicPlayer?.pause()};musicPlaying=false}
  else if(musicPlayer!=null){runCatching{musicPlayer?.start()};musicPlaying=true}
  else runCatching{
   val player=MediaPlayer();musicPlayer=player
   player.setDataSource(appContext,Uri.parse("https://aqari-ai-sy.github.io/aqari/yurasoop-new-year-jazzy-ambient-451718.mp3"))
   player.isLooping=true
   player.setOnPreparedListener{it.start();musicPlaying=true}
   player.setOnErrorListener{_,_,_->musicPlaying=false;true}
   player.prepareAsync()
  }.onFailure{Toast.makeText(appContext,"تعذر تشغيل الموسيقى",Toast.LENGTH_SHORT).show()}
 }){Icon(if(musicPlaying)Icons.Default.PauseCircle else Icons.Default.MusicNote,null,tint=Gold)}
 IconButton(onClick={snowVisible=!snowVisible;prefs.edit().putBoolean("snow_effect_enabled",snowVisible).apply()}){Icon(Icons.Default.AcUnit,null,tint=if(snowVisible)Gold else Muted)}
 if(loggedIn)Box{IconButton(onClick={page="notifications"}){Icon(Icons.Default.Notifications,null,tint=Gold)};if(unreadNotifications>0)Text(if(unreadNotifications>99)"99+" else unreadNotifications.toString(),color=Ink,fontSize=9.sp,fontWeight=FontWeight.Bold,modifier=Modifier.align(Alignment.TopEnd).background(Gold,androidx.compose.foundation.shape.CircleShape).padding(horizontal=4.dp,vertical=1.dp))}
 if(!loggedIn)TextButton(onClick={authStart="login";page="auth"}){Text("تسجيل الدخول",color=Gold)}
}} ,colors=TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor=Ink))}){p->
  CompositionLocalProvider(LocalTextStyle provides LocalTextStyle.current.copy(fontSize=appFontSize.sp)){
  Column(Modifier.fillMaxSize().then(if(page=="splash")Modifier else Modifier.padding(p)).then(if(page=="splash")Modifier else Modifier.padding(horizontal=16.dp))){
   when(page){
    "splash"->SplashScreen(); "home"->Home{page=it}; "notifications"->NotificationsScreenNative();"tools"->ToolsHub{page=it};"legaltools"->LegalToolsHub{page=it};"agencies"->AgencyScreen(openChat={page="chat"}); "reverseRequests"->ReverseRequestsScreenNative(); "publish"->MarketScreenNative(); "chat"->ChatScreen()
    "card"->PropertyCardScreen(); "compare"->CompareScreen(); "cladding"->CladdingScreen(); "calculator"->CostCalculatorScreenNative(); "whatsappOffers"->WhatsAppOffersScreenNative(); "complaints"->ComplaintScreenNative(); "referral"->ReferralScreenNative(); "appdownload"->AppDownloadScreenNative()
    "shares"->SharesScreen(); "checklist"->ChecklistScreen(); "adgen"->AdGeneratorScreen(); "contract"->ContractScreen()
    "myads"->MyAdsScreen(); "contact"->ContactScreen(); "exchange"->ExchangeScreen(); "about"->AboutScreen(open={page=it}); "privacy"->PolicyScreen(true); "terms"->PolicyScreen(false); "profile"->ProfileScreen(openAuth={authStart="login";page="auth"},openForgot={authStart="forgot";page="auth"},onLogout={loggedIn=false},fontSize=appFontSize,onFontSize={appFontSize=it;appContext.getSharedPreferences("aqari_session",0).edit().putFloat("font_size",it).apply()},deviceMode=deviceMode,onDeviceMode={deviceMode=it;prefs.edit().putString("device_mode",it).apply()}); "auth"->AuthScreen(authStart,onMode={authStart=it},onSuccess={prefs.edit().putBoolean("entry_chosen",true).putBoolean("guest_mode",false).apply();loggedIn=true;page="home"},onGuest={prefs.edit().putBoolean("entry_chosen",true).putBoolean("guest_mode",true).apply();loggedIn=false;page="home"})
    else->Home{page=it}
   }
  }
  if(page!="splash"&&page!="auth"&&snowVisible)SnowOverlay(deviceMode)
  if(showDeviceSetup&&page=="home"){
   AlertDialog(onDismissRequest={showDeviceSetup=false},containerColor=Panel,
    title={Text("إعداد أداء التطبيق",color=Gold,fontWeight=FontWeight.Bold)},
    text={Column(verticalArrangement=Arrangement.spacedBy(9.dp)){
     Text("اختر الإعداد المناسب لهاتفك. يمكنك تغييره لاحقاً من الملف الشخصي.",color=Color.White)
     listOf("low" to "جهاز ضعيف — مؤثرات أخف","balanced" to "متوازن — الإعداد الموصى به","high" to "جهاز قوي — مؤثرات كاملة").forEach{(v,label)->
      Row(verticalAlignment=Alignment.CenterVertically){RadioButton(selected=deviceMode==v,onClick={deviceMode=v},colors=RadioButtonDefaults.colors(selectedColor=Gold));Text(label,color=Color.White,modifier=Modifier.clickable{deviceMode=v})}
     }
    }},
    confirmButton={Button(onClick={prefs.edit().putString("device_mode",deviceMode).apply();showDeviceSetup=false},colors=ButtonDefaults.buttonColors(containerColor=Gold)){Text("حفظ",color=Ink)}}
   )
  }
  }
 }
 }
 }
}
@Composable private fun SnowOverlay(deviceMode:String){
 val transition=rememberInfiniteTransition(label="snow-fall")
 val fall by transition.animateFloat(initialValue=0f,targetValue=1f,animationSpec=infiniteRepeatable(animation=tween(if(deviceMode=="low")9000 else 6000,easing=LinearEasing),repeatMode=RepeatMode.Restart),label="snow")
 androidx.compose.foundation.Canvas(Modifier.fillMaxSize()){
  val count=if(deviceMode=="low")18 else if(deviceMode=="high")72 else 42
  for(i in 0 until count){
   val x=((i*79f+31f)%size.width.coerceAtLeast(1f))
   val y=((i*113f+fall*size.height*1.45f)%size.height.coerceAtLeast(1f))
   val radius=if(deviceMode=="high")2.4.dp.toPx() else 1.7.dp.toPx()
   drawCircle(Color.White.copy(alpha=if(i%4==0).85f else .62f),radius=radius,center=Offset(x,y))
  }
 }
}
@Composable private fun Home(open:(String)->Unit){
 val ctx=LocalContext.current
 var ads by remember{mutableStateOf<List<JSONObject>>(emptyList())};var status by remember{mutableStateOf("جارٍ تحميل الإعلانات…")}
 LaunchedEffect(Unit){runCatching{apiGet("/api/ads").optJSONArray("ads").toObjects()}.onSuccess{ads=it;status=if(it.isEmpty())"لا توجد إعلانات منشورة حالياً" else ""}.onFailure{status="تعذر تحميل الإعلانات"}}
 LazyColumn(verticalArrangement=Arrangement.spacedBy(12.dp),contentPadding=PaddingValues(vertical=14.dp)){
  item{Card(colors=CardDefaults.cardColors(containerColor=Panel)){Column(Modifier.padding(20.dp)){Text("SMART REAL ESTATE LEGAL ADVISOR",color=Gold,fontSize=10.sp);Spacer(Modifier.height(10.dp));Text("قبل ما توقّع… خلّي عقاري AI يراجع معك الصورة كاملة.",color=Color.White,fontSize=23.sp,fontWeight=FontWeight.Bold);Text("مستشارك العقاري الذكي في مكان واحد",color=Muted,modifier=Modifier.padding(top=8.dp));OutlinedButton(onClick={open("publish")},modifier=Modifier.fillMaxWidth().padding(top=8.dp)){Icon(Icons.Default.HomeWork,null,tint=Gold);Spacer(Modifier.width(7.dp));Text("السوق العقاري",color=Gold)};Button(onClick={open("chat")},colors=ButtonDefaults.buttonColors(containerColor=Gold),modifier=Modifier.fillMaxWidth().padding(top=10.dp)){Text("ابدأ المحادثة",color=Ink)}}}}
  item{Text("أحدث الإعلانات العقارية",color=Gold,fontSize=19.sp,fontWeight=FontWeight.Bold)}
  if(status.isNotBlank())item{Text(status,color=Muted)}
  items(ads){a->Card(colors=CardDefaults.cardColors(containerColor=Panel),modifier=Modifier.fillMaxWidth()){Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(9.dp)){Text(a.optString("tag","إعلان عقاري"),color=Muted,fontSize=11.sp);Text(a.optString("title","إعلان عقاري"),color=Gold,fontSize=18.sp,fontWeight=FontWeight.Bold);Text(a.optString("description"),color=Color.White);val target=a.optString("target_url");if(target.isNotBlank()){Button(onClick={runCatching{ctx.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(target))) }},colors=ButtonDefaults.buttonColors(containerColor=Gold),modifier=Modifier.fillMaxWidth()){Text(a.optString("button_text").ifBlank{"عرض الإعلان"},color=Ink)}}}}}
  item{Button(onClick={open("tools")},colors=ButtonDefaults.buttonColors(containerColor=Gold),modifier=Modifier.fillMaxWidth()){Text("استعراض كل الأدوات",color=Ink)}}
 }
}
private fun nativeToolTitle(id:String)=when(id){"legaltools"->"الأدوات القانونية";"cladding"->"حاسبة الإكساء التفصيلية";"calculator"->"حاسبة التكاليف";"shares"->"حاسبة الأسهم العقارية";"adgen"->"كاتب الإعلانات";"exchange"->"سعر الصرف";"card"->"بطاقة العقار";"whatsappOffers"->"منسق عروض الواتساب";"compare"->"مقارنة العقارات";"checklist"->"قائمة فحص العقار";"contract"->"مسودات العقود";else->id}
@Composable private fun ToolsHub(open:(String)->Unit){
 val toolIds=listOf("legaltools","cladding","calculator","shares","adgen","exchange")
 LazyColumn(verticalArrangement=Arrangement.spacedBy(10.dp),contentPadding=PaddingValues(vertical=14.dp)){item{Text("مركز الأدوات العقارية",color=Gold,fontSize=23.sp,fontWeight=FontWeight.Bold);Text("كل أدوات الموقع في مكان واحد",color=Muted)}
 items(toolIds){id->Card(Modifier.fillMaxWidth().clickable{open(id)},colors=CardDefaults.cardColors(containerColor=Panel)){Row(Modifier.padding(17.dp),verticalAlignment=Alignment.CenterVertically){Text(nativeToolTitle(id),color=Color.White,fontWeight=FontWeight.SemiBold);Spacer(Modifier.weight(1f));Icon(Icons.Default.ChevronLeft,null,tint=Gold)}}}}
}
@Composable private fun LegalToolsHub(open:(String)->Unit){
 val ids=listOf("card","whatsappOffers","compare","checklist","contract")
 LazyColumn(verticalArrangement=Arrangement.spacedBy(10.dp),contentPadding=PaddingValues(vertical=14.dp)){item{Title("الأدوات العقارية القانونية");Text("اختر الأداة القانونية التي تحتاجها.",color=Muted)};items(ids){id->Card(Modifier.fillMaxWidth().clickable{open(id)},colors=CardDefaults.cardColors(containerColor=Panel)){Column(Modifier.padding(16.dp)){Text(nativeToolTitle(id),color=Gold,fontWeight=FontWeight.Bold);Text(when(id){"card"->"أنشئ بطاقة عقارية مرتبة وجاهزة للمشاركة.";"whatsappOffers"->"الصق رسائل المكاتب وافصل كل عرض ببطاقة مستقلة.";"compare"->"قارن البيانات الأساسية بين خيارين عقاريين.";"checklist"->"تحقق من أهم النقاط قبل الشراء أو الاستئجار.";else->"أنشئ مسودة أولية قابلة للتعبئة والمراجعة."},color=Muted)}}}}
}
@Composable private fun AgencyScreen(openChat:()->Unit){
 val ctx=LocalContext.current
 var offices by remember{mutableStateOf<List<JSONObject>>(emptyList())};var q by remember{mutableStateOf("")};var status by remember{mutableStateOf("جارٍ تحميل المكاتب…")}
 LaunchedEffect(Unit){runCatching{apiGet("/api/agencies").optJSONArray("agencies").toObjects()}.onSuccess{offices=it;status=if(it.isEmpty())"لا توجد مكاتب منشورة حالياً" else ""}.onFailure{status="تعذر تحميل الدليل: "+it.message}}
 Column(Modifier.fillMaxSize().padding(top=12.dp)){
  Card(shape=RoundedCornerShape(24.dp),modifier=Modifier.fillMaxWidth().border(1.dp,Gold.copy(alpha=.65f),RoundedCornerShape(24.dp)),colors=CardDefaults.cardColors(containerColor=Color(0xFF171512))){
   Column(Modifier.background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color(0xFF302416),Color(0xFF111315),Color(0xFF090A0C)))).padding(20.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
    Text("AQARI AI  ·  PRIVATE REAL ESTATE DIRECTORY",color=Gold,fontSize=9.sp,fontWeight=FontWeight.Bold)
    Text("دليل النخبة العقارية",color=Color(0xFFF2E4C8),fontSize=25.sp,fontWeight=FontWeight.Bold)
    Text("وجهتك إلى المكاتب العقارية الموثّقة. حضور راقٍ، ومعلومات واضحة، وتواصل مباشر.",color=Muted,fontSize=12.sp,lineHeight=19.sp)
    Row(verticalAlignment=Alignment.CenterVertically){Icon(Icons.Default.Verified,null,tint=Gold,modifier=Modifier.size(16.dp));Spacer(Modifier.width(6.dp));Text("مكاتب موثّقة ومعلومات مباشرة",color=Gold,fontSize=10.sp)}
   }
  }
  Spacer(Modifier.height(12.dp));Text("دليل المكاتب العقارية",color=Color(0xFFF2E4C8),fontSize=20.sp,fontWeight=FontWeight.Bold);Text("ابحث حسب اسم المكتب أو المنطقة",color=Muted,fontSize=11.sp)
  OutlinedTextField(value=q,onValueChange={q=it},modifier=Modifier.fillMaxWidth().padding(top=8.dp),singleLine=true,shape=RoundedCornerShape(15.dp),placeholder={Text("ابحث عن مكتب عقاري…",color=Muted)},leadingIcon={Icon(Icons.Default.Search,null,tint=Gold)},colors=OutlinedTextFieldDefaults.colors(focusedBorderColor=Gold,unfocusedBorderColor=Gold.copy(alpha=.3f),focusedTextColor=Color.White,unfocusedTextColor=Color.White))
  OutlinedButton(onClick=openChat,modifier=Modifier.fillMaxWidth().padding(top=8.dp),shape=RoundedCornerShape(13.dp)){Icon(Icons.Default.Chat,null,tint=Gold);Spacer(Modifier.width(7.dp));Text("العودة إلى المساعد الذكي",color=Gold)}
  LazyColumn(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(13.dp),contentPadding=PaddingValues(vertical=13.dp)){
   val list=offices.filter{first(it,"name","office_name").contains(q,true)||first(it,"region","city","area").contains(q,true)}
   if(list.isEmpty())item{Text(status.ifBlank{"لا توجد نتائج مطابقة"},color=Muted,modifier=Modifier.padding(18.dp))}
   items(list){o->
    val name=first(o,"name","office_name").ifBlank{"مكتب عقاري"};val region=first(o,"region","city","area").ifBlank{"المنطقة غير محددة"};val phone=first(o,"phone","alternate_phone");val wa=first(o,"whatsapp","phone","alternate_phone")
    Card(shape=RoundedCornerShape(21.dp),modifier=Modifier.fillMaxWidth().border(1.dp,Gold.copy(alpha=.38f),RoundedCornerShape(21.dp)),colors=CardDefaults.cardColors(containerColor=Color(0xFF17191B)),elevation=CardDefaults.cardElevation(defaultElevation=5.dp)){
     Column(Modifier.background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color(0xFF242019),Color(0xFF151719),Color(0xFF101214)))).padding(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
      Row(verticalAlignment=Alignment.CenterVertically){
       Box(Modifier.size(58.dp).border(1.dp,Gold.copy(alpha=.65f),RoundedCornerShape(17.dp)).background(Color(0xFF302719),RoundedCornerShape(17.dp)),contentAlignment=Alignment.Center){Icon(Icons.Default.Business,null,tint=Gold,modifier=Modifier.size(29.dp))}
       Spacer(Modifier.width(12.dp));Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(4.dp)){Text(name,color=Color(0xFFF4E8D0),fontSize=16.sp,fontWeight=FontWeight.Bold);Text("⌖  $region",color=Gold,fontSize=11.sp)}
       if(o.optBoolean("is_verified")){Column(horizontalAlignment=Alignment.CenterHorizontally){Icon(Icons.Default.Verified,null,tint=Color(0xFF9BCBA9),modifier=Modifier.size(21.dp));Text("موثّق",color=Color(0xFF9BCBA9),fontSize=9.sp)}}
      }
      val description=first(o,"description","details");if(description.isNotBlank())Text(description,color=Color(0xFFD2CCBF),fontSize=12.sp,lineHeight=19.sp)
      val addr=first(o,"address","location");if(addr.isNotBlank())Row(verticalAlignment=Alignment.CenterVertically){Icon(Icons.Default.LocationOn,null,tint=Gold,modifier=Modifier.size(15.dp));Spacer(Modifier.width(5.dp));Text(addr,color=Muted,fontSize=10.sp)}
      val hours=first(o,"working_hours");if(hours.isNotBlank())Text("ساعات العمل: $hours",color=Muted,fontSize=10.sp)
      Divider(color=Gold.copy(alpha=.22f))
      Row(horizontalArrangement=Arrangement.spacedBy(7.dp),verticalAlignment=Alignment.CenterVertically){
       if(phone.isNotBlank())Button(onClick={ctx.startActivity(Intent(Intent.ACTION_DIAL,Uri.parse("tel:"+phone.filter{it.isDigit()||it=='+'})))},colors=ButtonDefaults.buttonColors(containerColor=Gold),shape=RoundedCornerShape(11.dp),modifier=Modifier.weight(1f)){Icon(Icons.Default.Call,null,tint=Ink);Spacer(Modifier.width(5.dp));Text("اتصال",color=Ink,fontSize=11.sp)}
       if(wa.isNotBlank())OutlinedButton(onClick={val raw=wa.filter{it.isDigit()};val n=if(raw.startsWith("09"))"963"+raw.drop(1) else raw;ctx.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse("https://wa.me/$n")))},shape=RoundedCornerShape(11.dp),modifier=Modifier.weight(1f)){Icon(Icons.Default.Chat,null,tint=Gold);Spacer(Modifier.width(5.dp));Text("واتساب",color=Gold,fontSize=11.sp)}
       val map=first(o,"map_url","website");if(map.isNotBlank())IconButton(onClick={ctx.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(map)))}){Icon(Icons.Default.Place,null,tint=Gold)}
      }
     }
    }
   }
  }
 }
}
@Composable private fun ChatScreen(){
 val ctx=LocalContext.current
 val prefs=ctx.getSharedPreferences("aqari_session",0)
 val phone=prefs.getString("phone","").orEmpty()
 val token=prefs.getString("token","").orEmpty()
 var draft by remember{mutableStateOf("")};var attachedImage by remember{mutableStateOf<String?>(null)};var attachedAudio by remember{mutableStateOf<String?>(null)}
 var audioPath by remember{mutableStateOf<File?>(null)};var recorder by remember{mutableStateOf<MediaRecorder?>(null)};var recording by remember{mutableStateOf(false)};var recordingLocked by remember{mutableStateOf(false)};var voiceGestureActive by remember{mutableStateOf(false)};var showImagePreview by remember{mutableStateOf(false)};var liveVoiceOpen by remember{mutableStateOf(false)};var liveVoiceStatus by remember{mutableStateOf("عم نجهّز الاتصال…")};var liveVoiceTranscript by remember{mutableStateOf("")};var liveVoiceMuted by remember{mutableStateOf(false)};var selectedVoice by remember{mutableStateOf(prefs.getString("assistant_voice","Aoede")?: "Aoede")};var voicePickerExpanded by remember{mutableStateOf(false)}
 var lines by remember{mutableStateOf(listOf<Pair<Boolean,String>>(false to "أهلاً بك! أنا مستشارك القانوني العقاري الذكي. شو حابب تسألني؟"))}
 var history by remember{mutableStateOf(listOf<JSONObject>())};var sessions by remember{mutableStateOf(listOf<JSONObject>())};var currentSession by remember{mutableStateOf("")};var showSessions by remember{mutableStateOf(false)};var busy by remember{mutableStateOf(false)};var status by remember{mutableStateOf("")}
 val scope=rememberCoroutineScope()
 fun renderHistory(h:List<JSONObject>){history=h;lines=h.map{(it.optString("role")=="user") to it.optString("text")}.ifEmpty{listOf(false to "أهلاً بك! أنا مستشارك القانوني العقاري الذكي. شو حابب تسألني؟")}}
 suspend fun loadSessions(){if(phone.isBlank()||token.isBlank())return;runCatching{apiPostAuth("/api/get-sessions",JSONObject().put("phone",phone),token)}.onSuccess{data->val a=data.optJSONArray("sessions");sessions=(0 until (a?.length()?:0)).mapNotNull{a?.optJSONObject(it)}}.onFailure{status="تعذر تحميل المحادثات السابقة"}}
 suspend fun persist(){if(phone.isBlank()||token.isBlank()||history.isEmpty())return;if(currentSession.isBlank())currentSession="session_"+System.currentTimeMillis();val title=history.firstOrNull{it.optString("role")=="user"}?.optString("text").orEmpty().ifBlank{"محادثة جديدة"}.take(35);runCatching{apiPostAuth("/api/save-chat",JSONObject().put("phone",phone).put("sessionId",currentSession).put("title",title).put("history",JSONArray(history)),token)}.onFailure{status="تعذر حفظ المحادثة: "+it.message};loadSessions()}
 fun beginRecording(){runCatching{val file=File(ctx.cacheDir,"aqari_voice_${System.currentTimeMillis()}.m4a");val mr=if(Build.VERSION.SDK_INT>=31)MediaRecorder(ctx) else MediaRecorder();mr.setAudioSource(MediaRecorder.AudioSource.MIC);mr.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);mr.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);mr.setAudioEncodingBitRate(128000);mr.setAudioSamplingRate(44100);mr.setOutputFile(file.absolutePath);mr.prepare();mr.start();recorder=mr;audioPath=file;recording=true;recordingLocked=false}.onFailure{Toast.makeText(ctx,"تعذر بدء التسجيل: ${it.message}",Toast.LENGTH_LONG).show()}}
 fun stopRecording(keep:Boolean){val active=recorder;if(active!=null){runCatching{active.stop()};runCatching{active.release()}};recorder=null;recording=false;recordingLocked=false;if(keep)attachedAudio=runCatching{audioPath?.readBytes()?.let{Base64.encodeToString(it,Base64.NO_WRAP)}}.getOrNull() else{attachedAudio=null;audioPath?.delete()}}
 val permission=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()){granted->if(granted&&voiceGestureActive)beginRecording()else if(!granted)Toast.makeText(ctx,"يلزم السماح باستخدام الميكروفون",Toast.LENGTH_SHORT).show()}
 val livePermission=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()){granted->if(granted){liveVoiceTranscript="";liveVoiceMuted=false;liveVoiceOpen=true}else Toast.makeText(ctx,"يلزم السماح باستخدام الميكروفون للمحادثة المباشرة",Toast.LENGTH_LONG).show()}
 val imagePicker=rememberLauncherForActivityResult(ActivityResultContracts.GetContent()){uri->if(uri!=null)runCatching{val bytes=ctx.contentResolver.openInputStream(uri)?.use{it.readBytes()}?:error("تعذر قراءة الصورة");val mime=ctx.contentResolver.getType(uri)?:"image/jpeg";attachedImage="data:$mime;base64,"+Base64.encodeToString(bytes,Base64.NO_WRAP)}.onFailure{Toast.makeText(ctx,it.message?:"تعذر إرفاق الصورة",Toast.LENGTH_SHORT).show()}}
 LaunchedEffect(phone,token){loadSessions()}
 fun openSession(id:String){scope.launch{runCatching{apiPostAuth("/api/get-chat",JSONObject().put("phone",phone).put("sessionId",id),token)}.onSuccess{currentSession=id;val a=it.optJSONArray("history");renderHistory((0 until (a?.length()?:0)).mapNotNull{a?.optJSONObject(it)});showSessions=false;status=""}.onFailure{status="تعذر فتح المحادثة: "+it.message}}}
 fun send(){val message=draft.trim();val image=attachedImage;val audio=attachedAudio;if((message.isEmpty()&&image==null&&audio==null)||busy)return
  val visible=buildString{append(message.ifBlank{"رسالة مرفقة"});if(image!=null)append("\n📷 صورة مرفقة");if(audio!=null)append("\n🎙️ تسجيل صوتي مرفق")}
  val priorHistory=history;history=history+(JSONObject().put("role","user").put("text",visible));lines=lines+(true to visible);draft="";attachedImage=null;attachedAudio=null;busy=true
  scope.launch{val response=runCatching{val body=JSONObject().put("message",message).put("history",JSONArray(priorHistory)).put("phone",phone);if(image!=null)body.put("image",image);if(audio!=null){body.put("audio",audio);body.put("audioMimeType","audio/mp4")};first(apiPostAuth("/api/chat",body,token),"reply","response","message")}.getOrElse{"تعذر الحصول على رد: "+it.message};history=history+(JSONObject().put("role","assistant").put("text",response));lines=lines+(false to response);busy=false;persist()}
 }
 val previewBitmap=remember(attachedImage){attachedImage?.substringAfter("base64,")?.let{raw->runCatching{val bytes=Base64.decode(raw,Base64.DEFAULT);BitmapFactory.decodeByteArray(bytes,0,bytes.size)}.getOrNull()}}
 Column(Modifier.fillMaxSize().padding(vertical=8.dp)){
  Card(colors=CardDefaults.cardColors(containerColor=Panel),shape=RoundedCornerShape(19.dp),modifier=Modifier.fillMaxWidth().border(1.dp,Gold.copy(alpha=.25f),RoundedCornerShape(19.dp))){
   Row(Modifier.fillMaxWidth().padding(horizontal=12.dp,vertical=10.dp),verticalAlignment=Alignment.CenterVertically){
    Box(Modifier.size(42.dp).background(Color(0xFF33291B),RoundedCornerShape(14.dp)),contentAlignment=Alignment.Center){Icon(Icons.Default.AutoAwesome,null,tint=Gold,modifier=Modifier.size(22.dp))}
    Spacer(Modifier.width(10.dp))
    Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(2.dp)){Text("المساعد الذكي",color=Gold,fontSize=16.sp,fontWeight=FontWeight.Bold);Text("مستشارك العقاري السوري",color=Muted,fontSize=10.sp)}
    IconButton(onClick={livePermission.launch(Manifest.permission.RECORD_AUDIO)}){Icon(Icons.Default.Call,"محادثة صوتية مباشرة",tint=Gold)}
    Box{IconButton(onClick={showSessions=true}){Icon(Icons.Default.History,null,tint=Gold)};DropdownMenu(expanded=showSessions,onDismissRequest={showSessions=false}){DropdownMenuItem(text={Text("محادثة جديدة")},onClick={showSessions=false;currentSession="";history=emptyList();lines=listOf(false to "أهلاً بك! أنا مستشارك القانوني العقاري الذكي. شو حابب تسألني؟")});if(phone.isBlank())DropdownMenuItem(text={Text("سجّل الدخول لمزامنة محادثاتك")},onClick={showSessions=false}) else if(sessions.isEmpty())DropdownMenuItem(text={Text("لا توجد محادثات محفوظة")},onClick={showSessions=false}) else sessions.forEach{session->DropdownMenuItem(text={Text(session.optString("title","محادثة سابقة"),maxLines=1)},onClick={openSession(session.optString("id"))})}}}
   }
  }
  if(status.isNotBlank())Text(status,color=Gold,fontSize=11.sp)
  LazyColumn(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(14.dp),contentPadding=PaddingValues(vertical=14.dp)){
   itemsIndexed(lines){index,line->
    val (user,msg)=line
    Row(Modifier.fillMaxWidth(),horizontalArrangement=if(user)Arrangement.Start else Arrangement.End){
     Card(colors=CardDefaults.cardColors(containerColor=if(user)Color(0xFF30271C) else Color(0xFF171B21)),shape=RoundedCornerShape(topStart=if(user)22.dp else 8.dp,topEnd=if(user)8.dp else 22.dp,bottomStart=22.dp,bottomEnd=22.dp),modifier=Modifier.widthIn(max=330.dp).border(1.dp,if(user)Color(0xFF806338)else Color(0xFF51452F),RoundedCornerShape(22.dp)),elevation=CardDefaults.cardElevation(defaultElevation=2.dp)){
      Column(Modifier.padding(horizontal=15.dp,vertical=13.dp),verticalArrangement=Arrangement.spacedBy(9.dp)){
       Row(verticalAlignment=Alignment.CenterVertically){
        Box(Modifier.size(27.dp).background(if(user)Color(0xFF5A4324)else Color(0xFF3A3020),RoundedCornerShape(50)),contentAlignment=Alignment.Center){Icon(if(user)Icons.Default.Person else Icons.Default.AutoAwesome,null,tint=Gold,modifier=Modifier.size(16.dp))}
        Spacer(Modifier.width(8.dp))
        Text(if(user)"أنت" else "عقاري AI · المستشار العقاري",color=if(user)Color(0xFFE6C98E)else Gold,fontSize=11.sp,fontWeight=FontWeight.Bold)
        Spacer(Modifier.weight(1f))
        if(!user)IconButton(onClick={val cm=ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager;cm.setPrimaryClip(ClipData.newPlainText("رد عقاري AI",msg));Toast.makeText(ctx,"تم نسخ الرد",Toast.LENGTH_SHORT).show()},modifier=Modifier.size(30.dp)){Icon(Icons.Default.ContentCopy,"نسخ الرسالة",tint=Muted,modifier=Modifier.size(16.dp))}
       }
       LinkifiedMessage(msg)
      }
     }
    }
   }
   if(busy)item{Text("عقاري AI عم يجهّز الرد…",color=Gold)}
   }
  if(previewBitmap!=null){Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp),modifier=Modifier.padding(bottom=7.dp)){Image(bitmap=previewBitmap.asImageBitmap(),contentDescription="معاينة الصورة",modifier=Modifier.size(76.dp).clickable{showImagePreview=true},contentScale=ContentScale.Crop);IconButton(onClick={attachedImage=null;showImagePreview=false}){Icon(Icons.Default.Close,"حذف الصورة",tint=Color.Red)};Text("اضغط على الصورة لمعاينتها",color=Muted,fontSize=11.sp)}}
  if(attachedAudio!=null)Row(verticalAlignment=Alignment.CenterVertically){Text("🎙️ تسجيل صوتي جاهز للإرسال",color=Gold,fontSize=12.sp,modifier=Modifier.weight(1f));IconButton(onClick={attachedAudio=null;audioPath?.delete()}){Icon(Icons.Default.Close,"حذف التسجيل",tint=Color.Red)}}
  Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(2.dp)){
   IconButton(enabled=!busy,onClick={send()}){Icon(Icons.Default.Send,null,tint=Gold)}
   Box(
    modifier = Modifier.size(50.dp).pointerInput(Unit) {
     var dragX = 0f
     var dragY = 0f
     detectDragGesturesAfterLongPress(
      onDragStart = {
       dragX = 0f; dragY = 0f
       voiceGestureActive = true
       recordingLocked = false
       permission.launch(Manifest.permission.RECORD_AUDIO)
      },
      onDrag = { change, delta ->
       change.consume()
       dragX += delta.x
       dragY += delta.y
       if (dragY < -75f && recording) recordingLocked = true
       if (dragX < -105f && recording) {
        voiceGestureActive = false
        stopRecording(false)
        Toast.makeText(ctx, "تم إلغاء التسجيل", Toast.LENGTH_SHORT).show()
       }
      },
      onDragEnd = {
       voiceGestureActive = false
       if (recording && !recordingLocked) { stopRecording(true); send() }
      },
      onDragCancel = {
       voiceGestureActive = false
       if (recording && !recordingLocked) { stopRecording(true); send() }
      }
     )
    },
    contentAlignment = Alignment.Center
   ) {
    Box(Modifier.size(46.dp).background(if(recording)Color(0xFF3A2420) else Panel, RoundedCornerShape(50)),contentAlignment=Alignment.Center){Icon(Icons.Default.Mic, null, tint = if (recording) Color(0xFFFF6B62) else Gold)}
   }
   OutlinedTextField(draft,{draft=it},modifier=Modifier.weight(1f),placeholder={Text("اكتب سؤالك العقاري…",color=Muted)},maxLines=4,colors=OutlinedTextFieldDefaults.colors(focusedTextColor=Color.White,unfocusedTextColor=Color.White,cursorColor=Gold,focusedBorderColor=Gold,unfocusedBorderColor=Muted))
   IconButton(onClick={imagePicker.launch("image/*")},enabled=!busy){Icon(Icons.Default.Image,null,tint=Gold)}
  }
  if(recording) Text(if(recordingLocked)"التسجيل مستمر" else "جارٍ التسجيل…",color=Gold,fontSize=10.sp,modifier=Modifier.padding(start=8.dp))
  if(recording&&recordingLocked){Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.End,verticalAlignment=Alignment.CenterVertically){IconButton(onClick={stopRecording(false)}){Icon(Icons.Default.DeleteOutline,"إلغاء التسجيل",tint=Color(0xFFFF6B62))};IconButton(onClick={stopRecording(true);send()},enabled=!busy){Icon(Icons.Default.Send,"إرسال التسجيل",tint=Gold)}}}
  if (showImagePreview && previewBitmap != null) {
   Dialog(onDismissRequest = { showImagePreview = false }) {
    Surface(color = Panel, shape = RoundedCornerShape(16.dp)) {
     Image(
      bitmap = previewBitmap.asImageBitmap(),
      contentDescription = "الصورة بالحجم الكامل",
      modifier = Modifier.fillMaxWidth().clickable { showImagePreview = false },
      contentScale = ContentScale.Fit
     )
    }
   }
  }
  if(liveVoiceOpen){
   val liveSession=remember(selectedVoice){GeminiLiveVoiceSession(ctx,selectedVoice,{message->liveVoiceStatus=message},{line->val speaker=line.substringBefore(":");val previous=liveVoiceTranscript.lines().filterNot{it.substringBefore(":")==speaker};liveVoiceTranscript=(previous+line).takeLast(4).joinToString("\n")})}
   LaunchedEffect(liveSession){liveSession.start()}
   DisposableEffect(liveSession){onDispose{liveSession.stop()}}
   val pulse by rememberInfiniteTransition(label="voice-orbit").animateFloat(initialValue=0.72f,targetValue=1f,animationSpec=infiniteRepeatable(animation=tween(1150,easing=FastOutSlowInEasing),repeatMode=RepeatMode.Reverse),label="voice-pulse")
   Dialog(onDismissRequest={liveVoiceOpen=false}){
    Card(modifier=Modifier.fillMaxWidth().widthIn(max=520.dp).border(1.dp,Gold.copy(alpha=.38f),RoundedCornerShape(28.dp)),colors=CardDefaults.cardColors(containerColor=Color(0xFF111317)),shape=RoundedCornerShape(28.dp),elevation=CardDefaults.cardElevation(defaultElevation=12.dp)){
     Column(Modifier.fillMaxWidth().padding(22.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(13.dp)){
      Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
       Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(3.dp)){Text("المحادثة الصوتية",color=Gold,fontSize=20.sp,fontWeight=FontWeight.Bold);Text("عقاري AI · تواصل مباشر بالصوت",color=Muted,fontSize=11.sp)}
       IconButton(onClick={liveVoiceOpen=false}){Icon(Icons.Default.Close,"إغلاق",tint=Muted)}
      }
      Box(Modifier.padding(vertical=5.dp).size(150.dp),contentAlignment=Alignment.Center){
       Box(Modifier.size((138f*pulse).dp).border(1.dp,Gold.copy(alpha=.22f),RoundedCornerShape(50)))
       Box(Modifier.size(116.dp).background(Color(0xFF282116),RoundedCornerShape(50)).border(1.dp,Gold.copy(alpha=.58f),RoundedCornerShape(50)),contentAlignment=Alignment.Center){Icon(Icons.Default.Mic,null,tint=Gold,modifier=Modifier.size(43.dp))}
      }
      Text("احكي براحتك… أنا عم اسمعك",color=Color.White,fontSize=16.sp,fontWeight=FontWeight.SemiBold)
      Text(liveVoiceStatus.replace("Gemini","عقاري AI"),color=Gold,fontSize=12.sp)
      Box(Modifier.fillMaxWidth()){
       OutlinedButton(onClick={voicePickerExpanded=true},modifier=Modifier.fillMaxWidth(),shape=RoundedCornerShape(14.dp),colors=ButtonDefaults.outlinedButtonColors(contentColor=Gold)){
        Icon(Icons.Default.RecordVoiceOver,null,tint=Gold);Spacer(Modifier.width(8.dp));Text("صوت المساعد: "+mapOf("Zephyr" to "زيفير","Puck" to "باك","Charon" to "شارون","Kore" to "كوري","Fenrir" to "فينرير","Leda" to "ليدا","Orus" to "أوروس","Aoede" to "أويدي","Callirrhoe" to "كاليروهي","Autonoe" to "أوتونوئي","Enceladus" to "إنسيلادوس","Iapetus" to "يابيتوس","Umbriel" to "أمبرييل","Algieba" to "ألجيبا","Despina" to "ديسبينا","Erinome" to "إيرينومي","Algenib" to "ألجنيب","Rasalgethi" to "راسالغيتي","Laomedeia" to "لاوميديا","Achernar" to "أخرنار","Alnilam" to "ألنيلام","Schedar" to "شيدار","Gacrux" to "غاكروكس","Pulcherrima" to "بولشيريما","Achird" to "أخيرد","Zubenelgenubi" to "زوبن الجنوبي","Vindemiatrix" to "فينديمياتريكس","Sadachbia" to "ساداخبيا","Sadaltager" to "سادالتاجر","Sulafat" to "سولافات")[selectedVoice] ?: selectedVoice,color=Gold);Spacer(Modifier.weight(1f));Icon(Icons.Default.ExpandMore,null,tint=Gold)
       }
       DropdownMenu(expanded=voicePickerExpanded,onDismissRequest={voicePickerExpanded=false},modifier=Modifier.heightIn(max=330.dp).background(Panel)){
        listOf("Zephyr" to ("زيفير" to "مشرق"),"Puck" to ("باك" to "مرح"),"Charon" to ("شارون" to "واضح"),"Kore" to ("كوري" to "حازم"),"Fenrir" to ("فينرير" to "حماسي"),"Leda" to ("ليدا" to "شاب"),"Orus" to ("أوروس" to "حازم وعميق"),"Aoede" to ("أويدي" to "ناعم"),"Callirrhoe" to ("كاليروهي" to "هادئ"),"Autonoe" to ("أوتونوئي" to "مشرق"),"Enceladus" to ("إنسيلادوس" to "هادئ ونَفَسي"),"Iapetus" to ("يابيتوس" to "واضح"),"Umbriel" to ("أمبرييل" to "عفوي"),"Algieba" to ("ألجيبا" to "سلس"),"Despina" to ("ديسبينا" to "سلس وهادئ"),"Erinome" to ("إيرينومي" to "صافي"),"Algenib" to ("ألجنيب" to "أجش"),"Rasalgethi" to ("راسالغيتي" to "إخباري"),"Laomedeia" to ("لاوميديا" to "متحمس"),"Achernar" to ("أخرنار" to "ناعم جداً"),"Alnilam" to ("ألنيلام" to "حازم"),"Schedar" to ("شيدار" to "متوازن"),"Gacrux" to ("غاكروكس" to "ناضج"),"Pulcherrima" to ("بولشيريما" to "مباشر"),"Achird" to ("أخيرد" to "ودود"),"Zubenelgenubi" to ("زوبن الجنوبي" to "عفوي"),"Vindemiatrix" to ("فينديمياتريكس" to "لطيف"),"Sadachbia" to ("ساداخبيا" to "حيوي"),"Sadaltager" to ("سادالتاجر" to "خبير"),"Sulafat" to ("سولافات" to "دافئ")).forEach{(voice,display)->DropdownMenuItem(text={Column{Text(display.first,color=if(voice==selectedVoice)Gold else Color.White,fontWeight=FontWeight.SemiBold);Text(display.second,color=Muted,fontSize=10.sp)}},onClick={selectedVoice=voice;liveVoiceMuted=false;prefs.edit().putString("assistant_voice",voice).apply();liveVoiceTranscript="";liveVoiceStatus="عم نبدّل صوت المساعد…";voicePickerExpanded=false})}
       }
      }
      if(liveVoiceTranscript.isNotBlank()){Card(Modifier.fillMaxWidth().heightIn(max=150.dp),colors=CardDefaults.cardColors(containerColor=Panel),shape=RoundedCornerShape(15.dp)){Text(liveVoiceTranscript,color=Color.White,fontSize=12.sp,lineHeight=20.sp,modifier=Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(13.dp))}}else{Text("تقدر تقاطع المساعد بأي لحظة، واختيار الصوت محفوظ تلقائياً.",color=Muted,fontSize=11.sp)}
      Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(10.dp)){
       OutlinedButton(onClick={liveVoiceMuted=!liveVoiceMuted;liveSession.setMuted(liveVoiceMuted)},modifier=Modifier.weight(1f),shape=RoundedCornerShape(14.dp)){Icon(if(liveVoiceMuted)Icons.Default.MicOff else Icons.Default.Mic,null,tint=Gold);Spacer(Modifier.width(6.dp));Text(if(liveVoiceMuted)"إلغاء الكتم" else "كتم الميكروفون",color=Gold)}
       Button(onClick={liveVoiceOpen=false},modifier=Modifier.weight(1f),shape=RoundedCornerShape(14.dp),colors=ButtonDefaults.buttonColors(containerColor=Color(0xFF8D3C38))){Icon(Icons.Default.CallEnd,null,tint=Color.White);Spacer(Modifier.width(6.dp));Text("إنهاء المكالمة",color=Color.White)}
      }
     }
    }
   }
  }
 }
}

@Composable private fun CladdingScreen(){
 var area by remember{mutableStateOf("")};var level by remember{mutableStateOf("اقتصادي")};var result by remember{mutableStateOf("")};val rates=listOf("اقتصادي" to 120.0,"متوسط" to 180.0,"جيد" to 250.0,"ممتاز" to 350.0)
 Column(Modifier.verticalScroll(rememberScrollState()).padding(vertical=14.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){Title("حاسبة الإكساء التفصيلية");Text("المساحة (م²)",color=Muted);Field("أدخل المساحة",area){area=it};Text("مستوى الإكساء",color=Muted);rates.forEach{(n,_)->Row(verticalAlignment=Alignment.CenterVertically){RadioButton(level==n,{level=n},colors=RadioButtonDefaults.colors(selectedColor=Gold));Text(n,color=Color.White)}};Text("أسعار تقديرية للمتر المربع بالدولار، وقد تختلف حسب المدينة والمواد وأجور التنفيذ.",color=Muted,fontSize=12.sp);Text("سعر المتر للمستوى المحدد: $"+fmt(rates.first{it.first==level}.second),color=Gold,fontWeight=FontWeight.Bold);GoldButton("احسب التكلفة"){val a=area.toDoubleOrNull()?:0.0;val rate=rates.first{it.first==level}.second;result=if(a<=0)"أدخل مساحة صحيحة" else "المستوى: $level\nسعر المتر التقديري: $"+fmt(rate)+"\nالمساحة: "+fmt(a)+" م²\nالإجمالي التقديري: $"+fmt(a*rate)};Result(result)}
}
@Composable private fun SharesScreen(){
 var area by remember{mutableStateOf("")};var units by remember{mutableStateOf("")};var value by remember{mutableStateOf("")};var mode by remember{mutableStateOf("area")};var result by remember{mutableStateOf("")}
 Column(Modifier.verticalScroll(rememberScrollState()).padding(vertical=14.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){Title("حاسبة الأسهم العقارية");Field("المساحة الإجمالية (م²)",area){area=it};Field("عدد الأسهم الإجمالي",units){units=it};Field("أدخل قيمة",value){value=it};Text("نوع الإدخال",color=Muted);Row(verticalAlignment=Alignment.CenterVertically){RadioButton(mode=="area",{mode="area"},colors=RadioButtonDefaults.colors(selectedColor=Gold));Text("مساحة بالمتر المربع",color=Color.White);Spacer(Modifier.width(12.dp));RadioButton(mode=="shares",{mode="shares"},colors=RadioButtonDefaults.colors(selectedColor=Gold));Text("عدد الأسهم",color=Color.White)}
 GoldButton("احسب"){val a=area.toDoubleOrNull()?:0.0;val u=units.toDoubleOrNull()?:0.0;val v=value.toDoubleOrNull()?:0.0;if(a<=0||u<=0||v<=0)result="أدخل جميع القيم بشكل صحيح" else{val one=a/u;val r=if(mode=="area")"${"%.4f".format(v/one)} سهم" else "${"%.2f".format(v*one)} م²";val pct=if(mode=="area")v/a*100 else v*one/a*100;result="مساحة السهم الواحد: ${"%.2f".format(one)} م²\nالنتيجة: $r\nالنسبة: ${"%.2f".format(pct)}%"}};Result(result)}
}
@Composable private fun ChecklistScreen(){
 val checks=listOf("مطابقة هوية المالك وصفته القانونية","الاطلاع على سند الملكية والطابو والقيود","التحقق من الرهون والحجوزات والإشارات","التأكد من المساحة والحدود والوصف","فحص سلامة البناء والرطوبة والتمديدات","مراجعة فواتير الخدمات والالتزامات","توثيق السعر وطريقة الدفع والتسليم","مراجعة العقد مع محامٍ مختص")
 val state= remember{ mutableStateListOf<Boolean>().apply{repeat(checks.size){add(false)}}}
 Column(Modifier.fillMaxSize().padding(vertical=14.dp)){Title("قائمة فحص العقار");Text("علّم على ما تحققت منه قبل الشراء أو الاستئجار.",color=Muted);LazyColumn(Modifier.weight(1f)){items(checks.size){i->Card(Modifier.fillMaxWidth().padding(vertical=4.dp),colors=CardDefaults.cardColors(containerColor=Panel)){Row(Modifier.clickable{state[i]=!state[i]}.padding(12.dp),verticalAlignment=Alignment.CenterVertically){Checkbox(state[i],{state[i]=it},colors=CheckboxDefaults.colors(checkedColor=Gold));Text(checks[i],color=Color.White)}}}};val done=state.count{it};Text("أنجزت $done من ${checks.size} (${done*100/checks.size}%).",color=Gold);Text("هذه القائمة للتذكير ولا تغني عن تدقيق المستندات لدى الجهات المختصة.",color=Muted,fontSize=12.sp)}
}
@Composable private fun CompareScreen(){
 var an by remember{mutableStateOf("")};var ap by remember{mutableStateOf("")};var aa by remember{mutableStateOf("")};var bn by remember{mutableStateOf("")};var bp by remember{mutableStateOf("")};var ba by remember{mutableStateOf("")};var result by remember{mutableStateOf("")}
 Column(Modifier.verticalScroll(rememberScrollState()).padding(vertical=14.dp),verticalArrangement=Arrangement.spacedBy(9.dp)){Title("مقارنة العقارات");Text("الخيار الأول",color=Gold);Field("اسم العقار",an){an=it};Field("السعر",ap){ap=it};Field("المساحة",aa){aa=it};Divider(color=Muted);Text("الخيار الثاني",color=Gold);Field("اسم العقار",bn){bn=it};Field("السعر",bp){bp=it};Field("المساحة",ba){ba=it};GoldButton("قارن البيانات"){val p1=ap.toDoubleOrNull()?:0.0;val a1=aa.toDoubleOrNull()?:0.0;val p2=bp.toDoubleOrNull()?:0.0;val a2=ba.toDoubleOrNull()?:0.0;result=if(p1<=0||a1<=0||p2<=0||a2<=0)"أدخل السعر والمساحة بشكل صحيح" else{val x=p1/a1;val y=p2/a2;"${an.ifBlank{"الخيار الأول"}}: $"+fmt(x)+" / م²\n${bn.ifBlank{"الخيار الثاني"}}: $"+fmt(y)+" / م²\nالأقل سعراً للمتر: "+if(x<y)an.ifBlank{"الخيار الأول"}else bn.ifBlank{"الخيار الثاني"}+"\nلا تعتمد على السعر وحده؛ قارن الموقع والحالة القانونية وجودة البناء."}};Result(result)}
}
@Composable private fun AdGeneratorScreen(){
 var type by remember{mutableStateOf("شقة سكنية")};var area by remember{mutableStateOf("")};var size by remember{mutableStateOf("")};var price by remember{mutableStateOf("")};var features by remember{mutableStateOf("")};val ctx=LocalContext.current;var result by remember{mutableStateOf<List<String>>(emptyList())};var status by remember{mutableStateOf("")};var busy by remember{mutableStateOf(false)};val scope=rememberCoroutineScope()
 Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical=14.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){Title("كاتب الإعلانات العقارية");Text("نوع العقار",color=Muted);var expanded by remember{mutableStateOf(false)};Box{OutlinedButton(onClick={expanded=true}){Text(type,color=Gold)};DropdownMenu(expanded,{expanded=false}){listOf("شقة سكنية","منزل مستقل","محل تجاري","مكتب","أرض").forEach{DropdownMenuItem(text={Text(it)},onClick={type=it;expanded=false})}}};Field("المنطقة",area){area=it};Field("المساحة",size){size=it};Field("السعر بالدولار",price){price=it};Field("ميزات العقار",features){features=it};GoldButton(if(busy)"جارٍ إنشاء الإعلان…" else "إنشاء 3 إعلانات"){if(area.isBlank()||features.isBlank()||busy)status="أدخل المنطقة والميزات أولاً" else{busy=true;status="";scope.launch{val data=JSONObject().put("area",area).put("specs","نوع العقار: $type؛ $size؛ $features").put("price",price);val res=runCatching{apiPost("/api/generate-ad",data)};res.onSuccess{result=it.optJSONArray("ads").toStrings().map{stripAdHeading(it)};if(result.isEmpty())status="لم تصل نصوص الإعلانات"} .onFailure{status="تعذر إنشاء الإعلان: "+it.message};busy=false}}};if(status.isNotBlank())Text(status,color=Gold);result.forEachIndexed{i,a->Card(colors=CardDefaults.cardColors(containerColor=Panel)){Column(Modifier.padding(12.dp)){Text(listOf("النسخة الأولى (رسمية احترافية)","النسخة الثانية (تسويقية جذابة)","النسخة الثالثة (مختصرة ومباشرة)").getOrElse(i){"النسخة ${i+1}"},color=Gold,fontWeight=FontWeight.Bold);Text(a,color=Color.White);TextButton(onClick={copyText(ctx,a)}){Text("نسخ نص الإعلان فقط",color=Gold)}}}}}
}
@Composable private fun ContractScreen(){
 val ctx=LocalContext.current;var type by remember{mutableStateOf("عقد إيجار عقار")};var region by remember{mutableStateOf("")};var details by remember{mutableStateOf("")};var result by remember{mutableStateOf("")};var busy by remember{mutableStateOf(false)};val scope=rememberCoroutineScope()
 Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical=14.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){Title("منشئ مسودات العقود");var expanded by remember{mutableStateOf(false)};Box{OutlinedButton(onClick={expanded=true}){Text(type,color=Gold)};DropdownMenu(expanded,{expanded=false}){listOf("عقد إيجار عقار","عقد بيع عقار","اتفاق وعد بالبيع","عقد استثمار عقاري","اتفاق تسوية عقارية").forEach{DropdownMenuItem(text={Text(it)},onClick={type=it;expanded=false})}}};Field("المدينة / المنطقة (اختياري)",region){region=it};Field("التفاصيل والشروط (اختياري)",details){details=it};GoldButton(if(busy)"جارٍ إعداد المسودة…" else "إنشاء مسودة العقد"){if(!busy){busy=true;scope.launch{result=runCatching{apiPost("/api/generate-contract",JSONObject().put("type",type).put("details",(if(region.isNotBlank())"المنطقة: $region\n" else "")+details)).optString("contract")}.getOrElse{"تعذر إنشاء المسودة: "+it.message};busy=false}}};if(result.isNotBlank()){Card(colors=CardDefaults.cardColors(containerColor=Panel)){Text(result,color=Color.White,modifier=Modifier.padding(14.dp))};Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){OutlinedButton(onClick={copyText(ctx,result)}){Text("نسخ المسودة",color=Gold)};Button(onClick={saveTextAsPdf(ctx,"Aqari-AI-Contract",result)},colors=ButtonDefaults.buttonColors(containerColor=Gold)){Text("حفظ PDF",color=Ink)}}};Text("هذه مسودة استرشادية ولا تغني عن مراجعة محامٍ مختص.",color=Muted,fontSize=12.sp)}
}
@Composable private fun MyAdsScreen(){
 val ctx=LocalContext.current;var details by remember{mutableStateOf("")}
 Column(Modifier.verticalScroll(rememberScrollState()).padding(vertical=14.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){Title("إعلاناتكم");Text("اكتب تفاصيل إعلانك لإرساله إلى فريق عقاري AI عبر واتساب.",color=Muted);Field("تفاصيل الإعلان",details){details=it};GoldButton("إرسال الإعلان عبر واتساب"){if(details.isNotBlank()){val message="📢 إعلان عبر عقاري AI\n\n"+details;val uri=Uri.parse("https://wa.me/963950509594?text="+URLEncoder.encode(message,"UTF-8"));ctx.startActivity(Intent(Intent.ACTION_VIEW,uri))}}}
}
@Composable private fun ContactScreen(){
 val ctx=LocalContext.current
 Column(Modifier.verticalScroll(rememberScrollState()).padding(vertical=18.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){Title("تواصل معنا");Text("البريد الإلكتروني للدعم",color=Muted);GoldButton("إرسال بريد إلكتروني"){ctx.startActivity(Intent(Intent.ACTION_SENDTO,Uri.parse("mailto:aqariaisy@gmail.com")))};Text("واتساب الدعم",color=Muted);GoldButton("مراسلة الدعم عبر واتساب"){ctx.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse("https://wa.me/963950509594")))}}
}
@Composable private fun ExchangeScreen(){
 var marketBuy by remember{mutableStateOf(0.0)};var marketSell by remember{mutableStateOf(0.0)};var cbsBuy by remember{mutableStateOf(0.0)};var cbsSell by remember{mutableStateOf(0.0)}
 var status by remember{mutableStateOf("جارٍ تحميل الأسعار…")};var usd by remember{mutableStateOf("")};var syp by remember{mutableStateOf("")};var fromUsd by remember{mutableStateOf(true)};var busy by remember{mutableStateOf(false)};val scope=rememberCoroutineScope()
 fun fmtRate(v:Double)=if(v>0)String.format("%,.0f",v) else "—"
 fun refresh(){busy=true;scope.launch{runCatching{apiGet("/api/get-rate")}.onSuccess{data->
  val m=data.optJSONArray("marketRates")?.let{a->(0 until a.length()).mapNotNull{a.optJSONObject(it)}.firstOrNull{it.optString("currency")=="USD"}}
  val c=data.optJSONArray("cbsRates")?.let{a->(0 until a.length()).mapNotNull{a.optJSONObject(it)}.firstOrNull{it.optString("currency")=="USD"}}
  marketBuy=m?.optDouble("buy",0.0)?:0.0;marketSell=m?.optDouble("sell",0.0)?:0.0;cbsBuy=c?.optDouble("buy",0.0)?:0.0;cbsSell=c?.optDouble("sell",0.0)?:0.0
  status=if(marketSell>0||cbsSell>0)"تم التحديث من المصدر المرتبط" else "لم يرجع المصدر أسعار الدولار"
 }.onFailure{status="تعذر جلب السعر: "+it.message};busy=false}}
 LaunchedEffect(Unit){refresh()}
 Column(Modifier.verticalScroll(rememberScrollState()).padding(vertical=14.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
  Title("سعر الصرف");Text(status,color=Muted);GoldButton(if(busy)"جارٍ التحديث…" else "تحديث الأسعار"){if(!busy)refresh()}
  RateCard("سعر السوق",marketBuy,marketSell,::fmtRate);RateCard("المصرف المركزي",cbsBuy,cbsSell,::fmtRate)
  Text("حاسبة التحويل",color=Gold,fontSize=18.sp,fontWeight=FontWeight.Bold)
  Row(verticalAlignment=Alignment.CenterVertically){RadioButton(fromUsd,{fromUsd=true},colors=RadioButtonDefaults.colors(selectedColor=Gold));Text("دولار إلى ليرة",color=Color.White);RadioButton(!fromUsd,{fromUsd=false},colors=RadioButtonDefaults.colors(selectedColor=Gold));Text("ليرة إلى دولار",color=Color.White)}
  if(fromUsd){Field("المبلغ بالدولار ($)",usd){usd=it;val n=it.toDoubleOrNull()?:0.0;syp=if(marketSell>0)fmtRate(n*marketSell) else ""};Field("ما يعادله بالليرة السورية",syp){}}else{Field("المبلغ بالليرة السورية",syp){syp=it;val n=it.toDoubleOrNull()?:0.0;usd=if(marketSell>0)String.format("%,.2f",n/marketSell) else ""};Field("ما يعادله بالدولار ($)",usd){}}
  Text("تستخدم الحاسبة سعر مبيع الدولار في السوق عند توفره، وإلا سعر المصرف المركزي.",color=Muted,fontSize=12.sp)
 }
}
@Composable private fun RateCard(title:String,buy:Double,sell:Double,format:(Double)->String){Card(colors=CardDefaults.cardColors(containerColor=Panel),modifier=Modifier.fillMaxWidth()){Column(Modifier.padding(15.dp),verticalArrangement=Arrangement.spacedBy(7.dp)){Text(title,color=Gold,fontWeight=FontWeight.Bold);Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){Text("شراء الدولار",color=Muted);Text(format(buy)+" ل.س",color=Color.White)};Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){Text("مبيع الدولار",color=Muted);Text(format(sell)+" ل.س",color=Color.White)}}}}
@Composable private fun PropertyCardScreen(){
 val ctx=LocalContext.current
 var title by remember{mutableStateOf("")};var area by remember{mutableStateOf("")};var price by remember{mutableStateOf("")};var size by remember{mutableStateOf("")};var rooms by remember{mutableStateOf("")};var phone by remember{mutableStateOf("")};var desc by remember{mutableStateOf("")};var officeLogo by remember{mutableStateOf<Bitmap?>(null)};var propertyPhoto by remember{mutableStateOf<Bitmap?>(null)}
 val logoPicker=rememberLauncherForActivityResult(ActivityResultContracts.GetContent()){uri->if(uri!=null)runCatching{val bytes=ctx.contentResolver.openInputStream(uri)?.use{it.readBytes()}?:error("تعذر قراءة الشعار");officeLogo=BitmapFactory.decodeByteArray(bytes,0,bytes.size)?:error("ملف الشعار غير صالح")}.onFailure{Toast.makeText(ctx,it.message?: "تعذر تحميل الشعار",Toast.LENGTH_SHORT).show()}}
 val photoPicker=rememberLauncherForActivityResult(ActivityResultContracts.GetContent()){uri->if(uri!=null)runCatching{val bytes=ctx.contentResolver.openInputStream(uri)?.use{it.readBytes()}?:error("تعذر قراءة الصورة");propertyPhoto=BitmapFactory.decodeByteArray(bytes,0,bytes.size)?:error("ملف الصورة غير صالح")}.onFailure{Toast.makeText(ctx,it.message?: "تعذر تحميل صورة العقار",Toast.LENGTH_SHORT).show()}}
 Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical=14.dp),verticalArrangement=Arrangement.spacedBy(11.dp)){
  Title("استوديو بطاقة العقار");Text("أنشئ بطاقة عرض فاخرة جاهزة للحفظ والمشاركة.",color=Muted,fontSize=12.sp)
  Field("عنوان العقار",title){title=it};Field("المنطقة",area){area=it};Field("السعر",price){price=it};Field("المساحة (م²)",size){size=it};Field("عدد الغرف",rooms){rooms=it};Field("رقم التواصل / المكتب",phone){phone=it};Field("وصف مختصر",desc){desc=it}
  OutlinedButton(onClick={photoPicker.launch("image/*")},modifier=Modifier.fillMaxWidth(),shape=RoundedCornerShape(13.dp)){Icon(Icons.Default.AddPhotoAlternate,null,tint=Gold);Spacer(Modifier.width(7.dp));Text(if(propertyPhoto==null)"إضافة صورة العقار" else "تغيير صورة العقار",color=Gold)}
  OutlinedButton(onClick={logoPicker.launch("image/*")},modifier=Modifier.fillMaxWidth(),shape=RoundedCornerShape(13.dp)){Icon(Icons.Default.Image,null,tint=Gold);Spacer(Modifier.width(7.dp));Text(if(officeLogo==null)"إضافة شعار المكتب (اختياري)" else "تغيير شعار المكتب",color=Gold)}
  Card(shape=RoundedCornerShape(23.dp),modifier=Modifier.fillMaxWidth().border(1.dp,Gold.copy(alpha=.6f),RoundedCornerShape(23.dp)),colors=CardDefaults.cardColors(containerColor=Color(0xFF111315))){
   Column(Modifier.background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color(0xFF252018),Color(0xFF111315),Color(0xFF090A0C)))).padding(17.dp),verticalArrangement=Arrangement.spacedBy(11.dp)){
    Box(Modifier.fillMaxWidth().height(190.dp).clip(RoundedCornerShape(17.dp)).background(Color(0xFF282116)),contentAlignment=Alignment.Center){
     if(propertyPhoto!=null)Image(propertyPhoto!!.asImageBitmap(),contentDescription="صورة العقار",modifier=Modifier.fillMaxSize(),contentScale=ContentScale.Crop) else Icon(Icons.Default.Home,null,tint=Gold,modifier=Modifier.size(58.dp))
     Text("للبيع  ·  عقار مميز",color=Color(0xFFFFE7B5),fontSize=11.sp,fontWeight=FontWeight.Bold,modifier=Modifier.align(Alignment.BottomEnd).padding(12.dp).background(Color(0xCC111315),RoundedCornerShape(20.dp)).padding(horizontal=12.dp,vertical=7.dp))
    }
    Row(verticalAlignment=Alignment.CenterVertically){if(officeLogo!=null)Image(officeLogo!!.asImageBitmap(),contentDescription="شعار المكتب",modifier=Modifier.size(42.dp).clip(RoundedCornerShape(11.dp)),contentScale=ContentScale.Fit);Spacer(Modifier.width(9.dp));Column{Text("AQARI AI  ·  PRIVATE PROPERTY COLLECTION",color=Gold,fontSize=9.sp,fontWeight=FontWeight.Bold);Text("بطاقة عقارية راقية",color=Muted,fontSize=10.sp)}}
    Divider(color=Gold.copy(alpha=.35f));Text(title.ifBlank{"عنوان العقار"},color=Color(0xFFF4E8D0),fontSize=22.sp,fontWeight=FontWeight.Bold)
    Row(verticalAlignment=Alignment.CenterVertically){Icon(Icons.Default.LocationOn,null,tint=Gold,modifier=Modifier.size(16.dp));Text(area.ifBlank{"المدينة والمنطقة"},color=Muted,fontSize=12.sp)}
    Box(Modifier.fillMaxWidth().background(Color(0xFF2A2115),RoundedCornerShape(14.dp)).border(1.dp,Gold.copy(alpha=.55f),RoundedCornerShape(14.dp)).padding(14.dp)){Text(price.ifBlank{"السعر عند التواصل"},color=Gold,fontSize=23.sp,fontWeight=FontWeight.Bold)}
    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){listOf("المساحة" to (size.ifBlank{"—"}+" م²"),"عدد الغرف" to (rooms.ifBlank{"—"}+" غرف")).forEach{(label,value)->Column(Modifier.weight(1f).background(Color(0xFF1B1E20),RoundedCornerShape(12.dp)).border(1.dp,Gold.copy(alpha=.22f),RoundedCornerShape(12.dp)).padding(12.dp)){Text(label,color=Muted,fontSize=10.sp);Text(value,color=Color.White,fontWeight=FontWeight.SemiBold,fontSize=13.sp)}}}
    Text(desc.ifBlank{"يظهر وصف العقار وتفاصيله هنا."},color=Color(0xFFD0C8BA),fontSize=12.sp,lineHeight=20.sp);Divider(color=Gold.copy(alpha=.3f));Text("للتواصل  ·  "+phone.ifBlank{"—"},color=Gold,fontWeight=FontWeight.SemiBold,fontSize=12.sp)
   }
  }
  GoldButton("حفظ البطاقة الفاخرة كصورة PNG"){savePropertyCardImage(ctx,title,area,price,size,rooms,phone,desc,officeLogo,propertyPhoto)}
  Text("ستُحفظ الصورة ضمن ألبوم صور Aqari AI على جهازك.",color=Muted,fontSize=11.sp)
 }
}
@Composable private fun PolicyScreen(privacy:Boolean){
 val sections=if(privacy) listOf(
  "" to "آخر تحديث: 13 ديسمبر 2026",
  "1. ما المعلومات التي نجمعها؟" to "قد نعالج المعلومات التي تقدمها عند إنشاء الحساب أو استخدام المنصة، ومنها الاسم ورقم الهاتف، وبيانات التحقق اللازمة لتأكيد الرقم. تُخزَّن كلمات المرور بصيغة مشفّرة تجزئياً (Hash)، ولا تُحفظ كنص ظاهر.\nعند استخدام المساعد الذكي، تتم معالجة نصوص الرسائل وما تختار إرساله من صور أو تسجيلات صوتية لتقديم الرد. وإذا كنت مسجلاً، تُحفظ المحادثات المرتبطة بحسابك لتتمكن من الرجوع إليها وإدارتها من المنصة.",
  "2. بيانات الاستخدام والإحالات" to "قد تستخدم المنصة التخزين المحلي في جهازك لحفظ حالة تسجيل الدخول وبعض التفضيلات ومعرّف متصفح عشوائياً لاحتساب الزيارات الفريدة في روابط «شارك واربح». يُحوَّل معرّف الإحالة إلى قيمة تجزئة قبل تخزينه في قاعدة البيانات. لا نطلب رقم IMEI ولا نستخدم عنوان IP لاحتساب زيارات الإحالة. وقد تعالج خدمات الاستضافة سجلات تقنية أساسية لأغراض التشغيل والأمان.\nتستخدم المنصة أداة GoatCounter لقياس زيارات الموقع بصورة إحصائية. وقد تُعالَج بيانات تقنية بواسطة مزودي الاستضافة وقاعدة البيانات وخدمات التحقق ومزود خدمة الذكاء الاصطناعي بحسب الحاجة لتشغيل المزايا.",
  "3. لماذا نستخدم المعلومات؟" to "إنشاء الحساب والتحقق من رقم الهاتف وتأمين الوصول إليه.\nتشغيل المساعد والأدوات وحفظ المحادثات للحسابات المسجلة.\nتشغيل روابط الإحالة واحتساب الزيارات والمشاركات لأغراض المسابقة.\nتحسين الأداء، منع إساءة الاستخدام، ومعالجة الأعطال وطلبات الدعم.",
  "4. مشاركة المعلومات وحمايتها" to "لا نبيع بياناتك الشخصية. قد تتم مشاركة الحد الأدنى اللازم مع مزودي الخدمات التقنية الذين يشغّلون المنصة، أو عندما يفرض القانون ذلك، أو لحماية حقوق المستخدمين والمنصة. نستخدم تدابير تقنية معقولة للحماية، لكن لا توجد وسيلة نقل أو تخزين إلكتروني مضمونة الأمان بشكل مطلق.",
  "5. الاحتفاظ والحذف وحقوقك" to "نحتفظ بالمعلومات ما دامت لازمة لتقديم الخدمة والوفاء بالالتزامات التشغيلية والقانونية. يمكنك طلب تصحيح بيانات حسابك أو الاستفسار عن حذفها عبر قسم «تواصل معنا». قد نحتاج إلى التحقق من هويتك قبل تنفيذ الطلب، وقد تبقى بعض السجلات التي يلزم الاحتفاظ بها لأسباب أمنية أو قانونية.",
  "6. الأطفال والروابط الخارجية" to "المنصة ليست موجهة للأطفال. وقد تتضمن روابط لخدمات خارجية؛ وتخضع زيارتك لها لسياسات تلك الخدمات، لا لهذه السياسة.",
  "7. التعديلات والتواصل" to "قد نحدّث هذه السياسة عند تطوير المنصة، وسننشر النسخة المعدلة هنا مع تحديث تاريخها. للاستفسارات أو طلبات الخصوصية، استخدم قسم «تواصل معنا» داخل عقاري AI."
 ) else listOf(
  "" to "آخر تحديث: 13 ديسمبر 2026",
  "1. الموافقة على الشروط" to "باستخدامك منصة عقاري AI أو إنشاء حساب فيها، فإنك توافق على هذه الشروط وسياسة الخصوصية. إذا لم توافق عليها، يرجى التوقف عن استخدام المزايا التي تتطلب ذلك.",
  "2. طبيعة الخدمة وحدودها" to "تقدم المنصة أدوات ومعلومات ومخرجات آلية للمساعدة في فهم المسائل العقارية والعقود والإجراءات. هذه المخرجات معلومات عامة وليست استشارة قانونية ملزمة أو تمثيلاً قانونياً، ولا تنشئ علاقة محامٍ وموكل. قد تخطئ أنظمة الذكاء الاصطناعي أو تقدم معلومات ناقصة أو غير محدثة؛ لذلك تحقّق من المستندات والوقائع والأنظمة السارية، واستعن بمحامٍ أو مختص مرخّص قبل التوقيع أو اتخاذ قرار مالي أو قانوني.\nأسعار الصرف والحسابات والتقديرات والأدوات الإرشادية قد تتأخر أو تختلف عن السعر أو التكلفة الفعلية، ولا نضمن دقتها أو استمرار توفر مصادرها.",
  "3. الحساب ومسؤولية المستخدم" to "أنت مسؤول عن صحة البيانات التي تقدمها، والمحافظة على سرية كلمة المرور ورمز التحقق، وعن جميع الأنشطة التي تتم من خلال حسابك. أبلغنا فوراً إذا اشتبهت بوصول غير مصرح به إلى حسابك.",
  "4. الاستخدام المقبول" to "استخدم المنصة لأغراض مشروعة وبطريقة لا تضر بالآخرين أو تعطل الخدمة.\nلا تحاول اختراق المنصة أو تجاوز ضوابطها أو استخراج بيانات مستخدمين آخرين.\nلا تنشر محتوى احتيالياً أو مضللاً أو ينتهك حقوق الملكية أو الخصوصية.\nلا تستخدم المنصة لإرسال برمجيات ضارة أو رسائل مزعجة أو لإساءة استخدام روابط الإحالة.",
  "5. المحتوى والإعلانات والعقارات" to "أنت مسؤول عن امتلاك الحق في أي نص أو صورة أو مستند ترفعه أو تنشره، وعن صحة بيانات العقار والإعلان. لا يعني عرض إعلان أو بيانات مكتب أو عقار أن المنصة تحققت من الملكية أو الترخيص أو صحة جميع التفاصيل، ما لم يُذكر خلاف ذلك صراحة.",
  "6. برنامج «شارك واربح»" to "تُحتسب زيارات الإحالة وفق آلية المنصة التقنية، وقد لا تُحتسب الزيارات المكررة أو غير الصالحة. قد تتغير النتائج عند اكتشاف التلاعب أو إساءة الاستخدام. تخضع الجوائز وشروط الأهلية ومواعيد إعلان الفائزين لما يرد في إعلان المسابقة أو تحديثاتها الرسمية، ويُعد قرار التحقق من المشاركات المخالفة ضرورياً لحماية نزاهة المسابقة.",
  "7. توفر الخدمة والملكية الفكرية" to "نسعى إلى استمرار الخدمة، لكن قد تتوقف بعض المزايا مؤقتاً للصيانة أو لأسباب تقنية أو خارجة عن إرادتنا. تصميم المنصة وعلامتها ومكوناتها مملوكة لأصحاب الحقوق، ولا يجوز نسخها أو إعادة استخدامها تجارياً دون إذن.",
  "8. حدود المسؤولية والتعديلات" to "إلى الحد الذي يسمح به القانون، لا تتحمل المنصة مسؤولية القرارات التي تتخذها اعتماداً على مخرجاتها دون تحقق مستقل، أو عن انقطاع الخدمات الخارجية. يجوز تحديث هذه الشروط أو إيقاف ميزة عند الحاجة، وتُنشر النسخة الأحدث في هذه الصفحة.",
  "9. التواصل" to "للاستفسارات أو الشكاوى، استخدم قسم «تواصل معنا» داخل المنصة."
 )
 Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical=14.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
  Title(if(privacy)"سياسة الخصوصية" else "سياسة الاستخدام والشروط")
  Text("آخر تحديث: 13 ديسمبر 2026",color=Muted,fontSize=12.sp)
  sections.forEach{(heading,body)->Card(colors=CardDefaults.cardColors(containerColor=Panel),modifier=Modifier.fillMaxWidth()){Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){if(heading.isNotBlank())Text(heading,color=Gold,fontWeight=FontWeight.Bold,fontSize=15.sp);Text(body,color=Color.White,fontSize=13.sp,lineHeight=23.sp)}}}
 }
}
@Composable private fun AboutScreen(open:(String)->Unit){
 val ctx=LocalContext.current
 val version="2.0.0"
 Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical=18.dp),verticalArrangement=Arrangement.spacedBy(14.dp)){
  Title("معلومات التطبيق")
  Card(colors=CardDefaults.cardColors(containerColor=Panel),modifier=Modifier.fillMaxWidth()){
   Column(Modifier.padding(20.dp),verticalArrangement=Arrangement.spacedBy(9.dp)){
    Text("عقاري AI",color=Gold,fontSize=25.sp,fontWeight=FontWeight.Bold)
    Text("منصتك العقارية الذكية",color=Color.White)
    Text("مستشار عقاري وقانوني ذكي وأدوات عقارية في تطبيق واحد.",color=Muted)
    Divider(color=Muted)
    Text("الإصدار: $version",color=Color.White)
    Text("نوع التطبيق: Android Native",color=Color.White)
    Text("الخدمة الخلفية: Aqari AI API",color=Color.White)
    Text("© عقاري AI",color=Muted,fontSize=12.sp)
   }
  }
  Text("السياسات والحقوق",color=Gold,fontSize=17.sp,fontWeight=FontWeight.Bold)
  OutlinedButton(onClick={open("privacy")},modifier=Modifier.fillMaxWidth(),shape=RoundedCornerShape(14.dp)){
   Icon(Icons.Default.Security,null,tint=Gold);Spacer(Modifier.width(8.dp));Text("سياسة الخصوصية",color=Gold)
  }
  OutlinedButton(onClick={open("terms")},modifier=Modifier.fillMaxWidth(),shape=RoundedCornerShape(14.dp)){
   Icon(Icons.Default.Description,null,tint=Gold);Spacer(Modifier.width(8.dp));Text("سياسة الاستخدام والشروط",color=Gold)
  }
 }
}
@Composable private fun ProfileScreen(openAuth:()->Unit,openForgot:()->Unit,onLogout:()->Unit,fontSize:Float,onFontSize:(Float)->Unit,deviceMode:String,onDeviceMode:(String)->Unit){
 val ctx=LocalContext.current;val prefs=ctx.getSharedPreferences("aqari_session",0);val scope=rememberCoroutineScope()
 var phone by remember{mutableStateOf(prefs.getString("phone","")?: "")};var name by remember{mutableStateOf(prefs.getString("name","")?: "")};var newName by remember{mutableStateOf(name)};var password by remember{mutableStateOf("")};var size by remember{mutableFloatStateOf(fontSize)};var status by remember{mutableStateOf("")};var busy by remember{mutableStateOf(false)};var avatar by remember{mutableStateOf("")};var accountType by remember{mutableStateOf(prefs.getString("account_type","personal")?:"personal")};var governorate by remember{mutableStateOf(prefs.getString("governorate","").orEmpty())};var governorateExpanded by remember{mutableStateOf(false)};var isBusinessAccount by remember{mutableStateOf(prefs.getBoolean("is_business_account",false))};var businessConversionUsed by remember{mutableStateOf(prefs.getBoolean("business_conversion_used",false))};var conversionPending by remember{mutableStateOf(false)};var activationCode by remember{mutableStateOf("")}
 val token=prefs.getString("token","").orEmpty()
 fun saveAvatar(value:String){if(phone.isBlank()||token.isBlank()){status="سجّل الدخول أولاً لمزامنة الصورة مع حسابك.";return};avatar=value;busy=true;scope.launch{status=runCatching{val r=apiPostAuth("/api/profile/avatar",JSONObject().put("phone",phone).put("avatar",value),token);if(!r.optBoolean("success"))error(r.optString("error","تعذر حفظ الصورة")); "تم حفظ الصورة ومزامنتها مع حسابك."}.getOrElse{it.message?: "تعذر حفظ الصورة"};busy=false}}
 val gallery=rememberLauncherForActivityResult(ActivityResultContracts.GetContent()){uri->if(uri!=null)runCatching{val bytes=ctx.contentResolver.openInputStream(uri)?.use{it.readBytes()}?:error("تعذر قراءة الصورة");val bmp=BitmapFactory.decodeByteArray(bytes,0,bytes.size)?:error("ملف الصورة غير صالح");saveAvatar(encodeAvatar(bmp));bmp.recycle()}.onFailure{status=it.message?: "تعذر اختيار الصورة"}}
 val camera=rememberLauncherForActivityResult(ActivityResultContracts.TakePicturePreview()){bmp->if(bmp!=null)saveAvatar(encodeAvatar(bmp))else status="لم يتم التقاط صورة."}
 LaunchedEffect(phone,token){if(phone.isNotBlank()&&token.isNotBlank()){while(true){runCatching{apiPostAuth("/api/profile/get",JSONObject().put("phone",phone),token)}.onSuccess{val remoteName=it.optString("name").trim();if(remoteName.isNotBlank()&&remoteName!=name){val previousName=name;name=remoteName;if(newName==previousName)newName=remoteName;prefs.edit().putString("name",remoteName).apply()};val data=it.optString("avatarData");avatar=if(data.isNotBlank())data else it.optString("avatarSymbol");governorate=it.optString("governorate",governorate);prefs.edit().putString("governorate",governorate).apply();accountType=it.optString("accountType",accountType);isBusinessAccount=it.optBoolean("isBusinessAccount",false);businessConversionUsed=it.optBoolean("businessConversionUsed",businessConversionUsed);prefs.edit().putString("account_type",accountType).putBoolean("is_business_account",isBusinessAccount).putBoolean("business_conversion_used",businessConversionUsed).putString("business_subscription_expires_at",it.optString("businessSubscriptionExpiresAt","")).apply()}.onFailure{if(status.isBlank())status="تعذر تحديث الملف الشخصي: "+it.message};kotlinx.coroutines.delay(30000)}}}
 val avatarBitmap=remember(avatar){if(avatar.startsWith("data:image/"))runCatching{val raw=avatar.substringAfter("base64,");val bytes=Base64.decode(raw,Base64.DEFAULT);BitmapFactory.decodeByteArray(bytes,0,bytes.size)}.getOrNull() else null}
 Column(Modifier.verticalScroll(rememberScrollState()).padding(vertical=18.dp),verticalArrangement=Arrangement.spacedBy(14.dp)){
  Title("الملف الشخصي")
  Card(shape=RoundedCornerShape(23.dp),modifier=Modifier.fillMaxWidth().border(1.dp,Gold.copy(alpha=.55f),RoundedCornerShape(23.dp)),colors=CardDefaults.cardColors(containerColor=Panel)){
   Row(Modifier.background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color(0xFF392B19),Panel,Color(0xFF101215)))).padding(18.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(14.dp)){
    Box(Modifier.size(82.dp).background(Color(0xFF29251E),androidx.compose.foundation.shape.CircleShape).border(2.dp,Gold.copy(alpha=.75f),androidx.compose.foundation.shape.CircleShape),contentAlignment=Alignment.Center){if(avatarBitmap!=null)Image(bitmap=avatarBitmap.asImageBitmap(),contentDescription="الصورة الشخصية",modifier=Modifier.fillMaxSize().clip(androidx.compose.foundation.shape.CircleShape),contentScale=ContentScale.Crop)else Text(avatar.ifBlank{name.take(1).ifBlank{"م"}},color=Gold,fontSize=29.sp,fontWeight=FontWeight.Bold)}
    Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(5.dp)){
     Text("AQARI AI · ACCOUNT",color=Gold,fontSize=9.sp,fontWeight=FontWeight.Bold)
     Text(name.ifBlank{"مرحباً بك في عقاري AI"},color=Color.White,fontSize=19.sp,fontWeight=FontWeight.Bold)
     Text(if(phone.isBlank())"حساب زائر" else phone,color=Muted,fontSize=12.sp)
     Row(horizontalArrangement=Arrangement.spacedBy(6.dp),verticalAlignment=Alignment.CenterVertically){
      Text(if(phone.isBlank())"زائر" else if(accountType=="business"&&isBusinessAccount)"حساب تجاري موثّق" else if(accountType=="business")"حساب تجاري غير مفعّل" else "حساب شخصي",color=if(isBusinessAccount)Color(0xFF83C99A) else Gold,fontSize=10.sp,fontWeight=FontWeight.Bold,modifier=Modifier.background(if(isBusinessAccount)Color(0xFF83C99A).copy(alpha=.12f) else Gold.copy(alpha=.12f),RoundedCornerShape(30.dp)).padding(horizontal=9.dp,vertical=5.dp))
      if(governorate.isNotBlank())Text(governorate,color=Muted,fontSize=10.sp)
     }
    }
   }
  }
  if(phone.isNotBlank()){Card(shape=RoundedCornerShape(17.dp),modifier=Modifier.fillMaxWidth(),colors=CardDefaults.cardColors(containerColor=Panel)){Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(9.dp)){Row(verticalAlignment=Alignment.CenterVertically){Text("بيانات المنطقة",color=Gold,fontWeight=FontWeight.Bold);Spacer(Modifier.weight(1f));Text("المحافظة",color=Muted,fontSize=11.sp)};Box{OutlinedButton(onClick={governorateExpanded=true},modifier=Modifier.fillMaxWidth()){Text(governorate.ifBlank{"اختر المحافظة"},color=Gold)};DropdownMenu(governorateExpanded,{governorateExpanded=false}){listOf("دمشق","ريف دمشق","حلب","حمص","حماة","اللاذقية","طرطوس","إدلب","الحسكة","دير الزور","الرقة","السويداء","درعا","القنيطرة").forEach{DropdownMenuItem(text={Text(it)},onClick={governorate=it;governorateExpanded=false})}}};GoldButton("حفظ المحافظة"){if(!busy){if(governorate.isBlank())status="اختر المحافظة أولاً" else scope.launch{busy=true;status=runCatching{val r=apiPostAuth("/api/profile/governorate",JSONObject().put("governorate",governorate),token);prefs.edit().putString("governorate",r.optString("governorate",governorate)).apply();"تم حفظ المحافظة بنجاح"}.getOrElse{it.message?:"تعذر حفظ المحافظة"};busy=false}}}}}}
  if(phone.isBlank()){Text("أنت تتصفح كزائر. سجّل الدخول لحفظ صورتك ومزامنتها بين التطبيق والموقع.",color=Muted);GoldButton("تسجيل الدخول / إنشاء حساب",openAuth)}
  else{
   Card(colors=CardDefaults.cardColors(containerColor=Panel),modifier=Modifier.fillMaxWidth()){
    Column(Modifier.padding(15.dp),verticalArrangement=Arrangement.spacedBy(9.dp)){
     Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween,modifier=Modifier.fillMaxWidth()){
      Text("نوع الحساب",color=Gold,fontWeight=FontWeight.Bold)
      Text(if(accountType=="business"&&isBusinessAccount)"تجاري مفعّل" else if(accountType=="business")"تجاري غير مفعّل" else "شخصي",color=if(isBusinessAccount)Color(0xFF76C69A) else Gold,fontWeight=FontWeight.Bold)
     }
     Text(if(accountType=="business"&&isBusinessAccount)"الخصائص التجارية متاحة لحسابك." else if(accountType=="business")"الحساب مضبوط على الوضع التجاري، لكن يلزم كود تفعيل للميزات التجارية." else "يمكنك التبديل بين واجهة الحساب الشخصي والتجاري. تفعيل الميزات التجارية يحتاج كود تفعيل.",color=Muted,fontSize=12.sp)
     Row(horizontalArrangement=Arrangement.spacedBy(8.dp),modifier=Modifier.fillMaxWidth()){
      OutlinedButton(onClick={if(accountType!="personal")scope.launch{busy=true;status=runCatching{val r=apiPostAuth("/api/profile/account-type",JSONObject().put("accountType","personal"),token);if(!r.optBoolean("success"))error(r.optString("error","تعذر التبديل"));accountType="personal";prefs.edit().putString("account_type","personal").apply();"تم التبديل إلى الحساب الشخصي."}.getOrElse{it.message?: "تعذر التبديل"};busy=false}},modifier=Modifier.weight(1f),enabled=!busy){Text("شخصي",color=if(accountType=="personal")Gold else Muted)}
      OutlinedButton(onClick={if(accountType!="business")scope.launch{busy=true;status=runCatching{val r=apiPostAuth("/api/profile/account-type",JSONObject().put("accountType","business"),token);if(!r.optBoolean("success"))error(r.optString("error","يلزم تفعيل الحساب التجاري"));accountType="business";isBusinessAccount=r.optBoolean("isBusinessAccount",isBusinessAccount);prefs.edit().putString("account_type","business").putBoolean("is_business_account",isBusinessAccount).apply();"تم التبديل إلى واجهة الحساب التجاري."}.getOrElse{it.message?: "يلزم تفعيل الحساب التجاري"};busy=false}},modifier=Modifier.weight(1f),enabled=!busy){Text("تجاري",color=if(accountType=="business")Gold else Muted)}
     }
     if(!isBusinessAccount&&accountType=="personal"&&!businessConversionUsed&&!conversionPending){
      OutlinedButton(onClick={conversionPending=true},modifier=Modifier.fillMaxWidth()){Text("التحويل إلى حساب تجاري",color=Gold)}
     }
     if(!isBusinessAccount&&(accountType=="business"||conversionPending)){
      Field("كود تفعيل الحساب التجاري",activationCode){activationCode=it}
      GoldButton(if(busy)"جارٍ التحقق…" else "تفعيل الحساب التجاري"){
       if(!busy){busy=true;scope.launch{
        status=runCatching{
         val result=apiPostAuth("/api/business/activate",JSONObject().put("code",activationCode.trim()).put("convertToBusiness",conversionPending&&accountType=="personal"),token)
         if(!result.optBoolean("success"))error(result.optString("error","تعذر تفعيل الحساب"))
         accountType=result.optString("accountType","business");isBusinessAccount=result.optBoolean("isBusinessAccount",false);businessConversionUsed=result.optBoolean("businessConversionUsed",businessConversionUsed)
         prefs.edit().putString("account_type",accountType).putBoolean("is_business_account",isBusinessAccount).putBoolean("business_conversion_used",businessConversionUsed).putString("business_subscription_expires_at",result.optString("businessSubscriptionExpiresAt","")).apply()
         conversionPending=false;activationCode="";"تم تفعيل الحساب التجاري بنجاح."
        }.getOrElse{it.message?: "تعذر تفعيل الحساب التجاري"};busy=false
       }}
      }
      OutlinedButton(onClick={
       val message="مرحباً فريق دعم عقاري AI،\n\nأرغب بالحصول على كود تفعيل الحساب التجاري.\n\nاسم الحساب: $name\nرقم الهاتف: $phone\nنوع الطلب: تفعيل الحساب التجاري\n\nيرجى تزويدي بكود التفعيل. شكراً لكم."
       val url="https://wa.me/963950509594?text="+URLEncoder.encode(message,"UTF-8")
       runCatching{ctx.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(url)))}.onFailure{status="تعذر فتح واتساب: "+(it.message?: "")}
      },modifier=Modifier.fillMaxWidth()){Text("تواصل مع الدعم عبر واتساب للحصول على الكود",color=Gold)}
     }
    }
   }
   Text("الصورة الشخصية — تتزامن تلقائياً مع حسابك عند فتح الملف الشخصي",color=Gold,fontWeight=FontWeight.Bold)
   Row(horizontalArrangement=Arrangement.spacedBy(8.dp),modifier=Modifier.fillMaxWidth()){
    OutlinedButton(onClick={gallery.launch("image/*")},modifier=Modifier.weight(1f)){Icon(Icons.Default.PhotoLibrary,null,tint=Gold);Text("المعرض",color=Gold)}
    OutlinedButton(onClick={camera.launch(null)},modifier=Modifier.weight(1f)){Icon(Icons.Default.PhotoCamera,null,tint=Gold);Text("الكاميرا",color=Gold)}
   }
   Text("أو اختر صورة رمزية من صور الموقع نفسها:",color=Muted,fontSize=12.sp)
   Row(horizontalArrangement=Arrangement.spacedBy(8.dp),modifier=Modifier.fillMaxWidth()){listOf("م","⌂","⚖","✦","🏡").forEach{symbol->OutlinedButton(onClick={saveAvatar(symbol)},modifier=Modifier.weight(1f),contentPadding=PaddingValues(4.dp)){Text(symbol,color=Gold,fontSize=20.sp)}}}
   Field("الاسم الكامل",newName){newName=it};PasswordField("كلمة المرور الحالية لتأكيد تغيير الاسم",password,{password=it})
   GoldButton(if(busy)"جارٍ الحفظ…" else "حفظ تغييرات الحساب"){if(!busy){busy=true;scope.launch{status=runCatching{val r=apiPost("/api/update-name",JSONObject().put("phone",phone).put("password",password).put("newName",newName).put("newPhone",phone));if(!r.optBoolean("success"))error(r.optString("error","فشل تحديث الحساب"));name=r.optString("name",newName);prefs.edit().putString("name",name).putString("token",r.optString("token")).apply();password="";"تم تحديث الاسم بنجاح"}.getOrElse{it.message?: "تعذر الحفظ"};busy=false}}}
   TextButton(onClick=openForgot){Text("نسيت كلمة السر؟ إعادة تعيين عبر رمز تحقق",color=Gold)}
   TextButton(onClick={prefs.edit().clear().apply();phone="";name="";newName="";password="";avatar="";status="تم تسجيل الخروج";onLogout()}){Text("تسجيل الخروج",color=Gold)}
  }
  if(status.isNotBlank())Text(status,color=if(status.startsWith("تعذر"))Color(0xFFFF8A80) else Gold)
  Divider(color=Muted);Text("تخصيصات العرض والأداء",color=Gold,fontWeight=FontWeight.Bold)

  Text("أداء الجهاز",color=Color.White,fontWeight=FontWeight.SemiBold)
  Text("اختر إعداداً مناسباً لهاتفك، ويمكن تغييره بأي وقت.",color=Muted,fontSize=12.sp)
  Row(horizontalArrangement=Arrangement.spacedBy(7.dp),modifier=Modifier.fillMaxWidth()){
   listOf("low" to "جهاز ضعيف","balanced" to "متوازن","high" to "جهاز قوي").forEach{(v,label)->OutlinedButton(onClick={onDeviceMode(v)},modifier=Modifier.weight(1f)){Text(label,color=if(deviceMode==v)Gold else Muted,fontSize=10.sp)}}}
  Text("حجم الخط: ${size.toInt()} px",color=Color.White);Slider(size,{size=it;onFontSize(it)},valueRange=12f..34f,colors=SliderDefaults.colors(thumbColor=Gold,activeTrackColor=Gold));Text("يتغير حجم النص داخل التطبيق وتُحفظ القيمة تلقائياً.",color=Muted,fontSize=12.sp)
 }
 }
@Composable private fun PasswordField(label:String,value:String,onChange:(String)->Unit){
 var visible by remember{mutableStateOf(false)}
 OutlinedTextField(value=value,onValueChange=onChange,label={Text(label)},modifier=Modifier.fillMaxWidth(),singleLine=true,visualTransformation=if(visible)androidx.compose.ui.text.input.VisualTransformation.None else PasswordVisualTransformation(),trailingIcon={IconButton(onClick={visible=!visible}){Icon(if(visible)Icons.Default.VisibilityOff else Icons.Default.Visibility,contentDescription=if(visible)"إخفاء كلمة المرور" else "إظهار كلمة المرور",tint=Gold)}},colors=OutlinedTextFieldDefaults.colors(focusedTextColor=Color.White,unfocusedTextColor=Color.White,cursorColor=Gold,focusedBorderColor=Gold,unfocusedBorderColor=Muted,focusedLabelColor=Gold,unfocusedLabelColor=Muted))
}
@Composable private fun SplashScreen(){
 val transition=rememberInfiniteTransition(label="splash-progress")
 val progress by transition.animateFloat(
  initialValue=0.12f,
  targetValue=0.96f,
  animationSpec=infiniteRepeatable(
   animation=tween(1400,easing=LinearEasing),
   repeatMode=RepeatMode.Reverse
  ),
  label="progress"
 )
 Box(Modifier.fillMaxSize().background(Color.Black)){
  // Original user-provided splash artwork; preserve the complete image without cropping.
  Image(
   painter=painterResource(id=R.drawable.splash_screen_original),
   contentDescription="شاشة البداية الأصلية لعقاري AI",
   modifier=Modifier.fillMaxSize(),
   contentScale=ContentScale.Fit
  )
  Column(
   Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal=30.dp, vertical=24.dp),
   horizontalAlignment=Alignment.CenterHorizontally
  ){
   Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)).background(Color(0x88333333))){
    Box(Modifier.fillMaxWidth(progress).fillMaxHeight().background(Gold,RoundedCornerShape(50)))
   }
   Spacer(Modifier.height(10.dp))
   Text("V2.0.0",color=Color.White,fontSize=12.sp,fontWeight=FontWeight.Bold)
  }
 }
}
@Composable private fun AuthScreen(initial:String,onMode:(String)->Unit,onSuccess:()->Unit,onGuest:()->Unit){
 val ctx=LocalContext.current;var mode by remember{mutableStateOf(initial)};var phone by remember{mutableStateOf("")};var password by remember{mutableStateOf("")};var confirm by remember{mutableStateOf("")};var name by remember{mutableStateOf("")};var code by remember{mutableStateOf("")};var accountType by remember{mutableStateOf("personal")};var governorate by remember{mutableStateOf("")};var verificationId by remember{mutableStateOf("")};var status by remember{mutableStateOf("")};var busy by remember{mutableStateOf(false)};val scope=rememberCoroutineScope()
 LaunchedEffect(initial){mode=initial}
 fun saveSession(r:JSONObject){ctx.getSharedPreferences("aqari_session",0).edit().putString("phone",r.optString("phone")).putString("name",r.optString("name")).putString("token",r.optString("token")).putString("governorate",r.optString("governorate","")).putString("account_type",r.optString("accountType","personal")).putBoolean("is_business_account",r.optBoolean("isBusinessAccount",false)).putBoolean("business_conversion_used",r.optBoolean("businessConversionUsed",false)).putString("business_subscription_expires_at",r.optString("businessSubscriptionExpiresAt","")).apply()}
 Column(Modifier.verticalScroll(rememberScrollState()).padding(vertical=16.dp),verticalArrangement=Arrangement.spacedBy(11.dp)){
  Title(when(mode){"register"->"إنشاء حساب جديد";"otp"->"تأكيد رقم الهاتف";"forgot"->"استعادة الحساب";"forgotOtp"->"إعادة تعيين كلمة المرور";else->"تسجيل الدخول"})
  if(mode=="login"||mode=="register"||mode=="forgot")Field("رقم الهاتف",phone){phone=it}
  if(mode=="register"){
   Field("الاسم الكامل",name){name=it}
   Text("نوع الحساب",color=Gold,fontWeight=FontWeight.Bold)
   Row(horizontalArrangement=Arrangement.spacedBy(8.dp),modifier=Modifier.fillMaxWidth()){
    OutlinedButton(onClick={accountType="personal"},modifier=Modifier.weight(1f),colors=ButtonDefaults.outlinedButtonColors(containerColor=if(accountType=="personal")Color(0xFF3A3021) else Panel)){Text("حساب شخصي",color=Gold)}
    OutlinedButton(onClick={accountType="business"},modifier=Modifier.weight(1f),colors=ButtonDefaults.outlinedButtonColors(containerColor=if(accountType=="business")Color(0xFF3A3021) else Panel)){Text("حساب تجاري",color=Gold)}
   }
   var governorateExpanded by remember{mutableStateOf(false)}
   Box{OutlinedButton(onClick={governorateExpanded=true},modifier=Modifier.fillMaxWidth()){Text(governorate.ifBlank{"اختر المحافظة"},color=Gold)};DropdownMenu(governorateExpanded,{governorateExpanded=false}){listOf("دمشق","ريف دمشق","حلب","حمص","حماة","اللاذقية","طرطوس","إدلب","الحسكة","دير الزور","الرقة","السويداء","درعا","القنيطرة").forEach{DropdownMenuItem(text={Text(it)},onClick={governorate=it;governorateExpanded=false})}}}
   Text(if(accountType=="business")"يمكنك إكمال التسجيل دون كود، لكن الخصائص التجارية لن تعمل قبل التفعيل من قسم حسابي." else "للاستخدام الشخصي.",color=Muted,fontSize=12.sp)
  }
  if(mode=="login"||mode=="register")PasswordField(if(mode=="login")"كلمة المرور" else "كلمة المرور الجديدة",password,{password=it})
  if(mode=="register")PasswordField("تأكيد كلمة المرور",confirm,{confirm=it})
  if(mode=="otp"||mode=="forgotOtp")Field("رمز التحقق OTP",code){code=it}
  if(mode=="forgotOtp")PasswordField("كلمة المرور الجديدة",password,{password=it})
  GoldButton(if(busy)"يرجى الانتظار…" else when(mode){"register"->"إرسال رمز التحقق";"otp"->"تأكيد وإنشاء الحساب";"forgot"->"إرسال رمز الاستعادة";"forgotOtp"->"حفظ كلمة المرور الجديدة";else->"دخول"}){
   if(!busy){busy=true;scope.launch{
    try{
     when(mode){
      "login"->{if(phone.isBlank()||password.isBlank())error("أدخل رقم الهاتف وكلمة المرور");val r=apiPost("/api/login",JSONObject().put("phone",normalizePhone(phone)).put("password",password));if(!r.optBoolean("success"))error(r.optString("error","فشل تسجيل الدخول"));saveSession(r);status="تم تسجيل الدخول بنجاح";onSuccess()}
      "register"->{if(name.trim().length<2)error("أدخل اسمك الكامل");if(governorate.isBlank())error("اختر المحافظة");if(password.length<6)error("كلمة المرور يجب ألا تقل عن 6 أحرف");if(password!=confirm)error("كلمتا المرور غير متطابقتين");val r=apiPost("/api/send-otp",JSONObject().put("phone",normalizePhone(phone)));verificationId=r.optString("verificationId");if(verificationId.isBlank())error(r.optString("error","تعذر إرسال الرمز"));mode="otp";status="سيصلك رمز التحقق على رقمك."}
      "otp"->{val r=apiPost("/api/register",JSONObject().put("phone",normalizePhone(phone)).put("name",name).put("password",password).put("verificationId",verificationId).put("code",code).put("accountType",accountType).put("governorate",governorate));if(!r.optBoolean("success"))error(r.optString("error","فشل إنشاء الحساب"));saveSession(r);status=if(accountType=="business")"تم إنشاء الحساب التجاري. أدخل كود التفعيل من الملف الشخصي لفتح الخصائص التجارية." else "تم إنشاء الحساب بنجاح";onSuccess()}
      "forgot"->{val r=apiPost("/api/send-otp",JSONObject().put("phone",normalizePhone(phone)).put("purpose","password_reset"));verificationId=r.optString("verificationId");if(verificationId.isBlank())error(r.optString("error","تعذر إرسال الرمز"));mode="forgotOtp";status="أدخل رمز التحقق ثم كلمة المرور الجديدة."}
      "forgotOtp"->{if(password.length<6)error("كلمة المرور يجب ألا تقل عن 6 أحرف");val r=apiPost("/api/reset-password",JSONObject().put("phone",normalizePhone(phone)).put("verificationId",verificationId).put("code",code).put("newPassword",password));if(!r.optBoolean("success"))error(r.optString("error","فشل تغيير كلمة المرور"));mode="login";status="تم تغيير كلمة المرور. سجّل الدخول الآن."}
     }
    }catch(e:Exception){status=e.message?: "حدث خطأ"};busy=false
   }}
  }
  if(status.isNotBlank())Text(status,color=Gold)
  when(mode){
   "login"->{TextButton(onClick={mode="forgot";status=""}){Text("هل نسيت كلمة السر؟",color=Gold)};TextButton(onClick={mode="register";status=""}){Text("إنشاء حساب جديد",color=Gold)};OutlinedButton(onClick=onGuest,modifier=Modifier.fillMaxWidth()){Text("الاستمرار كزائر",color=Gold)}}
   "register"->{Text("سيصلك رمز تحقق OTP على رقم هاتفك.",color=Muted);TextButton(onClick={mode="login";status=""}){Text("لدي حساب بالفعل",color=Gold)}}
   "otp"->{TextButton(onClick={val raw=phone;scope.launch{runCatching{apiPost("/api/send-otp",JSONObject().put("phone",normalizePhone(raw)))}.onSuccess{verificationId=it.optString("verificationId");status="تم طلب رمز جديد"}.onFailure{status=it.message?: "تعذر إعادة الإرسال"}}}){Text("إعادة إرسال الرمز",color=Gold)}}
   "forgot"->{TextButton(onClick={mode="login";status=""}){Text("العودة لتسجيل الدخول",color=Gold)}}
   "forgotOtp"->{TextButton(onClick={mode="forgot";status=""}){Text("تغيير رقم الهاتف",color=Gold)}}
  }
 }
}
@Composable private fun Field(label:String,value:String,onChange:(String)->Unit){OutlinedTextField(value,onChange,label={Text(label)},modifier=Modifier.fillMaxWidth(),colors=OutlinedTextFieldDefaults.colors(focusedTextColor=Color.White,unfocusedTextColor=Color.White,focusedBorderColor=Gold,unfocusedBorderColor=Muted,focusedLabelColor=Gold,unfocusedLabelColor=Muted))}
@Composable private fun Title(s:String){Text(s,color=Gold,fontSize=22.sp,fontWeight=FontWeight.Bold)}
@Composable private fun GoldButton(s:String,onClick:()->Unit){Button(onClick=onClick,modifier=Modifier.fillMaxWidth(),colors=ButtonDefaults.buttonColors(containerColor=Gold)){Text(s,color=Ink,fontWeight=FontWeight.Bold)}}
@Composable private fun Result(s:String){if(s.isNotBlank())Card(colors=CardDefaults.cardColors(containerColor=Panel),modifier=Modifier.fillMaxWidth()){Text(s,color=Color.White,modifier=Modifier.padding(15.dp))}}
internal fun JSONArray?.toObjects():List<JSONObject>{if(this==null)return emptyList();return buildList{for(i in 0 until length()){val x=optJSONObject(i);if(x!=null)add(x)}}}
private fun JSONArray?.toStrings():List<String>{if(this==null)return emptyList();return buildList{for(i in 0 until length()){val x=opt(i);if(x!=null&&x!=JSONObject.NULL)add(x.toString())}}}
private fun first(o:JSONObject,vararg keys:String):String{for(k in keys){val v=o.optString(k);if(v.isNotBlank()&&v!="null")return v};return ""}
private fun fmt(n:Double)=String.format("%,.2f",n)
private fun encodeAvatar(bitmap:Bitmap):String{val max=640;val scale=minOf(1f,max.toFloat()/maxOf(bitmap.width,bitmap.height));val scaled=if(scale<1f)Bitmap.createScaledBitmap(bitmap,(bitmap.width*scale).toInt().coerceAtLeast(1),(bitmap.height*scale).toInt().coerceAtLeast(1),true)else bitmap;val out=ByteArrayOutputStream();scaled.compress(Bitmap.CompressFormat.JPEG,78,out);if(scaled!==bitmap)scaled.recycle();return "data:image/jpeg;base64,"+Base64.encodeToString(out.toByteArray(),Base64.NO_WRAP)}

// Keep only the advertisement body; the version title remains a UI label.
private fun stripAdHeading(value:String):String = value.replace(Regex("^\\s*\\*{0,2}\\s*النسخة\\s+(?:الأولى|الثانية|الثالثة|\\d+)\\s*(?:\\([^\\n)]*\\))?\\s*:?\\s*\\*{0,2}\\s*(?:\\r?\\n)?", RegexOption.IGNORE_CASE), "").trim()

private fun normalizePhone(s:String):String{val x=s.trim().replace(" ","");return when{ x.startsWith("+9630")->"+963"+x.drop(5);x.startsWith("09")->"+963"+x.drop(1);x.startsWith("9")->"+963"+x;!x.startsWith("+")->"+963"+x;else->x }}

private fun saveTextAsPdf(context:android.content.Context,fileBase:String,content:String){
 runCatching{
  val doc=android.graphics.pdf.PdfDocument()
  val paint=Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply{color=android.graphics.Color.BLACK;textSize=12f;textAlign=Paint.Align.RIGHT;typeface=Typeface.create("sans-serif",Typeface.NORMAL)}
  val pageWidth=595;val pageHeight=842;val margin=42f;val maxWidth=pageWidth-2*margin
  val lines=mutableListOf<String>()
  content.lines().forEach{line->if(line.isBlank()){lines.add("");return@forEach};var rest=line;while(rest.isNotEmpty()){var cut=rest.length;while(cut>1&&paint.measureText(rest.substring(0,cut))>maxWidth)cut--;if(cut<rest.length){val space=rest.lastIndexOf(' ',cut);if(space>0)cut=space};lines.add(rest.substring(0,cut));rest=rest.substring(cut).trimStart()}}
  lines.chunked(48).forEachIndexed{index,chunk->val page=doc.startPage(android.graphics.pdf.PdfDocument.PageInfo.Builder(pageWidth,pageHeight,index+1).create());var y=margin+8;chunk.forEach{line->page.canvas.drawText(line,pageWidth-margin,y,paint);y+=16f};doc.finishPage(page)}
  val temp=File(context.cacheDir,"$fileBase.pdf");FileOutputStream(temp).use{doc.writeTo(it)};doc.close()
  val values=ContentValues().apply{put(MediaStore.MediaColumns.DISPLAY_NAME,"$fileBase-${System.currentTimeMillis()}.pdf");put(MediaStore.MediaColumns.MIME_TYPE,"application/pdf");if(Build.VERSION.SDK_INT>=29)put(MediaStore.MediaColumns.RELATIVE_PATH,Environment.DIRECTORY_DOWNLOADS+"/Aqari AI")}
  val uri=context.contentResolver.insert(MediaStore.Files.getContentUri("external"),values)?:error("تعذر إنشاء ملف PDF")
  context.contentResolver.openOutputStream(uri)?.use{out->temp.inputStream().use{it.copyTo(out)}}?:error("تعذر كتابة ملف PDF")
  Toast.makeText(context,"تم حفظ العقد في مجلد التنزيلات",Toast.LENGTH_LONG).show()
 }.onFailure{Toast.makeText(context,"فشل حفظ PDF: ${it.message}",Toast.LENGTH_LONG).show()}
}
private fun savePropertyCardImage(context:android.content.Context,title:String,area:String,price:String,size:String,rooms:String,phone:String,description:String,officeLogo:Bitmap?=null,propertyPhoto:Bitmap?=null){
 runCatching{
  val width=1200;val height=1450;val bitmap=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888);val canvas=Canvas(bitmap);canvas.drawColor(android.graphics.Color.rgb(11,12,14))
  val border=Paint(3).apply{color=android.graphics.Color.rgb(169,130,70);style=Paint.Style.STROKE;strokeWidth=5f}
  propertyPhoto?.let{photo->val scale=maxOf(1080f/photo.width,500f/photo.height);val sw=(1080f/scale).toInt().coerceAtLeast(1);val sh=(500f/scale).toInt().coerceAtLeast(1);val left=((photo.width-sw)/2).coerceAtLeast(0);val top=((photo.height-sh)/2).coerceAtLeast(0);val src=android.graphics.Rect(left,top,(left+sw).coerceAtMost(photo.width),(top+sh).coerceAtMost(photo.height));canvas.drawBitmap(photo,src,android.graphics.Rect(60,60,1140,560),Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))}
  canvas.drawRoundRect(24f,24f,1176f,1426f,34f,34f,border)
  val gold=Paint(3).apply{color=android.graphics.Color.rgb(240,212,155);textSize=40f;typeface=Typeface.create("sans-serif",Typeface.BOLD);textAlign=Paint.Align.RIGHT}
  val white=Paint(3).apply{color=android.graphics.Color.WHITE;textSize=43f;typeface=Typeface.create("sans-serif",Typeface.BOLD);textAlign=Paint.Align.RIGHT}
  val muted=Paint(3).apply{color=android.graphics.Color.LTGRAY;textSize=29f;textAlign=Paint.Align.RIGHT};val right=width-78f
  officeLogo?.let{logo->val max=120f;val scale=minOf(max/logo.width,max/logo.height);val w=(logo.width*scale).toInt();val h=(logo.height*scale).toInt();canvas.drawBitmap(logo,null,android.graphics.Rect(75,590,75+w,590+h),Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))}
  canvas.drawText("AQARI AI  ·  PRIVATE PROPERTY COLLECTION",right,625f,gold);canvas.drawText(title.ifBlank{"عنوان العقار"},right,740f,white);canvas.drawText(area.ifBlank{"المدينة والمنطقة"},right,805f,muted)
  val box=Paint(3).apply{color=android.graphics.Color.rgb(42,33,21)};canvas.drawRoundRect(70f,855f,1130f,965f,20f,20f,box);canvas.drawRoundRect(70f,855f,1130f,965f,20f,20f,border);canvas.drawText(price.ifBlank{"السعر عند التواصل"},right,925f,gold)
  canvas.drawText("المساحة: $size م²     •     عدد الغرف: $rooms",right,1045f,white);var y=1140f;description.chunked(52).take(3).forEach{canvas.drawText(it,right,y,muted);y+=48f};canvas.drawLine(70f,1320f,1130f,1320f,border);canvas.drawText("للتواصل: $phone",right,1380f,gold)
  val values=ContentValues().apply{put(MediaStore.Images.Media.DISPLAY_NAME,"aqari-property-${System.currentTimeMillis()}.png");put(MediaStore.Images.Media.MIME_TYPE,"image/png");if(Build.VERSION.SDK_INT>=29)put(MediaStore.Images.Media.RELATIVE_PATH,Environment.DIRECTORY_PICTURES+"/Aqari AI")}
  val uri=context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,values)?:error("تعذر إنشاء ملف الصورة");context.contentResolver.openOutputStream(uri)?.use{bitmap.compress(Bitmap.CompressFormat.PNG,100,it)}?:error("تعذر حفظ الصورة");bitmap.recycle();Toast.makeText(context,"تم حفظ بطاقة العقار الفاخرة كصورة PNG",Toast.LENGTH_LONG).show()
 }.onFailure{Toast.makeText(context,"فشل حفظ الصورة: ${it.message}",Toast.LENGTH_LONG).show()}
}
private fun copyText(ctx:android.content.Context,s:String){val cm=ctx.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager;cm.setPrimaryClip(android.content.ClipData.newPlainText("عقاري AI",s))}
private suspend fun apiPost(path:String,data:JSONObject):JSONObject=withContext(Dispatchers.IO){val body=data.toString().toRequestBody("application/json".toMediaType());val req=Request.Builder().url(API+path).post(body).build();AQARI_HTTP.newCall(req).execute().use{r->val t=r.body?.string().orEmpty();val o=runCatching{JSONObject(t)}.getOrElse{JSONObject().put("raw",t)};if(!r.isSuccessful)error(o.optString("error","HTTP ${r.code}"));o}}
internal suspend fun apiPostAuth(path:String,data:JSONObject,token:String):JSONObject=withContext(Dispatchers.IO){val body=data.toString().toRequestBody("application/json".toMediaType());val req=Request.Builder().url(API+path).header("Authorization","Bearer "+token).post(body).build();AQARI_HTTP.newCall(req).execute().use{r->val t=r.body?.string().orEmpty();val o=runCatching{JSONObject(t)}.getOrElse{JSONObject().put("raw",t)};if(!r.isSuccessful)error(o.optString("error","HTTP ${r.code}"));o}}
internal suspend fun apiGetAuth(path:String,token:String):JSONObject=withContext(Dispatchers.IO){val req=Request.Builder().url(API+path).header("Authorization","Bearer "+token).get().build();AQARI_HTTP.newCall(req).execute().use{r->val t=r.body?.string().orEmpty();val o=runCatching{JSONObject(t)}.getOrElse{JSONObject().put("error",t)};if(!r.isSuccessful)error(o.optString("error","HTTP ${r.code}"));o}}
private suspend fun apiGet(path:String):JSONObject=withContext(Dispatchers.IO){val req=Request.Builder().url(API+path).get().build();AQARI_HTTP.newCall(req).execute().use{r->val t=r.body?.string().orEmpty();if(!r.isSuccessful)error("HTTP ${r.code}: $t");JSONObject(t)}}
