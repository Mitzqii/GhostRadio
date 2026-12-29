package com.mitz.ghostradio

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.view.View
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

fun Context.dp(v: Int): Int = (v * resources.displayMetrics.density).roundToInt()
fun Context.dpf(v: Float): Float = v * resources.displayMetrics.density

/** Caixa com borda, cantos redondos ou cortados, barra lateral e sombra deslocada. */
class BoxDrawable(
    private val fill: Int,
    private val stroke: Int = 0,
    private val strokeW: Float = 0f,
    private val radius: Float = 0f,
    private val cutTopLeft: Float = 0f,
    private val cutBottomRight: Float = 0f,
    private val barLeft: Float = 0f,
    private val barRight: Float = 0f,
    private val barColor: Int = 0,
    private val shadow: Float = 0f,
    private val shadowColor: Int = 0,
    private val gloss: Boolean = false,
) : Drawable() {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)

    private fun shape(r: RectF): Path {
        val path = Path()
        if (cutTopLeft > 0f || cutBottomRight > 0f) {
            path.moveTo(r.left + cutTopLeft, r.top)
            path.lineTo(r.right, r.top)
            path.lineTo(r.right, r.bottom - cutBottomRight)
            path.lineTo(r.right - cutBottomRight, r.bottom)
            path.lineTo(r.left, r.bottom)
            path.lineTo(r.left, r.top + cutTopLeft)
            path.close()
        } else {
            path.addRoundRect(r, radius, radius, Path.Direction.CW)
        }
        return path
    }

    override fun draw(c: Canvas) {
        val b = RectF(bounds)
        b.right -= shadow; b.bottom -= shadow
        if (shadow > 0f) {
            p.style = Paint.Style.FILL; p.color = shadowColor
            val s = RectF(b); s.offset(shadow, shadow)
            c.drawPath(shape(s), p)
        }
        p.style = Paint.Style.FILL; p.color = fill
        val path = shape(b)
        c.drawPath(path, p)
        if (gloss) {
            // Brilho de vidro na metade de cima (o "lustre" do Frutiger Aero).
            c.save(); c.clipPath(path)
            p.shader = LinearGradient(0f, b.top, 0f, b.top + b.height() * 0.55f,
                0xB3FFFFFF.toInt(), 0x14FFFFFF, Shader.TileMode.CLAMP)
            val inset = minOf(b.width(), b.height()) * 0.06f
            c.drawRoundRect(RectF(b.left + inset, b.top + inset * 0.6f, b.right - inset, b.top + b.height() * 0.52f),
                radius, radius, p)
            p.shader = null
            c.restore()
        }
        if (barLeft > 0f || barRight > 0f) {
            c.save(); c.clipPath(path)
            p.color = barColor
            if (barLeft > 0f) c.drawRect(b.left, b.top, b.left + barLeft, b.bottom, p)
            if (barRight > 0f) c.drawRect(b.right - barRight, b.top, b.right, b.bottom, p)
            c.restore()
        }
        if (strokeW > 0f && stroke != 0) {
            p.style = Paint.Style.STROKE; p.strokeWidth = strokeW; p.color = stroke
            val i = RectF(b); i.inset(strokeW / 2, strokeW / 2)
            c.drawPath(shape(i), p)
        }
    }

    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(cf: ColorFilter?) {}
    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}

/** Relevo estilo Windows 98 / botão de pedra: claro em cima à esquerda, escuro embaixo à direita. */
class BevelDrawable(
    private val fill: Int,
    private val light: Int,
    private val dark: Int,
    private val w: Float,
    private val inset: Boolean = false,
) : Drawable() {
    private val p = Paint()
    override fun draw(c: Canvas) {
        val b = bounds
        p.color = fill; c.drawRect(b, p)
        val tl = if (inset) dark else light
        val br = if (inset) light else dark
        p.color = tl
        c.drawRect(b.left.toFloat(), b.top.toFloat(), b.right.toFloat(), b.top + w, p)
        c.drawRect(b.left.toFloat(), b.top.toFloat(), b.left + w, b.bottom.toFloat(), p)
        p.color = br
        c.drawRect(b.left.toFloat(), b.bottom - w, b.right.toFloat(), b.bottom.toFloat(), p)
        c.drawRect(b.right - w, b.top.toFloat(), b.right.toFloat(), b.bottom.toFloat(), p)
    }
    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(cf: ColorFilter?) {}
    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.OPAQUE
}

