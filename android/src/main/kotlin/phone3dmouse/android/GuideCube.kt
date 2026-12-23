package phone3dmouse.android

import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt

/** 操作の結果を手元で見せるための立方体。CADのモデルと同じ向きに動く。座標は x:右 y:上 z:手前。 */
class GuideCube {
    class Face(val normal: DoubleArray, val corners: List<DoubleArray>)

    /** 画面高さを1とする位置のずれ。 */
    var x = 0.0
        private set
    var y = 0.0
        private set
    var scale = 1.0
        private set
    private var rotation = START

    fun reset() {
        x = 0.0
        y = 0.0
        scale = 1.0
        rotation = START
    }

    fun apply(m: Motion) {
        // 操作し続けても枠の外へ出たり、見えない大きさになったりしないよう止める
        x = (x + m.tx).coerceIn(-0.2, 0.2)
        y = (y + m.ty).coerceIn(-0.2, 0.2)
        scale = (scale * exp(m.tz)).coerceIn(0.45, 1.5)
        rotation = multiply(turn(m.rx, m.ry, m.rz), rotation)
    }

    /** 手前を向いている面だけを返す。立方体は凸なので、重なり順を考えずに描ける。 */
    fun visibleFaces(): List<Face> = FACES
        .map { f -> Face(rotate(f.normal), f.corners.map(::rotate)) }
        .filter { it.normal[2] > 1e-6 }

    fun rotate(v: DoubleArray) = DoubleArray(3) { r -> (0..2).sumOf { c -> rotation[r * 3 + c] * v[c] } }

    private companion object {
        val START = multiply(turn(0.5, 0.0, 0.0), turn(0.0, -0.6, 0.0))

        val FACES: List<Face> = (0..2).flatMap { axis ->
            listOf(1.0, -1.0).map { side ->
                fun point(u: Double, v: Double) = DoubleArray(3).also {
                    it[axis] = side
                    it[(axis + 1) % 3] = u
                    it[(axis + 2) % 3] = v
                }
                Face(
                    DoubleArray(3).also { it[axis] = side },
                    listOf(point(-1.0, -1.0), point(1.0, -1.0), point(1.0, 1.0), point(-1.0, 1.0)),
                )
            }
        }

        fun turn(rx: Double, ry: Double, rz: Double): DoubleArray {
            val angle = sqrt(rx * rx + ry * ry + rz * rz)
            if (angle < 1e-9) return doubleArrayOf(1.0, 0.0, 0.0, 0.0, 1.0, 0.0, 0.0, 0.0, 1.0)
            val a = rx / angle
            val b = ry / angle
            val c = rz / angle
            val s = sin(angle)
            val k = cos(angle)
            val t = 1 - k
            return doubleArrayOf(
                t * a * a + k, t * a * b - s * c, t * a * c + s * b,
                t * a * b + s * c, t * b * b + k, t * b * c - s * a,
                t * a * c - s * b, t * b * c + s * a, t * c * c + k,
            )
        }

        fun multiply(p: DoubleArray, q: DoubleArray) = DoubleArray(9) { i ->
            (0..2).sumOf { p[i / 3 * 3 + it] * q[it * 3 + i % 3] }
        }
    }
}
