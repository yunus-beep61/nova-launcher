package com.nova.launcher

import android.content.*
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.os.*
import android.provider.Settings
import android.text.TextUtils
import android.util.TypedValue
import android.view.*
import android.widget.*
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import kotlinx.coroutines.*
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

class MainActivity : ComponentActivity() {

    private lateinit var repo: AppRepository
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val clockHandler = Handler(Looper.getMainLooper())

    private lateinit var rootLayout: FrameLayout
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
        Triple("Nova Stüdyo", intArrayOf(0xFF0A1D29.toInt(), 0xFF09131C.toInt()), 0xFF2DD4BF.toInt()),
        Triple("Gece Mavisi", intArrayOf(0xFF172554.toInt(), 0xFF070C18.toInt()), 0xFF38BDF8.toInt()),
        Triple("Zümrüt Akşam", intArrayOf(0xFF064E3B.toInt(), 0xFF060E14.toInt()), 0xFF34D399.toInt()),
        Triple("Derin Karbon", intArrayOf(0xFF18181B.toInt(), 0xFF09090B.toInt()), 0xFF818CF8.toInt()),
        Triple("Gündüz Ferahlığı", intArrayOf(0xFFE0F2FE.toInt(), 0xFFF8FAFC.toInt()), 0xFF0284C7.toInt())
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

