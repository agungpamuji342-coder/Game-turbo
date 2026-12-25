package id.turbo.gameturbo.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.turbo.gameturbo.TurboViewModel
import id.turbo.gameturbo.UiState
import id.turbo.gameturbo.data.DeviceProfile
import id.turbo.gameturbo.data.DeviceSnapshot
import id.turbo.gameturbo.data.GameApp
import id.turbo.gameturbo.data.LiveStats
import id.turbo.gameturbo.engine.LogLine
import id.turbo.gameturbo.engine.LogStatus
import id.turbo.gameturbo.engine.TurboOptions
import id.turbo.gameturbo.shell.ShizukuShell
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun TurboScreen(vm: TurboViewModel) {
    val s by vm.state.collectAsState()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current

    Scaffold(
        containerColor = Bg,
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        val onCopyAdb: (GameApp) -> Unit = { app ->
            clipboard.setText(AnnotatedString(vm.adbScript(app.packageName)))
            scope.launch { snackbar.showSnackbar("Perintah ADB untuk ${app.label} disalin") }
        }
        BoxWithConstraints(Modifier.fillMaxSize().padding(padding)) {
            if (maxWidth >= 840.dp) {
                // Tablet mendatar: status dan pengaturan di kiri, game di kanan.
                Row(Modifier.fillMaxSize()) {
                    Pane(Modifier.weight(1f)) {
                        statusItems(s, vm)
                        optionItems(s, vm)
                    }
                    Pane(Modifier.weight(1f)) {
                        libraryItems(s, vm, onCopyAdb)
                        footerItems(s)
                    }
                }
            } else {
                Pane(Modifier.fillMaxSize()) {
                    statusItems(s, vm)
                    optionItems(s, vm)
                    libraryItems(s, vm, onCopyAdb)
                    footerItems(s)
                }
            }
        }
    }
}

@Composable
private fun Pane(modifier: Modifier, content: LazyListScope.() -> Unit) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        content = content,
    )
}

private fun LazyListScope.statusItems(s: UiState, vm: TurboViewModel) {
    item { Header(s) }

    if (!s.shizukuGranted) {
        item { ShizukuCard(s, onGrant = vm::requestShizuku) }
    }

    s.activePackage?.let { pkg ->
        item {
            ActiveCard(
                label = s.labelOf(pkg),
                granted = s.shizukuGranted,
                busy = s.busy,
                onRestore = vm::restore,
                onForget = vm::forgetSession,
            )
        }
    }

    item { DeviceCard(s.device, s.live) }
}

private fun LazyListScope.optionItems(s: UiState, vm: TurboViewModel) {
    item {
        OptionsCard(
            o = s.options,
            maxHz = s.maxRefreshRate.roundToInt(),
            granted = s.shizukuGranted,
            onChange = vm::setOptions,
        )
    }
}

private fun LazyListScope.libraryItems(s: UiState, vm: TurboViewModel, onCopyAdb: (GameApp) -> Unit) {
    item { LibraryHeader(showAll = s.showAllApps, onToggle = vm::toggleShowAll) }

    val visible = if (s.showAllApps) s.apps else s.apps.filter { it.inLibrary }
    when {
        s.loadingApps -> item { Hint("Mencari game…") }
        visible.isEmpty() -> item { Hint("Belum ada game terdeteksi. Ketuk \"+ Tambah\" untuk memilih manual.") }
        else -> items(visible, key = { it.packageName }) { app ->
            GameRow(
                app = app,
                showAll = s.showAllApps,
                busy = s.busy,
                active = app.packageName == s.activePackage,
                onTurbo = { vm.turboLaunch(app.packageName) },
                onToggle = { vm.toggleLibrary(app.packageName) },
                onCopyAdb = { onCopyAdb(app) },
            )
        }
    }
}

private fun LazyListScope.footerItems(s: UiState) {
    item { LogCard(s.log, s.busy) }
    item { TipsCard() }
}

// ---------------------------------------------------------------- bagian layar

