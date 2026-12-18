package com.mimiko.app

import android.content.Context
import java.text.SimpleDateFormat
import java.util.*

data class Persona(val id: String, val title: String, val emoji: String, val bg: Int, val pitch: String, val rate: String,
                   val tlang: String, val ring: String, val ans: String, val cut: String)

class Prefs(c: Context) {
    private val p = c.getSharedPreferences("mimiko", Context.MODE_PRIVATE)
    fun g(k: String): String = p.getString(k, def(k)) ?: def(k)
    fun put(k: String, v: String) = p.edit().putString(k, v).apply()
    fun b(k: String): Boolean = p.getBoolean(k, k == "boost")
    fun putB(k: String, v: Boolean) = p.edit().putBoolean(k, v).apply()

    fun hist(): List<String> = (p.getString("hist", "") ?: "").split("\n").filter { it.isNotBlank() }.reversed()
    fun addHist(action: String, who: String) {
        val t = SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault()).format(Date())
        val l = (p.getString("hist", "") ?: "").split("\n").filter { it.isNotBlank() }.takeLast(99) + "$t  •  $who  •  $action"
        p.edit().putString("hist", l.joinToString("\n")).apply()
    }
    fun clearHist() = p.edit().putString("hist", "").apply()

    private fun def(k: String): String {
        DEF[k]?.let { return it }
        val i = k.indexOf('_')
        if (i > 0) {
            val per = PERSONAS.firstOrNull { it.id == k.substring(i + 1) }
            if (per != null) return when (k.substring(0, i)) {
                "ring" -> per.ring; "ans" -> per.ans; "cut" -> per.cut
                "pitch" -> per.pitch; "rate" -> per.rate; "tlang" -> per.tlang
                else -> ""
            }
        }
        return ""
    }

    companion object {
        fun persona(id: String): Persona = PERSONAS.firstOrNull { it.id == id } ?: PERSONAS[0]

        val PERSONAS = listOf(
            Persona("pyaari", "Pyaari Mimiko", "👉😊", 0xFF3A1030.toInt(), "1.25", "1.0", "hi-IN",
                "{owner}, {caller} का कॉल आ रहा है। उठा लूँ या काट दूँ?\nसुनो ना {owner}, {caller} कॉल कर रहे हैं। बताओ क्या करूँ?",
                "ठीक है, अभी उठाती हूँ।", "ठीक है, काट दिया।"),
            Persona("gussa", "Gussa Mimiko", "😡☝️", 0xFF3B0A12.toInt(), "1.1", "1.15", "hi-IN",
                "{owner}! {caller} का कॉल बज रहा है, कब से! जल्दी बोलो उठाऊँ या नहीं!\nअरे कहाँ हो {owner}! फोन उठाओ, {caller} का कॉल है!",
                "हाँ हाँ, उठा रही हूँ! अगली बार जल्दी बोलना।", "काट दिया! ऐसे लोगों के कॉल मत उठाओ।"),
            Persona("bindaas", "Bindaas Mimiko", "😎👉", 0xFF10203A.toInt(), "1.15", "1.05", "hi-IN",
                "ओए {owner}, {caller} का फोन आया है। बोल, उठाऊँ या काट दूँ?",
                "चल, उठा लिया।", "कट कर दिया, टेंशन नहीं लेने का।"),
            Persona("tsundere", "Tsundere girl", "😤💢", 0xFF3A1A24.toInt(), "1.35", "1.1", "hi-IN",
                "ह्म्फ़! {owner}, {caller} का कॉल आ रहा है। मैं तुम्हारे लिए नहीं बोल रही हूँ, बस उठाना है या नहीं बताओ!",
                "ह्म्फ़, उठा रही हूँ। एहसान मानना!", "कट कर दिया! बेवकूफ़ कहीं के।"),
            Persona("kawaii", "Kawaii idol", "🥰✨", 0xFF2B1650.toInt(), "1.6", "1.1", "hi-IN",
                "{owner}-कुन! {caller} का कॉल आ रहा है, कावाई! उठा लूँ क्या?",
                "ठीक है ठीक है, उठा रही हूँ!", "कट कर दिया, पक्का!"),
            Persona("madara", "Madara-style (deep)", "👁️🔥", 0xFF1A0A0F.toInt(), "0.6", "0.85", "hi-IN",
                "{owner}। {caller} का कॉल आ रहा है। फैसला तुम्हारा है, उठाऊँ या काट दूँ?",
                "ठीक है। कॉल उठा रहा हूँ।", "कॉल खत्म। अब कोई तुम्हें परेशान नहीं करेगा।"),
            Persona("jarvis", "Jarvis-style (English)", "🤖💠", 0xFF08202B.toInt(), "0.85", "1.0", "en-GB",
                "Sir, {caller} is calling. Shall I answer or decline?",
                "Answering now, sir.", "Call declined, sir.")
        )

        val THEMES = linkedMapOf(
            "Sakura 🌸" to listOf("#FF6FA5", "#1A0B18", "#3A1030", "#2B1226", "#FFFFFF"),
            "Akatsuki 🔴" to listOf("#E0242F", "#080508", "#240A10", "#190D12", "#FFFFFF"),
            "Naruto 🍥" to listOf("#FF8A1F", "#0B1330", "#1B3A7A", "#15224A", "#FFFFFF"),
            "Cyber neon 💠" to listOf("#19F2D6", "#05060F", "#101B3D", "#0E1630", "#EAFBFF")
        )

        val DEF = mapOf(
            "name" to "Mimiko", "owner" to "बॉस", "lang" to "hi-IN", "mood" to "pyaari",
            "charUri" to "", "bgUri" to "", "lasterr" to "",
            "th_accent" to "#FF6FA5", "th_bg1" to "#1A0B18", "th_bg2" to "#3A1030", "th_card" to "#2B1226", "th_text" to "#FFFFFF",
            "cut" to "cut,कट,काट,कट कर,डिस्कनेक्ट,रख दो,band,बंद,end call,decline",
            "ans" to "utha,उठा,उठाओ,answer,आंसर,ans,receive,रिसीव,pick,हाँ बोल",
            "wake_words" to "mimiko,मिमिको,मीमिको,mimi ko,मिमी को,mimico,meemiko",
            "greet" to "हेलो जी, मैं {name} बोल रही हूँ। {owner} अभी व्यस्त हैं, आप बताइए क्या काम है?",
            "rules" to "# naam ya number = persona ya cut\n# persona: pyaari, gussa, bindaas, tsundere, kawaii, madara, jarvis\n# Mummy=pyaari\n# 98765=cut\nunknown=gussa",
            "cmd_silent" to "silent,साइलेंट,सायलेंट,चुप,mute,म्यूट",
            "cmd_vibrate" to "vibrate,वाइब्रेट,वाइब्रेशन",
            "cmd_normal" to "ring on,sound on,normal mode,घंटी चालू,रिंग चालू,रिंग ऑन,आवाज चालू",
            "cmd_dnd_on" to "dnd on,डीएनडी ऑन,डीएनडी चालू,do not disturb on,डू नॉट डिस्टर्ब,डिस्टर्ब ऑन",
            "cmd_dnd_off" to "dnd off,डीएनडी ऑफ,डीएनडी बंद,do not disturb off,डिस्टर्ब ऑफ",
            "cmd_autocut_on" to "auto cut on,autocut on,ऑटो कट ऑन,ऑटो कट चालू,सब कॉल काट",
            "cmd_autocut_off" to "auto cut off,autocut off,ऑटो कट ऑफ,ऑटो कट बंद",
            "cmd_time" to "time batao,टाइम बताओ,समय बताओ,कितने बजे,what time",
            "cmd_battery" to "battery,बैटरी",
            "cmd_repeat" to "dobara,दोबारा,फिर से बोलो,repeat"
        )
    }
}
