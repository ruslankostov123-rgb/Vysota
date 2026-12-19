package com.ruslan.vysota

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface

/**
 * Рисует цифры как на старых электронных часах (семисегментный ЖК-дисплей):
 * яркие сегменты плюс еле заметные "призрачные" восьмёрки под ними.
 */
object Lcd {
    // Биты сегментов: a b c d e f g
    private const val A = 1; private const val B = 2; private const val C = 4
    private const val D = 8; private const val E = 16; private const val F = 32; private const val G = 64
    private const val ALL = A or B or C or D or E or F or G

    private fun mask(ch: Char): Int = when (ch) {
        '0' -> A or B or C or D or E or F
        '1' -> B or C
        '2' -> A or B or D or E or G
        '3' -> A or B or C or D or G
        '4' -> B or C or F or G
        '5' -> A or C or D or F or G
        '6' -> A or C or D or E or F or G
        '7' -> A or B or C
        '8' -> ALL
        '9' -> A or B or C or D or F or G
        '-' -> G
        else -> 0
    }

    private fun hSeg(p: Path, x1: Float, x2: Float, y: Float, t: Float) {
        val h = t / 2
        p.moveTo(x1, y); p.lineTo(x1 + h, y - h); p.lineTo(x2 - h, y - h)
        p.lineTo(x2, y); p.lineTo(x2 - h, y + h); p.lineTo(x1 + h, y + h); p.close()
    }

    private fun vSeg(p: Path, x: Float, y1: Float, y2: Float, t: Float) {
        val h = t / 2
        p.moveTo(x, y1); p.lineTo(x + h, y1 + h); p.lineTo(x + h, y2 - h)
        p.lineTo(x, y2); p.lineTo(x - h, y2 - h); p.lineTo(x - h, y1 + h); p.close()
    }

    private fun digitPath(m: Int, x: Float, y: Float, h: Float): Path {
        val w = h * 0.56f
        val t = h * 0.13f
        val gap = h * 0.022f
        val l = x + t / 2; val r = x + w - t / 2
        val top = y + t / 2; val mid = y + h / 2; val bot = y + h - t / 2
        val p = Path()
        if (m and A != 0) hSeg(p, l + gap, r - gap, top, t)
        if (m and G != 0) hSeg(p, l + gap, r - gap, mid, t)
        if (m and D != 0) hSeg(p, l + gap, r - gap, bot, t)
        if (m and F != 0) vSeg(p, l, top + gap, mid - gap, t)
        if (m and B != 0) vSeg(p, r, top + gap, mid - gap, t)
        if (m and E != 0) vSeg(p, l, mid + gap, bot - gap, t)
        if (m and C != 0) vSeg(p, r, mid + gap, bot - gap, t)
        return p
    }

    /** Строка из segment-цифр. Возвращает ширину. */
    private fun drawSeg(cv: Canvas, text: String, x: Float, y: Float, h: Float, on: Paint, ghost: Paint): Float {
        val adv = h * 0.74f
        cv.save()
        cv.translate(0f, y + h)
        cv.skew(-0.09f, 0f) // лёгкий наклон, как на часах
        cv.translate(0f, -(y + h))
        text.forEachIndexed { i, ch ->
            val cx = x + i * adv
            cv.drawPath(digitPath(ALL, cx, y, h), ghost)
            val m = mask(ch)
            if (m != 0) cv.drawPath(digitPath(m, cx, y, h), on)
        }
        cv.restore()
        return text.length * adv
    }

    /**
     * altitude — метры (null = нет данных), pressure — гПа (null = нет барометра).
     * onBlack = true для экрана приложения, false для виджета (прозрачный фон).
     */
    fun render(altitude: Double?, pressure: Double?, onBlack: Boolean): Bitmap {
        val w = 520; val hgt = 230
        val bmp = Bitmap.createBitmap(w, hgt, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bmp)
        if (onBlack) cv.drawColor(Color.BLACK)

        val on = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        val ghost = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(34, 255, 255, 255) }
        val unit = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)
        }

        // Высота: 4 знакоместа, от -999 до 9999 м
        val altText = altitude?.let {
            val v = Math.round(it).toInt().coerceIn(-999, 9999)
            v.toString().padStart(4, ' ')
        } ?: "----"
        val x0 = 20f
        val altW = drawSeg(cv, altText, x0, 12f, 120f, on, ghost)
        unit.textSize = 52f
        cv.drawText("m", x0 + altW + 6f, 130f, unit)

        // Давление (гПа), под высотой, выровнено по правому краю цифр
        if (pressure != null) {
            val pText = Math.round(pressure).toInt().coerceIn(0, 9999).toString().padStart(4, ' ')
            val ph = 50f
            val pw = 4 * ph * 0.74f
            drawSeg(cv, pText, x0 + altW - pw, 162f, ph, on, ghost)
            unit.textSize = 30f
            cv.drawText("hPa", x0 + altW + 6f, 210f, unit)
        }
        return bmp
    }
}
