package com.mitz.ghostradio

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Uma fala do histórico no formato neutro: role "user" ou "ai". */
data class Turn(val role: String, val text: String)

sealed class Reply {
    data class Ok(val text: String) : Reply()
    /** Cota do dia acabou nesse motor. */
    object DayOver : Reply()
    /** Limite por minuto: é só esperar um pouco. waitSec é o que o servidor sugeriu (ou um palpite). */
    data class Busy(val waitSec: Int, val overloaded: Boolean = false) : Reply()
    data class Fail(val message: String) : Reply()
}

/** Os dois "motores": Gemini (Google) e Groq. Só HTTP puro, sem bibliotecas. */
object Engines {
    const val GEMINI = "gemini"
    const val GROQ = "groq"

    fun label(engine: String) = if (engine == GROQ) "Groq" else "Gemini"
    fun other(engine: String) = if (engine == GROQ) GEMINI else GROQ

    fun ask(
        prefs: Prefs, engine: String, system: String, turns: List<Turn>,
        high: Boolean = false, maxTokens: Int? = null,
    ): Reply = try {
        if (engine == GROQ) groq(prefs, system, turns, high, maxTokens)
        else gemini(prefs, system, turns, high, maxTokens)
    } catch (e: java.net.SocketTimeoutException) {
        // Demorou demais pra responder: quase sempre é servidor sobrecarregado.
        Reply.Busy(5, overloaded = true)
    } catch (e: java.io.IOException) {
        // Internet piscou (Wi-Fi fraco, troca pro 4G...): trata como chiado e tenta de novo.
        Reply.Busy(4)
    } catch (e: Exception) {
        Reply.Fail("sem conexão (${e.javaClass.simpleName})")
    }

    // ---------------- Gemini ----------------

    private fun gemini(prefs: Prefs, system: String, turns: List<Turn>, high: Boolean, maxTokens: Int?): Reply {
        val model = prefs.geminiModel.ifBlank { "gemini-4-hydrogen" }
        val contents = JSONArray()
        // O Gemini quer a conversa começando pelo usuário e alternando os papéis.
        val merged = mergeSameRole(turns)
        if (merged.isEmpty() || merged.first().role != "user") {
            contents.put(part("user", "(a conversa continua)"))
        }
        merged.forEach { contents.put(part(if (it.role == "user") "user" else "model", it.text)) }

        fun body(withThinking: Boolean): JSONObject {
            val cfg = JSONObject()
                .put("temperature", 1.0)
                .put("maxOutputTokens", maxTokens ?: 4096)
            // Igual ao teste no AI Studio: pensa pouco (rápido e solto); capricha só quando pedido.
            if (withThinking) cfg.put("thinkingConfig", JSONObject().put("thinkingLevel", if (high) "high" else "low"))
            return JSONObject()
                .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", system))))
                .put("contents", contents)
                .put("generationConfig", cfg)
        }

        val url = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent"
        val auth = mapOf("x-goog-api-key" to prefs.geminiKey)
        var (code, text, retryAfter) = post(url, auth, body(true))
        // Modelo que não aceita o ajuste de pensamento: tenta de novo sem ele.
        if (code == 400 && text.contains("thinking", ignoreCase = true)) {
            val r = post(url, auth, body(false)); code = r.first; text = r.second; retryAfter = r.third
        }
        if (code == 429) return if (isDaily(text)) Reply.DayOver else Reply.Busy(retryAfter ?: 20)
        if (code == 500 || code == 502 || code == 503 || code == 504) return Reply.Busy(retryAfter ?: 8, overloaded = true)
        if (code !in 200..299) return Reply.Fail("Gemini $code: ${errMsg(text)}")

        val json = JSONObject(text)
        val cand = json.optJSONArray("candidates")?.optJSONObject(0)
            ?: return Reply.Fail("Gemini não respondeu (talvez bloqueado pelo filtro)")
        val parts = cand.optJSONObject("content")?.optJSONArray("parts") ?: JSONArray()
        val sb = StringBuilder()
        for (i in 0 until parts.length()) {
            val pt = parts.getJSONObject(i)
            if (pt.optBoolean("thought", false)) continue   // pensamento escondido não vai pra tela
            sb.append(pt.optString("text", ""))
        }
        val out = sb.toString().trim()
        if (out.isEmpty()) {
            val reason = cand.optString("finishReason", "")
            return Reply.Fail(if (reason == "SAFETY" || reason == "PROHIBITED_CONTENT")
                "o Gemini bloqueou essa resposta" else "resposta vazia ($reason)")
        }
        return Reply.Ok(out)
    }

