package com.nevruz.networkmax

import android.content.*
import rikka.shizuku.Shizuku

val LEVELS = listOf(
    -1 to R.string.level_default,
    8 to R.string.level_low,
    0 to R.string.level_normal,
    34 to R.string.level_high,
    48 to R.string.level_highest
)

fun label(context: Context, value: Int): String =
    context.getString(LEVELS.firstOrNull { it.first == value }?.second ?: R.string.level_default)

fun prefs(c: Context): SharedPreferences =
    c.getSharedPreferences("qos", Context.MODE_PRIVATE)

/** Selects the command execution backend: "root" (su) or "shizuku". */
fun execMethod(c: Context): String =
    prefs(c).getString("method", "root") ?: "root"

object Qos {
    private fun script(c: Context): String {
        val preferences = prefs(c)
        val enabled = preferences.getBoolean("on", false)
        val script = StringBuilder("rc=0\n")

        for (tool in listOf("iptables", "ip6tables")) {
            val table = "$tool -w -t mangle"
            script.appendLine("$table -N NETMAX 2>/dev/null")
            script.appendLine("$table -F NETMAX || rc=1")

            if (enabled) {
                preferences.all.forEach { (key, value) ->
                    if (!key.startsWith("app:")) return@forEach
                    val uid = runCatching {
                        c.packageManager.getApplicationInfo(key.drop(4), 0).uid
                    }.getOrNull() ?: return@forEach
                    val dscp = (value as? Int) ?: return@forEach
                    if (dscp !in 0..63) return@forEach
                    val ownerMatch = "-m owner --uid-owner $uid"
                    script.appendLine("$table -A NETMAX $ownerMatch -j DSCP --set-dscp $dscp || rc=1")
                    script.appendLine("$table -A NETMAX $ownerMatch -j RETURN || rc=1")
                }

                val global = preferences.getInt("global", 48)
                if (global in 0..63) {
                    script.appendLine("$table -A NETMAX -j DSCP --set-dscp $global || rc=1")
                }
            }

            script.appendLine(
                "$table -C OUTPUT ! -o lo -j NETMAX 2>/dev/null || " +
                    "$table -A OUTPUT ! -o lo -j NETMAX || rc=1"
            )
        }
        return script.append("exit \$rc\n").toString()
    }

    @Synchronized
    fun apply(context: Context): String = execute(context, script(context))

    fun status(context: Context): String =
        execute(context, "iptables -w -t mangle -L NETMAX -v -n\n")

    private fun execute(context: Context, commandScript: String): String =
        if (execMethod(context) == "shizuku") ShizukuRunner.run(commandScript)
        else runAsSu(commandScript)

    private fun runAsSu(commandScript: String): String = try {
        val process = ProcessBuilder("su").redirectErrorStream(true).start()
        process.outputStream.bufferedWriter().use { it.write(commandScript) }
        val output = process.inputStream.bufferedReader().readText()
        val exitCode = process.waitFor()
        (if (exitCode == 0) "OK" else "Error (exit code $exitCode)") + "\n" + output
    } catch (error: Exception) {
        "Root access unavailable: ${error.message}"
    }
}

/**
 * Shizuku can be started with elevated privileges or as an adb shell.
 * If direct execution is denied, retry through su when the service can access it.
 */
object ShizukuRunner {
    fun isReady(): Boolean =
        try { Shizuku.pingBinder() && !Shizuku.isPreV11() }
        catch (_: Throwable) { false }

    fun hasPermission(): Boolean =
        try {
            isReady() && Shizuku.checkSelfPermission() ==
                android.content.pm.PackageManager.PERMISSION_GRANTED
        } catch (_: Throwable) { false }

    fun requestPermission(code: Int) {
        if (isReady()) runCatching { Shizuku.requestPermission(code) }
    }

    fun run(commandScript: String): String {
        if (!isReady()) return "Shizuku is not running. Start the Shizuku service first."
        if (!hasPermission()) return "Shizuku permission has not been granted."
        return try {
            val direct = runProcess(arrayOf("sh", "-c", commandScript))
            if (direct.first == 0) {
                "OK\n" + direct.second
            } else {
                val quoted = commandScript.replace("'", "'\\''")
                val elevated = runCatching {
                    runProcess(arrayOf("sh", "-c", "su -c '$quoted'"))
                }.getOrNull()
                if (elevated != null && elevated.first == 0) {
                    "OK (su fallback)\n" + elevated.second
                } else {
                    "Error (exit code ${direct.first})\n" + direct.second +
                        (elevated?.second ?: "")
                }
            }
        } catch (error: Exception) {
            "Shizuku error: ${error.message}"
        }
    }

    private fun runProcess(command: Array<String>): Pair<Int, String> {
        // Shizuku API 13 keeps this legacy bridge private; invoke it reflectively.
        // A future migration should replace this with a dedicated Shizuku UserService.
        val method = Shizuku::class.java.getDeclaredMethod(
            "newProcess", Array<String>::class.java, Array<String>::class.java, String::class.java
        )
        method.isAccessible = true
        val process = method.invoke(null, command, null, null) as rikka.shizuku.ShizukuRemoteProcess
        val output = process.inputStream.bufferedReader().readText()
        val error = process.errorStream.bufferedReader().readText()
        val exitCode = process.waitFor()
        return exitCode to (output + error)
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED ||
            !prefs(context).getBoolean("on", false)
        ) return

        val pendingResult = goAsync()
        Thread {
            try {
                Qos.apply(context)
            } finally {
                pendingResult.finish()
            }
        }.start()
    }
}
