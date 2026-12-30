package com.mitz.ghostradio

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.text.TextUtils
import android.view.Gravity
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Lista de contatos (as personagens), estilo WhatsApp. */
class MainActivity : Activity() {
    private lateinit var list: LinearLayout
    private lateinit var t: GTheme

    private var showingCrash = false

    override fun onResume() {
        super.onResume()
        if (showingCrash) return
        try { build() } catch (e: Throwable) { GhostApp.saveCrash(this, e); showCrash() }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (GhostApp.crashFile(this).exists()) { showCrash(); return }
        // Nada disso pode derrubar o app: se falhar, só fica sem mensagens espontâneas.
        try { Proactive.ensureChannel(this) } catch (_: Throwable) {}
        try { Proactive.schedule(this) } catch (e: Throwable) { GhostApp.saveCrash(this, e) }
        try {
            if (android.os.Build.VERSION.SDK_INT >= 33 &&
                checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 1)
            }
        } catch (_: Throwable) {}
    }

    /** Tela simples com o motivo do último erro, pra mandar pra quem tá consertando. */
    private fun showCrash() {
        showingCrash = true
        val f = GhostApp.crashFile(this)
        val text = if (f.exists()) f.readText() else "sem detalhes"
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xFF07080D.toInt())
            setPadding(dp(16), dp(32), dp(16), dp(16))
        }
        col.addView(android.widget.TextView(this).apply {
            this.text = "O Ghost Radio deu erro 😵\nCopia o texto abaixo e manda pra Claudia:"
            setTextColor(0xFFFF2A6D.toInt()); textSize = 17f
        })
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(12), 0, dp(12)) }
        row.addView(android.widget.Button(this).apply {
            this.text = "Copiar erro"
            setOnClickListener {
                (getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager)
                    .setPrimaryClip(android.content.ClipData.newPlainText("erro", text))
                android.widget.Toast.makeText(this@MainActivity, "Copiado", android.widget.Toast.LENGTH_SHORT).show()
            }
        })
        row.addView(android.widget.Button(this).apply {
            this.text = "Tentar abrir"
            setOnClickListener { f.delete(); showingCrash = false; recreate() }
        })
        col.addView(row)
        col.addView(ScrollView(this).apply {
            addView(android.widget.TextView(this@MainActivity).apply {
                this.text = text; setTextColor(0xFFD7E3F0.toInt()); textSize = 11f; setTextIsSelectable(true)
                typeface = android.graphics.Typeface.MONOSPACE
            })
        }, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(col)
    }

    private fun build() {
        val prefs = Prefs(this)
        t = Themes.get(prefs.appTheme)
        styleBars(t)

        val root = FrameLayout(this).apply { background = Avatars.background(context, t, prefs.wallpaper) }
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(col, FrameLayout.LayoutParams(-1, -1))

        // Cabeçalho
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = panelBg(t)
            setPadding(dp(16), dp(12), dp(8), dp(12))
        }
        header.addView(tv(t, t.fmt(t.title), size = t.textSize * 1.15f, color = t.panelText, bold = true),
            LinearLayout.LayoutParams(0, -2, 1f))
        header.addView(tv(t, "⚙", size = 22f, color = t.panelText).apply {
            gravity = Gravity.CENTER; minWidth = dp(48); minHeight = dp(48)
            contentDescription = "Ajustes"
            setOnClickListener { startActivity(Intent(this@MainActivity, SettingsActivity::class.java)) }
        })
        col.addView(header, LinearLayout.LayoutParams(-1, -2).apply {
            val m = dp(t.panelMargin); setMargins(m, m, m, 0)
        })

        // Sinal do dia
        val usage = tv(t, t.fmt("Sinal hoje · Gemini ${prefs.remaining(Engines.GEMINI)}/${prefs.geminiLimit} · " +
            "Groq ${prefs.remaining(Engines.GROQ)}/${prefs.groqLimit} · zera às ${Prefs.resetTimeLocal()}"),
            size = t.labelSize.coerceAtLeast(10f), color = t.sub)
        usage.setPadding(dp(16), dp(8), dp(16), dp(4))
        col.addView(usage)

        list = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(4), dp(12), dp(96))
        }
        val scroll = ScrollView(this).apply { addView(list) }
        col.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))

        fillList()

        // Botão de novo contato
        val add = button(t, "+") {
            android.app.AlertDialog.Builder(this).setItems(arrayOf("Novo contato", "Novo grupo")) { _, w ->
                startActivity(Intent(this, if (w == 0) ContactActivity::class.java else GroupActivity::class.java))
            }.show()
        }.apply {
            textSize = 26f; contentDescription = "Novo contato"
        }
        root.addView(add, FrameLayout.LayoutParams(dp(64), dp(64), Gravity.BOTTOM or Gravity.END).apply {
            setMargins(0, 0, dp(20), dp(24))
        })

        setContentView(root)
    }

    private fun fillList() {
        val db = Db.get(this)
        val brain = Brain(this)
        val contacts = db.contacts()
        list.removeAllViews()
        if (contacts.isEmpty()) {
            list.addView(tv(t, t.fmt("Nenhuma frequência sintonizada ainda.\nToque no + pra salvar a primeira personagem."),
                color = t.sub).apply { gravity = Gravity.CENTER; setPadding(dp(16), dp(48), dp(16), dp(16)) })
            return
        }
        val fmt = SimpleDateFormat("HH:mm", Locale.getDefault())
        contacts.forEach { c ->
            val ct = Themes.get(c.theme)
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                background = if (t.panelBevel) BevelDrawable(t.panel, 0xFFFFFFFF.toInt(), 0xFF404040.toInt(), dpf(2f))
                else BoxDrawable(t.inFill.takeIf { android.graphics.Color.alpha(it) > 0 } ?: t.panel,
                    t.inStroke, dpf(t.inStrokeW.coerceAtMost(2).toFloat()), dpf(t.radius.toFloat()),
                    barLeft = dpf(t.inBar.toFloat()), barColor = t.inBarColor)
                setPadding(dp(12), dp(10), dp(12), dp(10))
                isClickable = true
                setOnClickListener {
                    startActivity(Intent(this@MainActivity, ChatActivity::class.java).putExtra("id", c.id))
                }
                setOnLongClickListener {
                    startActivity(Intent(this@MainActivity,
                        if (c.isGroup) GroupActivity::class.java else ContactActivity::class.java).putExtra("id", c.id)); true
                }
            }
            val av = AvatarView(this, ct.avatarShape, 52).apply {
                typeface = ct.typeface(context)
                set(c.name, c.color, Avatars.load(c.avatar))
            }
            row.addView(av)
            val texts = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), 0, dp(8), 0) }
            val inText = if (t.panelBevel) t.panelText else t.inText
            texts.addView(tv(t, c.name, color = inText, bold = true))
            val last = db.lastMsg(c.id)
            val speaker = if (last != null && last.role == "ai" && last.speaker != 0L) db.contact(last.speaker)?.name else null
            val preview = when {
                c.isGroup && last == null -> "grupo · " + c.memberIds().mapNotNull { db.contact(it)?.name }.joinToString(", ")
                !c.isGroup && MoodEngine.blockedUntil(db.messages(c.id)) > 0 -> "🚫 te bloqueou"
                !c.isGroup && brain.isAsleep(c) -> "💤 dormindo · volta às ${Prefs.resetTimeLocal()}"
                speaker != null && last != null -> "$speaker: " + if (last.kind == "sticker") "[figurinha]" else last.text
                last == null -> c.status.ifBlank { "nova frequência" }
                last.kind == "sticker" -> (if (last.role == "user") "Você: " else "") + "[figurinha]"
                last.role == "user" -> "Você: ${last.text}"
                else -> last.text
            }
            texts.addView(tv(t, preview, size = (t.textSize * 0.8f).coerceAtLeast(9f), color = t.sub).apply {
                maxLines = 1; ellipsize = TextUtils.TruncateAt.END
            })
            row.addView(texts, LinearLayout.LayoutParams(0, -2, 1f))
            if (last != null) row.addView(tv(t, fmt.format(Date(last.ts)), size = t.labelSize, color = t.sub))
            list.addView(row, LinearLayout.LayoutParams(-1, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(8)
            })
        }
    }
}
