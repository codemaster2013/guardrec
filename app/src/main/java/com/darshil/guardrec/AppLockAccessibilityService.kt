package com.darshil.guardrec

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.view.accessibility.AccessibilityEvent

/** Watches which app is in the foreground and shows the PIN overlay for locked apps. */
class AppLockAccessibilityService : AccessibilityService() {

    private var lastPackage: String? = null
    private var pendingRelockAt: Long = 0L

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> onScreenOff()
                Intent.ACTION_SCREEN_ON -> pendingRelockAt = 0L
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
        }
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(screenReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag")
            registerReceiver(screenReceiver, filter)
        }
    }

    private fun onScreenOff() {
        val timeout = Prefs.getRelockTimeout(this)
        if (timeout == Prefs.RELOCK_NEVER) return
        if (timeout == Prefs.RELOCK_IMMEDIATELY) {
            LockOverlayActivity.unlockedPackages.clear()
            pendingRelockAt = 0L
        } else {
            pendingRelockAt = System.currentTimeMillis() + timeout * 1000L
        }
    }

    private fun applyPendingRelock() {
        if (pendingRelockAt > 0L && System.currentTimeMillis() >= pendingRelockAt) {
            LockOverlayActivity.unlockedPackages.clear()
            pendingRelockAt = 0L
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED &&
            event.eventType != AccessibilityEvent.TYPE_WINDOWS_CHANGED
        ) return
        val pkg = event.packageName?.toString() ?: return
        if (pkg == packageName) return
        if (pkg == "com.android.systemui" || pkg == "android") return

        applyPendingRelock()

        val locked = Prefs.getLockedApps(this)
        if (pkg != lastPackage) {
            lastPackage = pkg
            if (!locked.contains(pkg)) {
                LockOverlayActivity.unlockedPackages.clear()
            }
        }
        if (!locked.contains(pkg)) return
        if (LockOverlayActivity.isShowing) return
        if (LockOverlayActivity.unlockedPackages.contains(pkg)) return

        val intent = Intent(this, LockOverlayActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP
            )
            putExtra(LockOverlayActivity.EXTRA_PACKAGE, pkg)
        }
        startActivity(intent)
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        try {
            unregisterReceiver(screenReceiver)
        } catch (_: Exception) {
        }
        if (instance === this) instance = null
        super.onDestroy()
    }

    companion object {
        @Volatile
        var instance: AppLockAccessibilityService? = null

        fun isRunning(): Boolean = instance != null
    }
}
