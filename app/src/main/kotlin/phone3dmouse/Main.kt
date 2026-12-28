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
        text.toIntOrNull()?.takeIf { it in 1..65535 } ?: fail(tr("ポート番号が正しくありません: $text", "Invalid port number: $text"))
    } ?: DEFAULT_PORT
    val folder = File(System.getProperty("user.home"), ".phone3dmouse")
    val guard = PinGuard.load(File(folder, "pin.txt"))
    val userProfiles = File(folder, "profiles.properties")
    val profiles = try {
        Profiles.load(userProfiles)
    } catch (e: IllegalArgumentException) {
        fail(tr("設定ファイルに誤りがあります: ${e.message}\n  $userProfiles", "There is a mistake in the settings file: ${e.message}\n  $userProfiles"))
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
            tr(
                "起動できませんでした。Phone3DMouseが既に起動していないか確認してください。\n" +
                    "  (ポート $port または $PLUGIN_PORT が使用中です: ${e.message})",
                "Could not start. Check whether Phone3DMouse is already running.\n" +
                    "  (Port $port or $PLUGIN_PORT is in use: ${e.message})",
            )
        )
    }

    showGuide(port, guard.pin)
    Thread.currentThread().join()
}

private fun showGuide(port: Int, pin: String) {
    val addresses = localAddresses()
    println()
    println(tr("  Phone3DMouse を起動しました", "  Phone3DMouse is running"))
    println()
    println("    PIN      : $pin")
    println(tr("    アドレス : ", "    Address  : ") + addresses.joinToString(" / ") { "$it:$port" }.ifEmpty { tr("(なし)", "(none)") })
    println()
    if (addresses.isEmpty()) {
        println(tr("  PCがネットワークにつながっていません。Wi-Fiなどにつないで、起動し直してください。", "  This PC is not on a network. Connect it to Wi-Fi or Ethernet, then start Phone3DMouse again."))
    } else if (port == DEFAULT_PORT) {
        println(tr("  1. スマホを、このPCと同じWi-Fiにつなぐ", "  1. Connect your phone to the same Wi-Fi network as this PC"))
        println(tr("  2. スマホのPhone3DMouseアプリの「設定」で「PCを探す」を押す", "  2. In the Phone3DMouse app on your phone, open Settings and tap Find PC"))
        println(tr("  3. 上のPINを入力して「保存して接続」を押す", "  3. Enter the PIN above and tap Save and connect"))
    } else {
        println(tr("  スマホのPhone3DMouseアプリの「設定」に、上のアドレスとPINを入力してください。", "  In the Phone3DMouse app on your phone, open Settings and enter the address and PIN above."))
    }
    println()
    println(tr("  使っている間は、この画面を開いたままにしてください。閉じると終了します。", "  Keep this window open while you use Phone3DMouse. Closing it quits the app."))
    println()
}

/** ダブルクリックで起動した場合、すぐ終わると理由を読めないので待つ。 */
private fun fail(message: String): Nothing {
    System.err.println(message)
    println(tr("Enterキーを押すと閉じます。", "Press Enter to close."))
    readlnOrNull()
    exitProcess(1)
}

/** ほかのデバイス用アプリがポートを使っていても、残りの機能は動かす。 */
private fun openSolidCraftBridge(): SolidCraftBridge? = try {
    SolidCraftBridge(SOLIDCRAFT_PORT).apply { start() }
} catch (_: IOException) {
    System.err.println(tr("ポート $SOLIDCRAFT_PORT が使用中のため、SolidCraftには対応せずに起動します。", "Port $SOLIDCRAFT_PORT is in use, so Phone3DMouse is starting without SolidCraft support."))
    null
}

private fun localAddresses(): List<String> = NetworkInterface.getNetworkInterfaces().asSequence()
    .filter { it.isUp && !it.isLoopback }
    .flatMap { it.inetAddresses.asSequence() }
    .filter { it is Inet4Address && it.isSiteLocalAddress }
    .map { it.hostAddress }
    .toList()
