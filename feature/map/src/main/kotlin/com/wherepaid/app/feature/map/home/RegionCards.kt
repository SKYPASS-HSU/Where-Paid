package com.wherepaid.app.feature.map.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.wherepaid.app.core.designsystem.component.floatingShadow
import com.wherepaid.app.core.designsystem.theme.WherePaidShapes
import com.wherepaid.app.core.designsystem.theme.WherePaidTheme

/** L2 하단 지역 카드 (시안 63:130). "가장 많이 쓴 곳 … ›"을 누르면 그 매장의 핀 상세(S-03). */
@Composable
internal fun DistrictCard(card: DistrictCardState, onOpenPlace: (String) -> Unit, modifier: Modifier = Modifier) {
    val colors = WherePaidTheme.colors
    val type = WherePaidTheme.typography
    Column(
        modifier
            .fillMaxWidth()
            .floatingShadow(WherePaidShapes.floatingCard)
            .clip(WherePaidShapes.floatingCard)
            .background(colors.background)
            .padding(horizontal = 20.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(12.dp).clip(RoundedCornerShape(3.dp)).background(colors.regionScale[card.level]))
            Text(card.name, style = type.header17, color = colors.textPrimary, modifier = Modifier.weight(1f))
            Text(card.amount, style = type.header17, color = colors.textPrimary)
        }
        Text(card.detail, style = type.caption13, color = colors.textSecondary)
        if (card.topPlace != null && card.topPlaceId != null) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(WherePaidShapes.medium)
                    .background(colors.surfaceMuted)
                    .clickable(role = Role.Button) { onOpenPlace(card.topPlaceId) }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "가장 많이 쓴 곳  ${card.topPlace}",
                    style = type.caption13Medium,
                    color = colors.textTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text("›", style = type.body15Medium, color = colors.textSecondary)
            }
        }
    }
}

/** L1 하단 시·도 목록 (시안 71:20): 색 점 · 이름 · 비율 · 금액, 마지막 줄은 "장소 미확정". */
@Composable
internal fun ProvinceCard(rows: List<ProvinceRow>, modifier: Modifier = Modifier) {
    val colors = WherePaidTheme.colors
    val type = WherePaidTheme.typography
    Column(
        modifier
            .fillMaxWidth()
            .floatingShadow(WherePaidShapes.floatingCard)
            .clip(WherePaidShapes.floatingCard)
            .background(colors.background)
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        rows.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                val dot = if (row.level == 0) colors.textHint else colors.regionScale[row.level]
                Box(Modifier.size(10.dp).clip(CircleShape).background(dot))
                Text(
                    row.name,
                    style = type.body15Strong,
                    color = if (row.level == 0) colors.textSecondary else colors.textPrimary,
                    modifier = Modifier.weight(1f),
                )
                Text(row.share, style = type.caption13, color = colors.textSecondary)
                Text(row.amount, style = type.body15Strong, color = colors.textPrimary)
            }
        }
    }
}

/** "서울 밖 2건 ›" (시안 63:128). 누르면 L1 전국으로 줌아웃. */
@Composable
internal fun OutsideChip(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = WherePaidTheme.colors
    Box(
        modifier
            .clip(WherePaidShapes.small)
            .background(colors.background)
            .border(BorderStroke(1.dp, colors.border), WherePaidShapes.small)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp),
    ) {
        Text(text, style = WherePaidTheme.typography.label12, color = colors.textTertiary)
    }
}
