package com.mitz.ghostradio

import android.content.Context
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

sealed class Outcome {
    data class Sent(val count: Int) : Outcome()
    /** Ela saiu da frequência (cota acabou) e só volta quando a cota zerar. */
    object Asleep : Outcome()
    data class Busy(val waitSec: Int) : Outcome()
    data class Error(val message: String) : Outcome()
}

/**
 * O "diretor de cena": decide qual motor usar, monta o pacote invisível
 * (personagem + memórias + resumo + mensagens recentes + bilhetinhos de bastidor),
 * resume o passado quando a mesa enche e cuida da hora de dormir.
 */
class Brain(private val ctx: Context) {
    private val db = Db.get(ctx)
    private val prefs = Prefs(ctx)

    /** Chamado a cada balão entregue (pra tela ir mostrando um por um, como gente digitando). */
    var onPart: (() -> Unit)? = null

    /** Salva os balões um de cada vez, com uma pausinha de "digitando" entre eles. */
    private fun deliver(chatId: Long, parts: List<String>, kind: String = "", speaker: Long = 0) {
        parts.forEachIndexed { i, text ->
            db.addMsg(chatId, "ai", text, kind = kind, speaker = speaker)
            if (i < parts.size - 1) {
                onPart?.invoke()
                Thread.sleep((500L + parts[i + 1].length * 28L).coerceAtMost(2600L))
            }
        }
    }

    /** Às vezes ela manda tudo numa mensagem, às vezes quebra em várias. */
    private fun burstNote(): String? = if (Math.random() < 0.45)
        "Desta vez, quebre o que você vai dizer em 2 a 4 mensagens curtas seguidas, separadas por uma linha em branco, como alguém digitando no celular."
    else null

    /** Quantas "rodadas" de mensagens espontâneas ela mandou seguidas sem resposta (até a mensagem upTo). */
    fun unansweredRounds(chatId: Long, upTo: Long = Long.MAX_VALUE): Int {
        val tail = db.messages(chatId).filter { it.role != "sys" && it.id < upTo }.reversed()
            .takeWhile { it.role == "ai" && it.kind == "spont" }
        if (tail.isEmpty()) return 0
        var rounds = 1
        for (i in 1 until tail.size) if (tail[i - 1].ts - tail[i].ts > 3 * 60_000) rounds++
        return rounds
    }

    private fun angerNote(rounds: Int, replied: Boolean): String? = when {
        rounds < 2 -> null
        replied -> "Antes desta mensagem você mandou $rounds rodadas de mensagens e ficou no vácuo. Você está chateada/brava com isso: reaja do seu jeito (cobrar, fazer drama, dar um gelo, ironia) e vá amolecendo só se fizer sentido."
        rounds == 2 -> "Você já mandou mensagem e ficou no vácuo. Mostre que está ficando impaciente, do seu jeito."
        rounds <= 4 -> "Você já mandou $rounds rodadas de mensagens e continua no vácuo. Você está BRAVA: mostre isso do seu jeito."
        else -> "Você já mandou $rounds rodadas de mensagens sem resposta. Está muito brava e dramática; pode dizer que vai parar de falar até ter resposta."
    }

    private fun tokens(s: String) = (s.length / 3.5).toInt() + 4
    private fun budget(engine: String) = if (engine == Engines.GROQ) 2500 else 20000

    /** Sorteio do dia: a mesma personagem tem a mesma "decisão" o dia todo. */
    fun staysAwake(c: Contact): Boolean = when (c.tiredMode) {
        Contact.MODE_REST -> false
        Contact.MODE_RESERVE -> true
        else -> {
            val seed = (c.id * 7919 + Prefs.today().hashCode().toLong()).hashCode()
            java.util.Random(seed.toLong()).nextInt(100) < c.stayChance
        }
    }

    private fun canUse(engine: String) = prefs.hasKey(engine) && prefs.remaining(engine) > 0

    /** Qual motor vai responder agora (ou null se ela tem que dormir). */
    fun activeEngine(c: Contact): String? {
        val primary = c.engine
        if (canUse(primary)) return primary
        val reserve = Engines.other(primary)
        if (staysAwake(c) && canUse(reserve)) return reserve
        return null
    }

    /** Dormindo = foi dormir hoje E continua sem motor disponível (trocar de modelo ou pôr a chave da reserva acorda ela). */
    fun isAsleep(c: Contact): Boolean = c.sleptOn == Prefs.today() && activeEngine(c) == null

