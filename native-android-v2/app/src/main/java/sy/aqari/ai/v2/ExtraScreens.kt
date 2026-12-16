package sy.aqari.ai.v2
import android.content.*
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import java.io.ByteArrayOutputStream
import android.widget.Toast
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.foundation.Image
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder

private const val EXTRA_API="https://aqari-backend-b6sk.onrender.com"
private val EG=Color(0xFFD7AD62)
private val EP=Color(0xFF17191D)
private val EM=Color(0xFF9A9DA5)
private val EGOV=listOf("دمشق","ريف دمشق","حلب","حمص","حماة","اللاذقية","طرطوس","إدلب","الحسكة","دير الزور","الرقة","السويداء","درعا","القنيطرة")
private val EC=OkHttpClient.Builder().connectTimeout(35,java.util.concurrent.TimeUnit.SECONDS).readTimeout(90,java.util.concurrent.TimeUnit.SECONDS).writeTimeout(60,java.util.concurrent.TimeUnit.SECONDS).callTimeout(120,java.util.concurrent.TimeUnit.SECONDS).retryOnConnectionFailure(true).build()
private suspend fun extraApi(path:String,method:String="GET",token:String="",body:JSONObject?=null):JSONObject=withContext(kotlinx.coroutines.Dispatchers.IO){
 val b=Request.Builder().url(EXTRA_API+path);if(token.isNotBlank())b.header("Authorization","Bearer "+token)
 when(method){"POST"->b.post((body?:JSONObject()).toString().toRequestBody("application/json; charset=utf-8".toMediaType()));"PUT"->b.put((body?:JSONObject()).toString().toRequestBody("application/json; charset=utf-8".toMediaType()));"DELETE"->b.delete()}
 EC.newCall(b.build()).execute().use{r->val raw=r.body?.string().orEmpty();val j=runCatching{JSONObject(raw)}.getOrElse{JSONObject().put("error",raw)};if(!r.isSuccessful)throw IOException(j.optString("error","تعذر تنفيذ الطلب"));j}
}
private fun encodeExtraImage(ctx:Context,uri:Uri):String?=runCatching{val bitmap=ctx.contentResolver.openInputStream(uri)?.use{BitmapFactory.decodeStream(it)}?:return null;val max=1400;val scaled=if(bitmap.width>max||bitmap.height>max){val ratio=minOf(max.toFloat()/bitmap.width,max.toFloat()/bitmap.height);Bitmap.createScaledBitmap(bitmap,(bitmap.width*ratio).toInt().coerceAtLeast(1),(bitmap.height*ratio).toInt().coerceAtLeast(1),true)}else bitmap;val out=ByteArrayOutputStream();scaled.compress(Bitmap.CompressFormat.JPEG,78,out);if(scaled!==bitmap)scaled.recycle();bitmap.recycle();"data:image/jpeg;base64,"+Base64.encodeToString(out.toByteArray(),Base64.NO_WRAP)}.getOrNull()
private fun JSONArray?.extraObjects():List<JSONObject> = if(this==null) emptyList() else (0 until length()).mapNotNull{optJSONObject(it)}
@Composable private fun ExtraHero(kicker:String,title:String,subtitle:String,mark:String){
 Card(shape=RoundedCornerShape(22.dp),modifier=Modifier.fillMaxWidth().border(1.dp,EG.copy(alpha=.48f),RoundedCornerShape(22.dp)),colors=CardDefaults.cardColors(containerColor=EP)){
  Row(Modifier.background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color(0xFF302719),EP,Color(0xFF101215)))).padding(17.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(13.dp)){
   Box(Modifier.size(54.dp).background(EG.copy(alpha=.15f),RoundedCornerShape(17.dp)),contentAlignment=Alignment.Center){Text(mark,color=EG,fontSize=27.sp,fontWeight=FontWeight.Bold)}
   Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(5.dp)){
    Text(kicker,color=EG,fontSize=9.sp,fontWeight=FontWeight.Bold)
    Text(title,color=Color.White,fontSize=20.sp,fontWeight=FontWeight.Bold)
    Text(subtitle,color=EM,fontSize=11.sp,lineHeight=17.sp)
   }
  }
 }
}
@Composable private fun ExtraTitle(s:String){Text(s,color=EG,fontSize=22.sp,fontWeight=FontWeight.Bold)}
@Composable private fun ExtraField(label:String,value:String,multiline:Boolean=false,onChange:(String)->Unit){OutlinedTextField(value,onChange,label={Text(label)},modifier=Modifier.fillMaxWidth(),singleLine=!multiline,colors=OutlinedTextFieldDefaults.colors(focusedTextColor=Color.White,unfocusedTextColor=Color.White,focusedBorderColor=EG,unfocusedBorderColor=EM,focusedLabelColor=EG,unfocusedLabelColor=EM))}
@Composable private fun ExtraSelect(label:String,value:String,options:List<String>,onChange:(String)->Unit){
 var expanded by remember(label){mutableStateOf(false)}
 Column(verticalArrangement=Arrangement.spacedBy(4.dp)){
  Text(label,color=EM,fontSize=11.sp,fontWeight=FontWeight.SemiBold)
  Box{
   OutlinedButton(onClick={expanded=true},modifier=Modifier.fillMaxWidth(),shape=RoundedCornerShape(12.dp)){
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){Text(value.ifBlank{"اختر"},color=Color.White);Spacer(Modifier.weight(1f));Text("⌄",color=EG,fontSize=18.sp)}
   }
   DropdownMenu(expanded=expanded,onDismissRequest={expanded=false}){
    options.forEach{option->DropdownMenuItem(text={Text(option)},onClick={onChange(option);expanded=false})}
   }
  }
 }
}
@Composable private fun ExtraButton(label:String,enabled:Boolean=true,onClick:()->Unit){Button(onClick=onClick,enabled=enabled,modifier=Modifier.fillMaxWidth(),colors=ButtonDefaults.buttonColors(containerColor=EG,contentColor=Color(0xFF17130D))){Text(label,fontWeight=FontWeight.Bold)}}
@Composable private fun ExtraCard(content:@Composable ColumnScope.()->Unit){Column(Modifier.fillMaxWidth().background(EP,RoundedCornerShape(16.dp)).padding(14.dp),verticalArrangement=Arrangement.spacedBy(8.dp),content=content)}
@Composable private fun ExtraTab(label:String,selected:Boolean,onClick:()->Unit){Button(onClick=onClick,colors=ButtonDefaults.buttonColors(containerColor=if(selected)EG else EP,contentColor=if(selected)Color.Black else Color.White),contentPadding=PaddingValues(horizontal=10.dp,vertical=7.dp)){Text(label,fontSize=11.sp)}}

