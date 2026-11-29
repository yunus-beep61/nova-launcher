package com.nova.launcher

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

// ---- Renk paletleri: gündüz (07-18) açık, akşam/gece koyu ----
private class Palette(
    val bg: Color, val card: Color, val text: Color, val muted: Color,
    val accent: Color, val track: Color
)

private val Night = Palette(
    bg = Color(0xFF0A0A12), card = Color(0xFF14142A), text = Color(0xFFF4F1EA),
    muted = Color(0xFF8B8BA7), accent = Color(0xFFF5C542), track = Color(0xFF23233A)
)
private val Day = Palette(
    bg = Color(0xFFF6F2EA), card = Color(0xBFFFFFFF), text = Color(0xFF1F2933),
    muted = Color(0xFF52606D), accent = Color(0xFFD9A21B), track = Color(0xFFE4DCCB)
)

private class AppItem(val label: String, val pkg: String, val icon: ImageBitmap?)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { NovaHome(this) }
    }
}

private suspend fun loadApps(ctx: Context): List<AppItem> = withContext(Dispatchers.Default) {
    val pm = ctx.packageManager
    fun query(cat: String) = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(cat), 0)
    val list = query(Intent.CATEGORY_LEANBACK_LAUNCHER).ifEmpty { query(Intent.CATEGORY_LAUNCHER) }
    list.filter { it.activityInfo.packageName != ctx.packageName }
        .distinctBy { it.activityInfo.packageName }
        .map { ri ->
            val icon = runCatching {
                ri.loadIcon(pm).toBitmap(144, 144, Bitmap.Config.ARGB_8888).asImageBitmap()
            }.getOrNull()
            AppItem(ri.loadLabel(pm).toString(), ri.activityInfo.packageName, icon)
        }
        .sortedBy { it.label.lowercase() }
}

private fun launchApp(ctx: Context, pkg: String) {
    val pm = ctx.packageManager
    val intent = pm.getLeanbackLaunchIntentForPackage(pkg) ?: pm.getLaunchIntentForPackage(pkg)
    intent?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)?.let { ctx.startActivity(it) }
}

@Composable
private fun NovaHome(ctx: Context) {
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) { while (true) { now = LocalDateTime.now(); delay(1000) } }

    var apps by remember { mutableStateOf<List<AppItem>>(emptyList()) }
    LaunchedEffect(Unit) { apps = loadApps(ctx) }

    val day = now.hour in 7..17
    val p = if (day) Day else Night
    val greeting = when (now.hour) {
        in 5..11 -> "Günaydın"
        in 12..17 -> "İyi günler"
        in 18..22 -> "İyi akşamlar"
        else -> "İyi geceler"
    }
    val dateText = now.format(DateTimeFormatter.ofPattern("d MMMM yyyy, EEEE", Locale.forLanguageTag("tr")))

    val firstFocus = remember { FocusRequester() }
    LaunchedEffect(apps.size) {
        if (apps.isNotEmpty()) runCatching { firstFocus.requestFocus() }
    }
    BackHandler { /* ana ekranda Geri tuşu bir şey yapmaz */ }

    Box(Modifier.fillMaxSize().background(p.bg)) {
        if (day) {
            Image(
                painter = painterResource(R.drawable.bg_day),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        }
        Column(
            Modifier.fillMaxSize().padding(horizontal = 56.dp, vertical = 44.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ClockRing(now, p)
                Spacer(Modifier.width(24.dp))
                Column {
                    Text(greeting, color = p.text, fontSize = 34.sp, fontWeight = FontWeight.Bold)
                    Text(dateText, color = p.muted, fontSize = 18.sp)
                }
            }
            Column {
                Text(
                    "UYGULAMALAR", color = p.muted, fontSize = 14.sp,
                    letterSpacing = 4.sp, fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(12.dp))
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                    contentPadding = PaddingValues(vertical = 24.dp, horizontal = 8.dp)
                ) {
                    itemsIndexed(apps) { index, app ->
                        AppTile(
                            app = app, p = p,
                            modifier = if (index == 0) Modifier.focusRequester(firstFocus) else Modifier
                        ) { launchApp(ctx, app.pkg) }
                    }
                }
            }
        }
    }
}

@Composable
private fun ClockRing(now: LocalDateTime, p: Palette) {
    Box(Modifier.size(112.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = Stroke(5.dp.toPx(), cap = StrokeCap.Round)
            val inset = 4.dp.toPx()
            val arcSize = Size(size.width - 2 * inset, size.height - 2 * inset)
            drawArc(p.track, 0f, 360f, false, Offset(inset, inset), arcSize, style = stroke)
            drawArc(p.accent, -90f, now.second / 60f * 360f, false, Offset(inset, inset), arcSize, style = stroke)
        }
        Text(
            now.format(DateTimeFormatter.ofPattern("HH:mm")),
            color = p.text, fontSize = 27.sp, fontWeight = FontWeight.Light
        )
    }
}

@Composable
private fun AppTile(app: AppItem, p: Palette, modifier: Modifier, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (focused) 1.12f else 1f, label = "scale")
    Column(
        modifier
            .width(120.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .onFocusChanged { focused = it.isFocused }
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier
                .size(96.dp)
                .clip(CircleShape)
                .background(p.card)
                .then(if (focused) Modifier.border(3.dp, p.accent, CircleShape) else Modifier),
            contentAlignment = Alignment.Center
        ) {
            app.icon?.let { Image(it, app.label, Modifier.size(68.dp)) }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            app.label,
            color = if (focused) p.text else p.muted,
            fontSize = 16.sp,
            fontWeight = if (focused) FontWeight.Bold else FontWeight.Normal,
            maxLines = 2,
            textAlign = TextAlign.Center
        )
    }
}
