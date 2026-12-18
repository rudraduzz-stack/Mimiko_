package com.mimiko.app

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.WindowManager

class CallScreenActivity : Activity() {
    companion object { var cur: CallScreenActivity? = null }

    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
        cur = this
        setShowWhenLocked(true); setTurnScreenOn(true)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or WindowManager.LayoutParams.FLAG_FULLSCREEN)
        render()
    }

    override fun onNewIntent(i: Intent) { super.onNewIntent(i); setIntent(i); render() }

    private fun render() {
        val p = Prefs(this)
        fun go(a: String) { startService(Intent(this, CallService::class.java).setAction(a)) }
        setContentView(Ui.callView(this, p, intent.getStringExtra("name") ?: "", intent.getStringExtra("num") ?: "",
            intent.getStringExtra("line") ?: "", intent.getStringExtra("mood") ?: p.g("mood"),
            { go(CallService.ACT_ANSWER) }, { go(CallService.ACT_CUT) }))
    }

    override fun onDestroy() { if (cur === this) cur = null; super.onDestroy() }
}
