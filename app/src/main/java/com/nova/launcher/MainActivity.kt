package com.nova.launcher

import android.content.*
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { NovaLauncherApp() }
    }
}

@Composable
fun NovaLauncherApp() {
    val context = LocalContext.current
    val repo = remember { AppRepository(context) }
    val wpPrefs = remember { WallpaperPreferences(context) }
    val scope = rememberCoroutineScope()

    var apps by remember { mutableStateOf<List<TvAppInfo>>(emptyList()) }
    var weather by remember { mutableStateOf<WeatherInfo?>(null) }
    var themeMode by remember { mutableStateOf(ThemeMode.AUTO) }
    var hour by remember { mutableIntStateOf(LocalDateTime.now().hour) }
    var dayWp by remember { mutableStateOf(wpPrefs.loadDayWallpaper()) }
    var nightWp by remember { mutableStateOf(wpPrefs.loadNightWallpaper()) }
    var showPicker by remember { mutableStateOf(false) }

    BackHandler(enabled = true) { if (showPicker) showPicker = false }

    fun refreshAll() {
        scope.launch { apps = repo.loadInstalledApps() }
        scope.launch { weather = WeatherService.fetchCurrentWeather() }
    }

    LaunchedEffect(Unit) {
        refreshAll()
        while (true) { delay(30 * 60 * 1000L); weather = WeatherService.fetchCurrentWeather() }
    }

    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, i: Intent?) { scope.launch { apps = repo.loadInstalledApps() } }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED); addAction(Intent.ACTION_PACKAGE_REMOVED); addAction(Intent.ACTION_PACKAGE_REPLACED); addDataScheme("package")
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        else context.registerReceiver(receiver, filter)
        onDispose { context.unregisterReceiver(receiver) }
    }

    val isNight = when (themeMode) { ThemeMode.AUTO -> hour < 7 || hour >= 19; ThemeMode.DAY -> false; ThemeMode.NIGHT -> true }
    val activeStyle = if (isNight) nightWp else dayWp
    val colors = remember(isNight, activeStyle) { getNovaColors(isNight, WallpaperCatalog.presetFor(activeStyle)) }
    val featured = remember(apps) { apps.filter { it.isFeatured } }

    Box(Modifier.fillMaxSize().background(colors.backgroundBrush).padding(horizontal = 36.dp, vertical = 22.dp)) {
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(colors.accentGlowColor, size.width * 0.42f, Offset(size.width * 0.12f, size.height * 0.08f))
            drawCircle(colors.accentGlowColor.copy(colors.accentGlowColor.alpha * 0.65f), size.width * 0.35f, Offset(size.width * 0.88f, size.height * 0.85f))
        }
        Column(Modifier.fillMaxSize()) {
            TopHeaderSection(colors, weather, themeMode, { hour = it }, {
                themeMode = when (themeMode) { ThemeMode.AUTO -> ThemeMode.DAY; ThemeMode.DAY -> ThemeMode.NIGHT; ThemeMode.NIGHT -> ThemeMode.AUTO }
            }, { showPicker = true }, { refreshAll() }, {
                context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            })
            Spacer(Modifier.height(14.dp))
            HorizontalDivider(thickness = 1.dp, color = colors.cardBorder)
            Spacer(Modifier.height(14.dp))

            if (featured.isNotEmpty()) {
                Text("Hızlı Erişim", color = colors.secondaryText, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.8.sp, modifier = Modifier.padding(start = 4.dp, bottom = 8.dp))
                FeaturedAppsRow(featured, colors) { repo.launchApp(it.packageName) }
                Spacer(Modifier.height(16.dp))
            }

            Row(Modifier.fillMaxWidth().padding(start = 4.dp, bottom = 8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Uygulamalar (${apps.size})", color = colors.secondaryText, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.8.sp)
                Text("NOVA TV", color = colors.secondaryText.copy(0.55f), fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
            }
            AppGridSection(apps, colors, featured.isEmpty()) { repo.launchApp(it.packageName) }
        }

        if (showPicker) {
            WallpaperPickerDialog(colors, isNight, activeStyle, { chosen ->
                if (isNight) { nightWp = chosen; wpPrefs.saveNightWallpaper(chosen) } else { dayWp = chosen; wpPrefs.saveDayWallpaper(chosen) }
                showPicker = false
            }, { showPicker = false })
        }
    }
}

