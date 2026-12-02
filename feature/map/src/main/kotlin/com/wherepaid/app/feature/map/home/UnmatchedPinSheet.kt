package com.wherepaid.app.feature.map.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.wherepaid.app.core.designsystem.component.HairlineDivider
import com.wherepaid.app.core.designsystem.component.SheetHandle
import com.wherepaid.app.core.designsystem.component.WherePaidButton
import com.wherepaid.app.core.designsystem.format.formatDateWithWeekday
import com.wherepaid.app.core.designsystem.theme.WherePaidShapes
import com.wherepaid.app.core.designsystem.theme.WherePaidTheme
import com.wherepaid.app.core.model.LatLng

/**
 * 회색 ? 핀(장소 못 찾은 결제)을 누르면 올라오는 작은 시트. 분석서 밖 추가.
 * 핀 상세(S-03)처럼 시트 뒤 지도는 어둡게 하지 않는다.
 *
 * @param onFindPlace [매장 찾기] → S-06 매장 찾기
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UnmatchedPinSheet(
    pin: MapPin.Unmatched,
    onFindPlace: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = WherePaidShapes.sheet,
        containerColor = WherePaidTheme.colors.background,
        scrimColor = Color.Transparent,
        dragHandle = null,
    ) {
        UnmatchedPinContent(pin, formatDateWithWeekday(pin.paidAt), onFindPlace, Modifier.navigationBarsPadding())
    }
}

/** 시트 안쪽. [dateTime]은 "10.11 (토) 14:32" (핀 상세와 같은 형식). */
@Composable
fun UnmatchedPinContent(
    pin: MapPin.Unmatched,
    dateTime: String,
    onFindPlace: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = WherePaidTheme.colors
    val type = WherePaidTheme.typography
    Column(
        modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        SheetHandle()
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(pin.merchant, style = type.title20, color = colors.textPrimary)
                Text("매장을 못 찾았어요 · 결제할 때 있던 위치예요", style = type.caption13, color = colors.textSecondary)
            }
            Text(pin.amount, style = type.title20, color = colors.textPrimary)
        }
        HairlineDivider()
        Text(dateTime, style = type.body15Medium, color = colors.textPrimary)
        WherePaidButton("매장 찾기", onClick = onFindPlace, modifier = Modifier.fillMaxWidth())
    }
}

@Preview(name = "장소 못 찾은 핀 시트", showBackground = true, widthDp = 360)
@Composable
private fun UnmatchedPinPreview() {
    val pin = MapPin.Unmatched("fake", LatLng(37.5446, 127.0557), "홍길동상회", "12,000원", 0L)
    WherePaidTheme {
        Box(Modifier.background(WherePaidTheme.colors.background)) {
            UnmatchedPinContent(pin, "10.07 (화) 12:05", onFindPlace = {})
        }
    }
}
