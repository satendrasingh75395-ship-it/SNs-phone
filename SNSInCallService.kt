
package com.sns.phone

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.InCallService
import android.telecom.VideoProfile
import android.util.Log
import android.widget.Toast
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.core.app.NotificationCompat

object SNSActiveCall {
    val currentCall = mutableStateOf<Call?>(null)
    val calls = mutableStateListOf<Call>()
    val muted = mutableStateOf(false)
    val route = mutableIntStateOf(CallAudioState.ROUTE_EARPIECE)
    val supportedRoutes = mutableIntStateOf(0)
    val isSpeakerOn = mutableStateOf(false)
    val lastNumber = mutableStateOf("")
    val callEnded = mutableStateOf(false)
    val callState = mutableIntStateOf(Call.STATE_NEW)
}

class SNSInCallService : InCallService() {

    companion object {
        @Volatile
        var instance: SNSInCallService? = null

        private const val TAG = "SNSInCallService"
        private const val CHANNEL_ID = "sns_calls"
        private const val NOTIFICATION_ID = 7001
    }

    private val callbacks = mutableMapOf<Call, Call.Callback>()

    override fun onCreate() {
        super.onCreate()
        instance = this
        createCallNotificationChannel()

        Log.d(TAG, "Service Created")

        Toast.makeText(
            this,
            "SNS Service Started",
            Toast.LENGTH_LONG
        ).show()
    }

    override fun onBind(intent: Intent): IBinder? {
        Log.d(TAG, "Service Bound")

        Toast.makeText(
            this,
            "SNS Service Bound",
            Toast.LENGTH_LONG
        ).show()

        return super.onBind(intent)
    }

    override fun onCallAdded(call: Call) {
        super.onCallAdded(call)

        Log.d(TAG, "Call Added")

        Toast.makeText(
            this,
            "SNS Service: Call Added",
            Toast.LENGTH_LONG
        ).show()

        if (!SNSActiveCall.calls.contains(call)) {
            SNSActiveCall.calls.add(call)
        }

        SNSActiveCall.currentCall.value = call
        SNSActiveCall.lastNumber.value =
            call.details.handle?.schemeSpecificPart.orEmpty()
        SNSActiveCall.callEnded.value = false
        SNSActiveCall.callState.intValue = call.state

        val callback = object : Call.Callback() {

            override fun onStateChanged(
                call: Call,
                state: Int
            ) {
                SNSActiveCall.callState.intValue = state

                val number =
                    call.details.handle?.schemeSpecificPart.orEmpty()

                if (number.isNotBlank()) {
                    SNSActiveCall.lastNumber.value = number
                }

                if (state == Call.STATE_DISCONNECTED) {
                    SNSActiveCall.callEnded.value = true
                }

                Log.d(TAG, "Call State Changed: $state")
            }
        }

        callbacks[call] = callback
        call.registerCallback(callback)

        openCallScreen()
    }

    override fun onBringToForeground(showDialpad: Boolean) {
        super.onBringToForeground(showDialpad)
        openCallScreen(showDialpad)
    }

    private fun openCallScreen(
        showDialpad: Boolean = false
    ) {
        Log.d(TAG, "Opening Call Screen")

        Toast.makeText(
            this,
            "SNS: Opening Call Screen",
            Toast.LENGTH_LONG
        ).show()

        val intent = Intent(
            this,
            SNSInCallActivity::class.java
        ).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
            )
            putExtra("SHOW_DIALPAD", showDialpad)
        }

        try {
            startActivity(intent)
        } catch (e: Exception) {
            Log.e(TAG, "Screen Opening Error", e)

            Toast.makeText(
                this,
                "Screen Error: ${e.message}",
                Toast.LENGTH_LONG
            ).show()
        }

        showCallNotification()
    }

    private fun createCallNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "SNS Phone Calls",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "SNS Phone call screen"
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }

            getSystemService(NotificationManager::class.java)
                .createNotificationChannel(channel)
        }
    }

    private fun showCallNotification() {
        val intent = Intent(
            this,
            SNSInCallActivity::class.java
        ).apply {
            flags =
                Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
        }

        val pendingIntent = PendingIntent.getActivity(
            this,
            NOTIFICATION_ID,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or
                PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(
            this,
            CHANNEL_ID
        )
            .setSmallIcon(android.R.drawable.sym_action_call)
            .setContentTitle("SNS Phone")
            .setContentText("Tap to open call screen")
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setOngoing(true)
            .setFullScreenIntent(pendingIntent, true)
            .setContentIntent(pendingIntent)
            .build()

        try {
            getSystemService(NotificationManager::class.java)
                .notify(NOTIFICATION_ID, notification)
        } catch (e: Exception) {
            Log.e(TAG, "Notification Error", e)
        }
    }

    override fun onCallRemoved(call: Call) {
        callbacks.remove(call)?.let {
            runCatching {
                call.unregisterCallback(it)
            }
        }

        SNSActiveCall.calls.remove(call)

        if (SNSActiveCall.currentCall.value === call) {
            val nextCall = SNSActiveCall.calls.firstOrNull()

            SNSActiveCall.currentCall.value = nextCall

            if (nextCall != null) {
                SNSActiveCall.lastNumber.value =
                    nextCall.details.handle?.schemeSpecificPart.orEmpty()

                SNSActiveCall.callState.intValue = nextCall.state
                SNSActiveCall.callEnded.value = false
            }
        }

        if (SNSActiveCall.calls.isEmpty()) {
            SNSActiveCall.muted.value = false
            SNSActiveCall.isSpeakerOn.value = false

            runCatching {
                getSystemService(NotificationManager::class.java)
                    .cancel(NOTIFICATION_ID)
            }
        }

        super.onCallRemoved(call)
    }

    override fun onCallAudioStateChanged(
        audioState: CallAudioState
    ) {
        super.onCallAudioStateChanged(audioState)

        SNSActiveCall.route.intValue = audioState.route
        SNSActiveCall.supportedRoutes.intValue =
            audioState.supportedRouteMask

        SNSActiveCall.isSpeakerOn.value =
            audioState.route == CallAudioState.ROUTE_SPEAKER
    }

    fun speaker(on: Boolean) {
        val target = if (on) {
            CallAudioState.ROUTE_SPEAKER
        } else {
            CallAudioState.ROUTE_EARPIECE
        }

        runCatching {
            setAudioRoute(target)
        }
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
                call.answer(VideoProfile.STATE_AUDIO_ONLY)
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

    fun sendDtmf(call: Call, digit: Char) {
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

        Log.d(TAG, "Service Destroyed")

        super.onDestroy()
    }
}