@Composable fun CostCalculatorScreenNative(){
 var area by remember{mutableStateOf("")};var rate by remember{mutableStateOf("")};var reserve by remember{mutableStateOf("10")};var result by remember{mutableStateOf("")}
 Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical=14.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){ExtraTitle("حاسبة التكاليف");Text("احسب تكلفة الإكساء بحسب المساحة وسعر المتر ونسبة الاحتياط.",color=EM);ExtraField("المساحة بالمتر المربع",area){area=it};ExtraField("تكلفة المتر الواحد بالدولار",rate){rate=it};ExtraField("نسبة الاحتياط %",reserve){reserve=it};ExtraButton("احسب التكلفة"){val a=area.toDoubleOrNull()?:0.0;val r=rate.toDoubleOrNull()?:-1.0;val e=reserve.toDoubleOrNull()?:-1.0;result=if(a<=0||r<0||e<0)"تحقق من القيم المدخلة." else{val base=a*r;val extra=base*e/100;"التكلفة الأساسية: $"+String.format("%,.2f",base)+"\nالاحتياط: $"+String.format("%,.2f",extra)+"\nالإجمالي: $"+String.format("%,.2f",base+extra)}};ExtraCard{Text(result,color=Color.White);Text("النتيجة تقديرية وتعتمد على القيم التي أدخلتها.",color=EM,fontSize=12.sp)}}
}
private data class ParsedWhatsAppOffer(val sender:String,val body:String)
private fun splitExtraOffers(raw:String):List<ParsedWhatsAppOffer>{
 val normalized=raw.replace("\r","").replace(Regex("[\\u200e\\u200f\\u202a-\\u202e\\u2066-\\u2069]"),"").trim()
 if(normalized.isBlank())return emptyList()
 val bracketHeader=Regex("^\\s*\\[(?:[^\\]\n]{4,60})\\]\\s*([^:\n]{1,90}):\\s*(.*)$")
 val androidHeader=Regex("^\\s*\\d{1,2}[/.\\-]\\d{1,2}(?:[/.\\-]\\d{2,4})?,?\\s+\\d{1,2}:\\d{2}(?::\\d{2})?\\s*(?:[AP]M|صباحاً|مساءً|ص|م)?\\s*-\\s*([^:\n]{1,90}):\\s*(.*)$",RegexOption.IGNORE_CASE)
 val parsed=mutableListOf<ParsedWhatsAppOffer>()
 var sender="";var current=mutableListOf<String>();var foundHeaders=false
 fun flush(){val body=current.joinToString("\n").trim();if(body.length>=8)parsed.add(ParsedWhatsAppOffer(sender.trim(),body));current=mutableListOf()}
 normalized.lines().forEach{line->
  val match=bracketHeader.find(line)?:androidHeader.find(line)
  if(match!=null){foundHeaders=true;if(current.isNotEmpty())flush();sender=match.groupValues[1].trim();val first=match.groupValues[2].trim();if(first.isNotBlank())current.add(first)}
  else if(foundHeaders){if(line.isNotBlank())current.add(line.trim())}
 }
 if(foundHeaders){flush();return parsed}
 val blocks=normalized.split(Regex("\n\\s*\n+|\n\\s*(?:[-_=*•·]{4,}|[━─]{3,})\\s*\n")).map{it.trim()}.filter{it.length>=8}
 if(blocks.size>1)return blocks.map{ParsedWhatsAppOffer("",it)}
 val lines=normalized.lines().map{it.trim()}.filter{it.isNotBlank()}
 val start=Regex("^(?:🏠|🏡|🏢|شقة|منزل|فيلا|محل|أرض|مكتب|عقار|للبيع|للإيجار|مطلوب|فرصة عقارية|عرض عقاري)",RegexOption.IGNORE_CASE)
 val split=mutableListOf<String>();var part=mutableListOf<String>()
 lines.forEach{line->if(start.containsMatchIn(line)&&part.isNotEmpty()){split.add(part.joinToString("\n"));part=mutableListOf()};part.add(line)}
 if(part.isNotEmpty())split.add(part.joinToString("\n"))
 return split.map{ParsedWhatsAppOffer("",it)}.filter{it.body.length>=8}
}
@Composable fun WhatsAppOffersScreenNative(){
 val ctx=LocalContext.current
 var input by remember{mutableStateOf("")};var contact by remember{mutableStateOf("")}
 var offers by remember{mutableStateOf(listOf<ParsedWhatsAppOffer>())};var status by remember{mutableStateOf("")}
 fun copyText(label:String,text:String){val cm=ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager;cm.setPrimaryClip(ClipData.newPlainText(label,text));Toast.makeText(ctx,"تم النسخ",Toast.LENGTH_SHORT).show()}
 Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical=14.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
  Card(shape=RoundedCornerShape(22.dp),modifier=Modifier.fillMaxWidth().border(1.dp,EG.copy(alpha=.55f),RoundedCornerShape(22.dp)),colors=CardDefaults.cardColors(containerColor=EP)){
   Column(Modifier.background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color(0xFF302719),EP,Color(0xFF101215)))).padding(18.dp),verticalArrangement=Arrangement.spacedBy(7.dp)){
    Text("أداة ذكية · معالجة على جهازك",color=EG,fontSize=10.sp,fontWeight=FontWeight.Bold)
    Text("منسّق عروض الواتساب",color=Color.White,fontSize=22.sp,fontWeight=FontWeight.Bold)
    Text("الصق محادثة واتساب كاملة، وسنفصل كل رسالة إعلان في بطاقة مستقلة مع اسم المرسل وزر نسخ خاص بها.",color=EM,fontSize=12.sp,lineHeight=19.sp)
    Text("🔒 لا يتم إرسال النص إلى الخادم",color=Color(0xFF83C99A),fontSize=11.sp)
   }
  }
  ExtraCard{
   Text("١ · الرسائل الواردة",color=EG,fontWeight=FontWeight.Bold)
   ExtraField("الصق رسائل واتساب هنا",input,true){input=it}
   Text("يدعم تصدير واتساب بالتاريخ والوقت، والرسائل المتتابعة دون أسطر فارغة.",color=EM,fontSize=11.sp)
   ExtraField("رقم تواصل إضافي (اختياري)",contact){contact=it}
   ExtraButton("تنسيق وفصل العروض"){
    offers=splitExtraOffers(input).map{it.copy(body=it.body+(if(contact.isBlank())"" else "\n\n☎ للتواصل: "+contact.trim()))}
    status=if(offers.isEmpty())"ما قدرت أتعرف على عروض. تأكد أنك نسخت الرسائل كاملة." else "تم فصل ${offers.size} عروض بشكل مستقل."
   }
   OutlinedButton(onClick={input="";offers=emptyList();status="تم مسح النص والنتائج."},modifier=Modifier.fillMaxWidth()){Text("مسح الكل",color=EG)}
  }
  if(status.isNotBlank())Text(status,color=EG,fontWeight=FontWeight.SemiBold)
  if(offers.isNotEmpty()){
   Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){Text("٢ · العروض المنسّقة",color=Color.White,fontWeight=FontWeight.Bold,fontSize=17.sp);Spacer(Modifier.weight(1f));Text("${offers.size} عروض",color=EG,fontSize=12.sp)}
   offers.forEachIndexed{i,offer->
    ExtraCard{
     Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){Text("العرض ${i+1}",color=EG,fontWeight=FontWeight.Bold,fontSize=16.sp);Spacer(Modifier.weight(1f));Text("إعلان مستقل",color=Color(0xFF83C99A),fontSize=10.sp)}
     if(offer.sender.isNotBlank())Text("المرسل: ${offer.sender}",color=EM,fontSize=12.sp)
     var edited by remember(i,offer.body){mutableStateOf("🏡 *عرض عقاري ${i+1}*\n"+offer.body)}
     OutlinedTextField(value=edited,onValueChange={edited=it},modifier=Modifier.fillMaxWidth(),minLines=4,colors=OutlinedTextFieldDefaults.colors(focusedTextColor=Color.White,unfocusedTextColor=Color.White,focusedBorderColor=EG,unfocusedBorderColor=EM))
     Button(onClick={copyText("عرض عقاري ${i+1}",edited)},modifier=Modifier.fillMaxWidth(),colors=ButtonDefaults.buttonColors(containerColor=EG,contentColor=Color(0xFF17130D))){Text("نسخ هذا العرض فقط  ⧉",fontWeight=FontWeight.Bold)}
    }
   }
   OutlinedButton(onClick={copyText("كل العروض",offers.mapIndexed{i,o->"🏡 *عرض عقاري ${i+1}*\n"+o.body}.joinToString("\n\n━━━━━━━━━━━━━━\n\n"))},modifier=Modifier.fillMaxWidth()){Text("نسخ جميع العروض",color=EG)}
  }
 }
}

