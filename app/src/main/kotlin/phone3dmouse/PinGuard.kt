package phone3dmouse

import java.io.File
import java.security.SecureRandom

/** 同じLAN内の他人にPCを操作されないためのPIN。初回に作って保存する。 */
class PinGuard(val pin: String, private val now: () -> Long = System::currentTimeMillis) {
    private var failures = 0
    private var lockedUntil = 0L

    /** 間違いが続いたため、正しいPINも受け付けない状態。 */
    val locked: Boolean
        @Synchronized get() = now() < lockedUntil

    @Synchronized
    fun check(candidate: String): Boolean {
        if (locked) return false
        if (candidate == pin) {
            failures = 0
            return true
        }
        if (++failures >= 5) { // 総当たり対策
            failures = 0
            lockedUntil = now() + 60_000
        }
        return false
    }

    companion object {
        fun load(file: File): PinGuard {
            val saved = file.takeIf { it.exists() }?.readText()?.trim()?.takeIf { it.matches(Regex("\\d{6}")) }
            val pin = saved ?: "%06d".format(SecureRandom().nextInt(1_000_000)).also {
                file.parentFile.mkdirs()
                file.writeText(it)
            }
            return PinGuard(pin)
        }
    }
}
