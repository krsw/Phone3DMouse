package phone3dmouse.android

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/** 操作ガイドの描画。待機中の図解と、操作中に動く立方体で共用する。 */
class GuidePainter(private val context: Context) {
    private val density = context.resources.displayMetrics.density

    private enum class Gesture(val fingers: Int, val label: Int, val result: Motion) {
        ORBIT(R.string.orbit_fingers, R.string.orbit, Motion(ry = 0.75)),
        PAN(R.string.pan_fingers, R.string.pan, Motion(tx = 0.22)),
        ZOOM(R.string.zoom_fingers, R.string.zoom_in, Motion(tz = 0.5)),
        ROLL(R.string.roll_fingers, R.string.roll, Motion(rz = -0.5)),
    }

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val edge = line(0xFF14181D.toInt(), 1.5f)
    private val ghost = line(0xFF607D8B.toInt(), 1.2f)
    private val arrow = line(0xFFFFB74D.toInt(), 2.5f)
    private val finger = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF4FC3F7.toInt() }
    private val fingerStart = line(0xFF4FC3F7.toInt(), 1.5f)
    private val title = text(0xFFECEFF1.toInt(), 16f)
    private val note = text(0xFF90A4AE.toInt(), 12f)
    private val path = Path()
    private val before = GuideCube()

    /** 待機中: 指の動き → モデルの動き の一覧。 */
    fun drawHelp(canvas: Canvas, width: Float, height: Float, canRoll: Boolean) {
        val gestures = Gesture.entries.filter { canRoll || it != Gesture.ROLL }
        // 横長なら横一列、縦長なら縦に並べる
        val wide = width > height * 1.3f
        val w = if (wide) width / gestures.size else width
        val h = if (wide) height else height / gestures.size
        gestures.forEachIndexed { i, g ->
            canvas.save()
            canvas.translate(if (wide) w * i else 0f, if (wide) 0f else h * i)
            if (wide) drawTall(canvas, g, w, h) else drawRow(canvas, g, w, h)
            canvas.restore()
        }
    }

    private fun drawRow(canvas: Canvas, g: Gesture, w: Float, h: Float) {
        val unit = minOf(h * 0.36f, w * 0.12f)
        drawFingers(canvas, g, w * 0.18f, h / 2, unit)
        drawResult(canvas, g, w * 0.48f, h / 2, unit)
        canvas.drawText(context.getString(g.label), w * 0.81f, h / 2 - 2 * density, title)
        canvas.drawText(context.getString(g.fingers), w * 0.81f, h / 2 + 16 * density, note)
    }

    private fun drawTall(canvas: Canvas, g: Gesture, w: Float, h: Float) {
        val unit = minOf(h * 0.14f, w * 0.26f)
        drawFingers(canvas, g, w / 2, h * 0.2f, unit)
        drawResult(canvas, g, w / 2, h * 0.56f, unit)
        canvas.drawText(context.getString(g.label), w / 2, h * 0.83f, title)
        canvas.drawText(context.getString(g.fingers), w / 2, h * 0.83f + 18 * density, note)
    }

    private fun drawFingers(canvas: Canvas, g: Gesture, x: Float, y: Float, unit: Float) {
        val r = unit * 0.26f
        when (g) {
            Gesture.ORBIT -> {
                canvas.drawCircle(x - unit * 0.7f, y, r, finger)
                drawArrow(canvas, x - unit * 0.3f, y, x + unit, y)
            }
            Gesture.PAN -> for (dy in listOf(-0.4f, 0.4f)) {
                canvas.drawCircle(x - unit * 0.7f, y + unit * dy, r, finger)
                drawArrow(canvas, x - unit * 0.3f, y + unit * dy, x + unit, y + unit * dy)
            }
            Gesture.ZOOM -> for (side in listOf(-1f, 1f)) {
                canvas.drawCircle(x + side * unit * 0.32f, y, r, finger)
                drawArrow(canvas, x + side * unit * 0.68f, y, x + side * unit * 1.25f, y)
            }
            Gesture.ROLL -> {
                val box = RectF(x - unit * 0.75f, y - unit * 0.75f, x + unit * 0.75f, y + unit * 0.75f)
                for (start in listOf(20f, 200f)) {
                    val a = start * PI / 180
                    canvas.drawCircle(x + (cos(a) * unit * 0.75).toFloat(), y + (sin(a) * unit * 0.75).toFloat(), r, finger)
                    canvas.drawArc(box, start + 28, 75f, false, arrow)
                    val end = (start + 103) * PI / 180
                    drawHead(canvas, x + (cos(end) * unit * 0.75).toFloat(), y + (sin(end) * unit * 0.75).toFloat(), end + PI / 2)
                }
            }
        }
    }

    private fun drawResult(canvas: Canvas, g: Gesture, x: Float, y: Float, unit: Float) {
        val after = GuideCube().apply { apply(g.result) }
        val size = unit * 0.5f
        drawCube(canvas, after, x, y, size, unit * 3)
        drawGhost(canvas, x, y, size)
    }

    /** 操作中: 指の動きに合わせて動く立方体と、効いている操作の名前。 */
    fun drawLive(canvas: Canvas, cube: GuideCube, label: String, x: Float, y: Float, size: Float) {
        drawCube(canvas, cube, x, y, size, size * 4)
        drawGhost(canvas, x, y, size)
        canvas.drawText(label, x, y + size * 3.4f, title)
    }

    /** 操作中の指の位置。2本指では触れ始めの位置も残し、広げ具合やひねりが分かるようにする。 */
    fun drawTouches(canvas: Canvas, start: List<Touch>, now: List<Touch>) {
        fun px(v: Double) = (v * density).toFloat()
        if (now.size == 2 && start.size == 2) {
            canvas.drawLine(px(start[0].x), px(start[0].y), px(start[1].x), px(start[1].y), ghost)
            canvas.drawLine(px(now[0].x), px(now[0].y), px(now[1].x), px(now[1].y), fingerStart)
            start.forEach { canvas.drawCircle(px(it.x), px(it.y), 26 * density, ghost) }
        }
        now.forEach { canvas.drawCircle(px(it.x), px(it.y), 26 * density, finger) }
    }

    private fun drawCube(canvas: Canvas, cube: GuideCube, x: Float, y: Float, size: Float, span: Float) {
        for (face in cube.visibleFaces()) {
            trace(face, x + (cube.x * span).toFloat(), y - (cube.y * span).toFloat(), size * cube.scale.toFloat())
            // 左上手前から光が当たっているように塗り、向きを見分けやすくする
            val n = face.normal
            val light = (0.45 + 0.55 * (n[0] * -0.3 + n[1] * 0.75 + n[2] * 0.5).coerceIn(0.0, 1.0)).toFloat()
            fill.color = Color.rgb((79 * light).toInt(), (195 * light).toInt(), (247 * light).toInt())
            canvas.drawPath(path, fill)
            canvas.drawPath(path, edge)
        }
    }

    /** 動かす前の姿。 */
    private fun drawGhost(canvas: Canvas, x: Float, y: Float, size: Float) {
        for (face in before.visibleFaces()) {
            trace(face, x, y, size)
            canvas.drawPath(path, ghost)
        }
    }

    private fun trace(face: GuideCube.Face, x: Float, y: Float, size: Float) {
        path.rewind()
        face.corners.forEachIndexed { i, c ->
            val px = x + (c[0] * size).toFloat()
            val py = y - (c[1] * size).toFloat()
            if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
        }
        path.close()
    }

    private fun drawArrow(canvas: Canvas, x1: Float, y1: Float, x2: Float, y2: Float) {
        canvas.drawLine(x1, y1, x2, y2, arrow)
        drawHead(canvas, x2, y2, atan2(y2 - y1, x2 - x1).toDouble())
    }

    private fun drawHead(canvas: Canvas, x: Float, y: Float, angle: Double) {
        val length = 7 * density
        for (side in listOf(-1, 1)) {
            val a = angle + PI + side * 0.6
            canvas.drawLine(x, y, x + (cos(a) * length).toFloat(), y + (sin(a) * length).toFloat(), arrow)
        }
    }

    private fun line(c: Int, dp: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = c
        style = Paint.Style.STROKE
        strokeWidth = dp * density
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    private fun text(c: Int, dp: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = c
        textSize = dp * density
        textAlign = Paint.Align.CENTER
    }
}
