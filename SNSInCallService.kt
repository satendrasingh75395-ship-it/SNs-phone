
package com.sns.phone

import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.InCallService
import androidx.compose.runtime.mutableStateOf

object SNSActiveCall {
    val currentCall = mutableStateOf<Call?>(null)
    val isMuted = mutableStateOf(false)
    val audioRoute = mutableStateOf(CallAudioState.ROUTE_EARPIECE)
    val supportedAudioRoutes = mutableStateOf(0)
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
        SNSActiveCall.currentCall.value = call
    }

    override fun onCallRemoved(call: Call) {
        super.onCallRemoved(call)

        if (SNSActiveCall.currentCall.value === call) {
            SNSActiveCall.currentCall.value = null
        }
    }

    override fun onCallAudioStateChanged(audioState: CallAudioState) {
        super.onCallAudioStateChanged(audioState)

        SNSActiveCall.audioRoute.value = audioState.route
        SNSActiveCall.supportedAudioRoutes.value =
            audioState.supportedRouteMask
    }

    fun toggleMute(mute: Boolean) {
        setMuted(mute)
        SNSActiveCall.isMuted.value = mute
    }

    fun setSpeaker(enabled: Boolean) {
        val route = if (enabled) {
            CallAudioState.ROUTE_SPEAKER
        } else {
            CallAudioState.ROUTE_EARPIECE
        }
        setAudioRoute(route)
    }

    fun setBluetooth() {
        val routes = SNSActiveCall.supportedAudioRoutes.value
        if ((routes and CallAudioState.ROUTE_BLUETOOTH) != 0) {
            setAudioRoute(CallAudioState.ROUTE_BLUETOOTH)
        }
    }

    override fun onDestroy() {
        if (instance === this) {
            instance = null
        }
        super.onDestroy()
    }
}


