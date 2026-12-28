package phone3dmouse

import io.ktor.server.application.*
import io.ktor.server.engine.*
import io.ktor.server.netty.Netty
import io.ktor.server.routing.*
import io.ktor.server.websocket.*
import io.ktor.websocket.*
import kotlinx.coroutines.withTimeoutOrNull
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.time.Duration
import kotlin.concurrent.thread

/** スマホからの接続を受け付ける。 */
fun createServer(port: Int, guard: PinGuard, router: Router): ApplicationEngine =
    embeddedServer(Netty, port = port) {
        install(WebSockets) {
            pingPeriod = Duration.ofSeconds(5)
            timeout = Duration.ofSeconds(10)
            maxFrameSize = 1024
        }
        routing {
            webSocket("/ws") {
                // ブラウザは必ず Origin を付ける。悪意あるWebページからの接続を断つ
                if (call.request.headers["Origin"] != null) {
                    return@webSocket close(CloseReason(CloseReason.Codes.VIOLATED_POLICY, "origin"))
                }
                val hello = withTimeoutOrNull(5_000) { (incoming.receiveCatching().getOrNull() as? Frame.Text)?.readText() }
                val pin = (hello?.let(::parseMessage) as? Message.Hello)?.pin
                if (pin == null || !guard.check(pin)) {
                    if (guard.locked) println(tr("PINの間違いが続いたため、1分間接続を受け付けません", "Too many wrong PINs. Connections are blocked for 1 minute."))
                    send(if (guard.locked) "denied locked" else "denied")
                    return@webSocket close(CloseReason(CloseReason.Codes.VIOLATED_POLICY, "pin"))
                }
                println(tr("スマホ接続", "Phone connected"))
                send("ok")
                val subscription = router.onStatus { outgoing.trySend(Frame.Text(it)) }
                try {
                    send(router.status)
                    for (frame in incoming) {
                        if (frame is Frame.Text) parseMessage(frame.readText())?.let(router::handle)
                    }
                } finally {
                    subscription.close()
                    router.handle(Message.End)
                    println(tr("スマホ切断", "Phone disconnected"))
                }
            }
        }
    }

/** スマホの「PCを探す」に応答する。 */
fun startDiscovery(port: Int) {
    val socket = DatagramSocket(port)
    val name = runCatching { InetAddress.getLocalHost().hostName }.getOrDefault("PC")
    val reply = "PHONE3DMOUSE $port $name".toByteArray()
    thread(isDaemon = true, name = "discovery") {
        val packet = DatagramPacket(ByteArray(64), 64)
        while (true) {
            packet.length = 64
            runCatching {
                socket.receive(packet)
                if (String(packet.data, 0, packet.length) == "PHONE3DMOUSE?") {
                    socket.send(DatagramPacket(reply, reply.size, packet.socketAddress))
                }
            }
        }
    }
}
