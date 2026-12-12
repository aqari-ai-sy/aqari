package sy.aqari.ai
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.text.style.TextAlign
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

private val Ink=Color(0xFF0B0C0E); private val Panel=Color(0xFF17191D); private val Gold=Color(0xFFD7AD62); private val Muted=Color(0xFF9A9DA5)
private const val API="https://aqari-backend-b6sk.onrender.com"
class MainActivity:ComponentActivity(){ override fun onCreate(savedInstanceState:Bundle?){ super.onCreate(savedInstanceState); window.statusBarColor=android.graphics.Color.rgb(11,12,14); window.navigationBarColor=android.graphics.Color.rgb(11,12,14); setContent { AqariApp() } } }
private data class Dest(val title:String,val icon:androidx.compose.ui.graphics.vector.ImageVector,val id:String)
private val nav=listOf(
 Dest("الرئيسية",Icons.Default.Home,"home"),Dest("المساعد الذكي",Icons.Default.Chat,"chat"),Dest("دليل المكاتب",Icons.Default.Business,"agencies"),
 Dest("كل الأدوات",Icons.Default.Build,"tools"),Dest("بطاقة العقار",Icons.Default.CreditCard,"card"),Dest("مقارنة العقود والبنود",Icons.Default.CompareArrows,"compare"),
 Dest("حاسبة الإكساء",Icons.Default.Calculate,"calculator"),Dest("حاسبة الأسهم",Icons.Default.PieChart,"shares"),Dest("قائمة الفحص",Icons.Default.Checklist,"checklist"),
 Dest("كاتب الإعلانات",Icons.Default.Campaign,"adgen"),Dest("مسودات العقود",Icons.Default.Description,"contract"),Dest("إعلاناتكم",Icons.Default.AdsClick,"myads"),
 Dest("الشكاوى والمقترحات",Icons.Default.ContactSupport,"contact"),Dest("سعر الصرف",Icons.Default.CurrencyExchange,"exchange"),Dest("تواصل معنا",Icons.Default.SupportAgent,"contact"),Dest("حسابي",Icons.Default.Person,"profile")
)
@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun AqariApp(){
 var page by remember{mutableStateOf("home")}; var drawer by remember{mutableStateOf(false)}
 BackHandler(enabled=page!="home" || drawer){if(drawer)drawer=false else page="home"}
 val drawerState=rememberDrawerState(DrawerValue.Closed)
 LaunchedEffect(drawer){ if(drawer) drawerState.open() else drawerState.close() }
 CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl){
 ModalNavigationDrawer(drawerState=drawerState,drawerContent={
  ModalDrawerSheet(drawerContainerColor=Panel,modifier=Modifier.width(300.dp)){
   Text("عقاري AI",color=Gold,fontSize=27.sp,fontWeight=FontWeight.Bold,modifier=Modifier.padding(22.dp))
   nav.forEach{d->NavigationDrawerItem(label={Text(d.title,color=Color.White)},selected=page==d.id,onClick={page=d.id;drawer=false},icon={Icon(d.icon,null,tint=Gold)},colors=NavigationDrawerItemDefaults.colors(selectedContainerColor=Color(0xFF34302A)),modifier=Modifier.padding(horizontal=10.dp))}
  }
 },gesturesEnabled=true){
  Scaffold(containerColor=Ink,topBar={CenterAlignedTopAppBar(title={Text("عقاري AI",color=Gold,fontWeight=FontWeight.Bold)},navigationIcon={IconButton(onClick={drawer=true}){Icon(Icons.Default.Menu,null,tint=Gold)}},actions={TextButton(onClick={page="profile"}){Text("تسجيل الدخول",color=Gold)}},colors=TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor=Ink))}){p->
   Column(Modifier.fillMaxSize().padding(p).padding(horizontal=16.dp)){
    when(page){
     "home"->Home{page=it}; "chat"->ChatScreen(); "agencies"->AgencyScreen(); "exchange"->ApiScreen("سعر الصرف","/api/get-rate"); "contact"->ContactScreen(); "profile"->ProfileScreen(); "card"->Pending("بطاقة العقار"); "compare"->Pending("مقارنة العقود والبنود"); "shares"->Pending("حاسبة الأسهم"); "checklist"->Pending("قائمة الفحص"); "myads"->Pending("إعلاناتكم")
     "adgen"->Generator("كاتب الإعلانات","/api/generate-ad",listOf("area" to "المنطقة","specs" to "مواصفات العقار","price" to "السعر"))
     "contract"->Generator("مسودات العقود","/api/generate-contract",listOf("type" to "نوع العقد","details" to "التفاصيل"))
     "calculator"->Calculator(); "tools"->Home{page=it}; else->Pending(nav.firstOrNull{it.id==page}?.title?:"عقاري AI")
    }
   }
  }
 }
 }
}
@Composable private fun Home(open:(String)->Unit){
 var ads by remember{mutableStateOf<List<JSONObject>>(emptyList())};var loading by remember{mutableStateOf(true)}
 LaunchedEffect(Unit){ads=runCatching{val o=JSONObject(get("/api/ads"));val ar=o.optJSONArray("ads");buildList{if(ar!=null)for(i in 0 until ar.length())add(ar.optJSONObject(i)?:JSONObject())}}.getOrDefault(emptyList());loading=false}
 LazyColumn(verticalArrangement=Arrangement.spacedBy(11.dp),contentPadding=PaddingValues(vertical=12.dp)){
  item{Card(colors=CardDefaults.cardColors(containerColor=Panel),shape=RoundedCornerShape(22.dp)){Column(Modifier.padding(22.dp)){
   Text("SMART REAL ESTATE LEGAL ADVISOR",color=Gold,fontSize=10.sp,fontWeight=FontWeight.Bold);Spacer(Modifier.height(12.dp))
   Text("قبل ما توقّع… خلّي عقاري AI يراجع معك الصورة كاملة.",color=Color.White,fontSize=23.sp,fontWeight=FontWeight.Bold)
   Text("مستشارك العقاري الذكي في مكان واحد",color=Muted,modifier=Modifier.padding(top=8.dp))
   Button(onClick={open("chat")},colors=ButtonDefaults.buttonColors(containerColor=Gold),modifier=Modifier.fillMaxWidth().padding(top=12.dp)){Text("ابدأ المحادثة",color=Ink)}
  }}}
  item{Text("الإعلانات",color=Gold,fontSize=19.sp,fontWeight=FontWeight.Bold)}
  if(loading)item{Text("جارٍ تحميل الإعلانات…",color=Muted)}
  else if(ads.isEmpty())item{Text("لا توجد إعلانات منشورة حالياً.",color=Muted)}
  else items(ads){ad->Card(colors=CardDefaults.cardColors(containerColor=Panel),modifier=Modifier.fillMaxWidth()){Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){Text(ad.optString("tag"),color=Gold,fontSize=11.sp);Text(ad.optString("title","إعلان"),color=Color.White,fontSize=17.sp,fontWeight=FontWeight.Bold);Text(ad.optString("description"),color=Muted)}}}
 }
}
@Composable private fun DestCard(d:Dest,click:()->Unit){Card(Modifier.fillMaxWidth().clickable{click()},colors=CardDefaults.cardColors(containerColor=Panel),shape=RoundedCornerShape(16.dp)){Row(Modifier.padding(16.dp),verticalAlignment=Alignment.CenterVertically){Icon(d.icon,null,tint=Gold);Spacer(Modifier.width(14.dp));Text(d.title,color=Color.White,fontWeight=FontWeight.Medium);Spacer(Modifier.weight(1f));Icon(Icons.Default.ChevronLeft,null,tint=Muted)}}}
@Composable private fun AgencyScreen(){
 var offices by remember{mutableStateOf<List<JSONObject>>(emptyList())};var query by remember{mutableStateOf("")};var status by remember{mutableStateOf("جارٍ تحميل المكاتب…")}
 LaunchedEffect(Unit){runCatching{val o=JSONObject(get("/api/agencies"));val ar=o.optJSONArray("agencies");buildList{if(ar!=null)for(i in 0 until ar.length())add(ar.optJSONObject(i)?:JSONObject())}}.onSuccess{offices=it;status=if(it.isEmpty())"لا توجد مكاتب منشورة حالياً" else ""}.onFailure{status="تعذر تحميل الدليل: "+(it.message?: "خطأ اتصال")}}
 Column(Modifier.fillMaxSize().padding(top=14.dp)){Text("دليل المكاتب العقارية",color=Gold,fontSize=22.sp,fontWeight=FontWeight.Bold);Field("ابحث باسم المكتب أو المنطقة",query){query=it}
 LazyColumn(verticalArrangement=Arrangement.spacedBy(9.dp),modifier=Modifier.padding(top=10.dp)){val filtered=offices.filter{it.optString("name").contains(query,true)||it.optString("region").contains(query,true)}
 if(filtered.isEmpty())item{Text(status.ifBlank{"لا توجد نتائج مطابقة"},color=Muted)}
 items(filtered){o->Card(colors=CardDefaults.cardColors(containerColor=Panel),modifier=Modifier.fillMaxWidth()){Column(Modifier.padding(15.dp),verticalArrangement=Arrangement.spacedBy(5.dp)){Text(o.optString("name","مكتب عقاري"),color=Gold,fontSize=16.sp,fontWeight=FontWeight.Bold);Text(o.optString("region"),color=Muted);Text(o.optString("description"),color=Color.White);if(o.optString("address").isNotBlank())Text("العنوان: "+o.optString("address"),color=Muted);if(o.optString("phone").isNotBlank())Text("الهاتف: "+o.optString("phone"),color=Color.White);if(o.optString("whatsapp").isNotBlank())Text("واتساب: "+o.optString("whatsapp"),color=Gold)}}}
 }}
}
@Composable private fun ContactScreen(){Column(Modifier.padding(top=20.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){Text("تواصل معنا",color=Gold,fontSize=22.sp,fontWeight=FontWeight.Bold);Text("البريد الإلكتروني",color=Muted);Text("aqariaisy@gmail.com",color=Color.White);Text("واتساب الدعم",color=Muted);Text("+963950509594",color=Gold)}}
@Composable private fun ProfileScreen(){var name by remember{mutableStateOf("")};var size by remember{mutableFloatStateOf(14f)};Column(Modifier.padding(top=20.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){Text("حسابي",color=Gold,fontSize=22.sp,fontWeight=FontWeight.Bold);Field("الاسم",name){name=it};Text("حجم الخط: ${size.toInt()} px",color=Color.White);Slider(value=size,onValueChange={size=it},valueRange=12f..34f,colors=SliderDefaults.colors(thumbColor=Gold,activeTrackColor=Gold))}}
@Composable private fun Pending(title:String){Column(Modifier.fillMaxSize(),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center){Icon(Icons.Default.Construction,null,tint=Gold,modifier=Modifier.size(42.dp));Text(title,color=Gold,fontSize=22.sp,fontWeight=FontWeight.Bold);Text("يجري استكمال وظائف هذا القسم",color=Muted,modifier=Modifier.padding(12.dp))}}
@Composable private fun Field(label:String,value:String,onChange:(String)->Unit){OutlinedTextField(value,onChange,label={Text(label)},modifier=Modifier.fillMaxWidth(),colors=OutlinedTextFieldDefaults.colors(focusedTextColor=Color.White,unfocusedTextColor=Color.White,focusedBorderColor=Gold,unfocusedBorderColor=Muted,focusedLabelColor=Gold,unfocusedLabelColor=Muted))}
@Composable private fun Calculator(){
 var area by remember{mutableStateOf("100")};var extra by remember{mutableStateOf("10")};var level by remember{mutableStateOf("متوسط")}
 val levels=listOf("اقتصادي" to 1.0,"متوسط" to 1.5,"جيد" to 2.2,"ممتاز" to 3.0)
 val factor=levels.first{it.first==level}.second;val base=100.0;val perMeter=base*factor
 val total=(area.toDoubleOrNull()?:0.0)*perMeter*(1+(extra.toDoubleOrNull()?:0.0)/100)
 Column(verticalArrangement=Arrangement.spacedBy(12.dp),modifier=Modifier.padding(top=18.dp)){
  Text("حاسبة الإكساء",color=Gold,fontSize=22.sp,fontWeight=FontWeight.Bold)
  Field("المساحة بالمتر المربع",area){area=it}
  Text("مستوى الإكساء",color=Muted)
  levels.forEach{item->Row(Modifier.fillMaxWidth().clickable{level=item.first}.padding(vertical=4.dp),verticalAlignment=Alignment.CenterVertically){RadioButton(selected=level==item.first,onClick={level=item.first},colors=RadioButtonDefaults.colors(selectedColor=Gold));Text(item.first,color=Color.White)}}
  Field("نسبة الاحتياط الإضافية %",extra){extra=it}
  Card(colors=CardDefaults.cardColors(containerColor=Panel)){Column(Modifier.padding(18.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){Text("السعر التقديري للمتر: $"+perMeter.toInt(),color=Muted);Text("الإجمالي التقديري",color=Gold);Text("$"+ "%,.0f".format(total),color=Color.White,fontSize=25.sp,fontWeight=FontWeight.Bold);Text("الأساس التقديري 100$ للمتر × معامل مستوى الإكساء.",color=Muted,fontSize=11.sp)}}
 }
}
private data class ChatLine(val body:String,val fromUser:Boolean)
@Composable private fun ChatScreen(){
 var draft by remember{mutableStateOf("")};var lines by remember{mutableStateOf(listOf(ChatLine("أهلاً بك! أنا مستشارك القانوني العقاري الذكي. شو حابب تسألني؟",false)))}
 var busy by remember{mutableStateOf(false)};val scope=rememberCoroutineScope()
 Column(Modifier.fillMaxSize().padding(vertical=10.dp)){
  LazyColumn(Modifier.weight(1f).fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(10.dp),contentPadding=PaddingValues(vertical=8.dp)){
   items(lines){line->Row(Modifier.fillMaxWidth(),horizontalArrangement=if(line.fromUser)Arrangement.Start else Arrangement.End){
    Card(colors=CardDefaults.cardColors(containerColor=if(line.fromUser)Color(0xFF44351E) else Panel),shape=RoundedCornerShape(17.dp),modifier=Modifier.widthIn(max=310.dp)){
     Text(line.body,color=Color.White,modifier=Modifier.padding(14.dp),fontSize=14.sp)
    }
   }}
   if(busy)item{Text("عقاري AI عم يجهّز الرد…",color=Gold,fontSize=12.sp)}
  }
  Row(Modifier.fillMaxWidth().padding(top=8.dp),verticalAlignment=Alignment.CenterVertically){
   OutlinedTextField(value=draft,onValueChange={draft=it},modifier=Modifier.weight(1f),placeholder={Text("اكتب سؤالك العقاري…")},maxLines=4,colors=OutlinedTextFieldDefaults.colors(focusedTextColor=Color.White,unfocusedTextColor=Color.White,focusedBorderColor=Gold,unfocusedBorderColor=Muted))
   IconButton(onClick={val msg=draft.trim();if(msg.isNotEmpty()&&!busy){lines=lines+ChatLine(msg,true);draft="";busy=true;scope.launch{val answer=runCatching{post("/api/chat",JSONObject().put("message",msg))}.getOrElse{"تعذر الحصول على رد من الخادم: "+(it.message?:"خطأ غير معروف")};lines=lines+ChatLine(answer,false);busy=false}}},enabled=!busy){Icon(Icons.Default.Send,null,tint=Gold)}
  }
  Text("المحادثة متصلة بخادم عقاري AI. إذا فشل الطلب سيظهر سبب الخطأ أسفل الرسالة.",color=Muted,fontSize=10.sp,modifier=Modifier.padding(top=5.dp))
 }
}
@Composable private fun Generator(title:String,path:String,fields:List<Pair<String,String>>){val values= remember{mutableStateMapOf<String,String>()};var result by remember{mutableStateOf("")};var busy by remember{mutableStateOf(false)};val scope= rememberCoroutineScope()
 Column(Modifier.fillMaxSize().padding(top=12.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){Text(title,color=Gold,fontSize=22.sp,fontWeight=FontWeight.Bold);fields.forEach{(k,l)->Field(l,values[k]?:""){values[k]=it}}
 Button(onClick={busy=true;scope.launch{val data=JSONObject();values.forEach{(k,v)->data.put(k,v)};result=runCatching{post(path,data)}.getOrElse{"فشل الطلب: "+it.message};busy=false}},enabled=!busy,colors=ButtonDefaults.buttonColors(containerColor=Gold)){Text(if(busy)"جارٍ التنفيذ…" else "إنشاء",color=Ink)}
 if(result.isNotBlank())Card(colors=CardDefaults.cardColors(containerColor=Panel)){Text(result,color=Color.White,modifier=Modifier.padding(14.dp))}
 }
}
@Composable private fun ApiScreen(title:String,path:String){var result by remember{mutableStateOf("جارٍ التحميل…")};LaunchedEffect(Unit){result=runCatching{get(path)}.getOrElse{"تعذر التحميل: "+it.message}}
 Column(Modifier.padding(top=18.dp)){Text(title,color=Gold,fontSize=22.sp,fontWeight=FontWeight.Bold);Card(Modifier.fillMaxWidth().padding(top=12.dp),colors=CardDefaults.cardColors(containerColor=Panel)){Text(result,color=Color.White,modifier=Modifier.padding(16.dp))}}
}
private suspend fun post(path:String,data:JSONObject):String=withContext(Dispatchers.IO){val body=data.toString().toRequestBody("application/json".toMediaType());val req=Request.Builder().url(API+path).post(body).build();OkHttpClient().newCall(req).execute().use{r->val t=r.body?.string().orEmpty();if(!r.isSuccessful)error("HTTP "+r.code+": "+t);val o=JSONObject(t);when{ o.has("reply")->o.optString("reply");o.has("contract")->o.optString("contract");o.has("ads")->o.optJSONArray("ads")?.toString()?:t;else->t}}}
private suspend fun get(path:String):String=withContext(Dispatchers.IO){val req=Request.Builder().url(API+path).get().build();OkHttpClient().newCall(req).execute().use{r->val t=r.body?.string().orEmpty();if(!r.isSuccessful)error("HTTP "+r.code+": "+t);t}}
