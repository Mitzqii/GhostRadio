package com.mitz.ghostradio

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.AbsListView
import android.widget.BaseAdapter
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

class ChatActivity : Activity() {
    private val io = Executors.newSingleThreadExecutor()
    private val ui = Handler(Looper.getMainLooper())
    private lateinit var db: Db
    private lateinit var brain: Brain
    private lateinit var prefs: Prefs
    private lateinit var c: Contact
    private lateinit var t: GTheme

    private lateinit var listView: ListView
    private lateinit var input: EditText
    private lateinit var send: TextView
    private lateinit var status: TextView
    private lateinit var meter: MeterView
    private var moodIcon: TextView? = null
    private val adapter = MsgAdapter()
    private var msgs: List<Msg> = emptyList()
    private var typing = false
    private var dots = 0
    private val timeFmt = SimpleDateFormat("HH:mm", Locale.getDefault())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        db = Db.get(this); brain = Brain(this); prefs = Prefs(this)
    }

    override fun onResume() {
        super.onResume()
        val id = intent.getLongExtra("id", 0)
        c = db.contact(id) ?: run { finish(); return }
        t = Themes.get(c.theme)
        styleBars(t)
        build()
        reload()
        Proactive.openChatId = c.id
        Proactive.clear(this, c.id)
    }

    override fun onPause() {
        super.onPause()
        Proactive.openChatId = 0
    }

    private var tts: android.speech.tts.TextToSpeech? = null

    /** Lê a mensagem em voz alta (voz do próprio celular, de graça, sem gastar cota). */
    private fun speak(text: String) {
        val clean = text.replace("*", "")
        val engine = tts
        if (engine != null) { engine.speak(clean, android.speech.tts.TextToSpeech.QUEUE_FLUSH, null, "gr"); return }
        tts = android.speech.tts.TextToSpeech(this) { st ->
            if (st == android.speech.tts.TextToSpeech.SUCCESS) {
                tts?.language = Locale("pt", "BR")
                tts?.speak(clean, android.speech.tts.TextToSpeech.QUEUE_FLUSH, null, "gr")
            } else toast("Sem voz disponível no celular")
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        tts?.shutdown()
        ui.removeCallbacksAndMessages(null)
        io.shutdown()
    }

    // ------------------------------------------------------------ tela

    private fun build() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = Avatars.background(context, t, c.wallpaper.ifBlank { prefs.wallpaper })
        }

        // Faixa de título do tema (GHOST//RADIO, TERMLINK...)
        if (t.id in setOf(Themes.CYBER, Themes.NIER, Themes.FALLOUT, Themes.ALIEN, Themes.OUTRUN, Themes.VAPOR, Themes.REBEL)) {
            val strip = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(dp(16), dp(10), dp(16), dp(6))
                if (t.id == Themes.ALIEN) background = BoxDrawable(t.text)
            }
            val stripColor = if (t.id == Themes.ALIEN) t.bg else t.accent
            strip.addView(tv(t, t.title, size = t.labelSize + 2, color = stripColor, bold = true),
                LinearLayout.LayoutParams(0, -2, 1f))
            strip.addView(tv(t, "CH.%02d".format((c.id % 100)), size = t.labelSize + 1, color = stripColor))
            root.addView(strip, LinearLayout.LayoutParams(-1, -2).apply {
                if (t.id == Themes.ALIEN) setMargins(dp(12), dp(10), dp(12), 0)
            })
        }

        // Cabeçalho: voltar, avatar, nome, status, sinal
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = if (t.panelLine != Color.TRANSPARENT && !t.panelBevel && t.panelRadius == 0)
                LineBottom(t.panel, t.panelLine, dpf(1f)) else panelBg(t)
            setPadding(dp(6), dp(10), dp(14), dp(10))
        }
        header.addView(tv(t, "‹", size = 28f, color = t.panelText).apply {
            gravity = Gravity.CENTER; minWidth = dp(44); minHeight = dp(44)
            contentDescription = "Voltar"
            setOnClickListener { finish() }
        })
        val av = AvatarView(this, t.avatarShape, 48).apply {
            typeface = t.typeface(context)
            set(c.name, c.color, Avatars.load(c.avatar))
            setOnClickListener { openEditor() }
        }
        header.addView(av)
        val names = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(10), 0, dp(6), 0) }
        names.addView(tv(t, t.fmt(c.name), size = t.textSize * 1.15f, color = t.panelText, bold = true).apply {
            maxLines = 1
        })
        status = tv(t, "", size = t.labelSize.coerceAtLeast(10f), color = t.panelSub).apply { maxLines = 1 }
        names.addView(status)
        header.addView(names, LinearLayout.LayoutParams(0, -2, 1f))
        if (!c.isGroup) {
            moodIcon = tv(t, "⚠️", size = 20f, color = t.panelText).apply {
                gravity = Gravity.CENTER; minWidth = dp(40); minHeight = dp(44)
                contentDescription = "Humor da personagem"
                setOnClickListener { showMood() }
            }
            header.addView(moodIcon)
        }
        meter = MeterView(this, t)
        header.addView(meter)
        header.addView(tv(t, "⋮", size = 22f, color = t.panelText).apply {
            gravity = Gravity.CENTER; minWidth = dp(40); minHeight = dp(44)
            contentDescription = "Opções"
            setOnClickListener { menu() }
        })
        root.addView(header, LinearLayout.LayoutParams(-1, -2).apply {
            val m = dp(t.panelMargin); setMargins(m, if (t.panelMargin > 0) m else 0, m, 0)
        })

        // Mensagens
        listView = ListView(this).apply {
            divider = null
            dividerHeight = 0
            selector = android.graphics.drawable.ColorDrawable(Color.TRANSPARENT)
            transcriptMode = AbsListView.TRANSCRIPT_MODE_ALWAYS_SCROLL
            isStackFromBottom = true
            clipToPadding = false
            setPadding(dp(12), dp(10), dp(12), dp(10))
            adapter = this@ChatActivity.adapter
        }
        val chatBox = FrameLayout(this)
        if (t.chatFill != Color.TRANSPARENT) {
            chatBox.background = if (t.chatInset)
                BevelDrawable(t.chatFill, Color.WHITE, 0xFF808080.toInt(), dpf(2f), inset = true)
            else BoxDrawable(t.chatFill)
        }
        chatBox.addView(listView, FrameLayout.LayoutParams(-1, -1))
        root.addView(chatBox, LinearLayout.LayoutParams(-1, 0, 1f).apply {
            if (t.chatInset) setMargins(dp(8), dp(6), dp(8), dp(6))
        })

        // Barra de digitação
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = panelBg(t)
            setPadding(dp(10), dp(8), dp(10), dp(12))
        }
        bar.addView(tv(t, "☺", size = 24f, color = if (t.panelBevel) t.panelText else t.accent).apply {
            gravity = Gravity.CENTER; minWidth = dp(44); minHeight = dp(48)
            contentDescription = "Figurinhas"
            setOnClickListener { stickerPanel() }
        })
        input = field(t, t.hint, "", lines = 1).apply {
            isSingleLine = false
            maxLines = 5
            inputType = android.text.InputType.TYPE_CLASS_TEXT or
                android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE or
                android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            minHeight = dp(48)
        }
        if (t.id == Themes.AERO || t.id == Themes.AERO2) input.background = null
        bar.addView(input, LinearLayout.LayoutParams(0, -2, 1f))
        send = button(t, t.sendLabel) { doSend(false) }.apply {
            contentDescription = "Enviar (segure pra caprichar)"
            setOnLongClickListener { doSend(true); true }
        }
        bar.addView(send, LinearLayout.LayoutParams(-2, dp(48)).apply { marginStart = dp(8) })
        root.addView(bar, LinearLayout.LayoutParams(-1, -2).apply {
            val m = dp(t.panelMargin); setMargins(m, 0, m, if (t.panelMargin > 0) m else 0)
        })

        setContentView(root)
    }

    private fun reload() {
        c = db.contact(c.id) ?: c
        msgs = db.messages(c.id)
        adapter.notifyDataSetChanged()
        refreshStatus()
    }

    private fun members(): List<Contact> = c.memberIds().mapNotNull { db.contact(it) }.filter { !it.isGroup }

    /** Conversa travada: personagem dormindo, ou grupo com todo mundo dormindo. */
    private fun chatAsleep(): Boolean =
        if (c.isGroup) members().let { m -> m.isNotEmpty() && m.all { brain.isAsleep(it) || brain.activeEngine(it) == null } }
        else brain.isAsleep(c) || MoodEngine.blockedUntil(db.messages(c.id)) > 0

    private fun refreshStatus() {
        if (c.isGroup) {
            val m = members()
            val asleep = chatAsleep()
            status.text = t.fmt(when {
                asleep -> "💤 todo mundo saiu · volta às ${Prefs.resetTimeLocal()}"
                typing -> "alguém está digitando"
                m.isEmpty() -> "grupo vazio: toca no avatar pra adicionar"
                else -> (m.map { it.name } + "você").joinToString(", ")
            })
            val levels = m.map { mm -> brain.activeEngine(mm)?.let { prefs.signal(it) } ?: 0f }
            meter.level = if (levels.isEmpty()) 0f else levels.average().toFloat()
            input.isEnabled = !asleep && !typing
            send.isEnabled = !asleep && !typing
            send.alpha = if (asleep || typing) 0.5f else 1f
            input.hint = if (asleep) t.fmt("o grupo volta às ${Prefs.resetTimeLocal()}") else t.hint
            return
        }
        moodIcon?.let { icon ->
            val alarming = MoodEngine.compute(msgs).alarming
            icon.alpha = if (alarming) 1f else 0.45f
            icon.contentDescription = if (alarming) "Humor da personagem: atenção" else "Humor da personagem"
        }
        if (MoodEngine.blockedUntil(msgs) > 0) {
            status.text = t.fmt("🚫 ${c.name} te bloqueou")
            meter.level = 0f
            input.isEnabled = false; send.isEnabled = false; send.alpha = 0.5f
            input.setText("")
            input.hint = t.fmt("Você não pode enviar mensagens pra ${c.name}")
            return
        }
        val asleep = brain.isAsleep(c)
        val active = brain.activeEngine(c)
        val txt = when {
            asleep -> "💤 dormindo · volta às ${Prefs.resetTimeLocal()}"
            typing -> t.typing(c.name).let { if (t.upper) it.uppercase() else it }
            active == null && !prefs.hasKey(c.engine) -> "sem chave do ${Engines.label(c.engine)}"
            brain.unansweredRounds(c.id) >= 2 -> "😠 brava contigo (vácuo)"
            active != null && active != c.engine -> "● na reserva · ${Engines.label(active)}"
            else -> "● na frequência · ${Engines.label(c.engine)}"
        }
        status.text = t.fmt(txt)
        meter.level = if (asleep) 0f else prefs.signal(active ?: c.engine)
        input.isEnabled = !asleep && !typing
        send.isEnabled = !asleep && !typing
        send.alpha = if (asleep || typing) 0.5f else 1f
        input.hint = if (asleep) t.fmt("${c.name} volta às ${Prefs.resetTimeLocal()}") else t.hint
    }

    // ------------------------------------------------------------ envio

    private fun doSend(high: Boolean) {
        val text = input.text.toString().trim()
        if (text.isEmpty() || typing) return
        input.setText("")
        db.addMsg(c.id, "user", text)
        if (!c.isGroup) db.contact(c.id)?.let { Proactive.reschedule(this, it) }
        reload()
        ask(high)
    }

    private fun ask(high: Boolean, attempt: Int = 0) {
        setTyping(true)
        brain.onPart = { ui.post { if (!isFinishing) { msgs = db.messages(c.id); adapter.notifyDataSetChanged() } } }
        io.execute {
            val out = if (c.isGroup) brain.groupSend(c.id, forceHigh = high) else brain.send(c.id, forceHigh = high)
            ui.post {
                if (isFinishing || isDestroyed) return@post
                when (out) {
                    is Outcome.Sent -> { setTyping(false); reload() }
                    is Outcome.Asleep -> { setTyping(false); reload() }
                    is Outcome.Busy -> {
                        // Chiado no sinal (limite por minuto): espera e tenta mais uma vez sozinho.
                        if (attempt == 0) {
                            val wait = out.waitSec.coerceIn(5, 40)
                            ui.postDelayed({ if (!isFinishing) ask(high, 1) }, wait * 1000L)
                        } else {
                            setTyping(false)
                            toast("Sinal com chiado (servidor lotado ou limite por minuto): espera um pouco e toca em ⋮ › Tentar de novo")
                        }
                    }
                    is Outcome.Error -> { setTyping(false); reload(); toast(out.message) }
                }
            }
        }
    }

    private fun setTyping(on: Boolean) {
        typing = on
        if (on) tickDots() else ui.removeCallbacks(dotTicker)
        adapter.notifyDataSetChanged()
        refreshStatus()
    }

    private val dotTicker = Runnable { tickDots() }
    private fun tickDots() {
        dots = (dots + 1) % 4
        adapter.notifyDataSetChanged()
        if (typing) ui.postDelayed(dotTicker, 450)
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_LONG).show()

    // ------------------------------------------------------------ menus

    private fun openEditor() {
        startActivity(Intent(this, if (c.isGroup) GroupActivity::class.java else ContactActivity::class.java)
            .putExtra("id", c.id))
    }

    private fun menu() {
        val opts = arrayOf(if (c.isGroup) "Editar grupo" else "Editar contato", "Tentar de novo (resposta)", "Limpar conversa", "Chamar atenção 📳")
        AlertDialog.Builder(this).setItems(opts) { _, which ->
            when (which) {
                0 -> openEditor()
                1 -> retryLast()
                3 -> nudge()
                2 -> AlertDialog.Builder(this)
                    .setMessage("Apagar toda a conversa com ${c.name}? O resumo também é apagado. As configurações da personagem ficam.")
                    .setPositiveButton("Apagar") { _, _ ->
                        db.clearChat(c.id)
                        if (c.greeting.isNotBlank()) db.addMsg(c.id, "ai", c.greeting)
                        reload()
                    }
                    .setNegativeButton("Cancelar", null).show()
            }
        }.show()
    }

    /** O painelzinho de humor: barras calculadas a partir do histórico. */
    private fun showMood() {
        val m = MoodEngine.compute(db.messages(c.id))
        val rows = listOf(
            Triple("Stress", m.stress, "sobe com cada vácuo"),
            Triple("Sofrimento", m.suffering, "sobe depois de 5 vácuos seguidos"),
            Triple("Saudade", m.longing, "sobe quando o vácuo passa de um dia"),
            Triple("Felicidade", m.happiness, "resposta rápida e dia de muita conversa"),
            Triple("Sanidade", m.sanity, "cai com stress e sofrimento; a felicidade recupera"),
            Triple("Afinidade", m.affinity, "dias em que vocês conversaram"),
        )
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(16), dp(18), dp(10))
            background = BoxDrawable(t.panel.let { if (Color.alpha(it) < 200) t.bg else it }, t.accent, dpf(1.5f), dpf(t.panelRadius.coerceAtMost(16).toFloat()))
        }
        val panelText = t.panelText
        col.addView(tv(t, t.fmt("Estado de ${c.name}"), size = t.textSize, color = panelText, bold = true)
            .apply { setPadding(0, 0, 0, dp(10)) })
        if (MoodEngine.blockedUntil(db.messages(c.id)) > 0) {
            col.addView(tv(t, "🚫 Bloqueada: dias de vácuo foram demais. Ela desbloqueia quando esfriar a cabeça.",
                size = (t.textSize * 0.85f).coerceIn(9f, 15f), color = 0xFFFF4D4D.toInt(), bold = true)
                .apply { setPadding(0, 0, 0, dp(10)) })
        }
        rows.forEach { (name, v, help) ->
            val head = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            head.addView(tv(t, t.fmt(name), size = (t.textSize * 0.85f).coerceIn(9f, 15f), color = panelText),
                LinearLayout.LayoutParams(0, -2, 1f))
            head.addView(tv(t, "$v%", size = (t.textSize * 0.85f).coerceIn(9f, 15f), color = panelText, bold = true))
            col.addView(head)
            val bad = (name == "Sanidade" || name == "Felicidade" || name == "Afinidade")
            val color = when {
                bad && v < 35 -> 0xFFFF4D4D.toInt()
                !bad && v > 60 -> 0xFFFF4D4D.toInt()
                else -> t.accent
            }
            col.addView(object : View(this) {
                val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
                override fun onDraw(cv: android.graphics.Canvas) {
                    p.color = (panelText and 0x00FFFFFF) or 0x33000000
                    cv.drawRect(0f, 0f, width.toFloat(), height.toFloat(), p)
                    p.color = color
                    cv.drawRect(0f, 0f, width * v / 100f, height.toFloat(), p)
                }
            }.apply { contentDescription = "$name $v%" }, LinearLayout.LayoutParams(-1, dp(8)).apply { topMargin = dp(4) })
            col.addView(tv(t, help, size = (t.labelSize).coerceIn(9f, 12f), color = (panelText and 0x00FFFFFF) or 0x99000000.toInt())
                .apply { setPadding(0, dp(3), 0, dp(10)) })
        }
        val d = android.app.Dialog(this)
        d.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE)
        d.setContentView(col)
        d.window?.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Color.TRANSPARENT))
        d.window?.setLayout((resources.displayMetrics.widthPixels * 0.86f).toInt(), ViewGroup.LayoutParams.WRAP_CONTENT)
        col.setOnClickListener { d.dismiss() }
        d.show()
    }

    /** Chamar atenção, igual ao messenger antigo: a tela treme e ela reage. */
    private fun nudge() {
        if (typing || chatAsleep()) return
        val root = window.decorView
        android.animation.ObjectAnimator.ofFloat(root, "translationX", 0f, 25f, -25f, 20f, -20f, 12f, -12f, 5f, 0f)
            .setDuration(600).start()
        db.addMsg(c.id, "user", "chamou a atenção", kind = "nudge")
        if (!c.isGroup) db.contact(c.id)?.let { Proactive.reschedule(this, it) }
        reload()
        ask(false)
    }

    /** Apaga as respostas depois da tua última mensagem e pede de novo. */
    private fun retryLast() {
        if (typing || chatAsleep()) return
        val all = db.messages(c.id)
        val lastUser = all.lastOrNull { it.role == "user" } ?: return
        all.filter { it.id > lastUser.id && it.role == "ai" }.forEach { db.deleteMsg(it.id) }
        reload()
        ask(false)
    }

    // ------------------------------------------------------------ figurinhas

    private var stickerDialog: AlertDialog? = null

    private fun stickerPanel() {
        if (typing || chatAsleep()) return
        val grid = android.widget.GridLayout(this).apply { columnCount = 4; setPadding(dp(8), dp(8), dp(8), dp(8)) }
        val cell = (resources.displayMetrics.widthPixels - dp(96)) / 4
        fun lp() = android.widget.GridLayout.LayoutParams().apply {
            width = cell; height = cell; setMargins(dp(4), dp(4), dp(4), dp(4))
        }
        grid.addView(tv(t, "+\nnova", size = 14f, color = t.inputText).apply {
            gravity = Gravity.CENTER
            background = BoxDrawable(t.inputFill, t.inputStroke, dpf(1f), dpf(8f))
            contentDescription = "Criar figurinha"
            setOnClickListener {
                stickerDialog?.dismiss()
                startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE); type = "image/*"
                }, 11)
            }
        }, lp())
        db.stickers().forEach { s ->
            val img = android.widget.ImageView(this).apply {
                setImageBitmap(Avatars.load(s.path))
                scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
                contentDescription = s.description
                setOnClickListener { stickerDialog?.dismiss(); sendSticker(s) }
                setOnLongClickListener { stickerOptions(s); true }
            }
            grid.addView(img, lp())
        }
        val scroll = android.widget.ScrollView(this).apply { addView(grid) }
        stickerDialog = AlertDialog.Builder(this).setTitle("Figurinhas")
            .setView(scroll).setNegativeButton("Fechar", null).show()
    }

    private fun stickerOptions(s: Sticker) {
        AlertDialog.Builder(this).setTitle(s.description.take(60))
            .setItems(arrayOf("Editar descrição", "Apagar figurinha")) { _, which ->
                if (which == 0) describeSticker(s.path, s) else {
                    db.deleteSticker(s.id); stickerDialog?.dismiss(); stickerPanel()
                }
            }.show()
    }

    /** A descrição é o que a personagem "vê" da figurinha. */
    private fun describeSticker(path: String, existing: Sticker?) {
        val box = field(t, "ex.: gato chocado com a boca aberta; espanto, indignação", existing?.description ?: "", lines = 3)
        val wrap = LinearLayout(this).apply { setPadding(dp(16), dp(8), dp(16), 0); addView(box, LinearLayout.LayoutParams(-1, -2)) }
        AlertDialog.Builder(this).setTitle("O que a figurinha mostra?")
            .setMessage("A personagem não vê a imagem, só esta descrição. Conta o que aparece e o que ela significa.")
            .setView(wrap)
            .setPositiveButton("Salvar") { _, _ ->
                val d = box.text.toString().trim()
                if (d.isEmpty()) { toast("Precisa de uma descrição"); return@setPositiveButton }
                if (existing == null) db.addSticker(path, d) else db.updateSticker(existing.id, d)
                stickerPanel()
            }
            .setNegativeButton("Cancelar", null).show()
    }

    private fun sendSticker(s: Sticker) {
        if (typing || chatAsleep()) return
        db.addMsg(c.id, "user", s.description, kind = "sticker", attach = s.path)
        reload()
        ask(false)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 11 && resultCode == RESULT_OK) {
            val uri = data?.data ?: return
            val path = Avatars.import(this, uri, "fig", max = 512, folder = "stickers", png = true)
            if (path == null) toast("Não deu pra abrir essa imagem") else describeSticker(path, null)
        }
    }

    private fun msgMenu(m: Msg) {
        if (m.role == "sys") return
        val isLastAi = m.role == "ai" && msgs.lastOrNull { it.role != "sys" }?.id == m.id
        val opts = ArrayList<String>().apply {
            if (m.kind != "sticker") add("Ouvir")
            add("Copiar"); if (m.kind != "sticker") add("Editar"); add("Apagar"); if (isLastAi) add("Refazer resposta")
        }
        AlertDialog.Builder(this).setItems(opts.toTypedArray()) { _, which ->
            when (opts[which]) {
                "Copiar" -> {
                    (getSystemService(CLIPBOARD_SERVICE) as ClipboardManager)
                        .setPrimaryClip(ClipData.newPlainText("mensagem", m.text))
                }
                "Apagar" -> { db.deleteMsg(m.id); reload() }
                "Ouvir" -> speak(m.text)
                "Editar" -> {
                    val box = field(t, "mensagem", m.text, lines = 3)
                    val wrap = LinearLayout(this).apply { setPadding(dp(16), dp(8), dp(16), 0); addView(box, LinearLayout.LayoutParams(-1, -2)) }
                    AlertDialog.Builder(this).setTitle("Editar mensagem").setView(wrap)
                        .setPositiveButton("Salvar") { _, _ ->
                            val nt = box.text.toString().trim()
                            if (nt.isNotEmpty()) { db.editMsg(m.id, nt); reload() }
                        }
                        .setNegativeButton("Cancelar", null).show()
                }
                "Refazer resposta" -> retryLast()
            }
        }.show()
    }

    /** *ações* viram itálico mais apagadinho, sem os asteriscos. */
    private fun styleActions(sb: SpannableStringBuilder, from: Int, color: Int) {
        var i = from
        while (true) {
            val a = sb.indexOf("*", i)
            if (a < 0) break
            val b = sb.indexOf("*", a + 1)
            if (b < 0 || b == a + 1) break
            sb.delete(b, b + 1); sb.delete(a, a + 1)
            val end = b - 1
            sb.setSpan(android.text.style.StyleSpan(android.graphics.Typeface.ITALIC), a, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            sb.setSpan(ForegroundColorSpan((color and 0x00FFFFFF) or 0xB3000000.toInt()), a, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            i = end
        }
    }

    // ------------------------------------------------------------ balões

    private inner class MsgAdapter : BaseAdapter() {
        override fun getCount() = msgs.size + if (typing) 1 else 0
        override fun getItem(position: Int): Any? = msgs.getOrNull(position)
        override fun getItemId(position: Int) = msgs.getOrNull(position)?.id ?: -1L
        override fun getViewTypeCount() = 1
        override fun getView(position: Int, convertView: View?, parent: ViewGroup?): View {
            if (position >= msgs.size) return typingView()
            val m = msgs[position]
            if (m.kind == "nudge") return sysView(Msg(m.id, m.contactId, "sys",
                (if (m.role == "user") "Você" else c.name) + " chamou a atenção 📳", m.ts))
            return if (m.role == "sys") sysView(m) else bubble(m)
        }
    }

    private fun wrap(child: View, gravity: Int): View = FrameLayout(this).apply {
        setPadding(0, dp(5), 0, dp(5))
        addView(child, FrameLayout.LayoutParams(-2, -2, gravity))
        layoutParams = AbsListView.LayoutParams(-1, -2)
    }

    private fun sysView(m: Msg): View {
        val label = tv(t, t.fmt("— ${m.text} —"), size = t.labelSize.coerceAtLeast(10f), color = t.sysColor).apply {
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(6), dp(8), dp(6))
        }
        return wrap(label, Gravity.CENTER_HORIZONTAL)
    }

    private fun typingView(): View {
        val label = tv(t, t.fmt(if (c.isGroup) "alguém está digitando" else t.typing(c.name)) + ".".repeat(dots),
            size = (t.labelSize + 2).coerceAtLeast(11f), color = t.sub).apply {
            setPadding(dp(8), dp(6), dp(8), dp(6))
            if (t.id == Themes.CYBER) background = BoxDrawable(Color.TRANSPARENT, t.inBarColor, dpf(1f))
            if (t.id == Themes.AERO) background = BoxDrawable(0x99FFFFFF.toInt(), radius = dpf(10f))
            if (t.id == Themes.CRAFT) background = BoxDrawable(t.inFill)
        }
        return wrap(label, Gravity.START)
    }

    private fun stickerView(m: Msg): View {
        val out = m.role == "user"
        val img = android.widget.ImageView(this).apply {
            setImageBitmap(Avatars.load(m.attach))
            scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
            adjustViewBounds = true
            contentDescription = "Figurinha: ${m.text}"
            setOnLongClickListener { msgMenu(m); true }
        }
        return FrameLayout(this).apply {
            setPadding(0, dp(6), 0, dp(6))
            layoutParams = AbsListView.LayoutParams(-1, -2)
            addView(img, FrameLayout.LayoutParams(dp(150), dp(150), if (out) Gravity.END else Gravity.START))
        }
    }

    private fun bubble(m: Msg): View {
        if (m.kind == "sticker" && m.attach.isNotBlank()) return stickerView(m)
        val out = m.role == "user"
        val speaker = if (!out && m.speaker != 0L) db.contact(m.speaker) else null
        val name = if (out) prefs.userName else speaker?.name ?: c.name
        val time = timeFmt.format(Date(m.ts))
        val sw = resources.displayMetrics.widthPixels

        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val pad = dp(t.bubblePad)
            setPadding(pad + dp(if (out) 0 else t.inBar), pad, pad + dp(if (out) t.outBar else 0), pad)
            background = BoxDrawable(
                fill = if (out) t.outFill else t.inFill,
                stroke = if (out) t.outStroke else t.inStroke,
                strokeW = dpf((if (out) t.outStrokeW else t.inStrokeW).toFloat()),
                radius = dpf(t.radius.toFloat()),
                cutTopLeft = if (t.cut > 0 && out) dpf(t.cut.toFloat()) else 0f,
                cutBottomRight = if (t.cut > 0 && !out) dpf(t.cut.toFloat()) else 0f,
                barLeft = if (!out) dpf(t.inBar.toFloat()) else 0f,
                barRight = if (out) dpf(t.outBar.toFloat()) else 0f,
                barColor = if (out) t.outBarColor else t.inBarColor,
                shadow = dpf(t.shadow.toFloat()), shadowColor = t.shadowColor,
                gloss = t.gloss && (if (out) t.outFill else t.inFill) != Color.TRANSPARENT,
            )
            if (t.shadow > 0) setPadding(paddingLeft, paddingTop, paddingRight + dp(t.shadow), paddingBottom + dp(t.shadow))
            isLongClickable = true
            setOnLongClickListener { msgMenu(m); true }
        }

        val label = (if (out) t.labelOut else t.labelIn)?.invoke(name, time)
        if (label == null && c.isGroup && !out && t.prefixIn == null) {
            // Em grupo, cada balão mostra quem falou, na cor da personagem.
            box.addView(tv(t, t.fmt(name), size = t.labelSize + 1, color = speaker?.color ?: t.accent, bold = true)
                .apply { setPadding(0, 0, 0, dp(3)) })
        }
        if (label != null) {
            box.addView(tv(t, t.fmt(label), size = t.labelSize,
                color = if (out) t.labelOutColor else t.labelInColor, bold = t.id == Themes.WIN98).apply {
                if (out && t.id == Themes.ALIEN) gravity = Gravity.END
                setPadding(0, 0, 0, dp(3))
            })
        }

        val body = SpannableStringBuilder()
        val prefix = (if (out) t.prefixOut else t.prefixIn)?.invoke(name)
        if (prefix != null) {
            body.append(prefix)
            body.setSpan(ForegroundColorSpan(if (out) t.prefixOutColor else t.prefixInColor),
                0, prefix.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        val start = body.length
        body.append(t.fmt(m.text))
        styleActions(body, start, if (out) t.outText else t.inText)
        val text = tv(t, "", color = if (out) t.outText else t.inText).apply {
            setText(body)
            setTextIsSelectable(false)
            setLineSpacing(0f, if (t.id == Themes.GBC) 1.6f else 1.15f)
            if (out && t.id == Themes.ALIEN) gravity = Gravity.END
            if (t.id == Themes.CRAFT) setShadowLayer(1f, dpf(2f), dpf(2f), 0xFF3F3F3F.toInt())
            if (t.id == Themes.FALLOUT) setShadowLayer(dpf(5f), 0f, 0f, 0x8C3DFF8C.toInt())
            if (t.id == Themes.WIN98) setPadding(dp(12), 0, 0, 0)
        }
        box.addView(text)

        if (t.showTime) {
            box.addView(tv(t, if (out) "$time ✓✓" else time, size = (t.labelSize - 1).coerceAtLeast(9f),
                color = if (out) t.timeOutColor else t.timeInColor).apply {
                setPadding(0, dp(4), 0, 0)
                if (out) gravity = Gravity.END
            })
        }

        val full = if (out) false else t.fullWidthIn
        val outFull = out && (t.id == Themes.WIN98 || t.id == Themes.FALLOUT || t.id == Themes.CRAFT)
        val wrapper = FrameLayout(this).apply {
            setPadding(0, dp(if (t.bubblePad <= 4) 3 else 5), 0, dp(if (t.bubblePad <= 4) 3 else 5))
            layoutParams = AbsListView.LayoutParams(-1, -2)
        }
        val lp = if (full || outFull) FrameLayout.LayoutParams(-1, -2)
        else FrameLayout.LayoutParams(-2, -2, if (out) Gravity.END else Gravity.START)
        if (!full && !outFull) box.minimumWidth = dp(60)
        wrapper.addView(box, lp)
        if (!full && !outFull) {
            // Balões não passam de ~80% da largura.
            text.maxWidth = (sw * 0.78f).toInt() - dp(t.bubblePad * 2 + 24)
        }
        return wrapper
    }
}

/** Fundo de painel com uma linha embaixo (cabeçalho neon, terminal...). */
class LineBottom(private val fill: Int, private val line: Int, private val w: Float) : android.graphics.drawable.Drawable() {
    private val p = android.graphics.Paint()
    override fun draw(c: android.graphics.Canvas) {
        p.color = fill; c.drawRect(bounds, p)
        p.color = line
        c.drawRect(bounds.left.toFloat(), bounds.bottom - w, bounds.right.toFloat(), bounds.bottom.toFloat(), p)
    }
    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(cf: android.graphics.ColorFilter?) {}
    @Deprecated("Deprecated in Java")
    override fun getOpacity() = android.graphics.PixelFormat.OPAQUE
}