@Composable fun ComplaintScreenNative(){val prefs=LocalContext.current.getSharedPreferences("aqari_session",0);var name by remember{mutableStateOf(prefs.getString("name","").orEmpty())};var phone by remember{mutableStateOf(prefs.getString("phone","").orEmpty())};var email by remember{mutableStateOf("")};var category by remember{mutableStateOf("شكوى")};var subject by remember{mutableStateOf("")};var message by remember{mutableStateOf("")};var status by remember{mutableStateOf("")};var busy by remember{mutableStateOf(false)};val scope=rememberCoroutineScope();Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical=14.dp),verticalArrangement=Arrangement.spacedBy(9.dp)){ExtraTitle("الشكاوى والمقترحات");Text("تصل رسالتك مباشرة إلى إدارة المنصة.",color=EM);ExtraField("الاسم",name){name=it};ExtraField("رقم الهاتف",phone){phone=it};ExtraField("البريد الإلكتروني",email){email=it};var expanded by remember{mutableStateOf(false)};Box{OutlinedButton(onClick={expanded=true},modifier=Modifier.fillMaxWidth()){Text(category,color=EG)};DropdownMenu(expanded,{expanded=false}){listOf("شكوى","مقترح","مشكلة تقنية","استفسار","بلاغ عن محتوى").forEach{DropdownMenuItem(text={Text(it)},onClick={category=it;expanded=false})}}};ExtraField("عنوان الرسالة",subject){subject=it};ExtraField("التفاصيل (8 أحرف على الأقل)",message,true){message=it};ExtraButton(if(busy)"جارٍ الإرسال…" else "إرسال الرسالة",!busy){if(subject.isBlank()||message.trim().length<8)status="اكتب عنواناً ورسالة لا تقل عن 8 أحرف." else{busy=true;scope.launch{status=runCatching{extraApi("/api/complaints","POST",body=JSONObject().put("name",name).put("phone",phone).put("email",email).put("category",category).put("subject",subject).put("message",message)).optString("message","تم استلام رسالتك.")}.getOrElse{it.message?:"تعذر الإرسال"};if(status.contains("تم")){subject="";message=""};busy=false}}};if(status.isNotBlank())Text(status,color=EG)}}

