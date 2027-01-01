package sy.aqari.ai.ui

import android.app.Activity
import android.content.Intent
import android.widget.Toast
import sy.aqari.ai.BuildConfig
import sy.aqari.ai.data.AqariApi
import sy.aqari.ai.data.PushNotifications
import sy.aqari.ai.data.LiveVoiceClient
import sy.aqari.ai.data.SupportCallSession
import org.json.JSONObject
import org.json.JSONArray
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import android.content.Context
import android.text.TextPaint
import android.text.TextDirectionHeuristics
import android.text.StaticLayout
import android.text.Layout
import android.provider.MediaStore
import android.os.Environment
import android.os.Build
import android.graphics.pdf.PdfDocument
import android.graphics.Typeface
import android.graphics.Paint
import android.content.ContentValues
import android.Manifest
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.Density
import androidx.compose.ui.platform.LocalDensity
import android.media.MediaPlayer
import android.media.MediaRecorder
import java.io.File
import android.media.AudioAttributes
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import androidx.compose.ui.layout.ContentScale
import sy.aqari.ai.ui.theme.*
import kotlin.math.sin


@Composable
private fun rememberImageAccessRequest(onGranted: () -> Unit): () -> Unit {
    val context = LocalContext.current
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        if (grants.values.any { it }) onGranted()
        else Toast.makeText(context, "يجب السماح بالوصول إلى الصور لاختيار صورة.", Toast.LENGTH_LONG).show()
    }
    return {
        val permissions = when {
            Build.VERSION.SDK_INT >= 34 -> arrayOf(
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
            )
            Build.VERSION.SDK_INT >= 33 -> arrayOf(Manifest.permission.READ_MEDIA_IMAGES)
            else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
        val missing = permissions.filter {
            ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isEmpty()) onGranted() else permissionLauncher.launch(missing.toTypedArray())
    }
}

private enum class AccountRole(val title: String) { PERSONAL("شخصي"), BUSINESS("تجاري") }
private enum class AppPage(val title: String, val icon: ImageVector) {
    HOME("الرئيسية", Icons.Outlined.Home),
    ADVISOR("المستشار القانوني", Icons.Outlined.Chat),
    MARKET("السوق العقاري", Icons.Outlined.RealEstateAgent),
    TOOLS("الأدوات", Icons.Outlined.Calculate),
    PROFILE("حسابي", Icons.Outlined.Person),
    OFFICES("دليل المكاتب", Icons.Outlined.Business),
    NOTIFICATIONS("الإشعارات", Icons.Outlined.Notifications),
    REVERSE("اطلب وخليهم يتنافسوا", Icons.Outlined.Handshake),
    CO_BROKING("شبكة التحالفات العقارية", Icons.Outlined.Handshake),
    MY_LISTINGS("منشوراتي", Icons.Outlined.Inventory2),
    REFERRALS("دعوة الأصدقاء", Icons.Outlined.Share),
    SUPPORT("تواصل معنا", Icons.Outlined.SupportAgent),
    SUPPORT_CHAT("الدردشة المباشرة مع الدعم", Icons.Outlined.Chat),
    CLADDING("حاسبة الإكساء", Icons.Outlined.Calculate),
    SHARES("حاسبة الأسهم", Icons.Outlined.Calculate),
    CONTRACT_COMPARE("مقارنة العقود والبنود", Icons.Outlined.CompareArrows),
    CHECKLIST("قائمة الفحص", Icons.Outlined.Checklist),
    PROPERTY_CARD("بطاقة العقار", Icons.Outlined.CreditCard),
    WHATSAPP_OFFERS("منسّق عروض الواتساب", Icons.Outlined.Chat),
    EXCHANGE("سعر الصرف", Icons.Outlined.CurrencyExchange),
    AD_WRITER("كاتب الإعلانات", Icons.Outlined.Edit),
    CONTRACT_DRAFTS("مسودات العقود", Icons.Outlined.Description),
    MY_ADS("إعلاناتكم", Icons.Outlined.Campaign),
    COMPLAINTS("الشكاوى والمقترحات", Icons.Outlined.ReportProblem),
    APP_DOWNLOAD("تحديث التطبيق", Icons.Outlined.SystemUpdate),
    APP_INFO("معلومات التطبيق", Icons.Outlined.Info),
    ABOUT("من نحن", Icons.Outlined.Info),
    PRIVACY("سياسة الخصوصية", Icons.Outlined.Info),
    TERMS("سياسة الاستخدام", Icons.Outlined.Info),
    LEGAL_TOOLS("الأدوات العقارية القانونية", Icons.Outlined.Gavel)
}

private fun notificationDestination(type: String, targetPage: String): AppPage {
    if (type == "ad_approved" || type == "ad_rejected") return AppPage.MARKET
    return when (targetPage.lowercase()) {
    "complaints" -> AppPage.COMPLAINTS
    "reverse", "reverse_requests", "requests" -> AppPage.REVERSE
    "market", "property_market" -> AppPage.MARKET
    "offices", "agency_directory" -> AppPage.OFFICES
    "profile", "account" -> AppPage.PROFILE
    "listings", "my_listings" -> AppPage.MY_LISTINGS
    "my_ads", "myads", "ads" -> AppPage.MY_ADS
    "app_download", "updates" -> AppPage.APP_DOWNLOAD
    "notifications" -> AppPage.NOTIFICATIONS
    else -> when {
        type.startsWith("reverse_") -> AppPage.REVERSE
        type == "complaint_reply" -> AppPage.COMPLAINTS
        type.contains("update", ignoreCase = true) -> AppPage.APP_DOWNLOAD
        type.contains("profile", ignoreCase = true) || type.contains("account", ignoreCase = true) -> AppPage.PROFILE
        type.contains("listing", ignoreCase = true) -> AppPage.MY_LISTINGS
        type.startsWith("ad_") || type.contains("classified", ignoreCase = true) -> AppPage.MY_ADS
        type.contains("office", ignoreCase = true) -> AppPage.OFFICES
        type.contains("market", ignoreCase = true) || type.contains("property", ignoreCase = true) -> AppPage.MARKET
        else -> AppPage.NOTIFICATIONS
    }
}
}

private fun normalizeContactPhone(raw: String): String {
    val digits = buildString {
        raw.forEach { ch ->
            val digit = ch.digitToIntOrNull()
            if (digit != null) append(digit)
        }
    }
    var normalized = digits
    when {
        normalized.startsWith("00963") -> normalized = normalized.drop(2)
        normalized.startsWith("0963") -> normalized = "963" + normalized.drop(4)
        normalized.startsWith("9630") -> normalized = "963" + normalized.drop(4)
        normalized.startsWith("09") -> normalized = "963" + normalized.drop(1)
        normalized.startsWith("9") && normalized.length in 9..10 -> normalized = "963" + normalized
        normalized.startsWith("00") -> normalized = normalized.drop(2)
    }
    return normalized
}

private fun normalizeMarketContactPhone(raw: String): String = normalizeContactPhone(raw)

private const val SUPPORT_PHONE = "963950509594"

private fun openPhoneDialer(context: Context, rawPhone: String): Boolean {
    val phone = normalizeContactPhone(rawPhone)
    if (phone.length < 7) {
        Toast.makeText(context, "رقم الهاتف غير صالح أو غير متاح.", Toast.LENGTH_LONG).show()
        return false
    }
    return runCatching {
        context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:+$phone")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    }.getOrElse {
        Toast.makeText(context, "تعذر فتح تطبيق الاتصال على هذا الجهاز.", Toast.LENGTH_LONG).show()
        false
    }
}

private fun openWhatsAppChat(context: Context, rawPhone: String, message: String? = null): Boolean {
    val phone = normalizeContactPhone(rawPhone)
    if (phone.length < 7) {
        Toast.makeText(context, "رقم واتساب غير صالح أو غير متاح.", Toast.LENGTH_LONG).show()
        return false
    }
    val suffix = message?.takeIf { it.isNotBlank() }?.let { "&text=" + Uri.encode(it) }.orEmpty()
    val targets = listOf("https://api.whatsapp.com/send?phone=$phone$suffix", "https://wa.me/$phone" +
        (if (suffix.isBlank()) "" else "?text=" + Uri.encode(message.orEmpty())))
    for (target in targets) {
        val launched = runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(target)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        }.getOrDefault(false)
        if (launched) return true
    }
    Toast.makeText(context, "تعذر فتح واتساب. تحقق من تثبيت التطبيق أو توفر المتصفح.", Toast.LENGTH_LONG).show()
    return false
}

private fun formatRateTimestamp(raw: String): String {
    val value = raw.trim()
    if (value.isBlank() || value == "null") return ""
    val numeric = value.toDoubleOrNull()?.toLong()
    val date = if (numeric != null) {
        java.util.Date(if (numeric < 10_000_000_000L) numeric * 1000L else numeric)
    } else {
        val patterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
            "yyyy-MM-dd'T'HH:mm:ssXXX",
            "yyyy-MM-dd'T'HH:mm:ss.SSSX",
            "yyyy-MM-dd'T'HH:mm:ssX",
            "yyyy-MM-dd HH:mm:ss",
            "yyyy-MM-dd"
        )
        patterns.firstNotNullOfOrNull { pattern ->
            runCatching {
                SimpleDateFormat(pattern, Locale.US).apply {
                    timeZone = TimeZone.getTimeZone(
                        if (pattern.endsWith("X") || pattern.endsWith("XXX")) "UTC" else "Asia/Damascus"
                    )
                    isLenient = false
                }.parse(value)
            }.getOrNull()
        } ?: return value
    }
    return SimpleDateFormat("dd/MM/yyyy - HH:mm", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("Asia/Damascus")
    }.format(date)
}

private fun extractRateTimestamp(data: JSONObject): String {
    val keys = listOf(
        "timestampUtc", "updatedAt", "updated_at", "lastUpdated", "last_updated",
        "last_update", "timestamp", "date", "fetchedAt", "fetched_at", "created_at", "aqariFetchedAt"
    )
    keys.forEach { key ->
        when (val value = data.opt(key)) {
            is String -> if (value.isNotBlank() && value != "null") return value
            is Number -> return value.toString()
        }
    }
    listOf("meta", "metadata", "data", "source").forEach { key ->
        val nested = data.optJSONObject(key)
        if (nested != null) {
            val value = extractRateTimestamp(nested)
            if (value.isNotBlank()) return value
        }
    }
    return ""
}

private fun currencyLabel(code: String): String = when (code.uppercase()) {
    "SYP" -> "ليرة سورية قديمة"
    "SYP_NEW" -> "ليرة سورية جديدة"
    "USD" -> "عملة سابقة غير معتمدة"
    else -> if (code.isBlank() || code == "null") "عملة غير محددة" else "عملة غير معتمدة"
}

private fun formatCurrencyAmount(raw: String, currency: String): String {
    val amount = raw.toDoubleOrNull() ?: return raw
    return if (currency == "SYP" || currency == "SYP_NEW") String.format(java.util.Locale.US, "%.0f", amount) else raw
}

private fun cleanGeneratedAdText(raw: String): String {
    return raw.trim()
        .replace(Regex("""(?im)^\s*إليك(?:م)?\s+(?:خمسة|5)\s+نماذج(?:\s+إعلانية)?\s*[:：-]?\s*"""), "")
        .replace(Regex("""(?im)^\s*(?:النموذج|النسخة|الإعلان)\s*(?:الأول|الثاني|الثالث|الرابع|الخامس|[1-5])\s*[:：-]?\s*"""), "")
        .trim()
}

@Composable
private fun AqariLuxuryCard(content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = AqariSurface),
        border = BorderStroke(1.dp, AqariGold.copy(alpha = 0.32f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
    ) {
        Box(
            Modifier.fillMaxWidth().background(
                Brush.linearGradient(
                    colors = listOf(
                        Color(0xFF211D16),
                        AqariSurface,
                        Color(0xFF101214)
                    )
                )
            )
        ) {
            Box(
                Modifier.fillMaxWidth().height(1.dp)
                    .background(Brush.horizontalGradient(listOf(Color.Transparent, AqariGold.copy(alpha = 0.58f), Color.Transparent)))
                    .align(Alignment.TopCenter)
            )
            content()
        }
    }
}

private val LIVE_VOICE_OPTIONS = listOf(
    "Zephyr" to "زيفير — مشرق",
    "Puck" to "باك — مرح",
    "Charon" to "شارون — واضح",
    "Kore" to "كوري — حازم",
    "Fenrir" to "فينرير — حماسي",
    "Leda" to "ليدا — شاب",
    "Orus" to "أوروس — حازم وعميق",
    "Aoede" to "أويدي — ناعم",
    "Callirrhoe" to "كاليروهي — هادئ",
    "Autonoe" to "أوتونوئي — مشرق",
    "Enceladus" to "إنسيلادوس — هادئ ونَفَسي",
    "Iapetus" to "يابيتوس — واضح",
    "Umbriel" to "أمبرييل — عفوي",
    "Algieba" to "ألجيبا — سلس",
    "Despina" to "ديسبينا — سلس وهادئ",
    "Erinome" to "إيرينومي — صافي",
    "Algenib" to "ألجنيب — أجش",
    "Rasalgethi" to "راسالغيتي — إخباري",
    "Laomedeia" to "لاوميديا — متحمس",
    "Achernar" to "أخرنار — ناعم جداً",
    "Alnilam" to "ألنيلام — حازم",
    "Schedar" to "شيدار — متوازن",
    "Gacrux" to "غاكروكس — ناضج",
    "Pulcherrima" to "بولشيريما — مباشر",
    "Achird" to "أخيرد — ودود",
    "Zubenelgenubi" to "زوبن الجنوبي — عفوي",
    "Vindemiatrix" to "فينديمياتريكس — لطيف",
    "Sadachbia" to "ساداخبيا — حيوي",
    "Sadaltager" to "سادالتاجر — خبير",
    "Sulafat" to "سولافات — دافئ"
)

