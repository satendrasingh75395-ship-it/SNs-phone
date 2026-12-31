
package com.sns.phone

import android.content.Intent
import android.telecom.Call
import android.telecom.InCallService

object SNSCallHolder {
    var currentCall: Call? = null
    var lastNumber: String = ""
    var callStartMillis: Long = 0L
}

class SNSInCallService : InCallService() {

    private val callback = object : Call.Callback() {
        override fun onStateChanged(call: Call, state: Int) {
            if (state == Call.STATE_ACTIVE && SNSCallHolder.callStartMillis == 0L) {
                SNSCallHolder.callStartMillis = System.currentTimeMillis()
            } else if (state == Call.STATE_DISCONNECTED) {
                CallRecorderHelper.stopRecording()
                val durationSec = if (SNSCallHolder.callStartMillis > 0L) {
                    (System.currentTimeMillis() - SNSCallHolder.callStartMillis) / 1000L
                } else 0L
                val number = SNSCallHolder.lastNumber
                SNSCallHolder.currentCall = null
                SNSCallHolder.callStartMillis = 0L

                val endedIntent = Intent(this@SNSInCallService, CallEndedActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    putExtra("number", number)
                    putExtra("duration", durationSec)
                }
                startActivity(endedIntent)
            }
        }
    }

    override fun onCallAdded(call: Call) {
        super.onCallAdded(call)
        SNSCallHolder.currentCall = call
        SNSCallHolder.lastNumber = call.details.handle?.schemeSpecificPart ?: "Unknown"
        call.registerCallback(callback)

        val intent = Intent(this, SNSInCallActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra("number", SNSCallHolder.lastNumber)
            putExtra("is_incoming", call.state == Call.STATE_RINGING)
        }
        startActivity(intent)
    }

    override fun onCallRemoved(call: Call) {
        call.unregisterCallback(callback)
        super.onCallRemoved(call)
    }
}

