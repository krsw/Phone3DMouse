package phone3dmouse

import kotlin.math.hypot

/**
 * 1フレーム分の視点の動き。画面座標系で「モデルがどう動いて見えるか」を表す。
 *  tx, ty: 右・上への移動 (画面の高さを1とする割合)
 *  tz    : 拡大 (倍率の自然対数。正で拡大)
 *  rx, ry, rz: 右向き・上向き・手前向きの軸まわりの回転 (ラジアン)
 */
data class Motion(
    val tx: Double, val ty: Double, val tz: Double,
    val rx: Double, val ry: Double, val rz: Double,
) {
    val pan get() = hypot(tx, ty)
    val orbit get() = hypot(rx, ry)
    val zoom get() = kotlin.math.abs(tz)

    fun toLine() = "m $tx $ty $tz $rx $ry $rz"
}

enum class View { FRONT, BACK, LEFT, RIGHT, TOP, BOTTOM, ISO, FIT;
    val id get() = name.lowercase()
}

sealed interface Message {
    data class Hello(val pin: String) : Message
    data class Move(val motion: Motion) : Message
    data class ShowView(val view: View) : Message
    data object End : Message
}

/** 不正な行は null。値は暴走防止のため1フレームとして妥当な範囲に丸める。 */
fun parseMessage(line: String): Message? {
    val p = line.trim().split(' ')
    return when (p[0]) {
        "hello" -> p.getOrNull(1)?.let { Message.Hello(it) }
        "end" -> Message.End
        "view" -> View.entries.find { it.id == p.getOrNull(1) }?.let { Message.ShowView(it) }
        "m" -> {
            if (p.size != 7) return null
            val v = p.drop(1).map { s ->
                s.toDoubleOrNull()?.takeIf { it.isFinite() }?.coerceIn(-1.0, 1.0) ?: return null
            }
            Message.Move(Motion(v[0], v[1], v[2], v[3], v[4], v[5]))
        }
        else -> null
    }
}
