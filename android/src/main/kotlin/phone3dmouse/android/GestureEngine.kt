package phone3dmouse.android

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sign

/** 視点の動き。軸の向きと単位はPC側の Protocol.kt と同じ。 */
data class Motion(
    val tx: Double = 0.0, val ty: Double = 0.0, val tz: Double = 0.0,
    val rx: Double = 0.0, val ry: Double = 0.0, val rz: Double = 0.0,
) {
    val isZero get() = tx == 0.0 && ty == 0.0 && tz == 0.0 && rx == 0.0 && ry == 0.0 && rz == 0.0

    fun toLine() = "m " + listOf(tx, ty, tz, rx, ry, rz).joinToString(" ") { "%.6f".format(java.util.Locale.ROOT, it) }
}

data class Touch(val x: Double, val y: Double)

data class Sensitivity(val rotate: Double = 1.0, val pan: Double = 1.0, val zoom: Double = 1.0)

/**
 * 指の動きを視点の動きに変換する。座標は dp。
 *  1本指: 回転 / 2本指: 平行移動・ピンチで拡大・ひねりで傾き
 *
 * スティック式では、触れた位置からのずれを速度として扱う。3Dマウスと同じく、
 * 倒している間は動き続け、離すと止まる。
 * パッド式では、指が動いた分だけ動く。
 */
class GestureEngine {
    var stick = true
        set(value) { field = value; reset() }
    var sensitivity = Sensitivity()

    /** 指が触れている数。0なら操作していない。 */
    var count = 0
        private set

    /** 表示用: スティックの基準点と現在の指の中心。 */
    var origin: Touch? = null
        private set
    var current: Touch? = null
        private set

    private var touches: List<Touch> = emptyList()
    private var startSpread = 1.0
    private var startAngle = 0.0
    private var spread = 1.0
    private var angle = 0.0

    // パッド式で既に送った位置
    private var sent = Pose()
    private var panning = false
    private var pinching = false
    private var twisting = false
    private var liftedFromTwo = false

    private data class Pose(val x: Double = 0.0, val y: Double = 0.0, val zoom: Double = 0.0, val twist: Double = 0.0)

    /** 触れている指の一覧が変わるか、動くたびに呼ぶ。指の順番は触れている間一定であること。 */
    fun update(now: List<Touch>) {
        val used = now.take(2)
        if (used.size != count) begin(used) else touches = used
        if (count == 0) return
        current = center(touches)
        if (count == 2) {
            spread = spreadOf(touches)
            // ±180度をまたいでも連続するように足し込む
            angle += wrap(angleOf(touches) - angle)
        }
    }

    /** 前回からの経過秒数を渡し、その間の動きを受け取る。 */
    fun step(seconds: Double): Motion {
        val from = origin ?: return Motion()
        val to = current ?: return Motion()
        if (liftedFromTwo) return Motion()
        val pose = Pose(to.x - from.x, to.y - from.y, ln(spread / startSpread), startAngle - angle)
        return if (stick) stickMotion(pose, seconds.coerceIn(0.0, 0.1)) else padMotion(pose)
    }

    private fun begin(used: List<Touch>) {
        // 2本指を片方ずつ離したとき、残った1本で回転してしまうのを防ぐ
        liftedFromTwo = used.size == 1 && (count == 2 || liftedFromTwo)
        count = used.size
        touches = used
        origin = if (used.isEmpty()) null else center(used)
        current = origin
        sent = Pose()
        panning = false
        pinching = false
        twisting = false
        if (used.size == 2) {
            spread = spreadOf(used)
            startSpread = spread
            angle = angleOf(used)
            startAngle = angle
        }
    }

    private fun reset() = begin(emptyList())

    private fun stickMotion(pose: Pose, seconds: Double): Motion {
        val distance = hypot(pose.x, pose.y)
        val speed = curve(distance, STICK_DEAD, STICK_MAX)
        val vx = if (distance > 0) pose.x / distance * speed else 0.0
        val vy = if (distance > 0) pose.y / distance * speed else 0.0
        if (count == 1) {
            val k = STICK_ROTATE * sensitivity.rotate * seconds
            return Motion(rx = vy * k, ry = vx * k)
        }
        val pan = STICK_PAN * sensitivity.pan * seconds
        return Motion(
            tx = vx * pan,
            ty = -vy * pan,
            tz = sign(pose.zoom) * curve(abs(pose.zoom), 0.12, 0.9) * STICK_ZOOM * sensitivity.zoom * seconds,
            rz = sign(pose.twist) * curve(abs(pose.twist), 0.21, 1.2) * STICK_ROTATE * sensitivity.rotate * seconds,
        )
    }

    private fun padMotion(pose: Pose): Motion {
        if (count == 1) {
            val k = PI / PAD_SPAN * sensitivity.rotate
            val m = Motion(rx = (pose.y - sent.y) * k, ry = (pose.x - sent.x) * k)
            sent = pose
            return m
        }
        // 意図しない動きが混ざらないよう、しきい値を超えた動きだけ有効にする。超えた瞬間に飛ばないよう起点もずらす
        if (!panning && hypot(pose.x, pose.y) > 8) { panning = true; sent = sent.copy(x = pose.x, y = pose.y) }
        if (!pinching && abs(pose.zoom) > 0.07) { pinching = true; sent = sent.copy(zoom = pose.zoom) }
        if (!twisting && abs(pose.twist) > 0.14) { twisting = true; sent = sent.copy(twist = pose.twist) }
        val pan = sensitivity.pan / PAD_SPAN
        val m = Motion(
            tx = if (panning) (pose.x - sent.x) * pan else 0.0,
            ty = if (panning) -(pose.y - sent.y) * pan else 0.0,
            tz = if (pinching) (pose.zoom - sent.zoom) * sensitivity.zoom else 0.0,
            rz = if (twisting) (pose.twist - sent.twist) * sensitivity.rotate else 0.0,
        )
        sent = pose
        return m
    }

    companion object {
        const val STICK_DEAD = 6.0
        const val STICK_MAX = 110.0
        private const val STICK_ROTATE = 2.8 // 最大まで倒したときの rad/s
        private const val STICK_PAN = 1.2    // 画面高さ/s
        private const val STICK_ZOOM = 2.0   // 1秒で約7倍
        private const val PAD_SPAN = 360.0   // この距離で半回転・画面1枚分

        /** 遊びを除いて0..1にし、中央付近ほど細かく効くようにする。 */
        private fun curve(value: Double, dead: Double, max: Double) =
            ((value - dead) / (max - dead)).coerceIn(0.0, 1.0).pow(1.7)

        private fun center(t: List<Touch>) = Touch(t.sumOf { it.x } / t.size, t.sumOf { it.y } / t.size)
        private fun spreadOf(t: List<Touch>) = hypot(t[1].x - t[0].x, t[1].y - t[0].y).coerceAtLeast(20.0)
        private fun angleOf(t: List<Touch>) = atan2(t[1].y - t[0].y, t[1].x - t[0].x)
        private fun wrap(a: Double): Double {
            var r = a % (2 * PI)
            if (r > PI) r -= 2 * PI
            if (r < -PI) r += 2 * PI
            return r
        }
    }
}
