package com.nevruz.networkmax

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku

data class App(val pkg: String, val name: String)

private const val SHIZUKU_PERM_CODE = 7421
private val IosBlue = Color(0xFF087CFA)
private val IosBackground = Color(0xFFF2F2F7)
private val IosCard = Color(0xFFFFFFFF)
private val IosSecondary = Color(0xFF8E8E93)

class MainActivity : ComponentActivity() {
    private val permListener = Shizuku.OnRequestPermissionResultListener { _, _ -> }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Shizuku.addRequestPermissionResultListener(permListener)
        setContent {
            val dark = androidx.compose.foundation.isSystemInDarkTheme()
            val scheme = if (dark) darkColorScheme(primary = Color(0xFF64A8FF)) else lightColorScheme(
                primary = IosBlue,
                background = IosBackground,
                surface = IosCard,
                onSurface = Color(0xFF17171A),
                onSurfaceVariant = Color(0xFF73737A)
            )
            MaterialTheme(colorScheme = scheme) { Screen() }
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
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            Text(
                stringResource(R.string.developed_by),
                color = IosSecondary,
                fontSize = 11.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(vertical = 12.dp)
            )
        }
    ) { pad ->
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                top = pad.calculateTopPadding() + 18.dp,
                bottom = pad.calculateBottomPadding() + 12.dp
            ),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            item {
                Column(Modifier.padding(horizontal = 20.dp)) {
                    Text(
                        stringResource(R.string.app_name),
                        fontSize = 32.sp,
                        lineHeight = 38.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        stringResource(R.string.traffic_marking),
                        color = IosSecondary,
                        fontSize = 14.sp
                    )
                }
            }

            item {
                Column(Modifier.padding(horizontal = 20.dp)) {
                    IosGroup {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 15.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.traffic_marking), fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                            Text(
                                if (on) stringResource(R.string.state_enabled) else stringResource(R.string.state_disabled),
                                color = IosSecondary,
                                fontSize = 13.sp
                            )
                        }
                        Switch(checked = on, onCheckedChange = {
                            on = it
                            p.edit().putBoolean("on", it).apply()
                            run { Qos.apply(context) }
                        })
                    }
                    IosDivider()
                    Column(Modifier.fillMaxWidth().padding(16.dp)) {
                        Text(stringResource(R.string.global_priority), fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                        Spacer(Modifier.height(12.dp))
                        LevelPicker(global) {
                            global = it
                            p.edit().putInt("global", it).apply()
                            run { Qos.apply(context) }
                        }
                    }
                    IosDivider()
                    Row(
                        Modifier.fillMaxWidth().clickable { run { Qos.status(context) } }.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(stringResource(R.string.show_packet_rules), Modifier.weight(1f), color = IosBlue, fontSize = 15.sp)
                        Text("›", color = IosSecondary, fontSize = 24.sp)
                    }
                    if (log.isNotBlank()) {
                        IosDivider()
                        Text(log, Modifier.padding(16.dp), color = IosSecondary, fontSize = 12.sp)
                    }
                    }
                }
            }

            item {
                Column(Modifier.padding(horizontal = 20.dp)) {
                    Text(
                        stringResource(R.string.execution_method).uppercase(),
                        color = IosSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.7.sp,
                        modifier = Modifier.padding(start = 4.dp, bottom = 8.dp)
                    )
                    IosGroup {
                        Row(Modifier.fillMaxWidth().padding(5.dp)) {
                            listOf("root" to R.string.root, "shizuku" to R.string.shizuku).forEach { (value, titleRes) ->
                                val selected = method == value
                                Box(
                                    Modifier.weight(1f)
                                        .background(
                                            if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f) else Color.Transparent,
                                            RoundedCornerShape(11.dp)
                                        )
                                        .clickable {
                                            method = value
                                            p.edit().putString("method", value).apply()
                                        }
                                        .padding(vertical = 11.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        stringResource(titleRes),
                                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                        fontSize = 14.sp
                                    )
                                }
                            }
                        }
                        if (method == "shizuku" && !ShizukuRunner.hasPermission()) {
                            IosDivider()
                            TextButton(
                                onClick = { ShizukuRunner.requestPermission(SHIZUKU_PERM_CODE) },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text(stringResource(R.string.request_shizuku_permission)) }
                        }
                    }
                }
            }

            item {
                Column(Modifier.padding(horizontal = 20.dp)) {
                    Text(
                        stringResource(R.string.search_apps).uppercase(),
                        color = IosSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.7.sp,
                        modifier = Modifier.padding(start = 4.dp, bottom = 8.dp)
                    )
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text(stringResource(R.string.search_apps)) },
                        leadingIcon = { Text("⌕", fontSize = 24.sp, color = IosSecondary) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                            focusedContainerColor = MaterialTheme.colorScheme.surface,
                            unfocusedBorderColor = Color.Transparent,
                            focusedBorderColor = IosBlue
                        )
                    )
                }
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
                Column(Modifier.padding(horizontal = 20.dp)) {
                    IosGroup {
                        Row(
                            Modifier.fillMaxWidth().clickable { open = if (open == app.pkg) null else app.pkg }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Image(icon, null, Modifier.size(42.dp))
                            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                                Text(app.name, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                                Text(
                                    if (level < 0) stringResource(R.string.global_priority) else label(context, level),
                                    color = IosSecondary,
                                    fontSize = 12.sp
                                )
                            }
                            Text(if (open == app.pkg) "⌃" else "›", color = IosSecondary, fontSize = 22.sp)
                        }
                        if (open == app.pkg) {
                            IosDivider()
                            Column(Modifier.padding(14.dp)) {
                                Text(stringResource(R.string.global_priority), fontSize = 13.sp, color = IosSecondary)
                                Spacer(Modifier.height(10.dp))
                                LevelPicker(level) {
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
            if (apps.isEmpty()) {
                item { Text(" ", Modifier.height(24.dp)) }
            }
        }
    }
}

@Composable
private fun IosGroup(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(18.dp))
    ) { content() }
}

@Composable
private fun IosDivider() {
    HorizontalDivider(
        Modifier.padding(start = 16.dp),
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f),
        thickness = 0.7.dp
    )
}

@Composable
private fun LevelPicker(selected: Int, onPick: (Int) -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        LEVELS.forEach { (value, titleRes) ->
            val chosen = value == selected
            Surface(
                onClick = { onPick(value) },
                shape = CircleShape,
                color = if (chosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.background,
                contentColor = if (chosen) Color.White else MaterialTheme.colorScheme.onSurface,
                border = if (chosen) null else androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
            ) {
                Text(
                    stringResource(titleRes),
                    modifier = Modifier.padding(horizontal = 13.dp, vertical = 9.dp),
                    fontSize = 12.sp,
                    fontWeight = if (chosen) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1
                )
            }
        }
    }
}
