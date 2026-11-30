package com.wherepaid.app.feature.report

import android.graphics.RectF
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.wherepaid.app.core.designsystem.component.ButtonSize
import com.wherepaid.app.core.designsystem.component.ButtonStyle
import com.wherepaid.app.core.designsystem.component.ConfirmDialog
import com.wherepaid.app.core.designsystem.component.LeadingTile
import com.wherepaid.app.core.designsystem.component.SkeletonBar
import com.wherepaid.app.core.designsystem.component.StateBlock
import com.wherepaid.app.core.designsystem.component.TileKind
import com.wherepaid.app.core.designsystem.component.WherePaidButton
import com.wherepaid.app.core.designsystem.map.SeoulDistrictMap
import com.wherepaid.app.core.designsystem.map.SeoulDistrictShapes
import com.wherepaid.app.core.designsystem.theme.WherePaidShapes
import com.wherepaid.app.core.designsystem.theme.WherePaidTheme
import com.wherepaid.app.core.model.ReportResult
import com.wherepaid.app.core.model.ReportWriter
import com.wherepaid.app.core.model.TransactionRepository
import com.wherepaid.app.core.model.fake.SampleData
import com.wherepaid.app.feature.report.share.ShareCardDialog
import java.time.YearMonth

/**
 * S-08 월간 리포트 (탭 3). 피그마 섹션 ⑦.
 *
 * - "많이 쓴 동네"의 서울 구 지도는 [SeoulDistrictMap] (시안에서 옮긴 25개 구 경계). 공유 카드와 같은 그림이다.
 * - "카드로 공유하기 ›"는 S-09 공유 카드([ShareCardDialog])를 연다.
 * - [데이터 초기화]는 시안에 없는 기능이라 설정 화면이 생길 때까지 임시로 이 탭 맨 아래에 둔다 (보충 B).
 */