@Composable fun ReferralScreenNative(){val ctx=LocalContext.current;val token=ctx.getSharedPreferences("aqari_session",0).getString("token","").orEmpty();var code by remember{mutableStateOf("")};var visits by remember{mutableIntStateOf(0)};var shares by remember{mutableIntStateOf(0)};var status by remember{mutableStateOf("")};var busy by remember{mutableStateOf(false)};val scope=rememberCoroutineScope();fun refresh(){if(token.isBlank()){status="سجّل الدخول لعرض رابط الدعوة.";return};busy=true;scope.launch{runCatching{extraApi("/api/referrals/me",token=token)}.onSuccess{code=it.optString("code");visits=it.optInt("unique_visits");status=""}.onFailure{status=it.message?:"تعذر تحميل الرابط"};busy=false}};LaunchedEffect(token){refresh()};Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical=14.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){ExtraTitle("شارك واربح");ExtraCard{Text("رمز الدعوة",color=EM);Text(code.ifBlank{"—"},color=EG,fontSize=24.sp,fontWeight=FontWeight.Bold);Text("الزيارات الفريدة: "+visits,color=Color.White);Text("المشاركات المسجلة: "+shares,color=EM)};ExtraButton("تحديث رابط الدعوة",!busy){refresh()};ExtraButton("مشاركة رابط الدعوة"){if(code.isNotBlank())scope.launch{runCatching{extraApi("/api/referrals/share","POST",token,JSONObject())}.onSuccess{shares=it.optInt("share_count",shares+1);val i=Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,"انضم إلى عقاري AI عبر رابط الدعوة: https://aqari-ai-sy.github.io/aqari/?ref="+code);ctx.startActivity(Intent.createChooser(i,"مشاركة رابط الدعوة"))}.onFailure{status=it.message?:"تعذر تسجيل المشاركة"}}};if(status.isNotBlank())Text(status,color=EG)}}

@Composable fun AppDownloadScreenNative(){val ctx=LocalContext.current;var version by remember{mutableStateOf("جارٍ التحقق من آخر إصدار…")};var url by remember{mutableStateOf("")};var status by remember{mutableStateOf("")};LaunchedEffect(Unit){runCatching{extraApi("/api/releases/latest")}.onSuccess{val r=it.optJSONObject("release");if(r!=null){version="الإصدار "+r.optString("version")+" · "+r.optString("title");url=EXTRA_API+r.optString("download_url")}else version="لا يوجد إصدار منشور حالياً"}.onFailure{status=it.message?:"تعذر تحميل الإصدار"}};Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical=14.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){ExtraTitle("تحميل تطبيق عقاري AI");ExtraCard{Text(version,color=EG,fontWeight=FontWeight.Bold);Text("التطبيق الرسمي لأندرويد.",color=EM)};ExtraButton("تنزيل آخر إصدار"){if(url.isNotBlank())runCatching{ctx.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(url))) }.onFailure{status="تعذر فتح رابط التنزيل"}};OutlinedButton(onClick={ctx.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse("https://github.com/aqari-ai-sy/aqari/releases")))},modifier=Modifier.fillMaxWidth()){Text("الإصدارات السابقة",color=EG)};if(status.isNotBlank())Text(status,color=EG)}}