@Composable
fun AqariApp(
    notificationNavigationRequest: Int = 0,
    notificationRequestId: Long = 0L,
    notificationOfferId: Long = 0L,
    notificationType: String = "",
    notificationTargetPage: String = "",
    onInitialDataLoaded: () -> Unit = {}
) {
    var page by remember {
        mutableStateOf(
            if (notificationNavigationRequest > 0) notificationDestination(notificationType, notificationTargetPage)
            else AppPage.HOME
        )
    }
    val navigationHistory = remember { mutableStateListOf(page) }
    var lastBackPressedAt by remember { mutableLongStateOf(0L) }
    LaunchedEffect(page) {
        if (page == AppPage.HOME) {
            navigationHistory.clear()
            navigationHistory.add(AppPage.HOME)
        } else if (navigationHistory.lastOrNull() != page) {
            navigationHistory.add(page)
        }
    }
    var deepLinkRequestId by remember {
        mutableLongStateOf(if (notificationType == "reverse_offer_received" && notificationOfferId == 0L) 0L else notificationRequestId)
    }
    var deepLinkOfferId by remember {
        mutableLongStateOf(if (notificationType == "reverse_offer_received" && notificationOfferId == 0L) notificationRequestId else notificationOfferId)
    }
    var deepLinkType by remember { mutableStateOf(notificationType) }
    LaunchedEffect(notificationNavigationRequest, notificationRequestId, notificationOfferId, notificationType, notificationTargetPage) {
        if (notificationNavigationRequest > 0) {
            val legacyOfferNotification = notificationType == "reverse_offer_received" && notificationOfferId == 0L
            deepLinkRequestId = if (legacyOfferNotification) 0L else notificationRequestId
            deepLinkOfferId = if (legacyOfferNotification) notificationRequestId else notificationOfferId
            deepLinkType = notificationType
            page = notificationDestination(notificationType, notificationTargetPage)
        }
    }
    val context = LocalContext.current
    val accountPrefs = remember(context) { context.getSharedPreferences("aqari-account-state", Context.MODE_PRIVATE) }
    var role by remember { mutableStateOf(if (accountPrefs.getString("account_type", "personal") == "business") AccountRole.BUSINESS else AccountRole.PERSONAL) }
    // Server profile is authoritative; persisted role avoids the wrong-role flash after relaunch.
    var commercialActivationConfirmed by remember { mutableStateOf(accountPrefs.getBoolean("business_active", false)) }
    var showPublishGate by remember { mutableStateOf(false) }
    var showTicker by remember { mutableStateOf(true) }
    var darkMode by remember(context) { mutableStateOf(context.getSharedPreferences("aqari-native-preferences", Context.MODE_PRIVATE).getBoolean("dark_mode", true)) }
    var tickerText by remember { mutableStateOf("عقاري AI — المستشار العقاري الذكي") }
    var tickerSpeedSeconds by remember { mutableStateOf(20f) }
    var tickerBackgroundColor by remember { mutableStateOf(Color(0xFF171511)) }
    var tickerTextColor by remember { mutableStateOf(Color(0xFFF0D99D)) }
    val homeAds = remember { mutableStateListOf<JSONObject>() }
    var referralContestEnabled by remember { mutableStateOf(false) }
    val popupCampaigns = remember { mutableStateListOf<JSONObject>() }
    var featureFlags by remember { mutableStateOf(JSONObject()) }
    var featureMessages by remember { mutableStateOf(JSONObject()) }
    var maintenanceEnabled by remember { mutableStateOf(false) }
    var maintenanceMessage by remember { mutableStateOf("") }
    var activePopup by remember { mutableStateOf<JSONObject?>(null) }
    val seenPopupSession = remember { mutableSetOf<String>() }
    LaunchedEffect(Unit) {
        val contestResponse = AqariApi.referralContest(context)
        referralContestEnabled = contestResponse.optJSONObject("contest")?.optBoolean("enabled", false) == true
    }
    LaunchedEffect(referralContestEnabled, page) {
        if (!referralContestEnabled && page == AppPage.REFERRALS) page = AppPage.HOME
    }
    val preferenceStore = remember(context) { context.getSharedPreferences("aqari-native-preferences", Context.MODE_PRIVATE) }
    var showWelcomeGate by remember { mutableStateOf(false) }
    var initialDataReady by remember { mutableStateOf(false) }
    LaunchedEffect(initialDataReady) {
        if (initialDataReady) {
            delay(450L)
            showWelcomeGate = notificationNavigationRequest <= 0 &&
                !AqariApi.hasSession(context) &&
                !preferenceStore.getBoolean("welcome_gate_seen", false)
        }
    }
    var openRegisterOnProfile by remember { mutableStateOf(false) }
    var devicePerformance by remember { mutableStateOf(preferenceStore.getString("device_performance", "strong") ?: "strong") }
    var musicDisabled by remember { mutableStateOf(preferenceStore.getBoolean("disable_background_music", false)) }
    var fontSize by remember { mutableStateOf(preferenceStore.getFloat("font_size", 14f).coerceIn(12f, 34f)) }
    var fireworksEnabled by remember { mutableStateOf(false) }
    var fireworksRepeatMode by remember { mutableStateOf("visit") }
    var fireworksIntervalSeconds by remember { mutableStateOf(60) }
    var fireworksActive by remember { mutableStateOf(false) }
    var musicEnabled by remember { mutableStateOf(true) }
    var musicMode by remember { mutableStateOf("auto") }
    var musicButtonEnabled by remember { mutableStateOf(true) }
    var musicPlaying by remember { mutableStateOf(false) }
    var showMusicOptions by remember { mutableStateOf(false) }
    val musicController = remember(context) { SiteMusicController { musicPlaying = it } }
    DisposableEffect(musicController) { onDispose { musicController.release() } }
    LaunchedEffect(musicDisabled, musicMode, musicEnabled) {
        if (musicDisabled || !musicEnabled) musicController.pause()
        else if (musicMode == "auto") musicController.play()
    }
    LaunchedEffect(Unit) {
        try {
            kotlinx.coroutines.withTimeoutOrNull(30_000L) {
        if (AqariApi.hasSession(context)) runCatching { AqariApi.profile(context) }.getOrNull()?.let { profile ->
            if (profile.optBoolean("success")) {
                val type = profile.optString("accountType", "personal")
                role = if (type == "business") AccountRole.BUSINESS else AccountRole.PERSONAL
                commercialActivationConfirmed = profile.optBoolean("isBusinessAccount")
                accountPrefs.edit().putString("account_type", type).putBoolean("business_active", commercialActivationConfirmed).apply()
            }
        }
        val banner = AqariApi.request(context, "/api/banner")
        val bannerData = banner.optJSONObject("banner")
        if (bannerData != null) {
            showTicker = bannerData.optBoolean("enabled", true)
            tickerText = bannerData.optString("message").ifBlank { "عقاري AI — المستشار العقاري الذكي" }
            tickerSpeedSeconds = bannerData.optDouble("speed_seconds", 20.0).toFloat().coerceIn(5f, 120f)
            tickerBackgroundColor = parseTickerColor(bannerData.optString("background_color"), Color(0xFF171511), allowTransparent = true)
            tickerTextColor = parseTickerColor(bannerData.optString("text_color"), Color(0xFFF0D99D))
        }
        val adsResponse = AqariApi.request(context, "/api/ads")
        val ads = adsResponse.optJSONArray("ads")
        homeAds.clear()
        if (ads != null) for (i in 0 until ads.length()) ads.optJSONObject(i)?.let { homeAds.add(it) }
        val siteConfig = AqariApi.request(context, "/api/site/config")
        featureFlags = siteConfig.optJSONObject("features") ?: JSONObject()
        featureMessages = siteConfig.optJSONObject("featureMessages") ?: JSONObject()
        val maintenance = siteConfig.optJSONObject("maintenance")
        maintenanceEnabled = maintenance?.optBoolean("enabled", false) ?: false
        maintenanceMessage = maintenance?.optString("message").orEmpty()
        val appEffects = siteConfig.optJSONObject("appEffects")
        if (appEffects != null) {
            fireworksEnabled = appEffects.optBoolean("fireworksEnabled", false)
            fireworksRepeatMode = appEffects.optString("fireworksRepeatMode", "visit")
            fireworksIntervalSeconds = appEffects.optInt("fireworksIntervalSeconds", 60).coerceIn(15, 300)
            musicEnabled = appEffects.optBoolean("musicEnabled", true)
            musicMode = appEffects.optString("musicMode", "auto")
            musicButtonEnabled = appEffects.optBoolean("musicButtonEnabled", true)
            val tracks = appEffects.optJSONArray("musicTracks")
            val activeId = appEffects.optString("activeTrackId")
            var selectedTrack: JSONObject? = null
            if (tracks != null) {
                for (i in 0 until tracks.length()) {
                    val track = tracks.optJSONObject(i) ?: continue
                    if (!track.optBoolean("enabled", true)) continue
                    if (track.optString("id") == activeId) { selectedTrack = track; break }
                    if (selectedTrack == null) selectedTrack = track
                }
            }
            val trackUrl = selectedTrack?.optString("url").orEmpty()
            if (musicEnabled && trackUrl.isNotBlank()) {
                val resolvedUrl = when {
                    trackUrl.startsWith("/") -> "https://aqari-backend-b6sk.onrender.com$trackUrl"
                    trackUrl.startsWith("./") -> "https://aqari-ai-sy.github.io/aqari/" + trackUrl.removePrefix("./")
                    else -> trackUrl
                }
                musicController.load(resolvedUrl, (appEffects.optInt("musicVolume", 32).coerceIn(0, 100) / 100f), musicMode == "auto" && !musicDisabled)
            }
        }
        val popupResponse = AqariApi.request(context, "/api/popups")
        val popups = popupResponse.optJSONArray("popups")
        popupCampaigns.clear()
        if (popups != null) for (i in 0 until popups.length()) popups.optJSONObject(i)?.let { popupCampaigns.add(it) }
            }
        } finally {
            initialDataReady = true
            onInitialDataLoaded()
        }
    }
    // Fireworks are intentionally disabled in the native Android app.

    LaunchedEffect(page, popupCampaigns.size) {
        activePopup = null
        val pageScope = when (page) {
            AppPage.HOME -> "home"
            AppPage.ADVISOR -> "chat"
            AppPage.OFFICES -> "agencies"
            AppPage.MY_ADS -> "myads"
            AppPage.EXCHANGE -> "exchange"
            
            AppPage.CONTRACT_COMPARE, AppPage.CHECKLIST, AppPage.PROPERTY_CARD, AppPage.WHATSAPP_OFFERS,
            AppPage.AD_WRITER, AppPage.CONTRACT_DRAFTS -> "tools"
            else -> "other"
        }
        val preferences = context.getSharedPreferences("aqari_popup_preferences", Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        val candidate = popupCampaigns.firstOrNull { popup ->
            val scope = popup.optString("page_scope", "all")
            val frequency = popup.optString("frequency", "every_visit")
            val id = popup.optString("id")
            (scope == "all" || scope == pageScope) && when (frequency) {
                "once_per_session" -> id !in seenPopupSession
                "once_per_day" -> now - preferences.getLong("seen_$id", 0L) >= 86_400_000L
                else -> true
            }
        }
        if (candidate != null) {
            val id = candidate.optString("id")
            val frequency = candidate.optString("frequency", "every_visit")
            if (frequency == "once_per_session") seenPopupSession.add(id)
            if (frequency == "once_per_day") preferences.edit().putLong("seen_$id", now).apply()
            kotlinx.coroutines.delay(candidate.optLong("delay_seconds", 0L).coerceIn(0L, 300L) * 1000L)
            while (true) {
                activePopup = candidate
                kotlinx.coroutines.delay(candidate.optLong("duration_seconds", 10L).coerceIn(1L, 300L) * 1000L)
                activePopup = null
                if (frequency != "every_visit") break
                kotlinx.coroutines.delay(candidate.optLong("repeat_interval_seconds", 20L).coerceIn(5L, 3600L) * 1000L)
            }
        }
    }

    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    BackHandler {
        when {
            drawerState.isOpen -> scope.launch { drawerState.close() }
            navigationHistory.size > 1 -> {
                navigationHistory.removeAt(navigationHistory.lastIndex)
                page = navigationHistory.last()
            }
            page != AppPage.HOME -> page = AppPage.HOME
            else -> {
                val now = System.currentTimeMillis()
                if (now - lastBackPressedAt < 2_000L) {
                    (context as? Activity)?.finish()
                } else {
                    lastBackPressedAt = now
                    Toast.makeText(context, "اضغط مرة أخرى للخروج", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }
    val navigationGroups = listOf(
        "القائمة الرئيسية" to listOf(AppPage.HOME, AppPage.ADVISOR, AppPage.OFFICES, AppPage.REVERSE, AppPage.MARKET, AppPage.CO_BROKING),
        "الأدوات العقارية" to listOf(
            AppPage.CLADDING, AppPage.SHARES, AppPage.CHECKLIST, AppPage.PROPERTY_CARD,
            AppPage.WHATSAPP_OFFERS, AppPage.EXCHANGE, AppPage.AD_WRITER, AppPage.CONTRACT_DRAFTS
        ),
        "الدعم والمساعدة" to listOf(AppPage.SUPPORT, AppPage.SUPPORT_CHAT, AppPage.COMPLAINTS, AppPage.MY_ADS, AppPage.MY_LISTINGS),
        "حسابك" to listOf(AppPage.PROFILE, AppPage.REFERRALS, AppPage.APP_DOWNLOAD).filter { it != AppPage.REFERRALS || referralContestEnabled },
        "حول التطبيق" to listOf(AppPage.APP_INFO, AppPage.ABOUT),
        "المعلومات القانونية" to listOf(AppPage.PRIVACY, AppPage.TERMS)
    )

    val currentDensity = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(currentDensity.density, currentDensity.fontScale * (fontSize / 14f))) {
    MaterialTheme(
        colorScheme = if (darkMode) darkColorScheme(
            primary = AqariGold, background = AqariBlack, surface = AqariSurface,
            surfaceVariant = AqariSurfaceAlt, onPrimary = AqariBlack,
            onBackground = AqariText, onSurface = AqariText, onSurfaceVariant = AqariMuted,
            outlineVariant = AqariLine
        ) else lightColorScheme(
            primary = AqariGold, background = AqariDay, surface = AqariDaySurface,
            surfaceVariant = AqariDaySurfaceAlt, onPrimary = AqariInk,
            onBackground = AqariInk, onSurface = AqariInk,
            onSurfaceVariant = Color(0xFF68645C), outlineVariant = Color(0xFFE4DED2)
        )
    ) {
        CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Rtl) {
            ModalNavigationDrawer(
                drawerState = drawerState,
                gesturesEnabled = true,
                drawerContent = {
                    ModalDrawerSheet(
                        modifier = Modifier.width(310.dp),
                        drawerContainerColor = MaterialTheme.colorScheme.surface
                    ) {
                        Column(
                            Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 22.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Text("عقاري AI", color = AqariGold, fontSize = 23.sp, fontWeight = FontWeight.Black)
                            Text("المستشار العقاري الذكي", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Column(
                            Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            navigationGroups.forEach { (groupTitle, groupPages) ->
                                Text(
                                    groupTitle,
                                    color = AqariGold,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 5.dp)
                                )
                                groupPages.forEach { item ->
                                    NavigationDrawerItem(
                                        label = { Text(item.title, fontSize = 14.sp) },
                                        selected = page == item,
                                        onClick = {
                                            page = item
                                            scope.launch { drawerState.close() }
                                        },
                                        icon = { Icon(item.icon, contentDescription = item.title) },
                                        modifier = Modifier.padding(horizontal = 10.dp),
                                        colors = NavigationDrawerItemDefaults.colors(
                                            selectedContainerColor = AqariGold.copy(alpha = 0.16f),
                                            selectedIconColor = AqariGold,
                                            selectedTextColor = AqariGold,
                                            unselectedTextColor = MaterialTheme.colorScheme.onSurface,
                                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    )
                                }
                            }
                            Spacer(Modifier.height(18.dp))
                        }
                    }
                }
            ) {
                Scaffold(
                    containerColor = MaterialTheme.colorScheme.background,
                    topBar = {
                        Column {
                            Row(
                                Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).padding(horizontal = 8.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(onClick = { scope.launch { drawerState.open() } }) {
                                    Icon(Icons.Outlined.Menu, "فتح القائمة الجانبية", tint = AqariGold)
                                }
                                Column(Modifier.weight(1f)) {
                                    Text("عقاري AI", color = AqariGold, fontSize = 21.sp, fontWeight = FontWeight.Black)
                                    Text("المستشار العقاري الذكي", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                                }
                                if (musicEnabled && musicButtonEnabled && !musicDisabled) {
                                    IconButton(onClick = { showMusicOptions = true }) {
                                        Icon(if (musicPlaying) Icons.Outlined.PauseCircle else Icons.Outlined.MusicNote, "إعدادات الموسيقى", tint = AqariGold)
                                    }
                                }
                                IconButton(onClick = {
                                    darkMode = !darkMode
                                    preferenceStore.edit().putBoolean("dark_mode", darkMode).apply()
                                }) {
                                    Icon(if (darkMode) Icons.Outlined.LightMode else Icons.Outlined.DarkMode, "تبديل الوضع الليلي والنهاري", tint = AqariGold)
                                }
                                IconButton(onClick = { page = AppPage.NOTIFICATIONS }) { Icon(Icons.Outlined.Notifications, "الإشعارات", tint = MaterialTheme.colorScheme.onSurface) }
                                IconButton(onClick = { page = AppPage.PROFILE }) {
                                    Icon(Icons.Outlined.AccountCircle, "حسابي", tint = MaterialTheme.colorScheme.onSurface)
                                }
                            }
                            if (showTicker) MovingTicker(tickerText, tickerSpeedSeconds, tickerBackgroundColor, tickerTextColor)
                        }
                    }
                ) { padding ->
                    Box(Modifier.fillMaxSize().padding(padding)) {
                        val featureKey = featureKeyForPage(page)
                        if (maintenanceEnabled) {
                            MaintenancePage(maintenanceMessage.ifBlank { "نعمل حالياً على تحسين خدمات عقاري AI. يرجى المحاولة لاحقاً." })
                        } else if (featureKey != null && featureFlags.has(featureKey) && !featureFlags.optBoolean(featureKey, true)) {
                            MaintenancePage(featureMessages.optString(featureKey).ifBlank { "عذراً، هذه الخدمة قيد الصيانة حالياً." })
                        } else {
                        when (page) {
                            AppPage.TOOLS, AppPage.LEGAL_TOOLS -> HomePage(context, role, commercialActivationConfirmed, homeAds, referralContestEnabled) { page = it }
                            AppPage.HOME -> HomePage(context, role, commercialActivationConfirmed, homeAds, referralContestEnabled) { page = it }
                            AppPage.MARKET -> MarketPage(
                                context = context,
                                role = role,
                                commercialActivated = commercialActivationConfirmed,
                                onPublish = { showPublishGate = true }
                            )
                            AppPage.PROFILE -> ProfilePage(
                                context, role, commercialActivationConfirmed, darkMode, referralContestEnabled,
                                devicePerformance, musicDisabled, fontSize,
                                onRoleChange = { role = it }, onThemeChange = {
                                    darkMode = it
                                    preferenceStore.edit().putBoolean("dark_mode", it).apply()
                                },
                                onDevicePerformanceChange = {
                                    devicePerformance = it
                                    preferenceStore.edit().putString("device_performance", it).apply()
                                },
                                onMusicDisabledChange = {
                                    musicDisabled = it
                                    preferenceStore.edit().putBoolean("disable_background_music", it).apply()
                                },
                                onFontSizeChange = {
                                    fontSize = it
                                    preferenceStore.edit().putFloat("font_size", it).apply()
                                },
                                onAuthStateChanged = { type, active ->
                                    role = if (type == "business") AccountRole.BUSINESS else AccountRole.PERSONAL
                                    commercialActivationConfirmed = active
                                    accountPrefs.edit().putString("account_type", type).putBoolean("business_active", active).apply()
                                    PushNotifications.register(context)
                                },
                                onLoginSuccess = {
                                    navigationHistory.clear()
                                    navigationHistory.add(AppPage.HOME)
                                    page = AppPage.HOME
                                },
                                onAccountDeleted = { page = AppPage.HOME },
                                initialRegisterMode = openRegisterOnProfile,
                                onInitialRegisterConsumed = { openRegisterOnProfile = false }
                            )

                            AppPage.CONTRACT_COMPARE, AppPage.CHECKLIST, AppPage.PROPERTY_CARD,
                            AppPage.WHATSAPP_OFFERS, AppPage.EXCHANGE, AppPage.AD_WRITER,
                            AppPage.CONTRACT_DRAFTS, AppPage.CLADDING, AppPage.SHARES -> ToolsPage(context, page)
                            AppPage.ADVISOR -> AdvisorPage(context)
                            AppPage.OFFICES -> OfficesPage(context)
                            AppPage.NOTIFICATIONS -> NotificationsPage(context) { notification ->
                                val type = notification.optString("notification_type")
                                val titleAndMessage = (notification.optString("title") + " " + notification.optString("message")).lowercase()
                                when {
                                    type.startsWith("reverse_") -> {
                                        val relatedId = notification.optLong("related_id")
                                        val relatedOfferId = notification.optLong("related_offer_id")
                                        val legacyOfferNotification = type == "reverse_offer_received" && relatedOfferId == 0L
                                        deepLinkRequestId = if (legacyOfferNotification) 0L else relatedId
                                        deepLinkOfferId = if (legacyOfferNotification) relatedId else relatedOfferId
                                        deepLinkType = type
                                        page = AppPage.REVERSE
                                    }
                                    type == "complaint_reply" -> {
                                        deepLinkRequestId = notification.optLong("related_id")
                                        page = AppPage.COMPLAINTS
                                    }
                                    else -> {
                                        deepLinkRequestId = notification.optLong("related_id")
                                        deepLinkType = type
                                        page = notificationDestination(type, notification.optString("target_page"))
                                    }
                                }
                            }
                            AppPage.CO_BROKING -> CoBrokingPage(context, role, commercialActivationConfirmed)
                            AppPage.REVERSE -> ReverseRequestsPage(
                                context, role,
                                onRoleResolved = { type, active ->
                                    role = if (type == "business") AccountRole.BUSINESS else AccountRole.PERSONAL
                                    commercialActivationConfirmed = active
                                    accountPrefs.edit().putString("account_type", type).putBoolean("business_active", active).apply()
                                },
                                onLoginRequired = { page = AppPage.PROFILE },
                                navigationRequestId = deepLinkRequestId,
                                navigationOfferId = deepLinkOfferId,
                                navigationType = deepLinkType
                            )
                            AppPage.MY_LISTINGS -> MyListingsPage(context)
                            AppPage.REFERRALS -> if (referralContestEnabled) ReferralsPage(context) else page = AppPage.HOME
                            AppPage.SUPPORT -> SupportPage(context) { page = AppPage.SUPPORT_CHAT }
                            AppPage.SUPPORT_CHAT -> SupportChatPage(context)
                            AppPage.MY_ADS -> MyAdsPage(context)
                            AppPage.COMPLAINTS -> ComplaintsPage(context, deepLinkRequestId)
                            AppPage.APP_DOWNLOAD -> AppDownloadPage(context)
                            AppPage.APP_INFO -> AppInfoPage()
                            AppPage.ABOUT -> AboutPage()
                            AppPage.PRIVACY -> LegalInfoPage("سياسة الخصوصية", PRIVACY_POLICY_TEXT)
                            AppPage.TERMS -> LegalInfoPage("سياسة الاستخدام والشروط", TERMS_OF_USE_TEXT)
                        }
                        }
                    }
                }
            }
        }
    }

    activePopup?.let { popup ->
        val popupTitle = popup.optString("title")
        val popupMessage = popup.optString("message")
        val popupImage = popup.optString("image_url")
        val popupButtonText = popup.optString("button_text")
        val popupTarget = popup.optString("target_url")
        AlertDialog(
            onDismissRequest = { activePopup = null },
            title = { Text(popupTitle.ifBlank { "إعلان من عقاري AI" }, color = AqariGold, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (popupImage.startsWith("https://") || popupImage.startsWith("http://")) {
                        AsyncImage(
                            model = popupImage,
                            contentDescription = popupTitle,
                            modifier = Modifier.fillMaxWidth().height(160.dp).clip(RoundedCornerShape(12.dp)),
                            contentScale = ContentScale.Crop
                        )
                    }
                    Text(popupMessage, color = MaterialTheme.colorScheme.onSurface, lineHeight = 22.sp)
                }
            },
            confirmButton = {
                if (popupButtonText.isNotBlank() && (popupTarget.startsWith("https://") || popupTarget.startsWith("http://"))) {
                    TextButton(onClick = {
                        activePopup = null
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(popupTarget)))
                    }) { Text(popupButtonText, color = AqariGold, fontWeight = FontWeight.Bold) }
                } else {
                    TextButton(onClick = { activePopup = null }) { Text("إغلاق", color = AqariGold) }
                }
            },
            dismissButton = {
                if (popupButtonText.isNotBlank() && popupTarget.startsWith("https://")) {
                    TextButton(onClick = { activePopup = null }) { Text("لاحقاً", color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
            },
            containerColor = MaterialTheme.colorScheme.surface
        )
    }

    }

    if (showMusicOptions) {
        AlertDialog(
            onDismissRequest = { showMusicOptions = false },
            title = { Text("الموسيقى الخلفية", color = AqariGold, fontWeight = FontWeight.Bold) },
            text = { Text("يمكنك تشغيل الموسيقى أو إيقافها مؤقتاً، أو تعطيلها نهائياً على هذا الجهاز.", color = MaterialTheme.colorScheme.onSurface, lineHeight = 21.sp) },
            confirmButton = {
                TextButton(onClick = {
                    if (musicPlaying) musicController.pause() else musicController.play()
                    showMusicOptions = false
                }) {
                    Text(if (musicPlaying) "إيقاف مؤقت" else "تشغيل الموسيقى", color = AqariGold)
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    musicDisabled = true
                    preferenceStore.edit().putBoolean("disable_background_music", true).apply()
                    musicController.pause()
                    showMusicOptions = false
                }) {
                    Text("تعطيل الموسيقى نهائياً", color = MaterialTheme.colorScheme.error)
                }
            },
            containerColor = MaterialTheme.colorScheme.surface
        )
    }

    if (showWelcomeGate) {
        AlertDialog(
            onDismissRequest = {
                preferenceStore.edit().putBoolean("welcome_gate_seen", true).apply()
                showWelcomeGate = false
            },
            title = { Text("مرحباً بك في عقاري AI", color = AqariGold, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "منصتك العقارية الذكية. يمكنك تسجيل الدخول، إنشاء حساب جديد، أو متابعة التصفح كزائر.",
                    color = MaterialTheme.colorScheme.onSurface,
                    lineHeight = 22.sp
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    preferenceStore.edit().putBoolean("welcome_gate_seen", true).apply()
                    openRegisterOnProfile = false
                    showWelcomeGate = false
                    page = AppPage.PROFILE
                }) { Text("تسجيل الدخول", color = AqariGold, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = {
                        preferenceStore.edit().putBoolean("welcome_gate_seen", true).apply()
                        openRegisterOnProfile = true
                        showWelcomeGate = false
                        page = AppPage.PROFILE
                    }) { Text("إنشاء حساب", color = AqariGold) }
                    TextButton(onClick = {
                        preferenceStore.edit().putBoolean("welcome_gate_seen", true).apply()
                        showWelcomeGate = false
                        page = AppPage.HOME
                    }) { Text("الاستمرار كزائر", color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
            },
            containerColor = MaterialTheme.colorScheme.surface
        )
    }

    if (showPublishGate) {
        AlertDialog(
            onDismissRequest = { showPublishGate = false },
            title = { Text("ترقية الحساب التجاري", color = AqariGold, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "حسابك الشخصي يتيح لك التصفح وإنشاء الطلبات، أما نشر العقارات فيتطلب ترقية الحساب إلى العضوية التجارية وتفعيل الاشتراك. تابع مع فريق الدعم لمعرفة إجراءات الترقية والتفعيل.",
                    color = MaterialTheme.colorScheme.onSurface, lineHeight = 22.sp
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showPublishGate = false
                    val message = "مرحباً فريق دعم عقاري AI، أرغب بترقية حسابي إلى العضوية التجارية والاشتراك حتى أتمكن من نشر العقارات والإعلانات في السوق العقاري. يرجى توضيح إجراءات الترقية والتفعيل والتكلفة والمدة."
                    val uri = Uri.parse("https://wa.me/$SUPPORT_PHONE?text=" + Uri.encode(message))
                    openWhatsAppChat(context, SUPPORT_PHONE, message)
                }) { Text("متابعة الترقية", color = AqariGold, fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { showPublishGate = false }) { Text("لاحقاً") } },
            containerColor = MaterialTheme.colorScheme.surface
        )
    }
}



private fun featureKeyForPage(page: AppPage): String? = when (page) {
    AppPage.HOME -> "home_page"
    AppPage.ADVISOR -> "ai_assistant"
    AppPage.OFFICES -> "agency_directory"
    AppPage.REVERSE -> "reverse_requests"
    AppPage.CO_BROKING -> "co_broking"
    AppPage.MARKET, AppPage.MY_LISTINGS -> "property_market"
    AppPage.TOOLS, AppPage.LEGAL_TOOLS -> "property_tools"
    AppPage.PROPERTY_CARD -> "property_card"
    AppPage.CONTRACT_COMPARE -> "property_compare"
    AppPage.CLADDING -> "cladding_calculator"
    AppPage.SHARES -> "shares_calculator"
    AppPage.CHECKLIST -> "property_checklist"
    AppPage.AD_WRITER -> "ad_writer"
    AppPage.WHATSAPP_OFFERS -> "whatsapp_offers"
    AppPage.CONTRACT_DRAFTS -> "contract_drafts"
    AppPage.EXCHANGE -> "exchange_rates"
    AppPage.SUPPORT -> "contact_page"
    AppPage.MY_ADS -> "my_ads"
    AppPage.PROFILE -> "user_profile"
    AppPage.REFERRALS -> "referrals"
    AppPage.COMPLAINTS -> "complaints"
    AppPage.PRIVACY -> "privacy_policy"
    AppPage.TERMS -> "terms_policy"
    AppPage.APP_DOWNLOAD -> "app_download"
    AppPage.APP_INFO, AppPage.ABOUT -> null
    AppPage.NOTIFICATIONS, AppPage.SUPPORT_CHAT -> null
}

@Composable
private fun MaintenancePage(message: String) {
    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), shape = RoundedCornerShape(20.dp), border = BorderStroke(1.dp, AqariGold.copy(alpha = 0.22f))) {
            Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(Icons.Outlined.Build, contentDescription = null, tint = AqariGold, modifier = Modifier.size(42.dp))
                Text("الخدمة قيد الصيانة", color = AqariGold, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Text(message, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, lineHeight = 24.sp)
            }
        }
    }
}

private fun parseTickerColor(value: String, fallback: Color, allowTransparent: Boolean = false): Color {
    if (allowTransparent && value.equals("transparent", ignoreCase = true)) return Color.Transparent
    return runCatching { Color(android.graphics.Color.parseColor(value)) }.getOrDefault(fallback)
}

@Composable
private fun MovingTicker(text: String, speedSeconds: Float, backgroundColor: Color, textColor: Color) {
    val transition = rememberInfiniteTransition(label = "ticker")
    val x by transition.animateFloat(
        initialValue = 0f, targetValue = -360f,
        animationSpec = infiniteRepeatable(tween((speedSeconds * 1000f).toInt().coerceIn(5000, 120000), easing = LinearEasing), RepeatMode.Restart),
        label = "tickerScroll"
    )
    Box(Modifier.fillMaxWidth().height(34.dp).background(backgroundColor).clip(RoundedCornerShape(0.dp)), contentAlignment = Alignment.CenterStart) {
        Text("$text     ✦     $text     ✦     $text", color = textColor, fontSize = 11.sp, maxLines = 1, modifier = Modifier.offset(x = x.dp).padding(horizontal = 12.dp))
    }
}

@Composable
private fun FireworksOverlay() {
    val transition = rememberInfiniteTransition(label = "fireworks")
    val progress by transition.animateFloat(
        0f, 1f,
        infiniteRepeatable(tween(25_000, easing = LinearEasing), RepeatMode.Restart),
        label = "fireworks-progress"
    )
    Canvas(Modifier.fillMaxSize()) {
        val burstIndex = (progress * 20f).toInt().coerceIn(0, 19)
        val burstProgress = (progress * 20f) - burstIndex
        val centerX = ((burstIndex % 5) + 0.5f) * (size.width / 5f)
        val centerY = ((burstIndex / 5) + 0.5f) * (size.height / 4f)
        val center = Offset(centerX, centerY)
        val palette = listOf(Color(0xFFFFD166), Color(0xFFFF6B6B), Color(0xFF7BDFF2), Color(0xFFCDB4DB), Color(0xFFB8F2A1))
        val burstColor = palette[burstIndex % palette.size].copy(alpha = (1f - burstProgress).coerceIn(0f, 1f))
        val radius = 14f + burstProgress * 118f
        repeat(18) { ray ->
            val angle = (ray * 6.2831853f / 18f)
            val end = Offset(centerX + kotlin.math.cos(angle) * radius, centerY + kotlin.math.sin(angle) * radius)
            drawLine(burstColor, center, end, strokeWidth = if (ray % 3 == 0) 3f else 1.8f)
            drawCircle(burstColor, radius = if (ray % 3 == 0) 3.5f else 2f, center = end)
        }
        drawCircle(burstColor, radius = 8f * (1f - burstProgress), center = center)
    }
}

@Composable
private fun HomePage(context: Context, role: AccountRole, commercialActivated: Boolean, ads: List<JSONObject>, referralContestEnabled: Boolean, onOpen: (AppPage) -> Unit) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(vertical = 14.dp)
    ) {
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                shape = RoundedCornerShape(24.dp),
                border = BorderStroke(1.dp, AqariGold.copy(alpha = 0.32f))
            ) {
                Column(
                    Modifier.fillMaxWidth().padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        "SMART REAL ESTATE LEGAL ADVISOR",
                        color = AqariGold,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        "قبل ما توقّع… خلّي عقاري AI يراجع معك الصورة كاملة.",
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 19.sp,
                        lineHeight = 28.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        "مستشارك القانوني العقاري الذكي لفهم العقود، مراجعة البنود، تبسيط الإجراءات، والتنبيه إلى المخاطر والأسئلة التي تستحق التحقق قبل أي خطوة عقارية.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp,
                        lineHeight = 21.sp
                    )
                    Button(
                        onClick = { onOpen(AppPage.ADVISOR) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text("استشر المساعد الذكي ✧", textAlign = TextAlign.Center)
                    }
                    OutlinedButton(
                        onClick = { onOpen(AppPage.MARKET) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, AqariGold.copy(alpha = 0.7f))
                    ) {
                        Text("السوق العقاري ⌂", color = AqariGold, textAlign = TextAlign.Center)
                    }
                    OutlinedButton(
                        onClick = { onOpen(AppPage.REVERSE) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, AqariGold.copy(alpha = 0.7f))
                    ) {
                        Icon(Icons.Outlined.Handshake, contentDescription = null, tint = AqariGold)
                        Spacer(Modifier.width(6.dp))
                        Text("اطلب عقارك وخلي المكاتب تتنافس 🤝", color = AqariGold, textAlign = TextAlign.Center)
                    }
                }
            }
        }
        item {
            Column(
                Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val homeTiles = listOf(
                    Triple("استشارات عقارية", "قانونية وذكية", Icons.Outlined.Chat),
                    Triple("فهم العقود", "وتبسيط البنود", Icons.Outlined.Description),
                    Triple("أدوات عقارية", "للحساب والمقارنة", Icons.Outlined.Calculate),
                    Triple("معلومات مالية", "أسعار صرف محدثة", Icons.Outlined.CurrencyExchange)
                )
                homeTiles.chunked(2).forEach { tileRow ->
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        tileRow.forEach { (label, value, icon) ->
                            Card(
                                modifier = Modifier.weight(1f).heightIn(min = 116.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surface
                                ),
                                shape = RoundedCornerShape(18.dp),
                                border = BorderStroke(1.dp, AqariGold.copy(alpha = .32f)),
                                elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
                            ) {
                                Column(
                                    Modifier.fillMaxWidth().padding(horizontal = 13.dp, vertical = 14.dp),
                                    verticalArrangement = Arrangement.spacedBy(9.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Icon(
                                        icon,
                                        contentDescription = null,
                                        tint = AqariGold,
                                        modifier = Modifier.size(25.dp)
                                    )
                                    Text(
                                        label,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        textAlign = TextAlign.Center
                                    )
                                    Text(
                                        value,
                                        color = AqariGold,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                        if (tileRow.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
        if (AqariApi.hasSession(context) && referralContestEnabled) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF21190E)),
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, AqariGold.copy(alpha = .65f))
                ) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("AQARI AI · INVITE & WIN", color = AqariGold, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            Text("🏆", fontSize = 24.sp)
                        }
                        Text("شارك واربح 1000 دولار!", color = Color(0xFFF4D99E), fontSize = 19.sp, fontWeight = FontWeight.ExtraBold)
                        Text("شارك رمز دعوتك مع أصدقائك، ونافس على المراكز الثلاثة الأولى مع كل تسجيل جديد ناجح.", color = Color(0xFFE6DDCC), fontSize = 11.sp, lineHeight = 18.sp)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("🥇 500$", "🥈 300$", "🥉 200$").forEach { prize ->
                                Text(prize, color = Color(0xFFF2D28D), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        Button(onClick = { onOpen(AppPage.REFERRALS) }, modifier = Modifier.fillMaxWidth()) {
                            Text("شارك واربح الآن")
                        }
                    }
                }
            }
        }
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFF211B12)),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, AqariGold.copy(alpha = .45f))
            ) {
                Column(Modifier.fillMaxWidth().padding(15.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Text("مساحة إعلانية · AQARI AI", color = AqariGold, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Text("خلّي إعلانك يوصل لعملاء جدد", color = MaterialTheme.colorScheme.onSurface, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    Text("للعقارات والمتاجر والمطاعم والخدمات — ابعت تفاصيل إعلانك ونتواصل معك.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp, lineHeight = 18.sp)
                    OutlinedButton(onClick = { onOpen(AppPage.MY_ADS) }, modifier = Modifier.fillMaxWidth()) { Text("أضف إعلانك", color = AqariGold) }
                }
            }
        }
        if (ads.isNotEmpty()) {
            item { Text("إعلانات مميزة", color = AqariGold, fontSize = 17.sp, fontWeight = FontWeight.Bold) }
            items(ads) { ad ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(Modifier.fillMaxWidth().padding(13.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(ad.optString("tag").ifBlank { "إعلان" }, color = AqariGold, fontSize = 10.sp)
                        Text(ad.optString("title"), color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        if (ad.optString("description").isNotBlank()) {
                            Text(ad.optString("description"), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp, lineHeight = 17.sp, maxLines = 3)
                        }
                        val target = ad.optString("target_url")
                        if (target.startsWith("https://") || target.startsWith("http://")) {
                            TextButton(onClick = { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(target))) } }) {
                                Text(ad.optString("button_text").ifBlank { "التفاصيل" }, color = AqariGold)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeQuickAction(title: String, subtitle: String, icon: ImageVector, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(icon, contentDescription = null, tint = AqariGold, modifier = Modifier.size(24.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
            Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
        }
        Icon(Icons.Outlined.ChevronLeft, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
    }
}
@Composable
private fun HomeIntroFeature(title: String, detail: String, icon: ImageVector, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier.aspectRatio(1f),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(22.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
    , border = BorderStroke(1.dp, AqariGold.copy(alpha = 0.22f))) {
        Column(
            Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.End
        ) {
            Text(title, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp, textAlign = TextAlign.End, maxLines = 2)
            Spacer(Modifier.height(12.dp))
            Text(detail, color = AqariGold, fontSize = 19.sp, lineHeight = 25.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.End)
        }
    }
}
@Composable
private fun HomeFeature(title: String, detail: String, icon: ImageVector, onClick: () -> Unit) {
    Card(Modifier.fillMaxWidth().clickable(onClick = onClick), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), shape = RoundedCornerShape(18.dp), border = BorderStroke(1.dp, AqariGold.copy(alpha = 0.22f))) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = AqariGold, modifier = Modifier.size(28.dp))
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Text(detail, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp, lineHeight = 18.sp)
            }
            Icon(Icons.Outlined.ChevronLeft, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun MarketPropertyImage(raw: String, contentDescription: String, modifier: Modifier = Modifier) {
    val decodedBitmap = remember(raw) {
        if (raw.startsWith("data:image/", ignoreCase = true)) {
            val comma = raw.indexOf(',')
            if (comma >= 0) {
                runCatching {
                    val bytes = Base64.decode(raw.substring(comma + 1), Base64.DEFAULT)
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                }.getOrNull()
            } else null
        } else null
    }
    if (decodedBitmap != null) {
        Image(
            bitmap = decodedBitmap.asImageBitmap(),
            contentDescription = contentDescription,
            modifier = modifier,
            contentScale = ContentScale.Crop
        )
    } else {
        AsyncImage(
            model = raw,
            contentDescription = contentDescription,
            modifier = modifier,
            contentScale = ContentScale.Crop
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MarketPage(context: Context, role: AccountRole, commercialActivated: Boolean, onPublish: () -> Unit) {
    val properties = remember { mutableStateListOf<JSONObject>() }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf("") }
    var query by remember { mutableStateOf("") }
    var filterGovernorate by remember { mutableStateOf("") }
    var filterPropertyType by remember { mutableStateOf("الكل") }
    var filterListingType by remember { mutableStateOf("الكل") }
    var title by remember { mutableStateOf("") }
    var propertyType by remember { mutableStateOf("شقة") }
    var propertyTypeExpanded by remember { mutableStateOf(false) }
    var listingType by remember { mutableStateOf("بيع") }
    var address by remember { mutableStateOf("") }
    var areaM2 by remember { mutableStateOf("") }
    var floor by remember { mutableStateOf("") }
    var finishing by remember { mutableStateOf("") }
    var deedType by remember { mutableStateOf("") }
    var price by remember { mutableStateOf("") }
    var propertyCurrency by remember { mutableStateOf("") }
    var propertyValidationMessage by remember { mutableStateOf("") }
    var selectedProperty by remember { mutableStateOf<JSONObject?>(null) }
    var description by remember { mutableStateOf("") }
    var contactPhone by remember { mutableStateOf("") }
    var governorate by remember { mutableStateOf("حماة") }
    var city by remember { mutableStateOf("حماة") }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var showPublishForm by remember { mutableStateOf(false) }
    var propertyImages by remember { mutableStateOf(listOf<String>()) }
    val scope = rememberCoroutineScope()
    val titleFocusRequester = remember { FocusRequester() }
    val priceFocusRequester = remember { FocusRequester() }
    val currencyFocusRequester = remember { FocusRequester() }
    val contactFocusRequester = remember { FocusRequester() }
    val propertyImagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
        scope.launch {
            propertyImages = withContext(Dispatchers.IO) {
                uris.take(8).mapNotNull { uri ->
                    runCatching {
                        context.contentResolver.openInputStream(uri)?.use { stream ->
                            val bitmap = BitmapFactory.decodeStream(stream)
                            val factor = minOf(1f, 1024f / maxOf(bitmap.width, bitmap.height))
                            val scaled = if (factor < 1f) Bitmap.createScaledBitmap(bitmap, (bitmap.width * factor).toInt(), (bitmap.height * factor).toInt(), true) else bitmap
                            val output = ByteArrayOutputStream()
                            scaled.compress(Bitmap.CompressFormat.JPEG, 58, output)
                            "data:image/jpeg;base64," + Base64.encodeToString(output.toByteArray(), Base64.NO_WRAP)
                        }
                    }.getOrNull()?.takeIf { it.isNotBlank() }
                }
            }
            if (propertyImages.size < uris.size) message = "تم تجهيز الصور القابلة للقراءة فقط. الحد الأقصى 8 صور."
        }
    }
    suspend fun load(term: String) {
        loading = true
        val result = AqariApi.marketProperties(context, term)
        properties.clear()
        val rows = result.optJSONArray("properties") ?: JSONArray()
        for (i in 0 until rows.length()) rows.optJSONObject(i)?.let { properties.add(it) }
        error = result.optString("_error")
        loading = false
    }
    val filteredProperties = properties.filter { property ->
        (filterGovernorate.isBlank() || property.optString("governorate") == filterGovernorate) &&
        (filterPropertyType == "الكل" || property.optString("property_type").contains(filterPropertyType, ignoreCase = true)) &&
        (filterListingType == "الكل" || property.optString("listing_type").contains(filterListingType, ignoreCase = true))
    }
    LaunchedEffect(Unit) { load("") }

    selectedProperty?.let { property ->
        val images = property.optJSONArray("images") ?: JSONArray()
        val detailRows = listOf(
            "نوع العقار" to property.optString("property_type"),
            "نوع العرض" to property.optString("listing_type"),
            "المحافظة" to property.optString("governorate"),
            "المدينة" to property.optString("city"),
            "العنوان" to property.optString("address"),
            "المساحة" to property.optString("area_m2").let { if (it.isBlank() || it == "null") "" else it + " م²" },
            "الطابق" to property.optString("floor"),
            "الإكساء" to property.optString("finishing"),
            "نوع الملكية" to property.optString("deed_type"),
            "تفاصيل العقار" to property.optString("description")
        ).filter { it.second.isNotBlank() && it.second != "null" }
        AlertDialog(
            onDismissRequest = { selectedProperty = null },
            shape = RoundedCornerShape(26.dp),
            containerColor = MaterialTheme.colorScheme.surface,
            title = {
                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Text("بطاقة العقار", color = AqariGold, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Text(property.optString("title"), color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
                    Text(
                        listOf(property.optString("property_type"), property.optString("listing_type"), property.optString("city"))
                            .filter { it.isNotBlank() }.joinToString("  •  "),
                        color = AqariGold, fontSize = 11.sp
                    )
                }
            },
            text = {
                Column(
                    Modifier.heightIn(max = 540.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(11.dp)
                ) {
                    if (images.length() > 0) {
                        LazyRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(horizontal = 2.dp)
                        ) {
                            items(images.length()) { imageIndex ->
                                MarketPropertyImage(
                                    raw = images.optString(imageIndex),
                                    contentDescription = "صورة العقار " + (imageIndex + 1) + " من " + images.length(),
                                    modifier = Modifier.width(300.dp).height(210.dp).clip(RoundedCornerShape(18.dp))
                                )
                            }
                        }
                        if (images.length() > 1) {
                            Text("اسحب الصور يميناً ويساراً لعرض بقية الصور", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp)
                        }
                    }
                    Card(colors = CardDefaults.cardColors(containerColor = AqariGold.copy(alpha = 0.10f)), shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, AqariGold.copy(alpha = 0.22f))) {
                        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("السعر المطلوب", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                            Text(
                                formatCurrencyAmount(property.optString("price"), property.optString("currency")) + " " + currencyLabel(property.optString("currency")),
                                color = AqariGold, fontSize = 21.sp, fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }
                    detailRows.forEach { (label, value) ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)),
                            shape = RoundedCornerShape(12.dp)
                        , border = BorderStroke(1.dp, AqariGold.copy(alpha = 0.22f))) {
                            Column(Modifier.fillMaxWidth().padding(11.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(label, color = AqariGold, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                Text(value, color = MaterialTheme.colorScheme.onSurface, fontSize = 13.sp, lineHeight = 19.sp)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    TextButton(onClick = {
                        scope.launch {
                            try {
                                val contact = AqariApi.contactProperty(context, property.optLong("id"), "call")
                                val phone = normalizeMarketContactPhone(contact.optString("phone").ifBlank { contact.optString("whatsapp") })
                                if (contact.optBoolean("success") && phone.isNotBlank()) {
                                    openPhoneDialer(context, phone)
                                } else {
                                    error = contact.optString("_error").ifBlank { contact.optString("error", "تعذر جلب رقم الاتصال حالياً.") }
                                }
                            } catch (e: Exception) {
                                error = "تعذر تنفيذ الاتصال حالياً. تحقق من الإنترنت وحاول مجدداً."
                            }
                        }
                    }) { Text("اتصال", color = AqariGold) }
                    TextButton(onClick = {
                        scope.launch {
                            try {
                                val contact = AqariApi.contactProperty(context, property.optLong("id"), "whatsapp")
                                val phone = normalizeMarketContactPhone(contact.optString("whatsapp").ifBlank { contact.optString("phone") })
                                if (contact.optBoolean("success") && phone.isNotBlank()) {
                                    val priceText = formatCurrencyAmount(property.optString("price"), property.optString("currency")) +
                                        " " + currencyLabel(property.optString("currency"))
                                    val details = buildList {
                                        add("العنوان: " + property.optString("title").ifBlank { "إعلان عقاري" })
                                        add("السعر: $priceText")
                                        detailRows.forEach { (label, value) -> add("$label: $value") }
                                        val extras = property.optJSONObject("additional_details") ?: property.optJSONObject("extra_details")
                                        extras?.keys()?.forEach { key ->
                                            val value = extras.optString(key)
                                            if (value.isNotBlank() && value != "null") add("$key: $value")
                                        }
                                    }
                                    val whatsappMessage = "مرحباً، شفت إعلانك على عقاري AI، وحابب استفسر عنه.\n\nتفاصيل الإعلان:\n" +
                                        details.distinct().joinToString("\n")
                                    openWhatsAppChat(context, phone, whatsappMessage)
                                } else {
                                    error = contact.optString("_error").ifBlank { contact.optString("error", "تعذر جلب رقم واتساب حالياً.") }
                                }
                            } catch (e: Exception) {
                                error = "تعذر فتح واتساب حالياً. تحقق من الإنترنت وحاول مجدداً."
                            }
                        }
                    }) { Text("واتساب", color = AqariGold) }
                    TextButton(onClick = { selectedProperty = null }) { Text("إغلاق") }
                }
            }
        )
    }
    if (showPublishForm && role == AccountRole.BUSINESS) {
        AlertDialog(
            onDismissRequest = { if (!busy) showPublishForm = false },
            shape = RoundedCornerShape(26.dp),
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("نشر عقار جديد", color = AqariGold, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp) },
            text = {
                Column(Modifier.fillMaxWidth().heightIn(max = 560.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (!commercialActivated) {
                        Text("يجب تفعيل العضوية التجارية بكود معتمد قبل النشر.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                    } else {

                        OutlinedTextField(title, { title = it }, modifier = Modifier.fillMaxWidth().focusRequester(titleFocusRequester), label = { Text("عنوان الإعلان") })
                        ExposedDropdownMenuBox(expanded = propertyTypeExpanded, onExpandedChange = { propertyTypeExpanded = !propertyTypeExpanded }) {
                            OutlinedTextField(value = propertyType, onValueChange = {}, readOnly = true, modifier = Modifier.menuAnchor().fillMaxWidth(), label = { Text("نوع العقار") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = propertyTypeExpanded) })
                            ExposedDropdownMenu(expanded = propertyTypeExpanded, onDismissRequest = { propertyTypeExpanded = false }) {
                                listOf("شقة", "منزل مستقل", "محل", "مكتب", "أرض زراعية", "أرض قابلة للبناء", "أرض معدّة للبناء", "فيلا", "مزرعة", "مستودع").forEach { option ->
                                    DropdownMenuItem(text = { Text(option) }, onClick = { propertyType = option; propertyTypeExpanded = false })
                                }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(selected = listingType == "بيع", onClick = { listingType = "بيع" }, label = { Text("بيع") })
                            FilterChip(selected = listingType == "إيجار", onClick = { listingType = "إيجار" }, label = { Text("إيجار") })
                        }
                        GovernoratePicker(governorate, { governorate = it }, "المحافظة")
                        OutlinedTextField(city, { city = it }, modifier = Modifier.fillMaxWidth(), label = { Text("المدينة") })
                        OutlinedTextField(address, { address = it }, modifier = Modifier.fillMaxWidth(), label = { Text("العنوان التفصيلي") })
                        OutlinedTextField(areaM2, { areaM2 = it }, modifier = Modifier.fillMaxWidth(), label = { Text("المساحة بالمتر المربع") })
                        OutlinedTextField(floor, { floor = it }, modifier = Modifier.fillMaxWidth(), label = { Text("الطابق") })
                        OutlinedTextField(finishing, { finishing = it }, modifier = Modifier.fillMaxWidth(), label = { Text("الإكساء") })
                        OutlinedTextField(deedType, { deedType = it }, modifier = Modifier.fillMaxWidth(), label = { Text("نوع الملكية / السند") })
                        OutlinedButton(onClick = { propertyImagePicker.launch("image/*") }, modifier = Modifier.fillMaxWidth()) { Text("إضافة صور العقار (${propertyImages.size}/8)") }
                        if (propertyImages.isNotEmpty()) {
                            Text("تم تجهيز ${propertyImages.size} صورة للفحص الذكي.", color = AqariGold, fontSize = 11.sp)
                            TextButton(onClick = { propertyImages = emptyList() }) { Text("إزالة الصور") }
                        }
                        OutlinedTextField(price, { price = it }, modifier = Modifier.fillMaxWidth().focusRequester(priceFocusRequester), label = { Text("السعر") })
                        Text("اختر العملة — الاختيار إلزامي", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                        Row(modifier = Modifier.focusRequester(currencyFocusRequester).focusable(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(selected = propertyCurrency == "SYP_NEW", onClick = { propertyCurrency = "SYP_NEW" }, label = { Text("ليرة سورية جديدة") })
                            FilterChip(selected = propertyCurrency == "SYP", onClick = { propertyCurrency = "SYP" }, label = { Text("ليرة سورية قديمة") })
                        }
                        OutlinedTextField(contactPhone, { contactPhone = it }, modifier = Modifier.fillMaxWidth().focusRequester(contactFocusRequester), label = { Text("رقم التواصل") })
                        OutlinedTextField(description, { description = it }, modifier = Modifier.fillMaxWidth(), label = { Text("تفاصيل العقار") }, minLines = 3)
                        if (message.isNotBlank()) Text(message, color = AqariGold, fontSize = 12.sp)
                        if (propertyValidationMessage.isNotBlank()) {
                            Text(propertyValidationMessage, color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                        }
                        Button(enabled = !busy, modifier = Modifier.fillMaxWidth(), onClick = {
                            val missing = when {
                                title.isBlank() -> "title"
                                price.toDoubleOrNull()?.let { it > 0 } != true -> "price"
                                propertyCurrency.isBlank() -> "currency"
                                contactPhone.isBlank() -> "contact"
                                else -> ""
                            }
                            if (missing.isNotBlank()) {
                                propertyValidationMessage = when (missing) {
                                    "title" -> "يرجى إدخال عنوان الإعلان."
                                    "price" -> "يرجى إدخال سعر صحيح للعقار."
                                    "currency" -> "يرجى اختيار العملة قبل إرسال الإعلان."
                                    else -> "يرجى إدخال رقم التواصل."
                                }
                                when (missing) {
                                    "title" -> titleFocusRequester.requestFocus()
                                    "price" -> priceFocusRequester.requestFocus()
                                    "currency" -> currencyFocusRequester.requestFocus()
                                    "contact" -> contactFocusRequester.requestFocus()
                                }
                            } else {
                                propertyValidationMessage = ""
                                scope.launch {
                                    busy = true
                                val body = JSONObject().put("title", title).put("property_type", propertyType).put("listing_type", listingType)
                                    .put("governorate", governorate).put("city", city).put("address", address)
                                    .put("area_m2", areaM2.toDoubleOrNull()).put("floor", floor).put("finishing", finishing).put("deed_type", deedType)
                                    .put("price", price.toDoubleOrNull()).put("currency", propertyCurrency).put("description", description)
                                    .put("contact_name", "").put("contact_phone", AqariApi.normalizePhone(contactPhone))
                                    .put("whatsapp", AqariApi.normalizePhone(contactPhone)).put("images", JSONArray().apply { propertyImages.forEach { put(it) } })
                                val result = AqariApi.publishProperty(context, body)
                                message = result.optString("message", result.optString("_error", "تعذر إرسال الإعلان"))
                                if (result.optBoolean("success")) { title = ""; price = ""; propertyCurrency = ""; description = ""; contactPhone = ""; address = ""; areaM2 = ""; floor = ""; finishing = ""; deedType = ""; propertyImages = emptyList(); showPublishForm = false; load("") }
                                    busy = false
                                }
                            }
                        }) { Text(if (busy) "جار الإرسال..." else "إرسال الإعلان للفحص الذكي") }
                        
                    }
                }
            },
            confirmButton = { TextButton(enabled = !busy, onClick = { if (!busy) showPublishForm = false }) { Text("إغلاق", color = AqariGold) } }
        )
    }
    LazyColumn(modifier = Modifier.fillMaxSize().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
        item { Text("السوق العقاري", color = AqariGold, fontSize = 25.sp, fontWeight = FontWeight.Bold) }
        item {
            Button(
                onClick = { if (role == AccountRole.PERSONAL) onPublish() else showPublishForm = true },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp)
            ) {
                Icon(Icons.Outlined.AddHome, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("نشر عقار")
            }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(query, { query = it }, modifier = Modifier.weight(1f), label = { Text("ابحث بالعقار أو المحافظة") }, singleLine = true)
                Spacer(Modifier.width(8.dp))
                Button(onClick = { scope.launch { load(query) } }) { Text("بحث") }
            }
        }

        if (loading) item { Text("جار تحميل العقارات...", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        if (error.isNotBlank()) item { Text(error, color = MaterialTheme.colorScheme.error) }
        if (!loading && filteredProperties.isEmpty() && error.isBlank()) item { Text("لا توجد عقارات منشورة مطابقة للفلاتر الحالية.", color = MaterialTheme.colorScheme.onSurfaceVariant) }

        items((filteredProperties.size + 1) / 2) { rowIndex ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top) {
                filteredProperties.drop(rowIndex * 2).take(2).forEach { p ->
                    Card(
                        modifier = Modifier.weight(1f).clickable { selectedProperty = p },
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = RoundedCornerShape(17.dp),
                        border = BorderStroke(1.dp, AqariGold.copy(alpha = 0.28f)),
                        elevation = CardDefaults.cardElevation(3.dp)
                    ) {
                        Column(Modifier.fillMaxWidth().padding(9.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            val photoArray = p.optJSONArray("images") ?: JSONArray()
                            if (photoArray.length() > 0) {
                                MarketPropertyImage(
                                    raw = photoArray.optString(0),
                                    contentDescription = "صورة العقار",
                                    modifier = Modifier.fillMaxWidth().height(112.dp).clip(RoundedCornerShape(12.dp))
                                )
                            }
                            Text(p.optString("title").ifBlank { "عقار للبيع" }, color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 2)
                            Text(listOf(p.optString("property_type"), p.optString("city"), p.optString("governorate"))
                                .filter { it.isNotBlank() }.distinct().joinToString(" · "),
                                color = AqariGold, fontSize = 10.sp, maxLines = 1)
                            Text(formatCurrencyAmount(p.optString("price"), p.optString("currency")) + " " + currencyLabel(p.optString("currency")),
                                color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1)
                            Text("المساحة: " + p.optString("area_m2", "غير محددة") + " م²",
                                color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp, maxLines = 1)
                            Text("عرض البطاقة والتفاصيل", color = AqariGold, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
                if (filteredProperties.drop(rowIndex * 2).take(2).size == 1) Spacer(Modifier.weight(1f))
            }
        }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), shape = RoundedCornerShape(18.dp), border = BorderStroke(1.dp, AqariGold.copy(alpha = 0.22f))) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    Text("إضافة عقار / نشر إعلان", color = AqariGold, fontWeight = FontWeight.Bold)
                    if (role == AccountRole.PERSONAL) {
                        Text("حسابك الشخصي يتيح التصفح وإنشاء الطلبات. للانتقال إلى نشر العقارات، يلزم ترقية الحساب إلى العضوية التجارية وتفعيل الاشتراك.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                    } else if (!commercialActivated) {
                        Text("يجب تفعيل العضوية التجارية بكود معتمد قبل النشر.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                    } else {
                        
                    }
                }
            }
        }
    }
}

@Composable
private fun OfficesPage(context: Context) {
    val offices = remember { mutableStateListOf<JSONObject>() }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf("") }
    var search by remember { mutableStateOf("") }
    var governorate by remember { mutableStateOf("") }
    var expandedOfficeKey by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    suspend fun reload(region: String) {
        loading = true
        offices.clear()
        val result = AqariApi.agencies(context, region)
        val rows = result.optJSONArray("agencies") ?: JSONArray()
        for (i in 0 until rows.length()) rows.optJSONObject(i)?.let { offices.add(it) }
        error = result.optString("_error")
        loading = false
    }
    LaunchedEffect(governorate) { reload(governorate) }
    val filtered = offices.filter { office ->
        val text = listOf("name", "region", "address", "description", "contact_person").joinToString(" ") { office.optString(it) }
        search.isBlank() || text.contains(search.trim(), ignoreCase = true)
    }
    LazyColumn(Modifier.fillMaxSize().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
        item { Text("دليل المكاتب العقارية", color = AqariGold, fontSize = 24.sp, fontWeight = FontWeight.Bold) }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, AqariGold.copy(alpha = 0.22f))) {
                Column(Modifier.fillMaxWidth().padding(13.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    OutlinedTextField(search, { search = it }, modifier = Modifier.fillMaxWidth(), label = { Text("ابحث باسم المكتب أو المنطقة") }, singleLine = true)
                    GovernoratePicker(governorate, { governorate = it }, "فلترة المحافظة")
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(if (loading) "جار تحميل الدليل..." else "${filtered.size} مكتب", color = AqariGold, fontSize = 12.sp)
                        TextButton(onClick = { scope.launch { reload(governorate) } }) { Text("تحديث", color = AqariGold) }
                    }
                }
            }
        }
        if (loading) item { LinearProgressIndicator(Modifier.fillMaxWidth(), color = AqariGold) }
        if (error.isNotBlank()) item { Text(error, color = MaterialTheme.colorScheme.error, fontSize = 12.sp) }
        if (!loading && filtered.isEmpty() && error.isBlank()) item { Text("لا توجد مكاتب مطابقة. جرّب تغيير البحث أو المحافظة.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        items(filtered.size) { index ->
            val office = filtered[index]
            val phone = normalizeContactPhone(office.optString("phone"))
            val whatsapp = normalizeContactPhone(office.optString("whatsapp").ifBlank { office.optString("phone") })
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), shape = RoundedCornerShape(18.dp), border = BorderStroke(1.dp, AqariGold.copy(alpha = 0.22f))) {
                Column(Modifier.fillMaxWidth().padding(15.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                        val logo = office.optString("logo_url")
                        if (logo.startsWith("http")) {
                            AsyncImage(model = logo, contentDescription = "شعار ${office.optString("name")}", modifier = Modifier.size(58.dp).clip(RoundedCornerShape(14.dp)), contentScale = ContentScale.Crop)
                        } else {
                            Box(Modifier.size(58.dp).clip(RoundedCornerShape(14.dp)).background(AqariGold.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
                                Icon(Icons.Outlined.Business, null, tint = AqariGold, modifier = Modifier.size(29.dp))
                            }
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(office.optString("name").ifBlank { "مكتب عقاري" }, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            Text(office.optString("region").ifBlank { "المحافظة غير محددة" }, color = AqariGold, fontSize = 11.sp)
                        }
                        Text("موثّق", color = AqariGold, fontSize = 10.sp)
                    }
                    if (office.optString("address").isNotBlank()) Text("العنوان: ${office.optString("address")}", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp, maxLines = 2)
                    val officeKey = office.optString("id").ifBlank { office.optString("name") }
                    val detailsExpanded = expandedOfficeKey == officeKey
                    TextButton(onClick = { expandedOfficeKey = if (detailsExpanded) "" else officeKey }, contentPadding = PaddingValues(horizontal = 0.dp, vertical = 2.dp)) {
                        Text(if (detailsExpanded) "إخفاء التفاصيل" else "تفاصيل المكتب", color = AqariGold, fontSize = 11.sp)
                    }
                    if (detailsExpanded) {
                        if (office.optString("description").isNotBlank()) Text(office.optString("description"), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp, lineHeight = 19.sp)
                        if (office.optString("working_hours").isNotBlank()) Text("الدوام: ${office.optString("working_hours")}", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                        if (office.optString("contact_person").isNotBlank()) Text("المسؤول: ${office.optString("contact_person")}", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(enabled = phone.isNotBlank(), modifier = Modifier.weight(1f), onClick = {
                            openPhoneDialer(context, phone)
                        }) { Text("اتصال") }
                        Button(enabled = whatsapp.isNotBlank(), modifier = Modifier.weight(1f), onClick = {
                            openWhatsAppChat(context, whatsapp)
                        }) { Text("واتساب") }
                    }
                }
            }
        }
    }
}

@Composable
private fun NotificationsPage(context: Context, onOpenNotification: (JSONObject) -> Unit) {
    val rows = remember { mutableStateListOf<JSONObject>() }
    var error by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(true) }
    val scope = rememberCoroutineScope()
    suspend fun reload() {
        loading = true
        rows.clear()
        val result = AqariApi.notifications(context)
        val array = result.optJSONArray("notifications") ?: JSONArray()
        for (i in 0 until array.length()) array.optJSONObject(i)?.let { rows.add(it) }
        error = result.optString("_error")
        loading = false
    }
    LaunchedEffect(Unit) { reload() }
    LazyColumn(Modifier.fillMaxSize().padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Text("الإشعارات", color = AqariGold, fontSize = 24.sp, fontWeight = FontWeight.Bold) }
        item { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { scope.launch { reload() } }) { Text("تحديث") }
            OutlinedButton(onClick = { scope.launch { AqariApi.markAllNotificationsRead(context); reload() } }) { Text("تحديد الكل كمقروء") }
        } }
        if (loading) item { Text("جار تحميل الإشعارات...", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        if (error.isNotBlank()) item { Text(error, color = MaterialTheme.colorScheme.error) }
        if (!loading && rows.isEmpty() && error.isBlank()) item { Text("لا توجد إشعارات حالياً.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        items(rows.size) { i ->
            val n = rows[i]
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, AqariGold.copy(alpha = 0.22f))) {
                Column(Modifier.fillMaxWidth().clickable {
                    scope.launch {
                        AqariApi.markNotificationRead(context, n.optLong("id"))
                        n.put("read_at", "read")
                        onOpenNotification(n)
                    }
                }.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(n.optString("title"), color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
                    Text(n.optString("message"), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                    Text(n.optString("created_at"), color = AqariGold, fontSize = 10.sp)
                }
            }
        }
    }
}

@Composable
private fun AdvisorPage(context: Context) {
    data class ChatLine(val text: String, val assistant: Boolean)
    val lines = remember { mutableStateListOf<ChatLine>() }
    val savedSessions = remember { mutableStateListOf<JSONObject>() }
    val listState = rememberLazyListState()
    var currentPhone by remember { mutableStateOf("") }
    var currentSessionId by remember { mutableStateOf("") }
    var showSavedSessions by remember { mutableStateOf(false) }
    var sessionsLoading by remember { mutableStateOf(false) }
    var deleteSessionTarget by remember { mutableStateOf<JSONObject?>(null) }
    var draft by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var imageData by remember { mutableStateOf("") }
    var liveStatus by remember { mutableStateOf("المكالمة الصوتية المباشرة") }
    var liveTranscript by remember { mutableStateOf("") }
    var liveActive by remember { mutableStateOf(false) }
    var liveMuted by remember { mutableStateOf(false) }
    var showLiveCallCard by remember { mutableStateOf(false) }
    var showVoiceMenu by remember { mutableStateOf(false) }
    var liveAudioLevel by remember { mutableFloatStateOf(0f) }
    var selectedVoice by remember { mutableStateOf("Aoede") }
    var isRecording by remember { mutableStateOf(false) }
    var audioRecorder by remember { mutableStateOf<MediaRecorder?>(null) }
    var audioFile by remember { mutableStateOf<File?>(null) }
    val scope = rememberCoroutineScope()
    val contextForPicker = LocalContext.current

    suspend fun refreshSavedSessions() {
        if (currentPhone.isBlank()) return
        sessionsLoading = true
        val response = AqariApi.getChatSessions(context, currentPhone)
        savedSessions.clear()
        val rows = response.optJSONArray("sessions")
        if (rows != null) for (i in 0 until rows.length()) rows.optJSONObject(i)?.let { savedSessions.add(it) }
        if (response.has("_error")) error = response.optString("_error")
        sessionsLoading = false
    }

    suspend fun sendConversationMessage(text: String, image: String = "", audio: String = "") {
        if (busy) return
        val visibleText = when {
            audio.isNotBlank() -> "🎙️ رسالة صوتية"
            text.isNotBlank() -> text
            else -> "📷 صورة مرفقة"
        }
        lines.add(ChatLine(visibleText, false))
        draft = ""
        imageData = ""
        error = ""
        busy = true
        val history = JSONArray()
        lines.dropLast(1).takeLast(20).forEach {
            history.put(JSONObject().put("role", if (it.assistant) "assistant" else "user").put("text", it.text))
        }
        try {
            val result = AqariApi.chatMedia(context, text, image = image, audio = audio, audioMimeType = "audio/mp4", history = history)
            val reply = result.optString("reply")
            if (reply.isNotBlank()) {
                lines.add(ChatLine(reply, true))
                if (currentPhone.isNotBlank()) {
                    if (currentSessionId.isBlank()) currentSessionId = "session_" + System.currentTimeMillis()
                    val savedHistory = JSONArray()
                    lines.forEach { savedHistory.put(JSONObject().put("role", if (it.assistant) "assistant" else "user").put("text", it.text)) }
                    val title = lines.firstOrNull { !it.assistant }?.text?.take(35)?.ifBlank { "محادثة عقارية" } ?: "محادثة عقارية"
                    val saved = AqariApi.saveChatSession(context, currentPhone, currentSessionId, savedHistory, title)
                    if (saved.optBoolean("success")) refreshSavedSessions()
                    else error = saved.optString("_error", saved.optString("error", "تعذر حفظ المحادثة"))
                }
            } else error = result.optString("_error", result.optString("error", "تعذر الحصول على رد"))
        } catch (exception: Exception) {
            error = exception.message ?: "تعذر الاتصال بالمستشار القانوني"
        } finally {
            busy = false
        }
    }

    fun startVoiceNoteRecording() {
        if (isRecording || busy) return
        try {
            val file = File(context.cacheDir, "aqari-voice-${System.currentTimeMillis()}.m4a")
            val recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) MediaRecorder(context) else MediaRecorder()
            recorder.setAudioSource(MediaRecorder.AudioSource.MIC)
            recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            recorder.setAudioEncodingBitRate(96000)
            recorder.setAudioSamplingRate(44100)
            recorder.setOutputFile(file.absolutePath)
            recorder.prepare()
            recorder.start()
            audioFile = file
            audioRecorder = recorder
            isRecording = true
            error = ""
        } catch (exception: Exception) {
            runCatching { audioRecorder?.release() }
            audioRecorder = null
            isRecording = false
            error = exception.message ?: "تعذر بدء التسجيل الصوتي"
        }
    }

    fun finishVoiceNoteRecording(send: Boolean) {
        val recorder = audioRecorder
        val file = audioFile
        audioRecorder = null
        audioFile = null
        isRecording = false
        if (recorder != null) {
            runCatching { recorder.stop() }
            runCatching { recorder.reset() }
            runCatching { recorder.release() }
        }
        if (!send || file == null || !file.exists() || file.length() == 0L) {
            file?.delete()
            if (send) error = "التسجيل قصير جداً أو لم يلتقط صوتاً."
            return
        }
        scope.launch {
            try {
                val encoded = withContext(Dispatchers.IO) { Base64.encodeToString(file.readBytes(), Base64.NO_WRAP) }
                sendConversationMessage("", audio = encoded)
            } catch (exception: Exception) {
                error = exception.message ?: "تعذر تجهيز التسجيل الصوتي"
            } finally {
                file.delete()
            }
        }
    }

    suspend fun loadSavedSession(session: JSONObject) {
        val id = session.optString("id")
        val response = AqariApi.getSavedChat(context, currentPhone, id)
        val history = response.optJSONArray("history")
        if (history == null) {
            error = response.optString("_error", response.optString("error", "تعذر فتح المحادثة"))
        } else {
            lines.clear()
            for (i in 0 until history.length()) {
                val row = history.optJSONObject(i) ?: continue
                val text = row.optString("text")
                if (text.isNotBlank()) lines.add(ChatLine(text, row.optString("role") == "assistant"))
            }
            currentSessionId = id
            showSavedSessions = false
            error = ""
        }
    }

    LaunchedEffect(AqariApi.hasSession(context)) {
        if (AqariApi.hasSession(context)) {
            val profile = AqariApi.profile(context)
            currentPhone = profile.optString("phone")
            if (currentPhone.isNotBlank()) refreshSavedSessions()
        } else {
            currentPhone = ""
            currentSessionId = ""
            savedSessions.clear()
        }
    }
    LaunchedEffect(lines.size, busy) {
        if (lines.isNotEmpty()) listState.animateScrollToItem(lines.lastIndex)
    }

    val liveClient = remember(context) {
        LiveVoiceClient(context,
            onStatus = { liveStatus = it },
            onTranscript = { liveTranscript = it },
            onError = { liveStatus = it; liveActive = false },
            onAudioLevel = { liveAudioLevel = it }
        )
    }
    val livePermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) scope.launch {
            runCatching { liveClient.start(selectedVoice); liveActive = true }
                .onFailure { liveStatus = it.message ?: "تعذر بدء المكالمة" }
        } else liveStatus = "لم يتم منح إذن الميكروفون."
    }
    val voiceNotePermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        error = if (granted) "تم السماح بالميكروفون. اضغط مطولاً مجدداً لبدء التسجيل." else "يجب السماح باستخدام الميكروفون لتسجيل الرسائل الصوتية."
    }
    DisposableEffect(liveClient) { onDispose { liveClient.stop() } }
    DisposableEffect(Unit) {
        onDispose {
            runCatching { audioRecorder?.stop() }
            runCatching { audioRecorder?.release() }
            audioFile?.delete()
        }
    }
    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) scope.launch {
            val prepared = withContext(Dispatchers.IO) {
                runCatching {
                    contextForPicker.contentResolver.openInputStream(uri)?.use { stream ->
                        val bitmap = BitmapFactory.decodeStream(stream)
                        val scaled = if (bitmap.width > 1600 || bitmap.height > 1600) {
                            val factor = minOf(1600f / bitmap.width, 1600f / bitmap.height)
                            Bitmap.createScaledBitmap(bitmap, (bitmap.width * factor).toInt(), (bitmap.height * factor).toInt(), true)
                        } else bitmap
                        val output = ByteArrayOutputStream()
                        scaled.compress(Bitmap.CompressFormat.JPEG, 78, output)
                        "data:image/jpeg;base64," + Base64.encodeToString(output.toByteArray(), Base64.NO_WRAP)
                    }.orEmpty()
                }.getOrDefault("")
            }
            if (prepared.isBlank()) error = "تعذر قراءة الصورة. جرّب صورة بصيغة JPG أو PNG."
            else imageData = prepared
        }
    }
    val requestImagePermission = rememberImageAccessRequest { imagePicker.launch("image/*") }

    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("المستشار القانوني", color = AqariGold, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text("استشارات عقارية وفق القوانين السورية", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
            }
            IconButton(onClick = {
                if (currentPhone.isBlank()) error = "سجّل الدخول لحفظ المحادثات ومزامنتها بين أجهزتك."
                else { showSavedSessions = true; scope.launch { refreshSavedSessions() } }
            }) { Icon(Icons.Outlined.History, contentDescription = "المحادثات السابقة", tint = AqariGold) }
            IconButton(onClick = { showLiveCallCard = true }) {
                Icon(Icons.Outlined.Call, contentDescription = "فتح المكالمة الصوتية", tint = AqariGold)
            }
        }
        if (showSavedSessions) {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), shape = RoundedCornerShape(13.dp), border = BorderStroke(1.dp, AqariGold.copy(alpha = 0.22f))) {
                Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("المحادثات السابقة", color = AqariGold, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        TextButton(onClick = { showSavedSessions = false }) { Text("إغلاق") }
                    }
                    if (sessionsLoading) LinearProgressIndicator(Modifier.fillMaxWidth(), color = AqariGold)
                    if (!sessionsLoading && savedSessions.isEmpty()) Text("لا توجد محادثات محفوظة.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                    savedSessions.take(5).forEach { session ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton(modifier = Modifier.weight(1f), onClick = { scope.launch { loadSavedSession(session) } }) {
                                Text(session.optString("title", "محادثة عقارية"), color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
                            }
                            IconButton(onClick = { deleteSessionTarget = session }) {
                                Icon(Icons.Outlined.Delete, contentDescription = "حذف المحادثة", tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }
        if (lines.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Icon(Icons.Outlined.Gavel, null, tint = AqariGold, modifier = Modifier.size(38.dp))
                    Text("أهلاً بك في المستشار القانوني", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
                    Text("اكتب سؤالك العقاري السوري أو أرفق صورة وثيقة.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp, textAlign = TextAlign.Center)
                }
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(9.dp),
                contentPadding = PaddingValues(vertical = 12.dp)
            ) {
                items(lines.size) { index ->
                    val line = lines[index]
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (line.assistant) Arrangement.Start else Arrangement.End) {
                        Card(
                            modifier = Modifier.fillMaxWidth(0.88f),
                            colors = CardDefaults.cardColors(containerColor = if (line.assistant) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surfaceVariant),
                            shape = RoundedCornerShape(16.dp)
                        , border = BorderStroke(1.dp, AqariGold.copy(alpha = 0.22f))) {
                            Text(line.text, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.fillMaxWidth().padding(13.dp), lineHeight = 21.sp)
                        }
                    }
                }
                if (busy) item {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start, verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(17.dp), color = AqariGold, strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("المستشار يراجع سؤالك...", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                    }
                }
            }
        }
        if (imageData.isNotBlank()) {
            Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                AsyncImage(model = imageData, contentDescription = "الصورة المرفقة", modifier = Modifier.size(64.dp).clip(RoundedCornerShape(9.dp)), contentScale = ContentScale.Crop)
                TextButton(onClick = { imageData = "" }) { Text("إزالة الصورة", color = MaterialTheme.colorScheme.error) }
            }
        }
        if (isRecording) Text("● جارٍ التسجيل — ارفع إصبعك لإرسال الرسالة الصوتية", color = AqariGold, fontSize = 11.sp, modifier = Modifier.padding(start = 8.dp, bottom = 5.dp))
        if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error, fontSize = 11.sp, modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp))
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), shape = RoundedCornerShape(18.dp), border = BorderStroke(1.dp, AqariGold.copy(alpha = 0.22f))) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 7.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                IconButton(enabled = !busy && (draft.isNotBlank() || imageData.isNotBlank()), onClick = {
                    scope.launch { sendConversationMessage(draft.trim(), image = imageData) }
                }) { Icon(Icons.Outlined.Send, contentDescription = "إرسال", tint = AqariGold) }
                Box(
                    Modifier.size(44.dp).clip(CircleShape).background(if (isRecording) MaterialTheme.colorScheme.error else AqariGold.copy(alpha = 0.18f))
                        .pointerInput(busy) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                val longPress = awaitLongPressOrCancellation(down.id)
                                if (longPress != null) {
                                    if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) startVoiceNoteRecording()
                                    else voiceNotePermission.launch(Manifest.permission.RECORD_AUDIO)
                                    val released = waitForUpOrCancellation()
                                    finishVoiceNoteRecording(released != null)
                                }
                            }
                        },
                    contentAlignment = Alignment.Center
                ) { Icon(Icons.Outlined.Mic, contentDescription = "اضغط مطولاً لتسجيل رسالة صوتية", tint = if (isRecording) Color.White else AqariGold) }
                OutlinedTextField(
                    value = draft, onValueChange = { draft = it },
                    modifier = Modifier.weight(1f),
                    placeholder = { Text("اكتب رسالتك...") }, maxLines = 4, enabled = !busy
                )
                IconButton(enabled = !busy, onClick = { requestImagePermission() }) {
                    Icon(Icons.Outlined.Image, contentDescription = "إرفاق صورة", tint = AqariGold)
                }
            }
        }
        Text("اضغط مطولاً على الميكروفون، وعند رفع إصبعك تُرسل الرسالة الصوتية.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 9.sp, modifier = Modifier.fillMaxWidth().padding(top = 4.dp), textAlign = TextAlign.Center)
    }

    if (showLiveCallCard) {
        androidx.compose.ui.window.Dialog(onDismissRequest = { if (!liveActive) showLiveCallCard = false }) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(26.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, AqariGold.copy(alpha = 0.6f))
            ) {
                Column(Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("المستشار العقاري الصوتي", color = AqariGold, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        IconButton(onClick = { if (liveActive) { liveClient.stop(); liveActive = false }; showLiveCallCard = false }) {
                            Icon(Icons.Outlined.Close, contentDescription = "إغلاق", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Text(liveStatus, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp, textAlign = TextAlign.Center)
                    Box(Modifier.size(220.dp), contentAlignment = Alignment.Center) {
                        Canvas(Modifier.fillMaxSize()) {
                            val center = Offset(size.width / 2f, size.height / 2f)
                            val radius = size.minDimension * 0.24f + liveAudioLevel * 32.dp.toPx()
                            for (i in 0..3) {
                                drawCircle(
                                    color = AqariGold.copy(alpha = if (liveAudioLevel > 0.025f) 0.25f - i * 0.025f else 0.09f - i * 0.01f),
                                    radius = radius + i * 14.dp.toPx() + liveAudioLevel * 22.dp.toPx(),
                                    center = center,
                                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.6.dp.toPx())
                                )
                            }
                            val cx = center.x
                            val cy = center.y
                            val sw = 4.dp.toPx()
                            drawLine(AqariGold, Offset(cx, cy - 58.dp.toPx()), Offset(cx, cy + 42.dp.toPx()), sw)
                            drawLine(AqariGold, Offset(cx - 54.dp.toPx(), cy - 35.dp.toPx()), Offset(cx + 54.dp.toPx(), cy - 35.dp.toPx()), sw)
                            drawLine(AqariGold, Offset(cx, cy - 58.dp.toPx()), Offset(cx - 13.dp.toPx(), cy - 48.dp.toPx()), sw)
                            drawLine(AqariGold, Offset(cx, cy - 58.dp.toPx()), Offset(cx + 13.dp.toPx(), cy - 48.dp.toPx()), sw)
                            for (side in listOf(-1f, 1f)) {
                                val x = cx + side * 43.dp.toPx()
                                drawLine(AqariGold, Offset(x, cy - 35.dp.toPx()), Offset(x - side * 14.dp.toPx(), cy + 3.dp.toPx()), sw * 0.72f)
                                drawLine(AqariGold, Offset(x, cy - 35.dp.toPx()), Offset(x + side * 14.dp.toPx(), cy + 3.dp.toPx()), sw * 0.72f)
                                drawArc(AqariGold, 0f, 180f, false, Offset(x - 23.dp.toPx(), cy - 2.dp.toPx()), androidx.compose.ui.geometry.Size(46.dp.toPx(), 22.dp.toPx()), style = androidx.compose.ui.graphics.drawscope.Stroke(sw))
                            }
                            drawLine(AqariGold, Offset(cx - 29.dp.toPx(), cy + 43.dp.toPx()), Offset(cx + 29.dp.toPx(), cy + 43.dp.toPx()), sw)
                            drawCircle(AqariGold, 5.dp.toPx(), Offset(cx, cy - 58.dp.toPx()))
                        }
                    }
                    Box {
                        OutlinedButton(onClick = { showVoiceMenu = true }, border = androidx.compose.foundation.BorderStroke(1.dp, AqariGold), colors = ButtonDefaults.outlinedButtonColors(contentColor = AqariGold)) {
                            Icon(Icons.Outlined.RecordVoiceOver, null)
                            Spacer(Modifier.width(7.dp))
                            Text(LIVE_VOICE_OPTIONS.firstOrNull { it.first == selectedVoice }?.second ?: selectedVoice)
                            Icon(Icons.Outlined.ExpandMore, null)
                        }
                        DropdownMenu(
                            expanded = showVoiceMenu,
                            onDismissRequest = { showVoiceMenu = false },
                            modifier = Modifier.background(MaterialTheme.colorScheme.surfaceVariant),
                            containerColor = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            LIVE_VOICE_OPTIONS.forEach { (voice, label) ->
                                DropdownMenuItem(
                                    text = { Text(label, color = if (selectedVoice == voice) AqariGold else MaterialTheme.colorScheme.onSurface) },
                                    onClick = { selectedVoice = voice; showVoiceMenu = false },
                                    leadingIcon = { if (selectedVoice == voice) Icon(Icons.Outlined.Check, null, tint = AqariGold) }
                                )
                            }
                        }
                    }
                    if (liveTranscript.isNotBlank()) Text(liveTranscript, color = MaterialTheme.colorScheme.onSurface, fontSize = 11.sp, textAlign = TextAlign.Center, maxLines = 4)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                        OutlinedButton(modifier = Modifier.weight(1f), enabled = liveActive, onClick = { liveMuted = !liveMuted; liveClient.setMuted(liveMuted) }) {
                            Text(if (liveMuted) "إلغاء الكتم" else "كتم المايك")
                        }
                        Button(
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = if (liveActive) Color(0xFF8B3434) else AqariGold),
                            onClick = {
                                if (liveActive) { liveClient.stop(); liveActive = false }
                                else if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                                    scope.launch {
                                        runCatching { liveClient.start(selectedVoice); liveActive = true }
                                            .onFailure { liveStatus = it.message ?: "تعذر بدء المكالمة" }
                                    }
                                } else livePermission.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        ) { Text(if (liveActive) "إنهاء المكالمة" else "ابدأ المكالمة", color = AqariBlack) }
                    }
                }
            }
        }
    }

    if (deleteSessionTarget != null) {
        AlertDialog(
            onDismissRequest = { deleteSessionTarget = null },
            title = { Text("حذف المحادثة؟", color = AqariGold) },
            text = { Text("سيتم حذف المحادثة المحفوظة من حسابك.", color = MaterialTheme.colorScheme.onSurface) },
            confirmButton = {
                TextButton(onClick = {
                    val target = deleteSessionTarget
                    deleteSessionTarget = null
                    if (target != null) scope.launch {
                        val id = target.optString("id")
                        val response = AqariApi.deleteChatSession(context, currentPhone, id)
                        if (response.optBoolean("success")) {
                            if (currentSessionId == id) { currentSessionId = ""; lines.clear() }
                            refreshSavedSessions()
                        } else error = response.optString("_error", response.optString("error", "تعذر حذف المحادثة"))
                    }
                }) { Text("حذف", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { deleteSessionTarget = null }) { Text("إلغاء") } },
            containerColor = MaterialTheme.colorScheme.surface
        )
    }
}

@Composable
private fun LegalToolsPage(onOpen: (AppPage) -> Unit) {
    LazyColumn(Modifier.fillMaxSize().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Text("الأدوات العقارية القانونية", color = AqariGold, fontSize = 24.sp, fontWeight = FontWeight.Bold) }
        item { Text("أدوات مساعدة لمراجعة البيانات والاستعداد قبل إتمام الاتفاق.", color = MaterialTheme.colorScheme.onSurfaceVariant, lineHeight = 22.sp) }
        item {
            listOf(
                AppPage.CONTRACT_COMPARE to "قارن بيانات العقارين والبنود الأساسية قبل اتخاذ القرار.",
                AppPage.CHECKLIST to "تحقق من أهم النقاط القانونية والفنية قبل الشراء أو الاستئجار.",
                AppPage.CONTRACT_DRAFTS to "أنشئ مسودة أولية قابلة للمراجعة والتعبئة."
            ).forEach { (destination, description) ->
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp), border = BorderStroke(1.dp, AqariGold.copy(alpha = 0.22f))) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(destination.title, color = AqariGold, fontWeight = FontWeight.Bold)
                        Text(description, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                        Button(onClick = { onOpen(destination) }, modifier = Modifier.fillMaxWidth()) { Text("فتح الأداة") }
                    }
                }
            }
        }
    }
}

