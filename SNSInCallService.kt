
package com.sns.phone

import android.content.Intent
import android.telecom.Call
import android.telecom.InCallService
import androidx.compose.runtime.mutableStateOf

object SNSActiveCall {
    val currentCall = mutableStateOf<Call?>(null)
}

class SNSInCallService : InCallService() {

    override fun onCallAdded(call: Call) {
        super.onCallAdded(call)

        SNSActiveCall.currentCall.value = call

        try {
            val intent = Intent(
                this,
                SNSInCallActivity::class.java
            ).apply {
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
                )
            }

            startActivity(intent)

        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    override fun onCallRemoved(call: Call) {
        super.onCallRemoved(call)

        if (SNSActiveCall.currentCall.value === call) {
            SNSActiveCall.currentCall.value = null
        }
    }
}
