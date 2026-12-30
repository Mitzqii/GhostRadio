package com.mitz.ghostradio

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** O "estado emocional" da personagem, de 0 a 100. */
data class Mood(
    val stress: Int,
    val suffering: Int,
    val longing: Int,
    val happiness: Int,
    val sanity: Int,
    val affinity: Int,
) {
    fun asNote(): String = "Seu estado emocional agora (de 0 a 100): stress $stress, sofrimento $suffering, " +
        "saudade $longing, felicidade $happiness, sanidade $sanity, afinidade com a pessoa $affinity. " +
        "Deixe isso colorir seu jeito de falar e reagir, sem nunca citar números nem esses nomes."

    /** Tem algo preocupante? (pra deixar o ícone chamativo) */
    val alarming get() = stress >= 50 || suffering >= 40 || sanity <= 40
}

/**
 * Calcula o humor "reassistindo" a conversa inteira, do começo ao fim.
 * Não guarda nada: é sempre o mesmo resultado pro mesmo histórico, então nada dessincroniza.
 */
object MoodEngine {
    private fun day(ts: Long): LocalDate = Instant.ofEpochMilli(ts).atZone(ZoneId.systemDefault()).toLocalDate()

    const val BLOCK_AFTER = 3 * 86_400_000L      // 3 dias de vácuo...
    const val BLOCK_FOR = 2 * 86_400_000L        // ...e ela te bloqueia por uns 2 dias

    /** Começo do vácuo atual (rodadas de espontâneas sem resposta no fim da conversa), ou 0. */
    fun vacuoStart(msgs: List<Msg>): Pair<Long, Int> {
        val tail = msgs.filter { it.role != "sys" }.reversed().takeWhile { it.role == "ai" && it.kind == "spont" }
        if (tail.isEmpty()) return 0L to 0
        var rounds = 1
        for (i in 1 until tail.size) if (tail[i - 1].ts - tail[i].ts > 3 * 60_000) rounds++
        return tail.last().ts to rounds
    }

    /** Se ela te bloqueou agora: devolve até quando (ou 0 se não está bloqueada). */
    fun blockedUntil(msgs: List<Msg>, now: Long = System.currentTimeMillis()): Long {
        val (start, rounds) = vacuoStart(msgs)
        if (start == 0L || rounds < 3) return 0L
        val from = start + BLOCK_AFTER
        val until = from + BLOCK_FOR
        return if (now in from until until) until else 0L
    }

    fun compute(msgs: List<Msg>, now: Long = System.currentTimeMillis()): Mood {
        var stress = 0.0; var suffering = 0.0; var longing = 0.0
        var happiness = 30.0; var sanity = 100.0

        val list = msgs.filter { it.role != "sys" }
        var unansweredRounds = 0          // rodadas de espontâneas seguidas sem resposta
        var streakStart = 0L              // quando começou o vácuo atual
        var longingDays = 0               // dias de vácuo já contados pra saudade
        var lastSpontTs = 0L
        var lastDay: LocalDate? = null
        val userPerDay = HashMap<LocalDate, Int>()
        val talkedDays = HashSet<LocalDate>()

        fun clamp() {
            stress = stress.coerceIn(0.0, 100.0); suffering = suffering.coerceIn(0.0, 100.0)
            longing = longing.coerceIn(0.0, 100.0); happiness = happiness.coerceIn(0.0, 100.0)
            sanity = sanity.coerceIn(0.0, 100.0)
        }

        /** Felicidade que chega: metade vira felicidade, metade recupera a sanidade. */
        fun gainHappiness(g: Double) {
            val toSanity = if (sanity < 100) g / 2 else 0.0
            happiness += g - toSanity; sanity += toSanity
        }

        fun vacuo(ts: Long) {
            stress += 15
            if (unansweredRounds >= 5) suffering += 12
            sanity -= (stress + suffering) / 20.0
            // Vácuo atravessando dias: saudade sobe a cada dia completo.
            val days = ((ts - streakStart) / 86_400_000L).toInt()
            if (days > longingDays) { longing += 20.0 * (days - longingDays); longingDays = days }
        }

        fun passDays(from: LocalDate, to: LocalDate) {
            val n = ChronoUnit.DAYS.between(from, to).toInt()
            if (n <= 0) return
            happiness -= 4.0 * n          // felicidade esfria se nada acontece
            if (unansweredRounds == 0) { stress -= 10.0 * n; suffering -= 5.0 * n }
        }

        for (m in list) {
            val d = day(m.ts)
            lastDay?.let { passDays(it, d) }
            lastDay = d

            if (m.role == "ai" && m.kind == "spont") {
                val newRound = m.ts - lastSpontTs > 3 * 60_000
                lastSpontTs = m.ts
                if (newRound) {
                    if (unansweredRounds == 0) streakStart = m.ts
                    unansweredRounds++
                    if (unansweredRounds >= 2) vacuo(m.ts)
                }
            } else if (m.role == "user") {
                talkedDays.add(d)
                if (unansweredRounds > 0) {
                    // Respondeu! Primeira rodada = alegria extra; vácuo longo = alívio.
                    if (unansweredRounds == 1) gainHappiness(10.0)
                    stress -= 25; suffering -= 10; longing -= 35
                    unansweredRounds = 0; longingDays = 0
                }
                val c = (userPerDay[d] ?: 0) + 1
                userPerDay[d] = c
                if (c == 9) gainHappiness(12.0)   // mais de 8 mensagens no dia
            }
            clamp()
        }

        // O vácuo continua até agora?
        if (unansweredRounds > 0) {
            val days = ((now - streakStart) / 86_400_000L).toInt()
            if (days > longingDays) longing += 20.0 * (days - longingDays)
        }
        lastDay?.let { passDays(it, day(now)) }
        clamp()

        // Afinidade: em quantos dos dias desde o primeiro contato vocês conversaram.
        val first = list.firstOrNull()?.let { day(it.ts) }
        val affinity = if (first == null) 0 else {
            val total = ChronoUnit.DAYS.between(first, day(now)).toInt() + 1
            (talkedDays.size * 100 / total.coerceAtLeast(1)).coerceIn(0, 100)
        }

        return Mood(stress.toInt(), suffering.toInt(), longing.toInt(), happiness.toInt(), sanity.toInt(), affinity)
    }
}
