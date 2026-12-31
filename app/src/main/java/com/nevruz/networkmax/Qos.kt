package com.nevruz.networkmax

import android.content.*
import rikka.shizuku.Shizuku

val LEVELS = listOf(-1 to "Varsayılan", 8 to "Düşük (CS1)", 0 to "Normal (CS0)",
    34 to "Yüksek (AF41)", 48 to "En yüksek (CS6)")

fun label(v: Int) = LEVELS.first { it.first == v }.second
fun prefs(c: Context): SharedPreferences = c.getSharedPreferences("qos", Context.MODE_PRIVATE)

/** Hangi yoldan komut çalıştırılacağı: "root" (su) ya da "shizuku". */
fun execMethod(c: Context): String = prefs(c).getString("method", "root") ?: "root"

object Qos {
    private fun script(c: Context): String {
        val p = prefs(c)
        val on = p.getBoolean("on", false)
        val s = StringBuilder("rc=0\n")
        for (tool in listOf("iptables", "ip6tables")) {
            val t = "$tool -w -t mangle"
            s.appendLine("$t -N NETMAX 2>/dev/null")
            s.appendLine("$t -F NETMAX || rc=1")
            if (on) {
                p.all.forEach { (key, value) ->
                    if (!key.startsWith("app:")) return@forEach
                    val uid = runCatching {
                        c.packageManager.getApplicationInfo(key.drop(4), 0).uid
                    }.getOrNull() ?: return@forEach
                    val m = "-m owner --uid-owner $uid"
                    s.appendLine("$t -A NETMAX $m -j DSCP --set-dscp $value || rc=1")
                    s.appendLine("$t -A NETMAX $m -j RETURN || rc=1")
                }
                val g = p.getInt("global", 48)
                if (g >= 0) s.appendLine("$t -A NETMAX -j DSCP --set-dscp $g || rc=1")
            }
            s.appendLine("$t -C OUTPUT ! -o lo -j NETMAX 2>/dev/null || $t -A OUTPUT ! -o lo -j NETMAX || rc=1")
        }
        return s.append("exit \$rc\n").toString()
    }

    @Synchronized
    fun apply(c: Context): String = execute(c, script(c))

    fun status(c: Context): String =
        execute(c, "iptables -w -t mangle -L NETMAX -v -n\n")

    private fun execute(c: Context, script: String): String =
        if (execMethod(c) == "shizuku") ShizukuRunner.run(script) else runAsSu(script)

    private fun runAsSu(script: String): String = try {
        val proc = ProcessBuilder("su").redirectErrorStream(true).start()
        proc.outputStream.bufferedWriter().use { it.write(script) }
        val out = proc.inputStream.bufferedReader().readText()
        val code = proc.waitFor()
        (if (code == 0) "Tamam" else "Hata (kod $code)") + "\n" + out
    } catch (e: Exception) {
        "Root erişimi yok: ${e.message}"
    }
}

/**
 * Shizuku üzerinden komut çalıştırma. Shizuku servisi root ile başlatıldıysa
 * (KernelSU/Magisk yöneticisinde "Shizuku'yu root ile başlat") komutlar zaten
 * root yetkisiyle çalışır; shell (adb) ile başlatıldıysa önce "su -c" ile
 * sarmalamayı dener, mümkün değilse olduğu gibi çalıştırır.
 */
object ShizukuRunner {
    fun isReady(): Boolean =
        try { Shizuku.pingBinder() && !Shizuku.isPreV11() } catch (e: Throwable) { false }

    fun hasPermission(): Boolean =
        try { isReady() && Shizuku.checkSelfPermission() == android.content.pm.PackageManager.PERMISSION_GRANTED }
        catch (e: Throwable) { false }

    fun requestPermission(code: Int) {
        if (isReady()) runCatching { Shizuku.requestPermission(code) }
    }

    fun run(script: String): String {
        if (!isReady()) return "Shizuku çalışmıyor. Shizuku uygulamasını başlatın."
        if (!hasPermission()) return "Shizuku izni verilmedi. İzin isteyin."
        return try {
            // Önce doğrudan dener; "Operation not permitted" görürse su ile sarar.
            val direct = runProcess(arrayOf("sh", "-c", script))
            if (direct.contains("not permitted", ignoreCase = true) ||
                direct.contains("Hata", ignoreCase = true)
            ) {
                runProcess(arrayOf("sh", "-c", "su -c '" + script.replace("'", "'\\''") + "'"))
            } else direct
        } catch (e: Exception) {
            "Shizuku hatası: ${e.message}"
        }
    }

    private fun runProcess(cmd: Array<String>): String {
        val process = Shizuku.newProcess(cmd, null, null)
        val out = process.inputStream.bufferedReader().readText()
        val err = process.errorStream.bufferedReader().readText()
        val code = process.waitFor()
        return (if (code == 0) "Tamam" else "Hata (kod $code)") + "\n" + out + err
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED || !prefs(context).getBoolean("on", false)) return
        val pending = goAsync()
        Thread { Qos.apply(context); pending.finish() }.start()
    }
}
