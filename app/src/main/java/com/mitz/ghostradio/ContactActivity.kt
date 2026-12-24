package com.mitz.ghostradio

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast

/** "Salvar contato": tudo que define a personagem. */
class ContactActivity : Activity() {
    private lateinit var db: Db
    private lateinit var t: GTheme
    private var c = Contact()
    private var pendingAvatar: String? = null
    private var pendingWall: String? = null
    private lateinit var proactive: Chips
    private lateinit var spontHint: EditText
    private lateinit var wallLabel: TextView

    private lateinit var name: EditText
    private lateinit var status: EditText
    private lateinit var persona: EditText
    private lateinit var memories: EditText
    private lateinit var greeting: EditText
    private lateinit var summary: EditText
    private lateinit var engine: Chips
    private lateinit var mode: Chips
    private lateinit var depth: Chips
    private lateinit var theme: Chips
    private lateinit var colorChips: Chips
    private lateinit var chance: SeekBar
    private lateinit var chanceLabel: TextView
    private lateinit var avatar: AvatarView

    private val palette = listOf(
        0xFFFF2A6D, 0xFF00B8C4, 0xFF7B4DFF, 0xFF3DBE5A, 0xFFFF8C1A, 0xFF2F6FE0, 0xFF8A3A2A, 0xFF555555,
    ).map { it.toInt() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        db = Db.get(this)
        t = Themes.get(Prefs(this).appTheme)
        styleBars(t)
        val id = intent.getLongExtra("id", 0)
        if (id != 0L) db.contact(id)?.let { c = it }
        build()
    }

    private fun section(col: LinearLayout, title: String, help: String? = null) {
        col.addView(tv(t, t.fmt(title), size = (t.textSize * 0.85f).coerceIn(10f, 15f), color = t.accent, bold = true).apply {
            setPadding(0, dp(18), 0, dp(4))
        })
        if (help != null) col.addView(tv(t, help, size = (t.labelSize).coerceAtLeast(10f), color = t.sub).apply {
            setPadding(0, 0, 0, dp(6))
        })
    }

