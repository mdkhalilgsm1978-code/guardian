package com.guardian.core.pairing

import android.graphics.Bitmap
import android.graphics.Color
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import java.security.SecureRandom

/**
 * Temporary pairing codes (v1.4.0 flow).
 *
 * The PARENT generates a 6-digit code; it is written to Firestore as
 * pairing_codes/{code} with the parent's uid + email and an expiry. The
 * CHILD enters only the parent's email + that code (no parent password,
 * no reverse code shown back to the parent): the child signs in
 * anonymously, validates the code document, and files a pairing request
 * the parent app auto-approves into a device link. Codes expire after
 * [EXPIRY_MILLIS] and are single-use.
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

    /** Parent disconnect / settings PIN code (longer-lived than pairing). */
    fun generateDisconnectCode(): PairingCode {
        val now = clock()
        val code = String.format("%06d", random.nextInt(1_000_000))
        return PairingCode(code, now, now + DISCONNECT_EXPIRY_MILLIS)
    }

    fun normalizeEmail(input: String): String = input.trim().lowercase()

    /**
     * Validates a pairing_codes document as read by the child device.
     * Returns null when valid, else a user-facing reason. [usedByDeviceId]
     * lets the same physical device re-request with its own already-used
     * code (idempotent re-pair) without opening the code to anyone else.
     */
    fun validateRemoteCode(
        enteredEmail: String,
        docParentEmail: String?,
        expiresAtMillis: Long,
        used: Boolean,
        usedByDeviceId: String?,
        thisDeviceId: String
    ): String? = when {
        docParentEmail.isNullOrBlank() ->
            "That code was not found. Ask your parent to generate a new code."
        normalizeEmail(enteredEmail) != normalizeEmail(docParentEmail) ->
            "That code belongs to a different parent email. Check the email and code."
        expiresAtMillis <= clock() ->
            "That code has expired. Ask your parent to generate a new code."
        used && usedByDeviceId != thisDeviceId ->
            "That code was already used. Ask your parent to generate a new code."
        else -> null
    }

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
        /** Disconnect/settings PIN lifetime; parent regenerates after this. */
        const val DISCONNECT_EXPIRY_MILLIS: Long = 30L * 24 * 60 * 60 * 1000
    }
}