/** Fundo da tela: listras, scanlines, xadrez de terra, céu do Frutiger... */
class BgDrawable(private val t: GTheme, private val density: Float) : Drawable() {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun draw(c: Canvas) {
        val b = bounds
        val w = b.width().toFloat(); val h = b.height().toFloat()
        p.shader = null; p.color = t.bg; c.drawRect(b, p)
        when (t.bgStyle) {
            BgStyle.PLAIN, BgStyle.DESKTOP -> {}
            BgStyle.STRIPES -> {
                p.color = t.bg2
                var y = 0f; val step = 28f * density
                while (y < h) { c.drawRect(0f, y, w, y + density, p); y += step }
            }
            BgStyle.SCANLINES -> {
                p.color = t.bg2
                var y = 0f; val step = 3f * density
                while (y < h) { c.drawRect(0f, y, w, y + density, p); y += step }
            }
            BgStyle.CHECKER -> {
                p.color = t.bg2
                val s = 12f * density
                var yy = 0; var y = 0f
                while (y < h) {
                    var x = if (yy % 2 == 0) 0f else s
                    while (x < w) { c.drawRect(x, y, x + s, y + s, p); x += 2 * s }
                    y += s; yy++
                }
                // faixa de grama no topo
                p.color = 0xFF5A9A2E.toInt(); c.drawRect(0f, 0f, w, 6 * density, p)
            }
            BgStyle.SPARKLE -> {
                p.shader = LinearGradient(0f, 0f, 0f, h, t.bg, t.bg2, Shader.TileMode.CLAMP)
                c.drawRect(0f, 0f, w, h, p); p.shader = null
                val rnd = java.util.Random(7)
                for (i in 0 until 26) {
                    val x = rnd.nextFloat() * w; val y = rnd.nextFloat() * h
                    val s = (8 + rnd.nextInt(12)) * density
                    p.color = if (i % 3 == 0) 0x55FFFFFF else 0x33FF5FAF
                    if (i % 2 == 0) heart(c, x, y, s, p) else star(c, x, y, s * 0.6f, p)
                }
            }
            BgStyle.SAKURA -> {
                p.shader = LinearGradient(0f, 0f, 0f, h, t.bg, t.bg2, Shader.TileMode.CLAMP)
                c.drawRect(0f, 0f, w, h, p); p.shader = null
                val rnd = java.util.Random(11)
                for (i in 0 until 30) {
                    val x = rnd.nextFloat() * w; val y = rnd.nextFloat() * h
                    val s = (6 + rnd.nextInt(8)) * density
                    p.color = if (i % 2 == 0) 0x66F48FB1 else 0x44FFFFFF
                    c.save(); c.rotate(rnd.nextFloat() * 180f, x, y)
                    c.drawOval(x - s, y - s * 0.55f, x + s, y + s * 0.55f, p)
                    c.restore()
                }
            }
            BgStyle.MESSENGER -> {
                p.shader = LinearGradient(0f, 0f, 0f, h,
                    intArrayOf(0xFFD7E8FA.toInt(), 0xFFF2F7FD.toInt(), 0xFFE3EEF9.toInt()), null, Shader.TileMode.CLAMP)
                c.drawRect(0f, 0f, w, h, p); p.shader = null
            }
            BgStyle.AQUA -> {
                // céu, sol com brilho, água com raios de luz e muitas bolhas
                val sea = h * 0.38f
                p.shader = LinearGradient(0f, 0f, 0f, sea, 0xFF3FA9F5.toInt(), 0xFFBFE8FF.toInt(), Shader.TileMode.CLAMP)
                c.drawRect(0f, 0f, w, sea, p)
                p.shader = android.graphics.RadialGradient(w * 0.82f, h * 0.08f, w * 0.45f,
                    intArrayOf(0xCCFFFFFF.toInt(), 0x33FFF9C4, 0x00FFFFFF), null, Shader.TileMode.CLAMP)
                c.drawRect(0f, 0f, w, sea, p)
                p.shader = LinearGradient(0f, sea, 0f, h, intArrayOf(0xFF4FD1E8.toInt(), 0xFF1593C9.toInt(), 0xFF0A5E8F.toInt()),
                    null, Shader.TileMode.CLAMP)
                c.drawRect(0f, sea, w, h, p)
                p.shader = null
                p.color = 0x22FFFFFF
                for (i in 0 until 5) {
                    val x = w * (0.1f + i * 0.2f)
                    val path = android.graphics.Path()
                    path.moveTo(x, sea); path.lineTo(x + w * 0.06f, sea); path.lineTo(x + w * 0.16f, h); path.lineTo(x + w * 0.04f, h); path.close()
                    c.drawPath(path, p)
                }
                p.color = 0xCCFFFFFF.toInt(); p.strokeWidth = 2 * density
                var x = 0f; val wave = 10 * density
                while (x < w) { c.drawLine(x, sea + (if ((x / wave).toInt() % 2 == 0) 0f else 2 * density), x + wave, sea, p); x += wave }
                val rnd = java.util.Random(3)
                for (i in 0 until 22) {
                    val bx = rnd.nextFloat() * w; val by = sea + rnd.nextFloat() * (h - sea)
                    val r = (4 + rnd.nextInt(18)) * density
                    p.shader = android.graphics.RadialGradient(bx - r * 0.35f, by - r * 0.35f, r * 1.2f,
                        intArrayOf(0xCCFFFFFF.toInt(), 0x22FFFFFF, 0x55FFFFFF), floatArrayOf(0f, 0.7f, 1f), Shader.TileMode.CLAMP)
                    c.drawCircle(bx, by, r, p)
                }
                p.shader = null
            }
            BgStyle.SUNSET -> {
                // céu roxo, sol listrado e chão de grade neon
                p.shader = LinearGradient(0f, 0f, 0f, h * 0.62f,
                    intArrayOf(0xFF1A0B2E.toInt(), 0xFF4A1060.toInt(), 0xFFB0306A.toInt()), null, Shader.TileMode.CLAMP)
                c.drawRect(0f, 0f, w, h * 0.62f, p)
                p.shader = LinearGradient(0f, h * 0.38f, 0f, h * 0.62f,
                    0xFFFFD36A.toInt(), 0xFFFF3D8B.toInt(), Shader.TileMode.CLAMP)
                val r = w * 0.28f; val cy = h * 0.62f
                c.save(); c.clipRect(0f, 0f, w, cy)
                c.drawCircle(w / 2, cy, r, p)
                p.shader = null; p.color = 0xFF4A1060.toInt()
                var sy = cy - r * 0.45f; var gap = 3f * density
                while (sy < cy) { c.drawRect(0f, sy, w, sy + gap, p); sy += gap * 3.2f; gap += density * 0.6f }
                c.restore()
                p.color = 0xFF12051F.toInt(); c.drawRect(0f, cy, w, h, p)
                p.color = 0xFFFF4FD8.toInt(); p.strokeWidth = density
                var gy = cy; var step = 6f * density
                while (gy < h) { c.drawLine(0f, gy, w, gy, p); gy += step; step *= 1.25f }
                var i = -12
                while (i <= 12) { c.drawLine(w / 2 + i * w * 0.04f, cy, w / 2 + i * w * 0.35f, h, p); i++ }
            }
            BgStyle.VAPOR -> {
                p.shader = LinearGradient(0f, 0f, 0f, h,
                    intArrayOf(0xFFFF9FD8.toInt(), 0xFFB8A9FF.toInt(), 0xFF8FF3F0.toInt()), null, Shader.TileMode.CLAMP)
                c.drawRect(0f, 0f, w, h, p); p.shader = null
                p.color = 0x55FFFFFF; p.strokeWidth = density
                val s = 32f * density
                var x = 0f; while (x < w) { c.drawLine(x, h * 0.55f, x, h, p); x += s }
                var y = h * 0.55f; while (y < h) { c.drawLine(0f, y, w, y, p); y += s }
            }
            BgStyle.PAPER -> {
                p.color = t.bg2; p.strokeWidth = density
                var y = 40f * density; val step = 30f * density
                while (y < h) { c.drawLine(0f, y, w, y, p); y += step }
                p.color = 0x99E05A5A.toInt(); c.drawRect(28f * density, 0f, 30f * density, h, p)
            }
            BgStyle.REBEL -> {
                p.color = t.bg2
                val s = 46f * density
                var x = -h
                while (x < w) {
                    val path = android.graphics.Path()
                    path.moveTo(x, h); path.lineTo(x + h, 0f); path.lineTo(x + h + s * 0.5f, 0f); path.lineTo(x + s * 0.5f, h); path.close()
                    c.drawPath(path, p); x += s * 1.6f
                }
            }
            BgStyle.SKY -> {
                p.shader = LinearGradient(0f, 0f, 0f, h * 0.8f,
                    intArrayOf(0xFF5FB8EC.toInt(), 0xFFB8E4FA.toInt(), 0xFFE9F8FF.toInt()),
                    floatArrayOf(0f, 0.65f, 1f), Shader.TileMode.CLAMP)
                c.drawRect(0f, 0f, w, h * 0.8f, p)
                p.shader = LinearGradient(0f, h * 0.8f, 0f, h,
                    0xFF8FD16A.toInt(), 0xFF4FA83A.toInt(), Shader.TileMode.CLAMP)
                c.drawRect(0f, h * 0.8f, w, h, p)
                p.shader = null
                // bolhas
                p.color = 0x66FFFFFF
                c.drawCircle(w * 0.78f, h * 0.62f, 34 * density, p)
                c.drawCircle(w * 0.14f, h * 0.55f, 20 * density, p)
                c.drawCircle(w * 0.48f, h * 0.7f, 13 * density, p)
            }
        }
    }
    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(cf: ColorFilter?) {}
    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.OPAQUE
}

