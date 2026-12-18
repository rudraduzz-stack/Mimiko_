package com.mimiko.app

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.text.InputType
import android.view.View
import android.widget.*

class MainActivity : Activity() {
    private lateinit var p: Prefs
    private lateinit var root: LinearLayout
    private val f = HashMap<String, EditText>()
    private lateinit var ringE: EditText
    private lateinit var ansE: EditText
    private lateinit var cutE: EditText
    private lateinit var voiceSp: Spinner
    private var voiceNames = listOf<String>()
    private var curMood = ""
    private var tts: TextToSpeech? = null

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun label(t: String) = TextView(this).apply { text = t; setPadding(0, dp(14), 0, 0) }.also { root.addView(it) }
    private fun edit(k: String, multi: Boolean = false) = EditText(this).apply {
        setText(p.g(k)); if (multi) { minLines = 2; inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE }
    }.also { root.addView(it); f[k] = it }
    private fun btn(t: String, a: () -> Unit) = Button(this).apply { text = t; setOnClickListener { a() } }.also { root.addView(it) }
    private fun toast(t: String) = Toast.makeText(this, t, Toast.LENGTH_SHORT).show()

    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
        p = Prefs(this)
        val sv = ScrollView(this)
        root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(24), dp(16), dp(40)) }
        sv.addView(root); setContentView(sv)

        root.addView(TextView(this).apply { text = "Mimiko – AI Call Assistant"; textSize = 24f })
        label("SETUP (ek baar)")
        btn("1) Permissions do") {
            val l = mutableListOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.READ_PHONE_STATE,
                Manifest.permission.ANSWER_PHONE_CALLS, Manifest.permission.READ_CALL_LOG, Manifest.permission.READ_CONTACTS)
            if (Build.VERSION.SDK_INT >= 33) l.add(Manifest.permission.POST_NOTIFICATIONS)
            requestPermissions(l.toTypedArray(), 1)
        }
        btn("2) Lock-screen / overlay permission") {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        }
        if (Build.VERSION.SDK_INT >= 34) btn("3) Full-screen notification allow") {
            try { startActivity(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:$packageName"))) } catch (e: Exception) {}
        }
        btn("4) Battery: Unrestricted / No optimization") {
            try { startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName"))) }
            catch (e: Exception) { startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
        }
        label("CONTROL")
        btn("▶ Mimiko START") {
            try { startForegroundService(Intent(this, CallService::class.java)); toast("Mimiko ON") }
            catch (e: Exception) { toast("Pehle permissions do") }
        }
        btn("■ Mimiko STOP") { startService(Intent(this, CallService::class.java).setAction(CallService.ACT_STOP)) }
        btn("📞 Test ring (fake call)") {
            if (!CallService.running) toast("Pehle START dabao")
            else startService(Intent(this, CallService::class.java).setAction(CallService.ACT_TEST))
        }

        label("CUSTOMIZE")
        label("AI ka naam"); edit("name")
        label("Tumhara naam"); edit("owner")
        label("Language code (hi-IN, en-IN, en-US)"); edit("lang")
        label("Voice"); voiceSp = Spinner(this).also { root.addView(it) }
        label("Pitch (1.0 normal, 1.3 ladki jaisi)"); edit("pitch")
        label("Speed (1.0 normal)"); edit("rate")
        label("Mood / character"); val ms = Spinner(this).also { root.addView(it) }
        ms.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, Prefs.MOODS)
        curMood = p.g("mood"); ms.setSelection(Prefs.MOODS.indexOf(curMood))
        label("Call aane par bolne wali lines (har line alag, {owner} {caller})")
        ringE = EditText(this).apply { minLines = 3; inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE }.also { root.addView(it) }
        label("Call utha lene par bolegi"); ansE = EditText(this).also { root.addView(it) }
        label("Call kaat dene par bolegi"); cutE = EditText(this).also { root.addView(it) }
        loadMood(curMood)
        ms.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(a: AdapterView<*>?, v: View?, i: Int, id: Long) {
                saveMood(curMood); curMood = Prefs.MOODS[i]; p.put("mood", curMood); loadMood(curMood)
            }
            override fun onNothingSelected(a: AdapterView<*>?) {}
        }
        label("Cut commands (comma se)"); edit("cut", true)
        label("Answer commands (comma se)"); edit("ans", true)
        label("Auto-answer greeting ({name} {owner})"); edit("greet", true)
        val sw = Switch(this).apply { text = "Auto-answer (experimental)"; isChecked = p.b("auto"); setOnCheckedChangeListener { _, c -> p.putB("auto", c) } }
        root.addView(sw)
        btn("🖼 Character photo chuno") {
            startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply { type = "image/*"; addCategory(Intent.CATEGORY_OPENABLE) }, 7)
        }
        btn("Photo hatao (emoji use ho)") { p.put("charUri", ""); toast("Done") }
        btn("💾 Save") { save(); toast("Saved") }

        tts = TextToSpeech(this) { st ->
            if (st == TextToSpeech.SUCCESS) {
                val lg = p.g("lang").take(2)
                val vs = tts?.voices?.filter { it.locale.language == lg }?.map { it.name } ?: listOf()
                voiceNames = listOf("Auto") + vs
                voiceSp.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, voiceNames)
                voiceSp.setSelection(maxOf(0, voiceNames.indexOf(p.g("voice"))))
            }
        }
    }

    private fun loadMood(m: String) { ringE.setText(p.g("ring_$m")); ansE.setText(p.g("ans_$m")); cutE.setText(p.g("cut_$m")) }
    private fun saveMood(m: String) { if (m.isBlank()) return; p.put("ring_$m", ringE.text.toString()); p.put("ans_$m", ansE.text.toString()); p.put("cut_$m", cutE.text.toString()) }
    private fun save() {
        f.forEach { (k, e) -> p.put(k, e.text.toString()) }
        saveMood(curMood)
        val v = voiceSp.selectedItem?.toString() ?: "Auto"
        p.put("voice", if (v == "Auto") "" else v)
    }

    override fun onActivityResult(r: Int, c: Int, d: Intent?) {
        if (r == 7 && c == RESULT_OK) d?.data?.let {
            contentResolver.takePersistableUriPermission(it, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            p.put("charUri", it.toString()); toast("Photo set")
        }
    }

    override fun onDestroy() { tts?.shutdown(); super.onDestroy() }
}
