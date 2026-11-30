package com.wherepaid.app.core.designsystem.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.wherepaid.app.core.designsystem.theme.WherePaidShapes
import com.wherepaid.app.core.designsystem.theme.WherePaidTheme

/** 지도 위에 떠 있는 요소의 그림자 (시안: 0 6 20 rgba(0,0,0,0.10)). */
fun Modifier.floatingShadow(shape: androidx.compose.ui.graphics.Shape): Modifier = shadow(12.dp, shape, clip = false)

/** 배너 색 (시안 S-02): 어두운 = 자동 기록 꺼짐·위치 권한, 강조 = 리포트 도착, 흐린 = 오프라인. */
enum class BannerTone { Dark, Accent, Muted }

/**
 * 지도 위 알림 배너 (S-02 7:179, 60:143, 60:211, 60:281). 오른쪽 작은 버튼은 없어도 된다.
 * 시안은 배너마다 글자 13/14, 모서리 14/16이 섞여 있어 13·16으로 통일했다.
 */
@Composable
fun MapBanner(
    text: String,
    tone: BannerTone,
    modifier: Modifier = Modifier,
    actionText: String? = null,
    onAction: () -> Unit = {},
) {
    val colors = WherePaidTheme.colors
    val type = WherePaidTheme.typography
    val shape = RoundedCornerShape(16.dp)
    val background = when (tone) {
        BannerTone.Dark -> colors.inverseSurface
        BannerTone.Accent -> colors.primary
        BannerTone.Muted -> colors.textTertiary
    }
    // 어두운 배너의 버튼은 주황 바탕 흰 글자, 주황 배너의 버튼은 흰 바탕 주황 글자.
    val (actionBackground, actionContent) = when (tone) {
        BannerTone.Accent -> colors.background to colors.primary
        else -> colors.primary to colors.onPrimary
    }
    Row(
        modifier
            .fillMaxWidth()
            .floatingShadow(shape)
            .clip(shape)
            .background(background)
            .then(if (actionText != null) Modifier.clickable(role = Role.Button, onClick = onAction) else Modifier)
            .padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, style = type.label13, color = Color.White, modifier = Modifier.weight(1f))
        if (actionText != null) {
            Box(Modifier.clip(WherePaidShapes.small).background(actionBackground).padding(horizontal = 12.dp, vertical = 7.dp)) {
                Text(actionText, style = type.label13, color = actionContent)
            }
        }
    }
}

/** 지도 아래쪽 어두운 알약: "(5) 장소 확인이 필요한 결제 ›" (S-02 66:50). */
@Composable
fun CountPill(count: Int, text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = WherePaidTheme.colors
    val type = WherePaidTheme.typography
    val shape = RoundedCornerShape(24.dp)
    Row(
        modifier
            .floatingShadow(shape)
            .clip(shape)
            .background(colors.inverseSurface)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(start = 16.dp, end = 18.dp, top = 11.dp, bottom = 11.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(22.dp).clip(CircleShape).background(colors.warning), contentAlignment = Alignment.Center) {
            Text(count.toString(), style = type.badge12, color = Color.White)
        }
        Text(text, style = type.label14, color = Color.White)
        Text("›", style = type.chevron16, color = Color.White)
    }
}

/** 지도 줌 버튼 묶음 + / − (S-02 66:187). */
@Composable
fun ZoomControls(onZoomIn: () -> Unit, onZoomOut: () -> Unit, modifier: Modifier = Modifier) {
    val colors = WherePaidTheme.colors
    val shape = WherePaidShapes.large
    Column(
        modifier.floatingShadow(shape).clip(shape).background(colors.background),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        ZoomButton("+", "지도 확대", onZoomIn)
        Box(Modifier.width(28.dp).height(1.dp).background(colors.border))
        ZoomButton("−", "지도 축소", onZoomOut)
    }
}

/** 내 위치 버튼 ⊙ (44dp, 줌 버튼과 같은 흰 바탕). [locating]이면 주황으로 바뀌고 다시 누를 수 없다. */
@Composable
fun LocateButton(locating: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = WherePaidTheme.colors
    val shape = WherePaidShapes.large
    val tint = if (locating) colors.primary else colors.textPrimary
    Box(
        modifier
            .size(44.dp)
            .floatingShadow(shape)
            .clip(shape)
            .background(colors.background)
            .clickable(enabled = !locating, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = if (locating) "내 위치 찾는 중" else "내 위치로 이동" },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(22.dp)) {
            val r = size.minDimension / 2
            val stroke = 1.8.dp.toPx()
            drawCircle(tint, radius = r * 0.62f, style = Stroke(stroke))
            drawCircle(tint, radius = r * 0.24f)
            val gap = r * 0.62f
            listOf(
                Offset(0f, -1f), Offset(0f, 1f), Offset(-1f, 0f), Offset(1f, 0f),
            ).forEach { d ->
                drawLine(tint, center + d * gap, center + d * r, strokeWidth = stroke)
            }
        }
    }
}

