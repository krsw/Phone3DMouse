package phone3dmouse.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GuideCubeTest {
    /** 画面で手前に見えている点が、操作でどちらへ動くか。 */
    private fun shift(m: Motion, point: (GuideCube) -> DoubleArray): List<Double> {
        val cube = GuideCube()
        val p = point(cube)
        val from = cube.rotate(p)
        cube.apply(m)
        return cube.rotate(p).zip(from) { a, b -> a - b }
    }

    /** 回転後に画面の指定方向を向くモデル上の点 (回転行列の転置を掛ける)。 */
    private fun facing(x: Double, y: Double, z: Double): (GuideCube) -> DoubleArray = { cube ->
        val axes = listOf(doubleArrayOf(1.0, 0.0, 0.0), doubleArrayOf(0.0, 1.0, 0.0), doubleArrayOf(0.0, 0.0, 1.0))
        DoubleArray(3) { i -> cube.rotate(axes[i]).let { it[0] * x + it[1] * y + it[2] * z } }
    }

    @Test
    fun `turns the same way as the CAD model`() {
        assertTrue(shift(Motion(ry = 0.2), facing(0.0, 0.0, 1.0))[0] > 0.1)
        assertTrue(shift(Motion(rx = 0.2), facing(0.0, 0.0, 1.0))[1] < -0.1)
        assertTrue(shift(Motion(rz = 0.2), facing(1.0, 0.0, 0.0))[1] > 0.1)
    }

    @Test
    fun `stays visible however long the gesture lasts`() {
        val cube = GuideCube()
        repeat(1000) { cube.apply(Motion(tx = 0.1, ty = -0.1, tz = 0.1, rx = 0.03, ry = 0.05)) }
        assertEquals(0.2, cube.x, 1e-9)
        assertEquals(-0.2, cube.y, 1e-9)
        assertEquals(1.5, cube.scale, 1e-9)
        assertTrue(cube.visibleFaces().size in 1..3)
    }
}
