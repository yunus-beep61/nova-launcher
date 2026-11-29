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
import androidx.compose.ui.geometry.CornerRadius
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
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private val CardShape = RoundedCornerShape(14.dp)
private val PillShape = RoundedCornerShape(50)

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
    var themeMode by remember { mutableStateOf(ThemeMode.NIGHT) }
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
        while (true) {
            delay(30 * 60 * 1000L)
            weather = WeatherService.fetchCurrentWeather()
        }
    }

    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, i: Intent?) {
                scope.launch { apps = repo.loadInstalledApps() }
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addDataScheme("package")
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            context.registerReceiver(receiver, filter)
        }
        onDispose { context.unregisterReceiver(receiver) }
    }

    val isNight = when (themeMode) {
        ThemeMode.AUTO -> hour < 7 || hour >= 19
        ThemeMode.DAY -> false
        ThemeMode.NIGHT -> true
    }
    val activeStyle = if (isNight) nightWp else dayWp
    val colors = remember(isNight, activeStyle) {
        getNovaColors(isNight, WallpaperCatalog.presetFor(activeStyle))
    }
    val featured = remember(apps) { apps.filter { it.isFeatured } }

    Box(
        Modifier
            .fillMaxSize()
            .background(if (colors.isDark) Color(0xFF091620) else Color(0xFFF1F5F9))
            .padding(horizontal = 32.dp, vertical = 20.dp)
    ) {
        StaticStudioBackdrop(colors = colors)

        Column(Modifier.fillMaxSize()) {
            TopHeaderSection(
                colors = colors,
                weather = weather,
                themeMode = themeMode,
                onHourChanged = { hour = it },
                onCycleTheme = {
                    themeMode = when (themeMode) {
                        ThemeMode.NIGHT -> ThemeMode.AUTO
                        ThemeMode.AUTO -> ThemeMode.DAY
                        ThemeMode.DAY -> ThemeMode.NIGHT
                    }
                },
                onOpenWp = { showPicker = true },
                onRefresh = { refreshAll() },
                onSettings = {
                    context.startActivity(
                        Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                }
            )

            Spacer(Modifier.height(12.dp))
            HorizontalDivider(thickness = 1.dp, color = colors.cardBorder.copy(alpha = 0.6f))
            Spacer(Modifier.height(12.dp))

            if (featured.isNotEmpty()) {
                Text(
                    text = "Hızlı Erişim",
                    color = colors.secondaryText,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.6.sp,
                    modifier = Modifier.padding(start = 4.dp, bottom = 8.dp)
                )
                FeaturedAppsRow(featured, colors) { repo.launchApp(it.packageName) }
                Spacer(Modifier.height(14.dp))
            }

            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(start = 4.dp, bottom = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Uygulamalar (${apps.size})",
                    color = colors.secondaryText,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.6.sp
                )
                Text(
                    text = "NOVA TV",
                    color = colors.secondaryText.copy(alpha = 0.5f),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.5.sp
                )
            }

            // weight(1f) + fillMaxWidth() ile kalan tüm ekran alanını eksiksiz kaplar
            AppGridSection(
                apps = apps,
                colors = colors,
                requestFocus = featured.isEmpty(),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                onClick = { repo.launchApp(it.packageName) }
            )
        }

        if (showPicker) {
            WallpaperPickerDialog(
                colors = colors,
                isNight = isNight,
                selected = activeStyle,
                onSelect = { chosen ->
                    if (isNight) {
                        nightWp = chosen
                        wpPrefs.saveNightWallpaper(chosen)
                    } else {
                        dayWp = chosen
                        wpPrefs.saveDayWallpaper(chosen)
                    }
                    showPicker = false
                },
                onDismiss = { showPicker = false }
            )
        }
    }
}