        // Tam ekran kilidi (yarım ekran sorununu tamamen çözer)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                // Ana ekranda geri tuşu uygulamadan atmaz
            }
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
        }

        // Özel Stüdyo Arka Plan Dekoru (Sol üst turkuaz ışık + Sağ alt TV silueti)
        val decorView = StudioBackdropView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        rootLayout.addView(decorView)

        val mainColumn = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            setPadding(dp(32), dp(20), dp(32), dp(14))
        }

        // 1. ÜST BAR (Saat + Karşılama + Hava Durumu + Hızlı Butonlar)
        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        clockView = TickClockView(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(74), dp(74))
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
            textSize = 22f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
        }
        dateText = TextView(this).apply {
            textSize = 13f
            setTextColor(0xFF94A3B8.toInt())
        }
        greetCol.addView(greetingText)
        greetCol.addView(dateText)
        topBar.addView(greetCol)

        // Hava Durumu Kartı
        weatherCard = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            visibility = View.GONE
            setPadding(dp(14), dp(8), dp(14), dp(8))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginStart = dp(20) }
            background = makeCardBg(0xFF14222E.toInt(), 0xFF283C4D.toInt(), 14)
        }
        weatherEmoji = TextView(this).apply {
            textSize = 20f
            setPadding(0, 0, dp(8), 0)
        }
        val weatherInfoCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        weatherTemp = TextView(this).apply {
            textSize = 15f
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

        // Sağ tarafa iten boşluk
        topBar.addView(View(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, 1, 1f)
        })

        // Hızlı Aksiyon Butonları
        topBar.addView(makeActionChip("🎨 Arka Plan") {
            currentPresetIndex = (currentPresetIndex + 1) % presets.size
            applyTheme()
        })
        topBar.addView(makeActionChip("🔄 Yenile") {
            loadApps()
            loadWeather()
            Toast.makeText(this, "Uygulamalar ve hava durumu yenilendi", Toast.LENGTH_SHORT).show()
        })
        topBar.addView(makeActionChip("⚙️ Ayarlar") {
            startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        })

        mainColumn.addView(topBar)

        // İnce ayırıcı çizgi
        mainColumn.addView(View(this).apply {
            setBackgroundColor(0x332DD4BF)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(1)
            ).apply { topMargin = dp(12); bottomMargin = dp(12) }
        })

        // 2. HIZLI ERİŞİM ŞERİDİ
        featuredLabel = TextView(this).apply {
            text = "HIZLI ERİŞİM"
            textSize = 11f
            typeface = Typeface.DEFAULT_BOLD
            letterSpacing = 0.08f
            setTextColor(0xFF94A3B8.toInt())
            visibility = View.GONE
            setPadding(dp(4), 0, 0, dp(6))
        }
        mainColumn.addView(featuredLabel)

        featuredRecycler = RecyclerView(this).apply {
            layoutManager = LinearLayoutManager(this@MainActivity, LinearLayoutManager.HORIZONTAL, false)
            visibility = View.GONE
            clipToPadding = false
            setHasFixedSize(true)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(64)
            ).apply { bottomMargin = dp(12) }
        }
        mainColumn.addView(featuredRecycler)

        // 3. TÜM UYGULAMALAR BAŞLIĞI
        val appsHeaderRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) }
        }
        appsHeaderText = TextView(this).apply {
            text = "UYGULAMALAR"
            textSize = 11f
            typeface = Typeface.DEFAULT_BOLD
            letterSpacing = 0.08f
            setTextColor(0xFF94A3B8.toInt())
            setPadding(dp(4), 0, 0, 0)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val brandText = TextView(this).apply {
            text = "NOVA TV PRO"
            textSize = 11f
            typeface = Typeface.DEFAULT_BOLD
            letterSpacing = 0.12f
            setTextColor(0x662DD4BF)
        }
        appsHeaderRow.addView(appsHeaderText)
        appsHeaderRow.addView(brandText)
        mainColumn.addView(appsHeaderRow)

        // 4. UYGULAMA IZGARASI (Kalan tüm ekranı %100 doldurur, 60 FPS kaydırır)
        appsRecycler = RecyclerView(this).apply {
            layoutManager = GridLayoutManager(this@MainActivity, 8)
            clipToPadding = false
            setPadding(0, dp(4), 0, dp(16))
            setHasFixedSize(true)
            setItemViewCacheSize(32)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
            )
        }
        mainColumn.addView(appsRecycler)

        rootLayout.addView(mainColumn)
        return rootLayout
    }

    private fun makeActionChip(label: String, onClick: () -> Unit): TextView {
        return TextView(this).apply {
            text = label
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            setPadding(dp(14), dp(8), dp(14), dp(8))
            isFocusable = true
            isFocusableInTouchMode = false
            background = makeCardBg(0xFF14222E.toInt(), 0xFF283C4D.toInt(), 50)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginStart = dp(8) }

            setOnFocusChangeListener { v, hasFocus ->
                val accent = presets[currentPresetIndex].third
                v.background = if (hasFocus) {
                    makeCardBg(0xFF1E3A4C.toInt(), accent, 50, strokeDp = 2)
                } else {
                    makeCardBg(0xFF14222E.toInt(), 0xFF283C4D.toInt(), 50, strokeDp = 1)
                }
                v.scaleX = if (hasFocus) 1.05f else 1.0f
                v.scaleY = if (hasFocus) 1.05f else 1.0f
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

    private fun applyTheme() {
        val (name, gradColors, accent) = presets[currentPresetIndex]
        isNightTheme = currentPresetIndex != 4
        rootLayout.background = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            gradColors
        )
        clockView.accentColor = accent
        clockView.isDark = isNightTheme
        greetingText.setTextColor(if (isNightTheme) Color.WHITE else 0xFF0F172A.toInt())
        weatherTemp.setTextColor(if (isNightTheme) Color.WHITE else 0xFF0F172A.toInt())
        weatherCard.background = makeCardBg(
            if (isNightTheme) 0xFF14222E.toInt() else Color.WHITE,
            if (isNightTheme) 0xFF283C4D.toInt() else 0xFFCBD5E1.toInt(),
            14
        )
        appsRecycler.adapter?.notifyDataSetChanged()
        featuredRecycler.adapter?.notifyDataSetChanged()
    }

    private fun updateClockAndGreeting() {
        val now = LocalDateTime.now()
        clockView.updateTime(now.hour, now.minute, now.second)
        greetingText.text = when (now.hour) {
            in 5..11 -> "Günaydın"
            in 12..17 -> "İyi Günler"
            in 18..22 -> "İyi Akşamlar"
            else -> "İyi Geceler"
        }
        dateText.text = now.format(DateTimeFormatter.ofPattern("d MMMM EEEE", Locale("tr", "TR")))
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

    // --- HIZLI ERİŞİM ŞERİDİ ADAPTÖRÜ ---
    private inner class FeaturedAdapter(private val items: List<TvAppInfo>) :
        RecyclerView.Adapter<FeaturedAdapter.VH>() {

        inner class VH(val row: LinearLayout, val icon: ImageView, val title: TextView, val sub: TextView) :
            RecyclerView.ViewHolder(row)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val row = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(12), dp(8), dp(14), dp(8))
                isFocusable = true
                isFocusableInTouchMode = false
                layoutParams = RecyclerView.LayoutParams(dp(182), dp(58)).apply {
                    marginEnd = dp(12)
                }
            }
            val icon = ImageView(this@MainActivity).apply {
                scaleType = ImageView.ScaleType.FIT_CENTER
                layoutParams = LinearLayout.LayoutParams(dp(36), dp(36))
            }
            val col = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                    .apply { marginStart = dp(10) }
            }
            val title = TextView(this@MainActivity).apply {
                textSize = 13f
                typeface = Typeface.DEFAULT_BOLD
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            }
            val sub = TextView(this@MainActivity).apply {
                textSize = 10f
                maxLines = 1
                setTextColor(0xFF94A3B8.toInt())
            }
            col.addView(title)
            col.addView(sub)
            row.addView(icon)
            row.addView(col)
            return VH(row, icon, title, sub)
        }

        override fun onBindViewHolder(holder: VH, position: Int) {
            val app = items[position]
            holder.icon.setImageDrawable(app.icon)
            holder.title.text = app.label
            holder.sub.text = "Hızlı Aç"

            val normalBg = if (isNightTheme) 0xFF14222E.toInt() else Color.WHITE
            val normalStroke = if (isNightTheme) 0xFF283C4D.toInt() else 0xFFCBD5E1.toInt()
            val normalText = if (isNightTheme) Color.WHITE else 0xFF0F172A.toInt()

            holder.title.setTextColor(normalText)
            holder.row.background = makeCardBg(normalBg, normalStroke, 14, 1)

            holder.row.setOnFocusChangeListener { v, hasFocus ->
                val accent = presets[currentPresetIndex].third
                if (hasFocus) {
                    v.background = makeCardBg(0xFF1B3142.toInt(), accent, 14, 2)
                    holder.title.setTextColor(accent)
                    holder.sub.text = "Açmak için OK"
                    v.scaleX = 1.04f
                    v.scaleY = 1.04f
                } else {
                    v.background = makeCardBg(normalBg, normalStroke, 14, 1)
                    holder.title.setTextColor(normalText)
                    holder.sub.text = "Hızlı Aç"
                    v.scaleX = 1.0f
                    v.scaleY = 1.0f
                }
            }
            holder.row.setOnClickListener { repo.launchApp(app.packageName) }
        }

        override fun getItemCount(): Int = items.size
    }

    // --- 60 FPS UYGULAMA IZGARASI ADAPTÖRÜ ---
    private inner class AppsGridAdapter(private val items: List<TvAppInfo>) :
        RecyclerView.Adapter<AppsGridAdapter.VH>() {

        inner class VH(val card: LinearLayout, val icon: ImageView, val title: TextView) :
            RecyclerView.ViewHolder(card)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val card = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(8), dp(12), dp(8), dp(10))
                isFocusable = true
                isFocusableInTouchMode = false
                layoutParams = RecyclerView.LayoutParams(
                    RecyclerView.LayoutParams.MATCH_PARENT,
                    dp(96)
                ).apply {
                    setMargins(dp(6), dp(6), dp(6), dp(6))
                }
            }
            val icon = ImageView(this@MainActivity).apply {
                scaleType = ImageView.ScaleType.FIT_CENTER
                layoutParams = LinearLayout.LayoutParams(dp(44), dp(44))
            }
            val title = TextView(this@MainActivity).apply {
                textSize = 12f
                gravity = Gravity.CENTER
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(8) }
            }
            card.addView(icon)
            card.addView(title)
            return VH(card, icon, title)
        }

        override fun onBindViewHolder(holder: VH, position: Int) {
            val app = items[position]
            holder.icon.setImageDrawable(app.icon)
            holder.title.text = app.label

            val normalBg = if (isNightTheme) 0xFF14222E.toInt() else Color.WHITE
            val normalStroke = if (isNightTheme) 0xFF243746.toInt() else 0xFFCBD5E1.toInt()
            val normalText = if (isNightTheme) 0xFFE2E8F0.toInt() else 0xFF0F172A.toInt()

            holder.title.setTextColor(normalText)
            holder.title.typeface = Typeface.DEFAULT
            holder.card.background = makeCardBg(normalBg, normalStroke, 14, 1)

            holder.card.setOnFocusChangeListener { v, hasFocus ->
                val accent = presets[currentPresetIndex].third
                if (hasFocus) {
                    v.background = makeCardBg(0xFF1B3142.toInt(), accent, 14, 2)
                    holder.title.setTextColor(accent)
                    holder.title.typeface = Typeface.DEFAULT_BOLD
                    v.scaleX = 1.05f
                    v.scaleY = 1.05f
                } else {
                    v.background = makeCardBg(normalBg, normalStroke, 14, 1)
                    holder.title.setTextColor(normalText)
                    holder.title.typeface = Typeface.DEFAULT
                    v.scaleX = 1.0f
                    v.scaleY = 1.0f
                }
            }
            holder.card.setOnClickListener { repo.launchApp(app.packageName) }
        }

        override fun getItemCount(): Int = items.size
    }

    // --- 60 ÇENTİKLİ KADRAN SAAT BİLEŞENİ ---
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
            val innerTickR = outerR - 10f
            val ringR = innerTickR - 8f

            paint.style = Paint.Style.STROKE
            paint.strokeCap = Paint.Cap.ROUND

            for (i in 0 until 60) {
                val rad = ((i * 6f) - 90f) * (PI / 180.0)
                paint.color = if (i <= seconds) accentColor else 0x4494A3B8
                paint.strokeWidth = if (i % 5 == 0) 3.2f else 2f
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

    // --- STÜDYO ARKA PLAN DEKORU (SOL ÜST IŞIK + SAĞ ALT TV KUTUSU) ---
    private class StudioBackdropView(context: Context) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat()
            val h = height.toFloat()

            // Sol üst yumuşak turkuaz stüdyo ışığı
            paint.style = Paint.Style.FILL
            paint.shader = RadialGradient(
                w * 0.08f, h * 0.12f, w * 0.35f,
                intArrayOf(0x282DD4BF, 0x00000000),
                null, Shader.TileMode.CLAMP
            )
            canvas.drawCircle(w * 0.08f, h * 0.12f, w * 0.35f, paint)
            paint.shader = null

            // Sağ alt minimal TV ve medya kutusu silueti
            val tvW = w * 0.22f
            val tvH = tvW * 0.56f
            val tvLeft = w - tvW - 48f
            val tvTop = h - tvH - 56f

            paint.color = 0x55132433
            canvas.drawRoundRect(tvLeft, tvTop, tvLeft + tvW, tvTop + tvH, 16f, 16f, paint)

            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 3f
            paint.color = 0x55284359
            canvas.drawRoundRect(tvLeft, tvTop, tvLeft + tvW, tvTop + tvH, 16f, 16f, paint)

            canvas.drawLine(tvLeft + tvW * 0.25f, tvTop + tvH, tvLeft + tvW * 0.18f, tvTop + tvH + 26f, paint)
            canvas.drawLine(tvLeft + tvW * 0.75f, tvTop + tvH, tvLeft + tvW * 0.82f, tvTop + tvH + 26f, paint)

            paint.style = Paint.Style.FILL
            paint.color = 0x991B3142.toInt()
            val boxW = tvW * 0.28f
            val boxLeft = tvLeft + tvW * 0.36f
            val boxTop = tvTop + tvH + 12f
            canvas.drawRoundRect(boxLeft, boxTop, boxLeft + boxW, boxTop + 16f, 6f, 6f, paint)

            paint.color = 0xFF2DD4BF.toInt()
            canvas.drawCircle(boxLeft + boxW * 0.5f, boxTop + 8f, 3f, paint)
        }
    }
}
