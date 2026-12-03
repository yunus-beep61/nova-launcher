package com.nova.launcher

import android.animation.ValueAnimator
import android.app.ActivityManager
import android.app.AlertDialog
import android.content.*
import android.graphics.*
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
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

class MainActivity : AppCompatActivity() {

    private lateinit var repo: AppRepository
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val clockHandler = Handler(Looper.getMainLooper())
    private val springInterpolator = OvershootInterpolator(1.20f)
    private val settleInterpolator = DecelerateInterpolator(1.8f)

    private lateinit var rootLayout: FrameLayout
    private lateinit var backdropView: StudioBackdropView
    private lateinit var brandTopText: TextView
    private lateinit var brandDividerText: TextView
    private lateinit var brandSubText: TextView

    // Üst Kontrol Dock'u
    private lateinit var topCommandDock: LinearLayout
    private lateinit var statusIconsRow: LinearLayout
    private lateinit var networkIcon: ImageView
    private lateinit var networkLabelText: TextView

    // Sol Bilgi & Saat & Hava Kartı (Tam Dolu Premium İkili Bölme)
    private lateinit var clockHeroCard: LinearLayout
    private lateinit var clockDigitalText: TextView
    private lateinit var clockSecondsText: TextView
    private lateinit var greetingText: TextView
    private lateinit var dateText: TextView
    private lateinit var weatherModuleBox: LinearLayout
    private lateinit var weatherTempText: TextView
    private lateinit var weatherDescText: TextView
    private lateinit var weatherExtraText: TextView

    // Sağ Gebze Ezan Vakti Kartı
    private lateinit var prayerCard: LinearLayout
    private lateinit var prayerNextTitle: TextView
    private lateinit var prayerCountdownText: TextView
    private val prayerSlotViews = linkedMapOf<String, Pair<TextView, TextView>>()
    private var currentGebzeSchedule: PrayerSchedule? = null

    private lateinit var searchBarRow: LinearLayout
    private lateinit var searchInput: EditText
    private lateinit var featuredLabel: TextView
    private lateinit var featuredRecycler: RecyclerView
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
    private var iconSizePreset = 1 // 0: Küçük, 1: Orta, 2: Büyük
    private var initialFocusRequested = false
    private var activeDialog: AlertDialog? = null
    private var ambientAnimator: ValueAnimator? = null

    private val sortModes = listOf("Alfabetik", "Son Açılan", "TV Önde")
    private val iconSizeNames = listOf("Küçük (8 Sütun)", "Orta (7 Sütun)", "Büyük (6 Sütun)")
    private val categories = listOf("TÜMÜ", "TV", "SABİT", "CANLI TV", "MEDYA", "OYUN")

    private data class ThemePreset(
        val name: String,
        val bgColors: IntArray,
        val accent: Int,
        val glowCenter: Int
    )

    private val presets = listOf(
        ThemePreset(
            "Ay Yıldız Gece",
            intArrayOf(0xFF280910.toInt(), 0xFF14070C.toInt(), 0xFF070406.toInt()),
            0xFFF43F5E.toInt(),
            0x48F43F5E
        ),
        ThemePreset(
            "Boğaz Turkuazı",
            intArrayOf(0xFF072B36.toInt(), 0xFF06161F.toInt(), 0xFF030A0F.toInt()),
            0xFF2DD4BF.toInt(),
            0x482DD4BF
        ),
        ThemePreset(
            "Kapadokya Kehribarı",
            intArrayOf(0xFF331A09.toInt(), 0xFF1A0E07.toInt(), 0xFF090604.toInt()),
            0xFFF59E0B.toInt(),
            0x48F59E0B
        ),
        ThemePreset(
            "Osmanlı Çini Laciverti",
            intArrayOf(0xFF0D1E45.toInt(), 0xFF071026.toInt(), 0xFF040712.toInt()),
            0xFF38BDF8.toInt(),
            0x4838BDF8
        ),
        ThemePreset(
            "Karadeniz Zümrüdü",
            intArrayOf(0xFF063729.toInt(), 0xFF061915.toInt(), 0xFF030A08.toInt()),
            0xFF34D399.toInt(),
            0x4834D399
        ),
        ThemePreset(
            "Pamukkale Beyazı",
            intArrayOf(0xFFE0F2FE.toInt(), 0xFFF8FAFC.toInt(), 0xFFE2E8F0.toInt()),
            0xFFE11D48.toInt(),
            0x28E11D48
        )
    )

    private val clockRunnable = object : Runnable {
        override fun run() {
            updateClockAndGreeting()
            updateGebzePrayerTick()
            clockHandler.postDelayed(this, 1000L)
        }
    }

