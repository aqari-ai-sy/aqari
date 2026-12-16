package sy.aqari.ai.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.aqari.ai.ui.theme.*
import kotlin.math.sin

private enum class AccountRole(val title: String) { PERSONAL("شخصي"), BUSINESS("تجاري") }
private enum class AppPage(val title: String, val icon: ImageVector) {
    HOME("الرئيسية", Icons.Outlined.Home),
    ADVISOR("المستشار", Icons.Outlined.Chat),
    MARKET("السوق العقاري", Icons.Outlined.RealEstateAgent),
    TOOLS("الأدوات", Icons.Outlined.Calculate),
    PROFILE("حسابي", Icons.Outlined.Person)
}

private const val SUPPORT_PHONE = "963950509594"

@Composable
fun AqariApp() {
    var page by remember { mutableStateOf(AppPage.HOME) }
    var role by remember { mutableStateOf(AccountRole.PERSONAL) }
    // This stays false until the server confirms a valid commercial activation.
    var commercialActivationConfirmed by remember { mutableStateOf(false) }
    var showPublishGate by remember { mutableStateOf(false) }
    var showSnow by remember { mutableStateOf(true) }
    var showTicker by remember { mutableStateOf(true) }
    var darkMode by remember { mutableStateOf(true) }
    var tickerText by remember { mutableStateOf("عقاري AI — المستشار العقاري الذكي") }
    val context = LocalContext.current
    val pages = listOf(AppPage.HOME, AppPage.ADVISOR, AppPage.MARKET, AppPage.TOOLS, AppPage.PROFILE)

    MaterialTheme(
        colorScheme = if (darkMode) darkColorScheme(
            primary = AqariGold, background = AqariBlack, surface = AqariSurface,
            onPrimary = AqariBlack, onBackground = AqariText, onSurface = AqariText
        ) else lightColorScheme(
            primary = AqariGold, background = AqariDay, surface = AqariDaySurface,
            onPrimary = AqariInk, onBackground = AqariInk, onSurface = AqariInk
        )
    ) {
        CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Rtl) {
            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                topBar = {
                    Column {
                        Row(
                            Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text("عقاري AI", color = AqariGold, fontSize = 21.sp, fontWeight = FontWeight.Black)
                                Text("المستشار العقاري الذكي", color = AqariMuted, fontSize = 11.sp)
                            }
                            IconButton(onClick = { page = AppPage.PROFILE }) {
                                Icon(Icons.Outlined.AccountCircle, "حسابي", tint = MaterialTheme.colorScheme.onSurface)
                            }
                        }
                        if (showTicker) MovingTicker(tickerText)
                    }
                },
                bottomBar = {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                        pages.forEach { item ->
                            NavigationBarItem(
                                selected = page == item,
                                onClick = { page = item },
                                icon = { Icon(item.icon, item.title) },
                                label = { Text(item.title, fontSize = 10.sp) }
                            )
                        }
                    }
                }
            ) { padding ->
                Box(Modifier.fillMaxSize().padding(padding)) {
                    when (page) {
                        AppPage.HOME -> HomePage(role, commercialActivationConfirmed) { page = it }
                        AppPage.MARKET -> MarketPage(
                            role = role,
                            commercialActivated = commercialActivationConfirmed,
                            onPublish = { showPublishGate = true }
                        )
                        AppPage.PROFILE -> ProfilePage(
                            role, commercialActivationConfirmed, darkMode,
                            onRoleChange = { role = it },
                            onThemeChange = { darkMode = it }
                        )
                        AppPage.TOOLS -> SimplePage("الأدوات العقارية", "حاسبة التكاليف، حاسبة الإكساء، حاسبة الأسهم، بطاقة العقار، مقارنة العقارات، قائمة الفحص، كاتب الإعلانات، مسودات العقود وسعر الصرف.")
                        AppPage.ADVISOR -> SimplePage("المستشار العقاري الذكي", "استشارات عقارية سورية. ستظهر المحادثة النصية والصور والصوت والمكالمة المباشرة بعد ربط خدمات المستشار والتحقق منها.")
                    }
                    if (showSnow) SnowOverlay()
                }
            }
        }
    }

    if (showPublishGate) {
        AlertDialog(
            onDismissRequest = { showPublishGate = false },
            title = { Text("النشر مخصص للحساب التجاري", color = AqariGold, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "حسابك الشخصي يتيح لك تصفح السوق العقاري ومتابعة العقارات، لكنه لا يملك صلاحية نشر إعلان أو إضافة عقار. لتفعيل النشر، تواصل مع فريق الدعم لطلب تفعيل الحساب التجاري.",
                    color = AqariText, lineHeight = 22.sp
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showPublishGate = false
                    val message = "مرحباً فريق دعم عقاري AI، أرغب بتفعيل حسابي التجاري حتى أتمكن من نشر العقارات والإعلانات في السوق العقاري. يرجى توضيح متطلبات التفعيل والخطوات اللازمة."
                    val uri = Uri.parse("https://wa.me/$SUPPORT_PHONE?text=" + Uri.encode(message))
                    context.startActivity(Intent(Intent.ACTION_VIEW, uri))
                }) { Text("التواصل مع الدعم", color = AqariGold, fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { showPublishGate = false }) { Text("لاحقاً") } },
            containerColor = MaterialTheme.colorScheme.surface
        )
    }
}