    fun send(contactId: Long, forceHigh: Boolean = false, retried: Boolean = false): Outcome {
        val c = db.contact(contactId) ?: return Outcome.Error("contato não encontrado")
        val today = Prefs.today()
        val notes = ArrayList<String>()

        if (!prefs.hasKey(Engines.GEMINI) && !prefs.hasKey(Engines.GROQ)) {
            return Outcome.Error("coloca tua chave de API nos Ajustes primeiro")
        }

        // Acordou depois de ter ido dormir num dia anterior?
        if (c.sleptOn.isNotBlank() && (c.sleptOn != today || activeEngine(c) != null)) {
            notes.add("Um novo dia começou. Você tinha saído/dormido e acabou de voltar: retome a conversa com naturalidade, do jeito da sua personagem.")
            c.sleptOn = ""; db.save(c)
        }
        if (isAsleep(c)) return Outcome.Asleep

        val primary = c.engine
        val reserve = Engines.other(primary)
        val stays = staysAwake(c)
        val active = activeEngine(c)
        if (active == null) {
            if (!prefs.hasKey(primary) && !prefs.hasKey(reserve)) return Outcome.Error("sem chave de API configurada")
            if (!prefs.hasKey(primary)) return Outcome.Error("falta a chave do ${Engines.label(primary)} nos Ajustes")
            goToSleep(c)
            return Outcome.Asleep
        }

        // Bilhetinhos de bastidor sobre o fim da cota.
        val rem = prefs.remaining(active)
        val reserveLater = active == primary && stays && canUse(reserve)
        if (active == primary && rem == 1 && reserveLater) {
            notes.add("Você está ficando cansada, mas decidiu ficar acordada mais um pouco: nesta resposta, invente uma desculpa natural, do seu jeito, para continuar a conversa (ex.: vai passar um café, perdeu o sono). Não mencione nada técnico.")
        } else if (!reserveLater && rem == 2) {
            notes.add("A conversa vai precisar terminar em breve: sem anunciar, comece a encaminhar a cena para uma pausa natural.")
        } else if (!reserveLater && rem == 1) {
            notes.add("Esta é a sua ÚLTIMA mensagem de hoje. Encerre a conversa de forma natural e no personagem: diga que está com sono, que precisa sair ou resolver algo, e que volta depois. Não mencione nada técnico.")
        }
        val sleepsAfter = rem == 1 && !reserveLater

        // Tempo sem conversar.
        val last = db.lastMsg(c.id)
        val lastUser = db.messages(c.id).lastOrNull { it.role == "user" }
        if (last != null && lastUser != null) {
            val prevTs = db.messages(c.id).lastOrNull { it.role != "sys" && it.id < lastUser.id }?.ts
            if (prevTs != null) {
                val hours = (lastUser.ts - prevTs) / 3_600_000L
                if (hours >= 6) notes.add("Passaram cerca de $hours horas desde a mensagem anterior.")
            }
        }

        // Resumo invisível quando a mesa enche.
        maybeSummarize(c, active)

        val turns = recentTurns(c, active)
        if (turns.isEmpty() && c.greeting.isBlank()) return Outcome.Error("nada pra responder")

        val userText = turns.lastOrNull { it.role == "user" }?.text ?: ""
        val high = when (c.depth) {
            Contact.DEPTH_HIGH -> true
            Contact.DEPTH_MEDIUM -> forceHigh
            else -> forceHigh || autoHigh(userText, notes.isNotEmpty())
        }

        lastUser?.let { lu ->
            val before = db.messages(c.id).filter { it.id < lu.id }
            val (start, rounds) = MoodEngine.vacuoStart(before)
            if (start != 0L && rounds >= 3 && lu.ts - start >= MoodEngine.BLOCK_AFTER) {
                notes.add("Você tinha BLOQUEADO ${prefs.userName} por ter ficado dias no vácuo, e só desbloqueou agora. Esta é a primeira mensagem depois disso: reaja do seu jeito (mágoa, orgulho, cobrança, alívio escondido).")
            } else angerNote(unansweredRounds(c.id, lu.id), replied = true)?.let { notes.add(it) }
        }
        burstNote()?.let { notes.add(it) }
        if (prefs.moodAffects) notes.add(MoodEngine.compute(db.messages(c.id)).asNote())
        val system = buildSystem(c, notes, small = active == Engines.GROQ)
        var reply = Engines.ask(prefs, active, system, turns, high = high)
        var engineUsed = active
        // Servidor lotado (erro 5xx): em vez de travar a cena, ela fala pelo outro motor desta vez.
        if (reply is Reply.Busy && reply.overloaded) {
            val other = Engines.other(active)
            if (canUse(other)) {
                val r2 = Engines.ask(prefs, other, system, turns, high = high)
                if (r2 is Reply.Ok) { reply = r2; engineUsed = other }
            }
        }

        return when (reply) {
            is Reply.Ok -> {
                prefs.countUse(engineUsed)
                val parts = splitBubbles(reply.text)
                deliver(c.id, parts)
                if (sleepsAfter) goToSleep(db.contact(c.id) ?: c)
                Outcome.Sent(parts.size)
            }
            is Reply.DayOver -> {
                prefs.markExhausted(active)
                if (!retried) send(contactId, forceHigh, retried = true) else {
                    goToSleep(c); Outcome.Asleep
                }
            }
            is Reply.Busy -> Outcome.Busy(reply.waitSec)
            is Reply.Fail -> Outcome.Error(reply.message)
        }
    }

