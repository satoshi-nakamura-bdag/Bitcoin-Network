package org.bitcoinfaucet.wallet

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build

class ParticipationBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Intent.ACTION_BOOT_COMPLETED &&
            intent?.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val prefs = context.getSharedPreferences("btcn_participation_v1", Context.MODE_PRIVATE)
        if (!prefs.getBoolean("enabled", false)) return
        val serviceIntent = Intent(context, ParticipationService::class.java)
            .setAction(ParticipationService.ACTION_START)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.startForegroundService(serviceIntent)
        } else {
            context.startService(serviceIntent)
        }
    }
}
