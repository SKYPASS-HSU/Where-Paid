package com.wherepaid.app.feature.report.share

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.TextPaint
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.res.ResourcesCompat
import com.wherepaid.app.core.designsystem.R
import com.wherepaid.app.core.designsystem.theme.TitleCardColors
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** 칭호 카드 시안 8종. 공유 화면에서 좌우로 넘겨 고른다. */
enum class TitleCardStyle(val label: String) {
    SUNSET("노을"),
    STAMP("이달의 스탬프"),
    NEON("네온 나이트"),
    GIANT("거대 타이포"),
    PIN_STICKER("핀 스티커"),
    SOFT("소프트 글래스"),
    RECEIPT("영수증"),
    MINIMAL("미니멀"),
}

/**
 * S-09 칭호 카드. 인스타그램 스토리 크기 1080×1920(9:16)으로 그린다.
 * 화면의 미리보기도 이 비트맵을 그대로 보여 준다. 공유되는 것과 보이는 것이 같다.
 *
 * 아래 좌표와 글자 크기는 모두 시안 단위(카드 270×480)다. 캔버스를 4배로 키워 그린다.
 * 바뀌는 자리는 년월, 동네, 칭호뿐이고 앱 이름은 항상 칭호 아래에 있다.
 * 칭호·동네는 길이에 따라 글자 크기를 줄여 한 줄에 맞춘다 ([fit]).
 */
object StoryCardBitmap {
    const val WIDTH_PX = 1080
    const val HEIGHT_PX = 1920
    private const val W = 270f
    private const val H = 480f
    private const val S = WIDTH_PX / W
    private const val BRAND = "어디서돈썼지도"

