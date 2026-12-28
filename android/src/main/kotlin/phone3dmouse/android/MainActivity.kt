package phone3dmouse.android

import android.app.Activity
import android.app.AlertDialog
import android.content.res.Configuration
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.content.res.ColorStateList
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.WindowInsets
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView

class MainActivity : Activity() {
    private val prefs by lazy { getSharedPreferences("settings", MODE_PRIVATE) }
    private val engine = GestureEngine()
    private lateinit var link: PcLink
    private lateinit var status: TextView
    private lateinit var modeButton: Button
    private lateinit var body: LinearLayout
    private lateinit var pad: MotionPad
    private lateinit var views: LinearLayout
    private var state = LinkState.OFF
    private var target = ""
    private var settings: AlertDialog? = null
    private var wifiLock: WifiManager.WifiLock? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        link = PcLink(
            onState = { state = it; showStatus() },
            onTarget = { app, route -> target = describe(app, route); pad.canRoll = route != "mouse"; showStatus() },
        )
        engine.stick = prefs.getBoolean("stick", true)
        engine.sensitivity = loadSensitivity()

        status = TextView(this).apply {
            textSize = 15f
            setTextColor(TEXT)
            maxLines = 3
            setOnClickListener { showSettings() }
        }
        modeButton = flatButton("") {
            engine.stick = !engine.stick
            prefs.edit().putBoolean("stick", engine.stick).apply()
            showMode()
        }
        val bar = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(status, LinearLayout.LayoutParams(0, WRAP, 1f))
            addView(modeButton, LinearLayout.LayoutParams(WRAP, dp(48)))
            addView(flatButton(getString(R.string.settings)) { showSettings() }, LinearLayout.LayoutParams(WRAP, dp(48)).apply { marginStart = dp(8) })
        }
        pad = MotionPad(this, engine, onMotion = { link.send(it.toLine()) }, onEnd = { link.send("end") })
        views = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        for (row in VIEWS.chunked(2)) {
            views.addView(LinearLayout(this).apply {
                for ((label, id) in row) {
                    addView(
                        flatButton(getString(label)) { link.send("view $id") },
                        LinearLayout.LayoutParams(0, MATCH, 1f).apply { setMargins(dp(4), dp(4), dp(4), dp(4)) },
                    )
                }
            }, LinearLayout.LayoutParams(MATCH, 0, 1f))
        }
        body = LinearLayout(this).apply { addView(pad); addView(views) }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(bar)
            addView(body, LinearLayout.LayoutParams(MATCH, 0, 1f).apply { topMargin = dp(8) })
        }
        setContentView(root)
        val m = dp(12)
        root.setPadding(m, m, m, m) // Android 14以前では下のリスナーが呼ばれないことがある
        root.setOnApplyWindowInsetsListener { v, insets ->
            if (Build.VERSION.SDK_INT >= 30) {
                val i = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                v.setPadding(i.left + m, i.top + m, i.right + m, i.bottom + m)
            } else {
                @Suppress("DEPRECATION")
                v.setPadding(
                    insets.systemWindowInsetLeft + m, insets.systemWindowInsetTop + m,
                    insets.systemWindowInsetRight + m, insets.systemWindowInsetBottom + m,
                )
            }
            insets
        }
        arrange(resources.configuration)
        showMode()
        showStatus()
    }

    override fun onStart() {
        super.onStart()
        val mode = if (Build.VERSION.SDK_INT >= 29) WifiManager.WIFI_MODE_FULL_LOW_LATENCY
        else @Suppress("DEPRECATION") WifiManager.WIFI_MODE_FULL_HIGH_PERF
        wifiLock = applicationContext.getSystemService(WifiManager::class.java)
            ?.createWifiLock(mode, "Phone3DMouse")?.apply { acquire() }
        val address = prefs.getString("address", "")!!
        if (address.isEmpty()) showSettings() else link.connect(address, prefs.getString("pin", "")!!)
    }

    override fun onStop() {
        link.disconnect()
        wifiLock?.release()
        wifiLock = null
        super.onStop()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        arrange(newConfig)
    }

    /** 縦持ちはパッドの下、横持ちはパッドの右に視点ボタンを置く。 */
    private fun arrange(config: Configuration) {
        val portrait = config.orientation != Configuration.ORIENTATION_LANDSCAPE
        body.orientation = if (portrait) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
        pad.layoutParams = if (portrait) LinearLayout.LayoutParams(MATCH, 0, 1f) else LinearLayout.LayoutParams(0, MATCH, 1f)
        views.layoutParams = if (portrait) {
            LinearLayout.LayoutParams(MATCH, dp(248)).apply { topMargin = dp(8) }
        } else {
            LinearLayout.LayoutParams(dp(220), MATCH).apply { marginStart = dp(8) }
        }
    }

    private fun showMode() {
        modeButton.text = getString(if (engine.stick) R.string.mode_stick else R.string.mode_pad)
        pad.invalidate()
    }

    private fun showStatus() {
        val (text, color) = when (state) {
            LinkState.OFF -> getString(R.string.status_off) to WARN
            LinkState.CONNECTING -> getString(R.string.status_connecting) to WARN
            LinkState.DENIED -> getString(R.string.status_denied) to WARN
            LinkState.LOCKED -> getString(R.string.status_locked) to WARN
            LinkState.CONNECTED -> target.ifEmpty { getString(R.string.status_connected) } to TEXT
        }
        status.text = text
        status.setTextColor(color)
    }

    private fun describe(app: String, route: String) = app + "\n" + getString(
        when (route) {
            "plugin" -> R.string.route_plugin
            "mouse" -> R.string.route_mouse
            else -> R.string.route_none
        },
    )

    private fun showSettings() {
        if (settings?.isShowing == true) return
        val address = field(getString(R.string.address_hint), InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI, "address")
        val pin = field(getString(R.string.pin_hint), InputType.TYPE_CLASS_NUMBER, "pin")
        val bars = listOf("rotate", "pan", "zoom").associateWith { key ->
            SeekBar(this).apply {
                max = 100
                progress = prefs.getInt(key, 50)
            }
        }
        val searchButton = flatButton(getString(R.string.find_pc)) { search(it as Button, address) }
        val form = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(8), dp(24), 0)
            addView(label(getString(R.string.setup_note)))
            addView(label(getString(R.string.pc_address)))
            addView(address)
            addView(searchButton)
            addView(label(getString(R.string.pin)))
            addView(pin)
            addView(label(getString(R.string.speed_rotate))); addView(bars["rotate"])
            addView(label(getString(R.string.speed_pan))); addView(bars["pan"])
            addView(label(getString(R.string.speed_zoom))); addView(bars["zoom"])
        }
        settings = AlertDialog.Builder(this)
            .setTitle(R.string.settings)
            .setView(ScrollView(this).apply { addView(form) })
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.save_connect) { _, _ ->
                var host = address.text.toString().trim()
                if (host.isNotEmpty() && ':' !in host) host += ":$DEFAULT_PORT"
                prefs.edit().apply {
                    putString("address", host)
                    putString("pin", pin.text.toString().trim())
                    bars.forEach { (key, bar) -> putInt(key, bar.progress) }
                }.apply()
                engine.sensitivity = loadSensitivity()
                if (host.isEmpty()) link.disconnect() else link.connect(host, pin.text.toString().trim())
            }
            .show()
        if (address.text.isEmpty()) search(searchButton, address) // 初回は自動で探す
    }

    private fun search(button: Button, address: EditText) {
        button.isEnabled = false
        button.text = getString(R.string.searching)
        link.discover(DEFAULT_PORT) { found ->
            if (isDestroyed) return@discover
            button.isEnabled = true
            button.text = when (found.size) {
                0 -> getString(R.string.not_found)
                1 -> getString(R.string.found, found[0].name)
                else -> getString(R.string.find_pc)
            }
            when (found.size) {
                0 -> Unit
                1 -> address.setText(found[0].address)
                else -> AlertDialog.Builder(this)
                    .setTitle(R.string.choose_pc)
                    .setItems(found.map { "${it.name} (${it.address})" }.toTypedArray()) { _, i ->
                        address.setText(found[i].address)
                    }
                    .show()
            }
        }
    }

    /** つまみ中央を1倍とし、両端で1/4倍〜4倍にする。 */
    private fun loadSensitivity(): Sensitivity {
        fun value(key: String) = Math.pow(4.0, (prefs.getInt(key, 50) - 50) / 50.0)
        return Sensitivity(value("rotate"), value("pan"), value("zoom"))
    }

    private fun field(hint: String, type: Int, key: String) = EditText(this).apply {
        this.hint = hint
        inputType = type
        setSingleLine()
        setText(prefs.getString(key, ""))
    }

    private fun label(text: String) = TextView(this).apply {
        this.text = text
        setTextColor(TEXT)
        setPadding(0, dp(12), 0, 0)
    }

    private fun flatButton(text: String, onClick: (View) -> Unit) = Button(this).apply {
        this.text = text
        textSize = 16f
        isAllCaps = false
        setTextColor(TEXT)
        stateListAnimator = null
        background = RippleDrawable(
            ColorStateList.valueOf(0x664FC3F7),
            GradientDrawable().apply { setColor(0xFF2A343F.toInt()); cornerRadius = dp(12).toFloat() },
            null,
        )
        setOnClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            onClick(it)
        }
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    private companion object {
        const val MATCH = LinearLayout.LayoutParams.MATCH_PARENT
        const val WRAP = LinearLayout.LayoutParams.WRAP_CONTENT
        const val DEFAULT_PORT = 8080
        const val TEXT = 0xFFECEFF1.toInt()
        const val WARN = 0xFFFFB74D.toInt()
        val VIEWS = listOf(
            R.string.view_fit to "fit", R.string.view_iso to "iso",
            R.string.view_front to "front", R.string.view_back to "back",
            R.string.view_top to "top", R.string.view_bottom to "bottom",
            R.string.view_left to "left", R.string.view_right to "right",
        )
    }
}