@Composable
private fun ToolsPage(context: Context, focusPage: AppPage = AppPage.TOOLS) {
    // A separate route renders only its own calculator or utility.
    var exchangeData by remember { mutableStateOf<JSONObject?>(null) }
    var exchangeError by remember { mutableStateOf("") }
    var exchangeLoading by remember { mutableStateOf(false) }
    var convertAmount by remember { mutableStateOf("1") }
    var conversionMode by remember { mutableStateOf("usd_to_syp") }
    var useOfficialRate by remember { mutableStateOf(false) }
    var showOldCurrency by remember { mutableStateOf(false) }
    var adArea by remember { mutableStateOf("") }
    var adSpecs by remember { mutableStateOf("") }
    var adPrice by remember { mutableStateOf("") }
    var adResults by remember { mutableStateOf(listOf<String>()) }
    var adError by remember { mutableStateOf("") }
    var contractType by remember { mutableStateOf("عقد بيع عقار") }
    var contractDetails by remember { mutableStateOf("") }
    var contractResult by remember { mutableStateOf("") }
    var contractExportStatus by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    suspend fun loadExchangeRates() {
        exchangeLoading = true
        exchangeError = ""
        val response = runCatching { AqariApi.exchangeRates(context) }.getOrElse {
            exchangeError = it.message ?: "تعذر الاتصال بمصدر أسعار الصرف."
            exchangeLoading = false
            return
        }
        if (response.has("_error") || !response.has("marketRates")) {
            exchangeError = response.optString("_error").ifBlank { response.optString("error", "لم تصل بيانات أسعار الصرف بالشكل المتوقع.") }
        } else {
            exchangeData = response
        }
        exchangeLoading = false
    }
    LaunchedEffect(focusPage) {
        if (focusPage == AppPage.EXCHANGE) loadExchangeRates()
    }
    LazyColumn(modifier = Modifier.fillMaxSize().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Text(focusPage.title, color = AqariGold, fontSize = 24.sp, fontWeight = FontWeight.Bold) }
        if (focusPage == AppPage.CLADDING) item {
            var claddingArea by remember { mutableStateOf("") }
            var claddingLevel by remember { mutableStateOf("ordinary") }
            var claddingPrices by remember { mutableStateOf<JSONObject?>(null) }
            var claddingLoading by remember { mutableStateOf(true) }
            var claddingError by remember { mutableStateOf("") }
            var claddingOutput by remember { mutableStateOf("") }
            suspend fun refreshCladdingPrices() {
                claddingLoading = true
                claddingError = ""
                val response = runCatching { AqariApi.claddingPrices(context) }.getOrElse {
                    claddingPrices = null
                    claddingError = it.message ?: "تعذر الاتصال بخادم الأسعار."
                    claddingLoading = false
                    return
                }
                val latest = response.optJSONObject("prices")
                if (response.has("_error") || latest == null) {
                    claddingPrices = null
                    claddingError = response.optString("_error", response.optString("error", "تعذر تحميل الأسعار المحدثة."))
                } else {
                    claddingPrices = latest
                    claddingOutput = ""
                }
                claddingLoading = false
            }
            LaunchedEffect(focusPage) {
                if (focusPage == AppPage.CLADDING) {
                    refreshCladdingPrices()
                    while (true) {
                        delay(20_000)
                        refreshCladdingPrices()
                    }
                }
            }
            val levelNames = listOf(
                "ordinary" to "عادي",
                "medium" to "متوسط",
                "premium" to "ممتاز",
                "super_deluxe" to "سوبر ديلوكس"
            )
            val selectedPrice = claddingPrices?.optJSONObject(claddingLevel)
            val currencyCode = selectedPrice?.optString("currency").orEmpty()
            val currencyLabel = "ليرة سورية جديدة"
            val isNewCurrency = currencyCode == "SYP_NEW"
            val meterPrice = if (isNewCurrency) selectedPrice?.optDouble("price", Double.NaN) ?: Double.NaN else Double.NaN
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, AqariGold.copy(alpha = 0.22f))) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("حاسبة الإكساء", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
                    OutlinedTextField(claddingArea, { claddingArea = it }, modifier = Modifier.fillMaxWidth(), label = { Text("المساحة (م²)") })
                    levelNames.chunked(2).forEach { pair ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            pair.forEach { (key, label) ->
                                FilterChip(
                                    selected = claddingLevel == key,
                                    onClick = { claddingLevel = key; claddingOutput = "" },
                                    label = { Text(label) }
                                )
                            }
                        }
                    }
                    if (claddingLoading) {
                        CircularProgressIndicator(color = AqariGold)
                    } else if (meterPrice.isFinite() && meterPrice > 0) {
                        Text("سعر المتر: " + String.format(java.util.Locale.US, "%,.2f", meterPrice) + " " + currencyLabel,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                    } else if (!isNewCurrency && claddingError.isBlank()) {
                        Text(
                            "أسعار الإكساء لم تُحدّث بعد بالليرة السورية الجديدة. لن نحسب التكلفة قبل اعتماد الأسعار الجديدة.",
                            color = MaterialTheme.colorScheme.error,
                            fontSize = 12.sp,
                            lineHeight = 19.sp
                        )
                    } else {
                        Text(
                            claddingError.ifBlank { "أسعار الإكساء غير متاحة حالياً. حدّث الأسعار وحاول مجدداً." },
                            color = MaterialTheme.colorScheme.error,
                            fontSize = 12.sp
                        )
                    }
                    OutlinedButton(
                        enabled = !claddingLoading,
                        onClick = { scope.launch { refreshCladdingPrices() } },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Outlined.Refresh, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(if (claddingLoading) "جار تحديث الأسعار..." else "تحديث الأسعار من الخادم")
                    }
                    Button(
                        enabled = !claddingLoading && meterPrice.isFinite() && meterPrice > 0,
                        onClick = {
                            val areaValue = claddingArea.trim().replace(',', '.').toDoubleOrNull()
                            claddingOutput = if (areaValue != null && areaValue > 0) {
                                val totalCost = areaValue * meterPrice
                                "سعر المتر: " + String.format(java.util.Locale.US, "%,.2f", meterPrice) + " " + currencyLabel +
                                    " · الإجمالي: " + String.format(java.util.Locale.US, "%,.2f", totalCost) + " " + currencyLabel
                            } else "أدخل مساحة صحيحة أكبر من صفر."
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("احسب التكلفة") }
                    if (claddingOutput.isNotBlank()) Text(claddingOutput, color = AqariGold, fontSize = 12.sp)
                }
            }
        }
        if (focusPage == AppPage.SHARES) item {
            var totalArea by remember { mutableStateOf("") }
            var totalShares by remember { mutableStateOf("") }
            var inputValue by remember { mutableStateOf("") }
            var inputMode by remember { mutableStateOf("area") }
            var sharesOutput by remember { mutableStateOf("") }
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, AqariGold.copy(alpha = 0.22f))) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("حاسبة الأسهم العقارية", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
                    OutlinedTextField(totalArea, { totalArea = it }, modifier = Modifier.fillMaxWidth(), label = { Text("المساحة الإجمالية (م²)") })
                    OutlinedTextField(totalShares, { totalShares = it }, modifier = Modifier.fillMaxWidth(), label = { Text("عدد الأسهم الإجمالي") })
                    OutlinedTextField(inputValue, { inputValue = it }, modifier = Modifier.fillMaxWidth(), label = { Text("القيمة المراد حسابها") })
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = inputMode == "area", onClick = { inputMode = "area" }, label = { Text("مساحة بالمتر") })
                        FilterChip(selected = inputMode == "shares", onClick = { inputMode = "shares" }, label = { Text("عدد الأسهم") })
                    }
                    Button(onClick = {
                        val a = totalArea.toDoubleOrNull()
                        val u = totalShares.toDoubleOrNull()
                        val v = inputValue.toDoubleOrNull()
                        sharesOutput = if (a != null && u != null && v != null && a > 0 && u > 0 && v > 0) {
                            val one = a / u
                            val answer = if (inputMode == "area") String.format(java.util.Locale.US, "%.4f سهم", v / one)
                                else String.format(java.util.Locale.US, "%.2f م²", v * one)
                            val percent = if (inputMode == "area") v / a * 100 else (v * one) / a * 100
                            "مساحة السهم الواحد: " + String.format(java.util.Locale.US, "%.2f", one) +
                                " م² · النتيجة: " + answer + " · النسبة: " +
                                String.format(java.util.Locale.US, "%.2f", percent) + "%"
                        } else "أدخل جميع القيم بشكل صحيح."
                    }) { Text("احسب") }
                    if (sharesOutput.isNotBlank()) Text(sharesOutput, color = AqariGold, fontSize = 12.sp)
                }
            }
        }
        if (focusPage == AppPage.CONTRACT_COMPARE) item {
            var firstName by remember { mutableStateOf("") }
            var firstPrice by remember { mutableStateOf("") }
            var firstArea by remember { mutableStateOf("") }
            var secondName by remember { mutableStateOf("") }
            var secondPrice by remember { mutableStateOf("") }
            var secondArea by remember { mutableStateOf("") }
            var comparison by remember { mutableStateOf("") }
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, AqariGold.copy(alpha = 0.22f))) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("مقارنة عقارين", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
                    OutlinedTextField(firstName, { firstName = it }, modifier = Modifier.fillMaxWidth(), label = { Text("اسم العقار الأول") })
                    OutlinedTextField(firstPrice, { firstPrice = it }, modifier = Modifier.fillMaxWidth(), label = { Text("سعر العقار الأول") })
                    OutlinedTextField(firstArea, { firstArea = it }, modifier = Modifier.fillMaxWidth(), label = { Text("مساحة العقار الأول") })
                    OutlinedTextField(secondName, { secondName = it }, modifier = Modifier.fillMaxWidth(), label = { Text("اسم العقار الثاني") })
                    OutlinedTextField(secondPrice, { secondPrice = it }, modifier = Modifier.fillMaxWidth(), label = { Text("سعر العقار الثاني") })
                    OutlinedTextField(secondArea, { secondArea = it }, modifier = Modifier.fillMaxWidth(), label = { Text("مساحة العقار الثاني") })
                    Button(onClick = {
                        val p1 = firstPrice.toDoubleOrNull(); val a1 = firstArea.toDoubleOrNull()
                        val p2 = secondPrice.toDoubleOrNull(); val a2 = secondArea.toDoubleOrNull()
                        comparison = if (p1 != null && a1 != null && p2 != null && a2 != null && p1 > 0 && a1 > 0 && p2 > 0 && a2 > 0) {
                            val perMeterOne = p1 / a1
                            val perMeterTwo = p2 / a2
                            val nameOne = firstName.ifBlank { "الخيار الأول" }
                            val nameTwo = secondName.ifBlank { "الخيار الثاني" }
                            val best = if (perMeterOne <= perMeterTwo) nameOne else nameTwo
                            nameOne + ": " + String.format(java.util.Locale.US, "%,.0f", perMeterOne) +
                                " $/م² · " + nameTwo + ": " +
                                String.format(java.util.Locale.US, "%,.0f", perMeterTwo) +
                                " $/م² · الأقل قيمة لكل متر: " + best +
                                ". لا تعتمد على السعر وحده؛ قارن الموقع والحالة القانونية وجودة البناء."
                        } else "أدخل السعر والمساحة بشكل صحيح."
                    }) { Text("قارن البيانات") }
                    if (comparison.isNotBlank()) Text(comparison, color = AqariGold, fontSize = 12.sp)
                }
            }
        }
        if (focusPage == AppPage.CHECKLIST) item {
            val checklist = listOf("مطابقة هوية المالك وصفته القانونية", "الاطلاع على سند الملكية والطابو والقيود", "التحقق من الرهون والحجوزات والإشارات", "التأكد من المساحة والحدود والوصف", "فحص سلامة البناء والرطوبة والتمديدات", "مراجعة فواتير الخدمات والالتزامات", "توثيق السعر وطريقة الدفع والتسليم", "مراجعة العقد مع محامٍ مختص")
            val checklistPrefs = remember { context.getSharedPreferences("aqari_checklist", Context.MODE_PRIVATE) }
            val checked = remember { mutableStateListOf<Boolean>().also { values ->
                repeat(checklist.size) { index -> values.add(checklistPrefs.getBoolean("item_$index", false)) }
            } }
            val completedCount = checked.count { it }
            val remainingCount = checklist.size - completedCount
            val completionPercent = completedCount * 100 / checklist.size
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                AqariLuxuryCard {
                    Column(Modifier.fillMaxWidth().padding(17.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text("قائمة فحص العقار", color = AqariGold, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                        Text("حدد النقاط التي تحققت منها؛ ستتحدث النتيجة مباشرة.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                        checklist.forEachIndexed { i, label ->
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                Checkbox(checked = checked[i], onCheckedChange = { value ->
                                    checked[i] = value
                                    checklistPrefs.edit().putBoolean("item_$i", value).apply()
                                })
                                Text(label, color = MaterialTheme.colorScheme.onSurface, fontSize = 11.sp, lineHeight = 17.sp)
                            }
                        }
                    }
                }
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = AqariGold.copy(alpha = 0.13f)),
                    shape = RoundedCornerShape(22.dp),
                    border = BorderStroke(1.dp, AqariGold.copy(alpha = 0.42f)),
                    elevation = CardDefaults.cardElevation(defaultElevation = 5.dp)
                ) {
                    Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Text("نتيجة الفحص", color = AqariGold, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
                            Text("$completedCount / ${checklist.size}", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                        Text(
                            when {
                                remainingCount == 0 -> "اكتملت جميع نقاط الفحص. راجع المستندات قبل إتمام الاتفاق."
                                completedCount == 0 -> "لم يتم تحديد أي نقطة بعد. ابدأ بالفحص لتظهر نسبة الإنجاز هنا."
                                else -> "تم إنجاز $completedCount من ${checklist.size} نقاط، والمتبقي $remainingCount."
                            },
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 12.sp,
                            lineHeight = 19.sp
                        )
                        Box(Modifier.fillMaxWidth().height(9.dp).clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.surfaceVariant)) {
                            Box(Modifier.fillMaxWidth(completedCount.toFloat() / checklist.size).fillMaxHeight().background(AqariGold, RoundedCornerShape(50)))
                        }
                        Text("نسبة الإنجاز: $completionPercent%", color = AqariGold, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
            }
        }
        if (focusPage == AppPage.PROPERTY_CARD) item {
            var title by remember { mutableStateOf("") }
            var region by remember { mutableStateOf("") }
            var price by remember { mutableStateOf("") }
            var size by remember { mutableStateOf("") }
            var rooms by remember { mutableStateOf("") }
            var phone by remember { mutableStateOf("") }
            var description by remember { mutableStateOf("") }
            var generatedCardBitmap by remember { mutableStateOf<Bitmap?>(null) }
            var cardStatus by remember { mutableStateOf("") }
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, AqariGold.copy(alpha = 0.22f))) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("مصمّم بطاقة العقار", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
                    OutlinedTextField(title, { title = it }, modifier = Modifier.fillMaxWidth(), label = { Text("عنوان العقار") })
                    OutlinedTextField(region, { region = it }, modifier = Modifier.fillMaxWidth(), label = { Text("المنطقة") })
                    OutlinedTextField(price, { price = it }, modifier = Modifier.fillMaxWidth(), label = { Text("السعر") })
                    OutlinedTextField(size, { size = it }, modifier = Modifier.fillMaxWidth(), label = { Text("المساحة (م²)") })
                    OutlinedTextField(rooms, { rooms = it }, modifier = Modifier.fillMaxWidth(), label = { Text("عدد الغرف") })
                    OutlinedTextField(phone, { phone = it }, modifier = Modifier.fillMaxWidth(), label = { Text("رقم التواصل / المكتب") })
                    OutlinedTextField(description, { description = it }, modifier = Modifier.fillMaxWidth(), label = { Text("وصف مختصر") }, minLines = 2)
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant), border = BorderStroke(1.dp, AqariGold.copy(alpha = 0.22f))) {
                        Column(Modifier.padding(12.dp)) {
                            Text(title.ifBlank { "عنوان العقار" }, color = AqariGold, fontWeight = FontWeight.Bold)
                            Text(region.ifBlank { "المنطقة" }, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(price.ifBlank { "السعر" }, color = MaterialTheme.colorScheme.onSurface)
                            Text("المساحة: " + size.ifBlank { "—" } + " م² · الغرف: " + rooms.ifBlank { "—" }, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                            Text("للتواصل: " + phone.ifBlank { "—" }, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                            Text(description, color = MaterialTheme.colorScheme.onSurface, fontSize = 11.sp)
                        }
                    }
                    Button(onClick = {
                        scope.launch {
                            generatedCardBitmap = withContext(Dispatchers.Default) {
                                generatePropertyCardBitmap(title, region, price, size, rooms, phone, description)
                            }
                            cardStatus = "تم إنشاء صورة البطاقة."
                        }
                    }, modifier = Modifier.fillMaxWidth()) { Text("توليد صورة البطاقة") }
                    generatedCardBitmap?.let { bitmap ->
                        Image(
                            bitmap = bitmap.asImageBitmap(),
                            contentDescription = "صورة بطاقة العقار",
                            modifier = Modifier.fillMaxWidth().height(190.dp).clip(RoundedCornerShape(12.dp)),
                            contentScale = ContentScale.Crop
                        )
                        OutlinedButton(onClick = {
                            scope.launch {
                                cardStatus = withContext(Dispatchers.IO) { savePropertyCardImage(context, bitmap) }
                            }
                        }, modifier = Modifier.fillMaxWidth()) { Text("حفظ الصورة في المعرض") }
                    }
                    if (cardStatus.isNotBlank()) Text(cardStatus, color = AqariGold, fontSize = 11.sp)
                }
            }
        }
        if (focusPage == AppPage.WHATSAPP_OFFERS) item {
            var rawOffers by remember { mutableStateOf("") }
            var contact by remember { mutableStateOf("") }
            var offers by remember { mutableStateOf(listOf<String>()) }
            var offerNotice by remember { mutableStateOf("") }
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, AqariGold.copy(alpha = 0.22f))) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("منسّق عروض الواتساب", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
                    Text("الصق محادثة واتساب كاملة؛ يفصل المنسّق الرسائل المنفصلة وينظّف ترويسات المرسلين والتواريخ. تتم المعالجة محلياً على الجهاز.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp, lineHeight = 19.sp)
                    OutlinedTextField(rawOffers, { rawOffers = it.take(30000) }, modifier = Modifier.fillMaxWidth(), label = { Text("نص عروض الواتساب") }, minLines = 6)
                    Text(rawOffers.length.toString() + " / 30000", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp)
                    OutlinedTextField(contact, { contact = it.take(40) }, modifier = Modifier.fillMaxWidth(), label = { Text("رقم التواصل الذي تريد إظهاره (اختياري)") })
                    Button(onClick = {
                        val blocks = splitWhatsAppOfferBlocks(rawOffers)
                        offers = blocks.mapIndexed { index, block ->
                            "🏡 *عرض عقاري " + (index + 1) + "*\n" + block + if (contact.isNotBlank()) "\n\n☎ للتواصل: " + contact.trim() else ""
                        }
                        offerNotice = if (offers.isEmpty()) "الصق رسائل العروض أولاً حتى نتمكن من تنسيقها." else "تم استخراج " + offers.size + " إعلانات منفصلة وتنظيف ترويسات واتساب."
                    }, modifier = Modifier.fillMaxWidth()) { Text("تنسيق وفصل العروض") }
                    if (offerNotice.isNotBlank()) Text(offerNotice, color = AqariGold, fontSize = 11.sp)
                    offers.forEachIndexed { index, offer ->
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant), shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, AqariGold.copy(alpha = 0.22f))) {
                            Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                                Text("العرض " + (index + 1), color = AqariGold, fontWeight = FontWeight.Bold)
                                OutlinedTextField(
                                    value = offer,
                                    onValueChange = { updated -> offers = offers.toMutableList().also { it[index] = updated } },
                                    modifier = Modifier.fillMaxWidth(),
                                    minLines = 5
                                )
                                OutlinedButton(onClick = { clipboard.setText(AnnotatedString(offer)) }, modifier = Modifier.fillMaxWidth()) { Text("نسخ هذا العرض") }
                            }
                        }
                    }
                    if (offers.isNotEmpty()) {
                        Button(onClick = { clipboard.setText(AnnotatedString(offers.joinToString("\n\n━━━━━━━━━━━━━━\n\n"))) }, modifier = Modifier.fillMaxWidth()) { Text("نسخ جميع الإعلانات") }
                        TextButton(onClick = { offers = emptyList(); offerNotice = "تم مسح النتيجة." }) { Text("مسح النتائج") }
                    }
                }
            }
        }
        if (focusPage == AppPage.EXCHANGE) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, AqariGold.copy(alpha = 0.22f))) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("أسعار الصرف في سوريا", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Text("سعر صرف الدولار لدى المصرف المركزي وسعر السوق الموازية، مع إمكانية عرض القيمة بالليرة السورية الجديدة أو القديمة.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp, lineHeight = 19.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                            FilterChip(selected = !showOldCurrency, onClick = { showOldCurrency = false }, label = { Text("ليرة سورية جديدة") })
                            FilterChip(selected = showOldCurrency, onClick = { showOldCurrency = true }, label = { Text("ليرة سورية قديمة") })
                        }
                        Button(enabled = !exchangeLoading, onClick = { scope.launch { loadExchangeRates() } }, modifier = Modifier.fillMaxWidth()) {
                            if (exchangeLoading) CircularProgressIndicator(Modifier.size(17.dp), strokeWidth = 2.dp)
                            else Icon(Icons.Outlined.Refresh, contentDescription = null)
                            Spacer(Modifier.width(7.dp))
                            Text(if (exchangeLoading) "جار تحديث الأسعار..." else "تحديث الأسعار")
                        }
                        if (exchangeError.isNotBlank()) Text(exchangeError, color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                        val stamp = exchangeData?.let { extractRateTimestamp(it) }.orEmpty()
                        val formattedStamp = formatRateTimestamp(stamp)
                        if (formattedStamp.isNotBlank()) Text("آخر تحديث: $formattedStamp (بتوقيت دمشق)", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp)
                    }
                }
            }
            val factor = if (showOldCurrency) 100.0 else 1.0
            val officialRates = exchangeData?.optJSONArray("cbsRates") ?: JSONArray()
            val marketRates = exchangeData?.optJSONArray("marketRates") ?: JSONArray()
            item {
                ExchangeRatesCard("سعر المصرف المركزي الرسمي", officialRates, factor)
            }
            item {
                ExchangeRatesCard("سعر السوق الموازية", marketRates, factor)
            }
            item {
                val sourceRates = if (useOfficialRate) officialRates else marketRates
                var usdRate = 0.0
                for (i in 0 until sourceRates.length()) {
                    val entry = sourceRates.optJSONObject(i) ?: continue
                    if (entry.optString("currency") == "USD") {
                        val mid = entry.optDouble("mid", 0.0)
                        usdRate = if (mid > 0.0) mid else (entry.optDouble("buy") + entry.optDouble("sell")) / 2.0
                        break
                    }
                }
                val amount = convertAmount.toDoubleOrNull()
                val converted = if (amount != null && amount >= 0 && usdRate > 0) {
                    if (conversionMode == "usd_to_syp") amount * usdRate * factor
                    else amount / factor / usdRate
                } else null
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, AqariGold.copy(alpha = 0.22f))) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        Text("محول العملات", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                            FilterChip(selected = !useOfficialRate, onClick = { useOfficialRate = false }, label = { Text("السوق") })
                            FilterChip(selected = useOfficialRate, onClick = { useOfficialRate = true }, label = { Text("الرسمي") })
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                            FilterChip(selected = conversionMode == "usd_to_syp", onClick = { conversionMode = "usd_to_syp" }, label = { Text("دولار ← ليرة") })
                            FilterChip(selected = conversionMode == "syp_to_usd", onClick = { conversionMode = "syp_to_usd" }, label = { Text("ليرة ← دولار") })
                        }
                        OutlinedTextField(convertAmount, { convertAmount = it.filter { ch -> ch.isDigit() || ch == '.' } }, modifier = Modifier.fillMaxWidth(), label = { Text(if (conversionMode == "usd_to_syp") "المبلغ بالدولار" else if (showOldCurrency) "المبلغ بالليرة القديمة" else "المبلغ بالليرة الجديدة") }, singleLine = true)
                        if (converted != null) {
                            Text(
                                if (conversionMode == "usd_to_syp") "الناتج: " + (if (showOldCurrency) String.format(java.util.Locale.US, "%.0f", converted) else String.format(java.util.Locale.US, "%.2f", converted)) + if (showOldCurrency) " ليرة سورية قديمة" else " ليرة سورية جديدة"
                                else "الناتج: " + String.format(java.util.Locale.US, "%.4f", converted) + " دولار",
                                color = AqariGold, fontWeight = FontWeight.Bold, fontSize = 17.sp
                            )
                        } else Text("أدخل مبلغاً صحيحاً وانتظر تحميل سعر الدولار.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                        Text("التحويل تقريبي على أساس السعر الوسطي المنشور، وقد يختلف السعر الفعلي لدى الصراف.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp, lineHeight = 16.sp)
                    }
                }
            }
        }
        if (focusPage == AppPage.AD_WRITER) item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, AqariGold.copy(alpha = 0.22f))) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("كاتب الإعلانات العقارية", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
                    OutlinedTextField(adArea, { adArea = it }, modifier = Modifier.fillMaxWidth(), label = { Text("المنطقة") })
                    OutlinedTextField(adSpecs, { adSpecs = it }, modifier = Modifier.fillMaxWidth(), label = { Text("مواصفات العقار") }, minLines = 3)
                    OutlinedTextField(adPrice, { adPrice = it }, modifier = Modifier.fillMaxWidth(), label = { Text("السعر (اختياري)") })
                    Button(enabled = !busy && adArea.isNotBlank() && adSpecs.isNotBlank(), onClick = {
                        scope.launch {
                            busy = true
                            adError = ""
                            adResults = emptyList()
                            try {
                                val response = AqariApi.generateAd(context, adArea, adSpecs, adPrice)
                                if (response.has("_error")) {
                                    adError = response.optString("_error", "تعذر إنشاء الإعلانات.")
                                } else {
                                    val array = response.optJSONArray("ads")
                                    adResults = if (array == null) emptyList() else
                                        (0 until minOf(array.length(), 5)).map { cleanGeneratedAdText(array.optString(it)) }.filter { it.isNotBlank() }
                                    if (adResults.isEmpty()) adError = "لم تصل نسخ إعلانية من الخادم."
                                }
                            } catch (error: Exception) {
                                adError = error.message ?: "تعذر إنشاء الإعلانات."
                            } finally {
                                busy = false
                            }
                        }
                    }) { Text(if (busy) "جار الإنشاء..." else "إنشاء 5 نماذج إعلانية") }
                    if (adError.isNotBlank()) Text(adError, color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                    adResults.forEachIndexed { index, ad ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                            shape = RoundedCornerShape(14.dp)
                        , border = BorderStroke(1.dp, AqariGold.copy(alpha = 0.22f))) {
                            Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("النموذج ${index + 1}", color = AqariGold, fontWeight = FontWeight.Bold)
                                Text(ad, color = MaterialTheme.colorScheme.onSurface, fontSize = 12.sp, lineHeight = 20.sp)
                                OutlinedButton(
                                    onClick = { clipboard.setText(AnnotatedString(ad)) },
                                    modifier = Modifier.fillMaxWidth()
                                ) { Text("نسخ هذا الإعلان") }
                            }
                        }
                    }
                }
            }
        }
        if (focusPage == AppPage.CONTRACT_DRAFTS) item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, AqariGold.copy(alpha = 0.22f))) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("مسودات العقود", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
                    Text("اختر نوع العقد الجاهز", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                    val contractTypes = listOf(
                        "عقد إيجار عقار",
                        "عقد بيع عقار",
                        "اتفاق وعد بالبيع",
                        "عقد استثمار عقاري",
                        "اتفاق تسوية عقارية"
                    )
                    contractTypes.forEach { type ->
                        val selected = contractType == type
                        Card(
                            modifier = Modifier.fillMaxWidth().clickable {
                                contractType = type
                                contractResult = ""
                                contractExportStatus = ""
                            },
                            colors = CardDefaults.cardColors(containerColor = if (selected) AqariGold.copy(alpha = 0.10f) else MaterialTheme.colorScheme.surfaceVariant),
                            shape = RoundedCornerShape(15.dp),
                            border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) AqariGold else MaterialTheme.colorScheme.outlineVariant),
                            elevation = CardDefaults.cardElevation(defaultElevation = if (selected) 3.dp else 1.dp)
                        ) {
                            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Icon(Icons.Outlined.Description, contentDescription = null, tint = AqariGold)
                                Text(type, modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurface, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium)
                                if (selected) Text("✓", color = AqariGold, fontWeight = FontWeight.ExtraBold)
                            }
                        }
                    }
                    var contractRegion by remember { mutableStateOf("") }
                    OutlinedTextField(contractRegion, { contractRegion = it }, modifier = Modifier.fillMaxWidth(), label = { Text("المدينة / المنطقة (اختياري)") })
                    OutlinedTextField(contractDetails, { contractDetails = it }, modifier = Modifier.fillMaxWidth(), label = { Text("التفاصيل والشروط المتفق عليها (اختياري)") }, minLines = 3)
                    Button(enabled = !busy && contractType.isNotBlank(), onClick = {
                        val requestDetails = (if (contractRegion.isBlank()) "" else "المنطقة: $contractRegion\\n") +
                            (contractDetails.ifBlank { "لم يقدّم المستخدم تفاصيل إضافية. أنشئ نموذجاً عاماً بخانات فارغة واضحة." })
                        scope.launch { busy = true; val r = AqariApi.generateContract(context, contractType, requestDetails); contractResult = r.optString("contract", r.optString("_error", "تعذر إنشاء المسودة")); busy = false }
                    }) { Text(if (busy) "جار إعداد المسودة..." else "إنشاء مسودة العقد") }
                    if (contractResult.isNotBlank()) {
                        Text(contractResult, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp, lineHeight = 20.sp)
                        OutlinedButton(onClick = { clipboard.setText(AnnotatedString(contractResult)) }, modifier = Modifier.fillMaxWidth()) { Text("نسخ مسودة العقد") }
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    contractExportStatus = withContext(Dispatchers.IO) {
                                        saveContractDraftPdf(context, contractType, contractResult)
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("حفظ المسودة بصيغة PDF") }
                        if (contractExportStatus.isNotBlank()) Text(contractExportStatus, color = AqariGold, fontSize = 11.sp)
                    }
                    Text("المسودة استرشادية ويجب مراجعتها مع محامٍ سوري مختص قبل التوقيع.", color = AqariGold, fontSize = 10.sp)
                }
            }
        }
    }
}

