package phone3dmouse

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import java.io.File
import java.util.Properties

class ServerLogicTest {
    private class FakeDevice : InputDevice {
        val log = mutableListOf<String>()
        var at = Point(5, 5)
        override fun cursor() = at
        override fun moveTo(p: Point) { at = p; log += "move" }
        override fun button(button: Button, down: Boolean) { log += "$button ${if (down) "down" else "up"}" }
        override fun key(vk: Int, down: Boolean) { log += "key$vk ${if (down) "down" else "up"}" }
        override fun wheel(notches: Int) { log += "wheel $notches" }
        val actions get() = log.filter { it != "move" }
    }

    private val device = FakeDevice()
    private var time = 0L
    private val mouse = MouseEmulator(device) { time }
    private val profiles = Profiles.load(File("does-not-exist"))
    private val fusion = profiles.getValue("fusion360")
    private val window = Area(0, 0, 1600, 1000)
    private fun motion(tx: Double = 0.0, ty: Double = 0.0, tz: Double = 0.0, rx: Double = 0.0, ry: Double = 0.0) =
        Motion(tx, ty, tz, rx, ry, 0.0)

    @Test
    fun `parses valid lines and rejects broken ones`() {
        assertEquals(Message.Move(Motion(0.1, 0.0, 0.0, 0.0, -0.2, 0.0)), parseMessage("m 0.1 0 0 0 -0.2 0"))
        assertEquals(Message.ShowView(View.TOP), parseMessage("view top"))
        assertEquals(1.0, (parseMessage("m 99 0 0 0 0 0") as Message.Move).motion.tx)
        for (bad in listOf("", "m 1 2", "m NaN 0 0 0 0 0", "m a b c d e f", "view nowhere", "xyz")) assertNull(parseMessage(bad))
    }

    @Test
    fun `orbit drags with modifier then restores cursor`() {
        mouse.move(motion(ry = 0.1), fusion, window)
        assertEquals(listOf("key16 down", "MIDDLE down"), device.actions)
        assertTrue(device.at.x > 788)
        mouse.release()
        assertEquals(listOf("key16 down", "MIDDLE down", "MIDDLE up", "key16 up"), device.actions)
        assertEquals(Point(5, 5), device.at)
    }

    @Test
    fun `releases when motion stops arriving`() {
        mouse.move(motion(tx = 0.01), fusion, window)
        time = 100; mouse.tick()
        assertFalse("MIDDLE up" in device.actions)
        time = 300; mouse.tick()
        assertTrue("MIDDLE up" in device.actions)
    }

    @Test
    fun `long drag stays inside window by regrabbing`() {
        repeat(200) {
            mouse.move(motion(tx = 0.05), fusion, window)
            assertTrue(device.at.x in 0..1600)
        }
        mouse.release()
        assertTrue(device.actions.count { it == "MIDDLE down" } > 1)
        assertEquals(device.actions.count { it == "MIDDLE down" }, device.actions.count { it == "MIDDLE up" })
    }

    @Test
    fun `pan is not interrupted by simultaneous pinch`() {
        mouse.move(motion(tx = 0.02), fusion, window)
        repeat(10) { time += 16; mouse.move(motion(tx = 0.001, tz = 0.1), fusion, window) }
        assertEquals(listOf("MIDDLE down"), device.actions)
    }

    @Test
    fun `zoom direction follows profile`() {
        mouse.move(motion(tz = 0.4), fusion, window)
        assertEquals(listOf("wheel 2"), device.actions)
        mouse.release()
        mouse.move(motion(tz = 0.4), profiles.getValue("sldworks"), window)
        assertEquals("wheel -2", device.actions.last())
    }

    @Test
    fun `view keys and user additions are parsed`() {
        assertEquals(listOf(listOf(0x11, '5'.code)), profiles.getValue("sldworks").views[View.TOP])
        assertEquals(listOf(listOf('V'.code), listOf('F'.code)), profiles.getValue("freecad").views[View.FIT])
        val mine = Profiles.parse(Properties().apply {
            setProperty("MyCad.orbit", "Alt+Right"); setProperty("MyCad.pan", "middle")
        })
        assertEquals(Drag(listOf(0x12), Button.RIGHT), mine.getValue("mycad").orbit)
    }

    @Test
    fun `cap drive delivers the whole distance then rests`() {
        var nanos = 0L
        val drive = CapDrive { nanos }
        assertNull(drive.tick())
        val moved = DoubleArray(6)
        var held = DoubleArray(6)
        var rested = false
        // 60Hzで届く動きを、間隔の揺れる送信で受け渡す
        for (step in 0 until 400) {
            if (step < 100 && step % 2 == 0) drive.add(Motion(0.003, 0.003, 0.01, 0.01, -0.01, 0.01))
            val ms = if (step % 3 == 0) 14 else 8
            for (i in moved.indices) moved[i] += held[i] * ms / 1000.0
            nanos += ms * 1_000_000L
            drive.tick()?.let { held = it; rested = it.all { v -> v == 0.0 } }
            assertTrue(held.all { it in -1.0..1.0 })
        }
        assertTrue(rested)
        // 右・拡大(手前)・上(下の逆)・右手系の回転
        val expected = listOf(0.15 / 0.6, 0.5 / 1.5, -0.15 / 0.6, 0.25, 0.25, 0.25)
        expected.zip(moved.toList()).forEach { (e, m) -> assertEquals(e, m, 1e-3) }
    }

    @Test
    fun `pin locks after repeated failures`() {
        val guard = PinGuard("123456") { time }
        assertTrue(guard.check("123456"))
        repeat(4) { assertFalse(guard.check("000000")) }
        assertFalse(guard.locked)
        assertFalse(guard.check("000000"))
        assertTrue(guard.locked)
        assertFalse(guard.check("123456"))
        time += 60_001
        assertFalse(guard.locked)
        assertTrue(guard.check("123456"))
    }
}
