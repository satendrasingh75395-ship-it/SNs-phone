
package com.sns.phone

import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.InCallService
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf

object SNSActiveCall {

    val currentCall = mutableStateOf<Call?>(null)

    val allCalls = mutableStateListOf<Call>()

    val isMuted = mutableStateOf(false)

    val audioRoute = mutableStateOf(
        CallAudioState.ROUTE_EARPIECE
    )

    val supportedAudioRoutes = mutableStateOf(0)

    fun getRingingCall(): Call? {
        return allCalls.firstOrNull {
            it.state == Call.STATE_RINGING
        }
    }

    fun getOtherCall(): Call? {
        return allCalls.firstOrNull {
            it !== currentCall.value &&
            it.state != Call.STATE_DISCONNECTED
        }
    }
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

        if (!SNSActiveCall.allCalls.contains(call)) {
            SNSActiveCall.allCalls.add(call)
        }

        if (SNSActiveCall.currentCall.value == null) {
            SNSActiveCall.currentCall.value = call
        }

        call.registerCallback(object : Call.Callback() {
            override fun onStateChanged(
                changedCall: Call,
                state: Int
            ) {
                if (state == Call.STATE_DISCONNECTED) {
                    SNSActiveCall.allCalls.remove(changedCall)

                    if (SNSActiveCall.currentCall.value === changedCall) {
                        SNSActiveCall.currentCall.value =
                            SNSActiveCall.allCalls.firstOrNull()
                    }
                }
            }
        })
    }

    override fun onCallRemoved(call: Call) {
        super.onCallRemoved(call)

        SNSActiveCall.allCalls.remove(call)

        if (SNSActiveCall.currentCall.value === call) {
            SNSActiveCall.currentCall.value =
                SNSActiveCall.allCalls.firstOrNull()
        }
    }

    override fun onCallAudioStateChanged(
        audioState: CallAudioState
    ) {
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

    fun answerWaitingCall() {
        SNSActiveCall.getRingingCall()?.answer(
            android.telecom.VideoProfile.STATE_AUDIO_ONLY
        )
    }

    fun rejectWaitingCall() {
        SNSActiveCall.getRingingCall()?.reject(false, null)
    }

    fun switchCall() {
        val other = SNSActiveCall.getOtherCall() ?: return

        val current = SNSActiveCall.currentCall.value

        if (current?.state == Call.STATE_ACTIVE) {
            current.hold()
        }

        if (other.state == Call.STATE_HOLDING) {
            other.unhold()
        }

        SNSActiveCall.currentCall.value = other
    }

    override fun onDestroy() {
        if (instance === this) {
            instance = null
        }

        super.onDestroy()
    }
}



