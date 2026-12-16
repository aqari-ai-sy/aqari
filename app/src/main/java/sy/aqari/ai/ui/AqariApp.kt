package sy.aqari.ai.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.Calculate
import androidx.compose.material.icons.outlined.Chat
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sy.aqari.ai.ui.theme.AqariGold
import sy.aqari.ai.ui.theme.AqariMuted
import sy.aqari.ai.ui.theme.AqariSurface
import sy.aqari.ai.ui.theme.AqariSurfaceAlt
import sy.aqari.ai.ui.theme.AqariText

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
        containerColor = androidx.compose.material3.MaterialTheme.colorScheme.background,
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
        when (selected) {
            0 -> HomeScreen(Modifier.padding(padding))
            else -> SectionScreen(tabs[selected].title, Modifier.padding(padding))
        }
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
                modifier = Modifier.fillMaxWidth().padding(top = 18.dp),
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
                    Text("استشارة قانونية عقارية سورية، وأدوات تساعدك على فهم التفاصيل قبل اتخاذ القرار.", color = AqariMuted, fontSize = 14.sp, lineHeight = 23.sp)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(8.dp).clip(CircleShape).background(AqariGold))
                        Spacer(Modifier.width(8.dp))
                        Text("مساعدك العقاري متاح", color = AqariGold, fontSize = 12.sp)
                    }
                }
            }
        }
        item { Text("خدمات عقاري", color = AqariText, fontSize = 18.sp, fontWeight = FontWeight.Bold) }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                FeatureRow(Icons.Outlined.Chat, "المستشار العقاري الذكي", "اسأل عن القوانين والإجراءات العقارية السورية")
                FeatureRow(Icons.Outlined.Calculate, "الحاسبات العقارية", "التكاليف والإكساء والأسهم")
                FeatureRow(Icons.Outlined.Description, "العقود والمستندات", "مقارنة البنود ومسودات العقود")
                FeatureRow(Icons.Outlined.AccountBalance, "دليل المكاتب", "الوصول إلى المكاتب العقارية")
                FeatureRow(Icons.Outlined.Search, "السوق العقاري", "تصفح الإعلانات والطلبات العقارية")
            }
        }
        item {
            Text(
                "نسخة تأسيسية جديدة — ستُفعّل الخدمات تباعاً بعد بناء طبقات الربط والتحقق منها.",
                color = AqariMuted,
                fontSize = 11.sp,
                textAlign = TextAlign.Center,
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
        Row(
            Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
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
            "هذه الشاشة ضمن هيكل التطبيق الجديد. لن نضع أزراراً شكلية؛ ستُضاف الوظائف عند تجهيز ربطها واختبارها.",
            color = AqariMuted,
            textAlign = TextAlign.Center,
            fontSize = 14.sp,
            lineHeight = 24.sp
        )
    }
}
