package phone3dmouse

import com.sun.jna.platform.win32.BaseTSD
import com.sun.jna.platform.win32.Kernel32
import com.sun.jna.platform.win32.User32
import com.sun.jna.platform.win32.WinDef
import com.sun.jna.platform.win32.WinNT
import com.sun.jna.platform.win32.WinUser
import com.sun.jna.ptr.IntByReference
import java.io.File

/** 最前面のウィンドウ。exe は拡張子なしの小文字。 */
data class Foreground(val exe: String, val area: Area)

object Windows : InputDevice {
    private val user = User32.INSTANCE

    fun foreground(): Foreground? {
        val hwnd = user.GetForegroundWindow() ?: return null
        val pid = IntByReference()
        user.GetWindowThreadProcessId(hwnd, pid)
        val process = Kernel32.INSTANCE.OpenProcess(WinNT.PROCESS_QUERY_LIMITED_INFORMATION, false, pid.value)
            ?: return null
        val path = try {
            val buffer = CharArray(1024)
            val size = IntByReference(buffer.size)
            if (!Kernel32.INSTANCE.QueryFullProcessImageName(process, 0, buffer, size)) return null
            String(buffer, 0, size.value)
        } finally {
            Kernel32.INSTANCE.CloseHandle(process)
        }
        val r = WinDef.RECT()
        if (!user.GetWindowRect(hwnd, r)) return null
        return Foreground(File(path).nameWithoutExtension.lowercase(), Area(r.left, r.top, r.right, r.bottom))
    }

    override fun cursor(): Point {
        val p = WinDef.POINT()
        user.GetCursorPos(p)
        return Point(p.x, p.y)
    }

    override fun moveTo(p: Point) {
        val left = user.GetSystemMetrics(WinUser.SM_XVIRTUALSCREEN)
        val top = user.GetSystemMetrics(WinUser.SM_YVIRTUALSCREEN)
        val width = user.GetSystemMetrics(WinUser.SM_CXVIRTUALSCREEN)
        val height = user.GetSystemMetrics(WinUser.SM_CYVIRTUALSCREEN)
        // MOVE | VIRTUALDESK | ABSOLUTE。画素の中心を指すよう半画素ずらす
        mouse(
            0x0001 or 0x4000 or 0x8000,
            dx = ((p.x - left) * 65536L + 32768) / width,
            dy = ((p.y - top) * 65536L + 32768) / height,
        )
    }

    override fun button(button: Button, down: Boolean) = mouse(
        when (button) {
            Button.LEFT -> if (down) 0x0002 else 0x0004
            Button.RIGHT -> if (down) 0x0008 else 0x0010
            Button.MIDDLE -> if (down) 0x0020 else 0x0040
        }
    )

    override fun wheel(notches: Int) = mouse(0x0800, data = notches * 120L)

    override fun key(vk: Int, down: Boolean) {
        val input = WinUser.INPUT()
        input.type = WinDef.DWORD(WinUser.INPUT.INPUT_KEYBOARD.toLong())
        input.input.setType("ki")
        input.input.ki.wVk = WinDef.WORD(vk.toLong())
        input.input.ki.wScan = WinDef.WORD(user.MapVirtualKeyEx(vk, 0, null).toLong())
        val extended = if (vk == 0x24) 0x0001 else 0 // Home はテンキーと区別する
        input.input.ki.dwFlags = WinDef.DWORD((extended or if (down) 0 else 0x0002).toLong())
        input.input.ki.time = WinDef.DWORD(0)
        input.input.ki.dwExtraInfo = BaseTSD.ULONG_PTR(0)
        send(input)
    }

    private fun mouse(flags: Int, dx: Long = 0, dy: Long = 0, data: Long = 0) {
        val input = WinUser.INPUT()
        input.type = WinDef.DWORD(WinUser.INPUT.INPUT_MOUSE.toLong())
        input.input.setType("mi")
        input.input.mi.dx = WinDef.LONG(dx)
        input.input.mi.dy = WinDef.LONG(dy)
        input.input.mi.mouseData = WinDef.DWORD(data)
        input.input.mi.dwFlags = WinDef.DWORD(flags.toLong())
        input.input.mi.time = WinDef.DWORD(0)
        input.input.mi.dwExtraInfo = BaseTSD.ULONG_PTR(0)
        send(input)
    }

    private fun send(input: WinUser.INPUT) {
        user.SendInput(WinDef.DWORD(1), arrayOf(input), input.size())
    }
}