@Composable
private fun ExchangeRatesCard(title: String, rates: JSONArray, displayFactor: Double) {
    val dollarRates = (0 until rates.length()).mapNotNull { rates.optJSONObject(it) }
        .filter { it.optString("currency").equals("USD", true) }
    fun formatRate(value: Double): String = if (displayFactor == 100.0)
        String.format(java.util.Locale.US, "%.0f", value)
    else String.format(java.util.Locale.US, "%.2f", value)
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, AqariGold.copy(alpha = 0.22f))) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, color = AqariGold, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            if (dollarRates.isEmpty()) {
                Text("لا تتوفر بيانات سعر الدولار حالياً.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
            } else {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("العملة", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp)
                    Text("شراء", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp)
                    Text("مبيع", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp)
                    Text("وسطي", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp)
                }
                for ((i, entry) in dollarRates.withIndex()) {
                    val code = "USD"
                    val buy = entry.optDouble("buy", 0.0) * displayFactor
                    val sell = entry.optDouble("sell", 0.0) * displayFactor
                    val mid = entry.optDouble("mid", 0.0) * displayFactor
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1.25f)) {
                            Text("دولار", color = MaterialTheme.colorScheme.onSurface, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                }
                        Text(formatRate(buy), color = MaterialTheme.colorScheme.onSurface, fontSize = 10.sp, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
                        Text(formatRate(sell), color = MaterialTheme.colorScheme.onSurface, fontSize = 10.sp, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
                        Text(formatRate(mid), color = AqariGold, fontSize = 10.sp, modifier = Modifier.weight(1f), textAlign = TextAlign.End)
                    }
                    if (i < dollarRates.size - 1) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
                Text(if (displayFactor == 100.0) "الأرقام معروضة بالليرة السورية القديمة." else "الأرقام معروضة بالليرة السورية الجديدة.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 9.sp)
            }
        }
    }
}

