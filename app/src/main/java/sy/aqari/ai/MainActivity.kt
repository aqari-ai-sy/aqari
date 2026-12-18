package sy.aqari.ai

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.core.view.WindowCompat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import android.content.Intent
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import sy.aqari.ai.data.PushNotifications
import sy.aqari.ai.ui.AqariApp
import sy.aqari.ai.ui.theme.AqariGold
import sy.aqari.ai.ui.theme.AqariTheme

class MainActivity : ComponentActivity() {
    private var notificationNavigationRequest by mutableIntStateOf(0)
    private var notificationRequestId by mutableLongStateOf(0L)
    private var notificationOfferId by mutableLongStateOf(0L)
    private var notificationType by mutableStateOf("")

    private fun consumeNotificationIntent(source: Intent?) {
        val incomingType = source?.getStringExtra("notification_type").orEmpty()
        val hasCompetitionTarget = incomingType.startsWith("reverse_") &&
            (source?.hasExtra("notification_request_id") == true || source?.hasExtra("notification_offer_id") == true)
        if (source == null || (!source.getBooleanExtra("open_notifications", false) && !hasCompetitionTarget)) return
        notificationNavigationRequest += 1
        notificationRequestId = source.getStringExtra("notification_request_id")?.toLongOrNull()
            ?: source.getLongExtra("notification_request_id", 0L)
        notificationOfferId = source.getStringExtra("notification_offer_id")?.toLongOrNull()
            ?: source.getLongExtra("notification_offer_id", 0L)
        notificationType = source.getStringExtra("notification_type").orEmpty()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = android.graphics.Color.TRANSPARENT
        window.navigationBarColor = android.graphics.Color.TRANSPARENT
        consumeNotificationIntent(intent)
        PushNotifications.createChannel(this)
        setContent {
            AqariTheme {
                var showSplash by remember { mutableStateOf(true) }
                val permissionLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.RequestPermission()
                ) { granted ->
                    if (granted) PushNotifications.register(this@MainActivity)
                }
                LaunchedEffect(Unit) {
                    delay(1800)
                    showSplash = false
                }
                LaunchedEffect(showSplash) {
                    if (!showSplash) {
                        if (Build.VERSION.SDK_INT >= 33 &&
                            ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                        ) {
                            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            PushNotifications.register(this@MainActivity)
                        }
                    }
                }
                if (showSplash) {
                    Box(Modifier.fillMaxSize()) {
                        AqariSplashScreen()
                    }
                } else {
                    Surface(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing), color = MaterialTheme.colorScheme.background) {
                        AqariApp(notificationNavigationRequest, notificationRequestId, notificationOfferId, notificationType)
                    }
                }
            }
        }
    }
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        consumeNotificationIntent(intent)
    }
}

@androidx.compose.runtime.Composable
private fun AqariSplashScreen() {
    val pulse = rememberInfiniteTransition(label = "aqari-splash")
    val scale by pulse.animateFloat(
        initialValue = 0.97f, targetValue = 1.03f,
        animationSpec = infiniteRepeatable(tween(1300), RepeatMode.Reverse),
        label = "logo-pulse"
    )
    Box(Modifier.fillMaxSize()) {
        Image(
            painter = painterResource(id = R.drawable.aqari_splash),
            contentDescription = "خلفية شاشة افتتاحية عقاري AI",
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop
        )
        Box(Modifier.fillMaxSize().background(Color(0x33060910)))
        Column(
            modifier = Modifier.align(Alignment.Center).padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.aqari_logo),
                contentDescription = "شعار عقاري AI",
                modifier = Modifier.size(176.dp).scale(scale),
                contentScale = ContentScale.Fit
            )
            Text("عقاري AI", color = AqariGold, fontSize = 30.sp, fontWeight = FontWeight.Black)
            Text("المستشار العقاري الذكي", color = Color(0xFFE2E4E7), fontSize = 14.sp)
            Text("الإصدار ${BuildConfig.VERSION_NAME}", color = Color(0xFFB7C0C8), fontSize = 12.sp, modifier = Modifier.padding(top = 14.dp))
            androidx.compose.material3.LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth(0.46f).padding(top = 7.dp),
                color = AqariGold,
                trackColor = Color(0xFF26343C)
            )
        }
    }
}
