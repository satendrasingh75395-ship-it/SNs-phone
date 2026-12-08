package com.sns.phone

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
    }

    override fun onCallRemoved(call: Call) {
        super.onCallRemoved(call)

        if (SNSActiveCall.currentCall === call) {
            SNSActiveCall.currentCall = null
        }
    }
}
