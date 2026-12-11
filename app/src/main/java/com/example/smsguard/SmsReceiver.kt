package com.example.smsguard

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony

class SmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        val msgs = Telephony.Sms.Intents.getMessagesFromIntent(intent)
        if (msgs == null || msgs.isEmpty()) return
        val from = msgs[0].originatingAddress ?: "?"
        val body = msgs.joinToString("") { it.messageBody ?: "" }
        Forwarder.forward(context.applicationContext, "📩 $from\n$body")
    }
}