    /** Quem falou: tu, a personagem do chat, ou (em grupo) a personagem que mandou aquela fala. */
    private fun speakerName(m: Msg, c: Contact): String =
        if (m.role == "user") prefs.userName
        else if (m.speaker != 0L) db.contact(m.speaker)?.name ?: c.name
        else c.name

    /** Figurinha vira texto: a IA só "vê" a descrição, nunca a imagem. */
    private fun asText(m: Msg, c: Contact): String = when (m.kind) {
        "sticker" -> "~${speakerName(m, c)} enviou uma figurinha: ${m.text}"
        "nudge" -> "~${speakerName(m, c)} chamou sua atenção (fez a tela tremer!)"
        else -> m.text
    }

    /**
     * O histórico recente que cabe no orçamento do motor.
     * Em grupo (me != null): as falas da própria personagem são dela; as dos outros chegam como "Nome: texto".
     */
    private fun recentTurns(c: Contact, engine: String, me: Contact? = null): List<Turn> {
        val history = db.messages(c.id).filter { it.role != "sys" && it.id > c.summarizedUpTo }
        val turns = ArrayList<Turn>()
        var used = 0
        for (m in history.asReversed()) {
            val mine = if (me == null) m.role == "ai" else (m.role == "ai" && m.speaker == me.id)
            val base = asText(m, c)
            val text = if (me != null && !mine && m.kind != "sticker") "${speakerName(m, c)}: $base" else base
            val t = tokens(text)
            if (used + t > budget(engine) && turns.isNotEmpty()) break
            used += t
            turns.add(0, Turn(if (mine) "ai" else "user", text))
        }
        return turns
    }

    /** Bilhetinhos sobre o fim da cota. Devolve (bilhetes, vai dormir depois desta fala?). */
    private fun quotaNotes(c: Contact, active: String, inGroup: Boolean): Pair<List<String>, Boolean> {
        val notes = ArrayList<String>()
        val rem = prefs.remaining(active)
        val reserveLater = active == c.engine && staysAwake(c) && canUse(Engines.other(c.engine))
        val where = if (inGroup) "o grupo" else "a conversa"
        if (active == c.engine && rem == 1 && reserveLater) {
            notes.add("Você está ficando cansada, mas decidiu ficar acordada mais um pouco: nesta resposta, invente uma desculpa natural, do seu jeito, para continuar (ex.: vai passar um café, perdeu o sono). Não mencione nada técnico.")
        } else if (!reserveLater && rem == 2) {
            notes.add("Você vai precisar sair em breve: sem anunciar, comece a encaminhar $where para uma pausa natural.")
        } else if (!reserveLater && rem == 1) {
            notes.add("Esta é a sua ÚLTIMA mensagem de hoje. Despeça-se de $where de forma natural e no personagem (sono, precisa sair, resolver algo) e diga que volta depois. Não mencione nada técnico.")
        }
        return notes to (rem == 1 && !reserveLater)
    }

