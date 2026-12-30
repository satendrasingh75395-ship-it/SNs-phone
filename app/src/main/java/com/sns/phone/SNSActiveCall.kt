
package com.sns.phone

import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.InCallService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

object SNSActiveCall {
    private var inCallService: InCallService? = null

    private val _currentCall = MutableStateFlow<Call?>(null)
    val currentCall = _currentCall.asStateFlow()

    private val _callState = MutableStateFlow(Call.STATE_DISCONNECTED)
    val callState = _callState.asStateFlow()

    private val _phoneNumber = MutableStateFlow("")
    val phoneNumber = _phoneNumber.asStateFlow()

    private val _isMuted = MutableStateFlow(false)
    val isMuted = _isMuted.asStateFlow()

    private val _isSpeakerOn = MutableStateFlow(false)
    val isSpeakerOn = _isSpeakerOn.asStateFlow()

    private val _isOnHold = MutableStateFlow(false)
    val isOnHold = _isOnHold.asStateFlow()

    fun attachService(service: InCallService?) {
        inCallService = service
    }

    fun updateCall(call: Call?) {
        _currentCall.value = call
        if (call != null) {
            _callState.value = call.state
            _phoneNumber.value = call.details?.handle?.schemeSpecificPart ?: ""
            _isOnHold.value = (call.state == Call.STATE_HOLDING)
        } else {
            _callState.value = Call.STATE_DISCONNECTED
            _isMuted.value = false
            _isSpeakerOn.value = false
            _isOnHold.value = false
        }
    }

    fun updateState(state: Int) {
        _callState.value = state
        _isOnHold.value = (state == Call.STATE_HOLDING)
    }

    fun answer() {
        _currentCall.value?.answer(0)
    }

    fun rejectOrDisconnect() {
        val call = _currentCall.value
        if (call?.state == Call.STATE_RINGING) {
            call.reject(false, null)
        } else {
            call?.disconnect()
        }
    }

    fun toggleMute() {
        val newState = !_isMuted.value
        inCallService?.setMuted(newState)
        _isMuted.value = newState
    }

    fun toggleSpeaker() {
        val newState = !_isSpeakerOn.value
        val route = if (newState) CallAudioState.ROUTE_SPEAKER else CallAudioState.ROUTE_EARPIECE
        inCallService?.setAudioRoute(route)
        _isSpeakerOn.value = newState
    }

    fun toggleHold() {
        val call = _currentCall.value ?: return
        if (call.state == Call.STATE_HOLDING) {
            call.unhold()
        } else {
            call.hold()
        }
    }
}







