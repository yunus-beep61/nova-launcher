package com.nova.launcher

import android.content.*
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.os.*
import android.provider.Settings
import android.text.SpannableString
import android.text.Spanned
import android.text.TextUtils
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.util.TypedValue
import android.view.*
import android.view.animation.DecelerateInterpolator
import android.widget.*
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import kotlinx.coroutines.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

class MainActivity : AppCompatActivity() {

    private lateinit var repo: AppRepository
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val clockHandler = Handler(Looper.getMainLooper())
    private val animInterpolator = DecelerateInterpolator()

    private lateinit var rootLayout: FrameLayout
    private lateinit var backdropView: StudioBackdropView
    private lateinit var brandTitleView: TextView
    private lateinit var clockView: TickClockView
    private lateinit var greetingText: TextView
    private lateinit var dateText: TextView
    private lateinit var weatherCard: LinearLayout
    private lateinit var weatherEmoji: TextView
    private lateinit var weatherTemp: TextView
    private lateinit var weatherCity: TextView
    private lateinit var featuredLabel: TextView
    private lateinit var featuredRecycler: RecyclerView
    private lateinit var appsHeaderText: TextView
    private lateinit var appsRecycler: RecyclerView

    private var isNightTheme = true
    private var currentPresetIndex = 0

    private val presets = listOf(
        Triple("Nova Stüdyo", intArrayOf(0xFF0A2432.toInt(), 0xFF0A1620.toInt(), 0xFF070D14.toInt()), 0xFF2DD4BF.toInt()),
        Triple("Gece Mavisi", intArrayOf(0xFF172554.toInt(), 0xFF0B132B.toInt(), 0xFF050811.toInt()), 0xFF38BDF8.toInt()),
        Triple("Zümrüt Akşam", intArrayOf(0xFF064E3B.toInt(), 0xFF082026.toInt(), 0xFF050B0E.toInt()), 0xFF34D399.toInt()),
        Triple("Derin Mor", intArrayOf(0xFF2E1065.toInt(), 0xFF130929.toInt(), 0xFF07050E.toInt()), 0xFFA78BFA.toInt()),
        Triple("Gündüz Ferahlığı", intArrayOf(0xFFE0F2FE.toInt(), 0xFFF0F9FF.toInt(), 0xFFE2E8F0.toInt()), 0xFF0284C7.toInt())
    )

    private val clockRunnable = object : Runnable {
        override fun run() {
            updateClockAndGreeting()
            clockHandler.postDelayed(this, 1000L)
        }
    }

