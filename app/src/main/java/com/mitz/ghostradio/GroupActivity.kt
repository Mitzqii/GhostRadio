package com.mitz.ghostradio

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.widget.CheckBox
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/** Criar/editar um grupo: nome, foto, quem participa, tema e papel de parede. */
class GroupActivity : Activity() {
    private lateinit var db: Db
    private lateinit var t: GTheme
    private var g = Contact(isGroup = true, spontEvery = 0)
    private var pendingAvatar: String? = null
    private var pendingWall: String? = null

    private lateinit var name: EditText
    private lateinit var theme: Chips
    private lateinit var colorChips: Chips
    private lateinit var avatar: AvatarView
    private lateinit var wallLabel: TextView
    private var summary: EditText? = null
    private val checks = ArrayList<Pair<Long, CheckBox>>()

    private val palette = listOf(
        0xFFFF2A6D, 0xFF00B8C4, 0xFF7B4DFF, 0xFF3DBE5A, 0xFFFF8C1A, 0xFF2F6FE0, 0xFF8A3A2A, 0xFF555555,
    ).map { it.toInt() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        db = Db.get(this)
        t = Themes.get(Prefs(this).appTheme)
        styleBars(t)
        val id = intent.getLongExtra("id", 0)
        if (id != 0L) db.contact(id)?.let { g = it }
        g.isGroup = true
        build()
    }

    private fun section(col: LinearLayout, title: String, help: String? = null) {
        col.addView(tv(t, t.fmt(title), size = (t.textSize * 0.85f).coerceIn(10f, 15f), color = t.accent, bold = true)
            .apply { setPadding(0, dp(18), 0, dp(4)) })
        if (help != null) col.addView(tv(t, help, size = t.labelSize.coerceAtLeast(10f), color = t.sub)
            .apply { setPadding(0, 0, 0, dp(6)) })
    }

    private fun LinearLayout.children() = (0 until childCount).map { getChildAt(it) }