@Composable
private fun StaticStudioBackdrop(colors: NovaColors) {
    Canvas(
        Modifier
            .fillMaxSize()
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    ) {
        drawCircle(
            color = colors.accentGlowColor.copy(alpha = 0.16f),
            radius = size.width * 0.25f,
            center = Offset(size.width * 0.08f, size.height * 0.12f)
        )

        if (colors.isDark) {
            val tvW = size.width * 0.24f
            val tvH = tvW * 0.56f
            val tvLeft = size.width - tvW - 12.dp.toPx()
            val tvTop = size.height - tvH - 28.dp.toPx()

            drawRoundRect(
                color = Color(0xFF132433),
                topLeft = Offset(tvLeft, tvTop),
                size = Size(tvW, tvH),
                cornerRadius = CornerRadius(10.dp.toPx())
            )
            drawRoundRect(
                color = Color(0xFF284359),
                topLeft = Offset(tvLeft, tvTop),
                size = Size(tvW, tvH),
                cornerRadius = CornerRadius(10.dp.toPx()),
                style = Stroke(width = 2.dp.toPx())
            )
            drawLine(
                color = Color(0xFF284359),
                start = Offset(tvLeft + tvW * 0.25f, tvTop + tvH),
                end = Offset(tvLeft + tvW * 0.18f, tvTop + tvH + 18.dp.toPx()),
                strokeWidth = 3.dp.toPx()
            )
            drawLine(
                color = Color(0xFF284359),
                start = Offset(tvLeft + tvW * 0.75f, tvTop + tvH),
                end = Offset(tvLeft + tvW * 0.82f, tvTop + tvH + 18.dp.toPx()),
                strokeWidth = 3.dp.toPx()
            )
            val boxW = tvW * 0.28f
            val boxH = 12.dp.toPx()
            val boxLeft = tvLeft + tvW * 0.36f
            val boxTop = tvTop + tvH + 8.dp.toPx()
            drawRoundRect(
                color = Color(0xFF1B3142),
                topLeft = Offset(boxLeft, boxTop),
                size = Size(boxW, boxH),
                cornerRadius = CornerRadius(4.dp.toPx())
            )
            drawCircle(
                color = colors.accentColor,
                radius = 2.dp.toPx(),
                center = Offset(boxLeft + boxW * 0.5f, boxTop + boxH * 0.5f)
            )
        }
    }
}

@Composable
private fun TopHeaderSection(
    colors: NovaColors,
    weather: WeatherInfo?,
    themeMode: ThemeMode,
    onHourChanged: (Int) -> Unit,
    onCycleTheme: () -> Unit,
    onOpenWp: () -> Unit,
    onRefresh: () -> Unit,
    onSettings: () -> Unit
) {
    var minuteTick by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            val c = LocalDateTime.now()
            if (c.minute != minuteTick.minute || c.hour != minuteTick.hour) {
                minuteTick = c
                onHourChanged(c.hour)
            }
            delay(1000L)
        }
    }

    val greeting = remember(minuteTick.hour) {
        when (minuteTick.hour) {
            in 5..11 -> "Günaydın"
            in 12..17 -> "İyi Günler"
            in 18..22 -> "İyi Akşamlar"
            else -> "İyi Geceler"
        }
    }
    val timeText = remember(minuteTick.hour, minuteTick.minute) {
        minuteTick.format(DateTimeFormatter.ofPattern("HH:mm"))
    }
    val dateText = remember(minuteTick.dayOfYear) {
        minuteTick.format(DateTimeFormatter.ofPattern("d MMMM EEEE", Locale("tr", "TR")))
    }

    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TickRingClock(timeText = timeText, colors = colors)
            Spacer(Modifier.width(16.dp))
            Column {
                Text(
                    text = greeting,
                    color = colors.primaryText,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.3).sp
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = dateText,
                    color = colors.secondaryText,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
            }
            if (weather != null) {
                Spacer(Modifier.width(20.dp))
                WeatherBadge(weather, colors)
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val (tIcon, tLabel) = when (themeMode) {
                ThemeMode.NIGHT -> Icons.Rounded.DarkMode to "Akşam"
                ThemeMode.AUTO -> Icons.Rounded.BrightnessAuto to "Otomatik"
                ThemeMode.DAY -> Icons.Rounded.LightMode to "Gündüz"
            }
            QuickActionChip(tIcon, tLabel, colors, onCycleTheme)
            QuickActionChip(Icons.Rounded.Wallpaper, "Arka Plan", colors, onOpenWp)
            QuickActionChip(Icons.Rounded.Refresh, "Yenile", colors, onRefresh)
            QuickActionChip(Icons.Rounded.Settings, "Ayarlar", colors, onSettings)
        }
    }
}

