package com.sns.phone

import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.InCallService
import android.telecom.VideoProfile
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf

object SNSActiveCall {

    val currentCall = mutableStateOf<Call?>(null)

    val calls = mutableStateListOf<Call>()

    val muted = mutableStateOf(false)

    val route = mutableStateOf(
        CallAudioState.ROUTE_EARPIECE
    )

    val supportedRoutes = mutableStateOf(0)

    val isSpeakerOn = mutableStateOf(false)
}

class SNSInCallService : InCallService() {

    companion object {
        @Volatile
        var instance: SNSInCallService? = null
    }

    private val callbacks =
        mutableMapOf<Call, Call.Callback>()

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

        val callback = object : Call.Callback() {

            override fun onStateChanged(
                call: Call,
                state: Int
            ) {
                if (state == Call.STATE_DISCONNECTED) {
                    removeCall(call)
                }
            }
        }

        callbacks[call] = callback
        call.registerCallback(callback)
    }

    override fun onCallRemoved(call: Call) {
        removeCall(call)
        super.onCallRemoved(call)
    }

    private fun removeCall(call: Call) {

        callbacks.remove(call)?.let {
            runCatching {
                call.unregisterCallback(it)
            }
        }

        SNSActiveCall.calls.remove(call)

        if (SNSActiveCall.currentCall.value === call) {
            SNSActiveCall.currentCall.value =
                SNSActiveCall.calls.firstOrNull()
        }

        if (SNSActiveCall.calls.isEmpty()) {
            SNSActiveCall.muted.value = false
            SNSActiveCall.isSpeakerOn.value = false
        }
    }

    override fun onCallAudioStateChanged(
        audioState: CallAudioState
    ) {
        super.onCallAudioStateChanged(audioState)

        SNSActiveCall.route.value =
            audioState.route

        SNSActiveCall.supportedRoutes.value =
            audioState.supportedRouteMask

        SNSActiveCall.isSpeakerOn.value =
            audioState.route == CallAudioState.ROUTE_SPEAKER
    }

    fun speaker(on: Boolean) {

        val targetRoute =
            if (on) {
                CallAudioState.ROUTE_SPEAKER
            } else {
                CallAudioState.ROUTE_EARPIECE
            }

        runCatching {
            setAudioRoute(targetRoute)
        }

        SNSActiveCall.isSpeakerOn.value = on
    }

    fun mute(on: Boolean) {

        runCatching {
            setMuted(on)
            SNSActiveCall.muted.value = on
        }
    }

    fun answer(call: Call) {

        if (call.state == Call.STATE_RINGING) {
            runCatching {
                call.answer(
                    VideoProfile.STATE_AUDIO_ONLY
                )
            }
        }
    }

    fun reject(call: Call) {

        if (call.state == Call.STATE_RINGING) {
            runCatching {
                call.reject(false, null)
            }
        }
    }

    fun hold(call: Call) {

        runCatching {
            when (call.state) {
                Call.STATE_ACTIVE -> call.hold()
                Call.STATE_HOLDING -> call.unhold()
            }
        }
    }

    fun endCall(call: Call) {
        runCatching {
            call.disconnect()
        }
    }

    fun sendDtmf(
        call: Call,
        digit: Char
    ) {
        if (digit in '0'..'9' || digit == '*' || digit == '#') {
            runCatching {
                call.playDtmfTone(digit)
            }
        }
    }

    fun stopDtmf(call: Call) {
        runCatching {
            call.stopDtmfTone()
        }
    }

    override fun onDestroy() {

        callbacks.forEach { (call, callback) ->
            runCatching {
                call.unregisterCallback(callback)
            }
        }

        callbacks.clear()

        if (instance === this) {
            instance = null
        }

        super.onDestroy()
    }
}
