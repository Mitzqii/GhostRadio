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
        Toast.makeText(this, "Salvo", Toast.LENGTH_SHORT).show()
    }

    override fun onBackPressed() {
        save()
        @Suppress("DEPRECATION")
        super.onBackPressed()
    }
}