    /**
     * Grupo: cada personagem responde com a própria personalidade, memória e motor.
     * Quem responde: quem foi chamada pelo nome; senão, uma no sorteio (às vezes duas).
     */
    fun groupSend(groupId: Long, forceHigh: Boolean = false): Outcome {
        val g = db.contact(groupId) ?: return Outcome.Error("grupo não encontrado")
        if (!prefs.hasKey(Engines.GEMINI) && !prefs.hasKey(Engines.GROQ)) {
            return Outcome.Error("coloca tua chave de API nos Ajustes primeiro")
        }
        val members = g.memberIds().mapNotNull { db.contact(it) }.filter { !it.isGroup }
        if (members.isEmpty()) return Outcome.Error("o grupo não tem personagens")
        members.forEach { m ->
            if (m.sleptOn.isNotBlank() && (m.sleptOn != Prefs.today() || activeEngine(m) != null)) { m.sleptOn = ""; db.save(m) }
        }
        val awake = members.filter { !isAsleep(it) && activeEngine(it) != null }
        if (awake.isEmpty()) return Outcome.Asleep

        val all = db.messages(g.id)
        val lastUser = all.lastOrNull { it.role == "user" }
        val userText = lastUser?.text ?: ""
        val lower = userText.lowercase()
        val mentioned = awake.filter { lower.contains(it.name.lowercase()) }
        // Quem já respondeu depois da tua última mensagem não fala de novo (útil no "tentar de novo").
        val responders = if (mentioned.isNotEmpty()) mentioned.take(2) else {
            val pool = awake.shuffled()
            if (pool.size > 1 && Math.random() < 0.4) pool.take(2) else pool.take(1)
        }

        var sent = 0
        var lastProblem: Outcome? = null
        for (r in responders) {
            val active = activeEngine(r) ?: continue
            val (notes, sleepsAfter) = quotaNotes(r, active, inGroup = true)
            maybeSummarize(g, active)
            val turns = recentTurns(db.contact(g.id) ?: g, active, me = r)
            val others = members.filter { it.id != r.id }.joinToString(", ") { it.name }
            val groupNote = "Você está num grupo de mensagens chamado \"${g.name}\" com ${prefs.userName}" +
                (if (others.isNotBlank()) " e $others" else "") + ". Responda só como ${r.name}: uma fala curta sua, " +
                "podendo reagir ao que os outros disseram. Nunca escreva falas dos outros e não ponha o seu nome antes da fala."
            val high = when (r.depth) {
                Contact.DEPTH_HIGH -> true
                Contact.DEPTH_MEDIUM -> forceHigh
                else -> forceHigh || autoHigh(userText, notes.isNotEmpty())
            }
            val system = buildSystem(r, notes + groupNote + listOfNotNull(burstNote()), chat = db.contact(g.id) ?: g,
                small = active == Engines.GROQ)
            var reply = Engines.ask(prefs, active, system, turns, high = high)
            var used = active
            if (reply is Reply.Busy && reply.overloaded) {
                val other = Engines.other(active)
                if (canUse(other)) {
                    val r2 = Engines.ask(prefs, other, system, turns, high = high)
                    if (r2 is Reply.Ok) { reply = r2; used = other }
                }
            }
            when (reply) {
                is Reply.Ok -> {
                    prefs.countUse(used)
                    val text = reply.text.replace(Regex("^\\s*${Regex.escape(r.name)}\\s*:\\s*", RegexOption.IGNORE_CASE), "")
                    deliver(g.id, splitBubbles(text), speaker = r.id)
                    onPart?.invoke()
                    sent++
                    if (sleepsAfter) goToSleep(db.contact(r.id) ?: r, chatId = g.id)
                }
                is Reply.DayOver -> { prefs.markExhausted(active); lastProblem = Outcome.Asleep }
                is Reply.Busy -> lastProblem = Outcome.Busy(reply.waitSec)
                is Reply.Fail -> lastProblem = Outcome.Error("${r.name}: ${reply.message}")
            }
        }
        return if (sent > 0) Outcome.Sent(sent) else lastProblem ?: Outcome.Error("ninguém respondeu")
    }