@Composable
private fun TopHeaderSection(colors: NovaColors, weather: WeatherInfo?, themeMode: ThemeMode, onHourChanged: (Int) -> Unit, onCycleTheme: () -> Unit, onOpenWp: () -> Unit, onRefresh: () -> Unit, onSettings: () -> Unit) {
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) { while (true) { val c = LocalDateTime.now(); now = c; onHourChanged(c.hour); delay(1000L) } }
    val greeting = remember(now.hour) { when (now.hour) { in 5..11 -> "Günaydın"; in 12..17 -> "İyi Günler"; in 18..22 -> "İyi Akşamlar"; else -> "İyi Geceler" } }
    val timeText = remember(now.hour, now.minute) { now.format(DateTimeFormatter.ofPattern("HH:mm")) }
    val dateText = remember(now.dayOfYear) { now.format(DateTimeFormatter.ofPattern("d MMMM EEEE", Locale("tr", "TR"))) }

    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            RingClock(now.second, timeText, colors)
            Spacer(Modifier.width(16.dp))
            Column {
                Text(greeting, color = colors.primaryText, fontSize = 23.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp)
                Spacer(Modifier.height(2.dp))
                Text(dateText, color = colors.secondaryText, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            }
            if (weather != null) { Spacer(Modifier.width(20.dp)); WeatherBadge(weather, colors) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            val (tIcon, tLabel) = when (themeMode) { ThemeMode.AUTO -> Icons.Rounded.BrightnessAuto to "Otomatik"; ThemeMode.DAY -> Icons.Rounded.LightMode to "Gündüz"; ThemeMode.NIGHT -> Icons.Rounded.DarkMode to "Akşam" }
            QuickActionChip(tIcon, tLabel, colors, onCycleTheme)
            QuickActionChip(Icons.Rounded.Wallpaper, "Arka Plan", colors, onOpenWp)
            QuickActionChip(Icons.Rounded.Refresh, "Yenile", colors, onRefresh)
            QuickActionChip(Icons.Rounded.Settings, "Ayarlar", colors, onSettings)
        }
    }
}