    private fun build() {
        val scroll = ScrollView(this).apply { background = BgDrawable(t, resources.displayMetrics.density) }
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(40))
        }
        scroll.addView(col)

        col.addView(tv(t, t.fmt(if (c.id == 0L) "Novo contato" else "Editar contato"),
            size = t.textSize * 1.3f, color = t.text, bold = true))

        // Foto
        val avRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        avatar = AvatarView(this, Themes.get(c.theme).avatarShape, 72).apply {
            set(c.name.ifBlank { "?" }, c.color, Avatars.load(c.avatar))
        }
        avRow.addView(avatar)
        avRow.addView(button(t, "Foto") {
            startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE); type = "image/*"
            }, 7)
        }, LinearLayout.LayoutParams(-2, dp(48)).apply { marginStart = dp(14) })
        avRow.addView(button(t, "Sem foto") {
            pendingAvatar = ""; refreshAvatar()
        }, LinearLayout.LayoutParams(-2, dp(48)).apply { marginStart = dp(8) })
        col.addView(avRow, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(14) })

        section(col, "Nome")
        name = field(t, "Nome da personagem", c.name)
        col.addView(name)

        section(col, "Recado", "Aparece na lista quando ainda não tem conversa.")
        status = field(t, "ex.: sintonizada no canal 7", c.status)
        col.addView(status)

        section(col, "Sobre mim", "Personalidade, jeito de falar, história, regras do roleplay. Exemplos de fala ajudam muito.")
        persona = field(t, "Quem ela é e como fala...", c.persona, lines = 6)
        col.addView(persona)

        section(col, "Memórias", "Coisas que ela nunca pode esquecer. Entram em toda mensagem.")
        memories = field(t, "ex.: sabe que eu odeio a Meta", c.memories, lines = 3)
        col.addView(memories)

        section(col, "Primeira mensagem", "Opcional: ela já começa a conversa com isso.")
        greeting = field(t, "ex.: Olha quem sintonizou...", c.greeting, lines = 2)
        col.addView(greeting)

        section(col, "Motor")
        engine = Chips(this, t, listOf(Engines.GEMINI to "Gemini", Engines.GROQ to "Groq"), c.engine)
        col.addView(engine.view)

        section(col, "Quando o sinal acabar", "Descansa: se despede e sai. Reserva: inventa uma desculpa e continua no outro motor. Aleatório: sorteia todo dia.")
        chanceLabel = tv(t, "", size = (t.labelSize + 1).coerceAtLeast(11f), color = t.text)
        chance = SeekBar(this).apply {
            max = 100; progress = c.stayChance
            contentDescription = "Chance de ficar acordada"
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) { updateChance() }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
        }
        mode = Chips(this, t, listOf("0" to "Descansa", "1" to "Reserva", "2" to "Aleatório"),
            c.tiredMode.toString()) { updateChance() }
        col.addView(mode.view)
        col.addView(chanceLabel.apply { setPadding(0, dp(10), 0, 0) })
        col.addView(chance, LinearLayout.LayoutParams(-1, dp(44)))
        updateChance()

        section(col, "Profundidade", "Quanto ela pensa antes de responder. Médio é rápido e solto; Alto é mais esperto e mais lento. Automático capricha só quando a cena pede. Segurar o botão de enviar sempre capricha.")
        depth = Chips(this, t, listOf("0" to "Médio", "1" to "Alto", "2" to "Automático"), c.depth.toString())
        col.addView(depth.view)

        section(col, "Mensagens espontâneas", "De quanto em quanto tempo ela te chama sozinha. É aproximado: ~30 min pode virar 25, 40, 32... Fora do horário de silêncio. Cada rodada gasta 1 da cota.")
        val nearest = Proactive.intervals.minByOrNull { kotlin.math.abs(it.first - c.spontEvery) }?.first ?: 120
        proactive = Chips(this, t, Proactive.intervals.map { it.first.toString() to it.second }, nearest.toString())
        proactive.view.children().forEach { (it.layoutParams as LinearLayout.LayoutParams).apply { width = -2; weight = 0f } }
        col.addView(HorizontalScrollView(this).apply { addView(proactive.view); isHorizontalScrollBarEnabled = false })
        spontHint = field(t, "Sobre o que ela puxa assunto (opcional): ex.: manda bom dia, conta da missão, pergunta do meu dia",
            c.spontHint, lines = 2)
        col.addView(spontHint, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })

        section(col, "Papel de parede desta conversa", "Vazio = usa o do app.")
        wallLabel = tv(t, "", size = t.labelSize.coerceAtLeast(11f), color = t.sub)
        val wallRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        wallRow.addView(button(t, "Escolher") {
            startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE); type = "image/*"
            }, 8)
        }, LinearLayout.LayoutParams(0, dp(48), 1f))
        wallRow.addView(button(t, "Usar o do app") { pendingWall = ""; updateWallLabel() },
            LinearLayout.LayoutParams(0, dp(48), 1f).apply { marginStart = dp(8) })
        col.addView(wallRow)
        col.addView(wallLabel.apply { setPadding(0, dp(6), 0, 0) })
        updateWallLabel()

        section(col, "Tema da conversa")
        theme = Chips(this, t, Themes.all.map { it.id to it.name }, c.theme) { refreshAvatar() }
        theme.view.children().forEach { (it.layoutParams as LinearLayout.LayoutParams).apply { width = -2; weight = 0f } }
        col.addView(HorizontalScrollView(this).apply { addView(theme.view); isHorizontalScrollBarEnabled = false })

        section(col, "Cor (sem foto)")
        colorChips = Chips(this, t, palette.mapIndexed { i, _ -> i.toString() to "●" },
            palette.indexOf(c.color).coerceAtLeast(0).toString()) { refreshAvatar() }
        colorChips.view.children().forEachIndexed { i, v -> (v as TextView).setTextColor(palette[i]) }
        col.addView(colorChips.view)

        if (c.id != 0L) {
            section(col, "Resumo invisível", "O que ela lembra das conversas antigas. Pode corrigir se ela confundir algo.")
            summary = field(t, "(vazio até a conversa ficar grande)", c.summary, lines = 4)
            col.addView(summary)
        }

        col.addView(button(t, "SALVAR") { save() }, LinearLayout.LayoutParams(-1, dp(52)).apply { topMargin = dp(26) })
        if (c.id != 0L) {
            col.addView(button(t, "Apagar contato") { confirmDelete() },
                LinearLayout.LayoutParams(-1, dp(48)).apply { topMargin = dp(12) })
        }

        setContentView(scroll)
    }

    private fun LinearLayout.children() = (0 until childCount).map { getChildAt(it) }

    private fun updateChance() {
        val random = mode.value == "2"
        chance.visibility = if (random) android.view.View.VISIBLE else android.view.View.GONE
        chanceLabel.visibility = chance.visibility
        chanceLabel.text = "Chance de ficar acordada: ${chance.progress}%"
    }

    private fun updateWallLabel() {
        val w = pendingWall ?: c.wallpaper
        wallLabel.text = if (w.isBlank()) "Usando o papel de parede do app" else "Papel de parede próprio ✓"
    }

    private fun currentColor() = palette[colorChips.value.toIntOrNull() ?: 0]

    private fun refreshAvatar() {
        val path = pendingAvatar ?: c.avatar
        val parent = avatar.parent as LinearLayout
        val idx = parent.indexOfChild(avatar)
        parent.removeView(avatar)
        avatar = AvatarView(this, Themes.get(theme.value).avatarShape, 72)
        avatar.set(name.text.toString().ifBlank { "?" }, currentColor(), Avatars.load(path))
        parent.addView(avatar, idx)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 8 && resultCode == RESULT_OK) {
            val uri = data?.data ?: return
            val path = Avatars.import(this, uri, "wall${c.id}", max = 1600, folder = "walls")
            if (path == null) Toast.makeText(this, "Não deu pra abrir essa imagem", Toast.LENGTH_SHORT).show()
            else { pendingWall = path; updateWallLabel() }
        }
        if (requestCode == 7 && resultCode == RESULT_OK) {
            val uri = data?.data ?: return
            val path = Avatars.import(this, uri, "c${c.id}")
            if (path == null) Toast.makeText(this, "Não deu pra abrir essa imagem", Toast.LENGTH_SHORT).show()
            else { pendingAvatar = path; refreshAvatar() }
        }
    }

    private fun save() {
        val n = name.text.toString().trim()
        if (n.isEmpty()) { Toast.makeText(this, "Dá um nome pra ela", Toast.LENGTH_SHORT).show(); return }
        val isNew = c.id == 0L
        c.name = n
        c.status = status.text.toString().trim()
        c.persona = persona.text.toString().trim()
        c.memories = memories.text.toString().trim()
        c.greeting = greeting.text.toString().trim()
        c.engine = engine.value
        c.tiredMode = mode.value.toInt()
        c.stayChance = chance.progress
        c.depth = depth.value.toInt()
        c.theme = theme.value
        c.color = currentColor()
        pendingAvatar?.let { c.avatar = it }
        pendingWall?.let { c.wallpaper = it }
        val every = proactive.value.toInt()
        if (every != c.spontEvery) c.spontNext = 0
        c.spontEvery = every
        c.spontHint = spontHint.text.toString().trim()
        if (!isNew) c.summary = summary.text.toString().trim()
        if (isNew) c.lastTs = System.currentTimeMillis()
        db.save(c)
        if (isNew && c.greeting.isNotBlank()) db.addMsg(c.id, "ai", c.greeting)
        Proactive.armAlarm(this)
        if (isNew) startActivity(Intent(this, ChatActivity::class.java).putExtra("id", c.id))
        finish()
    }

    private fun confirmDelete() {
        AlertDialog.Builder(this)
            .setMessage("Apagar ${c.name} e toda a conversa? Não dá pra desfazer.")
            .setPositiveButton("Apagar") { _, _ ->
                db.deleteContact(c.id)
                setResult(RESULT_OK)
                finishAffinity()
                startActivity(Intent(this, MainActivity::class.java))
            }
            .setNegativeButton("Cancelar", null).show()
    }
}