    private fun part(role: String, text: String) = JSONObject()
        .put("role", role)
        .put("parts", JSONArray().put(JSONObject().put("text", text)))

    // ---------------- Groq ----------------

    private fun groq(prefs: Prefs, system: String, turns: List<Turn>, high: Boolean, maxTokens: Int?): Reply {
        val model = prefs.groqModel.ifBlank { "qwen/qwen3.8-27b" }
        val msgs = JSONArray().put(JSONObject().put("role", "system").put("content", system))
        mergeSameRole(turns).forEach {
            msgs.put(JSONObject().put("role", if (it.role == "user") "user" else "assistant").put("content", it.text))
        }

        fun body(withReasoning: Boolean): JSONObject {
            val b = JSONObject()
                .put("model", model)
                .put("messages", msgs)
                .put("temperature", 1.05)
                .put("max_completion_tokens", maxTokens ?: prefs.groqMaxTokens)
            if (withReasoning) {
                b.put("reasoning_effort", if (high) "high" else "medium")
                if (model.contains("qwen")) b.put("reasoning_format", "hidden")
            }
            return b
        }

        val url = "https://api.groq.com/openai/v1/chat/completions"
        val auth = mapOf("Authorization" to "Bearer ${prefs.groqKey}")
        var (code, text, retryAfter) = post(url, auth, body(true))
        // Alguns modelos não aceitam o ajuste de raciocínio: tenta de novo sem ele.
        if (code == 400 && text.contains("reasoning", ignoreCase = true)) {
            val r = post(url, auth, body(false)); code = r.first; text = r.second; retryAfter = r.third
        }
        if (code == 429) return if (isDaily(text)) Reply.DayOver else Reply.Busy(retryAfter ?: 20)
        if (code == 500 || code == 502 || code == 503 || code == 504) return Reply.Busy(retryAfter ?: 8, overloaded = true)
        if (code == 413 || (code == 400 && text.contains("too large", true))) {
            return Reply.Busy(retryAfter ?: 30)
        }
        if (code !in 200..299) return Reply.Fail("Groq $code: ${errMsg(text)}")

        val content = JSONObject(text).optJSONArray("choices")?.optJSONObject(0)
            ?.optJSONObject("message")?.optString("content", "") ?: ""
        val out = stripThinking(content).trim()
        return if (out.isEmpty()) Reply.Fail("resposta vazia") else Reply.Ok(out)
    }

    /** Alguns modelos mandam o raciocínio entre <think>...</think>: isso nunca aparece pra você. */
    fun stripThinking(s: String): String =
        s.replace(Regex("(?s)<think>.*?</think>"), "").replace(Regex("(?s)^.*?</think>"), "")

    // ---------------- comum ----------------

    private fun mergeSameRole(turns: List<Turn>): List<Turn> {
        val out = ArrayList<Turn>()
        for (t in turns) {
            if (t.text.isBlank()) continue
            val last = out.lastOrNull()
            if (last != null && last.role == t.role) out[out.size - 1] = Turn(t.role, last.text + "\n" + t.text)
            else out.add(t)
        }
        return out
    }

    /** Distingue "acabou o dia" de "calma, espera um minuto" lendo a mensagem de erro. */
    private fun isDaily(text: String): Boolean {
        val t = text.lowercase()
        return t.contains("perday") || t.contains("per day") || t.contains("(rpd)") ||
            t.contains("(tpd)") || t.contains("daily") || t.contains("requests per day") ||
            t.contains("tokens per day")
    }

    private fun errMsg(text: String): String = try {
        val e = JSONObject(text).opt("error")
        when (e) {
            is JSONObject -> e.optString("message", text)
            is JSONArray -> e.optJSONObject(0)?.optString("message", text) ?: text
            else -> text
        }
    } catch (_: Exception) { text }.take(220)

    private fun post(url: String, headers: Map<String, String>, body: JSONObject): Triple<Int, String, Int?> {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.requestMethod = "POST"
            c.connectTimeout = 20000
            c.readTimeout = 60000
            c.doOutput = true
            c.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
            c.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val code = c.responseCode
            val stream = if (code in 200..299) c.inputStream else (c.errorStream ?: c.inputStream)
            val text = stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val retry = c.getHeaderField("retry-after")?.toDoubleOrNull()?.let { Math.ceil(it).toInt() }
            return Triple(code, text, retry)
        } finally {
            c.disconnect()
        }
    }
}
