package sy.aqari.ai.v2

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.text.DateFormat
import java.util.Date

@Composable
fun NotificationsScreenNative(){
 val ctx=LocalContext.current
 val prefs=remember{ctx.getSharedPreferences("aqari_session",0)}
 val token=prefs.getString("token","").orEmpty()
 val scope=rememberCoroutineScope()
 var rows by remember{mutableStateOf(listOf<JSONObject>())}
 var message by remember{mutableStateOf("جارٍ تحميل الإشعارات…")}
 var unread by remember{mutableIntStateOf(0)}
 suspend fun refresh(){
  if(token.isBlank()){rows=emptyList();message="سجّل الدخول لعرض إشعارات حسابك.";return}
  val data=apiGetAuth("/api/notifications",token)
  rows=data.optJSONArray("notifications").toObjects()
  unread=rows.count{it.isNull("read_at")}
  message=if(rows.isEmpty())"لا توجد إشعارات حالياً." else ""
 }
 LaunchedEffect(token){runCatching{refresh()}.onFailure{message=it.message?: "تعذر تحميل الإشعارات"}}
 Column(Modifier.fillMaxSize().padding(vertical=12.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
  Text("مركز الإشعارات",color=Gold,fontSize=22.sp,fontWeight=androidx.compose.ui.text.font.FontWeight.Bold)
  Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
   Text("غير مقروء: $unread",color=Muted,fontSize=12.sp)
   TextButton(onClick={scope.launch{runCatching{apiPostAuth("/api/notifications/read-all",JSONObject(),token);refresh()}.onFailure{message=it.message?:"تعذر تحديث الإشعارات"}}}){Text("تحديد الكل كمقروء",color=Gold)}
  }
  if(message.isNotBlank())Text(message,color=Muted)
  LazyColumn(verticalArrangement=Arrangement.spacedBy(9.dp)){
   items(rows,key={it.optLong("id")}){n->
    Card(colors=CardDefaults.cardColors(containerColor=Panel),modifier=Modifier.fillMaxWidth()){
     Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(7.dp)){
      Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){Text(n.optString("title"),color=Gold,fontWeight=androidx.compose.ui.text.font.FontWeight.Bold);Text(if(n.isNull("read_at"))"جديد" else "مقروء",color=Muted,fontSize=11.sp)}
      Text(n.optString("message"),color=Color.White)
      Text(runCatching{DateFormat.getDateTimeInstance().format(Date(java.time.Instant.parse(n.optString("created_at")).toEpochMilli()))}.getOrDefault(n.optString("created_at")),color=Muted,fontSize=10.sp)
      if(n.isNull("read_at"))TextButton(onClick={scope.launch{runCatching{apiPostAuth("/api/notifications/"+n.optLong("id")+"/read",JSONObject(),token);refresh()}.onFailure{message=it.message?: "تعذر تحديث الإشعار"}}}){Text("تحديد كمقروء",color=Gold)}
     }
    }
   }
  }
 }
}
