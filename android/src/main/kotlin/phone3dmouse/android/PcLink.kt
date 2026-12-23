package phone3dmouse.android

import android.os.Handler
import android.os.Looper
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.Socket
import java.net.SocketTimeoutException
import java.util.concurrent.TimeUnit
import javax.net.SocketFactory
import kotlin.concurrent.thread

enum class LinkState { OFF, CONNECTING, CONNECTED, DENIED, LOCKED }

data class FoundPc(val address: String, val name: String)

/** PCの受信サーバーとの接続。切れたら自動でつなぎ直す。公開メソッドはUIスレッドから呼ぶ。 */
class PcLink(private val onState: (LinkState) -> Unit, private val onTarget: (app: String, route: String) -> Unit) {
    private val ui = Handler(Looper.getMainLooper())
    private val client = OkHttpClient.Builder()
        .socketFactory(NoDelaySocketFactory)
        .connectTimeout(3, TimeUnit.SECONDS)
        .pingInterval(5, TimeUnit.SECONDS)
        .build()
    private var socket: WebSocket? = null
    private var address = ""
    private var pin = ""
    private var ready = false
    private val retry = Runnable { open() }

    fun connect(address: String, pin: String) {
        disconnect()
        this.address = address
        this.pin = pin
        open()
    }

    fun disconnect() {
        ui.removeCallbacks(retry)
        ready = false
        socket?.close(1000, null)
        socket = null
        onState(LinkState.OFF)
    }

    fun send(line: String) {
        val s = socket ?: return
        // 回線が詰まったら古い動きを溜めずに捨てる (あとから一気に動くのを防ぐ)
        if (ready && (s.queueSize() < 2_000 || !line.startsWith("m "))) s.send(line)
    }

    private fun open() {
        val request = try {
            Request.Builder().url("http://$address/ws").build()
        } catch (_: IllegalArgumentException) {
            onState(LinkState.OFF)
            return
        }
        onState(LinkState.CONNECTING)
        socket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                webSocket.send("hello $pin")
            }

            override fun onMessage(webSocket: WebSocket, text: String) = onUi(webSocket) {
                val parts = text.split(' ')
                when (parts[0]) {
                    "ok" -> { ready = true; onState(LinkState.CONNECTED) }
                    "denied" -> { disconnect(); onState(if (parts.size > 1) LinkState.LOCKED else LinkState.DENIED) }
                    "app" -> if (parts.size == 3) onTarget(parts[1], parts[2])
                }
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                webSocket.close(1000, null)
                lost(webSocket)
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) = lost(webSocket)
        })
    }

    private fun lost(from: WebSocket) = onUi(from) {
        ready = false
        socket = null
        onState(LinkState.CONNECTING)
        ui.postDelayed(retry, 2_000)
    }

    /** 古い接続からの遅れた通知は無視する。 */
    private fun onUi(from: WebSocket, block: () -> Unit) {
        ui.post { if (from === socket) block() }
    }

    /** 同じネットワークで受信サーバーを探す。結果はUIスレッドに返る。 */
    fun discover(port: Int, onFound: (List<FoundPc>) -> Unit) {
        thread {
            val found = linkedSetOf<FoundPc>()
            runCatching {
                DatagramSocket().use { s ->
                    s.broadcast = true
                    s.soTimeout = 300
                    val question = "PHONE3DMOUSE?".toByteArray()
                    repeat(4) {
                        for (target in broadcastAddresses()) {
                            runCatching { s.send(DatagramPacket(question, question.size, target, port)) }
                        }
                        try {
                            while (true) {
                                val packet = DatagramPacket(ByteArray(256), 256)
                                s.receive(packet)
                                val p = String(packet.data, 0, packet.length).split(' ', limit = 3)
                                if (p.size == 3 && p[0] == "PHONE3DMOUSE") {
                                    found += FoundPc("${packet.address.hostAddress}:${p[1]}", p[2])
                                }
                            }
                        } catch (_: SocketTimeoutException) {
                        }
                    }
                }
            }
            ui.post { onFound(found.toList()) }
        }
    }

    private fun broadcastAddresses(): Set<InetAddress> =
        NetworkInterface.getNetworkInterfaces().asSequence()
            .filter { it.isUp && !it.isLoopback }
            .flatMap { it.interfaceAddresses.asSequence() }
            .mapNotNull { it.broadcast }
            .toSet() + InetAddress.getByName("255.255.255.255")

    /** 小さなデータをまとめ送りせず即座に送る。 */
    private object NoDelaySocketFactory : SocketFactory() {
        override fun createSocket() = Socket().apply { tcpNoDelay = true }
        override fun createSocket(host: String, port: Int) = Socket(host, port).apply { tcpNoDelay = true }
        override fun createSocket(host: String, port: Int, local: InetAddress, localPort: Int) =
            Socket(host, port, local, localPort).apply { tcpNoDelay = true }
        override fun createSocket(host: InetAddress, port: Int) = Socket(host, port).apply { tcpNoDelay = true }
        override fun createSocket(host: InetAddress, port: Int, local: InetAddress, localPort: Int) =
            Socket(host, port, local, localPort).apply { tcpNoDelay = true }
    }
}