@Composable
private fun MovingTicker(text: String) {
    val transition = rememberInfiniteTransition(label = "ticker")
    val x by transition.animateFloat(
        initialValue = 0f, targetValue = -360f,
        animationSpec = infiniteRepeatable(tween(14000, easing = LinearEasing), RepeatMode.Restart),
        label = "tickerScroll"
    )
    Box(Modifier.fillMaxWidth().height(34.dp).background(Color(0xFF171511)).clip(RoundedCornerShape(0.dp)), contentAlignment = Alignment.CenterStart) {
        Text("$text     ✦     $text     ✦     $text", color = Color(0xFFF0D99D), fontSize = 11.sp, maxLines = 1, modifier = Modifier.offset(x = x.dp).padding(horizontal = 12.dp))
    }
}

@Composable
private fun SnowOverlay() {
    val transition = rememberInfiniteTransition(label = "snow")
    val progress by transition.animateFloat(0f, 1f, infiniteRepeatable(tween(11000, easing = LinearEasing)), label = "snowProgress")
    Canvas(Modifier.fillMaxSize()) {
        repeat(24) { i ->
            val x = (i * 79f % size.width) + sin(progress * 6.283f + i) * 8f
            val y = (i * 113f + progress * (size.height + 30f)) % size.height
            drawCircle(Color.White.copy(alpha = if (i % 4 == 0) .65f else .34f), if (i % 5 == 0) 2.2f else 1.2f, Offset(x, y))
        }
    }
}

@Composable
private fun HomePage(role: AccountRole, commercialActivated: Boolean, onOpen: (AppPage) -> Unit) {
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 18.dp), verticalArrangement = Arrangement.spacedBy(14.dp), contentPadding = PaddingValues(vertical = 18.dp)) {
        item {
            Card(colors = CardDefaults.cardColors(containerColor = AqariSurfaceAlt), shape = RoundedCornerShape(24.dp)) {
                Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("المستشار العقاري الذكي", color = AqariGold, fontSize = 12.sp)
                    Text("قرارك العقاري يبدأ من المعرفة", color = AqariText, fontSize = 23.sp, fontWeight = FontWeight.Bold)
                    Text("منصة متخصصة بالشأن العقاري السوري، تجمع الاستشارة والأدوات والخدمات العقارية.", color = AqariMuted, fontSize = 13.sp, lineHeight = 22.sp)
                    Button(onClick = { onOpen(AppPage.ADVISOR) }) { Text("ابدأ الاستشارة") }
                }
            }
        }
        item {
            Text(if (role == AccountRole.PERSONAL) "مساحتك الشخصية" else "مساحة الحساب التجاري", color = AqariText, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text(if (role == AccountRole.BUSINESS && !commercialActivated) "بانتظار تأكيد تفعيل العضوية التجارية من الخادم." else if (role == AccountRole.BUSINESS) "صلاحيات الحساب التجاري مفعّلة من الخادم." else "تصفح العقارات والطلبات وتابع تواصلك مع المكاتب.", color = AqariMuted, fontSize = 12.sp)
        }
        item { HomeFeature("السوق العقاري", "تصفح الإعلانات أو انتقل إلى صلاحيات النشر حسب نوع الحساب.", Icons.Outlined.RealEstateAgent) { onOpen(AppPage.MARKET) } }
        item { HomeFeature("الأدوات العقارية", "الحاسبات وبطاقة العقار والمقارنات وقائمة الفحص.", Icons.Outlined.Calculate) { onOpen(AppPage.TOOLS) } }
        item { HomeFeature("المستشار الذكي", "استشارات قانونية عقارية سورية.", Icons.Outlined.Chat) { onOpen(AppPage.ADVISOR) } }
    }
}

@Composable
private fun HomeFeature(title: String, detail: String, icon: ImageVector, onClick: () -> Unit) {
    Card(Modifier.fillMaxWidth().clickable(onClick = onClick), colors = CardDefaults.cardColors(containerColor = AqariSurface), shape = RoundedCornerShape(18.dp)) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = AqariGold, modifier = Modifier.size(28.dp))
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, color = AqariText, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Text(detail, color = AqariMuted, fontSize = 11.sp, lineHeight = 18.sp)
            }
            Icon(Icons.Outlined.ChevronLeft, null, tint = AqariMuted)
        }
    }
}