@Composable
fun ReportRoute(
    repository: TransactionRepository,
    writer: ReportWriter,
    onSeen: (YearMonth) -> Unit,
    onOpenMap: () -> Unit,
    onResetData: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel: ReportViewModel = viewModel { ReportViewModel(repository, writer, onSeen) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    var sharing by rememberSaveable { mutableStateOf(false) }
    val ready = state.summary as? SummaryState.Ready
    ReportScreen(
        state = state,
        onPreviousMonth = viewModel::previousMonth,
        onNextMonth = viewModel::nextMonth,
        onRetry = viewModel::retry,
        onOpenMap = onOpenMap,
        onResetData = onResetData,
        onShare = { sharing = true },
        modifier = modifier,
    )
    if (sharing && ready != null) {
        ShareCardDialog(
            month = state.month,
            neighborhood = ready.neighborhood,
            title = ready.title,
            levels = state.districtLevels,
            topDistricts = state.districts.map { it.name },
            onDismiss = { sharing = false },
        )
    }
}

/** 시안 프레임: 기본 7:2, 비어 있음 62:2, 요약 로딩 104:78, 요약 오류 104:236, 기타 묶음 104:394. */
@Composable
fun ReportScreen(
    state: ReportUiState,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onRetry: () -> Unit,
    onOpenMap: () -> Unit,
    onResetData: () -> Unit,
    modifier: Modifier = Modifier,
    onShare: (() -> Unit)? = null,
) {
    var confirming by rememberSaveable { mutableStateOf(false) }
    Column(
        modifier
            .fillMaxSize()
            .background(WherePaidTheme.colors.surfaceMuted)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        MonthHeader(state, onPreviousMonth, onNextMonth)
        when {
            state.loading -> Unit
            state.isEmpty -> ReportCard {
                StateBlock(
                    symbol = "✦",
                    title = if (state.isLastMonth) "지난달 기록된 결제가 없어요" else "${state.month.monthValue}월에 기록된 결제가 없어요",
                    message = "이번 달 결제가 쌓이면\n다음 달 1일에 리포트가 와요",
                    symbolColor = WherePaidTheme.colors.primary,
                    symbolContainer = WherePaidTheme.colors.primaryContainer,
                    actionText = "지도 보기",
                    onAction = onOpenMap,
                    modifier = Modifier.align(Alignment.CenterHorizontally).padding(vertical = 20.dp),
                )
            }
            else -> {
                (state.summary as? SummaryState.Ready)?.let { TitleHero(state.month, it.fullTitle, onShare) }
                TotalCard(state)
                SummaryCard(state.summary, onRetry)
                if (state.districts.isNotEmpty()) DistrictCard(state)
                if (state.places.isNotEmpty()) PlaceCard(state.places)
                if (state.online != null || state.undecided != null) OtherCard(state)
            }
        }
        ResetDataSection(onClick = { confirming = true })
    }
    if (confirming) {
        ConfirmDialog(
            title = "데이터를 모두 지울까요?",
            message = "결제 기록, 고른 매장, 온라인 지정이\n모두 사라지고 되돌릴 수 없어요",
            confirmText = "모두 지우기",
            dismissText = "취소",
            onConfirm = {
                confirming = false
                onResetData()
            },
            onDismiss = { confirming = false },
            confirmStyle = ButtonStyle.Danger,
        )
    }
}

@Composable
private fun MonthHeader(state: ReportUiState, onPrevious: () -> Unit, onNext: () -> Unit) {
    val colors = WherePaidTheme.colors
    val type = WherePaidTheme.typography
    Row(
        Modifier.padding(top = 12.dp, bottom = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MonthArrow("‹", "이전 달", state.canGoPrevious, onPrevious)
        Text("${state.month.monthValue}월 리포트", style = type.title22, color = colors.textPrimary)
        MonthArrow("›", "다음 달", state.canGoNext, onNext)
    }
}

@Composable
private fun MonthArrow(symbol: String, label: String, enabled: Boolean, onClick: () -> Unit) {
    val colors = WherePaidTheme.colors
    Box(
        Modifier
            .size(36.dp)
            .clip(CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            symbol,
            style = WherePaidTheme.typography.title22.copy(fontWeight = FontWeight.Medium),
            color = if (enabled) colors.textSecondary else colors.textDisabled,
        )
    }
}

@Composable
private fun ReportCard(
    modifier: Modifier = Modifier,
    spacing: Int = 14,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(WherePaidShapes.floatingCard)
            .background(WherePaidTheme.colors.background)
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(spacing.dp),
        content = content,
    )
}

@Composable
private fun TitleHero(month: YearMonth, title: String, onShare: (() -> Unit)?) {
    val colors = WherePaidTheme.colors
    val type = WherePaidTheme.typography
    Column(
        Modifier
            .fillMaxWidth()
            .clip(WherePaidShapes.dialog)
            .background(Brush.linearGradient(listOf(colors.primary, colors.primaryGradientEnd)))
            .padding(22.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text("${month.monthValue}월의 나는", style = type.body14Medium, color = colors.onPrimary, modifier = Modifier.alpha(0.85f))
        Text(title, style = type.headline26, color = colors.onPrimary)
        if (onShare != null) {
            Text(
                "카드로 공유하기 ›",
                style = type.label13,
                color = colors.onPrimary,
                modifier = Modifier
                    .clip(WherePaidShapes.medium)
                    .background(colors.onPrimary.copy(alpha = 0.22f))
                    .clickable(role = Role.Button, onClick = onShare)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            )
        }
    }
}

@Composable
private fun TotalCard(state: ReportUiState) {
    val colors = WherePaidTheme.colors
    val type = WherePaidTheme.typography
    ReportCard(spacing = 10) {
        Text("${state.month.monthValue}월에 쓴 돈", style = type.caption13Medium, color = colors.textSecondary)
        Text(state.total, style = type.amount30, color = colors.textPrimary)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            val offline = state.offlineShare
            if (offline > 0f) SplitSegment(offline, colors.primary)
            if (offline < 1f) SplitSegment(1f - offline, colors.online)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Legend(colors.primary, "오프라인 ${state.offlineTotal}")
            Legend(colors.online, "온라인 ${state.onlineTotal}")
        }
    }
}

@Composable
private fun RowScope.SplitSegment(weight: Float, color: Color) {
    Box(
        Modifier
            .weight(weight)
            .height(10.dp)
            .clip(RoundedCornerShape(5.dp))
            .background(color),
    )
}

@Composable
private fun Legend(color: Color, text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(color))
        Text(text, style = WherePaidTheme.typography.caption13Medium, color = WherePaidTheme.colors.textSecondary)
    }
}