@Composable
private fun ReverseRequestsPage(
    context: Context,
    role: AccountRole,
    onRoleResolved: (String, Boolean) -> Unit,
    onLoginRequired: () -> Unit,
    navigationRequestId: Long = 0L,
    navigationOfferId: Long = 0L,
    navigationType: String = ""
) {
    val rows = remember { mutableStateListOf<JSONObject>() }
    var loading by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var requestKind by remember { mutableStateOf("شراء") }
    var propertyType by remember { mutableStateOf("شقة") }
    var governorate by remember { mutableStateOf("") }
    var areaName by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }
    var floor by remember { mutableStateOf("") }
    var areaM2 by remember { mutableStateOf("") }
    var rooms by remember { mutableStateOf("") }
    var finishing by remember { mutableStateOf("") }
    var deedType by remember { mutableStateOf("") }
    var hasNassiya by remember { mutableStateOf<Boolean?>(null) }
    var hasUtilities by remember { mutableStateOf<Boolean?>(null) }
    var budgetMin by remember { mutableStateOf("") }
    var budget by remember { mutableStateOf("") }
    var advanceMax by remember { mutableStateOf("") }
    var budgetCurrency by remember { mutableStateOf("") }
    var offerPrice by remember { mutableStateOf("") }
    var offerCurrency by remember { mutableStateOf("") }
    var offerAdvance by remember { mutableStateOf("") }
    var offerDescription by remember { mutableStateOf("") }
    var details by remember { mutableStateOf("") }
    var businessView by remember(navigationType) {
        mutableStateOf(
            when (navigationType) {
                "reverse_offer_accepted" -> "accepted"
                "reverse_offer_rejected", "reverse_offer_admin_rejected", "reverse_request_updated", "reverse_request_deleted" -> "offers"
                else -> "available"
            }
        )
    }
    var personalView by remember(navigationType) {
        mutableStateOf(if (navigationType.startsWith("reverse_offer_")) "offers" else "requests")
    }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    suspend fun reload() {
        loading = true
        error = ""
        suspend fun fetchRows(): JSONObject = when {
            role == AccountRole.PERSONAL -> AqariApi.myReverseRequests(context)
            businessView != "available" -> AqariApi.myOffers(context)
            else -> AqariApi.availableReverseRequests(context)
        }
        var response = runCatching { fetchRows() }.getOrElse {
            error = it.message ?: "تعذر الاتصال بالخادم"
            loading = false
            return
        }
        if (!response.optBoolean("success") || response.has("_error")) {
            kotlinx.coroutines.delay(900L)
            response = runCatching { fetchRows() }.getOrElse { response }
        }
        if (!response.optBoolean("success") || response.has("_error")) {
            error = response.optString("_error").ifBlank { response.optString("message", "تعذر تحميل البيانات") }
            loading = false
            return
        }
        val key = if (role == AccountRole.BUSINESS && businessView != "available") "offers" else "requests"
        val list = response.optJSONArray(key)
        rows.clear()
        if (list != null) for (i in 0 until list.length()) {
            val row = list.optJSONObject(i) ?: continue
            if (role == AccountRole.BUSINESS && businessView == "accepted") {
                val accepted = row.optString("offer_status").equals("accepted", true) &&
                    row.optString("request_status").equals("accepted", true) &&
                    row.optLong("accepted_offer_id") == row.optLong("offer_id")
                if (!accepted) continue
            }
            rows.add(row)
        }
        error = response.optString("_error").takeIf { it.isNotBlank() }.orEmpty()
        if (!response.optBoolean("success", error.isBlank()) && error.isBlank()) {
            error = response.optString("message", "تعذر تحميل البيانات")
        }
        loading = false
    }

    val visibleRows = rows.filter { row ->
        when {
            role != AccountRole.PERSONAL -> true
            personalView == "create" -> false
            personalView == "offers" -> {
                val rowOffers = row.optJSONArray("offers") ?: JSONArray()
                (0 until rowOffers.length()).any { index ->
                    val candidate = rowOffers.optJSONObject(index)
                    candidate != null && !candidate.optString("status", candidate.optString("offer_status", "pending"))
                        .equals("not_selected", true) && !candidate.optString("status", candidate.optString("offer_status", "pending"))
                        .equals("rejected", true)
                }
            }
            else -> true
        }
    }

    LaunchedEffect(role, businessView, personalView) {
        if (role == AccountRole.PERSONAL && personalView == "create") {
            loading = false
            error = ""
            return@LaunchedEffect
        }
        if (!AqariApi.hasSession(context)) {
            error = "سجّل الدخول أولاً لاستخدام خدمة الطلبات والعروض."
            loading = false
            return@LaunchedEffect
        }
        loading = true
        val profile = runCatching { AqariApi.profile(context) }.getOrNull()
        if (profile == null || !profile.optBoolean("success")) {
            error = profile?.optString("_error")?.takeIf { it.isNotBlank() } ?: "تعذر التحقق من نوع الحساب. حاول تحديث الصفحة."
            loading = false
            return@LaunchedEffect
        }
        val serverType = profile.optString("accountType", "personal")
        val serverActive = profile.optBoolean("isBusinessAccount")
        onRoleResolved(serverType, serverActive)
        if (serverType == "business") {
            if (role != AccountRole.BUSINESS) { loading = false; return@LaunchedEffect }
        } else if (role != AccountRole.PERSONAL) {
            loading = false
            return@LaunchedEffect
        }
        if (governorate.isBlank()) governorate = profile.optString("governorate")
        reload()
        while (true) {
            kotlinx.coroutines.delay(15_000L)
            if (AqariApi.hasSession(context)) reload()
        }
    }

    LaunchedEffect(navigationRequestId, rows.size, loading, role, error) {
        if (navigationRequestId > 0L && !loading && visibleRows.isNotEmpty()) {
            val targetIndex = visibleRows.indexOfFirst { row ->
                row.optLong("id") == navigationRequestId ||
                    (navigationRequestId == 0L && navigationType == "reverse_offer_received" && navigationOfferId > 0L &&
                        (row.optJSONArray("offers")?.let { offers ->
                            (0 until offers.length()).any { offers.optJSONObject(it)?.optLong("id") == navigationOfferId }
                        } == true))
            }
            if (targetIndex >= 0) {
                val baseIndex = 1 +
                    (if (role == AccountRole.PERSONAL) 1 else 1) +
                    (if (role == AccountRole.PERSONAL && personalView == "requests") 1 else 0) +
                    (if (role == AccountRole.PERSONAL) 1 else 0) +
                    (if (loading) 1 else 0) +
                    (if (error.isNotBlank()) 1 else 0)
                listState.animateScrollToItem(baseIndex + targetIndex)
            }
        }
    }

    if (!AqariApi.hasSession(context)) {
        Column(
            Modifier.fillMaxSize().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text("اطلب وخليهم يتنافسوا", color = AqariGold, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(12.dp))
            Text(
                "هذه الخدمة متاحة للأعضاء المسجلين في عقاري AI. بعد تسجيل الدخول يمكنك نشر طلبك واستقبال عروض المكاتب ومقارنتها، أو استعراض طلبات المشترين وتقديم عروضك المناسبة ضمن محافظتك.",
                color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp, lineHeight = 21.sp, textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(18.dp))
            Button(onClick = onLoginRequired) { Text("تسجيل الدخول للمتابعة") }
        }
        return
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(bottom = 28.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text("اطلب وخليهم يتنافسوا", color = AqariGold, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                Text(
                    if (role == AccountRole.PERSONAL && personalView == "create")
                        "أدخل تفاصيل العقار والميزانية لنشر طلبك واستقبال عروض المكاتب."
                    else if (role == AccountRole.PERSONAL && personalView == "offers")
                        "راجع عروض المكاتب التي وصلتك على طلباتك، ثم اختر العرض الأنسب أو ارفضه."
                    else if (role == AccountRole.PERSONAL)
                        "تابع الطلبات التي نشرتها فقط، من دون عرض العروض الواردة هنا."
                    else
                        "استعرض طلبات المشترين المطابقة لمحافظتك وقدّم عرضاً واضحاً ومنافساً.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp, lineHeight = 19.sp
                )
            }
        }

        if (role == AccountRole.PERSONAL) item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                listOf(
                    Triple("create", "إنشاء طلب", Icons.Outlined.AddCircleOutline),
                    Triple("requests", "طلباتي", Icons.Outlined.ListAlt),
                    Triple("offers", "العروض التي وصلتني", Icons.Outlined.LocalOffer)
                ).forEach { (tab, label, icon) ->
                    Card(
                        modifier = Modifier.weight(1f).clickable { personalView = tab; message = ""; error = "" },
                        shape = RoundedCornerShape(13.dp),
                        border = if (personalView == tab) BorderStroke(1.5.dp, AqariGold) else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        colors = CardDefaults.cardColors(containerColor = if (personalView == tab) AqariGold.copy(alpha = 0.10f) else MaterialTheme.colorScheme.surface)
                    ) {
                        Column(
                            Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 11.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(icon, contentDescription = null, tint = if (personalView == tab) AqariGold else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(21.dp))
                            Text(label, color = if (personalView == tab) AqariGold else MaterialTheme.colorScheme.onSurface, fontSize = 10.sp, textAlign = TextAlign.Center, lineHeight = 13.sp, maxLines = 2)
                        }
                    }
                }
            }
        }

        if (role == AccountRole.BUSINESS) item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = businessView == "available", onClick = { businessView = "available"; message = "" }, label = { Text("الطلبات المتاحة") })
                FilterChip(selected = businessView == "offers", onClick = { businessView = "offers"; message = "" }, label = { Text("عروضي") })
                FilterChip(selected = businessView == "accepted", onClick = { businessView = "accepted"; message = "" }, label = { Text("عروضي المقبولة") })
            }
        }

        if (role == AccountRole.PERSONAL && personalView == "create") {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), shape = RoundedCornerShape(18.dp), border = BorderStroke(1.dp, AqariGold.copy(alpha = 0.22f))) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("انشر طلباً جديداً", color = AqariGold, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(selected = propertyType == "شقة", onClick = { propertyType = "شقة" }, label = { Text("شقة") })
                            FilterChip(selected = propertyType == "محل تجاري", onClick = { propertyType = "محل تجاري" }, label = { Text("محل") })
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(selected = requestKind == "شراء", onClick = { requestKind = "شراء" }, label = { Text("شراء") })
                            FilterChip(selected = requestKind == "استئجار", onClick = { requestKind = "استئجار" }, label = { Text("استئجار") })
                        }
                        GovernoratePicker(governorate, { governorate = it }, "المحافظة المطلوبة")
                        OutlinedTextField(address, { address = it }, modifier = Modifier.fillMaxWidth(), label = { Text("العنوان") })
                        if (propertyType == "شقة") {
                            OutlinedTextField(floor, { floor = it }, modifier = Modifier.fillMaxWidth(), label = { Text("الطابق") })
                            if (requestKind == "شراء") OutlinedTextField(areaM2, { areaM2 = it }, modifier = Modifier.fillMaxWidth(), label = { Text("المساحة بالمتر المربع") })
                            OutlinedTextField(rooms, { rooms = it }, modifier = Modifier.fillMaxWidth(), label = { Text("عدد الغرف (مثال: 4 غرف وصالون)") })
                            OutlinedTextField(finishing, { finishing = it }, modifier = Modifier.fillMaxWidth(), label = { Text("الإكساء") })
                        } else {
                            OutlinedTextField(areaM2, { areaM2 = it }, modifier = Modifier.fillMaxWidth(), label = { Text("المساحة بالمتر المربع") })
                            OutlinedTextField(finishing, { finishing = it }, modifier = Modifier.fillMaxWidth(), label = { Text("الإكساء") })
                            if (requestKind == "شراء") OutlinedTextField(deedType, { deedType = it }, modifier = Modifier.fillMaxWidth(), label = { Text("الطابو") })
                            Text("هل يوجد نصية؟", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(selected = hasNassiya == true, onClick = { hasNassiya = true }, label = { Text("نعم") })
                                FilterChip(selected = hasNassiya == false, onClick = { hasNassiya = false }, label = { Text("لا") })
                            }
                            Text("هل توجد منافع؟", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(selected = hasUtilities == true, onClick = { hasUtilities = true }, label = { Text("نعم") })
                                FilterChip(selected = hasUtilities == false, onClick = { hasUtilities = false }, label = { Text("لا") })
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(budgetMin, { budgetMin = it.filter { ch -> ch.isDigit() || ch == '.' } }, modifier = Modifier.weight(1f), label = { Text("الميزانية من") }, singleLine = true)
                            OutlinedTextField(budget, { budget = it.filter { ch -> ch.isDigit() || ch == '.' } }, modifier = Modifier.weight(1f), label = { Text("إلى") }, singleLine = true)
                        }
                        if (requestKind == "استئجار") OutlinedTextField(advanceMax, { advanceMax = it }, modifier = Modifier.fillMaxWidth(), label = { Text("السلفة") }, singleLine = true)
                        Text("اختر عملة الميزانية — الاختيار إلزامي", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(selected = budgetCurrency == "SYP_NEW", onClick = { budgetCurrency = "SYP_NEW" }, label = { Text("ليرة سورية جديدة") })
                            FilterChip(selected = budgetCurrency == "SYP", onClick = { budgetCurrency = "SYP" }, label = { Text("ليرة سورية قديمة") })
                        }
                        OutlinedTextField(details, { details = it }, modifier = Modifier.fillMaxWidth(), label = { Text("تفاصيل إضافية (اختياري)") }, minLines = 3)
                        Button(
                            enabled = !busy && budgetCurrency.isNotBlank() && governorate.isNotBlank() && address.isNotBlank() && (budget.toDoubleOrNull()?.let { it > 0 } == true) && (budgetMin.toDoubleOrNull()?.let { it >= 0 && it <= (budget.toDoubleOrNull() ?: 0.0) } == true) && (if (propertyType == "شقة") floor.isNotBlank() && rooms.isNotBlank() && finishing.isNotBlank() && (requestKind != "شراء" || areaM2.toDoubleOrNull()?.let { it > 0 } == true) else finishing.isNotBlank() && areaM2.toDoubleOrNull()?.let { it > 0 } == true && hasNassiya != null && hasUtilities != null && (requestKind != "شراء" || deedType.isNotBlank())),
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                scope.launch {
                                    busy = true
                                    val spec = JSONObject().put("floor", floor.trim()).put("rooms_text", rooms.trim())
                                        .put("finishing", finishing.trim()).put("deed_type", deedType.trim())
                                        .put("has_nassiya", hasNassiya).put("has_utilities", hasUtilities)
                                    val body = JSONObject().put("request_kind", requestKind).put("property_type", propertyType)
                                        .put("governorate", governorate).put("city", governorate).put("area_name", address.trim())
                                        .put("address", address.trim()).put("floor", floor.trim())
                                        .put("area_m2", if (propertyType == "شقة" && requestKind == "استئجار") null else areaM2.toDoubleOrNull())
                                        .put("rooms_count", null).put("rooms_text", rooms.trim()).put("budget_min", budgetMin.toDoubleOrNull())
                                        .put("budget_max", budget.toDoubleOrNull()).put("currency", budgetCurrency)
                                        .put("advance_max", if (requestKind == "استئجار") advanceMax.trim().take(120).takeIf { it.isNotBlank() } else null)
                                        .put("specifications", spec).put("details", details.trim())
                                    val previousLatestRequestId = rows.firstOrNull()?.optLong("id") ?: 0L
                                    try {
                                        val response = AqariApi.createReverseRequest(context, body)
                                        var posted = response.optBoolean("success")
                                        if (!posted) {
                                            // The server may commit the request while the response is lost.
                                            // Verify the newest saved request before reporting failure or inviting a duplicate.
                                            val verification = AqariApi.myReverseRequests(context)
                                            val latest = verification.optJSONArray("requests")?.optJSONObject(0)
                                            posted = verification.optBoolean("success") && latest != null &&
                                                latest.optLong("id") > previousLatestRequestId &&
                                                latest.optString("request_kind") == requestKind &&
                                                latest.optString("property_type") == propertyType &&
                                                latest.optString("governorate") == governorate &&
                                                latest.optString("address", latest.optString("area_name")) == address.trim() &&
                                                latest.optString("budget_max").toDoubleOrNull() == budget.toDoubleOrNull() &&
                                                latest.optString("currency") == budgetCurrency
                                        }
                                        if (posted) {
                                            message = response.optString("message").ifBlank { "تم نشر طلبك بنجاح." }
                                            personalView = "requests"
                                            budget = ""; budgetMin = ""; budgetCurrency = ""; areaM2 = ""; rooms = ""; details = ""; address = ""; floor = ""; finishing = ""; deedType = ""; advanceMax = ""; hasNassiya = null; hasUtilities = null; areaName = ""
                                            reload()
                                        } else {
                                            message = response.optString("_error").ifBlank { response.optString("message", "تعذر نشر الطلب. تحقق من البيانات وحاول مجدداً.") }
                                        }
                                    } catch (e: Exception) {
                                        message = e.message ?: "تعذر نشر الطلب بسبب مشكلة اتصال."
                                    } finally {
                                        busy = false
                                    }
                                }
                            }
                        ) {
                            if (busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                            else Text("نشر الطلب واستقبال عروض المكاتب")
                        }
                    }
                }
            }
        }
        if (role == AccountRole.PERSONAL && personalView != "create") item {
            Text(if (personalView == "requests") "طلباتي المنشورة" else "العروض التي وصلتني", color = AqariGold, fontWeight = FontWeight.Bold, fontSize = 17.sp)
        }

        if (loading) item {
            Row(Modifier.fillMaxWidth().padding(18.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(color = AqariGold, modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(10.dp))
                Text("جار تحميل البيانات...", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
            }
        }
        if (error.isNotBlank()) item { Text(error, color = MaterialTheme.colorScheme.error, fontSize = 12.sp) }
        if (!loading && visibleRows.isEmpty() && error.isBlank() && !(role == AccountRole.PERSONAL && personalView == "create")) item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, AqariGold.copy(alpha = 0.22f))) {
                Column(Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Icon(Icons.Outlined.Inbox, contentDescription = null, tint = AqariGold, modifier = Modifier.size(30.dp))
                    Text(
                        if (role == AccountRole.PERSONAL && personalView == "offers") "ما وصلتك عروض على طلباتك حتى الآن."
                        else if (role == AccountRole.PERSONAL) "ما عندك طلبات منشورة حالياً."
                        else if (businessView == "accepted") "ما عندك عروض وافق عليها المشترون حتى الآن."
                        else if (businessView == "offers") "ما قدمت أي عروض حتى الآن."
                        else "ما في طلبات متاحة ضمن نطاق مكتبك حالياً.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, fontSize = 13.sp
                    )
                }
            }
        }

        items(visibleRows.size, key = { index -> visibleRows[index].optLong("id", index.toLong()) }) { index ->
            val row = visibleRows[index]
            val requestId = row.optLong("id")
            val isMyOfferList = role == AccountRole.BUSINESS && businessView != "available"
            val offers = row.optJSONArray("offers") ?: JSONArray()
            val visibleOffers = (0 until offers.length()).mapNotNull { offerIndex -> offers.optJSONObject(offerIndex) }
                .filter { offer ->
                    val offerStatus = offer.optString("status", offer.optString("offer_status", "pending"))
                    !offerStatus.equals("not_selected", true) && !offerStatus.equals("rejected", true)
                }
            val status = row.optString("status", row.optString("request_status", "open"))
            val closed = status.equals("accepted", true) || status.equals("closed", true) ||
                status.equals("completed", true) || row.optBoolean("is_closed", false)

            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), shape = RoundedCornerShape(17.dp), border = BorderStroke(1.dp, AqariGold.copy(alpha = 0.22f))) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text(row.optString("property_type", "طلب عقاري") + " · " + row.optString("request_kind"), color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Text(if (closed) "تم حسم الطلب" else "مفتوح", color = if (closed) MaterialTheme.colorScheme.onSurfaceVariant else AqariGold, fontSize = 10.sp)
                    }
                    Text(listOf(row.optString("governorate"), row.optString("area_name")).filter { it.isNotBlank() }.joinToString(" · "), color = AqariGold, fontSize = 12.sp)
                    val budgetText = row.optString("budget_max")
                    if (budgetText.isNotBlank() && budgetText != "null") Text("الميزانية: " + formatCurrencyAmount(row.optString("budget_min"), row.optString("currency")) + " إلى " + formatCurrencyAmount(budgetText, row.optString("currency")) + " " + currencyLabel(row.optString("currency")), color = MaterialTheme.colorScheme.onSurface, fontSize = 12.sp)
                    if (row.optString("area_m2").isNotBlank() && row.optString("area_m2") != "null") Text("المساحة: " + row.optString("area_m2") + " م²", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                    if (row.optString("rooms_count").isNotBlank() && row.optString("rooms_count") != "null") Text("عدد الغرف: " + row.optString("rooms_count"), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                    if (row.optString("details").isNotBlank()) Text(row.optString("details"), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp, lineHeight = 18.sp)

                    if (role == AccountRole.BUSINESS && isMyOfferList) {
                        if (navigationOfferId > 0L && row.optLong("offer_id") == navigationOfferId) {
                            Text("العرض الذي وافقت عليه", color = AqariGold, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                        }
                        Text("عرض مكتبك: " + formatCurrencyAmount(row.optString("price"), row.optString("offer_currency", row.optString("currency"))) + " " + currencyLabel(row.optString("offer_currency", row.optString("currency"))), color = AqariGold, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        if (row.optString("offer_status").isNotBlank()) Text("حالة العرض: " + row.optString("offer_status"), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                        if (row.optString("offer_description").isNotBlank()) Text(row.optString("offer_description"), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                        if (row.optString("advance_amount").isNotBlank() && row.optString("advance_amount") != "null") Text("السلفة: " + row.optString("advance_amount"), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                        val contactUnlocked = row.optString("offer_status").equals("accepted", true) &&
                            row.optString("request_status").equals("accepted", true) &&
                            row.optLong("accepted_offer_id") == row.optLong("offer_id") &&
                            row.optString("buyer_phone").isNotBlank()
                        if (contactUnlocked) {
                            val buyerPhone = normalizeContactPhone(row.optString("buyer_phone"))
                            val buyerName = row.optString("buyer_name").ifBlank { "المشتري" }
                            val requestDetails = mutableListOf<String>()
                            fun addRequestDetail(label: String, value: String) {
                                if (value.isNotBlank() && value != "null") requestDetails.add("$label: $value")
                            }
                            addRequestDetail("نوع العقار", row.optString("property_type"))
                            addRequestDetail("نوع الطلب", row.optString("request_kind"))
                            addRequestDetail("المحافظة", row.optString("governorate"))
                            addRequestDetail("العنوان", row.optString("address", row.optString("area_name")))
                            addRequestDetail("الطابق", row.optString("floor"))
                            addRequestDetail("المساحة", row.optString("area_m2").takeUnless { it == "null" }?.plus(" م²").orEmpty())
                            addRequestDetail("عدد الغرف", row.optString("rooms_text", row.optString("rooms_count")))
                            addRequestDetail("الإكساء", row.optString("finishing"))
                            addRequestDetail("الطابو", row.optString("deed_type"))
                            if (!row.isNull("has_nassiya")) addRequestDetail("النصية", if (row.optBoolean("has_nassiya")) "نعم" else "لا")
                            if (!row.isNull("has_utilities")) addRequestDetail("المنافع", if (row.optBoolean("has_utilities")) "نعم" else "لا")
                            val budgetCurrencyLabel = currencyLabel(row.optString("currency"))
                            addRequestDetail("الميزانية", "من " + formatCurrencyAmount(row.optString("budget_min"), row.optString("currency")) + " إلى " + formatCurrencyAmount(row.optString("budget_max"), row.optString("currency")) + " " + budgetCurrencyLabel)
                            val possibleAdvance = row.optString("advance_max").takeUnless { it.isBlank() || it == "null" }.orEmpty()
                            addRequestDetail("السلفة", possibleAdvance)
                            addRequestDetail("تفاصيل إضافية", row.optString("details"))
                            val offerCurrencyLabel = currencyLabel(row.optString("offer_currency", row.optString("currency")))
                            val offerAdvanceText = row.optString("advance_amount")
                                .takeUnless { it.isBlank() || it == "null" } ?: "غير محددة"
                            val whatsappText = "مرحباً " + buyerName + "، معك المكتب العقاري الذي قدّم العرض على طلبك عبر منصة عقاري AI. وصلنا إشعار موافقتك على عرضنا، ويسعدنا التواصل معك لاستكمال التفاصيل.\n\nتفاصيل طلبك:\n" + requestDetails.joinToString("\n") + "\n\nتفاصيل العرض الذي وافقت عليه:\nالسعر: " + formatCurrencyAmount(row.optString("price"), row.optString("offer_currency", row.optString("currency"))) + " " + offerCurrencyLabel + "\nالسلفة: " + offerAdvanceText + "\nالتفاصيل: " + row.optString("offer_description").ifBlank { "لا توجد تفاصيل إضافية" }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(modifier = Modifier.weight(1f), onClick = {
                                    openWhatsAppChat(context, buyerPhone, whatsappText)
                                }) { Icon(Icons.Outlined.Chat, null); Spacer(Modifier.width(5.dp)); Text("واتساب") }
                                OutlinedButton(modifier = Modifier.weight(1f), onClick = {
                                    openPhoneDialer(context, buyerPhone)
                                }) { Icon(Icons.Outlined.Call, null); Spacer(Modifier.width(5.dp)); Text("اتصال") }
                            }
                        } else Text("تظهر بيانات التواصل بعد قبول عرضك من المشتري.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                    } else if (role == AccountRole.BUSINESS) {
                        if (closed) {
                            Text("تم إغلاق الطلب، ولا يمكن تقديم عرض جديد.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                        } else {
                            Text("قدّم سعراً وتفاصيل واضحة ليتمكن صاحب الطلب من مقارنة العروض.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                            OutlinedTextField(offerPrice, { offerPrice = it.filter { ch -> ch.isDigit() || ch == '.' } }, modifier = Modifier.fillMaxWidth(), label = { Text("سعر العرض") }, singleLine = true)
                            Text("اختر عملة العرض — الاختيار إلزامي", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(selected = offerCurrency == "SYP_NEW", onClick = { offerCurrency = "SYP_NEW" }, label = { Text("ليرة سورية جديدة") })
                                FilterChip(selected = offerCurrency == "SYP", onClick = { offerCurrency = "SYP" }, label = { Text("ليرة سورية قديمة") })
                            }
                            OutlinedTextField(offerAdvance, { offerAdvance = it }, modifier = Modifier.fillMaxWidth(), label = { Text("السلفة") }, singleLine = true)
                            OutlinedTextField(offerDescription, { offerDescription = it }, modifier = Modifier.fillMaxWidth(), label = { Text("تفاصيل العرض") }, minLines = 2)
                            Button(enabled = !busy && offerCurrency.isNotBlank() && (offerPrice.toDoubleOrNull()?.let { it > 0 } == true), modifier = Modifier.fillMaxWidth(), onClick = {
                                scope.launch {
                                    busy = true
                                    try {
                                        val response = AqariApi.submitOffer(context, requestId, offerPrice.toDoubleOrNull()!!, offerCurrency, offerDescription.trim(), offerAdvance.trim().take(120).takeIf { it.isNotBlank() })
                                        message = response.optString("message", response.optString("_error", "تعذر إرسال العرض"))
                                        if (response.optBoolean("success")) { offerPrice = ""; offerCurrency = ""; offerAdvance = ""; offerDescription = ""; reload() }
                                    } catch (e: Exception) {
                                        message = e.message ?: "تعذر إرسال العرض بسبب مشكلة اتصال."
                                    } finally { busy = false }
                                }
                            }) { Text(if (busy) "جار إرسال العرض..." else "إرسال العرض لصاحب الطلب") }
                        }
                    } else if (role == AccountRole.PERSONAL && personalView == "offers") {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Text("العروض المستلمة", color = AqariGold, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            Text(visibleOffers.size.toString() + " عرض", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                        }
                        if (visibleOffers.isEmpty()) Text("بانتظار عروض المكاتب العقارية.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                        for (offer in visibleOffers) {
                            val offerStatus = offer.optString("status", offer.optString("offer_status", "pending"))
                            val accepted = offerStatus.equals("accepted", true) || offer.optBoolean("is_accepted", false)
                            val rejected = offerStatus.equals("rejected", true)
                            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant), shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, AqariGold.copy(alpha = 0.22f))) {
                                Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    if (navigationOfferId > 0L && offer.optLong("id") == navigationOfferId) {
                                        Text("العرض الذي وصلك الإشعار بشأنه", color = AqariGold, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                                    }
                                    Text(offer.optString("office_name", "مكتب عقاري"), color = AqariGold, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                    Text(formatCurrencyAmount(offer.optString("price"), offer.optString("currency")) + " " + currencyLabel(offer.optString("currency", "USD")), color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                                    if (offer.optString("description").isNotBlank()) Text(offer.optString("description"), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp, lineHeight = 18.sp)
                                    when {
                                        accepted -> Text("هذا هو العرض الذي اخترته.", color = AqariGold, fontSize = 11.sp)
                                        rejected -> Text("لم يتم اختيار هذا العرض.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                                        closed -> Text("أُغلق الطلب بعد حسم الاختيار.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                                        else -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Button(enabled = !busy, modifier = Modifier.weight(1f), onClick = {
                                                scope.launch {
                                                    busy = true
                                                    try {
                                                        val response = AqariApi.acceptOffer(context, requestId, offer.optLong("id"))
                                                        message = response.optString("message", response.optString("_error", "تعذر اعتماد العرض"))
                                                        if (response.optBoolean("success")) reload()
                                                    } catch (e: Exception) {
                                                        message = e.message ?: "تعذر اعتماد العرض بسبب مشكلة اتصال."
                                                    } finally { busy = false }
                                                }
                                            }) { Text("قبول الطلب وإظهار رقمي") }
                                            OutlinedButton(enabled = !busy, onClick = {
                                                scope.launch {
                                                    busy = true
                                                    try {
                                                        val response = AqariApi.rejectOffer(context, requestId, offer.optLong("id"))
                                                        message = response.optString("message", response.optString("_error", "تعذر رفض العرض"))
                                                        if (response.optBoolean("success")) reload()
                                                    } catch (e: Exception) {
                                                        message = e.message ?: "تعذر تحديث العرض بسبب مشكلة اتصال."
                                                    } finally { busy = false }
                                                }
                                            }) { Text("رفض الطلب") }
                                        }
                                    }
                                }
                            }
                        }
                    } else if (role == AccountRole.PERSONAL && personalView == "requests" && !closed) {
                        OutlinedButton(enabled = !busy, modifier = Modifier.fillMaxWidth(), onClick = {
                            scope.launch {
                                busy = true
                                try {
                                    val response = AqariApi.deleteReverseRequest(context, requestId)
                                    message = response.optString("message", response.optString("_error", "تعذر حذف الطلب"))
                                    if (response.optBoolean("success")) reload()
                                } catch (e: Exception) {
                                    message = e.message ?: "تعذر حذف الطلب بسبب مشكلة اتصال."
                                } finally { busy = false }
                            }
                        }) {
                            Icon(Icons.Outlined.DeleteOutline, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("حذف الطلب")
                        }
                    }
                }
            }
        }

        if (message.isNotBlank()) item { Text(message, color = AqariGold, fontSize = 12.sp, lineHeight = 18.sp) }
        if (!(role == AccountRole.PERSONAL && personalView == "create")) item {
            OutlinedButton(onClick = { scope.launch { reload() } }, modifier = Modifier.fillMaxWidth(), enabled = !loading && !busy) {
                Icon(Icons.Outlined.Refresh, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("تحديث الطلبات والعروض")
            }
        }
    }
}

@Composable
private fun ProfilePage(
    context: Context, role: AccountRole, activated: Boolean, darkMode: Boolean,
    referralContestEnabled: Boolean,
    devicePerformance: String, musicDisabled: Boolean, fontSize: Float,
    onRoleChange: (AccountRole) -> Unit, onThemeChange: (Boolean) -> Unit,
    onDevicePerformanceChange: (String) -> Unit,
    onMusicDisabledChange: (Boolean) -> Unit,
    onFontSizeChange: (Float) -> Unit,
    onAuthStateChanged: (String, Boolean) -> Unit,
    onLoginSuccess: () -> Unit,
    onAccountDeleted: () -> Unit,
    initialRegisterMode: Boolean = false,
    onInitialRegisterConsumed: () -> Unit = {}
) {
    var phone by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var registerMode by remember { mutableStateOf(initialRegisterMode) }
    var registerStep by remember { mutableIntStateOf(1) }
    LaunchedEffect(initialRegisterMode) {
        if (initialRegisterMode) onInitialRegisterConsumed()
    }
    var forgotMode by remember { mutableStateOf(false) }
    var forgotOtpSent by remember { mutableStateOf(false) }
    var forgotVerificationId by remember { mutableStateOf("") }
    var forgotCode by remember { mutableStateOf("") }
    var forgotNewPassword by remember { mutableStateOf("") }
    var registerName by remember { mutableStateOf("") }
    var registerPhone by remember { mutableStateOf("") }
    var registerPassword by remember { mutableStateOf("") }
    var registerAccountType by remember { mutableStateOf("personal") }
    var registerGovernorate by remember { mutableStateOf("") }
    var registerReferralCode by remember { mutableStateOf("") }
    var registrationConsentAccepted by remember { mutableStateOf(false) }
    var registrationConsentError by remember { mutableStateOf("") }
    var registrationPolicyDialog by remember { mutableStateOf<String?>(null) }
    var otpCode by remember { mutableStateOf("") }
    var verificationId by remember { mutableStateOf("") }
    var otpSent by remember { mutableStateOf(false) }
    var activationCode by remember { mutableStateOf("") }
    var showBusinessActivationCard by remember { mutableStateOf(false) }
    var governorate by remember { mutableStateOf("") }
    var newName by remember { mutableStateOf("") }
    var namePassword by remember { mutableStateOf("") }
    var deletePassword by remember { mutableStateOf("") }
    var deleteConfirmOne by remember { mutableStateOf(false) }
    var deleteConfirmTwo by remember { mutableStateOf(false) }
    var deletePhrase by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var profile by remember { mutableStateOf<JSONObject?>(null) }
    var downgradeRequest by remember { mutableStateOf<JSONObject?>(null) }
    var downgradeReason by remember { mutableStateOf("") }
    var showDowngradeDialog by remember { mutableStateOf(false) }
    var avatarBusy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val avatarSymbol = profile?.optString("avatarSymbol").orEmpty().ifBlank { "م" }
    val avatarBitmap = remember(profile?.optString("avatarData")) {
        runCatching {
            val encoded = profile?.optString("avatarData").orEmpty().substringAfter(",", "")
            if (encoded.isBlank()) null else BitmapFactory.decodeByteArray(Base64.decode(encoded, Base64.DEFAULT), 0, Base64.decode(encoded, Base64.DEFAULT).size)?.asImageBitmap()
        }.getOrNull()
    }
    val avatarPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) scope.launch {
            avatarBusy = true
            val dataUrl = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        val bitmap = BitmapFactory.decodeStream(stream)
                        val factor = minOf(1f, 1000f / maxOf(bitmap.width, bitmap.height))
                        val scaled = if (factor < 1f) Bitmap.createScaledBitmap(bitmap, (bitmap.width * factor).toInt(), (bitmap.height * factor).toInt(), true) else bitmap
                        val output = ByteArrayOutputStream()
                        scaled.compress(Bitmap.CompressFormat.JPEG, 76, output)
                        "data:image/jpeg;base64," + Base64.encodeToString(output.toByteArray(), Base64.NO_WRAP)
                    }.orEmpty()
                }.getOrDefault("")
            }
            if (dataUrl.isNotBlank()) {
                val saved = AqariApi.saveAvatar(context, dataUrl)
                error = saved.optString("message", saved.optString("_error", "تعذر حفظ الصورة الشخصية"))
                if (saved.optBoolean("success")) {
                    val refreshed = AqariApi.profile(context)
                    if (refreshed.optBoolean("success")) profile = refreshed
                }
            } else error = "تعذر قراءة الصورة المحددة."
            avatarBusy = false
        }
    }
    val requestImagePermission = rememberImageAccessRequest { avatarPicker.launch("image/*") }
    suspend fun saveAvatarSymbol(symbol: String) {
        avatarBusy = true
        val saved = runCatching { AqariApi.saveAvatar(context, symbol) }
            .getOrElse { JSONObject().put("_error", it.message ?: "تعذر حفظ الصورة الرمزية") }
        error = saved.optString("message", saved.optString("_error", "تعذر حفظ الصورة الرمزية"))
        if (saved.optBoolean("success")) {
            val refreshed = AqariApi.profile(context)
            if (refreshed.optBoolean("success")) profile = refreshed
        }
        avatarBusy = false
    }
    suspend fun refreshProfile() {
        if (!AqariApi.hasSession(context)) {
            profile = null
            loading = false
            return
        }
        loading = true
        val r = runCatching { AqariApi.profile(context) }.getOrNull()
        if (r != null && r.optBoolean("success")) {
            profile = r
            downgradeRequest = runCatching { AqariApi.accountDowngradeRequest(context) }.getOrNull()?.optJSONObject("request")
            governorate = r.optString("governorate")
            newName = r.optString("name")
            onAuthStateChanged(r.optString("accountType", "personal"), r.optBoolean("isBusinessAccount"))
            error = ""
        } else {
            error = r?.optString("_error")?.takeIf { it.isNotBlank() } ?: "تعذر تحديث بيانات الملف الشخصي."
        }
        loading = false
    }
    LaunchedEffect(Unit) { refreshProfile() }
    if (showDowngradeDialog) {
        AlertDialog(
            onDismissRequest = { if (!loading) showDowngradeDialog = false },
            title = { Text("طلب تحويل الحساب إلى شخصي", color = AqariGold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("سيبقى حسابك تجارياً حتى تراجع الإدارة الطلب وتوافق عليه. مدة المراجعة تصل إلى 48 ساعة.")
                    OutlinedTextField(value = downgradeReason, onValueChange = { downgradeReason = it }, modifier = Modifier.fillMaxWidth(), label = { Text("سبب التحويل (اختياري)") }, minLines = 2, maxLines = 4)
                }
            },
            confirmButton = {
                TextButton(enabled = !loading, onClick = {
                    scope.launch {
                        loading = true
                        val r = AqariApi.submitAccountDowngradeRequest(context, downgradeReason)
                        if (r.optBoolean("success")) {
                            downgradeRequest = r.optJSONObject("request")
                            showDowngradeDialog = false
                            downgradeReason = ""
                            error = r.optString("message", "تم إرسال طلبك إلى الإدارة.")
                        } else error = r.optString("_error", r.optString("error", "تعذر إرسال طلب التحويل"))
                        loading = false
                    }
                }) { Text(if (loading) "جار الإرسال..." else "تأكيد وإرسال الطلب", color = AqariGold) }
            },
            dismissButton = { TextButton(onClick = { showDowngradeDialog = false }) { Text("إلغاء") } }
        )
    }
    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = AqariGold.copy(alpha = 0.12f)),
                shape = RoundedCornerShape(24.dp),
                border = BorderStroke(1.dp, AqariGold.copy(alpha = 0.38f)),
                elevation = CardDefaults.cardElevation(defaultElevation = 7.dp)
            ) {
                Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("مساحتك الشخصية", color = AqariGold, fontSize = 25.sp, fontWeight = FontWeight.ExtraBold)
                    Text("كل بيانات حسابك وإعداداتك ضمن بطاقات واضحة ومنظمة.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp, lineHeight = 19.sp)
                }
            }
        }

        if (!AqariApi.hasSession(context)) {
            item {
                if (!registerMode) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = RoundedCornerShape(24.dp),
                        border = BorderStroke(1.dp, AqariGold.copy(alpha = 0.34f)),
                        elevation = CardDefaults.cardElevation(defaultElevation = 7.dp)
                    ) {
                        Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(11.dp)) {
                            Text("تسجيل الدخول", color = AqariGold, fontWeight = FontWeight.Bold, fontSize = 19.sp)
                            OutlinedTextField(phone, { phone = it }, modifier = Modifier.fillMaxWidth(), label = { Text("رقم الهاتف") }, singleLine = true)
                            OutlinedTextField(password, { password = it }, modifier = Modifier.fillMaxWidth(), label = { Text("كلمة المرور") }, visualTransformation = PasswordVisualTransformation(), singleLine = true)
                            if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                            Button(enabled = !loading && phone.isNotBlank() && password.isNotBlank(), modifier = Modifier.fillMaxWidth(), onClick = {
                                scope.launch {
                                    loading = true
                                    val r = AqariApi.login(context, phone, password)
                                    if (r.optBoolean("success")) {
                                        onAuthStateChanged(r.optString("accountType", "personal"), r.optBoolean("isBusinessAccount"))
                                        val p = AqariApi.profile(context)
                                        if (p.optBoolean("success")) { profile = p; governorate = p.optString("governorate"); newName = p.optString("name") }
                                        error = "تم تسجيل الدخول بنجاح"
                                        onLoginSuccess()
                                    } else error = r.optString("_error", r.optString("error", "تعذر تسجيل الدخول"))
                                    loading = false
                                }
                            }) { Text(if (loading) "جار تسجيل الدخول..." else "تسجيل الدخول") }
                            TextButton(onClick = { registerMode = true; registerStep = 1; forgotMode = false; error = ""; otpSent = false; otpCode = ""; verificationId = ""; registrationConsentAccepted = false; registrationConsentError = "" }) {
                                Text("إنشاء حساب جديد", color = AqariGold)
                            }
                            TextButton(onClick = { forgotMode = !forgotMode; forgotOtpSent = false; error = "" }) {
                                Text(if (forgotMode) "إلغاء استعادة كلمة المرور" else "نسيت كلمة المرور؟", color = AqariGold)
                            }
                            if (forgotMode) {
                                Divider(color = AqariGold.copy(alpha = 0.22f))
                                Text("استعادة كلمة المرور", color = AqariGold, fontWeight = FontWeight.Bold)
                                OutlinedTextField(phone, { phone = it }, modifier = Modifier.fillMaxWidth(), label = { Text("رقم الهاتف المسجل") }, singleLine = true)
                                Button(enabled = !loading && phone.isNotBlank(), modifier = Modifier.fillMaxWidth(), onClick = {
                                    scope.launch {
                                        loading = true
                                        val r = AqariApi.sendOtp(context, phone, "password_reset")
                                        forgotVerificationId = r.optString("verificationId")
                                        forgotOtpSent = r.optBoolean("success") && forgotVerificationId.isNotBlank()
                                        error = if (forgotOtpSent) "تم إرسال رمز الاستعادة إلى رقمك." else r.optString("_error", r.optString("error", "تعذر إرسال الرمز"))
                                        loading = false
                                    }
                                }) { Text(if (forgotOtpSent) "إعادة إرسال الرمز" else "إرسال رمز الاستعادة") }
                                if (forgotOtpSent) {
                                    OutlinedTextField(forgotCode, { forgotCode = it }, modifier = Modifier.fillMaxWidth(), label = { Text("رمز التحقق") }, singleLine = true)
                                    OutlinedTextField(forgotNewPassword, { forgotNewPassword = it }, modifier = Modifier.fillMaxWidth(), label = { Text("كلمة المرور الجديدة") }, visualTransformation = PasswordVisualTransformation(), singleLine = true)
                                    Button(enabled = !loading && forgotCode.isNotBlank() && forgotNewPassword.length >= 6, modifier = Modifier.fillMaxWidth(), onClick = {
                                        scope.launch {
                                            loading = true
                                            val r = AqariApi.resetPassword(context, phone, forgotVerificationId, forgotCode, forgotNewPassword)
                                            error = r.optString("message", r.optString("_error", "تعذر تغيير كلمة المرور"))
                                            if (r.optBoolean("success")) { forgotMode = false; forgotOtpSent = false; forgotCode = ""; forgotNewPassword = ""; password = "" }
                                            loading = false
                                        }
                                    }) { Text("تأكيد وتغيير كلمة المرور") }
                                }
                            }
                        }
                    }
                } else {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = RoundedCornerShape(24.dp),
                        border = BorderStroke(1.dp, AqariGold.copy(alpha = 0.38f)),
                        elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
                    ) {
                        Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Outlined.PersonAdd, null, tint = AqariGold)
                                Text("إنشاء حساب جديد", color = AqariGold, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                            }
                            Text(if (registerStep == 1) "الخطوة 1 من 2 · رقم الهاتف والدعوة" else "الخطوة 2 من 2 · بيانات الحساب والتحقق", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                            if (registerStep == 1) {
                                OutlinedTextField(
                                    value = registerPhone,
                                    onValueChange = { registerPhone = it },
                                    modifier = Modifier.fillMaxWidth(),
                                    label = { Text("رقم الهاتف") },
                                    singleLine = true
                                )
                                if (referralContestEnabled) {
                                    OutlinedTextField(
                                        value = registerReferralCode,
                                        onValueChange = { registerReferralCode = it.trim().uppercase() },
                                        modifier = Modifier.fillMaxWidth(),
                                        label = { Text("رمز دعوة الصديق (اختياري)") },
                                        supportingText = { Text("أدخل الرمز الذي أرسله لك صديقك، أو اترك الحقل فارغاً.") },
                                        singleLine = true
                                    )
                                }
                                if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                                Button(enabled = !loading && registerPhone.isNotBlank(), modifier = Modifier.fillMaxWidth(), onClick = {
                                    scope.launch {
                                        loading = true
                                        val r = AqariApi.sendOtp(context, registerPhone)
                                        verificationId = r.optString("verificationId")
                                        otpSent = r.optBoolean("success") && verificationId.isNotBlank()
                                        if (otpSent) registerStep = 2
                                        error = if (otpSent) "تم إرسال رمز التحقق إلى رقمك." else r.optString("_error", r.optString("error", "تعذر إرسال الرمز"))
                                        loading = false
                                    }
                                }) { Text(if (loading) "جارٍ الإرسال..." else "التالي") }
                            } else {
                                TextButton(onClick = { registerStep = 1; error = "" }) { Text("رجوع لتعديل رقم الهاتف", color = AqariGold) }
                                Text("نوع الحساب", color = AqariGold, fontWeight = FontWeight.Bold)
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                                    listOf("personal" to "حساب شخصي", "business" to "حساب تجاري").forEach { (type, label) ->
                                        Card(
                                            modifier = Modifier.weight(1f).clickable { registerAccountType = type },
                                            shape = RoundedCornerShape(16.dp),
                                            border = BorderStroke(if (registerAccountType == type) 1.5.dp else 1.dp, if (registerAccountType == type) AqariGold else AqariGold.copy(alpha = 0.20f)),
                                            colors = CardDefaults.cardColors(containerColor = if (registerAccountType == type) AqariGold.copy(alpha = 0.10f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                                        ) {
                                            Column(Modifier.fillMaxWidth().padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                                Icon(if (type == "personal") Icons.Outlined.Person else Icons.Outlined.Business, null, tint = AqariGold)
                                                Text(label, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                                if (registerAccountType == type) Text("✓ محدد", color = AqariGold, fontSize = 11.sp)
                                            }
                                        }
                                    }
                                }
                                Text(if (registerAccountType == "business") "الحساب التجاري يحتاج تفعيل العضوية قبل نشر الإعلانات." else "الحساب الشخصي مخصص للتصفح ونشر طلبات الشراء والاستئجار.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                                OutlinedTextField(registerName, { registerName = it }, modifier = Modifier.fillMaxWidth(), label = { Text("الاسم الكامل") }, singleLine = true)
                                OutlinedTextField(registerPassword, { registerPassword = it }, modifier = Modifier.fillMaxWidth(), label = { Text("كلمة المرور") }, visualTransformation = PasswordVisualTransformation(), singleLine = true)
                                GovernoratePicker(registerGovernorate, { registerGovernorate = it })
                                OutlinedTextField(otpCode, { otpCode = it }, modifier = Modifier.fillMaxWidth(), label = { Text("رمز التحقق OTP") }, singleLine = true)
                                TextButton(enabled = !loading, onClick = {
                                    scope.launch {
                                        loading = true
                                        val r = AqariApi.sendOtp(context, registerPhone)
                                        verificationId = r.optString("verificationId")
                                        otpSent = r.optBoolean("success") && verificationId.isNotBlank()
                                        error = if (otpSent) "تم إرسال رمز تحقق جديد." else r.optString("_error", r.optString("error", "تعذر إعادة إرسال الرمز"))
                                        loading = false
                                    }
                                }) { Text("إعادة إرسال رمز التحقق", color = AqariGold) }
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Checkbox(checked = registrationConsentAccepted, onCheckedChange = {
                                        registrationConsentAccepted = it
                                        if (it) registrationConsentError = ""
                                    }, colors = CheckboxDefaults.colors(checkedColor = AqariGold))
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text("أوافق على سياسة الخصوصية وسياسة الاستخدام الخاصة بتطبيق عقاري AI.", color = MaterialTheme.colorScheme.onSurface, fontSize = 12.sp, lineHeight = 18.sp)
                                        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                            Text("سياسة الخصوصية", modifier = Modifier.clickable { registrationPolicyDialog = "privacy" }, color = AqariGold, fontSize = 12.sp, textDecoration = TextDecoration.Underline)
                                            Text("سياسة الاستخدام", modifier = Modifier.clickable { registrationPolicyDialog = "terms" }, color = AqariGold, fontSize = 12.sp, textDecoration = TextDecoration.Underline)
                                        }
                                    }
                                }
                                if (registrationConsentError.isNotBlank()) Text(registrationConsentError, color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                                if (error.isNotBlank()) Text(error, color = if (otpSent) AqariGold else MaterialTheme.colorScheme.error, fontSize = 12.sp)
                                Button(enabled = !loading && otpCode.isNotBlank() && registerName.isNotBlank() && registerGovernorate.isNotBlank() && registerPassword.length >= 6 && registrationConsentAccepted, modifier = Modifier.fillMaxWidth(), onClick = {
                                    scope.launch {
                                        loading = true
                                        val r = AqariApi.register(context, registerPhone, verificationId, otpCode, registerPassword, registerName, registerGovernorate, registerAccountType, legalConsent = true, referralCode = if (referralContestEnabled) registerReferralCode else "")
                                        if (r.optBoolean("success")) {
                                            onAuthStateChanged(registerAccountType, r.optBoolean("isBusinessAccount"))
                                            val p = AqariApi.profile(context)
                                            if (p.optBoolean("success")) { profile = p; governorate = p.optString("governorate") }
                                            error = r.optString("message", "تم إنشاء الحساب")
                                            onLoginSuccess()
                                        } else error = r.optString("_error", r.optString("error", "تعذر إنشاء الحساب"))
                                        loading = false
                                    }
                                }) { Text(if (loading) "جار إنشاء الحساب..." else "تأكيد الرمز وإنشاء الحساب") }
                            }
                            TextButton(onClick = { registerMode = false; registerStep = 1; forgotMode = false; error = ""; otpSent = false }) {
                                Text("العودة لتسجيل الدخول", color = AqariGold)
                            }
                        }
                    }
                }
            }
        } else {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(24.dp),
                    border = BorderStroke(1.dp, AqariGold.copy(alpha = 0.34f)),
                    elevation = CardDefaults.cardElevation(defaultElevation = 7.dp)
                ) {
                    Column(Modifier.fillMaxWidth().background(Brush.linearGradient(listOf(Color(0xFF2B2418), MaterialTheme.colorScheme.surface, Color(0xFF17191B)))).padding(20.dp), verticalArrangement = Arrangement.spacedBy(13.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            Box(
                                Modifier.size(100.dp).clip(RoundedCornerShape(29.dp)).background(Brush.linearGradient(listOf(AqariGold.copy(alpha = 0.30f), MaterialTheme.colorScheme.surfaceVariant))),
                                contentAlignment = Alignment.Center
                            ) {
                                if (avatarBitmap != null) {
                                    Image(bitmap = avatarBitmap, contentDescription = "الصورة الشخصية", modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(27.dp)), contentScale = ContentScale.Crop)
                                } else {
                                    Text(avatarSymbol, color = AqariGold, fontSize = 36.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Text(profile?.optString("name").orEmpty(), color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, fontSize = 19.sp)
                                Text(profile?.optString("phone").orEmpty(), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                                Text(if (activated) "عضوية تجارية مفعّلة" else "الحساب " + if (role == AccountRole.PERSONAL) "الشخصي" else "التجاري غير المفعّل", color = AqariGold, fontSize = 11.sp)
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(enabled = !avatarBusy, onClick = { requestImagePermission() }, modifier = Modifier.weight(1f)) {
                                Text(if (avatarBusy) "جار الحفظ..." else "اختيار صورة")
                            }
                            OutlinedButton(enabled = !loading, onClick = { scope.launch { refreshProfile() } }, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Outlined.Refresh, contentDescription = null)
                                Spacer(Modifier.width(5.dp))
                                Text("تحديث البيانات")
                            }
                        }
                        Divider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f))
                        Text("اختر أفاتارك", color = AqariGold, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Text("نفس الأفاتارات الخمسة الموجودة في الصفحة الرئيسية", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp)
                        listOf("م", "⌂", "⚖", "✦", "🏡").chunked(3).forEach { symbols ->
                            Row(horizontalArrangement = Arrangement.spacedBy(9.dp), modifier = Modifier.fillMaxWidth()) {
                                symbols.forEach { symbol ->
                                    val selectedAvatar = avatarSymbol == symbol && avatarBitmap == null
                                    Card(
                                        modifier = Modifier.size(52.dp).clickable(enabled = !avatarBusy) { scope.launch { saveAvatarSymbol(symbol) } },
                                        shape = CircleShape,
                                        colors = CardDefaults.cardColors(containerColor = if (selectedAvatar) AqariGold.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceVariant),
                                        border = BorderStroke(if (selectedAvatar) 2.dp else 1.dp, if (selectedAvatar) AqariGold else MaterialTheme.colorScheme.outlineVariant),
                                        elevation = CardDefaults.cardElevation(defaultElevation = if (selectedAvatar) 4.dp else 1.dp)
                                    ) {
                                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                            Text(symbol, fontSize = 21.sp, color = if (selectedAvatar) AqariGold else MaterialTheme.colorScheme.onSurface)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            item {
                AqariLuxuryCard {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("تعديل الاسم", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
                        OutlinedTextField(newName, { newName = it }, modifier = Modifier.fillMaxWidth(), label = { Text("الاسم الجديد") })
                        OutlinedTextField(namePassword, { namePassword = it }, modifier = Modifier.fillMaxWidth(), label = { Text("كلمة المرور للتأكيد") }, visualTransformation = PasswordVisualTransformation())
                        Button(enabled = newName.trim().length >= 2 && namePassword.isNotBlank() && !loading, onClick = {
                            scope.launch {
                                loading = true
                                val r = AqariApi.updateName(context, profile?.optString("phone").orEmpty(), namePassword, newName.trim())
                                error = r.optString("message", r.optString("_error", "تعذر تحديث الاسم"))
                                if (r.optBoolean("success")) { namePassword = ""; profile = AqariApi.profile(context) }
                                loading = false
                            }
                        }) { Text("حفظ الاسم") }
                    }
                }
            }
            item {
                AqariLuxuryCard {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("المحافظة", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
                        GovernoratePicker(governorate, { governorate = it })
                        Button(onClick = { scope.launch { val r = AqariApi.saveGovernorate(context, governorate); error = r.optString("message", r.optString("_error")) } }) { Text("حفظ المحافظة") }
                    }
                }
            }
            item {
                AqariLuxuryCard {
                    Column(Modifier.fillMaxWidth().padding(15.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("نوع الحساب", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                            Card(modifier = Modifier.weight(1f), shape = RoundedCornerShape(14.dp),
                                border = if (role == AccountRole.PERSONAL) BorderStroke(1.5.dp, AqariGold) else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                colors = CardDefaults.cardColors(containerColor = if (role == AccountRole.PERSONAL) AqariGold.copy(alpha = 0.10f) else MaterialTheme.colorScheme.surfaceVariant)) {
                                Column(Modifier.fillMaxWidth().padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                    Icon(Icons.Outlined.Person, null, tint = if (role == AccountRole.PERSONAL) AqariGold else MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text("شخصي", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
                                    Text(if (role == AccountRole.PERSONAL) "الحساب الحالي" else "بانتظار موافقة الإدارة", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp)
                                }
                            }
                            Card(modifier = Modifier.weight(1f).clickable { showBusinessActivationCard = true }, shape = RoundedCornerShape(14.dp),
                                border = if (role == AccountRole.BUSINESS) BorderStroke(1.5.dp, AqariGold) else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                colors = CardDefaults.cardColors(containerColor = if (role == AccountRole.BUSINESS) AqariGold.copy(alpha = 0.10f) else MaterialTheme.colorScheme.surfaceVariant)) {
                                Column(Modifier.fillMaxWidth().padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                    Icon(Icons.Outlined.Business, null, tint = if (role == AccountRole.BUSINESS) AqariGold else MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text("تجاري", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
                                    Text(if (role == AccountRole.BUSINESS) "الحساب الحالي" else "يتطلب كود تفعيل جديد", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp)
                                }
                            }
                        }
                        if (role == AccountRole.BUSINESS && activated) {
                            if (downgradeRequest?.optString("status") == "pending") {
                                Text("طلب التحويل إلى شخصي قيد المراجعة. ستصلك النتيجة خلال مدة أقصاها 48 ساعة.", color = AqariGold, fontSize = 12.sp, lineHeight = 18.sp)
                                TextButton(enabled = !loading, onClick = { scope.launch { loading = true; val r = AqariApi.accountDowngradeRequest(context); downgradeRequest = r.optJSONObject("request"); error = r.optString("_error"); loading = false } }) { Text("تحديث حالة الطلب", color = AqariGold) }
                            } else {
                                Button(enabled = !loading, modifier = Modifier.fillMaxWidth(), onClick = { showDowngradeDialog = true }) {
                                    Text(if (downgradeRequest?.optString("status") == "rejected") "إعادة تقديم طلب التحويل" else "طلب التحويل إلى حساب شخصي")
                                }
                            }
                        } else if (role == AccountRole.PERSONAL && profile?.optBoolean("businessConversionUsed") == true) {
                            Text("للعودة إلى الحساب التجاري، أدخل كود تفعيل تجاري جديد.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                        }
                    }
                }
            }
            if (!activated && showBusinessActivationCard) item {
                AqariLuxuryCard {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("تفعيل الحساب التجاري", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
                        Text("أدخل كود التفعيل لأول مرة فقط. بعد نجاح التفعيل يمكنك التبديل بين الحسابين دون إعادة إدخال الكود.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp, lineHeight = 17.sp)
                        OutlinedTextField(activationCode, { activationCode = it.uppercase() }, modifier = Modifier.fillMaxWidth(), label = { Text("كود التفعيل") })
                        Button(enabled = activationCode.isNotBlank() && !loading, modifier = Modifier.fillMaxWidth(), onClick = {
                            scope.launch {
                                loading = true
                                val r = AqariApi.activateBusiness(context, activationCode, true)
                                if (r.optBoolean("success")) {
                                    onAuthStateChanged("business", r.optBoolean("isBusinessAccount"))
                                    onRoleChange(AccountRole.BUSINESS)
                                    error = r.optString("message"); activationCode = ""
                                    val p = AqariApi.profile(context); if (p.optBoolean("success")) profile = p
                                } else error = r.optString("_error", r.optString("error"))
                                loading = false
                            }
                        }) { Text("تفعيل والتحويل إلى الحساب التجاري") }
                        OutlinedButton(
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                val supportMessage = "مرحباً فريق دعم عقاري AI، أرغب بالحصول على كود تفعيل الحساب التجاري. يرجى تزويدي بمتطلبات التفعيل."
                                if (!openWhatsAppChat(context, SUPPORT_PHONE, supportMessage)) {
                                    error = "تعذر فتح واتساب. حاول مرة أخرى."
                                }
                            }
                        ) {
                            Icon(Icons.Outlined.SupportAgent, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("الحصول على كود التفعيل")
                        }
                    }
                }
            }
            item {
                AqariLuxuryCard {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("أداء الجهاز والمؤثرات", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
                        Text("اختر مستوى الأداء لتحديد كثافة المؤثرات البصرية.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { onDevicePerformanceChange("strong") }, modifier = Modifier.weight(1f)) { Text(if (devicePerformance == "strong") "✓ جهازي قوي" else "جهازي قوي ✨") }
                            OutlinedButton(onClick = { onDevicePerformanceChange("weak") }, modifier = Modifier.weight(1f)) { Text(if (devicePerformance == "weak") "✓ جهازي محدود" else "جهازي محدود") }
                        }
                    }
                }
            }
            if (!musicDisabled) item {
                AqariLuxuryCard {
                    Column(Modifier.padding(16.dp)) {
                        Text("الموسيقى الخلفية", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
                        Text("يمكنك منع تشغيل الموسيقى تلقائياً على هذا الجهاز.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("السماح بالموسيقى حسب إعدادات المنصة", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f), fontSize = 12.sp)
                            Switch(checked = false, onCheckedChange = onMusicDisabledChange)
                        }
                    }
                }
            }
            item {
                AqariLuxuryCard {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("حجم الخط", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
                        Text(fontSize.toInt().toString() + "px", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                        Slider(value = fontSize, onValueChange = onFontSizeChange, valueRange = 12f..34f, steps = 21)
                        Text("يُطبّق حجم النص على واجهات التطبيق ويحفظ على هذا الجهاز.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                    }
                }
            }
            item {
                AqariLuxuryCard {
                    Column(Modifier.padding(16.dp)) {
                        Text("المظهر", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(if (darkMode) "الوضع الليلي" else "الوضع النهاري", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                            Switch(checked = darkMode, onCheckedChange = onThemeChange)
                        }
                    }
                }
            }
            item {
                AqariLuxuryCard {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("حذف الحساب نهائياً", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                        Text("سيؤدي ذلك إلى حذف الحساب وبياناته الشخصية. لا يمكن التراجع عن العملية.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                        OutlinedTextField(deletePassword, { deletePassword = it }, modifier = Modifier.fillMaxWidth(), label = { Text("كلمة المرور") }, visualTransformation = PasswordVisualTransformation())
                        Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(deleteConfirmOne, { deleteConfirmOne = it }); Text("أؤكد أنني أريد حذف الحساب", color = MaterialTheme.colorScheme.onSurface, fontSize = 12.sp) }
                        Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(deleteConfirmTwo, { deleteConfirmTwo = it }); Text("أفهم أن الحذف نهائي", color = MaterialTheme.colorScheme.onSurface, fontSize = 12.sp) }
                        OutlinedTextField(deletePhrase, { deletePhrase = it }, modifier = Modifier.fillMaxWidth(), label = { Text("اكتب: حذف حسابي") })
                        Button(
                            enabled = deletePassword.isNotBlank() && deleteConfirmOne && deleteConfirmTwo && deletePhrase == "حذف حسابي" && !loading,
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                scope.launch {
                                    loading = true
                                    val r = AqariApi.deleteAccount(context, deletePassword, deleteConfirmOne, deleteConfirmTwo, deletePhrase)
                                    val deleteSucceeded = r.optBoolean("success")
                                    val responseMessage = r.optString("message", r.optString("_error", "تعذر حذف الحساب"))
                                    val messageIndicatesExpiredSession = responseMessage.contains("جلسة") &&
                                        (responseMessage.contains("قديمة") || responseMessage.contains("غير صالحة") || responseMessage.contains("انتهت"))
                                    val mustLogout = deleteSucceeded || r.optInt("_http_status") == 401 || messageIndicatesExpiredSession
                                    if (mustLogout) {
                                        // Account deletion ends the local session exactly like an explicit logout.
                                        AqariApi.clearSession(context)
                                        profile = null
                                        onAuthStateChanged("personal", false)
                                        onRoleChange(AccountRole.PERSONAL)
                                        if (deleteSucceeded) onAccountDeleted()
                                        error = if (deleteSucceeded) "تم حذف الحساب وتسجيل الخروج تلقائياً."
                                            else "الجلسة غير صالحة؛ تم تسجيل الخروج. سجّل الدخول مجدداً."
                                    } else {
                                        error = responseMessage
                                    }
                                    loading = false
                                }
                            }
                        ) { Text("تأكيد حذف الحساب نهائياً") }
                    }
                }
            }
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(22.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
                ) {
                    OutlinedButton(
                        onClick = { AqariApi.clearSession(context); profile = null; onAuthStateChanged("personal", false); onRoleChange(AccountRole.PERSONAL) },
                        modifier = Modifier.fillMaxWidth().padding(10.dp)
                    ) { Text("تسجيل الخروج") }
                }
            }
        }
        if (error.isNotBlank()) item { Text(error, color = AqariGold, fontSize = 12.sp) }
    }
    registrationPolicyDialog?.let { policy ->
        val policyTitle = if (policy == "privacy") "سياسة الخصوصية" else "سياسة الاستخدام"
        val policyBody = if (policy == "privacy") PRIVACY_POLICY_TEXT else TERMS_OF_USE_TEXT
        AlertDialog(
            onDismissRequest = { registrationPolicyDialog = null },
            title = { Text(policyTitle, color = AqariGold, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    policyBody,
                    modifier = Modifier.heightIn(max = 440.dp).verticalScroll(rememberScrollState()),
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 12.sp,
                    lineHeight = 21.sp
                )
            },
            confirmButton = {
                TextButton(onClick = { registrationPolicyDialog = null }) {
                    Text("إغلاق", color = AqariGold)
                }
            },
            containerColor = MaterialTheme.colorScheme.surface
        )
    }
}


@Composable
private fun AppInfoPage() {
    LazyColumn(Modifier.fillMaxSize().padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item { Text("معلومات التطبيق", color = AqariGold, fontSize = 25.sp, fontWeight = FontWeight.Bold) }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), shape = RoundedCornerShape(18.dp), border = BorderStroke(1.dp, AqariGold.copy(alpha = 0.22f))) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("عقاري AI", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    Text("المستشار العقاري الذكي", color = AqariGold, fontSize = 13.sp)
                    Text("رقم الإصدار: ${BuildConfig.VERSION_NAME}", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                    Text("صُمّم وطُوّر بواسطة شركة شام العقارية – حماة، سوريا", color = MaterialTheme.colorScheme.onSurface, fontSize = 13.sp, lineHeight = 20.sp)
                }
            }
        }
    }
}

@Composable
private fun MyListingsPage(context: Context) {
    val rows = remember { mutableStateListOf<JSONObject>() }
    var loading by remember { mutableStateOf(true) }
    var message by remember { mutableStateOf("") }
    var editingId by remember { mutableStateOf(0L) }
    var editTitle by remember { mutableStateOf("") }
    var editPrice by remember { mutableStateOf("") }
    var editOriginalPrice by remember { mutableStateOf("") }
    var editLegacyCurrency by remember { mutableStateOf(false) }
    var editPriceConfirmed by remember { mutableStateOf(false) }
    var editDescription by remember { mutableStateOf("") }
    var editPhone by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    suspend fun reload() {
        loading = true
        rows.clear()
        val r = AqariApi.myProperties(context)
        val arr = r.optJSONArray("properties") ?: JSONArray()
        for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { rows.add(it) }
        message = r.optString("_error")
        loading = false
    }
    LaunchedEffect(Unit) { reload() }
    LazyColumn(Modifier.fillMaxSize().padding(18.dp), verticalArrangement = Arrangement.spacedBy(11.dp)) {
        item { Text("منشوراتي العقارية", color = AqariGold, fontSize = 24.sp, fontWeight = FontWeight.Bold) }
        item { OutlinedButton(onClick = { scope.launch { reload() } }) { Text("تحديث المنشورات") } }
        if (loading) item { Text("جار تحميل منشوراتك...", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        if (message.isNotBlank()) item { Text(message, color = MaterialTheme.colorScheme.error) }
        if (!loading && rows.isEmpty() && message.isBlank()) item { Text("لا توجد منشورات مرتبطة بحسابك.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        items(rows.size) { index ->
            val row = rows[index]
            val id = row.optLong("id")
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, AqariGold.copy(alpha = 0.22f))) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Text(row.optString("title"), color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
                    Text(row.optString("status"), color = AqariGold, fontSize = 12.sp)
                    Text(formatCurrencyAmount(row.optString("price"), row.optString("currency")) + " " + currencyLabel(row.optString("currency")) + " · " + row.optString("city"), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                    if (editingId == id) {
                        OutlinedTextField(editTitle, { editTitle = it }, modifier = Modifier.fillMaxWidth(), label = { Text("العنوان") })
                        OutlinedTextField(editPrice, { editPrice = it }, modifier = Modifier.fillMaxWidth(), label = { Text("السعر بالليرة السورية الجديدة") })
                        if (editLegacyCurrency) {
                            Text("السعر الحالي محفوظ بعملة سابقة. أدخل قيمته الصحيحة بالليرة السورية الجديدة قبل الحفظ.", color = MaterialTheme.colorScheme.error, fontSize = 12.sp, lineHeight = 18.sp)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(checked = editPriceConfirmed, onCheckedChange = { editPriceConfirmed = it })
                                Text("أؤكد أنني حوّلت السعر إلى الليرة السورية الجديدة", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                            }
                        }
                        OutlinedTextField(editDescription, { editDescription = it }, modifier = Modifier.fillMaxWidth(), label = { Text("الوصف") }, minLines = 2)
                        OutlinedTextField(editPhone, { editPhone = it }, modifier = Modifier.fillMaxWidth(), label = { Text("رقم التواصل") })
                        Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                            Button(enabled = editTitle.isNotBlank() && editPrice.toDoubleOrNull() != null && editPhone.isNotBlank() && (!editLegacyCurrency || (editPrice != editOriginalPrice && editPriceConfirmed)), onClick = {
                                scope.launch {
                                    val body = JSONObject()
                                        .put("title", editTitle).put("property_type", row.optString("property_type"))
                                        .put("listing_type", row.optString("listing_type")).put("city", row.optString("city"))
                                        .put("address", row.optString("address")).put("area_m2", row.optDouble("area_m2", 0.0))
                                        .put("floor", row.optString("floor")).put("finishing", row.optString("finishing"))
                                        .put("deed_type", row.optString("deed_type"))
                                        .put("details", row.optJSONObject("details") ?: JSONObject())
                                        .put("price", editPrice.toDoubleOrNull()).put("currency", "SYP_NEW")
                                        .put("description", editDescription).put("contact_phone", AqariApi.normalizePhone(editPhone))
                                        .put("whatsapp", AqariApi.normalizePhone(editPhone))
                                        .put("images", row.optJSONArray("images") ?: JSONArray())
                                    val result = AqariApi.updateProperty(context, id, body)
                                    message = result.optString("message", result.optString("_error", "تعذر حفظ التعديلات"))
                                    editingId = 0L
                                    reload()
                                }
                            }) { Text("حفظ التعديلات") }
                            TextButton(onClick = { editingId = 0L }) { Text("إلغاء") }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        TextButton(onClick = {
                            editingId = id
                            editTitle = row.optString("title")
                            editPrice = row.optString("price")
                            editOriginalPrice = row.optString("price")
                            editLegacyCurrency = row.optString("currency") != "SYP_NEW"
                            editPriceConfirmed = false
                            editDescription = row.optString("description")
                            editPhone = row.optString("contact_phone")
                        }) { Text("تعديل") }
                        if (row.optString("listing_type") == "بيع") {
                            OutlinedButton(onClick = { scope.launch { val r = AqariApi.updatePropertyStatus(context, id, "sold"); message = r.optString("message", r.optString("_error", "تم تحديث الحالة")); reload() } }) { Text("تم البيع") }
                        } else {
                            OutlinedButton(onClick = { scope.launch { val r = AqariApi.updatePropertyStatus(context, id, "rented"); message = r.optString("message", r.optString("_error", "تم تحديث الحالة")); reload() } }) { Text("تم التأجير") }
                        }
                        TextButton(onClick = { scope.launch { val r = AqariApi.deleteProperty(context, id); message = r.optString("message", r.optString("_error", "تم تنفيذ الطلب")); reload() } }) { Text("حذف الإعلان", color = MaterialTheme.colorScheme.error) }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReferralsPage(context: Context) {
    var code by remember { mutableStateOf("") }
    var visits by remember { mutableStateOf(0) }
    var message by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(true) }
    val scope = rememberCoroutineScope()
    val clipboardManager = LocalClipboardManager.current
    LaunchedEffect(Unit) {
        val r = AqariApi.referrals(context)
        code = r.optString("code")
        visits = r.optInt("unique_visits")
        message = r.optString("_error")
        loading = false
    }
    LazyColumn(Modifier.fillMaxSize().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Text("دعوة الأصدقاء", color = AqariGold, fontSize = 24.sp, fontWeight = FontWeight.Bold) }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, AqariGold.copy(alpha = 0.22f))) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("رمز الدعوة الخاص بك", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
                    if (loading) Text("جار تحميل رمز الدعوة...", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    else if (code.isNotBlank()) {
                        Text(code, color = AqariGold, fontSize = 25.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 2.sp)
                        Text("شارك هذا الرمز مع أصدقائك، وليُدخلوه عند إنشاء حساب جديد.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                        Text("الزيارات الفريدة: $visits", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = {
                                scope.launch {
                                    val r = AqariApi.recordReferralShare(context)
                                    if (r.optBoolean("success")) {
                                        val send = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, "رمز دعوتي في عقاري AI: $code") }
                                        context.startActivity(Intent.createChooser(send, "مشاركة رمز الدعوة"))
                                        message = "تم تسجيل المشاركة."
                                    } else message = r.optString("_error", "تعذر تسجيل المشاركة")
                                }
                            }) { Text("مشاركة رمز الدعوة") }
                            OutlinedButton(onClick = {
                                clipboardManager.setText(AnnotatedString(code))
                                message = "تم نسخ رمز الدعوة."
                            }) { Text("نسخ الرمز") }
                        }
                    } else Text(message.ifBlank { "تعذر تحميل رمز الدعوة." }, color = MaterialTheme.colorScheme.error)
                    if (message.isNotBlank() && code.isNotBlank()) Text(message, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun SupportPage(context: Context, onOpenLiveChat: () -> Unit) {
    var result by remember { mutableStateOf("") }
    val email = "aqariaisy@gmail.com"
    val whatsapp = "963950509594"
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("تواصل معنا", color = AqariGold, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Text("اختر قناة التواصل المناسبة للتواصل مع فريق عقاري AI.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), border = BorderStroke(1.dp, AqariGold.copy(alpha = .25f))) {
            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    val body = "مرحباً فريق دعم عقاري AI"
                    if (!openWhatsAppChat(context, whatsapp, body)) result = "تعذر فتح واتساب على هذا الجهاز."
                }, modifier = Modifier.fillMaxWidth()) { Text("التواصل عبر واتساب") }
                OutlinedButton(onClick = {
                    runCatching { context.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$email"))) }
                        .onFailure { result = "لا يوجد تطبيق بريد إلكتروني مهيأ على الجهاز." }
                }, modifier = Modifier.fillMaxWidth()) { Text("إرسال بريد إلكتروني: $email") }
                OutlinedButton(onClick = onOpenLiveChat, modifier = Modifier.fillMaxWidth()) { Text("الدردشة المباشرة مع الدعم") }
            }
        }
        if (result.isNotBlank()) Text(result, color = AqariGold, fontSize = 12.sp)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SupportChatPage(context: Context) {
    var threads by remember { mutableStateOf(JSONArray()) }
    var selectedId by remember { mutableStateOf(0L) }
    var messages by remember { mutableStateOf(JSONArray()) }
    val mediaData = remember { androidx.compose.runtime.mutableStateMapOf<Long, String>() }
    var playingMediaId by remember { mutableStateOf(0L) }
    var mediaPlayer by remember { mutableStateOf<MediaPlayer?>(null) }
    var draft by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf("") }
    var pendingMedia by remember { mutableStateOf<JSONObject?>(null) }
    var pendingMediaLabel by remember { mutableStateOf("") }
    var recorder by remember { mutableStateOf<MediaRecorder?>(null) }
    var recordingFile by remember { mutableStateOf<File?>(null) }
    var recording by remember { mutableStateOf(false) }
    var supportCallId by remember { mutableStateOf(0L) }
    var supportCallStatus by remember { mutableStateOf("") }
    var supportCallMuted by remember { mutableStateOf(false) }
    var supportCallSpeaker by remember { mutableStateOf(true) }
    var supportCallSession by remember { mutableStateOf<SupportCallSession?>(null) }
    val scope = rememberCoroutineScope()
    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) scope.launch {
            runCatching {
                val bitmap = if (Build.VERSION.SDK_INT >= 28) android.graphics.ImageDecoder.decodeBitmap(android.graphics.ImageDecoder.createSource(context.contentResolver, uri)) else MediaStore.Images.Media.getBitmap(context.contentResolver, uri)
                val scaled = Bitmap.createScaledBitmap(bitmap, minOf(bitmap.width, 1280), (bitmap.height * (minOf(bitmap.width, 1280).toFloat() / bitmap.width)).toInt().coerceAtLeast(1), true)
                val output = ByteArrayOutputStream()
                scaled.compress(Bitmap.CompressFormat.JPEG, 78, output)
                val data = Base64.encodeToString(output.toByteArray(), Base64.NO_WRAP)
                pendingMedia = JSONObject().put("type", "image").put("mime_type", "image/jpeg").put("file_name", "aqari-image.jpg").put("data_base64", data)
                pendingMediaLabel = "صورة جاهزة للإرسال"
            }.onFailure { notice = "تعذر تجهيز الصورة: ${it.message}" }
        }
    }
    val requestImagePermission = rememberImageAccessRequest { imagePicker.launch("image/*") }
    suspend fun beginSupportCall() {
        if (selectedId <= 0L || supportCallSession != null) return
        try {
            supportCallStatus = "جارٍ الاتصال بالدعم…"
            val config = AqariApi.supportChatIceConfig(context)
            if (!config.optBoolean("success")) error(config.optString("error", "تعذر إعداد الاتصال"))
            val queuedIce = mutableListOf<JSONObject>()
            var callId = 0L
            val session = SupportCallSession(context, config, { candidate ->
                if (callId > 0L) scope.launch { AqariApi.sendSupportCallIce(context, callId, candidate) }
                else synchronized(queuedIce) { queuedIce.add(candidate) }
            }, { state ->
                scope.launch {
                    supportCallStatus = when (state) {
                        "connected" -> "المكالمة متصلة"
                        "failed" -> "فشل الاتصال"
                        "disconnected" -> "انقطع الاتصال"
                        "ended" -> "انتهت المكالمة"
                        else -> "جارٍ إنشاء الاتصال…"
                    }
                }
            })
            supportCallSession = session
            val offer = session.createOffer()
            val started = AqariApi.startSupportCall(context, selectedId, JSONObject().put("type", offer.type.canonicalForm()).put("sdp", offer.description).toString())
            val call = started.optJSONObject("call") ?: error(started.optString("_error", started.optString("error", "تعذر بدء المكالمة")))
            callId = call.optLong("id")
            if (callId <= 0L) error("لم يتم إنشاء المكالمة.")
            supportCallId = callId
            synchronized(queuedIce) { queuedIce.toList().also { queuedIce.clear() } }.forEach { AqariApi.sendSupportCallIce(context, callId, it) }
            supportCallStatus = "بانتظار رد الدعم…"
            var adminIceCount = 0
            var answered = false
            while (supportCallId == callId) {
                val status = AqariApi.supportCall(context, callId, adminIceCount)
                val current = status.optJSONObject("call") ?: break
                val remoteIce = current.optJSONArray("admin_ice") ?: JSONArray()
                for (i in 0 until remoteIce.length()) session.addRemoteIce(remoteIce.optJSONObject(i) ?: continue)
                adminIceCount += remoteIce.length()
                if (!answered && current.optString("status") == "accepted" && current.optString("answer_sdp").isNotBlank()) {
                    session.setRemoteAnswer(current.optString("answer_sdp"))
                    answered = true
                    supportCallStatus = "تم الرد · جارٍ توصيل الصوت"
                }
                if (current.optString("status") in listOf("rejected", "missed", "ended", "cancelled")) {
                    supportCallStatus = when (current.optString("status")) {
                        "rejected" -> "لم يتم قبول المكالمة من الدعم"
                        "missed" -> "لم يتم الرد على المكالمة"
                        else -> "انتهت المكالمة"
                    }
                    break
                }
                delay(1200)
            }
        } catch (e: Exception) {
            supportCallStatus = e.message ?: "تعذر بدء المكالمة"
        }
    }
    fun finishSupportCall() {
        val id = supportCallId
        supportCallId = 0L
        if (id > 0L) scope.launch { AqariApi.endSupportCall(context, id) }
        supportCallSession?.close()
        supportCallSession = null
        supportCallMuted = false
        supportCallSpeaker = true
        supportCallStatus = "تم إنهاء المكالمة"
    }
    val callPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) scope.launch { beginSupportCall() } else supportCallStatus = "يلزم السماح باستخدام الميكروفون لإجراء المكالمة."
    }
    val audioPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            runCatching {
                val file = File(context.cacheDir, "support-${System.currentTimeMillis()}.m4a")
                val mediaRecorder = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(context) else MediaRecorder()
                mediaRecorder.setAudioSource(MediaRecorder.AudioSource.MIC)
                mediaRecorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                mediaRecorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                mediaRecorder.setAudioEncodingBitRate(64000)
                mediaRecorder.setAudioSamplingRate(24000)
                mediaRecorder.setOutputFile(file.absolutePath)
                mediaRecorder.prepare()
                mediaRecorder.start()
                recorder = mediaRecorder; recordingFile = file; recording = true
                notice = "جارٍ تسجيل الرسالة الصوتية…"
            }.onFailure { notice = "تعذر بدء التسجيل: ${it.message}" }
        } else notice = "يلزم السماح باستخدام الميكروفون لتسجيل رسالة صوتية."
    }
    DisposableEffect(Unit) {
        onDispose { runCatching { recorder?.stop() }; recorder?.release(); recordingFile?.delete() }
    }
    suspend fun loadThreads() {
        if (!AqariApi.hasSession(context)) { notice = "سجّل الدخول لاستخدام المحادثة المباشرة."; return }
        loading = true
        val response = AqariApi.supportChatThreads(context)
        threads = response.optJSONArray("threads") ?: JSONArray()
        notice = response.optString("_error")
        loading = false
    }
    suspend fun loadMessages(id: Long) {
        val response = AqariApi.supportChatMessages(context, id)
        messages = response.optJSONArray("messages") ?: JSONArray()
        val rows = messages
        for (index in 0 until rows.length()) {
            val item = rows.optJSONObject(index) ?: continue
            val id = item.optLong("media_id")
            if (id > 0L && item.optString("message_type") in listOf("image", "audio") && !mediaData.containsKey(id)) {
                val data = AqariApi.supportChatMediaDataUrl(context, id)
                if (data.isNotBlank()) mediaData[id] = data
            }
        }
        notice = response.optString("_error")
    }
    suspend fun sendPendingMedia() {
        val media = pendingMedia ?: return
        val response = if (selectedId == 0L) AqariApi.createSupportChatThread(context, "دردشة الدعم", "", media) else AqariApi.sendSupportChatMedia(context, selectedId, media)
        val thread = response.optJSONObject("thread")
        if (response.optBoolean("success")) {
            pendingMedia = null; pendingMediaLabel = ""
            if (selectedId == 0L && thread != null) { selectedId = thread.optLong("id") }
            if (selectedId > 0L) loadMessages(selectedId)
            loadThreads()
        } else notice = response.optString("_error", response.optString("error", "تعذر إرسال المرفق."))
    }
    DisposableEffect(Unit) {
        onDispose { runCatching { mediaPlayer?.stop() }; mediaPlayer?.release() }
    }
    LaunchedEffect(Unit) { loadThreads() }
    LaunchedEffect(selectedId) {
        if (selectedId > 0L) {
            while (true) { loadMessages(selectedId); delay(5000) }
        } else messages = JSONArray()
    }
    Column(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("الدردشة المباشرة مع الدعم", color = AqariGold, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            IconButton(onClick = { scope.launch { loadThreads(); if (selectedId > 0) loadMessages(selectedId) } }) { Icon(Icons.Outlined.Refresh, "تحديث", tint = AqariGold) }
        }
        if (!AqariApi.hasSession(context)) {
            Text("يجب تسجيل الدخول لبدء محادثة خاصة مع فريق الدعم.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else if (selectedId == 0L) {
            OutlinedTextField(draft, { draft = it }, modifier = Modifier.fillMaxWidth(), label = { Text("اكتب رسالتك الأولى") }, minLines = 3)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { requestImagePermission() }) { Icon(Icons.Outlined.Image, null); Text("صورة") }
                OutlinedButton(onClick = { if (recording) { runCatching { recorder?.stop() }; recorder?.release(); recorder = null; recording = false; val file = recordingFile; if (file != null && file.exists() && file.length() <= 5L*1024*1024) { val data = Base64.encodeToString(file.readBytes(), Base64.NO_WRAP); pendingMedia = JSONObject().put("type","audio").put("mime_type","audio/mp4").put("file_name","voice-message.m4a").put("data_base64",data); pendingMediaLabel = "تسجيل صوتي جاهز للإرسال" } else notice = "التسجيل فارغ أو أكبر من 5 ميغابايت." } else audioPermission.launch(Manifest.permission.RECORD_AUDIO) }) { Icon(if (recording) Icons.Outlined.Stop else Icons.Outlined.Mic, null); Text(if (recording) "إيقاف التسجيل" else "تسجيل صوت") }
            }
            if (pendingMedia != null) Row(verticalAlignment = Alignment.CenterVertically) { Text(pendingMediaLabel, color = AqariGold, modifier = Modifier.weight(1f)); TextButton(onClick = { pendingMedia = null; pendingMediaLabel = "" }) { Text("إلغاء") } }
            Button(enabled = (draft.isNotBlank() || pendingMedia != null) && !loading && !recording, onClick = {
                scope.launch {
                    loading = true
                    if (pendingMedia != null) sendPendingMedia() else {
                        val response = AqariApi.createSupportChatThread(context, "دردشة الدعم", draft)
                        val thread = response.optJSONObject("thread")
                        if (response.optBoolean("success") && thread != null) { selectedId = thread.optLong("id"); draft = ""; loadThreads() }
                        else notice = response.optString("_error", response.optString("error", "تعذر بدء المحادثة."))
                    }
                    loading = false
                }
            }, modifier = Modifier.fillMaxWidth()) { Text("بدء محادثة") }
            Text("محادثاتك السابقة", color = AqariGold, fontWeight = FontWeight.Bold)
            if (loading) LinearProgressIndicator(Modifier.fillMaxWidth(), color = AqariGold)
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                items(threads.length()) { index ->
                    val thread = threads.optJSONObject(index) ?: JSONObject()
                    Card(Modifier.fillMaxWidth().clickable { selectedId = thread.optLong("id") }, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), border = BorderStroke(1.dp, AqariGold.copy(alpha = .2f))) {
                        Column(Modifier.padding(12.dp)) {
                            Text(thread.optString("subject"), color = AqariGold, fontWeight = FontWeight.Bold)
                            Text(thread.optString("last_message"), color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, fontSize = 12.sp)
                            Text(if (thread.optString("status") == "closed") "مغلقة" else "مفتوحة", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp)
                        }
                    }
                }
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("محادثة #$selectedId", color = AqariGold, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                IconButton(enabled = supportCallSession == null && supportCallId == 0L, onClick = {
                    if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) scope.launch { beginSupportCall() }
                    else callPermission.launch(Manifest.permission.RECORD_AUDIO)
                }) { Icon(Icons.Outlined.Call, contentDescription = "اتصال صوتي بالدعم", tint = AqariGold) }
                TextButton(onClick = { selectedId = 0L; scope.launch { loadThreads() } }) { Text("رجوع") }
            }
            if (supportCallSession != null) {
                AlertDialog(
                    onDismissRequest = {},
                    containerColor = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(28.dp),
                    icon = {
                        Box(
                            Modifier.size(64.dp).clip(CircleShape).background(AqariGold.copy(alpha = .14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Outlined.Call, contentDescription = null, tint = AqariGold, modifier = Modifier.size(30.dp))
                        }
                    },
                    title = {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("مكالمة مع دعم عقاري AI", color = AqariGold, fontWeight = FontWeight.Bold)
                            Text(supportCallStatus.ifBlank { "جارٍ تجهيز الاتصال…" }, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp, textAlign = TextAlign.Center)
                        }
                    },
                    text = {
                        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(18.dp)) {
                            Text("اتصال صوتي مباشر", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    IconButton(
                                        onClick = { supportCallMuted = !supportCallMuted; supportCallSession?.setMuted(supportCallMuted) },
                                        modifier = Modifier.size(58.dp).background(if (supportCallMuted) AqariGold.copy(alpha = .22f) else MaterialTheme.colorScheme.surfaceVariant, CircleShape)
                                    ) { Icon(if (supportCallMuted) Icons.Outlined.MicOff else Icons.Outlined.Mic, contentDescription = if (supportCallMuted) "إلغاء كتم الصوت" else "كتم الصوت", tint = AqariGold) }
                                    Text(if (supportCallMuted) "الصوت مكتوم" else "كتم الصوت", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    IconButton(
                                        onClick = { supportCallSpeaker = !supportCallSpeaker; supportCallSession?.setSpeakerphone(supportCallSpeaker) },
                                        modifier = Modifier.size(58.dp).background(MaterialTheme.colorScheme.surfaceVariant, CircleShape)
                                    ) { Icon(if (supportCallSpeaker) Icons.Outlined.VolumeUp else Icons.Outlined.VolumeDown, contentDescription = if (supportCallSpeaker) "السبيكر" else "السماعة الداخلية", tint = AqariGold) }
                                    Text(if (supportCallSpeaker) "السبيكر" else "السماعة الداخلية", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    IconButton(
                                        onClick = { finishSupportCall() },
                                        modifier = Modifier.size(58.dp).background(MaterialTheme.colorScheme.error, CircleShape)
                                    ) { Icon(Icons.Outlined.CallEnd, contentDescription = "إنهاء المكالمة", tint = Color.White) }
                                    Text("إنهاء", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    },
                    confirmButton = {}
                )
            } else if (supportCallStatus.isNotBlank()) {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), border = BorderStroke(1.dp, AqariGold.copy(alpha = .35f))) {
                    Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(supportCallStatus, modifier = Modifier.weight(1f), color = AqariGold, fontSize = 12.sp)
                        TextButton(onClick = { supportCallStatus = "" }) { Text("إغلاق") }
                    }
                }
            }
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                items(messages.length()) { index ->
                    val m = messages.optJSONObject(index) ?: JSONObject()
                    val mine = m.optString("sender_role") == "user"
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (mine) Arrangement.Start else Arrangement.End) {
                        Card(colors = CardDefaults.cardColors(containerColor = if (mine) MaterialTheme.colorScheme.surfaceVariant else AqariGold.copy(alpha = .15f)), border = BorderStroke(1.dp, AqariGold.copy(alpha = .15f))) {
                            Column(Modifier.widthIn(max = 290.dp).padding(10.dp)) {
                                Text(if (mine) "أنت" else "إدارة عقاري AI", color = AqariGold, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                Text(m.optString("message"), color = MaterialTheme.colorScheme.onSurface, fontSize = 13.sp)
                                if (m.optString("message_type") == "image") {
                                    val mediaId = m.optLong("media_id")
                                    val data = mediaData[mediaId]
                                    if (data != null) AsyncImage(model = data, contentDescription = "صورة مرفقة", modifier = Modifier.fillMaxWidth().heightIn(max = 220.dp).clip(RoundedCornerShape(10.dp)), contentScale = ContentScale.Fit)
                                    else Text("جار تحميل الصورة…", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                                }
                                if (m.optString("message_type") == "audio") {
                                    val mediaId = m.optLong("media_id")
                                    val data = mediaData[mediaId]
                                    OutlinedButton(enabled = data != null, onClick = {
                                        runCatching {
                                            if (playingMediaId == mediaId) {
                                                mediaPlayer?.stop(); mediaPlayer?.release(); mediaPlayer = null; playingMediaId = 0L
                                            } else {
                                                mediaPlayer?.stop(); mediaPlayer?.release()
                                                val raw = data!!.substringAfter("base64,")
                                                val bytes = Base64.decode(raw, Base64.DEFAULT)
                                                val file = File(context.cacheDir, "support-playback-$mediaId.m4a")
                                                file.writeBytes(bytes)
                                                mediaPlayer = MediaPlayer().apply {
                                                    setDataSource(file.absolutePath)
                                                    setOnCompletionListener { it.release(); mediaPlayer = null; playingMediaId = 0L; file.delete() }
                                                    prepare(); start()
                                                }
                                                playingMediaId = mediaId
                                            }
                                        }.onFailure { notice = "تعذر تشغيل التسجيل الصوتي." }
                                    }) { Text(if (playingMediaId == mediaId) "إيقاف التسجيل" else "تشغيل الرسالة الصوتية") }
                                }
                            }
                        }
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(onClick = { requestImagePermission() }) { Icon(Icons.Outlined.Image, null); Text("صورة") }
                OutlinedButton(onClick = { if (recording) { runCatching { recorder?.stop() }; recorder?.release(); recorder = null; recording = false; val file = recordingFile; if (file != null && file.exists() && file.length() <= 5L*1024*1024) { val data = Base64.encodeToString(file.readBytes(), Base64.NO_WRAP); pendingMedia = JSONObject().put("type","audio").put("mime_type","audio/mp4").put("file_name","voice-message.m4a").put("data_base64",data); pendingMediaLabel = "تسجيل صوتي جاهز للإرسال" } else notice = "التسجيل فارغ أو أكبر من 5 ميغابايت." } else audioPermission.launch(Manifest.permission.RECORD_AUDIO) }) { Icon(if (recording) Icons.Outlined.Stop else Icons.Outlined.Mic, null); Text(if (recording) "إيقاف" else "صوت") }
            }
            if (pendingMedia != null) Row(verticalAlignment = Alignment.CenterVertically) { Text(pendingMediaLabel, color = AqariGold, modifier = Modifier.weight(1f)); TextButton(onClick = { pendingMedia = null; pendingMediaLabel = ""; recordingFile?.delete(); recordingFile = null }) { Text("إلغاء") } }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                OutlinedTextField(draft, { draft = it }, modifier = Modifier.weight(1f), label = { Text("رسالتك") }, maxLines = 3)
                IconButton(enabled = draft.isNotBlank() || pendingMedia != null, onClick = {
                    scope.launch {
                        val text = draft.trim(); draft = ""
                        if (pendingMedia != null) sendPendingMedia() else {
                            val response = AqariApi.sendSupportChatMessage(context, selectedId, text)
                            if (!response.optBoolean("success")) notice = response.optString("_error", response.optString("error"))
                            loadMessages(selectedId)
                        }
                    }
                }) { Icon(Icons.Outlined.Send, "إرسال", tint = AqariGold) }
            }
        }
        if (notice.isNotBlank()) Text(notice, color = MaterialTheme.colorScheme.error, fontSize = 11.sp)
    }
}

@Composable
private fun AboutPage() {
    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 22.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Text(
                "من نحن",
                color = AqariGold,
                fontSize = 26.sp,
                fontWeight = FontWeight.ExtraBold
            )
        }
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(28.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF9B7028)),
                elevation = CardDefaults.cardElevation(defaultElevation = 16.dp),
                border = BorderStroke(1.5.dp, Color(0xFFFFE3A0))
            ) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    Color(0xFFE6C477),
                                    Color(0xFFC49A4A),
                                    Color(0xFF8C6424)
                                )
                            )
                        )
                        .padding(2.dp)
                ) {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(26.dp))
                            .background(Color(0xFF171511))
                            .padding(horizontal = 20.dp, vertical = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(15.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            Modifier
                                .size(66.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.linearGradient(
                                        listOf(Color(0xFFFFE6A6), Color(0xFFB98532))
                                    )
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Outlined.Apartment,
                                contentDescription = null,
                                tint = Color(0xFF21180A),
                                modifier = Modifier.size(34.dp)
                            )
                        }
                        Text(
                            "عقاري AI",
                            color = Color(0xFFFFD783),
                            fontSize = 29.sp,
                            fontWeight = FontWeight.Black
                        )
                        Text(
                            "المستشار العقاري الذكي",
                            color = Color(0xFFFFF1D1),
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                        HorizontalDivider(color = Color(0xFFB78A3C).copy(alpha = .65f))
                        Text(
                            "منصة رقمية متخصصة في الشأن العقاري السوري، تجمع أدوات مساعدة لفهم العقود والبنود والإجراءات، ومتابعة الخدمات العقارية والتواصل مع المكاتب.",
                            color = Color(0xFFE5E0D6),
                            fontSize = 15.sp,
                            lineHeight = 25.sp,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            "هدفنا تبسيط المعلومات العقارية ومساعدة المستخدم على معرفة النقاط التي تستحق الانتباه والتحقق قبل اتخاذ قراره.",
                            color = Color(0xFFE5E0D6),
                            fontSize = 15.sp,
                            lineHeight = 25.sp,
                            textAlign = TextAlign.Center
                        )
                        HorizontalDivider(color = Color(0xFFB78A3C).copy(alpha = .65f))
                        Text(
                            "صُمّم وطُوّر بواسطة",
                            color = Color(0xFFD7C49E),
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            "شركة شام العقارية",
                            color = Color(0xFFFFD783),
                            fontSize = 19.sp,
                            fontWeight = FontWeight.ExtraBold,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            "حماة، سوريا",
                            color = Color(0xFFE5E0D6),
                            fontSize = 14.sp,
                            textAlign = TextAlign.Center
                        )
                        Surface(
                            color = Color(0xFF2B2418),
                            shape = RoundedCornerShape(50),
                            border = BorderStroke(1.dp, Color(0xFFB78A3C).copy(alpha = .7f))
                        ) {
                            Row(
                                Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    Icons.Outlined.Email,
                                    contentDescription = null,
                                    tint = Color(0xFFFFD783),
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    "aqariaisy@gmail.com",
                                    color = Color(0xFFFFE7B4),
                                    fontSize = 13.sp
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CoBrokingPage(context: Context, role: AccountRole, commercialActivated: Boolean) {
    var loading by remember { mutableStateOf(true) }
    var notice by remember { mutableStateOf("") }
    var tab by remember { mutableStateOf("network") }
    var network by remember { mutableStateOf(JSONArray()) }
    var mine by remember { mutableStateOf(JSONArray()) }
    var requests by remember { mutableStateOf(JSONArray()) }
    var comingSoon by remember { mutableStateOf(false) }
    var enabled by remember { mutableStateOf(false) }
    var propertyTitle by remember { mutableStateOf("") }
    var propertyType by remember { mutableStateOf("شقة") }
    var dealType by remember { mutableStateOf("sale") }
    var governorate by remember { mutableStateOf("حماة") }
    var city by remember { mutableStateOf("") }
    var area by remember { mutableStateOf("") }
    var areaM2 by remember { mutableStateOf("") }
    var price by remember { mutableStateOf("") }
    var currency by remember { mutableStateOf("SYP_NEW") }
    var commission by remember { mutableStateOf("50") }
    var details by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    suspend fun refresh() {
        loading = true
        val status = AqariApi.request(context, "/api/co-broking/status")
        comingSoon = status.optBoolean("coming_soon")
        enabled = status.optBoolean("enabled")
        if (!enabled || comingSoon) {
            notice = status.optString("notice").ifBlank { if (comingSoon) "شبكة التحالفات قريباً." else "شبكة التحالفات متوقفة مؤقتاً." }
            loading = false
            return
        }
        if (role != AccountRole.BUSINESS || !commercialActivated || !AqariApi.hasSession(context)) {
            notice = "هذه الخدمة متاحة للمكاتب والحسابات التجارية المفعّلة فقط."
            loading = false
            return
        }
        val results = listOf(
            AqariApi.request(context, "/api/co-broking/properties", authenticated = true),
            AqariApi.request(context, "/api/co-broking/mine", authenticated = true),
            AqariApi.request(context, "/api/co-broking/requests", authenticated = true)
        )
        network = results[0].optJSONArray("properties") ?: JSONArray()
        mine = results[1].optJSONArray("properties") ?: JSONArray()
        requests = results[2].optJSONArray("requests") ?: JSONArray()
        notice = results.firstOrNull { it.has("_error") }?.optString("_error").orEmpty()
        loading = false
    }

    LaunchedEffect(role, commercialActivated) { refresh() }

    if (loading) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = AqariGold) }
        return
    }
    if (!enabled || comingSoon || role != AccountRole.BUSINESS || !commercialActivated || !AqariApi.hasSession(context)) {
        Column(Modifier.fillMaxSize().padding(22.dp), verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Outlined.Handshake, null, tint = AqariGold, modifier = Modifier.size(48.dp))
            Text("شبكة التحالفات العقارية", color = AqariGold, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Text(notice, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, lineHeight = 22.sp)
            if (role != AccountRole.BUSINESS || !commercialActivated || !AqariApi.hasSession(context)) {
                Button(onClick = { /* account activation remains in profile */ }) { Text("الخدمة للمكاتب التجارية المفعّلة") }
            }
        }
        return
    }

    LazyColumn(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("شبكة التحالفات العقارية", color = AqariGold, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    Text("تعاون مهني بين المكاتب مع حماية بيانات المالك.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                }
                IconButton(onClick = { scope.launch { refresh() } }) { Icon(Icons.Outlined.Refresh, "تحديث", tint = AqariGold) }
            }
        }
        if (notice.isNotBlank()) item { Text(notice, color = MaterialTheme.colorScheme.error, fontSize = 12.sp) }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                listOf("network" to "استكشاف", "mine" to "عقارات مكتبي", "requests" to "طلبات الشراكة", "add" to "إضافة عقار").forEach { (key, label) ->
                    FilterChip(selected = tab == key, onClick = { tab = key }, label = { Text(label, fontSize = 10.sp) })
                }
            }
        }
        if (tab == "network" || tab == "mine") {
            val rows = if (tab == "network") network else mine
            if (rows.length() == 0) item { Text("لا توجد عقارات للعرض حالياً.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
            items(rows.length()) { index ->
                val p = rows.optJSONObject(index) ?: JSONObject()
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), border = BorderStroke(1.dp, AqariGold.copy(alpha = .22f))) {
                    Column(Modifier.fillMaxWidth().padding(13.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(p.optString("title"), color = AqariGold, fontWeight = FontWeight.Bold)
                        Text(p.optString("property_type"), color = MaterialTheme.colorScheme.onSurface)
                        Text(listOf(p.optString("governorate"), p.optString("city"), p.optString("area")).filter { it.isNotBlank() }.joinToString(" · "), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                        Text("المساحة: ${p.optString("area_m2")} م²", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                        Text(p.optString("details"), color = MaterialTheme.colorScheme.onSurface, fontSize = 12.sp)
                        if (tab == "network") {
                            var message by remember(p.optLong("id")) { mutableStateOf("") }
                            OutlinedTextField(message, { message = it }, modifier = Modifier.fillMaxWidth(), label = { Text("رسالة للمكتب (اختياري)") })
                            Button(onClick = {
                                scope.launch {
                                    val response = AqariApi.request(context, "/api/co-broking/properties/${p.optLong("id")}/requests", "POST", JSONObject().put("message", message), true)
                                    notice = response.optString("message").ifBlank { response.optString("_error", "تعذر إرسال الطلب.") }
                                    refresh()
                                }
                            }, modifier = Modifier.fillMaxWidth()) { Text("طلب شراكة") }
                        } else {
                            Text("الحالة: " + when(p.optString("status")) { "paused" -> "متوقف مؤقتاً"; "closed" -> "مغلق"; else -> "نشط" }, color = AqariGold, fontSize = 11.sp)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf("active" to "تنشيط", "paused" to "إيقاف", "closed" to "إغلاق").forEach { (value, label) ->
                                    TextButton(onClick = {
                                        scope.launch {
                                            val response = AqariApi.request(context, "/api/co-broking/properties/${p.optLong("id")}/status", "PUT", JSONObject().put("status", value), true)
                                            notice = response.optString("message").ifBlank { response.optString("_error") }
                                            refresh()
                                        }
                                    }) { Text(label, color = AqariGold) }
                                }
                            }
                        }
                    }
                }
            }
        } else if (tab == "requests") {
            if (requests.length() == 0) item { Text("لا توجد طلبات شراكة حالياً.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
            items(requests.length()) { index ->
                val r = requests.optJSONObject(index) ?: JSONObject()
                val incoming = r.optString("direction") == "incoming"
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), border = BorderStroke(1.dp, AqariGold.copy(alpha = .22f))) {
                    Column(Modifier.fillMaxWidth().padding(13.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        Text(r.optString("property_title"), color = AqariGold, fontWeight = FontWeight.Bold)
                        Text("المكتب: " + if (incoming) r.optString("requester_office_name") else r.optString("owner_office"), color = MaterialTheme.colorScheme.onSurface)
                        Text("الحالة: " + r.optString("status"), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                        if (incoming && r.optString("status") == "pending") {
                            var share by remember(r.optLong("id")) { mutableStateOf("50") }
                            OutlinedTextField(share, { share = it }, modifier = Modifier.fillMaxWidth(), label = { Text("حصة المكتب المتعاون %") })
                            Row {
                                TextButton(onClick = {
                                    scope.launch {
                                        val response = AqariApi.request(context, "/api/co-broking/requests/${r.optLong("id")}/decision", "POST", JSONObject().put("decision", "accept").put("requesterSharePercent", share.toIntOrNull() ?: 50), true)
                                        notice = response.optString("message").ifBlank { response.optString("_error") }; refresh()
                                    }
                                }) { Text("قبول وتأكيد النسبة", color = AqariGold) }
                                TextButton(onClick = {
                                    scope.launch {
                                        val response = AqariApi.request(context, "/api/co-broking/requests/${r.optLong("id")}/decision", "POST", JSONObject().put("decision", "reject"), true)
                                        notice = response.optString("message").ifBlank { response.optString("_error") }; refresh()
                                    }
                                }) { Text("رفض", color = MaterialTheme.colorScheme.error) }
                            }
                        } else if (!incoming && r.optString("status") == "accepted" && !r.optBoolean("agreement_confirmed")) {
                            Button(onClick = {
                                scope.launch {
                                    val response = AqariApi.request(context, "/api/co-broking/requests/${r.optLong("id")}/confirm", "POST", JSONObject(), true)
                                    notice = response.optString("message").ifBlank { response.optString("_error") }; refresh()
                                }
                            }) { Text("تأكيد اتفاق العمولة") }
                        }
                        if (r.optBoolean("agreement_confirmed")) {
                            Text("تم تأكيد الاتفاق من الطرفين · رقم المكتب: " + r.optString("revealed_office_phone"), color = AqariGold, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        } else {
            item { Text("إضافة عقار للشبكة", color = AqariGold, fontWeight = FontWeight.Bold) }
            item { OutlinedTextField(propertyTitle, { propertyTitle = it }, modifier = Modifier.fillMaxWidth(), label = { Text("عنوان العقار") }) }
            item { OutlinedTextField(propertyType, { propertyType = it }, modifier = Modifier.fillMaxWidth(), label = { Text("نوع العقار") }) }
            item { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = dealType == "sale", onClick = { dealType = "sale" }, label = { Text("بيع") })
                FilterChip(selected = dealType == "rent", onClick = { dealType = "rent" }, label = { Text("إيجار") })
            } }
            item { GovernoratePicker(governorate, { governorate = it }) }
            item { OutlinedTextField(city, { city = it }, modifier = Modifier.fillMaxWidth(), label = { Text("المدينة") }) }
            item { OutlinedTextField(area, { area = it }, modifier = Modifier.fillMaxWidth(), label = { Text("المنطقة") }) }
            item { OutlinedTextField(areaM2, { areaM2 = it }, modifier = Modifier.fillMaxWidth(), label = { Text("المساحة بالمتر") }) }
            item { OutlinedTextField(price, { price = it }, modifier = Modifier.fillMaxWidth(), label = { Text("السعر") }) }
            item { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = currency == "SYP_NEW", onClick = { currency = "SYP_NEW" }, label = { Text("ليرة جديدة") })
                FilterChip(selected = currency == "SYP_OLD", onClick = { currency = "SYP_OLD" }, label = { Text("ليرة قديمة") })
            } }
            item { OutlinedTextField(commission, { commission = it }, modifier = Modifier.fillMaxWidth(), label = { Text("نسبة العمولة %") }) }
            item { OutlinedTextField(details, { details = it }, modifier = Modifier.fillMaxWidth(), label = { Text("تفاصيل العقار") }, minLines = 3) }
            item {
                Button(enabled = propertyTitle.isNotBlank() && city.isNotBlank() && areaM2.toDoubleOrNull() != null, onClick = {
                    scope.launch {
                        val body = JSONObject().put("title", propertyTitle).put("propertyType", propertyType).put("dealType", dealType)
                            .put("governorate", governorate).put("city", city).put("area", area).put("areaM2", areaM2)
                            .put("priceAmount", price.ifBlank { JSONObject.NULL }).put("currency", currency)
                            .put("commissionPercent", commission.ifBlank { JSONObject.NULL }).put("details", details).put("imageUrls", JSONArray())
                        val response = AqariApi.request(context, "/api/co-broking/properties", "POST", body, true)
                        notice = response.optString("message").ifBlank { response.optString("_error", "تعذر إضافة العقار.") }
                        if (response.optBoolean("success")) { propertyTitle = ""; details = ""; tab = "mine" }
                        refresh()
                    }
                }, modifier = Modifier.fillMaxWidth()) { Text("إضافة العقار") }
            }
        }
    }
}

@Composable
private fun GovernoratePicker(value: String, onChange: (String) -> Unit, label: String = "المحافظة السورية") {
    var expanded by remember { mutableStateOf(false) }
    val governorates = listOf("دمشق", "ريف دمشق", "حلب", "حمص", "حماة", "اللاذقية", "طرطوس", "إدلب", "الحسكة", "دير الزور", "الرقة", "السويداء", "درعا", "القنيطرة")
    Box {
        OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) {
            Text("$label: " + value.ifBlank { "اختر المحافظة" }, modifier = Modifier.fillMaxWidth())
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            governorates.forEach { item ->
                DropdownMenuItem(text = { Text(item) }, onClick = { onChange(item); expanded = false })
            }
        }
    }
}

@Composable
private fun SimplePage(title: String, description: String) {
    Column(Modifier.fillMaxSize().padding(22.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(title, color = AqariGold, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Text(description, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp, lineHeight = 22.sp)
    }
}


private val PRIVACY_POLICY_TEXT = """
1. نطاق هذه السياسة
توضح هذه السياسة كيفية تعامل عقاري AI مع المعلومات عند استخدام الموقع والتطبيقات وخدمات المساعد الذكي والسوق العقاري ودليل المكاتب والطلبات والعروض والإشعارات والأدوات. نعالج المعلومات بالقدر اللازم لتشغيل هذه الخدمات وحمايتها وتحسينها.

2. المعلومات التي قد نعالجها
بيانات الحساب: الاسم ورقم الهاتف وبيانات التحقق اللازمة لتأكيد الرقم، ونوع الحساب (شخصي أو تجاري)، والمحافظة التي تختارها في التسجيل أو الملف الشخصي. تُخزَّن كلمات المرور بصيغة تجزئة آمنة (Hash)، ولا نعرضها كنص مقروء.
الملف الشخصي: الصورة الرمزية أو صورة الملف الشخصي التي تختار رفعها، وتفضيلات المظهر والإعدادات المرتبطة بحسابك.
المساعد الذكي: نصوص المحادثات، والصور والمستندات والتسجيلات الصوتية التي تختار إرسالها، والبيانات اللازمة لمعالجة المحادثة الصوتية المباشرة أو الرد عليها. وقد تُحفظ المحادثات المرتبطة بحسابك لتتمكن من الرجوع إليها وإدارتها.
السوق العقاري والإعلانات: بيانات العقار والإعلان، مثل النوع والغرض والسعر والوصف والمحافظة والمنطقة والصور ووسائل التواصل التي تدخلها، إضافة إلى حالة الإعلان ونتيجة مراجعته.
الطلبات والعروض: تفاصيل الطلب العقاري والمحافظة المختارة والعروض والرسائل المرتبطة به وحالات القبول أو الرفض والإشعارات الناتجة عنها.
المكاتب والحسابات التجارية: بيانات المكتب ووسائل الاتصال والعنوان والروابط والشعار والمعلومات التي يضيفها صاحب المكتب أو المسؤول عنه.
الدعم: نصوص الشكاوى والمقترحات والمرفقات التي تختار إرسالها.
بيانات التشغيل: رموز جلسات الدخول، ومعرّفات أجهزة الإشعارات عند تفعيلها، وسجلات تقنية أساسية وبيانات الأعطال والأمان، والتفضيلات المحفوظة محلياً على جهازك.

3. كيف نستخدم المعلومات؟
إنشاء الحساب وتأكيد رقم الهاتف وإدارة الجلسات وحماية الحساب.
عرض الملف الشخصي ومزامنة بياناته والصورة التي تختارها بين خدمات المنصة.
تشغيل المساعد النصي والصوري والصوتي، وحفظ المحادثات للحسابات المسجلة وفق وظائف المنصة.
نشر الإعلانات والعقارات وإدارة حالاتها، واستخدام أنظمة آلية للمساعدة في فحص المحتوى وتصنيفه أو قبوله أو رفضه وفق ضوابط المنصة.
مطابقة الطلبات مع المكاتب وفق المحافظة المحددة في الطلب أو الحساب، وإيصال الطلبات والعروض ذات الصلة، وإرسال إشعارات عند وصول عرض أو قبوله أو تغيّر حالة الطلب.
إرسال الإشعارات العامة والتنبيهات المتعلقة بالحساب والإعلانات والطلبات والعروض.
معالجة الشكاوى والمقترحات، ومنع الاحتيال وإساءة الاستخدام، وتشخيص الأعطال وتحسين الأداء.
احتساب الإحالات والزيارات وفق آلية برنامج «شارك واربح» المعلنة.

4. ظهور المعلومات ومشاركتها
قد تظهر بيانات الإعلان أو العقار أو المكتب التي تنشرها للعامة للزوار والمستخدمين بحسب إعدادات النشر. وعند إنشاء طلب عقاري أو تقديم عرض، تتم إتاحة المعلومات اللازمة للمكاتب أو الأطراف المرتبطة بالطلب حتى يتمكنوا من التواصل وتقديم العروض ومتابعتها؛ وقد يتم توجيه الطلب تلقائياً وفق المحافظة المحددة. لا تجعل معلومات حسابك الخاصة أو محادثاتك عامة لمجرد استخدامك هذه الميزات.
لا نبيع بياناتك الشخصية. وقد نشارك الحد الأدنى اللازم مع مزودي الاستضافة وقاعدة البيانات والتخزين والتحقق والإشعارات والذكاء الاصطناعي والتحليلات الذين يساعدون في تشغيل الخدمة، أو مع الجهات المختصة عندما يفرض القانون ذلك، أو عند الضرورة لحماية المستخدمين والمنصة. وقد تُعالج الرسائل أو الملفات التي ترسلها عبر مزود تقني مناسب لتقديم الميزة المطلوبة.

5. التخزين والتحليلات والأمان
قد تستخدم المنصة التخزين المحلي أو ملفات تعريف الارتباط لحفظ الجلسة والتفضيلات وتحسين الاستخدام. وتستخدم المنصة أداة GoatCounter لقياس زيارات الموقع بصورة إحصائية. لا نطلب رقم IMEI ولا نستخدم عنوان IP لاحتساب زيارات الإحالة الفريدة؛ ومع ذلك قد تعالج خدمات الاستضافة سجلات اتصال تقنية، بما فيها بيانات الشبكة، لأغراض التشغيل والحماية.
نستخدم تدابير تقنية وتنظيمية معقولة لحماية المعلومات، لكن لا توجد وسيلة نقل أو تخزين إلكتروني مضمونة الأمان بصورة مطلقة. احرص على حماية هاتفك ورمز التحقق وبيانات تسجيل الدخول.

6. الاحتفاظ بالمعلومات وحقوقك
نحتفظ بالمعلومات للمدة اللازمة لتشغيل الميزات وتحقيق الأغراض الموضحة، أو للوفاء بالالتزامات القانونية وحل النزاعات وحماية أمن المنصة. يمكنك طلب تصحيح بياناتك أو الاستفسار عن حذف الحساب والبيانات عبر قسم «تواصل معنا». قد نطلب التحقق من هويتك، وقد نحتفظ بسجلات محدودة عندما يكون ذلك ضرورياً لأسباب قانونية أو أمنية أو لمنع الاحتيال.

7. الإشعارات والروابط الخارجية
إذا فعّلت الإشعارات، قد نعالج رمز الجهاز أو التطبيق لإيصال التنبيهات، ويمكنك إيقاف إشعارات الجهاز من إعداداته. وقد تتضمن المنصة روابط لخدمات خارجية تخضع لسياسات الخصوصية الخاصة بها.

8. الأطفال والتعديلات والتواصل
المنصة ليست موجهة للأطفال. وقد نحدّث هذه السياسة عند إضافة ميزات أو تغيير طريقة المعالجة، وسننشر النسخة المعدلة هنا مع تحديث تاريخها. للاستفسارات أو طلبات الخصوصية، استخدم قسم «تواصل معنا» داخل عقاري AI.
""".trimIndent()

private val TERMS_OF_USE_TEXT = """
1. الموافقة على الشروط
باستخدامك موقع عقاري AI أو تطبيقاته أو إنشاء حساب فيها، فإنك توافق على هذه الشروط وسياسة الخصوصية. إذا لم توافق عليها، فتوقف عن استخدام الخدمات التي تتطلب الموافقة.

2. طبيعة المنصة وحدود المساعد الذكي
عقاري AI منصة تقنية متخصصة في الخدمات والمعلومات والأدوات العقارية، مع مساعد ذكي يركز على السياق العقاري والقانوني السوري. المخرجات الآلية، بما فيها تحليل العقود والصور والمستندات والردود الصوتية، هي معلومات مساعدة وليست استشارة قانونية ملزمة أو تمثيلاً قانونياً، ولا تنشئ علاقة محامٍ وموكل. قد تكون المخرجات غير مكتملة أو غير دقيقة أو غير محدثة؛ لذلك تحقّق من المستندات والوقائع والأنظمة السارية واستعن بمحامٍ أو مختص مرخّص قبل التوقيع أو اتخاذ قرار قانوني أو مالي.
أسعار الصرف والحسابات والتقديرات وحاسبات التكاليف والأسهم وأدوات المقارنة إرشادية، وقد تتأخر أو تختلف عن السعر أو التكلفة الفعلية، ولا تُعد ضماناً أو توصية استثمارية.

3. الحساب والبيانات الشخصية
أنت مسؤول عن صحة بيانات التسجيل والاسم ورقم الهاتف والمحافظة ونوع الحساب، وعن المحافظة على سرية كلمة المرور ورمز التحقق. يجب أن تكون مخولاً باستخدام رقم الهاتف والبيانات التي تقدمها. أبلغنا عند الاشتباه بوصول غير مصرح به إلى حسابك، ولا تستخدم حساب شخص آخر أو تنتحل صفة مكتب أو جهة.

4. السوق العقاري والإعلانات
أنت مسؤول عن صحة بيانات العقار والإعلان والسعر والوصف والموقع والصور وامتلاكك الحق في نشرها. لا تنشر إعلاناً وهمياً أو مضللاً أو مكرراً أو مخالفاً للقانون، ولا ترفع صوراً أو مستندات لا تملك حق استخدامها. عرض الإعلان أو قبوله آلياً لا يعني أن المنصة تحققت من الملكية أو خلو العقار من النزاعات أو صحة الترخيص أو جميع التفاصيل، ولا يشكل ضماناً أو مصادقة قانونية.
قد تستخدم المنصة أنظمة آلية أو أدوات ذكاء اصطناعي لفحص الإعلانات وتصنيفها والمساعدة في قبولها أو رفضها. يجوز إخفاء الإعلان أو رفضه أو طلب تعديله عند مخالفة الضوابط أو الاشتباه بمحتوى غير صحيح أو ضار، كما يجوز اتخاذ إجراء لاحق إذا ظهرت معلومات جديدة.

5. دليل المكاتب والطلبات والعروض
بيانات المكاتب ووسائل الاتصال المنشورة في الدليل تُقدَّم لأغراض التعريف والتواصل. على المستخدم التحقق بنفسه من هوية المكتب وصفته وتراخيصه ومعلوماته قبل التعامل معه. عند إنشاء طلب عقاري، قد تتم مطابقة الطلب تلقائياً مع المكاتب وفق المحافظة المحددة، وقد تتمكن المكاتب المناسبة من الاطلاع على تفاصيل الطلب وتقديم عروض. وتُرسل إشعارات عند تقديم عرض أو قبوله أو تغيّر حالة الطلب. قبول العرض أو التواصل عبر المنصة لا ينشئ عقد بيع أو إيجار ولا يضمن إتمام الصفقة؛ ويجب توثيق الاتفاقات والتحقق منها بصورة مستقلة.

6. المحتوى والمرفقات والمحادثات
تحتفظ بحقوقك في المحتوى الذي تنشئه، وتمنح المنصة الإذن التقني اللازم لاستضافته ومعالجته وعرضه بالقدر المطلوب لتقديم الميزة التي اخترتها. لا ترسل عبر المساعد أو الدعم بيانات شخصية أو مستندات تخص الغير دون مسوغ أو إذن. أنت مسؤول عن المحتوى الذي ترفعه أو ترسله، بما في ذلك النصوص والصور والتسجيلات الصوتية والمستندات.

7. الاستخدام المقبول
استخدم المنصة لأغراض مشروعة، واحترم حقوق الآخرين وخصوصيتهم. لا تحاول اختراق المنصة أو تجاوز صلاحيات الحسابات أو استخراج بيانات غير متاحة لك. لا تنشر احتيالاً أو تهديداً أو تشهيراً أو محتوى ينتهك الملكية الفكرية أو الخصوصية. لا ترسل برمجيات ضارة أو رسائل مزعجة، ولا تتلاعب بالطلبات أو العروض أو الإحالات أو الإشعارات. لا تستخدم الأدوات أو المخرجات الآلية للتحايل على القانون أو تضليل المستخدمين.

8. الإشعارات والخدمات الخارجية
قد ترسل المنصة إشعارات مرتبطة بالحساب والإعلانات والطلبات والعروض والدعم. يعتمد وصولها على إعدادات الجهاز والشبكة ومزودي الخدمة، ولا نضمن وصول كل إشعار فوراً. وقد تعتمد بعض الميزات على خدمات خارجية قد تتغير أو تتوقف وفق شروط مزوديها.

9. برنامج «شارك واربح»
تُحتسب زيارات الإحالة وفق الآلية التقنية وشروط المسابقة المعلنة. قد لا تُحتسب الزيارات المكررة أو غير الصالحة، ويجوز استبعاد المشاركات التي يثبت فيها التلاعب أو إساءة الاستخدام. تخضع الجوائز والأهلية ومواعيد إعلان الفائزين لما يرد في إعلان المسابقة وتحديثاته الرسمية.

10. توفر الخدمة والملكية الفكرية
قد تتوقف بعض الميزات مؤقتاً للصيانة أو لأسباب تقنية أو خارجة عن إرادتنا. وتبقى العلامة التجارية وتصميم المنصة وبرمجياتها ومكوناتها مملوكة لأصحاب الحقوق، ولا يجوز نسخها أو إعادة استخدامها تجارياً دون إذن.

11. حدود المسؤولية والتعديلات
إلى الحد الذي يسمح به القانون، لا تتحمل المنصة مسؤولية القرارات التي تتخذها دون تحقق مستقل اعتماداً على المخرجات الآلية أو بيانات الإعلانات والمكاتب التي يقدمها المستخدمون، ولا عن انقطاع الخدمات الخارجية أو تأخر الإشعارات. يجوز تحديث هذه الشروط أو تعديل ميزة أو إيقافها عند الحاجة، وتُنشر النسخة الأحدث في هذه الصفحة.

12. التواصل
للاستفسارات أو الشكاوى والمقترحات، استخدم قسم «تواصل معنا» أو «الشكاوى والمقترحات» داخل المنصة.
""".trimIndent()



@Composable
private fun MyAdsPage(context: Context) {
    var details by remember { mutableStateOf("") }
    LazyColumn(Modifier.fillMaxSize().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Text("إعلاناتكم", color = AqariGold, fontSize = 24.sp, fontWeight = FontWeight.Bold) }
        item { Text("اكتب تفاصيل إعلانك، سواء كان عن عقار أو مطعم أو متجر أو أي خدمة أو منتج.", color = MaterialTheme.colorScheme.onSurfaceVariant, lineHeight = 22.sp) }
        item {
            OutlinedTextField(details, { details = it }, modifier = Modifier.fillMaxWidth(), minLines = 7, label = { Text("تفاصيل الإعلان") })
        }
        item {
            Button(
                enabled = details.isNotBlank(),
                onClick = {
                    val message = "مرحباً، أرغب بنشر الإعلان التالي على عقاري AI:\n\n$details"
                    openWhatsAppChat(context, SUPPORT_PHONE, message)
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("إرسال الإعلان عبر واتساب") }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ComplaintsPage(context: Context, targetComplaintId: Long = 0L) {
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("شكوى") }
    var subject by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var attachmentDataUrl by remember { mutableStateOf("") }
    var attachmentName by remember { mutableStateOf("") }
    var result by remember { mutableStateOf("") }
    val attachmentPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) runCatching {
            val bitmap = if (Build.VERSION.SDK_INT >= 28) {
                val source = android.graphics.ImageDecoder.createSource(context.contentResolver, uri)
                android.graphics.ImageDecoder.decodeBitmap(source) { decoder, _, _ -> decoder.isMutableRequired = false }
            } else {
                @Suppress("DEPRECATION")
                MediaStore.Images.Media.getBitmap(context.contentResolver, uri)
            }
            val scaled = Bitmap.createScaledBitmap(bitmap, minOf(bitmap.width, 1600), (bitmap.height.toFloat() * minOf(bitmap.width, 1600) / bitmap.width).toInt().coerceAtLeast(1), true)
            val bytes = ByteArrayOutputStream().also { scaled.compress(Bitmap.CompressFormat.JPEG, 78, it) }.toByteArray()
            attachmentDataUrl = "data:image/jpeg;base64," + Base64.encodeToString(bytes, Base64.NO_WRAP)
            attachmentName = "تم إرفاق صورة"
        }.onFailure { result = "تعذر قراءة الصورة المختارة." }
    }
    val requestImagePermission = rememberImageAccessRequest { attachmentPicker.launch("image/*") }
    var busy by remember { mutableStateOf(false) }
    var historyLoading by remember { mutableStateOf(false) }
    var historyError by remember { mutableStateOf("") }
    val complaints = remember { mutableStateListOf<JSONObject>() }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    suspend fun loadComplaintHistory() {
        if (!AqariApi.hasSession(context)) return
        historyLoading = true
        val response = AqariApi.myComplaints(context)
        complaints.clear()
        val rows = response.optJSONArray("complaints") ?: JSONArray()
        for (i in 0 until rows.length()) rows.optJSONObject(i)?.let { complaints.add(it) }
        historyError = response.optString("_error")
        historyLoading = false
    }

    LaunchedEffect(Unit) { loadComplaintHistory() }
    val orderedComplaints = complaints.sortedByDescending { it.optLong("id") == targetComplaintId && targetComplaintId > 0L }
    LaunchedEffect(targetComplaintId, complaints.size, historyLoading, historyError) {
        if (targetComplaintId > 0L && orderedComplaints.isNotEmpty() && AqariApi.hasSession(context)) {
            val targetCardIndex = 1 +
                (if (targetComplaintId > 0L) 1 else 0) +
                1 +
                (if (historyLoading) 1 else 0) +
                (if (historyError.isNotBlank()) 1 else 0)
            listState.animateScrollToItem(targetCardIndex)
        }
    }

    LazyColumn(modifier = Modifier.fillMaxSize().padding(18.dp), state = listState, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Text("الشكاوى والمقترحات", color = AqariGold, fontSize = 24.sp, fontWeight = FontWeight.Bold) }
        if (targetComplaintId > 0L) {
            item {
                Text("تم فتح الشكوى رقم #$targetComplaintId من الإشعار.", color = AqariGold, fontSize = 12.sp)
            }
        }
        if (AqariApi.hasSession(context)) {
            item {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("شكاواي وردود الإدارة", color = AqariGold, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    TextButton(enabled = !historyLoading, onClick = { scope.launch { loadComplaintHistory() } }) { Text("تحديث", color = AqariGold) }
                }
            }
            if (historyLoading) item { LinearProgressIndicator(Modifier.fillMaxWidth(), color = AqariGold) }
            if (historyError.isNotBlank()) item { Text(historyError, color = MaterialTheme.colorScheme.error, fontSize = 12.sp) }
            if (!historyLoading && orderedComplaints.isEmpty() && historyError.isBlank()) {
                item { Text("لا توجد شكاوى سابقة مرتبطة بحسابك.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp) }
            }
            items(orderedComplaints.size) { index ->
                val complaint = orderedComplaints[index]
                val complaintId = complaint.optLong("id")
                val isTarget = complaintId == targetComplaintId && targetComplaintId > 0L
                Card(
                    colors = CardDefaults.cardColors(containerColor = if (isTarget) AqariGold.copy(alpha = 0.10f) else MaterialTheme.colorScheme.surface),
                    border = if (isTarget) BorderStroke(1.5.dp, AqariGold) else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        Text(complaint.optString("subject").ifBlank { "شكوى أو مقترح" } + " · #" + complaintId, color = AqariGold, fontWeight = FontWeight.Bold)
                        Text("الحالة: " + complaint.optString("status"), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                        Text(complaint.optString("message"), color = MaterialTheme.colorScheme.onSurface, fontSize = 12.sp, lineHeight = 19.sp)
                        val reply = complaint.optString("admin_reply")
                        if (reply.isNotBlank()) {
                            Divider(color = AqariGold.copy(alpha = 0.35f))
                            Text("رد إدارة عقاري AI", color = AqariGold, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            Text(reply, color = MaterialTheme.colorScheme.onSurface, fontSize = 12.sp, lineHeight = 20.sp)
                        }
                        val thread = complaint.optJSONArray("messages") ?: JSONArray()
                        for (messageIndex in 0 until thread.length()) {
                            val entry = thread.optJSONObject(messageIndex) ?: continue
                            if (entry.optString("sender_role") == "admin" && entry.optString("message") != reply) {
                                Text("رد إضافي من الإدارة: " + entry.optString("message"), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp, lineHeight = 18.sp)
                            }
                        }
                    }
                }
            }
        } else {
            item { Text("سجّل الدخول لمزامنة الشكاوى ومتابعة ردود الإدارة على أجهزتك.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp) }
        }

        item { Divider(color = MaterialTheme.colorScheme.outlineVariant) }
        item { Text("إرسال شكوى أو مقترح جديد", color = AqariGold, fontWeight = FontWeight.Bold) }
        item { Text("أرسل شكوى أو مقترحاً أو بلاغاً؛ تصل رسالتك إلى لوحة إدارة عقاري AI.", color = MaterialTheme.colorScheme.onSurfaceVariant, lineHeight = 22.sp) }
        item { OutlinedTextField(name, { name = it }, modifier = Modifier.fillMaxWidth(), label = { Text("الاسم") }) }
        item { OutlinedTextField(phone, { phone = it }, modifier = Modifier.fillMaxWidth(), label = { Text("رقم الهاتف") }) }
        item { OutlinedTextField(email, { email = it }, modifier = Modifier.fillMaxWidth(), label = { Text("البريد الإلكتروني") }) }
        item {
            var expanded by remember { mutableStateOf(false) }
            val categories = listOf("شكوى", "مقترح", "مشكلة تقنية", "استفسار", "بلاغ عن محتوى")
            ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
                OutlinedTextField(category, {}, readOnly = true, modifier = Modifier.fillMaxWidth().menuAnchor(), label = { Text("نوع الرسالة") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) })
                ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                    categories.forEach { option -> DropdownMenuItem(text = { Text(option) }, onClick = { category = option; expanded = false }) }
                }
            }
        }
        item { OutlinedTextField(subject, { subject = it }, modifier = Modifier.fillMaxWidth(), label = { Text("عنوان الرسالة *") }, singleLine = true) }
        item { OutlinedTextField(message, { message = it }, modifier = Modifier.fillMaxWidth(), label = { Text("التفاصيل *") }, minLines = 5) }
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { requestImagePermission() }) { Icon(Icons.Outlined.AttachFile, null); Spacer(Modifier.width(5.dp)); Text("إرفاق صورة") }
                if (attachmentDataUrl.isNotBlank()) {
                    Text(attachmentName, color = AqariGold, modifier = Modifier.weight(1f))
                    TextButton(onClick = { attachmentDataUrl = ""; attachmentName = "" }) { Text("إلغاء", color = MaterialTheme.colorScheme.error) }
                }
            }
        }
        item {
            Button(enabled = !busy && subject.isNotBlank() && message.trim().length >= 8, onClick = {
                scope.launch {
                    busy = true
                    val response = AqariApi.createComplaint(context, name, phone, subject, message, category, email, attachmentDataUrl)
                    result = if (response.optBoolean("success")) response.optString("message", "تم استلام رسالتك بنجاح.")
                        else response.optString("_error", response.optString("error", "تعذر إرسال الرسالة حالياً"))
                    if (response.optBoolean("success")) {
                        subject = ""; message = ""; attachmentDataUrl = ""; attachmentName = ""; loadComplaintHistory()
                    }
                    busy = false
                }
            }, modifier = Modifier.fillMaxWidth()) { Text(if (busy) "جارٍ الإرسال..." else "إرسال الشكوى أو المقترح") }
        }
        if (result.isNotBlank()) item { Text(result, color = AqariGold, lineHeight = 22.sp) }
    }
}
@Composable
private fun LegalInfoPage(title: String, body: String) {
    LazyColumn(Modifier.fillMaxSize().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Text(title, color = AqariGold, fontSize = 24.sp, fontWeight = FontWeight.Bold) }
        item { Text("آخر تحديث: 16 ديسمبر 2026", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp) }
        item { Text(body, color = MaterialTheme.colorScheme.onBackground, lineHeight = 25.sp, fontSize = 13.sp) }
    }
}

private fun compareVersionNames(remote: String, installed: String): Int {
    val left = remote.split(Regex("[^0-9]+")).filter { it.isNotBlank() }.map { it.toLongOrNull() ?: 0L }
    val right = installed.split(Regex("[^0-9]+")).filter { it.isNotBlank() }.map { it.toLongOrNull() ?: 0L }
    for (index in 0 until maxOf(left.size, right.size)) {
        val a = left.getOrElse(index) { 0L }
        val b = right.getOrElse(index) { 0L }
        if (a != b) return a.compareTo(b)
    }
    return 0
}

@Composable
private fun AppDownloadPage(context: Context) {
    var release by remember { mutableStateOf<JSONObject?>(null) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var checked by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    suspend fun checkForUpdate() {
        loading = true
        error = ""
        val response = AqariApi.request(context, "/api/releases/latest")
        release = response.optJSONObject("release")
        if (release == null) error = response.optString("_error", response.optString("error", "لا يوجد إصدار منشور حالياً"))
        checked = true
        loading = false
    }
    LaunchedEffect(Unit) { checkForUpdate() }
    val latest = release?.optString("version").orEmpty()
    val comparison = if (latest.isNotBlank()) compareVersionNames(latest, BuildConfig.VERSION_NAME) else 0
    val updateAvailable = release != null && comparison > 0
    Column(
        Modifier.fillMaxSize().padding(22.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(Icons.Outlined.SystemUpdate, contentDescription = null, tint = AqariGold, modifier = Modifier.size(52.dp))
        Text("تحديث التطبيق", color = AqariGold, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Text("تحقق من أحدث إصدار لعقاري AI وثبّت التحديث عند توفره.", color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), shape = RoundedCornerShape(18.dp), border = BorderStroke(1.dp, AqariGold.copy(alpha = 0.22f))) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(9.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("الإصدار المثبت: ${BuildConfig.VERSION_NAME}", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold)
                if (release != null) {
                    Text("أحدث إصدار منشور: $latest", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    Text(release!!.optString("title"), color = AqariGold, fontWeight = FontWeight.SemiBold)
                    if (release!!.optString("notes").isNotBlank()) {
                        Text(release!!.optString("notes"), color = MaterialTheme.colorScheme.onSurfaceVariant, lineHeight = 22.sp)
                    }
                    when {
                        updateAvailable -> Text("يتوفر تحديث جديد للتطبيق.", color = AqariGold, fontWeight = FontWeight.Bold)
                        comparison == 0 -> Text("لديك آخر نسخة من عقاري AI.", color = Color(0xFF4CAF80), fontWeight = FontWeight.Bold)
                        else -> Text("نسختك الحالية أحدث من الإصدار المنشور.", color = Color(0xFF4CAF80), fontWeight = FontWeight.Bold)
                    }
                } else if (error.isNotBlank()) {
                    Text(error, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
                } else if (loading) {
                    CircularProgressIndicator(color = AqariGold)
                }
            }
        }
        Button(onClick = { scope.launch { checkForUpdate() } }, enabled = !loading, modifier = Modifier.fillMaxWidth()) {
            if (loading) CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
            else Text("التحقق من وجود تحديث")
        }
        if (updateAvailable) {
            Button(
                onClick = {
                    val raw = release?.optString("download_url").orEmpty()
                    val url = if (raw.startsWith("http://") || raw.startsWith("https://")) raw
                        else "https://aqari-backend-b6sk.onrender.com" + raw
                    if (url.startsWith("https://")) {
                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                            .onFailure { error = "تعذر فتح رابط التحديث: ${it.message.orEmpty()}" }
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("تنزيل وتحديث التطبيق") }
        }
        if (checked && release == null && error.isBlank()) {
            Text("لا يوجد تحديث منشور حالياً.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}



private fun splitWhatsAppOfferBlocks(raw: String): List<String> {
    val normalized = raw.replace("\r", "")
        .replace(Regex("[\\u200e\\u200f\\u202a-\\u202e\\u2066-\\u2069]"), "")
        .trim()
    if (normalized.isBlank()) return emptyList()
    val header = Regex(
        "(?m)^\\s*(?:\\[(?:[^\\]\\n]{4,45})\\]\\s*|\\d{1,2}[/.\\-]\\d{1,2}(?:[/.\\-]\\d{2,4})?,?\\s+\\d{1,2}:\\d{2}(?:\\s*[AP]M)?\\s+-\\s*)[^:\\n]{1,90}:\\s*",
        RegexOption.IGNORE_CASE
    )
    val matches = header.findAll(normalized).toList()
    val blocks = if (matches.isNotEmpty()) {
        matches.mapIndexedNotNull { index, match ->
            val start = match.range.last + 1
            val end = matches.getOrNull(index + 1)?.range?.first ?: normalized.length
            normalized.substring(start, end).trim().takeIf { it.isNotBlank() }
        }
    } else {
        normalized.split(Regex("\\n\\s*\\n+|\\n\\s*(?:[-_=*•·]{4,}|[━─]{3,})\\s*\\n"))
            .map { it.trim() }.filter { it.isNotBlank() }
    }
    val whatsappTimestamp = Regex("^\\d{1,2}[/.\\-]\\d{1,2}(?:[/.\\-]\\d{2,4})?,?\\s+\\d{1,2}:\\d{2}(?:\\s*[AP]M)?\\s+-\\s*[^:]{1,90}:\\s*", RegexOption.IGNORE_CASE)
    val bracketHeader = Regex("^\\[(?:[^\\]]{4,45})\\]\\s*[^:]{1,90}:\\s*")
    return blocks.mapNotNull { block ->
        block.lineSequence().map { line ->
            line.trim().replace(bracketHeader, "").replace(whatsappTimestamp, "").trim()
        }.filter { it.isNotBlank() }.joinToString("\n").trim().takeIf { it.isNotBlank() }
    }
}


private fun saveContractDraftPdf(context: Context, title: String, body: String): String {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return "يتطلب حفظ PDF في مجلد التنزيلات Android 10 أو أحدث."
    val values = ContentValues().apply {
        put(MediaStore.MediaColumns.DISPLAY_NAME, "AqariAI-Contract-" + System.currentTimeMillis() + ".pdf")
        put(MediaStore.MediaColumns.MIME_TYPE, "application/pdf")
        put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/Aqari AI")
        put(MediaStore.MediaColumns.IS_PENDING, 1)
    }
    val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
        ?: return "تعذر إنشاء ملف PDF في التنزيلات."
    val document = PdfDocument()
    return try {
        val pageWidth = 595
        val pageHeight = 842
        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.rgb(35, 35, 35)
            textSize = 12f
            typeface = Typeface.create("sans-serif", Typeface.NORMAL)
        }
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.rgb(126, 91, 37)
            textSize = 19f
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        val layout = StaticLayout.Builder.obtain(body, 0, body.length, bodyPaint, pageWidth - 80)
            .setAlignment(Layout.Alignment.ALIGN_OPPOSITE)
            .setTextDirection(TextDirectionHeuristics.RTL)
            .setLineSpacing(4f, 1.35f)
            .build()
        val availableHeight = pageHeight - 125
        val pageCount = maxOf(1, (layout.height + availableHeight - 1) / availableHeight)
        for (pageNumber in 0 until pageCount) {
            val page = document.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber + 1).create())
            val canvas = page.canvas
            if (pageNumber == 0) canvas.drawText(title, (pageWidth - 40).toFloat(), 48f, titlePaint)
            canvas.save()
            canvas.translate(40f, 80f - pageNumber * availableHeight)
            layout.draw(canvas)
            canvas.restore()
            document.finishPage(page)
        }
        context.contentResolver.openOutputStream(uri, "w")?.use { document.writeTo(it) }
            ?: throw IllegalStateException("تعذر فتح ملف PDF للكتابة.")
        document.close()
        context.contentResolver.update(uri, ContentValues().apply {
            put(MediaStore.MediaColumns.IS_PENDING, 0)
        }, null, null)
        "تم حفظ ملف PDF في مجلد التنزيلات / Aqari AI."
    } catch (error: Exception) {
        runCatching { document.close() }
        runCatching { context.contentResolver.delete(uri, null, null) }
        "تعذر إنشاء PDF: " + (error.message ?: "خطأ غير معروف")
    }
}


private fun generatePropertyCardBitmap(
    title: String, region: String, price: String, size: String, rooms: String, phone: String, description: String
): Bitmap {
    val bitmap = Bitmap.createBitmap(1400, 760, Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    paint.shader = android.graphics.LinearGradient(
        0f, 0f, 0f, 760f,
        intArrayOf(android.graphics.Color.rgb(24, 35, 49), android.graphics.Color.rgb(183, 140, 98), android.graphics.Color.rgb(224, 185, 130)),
        floatArrayOf(0f, 0.55f, 1f),
        android.graphics.Shader.TileMode.CLAMP
    )
    canvas.drawRect(0f, 0f, 1400f, 760f, paint)
    paint.shader = null
    paint.color = android.graphics.Color.argb(65, 255, 224, 166)
    canvas.drawCircle(1080f, 190f, 360f, paint)
    paint.color = android.graphics.Color.rgb(51, 59, 64)
    for (i in 0 until 13) {
        val x = i * 118f - 20f
        val h = 100f + (i * 47 % 130)
        canvas.drawRect(x, 430f - h, x + 82f, 430f, paint)
        val windowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.rgb(215, 183, 138) }
        var y = 450f - h
        while (y < 420f) {
            var xx = x + 13f
            while (xx < x + 70f) {
                canvas.drawRect(xx, y, xx + 8f, y + 12f, windowPaint)
                xx += 25f
            }
            y += 28f
        }
    }
    paint.color = android.graphics.Color.rgb(37, 42, 44)
    canvas.drawRect(265f, 300f, 1055f, 650f, paint)
    paint.color = android.graphics.Color.rgb(215, 198, 170)
    val roof = android.graphics.Path().apply {
        moveTo(220f, 315f); lineTo(650f, 105f); lineTo(1100f, 315f); close()
    }
    canvas.drawPath(roof, paint)
    paint.color = android.graphics.Color.rgb(180, 155, 120)
    canvas.drawRect(300f, 320f, 1020f, 630f, paint)
    paint.color = android.graphics.Color.rgb(52, 61, 66)
    canvas.drawRect(355f, 365f, 575f, 545f, paint)
    canvas.drawRect(635f, 365f, 855f, 545f, paint)
    canvas.drawRect(890f, 365f, 975f, 630f, paint)
    paint.shader = android.graphics.LinearGradient(0f, 365f, 0f, 550f, android.graphics.Color.rgb(141, 162, 166), android.graphics.Color.rgb(38, 58, 67), android.graphics.Shader.TileMode.CLAMP)
    canvas.drawRect(365f, 375f, 565f, 535f, paint)
    canvas.drawRect(645f, 375f, 845f, 535f, paint)
    paint.shader = null
    paint.color = android.graphics.Color.rgb(213, 193, 158)
    paint.strokeWidth = 9f
    canvas.drawLine(465f, 375f, 465f, 535f, paint)
    canvas.drawLine(745f, 375f, 745f, 535f, paint)
    paint.color = android.graphics.Color.rgb(27, 37, 40)
    canvas.drawRect(910f, 470f, 954f, 630f, paint)
    paint.color = android.graphics.Color.rgb(196, 161, 109)
    canvas.drawRect(920f, 480f, 944f, 630f, paint)
    paint.color = android.graphics.Color.rgb(117, 99, 75)
    canvas.drawRect(190f, 630f, 1210f, 658f, paint)
    paint.color = android.graphics.Color.rgb(38, 58, 48)
    canvas.drawRect(0f, 658f, 1400f, 760f, paint)
    for (i in 0 until 18) {
        paint.color = if (i % 2 == 0) android.graphics.Color.rgb(83, 107, 74) else android.graphics.Color.rgb(64, 90, 67)
        val x = i * 84f + 15f
        canvas.drawCircle(x, 650f - (i % 3) * 13f, 35f + (i % 4) * 5f, paint)
    }
    paint.color = android.graphics.Color.argb(70, 18, 20, 20)
    canvas.drawRect(0f, 0f, 1400f, 760f, paint)
    paint.color = android.graphics.Color.argb(190, 12, 15, 17)
    canvas.drawRect(0f, 0f, 1400f, 130f, paint)
    drawRtlCardText(canvas, title.ifBlank { "تصوّر معماري للعقار" }, 70f, 22f, 1260, 38f, android.graphics.Color.rgb(240, 212, 155), true)
    drawRtlCardText(canvas, "AQARI AI · PROPERTY VISUAL", 70f, 70f, 1260, 20f, android.graphics.Color.WHITE, false)
    val details = listOf(region, price, size.takeIf { it.isNotBlank() }?.let { "$it م²" }.orEmpty(), rooms.takeIf { it.isNotBlank() }?.let { "$it غرف" }.orEmpty(), phone).filter { it.isNotBlank() }.joinToString("  ·  ")
    if (details.isNotBlank()) drawRtlCardText(canvas, details, 70f, 675f, 1260, 24f, android.graphics.Color.WHITE, true)
    if (description.isNotBlank()) drawRtlCardText(canvas, description, 70f, 710f, 1260, 18f, android.graphics.Color.WHITE, false)
    return bitmap
}

private fun drawRtlCardText(
    canvas: android.graphics.Canvas, text: String, x: Float, y: Float, width: Int, size: Float, color: Int, bold: Boolean
) {
    val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size
        this.color = color
        typeface = Typeface.create("sans-serif", if (bold) Typeface.BOLD else Typeface.NORMAL)
    }
    val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
        .setAlignment(Layout.Alignment.ALIGN_OPPOSITE)
        .setTextDirection(TextDirectionHeuristics.RTL)
        .build()
    canvas.save()
    canvas.translate(x, y)
    layout.draw(canvas)
    canvas.restore()
}

private fun savePropertyCardImage(context: Context, bitmap: Bitmap): String {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return "يتطلب حفظ الصورة في المعرض Android 10 أو أحدث."
    val values = ContentValues().apply {
        put(MediaStore.MediaColumns.DISPLAY_NAME, "AqariAI-Property-" + System.currentTimeMillis() + ".jpg")
        put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
        put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Aqari AI")
        put(MediaStore.MediaColumns.IS_PENDING, 1)
    }
    val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
        ?: return "تعذر إنشاء الصورة في المعرض."
    return try {
        context.contentResolver.openOutputStream(uri, "w")?.use { output ->
            if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 92, output)) throw IllegalStateException("تعذر ضغط الصورة")
        } ?: throw IllegalStateException("تعذر فتح ملف الصورة")
        context.contentResolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
        "تم حفظ صورة البطاقة في المعرض ضمن مجلد الصور / Aqari AI."
    } catch (error: Exception) {
        runCatching { context.contentResolver.delete(uri, null, null) }
        "تعذر حفظ الصورة: " + (error.message ?: "خطأ غير معروف")
    }
}


private class SiteMusicController(private val onPlayingChanged: (Boolean) -> Unit) {
    private var player: MediaPlayer? = null
    private var prepared = false
    private var playRequested = false

    fun load(url: String, volume: Float, autoPlay: Boolean) {
        release()
        val next = MediaPlayer()
        player = next
        playRequested = autoPlay
        next.isLooping = true
        next.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build()
        )
        next.setVolume(volume.coerceIn(0f, 1f), volume.coerceIn(0f, 1f))
        next.setOnPreparedListener {
            prepared = true
            if (playRequested) runCatching { it.start(); onPlayingChanged(true) }
        }
        next.setOnCompletionListener { onPlayingChanged(false) }
        next.setOnErrorListener { _, _, _ ->
            prepared = false
            onPlayingChanged(false)
            true
        }
        runCatching {
            next.setDataSource(url)
            next.prepareAsync()
        }.onFailure {
            prepared = false
            onPlayingChanged(false)
        }
    }

    fun play() {
        playRequested = true
        if (prepared && player?.isPlaying == false) runCatching { player?.start(); onPlayingChanged(true) }
    }

    fun pause() {
        playRequested = false
        if (prepared && player?.isPlaying == true) runCatching { player?.pause() }
        onPlayingChanged(false)
    }

    fun release() {
        runCatching { player?.release() }
        player = null
        prepared = false
        playRequested = false
        onPlayingChanged(false)
    }
}