@Composable
private fun MarketPage(role: AccountRole, commercialActivated: Boolean, onPublish: () -> Unit) {
    LazyColumn(Modifier.fillMaxSize().padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item { Text("السوق العقاري", color = AqariGold, fontSize = 25.sp, fontWeight = FontWeight.Bold) }
        item { Text("تصفح العقارات المنشورة وتعرّف على التفاصيل المتاحة.", color = AqariMuted, fontSize = 13.sp) }
        item {\n            Card(colors = CardDefaults.cardColors(containerColor = AqariSurface), shape = RoundedCornerShape(18.dp)) {\n                Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {\n                    Icon(Icons.Outlined.Search, null, tint = AqariGold)\n                    Spacer(Modifier.width(12.dp))\n                    Column { Text("العقارات المنشورة", color = AqariText, fontWeight = FontWeight.Bold); Text("سيتم تحميل الإعلانات من خدمة السوق بعد ربطها.", color = AqariMuted, fontSize = 11.sp) }\n                }\n            }\n        }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = AqariSurface), shape = RoundedCornerShape(18.dp)) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("إضافة عقار / نشر إعلان", color = AqariText, fontWeight = FontWeight.Bold)
                    when {
                        role == AccountRole.PERSONAL -> {
                            Text("النشر غير متاح للحساب الشخصي. يمكنك التصفح، أما إضافة العقارات ونشر الإعلانات فتتطلب حساباً تجارياً مفعّلاً.", color = AqariMuted, fontSize = 12.sp, lineHeight = 20.sp)
                            Button(onClick = onPublish, modifier = Modifier.fillMaxWidth()) { Text("لماذا لا أستطيع النشر؟") }
                        }
                        !commercialActivated -> {
                            Text("الحساب التجاري يحتاج إلى تفعيل مؤكد من الخادم قبل السماح بالنشر.", color = AqariMuted, fontSize = 12.sp, lineHeight = 20.sp)
                            Button(onClick = onPublish, enabled = false, modifier = Modifier.fillMaxWidth()) { Text("النشر غير مفعّل") }
                        }
                        else -> {
                            Text("تم تأكيد صلاحية الحساب التجاري. سيتم فتح نموذج إضافة العقار بعد ربط خدمة النشر.", color = AqariMuted, fontSize = 12.sp, lineHeight = 20.sp)
                            Button(onClick = {}, enabled = false, modifier = Modifier.fillMaxWidth()) { Text("نموذج النشر قيد الربط") }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfilePage(role: AccountRole, activated: Boolean, darkMode: Boolean, onRoleChange: (AccountRole) -> Unit, onThemeChange: (Boolean) -> Unit) {
    LazyColumn(Modifier.fillMaxSize().padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item { Text("حسابي", color = AqariGold, fontSize = 25.sp, fontWeight = FontWeight.Bold) }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = AqariSurface), shape = RoundedCornerShape(18.dp)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("نوع الحساب", color = AqariText, fontWeight = FontWeight.Bold)
                    AccountRole.entries.forEach { option ->
                        Row(Modifier.fillMaxWidth().clickable { onRoleChange(option) }.padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = role == option, onClick = { onRoleChange(option) })
                            Column {
                                Text("حساب ${option.title}", color = AqariText, fontWeight = FontWeight.SemiBold)
                                Text(if (option == AccountRole.PERSONAL) "للاستخدام الفردي وتصفح العقارات والطلبات." else "للمكاتب والأنشطة العقارية بعد تفعيل العضوية.", color = AqariMuted, fontSize = 11.sp)
                            }
                        }
                    }
                    Text(if (role == AccountRole.BUSINESS && activated) "حالة التفعيل: مؤكدة" else if (role == AccountRole.BUSINESS) "حالة التفعيل: غير مؤكدة" else "حساب شخصي", color = AqariGold, fontSize = 12.sp)
                }
            }
        }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = AqariSurface), shape = RoundedCornerShape(18.dp)) {
                Column(Modifier.padding(16.dp)) {
                    Text("المظهر", color = AqariText, fontWeight = FontWeight.Bold)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(if (darkMode) "الوضع الليلي" else "الوضع النهاري", color = AqariMuted, modifier = Modifier.weight(1f))
                        Switch(checked = darkMode, onCheckedChange = onThemeChange)
                    }
                }
            }
        }
    }
}

@Composable
private fun SimplePage(title: String, description: String) {
    Column(Modifier.fillMaxSize().padding(22.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(title, color = AqariGold, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Text(description, color = AqariMuted, fontSize = 13.sp, lineHeight = 22.sp)
    }
}