@Composable
private fun SummaryCard(summary: SummaryState, onRetry: () -> Unit) {
    val colors = WherePaidTheme.colors
    val type = WherePaidTheme.typography
    when (summary) {
        SummaryState.None -> Unit
        SummaryState.Loading -> ReportCard(spacing = 12) {
            Text("✦ 요약을 만들고 있어요", style = type.caption13Medium, color = colors.textSecondary)
            SkeletonBar(288.dp, 12.dp)
            SkeletonBar(288.dp, 12.dp)
            SkeletonBar(180.dp, 12.dp)
        }
        SummaryState.Failed -> ReportCard(spacing = 10) {
            Text("요약과 칭호를 불러오지 못했어요", style = type.title17, color = colors.textPrimary)
            Text("인터넷에 연결한 뒤 다시 시도해 주세요", style = type.caption13, color = colors.textSecondary)
            Spacer(Modifier.height(4.dp))
            WherePaidButton("다시 시도", onRetry, style = ButtonStyle.Secondary, size = ButtonSize.Small)
        }
        is SummaryState.Ready -> ReportCard(spacing = 8) {
            Text(
                "✦ 소비 요약",
                style = type.label12,
                color = colors.primary,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(colors.primaryContainer)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            )
            Text(summary.summary, style = type.paragraph15, color = colors.textPrimary)
        }
    }
}

@Composable
private fun CardTitle(title: String, caption: String? = null) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
        Text(title, style = WherePaidTheme.typography.title17, color = WherePaidTheme.colors.textPrimary)
        if (caption != null) {
            Text(
                caption,
                style = WherePaidTheme.typography.caption12Medium,
                color = WherePaidTheme.colors.textSecondary,
                modifier = Modifier.padding(bottom = 2.dp),
            )
        }
    }
}

@Composable
private fun RankLine(rank: Int, name: String, amount: String, rankColor: Color) {
    val type = WherePaidTheme.typography
    val colors = WherePaidTheme.colors
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("$rank", style = type.body15Medium.copy(fontWeight = type.title17.fontWeight), color = rankColor)
        Text(name, style = type.body15Medium, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Text(amount, style = type.body15Strong, color = colors.textPrimary)
    }
}

@Composable
private fun DistrictCard(state: ReportUiState) {
    val strong = WherePaidTheme.colors.regionScale.last()
    ReportCard {
        CardTitle("많이 쓴 동네", "서울 · 구 단위")
        DistrictMap(state.districtLevels, state.districtLabels)
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            state.districts.forEach { RankLine(it.rank, it.name, it.amount, strong) }
        }
        state.outsideSeoul?.let {
            Text(it, style = WherePaidTheme.typography.caption12, color = WherePaidTheme.colors.textSecondary)
        }
    }
}

/** 시안 104:11: 너비 288 × 237. 화면과 공유 카드가 같은 [SeoulDistrictMap]으로 그린다. */
@Composable
private fun DistrictMap(levels: Map<String, Int>, labels: List<SeoulDistrictMap.Label>) {
    val context = LocalContext.current
    val colors = WherePaidTheme.colors
    Canvas(
        Modifier
            .fillMaxWidth()
            .aspectRatio(SeoulDistrictShapes.WIDTH / SeoulDistrictShapes.HEIGHT)
            .semantics { contentDescription = "서울 구별 지출 지도" },
    ) {
        drawIntoCanvas { canvas ->
            SeoulDistrictMap.draw(
                canvas = canvas.nativeCanvas,
                context = context,
                bounds = RectF(0f, 0f, size.width, size.height),
                levels = levels,
                labels = labels,
                unit = density,
                labelTextDp = 9.3f,
                colors = colors,
            )
        }
    }
}

