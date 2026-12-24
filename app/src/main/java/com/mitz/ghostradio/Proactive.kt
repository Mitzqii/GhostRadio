package com.mitz.ghostradio

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent

/**
 * Mensagens espontâneas. Cada personagem tem um intervalo aproximado ("~30 min", "~2 h"...):
 * a próxima cutucada é sorteada em volta desse valor (30 min vira 25, 40, 32...), nunca um relógio certinho.
 * Um alarme acorda o app na hora da próxima; um job de hora em hora serve de rede de segurança (e sobrevive a reiniciar).
 */
object Proactive {
    private const val JOB_ID = 7007
    const val CHANNEL = "mensagens"

    /** Conversa aberta na tela agora (pra não notificar o que tu já tá vendo). */
    @Volatile var openChatId: Long = 0

    /** Opções do intervalo, em minutos (0 = nunca). */
    val intervals = listOf(0 to "Nunca", 30 to "~30 min", 60 to "~1 h", 120 to "~2 h", 240 to "~4 h", 480 to "~8 h")

    /** Sorteia "mais ou menos" o intervalo: entre 80% e 135% dele. */
    fun jitter(minutes: Int): Long = (minutes * (0.8 + Math.random() * 0.55) * 60_000).toLong()

    /** Depois de uma conversa (tua ou dela), a próxima cutucada recomeça a contar. */
    fun reschedule(ctx: Context, c: Contact) {
        if (c.isGroup || c.spontEvery <= 0) return
        c.spontNext = System.currentTimeMillis() + jitter(c.spontEvery)
        Db.get(ctx).save(c)
        armAlarm(ctx)
    }

    fun schedule(ctx: Context) {
        val js = ctx.getSystemService(JobScheduler::class.java)
        if (js != null && js.getPendingJob(JOB_ID) == null) {
            js.schedule(JobInfo.Builder(JOB_ID, ComponentName(ctx, ProactiveJob::class.java))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPeriodic(60 * 60 * 1000L, 20 * 60 * 1000L)
                .setPersisted(true)
                .build())
        }
        armAlarm(ctx)
    }

    /** Marca o alarme pra cutucada mais próxima entre todas as personagens. */
    fun armAlarm(ctx: Context) {
        val db = Db.get(ctx)
        val now = System.currentTimeMillis()
        var soonest = Long.MAX_VALUE
        db.contacts().forEach { c ->
            if (c.isGroup || c.spontEvery <= 0) return@forEach
            if (c.spontNext == 0L) { c.spontNext = now + jitter(c.spontEvery); db.save(c) }
            soonest = minOf(soonest, c.spontNext)
        }
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        val pi = PendingIntent.getBroadcast(ctx, 1, Intent(ctx, SpontAlarm::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        if (soonest == Long.MAX_VALUE) { am.cancel(pi); return }
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, maxOf(soonest, now + 60_000), pi)
    }

    /** Quantas "rodadas" de espontâneas ela já mandou seguidas sem tu responder. */
    private fun unansweredRounds(msgs: List<Msg>): Int {
        val tail = msgs.filter { it.role != "sys" }.reversed().takeWhile { it.role == "ai" && it.kind == "spont" }
        if (tail.isEmpty()) return 0
        var rounds = 1
        for (i in 1 until tail.size) if (tail[i - 1].ts - tail[i].ts > 5 * 60_000) rounds++
        return rounds
    }

    /** Roda uma rodada. force=true chama a primeira personagem disponível na hora (botão de teste). */
    fun run(ctx: Context, force: Boolean = false): String {
        val prefs = Prefs(ctx)
        val db = Db.get(ctx)
        val brain = Brain(ctx)
        val now = System.currentTimeMillis()
        var report = "ninguém quis puxar assunto agora"
        try {
            if (!force && prefs.isQuietNow()) return "horário de silêncio"

            val due = db.contacts().filter { c ->
                if (c.isGroup || c.spontEvery <= 0 || c.id == openChatId) return@filter false
                if (force) return@filter true
                if (c.spontNext == 0L || now < c.spontNext) return@filter false
                // Duas rodadas no vácuo: ela espera tu responder antes de chamar de novo.
                if (unansweredRounds(db.messages(c.id)) >= 2) { reschedule(ctx, c); return@filter false }
                true
            }.shuffled()

            for (c in due) {
                when (val out = brain.spontaneous(c.id)) {
                    is Outcome.Sent -> {
                        val texts = db.messages(c.id).takeLast(out.count).filter { it.role == "ai" }
                            .joinToString("\n") { if (it.kind == "sticker") "[figurinha]" else it.text }
                        notify(ctx, c, texts.ifBlank { "…" })
                        report = "${c.name} mandou mensagem"
                    }
                    is Outcome.Error -> report = "${c.name}: ${out.message}"
                    is Outcome.Busy -> report = "${c.name}: servidor ocupado"
                    is Outcome.Asleep -> report = "${c.name} está dormindo"
                }
                db.contact(c.id)?.let { reschedule(ctx, it) }
                if (force) break
            }
            if (force && due.isEmpty()) report = "nenhuma personagem com mensagens espontâneas ligadas"
        } finally {
            armAlarm(ctx)
        }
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
            .setContentText(text.lineSequence().lastOrNull() ?: text)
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

/** Alarme da próxima cutucada. */
class SpontAlarm : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val pending = goAsync()
        val app = context.applicationContext
        Thread {
            try { Proactive.run(app) } catch (_: Exception) {}
            pending.finish()
        }.start()
    }
}
