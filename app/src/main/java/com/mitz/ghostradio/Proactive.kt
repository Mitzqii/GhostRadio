package com.mitz.ghostradio

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.content.Intent

/**
 * Mensagens espontâneas: o Android acorda o app de tempos em tempos (mesmo com a tela apagada),
 * e o app sorteia se alguma personagem vai puxar assunto. Se for, ela escreve e vira notificação.
 */
object Proactive {
    private const val JOB_ID = 7007
    const val CHANNEL = "mensagens"

    /** Conversa aberta na tela agora (pra não notificar o que tu já tá vendo). */
    @Volatile var openChatId: Long = 0

    fun schedule(ctx: Context) {
        val js = ctx.getSystemService(JobScheduler::class.java) ?: return
        if (js.getPendingJob(JOB_ID) != null) return
        val info = JobInfo.Builder(JOB_ID, ComponentName(ctx, ProactiveJob::class.java))
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
            .setPeriodic(60 * 60 * 1000L, 20 * 60 * 1000L) // mais ou menos de hora em hora
            .setPersisted(true)                             // continua depois de reiniciar o celular
            .build()
        js.schedule(info)
    }

    /** Chance, a cada "acordada", de cada personagem mandar algo; e o teto diário. */
    private fun chance(level: Int) = when (level) {
        Contact.PRO_RARE -> 0.06; Contact.PRO_SOMETIMES -> 0.13; Contact.PRO_CLINGY -> 0.28; else -> 0.0
    }
    private fun maxPerDay(level: Int) = when (level) {
        Contact.PRO_RARE -> 1; Contact.PRO_SOMETIMES -> 3; Contact.PRO_CLINGY -> 6; else -> 0
    }

    /** Roda uma rodada. force=true pula sorteio e horários (botão de teste). Devolve um resumo do que houve. */
    fun run(ctx: Context, force: Boolean = false): String {
        val prefs = Prefs(ctx)
        if (!force && prefs.isQuietNow()) return "horário de silêncio"
        val db = Db.get(ctx)
        val brain = Brain(ctx)
        val now = System.currentTimeMillis()
        var report = "ninguém quis puxar assunto agora"

        val candidates = db.contacts().filter { c ->
            if (c.proactive == Contact.PRO_NEVER) return@filter false
            if (c.id == openChatId) return@filter false
            if (prefs.spontToday(c.id) >= maxPerDay(c.proactive) && !force) return@filter false
            val last = db.lastMsg(c.id)
            // Se ela já mandou uma espontânea e tu não respondeu, não manda outra (nada de vácuo duplo).
            if (last != null && last.role == "ai" && last.kind == "spont") return@filter false
            // Conversaram faz pouco tempo: deixa quieto.
            if (!force && last != null && now - last.ts < 2 * 60 * 60 * 1000L) return@filter false
            true
        }.shuffled()

        for (c in candidates) {
            if (!force && Math.random() >= chance(c.proactive)) continue
            when (val out = brain.spontaneous(c.id)) {
                is Outcome.Sent -> {
                    prefs.countSpont(c.id)
                    val text = db.messages(c.id).lastOrNull { it.role == "ai" }?.text ?: "…"
                    notify(ctx, c, text)
                    return "${c.name} mandou mensagem"
                }
                is Outcome.Error -> report = "${c.name}: ${out.message}"
                is Outcome.Busy -> report = "${c.name}: servidor ocupado"
                is Outcome.Asleep -> report = "${c.name} está dormindo"
            }
            if (force) break
        }
        if (force && candidates.isEmpty()) report = "nenhuma personagem disponível (frequência 'Nunca', vácuo pendente ou limite do dia)"
        return report
    }

    fun ensureChannel(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "Mensagens das personagens",
                NotificationManager.IMPORTANCE_HIGH))
        }
    }

    fun notify(ctx: Context, c: Contact, text: String) {
        ensureChannel(ctx)
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        val open = PendingIntent.getActivity(ctx, c.id.toInt(),
            Intent(ctx, ChatActivity::class.java).putExtra("id", c.id)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val b = Notification.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_fg)
            .setContentTitle(c.name)
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setCategory(Notification.CATEGORY_MESSAGE)
        Avatars.load(c.avatar)?.let { b.setLargeIcon(it) }
        try { nm.notify(c.id.toInt(), b.build()) } catch (_: SecurityException) {}
    }

    fun clear(ctx: Context, contactId: Long) {
        ctx.getSystemService(NotificationManager::class.java)?.cancel(contactId.toInt())
    }
}

class ProactiveJob : JobService() {
    override fun onStartJob(params: JobParameters?): Boolean {
        Thread {
            try { Proactive.run(applicationContext) } catch (_: Exception) {}
            jobFinished(params, false)
        }.start()
        return true
    }

    override fun onStopJob(params: JobParameters?): Boolean = true
}
