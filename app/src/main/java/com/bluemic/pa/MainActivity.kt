package com.bluemic.pa

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView

class MainActivity : Activity() {

    private enum class Tab { HOME, DEVICES, EFFECTS, SETTINGS, DIAGNOSTICS }

    companion object {
        // In-memory UI preferences (zero disk files; preserves T13 run-as inventory)
        private var uiLightTheme = false
        private var uiMode = "LIVE" // "LIVE" or "PTT"
        private var uiPreset = UiPreset.PA_SAFE
        private var uiTab = Tab.HOME
    }

    private val handler = Handler(Looper.getMainLooper())
    private lateinit var palette: UiPalette

    private var held = false
    private var heldToken = 0L
    private var pttToggleToken = 0L
    private var lastDeviceSignature = ""

    // Root chrome views
    private lateinit var rootContainer: LinearLayout
    private lateinit var screenScroll: ScrollView
    private lateinit var screenHost: FrameLayout
    private lateinit var stopBar: LinearLayout
    private lateinit var stopButton: Button
    private lateinit var navBar: LinearLayout
    private val navTabs = mutableMapOf<Tab, LinearLayout>()

    // Dynamic bindings for current screen (updated in-place every 100 ms; never rebuilds UI or resets sliders)
    private var homeDeviceTitle: TextView? = null
    private var homeDeviceSub: TextView? = null
    private var homeModeLiveBtn: Button? = null
    private var homeModePttBtn: Button? = null
    private var homeMicButton: FrameLayout? = null
    private var homeMicIcon: ImageView? = null
    private var homeStatusIcon: ImageView? = null
    private var homeStatusText: TextView? = null
    private var homeTimerText: TextView? = null
    private var homeHintText: TextView? = null
    private var homePttAccessibleBtn: Button? = null
    private var homeWarnBanner: LinearLayout? = null
    private var homeWarnText: TextView? = null
    private var homeLevelText: TextView? = null
    private var homeVuMeter: VuMeterView? = null
    private var homeGainVal: TextView? = null
    private var homeVolumeVal: TextView? = null
    private var homeDspButtons = mutableMapOf<String, Button>()

    private var devicesListContainer: LinearLayout? = null
    private var devicesMicSub: TextView? = null

    private var effectsPresetBtns = mutableMapOf<UiPreset, Button>()
    private var effectsAecSwitch: Switch? = null
    private var effectsDelayAutoBtn: Button? = null
    private var effectsDelayManualBtn: Button? = null
    private var effectsDelayLabel: TextView? = null
    private var effectsDelayBar: SeekBar? = null

    private var settingsResetBtn: Button? = null

    private var diagSessionText: TextView? = null
    private var diagStatusText: TextView? = null
    private var diagRouteText: TextView? = null
    private var diagLevelText: TextView? = null
    private var diagAecText: TextView? = null
    private var diagDspText: TextView? = null

