package com.example.smsguard

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.telephony.TelephonyManager

class CallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != TelephonyManager.ACTION_PHONE_STATE_CHANGED) return
        val state = intent.getStringExtra(TelephonyManager.EXTRA_STATE)
        if (state != TelephonyManager.EXTRA_STATE_RINGING) return
        val number = intent.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER) ?: return
        val now = System.currentTimeMillis()
        if (number == lastNumber && now - lastTime < 15000) return
        lastNumber = number
        lastTime = now
        Forwarder.forward(context.applicationContext, "📞 $number")
    }

    companion object {
        @Volatile var lastNumber = ""
        @Volatile var lastTime = 0L
    }
}
