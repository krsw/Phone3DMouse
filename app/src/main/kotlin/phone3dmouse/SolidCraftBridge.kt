package phone3dmouse

import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlin.math.abs

/**
 * 動いた量を、3Dマウスのキャップの倒し具合 (-1..1) に変換する。
 *
 * SolidCraftは倒し具合に応じた速度で視点を動かすので、溜まった量を短い時間に均して吐き出す。
 * 軸はSolidCraftの仕様どおり x:右 y:手前 z:下。
 */
class CapDrive(private val nanoTime: () -> Long = System::nanoTime) {
    private val pending = DoubleArray(6) // 最大まで倒した状態に換算した秒数
    private var shares = DoubleArray(6)
    private var last = nanoTime()

    @Synchronized
    fun add(m: Motion) {
        val amounts = doubleArrayOf(
            m.tx / PAN, m.tz / ZOOM, -m.ty / PAN,
            m.rx / TURN, m.rz / TURN, -m.ry / TURN,
        )
        for (i in pending.indices) pending[i] = (pending[i] + amounts[i]).coerceIn(-MAX_WAIT, MAX_WAIT)
    }

    /** 送るべき倒し具合。止まっていて送るものがなければ null。全て0なら静止を表す。 */
    @Synchronized
    fun tick(): DoubleArray? {
        val now = nanoTime()
        val elapsed = (now - last) / 1e9
        last = now
        val wasMoving = shares.any { it != 0.0 }
        // 前回送った倒し具合は今まで効いていたので、その分を差し引く
        for (i in pending.indices) pending[i] -= shares[i] * elapsed
        if (pending.all { abs(it) < 1e-4 }) {
            pending.fill(0.0)
            shares = DoubleArray(6)
            return if (wasMoving) shares else null
        }
        shares = DoubleArray(6) { (pending[it] / SMOOTH).coerceIn(-1.0, 1.0) }
        return shares
    }

    private companion object {
        // 最大まで倒したとき1秒で動く量 (SolidCraftの標準速度)
        const val TURN = 2.0
        const val PAN = 0.6
        const val ZOOM = 1.5
        const val SMOOTH = 0.04
        const val MAX_WAIT = 0.2 // 指を離したあと動き続けないための上限
    }
}

/**
 * SolidCraftの「navigation bridge」。SolidCraft側から接続してくる。
 * 仕様: https://github.com/tangency-labs/solidcraft/blob/main/docs/3d-mouse.md
 */
class SolidCraftBridge(port: Int) : CadLink {
    private val server = ServerSocket(port, 8, InetAddress.getLoopbackAddress())
    private val clients: MutableSet<Socket> = ConcurrentHashMap.newKeySet()
    private val drive = CapDrive()
    private val sender = Executors.newSingleThreadScheduledExecutor { Thread(it, "solidcraft-send").apply { isDaemon = true } }

    fun start() {
        thread(isDaemon = true, name = "solidcraft-accept") {
            while (true) {
                val socket = server.accept()
                thread(isDaemon = true, name = "solidcraft") { serve(socket) }
            }
        }
        sender.scheduleAtFixedRate({ drive.tick()?.let { broadcast(motionLine(it)) } }, 0, 10, TimeUnit.MILLISECONDS)
    }

    override fun has(app: String) = app == APP && clients.isNotEmpty()

    override fun move(app: String, motion: Motion) = drive.add(motion)

    override fun show(app: String, view: View) = sender.execute { broadcast("""{"t":"view","name":"${view.id}"}""") }

    override fun end(app: String) = Unit // 動きを出し切ると自動で静止を送る

    private fun motionLine(s: DoubleArray): String {
        if (s.all { it == 0.0 }) return """{"t":"rest"}"""
        val names = listOf("tx", "ty", "tz", "rx", "ry", "rz")
        return names.indices.joinToString(",", """{"t":"motion",""", "}") { """"${names[it]}":%.5f""".format(Locale.ROOT, s[it]) }
    }

    private fun broadcast(line: String) {
        val data = "$line\n".toByteArray()
        for (socket in clients) {
            try {
                socket.getOutputStream().write(data)
            } catch (_: IOException) {
                clients.remove(socket)
                socket.close()
            }
        }
    }

    private fun serve(socket: Socket) {
        try {
            socket.tcpNoDelay = true
            val reader = socket.getInputStream().bufferedReader()
            if (reader.readLine()?.contains("\"$APP\"") != true) return
            socket.getOutputStream().write("""{"t":"hello","server":"Phone3DMouse","device":"Phone3DMouse"}""".plus("\n").toByteArray())
            clients += socket
            println(tr("アドイン接続: $APP", "Add-in connected: $APP"))
            while (reader.readLine() != null) Unit
        } catch (_: IOException) {
        } finally {
            if (clients.remove(socket)) println(tr("アドイン切断: $APP", "Add-in disconnected: $APP"))
            socket.close()
        }
    }

    private companion object {
        const val APP = "solidcraft"
    }
}
