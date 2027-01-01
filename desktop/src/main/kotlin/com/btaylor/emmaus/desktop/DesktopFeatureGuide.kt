package com.btaylor.emmaus.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun DesktopFeatureGuideScreen(onBack: () -> Unit) {
    val c = Emmaus.colors
    val sections = listOf(
        "reading", "position", "study", "word", "saved", "guides", "search",
        "plans", "journey", "memory", "translations", "listen", "themes", "privacy"
    )
    Column(Modifier.fillMaxSize().background(c.background)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 18.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            DesktopActionPill(DesktopStrings.text(DesktopStringKeys.common_action_back), onClick = onBack)
            Column {
                Text(
                    DesktopStrings.text(DesktopStringKeys.guide_title),
                    color = c.ink,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(DesktopStrings.text(DesktopStringKeys.guide_subtitle), color = c.muted, fontSize = DesktopType.body)
            }
        }
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            sections.forEach { section ->
                Column(
                    Modifier.fillMaxWidth().background(c.surface, androidx.compose.foundation.shape.RoundedCornerShape(14.dp))
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        DesktopStrings.text("guide_${section}_title"),
                        color = c.accent,
                        fontSize = DesktopType.label,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        DesktopStrings.text("guide_${section}_body"),
                        color = c.ink,
                        fontSize = DesktopType.body,
                        lineHeight = 22.sp
                    )
                }
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}
