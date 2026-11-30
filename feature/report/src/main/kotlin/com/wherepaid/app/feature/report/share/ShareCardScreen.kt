package com.wherepaid.app.feature.report.share

import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
 * S-09 동네 지도 카드 공유 (피그마 65:241). 리포트의 "카드로 공유하기 ›"에서 전체 화면으로 연다.
 * 화면 상태는 "동네 이름 표시" 하나뿐이라 ViewModel 없이 여기서 들고 있는다.
 */
@Composable
fun ShareCardDialog(
    month: YearMonth,
    neighborhood: String?,
    title: String,
    levels: Map<String, Int>,
    topDistricts: List<String>,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var showNeighborhood by rememberSaveable { mutableStateOf(false) }
    val content = ShareCardRules.content(month, neighborhood, title, showNeighborhood, levels, topDistricts)
    val bitmap = remember(content) { StoryCardBitmap.render(context, content) }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        ShareCardScreen(
            card = { modifier ->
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
                if (!StoryShare.shareToInstagram(context, bitmap)) {
                    Toast.makeText(context, "인스타그램이 없어서 다른 앱으로 공유해요", Toast.LENGTH_SHORT).show()
                    StoryShare.shareToOtherApps(context, bitmap)
                }
            },
            onOtherApps = { StoryShare.shareToOtherApps(context, bitmap) },
        )
    }
}

/** 시안 프레임: 65:241. [card]는 9:16 카드 자리 (공유될 비트맵을 그대로 보여 준다). */
@Composable
fun ShareCardScreen(
    card: @Composable (Modifier) -> Unit,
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
        card(Modifier.width(270.dp).height(480.dp).clip(WherePaidShapes.dialog))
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
            "금액은 카드에 들어가지 않아요 · 구 단위로만 보여요",
            style = type.caption12,
            color = colors.onPrimary,
            modifier = Modifier.padding(top = 2.dp, bottom = 16.dp).alpha(0.45f),
        )
    }
}

@Preview(name = "기본 (65:241)", widthDp = 360, heightDp = 800)
@Composable
private fun ShareCardPreview() {
    val context = LocalContext.current
    val content = ShareCardRules.content(
        month = YearMonth.of(2026, 10),
        neighborhood = "성수동",
        title = "카페 순례자",
        showNeighborhood = true,
        levels = mapOf("성동구" to 5, "성북구" to 4, "종로구" to 3, "마포구" to 3, "중구" to 2, "용산구" to 1),
        topDistricts = listOf("성동구", "성북구", "종로구"),
    )
    val bitmap = remember { StoryCardBitmap.render(context, content) }
    WherePaidTheme {
        ShareCardScreen(
            card = { Image(bitmap.asImageBitmap(), null, it, contentScale = ContentScale.Fit) },
            canShowNeighborhood = true,
            showNeighborhood = true,
            onToggleNeighborhood = {},
            onClose = {},
            onInstagram = {},
            onOtherApps = {},
        )
    }
}