@Composable
private fun PlaceCard(places: List<PlaceRankRow>) {
    val colors = WherePaidTheme.colors
    ReportCard {
        CardTitle("가장 많이 쓴 장소")
        places.forEach { row ->
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                RankLine(row.rank, row.name, row.amount, if (row.highlighted) colors.primary else colors.textSecondary)
                Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(colors.surfaceMuted)) {
                    Box(
                        Modifier
                            .fillMaxWidth(row.fraction)
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(if (row.highlighted) colors.primary else colors.primary.copy(alpha = 0.45f)),
                    )
                }
                Text(row.share, style = WherePaidTheme.typography.caption11Medium, color = colors.textSecondary)
            }
        }
    }
}

@Composable
private fun OtherCard(state: ReportUiState) {
    ReportCard {
        CardTitle("기타", "지도·장소 순위에 없는 결제")
        state.online?.let { OtherLine(TileKind.Online, "온라인", it) }
        state.undecided?.let { OtherLine(TileKind.Unmatched, "장소 미확정", it) }
    }
}

@Composable
private fun OtherLine(kind: TileKind, title: String, row: OtherRow) {
    val type = WherePaidTheme.typography
    val colors = WherePaidTheme.colors
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        LeadingTile(kind)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = type.body15Strong, color = colors.textPrimary)
            Text(row.detail, style = type.caption12, color = colors.textSecondary)
        }
        Text(row.amount, style = type.body15Strong, color = colors.textPrimary)
    }
}

@Composable
private fun ResetDataSection(onClick: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            "앱 데이터를 처음 상태로 되돌려요",
            style = WherePaidTheme.typography.caption13,
            color = WherePaidTheme.colors.textSecondary,
        )
        WherePaidButton("데이터 초기화", onClick, style = ButtonStyle.Secondary, size = ButtonSize.Small)
    }
}

private val previewMonth = YearMonth.of(2026, 10)
private val previewThisMonth = previewMonth.plusMonths(1)

private fun previewState(summary: SummaryState): ReportUiState {
    val transactions = SampleData.transactions(previewMonth)
    return toReportUiState(previewMonth, previewThisMonth, transactions, summary)
}

private val previewReady = SummaryState.Ready(
    "성수동",
    "카페 순례자",
    "오프라인 소비의 3분의 1이 스타벅스 성수역점과 CU 한성대점 두 곳에 몰렸어요. 카페에 쓴 돈이 편의점보다 1.3배 많았고, 온라인 결제는 전체의 22%였어요.",
)

@Composable
private fun PreviewScreen(state: ReportUiState) {
    WherePaidTheme { ReportScreen(state, {}, {}, {}, {}, {}, onShare = {}) }
}

@Preview(name = "기본 (7:2)", showBackground = true, widthDp = 360, heightDp = 1700)
@Composable
private fun ReportPreview() = PreviewScreen(previewState(previewReady))

@Preview(name = "비어 있음 (62:2)", showBackground = true, widthDp = 360, heightDp = 800)
@Composable
private fun ReportEmptyPreview() = PreviewScreen(toReportUiState(previewMonth, previewThisMonth, emptyList(), SummaryState.None))

@Preview(name = "요약 로딩 (104:78)", showBackground = true, widthDp = 360, heightDp = 800)
@Composable
private fun ReportLoadingPreview() = PreviewScreen(previewState(SummaryState.Loading))

@Preview(name = "요약 오류 (104:236)", showBackground = true, widthDp = 360, heightDp = 800)
@Composable
private fun ReportFailedPreview() = PreviewScreen(previewState(ReportRules.summaryOf(ReportResult.Failed, emptyList())))
