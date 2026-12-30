
package com.sns.phone

import android.content.Intent
import android.telecom.Call
import android.telecom.InCallService

class SNSInCallService : InCallService() {

    private val callCallback = object : Call.Callback() {
        override fun onStateChanged(call: Call, state: Int) {
            super.onStateChanged(call, state)
            SNSActiveCall.updateState(state)
            if (state == Call.STATE_DISCONNECTED) {
                call.unregisterCallback(this)
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        SNSActiveCall.attachService(this)
    }

    override fun onDestroy() {
        super.onDestroy()
        SNSActiveCall.attachService(null)
    }

    override fun onCallAdded(call: Call) {
        super.onCallAdded(call)
        SNSActiveCall.updateCall(call)
        call.registerCallback(callCallback)

        val intent = Intent(this, SNSInCallActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        startActivity(intent)
    }

    override fun onCallRemoved(call: Call) {
        super.onCallRemoved(call)
        SNSActiveCall.updateState(Call.STATE_DISCONNECTED)
    }
}



