package com.nova.launcher

import android.animation.ValueAnimator
import android.app.ActivityManager
import android.app.AlertDialog
import android.content.*
import android.graphics.*
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.*
import android.provider.Settings
import android.text.Editable
import android.text.TextUtils
import android.text.TextWatcher
import android.util.DisplayMetrics
import android.util.TypedValue
import android.view.*
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.*
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.DrawableCompat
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
    private val springInterpolator = OvershootInterpolator(1.35f)
    private val settleInterpolator = DecelerateInterpolator(1.8f)

    private lateinit var rootLayout: FrameLayout
    private lateinit var backdropView: StudioBackdropView
    private lateinit var brandTopText: TextView
    private lateinit var brandSubText: TextView
    private lateinit var clockView: TickClockView
    private lateinit var greetingText: TextView
    private lateinit var dateText: TextView
    private lateinit var networkBadge: LinearLayout
    private lateinit var networkIcon: ImageView
    private lateinit var networkLabel: TextView
    private lateinit var weatherCard: LinearLayout
    private lateinit var weatherEmoji: TextView
    private lateinit var weatherTemp: TextView
    private lateinit var weatherCity: TextView
    private lateinit var searchBarRow: LinearLayout
    private lateinit var searchInput: EditText
    private lateinit var featuredLabel: TextView
    private lateinit var featuredRecycler: RecyclerView
    private lateinit var spotlightPill: LinearLayout
    private lateinit var spotlightDot: View
    private lateinit var spotlightTitle: TextView
    private lateinit var spotlightMeta: TextView
    private lateinit var spotlightBadge: TextView
    private lateinit var appsHeaderText: TextView
    private lateinit var appsRecycler: RecyclerView

    private val categoryButtons = linkedMapOf<String, TextView>()

    private var allInstalledApps: List<TvAppInfo> = emptyList()
    private var currentSearchQuery: String = ""
    private var activeCategoryFilter: String = "TÜMÜ"
    private var sortModeIndex: Int = 0
    private var isNightTheme = true
    private var currentPresetIndex = 0
    private var currentWallpaperIndex = 1
    private var initialFocusRequested = false
    private var activeDialog: AlertDialog? = null
    private var ambientAnimator: ValueAnimator? = null

    private val sortModes = listOf("Alfabetik", "Son Açılan", "TV Önde")
    private val categories = listOf("TÜMÜ", "TV", "SABİT", "CANLI TV", "MEDYA", "OYUN")

    private data class ThemePreset(
        val name: String,
        val bgColors: IntArray,
        val accent: Int,
        val glowCenter: Int
    )

    private val presets = listOf(
        ThemePreset(
            "Nova Signature",
            intArrayOf(0xFF071D2A.toInt(), 0xFF08121B.toInt(), 0xFF04080D.toInt()),
            0xFF2DD4BF.toInt(),
            0x5E2DD4BF
        ),
        ThemePreset(
            "Safir Stüdyo",
            intArrayOf(0xFF102247.toInt(), 0xFF091124.toInt(), 0xFF040710.toInt()),
            0xFF38BDF8.toInt(),
            0x5E38BDF8
        ),
        ThemePreset(
            "Zümrüt Akşam",
            intArrayOf(0xFF063E31.toInt(), 0xFF071A20.toInt(), 0xFF04090C.toInt()),
            0xFF34D399.toInt(),
            0x5E34D399
        ),
        ThemePreset(
            "Ametist Gece",
            intArrayOf(0xFF260F54.toInt(), 0xFF100822.toInt(), 0xFF06040C.toInt()),
            0xFFA78BFA.toInt(),
            0x5EA78BFA
        ),
        ThemePreset(
            "Gündüz Kristali",
            intArrayOf(0xFFE0F2FE.toInt(), 0xFFF0F9FF.toInt(), 0xFFE2E8F0.toInt()),
            0xFF0284C7.toInt(),
            0x300284C7
        ),
        ThemePreset(
            "Kızıl Sinema",
            intArrayOf(0xFF3B090C.toInt(), 0xFF1A070B.toInt(), 0xFF0A0406.toInt()),
            0xFFFB7185.toInt(),
            0x5EFB7185
        ),
        ThemePreset(
            "Kehribar Altın",
            intArrayOf(0xFF3B1604.toInt(), 0xFF191006.toInt(), 0xFF090603.toInt()),
            0xFFFBBF24.toInt(),
            0x5EFBBF24
        )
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
            override fun handleOnBackPressed() {
                when {
                    activeDialog?.isShowing == true -> {
                        activeDialog?.dismiss()
                        activeDialog = null
                    }
                    searchBarRow.visibility == View.VISIBLE -> {
                        searchInput.setText("")
                        currentSearchQuery = ""
                        searchBarRow.visibility = View.GONE
                        applyAppFilter()
                    }
                    activeCategoryFilter != "TÜMÜ" -> {
                        activeCategoryFilter = "TÜMÜ"
                        applyAppFilter()
                    }
                }
            }
        })

        repo = AppRepository(this)
        currentPresetIndex = repo.getSavedThemeIndex().coerceIn(0, presets.lastIndex)
        currentWallpaperIndex = repo.getSavedWallpaperIndex().coerceIn(0, WallpaperManagerService.scenes.lastIndex)
        setContentView(buildRootUi())
        syncAutoThemeIfEnabled()
        applyTheme()
        loadSelectedWallpaper(notifyUser = false)
        updateNetworkBadge()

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

    override fun onResume() {
        super.onResume()
        updateNetworkBadge()
        syncAutoThemeIfEnabled()
        applyTheme()
        loadApps()
        loadWeather()
    }

    override fun onDestroy() {
        activeDialog?.dismiss()
        ambientAnimator?.cancel()
        clockHandler.removeCallbacks(clockRunnable)
        try { unregisterReceiver(pkgReceiver) } catch (_: Exception) {}
        scope.cancel()
        super.onDestroy()
    }

    private fun dp(v: Int): Int = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics
    ).toInt()

    private fun tintedVector(drawableRes: Int, color: Int): Drawable? {
        val base = ContextCompat.getDrawable(this, drawableRes)?.mutate() ?: return null
        val wrapped = DrawableCompat.wrap(base)
        DrawableCompat.setTint(wrapped, color)
        wrapped.setBounds(0, 0, dp(14), dp(14))
        return wrapped
    }

    private fun buildRootUi(): View {
        rootLayout = FrameLayout(this).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            clipChildren = true
            clipToPadding = true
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
            clipChildren = true
            clipToPadding = true
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            setPadding(dp(24), dp(12), dp(24), dp(10))
        }

        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            clipChildren = false
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        val brandBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = dp(10) }
        }
        brandTopText = TextView(this).apply {
            text = "NOVA"
            textSize = 18f
            letterSpacing = 0.14f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(0xFF2DD4BF.toInt())
        }
        brandSubText = TextView(this).apply {
            text = "SIGNATURE"
            textSize = 9.5f
            letterSpacing = 0.22f
            typeface = Typeface.create("sans-serif-light", Typeface.BOLD)
            setTextColor(0xCCFFFFFF.toInt())
        }
        brandBox.addView(brandTopText)
        brandBox.addView(brandSubText)
        topBar.addView(brandBox)

        clockView = TickClockView(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(72), dp(72))
        }
        topBar.addView(clockView)

        val greetCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginStart = dp(10) }
        }
        greetingText = TextView(this).apply {
            textSize = 18.5f
            letterSpacing = -0.01f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
        }
        dateText = TextView(this).apply {
            textSize = 11.5f
            letterSpacing = 0.02f
            setTextColor(0xFFA5F3FC.toInt())
        }
        greetCol.addView(greetingText)
        greetCol.addView(dateText)
        topBar.addView(greetCol)

        networkBadge = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(9), dp(5), dp(10), dp(5))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginStart = dp(8) }
            background = makeSpecularGlassBg(0xD90D1C28.toInt(), 0x33FFFFFF, 12)
        }
        networkIcon = ImageView(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(14), dp(14)).apply { marginEnd = dp(5) }
        }
        networkLabel = TextView(this).apply {
            text = "Ağ"
            textSize = 10.5f
            typeface = Typeface.DEFAULT_BOLD
            maxLines = 1
            setTextColor(Color.WHITE)
        }
        networkBadge.addView(networkIcon)
        networkBadge.addView(networkLabel)
        topBar.addView(networkBadge)

        weatherCard = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            visibility = View.GONE
            setPadding(dp(10), dp(5), dp(11), dp(5))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginStart = dp(6) }
            background = makeSpecularGlassBg(0xD90D1C28.toInt(), 0x33FFFFFF, 12)
        }
        weatherEmoji = TextView(this).apply {
            textSize = 9.5f
            letterSpacing = 0.06f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, 0, dp(6), 0)
        }
        val weatherInfoCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        weatherTemp = TextView(this).apply {
            textSize = 11.5f
            typeface = Typeface.DEFAULT_BOLD
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setTextColor(Color.WHITE)
        }
        weatherCity = TextView(this).apply {
            textSize = 9.5f
            maxLines = 1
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

        topBar.addView(makeActionChip("Ara", R.drawable.ic_nova_search, 0xFF38BDF8.toInt()) {
            toggleSearchBar()
        })
        topBar.addView(makeActionChip("Tema", R.drawable.ic_nova_wallpaper, 0xFFC084FC.toInt()) {
            repo.setAutoThemeEnabled(false)
            currentPresetIndex = (currentPresetIndex + 1) % presets.size
            repo.setSavedThemeIndex(currentPresetIndex)
            applyTheme()
        })
        topBar.addView(makeActionChip("4K Fon", R.drawable.ic_nova_wallpaper, 0xFF22D3EE.toInt()) {
            cycle4kWallpaper()
        })
        topBar.addView(makeActionChip("Kontrol", R.drawable.ic_nova_control, 0xFF34D399.toInt()) {
            showNovaControlDialog()
        })
        topBar.addView(makeActionChip("Sistem", R.drawable.ic_nova_settings, 0xFFFB7185.toInt()) {
            startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        })

        mainColumn.addView(topBar)

        searchBarRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            visibility = View.GONE
            setPadding(dp(14), dp(6), dp(14), dp(6))
            background = makeSpecularGlassBg(0xE60D1C28.toInt(), 0xFF2DD4BF.toInt(), 12, strokeDp = 2)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(6) }
        }
        searchInput = EditText(this).apply {
            hint = "Uygulama adı yazın (Örn: YouTube, Kodi, IPTV)..."
            setHintTextColor(0xFF94A3B8.toInt())
            setTextColor(Color.WHITE)
            textSize = 14f
            background = null
            isSingleLine = true
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                    currentSearchQuery = s?.toString()?.trim().orEmpty()
                    applyAppFilter()
                }
                override fun afterTextChanged(s: Editable?) {}
            })
        }
        val clearSearchBtn = makeActionChip("Kapat", R.drawable.ic_nova_delete, 0xFFF87171.toInt()) {
            searchInput.setText("")
            currentSearchQuery = ""
            searchBarRow.visibility = View.GONE
            applyAppFilter()
        }
        searchBarRow.addView(searchInput)
        searchBarRow.addView(clearSearchBtn)
        mainColumn.addView(searchBarRow)

        mainColumn.addView(View(this).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(0x002DD4BF, 0x442DD4BF, 0x002DD4BF)
            )
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(1)
            ).apply { topMargin = dp(5); bottomMargin = dp(5) }
        })

        featuredLabel = TextView(this).apply {
            text = "HIZLI ERİŞİM"
            textSize = 10.5f
            typeface = Typeface.DEFAULT_BOLD
            letterSpacing = 0.12f
            setTextColor(0xFFCBD5E1.toInt())
            visibility = View.GONE
            setPadding(dp(4), 0, 0, dp(3))
        }
        mainColumn.addView(featuredLabel)

        featuredRecycler = RecyclerView(this).apply {
            layoutManager = LinearLayoutManager(this@MainActivity, LinearLayoutManager.HORIZONTAL, false)
            itemAnimator = null
            visibility = View.GONE
            clipChildren = true
            clipToPadding = true
            setHasFixedSize(true)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(52)
            ).apply { bottomMargin = dp(5) }
        }
        mainColumn.addView(featuredRecycler)

        val appsHeaderRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(4) }
        }
        appsHeaderText = TextView(this).apply {
            text = "UYGULAMALAR"
            textSize = 10.5f
            typeface = Typeface.DEFAULT_BOLD
            letterSpacing = 0.12f
            setTextColor(0xFFCBD5E1.toInt())
            setPadding(dp(4), 0, 0, 0)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        appsHeaderRow.addView(appsHeaderText)

        categoryButtons.clear()
        for (cat in categories) {
            val catColor = categoryColorFor(cat)
            val chip = makeActionChip(cat, R.drawable.ic_nova_sort, catColor) {
                activeCategoryFilter = cat
                applyAppFilter()
            }
            categoryButtons[cat] = chip
            appsHeaderRow.addView(chip)
        }
        mainColumn.addView(appsHeaderRow)

        appsRecycler = RecyclerView(this).apply {
            layoutManager = GridLayoutManager(this@MainActivity, 7)
            itemAnimator = null
            clipChildren = false
            clipToPadding = true
            setPadding(dp(4), dp(4), dp(4), dp(4))
            setHasFixedSize(true)
            setItemViewCacheSize(42)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
            )
        }
        mainColumn.addView(appsRecycler)

        spotlightPill = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(5), dp(12), dp(5))
            background = makeSpecularGlassBg(0xD90A1722.toInt(), 0x2EFFFFFF, 11)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(4) }
        }
        spotlightDot = View(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(0xFF2DD4BF.toInt())
            }
            layoutParams = LinearLayout.LayoutParams(dp(7), dp(7)).apply { marginEnd = dp(8) }
        }
        spotlightTitle = TextView(this).apply {
            text = "Nova Signature"
            textSize = 11.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            maxLines = 1
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = dp(8) }
        }
        spotlightMeta = TextView(this).apply {
            text = "Dreamstar Nova 2  •  OK: Aç  •  Uzun Bas: Stüdyo Menüsü"
            textSize = 10.5f
            setTextColor(0xFF94A3B8.toInt())
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        spotlightBadge = TextView(this).apply {
            text = "4K STUDIO"
            textSize = 9.5f
            letterSpacing = 0.10f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(8), dp(2), dp(8), dp(2))
            setTextColor(0xFF2DD4BF.toInt())
            background = makeCardBg(0x222DD4BF, 0x552DD4BF, 8, 1)
        }
        spotlightPill.addView(spotlightDot)
        spotlightPill.addView(spotlightTitle)
        spotlightPill.addView(spotlightMeta)
        spotlightPill.addView(spotlightBadge)
        mainColumn.addView(spotlightPill)

        rootLayout.addView(mainColumn)
        return rootLayout
    }

    private fun categoryColorFor(cat: String): Int = when (cat) {
        "TV" -> 0xFF38BDF8.toInt()
        "SABİT" -> 0xFF2DD4BF.toInt()
        "CANLI TV" -> 0xFFF87171.toInt()
        "MEDYA" -> 0xFFC084FC.toInt()
        "OYUN" -> 0xFF4ADE80.toInt()
        else -> 0xFF94A3B8.toInt()
    }

    private fun refreshCategoryStyles() {
        val accent = presets[currentPresetIndex].accent
        for ((cat, btn) in categoryButtons) {
            val isSelected = cat.equals(activeCategoryFilter, ignoreCase = true)
            val tint = if (isSelected) accent else categoryColorFor(cat)
            btn.setCompoundDrawablesRelative(tintedVector(R.drawable.ic_nova_sort, tint), null, null, null)
            btn.setTextColor(if (isSelected) accent else Color.WHITE)
            btn.background = if (isSelected) {
                makeSpecularGlassBg(0xEB153242.toInt(), accent, 10, strokeDp = 2)
            } else {
                makeSpecularGlassBg(0xCC0D1C28.toInt(), 0x29FFFFFF, 10, strokeDp = 1)
            }
        }
    }

    private fun cycle4kWallpaper() {
        val total = WallpaperManagerService.scenes.size
        currentWallpaperIndex = (currentWallpaperIndex + 1) % total
        repo.setSavedWallpaperIndex(currentWallpaperIndex)
        loadSelectedWallpaper(notifyUser = true)
    }

    private fun loadSelectedWallpaper(notifyUser: Boolean) {
        val scene = WallpaperManagerService.scenes[currentWallpaperIndex]
        if (notifyUser) {
            Toast.makeText(this, "Sahne: ${scene.title}", Toast.LENGTH_SHORT).show()
        }
        updateSpotlightDefault()

        if (scene.id == "none") {
            backdropView.sceneWallpaper = null
            backdropView.invalidate()
            return
        }

        scope.launch {
            val bmp = WallpaperManagerService.loadSceneBitmap(this@MainActivity, currentWallpaperIndex)
            backdropView.sceneWallpaper = bmp
            backdropView.invalidate()
        }
    }

    private fun updateSpotlightDefault() {
        val themeName = presets[currentPresetIndex].name
        val sceneTitle = WallpaperManagerService.scenes[currentWallpaperIndex].title
        spotlightBadge.text = if (currentWallpaperIndex == 0) themeName.uppercase(Locale("tr", "TR")) else sceneTitle.uppercase(Locale("tr", "TR"))
    }

    private fun updateSpotlightForApp(app: TvAppInfo, accentColor: Int) {
        spotlightTitle.text = app.label
        spotlightTitle.setTextColor(if (isNightTheme) Color.WHITE else 0xFF0F172A.toInt())
        (spotlightDot.background as? GradientDrawable)?.setColor(accentColor)
        val typeLabel = if (app.isTvApp) "4K TV Uygulaması" else "Android Uygulaması"
        val pinLabel = if (app.isPinned) "  •  Sabitli" else ""
        spotlightMeta.text = "$typeLabel  •  Grup: ${app.group}$pinLabel  •  Uzun Bas: Seçenekler"
        spotlightBadge.text = app.group.uppercase(Locale("tr", "TR"))
        spotlightBadge.setTextColor(accentColor)
        spotlightBadge.background = makeCardBg((accentColor and 0x00FFFFFF) or 0x22000000, (accentColor and 0x00FFFFFF) or 0x66000000, 8, 1)
    }

    private fun transitionAmbientGlow(targetAccent: Int) {
        if (!repo.isAdaptiveAmbientEnabled()) return
        val startAccent = backdropView.glowColor
        if (startAccent == targetAccent) return

        ambientAnimator?.cancel()
        val evaluator = android.animation.ArgbEvaluator()
        ambientAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 280L
            interpolator = settleInterpolator
            addUpdateListener { anim ->
                val f = anim.animatedValue as Float
                val blended = evaluator.evaluate(f, startAccent, targetAccent) as Int
                backdropView.glowColor = blended
                backdropView.glowCenterColor = (blended and 0x00FFFFFF) or 0x58000000
                backdropView.invalidate()
            }
            start()
        }
    }

    private fun updateNetworkBadge() {
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val activeNetwork = cm?.activeNetwork
        val caps = cm?.getNetworkCapabilities(activeNetwork)

        val connected = caps != null && (
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
            )
        val isEth = caps?.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) == true
        val transportText = when {
            isEth -> "Ethernet"
            caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true -> "Wi-Fi"
            else -> "Ağ Yok"
        }
        val iconColor = when {
            !connected -> 0xFFF87171.toInt()
            isEth -> 0xFF38BDF8.toInt()
            else -> 0xFF34D399.toInt()
        }

        networkLabel.text = transportText
        networkLabel.setTextColor(
            if (connected) {
                if (isNightTheme) Color.WHITE else 0xFF0F172A.toInt()
            } else {
                0xFFF87171.toInt()
            }
        )
        networkIcon.setImageDrawable(tintedVector(R.drawable.ic_nova_wifi, iconColor))
    }

    private fun toggleSearchBar() {
        if (searchBarRow.visibility == View.VISIBLE) {
            searchInput.setText("")
            currentSearchQuery = ""
            searchBarRow.visibility = View.GONE
            applyAppFilter()
        } else {
            searchBarRow.visibility = View.VISIBLE
            searchInput.requestFocus()
        }
    }

    private fun showNovaControlDialog() {
        val am = getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am.getMemoryInfo(memInfo)

        val availMb = memInfo.availMem / (1024 * 1024)
        val totalMb = memInfo.totalMem / (1024 * 1024)
        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        windowManager.defaultDisplay.getRealMetrics(metrics)

        val kidsActive = repo.isKidsModeEnabled()
        val autoThemeActive = repo.isAutoThemeEnabled()
        val ambientActive = repo.isAdaptiveAmbientEnabled()
        val hiddenCount = repo.getHiddenPackages().size
        val currentScene = WallpaperManagerService.scenes[currentWallpaperIndex].title

        val options = arrayOf(
            "4K Sahne Arka Planı: $currentScene",
            "Dinamik Ortam Işığı (Uygulama Rengine Göre): ${if (ambientActive) "AÇIK" else "KAPALI"}",
            "Sıralama Modu: ${sortModes[sortModeIndex]}",
            "Çocuk Modu: ${if (kidsActive) "AÇIK (Sadece Sabitlenenler)" else "KAPALI"}",
            "Otomatik Gece/Gündüz Tema: ${if (autoThemeActive) "AÇIK" else "KAPALI"}",
            "Gizlenen Uygulamaları Geri Getir ($hiddenCount uygulama)",
            "JSON Yedeğini Panoya Kopyala",
            "Panodaki JSON Yedeğini Geri Yükle",
            "Cihaz: ${Build.MODEL}  •  Android ${Build.VERSION.RELEASE}  •  RAM ${totalMb - availMb}/$totalMb MB (${metrics.widthPixels}x${metrics.heightPixels})"
        )

        activeDialog?.dismiss()
        activeDialog = AlertDialog.Builder(this)
            .setTitle("Nova Signature v6.0 — Stüdyo Kontrolü")
            .setItems(options) { d, which ->
                val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                when (which) {
                    0 -> cycle4kWallpaper()
                    1 -> {
                        val next = !ambientActive
                        repo.setAdaptiveAmbientEnabled(next)
                        if (!next) {
                            val theme = presets[currentPresetIndex]
                            backdropView.glowColor = theme.accent
                            backdropView.glowCenterColor = theme.glowCenter
                            backdropView.invalidate()
                        }
                        Toast.makeText(this, if (next) "Dinamik ortam ışığı açıldı" else "Dinamik ortam ışığı kapatıldı", Toast.LENGTH_SHORT).show()
                    }
                    2 -> {
                        sortModeIndex = (sortModeIndex + 1) % sortModes.size
                        Toast.makeText(this, "Sıralama: ${sortModes[sortModeIndex]}", Toast.LENGTH_SHORT).show()
                        applyAppFilter()
                    }
                    3 -> {
                        val next = !kidsActive
                        if (next && repo.getPinnedPackages().isEmpty()) {
                            Toast.makeText(this, "Önce en az bir uygulamayı sabitleyin", Toast.LENGTH_LONG).show()
                        } else {
                            repo.setKidsModeEnabled(next)
                            loadApps()
                            Toast.makeText(this, if (next) "Çocuk Modu açıldı" else "Çocuk Modu kapatıldı", Toast.LENGTH_SHORT).show()
                        }
                    }
                    4 -> {
                        val next = !autoThemeActive
                        repo.setAutoThemeEnabled(next)
                        if (next) {
                            syncAutoThemeIfEnabled()
                            applyTheme()
                        }
                        Toast.makeText(this, if (next) "Otomatik tema etkin" else "Manuel tema seçimi etkin", Toast.LENGTH_SHORT).show()
                    }
                    5 -> {
                        repo.clearHiddenPackages()
                        loadApps()
                        Toast.makeText(this, "Gizlenen tüm uygulamalar geri getirildi", Toast.LENGTH_SHORT).show()
                    }
                    6 -> {
                        val json = repo.exportBackupJson()
                        clipboard.setPrimaryClip(ClipData.newPlainText("NovaLauncherBackup", json))
                        Toast.makeText(this, "Ayarlar JSON olarak panoya kopyalandı", Toast.LENGTH_SHORT).show()
                    }
                    7 -> {
                        val clipText = clipboard.primaryClip?.getItemAt(0)?.text?.toString().orEmpty()
                        if (repo.importBackupJson(clipText)) {
                            currentPresetIndex = repo.getSavedThemeIndex().coerceIn(0, presets.lastIndex)
                            currentWallpaperIndex = repo.getSavedWallpaperIndex().coerceIn(0, WallpaperManagerService.scenes.lastIndex)
                            syncAutoThemeIfEnabled()
                            applyTheme()
                            loadSelectedWallpaper(notifyUser = false)
                            loadApps()
                            Toast.makeText(this, "JSON yedeği geri yüklendi", Toast.LENGTH_SHORT).show()
                        } else {
                            Toast.makeText(this, "Panoda geçerli bir Nova JSON yedeği bulunamadı", Toast.LENGTH_LONG).show()
                        }
                    }
                }
                d.dismiss()
            }
            .setNegativeButton("Kapat") { d, _ -> d.dismiss() }
            .create().also { it.show() }
    }

    private fun showAppOptionsDialog(app: TvAppInfo) {
        val options = arrayOf(
            if (app.isPinned) "Hızlı Erişim Sabitlemesini Kaldır" else "Hızlı Erişim'e Sabitle",
            "Grup Ata: CANLI TV",
            "Grup Ata: MEDYA",
            "Grup Ata: OYUN",
            "Ana Ekrandan Gizle",
            "Uygulama Bilgisi ve Önbellek",
            "Uygulamayı Kaldır"
        )

        activeDialog?.dismiss()
        activeDialog = AlertDialog.Builder(this)
            .setTitle("${app.label} (${app.group})")
            .setItems(options) { d, which ->
                when (which) {
                    0 -> {
                        val pinned = repo.togglePin(app.packageName)
                        Toast.makeText(
                            this,
                            if (pinned) "${app.label} sabitlendi" else "${app.label} sabitlemesi kaldırıldı",
                            Toast.LENGTH_SHORT
                        ).show()
                        loadApps()
                    }
                    1 -> { repo.setAppGroup(app.packageName, "CANLI TV"); loadApps() }
                    2 -> { repo.setAppGroup(app.packageName, "MEDYA"); loadApps() }
                    3 -> { repo.setAppGroup(app.packageName, "OYUN"); loadApps() }
                    4 -> {
                        repo.toggleHidden(app.packageName)
                        Toast.makeText(this, "${app.label} gizlendi", Toast.LENGTH_SHORT).show()
                        loadApps()
                    }
                    5 -> {
                        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                            data = Uri.fromParts("package", app.packageName, null)
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        startActivity(intent)
                    }
                    6 -> {
                        @Suppress("DEPRECATION")
                        val intent = Intent(Intent.ACTION_DELETE).apply {
                            data = Uri.fromParts("package", app.packageName, null)
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        startActivity(intent)
                    }
                }
                d.dismiss()
            }
            .setNegativeButton("İptal") { d, _ -> d.dismiss() }
            .create().also { it.show() }
    }

    private fun syncAutoThemeIfEnabled() {
        if (!repo.isAutoThemeEnabled()) return
        val hour = SimpleDateFormat("HH", Locale.US).format(Date()).toIntOrNull() ?: 12
        currentPresetIndex = if (hour in 7..18) 4 else 0
    }

    private fun animateCardAndIcon(card: View, iconView: View?, hasFocus: Boolean) {
        card.animate().cancel()
        card.animate()
            .scaleX(if (hasFocus) 1.045f else 1.0f)
            .scaleY(if (hasFocus) 1.045f else 1.0f)
            .translationZ(if (hasFocus) dp(6).toFloat() else 0f)
            .setDuration(if (hasFocus) 150L else 110L)
            .setInterpolator(if (hasFocus) springInterpolator else settleInterpolator)
            .start()

        iconView?.let { iv ->
            iv.animate().cancel()
            iv.animate()
                .scaleX(if (hasFocus) 1.08f else 1.0f)
                .scaleY(if (hasFocus) 1.08f else 1.0f)
                .translationY(if (hasFocus) -dp(2).toFloat() else 0f)
                .setDuration(if (hasFocus) 170L else 110L)
                .setInterpolator(if (hasFocus) springInterpolator else settleInterpolator)
                .start()
        }
    }

    private fun makeActionChip(label: String, iconRes: Int, iconTint: Int, onClick: () -> Unit): TextView {
        return TextView(this).apply {
            text = label
            textSize = 10f
            letterSpacing = 0.03f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            compoundDrawablePadding = dp(4)
            setCompoundDrawablesRelative(tintedVector(iconRes, iconTint), null, null, null)
            setPadding(dp(7), dp(5), dp(8), dp(5))
            isFocusable = true
            isFocusableInTouchMode = false
            background = makeSpecularGlassBg(0xCC0D1C28.toInt(), 0x29FFFFFF, 10)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginStart = dp(3) }

            setOnFocusChangeListener { v, hasFocus ->
                val accent = presets[currentPresetIndex].accent
                (v as? TextView)?.setCompoundDrawablesRelative(
                    tintedVector(iconRes, if (hasFocus) accent else iconTint),
                    null,
                    null,
                    null
                )
                v.background = if (hasFocus) {
                    makeSpecularGlassBg(0xEB153242.toInt(), accent, 10, strokeDp = 2)
                } else {
                    makeSpecularGlassBg(0xCC0D1C28.toInt(), 0x29FFFFFF, 10, strokeDp = 1)
                }
                animateCardAndIcon(v, null, hasFocus)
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

    private fun makeSpecularGlassBg(fillColor: Int, strokeColor: Int, radiusDp: Int, strokeDp: Int = 1): Drawable {
        val base = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(fillColor, adjustAlpha(fillColor, 0.94f))
        ).apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(radiusDp).toFloat()
            setStroke(dp(strokeDp), strokeColor)
        }
        val topSheen = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(0x1EFFFFFF, 0x00FFFFFF)
        ).apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(radiusDp).toFloat()
        }
        return LayerDrawable(arrayOf(base, topSheen))
    }

    private fun makeSpecularGradientCardBg(colors: IntArray, strokeColor: Int, radiusDp: Int, strokeDp: Int = 1): Drawable {
        val base = GradientDrawable(GradientDrawable.Orientation.TL_BR, colors).apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(radiusDp).toFloat()
            setStroke(dp(strokeDp), strokeColor)
        }
        val topSheen = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(0x22FFFFFF, 0x00FFFFFF)
        ).apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(radiusDp).toFloat()
        }
        return LayerDrawable(arrayOf(base, topSheen))
    }

    private fun adjustAlpha(color: Int, factor: Float): Int {
        val alpha = (Color.alpha(color) * factor).toInt().coerceIn(0, 255)
        return Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color))
    }

    private fun brandMoodColorFor(pkg: String): Int {
        val p = pkg.lowercase()
        return when {
            p.contains("youtube") -> 0xFFF43F5E.toInt()
            p.contains("netflix") -> 0xFFEF4444.toInt()
            p.contains("amazon") || p.contains("prime") -> 0xFF38BDF8.toInt()
            p.contains("disney") -> 0xFF60A5FA.toInt()
            p.contains("spotify") -> 0xFF34D399.toInt()
            p.contains("exxen") || p.contains("bein") -> 0xFFFBBF24.toInt()
            p.contains("kodi") || p.contains("vlc") || p.contains("stremio") -> 0xFF22D3EE.toInt()
            else -> presets[currentPresetIndex].accent
        }
    }

    private fun brandGradientFor(pkg: String): IntArray {
        val p = pkg.lowercase()
        return when {
            p.contains("youtube") -> intArrayOf(0xEB361118.toInt(), 0xEB150F16.toInt())
            p.contains("netflix") -> intArrayOf(0xEB3B1014.toInt(), 0xEB150E13.toInt())
            p.contains("amazon") || p.contains("prime") -> intArrayOf(0xEB0E2E44.toInt(), 0xEB0C1824.toInt())
            p.contains("disney") -> intArrayOf(0xEB15224C.toInt(), 0xEB0B1222.toInt())
            p.contains("spotify") -> intArrayOf(0xEB0C3222.toInt(), 0xEB0B181B.toInt())
            p.contains("kodi") || p.contains("vlc") || p.contains("stremio") -> intArrayOf(0xEB102E44.toInt(), 0xEB0C1722.toInt())
            else -> intArrayOf(0xEB112331.toInt(), 0xEB0A151E.toInt())
        }
    }

    private fun iconBadgeColorsFor(pkg: String): Pair<Int, Int> {
        val p = pkg.lowercase()
        return when {
            p.contains("youtube") -> 0x38EF4444 to 0x66F87171
            p.contains("netflix") -> 0x38DC2626 to 0x66FB7185
            p.contains("prime") || p.contains("amazon") -> 0x380284C7 to 0x6638BDF8
            p.contains("disney") -> 0x382563EB to 0x6660A5FA
            p.contains("spotify") -> 0x3816A34A to 0x664ADE80
            p.contains("exxen") || p.contains("bein") -> 0x38D97706 to 0x66FBBF24
            p.contains("kodi") || p.contains("vlc") || p.contains("stremio") -> 0x380891B2 to 0x6622D3EE
            else -> 0x24FFFFFF to 0x3894A3B8
        }
    }

    private fun applyTheme() {
        val theme = presets[currentPresetIndex]
        isNightTheme = currentPresetIndex != 4
        rootLayout.background = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            theme.bgColors
        )
        if (backdropView.dayWallpaper == null) {
            val resId = resources.getIdentifier("bg_day", "drawable", packageName)
            if (resId != 0) {
                backdropView.dayWallpaper = BitmapFactory.decodeResource(resources, resId)
            }
        }
        backdropView.glowColor = theme.accent
        backdropView.glowCenterColor = theme.glowCenter
        backdropView.isDark = isNightTheme
        backdropView.invalidate()

        clockView.accentColor = theme.accent
        clockView.isDark = isNightTheme
        clockView.invalidate()

        brandTopText.setTextColor(theme.accent)
        brandSubText.setTextColor(if (isNightTheme) 0xCCFFFFFF.toInt() else 0xFF0F172A.toInt())

        greetingText.setTextColor(if (isNightTheme) Color.WHITE else 0xFF0F172A.toInt())
        dateText.setTextColor(if (isNightTheme) 0xFFCBD5E1.toInt() else 0xFF334155.toInt())
        spotlightTitle.setTextColor(if (isNightTheme) Color.WHITE else 0xFF0F172A.toInt())
        spotlightMeta.setTextColor(if (isNightTheme) 0xFF94A3B8.toInt() else 0xFF475569.toInt())
        spotlightPill.background = makeSpecularGlassBg(
            if (isNightTheme) 0xD90A1722.toInt() else 0xF2FFFFFF.toInt(),
            if (isNightTheme) 0x2EFFFFFF else 0xFFCBD5E1.toInt(),
            11
        )
        updateSpotlightDefault()

        weatherEmoji.setTextColor(theme.accent)
        weatherTemp.setTextColor(if (isNightTheme) Color.WHITE else 0xFF0F172A.toInt())
        weatherCity.setTextColor(if (isNightTheme) 0xFF94A3B8.toInt() else 0xFF475569.toInt())
        weatherCard.background = makeSpecularGlassBg(
            if (isNightTheme) 0xD90D1C28.toInt() else 0xF2FFFFFF.toInt(),
            if (isNightTheme) 0x33FFFFFF else 0xFF94A3B8.toInt(),
            12
        )
        networkBadge.background = makeSpecularGlassBg(
            if (isNightTheme) 0xD90D1C28.toInt() else 0xF2FFFFFF.toInt(),
            if (isNightTheme) 0x33FFFFFF else 0xFF94A3B8.toInt(),
            12
        )
        updateNetworkBadge()
        refreshCategoryStyles()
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
            allInstalledApps = repo.loadInstalledApps()
            applyAppFilter()
        }
    }

    private fun applyAppFilter() {
        var filtered = allInstalledApps

        if (activeCategoryFilter != "TÜMÜ") {
            filtered = when (activeCategoryFilter) {
                "TV" -> filtered.filter { it.isTvApp }
                "SABİT" -> filtered.filter { it.isPinned }
                else -> filtered.filter { it.group.equals(activeCategoryFilter, ignoreCase = true) }
            }
        }

        if (currentSearchQuery.isNotBlank()) {
            filtered = filtered.filter {
                it.label.contains(currentSearchQuery, ignoreCase = true) ||
                    it.packageName.contains(currentSearchQuery, ignoreCase = true)
            }
        }

        filtered = when (sortModeIndex) {
            1 -> filtered.sortedWith(compareByDescending<TvAppInfo> { it.lastUsedAt }.thenBy { it.label.lowercase() })
            2 -> filtered.sortedWith(compareByDescending<TvAppInfo> { it.isTvApp }.thenBy { it.label.lowercase() })
            else -> filtered
        }

        val featured = allInstalledApps.filter { it.isFeatured }
        val kidsTag = if (repo.isKidsModeEnabled()) "  •  ÇOCUK MODU" else ""
        appsHeaderText.text = "UYGULAMALAR (${filtered.size})  •  $activeCategoryFilter$kidsTag"
        refreshCategoryStyles()

        if (featured.isNotEmpty() && currentSearchQuery.isBlank() && activeCategoryFilter == "TÜMÜ") {
            featuredLabel.visibility = View.VISIBLE
            featuredRecycler.visibility = View.VISIBLE
            featuredRecycler.adapter = FeaturedAdapter(featured)
        } else {
            featuredLabel.visibility = View.GONE
            featuredRecycler.visibility = View.GONE
        }

        appsRecycler.adapter = AppsGridAdapter(filtered)
        if (!initialFocusRequested && filtered.isNotEmpty()) {
            initialFocusRequested = true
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
                weatherEmoji.text = info.codeLabel
                weatherTemp.text = "${info.temperatureC}°C • ${info.codeLabel}"
                weatherCity.text = info.city
                weatherCard.visibility = View.VISIBLE
            }
        }
    }

    private inner class FeaturedAdapter(private val items: List<TvAppInfo>) :
        RecyclerView.Adapter<FeaturedAdapter.VH>() {

        inner class VH(val row: LinearLayout, val iconWrap: FrameLayout, val icon: ImageView, val title: TextView) :
            RecyclerView.ViewHolder(row)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val row = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(9), dp(5), dp(14), dp(5))
                isFocusable = true
                isFocusableInTouchMode = false
                layoutParams = RecyclerView.LayoutParams(dp(172), dp(46)).apply {
                    marginEnd = dp(8)
                    topMargin = dp(3)
                    bottomMargin = dp(3)
                }
            }
            val iconWrap = FrameLayout(this@MainActivity).apply {
                layoutParams = LinearLayout.LayoutParams(dp(34), dp(34))
                setPadding(dp(4), dp(4), dp(4), dp(4))
                clipToOutline = true
                outlineProvider = ViewOutlineProvider.BACKGROUND
            }
            val icon = ImageView(this@MainActivity).apply {
                scaleType = ImageView.ScaleType.FIT_CENTER
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            }
            iconWrap.addView(icon)

            val title = TextView(this@MainActivity).apply {
                textSize = 13f
                letterSpacing = 0.01f
                typeface = Typeface.DEFAULT_BOLD
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                layoutParams = LinearLayout.LayoutParams(
                    0,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    1f
                ).apply { marginStart = dp(9) }
            }
            row.addView(iconWrap)
            row.addView(title)
            return VH(row, iconWrap, icon, title)
        }

        override fun onBindViewHolder(holder: VH, position: Int) {
            val app = items[position]
            holder.icon.setImageDrawable(app.icon)
            holder.title.text = app.label

            val cardGrad = if (isNightTheme) brandGradientFor(app.packageName) else intArrayOf(Color.WHITE, 0xFFF1F5F9.toInt())
            val normalStroke = if (isNightTheme) 0x33FFFFFF else 0xFFCBD5E1.toInt()
            val normalText = if (isNightTheme) Color.WHITE else 0xFF0F172A.toInt()
            val moodColor = brandMoodColorFor(app.packageName)
            val (badgeFill, badgeStroke) = iconBadgeColorsFor(app.packageName)

            holder.iconWrap.background = makeCardBg(badgeFill, badgeStroke, 10, 1)
            holder.title.setCompoundDrawablesRelative(
                if (app.isPinned) tintedVector(R.drawable.ic_nova_pin, 0xFFFBBF24.toInt()) else null,
                null,
                null,
                null
            )
            holder.title.compoundDrawablePadding = dp(5)
            holder.title.setTextColor(normalText)
            holder.row.background = makeSpecularGradientCardBg(cardGrad, normalStroke, 13, 1)
            holder.row.scaleX = 1.0f
            holder.row.scaleY = 1.0f

            holder.row.setOnFocusChangeListener { v, hasFocus ->
                if (hasFocus) {
                    v.background = makeSpecularGradientCardBg(cardGrad, moodColor, 13, 2)
                    holder.iconWrap.background = makeCardBg(badgeFill, moodColor, 10, 1)
                    holder.title.setTextColor(Color.WHITE)
                    updateSpotlightForApp(app, moodColor)
                    transitionAmbientGlow(moodColor)
                } else {
                    v.background = makeSpecularGradientCardBg(cardGrad, normalStroke, 13, 1)
                    holder.iconWrap.background = makeCardBg(badgeFill, badgeStroke, 10, 1)
                    holder.title.setTextColor(normalText)
                }
                animateCardAndIcon(v, holder.iconWrap, hasFocus)
            }
            holder.row.setOnClickListener { repo.launchApp(app.packageName) }
            holder.row.setOnLongClickListener {
                showAppOptionsDialog(app)
                true
            }
        }

        override fun getItemCount(): Int = items.size
    }

    private inner class AppsGridAdapter(private val items: List<TvAppInfo>) :
        RecyclerView.Adapter<AppsGridAdapter.VH>() {

        inner class VH(val card: LinearLayout, val iconBox: FrameLayout, val icon: ImageView, val title: TextView) :
            RecyclerView.ViewHolder(card)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val card = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(6), dp(7), dp(6), dp(7))
                isFocusable = true
                isFocusableInTouchMode = false
                layoutParams = RecyclerView.LayoutParams(
                    RecyclerView.LayoutParams.MATCH_PARENT,
                    dp(92)
                ).apply {
                    setMargins(dp(5), dp(4), dp(5), dp(4))
                }
            }
            val iconBox = FrameLayout(this@MainActivity).apply {
                layoutParams = LinearLayout.LayoutParams(dp(44), dp(44))
                setPadding(dp(5), dp(5), dp(5), dp(5))
                clipToOutline = true
                outlineProvider = ViewOutlineProvider.BACKGROUND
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
                textSize = 11f
                letterSpacing = 0.01f
                gravity = Gravity.CENTER
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                includeFontPadding = false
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

            val normalCardGrad = if (isNightTheme) {
                intArrayOf(0xEB0F1F2C.toInt(), 0xEB09131C.toInt())
            } else {
                intArrayOf(0xF7FFFFFF.toInt(), 0xF7F1F5F9.toInt())
            }
            val normalStroke = if (isNightTheme) 0x2BFFFFFF else 0xFFCBD5E1.toInt()
            val normalText = if (isNightTheme) 0xFFE2E8F0.toInt() else 0xFF0F172A.toInt()
            val moodColor = brandMoodColorFor(app.packageName)
            val (badgeFill, badgeStroke) = iconBadgeColorsFor(app.packageName)

            holder.iconBox.background = makeCardBg(badgeFill, badgeStroke, 13, 1)
            holder.title.setCompoundDrawablesRelative(
                if (app.isPinned) tintedVector(R.drawable.ic_nova_pin, 0xFFFBBF24.toInt()) else null,
                null,
                null,
                null
            )
            holder.title.compoundDrawablePadding = dp(4)
            holder.title.setTextColor(normalText)
            holder.title.typeface = Typeface.DEFAULT
            holder.card.background = makeSpecularGradientCardBg(normalCardGrad, normalStroke, 14, 1)
            holder.card.scaleX = 1.0f
            holder.card.scaleY = 1.0f

            holder.card.setOnFocusChangeListener { v, hasFocus ->
                if (hasFocus) {
                    v.background = makeSpecularGradientCardBg(
                        intArrayOf(0xF5193547.toInt(), 0xF50E202E.toInt()),
                        moodColor,
                        14,
                        2
                    )
                    holder.iconBox.background = makeCardBg(badgeFill, moodColor, 13, 1)
                    holder.title.setTextColor(Color.WHITE)
                    holder.title.typeface = Typeface.DEFAULT_BOLD
                    updateSpotlightForApp(app, moodColor)
                    transitionAmbientGlow(moodColor)
                } else {
                    v.background = makeSpecularGradientCardBg(normalCardGrad, normalStroke, 14, 1)
                    holder.iconBox.background = makeCardBg(badgeFill, badgeStroke, 13, 1)
                    holder.title.setTextColor(normalText)
                    holder.title.typeface = Typeface.DEFAULT
                }
                animateCardAndIcon(v, holder.iconBox, hasFocus)
            }
            holder.card.setOnClickListener { repo.launchApp(app.packageName) }
            holder.card.setOnLongClickListener {
                showAppOptionsDialog(app)
                true
            }
        }

        override fun getItemCount(): Int = items.size
    }

    private class TickClockView(context: Context) : View(context) {
        var accentColor: Int = 0xFF2DD4BF.toInt()
        var isDark: Boolean = true
        private var timeStr = "00:00"
        private var secStr = ":00"
        private var seconds = 0

        private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }
        private val progressPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }
        private val orbitDotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }
        private val timePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            fontFeatureSettings = "tnum"
        }
        private val secPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            fontFeatureSettings = "tnum"
        }
        private val arcRect = RectF()
        private val innerArcRect = RectF()

        fun updateTime(h: Int, m: Int, s: Int) {
            timeStr = String.format(Locale.US, "%02d:%02d", h, m)
            secStr = String.format(Locale.US, ":%02d", s)
            seconds = s
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val cx = width / 2f
            val cy = height / 2f
            val outerR = min(cx, cy) - 5f
            val innerR = outerR - 7f

            trackPaint.strokeWidth = 2.5f
            trackPaint.color = if (isDark) 0x2694A3B8 else 0x26475569
            arcRect.set(cx - outerR, cy - outerR, cx + outerR, cy + outerR)
            canvas.drawArc(arcRect, 0f, 360f, false, trackPaint)

            val sweepAngle = (seconds / 60f) * 360f
            progressPaint.strokeWidth = 3.2f
            progressPaint.color = accentColor
            canvas.drawArc(arcRect, -90f, sweepAngle, false, progressPaint)

            trackPaint.strokeWidth = 1.4f
            trackPaint.color = if (isDark) 0x1AFFFFFF else 0x1A0F172A
            innerArcRect.set(cx - innerR, cy - innerR, cx + innerR, cy + innerR)
            canvas.drawArc(innerArcRect, 0f, 360f, false, trackPaint)

            val angleRad = ((seconds * 6f) - 90f) * (PI / 180.0)
            val dotX = cx + (outerR * cos(angleRad)).toFloat()
            val dotY = cy + (outerR * sin(angleRad)).toFloat()

            orbitDotPaint.color = (accentColor and 0x00FFFFFF) or 0x44000000.toInt()
            canvas.drawCircle(dotX, dotY, 6.5f, orbitDotPaint)

            orbitDotPaint.color = accentColor
            canvas.drawCircle(dotX, dotY, 3.6f, orbitDotPaint)

            timePaint.color = if (isDark) Color.WHITE else 0xFF0F172A.toInt()
            timePaint.textSize = height * 0.21f
            val timeY = cy - (timePaint.descent() + timePaint.ascent()) / 2f - (height * 0.04f)
            canvas.drawText(timeStr, cx, timeY, timePaint)

            secPaint.color = accentColor
            secPaint.textSize = height * 0.12f
            canvas.drawText(secStr, cx, timeY + height * 0.16f, secPaint)
        }
    }

    private class StudioBackdropView(context: Context) : View(context) {
        var glowColor: Int = 0xFF2DD4BF.toInt()
        var glowCenterColor: Int = 0x5E2DD4BF
        var isDark: Boolean = true
        var dayWallpaper: Bitmap? = null
        var sceneWallpaper: Bitmap? = null

        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        private val dstRect = RectF()

        private fun drawCoverBitmap(canvas: Canvas, bmp: Bitmap, w: Float, h: Float, overlayColor: Int) {
            val scale = maxOf(w / bmp.width.toFloat(), h / bmp.height.toFloat())
            val drawW = bmp.width * scale
            val drawH = bmp.height * scale
            val left = (w - drawW) / 2f
            val top = (h - drawH) / 2f
            dstRect.set(left, top, left + drawW, top + drawH)
            canvas.drawBitmap(bmp, null, dstRect, bitmapPaint)

            paint.style = Paint.Style.FILL
            paint.color = overlayColor
            canvas.drawRect(0f, 0f, w, h, paint)
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat()
            val h = height.toFloat()

            val activeBmp = if (isDark) sceneWallpaper else (sceneWallpaper ?: dayWallpaper)
            if (activeBmp != null) {
                val scrim = if (isDark) 0x94050D14.toInt() else 0x8CF8FAFC.toInt()
                drawCoverBitmap(canvas, activeBmp, w, h, scrim)
            }

            paint.style = Paint.Style.FILL
            paint.shader = RadialGradient(
                w * 0.12f, h * 0.15f, w * 0.50f,
                intArrayOf(glowCenterColor, 0x00000000),
                null, Shader.TileMode.CLAMP
            )
            canvas.drawCircle(w * 0.12f, h * 0.15f, w * 0.50f, paint)

            paint.shader = RadialGradient(
                w * 0.88f, h * 0.85f, w * 0.42f,
                intArrayOf((glowColor and 0x00FFFFFF) or 0x26000000, 0x00000000),
                null, Shader.TileMode.CLAMP
            )
            canvas.drawCircle(w * 0.88f, h * 0.85f, w * 0.42f, paint)
            paint.shader = null
        }
    }
}
