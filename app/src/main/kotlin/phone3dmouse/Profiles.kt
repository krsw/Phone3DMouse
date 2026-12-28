package phone3dmouse

import java.io.File
import java.util.Properties

enum class Button { LEFT, MIDDLE, RIGHT }

/** 修飾キーを押しながらのドラッグ。modifiers は仮想キーコード。 */
data class Drag(val modifiers: List<Int>, val button: Button)

/** 同時押しするキーの並び (最後が主キー)。 */
typealias Chord = List<Int>

data class Profile(
    val orbit: Drag,
    val pan: Drag,
    val invertWheel: Boolean,
    val speed: Double,
    val views: Map<View, List<Chord>>,
)

object Profiles {
    private val named = mapOf("shift" to 0x10, "ctrl" to 0x11, "alt" to 0x12, "home" to 0x24, "esc" to 0x1B)

    fun load(userFile: File): Map<String, Profile> {
        val props = Properties()
        Profiles::class.java.getResourceAsStream("/profiles.properties")!!
            .reader().use(props::load)
        if (userFile.exists()) userFile.reader().use(props::load)
        return parse(props)
    }

    fun parse(props: Properties): Map<String, Profile> {
        val all = props.stringPropertyNames().associate { it.lowercase() to props.getProperty(it).trim().lowercase() }
        val apps = all.keys.filter { it.endsWith(".orbit") }.map { it.removeSuffix(".orbit") }
        return apps.associateWith { app ->
            fun value(key: String) = all["$app.$key"]
            Profile(
                orbit = drag(value("orbit")!!),
                pan = drag(requireNotNull(value("pan")) { tr("$app.pan がありません", "$app.pan is missing") }),
                invertWheel = value("zoom") == "wheel-",
                speed = value("speed")?.let { requireNotNull(it.toDoubleOrNull()) { tr("$app.speed が数字ではありません: $it", "$app.speed is not a number: $it") } } ?: 1.0,
                views = View.entries.mapNotNull { v ->
                    value("view.${v.id}")?.let { keys -> v to keys.split(Regex("\\s+")).map(::chord) }
                }.toMap(),
            )
        }
    }

    private fun drag(text: String): Drag {
        val parts = text.split('+')
        return Drag(parts.dropLast(1).map(::key), button(parts.last()))
    }

    private fun button(name: String): Button = Button.entries.find { it.name == name.uppercase() }
        ?: throw IllegalArgumentException(tr("不明なボタン名: $name", "Unknown button name: $name"))

    private fun chord(text: String): Chord = text.split('+').map(::key)

    private fun key(name: String): Int = named[name]
        ?: Regex("f(\\d{1,2})").matchEntire(name)?.let { 0x6F + it.groupValues[1].toInt() }
        ?: Regex("num(\\d)").matchEntire(name)?.let { 0x60 + it.groupValues[1].toInt() }
        ?: name.singleOrNull()?.takeIf { it in 'a'..'z' || it in '0'..'9' }?.uppercaseChar()?.code
        ?: throw IllegalArgumentException(tr("不明なキー名: $name", "Unknown key name: $name"))
}
