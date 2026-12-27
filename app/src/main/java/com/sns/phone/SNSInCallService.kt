
package com.sns.phone

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import android.os.IBinder
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.InCallService
import android.telecom.VideoProfile
import android.util.Log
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
    val isBluetoothOn = mutableStateOf(false)

    val lastNumber = mutableStateOf("")
    val callEnded = mutableStateOf(false)
    val callState = mutableIntStateOf(Call.STATE_NEW)
    val isIncomingCall = mutableStateOf(false)
}

class SNSInCallService : InCallService() {

    companion object {
        @Volatile
        var instance: SNSInCallService? = null

        private const val TAG = "SNSInCallService"
        private const val INCOMING_CHANNEL = "sns_incoming_alert_v3"
        private const val OUTGOING_CHANNEL = "sns_outgoing_call_v3"
        private const val NOTIFICATION_ID = 7001
    }

    private val callbacks = mutableMapOf<Call, Call.Callback>()

    override fun onCreate() {
        super.onCreate()
        instance = this
        createCallNotificationChannels()
        Log.d(TAG, "Service Created")
    }

    override fun onBind(intent: Intent): IBinder? {
        Log.d(TAG, "Service Bound")
        return super.onBind(intent)
    }

    override fun onCallAdded(call: Call) {
        super.onCallAdded(call)

        if (!SNSActiveCall.calls.contains(call)) {
            SNSActiveCall.calls.add(call)
        }

        SNSActiveCall.currentCall.value = call
        SNSActiveCall.lastNumber.value =
            call.details.handle?.schemeSpecificPart.orEmpty()

        SNSActiveCall.callEnded.value = false
        SNSActiveCall.callState.intValue = call.state

        SNSActiveCall.isIncomingCall.value =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                call.details.callDirection ==
                    Call.Details.DIRECTION_INCOMING
            } else {
                call.state == Call.STATE_RINGING
            }

        SNSActiveCall.muted.value = false

        val callback = object : Call.Callback() {

            override fun onStateChanged(
                changedCall: Call,
                state: Int
            ) {
                SNSActiveCall.callState.intValue = state

                val number =
                    changedCall.details.handle?.schemeSpecificPart.orEmpty()

                if (number.isNotBlank()) {
                    SNSActiveCall.lastNumber.value = number
                }

                if (state == Call.STATE_DISCONNECTED) {
                    SNSActiveCall.callEnded.value = true
                }

                showCallNotification(
                    incoming = state == Call.STATE_RINGING,
                    number = number,
                    ongoing = state != Call.STATE_DISCONNECTED
                )

                Log.d(TAG, "Call State Changed: $state")
            }

            override fun onDetailsChanged(
                changedCall: Call,
                details: Call.Details
            ) {
                super.onDetailsChanged(changedCall, details)

                val number =
                    details.handle?.schemeSpecificPart.orEmpty()

                if (number.isNotBlank()) {
                    SNSActiveCall.lastNumber.value = number
                }
            }
        }

        callbacks[call] = callback
        call.registerCallback(callback)

        showCallNotification(
            incoming = call.state == Call.STATE_RINGING,
            number = SNSActiveCall.lastNumber.value,
            ongoing = true
        )

