package com.mimiko.app

import android.Manifest
import android.app.*
import android.content.*
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.media.AudioAttributes
import android.media.AudioManager
import android.net.Uri
import android.os.*
import android.provider.ContactsContract
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.telecom.TelecomManager
import android.telephony.TelephonyManager
import android.view.View
import android.view.WindowManager
import java.text.SimpleDateFormat
import java.util.*

class CallService : Service() {
    companion object {
        const val ACT_ANSWER = "com.mimiko.ANSWER"
        const val ACT_CUT = "com.mimiko.CUT"
        const val ACT_STOP = "com.mimiko.STOP"
        const val ACT_TEST = "com.mimiko.TEST"
        var running = false
    }

    private lateinit var prefs: Prefs
    private var tts: TextToSpeech? = null
    private var ttsOk = false
    private var sr: SpeechRecognizer? = null
    private val main = Handler(Looper.getMainLooper())
    private var ringing = false
    private var inCall = false
    private var test = false
    private var speaking = false
    private var announced = false
    private var known = true
    private var number: String? = null
    private var caller = ""
    private var tpl = ""
    private var callMood: String? = null
    private var lastEnd = 0L
    private var lastCmd = 0L
    private var deafUntil = 0L
    private var savedVol = -1
    private var lastSpoken = ""
    private var overlay: View? = null

