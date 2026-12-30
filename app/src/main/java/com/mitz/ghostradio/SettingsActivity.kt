package com.mitz.ghostradio

import android.app.Activity
import android.os.Bundle
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Toast

/** Chaves, modelos, limites do dia e o teu perfil. */
class SettingsActivity : Activity() {
    private lateinit var prefs: Prefs
    private lateinit var t: GTheme

    private lateinit var gKey: EditText
    private lateinit var gModel: EditText
    private lateinit var gLimit: EditText
    private lateinit var qKey: EditText
    private lateinit var qModel: EditText
    private lateinit var qLimit: EditText
    private lateinit var qMax: EditText
    private lateinit var userName: EditText
    private lateinit var profile: EditText
    private lateinit var style: EditText
    private lateinit var appTheme: Chips
    private lateinit var quietA: EditText
    private lateinit var quietB: EditText
    private lateinit var wallLabel: android.widget.TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        t = Themes.get(prefs.appTheme)
        styleBars(t)

        val scroll = ScrollView(this).apply { background = BgDrawable(t, resources.displayMetrics.density) }
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(40))
        }
        scroll.addView(col)

        fun title(s: String) = col.addView(tv(t, t.fmt(s), size = t.textSize * 1.3f, color = t.text, bold = true))
        fun label(s: String, help: String? = null) {
            col.addView(tv(t, t.fmt(s), size = (t.textSize * 0.85f).coerceIn(10f, 15f), color = t.accent, bold = true)
                .apply { setPadding(0, dp(16), 0, dp(4)) })
            if (help != null) col.addView(tv(t, help, size = t.labelSize.coerceAtLeast(10f), color = t.sub)
                .apply { setPadding(0, 0, 0, dp(6)) })
        }

        title("Ajustes")
        col.addView(tv(t, "Hoje: Gemini ${prefs.used(Engines.GEMINI)}/${prefs.geminiLimit} · " +
            "Groq ${prefs.used(Engines.GROQ)}/${prefs.groqLimit} mensagens. Zera às ${Prefs.resetTimeLocal()}.",
            size = t.labelSize.coerceAtLeast(11f), color = t.sub).apply { setPadding(0, dp(6), 0, 0) })

        label("Chave do Gemini", "Pega no Google AI Studio › Get API key. Fica só neste celular.")
        gKey = field(t, "AIza...", prefs.geminiKey, secret = true); col.addView(gKey)
        label("Modelo do Gemini")
        gModel = field(t, "gemini-4-hydrogen", prefs.geminiModel); col.addView(gModel)
        label("Limite diário do Gemini", "Quantas mensagens por dia o teu plano grátis deixa (vê no AI Studio › Rate limit).")
        gLimit = field(t, "100", prefs.geminiLimit.toString(), numeric = true); col.addView(gLimit)

        label("Chave do Groq", "Pega em console.groq.com › API Keys.")
        qKey = field(t, "gsk_...", prefs.groqKey, secret = true); col.addView(qKey)
        label("Modelo do Groq")
        qModel = field(t, "qwen/qwen3.8-27b", prefs.groqModel); col.addView(qModel)
        label("Limite diário do Groq")
        qLimit = field(t, "300", prefs.groqLimit.toString(), numeric = true); col.addView(qLimit)
        label("Tamanho máximo da resposta no Groq", "Em tokens. O Qwen grátis só deixa 1000 por minuto, então 600 é seguro.")
        qMax = field(t, "600", prefs.groqMaxTokens.toString(), numeric = true); col.addView(qMax)

        label("Teu nome", "Como as personagens te chamam.")
        userName = field(t, "Você", prefs.userName); col.addView(userName)
        label("Meu perfil", "Quem tu é. Vai pra todas as personagens.")
        profile = field(t, "Sobre mim...", prefs.profile, lines = 5); col.addView(profile)
        label("Tamanho das respostas")
        style = field(t, "curtas, no máximo 3 ou 4 frases por fala", prefs.replyStyle); col.addView(style)

        label("Tema do app", "A lista de contatos e os ajustes. Cada conversa tem o tema da personagem.")
        appTheme = Chips(this, t, Themes.all.map { it.id to it.name }, prefs.appTheme)
        (0 until appTheme.view.childCount).forEach {
            (appTheme.view.getChildAt(it).layoutParams as LinearLayout.LayoutParams).apply { width = -2; weight = 0f }
        }
        col.addView(HorizontalScrollView(this).apply { addView(appTheme.view); isHorizontalScrollBarEnabled = false })

        label("Papel de parede do app", "Vale pra lista e pras conversas sem papel de parede próprio.")
        wallLabel = tv(t, "", size = t.labelSize.coerceAtLeast(11f), color = t.sub)
        val wallRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        wallRow.addView(button(t, "Escolher") {
            startActivityForResult(android.content.Intent(android.content.Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(android.content.Intent.CATEGORY_OPENABLE); type = "image/*"
            }, 9)
        }, LinearLayout.LayoutParams(0, dp(48), 1f))
        wallRow.addView(button(t, "Padrão do tema") { prefs.wallpaper = ""; updateWall() },
            LinearLayout.LayoutParams(0, dp(48), 1f).apply { marginStart = dp(8) })
        col.addView(wallRow)
        col.addView(wallLabel.apply { setPadding(0, dp(6), 0, 0) })
        updateWall()

        label("Horário de silêncio", "Nada de mensagem espontânea entre essas horas (0 a 23).")
        val qRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        quietA = field(t, "23", prefs.quietStart.toString(), numeric = true)
        quietB = field(t, "8", prefs.quietEnd.toString(), numeric = true)
        qRow.addView(quietA, LinearLayout.LayoutParams(0, -2, 1f))
        qRow.addView(tv(t, "até", color = t.text).apply { setPadding(dp(12), dp(12), dp(12), 0) })
        qRow.addView(quietB, LinearLayout.LayoutParams(0, -2, 1f))
        col.addView(qRow)

        label("Humor das personagens", "O app calcula stress, saudade, felicidade etc. pelo histórico (o ⚠️ na conversa). Ligado, a personagem age de acordo.")
        val moodChips = Chips(this, t, listOf("1" to "Influencia", "0" to "Só mostrar"), if (prefs.moodAffects) "1" else "0") {
            prefs.moodAffects = it == "1"
        }
        col.addView(moodChips.view)

        label("Segundo plano", "A Samsung costuma \"colocar pra dormir\" apps em segundo plano. Libera aqui pra elas conseguirem te mandar mensagem.")
        col.addView(button(t, "Liberar bateria") {
            try {
                startActivity(android.content.Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    android.net.Uri.parse("package:$packageName")))
            } catch (_: Exception) {
                startActivity(android.content.Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            }
        }, LinearLayout.LayoutParams(-1, dp(48)))
        col.addView(button(t, "Testar mensagem espontânea agora") {
            save()
            Toast.makeText(this, "Chamando uma personagem...", Toast.LENGTH_SHORT).show()
            Thread {
                val r = Proactive.run(applicationContext, force = true)
                runOnUiThread { Toast.makeText(this, r, Toast.LENGTH_LONG).show() }
            }.start()
        }, LinearLayout.LayoutParams(-1, dp(48)).apply { topMargin = dp(8) })

        col.addView(button(t, "SALVAR") { save(); finish() },
            LinearLayout.LayoutParams(-1, dp(52)).apply { topMargin = dp(26) })

        setContentView(scroll)
    }

    private fun save() {
        prefs.geminiKey = gKey.text.toString()
        prefs.geminiModel = gModel.text.toString()
        prefs.geminiLimit = gLimit.text.toString().toIntOrNull()?.coerceAtLeast(1) ?: prefs.geminiLimit
        prefs.groqKey = qKey.text.toString()
        prefs.groqModel = qModel.text.toString()
        prefs.groqLimit = qLimit.text.toString().toIntOrNull()?.coerceAtLeast(1) ?: prefs.groqLimit
        prefs.groqMaxTokens = qMax.text.toString().toIntOrNull()?.coerceIn(100, 8000) ?: prefs.groqMaxTokens
        prefs.userName = userName.text.toString().ifBlank { "Você" }
        prefs.profile = profile.text.toString().trim()
        prefs.replyStyle = style.text.toString().ifBlank { "curtas, no máximo 3 ou 4 frases por fala" }
        prefs.appTheme = appTheme.value
        quietA.text.toString().toIntOrNull()?.let { prefs.quietStart = it }
        quietB.text.toString().toIntOrNull()?.let { prefs.quietEnd = it }
        Toast.makeText(this, "Salvo", Toast.LENGTH_SHORT).show()
    }

    private fun updateWall() {
        wallLabel.text = if (prefs.wallpaper.isBlank()) "Usando o fundo do tema" else "Papel de parede próprio ✓"
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: android.content.Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 9 && resultCode == RESULT_OK) {
            val uri = data?.data ?: return
            val path = Avatars.import(this, uri, "wallapp", max = 1600, folder = "walls")
            if (path == null) Toast.makeText(this, "Não deu pra abrir essa imagem", Toast.LENGTH_SHORT).show()
            else { prefs.wallpaper = path; updateWall() }
        }
    }

    override fun onBackPressed() {
        save()
        @Suppress("DEPRECATION")
        super.onBackPressed()
    }
}
