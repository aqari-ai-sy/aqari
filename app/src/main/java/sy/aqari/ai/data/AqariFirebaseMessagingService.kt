package sy.aqari.ai.data

import android.app.PendingIntent
import android.content.Intent
import android.Manifest
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import sy.aqari.ai.MainActivity
import sy.aqari.ai.R
import kotlinx.coroutines.launch

class AqariFirebaseMessagingService : FirebaseMessagingService() {
    override fun onNewToken(token: String) {
        super.onNewToken(token)
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
            if (AqariApi.hasSession(applicationContext)) AqariApi.registerDeviceToken(applicationContext, token)
            else AqariApi.registerGuestDeviceToken(applicationContext, token)
        }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        PushNotifications.createChannel(this)
        val title = message.notification?.title ?: message.data["title"] ?: "عقاري AI"
        val body = message.notification?.body ?: message.data["message"] ?: "لديك إشعار جديد"
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra("open_notifications", true)
            message.data["notification_id"]?.let { putExtra("notification_id", it) }
            message.data["type"]?.let { putExtra("notification_type", it) }
            message.data["related_id"]?.let { putExtra("notification_request_id", it) }
            message.data["related_offer_id"]?.let { putExtra("notification_offer_id", it) }
            message.data["target_page"]?.let { putExtra("notification_target_page", it) }
        }
        val pendingRequestCode = message.data["notification_id"]?.toLongOrNull()
            ?.rem(Int.MAX_VALUE.toLong())?.toInt() ?: System.currentTimeMillis().toInt()
        val pending = PendingIntent.getActivity(
            this, pendingRequestCode, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(this, PushNotifications.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setLargeIcon(BitmapFactory.decodeResource(resources, R.drawable.aqari_logo))
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(pending)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        NotificationManagerCompat.from(this).notify((System.currentTimeMillis() % Int.MAX_VALUE).toInt(), notification)
    }
}
