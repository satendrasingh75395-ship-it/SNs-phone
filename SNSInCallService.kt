

package com.sns.phone

import android.content.Intent
import android.telecom.Call
import android.telecom.InCallService

object SNSActiveCall {
    @Volatile
    var currentCall: Call? = null
}

class SNSInCallService : InCallService() {

    override fun onCallAdded(call: Call) {
        super.onCallAdded(call)

        SNSActiveCall.currentCall = call

        val intent = Intent(this, SNSInCallActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
            )
        }

        try {
            startActivity(intent)
        } catch (_: Exception) {
            // Android may restrict background activity launch.
        }
    }

    override fun onCallRemoved(call: Call) {
        super.onCallRemoved(call)

        if (SNSActiveCall.currentCall === call) {
            SNSActiveCall.currentCall = null
        }
    }
}








