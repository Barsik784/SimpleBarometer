package org.barsik784.simplebarometer

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Intent.ACTION_BOOT_COMPLETED) return
        val prefs = context.getSharedPreferences(PressureService.PREFS, Context.MODE_PRIVATE)
        if (prefs.getBoolean(PressureService.KEY_RUNNING, false)) {
            val service = Intent(context, PressureService::class.java)
            if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(service)
            else context.startService(service)
        }
    }
}