/** Medidor do "sinal" (a cota do dia) no estilo de cada tema. */
class MeterView(ctx: Context, private val t: GTheme) : View(ctx) {
    var level = 1f
        set(v) { field = v.coerceIn(0f, 1f); invalidate() }
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val d = ctx.resources.displayMetrics.density

    init {
        p.typeface = t.typeface(ctx)
        contentDescription = "Sinal"
    }

    override fun onMeasure(wSpec: Int, hSpec: Int) {
        val w = when (t.meter) {
            MeterStyle.BARS -> 30; MeterStyle.PIXELS -> 64; MeterStyle.TEXT -> 120; else -> 80
        }
        setMeasuredDimension((w * d).toInt(), (22 * d).toInt())
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        val pct = (level * 100).roundToInt()
        contentDescription = "Sinal $pct%"
        when (t.meter) {
            MeterStyle.BARS -> {
                val on = (level * 4).let { if (it > 0f && it < 1f) 1 else it.roundToInt() }
                val bw = 5 * d; val gap = 3 * d
                for (i in 0 until 4) {
                    p.color = if (i < on) t.meterOn else t.meterOff
                    val bh = (8 + i * 4) * d
                    val x = i * (bw + gap)
                    c.drawRect(x, h - bh, x + bw, h, p)
                }
            }
            MeterStyle.BAR -> {
                val top = h * 0.3f; val bot = h * 0.7f
                p.color = t.meterOff; c.drawRect(0f, top, w, bot, p)
                p.color = t.meterOn; c.drawRect(0f, top, w * level, bot, p)
            }
            MeterStyle.SEGMENTS -> {
                p.color = t.meterOff; c.drawRect(0f, h * 0.2f, w, h * 0.8f, p)
                val segs = 8; val sw = (w - 2 * d) / segs
                p.color = t.meterOn
                for (i in 0 until (level * segs).roundToInt()) {
                    c.drawRect(d + i * sw + d, h * 0.2f + 2 * d, d + (i + 1) * sw, h * 0.8f - 2 * d, p)
                }
            }
            MeterStyle.HEARTS -> {
                val n = 5; val s = 12 * d; val gap = 3 * d
                for (i in 0 until n) {
                    p.color = if (i < (level * n).roundToInt()) t.meterOn else t.meterOff
                    heart(c, i * (s + gap) + s / 2, h / 2, s, p)
                }
            }
            MeterStyle.PIXELS -> {
                val n = 5; val s = 10 * d; val gap = 2 * d
                for (i in 0 until n) {
                    p.color = if (i < (level * n).roundToInt()) t.meterOn else t.meterOff
                    val x = i * (s + gap)
                    c.drawRect(x, (h - s) / 2, x + s, (h + s) / 2, p)
                }
            }
            MeterStyle.TEXT -> {
                val filled = (level * 8).roundToInt()
                val s = "[" + "█".repeat(filled) + "░".repeat(8 - filled) + "] " + "$pct%"
                p.color = t.meterOn
                p.textSize = 13 * d
                p.textAlign = Paint.Align.RIGHT
                c.drawText(s, w, h * 0.72f, p)
            }
        }
    }
}