    private val rx = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            val num = i.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER)
            when (i.getStringExtra(TelephonyManager.EXTRA_STATE)) {
                TelephonyManager.EXTRA_STATE_RINGING ->
                    if (!test && SystemClock.elapsedRealtime() - lastEnd > 1500) ring(num)
                TelephonyManager.EXTRA_STATE_OFFHOOK -> if (ringing && !test) {
                    ringing = false; inCall = true; log("Uthaya (phone se)"); dismissRing()
                }
                TelephonyManager.EXTRA_STATE_IDLE -> if (!test) {
                    if (ringing) log("Missed / Rejected")
                    endAll()
                }
            }
        }
    }

    override fun onBind(i: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        prefs = Prefs(this)
        running = true
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("svc", "Mimiko", NotificationManager.IMPORTANCE_LOW))
        nm.createNotificationChannel(NotificationChannel("ring", "Incoming call", NotificationManager.IMPORTANCE_HIGH))
        val n = Notification.Builder(this, "svc").setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("Mimiko ON").setContentText("Main sun rahi hu").setOngoing(true).build()
        try {
            if (Build.VERSION.SDK_INT >= 29) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
            else startForeground(1, n)
        } catch (e: Exception) { prefs.put("lasterr", "Service start fail: " + e.message); stopSelf(); return }
        tts = TextToSpeech(this) { s ->
            ttsOk = s == TextToSpeech.SUCCESS
            if (!ttsOk) prefs.put("lasterr", "TTS engine start nahi hua")
        }
        val f = IntentFilter(TelephonyManager.ACTION_PHONE_STATE_CHANGED)
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(rx, f, Context.RECEIVER_EXPORTED) else registerReceiver(rx, f)
        if (prefs.b("always")) main.postDelayed({ startListen() }, 1500)
    }

    override fun onStartCommand(i: Intent?, f: Int, id: Int): Int {
        when (i?.action) {
            ACT_ANSWER -> answerCall()
            ACT_CUT -> cutCall()
            ACT_STOP -> stopSelf()
            ACT_TEST -> if (!ringing && !inCall) {
                test = true; ringing = true; caller = "राहुल (टेस्ट)"; number = "9876543210"; callMood = null
                tpl = pick("ring_" + curMood()); showRing(); announce()
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        running = false
        restoreVol(); removeOverlay()
        try { unregisterReceiver(rx) } catch (e: Exception) {}
        try { sr?.destroy() } catch (e: Exception) {}
        tts?.shutdown()
        super.onDestroy()
    }

    // ---------- helpers ----------
    private fun curMood(): String = callMood ?: prefs.g("mood")
    private fun fmt(t: String) = t.replace("{owner}", prefs.g("owner")).replace("{caller}", caller).replace("{name}", prefs.g("name"))
    private fun pick(k: String): String = prefs.g(k).split("\n").filter { it.isNotBlank() }.ifEmpty { listOf("") }.random()
    private fun has(t: String, list: String) = list.split(",").any { it.trim().isNotEmpty() && t.contains(it.trim().lowercase()) }
    private fun granted(p: String) = checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED
    private fun t(hi: String, en: String): String = if (prefs.g("tlang_" + curMood()).startsWith("en")) en else hi
    private fun log(action: String) = prefs.addHist(action, caller.ifBlank { "?" })
    private fun active() = ringing || inCall || prefs.b("always")

    private fun lookup(num: String?): String? {
        if (num.isNullOrBlank() || !granted(Manifest.permission.READ_CONTACTS)) return null
        return try {
            val u = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(num))
            contentResolver.query(u, arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME), null, null, null)?.use {
                if (it.moveToFirst()) it.getString(0) else null
            }
        } catch (e: Exception) { null }
    }

    private fun rule(): String? {
        val nm = caller.lowercase()
        val digits = (number ?: "").filter { it.isDigit() }
        for (ln in prefs.g("rules").lines()) {
            val s = ln.trim()
            if (s.isEmpty() || s.startsWith("#")) continue
            val i = s.lastIndexOf('=')
            if (i <= 0) continue
            val key = s.substring(0, i).trim().lowercase()
            val v = s.substring(i + 1).trim().lowercase()
            val hit = when {
                key == "unknown" -> !known
                key == "*" -> true
                key.all { it.isDigit() || it == '+' } -> digits.isNotEmpty() && digits.endsWith(key.filter { it.isDigit() })
                else -> nm.contains(key)
            }
            if (hit) return v
        }
        return null
    }

    private fun applyRule(r: String?) { callMood = if (r != null && Prefs.PERSONAS.any { it.id == r }) r else null }

    // ---------- call flow ----------
    private fun ring(num: String?) {
        if (num != null) number = num
        val cn = lookup(number)
        val nm = cn ?: number ?: "अनजान नंबर"
        known = cn != null || number == null
        if (ringing) {
            if (nm != caller) {
                caller = nm
                val r = rule()
                if (prefs.b("autocut") || r == "cut") { autoCut(); return }
                applyRule(r); tpl = pick("ring_" + curMood()); showRing()
            }
            return
        }
        ringing = true; caller = nm; announced = false
        val r = rule()
        if (prefs.b("autocut") || r == "cut") { autoCut(); return }
        applyRule(r)
        tpl = pick("ring_" + curMood())
        showRing()
        if (number == null) main.postDelayed({ if (ringing) announce() }, 900) else announce()
    }

    private fun autoCut() {
        log("Auto-cut")
        doEnd()
        speak(fmt(pick("cut_" + curMood())))
        endAll()
    }

    private fun showRing() {
        val line = fmt(tpl)
        val ci = Intent(this, CallScreenActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra("name", caller).putExtra("num", number ?: "").putExtra("line", line).putExtra("mood", curMood())
        val fs = PendingIntent.getActivity(this, 1, ci, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        fun act(a: String, c: Int) = PendingIntent.getService(this, c, Intent(this, CallService::class.java).setAction(a), PendingIntent.FLAG_IMMUTABLE)
        val n = Notification.Builder(this, "ring").setSmallIcon(android.R.drawable.sym_call_incoming)
            .setContentTitle(caller).setContentText(line).setCategory(Notification.CATEGORY_CALL).setOngoing(true)
            .setFullScreenIntent(fs, true)
            .addAction(android.R.drawable.ic_menu_call, "उठाओ", act(ACT_ANSWER, 2))
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "काटो", act(ACT_CUT, 3)).build()
        getSystemService(NotificationManager::class.java).notify(2, n)
        removeOverlay()
        if (!Settings.canDrawOverlays(this)) { prefs.put("lasterr", "Overlay permission nahi, isliye call screen chhoti dikhegi"); return }
        val locked = getSystemService(KeyguardManager::class.java).isKeyguardLocked
        if (locked) {
            try { startActivity(ci) } catch (e: Exception) { prefs.put("lasterr", "lockscreen: " + e.message) }
        } else {
            try {
                val v = Ui.callView(this, prefs, caller, number ?: "", line, curMood(), { answerCall() }, { cutCall() })
                val lp = WindowManager.LayoutParams(-1, -1, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON,
                    PixelFormat.TRANSLUCENT)
                getSystemService(WindowManager::class.java).addView(v, lp)
                overlay = v
            } catch (e: Exception) { prefs.put("lasterr", "overlay: " + e.message) }
        }
    }

    private fun removeOverlay() {
        overlay?.let { try { getSystemService(WindowManager::class.java).removeView(it) } catch (e: Exception) {} }
        overlay = null
    }

    private fun announce() {
        if (announced) return
        announced = true
        if (prefs.b("auto") && !test) main.postDelayed({ if (ringing) answerCall(true) }, 2500)
        else speak(fmt(tpl)) { startListen() }
    }

    fun answerCall(auto: Boolean = false) {
        if (!ringing) return
        if (test) { speak(fmt(pick("ans_" + curMood()))); endAll(); return }
        try {
            if (granted(Manifest.permission.ANSWER_PHONE_CALLS))
                getSystemService(TelecomManager::class.java).acceptRingingCall()
        } catch (e: SecurityException) {}
        log(if (auto) "Auto-answer" else "Uthaya")
        ringing = false; inCall = true; dismissRing()
        if (auto) main.postDelayed({
            try { getSystemService(AudioManager::class.java).isSpeakerphoneOn = true } catch (e: Exception) {}
            speak(fmt(prefs.g("greet")))
        }, 1500)
        else speak(fmt(pick("ans_" + curMood())))
    }

    private fun doEnd() {
        try {
            if (granted(Manifest.permission.ANSWER_PHONE_CALLS))
                getSystemService(TelecomManager::class.java).endCall()
        } catch (e: SecurityException) {}
    }

    fun cutCall() {
        if (!ringing && !inCall) return
        log("Kaata")
        if (!test) doEnd()
        speak(fmt(pick("cut_" + curMood())))
        endAll()
    }

    private fun endAll() {
        ringing = false; inCall = false; test = false; number = null; announced = false; callMood = null
        lastEnd = SystemClock.elapsedRealtime()
        if (!prefs.b("always")) stopListen()
        dismissRing()
    }

    private fun dismissRing() {
        getSystemService(NotificationManager::class.java).cancel(2)
        removeOverlay()
        CallScreenActivity.cur?.finish()
    }

    // ---------- voice out ----------
    private fun boostVol() {
        if (!prefs.b("boost") || savedVol >= 0) return
        try {
            val am = getSystemService(AudioManager::class.java)
            savedVol = am.getStreamVolume(AudioManager.STREAM_MUSIC)
            am.setStreamVolume(AudioManager.STREAM_MUSIC, am.getStreamMaxVolume(AudioManager.STREAM_MUSIC), 0)
        } catch (e: Exception) {}
    }

    private fun restoreVol() {
        if (savedVol < 0) return
        try { getSystemService(AudioManager::class.java).setStreamVolume(AudioManager.STREAM_MUSIC, savedVol, 0) } catch (e: Exception) {}
        savedVol = -1
    }

    private fun finishSpeak(done: (() -> Unit)?) {
        speaking = false
        deafUntil = SystemClock.elapsedRealtime() + 1200
        restoreVol()
        if (active()) startListen()
        done?.invoke()
    }

    private fun speak(text: String, done: (() -> Unit)? = null) {
        lastSpoken = text
        val T = tts
        if (T == null || !ttsOk) { prefs.put("lasterr", "TTS engine ready nahi hai"); finishSpeak(done); return }
        val m = curMood()
        val lang = prefs.g("tlang_$m")
        val r = T.setLanguage(Locale.forLanguageTag(lang))
        if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) {
            prefs.put("lasterr", "Voice data missing: $lang (Settings > Text-to-speech mein install karo)")
            T.setLanguage(Locale("en", "IN"))
        }
        T.setPitch(prefs.g("pitch_$m").toFloatOrNull() ?: 1f)
        T.setSpeechRate(prefs.g("rate_$m").toFloatOrNull() ?: 1f)
        val vn = prefs.g("voice_$m")
        if (vn.isNotBlank()) T.voices?.firstOrNull { it.name == vn }?.let { T.voice = it }
        T.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANT)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
        boostVol()
        stopListen()
        val id = UUID.randomUUID().toString()
        T.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(u: String?) { speaking = true }
            override fun onDone(u: String?) { main.post { finishSpeak(done) } }
            @Deprecated("x") override fun onError(u: String?) { main.post { finishSpeak(done) } }
        })
        speaking = true
        if (T.speak(text, TextToSpeech.QUEUE_FLUSH, null, id) != TextToSpeech.SUCCESS) {
            prefs.put("lasterr", "speak() fail hua"); finishSpeak(done)
        }
    }

    // ---------- commands ----------
    private fun nmgr() = getSystemService(NotificationManager::class.java)

    private fun dnd(on: Boolean) {
        val n = nmgr()
        if (!n.isNotificationPolicyAccessGranted) {
            speak(t("DND की permission नहीं मिली। ऐप में DND access दो।", "Do not disturb access is missing.")); return
        }
        n.setInterruptionFilter(if (on) NotificationManager.INTERRUPTION_FILTER_NONE else NotificationManager.INTERRUPTION_FILTER_ALL)
        speak(if (on) t("डू नॉट डिस्टर्ब चालू कर दिया।", "Do not disturb is on.") else t("डू नॉट डिस्टर्ब बंद कर दिया।", "Do not disturb is off."))
    }

    private fun ringer(mode: Int, hi: String, en: String) {
        try {
            val am = getSystemService(AudioManager::class.java)
            if (mode == AudioManager.RINGER_MODE_SILENT && !nmgr().isNotificationPolicyAccessGranted) {
                am.ringerMode = AudioManager.RINGER_MODE_VIBRATE
                speak(t("साइलेंट के लिए DND access चाहिए, अभी वाइब्रेट पर कर दिया।", "I need Do not disturb access for silent. Set to vibrate.")); return
            }
            am.ringerMode = mode
            speak(t(hi, en))
        } catch (e: SecurityException) { speak(t("फोन ने मना कर दिया, DND access दो।", "Phone refused. Give Do not disturb access.")) }
    }

    private fun command(x: String): Boolean {
        val now = SystemClock.elapsedRealtime()
        if (now - lastCmd < 2500) return false
        val busy = ringing || inCall
        val ok: Boolean = when {
            has(x, prefs.g("cmd_autocut_off")) -> { prefs.putB("autocut", false); speak(t("ठीक है, ऑटो कट बंद।", "Auto cut is off.")); true }
            has(x, prefs.g("cmd_autocut_on")) -> { prefs.putB("autocut", true); speak(t("ऑटो कट चालू। अब हर कॉल अपने आप कटेगी।", "Auto cut is on. Every call will be declined.")); true }
            has(x, prefs.g("cmd_dnd_off")) -> { dnd(false); true }
            has(x, prefs.g("cmd_dnd_on")) -> { dnd(true); true }
            has(x, prefs.g("cmd_vibrate")) -> { ringer(AudioManager.RINGER_MODE_VIBRATE, "फोन वाइब्रेट पर कर दिया।", "Phone set to vibrate."); true }
            has(x, prefs.g("cmd_silent")) -> { ringer(AudioManager.RINGER_MODE_SILENT, "फोन साइलेंट कर दिया।", "Phone is silent now."); true }
            has(x, prefs.g("cmd_normal")) -> { ringer(AudioManager.RINGER_MODE_NORMAL, "रिंग चालू कर दी।", "Ringer is back on."); true }
            has(x, prefs.g("cmd_time")) -> {
                val tm = SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date())
                speak(t("अभी $tm हुए हैं।", "It is $tm.")); true
            }
            has(x, prefs.g("cmd_battery")) -> {
                val b = try { getSystemService(BatteryManager::class.java).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) } catch (e: Exception) { -1 }
                speak(t("बैटरी $b प्रतिशत है।", "Battery is at $b percent.")); true
            }
            has(x, prefs.g("cmd_repeat")) -> { speak(lastSpoken); true }
            busy && has(x, prefs.g("cut")) -> { cutCall(); true }
            ringing && has(x, prefs.g("ans")) -> { answerCall(); true }
            else -> false
        }
        if (ok) lastCmd = now
        return ok
    }

    private fun handle(l: List<String>, isFinal: Boolean) {
        val now = SystemClock.elapsedRealtime()
        if (speaking || now < deafUntil || now - lastCmd < 2500) return
        val busy = ringing || inCall
        var heard = false
        for (s in l) {
            val x = s.lowercase()
            val wake = has(x, prefs.g("wake_words"))
            if (wake) heard = true
            if (!busy && !wake) continue
            if (busy && prefs.b("wake") && !wake) continue
            if (command(x)) return
        }
        if (isFinal && heard && !busy) {
            lastCmd = now
            speak(t("जी " + prefs.g("owner") + ", बोलिए।", "Yes, " + prefs.g("owner") + "?"))
        }
    }

    // ---------- voice in ----------
    private fun again() { if (active()) main.postDelayed({ startListen() }, 600) }

    private fun startListen() {
        if (!active() || speaking || !granted(Manifest.permission.RECORD_AUDIO)) return
        if (!SpeechRecognizer.isRecognitionAvailable(this)) { prefs.put("lasterr", "Speech recognition service nahi mili"); return }
        main.post {
            try { sr?.destroy() } catch (e: Exception) {}
            val r = SpeechRecognizer.createSpeechRecognizer(this)
            sr = r
            r.setRecognitionListener(object : RecognitionListener {
                override fun onResults(b: Bundle?) {
                    b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.let { handle(it, true) }; again()
                }
                override fun onPartialResults(b: Bundle?) {
                    b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.let { handle(it, false) }
                }
                override fun onError(e: Int) { again() }
                override fun onReadyForSpeech(p: Bundle?) {}
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(v: Float) {}
                override fun onBufferReceived(b: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onEvent(t: Int, p: Bundle?) {}
            })
            r.startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, prefs.g("lang"))
                .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
                .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2500L)
                .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 2000L))
        }
    }

    private fun stopListen() { main.post { try { sr?.destroy() } catch (e: Exception) {}; sr = null } }
}
