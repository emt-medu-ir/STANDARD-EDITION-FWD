package com.example.smsguard

import android.content.Context
import android.content.SharedPreferences
import android.telephony.SmsManager
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.Properties
import java.util.concurrent.TimeUnit
import javax.mail.Authenticator
import javax.mail.Message
import javax.mail.PasswordAuthentication
import javax.mail.Session
import javax.mail.Transport
import javax.mail.internet.InternetAddress
import javax.mail.internet.MimeMessage

object Forwarder {
    fun prefs(c: Context): SharedPreferences =
        c.getSharedPreferences("cfg", Context.MODE_PRIVATE)

    private fun decorate(c: Context, raw: String): String {
        val name = (prefs(c).getString("dev_name", "") ?: "").trim()
        return if (name.isNotEmpty()) "[$name]\n$raw" else raw
    }

    @Synchronized
    fun log(c: Context, ch: String, msg: String) {
        val p = prefs(c)
        val time = SimpleDateFormat("MM-dd HH:mm:ss", Locale.US).format(Date())
        val all = "$time $ch: $msg\n" + (p.getString("log", "") ?: "")
        p.edit().putString("log", all.take(1500)).apply()
    }

    // هر پیام یه کار صف‌بندی‌شده‌ست؛ اگه نت نباشه، با وصل شدن دوباره تلاش می‌کنه
    fun forward(c: Context, raw: String) {
        val p = prefs(c)
        val text = decorate(c, raw)
        val wm = WorkManager.getInstance(c)
        for (ch in listOf("sms", "mail", "tg")) {
            val key = when (ch) { "sms" -> "sms_on"; "mail" -> "mail_on"; else -> "tg_on" }
            if (!p.getBoolean(key, false)) continue
            val b = OneTimeWorkRequestBuilder<SendWorker>()
                .setInputData(workDataOf("ch" to ch, "text" to text))
                .setBackoffCriteria(BackoffPolicy.LINEAR, 30, TimeUnit.SECONDS)
            if (ch != "sms") {
                b.setConstraints(
                    Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
                )
            }
            wm.enqueue(b.build())
        }
    }

    fun sendDirect(c: Context, ch: String, text: String) {
        val p = prefs(c)
        when (ch) {
            "sms" -> sendSms(p, text)
            "mail" -> sendMail(p, text)
            "tg" -> sendTelegram(p, text)
        }
    }

    fun sendTest(c: Context, p: SharedPreferences, ch: String, text: String) {
        try {
            sendDirect(c, ch, text)
            log(c, ch, "OK")
        } catch (e: Exception) {
            log(c, ch, "ERR ${e.message}")
        }
    }

    private fun sendSms(p: SharedPreferences, text: String) {
        val to = (p.getString("sms_to", "") ?: "").trim()
        require(to.isNotBlank()) { "شماره مقصد خالیه" }
        val sm = SmsManager.getDefault()
        sm.sendMultipartTextMessage(to, null, sm.divideMessage(text), null, null)
    }

    private fun sendMail(p: SharedPreferences, text: String) {
        val user = (p.getString("mail_user", "") ?: "").trim()
        val pass = (p.getString("mail_pass", "") ?: "").replace(" ", "")
        val to = (p.getString("mail_to", "") ?: "").trim()
        require(user.isNotEmpty() && pass.isNotEmpty() && to.isNotEmpty()) { "تنظیمات ایمیل ناقصه" }
        val props = Properties()
        props["mail.smtp.host"] = "smtp.gmail.com"
        props["mail.smtp.port"] = "465"
        props["mail.smtp.ssl.enable"] = "true"
        props["mail.smtp.auth"] = "true"
        props["mail.smtp.connectiontimeout"] = "8000"
        props["mail.smtp.timeout"] = "8000"
        val session = Session.getInstance(props, object : Authenticator() {
            override fun getPasswordAuthentication() = PasswordAuthentication(user, pass)
        })
        val msg = MimeMessage(session)
        msg.setFrom(InternetAddress(user))
        msg.setRecipients(Message.RecipientType.TO, InternetAddress.parse(to))
        msg.setSubject("SMS Guard", "UTF-8")
        msg.setText(text, "UTF-8")
        Transport.send(msg)
    }

    private fun sendTelegram(p: SharedPreferences, text: String) {
        val token = (p.getString("tg_token", "") ?: "").trim()
        val chat = (p.getString("tg_chat", "") ?: "").trim()
        require(token.isNotEmpty() && chat.isNotEmpty()) { "تنظیمات تلگرام ناقصه" }
        val body = "chat_id=" + URLEncoder.encode(chat, "UTF-8") +
            "&text=" + URLEncoder.encode(text.take(4000), "UTF-8")
        val conn = URL("https://api.telegram.org/bot$token/sendMessage")
            .openConnection() as HttpURLConnection
        conn.requestMethod = "POST"
        conn.connectTimeout = 8000
        conn.readTimeout = 8000
        conn.doOutput = true
        conn.outputStream.use { it.write(body.toByteArray()) }
        val code = conn.responseCode
        if (code != 200) throw Exception("HTTP $code")
    }
}

class SendWorker(ctx: Context, params: WorkerParameters) : Worker(ctx, params) {
    override fun doWork(): Result {
        val ch = inputData.getString("ch") ?: return Result.failure()
        val text = inputData.getString("text") ?: return Result.failure()
        val c = applicationContext
        return try {
            Forwarder.sendDirect(c, ch, text)
            Forwarder.log(c, ch, "OK")
            Result.success()
        } catch (e: Exception) {
            Forwarder.log(c, ch, "retry ${runAttemptCount + 1}: ${e.message}")
            if (runAttemptCount >= 50) Result.failure() else Result.retry()
        }
    }
}
