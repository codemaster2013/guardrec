package com.darshil.guardrec

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Keeps the locked-app list clean when a locked app is uninstalled. */
class LockCleanupReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context?, intent: Intent?) {
        if (context == null || intent == null) return
        if (intent.action != Intent.ACTION_PACKAGE_REMOVED) return
        if (intent.getBooleanExtra(Intent.EXTRA_REPLACING, false)) return
        val pkg = intent.data?.schemeSpecificPart ?: return
        val locked = Prefs.getLockedApps(context)
        if (locked.contains(pkg)) {
            Prefs.setLockedApps(context, locked - pkg)
        }
    }
}