@Composable fun ReverseRequestsScreenNative(){
 val ctx=LocalContext.current;val prefs=ctx.getSharedPreferences("aqari_session",0);val token=prefs.getString("token","").orEmpty();val phone=prefs.getString("phone","").orEmpty();var role by remember{mutableStateOf(prefs.getString("account_type","personal").orEmpty())};var governorate by remember{mutableStateOf(prefs.getString("governorate","").orEmpty())}
 var tab by remember{mutableStateOf(if(role=="business")"available" else "mine")};var requests by remember{mutableStateOf(listOf<JSONObject>())};var offers by remember{mutableStateOf(listOf<JSONObject>())};var notices by remember{mutableStateOf(listOf<JSONObject>())}
 var kind by remember{mutableStateOf("شراء")};var propertyType by remember{mutableStateOf("شقة سكنية")};var areaName by remember{mutableStateOf("")};var area by remember{mutableStateOf("")};var rooms by remember{mutableStateOf("2")};var budget by remember{mutableStateOf("")};var currency by remember{mutableStateOf("USD")};var details by remember{mutableStateOf("")};var editingRequestId by remember{mutableIntStateOf(0)};var selectedId by remember{mutableIntStateOf(0)};var offerPrice by remember{mutableStateOf("")};var offerCurrency by remember{mutableStateOf("USD")};var offerDetails by remember{mutableStateOf("")};var evaluation by remember{mutableStateOf("")};var status by remember{mutableStateOf("")};var busy by remember{mutableStateOf(false)};val scope=rememberCoroutineScope()
 fun refresh(){if(token.isBlank()){status="سجّل الدخول لاستخدام مركز الطلبات.";return};busy=true;scope.launch{try{if(governorate.isBlank())runCatching{extraApi("/api/profile/get","POST",token,JSONObject().put("phone",phone))}.onSuccess{governorate=it.optString("governorate");prefs.edit().putString("governorate",governorate).apply()};when(tab){"mine"->requests=extraApi("/api/reverse-requests/mine",token=token).optJSONArray("requests").extraObjects();"available"->requests=extraApi("/api/reverse-requests/available",token=token).optJSONArray("requests").extraObjects();"offers"->offers=extraApi("/api/reverse-requests/my-offers",token=token).optJSONArray("offers").extraObjects();"notifications"->notices=extraApi("/api/notifications",token=token).optJSONArray("notifications").extraObjects()};status=""}catch(e:Exception){status=e.message?:"تعذر تحميل البيانات"};busy=false}}
 LaunchedEffect(tab,token){if(tab!="create")refresh()}
 Column(Modifier.fillMaxSize().padding(vertical=10.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){ExtraHero("SMART PROPERTY REQUESTS","اطلب… وخليهم يتنافسوا","انشر احتياجك مرة واحدة، واستقبل عروض المكاتب في محافظتك وقارن بينها بسهولة.","⇄");if(token.isBlank()){Text("سجّل الدخول أولاً لاستخدام هذه الخدمة.",color=EM);return@Column};ExtraCard{Row(verticalAlignment=Alignment.CenterVertically){Text("محافظتك",color=EG,fontWeight=FontWeight.Bold);Spacer(Modifier.weight(1f));Text(governorate.ifBlank{"لم تحدد بعد"},color=Color.White,fontSize=12.sp)}}
  Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(5.dp)){if(role!="business"){ExtraTab("طلباتي",tab=="mine"){tab="mine"};ExtraTab("نشر طلب",tab=="create"){tab="create"}};if(role=="business"){ExtraTab("الطلبات المتاحة",tab=="available"){tab="available"};ExtraTab("عروضي",tab=="offers"){tab="offers"}};ExtraTab("الإشعارات",tab=="notifications"){tab="notifications"}}
  if(status.isNotBlank())Text(status,color=EG)
  when(tab){
   "create"->Column(Modifier.weight(1f).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(10.dp)){ExtraCard{Text("بيانات الطلب",color=EG,fontWeight=FontWeight.Bold,fontSize=16.sp);Text("حدد نوع العملية والعقار والمنطقة المطلوبة.",color=EM,fontSize=11.sp);Row(verticalAlignment=Alignment.CenterVertically){RadioButton(kind=="شراء",{kind="شراء"},colors=RadioButtonDefaults.colors(selectedColor=EG));Text("شراء",color=Color.White);RadioButton(kind=="استئجار",{kind="استئجار"},colors=RadioButtonDefaults.colors(selectedColor=EG));Text("استئجار",color=Color.White)};ExtraSelect("نوع العقار",propertyType,listOf("شقة","شقة سكنية","منزل","فيلا","محل تجاري","أرض سكنية","أرض زراعية","مكتب","مستودع")){propertyType=it};var govOpen by remember{mutableStateOf(false)};Box{OutlinedButton(onClick={govOpen=true},modifier=Modifier.fillMaxWidth()){Text(governorate.ifBlank{"اختر المحافظة"},color=EG)};DropdownMenu(govOpen,{govOpen=false}){EGOV.forEach{DropdownMenuItem(text={Text(it)},onClick={governorate=it;govOpen=false;prefs.edit().putString("governorate",it).apply()})}}};ExtraField("المنطقة أو الحي",areaName){areaName=it};ExtraField("المساحة م²",area){area=it};if(kind=="شراء"&&propertyType !in listOf("أرض زراعية","محل تجاري"))ExtraField("عدد الغرف",rooms){rooms=it};Text("الميزانية والتفاصيل",color=EG,fontWeight=FontWeight.Bold);ExtraField("الميزانية",budget){budget=it};ExtraSelect("العملة",currency,listOf("USD","SYP","TRY","EUR")){currency=it};ExtraField("تفاصيل إضافية",details,true){details=it}};ExtraButton(if(editingRequestId>0)"حفظ تعديل الطلب" else "نشر الطلب واستقبال العروض",!busy){val b=budget.toDoubleOrNull();if(governorate !in EGOV||b==null||b<=0)status="اختر المحافظة وأدخل ميزانية صحيحة." else{busy=true;scope.launch{status=runCatching{extraApi(if(editingRequestId>0)"/api/reverse-requests/"+editingRequestId else "/api/reverse-requests",if(editingRequestId>0)"PUT" else "POST",token,JSONObject().put("request_kind",kind).put("property_type",propertyType).put("governorate",governorate).put("city",governorate).put("area_name",areaName).put("area_m2",area.toDoubleOrNull()?:JSONObject.NULL).put("rooms_count",rooms.toIntOrNull()?:JSONObject.NULL).put("budget_max",b).put("currency",currency).put("details",details)).optString("message","تم حفظ الطلب")}.getOrElse{it.message?:"تعذر الحفظ"};busy=false;if(status.contains("تم")){editingRequestId=0;tab="mine"}}}}}
   "mine"->Column(Modifier.weight(1f).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){if(requests.isEmpty())Text("ما عندك طلبات منشورة حالياً.",color=EM);requests.forEach{q->ExtraCard{Text("طلب #"+q.optInt("id")+" · "+q.optString("request_kind")+" · "+q.optString("property_type"),color=EG,fontWeight=FontWeight.Bold);Text(q.optString("governorate")+" · "+q.optString("area_name")+" · الميزانية "+q.optString("budget_max")+" "+q.optString("currency"),color=EM);Text(q.optString("details"),color=Color.White);if(q.optString("status")=="open")OutlinedButton(onClick={editingRequestId=q.optInt("id");kind=q.optString("request_kind","شراء");propertyType=q.optString("property_type","شقة سكنية");governorate=q.optString("governorate",governorate);areaName=q.optString("area_name");area=q.optString("area_m2");rooms=q.optString("rooms_count","2");budget=q.optString("budget_max");currency=q.optString("currency","USD");details=q.optString("details");tab="create"},modifier=Modifier.fillMaxWidth()){Text("تعديل الطلب",color=EG)};val arr=q.optJSONArray("offers").extraObjects();Text("العروض المستلمة: "+arr.size,color=EG,fontWeight=FontWeight.Bold);arr.forEachIndexed{offerIndex,o->ExtraCard{Row(verticalAlignment=Alignment.CenterVertically){Text("عرض المكتب "+(offerIndex+1),color=EG,fontWeight=FontWeight.Bold);Spacer(Modifier.weight(1f));Text(if(o.optString("status")=="accepted")"مقبول" else if(o.optString("status")=="rejected")"مرفوض" else "بانتظارك",color=if(o.optString("status")=="accepted")Color(0xFF83C99A) else EM,fontSize=10.sp)};Text(o.optString("office_name"),color=Color.White,fontWeight=FontWeight.SemiBold);Text(o.optString("price")+" "+o.optString("currency"),color=EG,fontSize=18.sp,fontWeight=FontWeight.Bold);Text(o.optString("description"),color=EM);if(o.optString("status")=="pending"&&q.optString("status")=="open")ExtraButton("قبول هذا العرض"){scope.launch{status=runCatching{extraApi("/api/reverse-requests/"+q.optInt("id")+"/accept/"+o.optInt("id"),"POST",token,JSONObject()).optString("message","تم قبول العرض")}.getOrElse{it.message?:"تعذر القبول"};refresh()}}}};OutlinedButton(onClick={scope.launch{evaluation=runCatching{extraApi("/api/reverse-requests/"+q.optInt("id")+"/evaluate","POST",token,JSONObject()).optString("evaluation")}.getOrElse{it.message?:"تعذرت المفاضلة"}}},modifier=Modifier.fillMaxWidth()){Text("مفاضلة ذكية بين العروض",color=EG)};if(q.optString("status")=="open")OutlinedButton(onClick={scope.launch{status=runCatching{extraApi("/api/reverse-requests/"+q.optInt("id"),"DELETE",token).optString("message","تم حذف الطلب")}.getOrElse{it.message?:"تعذر الحذف"};refresh()}},modifier=Modifier.fillMaxWidth()){Text("حذف الطلب المفتوح",color=Color(0xFFE59B9B))}}};if(evaluation.isNotBlank())ExtraCard{Text("نتيجة المفاضلة",color=EG);Text(evaluation,color=Color.White)}}
   "available" -> Column(Modifier.weight(1f).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)) {
    if(requests.isEmpty()) Text("لا توجد طلبات مفتوحة في محافظتك حالياً.",color=EM)
    requests.forEach { q ->
     ExtraCard {
      Text("طلب #"+q.optInt("id")+" · "+q.optString("request_kind")+" · "+q.optString("property_type"),color=EG,fontWeight=FontWeight.Bold)
      Text("المحافظة: "+q.optString("governorate")+" · المنطقة: "+q.optString("area_name"),color=EM)
      Text("الميزانية: "+q.optString("budget_max")+" "+q.optString("currency")+" · المساحة: "+q.optString("area_m2")+" م²",color=EG,fontWeight=FontWeight.SemiBold)
      Text(q.optString("details"),color=EM)
      ExtraButton("قدّم عرضك ونافس المكاتب"){selectedId=q.optInt("id");offerPrice="";offerDetails=""}
     }
    }
    if(selectedId>0) {
     AlertDialog(
      onDismissRequest={selectedId=0},
      title={Text("تقديم عرض للمشتري")},
      text={Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
       ExtraField("السعر",offerPrice){offerPrice=it}
       ExtraField("العملة",offerCurrency){offerCurrency=it}
       ExtraField("تفاصيل العرض",offerDetails,true){offerDetails=it}
      }},
      confirmButton={
       TextButton(onClick={
        scope.launch {
         val p=offerPrice.toDoubleOrNull()
         if(p==null||p<=0||offerDetails.isBlank()) status="أدخل السعر والتفاصيل."
         else {
          status=runCatching {
           extraApi("/api/reverse-requests/"+selectedId+"/offers","POST",token,JSONObject().put("price",p).put("currency",offerCurrency).put("description",offerDetails)).optString("message","تم إرسال العرض")
          }.getOrElse{it.message?:"تعذر إرسال العرض"}
          selectedId=0
          refresh()
         }
        }
       }){Text("إرسال العرض",color=EG)}
      },
      dismissButton={TextButton(onClick={selectedId=0}){Text("إلغاء")}}
     )
    }
   }
   "offers"->Column(Modifier.weight(1f).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){if(offers.isEmpty())Text("لم تقدم عروضاً بعد.",color=EM);offers.forEach{o->ExtraCard{Text("عرض على طلب #"+o.optInt("id")+" · "+o.optString("property_type"),color=EG,fontWeight=FontWeight.Bold);Text("السعر: "+o.optString("price")+" "+o.optString("offer_currency")+" · "+o.optString("offer_status"),color=Color.White);Text(o.optString("offer_description"),color=EM);val c=o.optString("buyer_phone");if(c.isNotBlank())OutlinedButton(onClick={ctx.startActivity(Intent(Intent.ACTION_DIAL,Uri.parse("tel:"+c)))},modifier=Modifier.fillMaxWidth()){Text("اتصال بالمشتري: "+c,color=EG)}}}}
   "notifications"->Column(Modifier.weight(1f).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){if(notices.isEmpty())Text("لا توجد إشعارات حالياً.",color=EM);notices.forEach{n->ExtraCard{Text(n.optString("title"),color=EG,fontWeight=FontWeight.Bold);Text(n.optString("message"),color=Color.White);Text(n.optString("created_at"),color=EM,fontSize=11.sp);if(n.isNull("read_at"))TextButton(onClick={scope.launch{runCatching{extraApi("/api/notifications/"+n.optInt("id")+"/read","POST",token,JSONObject())};refresh()}}){Text("تحديد كمقروء",color=EG)}}}}
  }
  if(tab!="create")OutlinedButton(onClick={refresh()},modifier=Modifier.fillMaxWidth()){Text("تحديث القائمة",color=EG)}
 }
}

