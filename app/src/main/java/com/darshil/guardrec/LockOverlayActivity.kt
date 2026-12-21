package com.darshil.guardrec

import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity

/** Full-screen PIN prompt shown on top of a locked app. */
class LockOverlayActivity : AppCompatActivity() {

    private var targetPackage: String = ""

    private val recoveryLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode == RESULT_OK) {
                unlockedPackages.add(targetPackage)
                finish()
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_lock_overlay)
        isShowing = true

        targetPackage = intent.getStringExtra(EXTRA_PACKAGE) ?: ""
        val appLabel = try {
            val pm = packageManager
            pm.getApplicationLabel(pm.getApplicationInfo(targetPackage, 0)).toString()
        } catch (_: PackageManager.NameNotFoundException) {
            getString(R.string.app_name)
        }

        val message = findViewById<TextView>(R.id.lockMessage)
        message.text = getString(R.string.locked_app_message, appLabel)

        val pinInput = findViewById<EditText>(R.id.pinInput)
        val errorText = findViewById<TextView>(R.id.pinError)
        val unlockButton = findViewById<Button>(R.id.unlockButton)

        unlockButton.setOnClickListener {
            val pin = pinInput.text.toString().trim()
            if (Prefs.checkPin(this, pin)) {
                unlockedPackages.add(targetPackage)
                finish()
            } else {
                errorText.text = getString(R.string.incorrect_pin)
                errorText.visibility = View.VISIBLE
                pinInput.setText("")
            }
        }

        findViewById<Button>(R.id.forgotPinButton).setOnClickListener {
            recoveryLauncher.launch(Intent(this, RecoveryActivity::class.java))
        }
    }

    override fun onBackPressed() {
        // Back must not reveal the locked app: go to the home screen instead.
        val home = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        startActivity(home)
        finish()
    }

    override fun onDestroy() {
        isShowing = false
        super.onDestroy()
    }

    companion object {
        const val EXTRA_PACKAGE = "target_package"
        @Volatile
        var isShowing: Boolean = false
        val unlockedPackages: MutableSet<String> = java.util.Collections.synchronizedSet(mutableSetOf())
    }
}
