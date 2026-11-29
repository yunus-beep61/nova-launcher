package com.nova.launcher

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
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
        setContent {
            NovaLauncherApp()
        }
    }
}

@Composable
fun NovaLauncherApp() {
    val context = LocalContext.current
    val repository = remember { AppRepository(context) }
    val wallpaperPrefs = remember { WallpaperPreferences(context) }
    val coroutineScope = rememberCoroutineScope()

    var apps by remember { mutableStateOf<List<TvAppInfo>>(emptyList()) }
    var themeMode by remember { mutableStateOf(ThemeMode.AUTO) }
    var currentHour by remember { mutableIntStateOf(LocalDateTime.now().hour) }

    var dayWallpaper by remember { mutableStateOf(wallpaperPrefs.loadDayWallpaper()) }
    var nightWallpaper by remember { mutableStateOf(wallpaperPrefs.loadNightWallpaper()) }
    var showWallpaperPicker by remember { mutableStateOf(false) }

    BackHandler(enabled = true) {
        if (showWallpaperPicker) {
            showWallpaperPicker = false
        }
    }

    fun refreshApps() {
        coroutineScope.launch {
            apps = repository.loadInstalledApps()
        }
    }

    LaunchedEffect(Unit) {
        refreshApps()
    }

    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                refreshApps()
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addDataScheme("package")
        }
        context.registerReceiver(receiver, filter)
        onDispose { context.unregisterReceiver(receiver) }
    }

    val isNight = when (themeMode) {
        ThemeMode.AUTO -> currentHour < 7 || currentHour >= 19
        ThemeMode.DAY -> false
        ThemeMode.NIGHT -> true
    }

    val activeWallpaperStyle = if (isNight) nightWallpaper else dayWallpaper
    val activeWallpaperPreset = remember(activeWallpaperStyle) {
        WallpaperCatalog.presetFor(activeWallpaperStyle)
    }
    val colors = remember(isNight, activeWallpaperPreset) {
        getNovaColors(isNight, activeWallpaperPreset)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.backgroundBrush)
            .padding(horizontal = 44.dp, vertical = 32.dp)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                color = colors.accentGlowColor,
                radius = size.width * 0.45f,
                center = Offset(size.width * 0.15f, size.height * 0.10f)
            )
        }

        Column(modifier = Modifier.fillMaxSize()) {
            TopHeaderSection(
                colors = colors,
                themeMode = themeMode,
                onHourChanged = { currentHour = it },
                onCycleTheme = {
                    themeMode = when (themeMode) {
                        ThemeMode.AUTO -> ThemeMode.DAY
                        ThemeMode.DAY -> ThemeMode.NIGHT
                        ThemeMode.NIGHT -> ThemeMode.AUTO
                    }
                },
                onOpenWallpaperPicker = { showWallpaperPicker = true },
                onRefresh = { refreshApps() },
                onOpenSettings = {
                    context.startActivity(
                        Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                }
            )

            Spacer(modifier = Modifier.height(28.dp))

            AppGridSection(
                apps = apps,
                colors = colors,
                onAppClick = { app -> repository.launchApp(app.packageName) }
            )
        }

        if (showWallpaperPicker) {
            WallpaperPickerDialog(
                colors = colors,
                isNightTheme = isNight,
                selectedStyle = activeWallpaperStyle,
                onSelectWallpaper = { chosenStyle ->
                    if (isNight) {
                        nightWallpaper = chosenStyle
                        wallpaperPrefs.saveNightWallpaper(chosenStyle)
                    } else {
                        dayWallpaper = chosenStyle
                        wallpaperPrefs.saveDayWallpaper(chosenStyle)
                    }
                    showWallpaperPicker = false
                },
                onDismiss = { showWallpaperPicker = false }
            )
        }
    }
}

