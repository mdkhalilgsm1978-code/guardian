package com.guardian.core

import com.guardian.core.logic.AccessControl
import com.guardian.core.logic.Format
import com.guardian.core.logic.ScreenTimeCalculator
import com.guardian.core.pairing.PairingManager
import com.guardian.core.security.PasswordHasher
import com.guardian.core.security.PinManager
import com.guardian.core.security.VaultCrypto
import com.guardian.core.update.UpdateChecker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GuardianLogicTest {

    @Test
    fun passwordHashVerifiesAndRejectsWrongPassword() {
        val salt = PasswordHasher.generateSalt()
        val hash = PasswordHasher.hash("correct horse battery staple", salt)
        assertTrue(PasswordHasher.verify("correct horse battery staple", salt, hash))
        assertFalse(PasswordHasher.verify("wrong password", salt, hash))
        assertFalse(PasswordHasher.verify("correct horse battery staple", "", hash))
    }

    @Test
    fun pinFormatAndVerification() {
        assertTrue(PinManager.isValidPinFormat("1234"))
        assertTrue(PinManager.isValidPinFormat("12345678"))
        assertFalse(PinManager.isValidPinFormat("123"))
        assertFalse(PinManager.isValidPinFormat("12ab"))
        val salt = PinManager.newSalt()
        val hash = PinManager.hashPin("2468", salt)
        assertTrue(PinManager.verifyPin("2468", salt, hash))
        assertFalse(PinManager.verifyPin("1357", salt, hash))
    }

    @Test
    fun pairingCodeExpiresAfterTenMinutes() {
        var now = 1_000_000L
        val manager = PairingManager(clock = { now })
        val code = manager.generate()
        assertEquals(6, code.code.length)
        assertTrue(manager.validate(code.code, code))
        assertTrue(manager.validate("guardian-pair:${code.code}", code))
        now += PairingManager.EXPIRY_MILLIS + 1
        assertFalse(manager.validate(code.code, code))
        assertFalse(manager.validate("000000", null))
        assertTrue(manager.isWellFormed("123456"))
        assertFalse(manager.isWellFormed("12345"))
    }

    @Test
    fun screenTimeTotalsAndLimits() {
        val entries = listOf(
            ScreenTimeCalculator.UsageEntry("com.a", 60 * 60_000L, 0L),
            ScreenTimeCalculator.UsageEntry("com.b", 30 * 60_000L, 0L),
            ScreenTimeCalculator.UsageEntry("com.a", 15 * 60_000L, 86_400_000L)
        )
        assertEquals(105L, ScreenTimeCalculator.totalMinutes(entries))
        assertEquals(90L, ScreenTimeCalculator.dailyMinutes(entries)[0L])
        assertEquals(75L, ScreenTimeCalculator.perAppMinutes(entries)["com.a"])
        assertTrue(ScreenTimeCalculator.isOverLimit(180, 180))
        assertFalse(ScreenTimeCalculator.isOverLimit(179, 180))
        assertEquals(30L, ScreenTimeCalculator.remainingMinutes(150, 180))
        assertEquals(0.5f, ScreenTimeCalculator.percentOfLimit(90, 180), 0.001f)
    }

    @Test
    fun vaultCryptoRoundTrip() {
        val key = VaultCrypto.generateSoftwareKey()
        val plain = "secret family document".toByteArray(Charsets.UTF_8)
        val encrypted = VaultCrypto.encryptWithKey(plain, key)
        assertFalse(encrypted.contentEquals(plain))
        val decrypted = VaultCrypto.decryptWithKey(encrypted, key)
        assertEquals("secret family document", String(decrypted, Charsets.UTF_8))
    }

    @Test
    fun accessControlRules() {
        val device = AccessControl.DeviceAccess("device-1", "parent-1", paired = true, revoked = false)
        assertTrue(AccessControl.canParentAccess("parent-1", device))
        assertFalse(AccessControl.canParentAccess("parent-2", device))
        assertFalse(AccessControl.canParentAccess("parent-1", device.copy(revoked = true)))
        assertFalse(AccessControl.canParentAccess("parent-1", device.copy(paired = false)))
        assertTrue(AccessControl.canChildReport("device-1", device))
        assertFalse(AccessControl.canChildReport("device-2", device))
    }

    @Test
    fun updateVersionComparison() {
        assertTrue(UpdateChecker.isNewer("v1.4.0", "1.3.0"))
        assertTrue(UpdateChecker.isNewer("1.4.1", "1.4.0"))
        assertTrue(UpdateChecker.isNewer("2.0", "1.9.9"))
        assertFalse(UpdateChecker.isNewer("v1.4.0", "1.4.0"))
        assertFalse(UpdateChecker.isNewer("v1.3.9", "1.4.0"))
        assertFalse(UpdateChecker.isNewer("", "1.4.0"))
    }

    @Test
    fun updateReleaseParsingPicksSignedApk() {
        val json = """
            {"tag_name":"v1.5.0",
             "html_url":"https://github.com/mdkhalilgsm1978-code/safenest/releases/tag/v1.5.0",
             "assets":[
               {"name":"Safenest-debug.apk",
                "browser_download_url":"https://example.com/Safenest-debug.apk"},
               {"name":"Safenest.apk",
                "browser_download_url":"https://example.com/Safenest.apk"}
             ]}
        """.trimIndent()
        val info = UpdateChecker.parseLatestRelease(json)
        assertEquals("v1.5.0", info?.tag)
        assertEquals("1.5.0", info?.version)
        assertEquals("https://example.com/Safenest.apk", info?.apkUrl)
        assertEquals(null, UpdateChecker.parseLatestRelease("{}"))
    }

    @Test
    fun formatHelpers() {
        assertEquals("45m", Format.durationMinutes(45))
        assertEquals("2h", Format.durationMinutes(120))
        assertEquals("2h 15m", Format.durationMinutes(135))
        assertEquals("512 B", Format.bytes(512))
        assertEquals("1.5 KB", Format.bytes(1536))
        assertEquals("just now", Format.relativeTime(1000, 2000))
        assertEquals("5m ago", Format.relativeTime(1000, 1000 + 5 * 60_000L))
        assertEquals("never", Format.relativeTime(0, 123456))
        assertEquals("21:30", Format.clockTime(21, 30))
    }
}
