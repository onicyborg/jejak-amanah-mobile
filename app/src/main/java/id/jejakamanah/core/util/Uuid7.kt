package id.jejakamanah.core.util

import java.security.SecureRandom

private val random = SecureRandom()

/** UUIDv7 (RFC 9562): 48 bit waktu ms + acak. Dibuat di HP agar sinkron offline idempoten (FR-BOX-002). */
fun uuid7(nowMs: Long = System.currentTimeMillis()): String {
    val b = ByteArray(16)
    random.nextBytes(b)
    for (i in 0 until 6) b[i] = (nowMs ushr (8 * (5 - i))).toByte()
    b[6] = ((b[6].toInt() and 0x0F) or 0x70).toByte()
    b[8] = ((b[8].toInt() and 0x3F) or 0x80).toByte()
    val hex = b.joinToString("") { "%02x".format(it) }
    return "${hex.substring(0, 8)}-${hex.substring(8, 12)}-${hex.substring(12, 16)}-${hex.substring(16, 20)}-${hex.substring(20)}"
}