    fun render(context: Context, content: ShareCardContent, style: TitleCardStyle): Bitmap {
        val bitmap = Bitmap.createBitmap(WIDTH_PX, HEIGHT_PX, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.scale(S, S)
        val f = Fonts(context)
        when (style) {
            TitleCardStyle.SUNSET -> sunset(canvas, f, content)
            TitleCardStyle.STAMP -> stamp(canvas, f, content)
            TitleCardStyle.NEON -> neon(canvas, f, content)
            TitleCardStyle.GIANT -> giant(canvas, f, content)
            TitleCardStyle.PIN_STICKER -> pinSticker(canvas, f, content)
            TitleCardStyle.SOFT -> soft(canvas, f, content)
            TitleCardStyle.RECEIPT -> receipt(canvas, f, content)
            TitleCardStyle.MINIMAL -> minimal(canvas, f, content)
        }
        return bitmap
    }

    // 1 · 노을
    private fun sunset(c: Canvas, f: Fonts, content: ShareCardContent) {
        val k = TitleCardColors.Sunset
        val white = TitleCardColors.white
        c.drawRect(0f, 0f, W, H, Paint().apply {
            shader = LinearGradient(0f, 0f, 0f, H, intArrayOf(k.top.argb, k.middle.argb, k.bottom.argb), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
        })
        glow(c, 50f, 30f, 230f, k.glow.copy(alpha = 0.55f))
        c.drawCircle(135f, 133f, 82f, stroke(white.copy(alpha = 0.22f), 0.8f))
        c.drawCircle(135f, 133f, 52f, stroke(white.copy(alpha = 0.25f), 0.8f))
        c.drawCircle(135f, 152f, 30f, fill(white.copy(alpha = 0.12f)))
        c.drawCircle(70f, 107f, 6f, fill(white.copy(alpha = 0.85f)))
        c.drawCircle(205f, 212f, 8f, fill(white.copy(alpha = 0.75f)))
        pin(c, 135f, 128f, 17f, fill(white))
        c.drawCircle(135f, 128f, 6f, fill(k.pinDot))

        val x = 22f
        val width = W - 2 * x
        val lines = content.titleLines.map { it to fit(f.bold, it, 26f, width, white) }.sameSize()
        val caption = paint(f.medium, 9f, white.copy(alpha = 0.85f))
        val top = 410f - blockHeight(lines)
        text(c, content.caption, x, top - 6f - lineHeight(caption), caption)
        var y = top
        lines.forEachIndexed { i, (s, p) ->
            if (i == lines.lastIndex) {
                // 칭호 줄 아래쪽 반에 옅은 형광펜
                val h = p.textSize
                c.drawRect(x - 2f, y + h * 0.55f, x + p.measureText(s) + 2f, y + h * 1.12f, fill(white.copy(alpha = 0.22f)))
            }
            y = text(c, s, x, y, p)
        }
        pin(c, 25f, 445f, 2.6f, fill(white))
        c.drawText(BRAND, 31f, 448f, paint(f.bold, 7f, white))
    }

    // 2 · 이달의 스탬프
    private fun stamp(c: Canvas, f: Fonts, content: ShareCardContent) {
        val k = TitleCardColors.Stamp
        c.drawColor(k.paper.argb)
        dotGrid(c, 8f, 0.45f, k.line.copy(alpha = 0.35f))
        c.drawRect(8f, 8f, W - 8f, H - 8f, stroke(k.line, 0.6f))
        val header = paint(f.semibold, 6f, k.subText).apply { letterSpacing = 0.15f }
        c.drawText("MY TITLE PASS", 20f, 30f, header)
        c.drawText(content.yearMonth, 250f, 30f, header.right())

        // 도장: 살짝 기울여 찍힌 느낌
        val cx = 135f
        val cy = 145f
        val ink = k.ink.copy(alpha = 0.9f)
        c.save()
        c.rotate(-8f, cx, cy)
        c.drawCircle(cx, cy, 80f, stroke(ink, 2.2f))
        c.drawCircle(cx, cy, 60f, stroke(ink, 1f))
        val ringText = paint(f.bold, 8f, ink).apply { letterSpacing = 0.12f }
        val ring = Path().apply { addArc(RectF(cx - 70f, cy - 70f, cx + 70f, cy + 70f), 180f, 359.9f) }
        val phrase = "WHERE DID I PAY · ${content.yearMonth} · MY TITLE · "
        val circumference = (2 * Math.PI * 70).toFloat()
        val repeated = StringBuilder()
        while (ringText.measureText(repeated.toString() + phrase) <= circumference * 0.98f) repeated.append(phrase)
        c.drawTextOnPath(if (repeated.isEmpty()) phrase else repeated.toString(), ring, 0f, 3f, ringText)
        listOf(-10f, 0f, 10f).forEach { c.drawCircle(cx + it, cy - 27f, 1.3f, fill(ink)) }
        c.drawText("${content.month}월", cx, cy + 12f, paint(f.bold, 30f, ink).center())
        c.restore()

        val x = 20f
        val lines = content.titleLines.map { it to fit(f.bold, it, 26f, W - 2 * x, k.text) }.sameSize()
        val caption = paint(f.medium, 8f, k.subText)
        val top = 412f - blockHeight(lines)
        text(c, content.caption, x, top - 6f - lineHeight(caption), caption)
        lines.fold(top) { y, (s, p) -> text(c, s, x, y, p) }
        c.drawLine(20f, 428f, 250f, 428f, stroke(k.text.copy(alpha = 0.7f), 0.7f))
        c.drawText(BRAND, 20f, 444f, paint(f.semibold, 6.5f, k.text))
        c.drawText("STAMPED", 250f, 444f, paint(f.bold, 6.5f, k.ink).apply { letterSpacing = 0.1f }.right())
    }

    // 3 · 네온 나이트
    private fun neon(c: Canvas, f: Fonts, content: ShareCardContent) {
        val k = TitleCardColors.Neon
        c.drawColor(k.background.argb)
        glow(c, 215f, 30f, 230f, k.glow.copy(alpha = 0.9f))
        glow(c, 135f, 152f, 120f, k.core.copy(alpha = 0.16f))
        listOf(28f, 52f, 80f, 108f).forEach { c.drawCircle(135f, 152f, it, stroke(k.ring.copy(alpha = 0.08f), 0.6f)) }
        c.drawCircle(95f, 120f, 1.2f, fill(k.coreLight.copy(alpha = 0.8f)))
        c.drawCircle(182f, 130f, 1.6f, fill(k.core))
        c.drawCircle(160f, 202f, 1f, fill(k.ring.copy(alpha = 0.5f)))
        c.drawCircle(62f, 176f, 1f, fill(k.ring.copy(alpha = 0.4f)))
        glow(c, 135f, 152f, 16f, k.core)
        c.drawCircle(135f, 152f, 4.5f, fill(k.core))
        c.drawCircle(135f, 152f, 2f, fill(k.coreLight))

        val x = 22f
        val width = W - 2 * x
        val lines = content.titleLines.map { it to fit(f.bold, it, 28f, width, k.textStart) }.sameSize()
        lines.firstOrNull()?.second?.let { size ->
            val gradient = LinearGradient(x, 0f, x + width, 0f, k.textStart.argb, k.textEnd.argb, Shader.TileMode.CLAMP)
            lines.forEachIndexed { i, (_, p) ->
                if (i < lines.lastIndex) {
                    // 동네: 속이 빈 네온 글자
                    p.style = Paint.Style.STROKE
                    p.strokeWidth = size.textSize * 0.035f
                    p.strokeJoin = Paint.Join.ROUND
                }
                p.shader = gradient
            }
        }
        val caption = paint(f.medium, 8f, k.subText)
        val top = 412f - blockHeight(lines)
        text(c, content.caption, x, top - 6f - lineHeight(caption), caption)
        lines.fold(top) { y, (s, p) -> text(c, s, x, y, p) }
        c.drawLine(22f, 443.5f, 34f, 443.5f, stroke(k.textStart, 0.8f))
        c.drawText(BRAND, 39f, 446f, paint(f.semibold, 6.5f, k.subText))
    }

    // 4 · 거대 타이포
    private fun giant(c: Canvas, f: Fonts, content: ShareCardContent) {
        val k = TitleCardColors.Giant
        val white = TitleCardColors.white
        c.drawColor(k.background.argb)
        c.drawText("${content.month}", 282f, 140f, paint(f.bold, 150f, white.copy(alpha = 0.13f)).right())
        c.drawCircle(30f, 330f, 95f, stroke(white.copy(alpha = 0.1f), 0.8f))
        c.drawText(content.caption, 18f, 34f, paint(f.semibold, 7.5f, white.copy(alpha = 0.9f)))

        // 동네가 있으면 동네를 크게, 없으면 칭호를 크게
        val x = 18f
        val width = W - 2 * x
        val big = content.neighborhood ?: content.title
        val bigPaint = fit(f.bold, big, 56f, width, white)
        var y = text(c, big, x, 66f, bigPaint)
        if (content.neighborhood != null) {
            text(c, content.title, x, y + 4f, fit(f.bold, content.title, 32f, width, k.title))
        }

        c.drawRect(0f, 418f, W, H, fill(k.bar))
        c.drawText(BRAND, 18f, 452f, paint(f.bold, 7f, white))
        c.drawText(content.yearMonth, 252f, 452f, paint(f.bold, 7f, k.barAccent).right())
    }

    // 5 · 핀 스티커
    private fun pinSticker(c: Canvas, f: Fonts, content: ShareCardContent) {
        val k = TitleCardColors.PinSticker
        val white = TitleCardColors.white
        c.drawColor(k.background.argb)
        dotGrid(c, 10f, 0.6f, k.dot.copy(alpha = 0.6f))

        pin(c, 82f, 118f, 40f, fill(k.pin))
        pin(c, 82f, 118f, 40f, stroke(k.outline, 2.6f))
        c.drawCircle(82f, 118f, 13f, fill(white))
        c.drawCircle(82f, 118f, 13f, stroke(k.outline, 2.2f))

        val burst = starPath(209f, 70f, 34f, 26f, 12)
        c.drawPath(burst, fill(k.burst))
        c.drawPath(burst, stroke(k.outline, 2f))
        c.save()
        c.rotate(-14f, 209f, 70f)
        c.drawText("${content.month}월", 209f, 74.5f, paint(f.bold, 13f, k.outline).apply { textSkewX = -0.2f }.center())
        c.restore()
        sparkle(c, 113f, 95f, 6f, fill(k.outline))
        sparkle(c, 22f, 180f, 4f, fill(k.outline))

        val x = 22f
        val pill = paint(f.medium, 8f, k.outline)
        stickerPill(c, content.caption, x, 262f, pill, k.outline)
        val lines = content.titleLines.map { it to fit(f.bold, it, 34f, W - 2 * x - 4f, k.outline) }.sameSize()
        var y = 284f
        lines.forEach { (s, p) ->
            val outline = TextPaint(p).apply {
                color = white.argb
                style = Paint.Style.STROKE
                strokeWidth = p.textSize * 0.16f
                strokeJoin = Paint.Join.ROUND
            }
            text(c, s, x + 1.2f, y + 1.6f, TextPaint(p).apply { color = k.outline.argb })
            text(c, s, x, y, outline)
            y = text(c, s, x, y, p)
        }
        val tag = paint(f.medium, 6.5f, k.outline)
        val tagTop = maxOf(400f, y + 12f).coerceAtMost(418f)
        val next = stickerPill(c, "#${content.month}월의나", x, tagTop, tag, k.outline)
        stickerPill(c, "#소비칭호", next + 5f, tagTop, tag, k.outline)
        c.drawText(BRAND, 22f, 448f, paint(f.bold, 7f, k.outline))
    }

    // 6 · 소프트 글래스
    private fun soft(c: Canvas, f: Fonts, content: ShareCardContent) {
        val k = TitleCardColors.Soft
        c.drawRect(0f, 0f, W, H, Paint().apply {
            shader = LinearGradient(0f, 0f, 0f, H, intArrayOf(k.top.argb, k.middle.argb, k.bottom.argb), floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP)
        })
        glow(c, 40f, 470f, 170f, k.mint.copy(alpha = 0.9f))
        orb(c, 210f, 87f, 24f, k.peachOrb)
        c.drawCircle(40f, 108f, 6f, fill(k.lavenderOrb))
        orb(c, 61f, 381f, 10f, k.mintOrb)

        val card = RectF(20f, 148f, 250f, 352f)
        c.drawRoundRect(RectF(card.left, card.top + 6f, card.right, card.bottom + 6f), 18f, 18f, fill(k.lavenderOrb.copy(alpha = 0.35f)).apply {
            maskFilter = BlurMaskFilter(10f, BlurMaskFilter.Blur.NORMAL)
        })
        c.drawRoundRect(card, 18f, 18f, fill(k.glass.copy(alpha = 0.6f)))
        c.drawRoundRect(card, 18f, 18f, stroke(k.glass.copy(alpha = 0.9f), 1f))
        pin(c, 40f, 177f, 6.5f, fill(k.pin))
        c.drawCircle(40f, 177f, 2.4f, fill(TitleCardColors.white))
        c.drawText(content.yearMonth, 236f, 180f, paint(f.medium, 6.5f, k.subText).apply { letterSpacing = 0.1f }.right())

        val x = 34f
        val caption = paint(f.medium, 7.5f, k.subText)
        var y = text(c, content.caption, x, 200f, caption) + 6f
        val lines = content.titleLines.map { it to fit(f.bold, it, 24f, card.width() - 28f, k.text) }.sameSize()
        lines.forEach { (s, p) -> y = text(c, s, x, y, p) }
        c.drawLine(x, 318f, card.right - 14f, 318f, stroke(k.text.copy(alpha = 0.15f), 0.6f))
        c.drawText(BRAND, x, 334f, paint(f.semibold, 6.5f, k.text))
    }

    // 7 · 영수증
    private fun receipt(c: Canvas, f: Fonts, content: ShareCardContent) {
        val k = TitleCardColors.Receipt
        c.drawColor(k.background.argb)
        val left = 32f
        val right = 238f
        val inL = 44f
        val inR = 226f

        // 내용 높이를 먼저 재서 종이 길이를 정한다.
        val lines = content.titleLines.map { it to fit(f.bold, it, 22f, inR - inL, k.text) }.sameSize()
        val caption = paint(f.medium, 6.5f, k.subText)
        val titleTop = 116f + lineHeight(caption) + 4f
        val dash2 = titleTop + blockHeight(lines) + 10f
        val barcodeTop = dash2 + 22f
        val brandY = barcodeTop + 26f + 14f
        val paperBottom = brandY + 22f

        c.save()
        c.rotate(-2.5f, 135f, 190f)
        val paper = receiptPath(left, 36f, right, paperBottom)
        c.save()
        c.translate(2f, 4f)
        c.drawPath(paper, fill(k.shadow.copy(alpha = 0.35f)).apply { maskFilter = BlurMaskFilter(6f, BlurMaskFilter.Blur.NORMAL) })
        c.restore()
        c.drawPath(paper, fill(k.paper))

        c.drawText("MONTHLY TITLE", 135f, 62f, paint(f.semibold, 7f, k.text).apply { letterSpacing = 0.25f }.center())
        val row = paint(f.medium, 6.5f, k.subText)
        c.drawText("기간", inL, 84f, row)
        c.drawText(content.yearMonth, inR, 84f, row.right())
        c.drawText("분류", inL, 96f, row.apply { textAlign = Paint.Align.LEFT })
        c.drawText("소비 칭호", inR, 96f, row.right())
        val dash = stroke(k.subText.copy(alpha = 0.7f), 0.5f).apply { pathEffect = DashPathEffect(floatArrayOf(2f, 1.5f), 0f) }
        c.drawLine(inL, 106f, inR, 106f, dash)
        text(c, content.caption, inL, 116f, caption)
        lines.fold(titleTop) { y, (s, p) -> text(c, s, inL, y, p) }
        c.drawLine(inL, dash2, inR, dash2, dash)
        c.drawText("TOTAL", inL, dash2 + 14f, paint(f.bold, 6.5f, k.text))
        c.drawText("비밀이에요", inR, dash2 + 14f, paint(f.medium, 6.5f, k.text).right())
        barcode(c, inL, barcodeTop, inR, 26f, content.title.hashCode(), fill(k.text))
        c.drawText(BRAND, 135f, brandY, paint(f.bold, 6.5f, k.text).center())
        c.drawText("THANK YOU", 135f, brandY + 8f, paint(f.medium, 5f, k.subText).apply { letterSpacing = 0.3f }.center())
        c.restore()
    }

    // 8 · 미니멀
    private fun minimal(c: Canvas, f: Fonts, content: ShareCardContent) {
        val k = TitleCardColors.Minimal
        c.drawColor(k.background.argb)
        c.drawLine(24f, 24f, 24f, 456f, stroke(k.line.copy(alpha = 0.85f), 0.5f))
        c.drawText("${content.year}", 30f, 36f, paint(f.medium, 6.5f, k.text).apply { letterSpacing = 0.2f })
        c.drawCircle(240f, 34f, 3f, fill(k.accent))
        c.drawText("${content.month}", 30f, 125f, paint(f.regular, 86f, k.text))
        c.drawLine(24f, 165f, 246f, 165f, stroke(k.line, 0.6f))

        val x = 30f
        val lines = content.titleLines.map { it to fit(f.bold, it, 26f, 210f, k.text) }.sameSize()
        val caption = paint(f.medium, 7.5f, k.subText)
        val top = 410f - blockHeight(lines)
        text(c, content.caption, x, top - 6f - lineHeight(caption), caption)
        lines.fold(top) { y, (s, p) -> text(c, s, x, y, p) }
        c.drawText(BRAND, x, 444f, paint(f.semibold, 6f, k.text))
        c.drawText("MY TITLE", 246f, 444f, paint(f.bold, 6f, k.accent).apply { letterSpacing = 0.15f }.right())
    }

    // ---- 그리기 도구 (모두 시안 단위) ----

    private class Fonts(context: Context) {
        val regular = font(context, R.font.pretendard_regular)
        val medium = font(context, R.font.pretendard_medium)
        val semibold = font(context, R.font.pretendard_semibold)
        val bold = font(context, R.font.pretendard_bold)

        private fun font(context: Context, id: Int): Typeface =
            runCatching { ResourcesCompat.getFont(context, id) }.getOrNull() ?: Typeface.DEFAULT_BOLD
    }

    private val Color.argb: Int get() = toArgb()

    private fun paint(typeface: Typeface, size: Float, color: Color) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        this.typeface = typeface
        textSize = size
        this.color = color.argb
        isLinearText = true
        isSubpixelText = true
    }

    /** [maxSize]에서 시작해 [width] 안에 한 줄로 들어가게 줄인다. 최소 크기에서도 넘치면 가로로 좁힌다. */
    private fun fit(typeface: Typeface, text: String, maxSize: Float, width: Float, color: Color, minSize: Float = 12f): TextPaint {
        val p = paint(typeface, 100f, color)
        val measured = p.measureText(text)
        p.textSize = if (measured <= 0f) maxSize else (width * 100f / measured).coerceIn(minSize, maxSize)
        val now = p.measureText(text)
        if (now > width) p.textScaleX = width / now
        return p
    }

    /** 동네와 칭호를 같은 크기로 맞출 때: 둘 중 작은 쪽으로. */
    private fun List<Pair<String, TextPaint>>.sameSize(): List<Pair<String, TextPaint>> {
        val size = minOfOrNull { it.second.textSize } ?: return this
        return map { (s, p) -> s to TextPaint(p).apply { textSize = size } }
    }

    private fun lineHeight(p: Paint) = p.textSize * 1.22f

    private fun blockHeight(lines: List<Pair<String, TextPaint>>) = lines.sumOf { lineHeight(it.second).toDouble() }.toFloat()

    /** [top]에서 한 줄 그리고 다음 줄의 top을 돌려준다. */
    private fun text(c: Canvas, s: String, x: Float, top: Float, p: Paint): Float {
        c.drawText(s, x, top + p.textSize * 0.93f, p)
        return top + lineHeight(p)
    }

    private fun TextPaint.right() = apply { textAlign = Paint.Align.RIGHT }
    private fun TextPaint.center() = apply { textAlign = Paint.Align.CENTER }

    private fun fill(color: Color) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color.argb }