/** Avatar: foto (se tiver) ou inicial, recortado no formato do tema. */
class AvatarView(ctx: Context, private val shape: AvatarShape, private val sizeDp: Int) : View(ctx) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private var bmp: Bitmap? = null
    private var letter = "?"
    private var color = 0xFFFF2A6D.toInt()
    var typeface: Typeface = Typeface.DEFAULT_BOLD

    fun set(name: String, color: Int, bitmap: Bitmap?) {
        letter = name.trim().take(1).uppercase().ifBlank { "?" }
        this.color = color; bmp = bitmap
        contentDescription = name
        invalidate()
    }

    override fun onMeasure(w: Int, h: Int) {
        val s = (sizeDp * resources.displayMetrics.density).toInt()
        setMeasuredDimension(s, s)
    }

    private fun path(w: Float, h: Float): Path {
        val path = Path()
        when (shape) {
            AvatarShape.CIRCLE -> path.addCircle(w / 2, h / 2, min(w, h) / 2, Path.Direction.CW)
            AvatarShape.SQUARE -> path.addRect(0f, 0f, w, h, Path.Direction.CW)
            AvatarShape.HEX -> {
                val r = min(w, h) / 2; val cx = w / 2; val cy = h / 2
                for (i in 0 until 6) {
                    val a = Math.toRadians((60.0 * i))
                    val x = cx + r * cos(a).toFloat(); val y = cy + r * sin(a).toFloat()
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                path.close()
            }
        }
        return path
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        val path = path(w, h)
        val b = bmp
        if (b != null) {
            val shader = BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
            val scale = maxOf(w / b.width, h / b.height)
            val m = Matrix(); m.setScale(scale, scale)
            m.postTranslate((w - b.width * scale) / 2, (h - b.height * scale) / 2)
            shader.setLocalMatrix(m)
            p.shader = shader; c.drawPath(path, p); p.shader = null
        } else {
            p.color = color; c.drawPath(path, p)
            p.color = 0xFFFFFFFF.toInt()
            p.typeface = typeface
            p.textSize = h * 0.45f
            p.textAlign = Paint.Align.CENTER
            val bounds = Rect(); p.getTextBounds(letter, 0, letter.length, bounds)
            c.drawText(letter, w / 2, h / 2 + bounds.height() / 2f, p)
        }
    }
}

