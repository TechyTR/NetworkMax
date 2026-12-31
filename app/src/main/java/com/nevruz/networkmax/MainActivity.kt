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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku
import androidx.compose.material3.*

data class App(val pkg: String, val name: String)

private const val SHIZUKU_PERM_CODE = 7421

class MainActivity : ComponentActivity() {
    private val permListener = Shizuku.OnRequestPermissionResultListener { _, _ -> }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Shizuku.addRequestPermissionResultListener(permListener)
        setContent {
            MaterialTheme { Screen() }
        }
    }

    override fun onDestroy() {
        Shizuku.removeRequestPermissionResultListener(permListener)
        super.onDestroy()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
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
        log = context.getString(R.string.running)
        scope.launch { log = withContext(Dispatchers.IO) { job() } }
    }

    LaunchedEffect(Unit) {
        apps = withContext(Dispatchers.IO) {
            val pm = context.packageManager
            val mainIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            pm.queryIntentActivities(mainIntent, 0)
                .map { App(it.activityInfo.packageName, it.loadLabel(pm).toString()) }
                .distinctBy { it.pkg }
                .sortedBy { it.name.lowercase() }
        }
    }

    Scaffold(
        topBar = { TopAppBar(title = { Text(stringResource(R.string.app_name)) }) },
        bottomBar = {
            Text(
                stringResource(R.string.developed_by),
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(10.dp)
            )
        }
    ) { pad ->
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = pad,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                Card(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                    Column(Modifier.padding(16.dp)) {
                        Text(stringResource(R.string.execution_method), Modifier.weight(1f))
                        Row(Modifier.fillMaxWidth()) {
                            listOf(
                                "root" to R.string.root,
                                "shizuku" to R.string.shizuku
                            ).forEach { (value, titleRes) ->
                                TextButton(
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        method = value
                                        p.edit().putString("method", value).apply()
                                    },
                                    colors = if (value == method) ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.primary)
                                    else ButtonDefaults.textButtonColors()
                                ) { Text(stringResource(titleRes)) }
                            }
                        }
                        if (method == "shizuku" && !ShizukuRunner.hasPermission()) {
                            TextButton(
                                onClick = { ShizukuRunner.requestPermission(SHIZUKU_PERM_CODE) }
                            ) { Text(stringResource(R.string.request_shizuku_permission)) }
                        }
                    }
                }
            }
            item {
                Card(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                    Column(Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(R.string.traffic_marking), Modifier.weight(1f))
                            Switch(checked = on, onCheckedChange = {
                                on = it
                                p.edit().putBoolean("on", it).apply()
                                run { Qos.apply(context) }
                            })
                        }
                        Text(stringResource(R.string.global_priority))
                        Levels(global) {
                            global = it
                            p.edit().putInt("global", it).apply()
                            run { Qos.apply(context) }
                        }
                        TextButton(
                            onClick = { run { Qos.status(context) } }
                        ) { Text(stringResource(R.string.show_packet_rules)) }
                        if (log.isNotEmpty()) Text(log)
                    }
                }
            }
            item {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text(stringResource(R.string.search_apps)) },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                    singleLine = true
                )
            }
            items(apps.filter { it.name.contains(query, ignoreCase = true) }, key = { it.pkg }) { app ->
                val level = remember(version) { p.getInt("app:${app.pkg}", -1) }
                val icon = remember(app.pkg) {
                    val drawable = context.packageManager.getApplicationIcon(app.pkg)
                    val bitmap = Bitmap.createBitmap(120, 120, Bitmap.Config.ARGB_8888)
                    drawable.setBounds(0, 0, 120, 120)
                    drawable.draw(Canvas(bitmap))
                    bitmap.asImageBitmap()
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
                                Text(label(context, level), color = MaterialTheme.colorScheme.primary)
                            }
                        }
                        if (open == app.pkg) Levels(level) {
                            val editor = p.edit()
                            if (it < 0) editor.remove("app:${app.pkg}") else editor.putInt("app:${app.pkg}", it)
                            editor.apply()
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
        LEVELS.forEach { (value, titleRes) ->
            TextButton(
                onClick = { onPick(value) },
                modifier = Modifier.fillMaxWidth(),
                colors = if (value == selected) ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.primary)
                else ButtonDefaults.textButtonColors()
            ) { Text(stringResource(titleRes)) }
        }
    }
}
