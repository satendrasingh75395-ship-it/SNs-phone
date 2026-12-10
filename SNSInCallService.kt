
package com.sns.phone

import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.InCallService
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf

object SNSActiveCall {
    val currentCall = mutableStateOf<Call?>(null)
    val calls = mutableStateListOf<Call>()
    val muted = mutableStateOf(false)
    val route = mutableStateOf(CallAudioState.ROUTE_EARPIECE)
    val supportedRoutes = mutableStateOf(0)
}

class SNSInCallService : InCallService() {

    companion object {
        @Volatile
        var instance: SNSInCallService? = null
    }

    override fun onCreate() {
        super.onCreate()
        instance = this
    }

    override fun onCallAdded(call: Call) {
        super.onCallAdded(call)

        if (!SNSActiveCall.calls.contains(call)) {
            SNSActiveCall.calls.add(call)
        }

        if (SNSActiveCall.currentCall.value == null) {
            SNSActiveCall.currentCall.value = call
        }

        call.registerCallback(object : Call.Callback() {
            override fun onStateChanged(call: Call, state: Int) {
                if (state == Call.STATE_DISCONNECTED) {
                    SNSActiveCall.calls.remove(call)

                    if (SNSActiveCall.currentCall.value === call) {
                        SNSActiveCall.currentCall.value =
                            SNSActiveCall.calls.firstOrNull()
                    }
                }
            }
        })
    }

    override fun onCallRemoved(call: Call) {
        super.onCallRemoved(call)

        SNSActiveCall.calls.remove(call)

        if (SNSActiveCall.currentCall.value === call) {
            SNSActiveCall.currentCall.value =
                SNSActiveCall.calls.firstOrNull()
        }
    }

    override fun onCallAudioStateChanged(audioState: CallAudioState) {
        super.onCallAudioStateChanged(audioState)

        SNSActiveCall.route.value = audioState.route
        SNSActiveCall.supportedRoutes.value =
            audioState.supportedRouteMask
    }

    fun speaker(on: Boolean) {
        setAudioRoute(
            if (on) CallAudioState.ROUTE_SPEAKER
            else CallAudioState.ROUTE_EARPIECE
        )
    }

    fun mute(on: Boolean) {
        setMuted(on)
        SNSActiveCall.muted.value = on
    }

    fun answer(call: Call) {
        call.answer(android.telecom.VideoProfile.STATE_AUDIO_ONLY)
    }

    fun reject(call: Call) {
        call.reject(false, null)
    }

    fun hold(call: Call) {
        if (call.state == Call.STATE_HOLDING) {
            call.unhold()
        } else {
            call.hold()
        }
    }

    override fun onDestroy() {
        if (instance === this) {
            instance = null
        }
        super.onDestroy()
    }
}
