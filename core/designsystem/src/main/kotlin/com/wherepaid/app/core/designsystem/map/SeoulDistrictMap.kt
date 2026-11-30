package com.wherepaid.app.core.designsystem.map

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.PathParser
import com.wherepaid.app.core.designsystem.R
import com.wherepaid.app.core.designsystem.theme.WherePaidColors
import kotlin.math.ceil

/**
 * 서울 구별 색칠 지도 (피그마 "개발 참고" §3·§4). 리포트 "많이 쓴 동네"(S-08)와 공유 카드(S-09)가 쓴다.
 * 안드로이드 Canvas에 그려서 화면(Compose `drawIntoCanvas`)과 공유 비트맵이 같은 그림이 된다.
 */
object SeoulDistrictMap {
    /** 이름표 하나. [amount]가 있으면 이름 뒤에 진한 빨강으로 붙인다 ("성동구 8.6만"). */
    data class Label(val district: String, val amount: String? = null)

    private val paths: Map<String, Path> by lazy {
        SeoulDistrictShapes.all.associate { it.name to PathParser.createPathFromPathData(it.pathData) }
    }

    /**
     * 색칠 단계 (§3): 0 = 결제 없음, 1~5 = ceil(금액 / 최댓값 × 5). [WherePaidColors.regionScale]의 칸 번호다.
     * 서울 25개 구에 없는 이름은 버린다.
     */
    fun levels(totals: Map<String, Long>): Map<String, Int> {
        val known = totals.filterKeys { name -> SeoulDistrictShapes.all.any { it.name == name } }.filterValues { it > 0 }
        val max = known.values.maxOrNull() ?: return emptyMap()
        return known.mapValues { (_, amount) -> ceil(amount.toDouble() / max * 5).toInt().coerceIn(1, 5) }
    }

    /**
     * [bounds] 안에 비율을 지켜 그린다. [labels]는 순위 순서로 준다. [unit]은 시안 1dp가 몇 px인지 (경계선·이름표 크기에 쓴다).
     * [labelTextDp]는 이름표 글자 크기 (S-08 9.3, S-09 9).
     */
    fun draw(
        canvas: Canvas,
        context: Context,
        bounds: RectF,
        levels: Map<String, Int>,
        labels: List<Label>,
        unit: Float,
        labelTextDp: Float,
        colors: WherePaidColors = WherePaidColors(),
    ) {
        val scale = minOf(bounds.width() / SeoulDistrictShapes.WIDTH, bounds.height() / SeoulDistrictShapes.HEIGHT)
        val left = bounds.left + (bounds.width() - SeoulDistrictShapes.WIDTH * scale) / 2
        val top = bounds.top + (bounds.height() - SeoulDistrictShapes.HEIGHT * scale) / 2

        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = colors.background.toArgb()
            strokeWidth = unit / scale
            strokeJoin = Paint.Join.ROUND
        }
        canvas.save()
        canvas.translate(left, top)
        canvas.scale(scale, scale)
        SeoulDistrictShapes.all.forEach { shape ->
            val path = paths.getValue(shape.name)
            fill.color = colors.regionScale[levels[shape.name] ?: 0].toArgb()
            canvas.drawPath(path, fill)
            canvas.drawPath(path, border)
        }
        canvas.restore()

        val semibold = font(context, R.font.pretendard_semibold)
        val bold = font(context, R.font.pretendard_bold)
        val name = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = semibold
            textSize = labelTextDp * unit
            color = colors.textPrimary.toArgb()
        }
        val amount = Paint(name).apply {
            typeface = bold
            color = colors.regionScale.last().toArgb()
        }
        val pill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colors.background.toArgb()
            setShadowLayer(1.7f * unit, 0f, 0.85f * unit, colors.scrim.copy(alpha = 0.18f).toArgb())
        }
        // 순위 순서로 그리고, 앞 이름표와 겹치면 뒤(순위 낮은) 이름표는 숨긴다 (개발 참고 §4).
        val placed = mutableListOf<RectF>()
        labels.forEach { label ->
            val shape = SeoulDistrictShapes.all.firstOrNull { it.name == label.district } ?: return@forEach
            val gap = 3.4f * unit
            val nameWidth = name.measureText(label.district)
            val amountWidth = label.amount?.let { amount.measureText(it) + gap } ?: 0f
            val padX = 5.9f * unit
            val padY = 2.5f * unit
            val textHeight = name.fontMetrics.let { it.descent - it.ascent }
            val width = nameWidth + amountWidth + padX * 2
            val height = textHeight + padY * 2
            val cx = left + shape.labelX * scale
            val cy = top + shape.labelY * scale
            val rect = RectF(cx - width / 2, cy - height / 2, cx + width / 2, cy + height / 2)
            if (placed.any { RectF.intersects(it, rect) }) return@forEach
            placed += rect
            canvas.drawRoundRect(rect, height / 2, height / 2, pill)
            val baseline = rect.top + padY - name.fontMetrics.ascent
            canvas.drawText(label.district, rect.left + padX, baseline, name)
            label.amount?.let { canvas.drawText(it, rect.left + padX + nameWidth + gap, baseline, amount) }
        }
    }

    private fun font(context: Context, id: Int): Typeface =
        runCatching { ResourcesCompat.getFont(context, id) }.getOrNull() ?: Typeface.DEFAULT_BOLD
}