    private val pkgReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            loadApps()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {}
        })

        repo = AppRepository(this)
        setContentView(buildRootUi())
        applyTheme()

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addDataScheme("package")
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(pkgReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(pkgReceiver, filter)
        }

        loadApps()
        loadWeather()
        clockHandler.post(clockRunnable)
    }

    override fun onDestroy() {
        clockHandler.removeCallbacks(clockRunnable)
        try { unregisterReceiver(pkgReceiver) } catch (_: Exception) {}
        scope.cancel()
        super.onDestroy()
    }

    private fun dp(v: Int): Int = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics
    ).toInt()

    private fun buildRootUi(): View {
        rootLayout = FrameLayout(this).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            clipChildren = false
            clipToPadding = false
        }

        backdropView = StudioBackdropView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        rootLayout.addView(backdropView)

        val mainColumn = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            clipToPadding = false
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            setPadding(dp(34), dp(22), dp(34), dp(14))
        }

        // 1. ÜST BAR (Nova Launcher Logosu + 60 Çentikli Saat + Karşılama + Hava Durumu + Butonlar)
        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            clipChildren = false
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        brandTitleView = TextView(this).apply {
            val raw = "Nova\nLauncher"
            val span = SpannableString(raw)
            span.setSpan(ForegroundColorSpan(0xFF2DD4BF.toInt()), 0, 4, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            span.setSpan(RelativeSizeSpan(0.76f), 5, raw.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            text = span
            textSize = 21f
            lineSpacingMultiplier = 0.92f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = dp(18) }
        }
        topBar.addView(brandTitleView)

        clockView = TickClockView(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(78), dp(78))
        }
        topBar.addView(clockView)

        val greetCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginStart = dp(14) }
        }
        greetingText = TextView(this).apply {
            textSize = 21f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
        }
        dateText = TextView(this).apply {
            textSize = 13f
            setTextColor(0xFFA5F3FC.toInt())
        }
        greetCol.addView(greetingText)
        greetCol.addView(dateText)
        topBar.addView(greetCol)

        weatherCard = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            visibility = View.GONE
            setPadding(dp(14), dp(8), dp(16), dp(8))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginStart = dp(20) }
            background = makeCardBg(0xCC132634.toInt(), 0xFF2B4A5E.toInt(), 14)
        }
        weatherEmoji = TextView(this).apply {
            textSize = 20f
            setPadding(0, 0, dp(10), 0)
        }
        val weatherInfoCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        weatherTemp = TextView(this).apply {
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
        }
        weatherCity = TextView(this).apply {
            textSize = 11f
            setTextColor(0xFF94A3B8.toInt())
        }
        weatherInfoCol.addView(weatherTemp)
        weatherInfoCol.addView(weatherCity)
        weatherCard.addView(weatherEmoji)
        weatherCard.addView(weatherInfoCol)
        topBar.addView(weatherCard)

        topBar.addView(View(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, 1, 1f)
        })

        topBar.addView(makeActionChip("🎨 Arka Plan") {
            currentPresetIndex = (currentPresetIndex + 1) % presets.size
            applyTheme()
        })
        topBar.addView(makeActionChip("🔄 Yenile") {
            loadApps()
            loadWeather()
            Toast.makeText(this, "Yenilendi", Toast.LENGTH_SHORT).show()
        })
        topBar.addView(makeActionChip("⚙️ Ayarlar") {
            startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        })

        mainColumn.addView(topBar)

        mainColumn.addView(View(this).apply {
            setBackgroundColor(0x2A2DD4BF)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(1)
            ).apply { topMargin = dp(12); bottomMargin = dp(12) }
        })

        // 2. HIZLI ERİŞİM ŞERİDİ (Marka Renkli Büyük Kartlar)
        featuredLabel = TextView(this).apply {
            text = "HIZLI ERİŞİM"
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            letterSpacing = 0.08f
            setTextColor(0xFFCBD5E1.toInt())
            visibility = View.GONE
            setPadding(dp(4), 0, 0, dp(8))
        }
        mainColumn.addView(featuredLabel)

        featuredRecycler = RecyclerView(this).apply {
            layoutManager = LinearLayoutManager(this@MainActivity, LinearLayoutManager.HORIZONTAL, false)
            visibility = View.GONE
            clipChildren = false
            clipToPadding = false
            setHasFixedSize(true)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(74)
            ).apply { bottomMargin = dp(14) }
        }
        mainColumn.addView(featuredRecycler)

        // 3. UYGULAMALAR BAŞLIĞI
        val appsHeaderRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(6) }
        }
        appsHeaderText = TextView(this).apply {
            text = "UYGULAMALAR"
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            letterSpacing = 0.08f
            setTextColor(0xFFCBD5E1.toInt())
            setPadding(dp(4), 0, 0, 0)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        appsHeaderRow.addView(appsHeaderText)
        mainColumn.addView(appsHeaderRow)

        // 4. 10 SÜTUNLU PARLAYAN UYGULAMA IZGARASI
        appsRecycler = RecyclerView(this).apply {
            layoutManager = GridLayoutManager(this@MainActivity, 10)
            clipChildren = false
            clipToPadding = false
            setPadding(dp(2), dp(6), dp(2), dp(16))
            setHasFixedSize(true)
            setItemViewCacheSize(40)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
            )
        }
        mainColumn.addView(appsRecycler)

        rootLayout.addView(mainColumn)
        return rootLayout
    }

    private fun animateFocus(view: View, hasFocus: Boolean, scale: Float = 1.07f) {
        view.animate().cancel()
        view.animate()
            .scaleX(if (hasFocus) scale else 1.0f)
            .scaleY(if (hasFocus) scale else 1.0f)
            .translationZ(if (hasFocus) dp(8).toFloat() else 0f)
            .setDuration(140L)
            .setInterpolator(animInterpolator)
            .start()
    }

    private fun makeActionChip(label: String, onClick: () -> Unit): TextView {
        return TextView(this).apply {
            text = label
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            setPadding(dp(15), dp(9), dp(15), dp(9))
            isFocusable = true
            isFocusableInTouchMode = false
            background = makeCardBg(0xCC132634.toInt(), 0xFF2B4A5E.toInt(), 12)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginStart = dp(8) }

            setOnFocusChangeListener { v, hasFocus ->
                val accent = presets[currentPresetIndex].third
                v.background = if (hasFocus) {
                    makeCardBg(0xFF1A3A4A.toInt(), accent, 12, strokeDp = 2)
                } else {
                    makeCardBg(0xCC132634.toInt(), 0xFF2B4A5E.toInt(), 12, strokeDp = 1)
                }
                animateFocus(v, hasFocus, 1.06f)
            }
            setOnClickListener { onClick() }
        }
    }

    private fun makeCardBg(fillColor: Int, strokeColor: Int, radiusDp: Int, strokeDp: Int = 1): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(radiusDp).toFloat()
            setColor(fillColor)
            setStroke(dp(strokeDp), strokeColor)
        }
    }

    private fun makeGradientCardBg(colors: IntArray, strokeColor: Int, radiusDp: Int, strokeDp: Int = 1): GradientDrawable {
        return GradientDrawable(GradientDrawable.Orientation.TL_BR, colors).apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(radiusDp).toFloat()
            setStroke(dp(strokeDp), strokeColor)
        }
    }

    private fun brandGradientFor(pkg: String): IntArray {
        val p = pkg.lowercase()
        return when {
            p.contains("youtube") -> intArrayOf(0xFF3B1219.toInt(), 0xFF1D141C.toInt())
            p.contains("netflix") -> intArrayOf(0xFF3F1115.toInt(), 0xFF1B1217.toInt())
            p.contains("amazon") || p.contains("prime") -> intArrayOf(0xFF10324A.toInt(), 0xFF11202E.toInt())
            p.contains("disney") -> intArrayOf(0xFF172554.toInt(), 0xFF0F172A.toInt())
            p.contains("spotify") -> intArrayOf(0xFF0E3826.toInt(), 0xFF112224.toInt())
            p.contains("kodi") || p.contains("vlc") || p.contains("stremio") -> intArrayOf(0xFF12344D.toInt(), 0xFF12212E.toInt())
            else -> intArrayOf(0xFF162C3B.toInt(), 0xFF101F2B.toInt())
        }
    }

    private fun applyTheme() {
        val (_, gradColors, accent) = presets[currentPresetIndex]
        isNightTheme = currentPresetIndex != 4
        rootLayout.background = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            gradColors
        )
        backdropView.glowColor = accent
        backdropView.isDark = isNightTheme
        backdropView.invalidate()

        clockView.accentColor = accent
        clockView.isDark = isNightTheme

        val raw = "Nova\nLauncher"
        val span = SpannableString(raw)
        span.setSpan(ForegroundColorSpan(accent), 0, 4, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        span.setSpan(RelativeSizeSpan(0.76f), 5, raw.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        brandTitleView.text = span
        brandTitleView.setTextColor(if (isNightTheme) Color.WHITE else 0xFF0F172A.toInt())

        greetingText.setTextColor(if (isNightTheme) Color.WHITE else 0xFF0F172A.toInt())
        dateText.setTextColor(if (isNightTheme) 0xFF94A3B8.toInt() else 0xFF475569.toInt())
        weatherTemp.setTextColor(if (isNightTheme) Color.WHITE else 0xFF0F172A.toInt())
        weatherCard.background = makeCardBg(
            if (isNightTheme) 0xCC132634.toInt() else Color.WHITE,
            if (isNightTheme) 0xFF2B4A5E.toInt() else 0xFFCBD5E1.toInt(),
            14
        )
        appsRecycler.adapter?.notifyDataSetChanged()
        featuredRecycler.adapter?.notifyDataSetChanged()
    }

    private fun updateClockAndGreeting() {
        val now = Date()
        val tr = Locale("tr", "TR")
        val hour = SimpleDateFormat("HH", Locale.US).format(now).toIntOrNull() ?: 12
        val min = SimpleDateFormat("mm", Locale.US).format(now).toIntOrNull() ?: 0
        val sec = SimpleDateFormat("ss", Locale.US).format(now).toIntOrNull() ?: 0

        clockView.updateTime(hour, min, sec)
        greetingText.text = when (hour) {
            in 5..11 -> "Günaydın"
            in 12..17 -> "İyi Günler"
            in 18..22 -> "İyi Akşamlar"
            else -> "İyi Geceler"
        }
        dateText.text = SimpleDateFormat("d MMMM EEEE", tr).format(now)
    }

    private fun loadApps() {
        scope.launch {
            val allApps = repo.loadInstalledApps()
            val featured = allApps.filter { it.isFeatured }

            appsHeaderText.text = "UYGULAMALAR (${allApps.size})"

            if (featured.isNotEmpty()) {
                featuredLabel.visibility = View.VISIBLE
                featuredRecycler.visibility = View.VISIBLE
                featuredRecycler.adapter = FeaturedAdapter(featured)
            } else {
                featuredLabel.visibility = View.GONE
                featuredRecycler.visibility = View.GONE
            }

            appsRecycler.adapter = AppsGridAdapter(allApps)
            appsRecycler.post {
                if (featured.isNotEmpty()) {
                    featuredRecycler.getChildAt(0)?.requestFocus()
                } else {
                    appsRecycler.getChildAt(0)?.requestFocus()
                }
            }
        }
    }

    private fun loadWeather() {
        scope.launch {
            val info = WeatherService.fetchCurrentWeather()
            if (info != null) {
                weatherEmoji.text = info.emoji
                weatherTemp.text = "${info.temperatureC}°C • ${info.description}"
                weatherCity.text = info.city
                weatherCard.visibility = View.VISIBLE
            }
        }
    }

    // --- RENKLİ HIZLI ERİŞİM KARTLARI ---
    private inner class FeaturedAdapter(private val items: List<TvAppInfo>) :
        RecyclerView.Adapter<FeaturedAdapter.VH>() {

        inner class VH(val row: LinearLayout, val icon: ImageView, val title: TextView) :
            RecyclerView.ViewHolder(row)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val row = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                setPadding(dp(16), dp(10), dp(18), dp(10))
                isFocusable = true
                isFocusableInTouchMode = false
                layoutParams = RecyclerView.LayoutParams(dp(196), dp(68)).apply {
                    marginEnd = dp(14)
                }
            }
            val icon = ImageView(this@MainActivity).apply {
                scaleType = ImageView.ScaleType.FIT_CENTER
                layoutParams = LinearLayout.LayoutParams(dp(38), dp(38))
            }
            val title = TextView(this@MainActivity).apply {
                textSize = 15f
                typeface = Typeface.DEFAULT_BOLD
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { marginStart = dp(12) }
            }
            row.addView(icon)
            row.addView(title)
            return VH(row, icon, title)
        }

        override fun onBindViewHolder(holder: VH, position: Int) {
            val app = items[position]
            holder.icon.setImageDrawable(app.icon)
            holder.title.text = app.label

            val cardGrad = if (isNightTheme) brandGradientFor(app.packageName) else intArrayOf(Color.WHITE, 0xFFF1F5F9.toInt())
            val normalStroke = if (isNightTheme) 0xFF2C485B.toInt() else 0xFFCBD5E1.toInt()
            val normalText = if (isNightTheme) Color.WHITE else 0xFF0F172A.toInt()

            holder.title.setTextColor(normalText)
            holder.row.background = makeGradientCardBg(cardGrad, normalStroke, 14, 1)
            holder.row.scaleX = 1.0f
            holder.row.scaleY = 1.0f

            holder.row.setOnFocusChangeListener { v, hasFocus ->
                val accent = presets[currentPresetIndex].third
                if (hasFocus) {
                    v.background = makeGradientCardBg(cardGrad, accent, 14, 2)
                    holder.title.setTextColor(accent)
                } else {
                    v.background = makeGradientCardBg(cardGrad, normalStroke, 14, 1)
                    holder.title.setTextColor(normalText)
                }
                animateFocus(v, hasFocus, 1.06f)
            }
            holder.row.setOnClickListener { repo.launchApp(app.packageName) }
        }

        override fun getItemCount(): Int = items.size
    }

    // --- 10 SÜTUNLU PARLAYAN UYGULAMA IZGARASI ---
    private inner class AppsGridAdapter(private val items: List<TvAppInfo>) :
        RecyclerView.Adapter<AppsGridAdapter.VH>() {

        inner class VH(val card: LinearLayout, val iconBox: FrameLayout, val icon: ImageView, val title: TextView) :
            RecyclerView.ViewHolder(card)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val card = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(6), dp(10), dp(6), dp(8))
                isFocusable = true
                isFocusableInTouchMode = false
                layoutParams = RecyclerView.LayoutParams(
                    RecyclerView.LayoutParams.MATCH_PARENT,
                    dp(98)
                ).apply {
                    setMargins(dp(5), dp(5), dp(5), dp(5))
                }
            }
            val iconBox = FrameLayout(this@MainActivity).apply {
                layoutParams = LinearLayout.LayoutParams(dp(52), dp(52))
                setPadding(dp(4), dp(4), dp(4), dp(4))
            }
            val icon = ImageView(this@MainActivity).apply {
                scaleType = ImageView.ScaleType.FIT_CENTER
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            }
            iconBox.addView(icon)

            val title = TextView(this@MainActivity).apply {
                textSize = 11.5f
                gravity = Gravity.CENTER
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(6) }
            }
            card.addView(iconBox)
            card.addView(title)
            return VH(card, iconBox, icon, title)
        }

        override fun onBindViewHolder(holder: VH, position: Int) {
            val app = items[position]
            holder.icon.setImageDrawable(app.icon)
            holder.title.text = app.label

            val normalBg = if (isNightTheme) 0xAA132533.toInt() else Color.WHITE
            val normalStroke = if (isNightTheme) 0xFF233B4B.toInt() else 0xFFCBD5E1.toInt()
            val normalText = if (isNightTheme) 0xFFE2E8F0.toInt() else 0xFF0F172A.toInt()

            holder.title.setTextColor(normalText)
            holder.title.typeface = Typeface.DEFAULT
            holder.card.background = makeCardBg(normalBg, normalStroke, 14, 1)
            holder.card.scaleX = 1.0f
            holder.card.scaleY = 1.0f

            holder.card.setOnFocusChangeListener { v, hasFocus ->
                val accent = presets[currentPresetIndex].third
                if (hasFocus) {
                    v.background = makeGradientCardBg(
                        intArrayOf(0xFF1D3B4C.toInt(), 0xFF132938.toInt()),
                        accent,
                        14,
                        2
                    )
                    holder.title.setTextColor(accent)
                    holder.title.typeface = Typeface.DEFAULT_BOLD
                } else {
                    v.background = makeCardBg(normalBg, normalStroke, 14, 1)
                    holder.title.setTextColor(normalText)
                    holder.title.typeface = Typeface.DEFAULT
                }
                animateFocus(v, hasFocus, 1.08f)
            }
            holder.card.setOnClickListener { repo.launchApp(app.packageName) }
        }

        override fun getItemCount(): Int = items.size
    }

    // --- 60 ÇENTİKLİ PARLAYAN KADRAN SAAT ---
    private class TickClockView(context: Context) : View(context) {
        var accentColor: Int = 0xFF2DD4BF.toInt()
        var isDark: Boolean = true
        private var timeStr = "00:00"
        private var seconds = 0

        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.DEFAULT_BOLD
        }
        private val arcRect = RectF()

        fun updateTime(h: Int, m: Int, s: Int) {
            timeStr = String.format(Locale.US, "%02d:%02d", h, m)
            seconds = s
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val cx = width / 2f
            val cy = height / 2f
            val outerR = min(cx, cy) - 4f
            val innerTickR = outerR - 11f
            val ringR = innerTickR - 8f

            paint.style = Paint.Style.STROKE
            paint.strokeCap = Paint.Cap.ROUND

            for (i in 0 until 60) {
                val rad = ((i * 6f) - 90f) * (PI / 180.0)
                paint.color = if (i <= seconds) accentColor else 0x5594A3B8
                paint.strokeWidth = if (i % 5 == 0) 3.4f else 2f
                canvas.drawLine(
                    cx + (innerTickR * cos(rad)).toFloat(),
                    cy + (innerTickR * sin(rad)).toFloat(),
                    cx + (outerR * cos(rad)).toFloat(),
                    cy + (outerR * sin(rad)).toFloat(),
                    paint
                )
            }

            paint.strokeWidth = 6f
            paint.color = 0x3394A3B8
            arcRect.set(cx - ringR, cy - ringR, cx + ringR, cy + ringR)
            canvas.drawArc(arcRect, -90f, 360f, false, paint)

            paint.color = accentColor
            canvas.drawArc(arcRect, -90f, (seconds / 60f) * 360f, false, paint)

            textPaint.color = if (isDark) Color.WHITE else 0xFF0F172A.toInt()
            textPaint.textSize = height * 0.23f
            val yPos = cy - (textPaint.descent() + textPaint.ascent()) / 2f
            canvas.drawText(timeStr, cx, yPos, textPaint)
        }
    }

    // --- STÜDYO ARKA PLAN DEKORU (TURKUAZ SPOT IŞIĞI + SAĞ ALT TV & KUTU) ---
    private class StudioBackdropView(context: Context) : View(context) {
        var glowColor: Int = 0xFF2DD4BF.toInt()
        var isDark: Boolean = true
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat()
            val h = height.toFloat()

            // Sol üst güçlü turkuaz stüdyo spot ışığı
            val glowAlpha = if (isDark) 0x42 else 0x22
            val centerGlow = (glowColor and 0x00FFFFFF) or (glowAlpha shl 24)
            paint.style = Paint.Style.FILL
            paint.shader = RadialGradient(
                w * 0.08f, h * 0.12f, w * 0.42f,
                intArrayOf(centerGlow, 0x00000000),
                null, Shader.TileMode.CLAMP
            )
            canvas.drawCircle(w * 0.08f, h * 0.12f, w * 0.42f, paint)
            paint.shader = null

            if (!isDark) return

            // Sağ alt minimal TV ve medya kutusu silueti
            val tvW = w * 0.21f
            val tvH = tvW * 0.56f
            val tvLeft = w - tvW - 44f
            val tvTop = h - tvH - 52f

            paint.color = 0x66132634
            canvas.drawRoundRect(tvLeft, tvTop, tvLeft + tvW, tvTop + tvH, 16f, 16f, paint)

            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 3f
            paint.color = 0x662B4A5E
            canvas.drawRoundRect(tvLeft, tvTop, tvLeft + tvW, tvTop + tvH, 16f, 16f, paint)

            canvas.drawLine(tvLeft + tvW * 0.25f, tvTop + tvH, tvLeft + tvW * 0.18f, tvTop + tvH + 24f, paint)
            canvas.drawLine(tvLeft + tvW * 0.75f, tvTop + tvH, tvLeft + tvW * 0.82f, tvTop + tvH + 24f, paint)

            paint.style = Paint.Style.FILL
            paint.color = 0xBB1A3344.toInt()
            val boxW = tvW * 0.28f
            val boxLeft = tvLeft + tvW * 0.36f
            val boxTop = tvTop + tvH + 10f
            canvas.drawRoundRect(boxLeft, boxTop, boxLeft + boxW, boxTop + 16f, 6f, 6f, paint)

            paint.color = glowColor
            canvas.drawCircle(boxLeft + boxW * 0.5f, boxTop + 8f, 3.5f, paint)
        }
    }
}