    private fun stroke(color: Color, width: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color.argb
        style = Paint.Style.STROKE
        strokeWidth = width
        strokeJoin = Paint.Join.ROUND
    }

    private fun glow(c: Canvas, cx: Float, cy: Float, r: Float, color: Color) {
        c.drawCircle(cx, cy, r, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(cx, cy, r, color.argb, color.copy(alpha = 0f).argb, Shader.TileMode.CLAMP)
        })
    }

    /** 빛 받은 구슬: 왼쪽 위가 밝다. */
    private fun orb(c: Canvas, cx: Float, cy: Float, r: Float, color: Color) {
        c.drawCircle(cx, cy, r, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(cx - r * 0.35f, cy - r * 0.35f, r * 1.3f, TitleCardColors.white.argb, color.argb, Shader.TileMode.CLAMP)
        })
    }

    private fun dotGrid(c: Canvas, step: Float, r: Float, color: Color) {
        val p = fill(color)
        var y = step / 2
        while (y < H) {
            var x = step / 2
            while (x < W) {
                c.drawCircle(x, y, r, p)
                x += step
            }
            y += step
        }
    }

    /** 지도 핀: 원([cx],[cy],[r]) 아래로 뾰족한 끝. */
    private fun pin(c: Canvas, cx: Float, cy: Float, r: Float, paint: Paint) {
        val path = Path().apply {
            moveTo(cx, cy + r * 2.1f)
            lineTo(cx - r * 0.87f, cy + r * 0.5f)
            arcTo(RectF(cx - r, cy - r, cx + r, cy + r), 150f, 240f)
            close()
        }
        c.drawPath(path, paint)
    }

    private fun starPath(cx: Float, cy: Float, outer: Float, inner: Float, points: Int) = Path().apply {
        for (i in 0 until points * 2) {
            val r = if (i % 2 == 0) outer else inner
            val a = Math.PI * i / points - Math.PI / 2
            val x = cx + (r * cos(a)).toFloat()
            val y = cy + (r * sin(a)).toFloat()
            if (i == 0) moveTo(x, y) else lineTo(x, y)
        }
        close()
    }

    /** 네 갈래 반짝이. */
    private fun sparkle(c: Canvas, cx: Float, cy: Float, r: Float, paint: Paint) {
        val t = r * 0.22f
        c.drawPath(Path().apply {
            moveTo(cx, cy - r)
            quadTo(cx + t, cy - t, cx + r, cy)
            quadTo(cx + t, cy + t, cx, cy + r)
            quadTo(cx - t, cy + t, cx - r, cy)
            quadTo(cx - t, cy - t, cx, cy - r)
            close()
        }, paint)
    }

    /** 흰 바탕에 검은 테두리 알약. 오른쪽 끝 x를 돌려준다. */
    private fun stickerPill(c: Canvas, s: String, x: Float, top: Float, p: TextPaint, outline: Color): Float {
        val h = p.textSize + 6f
        val w = p.measureText(s) + 12f
        val rect = RectF(x, top, x + w, top + h)
        c.drawRoundRect(rect, h / 2, h / 2, fill(TitleCardColors.white))
        c.drawRoundRect(rect, h / 2, h / 2, stroke(outline, 1.2f))
        c.drawText(s, x + 6f, top + 3f + p.textSize * 0.9f, p)
        return rect.right
    }

    /** 아래가 톱니 모양인 영수증 종이. */
    private fun receiptPath(left: Float, top: Float, right: Float, bottom: Float) = Path().apply {
        moveTo(left, top)
        lineTo(right, top)
        lineTo(right, bottom)
        val tooth = 6f
        var x = right
        var down = false
        while (x > left) {
            x = (x - tooth / 2).coerceAtLeast(left)
            lineTo(x, if (down) bottom else bottom - 4f)
            down = !down
        }
        lineTo(left, top)
        close()
    }

    /** 장식용 바코드. 같은 칭호면 같은 무늬. */
    private fun barcode(c: Canvas, left: Float, top: Float, right: Float, height: Float, seed: Int, paint: Paint) {
        var state = seed.toLong() and 0xFFFFFFFFL
        fun next(): Int {
            state = (state * 1_103_515_245L + 12_345L) and 0x7FFFFFFFL
            return (state shr 16).toInt()
        }
        var x = left
        while (x < right) {
            val bar = 0.5f + (next() % 4) * 0.45f
            c.drawRect(x, top, min(x + bar, right), top + height, paint)
            x += bar + 0.6f + (next() % 3) * 0.5f
        }
    }
}
