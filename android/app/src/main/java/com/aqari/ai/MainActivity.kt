package com.aqari.ai

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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

private val Ink = Color(0xFF101214)
private val Panel = Color(0xFF1B1E20)
private val Gold = Color(0xFFD7AD62)
private val Muted = Color(0xFFAAA49A)
private val ApiBase = "https://aqari-backend-b6sk.onrender.com"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = android.graphics.Color.rgb(16,18,20)
        window.navigationBarColor = android.graphics.Color.rgb(16,18,20)
        setContent { AqariTheme { AqariApp(this) } }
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
private val pages = listOf(
    AqariPage("home","الرئيسية","عام"),
    AqariPage("chat","المساعد العقاري الذكي","عام"),
    AqariPage("agencies","دليل المكاتب العقارية","عام"),
    AqariPage("legaltools","الأدوات العقارية القانونية","قانوني"),
    AqariPage("tools","كل الأدوات","أدوات"),
    AqariPage("cladding","حاسبة الإكساء","أدوات"),
    AqariPage("shares","الأسهم العقارية","أدوات"),
    AqariPage("checklist","قائمة الفحص","قانوني"),
    AqariPage("card","بطاقة العقار","أدوات"),
    AqariPage("compare","مقارنة العقارات","قانوني"),
    AqariPage("calculator","حاسبة العقارات","أدوات"),
    AqariPage("adgen","مولّد الإعلانات العقارية","أدوات"),
    AqariPage("contract","مسودات العقود","قانوني"),
    AqariPage("myads","إعلاناتكم","دعم"),
    AqariPage("contact","تواصل معنا","دعم"),
    AqariPage("exchange","أسعار الصرف","أدوات"),
    AqariPage("profile","حسابي","حساب")
)