@Composable
private fun Header(s: UiState) {
    Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    "GAME TURBO",
                    color = TextMain,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 2.sp,
                )
                Text(if (DeviceProfile.isRealmePadMini) "Profil Realme Pad Mini • tanpa root" else "Performa game • tanpa root", color = TextDim, fontSize = 12.sp)
            }
            if (s.shizukuGranted) StatusPill("TURBO PENUH", Neon) else StatusPill("MODE DASAR", Warn)
        }
        Spacer(Modifier.height(12.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(3.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(Brush.horizontalGradient(listOf(Neon, TurboOrange, TurboRed)))
        )
    }
}

@Composable
private fun ShizukuCard(s: UiState, onGrant: () -> Unit) {
    val context = LocalContext.current
    Panel("Aktifkan Turbo penuh") {
        Text(
            "Fitur utama (resolusi render, refresh rate, Game Mode, driver GPU, MSAA) butuh Shizuku: aplikasi gratis " +
                "yang memberi akses setara ADB tanpa root.",
            color = TextMain,
            fontSize = 14.sp,
            lineHeight = 20.sp,
        )
        Spacer(Modifier.height(12.dp))
        when {
            s.shizukuRunning -> TurboButton("BERI IZIN SHIZUKU", onClick = onGrant)
            s.shizukuInstalled -> TurboButton(
                "BUKA SHIZUKU LALU TEKAN START",
                onClick = { openApp(context, ShizukuShell.SHIZUKU_APP) },
            )
            else -> TurboButton(
                "INSTAL SHIZUKU",
                onClick = {
                    openUrl(
                        context,
                        "market://details?id=${ShizukuShell.SHIZUKU_APP}",
                        "https://play.google.com/store/apps/details?id=${ShizukuShell.SHIZUKU_APP}",
                    )
                },
            )
        }
        Spacer(Modifier.height(8.dp))
        Text("Tanpa Shizuku, Turbo tetap jalan dalam mode dasar.", color = TextDim, fontSize = 12.sp)
    }
}

@Composable
private fun DeviceCard(d: DeviceSnapshot?, l: LiveStats?) {
    Panel("Perangkat") {
        if (d == null) {
            Text("Membaca perangkat…", color = TextDim, fontSize = 13.sp)
        } else {
            Text(if (DeviceProfile.isRealmePadMini) "Realme Pad Mini (${d.model})" else d.model, color = TextMain, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Text(d.androidVersion, color = TextDim, fontSize = 12.sp)
            Spacer(Modifier.height(10.dp))
            StatRow("GPU", d.gpu)
            StatRow("API grafis", "${d.glVersion} • ${d.vulkan}")
            StatRow("Chipset", d.chipset)
            val now = l?.currentRefreshRate?.roundToInt()
            val nowText = if (now != null) " (sekarang $now Hz)" else ""
            StatRow("Layar", "${d.resolution} • maks ${d.maxRefreshRate.roundToInt()} Hz$nowText")
        }
        if (l != null) {
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth()) {
                Text("RAM", color = TextDim, fontSize = 13.sp, modifier = Modifier.width(92.dp))
                Text(
                    "${gb(l.availRamMb)} GB bebas dari ${gb(l.totalRamMb)} GB",
                    color = TextMain,
                    fontSize = 13.sp,
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(Modifier.height(6.dp))
            val used = 1f - l.availRamMb.toFloat() / l.totalRamMb.coerceAtLeast(1L).toFloat()
            LinearProgressIndicator(
                progress = { used.coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp)),
                color = if (used > 0.85f) Warn else Neon,
                trackColor = Surface2,
            )
            Spacer(Modifier.height(6.dp))
            val (thermalText, thermalColor) = thermalLabel(l.thermalLevel)
            val temp = l.batteryTempC?.let { String.format("%.1f°C • ", it) }.orEmpty()
            StatRow("Suhu", temp + thermalText, thermalColor)
            if (l.powerSave) StatRow("Baterai", "Penghemat baterai AKTIF, performa dibatasi", Warn)
        }
    }
}

@Composable
private fun ActiveCard(
    label: String,
    granted: Boolean,
    busy: Boolean,
    onRestore: () -> Unit,
    onForget: () -> Unit,
) {
    val shape = RoundedCornerShape(20.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                Brush.horizontalGradient(
                    listOf(TurboOrange.copy(alpha = 0.22f), TurboRed.copy(alpha = 0.14f))
                )
            )
            .border(1.dp, TurboOrange.copy(alpha = 0.6f), shape)
            .padding(16.dp)
    ) {
        Text("TURBO AKTIF", color = TurboOrange, fontWeight = FontWeight.Black, fontSize = 12.sp, letterSpacing = 1.5.sp)
        Text(label, color = TextMain, fontWeight = FontWeight.Bold, fontSize = 18.sp)
        Text("Selesai main? Pulihkan agar baterai kembali hemat.", color = TextDim, fontSize = 13.sp)
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            TurboButton("PULIHKAN", enabled = granted && !busy, onClick = onRestore)
            Spacer(Modifier.width(8.dp))
            TextButton(onClick = onForget) { Text("Lupakan sesi", color = TextDim) }
        }
        if (!granted) {
            Text("Shizuku harus aktif untuk memulihkan pengaturan.", color = Warn, fontSize = 12.sp)
        }
    }
}

