package phone3dmouse

import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** 最前面のアプリに応じて、アドインかマウス代行のどちらかへ振り分ける。処理はすべて1本のスレッドで行う。 */
class Router(private val links: List<CadLink>, private val profiles: Map<String, Profile>) {
    private enum class Route { PLUGIN, MOUSE, NONE }
    private data class Target(val route: Route, val window: Foreground?)

    private val executor = Executors.newSingleThreadScheduledExecutor { Thread(it, "router").apply { isDaemon = true } }
    private val mouse = MouseEmulator(Windows)
    private val listeners = CopyOnWriteArrayList<(String) -> Unit>()
    private var target = Target(Route.NONE, null)
    private var checkedAt = 0L

    @Volatile
    var status = "app - none"
        private set

    fun start() {
        executor.scheduleWithFixedDelay({ guarded { refresh(); mouse.tick() } }, 0, 50, TimeUnit.MILLISECONDS)
    }

    fun onStatus(listener: (String) -> Unit): AutoCloseable {
        listeners += listener
        return AutoCloseable { listeners -= listener }
    }

    fun handle(message: Message) {
        executor.execute { guarded { dispatch(message) } }
    }

    /** 終了時に、押したままのボタンやキーを残さない。 */
    fun close() {
        runCatching { executor.submit { mouse.release() }.get(1, TimeUnit.SECONDS) }
    }

    private fun dispatch(message: Message) {
        refresh()
        val window = target.window
        val app = window?.exe ?: return
        when (target.route) {
            Route.PLUGIN -> {
                val link = links.find { it.has(app) } ?: return
                when (message) {
                    is Message.Move -> link.move(app, message.motion)
                    is Message.ShowView -> link.show(app, message.view)
                    Message.End -> link.end(app)
                    is Message.Hello -> Unit
                }
            }
            Route.MOUSE -> when (message) {
                is Message.Move -> mouse.move(message.motion, profiles.getValue(app), window.area)
                is Message.ShowView -> mouse.show(message.view, profiles.getValue(app))
                Message.End -> mouse.release()
                is Message.Hello -> Unit
            }
            Route.NONE -> Unit
        }
    }

    private fun refresh() {
        val now = System.currentTimeMillis()
        if (now - checkedAt < 100) return
        checkedAt = now
        val window = Windows.foreground()
        val route = when {
            window == null -> Route.NONE
            links.any { it.has(window.exe) } -> Route.PLUGIN
            window.exe in profiles -> Route.MOUSE
            else -> Route.NONE
        }
        if (window?.exe != target.window?.exe || route != target.route) {
            if (target.route == Route.MOUSE) mouse.release()
            status = "app ${window?.exe?.replace(' ', '_') ?: "-"} ${route.name.lowercase()}"
            listeners.forEach { it(status) }
        }
        target = Target(route, window)
    }

    private fun guarded(block: () -> Unit) {
        try {
            block()
        } catch (e: Exception) { // 例外で定期処理が止まるのを防ぐ
            System.err.println(tr("処理エラー: $e", "Error: $e"))
        }
    }
}