@Composable
private fun WallpaperPickerDialog(
    colors: NovaColors,
    isNightTheme: Boolean,
    selectedStyle: WallpaperStyle,
    onSelectWallpaper: (WallpaperStyle) -> Unit,
    onDismiss: () -> Unit
) {
    val firstCardFocusRequester = remember { FocusRequester() }
    val targetLabel = if (isNightTheme) "Akşam Teması" else "Gündüz Teması"

    LaunchedEffect(Unit) {
        try {
            firstCardFocusRequester.requestFocus()
        } catch (_: Exception) {
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.84f)
                .fillMaxHeight(0.76f),
            shape = RoundedCornerShape(28.dp),
            color = if (colors.isDark) Color(0xFF0F172A) else Color(0xFFF8FAFC),
            border = BorderStroke(1.5.dp, colors.cardBorder)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(28.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Arka Plan Seçici",
                            color = colors.primaryText,
                            fontSize = 26.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Aktif mod: $targetLabel • Bulanıklık yok, yüksek netlik",
                            color = colors.secondaryText,
                            fontSize = 14.sp
                        )
                    }

                    QuickActionChip(
                        icon = Icons.Rounded.Close,
                        label = "Kapat",
                        colors = colors,
                        onClick = onDismiss
                    )
                }

                Spacer(modifier = Modifier.height(22.dp))

                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    itemsIndexed(
                        items = WallpaperCatalog.allPresets,
                        key = { _, item -> item.style.id }
                    ) { index, preset ->
                        val isSelected = preset.style == selectedStyle
                        val cardMod = if (index == 0) {
                            Modifier.focusRequester(firstCardFocusRequester)
                        } else {
                            Modifier
                        }

                        WallpaperPresetCard(
                            preset = preset,
                            colors = colors,
                            isSelected = isSelected,
                            modifier = cardMod,
                            onClick = { onSelectWallpaper(preset.style) }
                        )
                    }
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
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }

    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.05f else 1.0f,
        animationSpec = tween(durationMillis = 130, easing = FastOutSlowInEasing),
        label = "wpScale"
    )

    val borderColor = when {
        isFocused -> colors.cardFocusedBorder
        isSelected -> colors.accentColor.copy(alpha = 0.7f)
        else -> colors.cardBorder
    }

    Column(
        modifier = modifier
            .scale(scale)
            .clip(RoundedCornerShape(20.dp))
            .background(colors.cardSurface)
            .border(
                width = if (isFocused || isSelected) 2.5.dp else 1.dp,
                color = borderColor,
                shape = RoundedCornerShape(20.dp)
            )
            .onFocusChanged { isFocused = it.isFocused }
            .onKeyEvent { event ->
                if (event.type == KeyEventType.KeyUp &&
                    (event.key == Key.DirectionCenter || event.key == Key.Enter)
                ) {
                    onClick()
                    true
                } else false
            }
            .focusable()
            .clickable { onClick() }
            .padding(14.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(104.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(preset.brush)
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawCircle(
                    color = preset.orbColor,
                    radius = size.minDimension * 0.65f,
                    center = Offset(size.width * 0.2f, size.height * 0.25f)
                )
            }

            if (isSelected) {
                Surface(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp),
                    shape = CircleShape,
                    color = colors.accentColor
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = "Seçili",
                        tint = Color.White,
                        modifier = Modifier
                            .padding(4.dp)
                            .size(16.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = preset.style.title,
                color = colors.primaryText,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Text(
                text = if (preset.isNightSuitable) "Akşam" else "Gündüz",
                color = colors.secondaryText,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
private fun TopHeaderSection(
    colors: NovaColors,
    themeMode: ThemeMode,
    onHourChanged: (Int) -> Unit,
    onCycleTheme: () -> Unit,
    onOpenWallpaperPicker: () -> Unit,
    onRefresh: () -> Unit,
    onOpenSettings: () -> Unit
) {
    var now by remember { mutableStateOf(LocalDateTime.now()) }

    LaunchedEffect(Unit) {
        while (true) {
            val current = LocalDateTime.now()
            now = current
            onHourChanged(current.hour)
            delay(1000L)
        }
    }

    val greeting = remember(now.hour) {
        when (now.hour) {
            in 5..11 -> "Günaydın"
            in 12..17 -> "İyi Günler"
            in 18..22 -> "İyi Akşamlar"
            else -> "İyi Geceler"
        }
    }

    val timeText = remember(now.hour, now.minute) {
        now.format(DateTimeFormatter.ofPattern("HH:mm"))
    }

    val dateText = remember(now.dayOfYear) {
        now.format(DateTimeFormatter.ofPattern("d MMMM EEEE", Locale("tr", "TR")))
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            RingClock(
                seconds = now.second,
                timeText = timeText,
                colors = colors
            )

            Spacer(modifier = Modifier.width(24.dp))

            Column {
                Text(
                    text = greeting,
                    color = colors.primaryText,
                    fontSize = 32.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.5).sp
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = dateText,
                    color = colors.secondaryText,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val (themeIcon, themeLabel) = when (themeMode) {
                ThemeMode.AUTO -> Icons.Rounded.BrightnessAuto to "Otomatik"
                ThemeMode.DAY -> Icons.Rounded.LightMode to "Gündüz"
                ThemeMode.NIGHT -> Icons.Rounded.DarkMode to "Akşam"
            }

            QuickActionChip(
                icon = themeIcon,
                label = themeLabel,
                colors = colors,
                onClick = onCycleTheme
            )

            QuickActionChip(
                icon = Icons.Rounded.Wallpaper,
                label = "Arka Plan",
                colors = colors,
                onClick = onOpenWallpaperPicker
            )

            QuickActionChip(
                icon = Icons.Rounded.Refresh,
                label = "Yenile",
                colors = colors,
                onClick = onRefresh
            )

            QuickActionChip(
                icon = Icons.Rounded.Settings,
                label = "Ayarlar",
                colors = colors,
                onClick = onOpenSettings
            )
        }
    }
}

@Composable
private fun RingClock(
    seconds: Int,
    timeText: String,
    colors: NovaColors
) {
    val sweepAngle by animateFloatAsState(
        targetValue = (seconds / 60f) * 360f,
        animationSpec = tween(durationMillis = 250, easing = FastOutSlowInEasing),
        label = "clockSweep"
    )

    Box(
        modifier = Modifier.size(96.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokeWidth = 5.dp.toPx()
            val diameter = size.minDimension - strokeWidth
            val topLeft = Offset(strokeWidth / 2f, strokeWidth / 2f)

            drawArc(
                color = colors.clockTrackColor,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = Size(diameter, diameter),
                style = Stroke(width = strokeWidth)
            )

            drawArc(
                color = colors.clockProgressColor,
                startAngle = -90f,
                sweepAngle = sweepAngle,
                useCenter = false,
                topLeft = topLeft,
                size = Size(diameter, diameter),
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )
        }

        Text(
            text = timeText,
            color = colors.primaryText,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun QuickActionChip(
    icon: ImageVector,
    label: String,
    colors: NovaColors,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }

    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.07f else 1.0f,
        animationSpec = tween(durationMillis = 130, easing = FastOutSlowInEasing),
        label = "chipScale"
    )

    val bgColor by animateColorAsState(
        targetValue = if (isFocused) colors.cardFocusedSurface else colors.cardSurface,
        animationSpec = tween(durationMillis = 130),
        label = "chipBg"
    )

    val borderColor = if (isFocused) colors.cardFocusedBorder else colors.cardBorder

    Surface(
        modifier = Modifier
            .scale(scale)
            .onFocusChanged { isFocused = it.isFocused }
            .onKeyEvent { event ->
                if (event.type == KeyEventType.KeyUp &&
                    (event.key == Key.DirectionCenter || event.key == Key.Enter)
                ) {
                    onClick()
                    true
                } else false
            }
            .focusable()
            .clickable { onClick() },
        shape = RoundedCornerShape(50),
        color = bgColor,
        border = BorderStroke(if (isFocused) 2.dp else 1.dp, borderColor)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (isFocused) colors.accentColor else colors.primaryText,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = label,
                color = colors.primaryText,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun AppGridSection(
    apps: List<TvAppInfo>,
    colors: NovaColors,
    onAppClick: (TvAppInfo) -> Unit
) {
    val firstItemFocusRequester = remember { FocusRequester() }

    LaunchedEffect(apps.isNotEmpty()) {
        if (apps.isNotEmpty()) {
            try {
                firstItemFocusRequester.requestFocus()
            } catch (_: Exception) {
            }
        }
    }

    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 148.dp),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp, start = 4.dp, end = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(20.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        itemsIndexed(
            items = apps,
            key = { _, app -> app.packageName }
        ) { index, app ->
            val itemModifier = if (index == 0) {
                Modifier.focusRequester(firstItemFocusRequester)
            } else {
                Modifier
            }

            AppCardItem(
                app = app,
                colors = colors,
                modifier = itemModifier,
                onClick = { onAppClick(app) }
            )
        }
    }
}

@Composable
private fun AppCardItem(
    app: TvAppInfo,
    colors: NovaColors,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }

    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.08f else 1.0f,
        animationSpec = tween(durationMillis = 130, easing = FastOutSlowInEasing),
        label = "cardScale"
    )

    val bgColor by animateColorAsState(
        targetValue = if (isFocused) colors.cardFocusedSurface else colors.cardSurface,
        animationSpec = tween(durationMillis = 130),
        label = "cardBg"
    )

    val borderColor = if (isFocused) colors.cardFocusedBorder else colors.cardBorder

    Column(
        modifier = modifier
            .scale(scale)
            .clip(RoundedCornerShape(22.dp))
            .background(bgColor)
            .border(
                width = if (isFocused) 2.5.dp else 1.dp,
                color = borderColor,
                shape = RoundedCornerShape(22.dp)
            )
            .onFocusChanged { isFocused = it.isFocused }
            .onKeyEvent { event ->
                if (event.type == KeyEventType.KeyUp &&
                    (event.key == Key.DirectionCenter || event.key == Key.Enter)
                ) {
                    onClick()
                    true
                } else false
            }
            .focusable()
            .clickable { onClick() }
            .padding(vertical = 18.dp, horizontal = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.08f))
                .border(
                    width = if (isFocused) 2.dp else 0.dp,
                    color = if (isFocused) colors.accentColor else Color.Transparent,
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            if (app.icon != null) {
                Image(
                    bitmap = app.icon,
                    contentDescription = app.label,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Text(
                    text = app.label.take(1).uppercase(),
                    color = colors.primaryText,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Text(
            text = app.label,
            color = if (isFocused) colors.accentColor else colors.primaryText,
            fontSize = 14.sp,
            fontWeight = if (isFocused) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