@Composable
private fun TickRingClock(timeText: String, colors: NovaColors) {
    var seconds by remember { mutableIntStateOf(LocalDateTime.now().second) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1000L)
            seconds = LocalDateTime.now().second
        }
    }

    val sweep = (seconds / 60f) * 360f

    Box(Modifier.size(74.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val outerR = size.minDimension / 2f - 2.dp.toPx()
            val innerTickR = outerR - 5.dp.toPx()
            val ringR = innerTickR - 4.dp.toPx()

            for (i in 0 until 60) {
                val angleRad = ((i * 6f) - 90f) * (PI / 180.0)
                val isPassed = i <= seconds
                val tickColor = if (isPassed) {
                    colors.accentColor.copy(alpha = 0.85f)
                } else {
                    colors.secondaryText.copy(alpha = 0.30f)
                }
                drawLine(
                    color = tickColor,
                    start = Offset(
                        cx + (innerTickR * cos(angleRad)).toFloat(),
                        cy + (innerTickR * sin(angleRad)).toFloat()
                    ),
                    end = Offset(
                        cx + (outerR * cos(angleRad)).toFloat(),
                        cy + (outerR * sin(angleRad)).toFloat()
                    ),
                    strokeWidth = if (i % 5 == 0) 1.6.dp.toPx() else 1.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }

            val sw = 3.5.dp.toPx()
            val d = ringR * 2f
            val tl = Offset(cx - ringR, cy - ringR)
            drawArc(colors.clockTrackColor, -90f, 360f, false, tl, Size(d, d), style = Stroke(sw))
            drawArc(
                colors.clockProgressColor,
                -90f,
                sweep,
                false,
                tl,
                Size(d, d),
                style = Stroke(sw, cap = StrokeCap.Round)
            )
        }
        Text(
            text = timeText,
            color = colors.primaryText,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun WeatherBadge(w: WeatherInfo, colors: NovaColors) {
    Row(
        modifier = Modifier
            .background(colors.cardSurface, RoundedCornerShape(16.dp))
            .border(1.dp, colors.cardBorder, RoundedCornerShape(16.dp))
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            Modifier
                .size(32.dp)
                .background(colors.accentColor.copy(alpha = 0.16f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(w.icon, w.description, tint = colors.accentColor, modifier = Modifier.size(18.dp))
        }
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "${w.temperatureC}°C",
                    color = colors.primaryText,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = w.description,
                    color = colors.secondaryText,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
            }
            Text(
                text = w.city,
                color = colors.secondaryText.copy(alpha = 0.85f),
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun FeaturedAppsRow(apps: List<TvAppInfo>, colors: NovaColors, onClick: (TvAppInfo) -> Unit) {
    val req = remember { FocusRequester() }
    LaunchedEffect(apps.isNotEmpty()) {
        if (apps.isNotEmpty()) try { req.requestFocus() } catch (_: Exception) {}
    }
    LazyRow(
        Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        itemsIndexed(
            items = apps,
            key = { _, a -> "f_${a.packageName}" },
            contentType = { _, _ -> "featured_card" }
        ) { idx, app ->
            FeaturedAppBannerCard(
                app = app,
                colors = colors,
                modifier = if (idx == 0) Modifier.focusRequester(req) else Modifier,
                onClick = { onClick(app) }
            )
        }
    }
}

@Composable
private fun FeaturedAppBannerCard(
    app: TvAppInfo,
    colors: NovaColors,
    modifier: Modifier,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }

    Row(
        modifier
            .width(176.dp)
            .height(60.dp)
            .background(if (focused) colors.cardFocusedSurface else colors.cardSurface, CardShape)
            .border(
                width = if (focused) 2.dp else 1.dp,
                color = if (focused) colors.cardFocusedBorder else colors.cardBorder,
                shape = CardShape
            )
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable { onClick() }
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (app.icon != null) {
            Image(
                bitmap = app.icon,
                contentDescription = app.label,
                contentScale = ContentScale.Crop,
                filterQuality = FilterQuality.Low,
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
            )
        } else {
            Box(
                Modifier
                    .size(38.dp)
                    .background(Color.White.copy(alpha = 0.08f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = app.label.take(1).uppercase(),
                    color = colors.primaryText,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        Column(Modifier.weight(1f)) {
            Text(
                text = app.label,
                color = if (focused) colors.accentColor else colors.primaryText,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = if (focused) "Açmak için OK" else "TV Uygulaması",
                color = colors.secondaryText,
                fontSize = 10.sp,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun QuickActionChip(
    icon: ImageVector,
    label: String,
    colors: NovaColors,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .background(if (focused) colors.cardFocusedSurface else colors.cardSurface, PillShape)
            .border(
                width = if (focused) 2.dp else 1.dp,
                color = if (focused) colors.cardFocusedBorder else colors.cardBorder,
                shape = PillShape
            )
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable { onClick() }
            .padding(horizontal = 13.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (focused) colors.accentColor else colors.primaryText,
            modifier = Modifier.size(15.dp)
        )
        Text(
            text = label,
            color = colors.primaryText,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun AppGridSection(
    apps: List<TvAppInfo>,
    colors: NovaColors,
    requestFocus: Boolean,
    modifier: Modifier = Modifier,
    onClick: (TvAppInfo) -> Unit
) {
    val req = remember { FocusRequester() }
    LaunchedEffect(apps.isNotEmpty(), requestFocus) {
        if (apps.isNotEmpty() && requestFocus) try { req.requestFocus() } catch (_: Exception) {}
    }
    LazyVerticalGrid(
        columns = GridCells.Adaptive(104.dp),
        modifier = modifier,
        contentPadding = PaddingValues(top = 4.dp, bottom = 16.dp, start = 4.dp, end = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        itemsIndexed(
            items = apps,
            key = { _, a -> a.packageName },
            contentType = { _, _ -> "app_card" }
        ) { idx, app ->
            AppCardItem(
                app = app,
                colors = colors,
                modifier = if (idx == 0) Modifier.focusRequester(req) else Modifier,
                onClick = { onClick(app) }
            )
        }
    }
}

@Composable
private fun AppCardItem(
    app: TvAppInfo,
    colors: NovaColors,
    modifier: Modifier,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }

    Column(
        modifier
            .background(if (focused) colors.cardFocusedSurface else colors.cardSurface, CardShape)
            .border(
                width = if (focused) 2.dp else 1.dp,
                color = if (focused) colors.cardFocusedBorder else colors.cardBorder,
                shape = CardShape
            )
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable { onClick() }
            .padding(vertical = 11.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        if (app.icon != null) {
            Image(
                bitmap = app.icon,
                contentDescription = app.label,
                contentScale = ContentScale.Crop,
                filterQuality = FilterQuality.Low,
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
            )
        } else {
            Box(
                Modifier
                    .size(44.dp)
                    .background(Color.White.copy(alpha = 0.08f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = app.label.take(1).uppercase(),
                    color = colors.primaryText,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        Spacer(Modifier.height(7.dp))
        Text(
            text = app.label,
            color = if (focused) colors.accentColor else colors.primaryText,
            fontSize = 12.sp,
            fontWeight = if (focused) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun WallpaperPickerDialog(
    colors: NovaColors,
    isNight: Boolean,
    selected: WallpaperStyle,
    onSelect: (WallpaperStyle) -> Unit,
    onDismiss: () -> Unit
) {
    val req = remember { FocusRequester() }
    LaunchedEffect(Unit) { try { req.requestFocus() } catch (_: Exception) {} }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            Modifier
                .fillMaxWidth(0.82f)
                .fillMaxHeight(0.74f)
                .background(if (colors.isDark) Color(0xFF0D1722) else Color(0xFFF8FAFC), RoundedCornerShape(22.dp))
                .border(1.5.dp, colors.cardBorder, RoundedCornerShape(22.dp))
                .padding(24.dp)
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Arka Plan Seçici",
                        color = colors.primaryText,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "Aktif mod: ${if (isNight) "Akşam Teması" else "Gündüz Teması"}",
                        color = colors.secondaryText,
                        fontSize = 13.sp
                    )
                }
                QuickActionChip(Icons.Rounded.Close, "Kapat", colors, onDismiss)
            }
            Spacer(Modifier.height(18.dp))
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                itemsIndexed(WallpaperCatalog.allPresets, key = { _, p -> p.style.id }) { idx, preset ->
                    WallpaperPresetCard(
                        preset = preset,
                        colors = colors,
                        isSelected = preset.style == selected,
                        modifier = if (idx == 0) Modifier.focusRequester(req) else Modifier,
                        onClick = { onSelect(preset.style) }
                    )
                }
            }
        }
    }
}

@Composable
private fun WallpaperPresetCard(
    preset: WallpaperPreset,
    colors: NovaColors,
    isSelected: Boolean,
    modifier: Modifier,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val borderColor = when {
        focused -> colors.cardFocusedBorder
        isSelected -> colors.accentColor.copy(alpha = 0.7f)
        else -> colors.cardBorder
    }

    Column(
        modifier
            .background(colors.cardSurface, CardShape)
            .border(if (focused || isSelected) 2.dp else 1.dp, borderColor, CardShape)
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable { onClick() }
            .padding(12.dp)
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(88.dp)
                .background(preset.brush, RoundedCornerShape(10.dp))
        ) {
            if (isSelected) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(20.dp)
                        .background(colors.accentColor, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Check, "Seçili", tint = Color.White, modifier = Modifier.size(14.dp))
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = preset.style.title,
                color = colors.primaryText,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = if (preset.isNightSuitable) "Akşam" else "Gündüz",
                color = colors.secondaryText,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}
