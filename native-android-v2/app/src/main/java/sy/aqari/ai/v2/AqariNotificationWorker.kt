package sy.aqari.ai.v2

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class AqariNotificationWorker(context:Context,params:WorkerParameters):CoroutineWorker(context,params){
 override suspend fun doWork():Result=withContext(Dispatchers.IO){
  try{
   val session=applicationContext.getSharedPreferences("aqari_session",0)
   val token=session.getString("token","").orEmpty()
   if(token.isBlank())return@withContext Result.success()
   val req=Request.Builder().url("https://aqari-backend-b6sk.onrender.com/api/notifications").header("Authorization","Bearer $token").get().build()
   val response=OkHttpClient().newCall(req).execute()
   val text=response.body?.string().orEmpty()
   if(!response.isSuccessful)return@withContext Result.retry()
   val rows=JSONObject(text).optJSONArray("notifications")
   val prefs=applicationContext.getSharedPreferences("aqari_notifications",0)
   var last=prefs.getLong("last_notification_id",0L)
   val initialized=prefs.getBoolean("initialized",false)
   var newest=last
   if(rows!=null)for(i in 0 until rows.length()){
    val item=rows.optJSONObject(i)?:continue
    val id=item.optLong("id")
    if(id>newest)newest=id
    if(initialized&&id>last){
     val intent=Intent(applicationContext,MainActivity::class.java).apply{flags=Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP}
     val pending=PendingIntent.getActivity(applicationContext,id.toInt(),intent,PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
     val large=runCatching{BitmapFactory.decodeResource(applicationContext.resources,R.drawable.ic_launcher)}.getOrNull()
     val notification=NotificationCompat.Builder(applicationContext,CHANNEL_ID)
      .setSmallIcon(R.drawable.ic_notification)
      .setLargeIcon(large)
      .setContentTitle(item.optString("title","إشعار من عقاري AI"))
      .setContentText(item.optString("message"))
      .setStyle(NotificationCompat.BigTextStyle().bigText(item.optString("message")))
      .setContentIntent(pending).setAutoCancel(true)
      .setPriority(NotificationCompat.PRIORITY_DEFAULT).build()
     if(Build.VERSION.SDK_INT<33||ContextCompat.checkSelfPermission(applicationContext,android.Manifest.permission.POST_NOTIFICATIONS)==android.content.pm.PackageManager.PERMISSION_GRANTED)
      NotificationManagerCompat.from(applicationContext).notify(id.toInt(),notification)
    }
   }
   prefs.edit().putLong("last_notification_id",newest).putBoolean("initialized",true).apply()
   Result.success()
  }catch(_:Exception){Result.retry()}
 }
 companion object{
  const val CHANNEL_ID="aqari_updates"
  fun ensureChannel(context:Context){
   if(Build.VERSION.SDK_INT>=26){
    val manager=context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    manager.createNotificationChannel(NotificationChannel(CHANNEL_ID,"إشعارات عقاري AI",NotificationManager.IMPORTANCE_DEFAULT).apply{description="تنبيهات ورسائل حسابك من عقاري AI"})
   }
  }
  fun schedule(context:Context){
   val immediate=OneTimeWorkRequestBuilder<AqariNotificationWorker>().build()
   WorkManager.getInstance(context).enqueueUniqueWork("aqari_notification_initial_sync",ExistingWorkPolicy.KEEP,immediate)
   val periodic=PeriodicWorkRequestBuilder<AqariNotificationWorker>(15,TimeUnit.MINUTES).build()
   WorkManager.getInstance(context).enqueueUniquePeriodicWork("aqari_notification_sync",ExistingPeriodicWorkPolicy.KEEP,periodic)
  }
 }
}
