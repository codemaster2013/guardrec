package com.darshil.guardrec

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.biometric.BiometricManager
import androidx.fragment.app.Fragment

class AppLockFragment : Fragment() {

    private lateinit var pinStatus: TextView
    private lateinit var serviceStatus: TextView
    private lateinit var appsContainer: LinearLayout
    private lateinit var emptyApps: TextView
    private lateinit var relockSpinner: Spinner
    private lateinit var recoverySummary: TextView

    private val relockLabels = listOf(
        "Immediately",
        "After 1 minute",
        "After 5 minutes",
        "After 15 minutes",
        "Never"
    )
    private val relockValues = listOf(
        Prefs.RELOCK_IMMEDIATELY,
        60,
        300,
        900,
        Prefs.RELOCK_NEVER
    )

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View = inflater.inflate(R.layout.fragment_app_lock, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        pinStatus = view.findViewById(R.id.pinStatus)
        serviceStatus = view.findViewById(R.id.serviceStatus)
        appsContainer = view.findViewById(R.id.appsContainer)
        emptyApps = view.findViewById(R.id.emptyApps)
        relockSpinner = view.findViewById(R.id.relockTimeoutSpinner)
        recoverySummary = view.findViewById(R.id.recoverySummary)

        view.findViewById<Button>(R.id.pinButton).setOnClickListener { showPinDialog() }
        view.findViewById<Button>(R.id.serviceButton).setOnClickListener {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
        view.findViewById<Button>(R.id.recoveryButton).setOnClickListener { showRecoveryDialog() }
        view.findViewById<Button>(R.id.removeLockButton).setOnClickListener { confirmRemoveLock() }

        relockSpinner.adapter = ArrayAdapter(
            requireContext(),
            android.R.layout.simple_spinner_dropdown_item,
            relockLabels
        )
        relockSpinner.setSelection(relockValues.indexOf(Prefs.getRelockTimeout(requireContext())).coerceAtLeast(0))
        relockSpinner.setOnItemSelectedListener(object : android.widget.AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: android.widget.AdapterView<*>?, view: View?, position: Int, id: Long) {
                Prefs.setRelockTimeout(requireContext(), relockValues[position])
            }

            override fun onNothingSelected(parent: android.widget.AdapterView<*>?) {}
        })
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun refresh() {
        if (!isAdded) return
        val hasPin = Prefs.hasPin(requireContext())
        pinStatus.text = getString(
            if (hasPin) R.string.app_lock_pin_set else R.string.app_lock_pin_missing
        )
        val serviceOn = isAccessibilityServiceEnabled()
        serviceStatus.text = getString(
            if (serviceOn) R.string.app_lock_service_on else R.string.app_lock_service_off
        )
        recoverySummary.text = getString(
            R.string.recovery_summary,
            getString(if (Prefs.hasRecoveryPassword(requireContext())) R.string.recovery_on else R.string.recovery_off),
            getString(if (Prefs.isEmailOtpConfigured(requireContext())) R.string.recovery_on else R.string.recovery_off),
            getString(if (Prefs.isBiometricEnabled(requireContext())) R.string.recovery_on else R.string.recovery_off)
        )
        buildAppList()
    }

    private fun isAccessibilityServiceEnabled(): Boolean {
        val expected = requireContext().packageName + "/" + AppLockAccessibilityService::class.java.name
        val enabled = Settings.Secure.getString(
            requireContext().contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        return enabled.split(':').any { it.equals(expected, ignoreCase = true) }
    }

    private fun buildAppList() {
        val context = requireContext()
        val pm = context.packageManager
        val locked = Prefs.getLockedApps(context)
        val apps = pm.getInstalledApplications(android.content.pm.PackageManager.GET_META_DATA)
            .filter { app ->
                app.packageName != context.packageName &&
                    pm.getLaunchIntentForPackage(app.packageName) != null
            }
            .sortedBy { pm.getApplicationLabel(it).toString().lowercase() }

        appsContainer.removeAllViews()
        emptyApps.visibility = if (apps.isEmpty()) View.VISIBLE else View.GONE

        for (app in apps) {
            val check = CheckBox(context)
            check.text = pm.getApplicationLabel(app).toString()
            check.isChecked = locked.contains(app.packageName)
            check.setOnCheckedChangeListener { _, isChecked ->
                val current = Prefs.getLockedApps(context).toMutableSet()
                if (isChecked) current.add(app.packageName) else current.remove(app.packageName)
                Prefs.setLockedApps(context, current)
            }
            appsContainer.addView(check)
        }
    }

    private fun showPinDialog() {
        val context = requireContext()
        val hasPin = Prefs.hasPin(context)
        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 24, 48, 0)
        }

        val currentInput = EditText(context).apply {
            hint = getString(R.string.current_pin)
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
        }
        val newInput = EditText(context).apply {
            hint = getString(R.string.new_pin)
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
        }
        val confirmInput = EditText(context).apply {
            hint = getString(R.string.confirm_pin)
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
        }
        if (hasPin) container.addView(currentInput)
        container.addView(newInput)
        container.addView(confirmInput)

