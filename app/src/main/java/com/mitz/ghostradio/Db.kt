package com.mitz.ghostradio

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/** Uma personagem salva como "contato". */
data class Contact(
    var id: Long = 0,
    var name: String = "",
    var status: String = "",
    var persona: String = "",      // "Sobre mim": instruções da personagem
    var memories: String = "",     // coisas que ela nunca pode esquecer
    var greeting: String = "",     // primeira mensagem (opcional)
    var engine: String = Engines.GEMINI,
    var tiredMode: Int = MODE_RANDOM,   // o que fazer quando o sinal acaba
    var stayChance: Int = 50,           // % de chance de ficar acordada no modo aleatório
    var depth: Int = DEPTH_AUTO,
    var theme: String = Themes.CYBER,
    var color: Int = 0xFFFF2A6D.toInt(),
    var avatar: String = "",       // caminho do arquivo da foto, ou vazio
    var summary: String = "",      // resumo invisível do que já aconteceu
    var summarizedUpTo: Long = 0,  // id da última mensagem já resumida
    var sleptOn: String = "",      // dia (horário do Pacífico) em que ela foi dormir
    var lastTs: Long = 0,
    var proactive: Int = PRO_SOMETIMES, // quantas mensagens espontâneas ela manda
    var wallpaper: String = "",         // papel de parede só desta conversa (vazio = o do app)
    var isGroup: Boolean = false,       // v1.2: grupo de personagens
    var members: String = "",           // ids das personagens do grupo, separados por vírgula
    var spontHint: String = "",         // v1.2: sobre o que ela puxa assunto nas espontâneas
    var spontEvery: Int = 120,          // v1.2: de quanto em quanto tempo (minutos, aproximado) ela te chama; 0 = nunca
    var spontNext: Long = 0,            // quando é a próxima "cutucada"
) {
    fun memberIds(): List<Long> = members.split(",").mapNotNull { it.trim().toLongOrNull() }

    companion object {
        const val MODE_REST = 0
        const val MODE_RESERVE = 1
        const val MODE_RANDOM = 2
        const val DEPTH_MEDIUM = 0
        const val DEPTH_HIGH = 1
        const val DEPTH_AUTO = 2
        const val PRO_NEVER = 0
        const val PRO_RARE = 1
        const val PRO_SOMETIMES = 2
        const val PRO_CLINGY = 3
    }
}

/**
 * role: "user", "ai" ou "sys" (linhas de status que a IA nunca vê).
 * kind: "" normal, "spont" (mensagem espontânea dela), "sticker" (text = descrição, attach = imagem).
 */
data class Msg(
    val id: Long,
    val contactId: Long,
    val role: String,
    val text: String,
    val ts: Long,
    val kind: String = "",
    val attach: String = "",
    val speaker: Long = 0,   // em grupo: qual personagem falou
)

data class Sticker(val id: Long, val path: String, val description: String)

class Db private constructor(ctx: Context) : SQLiteOpenHelper(ctx, "ghostradio.db", null, 3) {