    private val refresh = object : Runnable {
        override fun run() {
            updateLiveBindings()
            handler.postDelayed(this, 100)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null) {
            uiLightTheme = savedInstanceState.getBoolean("light", uiLightTheme)
            uiMode = savedInstanceState.getString("mode", uiMode)
            uiPreset = runCatching { UiPreset.valueOf(savedInstanceState.getString("preset", uiPreset.name)) }.getOrDefault(UiPreset.PA_SAFE)
            uiTab = runCatching { Tab.valueOf(savedInstanceState.getString("tab", uiTab.name)) }.getOrDefault(Tab.HOME)
        }
        palette = if (uiLightTheme) UiTheme.LIGHT else UiTheme.DARK
        buildRootChrome()
        renderScreen(uiTab)
        updateLiveBindings()

        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 2)
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean("light", uiLightTheme)
        outState.putString("mode", uiMode)
        outState.putString("preset", uiPreset.name)
        outState.putString("tab", uiTab.name)
    }

    override fun onStart() {
        super.onStart()
        handler.post(refresh)
    }

    override fun onPause() {
        releasePttIfActive()
        super.onPause()
    }

    override fun onStop() {
        releasePttIfActive()
        handler.removeCallbacks(refresh)
        super.onStop()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus) releasePttIfActive()
    }

    private fun releasePttIfActive() {
        if (held && heldToken != 0L) {
            MicService.cancel(heldToken)
        }
        held = false
        heldToken = 0L
        if (pttToggleToken != 0L) {
            MicService.cancel(pttToggleToken)
            pttToggleToken = 0L
        }
    }

    private fun dp(n: Int) = UiTheme.dp(this, n)

    private fun tintedIcon(resId: Int, color: Int, sizeDp: Int = 22): Drawable? =
        getDrawable(resId)?.mutate()?.apply {
            setTint(color)
            val px = dp(sizeDp)
            setBounds(0, 0, px, px)
        }

    private fun iconView(resId: Int, color: Int, sizeDp: Int = 22): ImageView =
        ImageView(this).apply {
            setImageDrawable(tintedIcon(resId, color, sizeDp))
            layoutParams = LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp))
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }

    private fun buildRootChrome() {
        palette = if (uiLightTheme) UiTheme.LIGHT else UiTheme.DARK
        @Suppress("DEPRECATION")
        run {
            window.statusBarColor = palette.bg
            window.navigationBarColor = palette.bg
        }
        val lightMask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
        window.insetsController?.setSystemBarsAppearance(if (uiLightTheme) lightMask else 0, lightMask)

        rootContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(palette.bg)
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        val inner = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.MATCH_PARENT
            )
            setPadding(dp(16), dp(12), dp(16), dp(12))
        }

        // Top Header
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(12))
        }
        val badge = FrameLayout(this).apply {
            background = UiTheme.buttonDrawable(this@MainActivity, palette.primary, radiusDp = 18)
            layoutParams = LinearLayout.LayoutParams(dp(40), dp(40)).apply { marginEnd = dp(10) }
            addView(iconView(R.drawable.ic_mic, palette.onAccent, 22).apply {
                layoutParams = FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER)
            })
        }
        header.addView(badge)

        val titleCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        titleCol.addView(TextView(this).apply {
            text = "BlueMic"
            textSize = 24f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(palette.text)
        })
        titleCol.addView(TextView(this).apply {
            text = "ระบบประกาศเสียง · Offline"
            textSize = 12f
            setTextColor(palette.secondary)
        })
        header.addView(titleCol)

        val gearBtn = ImageButton(this).apply {
            setImageDrawable(tintedIcon(R.drawable.ic_settings, palette.text, 22))
            background = UiTheme.buttonDrawable(this@MainActivity, palette.surface, palette.border, 12)
            contentDescription = "ตั้งค่า"
            layoutParams = LinearLayout.LayoutParams(dp(48), dp(48))
            setOnClickListener { navigateTo(Tab.SETTINGS) }
        }
        header.addView(gearBtn)
        inner.addView(header)

        // Scrollable Screen Content
        screenHost = FrameLayout(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
            )
        }
        screenScroll = ScrollView(this).apply {
            isFillViewport = true
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
            addView(screenHost)
        }
        inner.addView(screenScroll)

        // Persistent Emergency Stop Bar (visible & enabled whenever busy)
        stopBar = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(8), 0, dp(4))
            visibility = View.GONE
        }
        stopButton = Button(this).apply {
            text = "หยุดไมค์ทันที"
            textSize = 16f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(palette.onAccent)
            isAllCaps = false
            minHeight = dp(48)
            background = UiTheme.buttonDrawable(this@MainActivity, palette.stop, radiusDp = 14)
            setCompoundDrawables(tintedIcon(R.drawable.ic_stop, palette.onAccent, 20), null, null, null)
            compoundDrawablePadding = dp(8)
            gravity = Gravity.CENTER
            setOnClickListener { stopAll() }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        stopBar.addView(stopButton)
        inner.addView(stopBar)

        // Persistent 4-tab Bottom Navigation Bar
        navBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            background = UiTheme.cardDrawable(this@MainActivity, palette, 16)
            setPadding(dp(6), dp(6), dp(6), dp(6))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(8) }
        }
        navTabs.clear()
        listOf(
            Triple(Tab.HOME, R.drawable.ic_mic, "ประกาศ"),
            Triple(Tab.DEVICES, R.drawable.ic_bluetooth, "อุปกรณ์"),
            Triple(Tab.EFFECTS, R.drawable.ic_sliders, "ปรับเสียง"),
            Triple(Tab.SETTINGS, R.drawable.ic_settings, "ตั้งค่า")
        ).forEach { (tab, iconRes, labelText) ->
            val item = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                minimumHeight = dp(48)
                setPadding(dp(4), dp(6), dp(4), dp(6))
                isClickable = true
                isFocusable = true
                contentDescription = labelText
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                setOnClickListener { navigateTo(tab) }
            }
            val iv = iconView(iconRes, palette.secondary, 20).apply { tag = iconRes }
            val tv = TextView(this).apply {
                text = labelText
                textSize = 12f
                gravity = Gravity.CENTER
                setPadding(0, dp(3), 0, 0)
            }
            item.addView(iv)
            item.addView(tv)
            navTabs[tab] = item
            navBar.addView(item)
        }
        inner.addView(navBar)
        rootContainer.addView(inner)

        rootContainer.setOnApplyWindowInsetsListener { v, insets ->
            val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        setContentView(rootContainer)
        rootContainer.requestApplyInsets()
    }

    private fun navigateTo(tab: Tab) {
        if (uiTab != tab) {
            releasePttIfActive()
            uiTab = tab
            renderScreen(tab)
            updateLiveBindings()
        }
    }

    private fun clearScreenBindings() {
        homeDeviceTitle = null; homeDeviceSub = null
        homeModeLiveBtn = null; homeModePttBtn = null
        homeMicButton = null; homeMicIcon = null
        homeStatusIcon = null; homeStatusText = null
        homeTimerText = null; homeHintText = null
        homePttAccessibleBtn = null
        homeWarnBanner = null; homeWarnText = null
        homeLevelText = null; homeVuMeter = null
        homeGainVal = null; homeVolumeVal = null
        homeDspButtons.clear()

        devicesListContainer = null; devicesMicSub = null; lastDeviceSignature = ""

        effectsPresetBtns.clear()
        effectsAecSwitch = null
        effectsDelayAutoBtn = null; effectsDelayManualBtn = null
        effectsDelayLabel = null; effectsDelayBar = null

        settingsResetBtn = null

        diagSessionText = null; diagStatusText = null; diagRouteText = null
        diagLevelText = null; diagAecText = null; diagDspText = null
    }

    private fun renderScreen(tab: Tab) {
        clearScreenBindings()
        screenHost.removeAllViews()
        val content = when (tab) {
            Tab.HOME -> buildHomeScreen()
            Tab.DEVICES -> buildDevicesScreen()
            Tab.EFFECTS -> buildEffectsScreen()
            Tab.SETTINGS -> buildSettingsScreen()
            Tab.DIAGNOSTICS -> buildDiagnosticsScreen()
        }
        screenHost.addView(content)
        screenScroll.scrollTo(0, 0)
        styleNavBar()
    }

    private fun styleNavBar() {
        val activeNav = if (uiTab == Tab.DIAGNOSTICS) Tab.SETTINGS else uiTab
        navTabs.forEach { (tab, item) ->
            val selected = tab == activeNav
            item.background = if (selected) UiTheme.buttonDrawable(this, palette.primary, radiusDp = 12) else null
            val fg = if (selected) palette.onAccent else palette.secondary
            val iv = item.getChildAt(0) as ImageView
            val tv = item.getChildAt(1) as TextView
            iv.setImageDrawable(tintedIcon(iv.tag as Int, fg, 20))
            tv.setTextColor(fg)
            tv.setTypeface(null, if (selected) Typeface.BOLD else Typeface.NORMAL)
        }
    }

    private fun card(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = UiTheme.cardDrawable(this@MainActivity, palette, 18)
        setPadding(dp(16), dp(14), dp(16), dp(14))
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(12) }
    }

    private fun sectionTitle(text: String): TextView = TextView(this).apply {
        this.text = text
        textSize = 18f
        setTypeface(typeface, Typeface.BOLD)
        setTextColor(palette.text)
        setPadding(0, 0, 0, dp(10))
    }

    private fun makeSliderCard(
        title: String,
        iconRes: Int,
        max: Int,
        initialProgress: Int,
        onChanged: (Int) -> Unit,
        onValueView: (TextView) -> Unit
    ): LinearLayout {
        val c = card()
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(6))
        }
        row.addView(iconView(iconRes, palette.primaryLight, 20).apply {
            layoutParams = LinearLayout.LayoutParams(dp(20), dp(20)).apply { marginEnd = dp(8) }
        })
        val label = TextView(this).apply {
            text = title
            textSize = 16f
            setTextColor(palette.text)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val valueTv = TextView(this).apply {
            text = "$initialProgress%"
            textSize = 16f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(palette.text)
        }
        onValueView(valueTv)
        row.addView(label)
        row.addView(valueTv)
        c.addView(row)

        val seek = SeekBar(this).apply {
            id = View.generateViewId()
            this.max = max
            progress = initialProgress.coerceIn(0, max)
            minimumHeight = dp(48)
            contentDescription = "$title $progress%"
            progressTintList = ColorStateList.valueOf(palette.primary)
            thumbTintList = ColorStateList.valueOf(palette.primaryLight)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                    if (fromUser) {
                        valueTv.text = "$p%"
                        contentDescription = "$title $p%"
                        onChanged(p)
                    }
                }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
        }
        label.labelFor = seek.id
        c.addView(seek)
        return c
    }

    // ==================== SCREEN 1: HOME ====================
    private fun buildHomeScreen(): View {
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        // 1. Device summary card (clickable -> Devices)
        val devCard = card().apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(56)
            isClickable = true
            isFocusable = true
            setOnClickListener { navigateTo(Tab.DEVICES) }
        }
        devCard.addView(iconView(R.drawable.ic_bluetooth, palette.primaryLight, 24).apply {
            layoutParams = LinearLayout.LayoutParams(dp(24), dp(24)).apply { marginEnd = dp(12) }
        })
        val devCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        homeDeviceTitle = TextView(this).apply {
            text = "กำลังตรวจสอบอุปกรณ์..."
            textSize = 16f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(palette.text)
        }
        homeDeviceSub = TextView(this).apply {
            text = ""
            textSize = 13f
            setTextColor(palette.secondary)
        }
        devCol.addView(homeDeviceTitle)
        devCol.addView(homeDeviceSub)
        devCard.addView(devCol)
        devCard.addView(iconView(R.drawable.ic_chevron_right, palette.secondary, 22))
        col.addView(devCard)

        // 2. Main Broadcast Card
        val hero = card().apply { gravity = Gravity.CENTER_HORIZONTAL }

        // Mode segmented selector (LIVE / PTT)
        val modeRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(14) }
        }
        homeModeLiveBtn = Button(this).apply {
            text = "ประกาศสด"
            textSize = 15f
            isAllCaps = false
            minHeight = dp(48)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) }
            setOnClickListener { if (!MicService.busy()) { uiMode = "LIVE"; updateLiveBindings() } }
        }
        homeModePttBtn = Button(this).apply {
            text = "กดเพื่อพูด"
            textSize = 15f
            isAllCaps = false
            minHeight = dp(48)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(6) }
            setOnClickListener { if (!MicService.busy()) { uiMode = "PTT"; updateLiveBindings() } }
        }
        modeRow.addView(homeModeLiveBtn)
        modeRow.addView(homeModePttBtn)
        hero.addView(modeRow)

        // Circular 156dp Mic Button (176dp outer container for halo)
        val micContainerSize = dp(176)
        homeMicIcon = iconView(R.drawable.ic_mic, palette.onAccent, 64).apply {
            layoutParams = FrameLayout.LayoutParams(dp(64), dp(64), Gravity.CENTER)
        }
        homeMicButton = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(micContainerSize, micContainerSize).apply {
                topMargin = dp(8)
                bottomMargin = dp(12)
            }
            isClickable = true
            isFocusable = true
            addView(homeMicIcon)
            setOnClickListener {
                // Physical PTT uses OnTouchListener below; click handles LIVE mode (and TalkBack activation)
                if (uiMode == "LIVE") {
                    if (MicService.busy()) stopAll() else startMic("LIVE")
                } else {
                    toggleAccessiblePtt()
                }
            }
            setOnTouchListener { _, event ->
                if (uiMode != "PTT") return@setOnTouchListener false
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        parent?.requestDisallowInterceptTouchEvent(true)
                        if (!MicService.busy()) {
                            val tok = startMic("PTT")
                            if (tok != 0L) {
                                heldToken = tok
                                held = true
                            }
                        }
                        true
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        parent?.requestDisallowInterceptTouchEvent(false)
                        if (held && heldToken != 0L) {
                            MicService.cancel(heldToken)
                        }
                        held = false
                        heldToken = 0L
                        true
                    }
                    else -> true
                }
            }
        }
        hero.addView(homeMicButton)

        // Status row (icon + non-color text)
        val statusRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(4))
        }
        homeStatusIcon = iconView(R.drawable.ic_check_circle, palette.secondary, 20).apply {
            layoutParams = LinearLayout.LayoutParams(dp(20), dp(20)).apply { marginEnd = dp(6) }
        }
        homeStatusText = TextView(this).apply {
            text = "พร้อมประกาศ"
            textSize = 18f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(palette.text)
        }
        statusRow.addView(homeStatusIcon)
        statusRow.addView(homeStatusText)
        hero.addView(statusRow)

        homeTimerText = TextView(this).apply {
            text = ""
            textSize = 15f
            setTypeface(Typeface.MONOSPACE, Typeface.BOLD)
            setTextColor(palette.active)
            visibility = View.GONE
            setPadding(0, 0, 0, dp(4))
        }
        hero.addView(homeTimerText)

        homeHintText = TextView(this).apply {
            text = "แตะปุ่มไมค์เพื่อเริ่มหรือหยุด"
            textSize = 13f
            setTextColor(palette.secondary)
            gravity = Gravity.CENTER
        }
        hero.addView(homeHintText)

        // Explicit accessible toggle button for PTT (visible only when PTT mode selected)
        homePttAccessibleBtn = Button(this).apply {
            text = "แตะเพื่อสลับพูด (TalkBack PTT)"
            textSize = 14f
            isAllCaps = false
            minHeight = dp(48)
            setTextColor(palette.text)
            background = UiTheme.buttonDrawable(this@MainActivity, palette.surfaceAlt, palette.border, 12)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(10) }
            visibility = View.GONE
            setOnClickListener { toggleAccessiblePtt() }
        }
        hero.addView(homePttAccessibleBtn)

        // Real-time Protection / Clipping Warning Banner (shown ONLY when active signal occurs)
        homeWarnBanner = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = UiTheme.buttonDrawable(this@MainActivity, palette.surfaceAlt, palette.warning, 10)
            setPadding(dp(10), dp(8), dp(10), dp(8))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(10) }
            visibility = View.GONE
        }
        homeWarnBanner!!.addView(iconView(R.drawable.ic_warning, palette.warning, 18).apply {
            layoutParams = LinearLayout.LayoutParams(dp(18), dp(18)).apply { marginEnd = dp(8) }
        })
        homeWarnText = TextView(this).apply {
            textSize = 13f
            setTextColor(palette.warning)
        }
        homeWarnBanner!!.addView(homeWarnText)
        hero.addView(homeWarnBanner)

        // Real Input Level Meter
        val meterHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(16); bottomMargin = dp(6) }
        }
        meterHeader.addView(iconView(R.drawable.ic_waves, palette.secondary, 16).apply {
            layoutParams = LinearLayout.LayoutParams(dp(16), dp(16)).apply { marginEnd = dp(6) }
        })
        meterHeader.addView(TextView(this).apply {
            text = "INPUT LEVEL (0–100%)"
            textSize = 12f
            setTextColor(palette.secondary)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        homeLevelText = TextView(this).apply {
            text = "—"
            textSize = 12f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(palette.secondary)
        }
        meterHeader.addView(homeLevelText)
        hero.addView(meterHeader)

        homeVuMeter = VuMeterView(this).apply {
            applyPalette(palette)
            contentDescription = "ระดับสัญญาณเสียงเข้า"
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(16)
            )
        }
        hero.addView(homeVuMeter)
        col.addView(hero)

        // 3. Gain & Output Sliders (live adjustable)
        col.addView(
            makeSliderCard(
                title = "ความไวไมค์ (Gain)",
                iconRes = R.drawable.ic_mic,
                max = 200,
                initialProgress = (MicService.gain * 100).toInt(),
                onChanged = { p -> MicService.gain = p / 100f; uiPreset = UiPreset.CUSTOM },
                onValueView = { homeGainVal = it }
            )
        )
        col.addView(
            makeSliderCard(
                title = "ระดับเสียงออก (Output)",
                iconRes = R.drawable.ic_volume,
                max = 100,
                initialProgress = (MicService.volume * 100).toInt(),
                onChanged = { p -> MicService.volume = p / 100f; uiPreset = UiPreset.CUSTOM },
                onValueView = { homeVolumeVal = it }
            )
        )

        // 4. Four DSP Shortcuts Card (2x2 grid)
        val dspCard = card()
        dspCard.addView(sectionTitle("ระบบปรับเสียง (ทดลอง)"))
        val rows = listOf(
            listOf(Triple("echo", "ลดเสียงซ้ำ", R.drawable.ic_waves), Triple("protect", "กันเสียงหอน", R.drawable.ic_shield)),
            listOf(Triple("gate", "Noise Gate", R.drawable.ic_volume), Triple("aec", "Native AEC", R.drawable.ic_mic))
        )
        rows.forEachIndexed { rIdx, pair ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { if (rIdx == 0) bottomMargin = dp(8) }
            }
            pair.forEachIndexed { cIdx, (key, title, iconRes) ->
                val btn = Button(this).apply {
                    textSize = 14f
                    isAllCaps = false
                    minHeight = dp(52)
                    tag = Pair(title, iconRes)
                    gravity = Gravity.CENTER_VERTICAL or Gravity.START
                    setPadding(dp(12), dp(8), dp(12), dp(8))
                    compoundDrawablePadding = dp(8)
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                        if (cIdx == 0) marginEnd = dp(4) else marginStart = dp(4)
                    }
                    setOnClickListener { toggleDspFlag(key) }
                }
                homeDspButtons[key] = btn
                row.addView(btn)
            }
            dspCard.addView(row)
        }
        dspCard.addView(TextView(this).apply {
            text = "เริ่มจากเสียงเบา วางลำโพงห่างและหันออกจากไมค์ เพื่อป้องกันเสียงหอน"
            textSize = 12f
            setTextColor(palette.secondary)
            setPadding(0, dp(10), 0, 0)
        })
        col.addView(dspCard)

        return col
    }

    // ==================== SCREEN 2: DEVICES ====================
    private fun buildDevicesScreen(): View {
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        col.addView(sectionTitle("อุปกรณ์เสียง"))

        val outCard = card()
        outCard.addView(TextView(this).apply {
            text = "ลำโพง Bluetooth A2DP (จริงจากระบบ)"
            textSize = 15f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(palette.text)
            setPadding(0, 0, 0, dp(8))
        })
        devicesListContainer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        outCard.addView(devicesListContainer)
        outCard.addView(Button(this).apply {
            text = "เปิดตั้งค่า Bluetooth ของ Android"
            textSize = 15f
            isAllCaps = false
            minHeight = dp(48)
            setTextColor(palette.onAccent)
            background = UiTheme.buttonDrawable(this@MainActivity, palette.primary, radiusDp = 12)
            setCompoundDrawables(tintedIcon(R.drawable.ic_bluetooth, palette.onAccent, 20), null, null, null)
            compoundDrawablePadding = dp(8)
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(10) }
            setOnClickListener { startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) }
        })
        col.addView(outCard)

        val micCard = card().apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        micCard.addView(iconView(R.drawable.ic_mic, palette.primaryLight, 24).apply {
            layoutParams = LinearLayout.LayoutParams(dp(24), dp(24)).apply { marginEnd = dp(12) }
        })
        val micCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        micCol.addView(TextView(this).apply {
            text = "ไมโครโฟนในตัวเครื่อง"
            textSize = 16f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(palette.text)
        })
        devicesMicSub = TextView(this).apply {
            text = "TYPE_BUILTIN_MIC"
            textSize = 13f
            setTextColor(palette.secondary)
        }
        micCol.addView(devicesMicSub)
        micCard.addView(micCol)
        col.addView(micCard)

        val note = card()
        note.addView(TextView(this).apply {
            text = "หมายเหตุ: แอปแสดงเฉพาะอุปกรณ์เสียงจริงจาก Android AudioManager และเปิดหน้าตั้งค่า Bluetooth ของระบบ ไม่สแกน จับคู่ หรือจำลองค่าแบตเตอรี่/คุณภาพสัญญาณ"
            textSize = 13f
            setTextColor(palette.secondary)
        })
        col.addView(note)
        return col
    }

    // ==================== SCREEN 3: EFFECTS ====================
    private fun buildEffectsScreen(): View {
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        col.addView(sectionTitle("ปรับแต่งเสียง"))

        // Presets Card (idle-only)
        val presetCard = card()
        presetCard.addView(TextView(this).apply {
            text = "โหมดเสียงอัตโนมัติ (Preset · เลือกได้ขณะหยุดไมค์)"
            textSize = 15f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(palette.text)
            setPadding(0, 0, 0, dp(10))
        })
        val presetRows = listOf(
            listOf(UiPreset.PA_SAFE, UiPreset.INDOOR),
            listOf(UiPreset.OUTDOOR, UiPreset.CUSTOM)
        )
        presetRows.forEachIndexed { rIdx, pair ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { if (rIdx == 0) bottomMargin = dp(8) }
            }
            pair.forEachIndexed { cIdx, preset ->
                val btn = Button(this).apply {
                    text = preset.label
                    textSize = 14f
                    isAllCaps = false
                    minHeight = dp(48)
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                        if (cIdx == 0) marginEnd = dp(4) else marginStart = dp(4)
                    }
                    setOnClickListener { applyPreset(preset) }
                }
                effectsPresetBtns[preset] = btn
                row.addView(btn)
            }
            presetCard.addView(row)
        }
        col.addView(presetCard)

        // Experimental DSP switches
        val dspCard = card()
        dspCard.addView(TextView(this).apply {
            text = "ระบบประมวลผลเสียง (Experimental)"
            textSize = 15f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(palette.text)
            setPadding(0, 0, 0, dp(6))
        })
        fun addSwitchRow(title: String, desc: String, iconRes: Int, initial: Boolean, onChange: (Boolean) -> Unit): Switch {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                minimumHeight = dp(56)
                setPadding(0, dp(8), 0, dp(8))
            }
            row.addView(iconView(iconRes, palette.primaryLight, 20).apply {
                layoutParams = LinearLayout.LayoutParams(dp(20), dp(20)).apply { marginEnd = dp(10) }
            })
            val textCol = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            textCol.addView(TextView(this).apply {
                text = title
                textSize = 15f
                setTypeface(typeface, Typeface.BOLD)
                setTextColor(palette.text)
            })
            textCol.addView(TextView(this).apply {
                text = desc
                textSize = 12f
                setTextColor(palette.secondary)
            })
            row.addView(textCol)
            val sw = Switch(this).apply {
                isChecked = initial
                minHeight = dp(48)
                minWidth = dp(48)
                contentDescription = title
                setOnCheckedChangeListener { _, checked ->
                    onChange(checked)
                    uiPreset = UiPreset.CUSTOM
                    updateLiveBindings()
                }
            }
            row.addView(sw)
            dspCard.addView(row)
            return sw
        }
        addSwitchRow("ลดเสียงซ้ำ (Echo Suppression)", "Experimental envelope ducking · ทดลอง", R.drawable.ic_waves, MicService.echoSuppress) { MicService.echoSuppress = it }
        addSwitchRow("ป้องกันเสียงหอน (Feedback Protection)", "ลด Gain และหยุดไมค์เมื่อพบ loop · ทดลอง", R.drawable.ic_shield, MicService.feedbackProtect) { MicService.feedbackProtect = it }
        addSwitchRow("ตัดเสียงรบกวนช่วงเงียบ (Noise Gate)", "ลดเสียงพื้นหลังช่วงเงียบ · ทดลอง", R.drawable.ic_volume, MicService.noiseGate) { MicService.noiseGate = it }
        effectsAecSwitch = addSwitchRow("Native AEC", "เปิดใช้เมื่อเริ่ม Session ใหม่เท่านั้น · ทดลอง", R.drawable.ic_mic, MicService.nativeAec) { MicService.nativeAec = it }
        col.addView(dspCard)

        // Echo Delay Card
        val delayCard = card()
        delayCard.addView(TextView(this).apply {
            text = "ชดเชยความหน่วง Echo (50–1000 ms)"
            textSize = 15f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(palette.text)
            setPadding(0, 0, 0, dp(10))
        })
        val delayBtnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) }
        }
        effectsDelayAutoBtn = Button(this).apply {
            text = "อัตโนมัติ"
            textSize = 14f
            isAllCaps = false
            minHeight = dp(48)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(4) }
            setOnClickListener {
                MicService.manualDelay = 0
                uiPreset = UiPreset.CUSTOM
                syncDelayControls()
            }
        }
        effectsDelayManualBtn = Button(this).apply {
            text = "กำหนดเอง"
            textSize = 14f
            isAllCaps = false
            minHeight = dp(48)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(4) }
            setOnClickListener {
                if (MicService.manualDelay == 0) MicService.manualDelay = 250
                uiPreset = UiPreset.CUSTOM
                syncDelayControls()
            }
        }
        delayBtnRow.addView(effectsDelayAutoBtn)
        delayBtnRow.addView(effectsDelayManualBtn)
        delayCard.addView(delayBtnRow)

        effectsDelayLabel = TextView(this).apply {
            textSize = 14f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(palette.text)
            setPadding(0, dp(2), 0, dp(4))
        }
        delayCard.addView(effectsDelayLabel)

        effectsDelayBar = SeekBar(this).apply {
            id = View.generateViewId()
            max = 95 // 50..1000 step 10 => 95 steps
            minimumHeight = dp(48)
            progressTintList = ColorStateList.valueOf(palette.primary)
            thumbTintList = ColorStateList.valueOf(palette.primaryLight)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                    if (fromUser && MicService.manualDelay > 0) {
                        MicService.manualDelay = 50 + p * 10
                        uiPreset = UiPreset.CUSTOM
                        effectsDelayLabel?.text = "กำหนดเอง: ${MicService.manualDelay} ms"
                        contentDescription = "Echo delay ${MicService.manualDelay} ms"
                    }
                }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
        }
        effectsDelayLabel!!.labelFor = effectsDelayBar!!.id
        delayCard.addView(effectsDelayBar)
        syncDelayControls()
        col.addView(delayCard)

        // Gain & Output Sliders (live adjustable)
        col.addView(
            makeSliderCard(
                title = "ความไวไมค์ (Gain)",
                iconRes = R.drawable.ic_mic,
                max = 200,
                initialProgress = (MicService.gain * 100).toInt(),
                onChanged = { p -> MicService.gain = p / 100f; uiPreset = UiPreset.CUSTOM },
                onValueView = {}
            )
        )
        col.addView(
            makeSliderCard(
                title = "ระดับเสียงออก (Output)",
                iconRes = R.drawable.ic_volume,
                max = 100,
                initialProgress = (MicService.volume * 100).toInt(),
                onChanged = { p -> MicService.volume = p / 100f; uiPreset = UiPreset.CUSTOM },
                onValueView = {}
            )
        )
        return col
    }

    private fun syncDelayControls() {
        val manual = MicService.manualDelay > 0
        effectsDelayAutoBtn?.apply {
            background = UiTheme.buttonDrawable(this@MainActivity, if (!manual) palette.primary else palette.surfaceAlt, palette.border, 12)
            setTextColor(if (!manual) palette.onAccent else palette.text)
        }
        effectsDelayManualBtn?.apply {
            background = UiTheme.buttonDrawable(this@MainActivity, if (manual) palette.primary else palette.surfaceAlt, palette.border, 12)
            setTextColor(if (manual) palette.onAccent else palette.text)
        }
        val txt = if (manual) "กำหนดเอง: ${MicService.manualDelay} ms" else "อัตโนมัติ (50–1000 ms)"
        effectsDelayLabel?.text = txt
        effectsDelayBar?.apply {
            isEnabled = manual
            val targetProgress = if (manual) ((MicService.manualDelay - 50) / 10).coerceIn(0, 95) else 20
            if (progress != targetProgress) progress = targetProgress
            contentDescription = txt
        }
    }

    // ==================== SCREEN 4: SETTINGS ====================
    private fun buildSettingsScreen(): View {
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        col.addView(sectionTitle("ตั้งค่า"))

        val mainCard = card()
        mainCard.addView(Button(this).apply {
            text = if (uiLightTheme) "ธีมการใช้งาน: สว่าง (แตะเพื่อสลับเป็นมืด)" else "ธีมการใช้งาน: มืด (แตะเพื่อสลับเป็นสว่าง)"
            textSize = 15f
            isAllCaps = false
            minHeight = dp(48)
            setTextColor(palette.text)
            background = UiTheme.buttonDrawable(this@MainActivity, palette.surfaceAlt, palette.border, 12)
            setCompoundDrawables(tintedIcon(R.drawable.ic_settings, palette.primaryLight, 20), null, null, null)
            compoundDrawablePadding = dp(10)
            gravity = Gravity.CENTER_VERTICAL or Gravity.START
            setPadding(dp(12), dp(8), dp(12), dp(8))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(12) }
            setOnClickListener {
                uiLightTheme = !uiLightTheme
                buildRootChrome()
                renderScreen(Tab.SETTINGS)
                updateLiveBindings()
            }
        })

        fun infoRow(title: String, detail: String) {
            mainCard.addView(TextView(this).apply {
                text = title
                textSize = 15f
                setTypeface(typeface, Typeface.BOLD)
                setTextColor(palette.text)
                setPadding(0, dp(6), 0, dp(2))
            })
            mainCard.addView(TextView(this).apply {
                text = detail
                textSize = 13f
                setTextColor(palette.secondary)
                setPadding(0, 0, 0, dp(8))
            })
        }

        infoRow("ภาษา", "ภาษาไทย (ค่าเริ่มต้น)")
        infoRow("ความเป็นส่วนตัว", "ออฟไลน์ 100% · ไม่มีสิทธิ์อินเทอร์เน็ต · ไม่บันทึกไฟล์เสียง")
        infoRow("ข้อมูลแอป", "BlueMic v0.1.4 (Build 5 / R5)")

        mainCard.addView(Button(this).apply {
            text = "สถานะระบบ (Diagnostics)"
            textSize = 15f
            isAllCaps = false
            minHeight = dp(48)
            setTextColor(palette.onAccent)
            background = UiTheme.buttonDrawable(this@MainActivity, palette.primary, radiusDp = 12)
            setCompoundDrawables(tintedIcon(R.drawable.ic_info, palette.onAccent, 20), null, null, null)
            compoundDrawablePadding = dp(8)
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(6) }
            setOnClickListener { navigateTo(Tab.DIAGNOSTICS) }
        })
        col.addView(mainCard)

        settingsResetBtn = Button(this).apply {
            text = "คืนค่ามาตรฐาน (PA Safe · ขณะหยุดไมค์)"
            textSize = 15f
            isAllCaps = false
            minHeight = dp(48)
            setTextColor(palette.text)
            background = UiTheme.buttonDrawable(this@MainActivity, palette.surface, palette.border, 12)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            setOnClickListener { applyPreset(UiPreset.PA_SAFE) }
        }
        col.addView(settingsResetBtn)
        return col
    }

    // ==================== SCREEN 5: DIAGNOSTICS ====================
    private fun buildDiagnosticsScreen(): View {
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        col.addView(sectionTitle("สถานะระบบ (Diagnostics)"))

        val c = card()
        fun diagItem(title: String): TextView {
            c.addView(TextView(this).apply {
                text = title
                textSize = 13f
                setTextColor(palette.secondary)
                setPadding(0, dp(6), 0, dp(2))
            })
            return TextView(this).apply {
                text = "—"
                textSize = 15f
                setTypeface(typeface, Typeface.BOLD)
                setTextColor(palette.text)
                setPadding(0, 0, 0, dp(4))
                c.addView(this)
            }
        }
        diagSessionText = diagItem("Session State / Mode")
        diagStatusText = diagItem("สถานะล่าสุด")
        diagRouteText = diagItem("เส้นทางเสียงจริง (Verified Route)")
        diagLevelText = diagItem("ระดับสัญญาณ (0–100%, ไม่ใช่ calibrated dBFS)")
        diagAecText = diagItem("Native AEC")
        diagDspText = diagItem("Acoustic DSP Telemetry")
        diagItem("ความหน่วงเสียง (Acoustic Latency)").text = "ยังไม่พร้อมใช้งาน (ต้องวัดภายนอกตาม T09)"
        diagItem("ความเป็นส่วนตัว / ออฟไลน์").text = "ไม่มีสิทธิ์ INTERNET · ไม่บันทึก PCM ลงไฟล์"
        col.addView(c)

        col.addView(Button(this).apply {
            text = "กลับไปตั้งค่า"
            textSize = 15f
            isAllCaps = false
            minHeight = dp(48)
            setTextColor(palette.text)
            background = UiTheme.buttonDrawable(this@MainActivity, palette.surface, palette.border, 12)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            setOnClickListener { navigateTo(Tab.SETTINGS) }
        })
        return col
    }

    // ==================== LIVE IN-PLACE BINDING (100ms) ====================
    private fun updateLiveBindings() {
        val snap = MicService.snapshot()
        val am = getSystemService(AudioManager::class.java)
        val a2dp = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            .filter { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP }
        val connected = a2dp.isNotEmpty()
        val busy = snap.busy

        if (!busy) {
            held = false; heldToken = 0L; pttToggleToken = 0L
        }

        // Screen-on policy: active only while service is running
        if (MicService.running) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        // Persistent Emergency Stop bar: visible and enabled whenever busy (even if disconnected or starting)
        stopBar.visibility = if (busy) View.VISIBLE else View.GONE
        stopButton.isEnabled = busy

        // Home bindings
        if (uiTab == Tab.HOME) {
            homeDeviceTitle?.text = when {
                snap.activeOutputName.isNotEmpty() -> snap.activeOutputName
                connected -> a2dp.joinToString { it.productName.toString() }
                else -> "ยังไม่พบลำโพง Bluetooth A2DP"
            }
            homeDeviceSub?.text = when {
                snap.state == MicService.State.ACTIVE_VERIFIED -> "กำลังส่งเสียงผ่าน A2DP · ยืนยันเส้นทางแล้ว"
                snap.state == MicService.State.STARTING -> "กำลังตรวจสอบเส้นทาง A2DP..."
                connected -> "พบอุปกรณ์ A2DP · พร้อมประกาศ"
                else -> "ไม่ได้เชื่อมต่อ · แตะเพื่อเปิดหน้าอุปกรณ์"
            }

            // Mode selector (idle only)
            homeModeLiveBtn?.apply {
                isEnabled = !busy
                val sel = uiMode == "LIVE"
                background = UiTheme.buttonDrawable(this@MainActivity, if (sel) palette.primary else palette.surfaceAlt, palette.border, 12)
                setTextColor(if (sel) palette.onAccent else palette.text)
                alpha = if (isEnabled) 1f else 0.5f
            }
            homeModePttBtn?.apply {
                isEnabled = !busy
                val sel = uiMode == "PTT"
                background = UiTheme.buttonDrawable(this@MainActivity, if (sel) palette.primary else palette.surfaceAlt, palette.border, 12)
                setTextColor(if (sel) palette.onAccent else palette.text)
                alpha = if (isEnabled) 1f else 0.5f
            }

            // Circular Mic Button (never maps STARTING/running alone to ON AIR!)
            homeMicButton?.apply {
                val canInteract = when {
                    snap.state == MicService.State.STOPPING -> false
                    busy -> true
                    else -> connected
                }
                isEnabled = canInteract
                alpha = if (canInteract) 1f else 0.45f
                background = when (snap.state) {
                    MicService.State.ACTIVE_VERIFIED -> UiTheme.micCircleDrawable(
                        this@MainActivity, palette.active, palette.activeFill, Color.parseColor("#3322C55E")
                    )
                    MicService.State.STARTING -> UiTheme.micCircleDrawable(
                        this@MainActivity, palette.warning, palette.primary, Color.parseColor("#33EAB308")
                    )
                    MicService.State.STOPPING -> UiTheme.micCircleDrawable(
                        this@MainActivity, palette.border, palette.surfaceAlt, Color.parseColor("#2230435C")
                    )
                    else -> UiTheme.micCircleDrawable(
                        this@MainActivity, palette.primaryLight, palette.primaryDark, Color.parseColor("#332563EB")
                    )
                }
                contentDescription = when {
                    snap.state == MicService.State.ACTIVE_VERIFIED && uiMode == "LIVE" -> "กำลังประกาศ แตะเพื่อหยุด"
                    snap.state == MicService.State.ACTIVE_VERIFIED && uiMode == "PTT" -> "กำลังประกาศ กดค้างอยู่"
                    snap.state == MicService.State.STARTING -> "กำลังตรวจสอบเส้นทางเสียง"
                    uiMode == "PTT" -> "กดค้างเพื่อพูด"
                    else -> "แตะเพื่อเริ่มประกาศสด"
                }
            }
            val showStopIcon = snap.state == MicService.State.ACTIVE_VERIFIED && uiMode == "LIVE"
            homeMicIcon?.setImageDrawable(tintedIcon(if (showStopIcon) R.drawable.ic_stop else R.drawable.ic_mic, palette.onAccent, 64))

            // Status icon + text + timer
            when (snap.state) {
                MicService.State.ACTIVE_VERIFIED -> {
                    homeStatusIcon?.setImageDrawable(tintedIcon(R.drawable.ic_check_circle, palette.active, 20))
                    homeStatusText?.text = "ON AIR · กำลังประกาศ"
                    homeStatusText?.setTextColor(palette.active)
                    val elapsedSec = ((SystemClock.elapsedRealtime() - snap.activeSinceElapsedMs) / 1000L).coerceAtLeast(0L)
                    homeTimerText?.text = String.format("%02d:%02d", elapsedSec / 60, elapsedSec % 60)
                    homeTimerText?.visibility = View.VISIBLE
                }
                MicService.State.STARTING -> {
                    homeStatusIcon?.setImageDrawable(tintedIcon(R.drawable.ic_info, palette.warning, 20))
                    homeStatusText?.text = snap.status
                    homeStatusText?.setTextColor(palette.warning)
                    homeTimerText?.visibility = View.GONE
                }
                MicService.State.STOPPING -> {
                    homeStatusIcon?.setImageDrawable(tintedIcon(R.drawable.ic_info, palette.secondary, 20))
                    homeStatusText?.text = "กำลังหยุด..."
                    homeStatusText?.setTextColor(palette.secondary)
                    homeTimerText?.visibility = View.GONE
                }
                MicService.State.ERROR -> {
                    homeStatusIcon?.setImageDrawable(tintedIcon(R.drawable.ic_warning, palette.warning, 20))
                    homeStatusText?.text = snap.status
                    homeStatusText?.setTextColor(palette.warning)
                    homeTimerText?.visibility = View.GONE
                }
                MicService.State.IDLE -> {
                    homeTimerText?.visibility = View.GONE
                    if (connected) {
                        homeStatusIcon?.setImageDrawable(tintedIcon(R.drawable.ic_check_circle, palette.primaryLight, 20))
                        homeStatusText?.text = if (snap.status == "พร้อมใช้งาน") "พร้อมประกาศ" else snap.status
                        homeStatusText?.setTextColor(palette.text)
                    } else {
                        homeStatusIcon?.setImageDrawable(tintedIcon(R.drawable.ic_warning, palette.warning, 20))
                        homeStatusText?.text = "ไม่พบลำโพง Bluetooth A2DP"
                        homeStatusText?.setTextColor(palette.warning)
                    }
                }
            }

            homeHintText?.text = if (uiMode == "PTT") "กดปุ่มไมค์ค้างไว้เพื่อพูด ปล่อยเพื่อหยุดทันที" else "แตะปุ่มไมค์เพื่อเริ่มหรือหยุดประกาศ"
            homePttAccessibleBtn?.apply {
                visibility = if (uiMode == "PTT") View.VISIBLE else View.GONE
                isEnabled = connected || busy
                text = if (pttToggleToken != 0L && busy) "แตะเพื่อหยุดพูด (TalkBack PTT)" else "แตะเพื่อสลับพูด (TalkBack PTT)"
            }

            // Protection / Clipping real warning (no invented warning!)
            val showWarn = snap.clipping || (snap.state == MicService.State.ACTIVE_VERIFIED && snap.protectionAttenuation < 0.99f)
            homeWarnBanner?.visibility = if (showWarn) View.VISIBLE else View.GONE
            if (showWarn) {
                val parts = mutableListOf<String>()
                if (snap.clipping) parts.add("สัญญาณเกินขอบ (CLIP) กรุณาลด Gain")
                if (snap.protectionAttenuation < 0.99f) parts.add("ระบบกันเสียงหอนกำลังลดระดับ ${(snap.protectionAttenuation * 100).toInt()}%")
                homeWarnText?.text = parts.joinToString(" · ")
            }

            // Real meter
            homeVuMeter?.level = snap.level
            homeVuMeter?.clipping = snap.clipping
            homeLevelText?.text = when {
                snap.state != MicService.State.ACTIVE_VERIFIED -> "—"
                snap.clipping -> "${snap.level}% · CLIP"
                else -> "${snap.level}%"
            }
            homeLevelText?.setTextColor(if (snap.clipping) palette.warning else palette.secondary)

            // DSP shortcut states (text + fill, never color alone)
            homeDspButtons.forEach { (key, btn) ->
                val active = when (key) {
                    "echo" -> MicService.echoSuppress
                    "protect" -> MicService.feedbackProtect
                    "gate" -> MicService.noiseGate
                    "aec" -> MicService.nativeAec
                    else -> false
                }
                val (label, iconRes) = btn.tag as Pair<String, Int>
                val enabled = !(key == "aec" && busy)
                btn.isEnabled = enabled
                btn.alpha = if (enabled) 1f else 0.45f
                btn.text = "$label · ${if (active) "เปิด" else "ปิด"}"
                val fg = if (active) palette.onAccent else palette.text
                btn.setTextColor(fg)
                btn.background = UiTheme.buttonDrawable(this, if (active) palette.primary else palette.surfaceAlt, palette.border, 12)
                btn.setCompoundDrawables(tintedIcon(iconRes, fg, 18), null, null, null)
            }
        }

        // Devices screen bindings
        if (uiTab == Tab.DEVICES) {
            val sig = a2dp.joinToString("|") { "${it.id}:${it.productName}" } + "#${snap.activeOutputId}"
            if (sig != lastDeviceSignature) {
                lastDeviceSignature = sig
                devicesListContainer?.removeAllViews()
                if (a2dp.isEmpty()) {
                    devicesListContainer?.addView(TextView(this).apply {
                        text = "ยังไม่พบลำโพง Bluetooth A2DP ที่เชื่อมต่ออยู่"
                        textSize = 14f
                        setTextColor(palette.warning)
                        setPadding(0, dp(4), 0, dp(4))
                    })
                } else {
                    a2dp.forEach { dev ->
                        val isVerifiedActive = dev.id == snap.activeOutputId && snap.state == MicService.State.ACTIVE_VERIFIED
                        val row = LinearLayout(this).apply {
                            orientation = LinearLayout.HORIZONTAL
                            gravity = Gravity.CENTER_VERTICAL
                            background = UiTheme.buttonDrawable(
                                this@MainActivity,
                                palette.surfaceAlt,
                                if (isVerifiedActive) palette.active else palette.border,
                                12
                            )
                            setPadding(dp(12), dp(10), dp(12), dp(10))
                            layoutParams = LinearLayout.LayoutParams(
                                LinearLayout.LayoutParams.MATCH_PARENT,
                                LinearLayout.LayoutParams.WRAP_CONTENT
                            ).apply { bottomMargin = dp(8) }
                        }
                        row.addView(iconView(R.drawable.ic_bluetooth, if (isVerifiedActive) palette.active else palette.primaryLight, 20).apply {
                            layoutParams = LinearLayout.LayoutParams(dp(20), dp(20)).apply { marginEnd = dp(10) }
                        })
                        val info = LinearLayout(this).apply {
                            orientation = LinearLayout.VERTICAL
                            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                        }
                        info.addView(TextView(this).apply {
                            text = dev.productName.toString()
                            textSize = 15f
                            setTypeface(typeface, Typeface.BOLD)
                            setTextColor(palette.text)
                        })
                        info.addView(TextView(this).apply {
                            text = if (isVerifiedActive) "กำลังใช้งาน · ยืนยันเส้นทาง A2DP แล้ว" else "ตรวจพบอุปกรณ์ A2DP (ยังไม่ได้ส่งเสียง)"
                            textSize = 12f
                            setTextColor(if (isVerifiedActive) palette.active else palette.secondary)
                        })
                        row.addView(info)
                        devicesListContainer?.addView(row)
                    }
                }
            }
            val builtIn = am.getDevices(AudioManager.GET_DEVICES_INPUTS).firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_MIC }
            devicesMicSub?.text = when {
                snap.activeInputId != -1 && snap.state == MicService.State.ACTIVE_VERIFIED ->
                    "${snap.activeInputName.ifEmpty { "Built-in Mic" }} · กำลังใช้งาน (ยืนยันเส้นทางแล้ว)"
                builtIn != null -> "${builtIn.productName} · พร้อมใช้งาน"
                else -> "ไม่พบไมโครโฟนในตัวเครื่อง"
            }
        }

        // Effects screen bindings
        if (uiTab == Tab.EFFECTS) {
            effectsPresetBtns.forEach { (preset, btn) ->
                val selected = uiPreset == preset
                btn.isEnabled = !busy
                btn.alpha = if (!busy) 1f else 0.45f
                btn.background = UiTheme.buttonDrawable(this, if (selected) palette.primary else palette.surfaceAlt, palette.border, 12)
                btn.setTextColor(if (selected) palette.onAccent else palette.text)
            }
            effectsAecSwitch?.isEnabled = !busy
        }

        // Settings screen bindings
        if (uiTab == Tab.SETTINGS) {
            settingsResetBtn?.isEnabled = !busy
            settingsResetBtn?.alpha = if (!busy) 1f else 0.45f
        }

        // Diagnostics screen bindings (real values only; never invented!)
        if (uiTab == Tab.DIAGNOSTICS) {
            diagSessionText?.text = "${snap.state.name} / ${snap.mode}"
            diagStatusText?.text = snap.status
            diagRouteText?.text = if (snap.state == MicService.State.ACTIVE_VERIFIED) {
                "Mic: ${snap.activeInputName.ifEmpty { "ID ${snap.activeInputId}" }} → A2DP: ${snap.activeOutputName.ifEmpty { "ID ${snap.activeOutputId}" }}"
            } else {
                "ยังไม่เริ่มสตรีม (ตรวจพบ A2DP: ${a2dp.size} อุปกรณ์)"
            }
            diagLevelText?.text = if (snap.state == MicService.State.ACTIVE_VERIFIED) {
                "${snap.level}% (${if (snap.clipping) "CLIP" else "ปกติ"})"
            } else "ยังไม่เริ่มสตรีม"
            diagAecText?.text = snap.aecState
            diagDspText?.text = snap.diagnostics.ifEmpty { "ยังไม่เริ่มสตรีม" }
        }
    }

    // ==================== ACTIONS ====================
    private fun toggleDspFlag(key: String) {
        if (key == "aec" && MicService.busy()) return
        when (key) {
            "echo" -> MicService.echoSuppress = !MicService.echoSuppress
            "protect" -> MicService.feedbackProtect = !MicService.feedbackProtect
            "gate" -> MicService.noiseGate = !MicService.noiseGate
            "aec" -> MicService.nativeAec = !MicService.nativeAec
        }
        uiPreset = UiPreset.CUSTOM
        updateLiveBindings()
    }

    private fun applyPreset(preset: UiPreset) {
        if (MicService.busy()) return
        uiPreset = preset
        if (preset != UiPreset.CUSTOM) {
            MicService.gain = preset.gainPct / 100f
            MicService.volume = preset.volumePct / 100f
            MicService.echoSuppress = false
            MicService.nativeAec = false
            MicService.feedbackProtect = true
            MicService.noiseGate = false
            MicService.manualDelay = 0
        }
        renderScreen(uiTab)
        updateLiveBindings()
    }

    private fun toggleAccessiblePtt() {
        if (pttToggleToken != 0L && MicService.busy()) {
            MicService.cancel(pttToggleToken)
            pttToggleToken = 0L
        } else if (!MicService.busy()) {
            val tok = startMic("PTT")
            if (tok != 0L) pttToggleToken = tok
        }
        updateLiveBindings()
    }

    private fun startMic(mode: String = "LIVE"): Long {
        if (!getSystemService(AudioManager::class.java).getDevices(AudioManager.GET_DEVICES_OUTPUTS)
                .any { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP }
        ) return 0L
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 1)
            return 0L
        }
        val token = MicService.reserve()
        if (token == 0L) return 0L
        try {
            startForegroundService(Intent(this, MicService::class.java).setAction(mode).putExtra("token", token))
            return token
        } catch (e: SecurityException) {
            MicService.startFailed(token, "ไม่ได้รับสิทธิ์เริ่มไมโครโฟน")
        } catch (e: IllegalStateException) {
            MicService.startFailed(token, "Android ไม่อนุญาตให้เริ่มบริการขณะนี้")
        }
        return 0L
    }

    private fun stopAll() {
        held = false
        heldToken = 0L
        pttToggleToken = 0L
        MicService.cancel(MicService.currentToken())
        updateLiveBindings()
    }
}
