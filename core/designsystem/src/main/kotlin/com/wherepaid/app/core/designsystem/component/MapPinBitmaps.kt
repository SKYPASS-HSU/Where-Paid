package com.wherepaid.app.core.designsystem.component

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.TextStyle
import androidx.core.content.res.ResourcesCompat
import com.wherepaid.app.core.designsystem.R
import com.wherepaid.app.core.designsystem.theme.WherePaidColors
import com.wherepaid.app.core.designsystem.theme.WherePaidTypography
import kotlin.math.ceil
import kotlin.math.max

/**
 * 지도 SDK에 넘길 핀 그림 (S-02 "Pin / 스타벅스", "Pin / 확인 필요").
 * 지도 라이브러리는 Compose를 그리지 못해 비트맵으로 만든다. 색과 글자는 디자인 시스템 토큰을 그대로 쓴다.
 *
 * 핀 = 원(지름 [diameterDp], 흰 테두리 3, 그림자) + 4dp 아래 알약 이름표.
 * [PinBitmap.anchorY]는 원 중심의 세로 위치(0~1)라 지도 좌표가 원 중심에 온다.
 */
class MapPinBitmaps(
    context: Context,
    private val colors: WherePaidColors = WherePaidColors(),
    private val type: WherePaidTypography = WherePaidTypography(),
) {
    private val density = context.resources.displayMetrics.density
    private val scaledDensity = density * context.resources.configuration.fontScale
    private val bold: Typeface = ResourcesCompat.getFont(context, R.font.pretendard_bold) ?: Typeface.DEFAULT_BOLD
    private val semibold: Typeface = ResourcesCompat.getFont(context, R.font.pretendard_semibold) ?: Typeface.DEFAULT_BOLD

    /** 매장 핀: 주황 원 안에 금액, 아래 흰 이름표. [selected]면 테두리가 진한 색 (S-03 핀 상세). */
    fun storePin(amount: String, name: String, diameterDp: Float, selected: Boolean = false): PinBitmap = pin(
        diameterDp = diameterDp,
        fill = colors.primary,
        border = if (selected) colors.inverseSurface else colors.background,
        centerText = amount,
        centerStyle = when {
            diameterDp >= LARGE_TEXT_MIN_DIAMETER_DP -> type.pinAmountLarge
            diameterDp >= SMALL_TEXT_MIN_DIAMETER_DP -> type.pinAmountSmall
            else -> type.pinAmountTiny
        },
        label = name,
        labelFill = colors.background,
        labelText = colors.textPrimary,
        labelShadow = true,
    )

    /** 느낌표 핀: 노랑 원 34 + "어디였나요?" 이름표. */
    fun ambiguousPin(): PinBitmap = pin(
        diameterDp = AMBIGUOUS_DIAMETER_DP,
        fill = colors.warning,
        border = colors.background,
        centerText = "!",
        centerStyle = type.pinMark,
        label = "어디였나요?",
        labelFill = colors.warningContainer,
        labelText = colors.onWarningContainer,
        labelShadow = false,
    )

    /**
     * 장소 못 찾은 핀: 회색 원 34 + "?", 이름표 없음. 매장을 못 찾은 결제를 결제 위치(GPS)에 찍는다.
     * 느낌표 핀과 크기는 같고, 회색에 이름표가 없어 덜 눈에 띄게 한다 (시안 밖 추가).
     */
    fun unmatchedPin(): PinBitmap = pin(
        diameterDp = UNMATCHED_DIAMETER_DP,
        fill = colors.textHint,
        border = colors.background,
        centerText = "?",
        centerStyle = type.pinMark,
        label = null,
        labelFill = colors.background,
        labelText = colors.textSecondary,
        labelShadow = false,
    )

    /** 내 위치 점: 파란 점 + 흰 테두리 + 옅은 파란 원. 지도 좌표가 점 가운데에 온다. */
    fun myLocationDot(): PinBitmap {
        val halo = px(MY_LOCATION_HALO_DP) / 2
        val size = ceil(halo * 2 + px(2f)).toInt()
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val c = size / 2f
        canvas.drawCircle(c, c, halo, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = colors.myLocation.copy(alpha = 0.18f).toArgb() })
        canvas.drawCircle(c, c, px(9f), Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colors.background.toArgb()
            setShadowLayer(px(2f), 0f, px(1f), android.graphics.Color.argb(46, 0, 0, 0))
        })
        canvas.drawCircle(c, c, px(6.5f), Paint(Paint.ANTI_ALIAS_FLAG).apply { color = colors.myLocation.toArgb() })
        return PinBitmap(bitmap, anchorY = 0.5f)
    }

    /** 장소 검색으로 고른 곳: 진한 원 + 아래 진한 이름표. 결제 핀(주황)과 구분된다. */
    fun searchedPin(name: String): PinBitmap = pin(
        diameterDp = SEARCHED_DIAMETER_DP,
        fill = colors.inverseSurface,
        border = colors.background,
        centerText = "⌕",
        centerStyle = type.pinMark,
        label = name,
        labelFill = colors.inverseSurface,
        labelText = colors.onPrimary,
        labelShadow = true,
    )

    /**
     * 지역 이름표 (개발 참고 §4): 흰 알약(모서리 9, 약한 그림자) · 이름 11 SemiBold · 금액 11 Bold 진한 빨강.
     * "성동구 8.6만". 지도 좌표가 알약 가운데에 온다 ([PinBitmap.anchorY] = 0.5).
     */
    fun regionLabel(name: String, amount: String): PinBitmap {
        val shadowPad = px(4f)
        val namePaint = textPaint(type.label11, semibold, colors.textPrimary).apply { textAlign = Paint.Align.LEFT }
        val amountPaint = textPaint(type.label11, bold, colors.regionScale.last()).apply { textAlign = Paint.Align.LEFT }
        val gap = px(4f)
        val nameWidth = namePaint.measureText(name)
        val pillWidth = px(7f) * 2 + nameWidth + gap + amountPaint.measureText(amount)
        val pillHeight = textHeight(namePaint) + px(3f) * 2
        val bitmap = Bitmap.createBitmap(
            ceil(pillWidth + shadowPad * 2).toInt(),
            ceil(pillHeight + shadowPad * 2).toInt(),
            Bitmap.Config.ARGB_8888,
        )
        val canvas = Canvas(bitmap)
        val rect = RectF(shadowPad, shadowPad, shadowPad + pillWidth, shadowPad + pillHeight)
        val pill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colors.background.toArgb()
            setShadowLayer(px(2f), 0f, px(1f), android.graphics.Color.argb(46, 0, 0, 0))
        }
        canvas.drawRoundRect(rect, px(9f), px(9f), pill)
        val baseline = rect.centerY() - (namePaint.fontMetrics.ascent + namePaint.fontMetrics.descent) / 2
        canvas.drawText(name, rect.left + px(7f), baseline, namePaint)
        canvas.drawText(amount, rect.left + px(7f) + nameWidth + gap, baseline, amountPaint)
        return PinBitmap(bitmap, anchorY = 0.5f)
    }

    private fun pin(
        diameterDp: Float,
        fill: Color,
        border: Color,
        centerText: String,
        centerStyle: TextStyle,
        label: String?,
        labelFill: Color,
        labelText: Color,
        labelShadow: Boolean,
    ): PinBitmap {
        val shadowPad = px(8f) // 그림자가 잘리지 않게
        val diameter = px(diameterDp)
        val labelPaint = textPaint(type.label11, semibold, labelText)
        val labelWidth = label?.let { labelPaint.measureText(it) + px(8f) * 2 } ?: 0f
        val labelHeight = if (label == null) 0f else textHeight(labelPaint) + px(3f) * 2
        val width = max(diameter, labelWidth) + shadowPad * 2
        val height = shadowPad + diameter + (if (label == null) 0f else px(4f) + labelHeight) + shadowPad
        val bitmap = Bitmap.createBitmap(ceil(width).toInt(), ceil(height).toInt(), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val cx = width / 2
        val cy = shadowPad + diameter / 2

        // 원: 그림자(0 4 12 rgba(0,0,0,0.18)) → 테두리 → 채움
        val circle = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = border.toArgb()
            setShadowLayer(px(6f), 0f, px(4f), android.graphics.Color.argb(46, 0, 0, 0))
        }
        canvas.drawCircle(cx, cy, diameter / 2, circle)
        canvas.drawCircle(cx, cy, diameter / 2 - px(3f), Paint(Paint.ANTI_ALIAS_FLAG).apply { color = fill.toArgb() })
        drawCentered(canvas, centerText, textPaint(centerStyle, bold, Color.White), cx, cy)

        if (label == null) return PinBitmap(bitmap, anchorY = cy / height)

        // 이름표
        val top = shadowPad + diameter + px(4f)
        val rect = RectF(cx - labelWidth / 2, top, cx + labelWidth / 2, top + labelHeight)
        val pill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = labelFill.toArgb()
            if (labelShadow) setShadowLayer(px(2f), 0f, px(1f), android.graphics.Color.argb(26, 0, 0, 0))
        }
        canvas.drawRoundRect(rect, px(8f), px(8f), pill)
        drawCentered(canvas, label, labelPaint, cx, rect.centerY())

        return PinBitmap(bitmap, anchorY = cy / height)
    }

    /**
     * 매장 찾기(S-06) 지도의 번호 핀 (28dp): 목록 번호와 같다. 고른 매장은 주황 바탕 흰 글자,
     * 나머지는 흰 바탕 회색 테두리. 지도 좌표가 원 가운데에 온다.
     */
    fun numberPin(number: Int, selected: Boolean): PinBitmap {
        val shadowPad = px(4f)
        val diameter = px(28f) // 목록 번호 뱃지와 같은 크기
        val size = ceil(diameter + shadowPad * 2).toInt()
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val c = size / 2f
        canvas.drawCircle(c, c, diameter / 2, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = (if (selected) colors.background else colors.border).toArgb()
            setShadowLayer(px(3f), 0f, px(1.5f), android.graphics.Color.argb(46, 0, 0, 0))
        })
        canvas.drawCircle(c, c, diameter / 2 - px(2f), Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = (if (selected) colors.primary else colors.background).toArgb()
        })
        drawCentered(canvas, number.toString(), textPaint(type.badge12, bold, if (selected) colors.onPrimary else colors.textPrimary), c, c)
        return PinBitmap(bitmap, anchorY = 0.5f)
    }

    private fun textPaint(style: TextStyle, face: Typeface, color: Color) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = face
        textSize = style.fontSize.value * scaledDensity
        this.color = color.toArgb()
        textAlign = Paint.Align.CENTER
    }

    private fun textHeight(paint: Paint): Float = paint.fontMetrics.let { it.descent - it.ascent }

    private fun drawCentered(canvas: Canvas, text: String, paint: Paint, cx: Float, cy: Float) {
        val metrics = paint.fontMetrics
        canvas.drawText(text, cx, cy - (metrics.ascent + metrics.descent) / 2, paint)
    }

    private fun px(dp: Float) = dp * density

    companion object {
        const val AMBIGUOUS_DIAMETER_DP = 34f
        const val SEARCHED_DIAMETER_DP = 30f
        const val UNMATCHED_DIAMETER_DP = AMBIGUOUS_DIAMETER_DP
        const val MY_LOCATION_HALO_DP = 44f
        const val LARGE_TEXT_MIN_DIAMETER_DP = 56f
        const val SMALL_TEXT_MIN_DIAMETER_DP = 40f
    }
}

/** 핀 그림과 지도 좌표가 놓일 세로 위치(0 = 위, 1 = 아래). 가로는 항상 가운데. */
class PinBitmap(val bitmap: Bitmap, val anchorY: Float)
