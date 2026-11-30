package com.wherepaid.app.feature.map.online

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.wherepaid.app.core.designsystem.component.BackHeader
import com.wherepaid.app.core.designsystem.component.ChipButton
import com.wherepaid.app.core.designsystem.component.ChipTone
import com.wherepaid.app.core.designsystem.component.LeadingTile
import com.wherepaid.app.core.designsystem.component.PaymentRow
import com.wherepaid.app.core.designsystem.component.StateBlock
import com.wherepaid.app.core.designsystem.component.TileKind
import com.wherepaid.app.core.designsystem.theme.WherePaidShapes
import com.wherepaid.app.core.designsystem.theme.WherePaidTheme
import com.wherepaid.app.core.model.TransactionRepository
import com.wherepaid.app.core.model.fake.SampleData
import java.time.YearMonth

/** S-07 온라인 결제. 지도 홈 카드의 "온라인 결제 ○원은 지도에 없어요 ›"에서 연다. */
@Composable
fun OnlinePaymentsRoute(
    month: YearMonth,
    repository: TransactionRepository,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel: OnlinePaymentsViewModel = viewModel(key = "online-$month") { OnlinePaymentsViewModel(repository, month) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    OnlinePaymentsScreen(state, onBack, viewModel::markOffline, modifier)
}

/** 시안 프레임: 기본 5:120, 비어 있음 62:318. */
@Composable
fun OnlinePaymentsScreen(
    state: OnlinePaymentsUiState,
    onBack: () -> Unit,
    onMarkOffline: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = WherePaidTheme.colors
    val type = WherePaidTheme.typography
    Column(modifier.fillMaxSize().background(colors.background).navigationBarsPadding()) {
        BackHeader("온라인 결제", onBack = onBack)
        Column(
            Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text("${state.month.monthValue}월 온라인 결제", style = type.caption13Medium, color = colors.textSecondary)
            Text(state.total, style = type.amount28, color = colors.textPrimary)
            if (!state.isEmpty) {
                Text(
                    "장소가 없는 결제라 지도에는 안 보여요",
                    style = type.caption12Medium,
                    color = colors.online,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(WherePaidShapes.small)
                        .background(colors.onlineContainer)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                state.loading -> Unit
                state.isEmpty -> StateBlock(
                    symbol = "◎",
                    title = "온라인 결제가 없어요",
                    message = "쿠팡·배달앱 같은 온라인 결제는\n여기에 모여요",
                    symbolColor = colors.online,
                    symbolContainer = colors.onlineContainer,
                    modifier = Modifier.align(Alignment.Center),
                )
                else -> LazyColumn(contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp)) {
                    items(state.items, key = { it.id }) { item ->
                        PaymentRow(
                            title = item.merchant,
                            amount = item.amount,
                            subtitle = item.detail,
                            leading = { LeadingTile(TileKind.Online) },
                            trailing = {
                                ChipButton("오프라인이에요", onClick = { onMarkOffline(item.id) }, tone = ChipTone.Muted)
                            },
                        )
                    }
                }
            }
        }
    }
}

private val previewMonth = YearMonth.of(2026, 10)

@Preview(name = "기본 (5:120)", showBackground = true, widthDp = 360, heightDp = 800)
@Composable
private fun OnlinePaymentsPreview() {
    val state = toOnlinePaymentsUiState(previewMonth, SampleData.transactions(previewMonth), previewMonth.atDay(12))
    WherePaidTheme { OnlinePaymentsScreen(state, {}, {}) }
}

@Preview(name = "비어 있음 (62:318)", showBackground = true, widthDp = 360, heightDp = 800)
@Composable
private fun OnlinePaymentsEmptyPreview() {
    WherePaidTheme { OnlinePaymentsScreen(toOnlinePaymentsUiState(previewMonth, emptyList(), previewMonth.atDay(12)), {}, {}) }
}
