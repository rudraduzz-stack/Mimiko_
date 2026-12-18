package com.mimiko.app

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.view.Gravity
import android.view.View
import android.widget.*

object Ui {
    fun col(s: String, d: Int): Int = try { Color.parseColor(s.trim()) } catch (e: Exception) { d }
    fun dp(c: Context, v: Int): Int = (v * c.resources.displayMetrics.density).toInt()
    fun box(color: Int, r: Int, c: Context): GradientDrawable {
        val g = GradientDrawable(); g.setColor(color); g.cornerRadius = dp(c, r).toFloat(); return g
    }

    fun callView(c: Context, p: Prefs, name: String, num: String, line: String, mood: String,
                 onAns: () -> Unit, onCut: () -> Unit): View {
        val per = Prefs.persona(mood)
        val root = FrameLayout(c)
        root.setBackgroundColor(per.bg)
        val uri = p.g("charUri")
        if (uri.isNotBlank()) {
            val iv = ImageView(c)
            iv.scaleType = ImageView.ScaleType.CENTER_CROP
            try { iv.setImageURI(Uri.parse(uri)) } catch (e: Exception) {}
            root.addView(iv, FrameLayout.LayoutParams(-1, -1))
        } else {
            val em = TextView(c); em.text = per.emoji; em.textSize = 110f; em.gravity = Gravity.CENTER
            val lp = FrameLayout.LayoutParams(-1, -1); lp.bottomMargin = dp(c, 220)
            root.addView(em, lp)
        }
        val shade = View(c)
        shade.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(0x55000000, 0x00000000, 0xEE000000.toInt()))
        root.addView(shade, FrameLayout.LayoutParams(-1, -1))

        val top = TextView(c); top.text = per.emoji + "  Incoming call • " + per.title
        top.setTextColor(Color.WHITE); top.textSize = 14f; top.gravity = Gravity.CENTER
        val tl = FrameLayout.LayoutParams(-1, -2, Gravity.TOP); tl.topMargin = dp(c, 48)
        root.addView(top, tl)

        val col = LinearLayout(c)
        col.orientation = LinearLayout.VERTICAL; col.gravity = Gravity.CENTER_HORIZONTAL
        col.setPadding(dp(c, 24), 0, dp(c, 24), dp(c, 48))
        fun tv(t: String, sz: Float, color: Int): TextView {
            val x = TextView(c); x.text = t; x.textSize = sz; x.setTextColor(color); x.gravity = Gravity.CENTER
            x.setPadding(0, dp(c, 8), 0, 0); x.setShadowLayer(8f, 0f, 2f, Color.BLACK); return x
        }
        col.addView(tv(name, 30f, Color.WHITE))
        if (num.isNotBlank()) col.addView(tv(num, 14f, 0xFFCCCCCC.toInt()))
        col.addView(tv(line, 19f, Color.WHITE))
        val row = LinearLayout(c); row.gravity = Gravity.CENTER; row.setPadding(0, dp(c, 28), 0, 0)
        fun b(t: String, color: Int, a: () -> Unit): Button {
            val x = Button(c); x.text = t; x.setTextColor(Color.WHITE); x.textSize = 18f; x.isAllCaps = false
            x.background = box(color, 32, c); x.setOnClickListener { a() }; return x
        }
        fun lpm(): LinearLayout.LayoutParams { val l = LinearLayout.LayoutParams(0, dp(c, 64), 1f); l.setMargins(dp(c, 8), 0, dp(c, 8), 0); return l }
        row.addView(b("📞 उठाओ", 0xFF1FA24A.toInt(), onAns), lpm())
        row.addView(b("✖ काटो", 0xFFD93535.toInt(), onCut), lpm())
        col.addView(row, LinearLayout.LayoutParams(-1, -2))
        root.addView(col, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM))
        return root
    }
}
