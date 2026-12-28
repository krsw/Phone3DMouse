package phone3dmouse.android

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.view.Choreographer
import android.view.MotionEvent
import android.view.View
import kotlin.math.hypot

/** 視点を操作する面。画面の更新ごとに溜まった動きを1回送る。 */
@SuppressLint("ViewConstructor")
class MotionPad(
    context: Context,
    private val engine: GestureEngine,
    private val onMotion: (Motion) -> Unit,
    private val onEnd: () -> Unit,
) : View(context), Choreographer.FrameCallback {
    private val density = resources.displayMetrics.density
    private val panel = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF1D242C.toInt() }
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF546E7A.toInt(); style = Paint.Style.STROKE; strokeWidth = 2 * density
    }
    private val knob = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF4FC3F7.toInt() }
    private val guide = GuidePainter(context)
    private val cube = GuideCube()
    private var startTouches: List<Touch> = emptyList()
    private var active: List<String> = emptyList()
    private val hideCube = Runnable { active = emptyList(); showCube = false; invalidate() }
    private var showCube = false

    /** マウス代行では画面内の傾きを操作できないため、ガイドにも出さない。 */
    var canRoll = true
        set(value) { field = value; invalidate() }

    private val touches = mutableListOf<Touch>()
    private var lastFrame = 0L
    private var ticking = false

    init {
        contentDescription = context.getString(R.string.pad_description)
        keepScreenOn = true
    }

    @SuppressLint("ClickableViewAccessibility") // 連続操作の面なのでクリック操作はない
    override fun onTouchEvent(event: MotionEvent): Boolean {
        touches.clear()
        when (event.actionMasked) {
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> Unit
            else -> {
                val lifted = if (event.actionMasked == MotionEvent.ACTION_POINTER_UP) event.actionIndex else -1
                for (i in 0 until event.pointerCount) {
                    if (i != lifted) touches += Touch((event.getX(i) / density).toDouble(), (event.getY(i) / density).toDouble())
                }
            }
        }
        val before = engine.count
        // 離す直前までの動きを、基準が変わる前に送っておく
        if (before != 0 && before != touches.size.coerceAtMost(2) && !engine.stick) emit(0.0)
        engine.update(touches)
        if (engine.count != before) startTouches = touches.take(2)
        if (before == 0 && engine.count > 0) {
            removeCallbacks(hideCube)
            cube.reset()
            active = emptyList()
            showCube = true
        }
        if (engine.count > 0 && !ticking) {
            ticking = true
            lastFrame = System.nanoTime()
            Choreographer.getInstance().postFrameCallback(this)
        }
        if (before > 0 && engine.count == 0) {
            onEnd()
            postDelayed(hideCube, 700) // 結果を見られるよう少し残す
        }
        invalidate()
        return true
    }

    override fun doFrame(time: Long) {
        if (engine.count == 0) {
            ticking = false
            return
        }
        val now = System.nanoTime()
        emit((now - lastFrame) / 1e9)
        lastFrame = now
        Choreographer.getInstance().postFrameCallback(this)
    }

    private fun emit(seconds: Double) {
        val motion = engine.step(seconds)
        if (motion.isZero) return
        onMotion(motion)
        val shown = if (canRoll) motion else motion.copy(rz = 0.0)
        cube.apply(shown)
        active = describe(shown).ifEmpty { active }
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val round = 20 * density
        canvas.drawRoundRect(0f, 0f, width.toFloat(), height.toFloat(), round, round, panel)
        if (!showCube) {
            guide.drawHelp(canvas, width.toFloat(), height.toFloat(), canRoll)
            return
        }
        drawCube(canvas)
        if (engine.count == 1) drawStick(canvas) else guide.drawTouches(canvas, startTouches, touches.take(2))
    }

    /** 指で隠れないよう、触れた場所の反対側に出す。 */
    private fun drawCube(canvas: Canvas) {
        val at = startTouches.firstOrNull() ?: Touch(0.0, height.toDouble() / density)
        val landscape = width > height
        val x = if (!landscape) width / 2f else if (at.x * density < width / 2) width * 0.78f else width * 0.22f
        val y = if (landscape) height * 0.45f else if (at.y * density < height / 2) height * 0.74f else height * 0.24f
        val size = minOf(width, height) * if (landscape) 0.14f else 0.085f
        guide.drawLive(canvas, cube, active.joinToString(context.getString(R.string.motion_separator)), x, y, size)
    }

    private fun drawStick(canvas: Canvas) {
        val radius = (GestureEngine.STICK_MAX * density).toFloat()
        val origin = engine.origin ?: return
        val current = engine.current ?: return
        val ox = (origin.x * density).toFloat()
        val oy = (origin.y * density).toFloat()
        var dx = (current.x * density).toFloat() - ox
        var dy = (current.y * density).toFloat() - oy
        if (engine.stick) {
            canvas.drawCircle(ox, oy, radius, ring)
            val length = hypot(dx, dy)
            if (length > radius) { dx *= radius / length; dy *= radius / length }
        }
        canvas.drawLine(ox, oy, ox + dx, oy + dy, ring)
        canvas.drawCircle(ox + dx, oy + dy, 30 * density, knob)
    }

    private fun describe(m: Motion): List<String> = buildList<Int> {
        if (m.rx != 0.0 || m.ry != 0.0) add(R.string.orbit)
        if (m.tx != 0.0 || m.ty != 0.0) add(R.string.pan)
        if (m.tz > 0) add(R.string.zoom_in)
        if (m.tz < 0) add(R.string.zoom_out)
        if (m.rz != 0.0) add(R.string.roll)
    }.map(context::getString)
}
