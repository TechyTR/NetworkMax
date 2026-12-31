package com.nevruz.networkmax

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku
import top.yukonga.miuix.kmp.basic.*
import top.yukonga.miuix.kmp.theme.*

data class App(val pkg: String, val name: String)

private const val SHIZUKU_PERM_CODE = 7421

class MainActivity : ComponentActivity() {
    private val permListener = Shizuku.OnRequestPermissionResultListener { _, _ -> }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Shizuku.addRequestPermissionResultListener(permListener)
        setContent {
            val theme = remember { ThemeController(ColorSchemeMode.System) }
            MiuixTheme(controller = theme) { Screen() }
        }
    }

    override fun onDestroy() {
        Shizuku.removeRequestPermissionResultListener(permListener)
        super.onDestroy()
    }
}

@Composable
fun Screen() {
    val context = LocalContext.current.applicationContext
    val p = remember { prefs(context) }
    val scope = rememberCoroutineScope()
    var on by remember { mutableStateOf(p.getBoolean("on", false)) }
    var global by remember { mutableIntStateOf(p.getInt("global", 48)) }
    var method by remember { mutableStateOf(execMethod(context)) }
    var apps by remember { mutableStateOf(emptyList<App>()) }
    var query by remember { mutableStateOf("") }
    var open by remember { mutableStateOf<String?>(null) }
    var log by remember { mutableStateOf("") }
    var version by remember { mutableIntStateOf(0) }

    fun run(job: () -> String) {
        log = "Çalışıyor..."
        scope.launch { log = withContext(Dispatchers.IO) { job() } }
    }

    LaunchedEffect(Unit) {
        apps = withContext(Dispatchers.IO) {
            val pm = context.packageManager
            val main = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            pm.queryIntentActivities(main, 0)
                .map { App(it.activityInfo.packageName, it.loadLabel(pm).toString()) }
                .distinctBy { it.pkg }
                .sortedBy { it.name.lowercase() }
        }
    }

    Scaffold(
        topBar = { SmallTopAppBar(title = "NetworkMax") },
        bottomBar = {
            Text("by Nevruz", textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(10.dp))
        }
    ) { pad ->
        LazyColumn(
            Modifier.fillMaxSize(), contentPadding = pad,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                Card(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                    Column(Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Çalıştırma yolu", Modifier.weight(1f))
                        }
                        Row(Modifier.fillMaxWidth()) {
                            listOf("root" to "Root (su)", "shizuku" to "Shizuku").forEach { (value, name) ->
                                TextButton(
                                    name, modifier = Modifier.weight(1f),
                                    onClick = {
                                        method = value
                                        p.edit().putString("method", value).apply()
                                    },
                                    colors = if (value == method) ButtonDefaults.textButtonColorsPrimary()
                                             else ButtonDefaults.textButtonColors()
                                )
                            }
                        }
                        if (method == "shizuku" && !ShizukuRunner.hasPermission()) {
                            TextButton("Shizuku izni iste", onClick = {
                                ShizukuRunner.requestPermission(SHIZUKU_PERM_CODE)
                            })
                        }
                    }
                }
            }
            item {
                Card(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                    Column(Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Etiketleme", Modifier.weight(1f))
                            Switch(checked = on, onCheckedChange = {
                                on = it
                                p.edit().putBoolean("on", it).apply()
                                run { Qos.apply(context) }
                            })
                        }
                        Text("Genel öncelik")
                        Levels(global) {
                            global = it
                            p.edit().putInt("global", it).apply()
                            run { Qos.apply(context) }
                        }
                        TextButton("Paket sayacını göster", onClick = { run { Qos.status(context) } })
                        if (log.isNotEmpty()) Text(log)
                    }
                }
            }
            item {
                TextField(query, { query = it }, label = "Uygulama ara",
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp))
            }
            items(apps.filter { it.name.contains(query, ignoreCase = true) }, key = { it.pkg }) { app ->
                val level = remember(version) { p.getInt("app:${app.pkg}", -1) }
                val icon = remember(app.pkg) {
                    val d = context.packageManager.getApplicationIcon(app.pkg)
                    val b = Bitmap.createBitmap(120, 120, Bitmap.Config.ARGB_8888)
                    d.setBounds(0, 0, 120, 120)
                    d.draw(Canvas(b))
                    b.asImageBitmap()
                }
                Card(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                    Column {
                        Row(
                            Modifier.fillMaxWidth()
                                .clickable { open = if (open == app.pkg) null else app.pkg }
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Image(icon, null, Modifier.size(40.dp))
                            Column(Modifier.padding(start = 12.dp)) {
                                Text(app.name)
                                Text(label(level), color = MiuixTheme.colorScheme.primary)
                            }
                        }
                        if (open == app.pkg) Levels(level) {
                            val e = p.edit()
                            if (it < 0) e.remove("app:${app.pkg}") else e.putInt("app:${app.pkg}", it)
                            e.apply()
                            version++
                            run { Qos.apply(context) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun Levels(selected: Int, onPick: (Int) -> Unit) {
    Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        LEVELS.forEach { (value, name) ->
            TextButton(
                name, onClick = { onPick(value) }, modifier = Modifier.fillMaxWidth(),
                colors = if (value == selected) ButtonDefaults.textButtonColorsPrimary()
                         else ButtonDefaults.textButtonColors()
            )
        }
    }
}