private class AqariApi(context: Context) {
    private val prefs = context.getSharedPreferences("aqari_native", Context.MODE_PRIVATE)
    private val client = OkHttpClient.Builder().connectTimeout(25,TimeUnit.SECONDS).readTimeout(70,TimeUnit.SECONDS).build()
    private val jsonType = "application/json; charset=utf-8".toMediaType()
    fun phone() = prefs.getString("phone", null)
    fun name() = prefs.getString("name", null)
    fun token() = prefs.getString("token", null)
    fun signedIn() = !phone().isNullOrBlank()
    fun saveUser(data: JSONObject) {
        prefs.edit().putString("phone",data.optString("phone")).putString("name",data.optString("name"))
            .putString("token",data.optString("token")).apply()
    }
    fun signOut() { prefs.edit().clear().apply() }
    suspend fun get(path: String): JSONObject = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(ApiBase + path).get().build()
        client.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) throw IllegalStateException(JSONObject(raw).optString("error","تعذر الاتصال بالخادم"))
            JSONObject(raw)
        }
    }
    suspend fun post(path: String, body: JSONObject): JSONObject = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(ApiBase + path).post(body.toString().toRequestBody(jsonType)).build()
        client.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            val result = if (raw.isBlank()) JSONObject() else JSONObject(raw)
            if (!response.isSuccessful) throw IllegalStateException(result.optString("error","حدث خطأ في الطلب"))
            result
        }
    }
    suspend fun login(phone: String, password: String) = saveUser(post("/api/login", JSONObject().put("phone",phone).put("password",password)))
    suspend fun chat(message: String): String {
        val history = JSONArray()
        return post("/api/chat", JSONObject().put("message",message).put("image",JSONObject.NULL).put("phone",phone()).put("history",history)).optString("reply","لم يصل رد من المساعد.")
    }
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
    val scope = rememberCoroutineScope()
    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(drawerContainerColor=Panel) {
                Column(Modifier.fillMaxWidth().padding(18.dp)) {
                    Text("عقاري AI",color=Gold,fontSize=22.sp,fontWeight=FontWeight.Bold)
                    Text(if(signedIn) api.name().orEmpty().ifBlank { api.phone().orEmpty() } else "تصفح دون تسجيل الدخول",color=Muted,fontSize=12.sp)
                }
                HorizontalDivider(color=Color(0xFF34383B))
                pages.forEach { page ->
                    NavigationDrawerItem(
                        label={Text(page.title)}, selected=current==page.id,
                        onClick={current=page.id;scope.launch{drawerState.close()}},
                        modifier=Modifier.padding(horizontal=10.dp, vertical=2.dp),
                        colors=NavigationDrawerItemDefaults.colors(
                            selectedContainerColor=Color(0xFF3A2D19), selectedTextColor=Gold,
                            unselectedTextColor=Color(0xFFECE7DE)
                        )
                    )
                }
            }
        }
    ) {
        Scaffold(
            containerColor=Ink,
            topBar={
                CenterAlignedTopAppBar(
                    title={Text(pages.firstOrNull{it.id==current}?.title ?: "عقاري AI",fontSize=17.sp,fontWeight=FontWeight.Bold)},
                    navigationIcon={TextButton(onClick={scope.launch{drawerState.open()}}){Text("☰",color=Gold,fontSize=22.sp)}},
                    actions={TextButton(onClick={current="profile"}){Text(if(signedIn) "حسابي" else "دخول",color=Gold,fontSize=12.sp)}},
                    colors=TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor=Ink,titleContentColor=Color.White)
                )
            },
            bottomBar={
                NavigationBar(containerColor=Panel,contentColor=Gold) {
                    listOf("home","chat","tools","profile").forEach { id ->
                        val p=pages.first{it.id==id}
                        NavigationBarItem(selected=current==id,onClick={current=id},
                            icon={Text(when(id){"home"->"⌂";"chat"->"✦";"tools"->"▦";else->"●"},color=if(current==id)Gold else Muted)},
                            label={Text(p.title,fontSize=9.sp)},colors=NavigationBarItemDefaults.colors(
                                selectedIconColor=Gold,selectedTextColor=Gold,indicatorColor=Color(0xFF3A2D19),
                                unselectedIconColor=Muted,unselectedTextColor=Muted))
                    }
                }
            }
        ) { padding ->
            when(current) {
                "home" -> HomeScreen(Modifier.padding(padding),signedIn){current=it}
                "chat" -> ChatScreen(Modifier.padding(padding),api,scope)
                "agencies" -> AgenciesScreen(Modifier.padding(padding),api,scope)
                "exchange" -> RateScreen(Modifier.padding(padding),api,scope)
                "adgen" -> GeneratorScreen(Modifier.padding(padding),api,scope,false)
                "contract" -> GeneratorScreen(Modifier.padding(padding),api,scope,true)
                "profile" -> ProfileScreen(Modifier.padding(padding),api,signedIn,{signedIn=it})
                "contact" -> ContactScreen(Modifier.padding(padding))
                else -> GenericScreen(Modifier.padding(padding),current){current=it}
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
private fun HomeScreen(modifier:Modifier,signedIn:Boolean,onOpen:(String)->Unit) {
    ScreenColumn(modifier) {
        Text("المستشار العقاري السوري الذكي",color=Muted,fontSize=12.sp)
        Spacer(Modifier.height(10.dp))
        Text("أهلاً بك في عقاري AI",color=Gold,fontSize=24.sp,fontWeight=FontWeight.Bold)
        Text("كل ما تحتاجه في عالم العقارات السورية، في تطبيق واحد.",color=Color.White,fontSize=13.sp)
        Spacer(Modifier.height(18.dp))
        GoldCard("✦ استشر المساعد الذكي","اسأل عن العقارات والقوانين والسوق السوري.",){onOpen("chat")}
        GoldCard("⌂ دليل المكاتب العقارية","اعثر على مكتبك وتواصل معه مباشرة.",){onOpen("agencies")}
        GoldCard("⚖ الأدوات العقارية القانونية","قارن وراجع المستندات واستخدم الأدوات القانونية.",){onOpen("legaltools")}
        Text("كل الأدوات",color=Gold,fontWeight=FontWeight.Bold,fontSize=17.sp,modifier=Modifier.padding(top=18.dp))
        pages.filter{it.group=="أدوات"}.forEach { GoldCard(it.title,"افتح الأداة واستخدمها مباشرة."){onOpen(it.id)} }
    }
}
@Composable
private fun ChatScreen(modifier:Modifier,api:AqariApi,scope:kotlinx.coroutines.CoroutineScope) {
    var input by remember{mutableStateOf("")};var reply by remember{mutableStateOf("")};var busy by remember{mutableStateOf(false)};var error by remember{mutableStateOf("")}
    ScreenColumn(modifier) {
        Text("المساعد العقاري الذكي",color=Gold,fontSize=21.sp,fontWeight=FontWeight.Bold)
        Text("اسأل عن العقارات والأنظمة والإجراءات في سوريا.",color=Muted,fontSize=12.sp)
        if(reply.isNotBlank()) GoldCard("رد المساعد",reply){}
        if(error.isNotBlank()) Text(error,color=Color(0xFFFF8A80))
        OutlinedTextField(input,{input=it},Modifier.fillMaxWidth().padding(top=14.dp),label={Text("اكتب سؤالك هنا")},minLines=3)
        Button(onClick={if(input.isNotBlank()&&!busy){busy=true;error="";scope.launch{try{reply=api.chat(input);input=""}catch(e:Exception){error=e.message?: "تعذر الاتصال"};busy=false}}},enabled=!busy,colors=ButtonDefaults.buttonColors(containerColor=Gold,contentColor=Ink),modifier=Modifier.fillMaxWidth().padding(top=10.dp)){Text(if(busy)"جارٍ التفكير…" else "إرسال السؤال")}
    }
}
@Composable
private fun AgenciesScreen(modifier:Modifier,api:AqariApi,scope:kotlinx.coroutines.CoroutineScope) {
    var data by remember{mutableStateOf(emptyList<JSONObject>())};var search by remember{mutableStateOf("")};var error by remember{mutableStateOf("")}
    LaunchedEffect(Unit){try{val a=api.agencies();data=(0 until a.length()).map{a.getJSONObject(it)}}catch(e:Exception){error=e.message?: "تعذر تحميل الدليل"}}
    ScreenColumn(modifier) {
        Text("دليل المكاتب العقارية",color=Gold,fontSize=21.sp,fontWeight=FontWeight.Bold)
        OutlinedTextField(search,{search=it},Modifier.fillMaxWidth().padding(vertical=12.dp),label={Text("ابحث باسم المكتب أو المنطقة")},singleLine=true)
        if(error.isNotBlank()) Text(error,color=Color(0xFFFF8A80))
        val filtered=data.filter{it.optString("name").contains(search,true)||it.optString("region").contains(search,true)}
        Text("${filtered.size} مكتب",color=Muted,fontSize=11.sp)
        filtered.forEach { a -> GoldCard(a.optString("name","مكتب عقاري"),a.optString("region","المنطقة غير محددة")+"\n"+a.optString("description")){} }
        if(data.isEmpty()&&error.isBlank()) Text("جارٍ تحميل الدليل أو لا توجد مكاتب منشورة.",color=Muted)
    }
}
@Composable
private fun RateScreen(modifier:Modifier,api:AqariApi,scope:kotlinx.coroutines.CoroutineScope) {
    var result by remember{mutableStateOf("جارٍ تحديث الأسعار…")};var error by remember{mutableStateOf("")}
    LaunchedEffect(Unit){try{val r=api.rate();result=r.toString(2)}catch(e:Exception){error=e.message?: "تعذر تحميل الأسعار"}}
    ScreenColumn(modifier){Text("أسعار الصرف",color=Gold,fontSize=21.sp,fontWeight=FontWeight.Bold);if(error.isNotBlank())Text(error,color=Color(0xFFFF8A80));GoldCard("آخر بيانات المصدر",result){}}
}
@Composable
private fun GeneratorScreen(modifier:Modifier,api:AqariApi,scope:kotlinx.coroutines.CoroutineScope,isContract:Boolean) {
    var type by remember{mutableStateOf(if(isContract)"عقد بيع عقار" else "شقة سكنية")}
    var area by remember{mutableStateOf("")};var details by remember{mutableStateOf("")};var price by remember{mutableStateOf("")}
    var result by remember{mutableStateOf("")};var error by remember{mutableStateOf("")};var busy by remember{mutableStateOf(false)}
    ScreenColumn(modifier){
        Text(if(isContract)"مسودات العقود" else "مولّد الإعلانات العقارية",color=Gold,fontSize=21.sp,fontWeight=FontWeight.Bold)
        OutlinedTextField(type,{type=it},Modifier.fillMaxWidth().padding(top=12.dp),label={Text("النوع")})
        OutlinedTextField(if(isContract)area else area,{area=it},Modifier.fillMaxWidth().padding(top=8.dp),label={Text(if(isContract)"المنطقة" else "المنطقة")})
        OutlinedTextField(details,{details=it},Modifier.fillMaxWidth().padding(top=8.dp),label={Text("التفاصيل والمواصفات")},minLines=4)
        if(!isContract)OutlinedTextField(price,{price=it},Modifier.fillMaxWidth().padding(top=8.dp),label={Text("السعر")})
        Button(onClick={if(!busy){busy=true;error="";scope.launch{try{result=if(isContract)api.contract(type,(if(area.isNotBlank())"المنطقة: $area\n" else "")+details) else api.generateAd(area,details,price)}catch(e:Exception){error=e.message?: "تعذر إنشاء النص"};busy=false}}},enabled=!busy,modifier=Modifier.fillMaxWidth().padding(top=12.dp),colors=ButtonDefaults.buttonColors(containerColor=Gold,contentColor=Ink)){Text(if(busy)"جارٍ الإنشاء…" else "إنشاء")}
        if(error.isNotBlank())Text(error,color=Color(0xFFFF8A80),modifier=Modifier.padding(top=8.dp))
        if(result.isNotBlank())GoldCard("النتيجة",result){}
    }
}
@Composable
private fun ProfileScreen(modifier:Modifier,api:AqariApi,signedIn:Boolean,onSignedIn:(Boolean)->Unit) {
    var phone by remember{mutableStateOf("")};var password by remember{mutableStateOf("")};var error by remember{mutableStateOf("")};var busy by remember{mutableStateOf(false)}
    ScreenColumn(modifier){
        Text("حسابي",color=Gold,fontSize=22.sp,fontWeight=FontWeight.Bold)
        if(signedIn){
            Text(api.name().orEmpty().ifBlank{api.phone().orEmpty()},color=Color.White,fontSize=17.sp)
            Text(api.phone().orEmpty(),color=Muted)
            Button(onClick={api.signOut();onSignedIn(false)},colors=ButtonDefaults.buttonColors(containerColor=Panel)){Text("تسجيل الخروج",color=Gold)}
        }else{
            Text("سجّل الدخول للوصول إلى حسابك ومحادثاتك.",color=Muted,fontSize=12.sp)
            OutlinedTextField(phone,{phone=it},Modifier.fillMaxWidth().padding(top=14.dp),label={Text("رقم الهاتف")},singleLine=true)
            OutlinedTextField(password,{password=it},Modifier.fillMaxWidth().padding(top=8.dp),label={Text("كلمة المرور")},visualTransformation=PasswordVisualTransformation(),singleLine=true)
            if(error.isNotBlank())Text(error,color=Color(0xFFFF8A80))
            val scope= rememberCoroutineScope()
            Button(onClick={if(!busy){busy=true;scope.launch{try{api.login(phone,password);onSignedIn(true)}catch(e:Exception){error=e.message?: "تعذر تسجيل الدخول"};busy=false}}},enabled=!busy,modifier=Modifier.fillMaxWidth().padding(top=10.dp),colors=ButtonDefaults.buttonColors(containerColor=Gold,contentColor=Ink)){Text(if(busy)"جارٍ الدخول…" else "تسجيل الدخول")}
        }
    }
}
@Composable
private fun ContactScreen(modifier:Modifier) {
    ScreenColumn(modifier){
        Text("تواصل معنا",color=Gold,fontSize=22.sp,fontWeight=FontWeight.Bold)
        GoldCard("البريد الإلكتروني","aqariaisy@gmail.com"){}
        GoldCard("واتساب الدعم","+963950509594"){}
        Text("نحن جاهزون لاستقبال استفساراتك ومقترحاتك.",color=Muted,fontSize=12.sp)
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
            "tools"->{pages.filter{it.group=="أدوات"||it.group=="قانوني"}.forEach{GoldCard(it.title,"افتح الأداة."){onOpen(it.id)}}}
            else->{GoldCard(page?.title ?: "الأداة","سيتم استكمال الوظيفة الأصلية لهذه الصفحة في مراحل النقل التالية."){}}
        }
    }
}
