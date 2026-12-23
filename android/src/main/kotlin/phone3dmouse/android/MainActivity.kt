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
            maxLines = 2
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
            addView(flatButton("設定") { showSettings() }, LinearLayout.LayoutParams(WRAP, dp(48)).apply { marginStart = dp(8) })
        }
        pad = MotionPad(this, engine, onMotion = { link.send(it.toLine()) }, onEnd = { link.send("end") })
        views = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        for (row in VIEWS.chunked(2)) {
            views.addView(LinearLayout(this).apply {
                for ((label, id) in row) {
                    addView(
                        flatButton(label) { link.send("view $id") },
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
        root.setOnApplyWindowInsetsListener { v, insets ->
            val m = dp(12)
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
        modeButton.text = if (engine.stick) "スティック式" else "パッド式"
        pad.invalidate()
    }

    private fun showStatus() {
        val (text, color) = when (state) {
            LinkState.OFF -> "未接続\nここを押してPCを登録" to WARN
            LinkState.CONNECTING -> "PCに接続中…\nPCでPhone3DMouseを起動してください" to WARN
            LinkState.DENIED -> "PINが違います\nここを押して入力し直してください" to WARN
            LinkState.LOCKED -> "PINの間違いが続きました\n1分待ってからやり直してください" to WARN
            LinkState.CONNECTED -> target.ifEmpty { "接続済み" } to TEXT
        }
        status.text = text
        status.setTextColor(color)
    }

    private fun describe(app: String, route: String) = when (route) {
        "plugin" -> "$app\nアドインで操作"
        "mouse" -> "$app\nマウス代行で操作"
        else -> "$app\n対象外のアプリ"
    }

    private fun showSettings() {
        if (settings?.isShowing == true) return
        val address = field("例: 192.168.1.10:8080", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI, "address")
        val pin = field("PCに表示された6桁", InputType.TYPE_CLASS_NUMBER, "pin")
        val bars = listOf("rotate", "pan", "zoom").associateWith { key ->
            SeekBar(this).apply {
                max = 100
                progress = prefs.getInt(key, 50)
            }
        }
        val searchButton = flatButton("PCを探す") { search(it as Button, address) }
        val form = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(8), dp(24), 0)
            addView(label("PCでPhone3DMouseを起動し、スマホを同じWi-Fiにつないでください。"))
            addView(label("PCのアドレス"))
            addView(address)
            addView(searchButton)
            addView(label("PIN"))
            addView(pin)
            addView(label("回転の速さ")); addView(bars["rotate"])
            addView(label("移動の速さ")); addView(bars["pan"])
            addView(label("ズームの速さ")); addView(bars["zoom"])
        }
        settings = AlertDialog.Builder(this)
            .setTitle("設定")
            .setView(ScrollView(this).apply { addView(form) })
            .setNegativeButton("キャンセル", null)
            .setPositiveButton("保存して接続") { _, _ ->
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
        button.text = "探しています…"
        link.discover(DEFAULT_PORT) { found ->
            if (isDestroyed) return@discover
            button.isEnabled = true
            button.text = when (found.size) {
                0 -> "見つかりません (もう一度探す)"
                1 -> "見つかりました: ${found[0].name}"
                else -> "PCを探す"
            }
            when (found.size) {
                0 -> Unit
                1 -> address.setText(found[0].address)
                else -> AlertDialog.Builder(this)
                    .setTitle("PCを選択")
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
            "全体表示" to "fit", "等角" to "iso",
            "正面" to "front", "背面" to "back",
            "上" to "top", "下" to "bottom",
            "左" to "left", "右" to "right",
        )
    }
}
