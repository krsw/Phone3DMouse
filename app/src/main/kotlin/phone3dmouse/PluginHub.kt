package phone3dmouse

import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap
import kotlin.concurrent.thread

/** 視点を直接動かせるCADとの接続。app は拡張子なし・小文字の実行ファイル名。 */
interface CadLink {
    fun has(app: String): Boolean
    fun move(app: String, motion: Motion)
    fun show(app: String, view: View)
    fun end(app: String)
}

/**
 * CADのアドインを待ち受ける。同じPC内からのみ接続できる。
 * アドインは最初に「app <exe名>」を送り、以後は視点の動きを1行ずつ受け取る。
 */
class PluginHub(port: Int) : CadLink {
    private val server = ServerSocket(port, 8, InetAddress.getLoopbackAddress())
    private val clients = ConcurrentHashMap<Socket, String>()

    fun start() {
        thread(isDaemon = true, name = "plugin-accept") {
            while (true) {
                val socket = server.accept()
                thread(isDaemon = true, name = "plugin") { serve(socket) }
            }
        }
    }

    override fun has(app: String) = clients.containsValue(app)
    override fun move(app: String, motion: Motion) = send(app, motion.toLine())
    override fun show(app: String, view: View) = send(app, "view ${view.id}")
    override fun end(app: String) = send(app, "end")

    private fun send(app: String, line: String) {
        val data = "$line\n".toByteArray()
        for ((socket, name) in clients) {
            if (name != app) continue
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
            val app = reader.readLine()?.takeIf { it.startsWith("app ") }?.substring(4)?.trim()?.lowercase() ?: return
            clients[socket] = app
            println(tr("アドイン接続: $app", "Add-in connected: $app"))
            while (reader.readLine() != null) Unit
        } catch (_: IOException) {
        } finally {
            clients.remove(socket)?.let { println(tr("アドイン切断: $it", "Add-in disconnected: $it")) }
            socket.close()
        }
    }
}