    private val pkgReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            loadApps()
        }
    }

    private val netReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            updateNetworkBadge()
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
        iconSizePreset = repo.getIconSizePreset()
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
            @Suppress("DEPRECATION")
            registerReceiver(netReceiver, IntentFilter(ConnectivityManager.CONNECTIVITY_ACTION), Context.RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(pkgReceiver, filter)
            @Suppress("DEPRECATION")
            registerReceiver(netReceiver, IntentFilter(ConnectivityManager.CONNECTIVITY_ACTION))
        }

        loadApps()
        loadWeather()
        loadGebzePrayerTimes()
        clockHandler.post(clockRunnable)
    }

    override fun onResume() {
        super.onResume()
        updateNetworkBadge()
        syncAutoThemeIfEnabled()
        applyTheme()
        loadApps()
        loadWeather()
        loadGebzePrayerTimes()
    }

    override fun onDestroy() {
        activeDialog?.dismiss()
        ambientAnimator?.cancel()
        clockHandler.removeCallbacks(clockRunnable)
        try { unregisterReceiver(pkgReceiver) } catch (_: Exception) {}
        try { unregisterReceiver(netReceiver) } catch (_: Exception) {}
        scope.cancel()
        super.onDestroy()
    }

    private fun dp(v: Int): Int = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics
    ).toInt()

    private fun tintedVector(drawableRes: Int, color: Int, sizeDp: Int = 14): Drawable? {
        val base = ContextCompat.getDrawable(this, drawableRes)?.mutate() ?: return null
        val wrapped = DrawableCompat.wrap(base)
        DrawableCompat.setTint(wrapped, color)
        wrapped.setBounds(0, 0, dp(sizeDp), dp(sizeDp))
        return wrapped
    }

    private fun currentGridColumns(): Int = when (iconSizePreset) {
        0 -> 8
        1 -> 7
        else -> 6
    }

    private fun currentGridCardHeightDp(): Int = when (iconSizePreset) {
        0 -> 58
        1 -> 68
        else -> 80
    }

    private fun currentGridIconSizeDp(): Int = when (iconSizePreset) {
        0 -> 32
        1 -> 40
        else -> 48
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
            setPadding(dp(28), dp(14), dp(28), dp(14))
        }

        // 1. ÜST SATIR: Sol Marka Başlığı + Sağda Tek Birleşik Kontrol Dock'u
        val topHeaderBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) }
        }

        val brandGroup = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        brandTopText = TextView(this).apply {
            text = "NOVA"
            textSize = 17f
            letterSpacing = 0.08f
            typeface = Typeface.create("sans-serif-black", Typeface.BOLD)
            setTextColor(Color.WHITE)
        }
        brandDividerText = TextView(this).apply {
            text = "  •  "
            textSize = 12f
            setTextColor(0x66FFFFFF)
        }
        brandSubText = TextView(this).apply {
            text = "TÜRKİYE • GEBZE"
            textSize = 11f
            letterSpacing = 0.12f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(0xCCFFFFFF.toInt())
        }
        brandGroup.addView(brandTopText)
        brandGroup.addView(brandDividerText)
        brandGroup.addView(brandSubText)
        topHeaderBar.addView(brandGroup)

        topHeaderBar.addView(View(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, 1, 1f)
        })

        topCommandDock = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(4), dp(8), dp(4))
            background = makeCardBg(0xC80D1824.toInt(), 0x2EFFFFFF, 10, 1)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        topCommandDock.addView(makeDockPillButton("Ara", R.drawable.ic_nova_search, 0xFF94A3B8.toInt()) {
            toggleSearchBar()
        })
        topCommandDock.addView(makeDockDivider())
        topCommandDock.addView(makeDockPillButton("TR Tema", R.drawable.ic_nova_wallpaper, 0xFFF43F5E.toInt()) {
            repo.setAutoThemeEnabled(false)
            currentPresetIndex = (currentPresetIndex + 1) % presets.size
            repo.setSavedThemeIndex(currentPresetIndex)
            Toast.makeText(this, "Tema: ${presets[currentPresetIndex].name}", Toast.LENGTH_SHORT).show()
            applyTheme()
        })
        topCommandDock.addView(makeDockDivider())
        topCommandDock.addView(makeDockPillButton("4K Sahne", R.drawable.ic_nova_wallpaper, 0xFF2DD4BF.toInt()) {
            cycle4kWallpaper()
        })
        topCommandDock.addView(makeDockDivider())
        topCommandDock.addView(makeDockPillButton("Boyut", R.drawable.ic_nova_sort, 0xFFFBBF24.toInt()) {
            cycleIconSizePreset()
        })
        topCommandDock.addView(makeDockDivider())
        topCommandDock.addView(makeDockPillButton("Kontrol", R.drawable.ic_nova_control, 0xFFE2E8F0.toInt()) {
            showNovaControlDialog()
        })
        topCommandDock.addView(makeDockDivider())
        topCommandDock.addView(makeDockPillButton("Sistem", R.drawable.ic_nova_settings, 0xFFE2E8F0.toInt()) {
            startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        })
        topCommandDock.addView(makeDockDivider())

        statusIconsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(4), dp(8), dp(4))
            background = makeCardBg(0x441E293B.toInt(), 0x22FFFFFF, 7, 1)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        networkIcon = ImageView(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(13), dp(13)).apply { marginEnd = dp(5) }
        }
        networkLabelText = TextView(this).apply {
            text = "WI-FI"
            textSize = 10f
            typeface = Typeface.DEFAULT_BOLD
            letterSpacing = 0.04f
            setTextColor(0xFF34D399.toInt())
        }
        statusIconsRow.addView(networkIcon)
        statusIconsRow.addView(networkLabelText)
        topCommandDock.addView(statusIconsRow)

        topHeaderBar.addView(topCommandDock)
        mainColumn.addView(topHeaderBar)

        // 2. BÖLÜM: SİMETRİK İKİLİ BİLGİ KARTI (Sol: Saat/Tarih + Hava Durumu Bölmesi | Sağ: Gebze Ezan Vakitleri)
        val dualWidgetsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(68)
            ).apply { bottomMargin = dp(8) }
        }

        // Sol Kart: Sol tarafta Büyük Saat + Saniye + Tarih | Dikey Ayraç | Sağ tarafta Zengin Gebze Hava Durumu Modülü (Boşluk kalmaz!)
        clockHeroCard = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(8), dp(14), dp(8))
            background = makeCardBg(0xC80D1824.toInt(), 0x2EFFFFFF, 10, 1)
            layoutParams = LinearLayout.LayoutParams(
                0,
                LinearLayout.LayoutParams.MATCH_PARENT,
                1f
            ).apply { marginEnd = dp(10) }
        }

        // Saat + Saniye bloğu
        val timeDigitsBox = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.BOTTOM
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = dp(12) }
        }
        clockDigitalText = TextView(this).apply {
            text = "16:35"
            textSize = 36f
            typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
            fontFeatureSettings = "tnum"
            setTextColor(Color.WHITE)
        }
        clockSecondsText = TextView(this).apply {
            text = ":00"
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            fontFeatureSettings = "tnum"
            setTextColor(0xFFF43F5E.toInt())
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                marginStart = dp(2)
                bottomMargin = dp(5)
            }
        }
        timeDigitsBox.addView(clockDigitalText)
        timeDigitsBox.addView(clockSecondsText)
        clockHeroCard.addView(timeDigitsBox)

        // Selamlama + Tarih bloğu
        val greetingCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                0,
                LinearLayout.LayoutParams.WRAP_CONTENT,
                1f
            )
        }
        greetingText = TextView(this).apply {
            text = "İyi Günler"
            textSize = 13.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
        }
        dateText = TextView(this).apply {
            text = "Perşembe, 3 Aralık 2026"
            textSize = 10.5f
            setTextColor(0xFF94A3B8.toInt())
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(2) }
        }
        greetingCol.addView(greetingText)
        greetingCol.addView(dateText)
        clockHeroCard.addView(greetingCol)

        // Sağ taraftaki boşluğu dolduran zengin Gebze Hava Durumu kutusu
        weatherModuleBox = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(6), dp(14), dp(6))
            background = makeCardBg(0x661E293B.toInt(), 0x24FFFFFF, 8, 1)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.MATCH_PARENT
            )
        }

        val weatherIcon = ImageView(this).apply {
            setImageDrawable(tintedVector(R.drawable.ic_nova_cloud, 0xFF38BDF8.toInt(), 22))
            layoutParams = LinearLayout.LayoutParams(dp(22), dp(22)).apply { marginEnd = dp(8) }
        }
        weatherTempText = TextView(this).apply {
            text = "7°"
            textSize = 22f
            typeface = Typeface.DEFAULT_BOLD
            fontFeatureSettings = "tnum"
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = dp(8) }
        }

        val weatherDetailsCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
        }
        weatherDescText = TextView(this).apply {
            text = "GEBZE • Bulutlu"
            textSize = 10.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
        }
        weatherExtraText = TextView(this).apply {
            text = "Hissedilen 5° • Nem %72"
            textSize = 9.5f
            setTextColor(0xFF94A3B8.toInt())
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(1) }
        }
        weatherDetailsCol.addView(weatherDescText)
        weatherDetailsCol.addView(weatherExtraText)

        weatherModuleBox.addView(weatherIcon)
        weatherModuleBox.addView(weatherTempText)
        weatherModuleBox.addView(weatherDetailsCol)
        clockHeroCard.addView(weatherModuleBox)

        dualWidgetsRow.addView(clockHeroCard)

        // Sağ Kart: Gebze Ezan Vakitleri
        prayerCard = buildGebzePrayerCard()
        dualWidgetsRow.addView(prayerCard)

        mainColumn.addView(dualWidgetsRow)

        // Arama Satırı
        searchBarRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            visibility = View.GONE
            setPadding(dp(14), dp(5), dp(14), dp(5))
            background = makeCardBg(0xE60D1C28.toInt(), 0xFFF43F5E.toInt(), 10, 2)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(6) }
        }
        searchInput = EditText(this).apply {
            hint = "Uygulama ara..."
            setHintTextColor(0xFF94A3B8.toInt())
            setTextColor(Color.WHITE)
            textSize = 13f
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
        val clearSearchBtn = makeDockPillButton("Kapat", R.drawable.ic_nova_delete, 0xFFF87171.toInt()) {
            searchInput.setText("")
            currentSearchQuery = ""
            searchBarRow.visibility = View.GONE
            applyAppFilter()
        }
        searchBarRow.addView(searchInput)
        searchBarRow.addView(clearSearchBtn)
        mainColumn.addView(searchBarRow)

        // 3. BÖLÜM: HIZLI ERİŞİM Şeridi
        featuredLabel = TextView(this).apply {
            text = "HIZLI ERİŞİM"
            textSize = 10.5f
            typeface = Typeface.DEFAULT_BOLD
            letterSpacing = 0.08f
            setTextColor(0xFFCBD5E1.toInt())
            visibility = View.GONE
            setPadding(dp(2), 0, 0, dp(4))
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
                LinearLayout.LayoutParams.MATCH_PARENT, dp(46)
            ).apply { bottomMargin = dp(8) }
        }
        mainColumn.addView(featuredRecycler)

        // 4. BÖLÜM: UYGULAMALAR ve Kategori Sekmeleri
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
            letterSpacing = 0.08f
            setTextColor(0xFFCBD5E1.toInt())
            setPadding(dp(2), 0, 0, 0)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        appsHeaderRow.addView(appsHeaderText)

        categoryButtons.clear()
        for (cat in categories) {
            val tab = TextView(this).apply {
                text = cat
                textSize = 10f
                typeface = Typeface.DEFAULT_BOLD
                letterSpacing = 0.05f
                isFocusable = true
                isFocusableInTouchMode = false
                setPadding(dp(10), dp(4), dp(10), dp(4))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { marginStart = dp(4) }
                setOnFocusChangeListener { v, hasFocus ->
                    animateCardAndIcon(v, null, hasFocus)
                    refreshCategoryStyles()
                }
                setOnClickListener {
                    activeCategoryFilter = cat
                    applyAppFilter()
                }
            }
            categoryButtons[cat] = tab
            appsHeaderRow.addView(tab)
        }
        mainColumn.addView(appsHeaderRow)

        // Dinamik Sütun ve Simge Boyutlu Renkli Uygulama Kartları Izgarası
        appsRecycler = RecyclerView(this).apply {
            layoutManager = GridLayoutManager(this@MainActivity, currentGridColumns())
            itemAnimator = null
            clipChildren = true
            clipToPadding = true
            setPadding(dp(2), dp(2), dp(2), dp(2))
            setHasFixedSize(false)
            setItemViewCacheSize(48)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
            )
        }
        mainColumn.addView(appsRecycler)

        rootLayout.addView(mainColumn)
        return rootLayout
    }

    private fun cycleIconSizePreset() {
        iconSizePreset = (iconSizePreset + 1) % 3
        repo.setIconSizePreset(iconSizePreset)
        (appsRecycler.layoutManager as? GridLayoutManager)?.spanCount = currentGridColumns()
        appsRecycler.adapter = AppsGridAdapter(getFilteredApps())
        Toast.makeText(this, "Simge Boyutu: ${iconSizeNames[iconSizePreset]}", Toast.LENGTH_SHORT).show()
    }

    private fun makeDockDivider(): View {
        return View(this).apply {
            setBackgroundColor(0x26FFFFFF)
            layoutParams = LinearLayout.LayoutParams(dp(1), dp(16)).apply {
                marginStart = dp(4)
                marginEnd = dp(4)
            }
        }
    }

    private fun makeDockPillButton(label: String, iconRes: Int, tint: Int, onClick: () -> Unit): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            isFocusable = true
            isFocusableInTouchMode = false
            setPadding(dp(7), dp(4), dp(8), dp(4))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )

            val iv = ImageView(this@MainActivity).apply {
                setImageDrawable(tintedVector(iconRes, tint, 13))
                layoutParams = LinearLayout.LayoutParams(dp(13), dp(13)).apply { marginEnd = dp(4) }
            }
            val tv = TextView(this@MainActivity).apply {
                text = label
                textSize = 10f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(if (isNightTheme) 0xFFE2E8F0.toInt() else 0xFF1E293B.toInt())
            }
            addView(iv)
            addView(tv)

            setOnFocusChangeListener { v, hasFocus ->
                val accent = presets[currentPresetIndex].accent
                iv.setImageDrawable(tintedVector(iconRes, if (hasFocus) accent else tint, 13))
                v.background = if (hasFocus) makeCardBg(0xD91E293B.toInt(), accent, 7, 1) else null
                animateCardAndIcon(v, iv, hasFocus)
            }
            setOnClickListener { onClick() }
        }
    }

    private fun buildGebzePrayerCard(): LinearLayout {
        prayerSlotViews.clear()
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            isFocusable = true
            isFocusableInTouchMode = false
            setPadding(dp(14), dp(6), dp(14), dp(6))
            background = makeCardBg(0xC80D1824.toInt(), 0x2EFFFFFF, 10, 1)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.MATCH_PARENT
            )

            val topHeader = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(4) }
            }

            val crescent = ImageView(this@MainActivity).apply {
                setImageDrawable(tintedVector(R.drawable.ic_nova_crescent, 0xFFFBBF24.toInt(), 11))
                layoutParams = LinearLayout.LayoutParams(dp(11), dp(11)).apply { marginEnd = dp(5) }
            }

            prayerNextTitle = TextView(this@MainActivity).apply {
                text = "GEBZE  •  Vakit yükleniyor..."
                textSize = 10f
                typeface = Typeface.DEFAULT_BOLD
                letterSpacing = 0.02f
                setTextColor(Color.WHITE)
                layoutParams = LinearLayout.LayoutParams(
                    0,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    1f
                ).apply { marginEnd = dp(10) }
            }

            prayerCountdownText = TextView(this@MainActivity).apply {
                text = "--:--"
                textSize = 10f
                typeface = Typeface.DEFAULT_BOLD
                fontFeatureSettings = "tnum"
                setTextColor(0xFFFBBF24.toInt())
            }

            topHeader.addView(crescent)
            topHeader.addView(prayerNextTitle)
            topHeader.addView(prayerCountdownText)
            addView(topHeader)

            val slotsRow = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }

            val slotNames = listOf("İmsak", "Güneş", "Öğle", "İkindi", "Akşam", "Yatsı")
            for ((idx, sName) in slotNames.withIndex()) {
                val cell = LinearLayout(this@MainActivity).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER
                    setPadding(dp(6), dp(2), dp(6), dp(2))
                    background = makeCardBg(0x551E293B.toInt(), 0x18FFFFFF, 6, 1)
                    layoutParams = LinearLayout.LayoutParams(
                        dp(46),
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply {
                        if (idx > 0) marginStart = dp(4)
                    }
                }
                val lbl = TextView(this@MainActivity).apply {
                    text = sName
                    textSize = 8.5f
                    setTextColor(0xFF94A3B8.toInt())
                }
                val valTv = TextView(this@MainActivity).apply {
                    text = "--:--"
                    textSize = 10.5f
                    typeface = Typeface.DEFAULT_BOLD
                    fontFeatureSettings = "tnum"
                    setTextColor(Color.WHITE)
                }
                cell.addView(lbl)
                cell.addView(valTv)
                slotsRow.addView(cell)
                prayerSlotViews[sName] = lbl to valTv
            }
            addView(slotsRow)

            setOnFocusChangeListener { v, hasFocus ->
                val accent = presets[currentPresetIndex].accent
                v.background = if (hasFocus) {
                    makeCardBg(0xEB132334.toInt(), accent, 10, 2)
                } else {
                    makeCardBg(
                        if (isNightTheme) 0xC80D1824.toInt() else 0xF2FFFFFF.toInt(),
                        if (isNightTheme) 0x2EFFFFFF else 0xFFCBD5E1.toInt(),
                        10,
                        1
                    )
                }
                animateCardAndIcon(v, null, hasFocus)
            }
            setOnClickListener {
                Toast.makeText(this@MainActivity, "Gebze ezan vakitleri yenileniyor...", Toast.LENGTH_SHORT).show()
                loadGebzePrayerTimes()
            }
        }
    }

    private fun loadGebzePrayerTimes() {
        scope.launch {
            val schedule = PrayerTimesService.getGebzePrayerTimes(this@MainActivity)
            if (schedule != null) {
                currentGebzeSchedule = schedule
                prayerSlotViews["İmsak"]?.second?.text = schedule.imsak
                prayerSlotViews["Güneş"]?.second?.text = schedule.gunes
                prayerSlotViews["Öğle"]?.second?.text = schedule.ogle
                prayerSlotViews["İkindi"]?.second?.text = schedule.ikindi
                prayerSlotViews["Akşam"]?.second?.text = schedule.aksam
                prayerSlotViews["Yatsı"]?.second?.text = schedule.yatsi
                updateGebzePrayerTick()
            } else {
                prayerNextTitle.text = "GEBZE  •  Vakit alınamadı"
            }
        }
    }

    private fun updateGebzePrayerTick() {
        val schedule = currentGebzeSchedule ?: return
        val status = PrayerTimesService.computeNextPrayer(schedule)
        val accent = presets[currentPresetIndex].accent

        prayerNextTitle.text = "GEBZE  •  ${status.nextName} (${status.nextTime})"
        prayerCountdownText.text = "Kalan: ${status.countdownText}"
        prayerCountdownText.setTextColor(accent)

        for ((slotName, pair) in prayerSlotViews) {
            val (lbl, valTv) = pair
            val cell = lbl.parent as? LinearLayout ?: continue
            val isNext = slotName == status.nextName
            if (isNext) {
                cell.background = makeCardBg(
                    (accent and 0x00FFFFFF) or 0x38000000,
                    accent,
                    6,
                    1
                )
                lbl.setTextColor(if (isNightTheme) Color.WHITE else 0xFF0F172A.toInt())
                valTv.setTextColor(accent)
            } else {
                cell.background = makeCardBg(
                    if (isNightTheme) 0x551E293B.toInt() else 0xFFE2E8F0.toInt(),
                    if (isNightTheme) 0x18FFFFFF else 0xFFCBD5E1.toInt(),
                    6,
                    1
                )
                lbl.setTextColor(if (isNightTheme) 0xFF94A3B8.toInt() else 0xFF475569.toInt())
                valTv.setTextColor(if (isNightTheme) Color.WHITE else 0xFF0F172A.toInt())
            }
        }
    }

    private fun refreshCategoryStyles() {
        val accent = presets[currentPresetIndex].accent
        for ((cat, tab) in categoryButtons) {
            val selected = cat.equals(activeCategoryFilter, ignoreCase = true)
            val focused = tab.isFocused
            tab.setTextColor(
                when {
                    selected || focused -> Color.WHITE
                    isNightTheme -> 0xFF94A3B8.toInt()
                    else -> 0xFF475569.toInt()
                }
            )
            tab.background = when {
                selected -> makeCardBg(0xD91E293B.toInt(), if (focused) accent else 0x44FFFFFF, 7, if (focused) 2 else 1)
                focused -> makeCardBg(0x991E293B.toInt(), accent, 7, 2)
                else -> null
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

    private fun transitionAmbientGlow(targetAccent: Int) {
        if (!repo.isAdaptiveAmbientEnabled()) return
        val startAccent = backdropView.glowColor
        if (startAccent == targetAccent) return

        ambientAnimator?.cancel()
        val evaluator = android.animation.ArgbEvaluator()
        ambientAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 240L
            interpolator = settleInterpolator
            addUpdateListener { anim ->
                val f = anim.animatedValue as Float
                val blended = evaluator.evaluate(f, startAccent, targetAccent) as Int
                backdropView.glowColor = blended
                backdropView.glowCenterColor = (blended and 0x00FFFFFF) or 0x48000000
                backdropView.invalidate()
            }
            start()
        }
    }

    private fun updateNetworkBadge() {
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val activeNetwork = cm?.activeNetwork
        val caps = cm?.getNetworkCapabilities(activeNetwork)

        val isEthernet = caps?.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) == true
        val isWifi = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true

        when {
            isEthernet -> {
                val color = 0xFF38BDF8.toInt()
                networkIcon.setImageDrawable(tintedVector(R.drawable.ic_nova_ethernet, color, 13))
                networkLabelText.text = "KABLOLU (ETH)"
                networkLabelText.setTextColor(color)
            }
            isWifi -> {
                val color = 0xFF34D399.toInt()
                networkIcon.setImageDrawable(tintedVector(R.drawable.ic_nova_wifi, color, 13))
                networkLabelText.text = "WI-FI"
                networkLabelText.setTextColor(color)
            }
            else -> {
                val color = 0xFFF87171.toInt()
                networkIcon.setImageDrawable(tintedVector(R.drawable.ic_nova_wifi, color, 13))
                networkLabelText.text = "BAĞLANTI YOK"
                networkLabelText.setTextColor(color)
            }
        }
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
        val currentThemeName = presets[currentPresetIndex].name

        val options = arrayOf(
            "Simge Boyutu: ${iconSizeNames[iconSizePreset]} (Değiştir)",
            "Türkiye Teması: $currentThemeName",
            "4K Türkiye Arka Planı: $currentScene",
            "Gebze Ezan Vakitlerini Yenile",
            "Dinamik Ortam Işığı: ${if (ambientActive) "AÇIK" else "KAPALI"}",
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
            .setTitle("Nova Premium v6.5 — Ayarlar & Kontrol")
            .setItems(options) { d, which ->
                val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                when (which) {
                    0 -> cycleIconSizePreset()
                    1 -> {
                        repo.setAutoThemeEnabled(false)
                        currentPresetIndex = (currentPresetIndex + 1) % presets.size
                        repo.setSavedThemeIndex(currentPresetIndex)
                        applyTheme()
                    }
                    2 -> cycle4kWallpaper()
                    3 -> loadGebzePrayerTimes()
                    4 -> {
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
                    5 -> {
                        sortModeIndex = (sortModeIndex + 1) % sortModes.size
                        Toast.makeText(this, "Sıralama: ${sortModes[sortModeIndex]}", Toast.LENGTH_SHORT).show()
                        applyAppFilter()
                    }
                    6 -> {
                        val next = !kidsActive
                        if (next && repo.getPinnedPackages().isEmpty()) {
                            Toast.makeText(this, "Önce en az bir uygulamayı sabitleyin", Toast.LENGTH_LONG).show()
                        } else {
                            repo.setKidsModeEnabled(next)
                            loadApps()
                            Toast.makeText(this, if (next) "Çocuk Modu açıldı" else "Çocuk Modu kapatıldı", Toast.LENGTH_SHORT).show()
                        }
                    }
                    7 -> {
                        val next = !autoThemeActive
                        repo.setAutoThemeEnabled(next)
                        if (next) {
                            syncAutoThemeIfEnabled()
                            applyTheme()
                        }
                        Toast.makeText(this, if (next) "Otomatik tema etkin" else "Manuel tema seçimi etkin", Toast.LENGTH_SHORT).show()
                    }
                    8 -> {
                        repo.clearHiddenPackages()
                        loadApps()
                        Toast.makeText(this, "Gizlenen tüm uygulamalar geri getirildi", Toast.LENGTH_SHORT).show()
                    }
                    9 -> {
                        val json = repo.exportBackupJson()
                        clipboard.setPrimaryClip(ClipData.newPlainText("NovaLauncherBackup", json))
                        Toast.makeText(this, "Ayarlar JSON olarak panoya kopyalandı", Toast.LENGTH_SHORT).show()
                    }
                    10 -> {
                        val clipText = clipboard.primaryClip?.getItemAt(0)?.text?.toString().orEmpty()
                        if (repo.importBackupJson(clipText)) {
                            currentPresetIndex = repo.getSavedThemeIndex().coerceIn(0, presets.lastIndex)
                            currentWallpaperIndex = repo.getSavedWallpaperIndex().coerceIn(0, WallpaperManagerService.scenes.lastIndex)
                            iconSizePreset = repo.getIconSizePreset()
                            (appsRecycler.layoutManager as? GridLayoutManager)?.spanCount = currentGridColumns()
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
        currentPresetIndex = if (hour in 7..18) 5 else 0
    }

    private fun animateCardAndIcon(card: View, iconView: View?, hasFocus: Boolean) {
        card.animate().cancel()
        card.animate()
            .scaleX(if (hasFocus) 1.045f else 1.0f)
            .scaleY(if (hasFocus) 1.045f else 1.0f)
            .translationZ(if (hasFocus) dp(5).toFloat() else 0f)
            .setDuration(if (hasFocus) 130L else 95L)
            .setInterpolator(if (hasFocus) springInterpolator else settleInterpolator)
            .start()

        iconView?.let { iv ->
            iv.animate().cancel()
            iv.animate()
                .scaleX(if (hasFocus) 1.06f else 1.0f)
                .scaleY(if (hasFocus) 1.06f else 1.0f)
                .translationY(if (hasFocus) -dp(1).toFloat() else 0f)
                .setDuration(if (hasFocus) 140L else 95L)
                .setInterpolator(if (hasFocus) springInterpolator else settleInterpolator)
                .start()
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

    // Uygulama markasına özel zengin renkli cam kart paleti (Üst: vurgulu renk tonu, Alt: derin ton, Çerçeve: parlak vurgu)
    private fun appCardPaletteFor(pkg: String): Triple<Int, Int, Int> {
        val p = pkg.lowercase()
        return when {
            p.contains("youtube") -> Triple(0xE67F1D1D.toInt(), 0xEE2B0909.toInt(), 0xFFEF4444.toInt())
            p.contains("netflix") -> Triple(0xE6881337.toInt(), 0xEE270711.toInt(), 0xFFF43F5E.toInt())
            p.contains("disney") -> Triple(0xE61E3A8A.toInt(), 0xEE0B1739.toInt(), 0xFF38BDF8.toInt())
            p.contains("amazon") || p.contains("prime") -> Triple(0xE60C4A6E.toInt(), 0xEE071E2E.toInt(), 0xFF38BDF8.toInt())
            p.contains("spotify") -> Triple(0xE614532D.toInt(), 0xEE072414.toInt(), 0xFF22C55E.toInt())
            p.contains("exxen") || p.contains("bein") || p.contains("tod") -> Triple(0xE678350F.toInt(), 0xEE291205.toInt(), 0xFFFBBF24.toInt())
            p.contains("trt") || p.contains("tabii") || p.contains("blutv") || p.contains("gain") -> Triple(0xE6701A75.toInt(), 0xEE260928.toInt(), 0xFFE879F9.toInt())
            p.contains("kodi") || p.contains("vlc") || p.contains("stremio") || p.contains("plex") -> Triple(0xE6164E63.toInt(), 0xEE082029.toInt(), 0xFF22D3EE.toInt())
            p.contains("vending") || p.contains("play") || p.contains("store") -> Triple(0xE6065F46.toInt(), 0xEE05261D.toInt(), 0xFF34D399.toInt())
            p.contains("settings") || p.contains("ayar") -> Triple(0xE6334155.toInt(), 0xEE131B26.toInt(), 0xFF94A3B8.toInt())
            else -> {
                val hash = pkg.hashCode() and 0x7FFFFFFF
                when (hash % 5) {
                    0 -> Triple(0xE6312E81.toInt(), 0xEE131136.toInt(), 0xFF818CF8.toInt())
                    1 -> Triple(0xE6134E4A.toInt(), 0xEE072220.toInt(), 0xFF2DD4BF.toInt())
                    2 -> Triple(0xE67C2D12.toInt(), 0xEE2B0F06.toInt(), 0xFFFB923C.toInt())
                    3 -> Triple(0xE6581C87.toInt(), 0xEE200933.toInt(), 0xFFC084FC.toInt())
                    else -> Triple(0xE61E3A8A.toInt(), 0xEE0B1739.toInt(), 0xFF60A5FA.toInt())
                }
            }
        }
    }

    private fun brandMoodColorFor(pkg: String): Int = appCardPaletteFor(pkg).third

    private fun applyTheme() {
        val theme = presets[currentPresetIndex]
        isNightTheme = currentPresetIndex != 5
        rootLayout.background = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            theme.bgColors
        )
        backdropView.glowColor = theme.accent
        backdropView.glowCenterColor = theme.glowCenter
        backdropView.isDark = isNightTheme
        backdropView.invalidate()

        val primaryText = if (isNightTheme) Color.WHITE else 0xFF0F172A.toInt()
        val secondaryText = if (isNightTheme) 0xFF94A3B8.toInt() else 0xFF475569.toInt()
        val glassFill = if (isNightTheme) 0xC80D1824.toInt() else 0xF2FFFFFF.toInt()
        val glassStroke = if (isNightTheme) 0x2EFFFFFF else 0xFFCBD5E1.toInt()

        brandTopText.setTextColor(primaryText)
        brandSubText.setTextColor(secondaryText)
        clockDigitalText.setTextColor(primaryText)
        clockSecondsText.setTextColor(theme.accent)
        greetingText.setTextColor(primaryText)
        dateText.setTextColor(secondaryText)
        weatherTempText.setTextColor(primaryText)
        weatherDescText.setTextColor(primaryText)
        weatherExtraText.setTextColor(secondaryText)
        prayerNextTitle.setTextColor(primaryText)

        topCommandDock.background = makeCardBg(glassFill, glassStroke, 10, 1)
        clockHeroCard.background = makeCardBg(glassFill, glassStroke, 10, 1)
        prayerCard.background = makeCardBg(glassFill, glassStroke, 10, 1)
        weatherModuleBox.background = makeCardBg(
            if (isNightTheme) 0x661E293B.toInt() else 0xFFE2E8F0.toInt(),
            if (isNightTheme) 0x24FFFFFF else 0xFFCBD5E1.toInt(),
            8,
            1
        )
        statusIconsRow.background = makeCardBg(
            if (isNightTheme) 0x441E293B.toInt() else 0xFFE2E8F0.toInt(),
            if (isNightTheme) 0x22FFFFFF else 0xFFCBD5E1.toInt(),
            7,
            1
        )

        for (i in 0 until topCommandDock.childCount) {
            val child = topCommandDock.getChildAt(i)
            if (child is LinearLayout && child !== statusIconsRow) {
                for (j in 0 until child.childCount) {
                    val sub = child.getChildAt(j)
                    if (sub is TextView) {
                        sub.setTextColor(if (isNightTheme) 0xFFE2E8F0.toInt() else 0xFF1E293B.toInt())
                    }
                }
            }
        }

        updateGebzePrayerTick()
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

        clockDigitalText.text = String.format(Locale.US, "%02d:%02d", hour, min)
        clockSecondsText.text = String.format(Locale.US, ":%02d", sec)
        greetingText.text = when (hour) {
            in 5..11 -> "Günaydın"
            in 12..17 -> "İyi Günler"
            in 18..22 -> "İyi Akşamlar"
            else -> "İyi Geceler"
        }
        dateText.text = SimpleDateFormat("EEEE, d MMMM yyyy", tr).format(now)
    }

    private fun loadApps() {
        scope.launch {
            allInstalledApps = repo.loadInstalledApps()
            applyAppFilter()
        }
    }

    private fun getFilteredApps(): List<TvAppInfo> {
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

        return when (sortModeIndex) {
            1 -> filtered.sortedWith(compareByDescending<TvAppInfo> { it.lastUsedAt }.thenBy { it.label.lowercase() })
            2 -> filtered.sortedWith(compareByDescending<TvAppInfo> { it.isTvApp }.thenBy { it.label.lowercase() })
            else -> filtered
        }
    }

    private fun applyAppFilter() {
        val filtered = getFilteredApps()
        val featured = allInstalledApps.filter { it.isFeatured }
        val kidsTag = if (repo.isKidsModeEnabled()) "  •  ÇOCUK MODU" else ""
        appsHeaderText.text = "UYGULAMALAR (${filtered.size})$kidsTag"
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
                weatherTempText.text = "${info.temperatureC}°"
                weatherDescText.text = "${info.city.uppercase(Locale("tr", "TR"))} • ${info.description}"
                weatherExtraText.text = "Hissedilen ${info.feelsLikeC}° • Nem %${info.humidityPct}"
            }
        }
    }

    private inner class FeaturedAdapter(private val items: List<TvAppInfo>) :
        RecyclerView.Adapter<FeaturedAdapter.VH>() {

        inner class VH(val row: LinearLayout, val icon: ImageView, val title: TextView) :
            RecyclerView.ViewHolder(row)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val row = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(12), dp(6), dp(14), dp(6))
                isFocusable = true
                isFocusableInTouchMode = false
                layoutParams = RecyclerView.LayoutParams(dp(160), dp(42)).apply {
                    marginEnd = dp(8)
                    topMargin = dp(1)
                    bottomMargin = dp(1)
                }
            }
            val icon = ImageView(this@MainActivity).apply {
                scaleType = ImageView.ScaleType.FIT_CENTER
                layoutParams = LinearLayout.LayoutParams(dp(20), dp(20))
            }
            val title = TextView(this@MainActivity).apply {
                textSize = 12f
                typeface = Typeface.DEFAULT_BOLD
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                layoutParams = LinearLayout.LayoutParams(
                    0,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    1f
                ).apply { marginStart = dp(8) }
            }
            row.addView(icon)
            row.addView(title)
            return VH(row, icon, title)
        }

        override fun onBindViewHolder(holder: VH, position: Int) {
            val app = items[position]
            holder.icon.setImageDrawable(app.icon)
            holder.title.text = app.label

            val normalFill = if (isNightTheme) 0xE6F8FAFC.toInt() else 0xF5FFFFFF.toInt()
            val normalStroke = if (isNightTheme) 0xCCFFFFFF.toInt() else 0xFFCBD5E1.toInt()
            val normalText = 0xFF0F172A.toInt()
            val moodColor = brandMoodColorFor(app.packageName)

            holder.title.setTextColor(normalText)
            holder.row.background = makeCardBg(normalFill, normalStroke, 8, 1)
            holder.row.scaleX = 1.0f
            holder.row.scaleY = 1.0f

            holder.row.setOnFocusChangeListener { v, hasFocus ->
                if (hasFocus) {
                    v.background = makeCardBg(Color.WHITE, moodColor, 8, 2)
                    holder.title.setTextColor(Color.BLACK)
                    transitionAmbientGlow(moodColor)
                } else {
                    v.background = makeCardBg(normalFill, normalStroke, 8, 1)
                    holder.title.setTextColor(normalText)
                }
                animateCardAndIcon(v, holder.icon, hasFocus)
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

        inner class VH(val card: LinearLayout, val icon: ImageView, val label: TextView) :
            RecyclerView.ViewHolder(card)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val cardH = dp(currentGridCardHeightDp())
            val iconPx = dp(currentGridIconSizeDp())

            val card = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                isFocusable = true
                isFocusableInTouchMode = false
                setPadding(dp(6), dp(6), dp(6), dp(5))
                layoutParams = RecyclerView.LayoutParams(
                    RecyclerView.LayoutParams.MATCH_PARENT,
                    cardH
                ).apply {
                    setMargins(dp(4), dp(4), dp(4), dp(4))
                }
            }
            val icon = ImageView(this@MainActivity).apply {
                scaleType = ImageView.ScaleType.FIT_CENTER
                layoutParams = LinearLayout.LayoutParams(iconPx, iconPx)
            }
            val label = TextView(this@MainActivity).apply {
                textSize = if (iconSizePreset == 2) 11f else 9.5f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setTextColor(Color.WHITE)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(3) }
            }
            card.addView(icon)
            card.addView(label)
            return VH(card, icon, label)
        }

        override fun onBindViewHolder(holder: VH, position: Int) {
            val app = items[position]
            holder.icon.setImageDrawable(app.icon)
            holder.label.text = app.label

            val (topCol, botCol, borderCol) = appCardPaletteFor(app.packageName)
            holder.card.background = makeGradientCardBg(
                intArrayOf(topCol, botCol),
                (borderCol and 0x00FFFFFF) or 0x88000000.toInt(),
                9,
                1
            )
            holder.label.setTextColor(Color.WHITE)
            holder.card.scaleX = 1.0f
            holder.card.scaleY = 1.0f

            holder.card.setOnFocusChangeListener { v, hasFocus ->
                if (hasFocus) {
                    v.background = makeCardBg(Color.WHITE, borderCol, 9, 2)
                    holder.label.setTextColor(Color.BLACK)
                    transitionAmbientGlow(borderCol)
                } else {
                    v.background = makeGradientCardBg(
                        intArrayOf(topCol, botCol),
                        (borderCol and 0x00FFFFFF) or 0x88000000.toInt(),
                        9,
                        1
                    )
                    holder.label.setTextColor(Color.WHITE)
                }
                animateCardAndIcon(v, holder.icon, hasFocus)
            }
            holder.card.setOnClickListener { repo.launchApp(app.packageName) }
            holder.card.setOnLongClickListener {
                showAppOptionsDialog(app)
                true
            }
        }

        override fun getItemCount(): Int = items.size
    }

    private class StudioBackdropView(context: Context) : View(context) {
        var glowColor: Int = 0xFFF43F5E.toInt()
        var glowCenterColor: Int = 0x48F43F5E
        var isDark: Boolean = true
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

            val activeBmp = sceneWallpaper
            if (activeBmp != null) {
                val scrim = if (isDark) 0x9E050D14.toInt() else 0x8EF8FAFC.toInt()
                drawCoverBitmap(canvas, activeBmp, w, h, scrim)
            }

            paint.style = Paint.Style.FILL
            paint.shader = RadialGradient(
                w * 0.14f, h * 0.18f, w * 0.50f,
                intArrayOf(glowCenterColor, 0x00000000),
                null, Shader.TileMode.CLAMP
            )
            canvas.drawCircle(w * 0.14f, h * 0.18f, w * 0.50f, paint)

            paint.shader = RadialGradient(
                w * 0.86f, h * 0.85f, w * 0.40f,
                intArrayOf((glowColor and 0x00FFFFFF) or 0x20000000, 0x00000000),
                null, Shader.TileMode.CLAMP
            )
            canvas.drawCircle(w * 0.86f, h * 0.85f, w * 0.40f, paint)
            paint.shader = null
        }
    }
}
