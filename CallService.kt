package com.mimiko.app

import android.Manifest
import android.app.*
import android.content.*
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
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
    private var number: String? = null
    private var caller = ""
    private var tpl = ""

    private val rx = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            val num = i.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER)
            when (i.getStringExtra(TelephonyManager.EXTRA_STATE)) {
                TelephonyManager.EXTRA_STATE_RINGING -> if (!test) ring(num)
                TelephonyManager.EXTRA_STATE_OFFHOOK -> if (ringing && !test) {
                    ringing = false; inCall = true; dismissRing()
                }
                TelephonyManager.EXTRA_STATE_IDLE -> if (!test) endAll()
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
            .setContentTitle("Mimiko ON").setContentText("Call aane par main bolungi").setOngoing(true).build()
        try {
            if (Build.VERSION.SDK_INT >= 29) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
            else startForeground(1, n)
        } catch (e: Exception) { stopSelf(); return }
        tts = TextToSpeech(this) { s -> if (s == TextToSpeech.SUCCESS) ttsOk = true }
        val f = IntentFilter(TelephonyManager.ACTION_PHONE_STATE_CHANGED)
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(rx, f, Context.RECEIVER_EXPORTED) else registerReceiver(rx, f)
    }

    override fun onStartCommand(i: Intent?, f: Int, id: Int): Int {
        when (i?.action) {
            ACT_ANSWER -> answerCall()
            ACT_CUT -> cutCall()
            ACT_STOP -> stopSelf()
            ACT_TEST -> if (!ringing && !inCall) {
                test = true; ringing = true; caller = "राहुल (टेस्ट)"; number = "9876543210"
                tpl = pick("ring_" + prefs.g("mood")); showRing(); announce()
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        running = false
        try { unregisterReceiver(rx) } catch (e: Exception) {}
        try { sr?.destroy() } catch (e: Exception) {}
        tts?.shutdown()
        super.onDestroy()
    }

    // ---------- helpers ----------
    private fun fmt(t: String) = t.replace("{owner}", prefs.g("owner")).replace("{caller}", caller).replace("{name}", prefs.g("name"))
    private fun pick(k: String): String = prefs.g(k).split("\n").filter { it.isNotBlank() }.ifEmpty { listOf("") }.random()
    private fun has(t: String, list: String) = list.split(",").any { it.trim().isNotEmpty() && t.contains(it.trim().lowercase()) }
    private fun granted(p: String) = checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED

    private fun lookup(num: String?): String? {
        if (num.isNullOrBlank() || !granted(Manifest.permission.READ_CONTACTS)) return null
        return try {
            val u = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(num))
            contentResolver.query(u, arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME), null, null, null)?.use {
                if (it.moveToFirst()) it.getString(0) else null
            }
        } catch (e: Exception) { null }
    }

    // ---------- call flow ----------
    private fun ring(num: String?) {
        if (num != null) number = num
        val nm = lookup(number) ?: number ?: "अनजान नंबर"
        if (ringing) { if (nm != caller) { caller = nm; showRing() }; return }
        ringing = true; caller = nm
        tpl = pick("ring_" + prefs.g("mood"))
        showRing(); announce()
    }

    private fun showRing() {
        val line = fmt(tpl)
        val ci = Intent(this, CallScreenActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra("name", caller).putExtra("num", number ?: "").putExtra("line", line)
        val fs = PendingIntent.getActivity(this, 1, ci, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        fun act(a: String, c: Int) = PendingIntent.getService(this, c, Intent(this, CallService::class.java).setAction(a), PendingIntent.FLAG_IMMUTABLE)
        @Suppress("DEPRECATION")
        val n = Notification.Builder(this, "ring").setSmallIcon(android.R.drawable.sym_call_incoming)
            .setContentTitle(caller).setContentText(line).setCategory(Notification.CATEGORY_CALL).setOngoing(true)
            .setFullScreenIntent(fs, true)
            .addAction(android.R.drawable.ic_menu_call, "उठाओ", act(ACT_ANSWER, 2))
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "काटो", act(ACT_CUT, 3)).build()
        getSystemService(NotificationManager::class.java).notify(2, n)
        if (Settings.canDrawOverlays(this)) try { startActivity(ci) } catch (e: Exception) {}
    }

    private fun announce() {
        if (prefs.b("auto") && !test) {
            main.postDelayed({ if (ringing) answerCall(true) }, 2500)
        } else speak(fmt(tpl)) { startListen() }
    }

    fun answerCall(auto: Boolean = false) {
        if (!ringing) return
        stopListen()
        if (test) { speak(fmt(pick("ans_" + prefs.g("mood")))); endAll(); return }
        try {
            if (granted(Manifest.permission.ANSWER_PHONE_CALLS))
                getSystemService(TelecomManager::class.java).acceptRingingCall()
        } catch (e: SecurityException) {}
        ringing = false; inCall = true; dismissRing()
        if (auto) main.postDelayed({
            getSystemService(AudioManager::class.java).isSpeakerphoneOn = true
            speak(fmt(prefs.g("greet")))
        }, 1500)
        else { speak(fmt(pick("ans_" + prefs.g("mood")))); startListen() }
    }

    fun cutCall() {
        if (!ringing && !inCall) return
        stopListen()
        if (!test) try {
            if (granted(Manifest.permission.ANSWER_PHONE_CALLS))
                getSystemService(TelecomManager::class.java).endCall()
        } catch (e: SecurityException) {}
        speak(fmt(pick("cut_" + prefs.g("mood"))))
        endAll()
    }

    private fun endAll() {
        ringing = false; inCall = false; test = false; number = null
        stopListen(); dismissRing()
    }

    private fun dismissRing() {
        getSystemService(NotificationManager::class.java).cancel(2)
        CallScreenActivity.cur?.finish()
    }

    // ---------- voice out ----------
    private fun speak(t: String, done: (() -> Unit)? = null) {
        val T = tts
        if (T == null || !ttsOk) { done?.invoke(); return }
        T.language = Locale.forLanguageTag(prefs.g("lang"))
        T.setPitch(prefs.g("pitch").toFloatOrNull() ?: 1.2f)
        T.setSpeechRate(prefs.g("rate").toFloatOrNull() ?: 1f)
        val vn = prefs.g("voice")
        if (vn.isNotBlank()) T.voices?.firstOrNull { it.name == vn }?.let { T.voice = it }
        val id = UUID.randomUUID().toString()
        T.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(u: String?) { speaking = true }
            override fun onDone(u: String?) { speaking = false; main.post { done?.invoke() } }
            @Deprecated("x") override fun onError(u: String?) { speaking = false; main.post { done?.invoke() } }
        })
        T.speak(t, TextToSpeech.QUEUE_FLUSH, null, id)
    }

    // ---------- voice in ----------
    private fun handle(l: List<String>) {
        if (speaking) return
        for (t in l) {
            val x = t.lowercase()
            if (has(x, prefs.g("cut"))) { cutCall(); return }
            if (ringing && has(x, prefs.g("ans"))) { answerCall(); return }
        }
    }

    private fun again() { if (ringing || inCall) main.postDelayed({ startListen() }, 600) }

    private fun startListen() {
        if (!(ringing || inCall) || !granted(Manifest.permission.RECORD_AUDIO)) return
        if (!SpeechRecognizer.isRecognitionAvailable(this)) return
        main.post {
            try { sr?.destroy() } catch (e: Exception) {}
            val r = SpeechRecognizer.createSpeechRecognizer(this)
            sr = r
            r.setRecognitionListener(object : RecognitionListener {
                override fun onResults(b: Bundle?) {
                    b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.let { handle(it) }; again()
                }
                override fun onPartialResults(b: Bundle?) {
                    b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.let { handle(it) }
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
                .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true))
        }
    }

    private fun stopListen() { main.post { try { sr?.destroy() } catch (e: Exception) {}; sr = null } }
}
