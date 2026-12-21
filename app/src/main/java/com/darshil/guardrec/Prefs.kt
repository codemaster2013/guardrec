package com.darshil.guardrec

import android.content.Context
import android.content.SharedPreferences
import java.security.MessageDigest
import java.util.UUID

/** Small wrapper around SharedPreferences for the PIN, locked apps, recorder options and recovery. */
object Prefs {
    private const val NAME = "guardrec_prefs"
    private const val KEY_PIN_HASH = "pin_hash"
    private const val KEY_PIN_SALT = "pin_salt"
    private const val KEY_LOCKED_APPS = "locked_apps"
    private const val KEY_RECORD_AUDIO = "record_audio"
    private const val KEY_RECORD_HEIGHT = "record_height"
    private const val KEY_RECORD_BITRATE = "record_bitrate"
    private const val KEY_RELOCK_TIMEOUT = "relock_timeout"
    private const val KEY_RECOVERY_HASH = "recovery_hash"
    private const val KEY_RECOVERY_SALT = "recovery_salt"
    private const val KEY_RECOVERY_EMAIL = "recovery_email"
    private const val KEY_SMTP_HOST = "smtp_host"
    private const val KEY_SMTP_PORT = "smtp_port"
    private const val KEY_SMTP_USER = "smtp_user"
    private const val KEY_SMTP_PASS = "smtp_pass"
    private const val KEY_BIOMETRIC = "biometric_enabled"
    private const val KEY_OTP_HASH = "otp_hash"
    private const val KEY_OTP_SALT = "otp_salt"
    private const val KEY_OTP_EXPIRY = "otp_expiry"

    /** Re-lock timeout values, in seconds after the screen turns off. */
    const val RELOCK_NEVER = -1
    const val RELOCK_IMMEDIATELY = 0

    private fun sp(context: Context): SharedPreferences =
        context.getSharedPreferences(NAME, Context.MODE_PRIVATE)

    fun hasPin(context: Context): Boolean = sp(context).getString(KEY_PIN_HASH, null) != null

    fun setPin(context: Context, pin: String) {
        val salt = UUID.randomUUID().toString()
        sp(context).edit()
            .putString(KEY_PIN_SALT, salt)
            .putString(KEY_PIN_HASH, hash(pin, salt))
            .apply()
    }

    fun checkPin(context: Context, pin: String): Boolean {
        val p = sp(context)
        val salt = p.getString(KEY_PIN_SALT, null) ?: return false
        val stored = p.getString(KEY_PIN_HASH, null) ?: return false
        return stored == hash(pin, salt)
    }

