package com.mimiko.app

import android.content.Context

class Prefs(c: Context) {
    private val p = c.getSharedPreferences("mimiko", Context.MODE_PRIVATE)
    fun g(k: String): String = p.getString(k, DEF[k] ?: "") ?: ""
    fun put(k: String, v: String) = p.edit().putString(k, v).apply()
    fun b(k: String): Boolean = p.getBoolean(k, false)
    fun putB(k: String, v: Boolean) = p.edit().putBoolean(k, v).apply()

    companion object {
        val MOODS = listOf("pyaari", "gussa", "bindaas")
        val EMOJI = mapOf("pyaari" to "👉😊", "gussa" to "😡☝️", "bindaas" to "😎👉")
        val BG = mapOf("pyaari" to 0xFF3A1030.toInt(), "gussa" to 0xFF3B0A12.toInt(), "bindaas" to 0xFF10203A.toInt())
        val DEF = mapOf(
            "name" to "Mimiko", "owner" to "बॉस", "lang" to "hi-IN", "mood" to "pyaari",
            "pitch" to "1.25", "rate" to "1.0", "voice" to "", "charUri" to "",
            "cut" to "cut,कट,काट,कट कर,डिस्कनेक्ट,रख दो,band,बंद,end call",
            "ans" to "utha,उठा,उठाओ,answer,आंसर,ans,receive,रिसीव,pick,हाँ बोल",
            "greet" to "हेलो जी, मैं {name} बोल रही हूँ। {owner} अभी व्यस्त हैं, आप बताइए क्या काम है?",
            "ring_pyaari" to "{owner}, {caller} का कॉल आ रहा है। उठा लूँ या काट दूँ?\nसुनो ना {owner}, {caller} कॉल कर रहे हैं। बताओ क्या करूँ?",
            "ans_pyaari" to "ठीक है, अभी उठाती हूँ।", "cut_pyaari" to "ठीक है, काट दिया।",
            "ring_gussa" to "{owner}! {caller} का कॉल बज रहा है, कब से! जल्दी बोलो उठाऊँ या नहीं!\nअरे कहाँ हो {owner}! फोन उठाओ, {caller} का कॉल है!",
            "ans_gussa" to "हाँ हाँ, उठा रही हूँ! अगली बार जल्दी बोलना।", "cut_gussa" to "काट दिया! ऐसे लोगों के कॉल मत उठाओ।",
            "ring_bindaas" to "ओए {owner}, {caller} का फोन आया है। बोल, उठाऊँ या काट दूँ?",
            "ans_bindaas" to "चल, उठा लिया।", "cut_bindaas" to "कट कर दिया, टेंशन नहीं लेने का।"
        )
    }
}