    private fun build() {
        val scroll = ScrollView(this).apply { background = BgDrawable(t, resources.displayMetrics.density) }
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(16), dp(16), dp(40)) }
        scroll.addView(col)

        col.addView(tv(t, t.fmt(if (g.id == 0L) "Novo grupo" else "Editar grupo"), size = t.textSize * 1.3f, color = t.text, bold = true))

        val avRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        avatar = AvatarView(this, Themes.get(g.theme).avatarShape, 72).apply {
            set(g.name.ifBlank { "#" }, g.color, Avatars.load(g.avatar))
        }
        avRow.addView(avatar)
        avRow.addView(button(t, "Foto") {
            startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply { addCategory(Intent.CATEGORY_OPENABLE); type = "image/*" }, 7)
        }, LinearLayout.LayoutParams(-2, dp(48)).apply { marginStart = dp(14) })
        col.addView(avRow, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(14) })

        section(col, "Nome do grupo")
        name = field(t, "ex.: Esquadrão YoRHa", g.name)
        col.addView(name)

        section(col, "Quem participa", "Cada personagem responde com a própria personalidade, memória e motor. Chama alguém pelo nome pra ela responder; senão, uma (às vezes duas) responde no sorteio.")
        val chosen = g.memberIds().toSet()
        val people = db.contacts().filter { !it.isGroup }
        if (people.isEmpty()) col.addView(tv(t, "Cria umas personagens primeiro.", color = t.sub))
        people.forEach { p ->
            val cb = CheckBox(this).apply {
                text = p.name
                isChecked = p.id in chosen
                setTextColor(t.text)
                typeface = t.typeface(context)
                textSize = (t.textSize * 0.95f).coerceIn(10f, 17f)
                minHeight = dp(48)
                buttonTintList = android.content.res.ColorStateList.valueOf(t.accent)
            }
            checks.add(p.id to cb)
            col.addView(cb)
        }

        section(col, "Tema do grupo")
        theme = Chips(this, t, Themes.all.map { it.id to it.name }, g.theme) { refreshAvatar() }
        theme.view.children().forEach { (it.layoutParams as LinearLayout.LayoutParams).apply { width = -2; weight = 0f } }
        col.addView(HorizontalScrollView(this).apply { addView(theme.view); isHorizontalScrollBarEnabled = false })

        section(col, "Cor (sem foto)")
        colorChips = Chips(this, t, palette.mapIndexed { i, _ -> i.toString() to "●" },
            palette.indexOf(g.color).coerceAtLeast(0).toString()) { refreshAvatar() }
        colorChips.view.children().forEachIndexed { i, v -> (v as TextView).setTextColor(palette[i]) }
        col.addView(colorChips.view)

        section(col, "Papel de parede do grupo", "Vazio = usa o do app.")
        wallLabel = tv(t, "", size = t.labelSize.coerceAtLeast(11f), color = t.sub)
        val wallRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        wallRow.addView(button(t, "Escolher") {
            startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply { addCategory(Intent.CATEGORY_OPENABLE); type = "image/*" }, 8)
        }, LinearLayout.LayoutParams(0, dp(48), 1f))
        wallRow.addView(button(t, "Usar o do app") { pendingWall = ""; updateWall() },
            LinearLayout.LayoutParams(0, dp(48), 1f).apply { marginStart = dp(8) })
        col.addView(wallRow)
        col.addView(wallLabel.apply { setPadding(0, dp(6), 0, 0) })
        updateWall()

        if (g.id != 0L) {
            section(col, "Resumo invisível", "O que o grupo lembra das conversas antigas.")
            summary = field(t, "(vazio até a conversa ficar grande)", g.summary, lines = 4).also { col.addView(it) }
        }

        col.addView(button(t, "SALVAR") { save() }, LinearLayout.LayoutParams(-1, dp(52)).apply { topMargin = dp(26) })
        if (g.id != 0L) col.addView(button(t, "Apagar grupo") { confirmDelete() },
            LinearLayout.LayoutParams(-1, dp(48)).apply { topMargin = dp(12) })
        setContentView(scroll)
    }

    private fun updateWall() {
        val w = pendingWall ?: g.wallpaper
        wallLabel.text = if (w.isBlank()) "Usando o papel de parede do app" else "Papel de parede próprio ✓"
    }

    private fun currentColor() = palette[colorChips.value.toIntOrNull() ?: 0]

    private fun refreshAvatar() {
        val parent = avatar.parent as LinearLayout
        val idx = parent.indexOfChild(avatar)
        parent.removeView(avatar)
        avatar = AvatarView(this, Themes.get(theme.value).avatarShape, 72)
        avatar.set(name.text.toString().ifBlank { "#" }, currentColor(), Avatars.load(pendingAvatar ?: g.avatar))
        parent.addView(avatar, idx)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK) return
        val uri = data?.data ?: return
        if (requestCode == 7) {
            val p = Avatars.import(this, uri, "g${g.id}")
            if (p == null) Toast.makeText(this, "Não deu pra abrir essa imagem", Toast.LENGTH_SHORT).show()
            else { pendingAvatar = p; refreshAvatar() }
        } else if (requestCode == 8) {
            val p = Avatars.import(this, uri, "wallg${g.id}", max = 1600, folder = "walls")
            if (p == null) Toast.makeText(this, "Não deu pra abrir essa imagem", Toast.LENGTH_SHORT).show()
            else { pendingWall = p; updateWall() }
        }
    }

    private fun save() {
        val n = name.text.toString().trim()
        if (n.isEmpty()) { Toast.makeText(this, "Dá um nome pro grupo", Toast.LENGTH_SHORT).show(); return }
        val ids = checks.filter { it.second.isChecked }.map { it.first }
        if (ids.isEmpty()) { Toast.makeText(this, "Escolhe pelo menos uma personagem", Toast.LENGTH_SHORT).show(); return }
        val isNew = g.id == 0L
        g.name = n
        g.members = ids.joinToString(",")
        g.theme = theme.value
        g.color = currentColor()
        g.spontEvery = 0
        pendingAvatar?.let { g.avatar = it }
        pendingWall?.let { g.wallpaper = it }
        summary?.let { g.summary = it.text.toString().trim() }
        if (isNew) g.lastTs = System.currentTimeMillis()
        db.save(g)
        if (isNew) startActivity(Intent(this, ChatActivity::class.java).putExtra("id", g.id))
        finish()
    }

    private fun confirmDelete() {
        AlertDialog.Builder(this)
            .setMessage("Apagar o grupo ${g.name} e a conversa dele? As personagens continuam salvas.")
            .setPositiveButton("Apagar") { _, _ ->
                db.deleteContact(g.id)
                finishAffinity()
                startActivity(Intent(this, MainActivity::class.java))
            }
            .setNegativeButton("Cancelar", null).show()
    }
}
