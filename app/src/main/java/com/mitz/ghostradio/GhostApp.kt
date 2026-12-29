package com.mitz.ghostradio

import android.app.Application
import java.io.File

/** Se o app quebrar, guarda o motivo num arquivo pra mostrar na próxima abertura. */
class GhostApp : Application() {
    override fun onCreate() {
        super.onCreate()
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, e ->
            try { saveCrash(this, e) } catch (_: Throwable) {}
            previous?.uncaughtException(thread, e)
        }
    }

    companion object {
        fun crashFile(app: android.content.Context) = File(app.filesDir, "crash.txt")

        fun saveCrash(ctx: android.content.Context, e: Throwable) {
            val info = "Ghost Radio ${BuildInfo.version(ctx)} · Android ${android.os.Build.VERSION.RELEASE} (API ${android.os.Build.VERSION.SDK_INT}) · ${android.os.Build.MODEL}\n\n" +
                android.util.Log.getStackTraceString(e)
            crashFile(ctx).writeText(info)
        }
    }
}

object BuildInfo {
    fun version(ctx: android.content.Context): String = try {
        ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: "?"
    } catch (_: Exception) { "?" }
}