/**
 * 지도 위 장소 검색 입력 자리 (네이버지도처럼). 누르면 검색 화면이 열린다.
 * 검색으로 고른 곳이 있으면 [value]에 그 이름을 보여 주고 ✕([onClear])로 지운다.
 */
@Composable
fun MapSearchBar(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    value: String? = null,
    onClear: () -> Unit = {},
    placeholder: String = "장소, 주소 검색",
) {
    val colors = WherePaidTheme.colors
    val type = WherePaidTheme.typography
    val shape = WherePaidShapes.floatingCard
    Row(
        modifier
            .fillMaxWidth()
            .floatingShadow(shape)
            .clip(shape)
            .background(colors.background)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 13.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("⌕", style = type.body15Strong, color = colors.textSecondary)
        if (value == null) {
            Text(placeholder, style = type.body15Medium, color = colors.textHint, modifier = Modifier.weight(1f))
        } else {
            Text(value, style = type.body15Medium, color = colors.textPrimary, maxLines = 1, modifier = Modifier.weight(1f))
            Text(
                "✕",
                style = type.label13,
                color = colors.textSecondary,
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(role = Role.Button, onClick = onClear)
                    .padding(4.dp)
                    .semantics { contentDescription = "검색 표시 지우기" },
            )
        }
    }
}

@Composable
private fun ZoomButton(symbol: String, description: String, onClick: () -> Unit) {
    Box(
        Modifier
            .size(44.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Text(symbol, style = WherePaidTheme.typography.zoom20, color = WherePaidTheme.colors.textPrimary)
    }
}

@Preview(showBackground = true, widthDp = 360, backgroundColor = 0xFFEEF0F3)
@Composable
private fun MapOverlaysPreview() {
    WherePaidTheme {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            MapSearchBar(onClick = {})
            MapBanner("자동 기록이 꺼져 있어요", BannerTone.Dark, actionText = "켜기")
            MapBanner("결제 장소를 찾으려면 위치를 항상 허용해 주세요", BannerTone.Dark, actionText = "설정")
            MapBanner("10월 리포트가 도착했어요", BannerTone.Accent, actionText = "보기 ›")
            MapBanner("오프라인 · 저장된 지도만 보여요", BannerTone.Muted)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                CountPill(5, "장소 확인이 필요한 결제", onClick = {})
                ZoomControls({}, {})
                LocateButton(locating = false, onClick = {})
            }
        }
    }
}

/** 지도 줌 토글 [동네 | 매장] (S-02 63:40). 고른 칸은 흰 바탕. */
@Composable
fun SegmentedToggle(options: List<String>, selectedIndex: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val colors = WherePaidTheme.colors
    val type = WherePaidTheme.typography
    Row(
        modifier.clip(WherePaidShapes.medium).background(colors.segmentTrack).padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        options.forEachIndexed { i, option ->
            val selected = i == selectedIndex
            val shape = RoundedCornerShape(9.dp)
            Box(
                Modifier
                    .then(if (selected) Modifier.shadow(2.dp, shape) else Modifier)
                    .clip(shape)
                    .background(if (selected) colors.background else Color.Transparent)
                    .clickable(role = Role.Tab) { onSelect(i) }
                    .padding(horizontal = 14.dp, vertical = 6.dp),
            ) {
                Text(
                    option,
                    style = if (selected) type.label13 else type.caption13Medium,
                    color = if (selected) colors.textPrimary else colors.textSecondary,
                )
            }
        }
    }
}

/** 지역 색칠 범례: 적게 ■■■■■ 많이 (S-02 63:119). */
@Composable
fun RegionLegend(modifier: Modifier = Modifier) {
    val colors = WherePaidTheme.colors
    val type = WherePaidTheme.typography
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("적게", style = type.caption12Medium, color = colors.textSecondary)
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            colors.regionScale.drop(1).forEach { color ->
                Box(Modifier.width(22.dp).height(8.dp).clip(RoundedCornerShape(2.dp)).background(color))
            }
        }
        Text("많이", style = type.caption12Medium, color = colors.textSecondary)
    }
}
