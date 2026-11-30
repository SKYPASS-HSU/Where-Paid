package com.wherepaid.app.feature.report.share

import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.wherepaid.app.core.designsystem.component.ButtonSize
import com.wherepaid.app.core.designsystem.component.ButtonStyle
import com.wherepaid.app.core.designsystem.component.WherePaidButton
import com.wherepaid.app.core.designsystem.theme.WherePaidShapes
import com.wherepaid.app.core.designsystem.theme.WherePaidTheme
import java.time.YearMonth

/**
 * S-09 칭호 카드 공유. 리포트의 "카드로 공유하기 ›"에서 전체 화면으로 연다.
 * 카드 시안 8종([TitleCardStyle])을 좌우로 넘겨 고르고, 보고 있는 카드를 공유한다.
 * 화면 상태는 "동네 이름 표시"와 보고 있는 카드뿐이라 ViewModel 없이 여기서 들고 있는다.
 */
@Composable
fun ShareCardDialog(
    month: YearMonth,
    neighborhood: String?,
    title: String,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var showNeighborhood by rememberSaveable { mutableStateOf(false) }
    val content = ShareCardRules.content(month, neighborhood, title, showNeighborhood)
    val styles = TitleCardStyle.entries
    val pagerState = rememberPagerState { styles.size }
    fun current() = StoryCardBitmap.render(context, content, styles[pagerState.currentPage])
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        ShareCardScreen(
            pagerState = pagerState,
            styleLabel = { styles[it].label },
            card = { page, modifier ->
                val bitmap = remember(content, page) { StoryCardBitmap.render(context, content, styles[page]) }
                Image(
                    bitmap.asImageBitmap(),
                    contentDescription = (listOf(content.caption) + content.titleLines).joinToString(" "),
                    modifier = modifier,
                    contentScale = ContentScale.Fit,
                )
            },
            canShowNeighborhood = neighborhood != null,
            showNeighborhood = showNeighborhood,
            onToggleNeighborhood = { showNeighborhood = it },
            onClose = onDismiss,
            onInstagram = {
                val bitmap = current()
                if (!StoryShare.shareToInstagram(context, bitmap)) {
                    Toast.makeText(context, "인스타그램이 없어서 다른 앱으로 공유해요", Toast.LENGTH_SHORT).show()
                    StoryShare.shareToOtherApps(context, bitmap)
                }
            },
            onOtherApps = { StoryShare.shareToOtherApps(context, current()) },
        )
    }
}

/**
 * 시안 프레임: 65:241, 카드는 "칭호 카드 시안 8종". [card]는 [pagerState]의 각 쪽에 놓이는 9:16 카드 자리
 * (공유될 비트맵을 그대로 보여 준다). [styleLabel]은 카드 아래 시안 이름.
 */
@Composable
fun ShareCardScreen(
    pagerState: PagerState,
    styleLabel: (Int) -> String,
    card: @Composable (page: Int, Modifier) -> Unit,
    canShowNeighborhood: Boolean,
    showNeighborhood: Boolean,
    onToggleNeighborhood: (Boolean) -> Unit,
    onClose: () -> Unit,
    onInstagram: () -> Unit,
    onOtherApps: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = WherePaidTheme.colors
    val type = WherePaidTheme.typography
    Column(
        modifier
            .fillMaxSize()
            .background(colors.shareBackground)
            .systemBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.fillMaxWidth().height(52.dp)) {
            Box(
                Modifier
                    .align(Alignment.CenterStart)
                    .size(40.dp)
                    .clip(CircleShape)
                    .clickable(role = Role.Button, onClick = onClose)
                    .semantics { contentDescription = "닫기" },
                contentAlignment = Alignment.Center,
            ) {
                Text("✕", style = type.zoom20, color = colors.onPrimary)
            }
            Text(
                "스토리에 올라갈 카드예요",
                style = type.caption13Medium,
                color = colors.onPrimary,
                modifier = Modifier.align(Alignment.Center).alpha(0.6f),
            )
        }
        Spacer(Modifier.height(8.dp))
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxWidth(),
            pageSpacing = 16.dp,
        ) { page ->
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                card(page, Modifier.width(270.dp).height(480.dp).clip(WherePaidShapes.dialog))
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            "${styleLabel(pagerState.currentPage)} · ${pagerState.currentPage + 1}/${pagerState.pageCount}",
            style = type.caption12,
            color = colors.onPrimary,
            modifier = Modifier.alpha(0.7f),
        )
        Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            repeat(pagerState.pageCount) { i ->
                Box(
                    Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(colors.onPrimary.copy(alpha = if (i == pagerState.currentPage) 0.9f else 0.25f)),
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        if (canShowNeighborhood) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(WherePaidShapes.card)
                    .background(colors.onPrimary.copy(alpha = 0.08f))
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("동네 이름 표시", style = type.body14Medium, color = colors.onPrimary, modifier = Modifier.weight(1f))
                Switch(
                    checked = showNeighborhood,
                    onCheckedChange = onToggleNeighborhood,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = colors.onPrimary,
                        checkedTrackColor = colors.shareAccent,
                        checkedBorderColor = colors.shareAccent,
                        uncheckedThumbColor = colors.textHint,
                        uncheckedTrackColor = colors.shareBackground,
                        uncheckedBorderColor = colors.textHint,
                    ),
                )
            }
            Spacer(Modifier.height(14.dp))
        }
        WherePaidButton(
            "인스타그램 스토리로 공유하기",
            onInstagram,
            style = ButtonStyle.OnDark,
            size = ButtonSize.Large,
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            "다른 앱으로 공유",
            style = type.body14Medium,
            color = colors.onPrimary,
            modifier = Modifier
                .padding(top = 4.dp)
                .clip(WherePaidShapes.small)
                .clickable(role = Role.Button, onClick = onOtherApps)
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .alpha(0.7f),
        )
        Text(
            "금액은 카드에 들어가지 않아요 · 좌우로 넘겨 카드를 골라요",
            style = type.caption12,
            color = colors.onPrimary,
            modifier = Modifier.padding(top = 2.dp, bottom = 16.dp).alpha(0.45f),
        )
    }
}

@Preview(name = "동네 표시 (65:241)", widthDp = 360, heightDp = 900)
@Composable
private fun ShareCardWithNeighborhoodPreview() {
    ShareCardPreviewContent(showNeighborhood = true, page = 0)
}

@Preview(name = "동네 끔 · 거대 타이포", widthDp = 360, heightDp = 900)
@Composable
private fun ShareCardWithoutNeighborhoodPreview() {
    ShareCardPreviewContent(showNeighborhood = false, page = TitleCardStyle.GIANT.ordinal)
}

@Composable
private fun ShareCardPreviewContent(showNeighborhood: Boolean, page: Int) {
    val context = LocalContext.current
    val content = ShareCardRules.content(YearMonth.of(2026, 10), "성수동", "카페 순례자", showNeighborhood)
    val styles = TitleCardStyle.entries
    WherePaidTheme {
        ShareCardScreen(
            pagerState = rememberPagerState(initialPage = page) { styles.size },
            styleLabel = { styles[it].label },
            card = { i, modifier ->
                val bitmap = remember(i) { StoryCardBitmap.render(context, content, styles[i]) }
                Image(bitmap.asImageBitmap(), null, modifier, contentScale = ContentScale.Fit)
            },
            canShowNeighborhood = true,
            showNeighborhood = showNeighborhood,
            onToggleNeighborhood = {},
            onClose = {},
            onInstagram = {},
            onOtherApps = {},
        )
    }
}