@Composable fun MarketScreenNative(){
 val ctx=LocalContext.current
 val prefs=ctx.getSharedPreferences("aqari_session",0)
 val token=prefs.getString("token","").orEmpty()
 val phone=prefs.getString("phone","").orEmpty()
 val role=prefs.getString("account_type","personal").orEmpty()
 var tab by remember{mutableStateOf("browse")}
 var listings by remember{mutableStateOf(listOf<JSONObject>())}
 var mine by remember{mutableStateOf(listOf<JSONObject>())}
 var query by remember{mutableStateOf("")}
 var selected by remember{mutableStateOf<JSONObject?>(null)}
 var title by remember{mutableStateOf("")}
 var editingId by remember{mutableIntStateOf(0)}
 var images by remember{mutableStateOf(listOf<String>())}
 val imagePicker=rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()){uris->images=uris.take(8).mapNotNull{encodeExtraImage(ctx,it)}}
 var propertyType by remember{mutableStateOf("شقة سكنية")}
 var listingType by remember{mutableStateOf("بيع")}
 var governorate by remember{mutableStateOf(prefs.getString("governorate","").orEmpty())}
 var city by remember{mutableStateOf("")}
 var address by remember{mutableStateOf("")}
 var area by remember{mutableStateOf("")}
 var floor by remember{mutableStateOf("")}
 var finishing by remember{mutableStateOf("")}
 var deed by remember{mutableStateOf("")}
 var price by remember{mutableStateOf("")}
 var currency by remember{mutableStateOf("USD")}
 var description by remember{mutableStateOf("")}
 var contact by remember{mutableStateOf(phone)}
 var status by remember{mutableStateOf("")}
 var busy by remember{mutableStateOf(false)}
 val scope=rememberCoroutineScope()
 fun load(){
  busy=true
  scope.launch{
   runCatching{extraApi("/api/market/properties?q="+URLEncoder.encode(query,"UTF-8"))}
    .onSuccess{listings=it.optJSONArray("properties").extraObjects();if(listings.isEmpty())status="لا توجد عقارات منشورة حالياً." else status=""}
    .onFailure{status=it.message?:"تعذر تحميل العقارات"}
   if(tab=="mine"&&token.isNotBlank()){
    runCatching{extraApi("/api/market/my-properties",token=token)}
     .onSuccess{mine=it.optJSONArray("properties").extraObjects()}
     .onFailure{status=it.message?:"تعذر تحميل إعلاناتك"}
   }
   busy=false
  }
 }
 fun contactWhatsApp(property:JSONObject){
  scope.launch{
   status="جارٍ جلب رقم التواصل…"
   runCatching{extraApi("/api/market/properties/"+property.optInt("id")+"/contact","POST",body=JSONObject())}
    .onSuccess{result->
     val raw=result.optString("whatsapp").ifBlank{result.optString("phone")}
     val digits=raw.filter{it.isDigit()}.let{if(it.startsWith("00"))it.drop(2) else if(it.startsWith("0"))"963"+it.drop(1) else it}
     if(digits.isBlank())status="رقم واتساب غير متاح لهذا الإعلان."
     else{
      val message="مرحباً، تواصلت معكم بخصوص إعلان: "+property.optString("title")
      val url="https://wa.me/"+digits+"?text="+URLEncoder.encode(message,"UTF-8")
      runCatching{ctx.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(url)));status=""}
       .onFailure{status="تعذر فتح واتساب: "+(it.message?:"")}
     }
    }.onFailure{status=it.message?:"تعذر جلب رقم التواصل"}
  }
 }
 LaunchedEffect(tab){if(tab!="create")load()}
 Column(Modifier.fillMaxSize().padding(vertical=10.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
  ExtraHero("AQARI AI MARKET","السوق العقاري","تصفح العقارات المنشورة، افتح التفاصيل والصور، وتواصل مباشرة مع صاحب الإعلان عبر واتساب.","⌂")
  Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)){
   ExtraTab("العقارات المنشورة",tab=="browse"){tab="browse"}
   if(role=="business"&&token.isNotBlank()){
    ExtraTab("إعلاناتي",tab=="mine"){tab="mine"}
    ExtraTab("إضافة عقار",tab=="create"){tab="create"}
   }
  }
  if(status.isNotBlank())Text(status,color=if(status.startsWith("تعذر"))Color(0xFFFF8A80) else EG,fontSize=12.sp)
  when(tab){
   "create"->Column(Modifier.weight(1f).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(10.dp)){
    ExtraCard{
     Text("بيانات العقار والإعلان",color=EG,fontWeight=FontWeight.Bold,fontSize=16.sp)
     Text("املأ المعلومات الأساسية وأرفق صوراً واضحة للعقار.",color=EM,fontSize=11.sp)
     ExtraField("عنوان الإعلان",title){title=it}
     ExtraSelect("نوع العقار",propertyType,listOf("شقة","شقة سكنية","منزل","فيلا","محل تجاري","أرض سكنية","أرض زراعية","مكتب","مستودع")){propertyType=it}
     ExtraSelect("نوع العرض",listingType,listOf("بيع","إيجار")){listingType=it}
     ExtraSelect("المحافظة",governorate,EGOV){governorate=it}
     ExtraField("المدينة / المنطقة",city){city=it}
     ExtraField("العنوان التفصيلي",address){address=it}
     ExtraField("المساحة م²",area){area=it}
     ExtraField("الطابق",floor){floor=it}
     ExtraSelect("الإكساء",finishing,listOf("سوبر ديلوكس","ديلوكس","جيد جداً","جيد","على العظم","غير محدد")){finishing=it}
     ExtraSelect("نوع السند",deed,listOf("طابو أخضر","طابو زراعي","حكم محكمة","كاتب عدل","جمعية سكنية","غير محدد")){deed=it}
     ExtraField("السعر",price){price=it}
     ExtraSelect("العملة",currency,listOf("USD","SYP","TRY","EUR")){currency=it}
     ExtraField("رقم التواصل",contact){contact=it}
     ExtraField("الوصف",description,true){description=it}
     OutlinedButton(onClick={imagePicker.launch("image/*")},modifier=Modifier.fillMaxWidth()){Text("اختيار صور العقار (حتى 8)",color=EG)}
     Text("الصور المحددة: "+images.size+" من 8",color=EM,fontSize=12.sp)
    }
    ExtraButton(if(editingId>0)"حفظ تعديلات الإعلان" else "إرسال الإعلان للفحص الذكي",!busy){
     val p=price.toDoubleOrNull()
     if(title.isBlank()||p==null||p<=0||contact.isBlank())status="العنوان والسعر ورقم التواصل مطلوبة."
     else{
      busy=true
      scope.launch{
       status=runCatching{
        extraApi(if(editingId>0)"/api/market/properties/"+editingId else "/api/market/properties",if(editingId>0)"PUT" else "POST",token,
         JSONObject().put("title",title).put("property_type",propertyType).put("listing_type",listingType).put("governorate",governorate).put("city",city).put("address",address).put("area_m2",area.toDoubleOrNull()?:JSONObject.NULL).put("floor",floor).put("finishing",finishing).put("deed_type",deed).put("price",p).put("currency",currency).put("description",description).put("contact_phone",contact).put("whatsapp",contact).put("images",JSONArray(images))
        ).optString("message","تم استلام الإعلان")
       }.getOrElse{it.message?:"تعذر إرسال الإعلان"}
       busy=false
       if(status.contains("تم")){editingId=0;tab="mine"}
      }
     }
    }
   }
   "mine"->Column(Modifier.weight(1f).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
    if(mine.isEmpty())Text("لا توجد إعلانات ضمن حسابك.",color=EM)
    mine.forEach{p->
     ExtraCard{
      Text(p.optString("title"),color=EG,fontWeight=FontWeight.Bold)
      Text("الحالة: "+p.optString("status")+" · "+p.optString("price")+" "+p.optString("currency"),color=EM)
      Text(p.optString("description"),color=Color.White)
      OutlinedButton(onClick={
       editingId=p.optInt("id");title=p.optString("title");propertyType=p.optString("property_type","شقة");listingType=p.optString("listing_type","بيع")
       governorate=p.optString("governorate",governorate);city=p.optString("city");address=p.optString("address");area=p.optString("area_m2")
       floor=p.optString("floor");finishing=p.optString("finishing");deed=p.optString("deed_type");price=p.optString("price");currency=p.optString("currency","USD")
       description=p.optString("description");contact=p.optString("contact_phone",phone)
       images=p.optJSONArray("images").let{arr->if(arr==null)emptyList() else (0 until arr.length()).map{arr.optString(it)}}
       tab="create"
      },modifier=Modifier.fillMaxWidth()){Text("تعديل الإعلان",color=EG)}
      OutlinedButton(onClick={scope.launch{status=runCatching{extraApi("/api/market/properties/"+p.optInt("id"),"DELETE",token).optString("message","تم حذف الإعلان")}.getOrElse{it.message?:"تعذر الحذف"};load()}},modifier=Modifier.fillMaxWidth()){Text("حذف الإعلان",color=Color(0xFFE59B9B))}
     }
    }
   }
   else->Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(8.dp)){
    ExtraCard{
     Text("ابحث عن عقار",color=EG,fontWeight=FontWeight.Bold)
     Row(horizontalArrangement=Arrangement.spacedBy(6.dp),verticalAlignment=Alignment.CenterVertically){
      OutlinedTextField(query,{query=it},modifier=Modifier.weight(1f),label={Text("المنطقة أو العنوان")},singleLine=true)
      Button(onClick={load()},colors=ButtonDefaults.buttonColors(containerColor=EG)){Text("بحث",color=Color.Black)}
     }
     Text("العقارات المتاحة: "+listings.size,color=EM,fontSize=11.sp)
    }
    if(busy&&listings.isEmpty())Text("جارٍ تحميل العقارات…",color=EM)
    if(listings.isEmpty()&&!busy)Text("لا توجد عقارات منشورة مطابقة حالياً.",color=EM)
    LazyColumn(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(9.dp)){
     items(listings){p->
      val photos=p.optJSONArray("images")
      val firstPhoto=if(photos!=null&&photos.length()>0)photos.optString(0) else ""
      ExtraCard{
       if(firstPhoto.isNotBlank()){
        val bitmap=remember(firstPhoto){runCatching{val raw=firstPhoto.substringAfter("base64,",firstPhoto);val bytes=Base64.decode(raw,Base64.DEFAULT);BitmapFactory.decodeByteArray(bytes,0,bytes.size)}.getOrNull()}
        if(bitmap!=null)Image(bitmap=bitmap.asImageBitmap(),contentDescription="صورة العقار",modifier=Modifier.fillMaxWidth().height(185.dp),contentScale=androidx.compose.ui.layout.ContentScale.Crop)
       }else{
        Box(Modifier.fillMaxWidth().height(92.dp).background(Color(0xFF24211B),RoundedCornerShape(12.dp)),contentAlignment=Alignment.Center){Text("لا توجد صور مرفقة",color=EM,fontSize=12.sp)}
       }
       Row(verticalAlignment=Alignment.CenterVertically){
        Text(p.optString("property_type","عقار"),color=EG,fontWeight=FontWeight.Bold,fontSize=11.sp)
        Spacer(Modifier.weight(1f))
        Text(p.optString("listing_type","عرض"),color=Color(0xFF83C99A),fontSize=10.sp)
       }
       Text(p.optString("title","عقار للبيع"),color=Color.White,fontWeight=FontWeight.Bold,fontSize=17.sp)
       Text(p.optString("governorate")+" · "+p.optString("city"),color=EM,fontSize=12.sp)
       Text(p.optString("price")+" "+p.optString("currency"),color=EG,fontSize=20.sp,fontWeight=FontWeight.Bold)
       Text("المساحة: "+p.optString("area_m2","غير محددة")+" م²",color=Color.White,fontSize=12.sp)
       Row(horizontalArrangement=Arrangement.spacedBy(8.dp),modifier=Modifier.fillMaxWidth()){
        OutlinedButton(onClick={selected=p},modifier=Modifier.weight(1f)){Text("عرض التفاصيل والصور",color=EG)}
        Button(onClick={contactWhatsApp(p)},modifier=Modifier.weight(1f),colors=ButtonDefaults.buttonColors(containerColor=Color(0xFF168B55))){Text("واتساب",color=Color.White)}
       }
      }
     }
    }
   }
  }
 }
 if(selected!=null){
  val p=selected!!
  AlertDialog(
   onDismissRequest={selected=null},
   containerColor=Panel,
   title={Text(p.optString("title","تفاصيل العقار"),color=EG,fontWeight=FontWeight.Bold)},
   text={
    Column(Modifier.heightIn(max=470.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
     Text(p.optString("listing_type")+" · "+p.optString("property_type"),color=EG)
     Text(p.optString("price")+" "+p.optString("currency"),color=Color.White,fontSize=20.sp,fontWeight=FontWeight.Bold)
     Text("الموقع: "+p.optString("governorate")+" · "+p.optString("city")+" · "+p.optString("address"),color=EM)
     Text("المساحة: "+p.optString("area_m2")+" م² · الطابق: "+p.optString("floor"),color=EM)
     Text("الإكساء: "+p.optString("finishing")+" · السند: "+p.optString("deed_type"),color=EM)
     if(p.optString("description").isNotBlank())Text(p.optString("description"),color=Color.White)
     val arr=p.optJSONArray("images")
     if(arr!=null)for(i in 0 until arr.length()){
      val encoded=arr.optString(i)
      val bmp=remember(encoded){runCatching{val raw=encoded.substringAfter("base64,",encoded);val bytes=Base64.decode(raw,Base64.DEFAULT);BitmapFactory.decodeByteArray(bytes,0,bytes.size)}.getOrNull()}
      if(bmp!=null)Image(bitmap=bmp.asImageBitmap(),contentDescription="صورة العقار "+(i+1),modifier=Modifier.fillMaxWidth().height(190.dp),contentScale=androidx.compose.ui.layout.ContentScale.Crop)
     }
    }
   },
   confirmButton={Button(onClick={contactWhatsApp(p)},colors=ButtonDefaults.buttonColors(containerColor=Color(0xFF168B55))){Text("تواصل عبر واتساب",color=Color.White)}},
   dismissButton={TextButton(onClick={selected=null}){Text("إغلاق",color=EG)}}
  )
 }
}
