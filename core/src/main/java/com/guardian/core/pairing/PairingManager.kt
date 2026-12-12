package com.guardian.core.pairing

import android.graphics.Bitmap
import android.graphics.Color
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import java.security.SecureRandom

/**
 * Temporary pairing codes. A code is 6 digits, expires after
 * [EXPIRY_MILLIS], and pairing only completes after approval on both
 * devices (enforced in the UI flow and in Firestore rules).
 * The clock is injected so expiry logic is unit-testable.
 */
class PairingManager(
    private val clock: () -> Long = { System.currentTimeMillis() }
) {
    data class PairingCode(val code: String, val createdAtMillis: Long, val expiresAtMillis: Long) {
        fun isExpired(nowMillis: Long): Boolean = nowMillis >= expiresAtMillis
        fun qrPayload(): String = "guardian-pair:$code"
    }

    private val random = SecureRandom()

    fun generate(): PairingCode {
        val now = clock()
        val code = String.format("%06d", random.nextInt(1_000_000))
        return PairingCode(code, now, now + EXPIRY_MILLIS)
    }

    fun validate(input: String, expected: PairingCode?): Boolean {
        if (expected == null) return false
        if (expected.isExpired(clock())) return false
        val normalized = normalize(input)
        return normalized.length == 6 && normalized == expected.code
    }

    /** Accepts a raw code or a scanned "guardian-pair:123456" QR payload. */
    fun normalize(input: String): String =
        input.trim().removePrefix("guardian-pair:").filter { it.isDigit() }

    fun isWellFormed(input: String): Boolean = normalize(input).length == 6

    fun qrBitmap(payload: String, sizePx: Int = 640): Bitmap {
        val matrix = QRCodeWriter().encode(payload, BarcodeFormat.QR_CODE, sizePx, sizePx)
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        for (x in 0 until sizePx) {
            for (y in 0 until sizePx) {
                bitmap.setPixel(x, y, if (matrix[x, y]) Color.BLACK else Color.WHITE)
            }
        }
        return bitmap
    }

    companion object {
        const val EXPIRY_MILLIS: Long = 10 * 60 * 1000L
    }
}