@Composable
private fun OptionsCard(o: TurboOptions, maxHz: Int, granted: Boolean, onChange: (TurboOptions) -> Unit) {
    val needs = !granted
    Panel("Pengaturan Turbo") {
        ResolutionPicker(o.resolutionPercent) { onChange(o.copy(resolutionPercent = it)) }
        OptionSwitch(
            "Kunci refresh rate maksimal",
            if (maxHz > 60) "Layar dipaksa $maxHz Hz selama main, tidak turun ke 60 Hz."
            else "Layar ini maksimal 60 Hz, jadi pilihan ini tidak berpengaruh.",
            o.maxRefreshRate, needs,
        ) { onChange(o.copy(maxRefreshRate = it)) }
        OptionSwitch(
            "Game Mode Performa",
            if (Build.VERSION.SDK_INT >= 31) "Mode performa tanpa downscale dari sistem."
            else "Butuh Android 12 ke atas, jadi dilewati di perangkat ini.",
            o.gameModePerformance, needs,
        ) { onChange(o.copy(gameModePerformance = it)) }
        OptionSwitch(
            "Driver GPU terbaru",
            "Pakai driver grafis versi terbaru jika HP menyediakannya.",
            o.gpuDriver, needs,
        ) { onChange(o.copy(gpuDriver = it)) }
        OptionSwitch(
            "Paksa 4x MSAA",
            "Tepi objek lebih halus di game OpenGL ES 2.0. Bisa menurunkan FPS dan menambah panas.",
            o.forceMsaa, needs,
        ) { onChange(o.copy(forceMsaa = it)) }
        OptionSwitch(
            "Bersihkan RAM",
            "Tutup aplikasi latar sebelum game dibuka.",
            o.killBackground, false,
        ) { onChange(o.copy(killBackground = it)) }
        OptionSwitch(
            "Matikan penghemat baterai",
            "Penghemat baterai membatasi CPU/GPU dan menurunkan grafis.",
            o.disableBatterySaver, needs,
        ) { onChange(o.copy(disableBatterySaver = it)) }
        OptionSwitch(
            "Jangan Ganggu",
            "Blokir notifikasi selama main.",
            o.dnd, needs,
        ) { onChange(o.copy(dnd = it)) }
    }
}