    private fun hash(value: String, salt: String): String {
        val md = MessageDigest.getInstance("SHA-256")
        val bytes = md.digest((salt + ":" + value).toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun getLockedApps(context: Context): Set<String> =
        sp(context).getStringSet(KEY_LOCKED_APPS, emptySet())?.toSet() ?: emptySet()

    fun setLockedApps(context: Context, apps: Set<String>) {
        sp(context).edit().putStringSet(KEY_LOCKED_APPS, apps).apply()
    }

    fun getRecordAudio(context: Context): Boolean = sp(context).getBoolean(KEY_RECORD_AUDIO, false)

    fun setRecordAudio(context: Context, enabled: Boolean) {
        sp(context).edit().putBoolean(KEY_RECORD_AUDIO, enabled).apply()
    }

    // --- Recording quality ---

    /** Target video height in pixels: 720 or 1080. */
    fun getRecordHeight(context: Context): Int = sp(context).getInt(KEY_RECORD_HEIGHT, 1080)

    fun setRecordHeight(context: Context, height: Int) {
        sp(context).edit().putInt(KEY_RECORD_HEIGHT, height).apply()
    }

    /** Video encoding bitrate in bits per second. */
    fun getRecordBitrate(context: Context): Int =
        sp(context).getInt(KEY_RECORD_BITRATE, 8_000_000)

    fun setRecordBitrate(context: Context, bitrate: Int) {
        sp(context).edit().putInt(KEY_RECORD_BITRATE, bitrate).apply()
    }

    // --- Lock timeout ---

    /** Seconds after the screen turns off before unlocked apps re-lock. -1 = never. */
    fun getRelockTimeout(context: Context): Int =
        sp(context).getInt(KEY_RELOCK_TIMEOUT, RELOCK_IMMEDIATELY)

    fun setRelockTimeout(context: Context, seconds: Int) {
        sp(context).edit().putInt(KEY_RELOCK_TIMEOUT, seconds).apply()
    }

    // --- Recovery password ---

    fun hasRecoveryPassword(context: Context): Boolean =
        sp(context).getString(KEY_RECOVERY_HASH, null) != null

    fun setRecoveryPassword(context: Context, password: String) {
        val salt = UUID.randomUUID().toString()
        sp(context).edit()
            .putString(KEY_RECOVERY_SALT, salt)
            .putString(KEY_RECOVERY_HASH, hash(password, salt))
            .apply()
    }

    fun checkRecoveryPassword(context: Context, password: String): Boolean {
        val p = sp(context)
        val salt = p.getString(KEY_RECOVERY_SALT, null) ?: return false
        val stored = p.getString(KEY_RECOVERY_HASH, null) ?: return false
        return stored == hash(password, salt)
    }

    // --- Recovery email / SMTP ---

    fun getRecoveryEmail(context: Context): String =
        sp(context).getString(KEY_RECOVERY_EMAIL, "") ?: ""

    fun setRecoveryEmail(context: Context, email: String) {
        sp(context).edit().putString(KEY_RECOVERY_EMAIL, email).apply()
    }

    fun getSmtpHost(context: Context): String = sp(context).getString(KEY_SMTP_HOST, "") ?: ""

    fun setSmtpHost(context: Context, host: String) {
        sp(context).edit().putString(KEY_SMTP_HOST, host).apply()
    }

    fun getSmtpPort(context: Context): Int = sp(context).getInt(KEY_SMTP_PORT, 587)

    fun setSmtpPort(context: Context, port: Int) {
        sp(context).edit().putInt(KEY_SMTP_PORT, port).apply()
    }

    fun getSmtpUser(context: Context): String = sp(context).getString(KEY_SMTP_USER, "") ?: ""

    fun setSmtpUser(context: Context, user: String) {
        sp(context).edit().putString(KEY_SMTP_USER, user).apply()
    }

    fun getSmtpPass(context: Context): String = sp(context).getString(KEY_SMTP_PASS, "") ?: ""

    fun setSmtpPass(context: Context, pass: String) {
        sp(context).edit().putString(KEY_SMTP_PASS, pass).apply()
    }

    fun isEmailOtpConfigured(context: Context): Boolean =
        getRecoveryEmail(context).isNotBlank() &&
            getSmtpHost(context).isNotBlank() &&
            getSmtpUser(context).isNotBlank() &&
            getSmtpPass(context).isNotBlank()

    // --- Fingerprint ---

    fun isBiometricEnabled(context: Context): Boolean =
        sp(context).getBoolean(KEY_BIOMETRIC, false)

    fun setBiometricEnabled(context: Context, enabled: Boolean) {
        sp(context).edit().putBoolean(KEY_BIOMETRIC, enabled).apply()
    }

    // --- One-time code (email OTP) ---

    fun setOtp(context: Context, code: String, ttlMillis: Long) {
        val salt = UUID.randomUUID().toString()
        sp(context).edit()
            .putString(KEY_OTP_SALT, salt)
            .putString(KEY_OTP_HASH, hash(code, salt))
            .putLong(KEY_OTP_EXPIRY, System.currentTimeMillis() + ttlMillis)
            .apply()
    }

    fun checkOtp(context: Context, code: String): Boolean {
        val p = sp(context)
        val salt = p.getString(KEY_OTP_SALT, null) ?: return false
        val stored = p.getString(KEY_OTP_HASH, null) ?: return false
        val expiry = p.getLong(KEY_OTP_EXPIRY, 0L)
        if (System.currentTimeMillis() > expiry) return false
        return stored == hash(code, salt)
    }

    fun clearOtp(context: Context) {
        sp(context).edit()
            .remove(KEY_OTP_HASH)
            .remove(KEY_OTP_SALT)
            .remove(KEY_OTP_EXPIRY)
            .apply()
    }

    /** Removes the PIN, recovery settings and every locked app. */
    fun clearAll(context: Context) {
        sp(context).edit().clear().apply()
    }
}
