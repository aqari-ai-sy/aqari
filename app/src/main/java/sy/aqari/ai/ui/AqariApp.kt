package sy.aqari.ai.ui

import androidx.compose.foundation.background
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.aqari.ai.ui.theme.*

private data class MainTab(val title: String, val icon: ImageVector)

@Composable
fun AqariApp() {
    var selected by remember { mutableIntStateOf(0) }
    val tabs = listOf(
        MainTab("الرئيسية", Icons.Outlined.Home),
        MainTab("المستشار", Icons.Outlined.Chat),
        MainTab("الأدوات", Icons.Outlined.Calculate),
        MainTab("العقود", Icons.Outlined.Description),
        MainTab("حسابي", Icons.Outlined.PersonOutline)
    )
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            NavigationBar(containerColor = AqariSurface) {
                tabs.forEachIndexed { index, tab ->
                    NavigationBarItem(
                        selected = selected == index,
                        onClick = { selected = index },
                        icon = { Icon(tab.icon, contentDescription = tab.title) },
                        label = { Text(tab.title, fontSize = 10.sp) }
                    )
                }
            }
        }
    ) { padding ->
        if (selected == 0) HomeScreen(Modifier.padding(padding))
        else SectionScreen(tabs[selected].title, Modifier.padding(padding))
    }
}

@Composable
private fun HomeScreen(modifier: Modifier = Modifier) {
    LazyColumn(
        modifier = modifier.fillMaxSize().padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        item {
            Row(
                Modifier.fillMaxWidth().padding(top = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text("عقاري AI", color = AqariGold, fontSize = 25.sp, fontWeight = FontWeight.Bold)
                    Text("المستشار العقاري الذكي", color = AqariMuted, fontSize = 12.sp)
                }
                Row {
                    IconButton(onClick = {}) { Icon(Icons.Outlined.NotificationsNone, "الإشعارات", tint = AqariText) }
                    IconButton(onClick = {}) { Icon(Icons.Outlined.Menu, "القائمة", tint = AqariText) }
                }
            }
        }
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = AqariSurfaceAlt),
                shape = RoundedCornerShape(26.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("قرارك العقاري يبدأ من المعرفة", color = AqariText, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    Text(
                        "استشارة قانونية عقارية سورية، وأدوات تساعدك على فهم التفاصيل قبل اتخاذ القرار.",
                        color = AqariMuted, fontSize = 14.sp, lineHeight = 23.sp
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(8.dp).clip(CircleShape).background(AqariGold))
                        Spacer(Modifier.width(8.dp))
                        Text("المستشار العقاري الذكي", color = AqariGold, fontSize = 12.sp)
                    }
                }
            }
        }
        item { Text("خدمات عقاري", color = AqariText, fontSize = 18.sp, fontWeight = FontWeight.Bold) }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                FeatureRow(Icons.Outlined.Chat, "المستشار العقاري الذكي", "استشارات قانونية عقارية سورية")
                FeatureRow(Icons.Outlined.Calculate, "الحاسبات العقارية", "التكاليف والإكساء والأسهم")
                FeatureRow(Icons.Outlined.Description, "العقود والمستندات", "مقارنة البنود ومسودات العقود")
                FeatureRow(Icons.Outlined.AccountBalance, "دليل المكاتب", "الوصول إلى المكاتب العقارية")
                FeatureRow(Icons.Outlined.Search, "السوق العقاري", "الإعلانات والطلبات العقارية")
            }
        }
        item {
            Text(
                "هيكل تأسيسي جديد. لن نعرض وظائف غير مربوطة أو أزراراً شكلية.",
                color = AqariMuted, fontSize = 11.sp, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp)
            )
        }
    }
}

@Composable
private fun FeatureRow(icon: ImageVector, title: String, description: String) {
    Card(
        colors = CardDefaults.cardColors(containerColor = AqariSurface),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(AqariSurfaceAlt),
                contentAlignment = Alignment.Center
            ) { Icon(icon, contentDescription = null, tint = AqariGold) }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, color = AqariText, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Text(description, color = AqariMuted, fontSize = 11.sp)
            }
        }
    }
}

@Composable
private fun SectionScreen(title: String, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(title, color = AqariGold, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.size(12.dp))
        Text(
            "هذه الشاشة ضمن هيكل التطبيق الجديد. ستُضاف الوظائف بعد تجهيز ربطها واختبارها.",
            color = AqariMuted, textAlign = TextAlign.Center, fontSize = 14.sp, lineHeight = 24.sp
        )
    }
}
