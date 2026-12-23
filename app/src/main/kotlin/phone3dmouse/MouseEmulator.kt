package phone3dmouse

import kotlin.math.roundToInt

data class Point(val x: Int, val y: Int)
data class Area(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val width get() = right - left
    val height get() = bottom - top
    val center get() = Point((left + right) / 2, (top + bottom) / 2)
}

/** 実際の入力の送り先。テストでは差し替える。 */
interface InputDevice {
    fun cursor(): Point
    fun moveTo(p: Point)
    fun button(button: Button, down: Boolean)
    fun key(vk: Int, down: Boolean)
    fun wheel(notches: Int)
}

/** アドインのないCAD向けに、視点の動きを「修飾キー+ボタンのドラッグ」とホイールへ変換する。 */
class MouseEmulator(private val device: InputDevice, private val now: () -> Long = System::currentTimeMillis) {
    private enum class Mode { ORBIT, PAN, ZOOM }

    private var mode: Mode? = null
    private var held: Drag? = null
    private var home: Point? = null
    private var x = 0.0
    private var y = 0.0
    private var wheelRest = 0.0
    private var lastMotion = 0L
    private var lastModeUse = 0L
    private var side = 1

    fun move(m: Motion, profile: Profile, window: Area) {
        if (window.width < 50 || window.height < 50) return
        val next = chooseMode(m) ?: return
        lastMotion = now()
        if (home == null) home = device.cursor()
        if (next != mode) {
            releaseButton()
            mode = next
            wheelRest = 0.0
            goToStart(window)
        }
        when (next) {
            Mode.ORBIT -> {
                // ウィンドウの高さ分のドラッグで約180度回るCADが多い
                val k = window.height / Math.PI * profile.speed
                drag(profile.orbit, m.ry * k, m.rx * k, window)
            }
            Mode.PAN -> drag(profile.pan, m.tx * window.height, -m.ty * window.height, window)
            Mode.ZOOM -> {
                wheelRest += m.tz * NOTCHES_PER_E * if (profile.invertWheel) -1 else 1
                val notches = wheelRest.toInt()
                if (notches != 0) {
                    device.wheel(notches)
                    wheelRest -= notches
                }
            }
        }
    }

    fun show(view: View, profile: Profile): Boolean {
        val chords = profile.views[view] ?: return false
        release()
        for (chord in chords) {
            chord.forEach { device.key(it, true) }
            chord.asReversed().forEach { device.key(it, false) }
        }
        return true
    }

    /** 通信が途切れてもボタンが押しっぱなしにならないよう、定期的に呼ぶ。 */
    fun tick() {
        if (home != null && now() - lastMotion > IDLE_MS) release()
    }

    /** ボタンとキーを離し、カーソルを元の位置へ戻す。 */
    fun release() {
        releaseButton()
        mode = null
        home?.let(device::moveTo)
        home = null
    }

    /** パンとズームが同時に来たときは先に始まった方を優先し、細かく切り替わるのを防ぐ。 */
    private fun chooseMode(m: Motion): Mode? {
        val time = now()
        val current = mode
        val used = when (current) {
            Mode.ORBIT -> m.orbit > 0
            Mode.PAN -> m.pan > 0
            Mode.ZOOM -> m.zoom > 0
            null -> false
        }
        if (used) {
            lastModeUse = time
            return current
        }
        val wanted = when {
            m.orbit > 0 -> Mode.ORBIT
            m.pan > 0 && m.pan >= m.zoom -> Mode.PAN
            m.zoom > 0 -> Mode.ZOOM
            else -> return null
        }
        val betweenTwoFingerModes = current != null && current != Mode.ORBIT && wanted != Mode.ORBIT
        if (betweenTwoFingerModes && time - lastModeUse < SWITCH_MS) return null
        lastModeUse = time
        return wanted
    }

    private fun drag(drag: Drag, dx: Double, dy: Double, window: Area) {
        val marginX = window.width / 8
        val marginY = window.height / 8
        val outside = x + dx < window.left + marginX || x + dx > window.right - marginX ||
            y + dy < window.top + marginY || y + dy > window.bottom - marginY
        if (outside) { // 端に着いたら持ち替えて続ける
            releaseButton()
            goToStart(window)
        }
        if (held == null) {
            drag.modifiers.forEach { device.key(it, true) }
            device.button(drag.button, true)
            held = drag
        }
        val before = Point(x.roundToInt(), y.roundToInt())
        x += dx
        y += dy
        val after = Point(x.roundToInt(), y.roundToInt())
        if (after != before) device.moveTo(after)
    }

    private fun goToStart(window: Area) {
        // 毎回同じ位置で押すとダブルクリック(全体表示など)と誤認されるため左右に振り分ける
        side = -side
        val c = window.center
        x = c.x + side * 12.0
        y = c.y.toDouble()
        device.moveTo(Point(x.roundToInt(), y.roundToInt()))
    }

    private fun releaseButton() {
        val drag = held ?: return
        device.button(drag.button, false)
        drag.modifiers.asReversed().forEach { device.key(it, false) }
        held = null
    }

    private companion object {
        const val IDLE_MS = 200L
        const val SWITCH_MS = 120L
        const val NOTCHES_PER_E = 5.5 // 1ノッチ約1.2倍
    }
}