@Composable
private fun WeatherBadge(w: WeatherInfo, colors: NovaColors) {
    Surface(shape = RoundedCornerShape(16.dp), color = colors.cardSurface, border = BorderStroke(1.dp, Brush.verticalGradient(listOf(Color.White.copy(if (colors.isDark) 0.18f else 0.7f), colors.cardBorder)))) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.size(32.dp).clip(CircleShape).background(colors.accentColor.copy(0.15f)), contentAlignment = Alignment.Center) {
                Icon(w.icon, w.description, tint = colors.accentColor, modifier = Modifier.size(18.dp))
            }
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${w.temperatureC}°", color = colors.primaryText, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.width(6.dp))
                    Text(w.description, color = colors.secondaryText, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                }
                Text(w.city, color = colors.secondaryText.copy(0.85f), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun RingClock(seconds: Int, timeText: String, colors: NovaColors) {
    val sweep = (seconds / 60f) * 360f
    Box(Modifier.size(68.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val sw = 3.5.dp.toPx()
            val d = size.minDimension - sw
            val tl = Offset(sw / 2f, sw / 2f)
            drawArc(colors.clockTrackColor, -90f, 360f, false, tl, Size(d, d), style = Stroke(sw))
            drawArc(colors.clockProgressColor, -90f, sweep, false, tl, Size(d, d), style = Stroke(sw, cap = StrokeCap.Round))
        }
        Text(timeText, color = colors.primaryText, fontSize = 16.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun FeaturedAppsRow(apps: List<TvAppInfo>, colors: NovaColors, onClick: (TvAppInfo) -> Unit) {
    val req = remember { FocusRequester() }
    LaunchedEffect(apps.isNotEmpty()) { if (apps.isNotEmpty()) try { req.requestFocus() } catch (_: Exception) {} }
    LazyRow(Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 4.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        itemsIndexed(apps, key = { _, a -> "f_${a.packageName}" }) { idx, app ->
            FeaturedAppBannerCard(app, colors, if (idx == 0) Modifier.focusRequester(req) else Modifier) { onClick(app) }
        }
    }
}

@Composable
private fun FeaturedAppBannerCard(app: TvAppInfo, colors: NovaColors, modifier: Modifier, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val scale = if (focused) 1.04f else 1.0f
    val border = if (focused) Brush.horizontalGradient(listOf(colors.accentColor, colors.cardFocusedBorder)) else Brush.verticalGradient(listOf(Color.White.copy(if (colors.isDark) 0.16f else 0.75f), colors.cardBorder))
    Row(
        modifier.width(176.dp).height(62.dp).graphicsLayer { scaleX = scale; scaleY = scale }.clip(RoundedCornerShape(16.dp))
            .background(if (focused) colors.cardFocusedSurface else colors.cardSurface)
            .border(if (focused) 2.dp else 1.dp, border, RoundedCornerShape(16.dp))
            .onFocusChanged { focused = it.isFocused }.focusable().clickable { onClick() }.padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(Color.White.copy(0.08f)), contentAlignment = Alignment.Center) {
            if (app.icon != null) Image(app.icon, app.label, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            else Text(app.label.take(1).uppercase(), color = colors.primaryText, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }
        Column(Modifier.weight(1f)) {
            Text(app.label, color = if (focused) colors.accentColor else colors.primaryText, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(if (focused) "Açmak için OK" else "TV Uygulaması", color = colors.secondaryText, fontSize = 10.sp, maxLines = 1)
        }
    }
}

@Composable
private fun QuickActionChip(icon: ImageVector, label: String, colors: NovaColors, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val scale = if (focused) 1.04f else 1.0f
    Surface(
        modifier = Modifier.graphicsLayer { scaleX = scale; scaleY = scale }.onFocusChanged { focused = it.isFocused }.focusable().clickable { onClick() },
        shape = RoundedCornerShape(50), color = if (focused) colors.cardFocusedSurface else colors.cardSurface,
        border = BorderStroke(if (focused) 2.dp else 1.dp, if (focused) colors.cardFocusedBorder else colors.cardBorder)
    ) {
        Row(Modifier.padding(horizontal = 13.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(icon, label, tint = if (focused) colors.accentColor else colors.primaryText, modifier = Modifier.size(15.dp))
            Text(label, color = colors.primaryText, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun AppGridSection(apps: List<TvAppInfo>, colors: NovaColors, requestFocus: Boolean, onClick: (TvAppInfo) -> Unit) {
    val req = remember { FocusRequester() }
    LaunchedEffect(apps.isNotEmpty(), requestFocus) { if (apps.isNotEmpty() && requestFocus) try { req.requestFocus() } catch (_: Exception) {} }
    LazyVerticalGrid(GridCells.Adaptive(108.dp), Modifier.fillMaxSize(), contentPadding = PaddingValues(top = 4.dp, bottom = 16.dp, start = 4.dp, end = 4.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        itemsIndexed(apps, key = { _, a -> a.packageName }) { idx, app ->
            AppCardItem(app, colors, if (idx == 0) Modifier.focusRequester(req) else Modifier) { onClick(app) }
        }
    }
}

@Composable
private fun AppCardItem(app: TvAppInfo, colors: NovaColors, modifier: Modifier, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val scale = if (focused) 1.04f else 1.0f
    val border = if (focused) Brush.verticalGradient(listOf(colors.accentColor, colors.cardFocusedBorder)) else Brush.verticalGradient(listOf(Color.White.copy(if (colors.isDark) 0.14f else 0.75f), colors.cardBorder))
    Column(
        modifier.graphicsLayer { scaleX = scale; scaleY = scale }.clip(RoundedCornerShape(16.dp))
            .background(if (focused) colors.cardFocusedSurface else colors.cardSurface)
            .border(if (focused) 2.dp else 1.dp, border, RoundedCornerShape(16.dp))
            .onFocusChanged { focused = it.isFocused }.focusable().clickable { onClick() }.padding(vertical = 11.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
    ) {
        Box(Modifier.size(44.dp).clip(CircleShape).background(Color.White.copy(0.08f)).border(if (focused) 1.5.dp else 0.dp, if (focused) colors.accentColor else Color.Transparent, CircleShape), contentAlignment = Alignment.Center) {
            if (app.icon != null) Image(app.icon, app.label, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            else Text(app.label.take(1).uppercase(), color = colors.primaryText, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(7.dp))
        Text(app.label, color = if (focused) colors.accentColor else colors.primaryText, fontSize = 12.sp, fontWeight = if (focused) FontWeight.Bold else FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun WallpaperPickerDialog(colors: NovaColors, isNight: Boolean, selected: WallpaperStyle, onSelect: (WallpaperStyle) -> Unit, onDismiss: () -> Unit) {
    val req = remember { FocusRequester() }
    LaunchedEffect(Unit) { try { req.requestFocus() } catch (_: Exception) {} }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxWidth(0.82f).fillMaxHeight(0.74f), shape = RoundedCornerShape(24.dp), color = if (colors.isDark) Color(0xFF0F172A) else Color(0xFFF8FAFC), border = BorderStroke(1.5.dp, colors.cardBorder)) {
            Column(Modifier.fillMaxSize().padding(24.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        Text("Arka Plan Seçici", color = colors.primaryText, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(2.dp))
                        Text("Aktif mod: ${if (isNight) "Akşam Teması" else "Gündüz Teması"}", color = colors.secondaryText, fontSize = 13.sp)
                    }
                    QuickActionChip(Icons.Rounded.Close, "Kapat", colors, onDismiss)
                }
                Spacer(Modifier.height(18.dp))
                LazyVerticalGrid(GridCells.Fixed(3), Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    itemsIndexed(WallpaperCatalog.allPresets, key = { _, p -> p.style.id }) { idx, preset ->
                        WallpaperPresetCard(preset, colors, preset.style == selected, if (idx == 0) Modifier.focusRequester(req) else Modifier) { onSelect(preset.style) }
                    }
                }
            }
        }
    }
}

@Composable
private fun WallpaperPresetCard(preset: WallpaperPreset, colors: NovaColors, isSelected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val scale = if (focused) 1.03f else 1.0f
    val borderColor = when { focused -> colors.cardFocusedBorder; isSelected -> colors.accentColor.copy(0.7f); else -> colors.cardBorder }
    Column(
        modifier.graphicsLayer { scaleX = scale; scaleY = scale }.clip(RoundedCornerShape(16.dp)).background(colors.cardSurface)
            .border(if (focused || isSelected) 2.dp else 1.dp, borderColor, RoundedCornerShape(16.dp))
            .onFocusChanged { focused = it.isFocused }.focusable().clickable { onClick() }.padding(12.dp)
    ) {
        Box(Modifier.fillMaxWidth().height(88.dp).clip(RoundedCornerShape(12.dp)).background(preset.brush)) {
            Canvas(Modifier.fillMaxSize()) { drawCircle(preset.orbColor, size.minDimension * 0.65f, Offset(size.width * 0.2f, size.height * 0.25f)) }
            if (isSelected) Surface(Modifier.align(Alignment.TopEnd).padding(6.dp), shape = CircleShape, color = colors.accentColor) {
                Icon(Icons.Rounded.Check, "Seçili", tint = Color.White, modifier = Modifier.padding(3.dp).size(14.dp))
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(preset.style.title, color = colors.primaryText, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(if (preset.isNightSuitable) "Akşam" else "Gündüz", color = colors.secondaryText, fontSize = 11.sp, fontWeight = FontWeight.Medium)
        }
    }
}
