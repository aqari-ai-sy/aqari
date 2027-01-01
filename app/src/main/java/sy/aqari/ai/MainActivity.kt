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
import android.app.DownloadManager
import android.content.Context
import android.content.BroadcastReceiver
import android.content.IntentFilter
import android.net.Uri
import android.os.Environment
import android.provider.Settings
import android.content.pm.PackageManager
import java.security.MessageDigest
import androidx.core.content.ContextCompat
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
    private var updateDownloadReceiver: BroadcastReceiver? = null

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
        lifecycleScope.launch { AppUpdateManager.checkAndDownload(this@MainActivity) }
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
    override fun onStart() {
        super.onStart()
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (intent.action == DownloadManager.ACTION_DOWNLOAD_COMPLETE) {
                    val id = intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1L)
                    if (id > 0L) AppUpdateManager.handleCompleted(context, id)
                }
            }
        }
        updateDownloadReceiver = receiver
        ContextCompat.registerReceiver(
            this,
            receiver,
            IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
    }

    override fun onStop() {
        updateDownloadReceiver?.let { runCatching { unregisterReceiver(it) } }
        updateDownloadReceiver = null
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        AppUpdateManager.resumePendingInstall(this)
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

private const val AQARI_UPDATE_PREFS = "aqari-auto-update"
private const val AQARI_UPDATE_DOWNLOAD_ID = "download_id"
private const val AQARI_UPDATE_PENDING_URI = "pending_uri"
private const val AQARI_UPDATE_EXPECTED_SHA256 = "expected_sha256"
private const val AQARI_UPDATE_BASE_URL = "https://aqari-backend-b6sk.onrender.com"

object AppUpdateManager {
    private fun compareVersions(remote: String, installed: String): Int {
        val left = remote.split('.').map { it.takeWhile(Char::isDigit).toIntOrNull() ?: 0 }
        val right = installed.substringBefore(' ').split('.').map { it.takeWhile(Char::isDigit).toIntOrNull() ?: 0 }
        for (index in 0 until maxOf(left.size, right.size)) {
            val a = left.getOrElse(index) { 0 }
            val b = right.getOrElse(index) { 0 }
            if (a != b) return a.compareTo(b)
        }
        return 0
    }

    suspend fun checkAndDownload(context: Context) {
        val response = sy.aqari.ai.data.AqariApi.request(context, "/api/releases/latest")
        val release = response.optJSONObject("release") ?: return
        val version = release.optString("version").trim()
        if (version.isBlank() || compareVersions(version, BuildConfig.VERSION_NAME) <= 0) return
        val rawUrl = release.optString("download_url").trim()
        if (rawUrl.isBlank()) return
        val url = if (rawUrl.startsWith("https://")) rawUrl else if (rawUrl.startsWith("/")) AQARI_UPDATE_BASE_URL + rawUrl else return
        val prefs = context.getSharedPreferences(AQARI_UPDATE_PREFS, Context.MODE_PRIVATE)
        val manager = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        val existingId = prefs.getLong(AQARI_UPDATE_DOWNLOAD_ID, -1L)
        if (existingId > 0L) {
            val query = DownloadManager.Query().setFilterById(existingId)
            manager.query(query)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val status = cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                    if (status == DownloadManager.STATUS_PENDING || status == DownloadManager.STATUS_RUNNING || status == DownloadManager.STATUS_PAUSED) return
                    if (status == DownloadManager.STATUS_SUCCESSFUL) {
                        handleCompleted(context, existingId)
                        return
                    }
                }
            }
        }
        val request = DownloadManager.Request(Uri.parse(url))
            .setTitle("تحديث عقاري AI إلى $version")
            .setDescription("يتم تنزيل تحديث التطبيق تلقائياً")
            .setMimeType("application/vnd.android.package-archive")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setAllowedOverMetered(true)
            .setAllowedOverRoaming(false)
            .setDestinationInExternalFilesDir(context, Environment.DIRECTORY_DOWNLOADS, "aqari-ai-update-$version.apk")
        val id = manager.enqueue(request)
        prefs.edit().putLong(AQARI_UPDATE_DOWNLOAD_ID, id)
            .putString("target_version", version)
            .putString(AQARI_UPDATE_EXPECTED_SHA256, release.optString("sha256"))
            .apply()
    }

    fun handleCompleted(context: Context, id: Long) {
        val prefs = context.getSharedPreferences(AQARI_UPDATE_PREFS, Context.MODE_PRIVATE)
        if (prefs.getLong(AQARI_UPDATE_DOWNLOAD_ID, -1L) != id) return
        val manager = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        val query = DownloadManager.Query().setFilterById(id)
        manager.query(query)?.use { cursor ->
            if (!cursor.moveToFirst()) return
            val status = cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
            if (status != DownloadManager.STATUS_SUCCESSFUL) {
                if (status == DownloadManager.STATUS_FAILED) prefs.edit().remove(AQARI_UPDATE_DOWNLOAD_ID).apply()
                return
            }
            val uri = manager.getUriForDownloadedFile(id) ?: return
            val expectedHash = prefs.getString(AQARI_UPDATE_EXPECTED_SHA256, "").orEmpty()
            if (expectedHash.isNotBlank()) {
                val actualHash = runCatching {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        val digest = MessageDigest.getInstance("SHA-256")
                        val buffer = ByteArray(8192)
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            digest.update(buffer, 0, count)
                        }
                        digest.digest().joinToString("") { "%02x".format(it) }
                    }
                }.getOrNull()
                if (actualHash == null || !actualHash.equals(expectedHash, ignoreCase = true)) {
                    manager.remove(id)
                    prefs.edit().remove(AQARI_UPDATE_DOWNLOAD_ID)
                        .remove(AQARI_UPDATE_EXPECTED_SHA256).apply()
                    return
                }
            }
            prefs.edit().putString(AQARI_UPDATE_PENDING_URI, uri.toString()).apply()
            if (context.packageManager.canRequestPackageInstalls()) {
                if (launchInstaller(context, uri)) {
                    prefs.edit().remove(AQARI_UPDATE_PENDING_URI)
                        .remove(AQARI_UPDATE_DOWNLOAD_ID)
                        .remove(AQARI_UPDATE_EXPECTED_SHA256).apply()
                }
            } else {
                launchInstallerOrSettings(context, uri)
            }
        }
    }

    fun resumePendingInstall(context: Context) {
        val prefs = context.getSharedPreferences(AQARI_UPDATE_PREFS, Context.MODE_PRIVATE)
        val raw = prefs.getString(AQARI_UPDATE_PENDING_URI, null) ?: return
        val uri = runCatching { Uri.parse(raw) }.getOrNull() ?: return
        if (context.packageManager.canRequestPackageInstalls() && launchInstaller(context, uri)) {
            prefs.edit().remove(AQARI_UPDATE_PENDING_URI).remove(AQARI_UPDATE_DOWNLOAD_ID)
                .remove(AQARI_UPDATE_EXPECTED_SHA256).apply()
        }
    }

    private fun launchInstallerOrSettings(context: Context, uri: Uri) {
        if (context.packageManager.canRequestPackageInstalls()) {
            launchInstaller(context, uri)
        } else {
            val settings = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + context.packageName))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(settings) }
        }
    }

    private fun launchInstaller(context: Context, uri: Uri): Boolean {
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching { context.startActivity(intent); true }.getOrDefault(false)
    }
}

class AppUpdateDownloadReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != DownloadManager.ACTION_DOWNLOAD_COMPLETE) return
        val id = intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1L)
        if (id > 0L) AppUpdateManager.handleCompleted(context, id)
    }
}

