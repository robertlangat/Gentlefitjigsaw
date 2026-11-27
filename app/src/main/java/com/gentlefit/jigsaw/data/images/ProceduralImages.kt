package com.gentlefit.jigsaw.data.images

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

/**
 * Draws the sample catalog's `gen://style/seed` pictures on the device. These
 * are original, deterministic illustrations (CC0) so the remote-catalog code
 * path can be exercised without a server or any third-party images.
 */
object ProceduralImages {
    fun isProcedural(url: String) = url.startsWith("gen://")

    fun render(url: String, size: Int): Bitmap {
        val parts = url.removePrefix("gen://").split('/')
        val style = parts.getOrNull(0) ?: "spectrum"
        val seed = parts.getOrNull(1)?.toLongOrNull() ?: 1L
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val s = size.toFloat()
        val rnd = Random(seed)
        when (style) {
            "bloom" -> bloom(c, s, rnd)
            "hills" -> hills(c, s, rnd)
            "fishes" -> fishes(c, s, rnd)
            "mosaic" -> mosaic(c, s, rnd)
            "arches" -> arches(c, s, rnd)
            "confetti" -> confetti(c, s, rnd)
            else -> spectrum(c, s, rnd)
        }
        return bmp
    }

    private fun paint(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }

    private fun hsv(h: Float, sat: Float, v: Float) = Color.HSVToColor(floatArrayOf(((h % 360f) + 360f) % 360f, sat, v))

    private fun vertical(c: Canvas, s: Float, top: Int, bottom: Int) {
        val p = Paint().apply { shader = LinearGradient(0f, 0f, 0f, s, top, bottom, Shader.TileMode.CLAMP) }
        c.drawRect(0f, 0f, s, s, p)
    }

    private fun bloom(c: Canvas, s: Float, r: Random) {
        val hue = r.nextFloat() * 360f
        vertical(c, s, hsv(hue + 90, 0.25f, 0.92f), hsv(hue + 120, 0.45f, 0.55f))
        repeat(26) {
            val cx = r.nextFloat() * s
            val cy = r.nextFloat() * s
            val rad = s * (0.04f + r.nextFloat() * 0.09f)
            val petals = listOf(5, 6, 8)[r.nextInt(3)]
            val col = hsv(hue + r.nextFloat() * 80f - 40f, 0.55f + r.nextFloat() * 0.3f, 0.95f)
            val pp = paint(col)
            val rot = r.nextFloat() * 6f
            for (k in 0 until petals) {
                val a = rot + 2 * PI.toFloat() * k / petals
                c.save()
                c.rotate(Math.toDegrees(a.toDouble()).toFloat(), cx, cy)
                c.drawOval(cx, cy - rad * 0.28f, cx + rad, cy + rad * 0.28f, pp)
                c.restore()
            }
            c.drawCircle(cx, cy, rad * 0.25f, paint(hsv(45f, 0.8f, 0.95f)))
        }
    }

    private fun hills(c: Canvas, s: Float, r: Random) {
        val hue = r.nextFloat() * 360f
        vertical(c, s, hsv(hue, 0.35f, 0.98f), hsv(hue + 30, 0.15f, 1f))
        c.drawCircle(s * (0.2f + r.nextFloat() * 0.6f), s * 0.25f, s * 0.08f, paint(hsv(hue + 40, 0.2f, 1f)))
        for (layer in 0 until 5) {
            val path = Path()
            val base = s * (0.4f + layer * 0.12f)
            path.moveTo(0f, s)
            var x = 0f
            while (x <= s + 40f) {
                path.lineTo(x, base - r.nextFloat() * s * 0.1f)
                x += s * (0.04f + r.nextFloat() * 0.06f)
            }
            path.lineTo(s, s)
            path.close()
            c.drawPath(path, paint(hsv(hue + 180 + layer * 8, 0.3f + layer * 0.08f, 0.8f - layer * 0.13f)))
        }
    }

