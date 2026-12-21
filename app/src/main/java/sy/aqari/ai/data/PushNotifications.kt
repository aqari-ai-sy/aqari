package sy.aqari.ai.data

import android.app.NotificationChannel
import android.app.NotificationManager
import android.Manifest
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import android.content.Context
import android.os.Build
import com.google.firebase.FirebaseApp
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

object PushNotifications {
    const val CHANNEL_ID = "aqari_general"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun createChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID, "إشعارات عقاري AI", NotificationManager.IMPORTANCE_DEFAULT
            ).apply { description = "تنبيهات الطلبات والعقارات وتحديثات الحساب" }
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    fun register(context: Context) {
        // Never register a push endpoint unless Android notification permission is granted.
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        // Firebase needs the project's google-services.json; absence is handled without crashing the app.
        if (FirebaseApp.getApps(context).isEmpty()) return
        runCatching {
            FirebaseMessaging.getInstance().token.addOnSuccessListener { token ->
                if (token.isNotBlank()) {
                    scope.launch {
                        val appContext = context.applicationContext
                        if (AqariApi.hasSession(appContext)) AqariApi.registerDeviceToken(appContext, token)
                        else AqariApi.registerGuestDeviceToken(appContext, token)
                    }
                }
            }
        }
    }
}
