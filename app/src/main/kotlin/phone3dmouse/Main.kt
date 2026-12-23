package phone3dmouse

import java.io.File
import java.io.IOException
import java.net.Inet4Address
import java.net.NetworkInterface
import kotlin.system.exitProcess

const val DEFAULT_PORT = 8080 // スマホの「PCを探す」もこの番号を使う
const val PLUGIN_PORT = 47800
const val SOLIDCRAFT_PORT = 8765 // SolidCraftの設定画面の初期値

fun main(args: Array<String>) {
    val port = args.firstOrNull()?.let { text ->
        text.toIntOrNull()?.takeIf { it in 1..65535 } ?: fail("ポート番号が正しくありません: $text")
    } ?: DEFAULT_PORT
    val folder = File(System.getProperty("user.home"), ".phone3dmouse")
    val guard = PinGuard.load(File(folder, "pin.txt"))
    val userProfiles = File(folder, "profiles.properties")
    val profiles = try {
        Profiles.load(userProfiles)
    } catch (e: IllegalArgumentException) {
        fail("設定ファイルに誤りがあります: ${e.message}\n  $userProfiles")
    }

    try {
        val hub = PluginHub(PLUGIN_PORT).apply { start() }
        val router = Router(listOfNotNull(hub, openSolidCraftBridge()), profiles).apply { start() }
        Runtime.getRuntime().addShutdownHook(Thread(router::close))
        val server = createServer(port, guard, router)
        startDiscovery(port)
        server.start(wait = false)
    } catch (e: IOException) {
        fail(
            "起動できませんでした。Phone3DMouseが既に起動していないか確認してください。\n" +
                "  (ポート $port または $PLUGIN_PORT が使用中です: ${e.message})"
        )
    }

    showGuide(port, guard.pin)
    Thread.currentThread().join()
}

private fun showGuide(port: Int, pin: String) {
    val addresses = localAddresses()
    println()
    println("  Phone3DMouse を起動しました")
    println()
    println("    PIN      : $pin")
    println("    アドレス : " + addresses.joinToString(" / ") { "$it:$port" }.ifEmpty { "(なし)" })
    println()
    if (addresses.isEmpty()) {
        println("  PCがネットワークにつながっていません。Wi-Fiなどにつないで、起動し直してください。")
    } else if (port == DEFAULT_PORT) {
        println("  1. スマホを、このPCと同じWi-Fiにつなぐ")
        println("  2. スマホのPhone3DMouseアプリの「設定」で「PCを探す」を押す")
        println("  3. 上のPINを入力して「保存して接続」を押す")
    } else {
        println("  スマホのPhone3DMouseアプリの「設定」に、上のアドレスとPINを入力してください。")
    }
    println()
    println("  使っている間は、この画面を開いたままにしてください。閉じると終了します。")
    println()
}

/** ダブルクリックで起動した場合、すぐ終わると理由を読めないので待つ。 */
private fun fail(message: String): Nothing {
    System.err.println(message)
    println("Enterキーを押すと閉じます。")
    readlnOrNull()
    exitProcess(1)
}

/** ほかのデバイス用アプリがポートを使っていても、残りの機能は動かす。 */
private fun openSolidCraftBridge(): SolidCraftBridge? = try {
    SolidCraftBridge(SOLIDCRAFT_PORT).apply { start() }
} catch (_: IOException) {
    System.err.println("ポート $SOLIDCRAFT_PORT が使用中のため、SolidCraftには対応せずに起動します。")
    null
}

private fun localAddresses(): List<String> = NetworkInterface.getNetworkInterfaces().asSequence()
    .filter { it.isUp && !it.isLoopback }
    .flatMap { it.inetAddresses.asSequence() }
    .filter { it is Inet4Address && it.isSiteLocalAddress }
    .map { it.hostAddress }
    .toList()
