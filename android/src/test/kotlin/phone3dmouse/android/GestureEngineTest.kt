package phone3dmouse.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.sin

class GestureEngineTest {
    private val engine = GestureEngine()

    private fun pair(cx: Double, cy: Double, radius: Double, angle: Double = 0.0) = listOf(
        Touch(cx - radius * cos(angle), cy - radius * sin(angle)),
        Touch(cx + radius * cos(angle), cy + radius * sin(angle)),
    )

    @Test
    fun `stick keeps rotating while held and stops on release`() {
        engine.update(listOf(Touch(100.0, 100.0)))
        assertTrue(engine.step(0.016).isZero)
        engine.update(listOf(Touch(180.0, 100.0)))
        val first = engine.step(0.016)
        assertTrue(first.ry > 0)
        assertEquals(0.0, first.rx, 1e-9)
        assertEquals(first, engine.step(0.016))
        engine.update(emptyList())
        assertTrue(engine.step(0.016).isZero)
    }

    @Test
    fun `stick ignores tiny movement`() {
        engine.update(listOf(Touch(100.0, 100.0)))
        engine.update(listOf(Touch(103.0, 102.0)))
        assertTrue(engine.step(0.016).isZero)
    }

    @Test
    fun `pad moves only as far as the finger`() {
        engine.stick = false
        engine.update(listOf(Touch(0.0, 0.0)))
        engine.update(listOf(Touch(0.0, 180.0)))
        assertEquals(PI / 2, engine.step(0.016).rx, 1e-9)
        assertTrue(engine.step(0.016).isZero)
    }

    @Test
    fun `pad pinch zooms without panning`() {
        engine.stick = false
        engine.update(pair(200.0, 200.0, 50.0))
        engine.update(pair(200.0, 200.0, 60.0))
        engine.step(0.016)
        engine.update(pair(200.0, 200.0, 120.0))
        val m = engine.step(0.016)
        assertEquals(ln(2.0), m.tz, 1e-9)
        assertEquals(0.0, m.tx, 1e-9)
        assertEquals(0.0, m.rz, 1e-9)
    }

    @Test
    fun `two finger drag up moves model up`() {
        engine.update(pair(200.0, 200.0, 50.0))
        engine.update(pair(200.0, 130.0, 50.0))
        val m = engine.step(0.016)
        assertTrue(m.ty > 0)
        assertEquals(0.0, m.tz, 1e-9)
    }

    @Test
    fun `twist is continuous across 180 degrees and counterclockwise is positive`() {
        engine.stick = false
        var total = 0.0
        engine.update(pair(200.0, 200.0, 50.0))
        for (i in 1..40) {
            engine.update(pair(200.0, 200.0, 50.0, -i * 0.1))
            total += engine.step(0.016).rz
        }
        assertEquals(4.0, total, 0.25)
    }

    @Test
    fun `finger left over from two finger gesture does not orbit`() {
        engine.update(pair(200.0, 200.0, 50.0))
        engine.update(listOf(Touch(150.0, 200.0)))
        engine.update(listOf(Touch(250.0, 200.0)))
        assertTrue(engine.step(0.016).isZero)
    }
}
