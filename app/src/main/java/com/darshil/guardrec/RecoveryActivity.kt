package com.darshil.guardrec

import android.content.Intent
import android.os.Bundle
import android.text.InputType
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Random

/** Lets the user recover a forgotten PIN with a recovery password, email OTP or fingerprint. */
class RecoveryActivity : AppCompatActivity() {

    private lateinit var passwordStatus: TextView
    private lateinit var emailStatus: TextView
    private lateinit var fingerprintStatus: TextView
    private lateinit var passwordInput: EditText
    private lateinit var otpInput: EditText

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_recovery)

        passwordStatus = findViewById(R.id.recoveryPasswordStatus)
        emailStatus = findViewById(R.id.recoveryEmailStatus)
        fingerprintStatus = findViewById(R.id.recoveryFingerprintStatus)
        passwordInput = findViewById(R.id.recoveryPasswordInput)
        otpInput = findViewById(R.id.otpInput)

        findViewById<Button>(R.id.recoveryPasswordButton).setOnClickListener {
            val entered = passwordInput.text.toString()
            if (entered.isBlank()) {
                Toast.makeText(this, R.string.recovery_enter_password, Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            if (Prefs.checkRecoveryPassword(this, entered)) {
                onRecovered()
            } else {
                Toast.makeText(this, R.string.recovery_wrong_password, Toast.LENGTH_SHORT).show()
            }
        }

        findViewById<Button>(R.id.sendOtpButton).setOnClickListener { sendOtp() }
        findViewById<Button>(R.id.verifyOtpButton).setOnClickListener { verifyOtp() }
        findViewById<Button>(R.id.fingerprintButton).setOnClickListener { useFingerprint() }
        findViewById<Button>(R.id.recoveryCancelButton).setOnClickListener { finish() }

        refreshStatus()
    }

    private fun refreshStatus() {
        passwordStatus.text = getString(
            if (Prefs.hasRecoveryPassword(this)) R.string.recovery_password_set
            else R.string.recovery_password_not_set
        )
        emailStatus.text = getString(
            if (Prefs.isEmailOtpConfigured(this)) R.string.recovery_email_set
            else R.string.recovery_email_not_set
        )
        fingerprintStatus.text = getString(
            if (Prefs.isBiometricEnabled(this)) R.string.recovery_fingerprint_set
            else R.string.recovery_fingerprint_not_set
        )
    }

    private fun sendOtp() {
        if (!Prefs.isEmailOtpConfigured(this)) {
            Toast.makeText(this, R.string.recovery_email_not_set, Toast.LENGTH_SHORT).show()
            return
        }
        val code = String.format("%06d", Random().nextInt(1_000_000))
        Prefs.setOtp(this, code, 10 * 60 * 1000L)
        Toast.makeText(this, R.string.recovery_sending_code, Toast.LENGTH_SHORT).show()
        lifecycleScope.launch {
            val ok = withContext(Dispatchers.IO) {
                try {
                    MailSender.sendOtp(
                        host = Prefs.getSmtpHost(this@RecoveryActivity),
                        port = Prefs.getSmtpPort(this@RecoveryActivity),
                        user = Prefs.getSmtpUser(this@RecoveryActivity),
                        pass = Prefs.getSmtpPass(this@RecoveryActivity),
                        to = Prefs.getRecoveryEmail(this@RecoveryActivity),
                        code = code
                    )
                    true
                } catch (_: Exception) {
                    false
                }
            }
            Toast.makeText(
                this@RecoveryActivity,
                if (ok) R.string.recovery_code_sent else R.string.recovery_code_failed,
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private fun verifyOtp() {
        val code = otpInput.text.toString().trim()
        if (code.length != 6) {
            Toast.makeText(this, R.string.recovery_enter_code, Toast.LENGTH_SHORT).show()
            return
        }
        if (Prefs.checkOtp(this, code)) {
            Prefs.clearOtp(this)
            onRecovered()
        } else {
            Toast.makeText(this, R.string.recovery_wrong_code, Toast.LENGTH_SHORT).show()
        }
    }

    private fun useFingerprint() {
        if (!Prefs.isBiometricEnabled(this)) {
            Toast.makeText(this, R.string.recovery_fingerprint_not_set, Toast.LENGTH_SHORT).show()
            return
        }
        val manager = BiometricManager.from(this)
        if (manager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) !=
            BiometricManager.BIOMETRIC_SUCCESS
        ) {
            Toast.makeText(this, R.string.recovery_fingerprint_unavailable, Toast.LENGTH_SHORT).show()
            return
        }
        val prompt = BiometricPrompt(
            this,
            ContextCompat.getMainExecutor(this),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    onRecovered()
                }
            }
        )
        prompt.authenticate(
            BiometricPrompt.PromptInfo.Builder()
                .setTitle(getString(R.string.recovery_fingerprint_title))
                .setSubtitle(getString(R.string.recovery_fingerprint_prompt))
                .setNegativeButtonText(getString(R.string.cancel))
                .build()
        )
    }

    /** Recovery succeeded: let the user choose a new PIN, then return to the caller. */
    private fun onRecovered() {
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 24, 48, 0)
        }
        val newInput = EditText(this).apply {
            hint = getString(R.string.new_pin)
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
        }
        val confirmInput = EditText(this).apply {
            hint = getString(R.string.confirm_pin)
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
        }
        container.addView(newInput)
        container.addView(confirmInput)

        val dialog = AlertDialog.Builder(this)
            .setTitle(R.string.recovery_set_new_pin)
            .setView(container)
            .setCancelable(false)
            .setPositiveButton(R.string.save, null)
            .create()

        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val newPin = newInput.text.toString().trim()
                val confirmPin = confirmInput.text.toString().trim()
                if (newPin.length !in 4..6 || !newPin.all { it.isDigit() }) {
                    Toast.makeText(this, R.string.pin_error_length, Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                if (newPin != confirmPin) {
                    Toast.makeText(this, R.string.pin_error_mismatch, Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                Prefs.setPin(this, newPin)
                Toast.makeText(this, R.string.pin_changed_success, Toast.LENGTH_SHORT).show()
                dialog.dismiss()
                setResult(RESULT_OK, Intent())
                finish()
            }
        }
        dialog.show()
    }
}
