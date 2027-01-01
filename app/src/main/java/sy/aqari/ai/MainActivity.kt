package sy.aqari.ai

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.graphics.Color as AndroidColor
import android.graphics.drawable.ColorDrawable
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.graphics.Brush
import coil.compose.AsyncImage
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
    private var notificationTargetPage by mutableStateOf("")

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
        notificationTargetPage = source.getStringExtra("notification_target_page").orEmpty()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.setBackgroundDrawable(ColorDrawable(AndroidColor.rgb(8, 10, 13)))
        window.statusBarColor = AndroidColor.TRANSPARENT
        window.navigationBarColor = AndroidColor.TRANSPARENT
        WindowInsetsControllerCompat(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }
        if (Build.VERSION.SDK_INT >= 29) {
            window.isStatusBarContrastEnforced = false
            window.isNavigationBarContrastEnforced = false
        }
        window.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        consumeNotificationIntent(intent)
        PushNotifications.createChannel(this)
        setContent {
            AqariTheme {
                var showSplash by remember { mutableStateOf(true) }
                var initialDataLoaded by remember { mutableStateOf(false) }
                val permissionLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.RequestPermission()
                ) { granted ->
                    if (granted) PushNotifications.register(this@MainActivity)
                }
                LaunchedEffect(initialDataLoaded) {
                    if (initialDataLoaded) {
                        delay(350L)
                        showSplash = false
                    }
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
                Box(Modifier.fillMaxSize()) {
                    Surface(
                        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
                        color = MaterialTheme.colorScheme.background
                    ) {
                        AqariApp(
                            notificationNavigationRequest,
                            notificationRequestId,
                            notificationOfferId,
                            notificationType,
                            notificationTargetPage,
                            onInitialDataLoaded = { initialDataLoaded = true }
                        )
                    }
                    if (showSplash) AqariSplashScreen()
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
    val transition = rememberInfiniteTransition()
    val progress by transition.animateFloat(
        initialValue = 0.12f,
        targetValue = 0.92f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1400),
            repeatMode = RepeatMode.Reverse
        )
    )
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF080A0D))
    ) {
        Image(
            painter = painterResource(id = R.drawable.new_splash),
            contentDescription = "شاشة بداية عقاري AI",
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Fit
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(start = 34.dp, end = 34.dp, bottom = 150.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                "جاري تحميل المعلومات...",
                color = Color(0xFFE8D9B4),
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                softWrap = false
            )
            androidx.compose.material3.LinearProgressIndicator(
                progress = progress,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp),
                color = Color(0xFFD6B45A),
                trackColor = Color(0x665D4B2C)
            )
            Text(
                "الإصدار ${BuildConfig.VERSION_NAME}",
                color = Color(0xFFE5C79A),
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}