@Composable
private fun LibraryHeader(showAll: Boolean, onToggle: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("PUSTAKA GAME", color = TextDim, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
            Text(
                if (showAll) "Ketuk + untuk menambah ke pustaka" else "Ketuk TURBO untuk mulai main",
                color = TextDim,
                fontSize = 12.sp,
            )
        }
        Box(
            Modifier
                .clip(RoundedCornerShape(50))
                .background(if (showAll) Neon.copy(alpha = 0.18f) else Surface2)
                .clickable(onClick = onToggle)
                .padding(horizontal = 14.dp, vertical = 8.dp)
        ) {
            Text(
                if (showAll) "Selesai" else "+ Tambah",
                color = if (showAll) Neon else TextMain,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
private fun GameRow(
    app: GameApp,
    showAll: Boolean,
    busy: Boolean,
    active: Boolean,
    onTurbo: () -> Unit,
    onToggle: () -> Unit,
    onCopyAdb: () -> Unit,
) {
    val shape = RoundedCornerShape(16.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (active) TurboOrange.copy(alpha = 0.12f) else Surface1)
            .border(1.dp, if (active) TurboOrange.copy(alpha = 0.6f) else Stroke, shape)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIcon(app)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                app.label,
                color = TextMain,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                if (active) "Turbo aktif" else app.packageName,
                color = if (active) TurboOrange else TextDim,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (showAll) {
            IconButton(onClick = onToggle) {
                Icon(
                    imageVector = if (app.inLibrary) Icons.Default.Check else Icons.Default.Add,
                    contentDescription = if (app.inLibrary) "Hapus dari pustaka" else "Tambah ke pustaka",
                    tint = if (app.inLibrary) Neon else TextDim,
                )
            }
        } else {
            TextButton(onClick = onCopyAdb, contentPadding = PaddingValues(horizontal = 8.dp)) {
                Text("ADB", color = TextDim, fontSize = 12.sp)
            }
            TurboButton("TURBO", enabled = !busy, onClick = onTurbo)
        }
    }
}

@Composable
private fun LogCard(lines: List<LogLine>, busy: Boolean) {
    if (lines.isEmpty() && !busy) return
    Panel("Log Turbo") {
        if (busy) {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                color = TurboOrange,
                trackColor = Surface2,
            )
        }
        lines.forEach { line ->
            val (symbol, color) = when (line.status) {
                LogStatus.OK -> "✓" to Neon
                LogStatus.FAIL -> "✗" to Bad
                LogStatus.SKIP -> "–" to TextDim
                LogStatus.INFO -> "•" to Info
            }
            Row(Modifier.padding(vertical = 2.dp)) {
                Text(symbol, color = color, fontFamily = FontFamily.Monospace, fontSize = 13.sp, modifier = Modifier.width(18.dp))
                Text(
                    line.text,
                    color = if (line.status == LogStatus.SKIP) TextDim else TextMain,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                )
            }
        }
    }
}

@Composable
private fun TipsCard() {
    Panel("Tips") {
        listOf(
            if (DeviceProfile.isRealmePadMini) {
                "Untuk FPS stabil di Pad Mini: di dalam game pilih grafis Rendah/Lancar, FPS tertinggi, dan matikan bayangan."
            } else {
                "Turbo membuka batasan sistem, tapi grafis dan batas FPS tetap ditentukan pilihan di dalam game."
            },
            "Setelah main, tekan PULIHKAN. Resolusi yang diturunkan berlaku untuk seluruh layar dan tetap ada setelah restart.",
            "Jaga HP tetap dingin: saat panas, chip otomatis menurunkan kecepatan sehingga grafis dan FPS turun. " +
                "Lepas casing dan hindari main sambil mengecas.",
            "Tutup game sepenuhnya sebelum menekan TURBO agar driver GPU dan MSAA ikut berlaku.",
            "Turbo tidak mengubah file game.",
        ).forEach { tip ->
            Row(Modifier.padding(vertical = 3.dp)) {
                Text("•", color = Neon, fontSize = 13.sp, modifier = Modifier.width(14.dp))
                Text(tip, color = TextMain, fontSize = 13.sp, lineHeight = 18.sp)
            }
        }
    }
}

// ---------------------------------------------------------------- komponen kecil

@Composable
private fun Panel(title: String? = null, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Surface1)
            .border(1.dp, Stroke, shape)
            .padding(16.dp)
    ) {
        if (title != null) {
            Text(
                title.uppercase(),
                color = TextDim,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.5.sp,
            )
            Spacer(Modifier.height(10.dp))
        }
        content()
    }
}