    /**
     * Mensagem espontânea: o app cutuca a personagem por baixo dos panos e ela puxa assunto.
     * Gasta 1 da cota. Nunca usa as últimas mensagens do dia (essas ficam pra conversa de verdade).
     */
    fun spontaneous(contactId: Long): Outcome {
        val c = db.contact(contactId) ?: return Outcome.Error("contato não encontrado")
        if (c.sleptOn.isNotBlank() && (c.sleptOn != Prefs.today() || activeEngine(c) != null)) { c.sleptOn = ""; db.save(c) }
        if (isAsleep(c)) return Outcome.Asleep
        val active = activeEngine(c) ?: return Outcome.Asleep
        if (prefs.remaining(active) <= 3) return Outcome.Error("cota baixa")

        maybeSummarize(c, active)
        val turns = ArrayList(recentTurns(c, active))
        val last = db.lastMsg(c.id)
        val gapH = if (last == null) 0L else (System.currentTimeMillis() - last.ts) / 3_600_000L
        val gap = when {
            last == null -> "Vocês ainda não conversaram."
            gapH < 1 -> "Faz pouco tempo que vocês se falaram."
            else -> "Faz cerca de $gapH horas que vocês não se falam."
        }
        turns.add(Turn("user", "(Bastidor, não comente isto: ${prefs.userName} não mandou nada novo. $gap " +
            "Se fizer sentido pra sua personagem, mande AGORA uma mensagem espontânea puxando assunto: " +
            (if (c.spontHint.isNotBlank()) "de preferência sobre isto: ${c.spontHint}. "
             else "contar algo do seu dia, provocar, sentir falta, perguntar algo, retomar algo da conversa. ") +
            "Seja natural. Pode mandar de 1 a 3 mensagens curtas seguidas, como gente digitando, separadas por uma linha em branco. " +
            "Nunca diga que é uma mensagem espontânea.)"))

        val reply = Engines.ask(prefs, active, buildSystem(c, listOfNotNull(angerNote(unansweredRounds(c.id), replied = false),
            if (prefs.moodAffects) MoodEngine.compute(db.messages(c.id)).asNote() else null), small = active == Engines.GROQ), turns, high = false)
        return when (reply) {
            is Reply.Ok -> {
                prefs.countUse(active)
                val parts = splitBubbles(reply.text)
                deliver(c.id, parts, kind = "spont")
                Outcome.Sent(parts.size)
            }
            is Reply.DayOver -> { prefs.markExhausted(active); Outcome.Asleep }
            is Reply.Busy -> Outcome.Busy(reply.waitSec)
            is Reply.Fail -> Outcome.Error(reply.message)
        }
    }

    private fun goToSleep(c: Contact, chatId: Long = c.id) {
        c.sleptOn = Prefs.today(); db.save(c)
        db.addMsg(chatId, "sys", "${c.name} saiu da frequência · volta às ${Prefs.resetTimeLocal()}")
    }

    /** Porteiro: decide sozinho quando a mensagem merece o raciocínio mais caprichado. */
    private fun autoHigh(text: String, specialMoment: Boolean): Boolean {
        val words = text.trim().split(Regex("\\s+")).count { it.isNotBlank() }
        return specialMoment || text.length > 160 || (text.contains('?') && words > 6) || text.trimStart().startsWith("*")
    }

    /** As últimas falas de uma conversa, em texto corrido, cortadas num tamanho máximo. */
    private fun recentTranscript(chat: Contact, count: Int, maxChars: Int): String {
        val lines = db.messages(chat.id).filter { it.role != "sys" }.takeLast(count)
            .map { "${speakerName(it, chat)}: ${asText(it, chat)}" }
        var out = lines.joinToString("\n")
        if (out.length > maxChars) out = "…" + out.takeLast(maxChars)
        return out
    }

    /**
     * Memória compartilhada: no privado ela lembra do que rolou nos grupos dela;
     * no grupo ela lembra da conversa particular contigo (e só ela sabe disso).
     */
    private fun sharedMemory(c: Contact, chat: Contact, small: Boolean): String {
        val sb = StringBuilder()
        val perChat = if (small) 700 else 2200
        if (!chat.isGroup) {
            val groups = db.contacts().filter { it.isGroup && c.id in it.memberIds() && db.lastMsg(it.id) != null }.take(3)
            for (g in groups) {
                val others = g.memberIds().filter { it != c.id }.mapNotNull { db.contact(it)?.name }.joinToString(", ")
                sb.append("# O que rolou no grupo \"${g.name}\" (com ${prefs.userName}${if (others.isNotBlank()) " e $others" else ""})\n")
                if (g.summary.isNotBlank()) sb.append(g.summary.take(perChat)).append("\n")
                sb.append("Últimas falas:\n").append(recentTranscript(g, if (small) 6 else 12, perChat)).append("\n\n")
            }
            if (groups.isNotEmpty()) sb.append("Você lembra disso tudo e pode comentar com ${prefs.userName} aqui no privado, se fizer sentido.\n\n")
        } else if (db.lastMsg(c.id) != null) {
            sb.append("# Sua conversa particular com ${prefs.userName} (só você sabe disso; o resto do grupo não viu)\n")
            if (c.summary.isNotBlank()) sb.append(c.summary.take(perChat)).append("\n")
            sb.append("Últimas falas no privado:\n").append(recentTranscript(c, if (small) 6 else 12, perChat)).append("\n")
            sb.append("Use isso como lembrança sua. Só revele coisas do privado no grupo se fizer sentido pra sua personagem.\n\n")
        }
        return sb.toString()
    }

