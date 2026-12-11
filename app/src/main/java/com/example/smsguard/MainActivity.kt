package com.example.smsguard

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.SharedPreferences
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.widget.*

class MainActivity : Activity() {
    private val PIN = "0000"
    private var unlocked = false
    private val fields = LinkedHashMap<String, EditText>()
    private val checks = LinkedHashMap<String, CheckBox>()

    private val p: SharedPreferences get() = Forwarder.prefs(this)
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestPermissions(
            arrayOf(
                Manifest.permission.RECEIVE_SMS,
                Manifest.permission.SEND_SMS,
                Manifest.permission.READ_SMS,
                Manifest.permission.READ_PHONE_STATE,
                Manifest.permission.READ_CALL_LOG
            ), 1
        )
        showLock()
    }

    override fun onResume() {
        super.onResume()
        if (!unlocked) showLock()
    }

    override fun onStop() {
        super.onStop()
        unlocked = false
    }

    private fun showLock() {
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.gravity = Gravity.CENTER
        root.setPadding(dp(32), dp(32), dp(32), dp(32))
        val t = TextView(this)
        t.text = "رمز ورود"
        t.textSize = 22f
        t.gravity = Gravity.CENTER
        val e = EditText(this)
        e.inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
        e.gravity = Gravity.CENTER
        val b = Button(this)
        b.text = "ورود"
        b.setOnClickListener {
            if (e.text.toString() == PIN) {
                unlocked = true
                showMain()
            } else {
                e.setText("")
                Toast.makeText(this, "رمز اشتباهه", Toast.LENGTH_SHORT).show()
            }
        }
        root.addView(t)
        root.addView(e)
        root.addView(b)
        setContentView(root)
    }

    private fun pickApps(summary: TextView) {
        val pm = packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = pm.queryIntentActivities(intent, 0)
            .map { it.loadLabel(pm).toString() to it.activityInfo.packageName }
            .distinctBy { it.second }
            .sortedBy { it.first.lowercase() }
        val chosen = (p.getString("notif_apps", "") ?: "")
            .split(",").filter { it.isNotBlank() }.toMutableSet()
        val labels = apps.map { it.first }.toTypedArray()
        val checked = BooleanArray(apps.size) { apps[it].second in chosen }
        AlertDialog.Builder(this)
            .setTitle("انتخاب برنامه‌ها (خالی = همه)")
            .setMultiChoiceItems(labels, checked) { _, i, on ->
                if (on) chosen.add(apps[i].second) else chosen.remove(apps[i].second)
            }
            .setPositiveButton("تأیید") { _, _ ->
                p.edit().putString("notif_apps", chosen.joinToString(",")).apply()
                summary.text = "برنامه‌های انتخاب‌شده: ${chosen.size} (خالی یعنی همه)"
            }
            .setNegativeButton("لغو", null)
            .show()
    }

    private fun saveAll() {
        val ed = p.edit()
        fields.forEach { (k, v) -> ed.putString(k, v.text.toString().trim()) }
        checks.forEach { (k, v) -> ed.putBoolean(k, v.isChecked) }
        ed.apply()
    }

    private fun showMain() {
        fields.clear()
        checks.clear()
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setPadding(dp(16), dp(32), dp(16), dp(16))

        fun label(t: String) {
            val v = TextView(this)
            v.text = t
            v.textSize = 18f
            v.setPadding(0, dp(16), 0, 0)
            root.addView(v)
        }
        fun check(key: String, t: String) {
            val c = CheckBox(this)
            c.text = t
            c.isChecked = p.getBoolean(key, false)
            checks[key] = c
            root.addView(c)
        }
        fun field(key: String, hint: String, secret: Boolean = false) {
            val e = EditText(this)
            e.hint = hint
            e.setText(p.getString(key, ""))
            e.inputType = if (secret)
                InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            else InputType.TYPE_CLASS_TEXT
            fields[key] = e
            root.addView(e)
        }

        label("نام دستگاه")
        field("dev_name", "مثلاً: گوشی خونه")

        label("ارسال پیامک")
        check("sms_on", "فعال")
        field("sms_to", "شماره مقصد با +کد کشور")

        label("ایمیل (Gmail)")
        check("mail_on", "فعال")
        field("mail_user", "آدرس Gmail فرستنده")
        field("mail_pass", "App Password", true)
        field("mail_to", "ایمیل مقصد")

        label("تلگرام")
        check("tg_on", "فعال")
        field("tg_token", "Token", true)
        field("tg_chat", "ChatId")

        label("اعلان‌ها (Notification)")
        check("notif_on", "فعال")
        val selected = (p.getString("notif_apps", "") ?: "")
            .split(",").count { it.isNotBlank() }
        val appsInfo = TextView(this)
        appsInfo.text = "برنامه‌های انتخاب‌شده: $selected (خالی یعنی همه)"
        root.addView(appsInfo)
        val pickBtn = Button(this)
        pickBtn.text = "انتخاب برنامه‌ها"
        pickBtn.setOnClickListener { pickApps(appsInfo) }
        root.addView(pickBtn)
        val accessBtn = Button(this)
        accessBtn.text = "دسترسی Notification access"
        accessBtn.setOnClickListener {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }
        root.addView(accessBtn)

        val status = TextView(this)
        status.setTextIsSelectable(true)
        status.text = p.getString("log", "")

        val saveBtn = Button(this)
        saveBtn.text = "ذخیره"
        saveBtn.setOnClickListener {
            saveAll()
            Toast.makeText(this, "ذخیره شد", Toast.LENGTH_SHORT).show()
        }

        val testBtn = Button(this)
        testBtn.text = "ارسال تست"
        testBtn.setOnClickListener {
            saveAll()
            status.text = "در حال ارسال..."
            val pp = p
            Thread {
                for (ch in listOf("sms", "mail", "tg")) {
                    val key = when (ch) { "sms" -> "sms_on"; "mail" -> "mail_on"; else -> "tg_on" }
                    if (pp.getBoolean(key, false)) {
                        Forwarder.sendTest(applicationContext, pp, ch, "✅ تست")
                    }
                }
                runOnUiThread { status.text = pp.getString("log", "") }
            }.start()
        }

        root.addView(saveBtn)
        root.addView(testBtn)
        root.addView(status)

        val sv = ScrollView(this)
        sv.addView(root)
        setContentView(sv)
    }
}
