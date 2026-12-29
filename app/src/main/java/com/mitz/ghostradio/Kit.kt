package com.mitz.ghostradio

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.net.Uri
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import java.io.File
import java.io.FileOutputStream

/** Pecinhas de interface montadas no código (sem XML), sempre com a "roupa" do tema. */

fun Context.tv(t: GTheme, text: String, size: Float = t.textSize, color: Int = t.text, bold: Boolean = false): TextView =
    TextView(this).apply {
        this.text = text
        setTextSize(TypedValue.COMPLEX_UNIT_SP, size)
        setTextColor(color)
        typeface = if (bold) android.graphics.Typeface.create(t.typeface(context), android.graphics.Typeface.BOLD)
        else t.typeface(context)
        includeFontPadding = true
    }

fun Context.panelBg(t: GTheme): Drawable = when {
    t.panelBevel -> BevelDrawable(t.panel, Color.WHITE, 0xFF404040.toInt(), dpf(2f))
    else -> BoxDrawable(t.panel, radius = dpf(t.panelRadius.toFloat()),
        stroke = if (t.id == Themes.AERO || t.gloss) Color.WHITE else 0,
        strokeW = if (t.id == Themes.AERO || t.gloss) dpf(1.5f) else 0f, gloss = t.gloss && t.panelRadius > 0)
}

fun Context.inputBg(t: GTheme): Drawable = if (t.inputInset)
    BevelDrawable(t.inputFill, Color.WHITE, 0xFF808080.toInt(), dpf(2f), inset = true)
else BoxDrawable(t.inputFill, t.inputStroke, dpf(t.inputStrokeW.toFloat()), dpf(t.inputRadius.toFloat()))

fun Context.buttonBg(t: GTheme): Drawable = when {
    t.sendBevel && t.id == Themes.CRAFT -> BevelDrawable(t.sendFill, 0xFFB0B0B0.toInt(), 0xFF3F3F3F.toInt(), dpf(3f))
    t.sendBevel -> BevelDrawable(t.sendFill, Color.WHITE, 0xFF404040.toInt(), dpf(2f))
    else -> BoxDrawable(t.sendFill, t.sendStroke, if (t.sendStroke != Color.TRANSPARENT) dpf(3f) else 0f,
        dpf(t.sendRadius.toFloat()), cutTopLeft = if (t.id == Themes.CYBER) dpf(10f) else 0f, gloss = t.gloss)
}

fun Context.button(t: GTheme, label: String, onClick: () -> Unit): TextView =
    tv(t, label, size = (t.textSize * 0.95f).coerceAtMost(18f), color = t.sendText, bold = t.id != Themes.FALLOUT).apply {
        background = buttonBg(t)
        gravity = Gravity.CENTER
        minHeight = dp(48); minWidth = dp(48)
        setPadding(dp(14), dp(8), dp(14), dp(8))
        isClickable = true; isFocusable = true
        setOnClickListener { onClick() }
    }

fun Context.field(t: GTheme, hint: String, value: String, lines: Int = 1, numeric: Boolean = false, secret: Boolean = false): EditText =
    EditText(this).apply {
        setText(value)
        this.hint = hint
        setTextColor(t.inputText); setHintTextColor(t.inputHint)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, (t.textSize * 0.9f).coerceIn(10f, 16f))
        typeface = t.typeface(context)
        background = inputBg(t)
        setPadding(dp(12), dp(10), dp(12), dp(10))
        inputType = when {
            numeric -> InputType.TYPE_CLASS_NUMBER
            secret -> InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            lines > 1 -> InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            else -> InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        }
        if (lines > 1) { minLines = lines; gravity = Gravity.TOP or Gravity.START; isSingleLine = false }
        else isSingleLine = true
        contentDescription = hint
    }

/** Fileira de opções tipo "chip": uma selecionada por vez. */
class Chips(
    private val ctx: Context, private val t: GTheme, private val options: List<Pair<String, String>>,
    selected: String, private val onPick: (String) -> Unit = {},
) {
    var value = selected; private set
    val view: LinearLayout = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
    private val items = ArrayList<TextView>()

    init {
        options.forEach { (id, label) ->
            val chip = ctx.tv(t, label, size = (t.textSize * 0.8f).coerceIn(9f, 15f)).apply {
                gravity = Gravity.CENTER
                minHeight = ctx.dp(44)
                setPadding(ctx.dp(12), ctx.dp(6), ctx.dp(12), ctx.dp(6))
                isClickable = true
                setOnClickListener { pick(id) }
            }
            items.add(chip)
            view.addView(chip, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = ctx.dp(6)
            })
        }
        paint()
    }

    fun pick(id: String) { value = id; paint(); onPick(id) }

    private fun paint() {
        options.forEachIndexed { i, (id, _) ->
            val on = id == value
            items[i].background = BoxDrawable(if (on) t.sendFill else t.inputFill, t.inputStroke, ctx.dpf(1f),
                ctx.dpf(t.inputRadius.coerceAtMost(12).toFloat()))
            items[i].setTextColor(if (on) t.sendText else t.inputText)
            items[i].isSelected = on
            items[i].contentDescription = (if (on) "selecionado: " else "") + items[i].text
        }
    }
}

fun Activity.styleBars(t: GTheme) {
    window.statusBarColor = if (Color.alpha(t.panel) == 255) t.panel else t.bg
    window.navigationBarColor = t.bg
    val light = Color.luminance(window.statusBarColor) > 0.5f
    var flags = window.decorView.systemUiVisibility
    flags = if (light) flags or View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR else flags and View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR.inv()
    window.decorView.systemUiVisibility = flags
}

/** Fotos dos contatos: copiadas e reduzidas pra dentro do app. */
object Avatars {
    private val cache = HashMap<String, Bitmap?>()

    fun load(path: String): Bitmap? {
        if (path.isBlank()) return null
        return cache.getOrPut(path) {
            val f = File(path)
            if (f.exists()) BitmapFactory.decodeFile(path) else null
        }
    }

    /** Copia uma imagem escolhida pra dentro do app, reduzida. png=true mantém transparência (figurinhas). */
    fun import(ctx: Context, uri: Uri, key: String, max: Int = 512, folder: String = "avatars", png: Boolean = false): String? = try {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
        var sample = 1
        while (opts.outWidth / sample > max * 2 || opts.outHeight / sample > max * 2) sample *= 2
        var bmp = ctx.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        }
        if (bmp != null && (bmp.width > max || bmp.height > max)) {
            val sc = max.toFloat() / maxOf(bmp.width, bmp.height)
            bmp = Bitmap.createScaledBitmap(bmp, (bmp.width * sc).toInt().coerceAtLeast(1), (bmp.height * sc).toInt().coerceAtLeast(1), true)
        }
        if (bmp == null) null else {
            val dir = File(ctx.filesDir, folder).apply { mkdirs() }
            val f = File(dir, "$key-${System.currentTimeMillis()}." + if (png) "png" else "jpg")
            FileOutputStream(f).use {
                if (png) bmp.compress(Bitmap.CompressFormat.PNG, 100, it)
                else bmp.compress(Bitmap.CompressFormat.JPEG, 88, it)
            }
            cache.remove(f.absolutePath)
            f.absolutePath
        }
    } catch (_: Exception) { null }

    /** Fundo da tela: papel de parede (se tiver) ou o desenho do tema. */
    fun background(ctx: Context, t: GTheme, path: String): android.graphics.drawable.Drawable {
        val b = load(path) ?: return BgDrawable(t, ctx.resources.displayMetrics.density)
        return WallDrawable(b, t.bg)
    }
}
