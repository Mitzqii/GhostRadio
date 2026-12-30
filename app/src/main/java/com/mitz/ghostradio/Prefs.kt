package com.mitz.ghostradio

import android.content.Context
import android.content.SharedPreferences
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Ajustes gerais + contador da cota de cada motor. */
class Prefs(ctx: Context) {
    private val p: SharedPreferences = ctx.getSharedPreferences("ghostradio", Context.MODE_PRIVATE)

    companion object {
        /** As cotas grátis zeram à meia-noite do horário do Pacífico. */
        val QUOTA_ZONE: ZoneId = ZoneId.of("America/Los_Angeles")
        fun today(): String = LocalDate.now(QUOTA_ZONE).toString()

        /** Hora local (do celular) em que a cota volta, tipo "05:00". */
        fun resetTimeLocal(): String {
            val nextMidnight = LocalDate.now(QUOTA_ZONE).plusDays(1).atStartOfDay(QUOTA_ZONE)
            return nextMidnight.withZoneSameInstant(ZoneId.systemDefault())
                .format(DateTimeFormatter.ofPattern("HH:mm"))
        }
    }

    private fun s(k: String, d: String) = p.getString(k, d) ?: d
    private fun put(k: String, v: String) = p.edit().putString(k, v).apply()
    private fun i(k: String, d: Int) = p.getInt(k, d)
    private fun puti(k: String, v: Int) = p.edit().putInt(k, v).apply()

    var geminiKey: String get() = s("gemini_key", ""); set(v) = put("gemini_key", v.trim())
    var geminiModel: String get() = s("gemini_model", "gemini-4-hydrogen"); set(v) = put("gemini_model", v.trim())
    var geminiLimit: Int get() = i("gemini_limit", 100); set(v) = puti("gemini_limit", v)

    var groqKey: String get() = s("groq_key", ""); set(v) = put("groq_key", v.trim())
    var groqModel: String get() = s("groq_model", "qwen/qwen3.8-27b"); set(v) = put("groq_model", v.trim())
    var groqLimit: Int get() = i("groq_limit", 300); set(v) = puti("groq_limit", v)
    var groqMaxTokens: Int get() = i("groq_max", 600); set(v) = puti("groq_max", v)

    var userName: String get() = s("user_name", "Você"); set(v) = put("user_name", v.trim())
    var profile: String get() = s("profile", ""); set(v) = put("profile", v)
    var replyStyle: String
        get() = s("reply_style", "curtas, no máximo 3 ou 4 frases por fala")
        set(v) = put("reply_style", v.trim())
    var appTheme: String get() = s("app_theme", Themes.CYBER); set(v) = put("app_theme", v)

    fun key(engine: String) = if (engine == Engines.GROQ) groqKey else geminiKey
    fun limit(engine: String) = if (engine == Engines.GROQ) groqLimit else geminiLimit

    // ---------- cota ----------

    /** A cota grátis é por modelo: trocar de modelo começa um contador novo. */
    private fun model(engine: String) = if (engine == Engines.GROQ) groqModel else geminiModel
    private fun qk(engine: String) = "${engine}_${model(engine)}_${today()}"

    fun used(engine: String): Int = i("used_${qk(engine)}", 0)

    fun countUse(engine: String) {
        val k = "used_${qk(engine)}"
        p.edit().putInt(k, p.getInt(k, 0) + 1).apply()
    }

    /** Quantas mensagens ainda cabem hoje nesse motor. */
    fun remaining(engine: String): Int {
        if (isExhausted(engine)) return 0
        return (limit(engine) - used(engine)).coerceAtLeast(0)
    }

    fun signal(engine: String): Float {
        val lim = limit(engine).coerceAtLeast(1)
        return (remaining(engine).toFloat() / lim).coerceIn(0f, 1f)
    }

    /** O servidor disse que a cota do dia acabou: confia nele, mesmo se a conta local discordar. */
    fun markExhausted(engine: String) {
        put("exhausted_$engine", qk(engine))
        // Aprende o limite de verdade: se o servidor fechou antes do número configurado, ajusta.
        val u = used(engine)
        if (u in 5 until limit(engine)) {
            if (engine == Engines.GROQ) groqLimit = u else geminiLimit = u
        }
    }
    fun isExhausted(engine: String) = s("exhausted_$engine", "") == qk(engine)

    fun hasKey(engine: String) = key(engine).isNotBlank()

    // ---------- v1.1 ----------

    /** Horário de silêncio: nada de mensagem espontânea entre quietStart e quietEnd (horas do celular). */
    var quietStart: Int get() = i("quiet_start", 23); set(v) = puti("quiet_start", v.coerceIn(0, 23))
    var quietEnd: Int get() = i("quiet_end", 8); set(v) = puti("quiet_end", v.coerceIn(0, 23))
    var wallpaper: String get() = s("wallpaper", ""); set(v) = put("wallpaper", v)
    /** v1.6: o humor calculado pelo app influencia o jeito da personagem falar. */
    var moodAffects: Boolean get() = p.getBoolean("mood_affects", true); set(v) = p.edit().putBoolean("mood_affects", v).apply()

    fun isQuietNow(): Boolean {
        val h = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
        val a = quietStart; val b = quietEnd
        return if (a == b) false else if (a < b) h in a until b else (h >= a || h < b)
    }

    /** Quantas espontâneas essa personagem já mandou hoje (dia local). */
    fun spontToday(contactId: Long): Int = i("spont_${contactId}_${java.time.LocalDate.now()}", 0)
    fun countSpont(contactId: Long) {
        val k = "spont_${contactId}_${java.time.LocalDate.now()}"
        p.edit().putInt(k, p.getInt(k, 0) + 1).apply()
    }
}
