package com.harvey.assistant.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import androidx.core.content.ContextCompat

/** Restarts the listening service after reboot, but only if the user had it enabled. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return

        val prefs: SharedPreferences = context.getSharedPreferences("harvey_prefs", Context.MODE_PRIVATE)
        val wasEnabled = prefs.getBoolean("listening_enabled", false)
        if (wasEnabled) {
            val serviceIntent = Intent(context, HarveyForegroundService::class.java)
            ContextCompat.startForegroundService(context, serviceIntent)
        }
    }
}