/** Papel de parede recortado pra preencher a tela, com um véu da cor do tema pra manter o texto legível. */
class WallDrawable(private val bmp: Bitmap, private val tint: Int) : Drawable() {
    private val p = Paint(Paint.FILTER_BITMAP_FLAG)
    override fun draw(c: Canvas) {
        val b = bounds
        val scale = maxOf(b.width().toFloat() / bmp.width, b.height().toFloat() / bmp.height)
        val w = bmp.width * scale; val h = bmp.height * scale
        val left = b.left + (b.width() - w) / 2; val top = b.top + (b.height() - h) / 2
        c.save(); c.clipRect(b)
        c.drawBitmap(bmp, null, RectF(left, top, left + w, top + h), p)
        c.restore()
        p.color = (tint and 0x00FFFFFF) or 0x73000000
        c.drawRect(b, p)
    }
    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(cf: ColorFilter?) {}
    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.OPAQUE
}

/** Coraçãozinho centrado em (cx, cy), com largura s. */
fun heart(c: Canvas, cx: Float, cy: Float, s: Float, p: Paint) {
    val path = Path()
    val top = cy - s * 0.3f
    path.moveTo(cx, cy + s * 0.45f)
    path.cubicTo(cx - s * 0.7f, cy, cx - s * 0.55f, top - s * 0.35f, cx, top)
    path.cubicTo(cx + s * 0.55f, top - s * 0.35f, cx + s * 0.7f, cy, cx, cy + s * 0.45f)
    path.close()
    c.drawPath(path, p)
}

/** Estrelinha de 4 pontas (brilho). */
fun star(c: Canvas, cx: Float, cy: Float, r: Float, p: Paint) {
    val path = Path()
    path.moveTo(cx, cy - r); path.quadTo(cx, cy, cx + r, cy); path.quadTo(cx, cy, cx, cy + r)
    path.quadTo(cx, cy, cx - r, cy); path.quadTo(cx, cy, cx, cy - r); path.close()
    c.drawPath(path, p)
}
