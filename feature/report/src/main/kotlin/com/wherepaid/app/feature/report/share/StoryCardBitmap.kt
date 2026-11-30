package com.wherepaid.app.feature.report.share

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.res.ResourcesCompat
import com.wherepaid.app.core.designsystem.R
import com.wherepaid.app.core.designsystem.map.SeoulDistrictMap
import com.wherepaid.app.core.designsystem.theme.WherePaidColors

/**
 * S-09 동네 지도 카드 (9:16, 시안 65:28). 인스타그램 스토리 크기 1080×1920으로 그린다.
 * 화면의 미리보기도 이 비트맵을 그대로 보여 준다. 공유되는 것과 보이는 것이 같다.
 *
 * 금액·매장 이름은 넣지 않는다. 지도는 구 단위 색칠만. 동네(동)는 사용자가 켰을 때만 칭호 첫 줄에 들어온다.
 */
object StoryCardBitmap {
    const val WIDTH_PX = 1080
    const val HEIGHT_PX = 1920

    /** 시안 카드 너비(270)를 1080으로 키우는 배율. 아래 값은 모두 시안 단위. */
    private const val S = WIDTH_PX / 270f

    fun render(context: Context, content: ShareCardContent, colors: WherePaidColors = WherePaidColors()): Bitmap {
        val bitmap = Bitmap.createBitmap(WIDTH_PX, HEIGHT_PX, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val w = WIDTH_PX.toFloat()
        val h = HEIGHT_PX.toFloat()

        canvas.drawRect(0f, 0f, w, h, Paint().apply {
            shader = LinearGradient(0f, 0f, 0f, h, colors.shareCardTop.toArgb(), colors.shareCardBottom.toArgb(), Shader.TileMode.CLAMP)
        })
        // 오른쪽 위 흰 원 (시안 65:29: 220, 투명도 0.55)
        canvas.drawCircle(230f * S, 20f * S, 110f * S, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colors.background.copy(alpha = 0.55f).toArgb()
        })

        val medium = font(context, R.font.pretendard_medium)
        val semibold = font(context, R.font.pretendard_semibold)
        val bold = font(context, R.font.pretendard_bold)
        val left = 22f * S
        val textWidth = ((270f - 44f) * S).toInt()

        // 제목: "2026년 10월의 나는" / 칭호 (top 26, 사이 4)
        val caption = layout(content.caption, paint(medium, 12f, colors.textSecondary.toArgb()), textWidth)
        draw(canvas, caption, left, 26f * S)
        val title = layout(content.titleLines.joinToString("\n"), paint(bold, 28f, colors.textPrimary.toArgb()), textWidth)
        draw(canvas, title, left, 26f * S + caption.height + 4f * S)

        // 지도 (시안 65:2: left 17, top 137.8, 236 × 194.4). 이름표는 1~3위 구 이름만.
        SeoulDistrictMap.draw(
            canvas = canvas,
            context = context,
            bounds = RectF(17f * S, 137.8f * S, (17f + 236f) * S, (137.8f + 194.4f) * S),
            levels = content.levels,
            labels = content.topDistricts.map { SeoulDistrictMap.Label(it) },
            unit = S,
            labelTextDp = 9f,
            colors = colors,
        )

        // 가장 많이 쓴 동네 1~3위 (top 352)
        if (content.topDistricts.isNotEmpty()) {
            val heading = paint(semibold, 11f, colors.textSecondary.toArgb())
            canvas.drawText("가장 많이 쓴 동네", left, 352f * S - heading.fontMetrics.ascent, heading)
            val rankColors = listOf(colors.regionScale[5], colors.regionScale[4], colors.regionScale[3])
            val rank = paint(bold, 11f, 0)
            val name = paint(semibold, 12f, colors.textPrimary.toArgb())
            val chip = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = colors.background.toArgb() }
            val chipTop = 352f * S + (heading.fontMetrics.descent - heading.fontMetrics.ascent) + 6f * S
            val chipHeight = (name.fontMetrics.descent - name.fontMetrics.ascent) + 10f * S
            var x = left
            content.topDistricts.take(3).forEachIndexed { i, district ->
                val rankText = "${i + 1}"
                val width = 8f * S + rank.measureText(rankText) + 5f * S + name.measureText(district) + 10f * S
                canvas.drawRoundRect(RectF(x, chipTop, x + width, chipTop + chipHeight), 10f * S, 10f * S, chip)
                val baseline = chipTop + 5f * S - name.fontMetrics.ascent
                rank.color = rankColors[i].toArgb()
                canvas.drawText(rankText, x + 8f * S, baseline, rank)
                canvas.drawText(district, x + 8f * S + rank.measureText(rankText) + 5f * S, baseline, name)
                x += width + 6f * S
            }
        }

        // 아래: 앱 이름 / 범례 (top 440)
        val brand = paint(bold, 11f, colors.shareAccent.toArgb())
        canvas.drawText("어디서돈썼지도", left, 440f * S - brand.fontMetrics.ascent, brand)
        val legend = paint(medium, 10f, colors.textSecondary.toArgb()).apply { textAlign = Paint.Align.RIGHT }
        canvas.drawText("진할수록 많이 쓴 동네", (22f + 226f) * S, 440f * S - brand.fontMetrics.ascent, legend)
        return bitmap
    }

    private fun draw(canvas: Canvas, layout: StaticLayout, x: Float, y: Float) {
        canvas.save()
        canvas.translate(x, y)
        layout.draw(canvas)
        canvas.restore()
    }

    private fun font(context: Context, id: Int): Typeface =
        runCatching { ResourcesCompat.getFont(context, id) }.getOrNull() ?: Typeface.DEFAULT_BOLD

    private fun paint(typeface: Typeface, sizeDp: Float, color: Int) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        this.typeface = typeface
        textSize = sizeDp * S
        this.color = color
    }

    /** 줄 높이 1.3 (시안). */
    private fun layout(text: String, paint: TextPaint, width: Int): StaticLayout {
        val spacing = paint.textSize * 1.3f - paint.fontMetrics.let { it.descent - it.ascent }
        return StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(spacing.coerceAtLeast(0f), 1f)
            .setIncludePad(false)
            .build()
    }
}

/** 카드에 들어가는 것. 만드는 규칙은 [ShareCardRules.content]. */
data class ShareCardContent(
    /** "2026년 10월의 나는" */
    val caption: String,
    /** ["성수동", "카페 순례자"] 또는 ["카페 순례자"] */
    val titleLines: List<String>,
    /** 서울 구별 색칠 단계 ([SeoulDistrictMap.levels]). */
    val levels: Map<String, Int>,
    /** 합계 1~3위 구 이름. */
    val topDistricts: List<String>,
)
