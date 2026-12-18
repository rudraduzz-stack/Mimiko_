package com.mimiko.app

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Outline
import android.net.Uri
import android.os.Bundle
import android.view.*
import android.widget.*

class CallScreenActivity : Activity() {
    companion object { var cur: CallScreenActivity? = null }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
        cur = this
        setShowWhenLocked(true); setTurnScreenOn(true)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val p = Prefs(this); val mood = p.g("mood")
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
            setBackgroundColor(Prefs.BG[mood] ?: Color.BLACK); setPadding(dp(24), dp(40), dp(24), dp(40))
        }
        val uri = p.g("charUri")
        if (uri.isNotBlank()) {
            val iv = ImageView(this).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                try { setImageURI(Uri.parse(uri)) } catch (e: Exception) {}
                outlineProvider = object : ViewOutlineProvider() {
                    override fun getOutline(v: View, o: Outline) { o.setOval(0, 0, v.width, v.height) }
                }
                clipToOutline = true
            }
            root.addView(iv, LinearLayout.LayoutParams(dp(220), dp(220)))
        } else root.addView(TextView(this).apply { text = Prefs.EMOJI[mood]; textSize = 90f; gravity = Gravity.CENTER })
        fun tv(t: String?, sz: Float, c: Int = Color.WHITE) = TextView(this).apply {
            text = t; textSize = sz; setTextColor(c); gravity = Gravity.CENTER; setPadding(0, dp(10), 0, 0)
        }
        root.addView(tv(intent.getStringExtra("name"), 28f))
        root.addView(tv(intent.getStringExtra("num"), 14f, 0xFFBBBBBB.toInt()))
        root.addView(tv(intent.getStringExtra("line"), 20f))
        val row = LinearLayout(this).apply { gravity = Gravity.CENTER; setPadding(0, dp(30), 0, 0) }
        fun b(t: String, col: Int, a: String) = Button(this).apply {
            text = t; setTextColor(Color.WHITE); setBackgroundColor(col)
            setOnClickListener { startService(Intent(this@CallScreenActivity, CallService::class.java).setAction(a)) }
        }
        val lp = LinearLayout.LayoutParams(0, dp(64), 1f).apply { setMargins(dp(8), 0, dp(8), 0) }
        row.addView(b("उठाओ", 0xFF1FA24A.toInt(), CallService.ACT_ANSWER), lp)
        row.addView(b("काटो", 0xFFD93535.toInt(), CallService.ACT_CUT), lp)
        root.addView(row, LinearLayout.LayoutParams(-1, -2))
        setContentView(root)
    }

    override fun onDestroy() { if (cur === this) cur = null; super.onDestroy() }
}
