package sy.aqari.admin.v2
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

private val Gold=Color(0xFFD7AD62); private val Bg=Color(0xFF0B0C0E); private val Panel=Color(0xFF171A1E)
private val sections=listOf("لوحة التحكم","الإعلانات","دليل المكاتب","الشريط المتحرك","الإحالات","الإشعارات","المستخدمون","الحسابات التجارية","أكواد التفعيل","السوق العقاري","العقارات المنجزة","الطلبات والعروض","النوافذ المنبثقة","التحكم بالخدمات","المؤثرات","الشكاوى","الإحصائيات","الصيانة","سجل العمليات","الإصدارات والتحديثات")
class MainActivity:ComponentActivity(){override fun onCreate(savedInstanceState:Bundle?){super.onCreate(savedInstanceState);window.statusBarColor=android.graphics.Color.rgb(11,12,14);window.navigationBarColor=android.graphics.Color.rgb(11,12,14);setContent{AdminRoot()}}}
@Composable private fun AdminRoot(){
 var selected by remember { mutableStateOf("لوحة التحكم") };var drawer by remember{mutableStateOf(false)}
 MaterialTheme(colorScheme=darkColorScheme(primary=Gold,background=Bg,surface=Panel)){Row(Modifier.fillMaxSize().background(Bg)){
  if(drawer) Column(Modifier.width(286.dp).fillMaxHeight().background(Panel).padding(12.dp)){Text("عقاري AI | الإدارة",color=Gold,fontSize=21.sp,fontWeight=FontWeight.Bold);Spacer(Modifier.height(18.dp));LazyColumn{items(sections){s->TextButton(onClick={selected=s;drawer=false},modifier=Modifier.fillMaxWidth(),colors=ButtonDefaults.textButtonColors(contentColor=if(selected==s)Gold else Color.White)){Text(s,Modifier.fillMaxWidth())}}}}
  Column(Modifier.weight(1f).fillMaxHeight()){
   Row(Modifier.fillMaxWidth().background(Panel).padding(14.dp),verticalAlignment=Alignment.CenterVertically){IconButton(onClick={drawer=!drawer}){Icon(Icons.Default.Menu,null,tint=Gold)};Text(selected,Modifier.weight(1f),color=Gold,fontSize=18.sp,fontWeight=FontWeight.Bold);Text("2.0.0",color=Color.Gray,fontSize=11.sp)}
   key(selected){AdminSection(selected)}
  }
 }}
}
@Composable private fun AdminSection(title:String){
 var token by remember{mutableStateOf("")};var status by remember{mutableStateOf("سجّل الدخول للوصول إلى أدوات الإدارة.")};var busy by remember{mutableStateOf(false)}
 Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp),verticalArrangement=Arrangement.spacedBy(14.dp)){
  Card(colors=CardDefaults.cardColors(containerColor=Panel),shape=RoundedCornerShape(20.dp)){Column(Modifier.padding(20.dp)){Text("لوحة الإدارة",color=Gold,fontSize=12.sp);Text(title,color=Color.White,fontSize=23.sp,fontWeight=FontWeight.Bold);Text("إدارة منصة عقاري AI",color=Color.LightGray,fontSize=12.sp)}}
  if(title=="لوحة التحكم"){Text("الأقسام الإدارية",color=Gold,fontSize=17.sp);sections.drop(1).forEach{Text("•  $it",color=Color.White,fontSize=14.sp)}}
  else {Text(status,color=Color.LightGray);OutlinedTextField(token,{token=it},Modifier.fillMaxWidth(),label={Text("رمز جلسة الإدارة")},singleLine=true);Button(enabled=token.isNotBlank()&&!busy,onClick={status="تم إدخال الرمز. يلزم ربط طلبات القسم بالـ API والتحقق من الصلاحيات.";busy=false}){Text("فتح القسم")}}
 }
}