    companion object {
        @Volatile private var inst: Db? = null
        fun get(ctx: Context): Db = inst ?: synchronized(this) {
            inst ?: Db(ctx.applicationContext).also { inst = it }
        }
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE contacts(
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                name TEXT, status TEXT, persona TEXT, memories TEXT, greeting TEXT,
                engine TEXT, tired_mode INTEGER, stay_chance INTEGER, depth INTEGER,
                theme TEXT, color INTEGER, avatar TEXT, summary TEXT,
                summarized_up_to INTEGER, slept_on TEXT, last_ts INTEGER)"""
        )
        db.execSQL(
            """CREATE TABLE messages(
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                contact_id INTEGER, role TEXT, text TEXT, ts INTEGER)"""
        )
        db.execSQL("CREATE INDEX idx_msg_contact ON messages(contact_id, id)")
        upgradeTo2(db)
        upgradeTo3(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) upgradeTo2(db)
        if (oldVersion < 3) upgradeTo3(db)
    }

    /** v1.2: grupos e assunto das espontâneas. */
    private fun upgradeTo3(db: SQLiteDatabase) {
        db.execSQL("ALTER TABLE contacts ADD COLUMN is_group INTEGER DEFAULT 0")
        db.execSQL("ALTER TABLE contacts ADD COLUMN members TEXT DEFAULT ''")
        db.execSQL("ALTER TABLE contacts ADD COLUMN spont_hint TEXT DEFAULT ''")
        db.execSQL("ALTER TABLE messages ADD COLUMN speaker INTEGER DEFAULT 0")
        db.execSQL("ALTER TABLE contacts ADD COLUMN spont_every INTEGER DEFAULT 120")
        db.execSQL("ALTER TABLE contacts ADD COLUMN spont_next INTEGER DEFAULT 0")
        // Converte a frequência antiga (raramente/às vezes/grudenta) em intervalo aproximado.
        db.execSQL("UPDATE contacts SET spont_every = CASE proactive WHEN 0 THEN 0 WHEN 1 THEN 480 WHEN 3 THEN 60 ELSE 180 END")
    }

    /** v1.1: mensagens espontâneas, papel de parede por conversa e figurinhas. */
    private fun upgradeTo2(db: SQLiteDatabase) {
        db.execSQL("ALTER TABLE contacts ADD COLUMN proactive INTEGER DEFAULT 2")
        db.execSQL("ALTER TABLE contacts ADD COLUMN wallpaper TEXT DEFAULT ''")
        db.execSQL("ALTER TABLE messages ADD COLUMN kind TEXT DEFAULT ''")
        db.execSQL("ALTER TABLE messages ADD COLUMN attach TEXT DEFAULT ''")
        db.execSQL("CREATE TABLE stickers(id INTEGER PRIMARY KEY AUTOINCREMENT, path TEXT, description TEXT)")
    }

    // ---------- contatos ----------

    private fun Cursor.str(c: String) = getString(getColumnIndexOrThrow(c)) ?: ""
    private fun Cursor.int(c: String) = getInt(getColumnIndexOrThrow(c))
    private fun Cursor.long(c: String) = getLong(getColumnIndexOrThrow(c))

    private fun Cursor.toContact() = Contact(
        id = long("id"), name = str("name"), status = str("status"), persona = str("persona"),
        memories = str("memories"), greeting = str("greeting"), engine = str("engine"),
        tiredMode = int("tired_mode"), stayChance = int("stay_chance"), depth = int("depth"),
        theme = str("theme"), color = int("color"), avatar = str("avatar"),
        summary = str("summary"), summarizedUpTo = long("summarized_up_to"),
        sleptOn = str("slept_on"), lastTs = long("last_ts"),
        proactive = int("proactive"), wallpaper = str("wallpaper"),
        isGroup = int("is_group") == 1, members = str("members"), spontHint = str("spont_hint"),
        spontEvery = int("spont_every"), spontNext = long("spont_next"),
    )

    private fun Contact.values() = ContentValues().apply {
        put("name", name); put("status", status); put("persona", persona)
        put("memories", memories); put("greeting", greeting); put("engine", engine)
        put("tired_mode", tiredMode); put("stay_chance", stayChance); put("depth", depth)
        put("theme", theme); put("color", color); put("avatar", avatar)
        put("summary", summary); put("summarized_up_to", summarizedUpTo)
        put("slept_on", sleptOn); put("last_ts", lastTs)
        put("proactive", proactive); put("wallpaper", wallpaper)
        put("is_group", if (isGroup) 1 else 0); put("members", members); put("spont_hint", spontHint)
        put("spont_every", spontEvery); put("spont_next", spontNext)
    }

    fun contacts(): List<Contact> {
        val out = ArrayList<Contact>()
        readableDatabase.rawQuery("SELECT * FROM contacts ORDER BY last_ts DESC, id DESC", null).use {
            while (it.moveToNext()) out.add(it.toContact())
        }
        return out
    }

    fun contact(id: Long): Contact? =
        readableDatabase.rawQuery("SELECT * FROM contacts WHERE id=?", arrayOf(id.toString())).use {
            if (it.moveToFirst()) it.toContact() else null
        }

    fun save(c: Contact): Long {
        return if (c.id == 0L) {
            c.id = writableDatabase.insert("contacts", null, c.values()); c.id
        } else {
            writableDatabase.update("contacts", c.values(), "id=?", arrayOf(c.id.toString())); c.id
        }
    }

    fun deleteContact(id: Long) {
        writableDatabase.delete("messages", "contact_id=?", arrayOf(id.toString()))
        writableDatabase.delete("contacts", "id=?", arrayOf(id.toString()))
    }

    // ---------- mensagens ----------

    private fun Cursor.toMsg() = Msg(long("id"), long("contact_id"), str("role"), str("text"), long("ts"),
        str("kind"), str("attach"), long("speaker"))

    fun addMsg(contactId: Long, role: String, text: String, kind: String = "", attach: String = "", speaker: Long = 0): Msg {
        val ts = System.currentTimeMillis()
        val id = writableDatabase.insert("messages", null, ContentValues().apply {
            put("contact_id", contactId); put("role", role); put("text", text); put("ts", ts)
            put("kind", kind); put("attach", attach); put("speaker", speaker)
        })
        writableDatabase.execSQL("UPDATE contacts SET last_ts=? WHERE id=?", arrayOf<Any>(ts, contactId))
        return Msg(id, contactId, role, text, ts, kind, attach, speaker)
    }

    fun messages(contactId: Long): List<Msg> {
        val out = ArrayList<Msg>()
        readableDatabase.rawQuery(
            "SELECT * FROM messages WHERE contact_id=? ORDER BY id", arrayOf(contactId.toString())
        ).use { while (it.moveToNext()) out.add(it.toMsg()) }
        return out
    }

    fun lastMsg(contactId: Long): Msg? = readableDatabase.rawQuery(
        "SELECT * FROM messages WHERE contact_id=? AND role!='sys' ORDER BY id DESC LIMIT 1",
        arrayOf(contactId.toString())
    ).use { if (it.moveToFirst()) it.toMsg() else null }

    fun editMsg(id: Long, text: String) {
        writableDatabase.update("messages", ContentValues().apply { put("text", text) }, "id=?", arrayOf(id.toString()))
    }

    fun deleteMsg(id: Long) {
        writableDatabase.delete("messages", "id=?", arrayOf(id.toString()))
    }

    fun clearChat(contactId: Long) {
        writableDatabase.delete("messages", "contact_id=?", arrayOf(contactId.toString()))
        writableDatabase.execSQL(
            "UPDATE contacts SET summary='', summarized_up_to=0 WHERE id=?", arrayOf<Any>(contactId)
        )
    }

    // ---------- figurinhas ----------

    fun stickers(): List<Sticker> {
        val out = ArrayList<Sticker>()
        readableDatabase.rawQuery("SELECT * FROM stickers ORDER BY id DESC", null).use {
            while (it.moveToNext()) out.add(Sticker(it.long("id"), it.str("path"), it.str("description")))
        }
        return out
    }

    fun addSticker(path: String, description: String): Long =
        writableDatabase.insert("stickers", null, ContentValues().apply {
            put("path", path); put("description", description)
        })

    fun updateSticker(id: Long, description: String) {
        writableDatabase.update("stickers", ContentValues().apply { put("description", description) },
            "id=?", arrayOf(id.toString()))
    }

    fun deleteSticker(id: Long) {
        writableDatabase.delete("stickers", "id=?", arrayOf(id.toString()))
    }
}