    private fun fishes(c: Canvas, s: Float, r: Random) {
        val p = Paint().apply {
            shader = RadialGradient(s * 0.4f, s * 0.4f, s * 0.8f, Color.rgb(60, 130, 150), Color.rgb(15, 45, 70), Shader.TileMode.CLAMP)
        }
        c.drawRect(0f, 0f, s, s, p)
        repeat(18) {
            val x = r.nextFloat() * s
            val y = r.nextFloat() * s
            val len = s * (0.08f + r.nextFloat() * 0.1f)
            val col = listOf(Color.rgb(245, 130, 50), Color.rgb(250, 245, 235), Color.rgb(230, 70, 50), Color.rgb(250, 200, 60))[r.nextInt(4)]
            c.save()
            c.rotate(r.nextFloat() * 360f, x, y)
            val fp = paint(col)
            c.drawOval(x - len / 2, y - len * 0.18f, x + len / 2, y + len * 0.18f, fp)
            val tail = Path().apply {
                moveTo(x - len * 0.45f, y)
                lineTo(x - len * 0.8f, y - len * 0.2f)
                lineTo(x - len * 0.8f, y + len * 0.2f)
                close()
            }
            c.drawPath(tail, fp)
            c.drawCircle(x + len * 0.3f, y - len * 0.04f, len * 0.03f, paint(Color.BLACK))
            c.restore()
        }
    }

    private fun mosaic(c: Canvas, s: Float, r: Random) {
        val hue = r.nextFloat() * 360f
        c.drawColor(Color.rgb(244, 238, 226))
        val n = 10 + r.nextInt(8)
        val t = s / n
        val cx = s * r.nextFloat()
        val cy = s * r.nextFloat()
        for (gy in 0 until n) for (gx in 0 until n) {
            val x = gx * t
            val y = gy * t
            val ring = (hypot(x - cx, y - cy) / (t * 1.4f)).toInt()
            val col = hsv(hue + ring * 37f, 0.55f, 0.85f)
            val m = t * 0.08f
            if ((gx + gy + ring) % 3 == 0) {
                c.drawCircle(x + t / 2, y + t / 2, t / 2 - m, paint(col))
            } else {
                c.drawRect(x + m, y + m, x + t - m, y + t - m, paint(col))
            }
        }
    }

    private fun arches(c: Canvas, s: Float, r: Random) {
        val hue = r.nextFloat() * 360f
        vertical(c, s, hsv(hue, 0.3f, 0.98f), hsv(hue + 40, 0.2f, 0.85f))
        val stone = hsv(30f, 0.25f, 0.7f)
        val count = 3 + r.nextInt(3)
        val span = s / count
        val top = s * (0.3f + r.nextFloat() * 0.15f)
        c.drawRect(0f, top, s, s * 0.72f, paint(stone))
        for (k in 0 until count) {
            val x0 = k * span
            c.drawOval(x0 + span * 0.15f, top + s * 0.1f, x0 + span * 0.85f, s * 0.95f, paint(hsv(hue, 0.3f, 0.95f)))
        }
        c.drawRect(0f, s * 0.72f, s, s, paint(hsv(205f, 0.45f, 0.6f)))
        val wave = paint(hsv(205f, 0.2f, 0.85f)).apply { strokeWidth = s * 0.004f }
        repeat(60) {
            val y = s * 0.74f + r.nextFloat() * s * 0.25f
            val x = r.nextFloat() * s
            c.drawLine(x, y, x + s * 0.05f + r.nextFloat() * s * 0.08f, y, wave)
        }
    }

    private fun spectrum(c: Canvas, s: Float, r: Random) {
        val hue = r.nextFloat() * 360f
        val bands = 40
        val w = s / bands
        for (i in 0 until bands) {
            val p = Paint().apply {
                shader = LinearGradient(0f, 0f, 0f, s, hsv(hue + i * 9f, 0.75f, 1f), hsv(hue + i * 9f + 60, 0.6f, 0.75f), Shader.TileMode.CLAMP)
            }
            c.drawRect(i * w, 0f, (i + 1) * w + 1f, s, p)
        }
        val wp = paint(Color.argb(60, 255, 255, 255))
        repeat(12) { c.drawCircle(r.nextFloat() * s, r.nextFloat() * s, s * (0.03f + r.nextFloat() * 0.12f), wp) }
    }

    private fun confetti(c: Canvas, s: Float, r: Random) {
        c.drawColor(Color.rgb(250, 246, 238))
        val hue = r.nextFloat() * 360f
        repeat(1400) {
            val x = r.nextFloat() * s
            val y = r.nextFloat() * s
            val d = s * (0.006f + r.nextFloat() * 0.014f)
            val p = paint(hsv(hue + r.nextInt(6) * 60f, 0.6f, 0.9f))
            if (r.nextBoolean()) c.drawCircle(x, y, d, p)
            else {
                val a = r.nextFloat() * PI.toFloat()
                c.drawLine(x, y, x + cos(a) * d * 2.5f, y + sin(a) * d * 2.5f, p.apply { strokeWidth = d })
            }
        }
    }
}
