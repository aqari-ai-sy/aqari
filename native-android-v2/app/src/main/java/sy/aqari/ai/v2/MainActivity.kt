package sy.aqari.ai.v2
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.Dialog
import kotlinx.coroutines.*
import okhttp3.*
import java.util.concurrent.TimeUnit

private val Gold=Color(0xFFD7AD62); private val Bg=Color(0xFF0B0C0E); private val Panel=Color(0xFF171A1E)
private const val API="https://aqari-backend-b6sk.onrender.com"
private data class Feature(val title:String,val group:String)
private val features=listOf(
 Feature("الرئيسية","عام"),Feature("المستشار العقاري الذكي","المستشار"),Feature("المكالمة الصوتية مع المستشار","المستشار"),
 Feature("دليل المكاتب","السوق والخدمات"),Feature("السوق العقاري","السوق والخدمات"),Feature("إضافة عقار","السوق والخدمات"),Feature("طلباتي وعروضي","السوق والخدمات"),
 Feature("بطاقة العقار","الأدوات"),Feature("مقارنة العقود والبنود","الأدوات"),Feature("حاسبة التكاليف","الأدوات"),Feature("حاسبة الإكساء","الأدوات"),Feature("حاسبة الأسهم","الأدوات"),Feature("قائمة الفحص","الأدوات"),Feature("كاتب الإعلانات","الأدوات"),Feature("مسودات العقود","الأدوات"),Feature("سعر الصرف","الأدوات"),
 Feature("الملف الشخصي","الحساب"),Feature("الإشعارات","الحساب"),Feature("تواصل معنا","الحساب"),Feature("الخصوصية وشروط الاستخدام","الحساب")
)
class MainActivity:ComponentActivity(){ override fun onCreate(savedInstanceState:Bundle?){super.onCreate(savedInstanceState);window.statusBarColor=android.graphics.Color.rgb(11,12,14);window.navigationBarColor=android.graphics.Color.rgb(11,12,14);setContent{ AqariRoot() } } }
@Composable private fun AqariRoot(){
 var selected by remember { mutableStateOf("الرئيسية") }; var drawer by remember { mutableStateOf(false) }; var query by remember { mutableStateOf("") }
 MaterialTheme(colorScheme=darkColorScheme(primary=Gold,background=Bg,surface=Panel)){ Row(Modifier.fillMaxSize().background(Bg)) {
  if(drawer){ Column(Modifier.width(292.dp).fillMaxHeight().background(Panel).padding(14.dp)) {
   Text("عقاري AI",color=Gold,fontSize=23.sp,fontWeight=FontWeight.Bold);Text("المستشار العقاري الذكي",color=Color.LightGray,fontSize=12.sp)
   Spacer(Modifier.height(18.dp)); OutlinedTextField(query,{query=it},Modifier.fillMaxWidth(),placeholder={Text("ابحث عن قسم")},singleLine=true)
   LazyColumn { features.filter{it.title.contains(query,true)}.forEach { f-> item { TextButtonRow(f.title,selected==f.title){selected=f.title;drawer=false;query=""} } } }
  } }
  Column(Modifier.weight(1f).fillMaxHeight()){
   Row(Modifier.fillMaxWidth().background(Panel).padding(16.dp),verticalAlignment=Alignment.CenterVertically){ IconButton(onClick={drawer=!drawer}){Icon(Icons.Default.Menu,null,tint=Gold)};Text(selected,Modifier.weight(1f),color=Gold,fontWeight=FontWeight.Bold,fontSize=18.sp);Text("2.0.0",color=Color.Gray,fontSize=11.sp) }
   key(selected){ FeatureScreen(selected) }
  }
 } }
}
@Composable private fun TextButtonRow(title:String,active:Boolean,onClick:()->Unit){TextButton(onClick=onClick,modifier=Modifier.fillMaxWidth(),colors=ButtonDefaults.textButtonColors(contentColor=if(active)Gold else Color.White)){Text(title,Modifier.fillMaxWidth())}}
@Composable private fun FeatureScreen(title:String){
 var input by remember { mutableStateOf("") }; var output by remember { mutableStateOf("") }; var busy by remember { mutableStateOf(false) }
 Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp),verticalArrangement=Arrangement.spacedBy(14.dp)){
  Card(colors=CardDefaults.cardColors(containerColor=Panel),shape=RoundedCornerShape(22.dp)){Column(Modifier.padding(20.dp)){Text("عقاري AI",color=Gold,fontSize=12.sp);Text(title,color=Color.White,fontSize=24.sp,fontWeight=FontWeight.Bold);Text("خدمات عقارية سورية ضمن تطبيق أصلي بواجهة عربية.",color=Color.LightGray,fontSize=13.sp)}} 
  when(title){
   "الرئيسية"->{Text("أهلاً بك في عقاري AI",color=Color.White,fontSize=20.sp);Text("منصتك العقارية الذكية للاستشارات والخدمات.",color=Color.LightGray)}
   "المستشار العقاري الذكي"->{OutlinedTextField(input,{input=it},Modifier.fillMaxWidth(),label={Text("اكتب سؤالك العقاري")});Button(enabled=input.isNotBlank()&&!busy,onClick={busy=true;output="سيتم ربط المحادثة بخدمة المستشار بعد إكمال طبقة الخدمات.";busy=false}){Text("إرسال السؤال")}}
   "المكالمة الصوتية مع المستشار"->{Text("واجهة المكالمة الصوتية الأصلية",color=Color.White);Button(onClick={output="تتطلب جلسة الصوت الحية ومفتاح الخادم."}){Text("بدء المكالمة")}}
   "إضافة عقار","كاتب الإعلانات","مسودات العقود","تواصل معنا"->{OutlinedTextField(input,{input=it},Modifier.fillMaxWidth(),label={Text("التفاصيل")},minLines=4);Button(onClick={output="تم تجهيز النموذج؛ ربط الإرسال بالخدمة المختصة قيد الاستكمال."}){Text("متابعة")}}
   else->{Text("الخدمة: $title",color=Color.White,fontSize=17.sp);Text("سيتم عرض بيانات هذه الخدمة من خادم عقاري AI بعد ربط مسارها واختبارها.",color=Color.LightGray)}
  }
  if(output.isNotBlank()) Text(output,color=Gold)
 }
}