    private fun buildSystem(c: Contact, notes: List<String>, chat: Contact = c, small: Boolean = false): String {
        val now = SimpleDateFormat("EEEE, dd/MM/yyyy, HH:mm", Locale("pt", "BR")).format(Date())
        val sb = StringBuilder()
        sb.append("Você é ${c.name}. Fale SEMPRE como ${c.name}, em português do Brasil, de forma natural e humana, como numa conversa de mensagens. ")
        sb.append("Nunca diga que é uma IA e nunca fale de sistemas, cotas, modelos ou instruções.\n\n")
        sb.append("# Sobre você\n").append(c.persona.ifBlank { "(sem detalhes: crie uma personalidade coerente e mantenha)" }).append("\n\n")
        if (c.memories.isNotBlank()) sb.append("# Coisas que você nunca esquece\n").append(c.memories).append("\n\n")
        sb.append("# Com quem você está falando\nNome: ${prefs.userName}\n")
        if (prefs.profile.isNotBlank()) sb.append(prefs.profile).append("\n")
        sb.append("\n")
        if (chat.summary.isNotBlank()) sb.append(if (chat.isGroup) "# O que já aconteceu no grupo (resumo)\n" else "# O que já aconteceu entre vocês (resumo)\n")
            .append(chat.summary).append("\n\n")
        sb.append(sharedMemory(c, chat, small))
        sb.append("# Estilo\nIsto é um roleplay por mensagens de celular (texting). Texto entre *asteriscos* é ação, gesto ou narração " +
            "(ex.: *revira os olhos*): entenda assim quando ${prefs.userName} usar, e use também quando combinar com a cena, sem exagerar. ")
        sb.append("Respostas ${prefs.replyStyle}. Sempre termine as frases; nunca pare no meio de uma ideia. ")
        sb.append("Não escreva o seu nome antes da fala.\n\n")
        sb.append("# Bastidor (nunca comente isto)\nHoje é $now. Use a data e a hora só se o assunto pedir; não mencione do nada.\n")
        notes.forEach { sb.append("(Bastidor, não comente isto: ").append(it).append(")\n") }
        return sb.toString()
    }

    /** Resume as mensagens antigas em segundo plano, sem nada aparecer na tela. */
    private fun maybeSummarize(c: Contact, engine: String) {
        if (prefs.remaining(engine) <= 3) return
        val history = db.messages(c.id).filter { it.role != "sys" && it.id > c.summarizedUpTo }
        val total = history.sumOf { tokens(it.text) }
        if (total < budget(engine) * 0.8 || history.size < 16) return
        val chunk = history.dropLast(10)
        if (chunk.isEmpty()) return

        val transcript = StringBuilder()
        var size = 0
        val picked = ArrayList<Msg>()
        for (m in chunk) {
            val line = speakerName(m, c) + ": " + asText(m, c) + "\n"
            if (size + tokens(line) > budget(engine) / 2 && picked.isNotEmpty()) break
            transcript.append(line); size += tokens(line); picked.add(m)
        }
        val ask = "Resumo anterior:\n${c.summary.ifBlank { "(nenhum)" }}\n\nNovas mensagens:\n$transcript\n" +
            "Escreva um resumo ATUALIZADO juntando o anterior com as novas mensagens: tópicos curtos, " +
            "em português, com fatos, acontecimentos, sentimentos, apelidos e combinados importantes. " +
            "Máximo de 250 palavras. Responda só com o resumo."
        val r = Engines.ask(prefs, engine, "Você resume conversas de roleplay com fidelidade.",
            listOf(Turn("user", ask)), high = false, maxTokens = if (engine == Engines.GROQ) 600 else 2048)
        if (r is Reply.Ok) {
            prefs.countUse(engine)
            c.summary = r.text.trim()
            c.summarizedUpTo = picked.last().id
            db.save(c)
        } else if (r is Reply.DayOver) {
            prefs.markExhausted(engine)
        }
    }

    /** Respostas com parágrafos viram vários balões, como gente digitando. */
    private fun splitBubbles(text: String): List<String> {
        val parts = text.split(Regex("\\n\\s*\\n")).map { it.trim() }.filter { it.isNotEmpty() }
        if (parts.size <= 1 || parts.size > 4) return listOf(text.trim())
        return parts
    }
}