        openCallScreen()
    }

    override fun onBringToForeground(showDialpad: Boolean) {
        super.onBringToForeground(showDialpad)
        openCallScreen(showDialpad)
    }

    private fun openCallScreen(showDialpad: Boolean = false) {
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
        }
    }

    private fun createCallNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ringtoneUri =
                RingtoneManager.getDefaultUri(
                    RingtoneManager.TYPE_RINGTONE
                )

            val audioAttributes =
                AudioAttributes.Builder()
                    .setUsage(
                        AudioAttributes.USAGE_NOTIFICATION_RINGTONE
                    )
                    .setContentType(
                        AudioAttributes.CONTENT_TYPE_SONIFICATION
                    )
                    .build()

            val incomingChannel = NotificationChannel(
                INCOMING_CHANNEL,
                "SNS Incoming Calls",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Incoming call ringtone and vibration"
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                setSound(ringtoneUri, audioAttributes)
                enableVibration(true)
                vibrationPattern =
                    longArrayOf(0, 700, 500, 700, 500)
                setBypassDnd(false)
            }

            val outgoingChannel = NotificationChannel(
                OUTGOING_CHANNEL,
                "SNS Outgoing Calls",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Outgoing call notification"
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                setSound(null, null)
                enableVibration(false)
            }

            val manager =
                getSystemService(NotificationManager::class.java)

            manager.createNotificationChannel(incomingChannel)
            manager.createNotificationChannel(outgoingChannel)
        }
    }

    private fun showCallNotification(
        incoming: Boolean,
        number: String,
        ongoing: Boolean
    ) {
        val channelId =
            if (incoming) INCOMING_CHANNEL else OUTGOING_CHANNEL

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

        val title =
            if (incoming) "Incoming call" else "SNS Phone"

        val message = number.ifBlank {
            if (incoming) "Unknown number" else "Call in progress"
        }

        val builder =
            NotificationCompat.Builder(this, channelId)
                .setSmallIcon(android.R.drawable.sym_action_call)
                .setContentTitle(title)
                .setContentText(message)
                .setCategory(NotificationCompat.CATEGORY_CALL)
                .setPriority(
                    if (incoming) {
                        NotificationCompat.PRIORITY_MAX
                    } else {
                        NotificationCompat.PRIORITY_LOW
                    }
                )
                .setOngoing(ongoing)
                .setAutoCancel(!ongoing)
                .setContentIntent(pendingIntent)

        if (incoming) {
            builder
                .setFullScreenIntent(pendingIntent, true)
                .setVisibility(
                    NotificationCompat.VISIBILITY_PUBLIC
                )
        }

        try {
            val manager =
                getSystemService(NotificationManager::class.java)

            if (ongoing) {
                manager.notify(NOTIFICATION_ID, builder.build())
            } else {
                manager.cancel(NOTIFICATION_ID)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Notification Error", e)
        }
    }

    override fun onCallRemoved(call: Call) {
        callbacks.remove(call)?.let { callback ->
            runCatching {
                call.unregisterCallback(callback)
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
            } else {
                // Keep the last number so Call Ended screen can appear.
                SNSActiveCall.callEnded.value = true
                SNSActiveCall.callState.intValue =
                    Call.STATE_DISCONNECTED
            }
        }

        if (SNSActiveCall.calls.isEmpty()) {
            SNSActiveCall.muted.value = false
            SNSActiveCall.isSpeakerOn.value = false
            SNSActiveCall.isBluetoothOn.value = false
            SNSActiveCall.route.intValue =
                CallAudioState.ROUTE_EARPIECE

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

        SNSActiveCall.isBluetoothOn.value =
            audioState.route == CallAudioState.ROUTE_BLUETOOTH
    }

    fun speaker(on: Boolean) {
        val target =
            if (on) {
                CallAudioState.ROUTE_SPEAKER
            } else {
                CallAudioState.ROUTE_EARPIECE
            }

        if (
            SNSActiveCall.supportedRoutes.intValue and target == 0
        ) {
            Log.w(TAG, "Requested speaker route is not supported")
            return
        }

        runCatching {
            setAudioRoute(target)
        }.onFailure {
            Log.e(TAG, "Speaker Error", it)
        }
    }

    fun bluetooth(on: Boolean): Boolean {
        val bluetoothRoute = CallAudioState.ROUTE_BLUETOOTH
        val supported =
            SNSActiveCall.supportedRoutes.intValue

        if (on) {
            if (supported and bluetoothRoute == 0) {
                Log.w(TAG, "Bluetooth route is not available")
                return false
            }

            return runCatching {
                setAudioRoute(bluetoothRoute)
                true
            }.onFailure {
                Log.e(TAG, "Bluetooth Error", it)
            }.getOrDefault(false)
        }

        val fallbackRoute =
            if (
                supported and CallAudioState.ROUTE_EARPIECE != 0
            ) {
                CallAudioState.ROUTE_EARPIECE
            } else {
                CallAudioState.ROUTE_SPEAKER
            }

        return runCatching {
            setAudioRoute(fallbackRoute)
            true
        }.onFailure {
            Log.e(TAG, "Bluetooth Disable Error", it)
        }.getOrDefault(false)
    }

    fun mute(on: Boolean) {
        runCatching {
            setMuted(on)
            SNSActiveCall.muted.value = on
        }.onFailure {
            Log.e(TAG, "Mute Error", it)
        }
    }

    fun answer(call: Call) {
        if (call.state == Call.STATE_RINGING) {
            runCatching {
                call.answer(VideoProfile.STATE_AUDIO_ONLY)
            }.onFailure {
                Log.e(TAG, "Answer Error", it)
            }
        }
    }

    fun reject(call: Call) {
        if (call.state == Call.STATE_RINGING) {
            runCatching {
                call.reject(false, null)
            }.onFailure {
                Log.e(TAG, "Reject Error", it)
            }
        }
    }

    fun hold(call: Call) {
        runCatching {
            when (call.state) {
                Call.STATE_ACTIVE -> call.hold()
                Call.STATE_HOLDING -> call.unhold()
            }
        }.onFailure {
            Log.e(TAG, "Hold Error", it)
        }
    }

    fun endCall(call: Call) {
        runCatching {
            call.disconnect()
        }.onFailure {
            Log.e(TAG, "End Call Error", it)
        }
    }

    fun sendDtmf(call: Call, digit: Char) {
        if (
            digit in '0'..'9' ||
            digit == '*' ||
            digit == '#'
        ) {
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