        val dialog = AlertDialog.Builder(context)
            .setTitle(
                if (hasPin) R.string.pin_dialog_title_change else R.string.pin_dialog_title_set
            )
            .setView(container)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.save, null)
            .create()

        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                if (hasPin && !Prefs.checkPin(context, currentInput.text.toString().trim())) {
                    Toast.makeText(context, R.string.pin_error_current, Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                val newPin = newInput.text.toString().trim()
                val confirmPin = confirmInput.text.toString().trim()
                if (newPin.length !in 4..6 || !newPin.all { it.isDigit() }) {
                    Toast.makeText(context, R.string.pin_error_length, Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                if (newPin != confirmPin) {
                    Toast.makeText(context, R.string.pin_error_mismatch, Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                Prefs.setPin(context, newPin)
                Toast.makeText(
                    context,
                    if (hasPin) R.string.pin_changed_success else R.string.pin_set_success,
                    Toast.LENGTH_SHORT
                ).show()
                dialog.dismiss()
                refresh()
            }
        }
        dialog.show()
    }

    private fun confirmRemoveLock() {
        val context = requireContext()
        AlertDialog.Builder(context)
            .setTitle(R.string.remove_lock_title)
            .setMessage(R.string.remove_lock_message)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.remove_lock_confirm) { _, _ ->
                Prefs.clearAll(context)
                LockOverlayActivity.unlockedPackages.clear()
                Toast.makeText(context, R.string.remove_lock_done, Toast.LENGTH_LONG).show()
                refresh()
                val uninstall = Intent(Intent.ACTION_DELETE).apply {
                    data = android.net.Uri.parse("package:" + context.packageName)
                }
                try {
                    startActivity(uninstall)
                } catch (_: Exception) {
                }
            }
            .show()
    }

    private fun showRecoveryDialog() {
        val context = requireContext()
        val scroll = ScrollView(context)
        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 24, 48, 0)
        }
        scroll.addView(container)

        val passwordInput = EditText(context).apply {
            hint = getString(R.string.recovery_password_hint)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        val emailInput = EditText(context).apply {
            hint = getString(R.string.recovery_email_hint)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
            setText(Prefs.getRecoveryEmail(context))
        }
        val smtpHostInput = EditText(context).apply {
            hint = getString(R.string.recovery_smtp_host_hint)
            setText(Prefs.getSmtpHost(context))
        }
        val smtpPortInput = EditText(context).apply {
            hint = getString(R.string.recovery_smtp_port_hint)
            inputType = InputType.TYPE_CLASS_NUMBER
            setText(Prefs.getSmtpPort(context).toString())
        }
        val smtpUserInput = EditText(context).apply {
            hint = getString(R.string.recovery_smtp_user_hint)
            setText(Prefs.getSmtpUser(context))
        }
        val smtpPassInput = EditText(context).apply {
            hint = getString(R.string.recovery_smtp_pass_hint)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            setText(Prefs.getSmtpPass(context))
        }
        val fingerprintCheck = CheckBox(context).apply {
            text = getString(R.string.recovery_fingerprint_toggle)
            isChecked = Prefs.isBiometricEnabled(context)
        }

        container.addView(TextView(context).apply {
            text = getString(R.string.recovery_password_title)
            setTextColor(context.getColor(R.color.text_primary))
        })
        container.addView(passwordInput)
        container.addView(TextView(context).apply {
            text = getString(R.string.recovery_email_title)
            setTextColor(context.getColor(R.color.text_primary))
            setPadding(0, 24, 0, 0)
        })
        container.addView(emailInput)
        container.addView(smtpHostInput)
        container.addView(smtpPortInput)
        container.addView(smtpUserInput)
        container.addView(smtpPassInput)
        container.addView(fingerprintCheck)

        val dialog = AlertDialog.Builder(context)
            .setTitle(R.string.recovery_configure)
            .setView(scroll)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.save, null)
            .create()

        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val password = passwordInput.text.toString()
                if (password.isNotBlank()) {
                    Prefs.setRecoveryPassword(context, password)
                }
                Prefs.setRecoveryEmail(context, emailInput.text.toString().trim())
                Prefs.setSmtpHost(context, smtpHostInput.text.toString().trim())
                Prefs.setSmtpPort(context, smtpPortInput.text.toString().trim().toIntOrNull() ?: 587)
                Prefs.setSmtpUser(context, smtpUserInput.text.toString().trim())
                Prefs.setSmtpPass(context, smtpPassInput.text.toString())
                if (fingerprintCheck.isChecked) {
                    val can = BiometricManager.from(context)
                        .canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG)
                    if (can != BiometricManager.BIOMETRIC_SUCCESS) {
                        Toast.makeText(context, R.string.recovery_fingerprint_unavailable, Toast.LENGTH_SHORT).show()
                        return@setOnClickListener
                    }
                }
                Prefs.setBiometricEnabled(context, fingerprintCheck.isChecked)
                Toast.makeText(context, R.string.recovery_saved, Toast.LENGTH_SHORT).show()
                dialog.dismiss()
                refresh()
            }
        }
        dialog.show()
    }
}