@Composable
private fun ResolutionPicker(percent: Int, onSelect: (Int) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Text("Resolusi render", color = TextMain, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        Text(
            "Lebih rendah = beban GPU lebih ringan dan FPS lebih stabil, tapi gambar kurang tajam. Butuh Shizuku.",
            color = TextDim,
            fontSize = 12.sp,
            lineHeight = 16.sp,
        )
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(100 to "Asli", 85 to "Tajam", 75 to "Seimbang", 60 to "FPS").forEach { (value, name) ->
                val selected = value == percent
                Column(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (selected) Neon.copy(alpha = 0.18f) else Surface2)
                        .selectable(selected = selected, role = Role.RadioButton) { onSelect(value) }
                        .padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    val color = if (selected) Neon else TextMain
                    Text("$value%", color = color, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    Text(name, color = if (selected) Neon else TextDim, fontSize = 11.sp, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun OptionSwitch(
    title: String,
    desc: String,
    checked: Boolean,
    needsShizuku: Boolean,
    onChecked: (Boolean) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onChecked(!checked) }
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    title,
                    color = TextMain,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (needsShizuku) {
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "Shizuku",
                        color = Warn,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(Warn.copy(alpha = 0.15f))
                            .padding(horizontal = 5.dp, vertical = 1.dp),
                    )
                }
            }
            Text(desc, color = TextDim, fontSize = 12.sp, lineHeight = 16.sp)
        }
        Switch(
            checked = checked,
            onCheckedChange = onChecked,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.Black,
                checkedTrackColor = Neon,
                uncheckedThumbColor = TextDim,
                uncheckedTrackColor = Surface2,
                uncheckedBorderColor = Stroke,
            ),
        )
    }
}

@Composable
private fun TurboButton(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    val fill: Brush = if (enabled) {
        Brush.horizontalGradient(listOf(TurboOrange, TurboRed))
    } else {
        SolidColor(Color.Gray.copy(alpha = 0.3f))
    }
    Box(
        Modifier
            .clip(shape)
            .background(fill, shape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp)
    }
}

@Composable
private fun StatusPill(text: String, color: Color) {
    Row(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.15f))
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(Modifier.width(6.dp))
        Text(text, color = color, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun StatRow(label: String, value: String, valueColor: Color = TextMain) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
    ) {
        Text(label, color = TextDim, fontSize = 13.sp, modifier = Modifier.width(92.dp))
        Text(value, color = valueColor, fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun AppIcon(app: GameApp) {
    val shape = RoundedCornerShape(12.dp)
    val bmp = app.icon
    if (bmp != null) {
        Image(bitmap = bmp, contentDescription = null, modifier = Modifier.size(44.dp).clip(shape))
    } else {
        Box(
            Modifier
                .size(44.dp)
                .clip(shape)
                .background(Surface2),
            contentAlignment = Alignment.Center,
        ) {
            Text(app.label.take(1), color = TextMain, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun Hint(text: String) {
    Text(text, color = TextDim, fontSize = 13.sp, modifier = Modifier.padding(vertical = 8.dp))
}

// ---------------------------------------------------------------- helper

private fun gb(mb: Long): String = String.format("%.1f", mb / 1024f)

private fun thermalLabel(level: Int): Pair<String, Color> = when (level) {
    -1 -> "Status panas tidak diketahui" to TextDim
    0 -> "Normal" to Neon
    1 -> "Hangat" to Neon
    2 -> "Sedang, performa mulai dibatasi" to Warn
    3 -> "Panas, grafis/FPS turun" to Bad
    else -> "Kritis, istirahatkan HP" to Bad
}

private fun openUrl(context: Context, vararg urls: String) {
    for (url in urls) {
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        } catch (_: Exception) {
        }
    }
}

private fun openApp(context: Context, pkg: String) {
    val intent = context.packageManager.getLaunchIntentForPackage(pkg) ?: return
    try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: Exception) {
    }
}
