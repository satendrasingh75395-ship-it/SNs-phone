package com.sns.phone

import android.media.AudioManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.telecom.Call
import android.view.MotionEvent
import android.view.View
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

class SNSInCallActivity : AppCompatActivity() {

    private lateinit var tvStatus: TextView
    private lateinit var tvTimer: TextView
    private lateinit var incomingLayout: View
    private lateinit var activeLayout: View
    private lateinit var btnRecord: Button
    private val handler = Handler(Looper.getMainLooper())
    private var startX = 0f
    private var seconds = 0
    private var isMuted = false
    private var isSpeaker = false

    private val timerRunnable = object : Runnable {
        override fun run() {
            seconds++
            val mins = seconds / 60
            val secs = seconds % 60
            tvTimer.text = String.format("%02d:%02d", mins, secs)
            handler.postDelayed(this, 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_in_call)

        val number = intent.getStringExtra("number") ?: SNSActiveCall.lastNumber
        val isIncoming = intent.getBooleanExtra("is_incoming", false)

        tvStatus = findViewById(R.id.tvCallStatus)
        tvTimer = findViewById(R.id.tvCallTimer)
        findViewById<TextView>(R.id.tvCallerNumber).text = number
        incomingLayout = findViewById(R.id.incomingSwipeLayout)
        activeLayout = findViewById(R.id.activeControlsLayout)
        btnRecord = findViewById(R.id.btnRecord)

        if (isIncoming) {
            incomingLayout.visibility = View.VISIBLE
            activeLayout.visibility = View.GONE
            setupSwipeGesture()
        } else {
            switchToActiveUI()
        }

        findViewById<Button>(R.id.btnMute).setOnClickListener {
            isMuted = !isMuted
            val audio = getSystemService(AUDIO_SERVICE) as AudioManager
            audio.isMicrophoneMute = isMuted
            (it as Button).text = if (isMuted) "Unmute" else "Mute"
        }

        findViewById<Button>(R.id.btnSpeaker).setOnClickListener {
            isSpeaker = !isSpeaker
            val audio = getSystemService(AUDIO_SERVICE) as AudioManager
            audio.isSpeakerphoneOn = isSpeaker
            (it as Button).text = if (isSpeaker) "Earpiece" else "Speaker"
        }

        btnRecord.setOnClickListener {
            if (CallRecorderHelper.isRecording) {
                val savedPath = CallRecorderHelper.stopRecording()
                btnRecord.text = "Record"
                Toast.makeText(this, "Saved: $savedPath", Toast.LENGTH_SHORT).show()
            } else {
                val ok = CallRecorderHelper.startRecording(this, number)
                btnRecord.text = if (ok) "Stop REC" else "Record"
                Toast.makeText(
                    this,
                    if (ok) "Recording started" else "Mic permission/busy error",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }

        findViewById<Button>(R.id.btnEndCall).setOnClickListener {
            SNSActiveCall.currentCall?.disconnect()
            finish()
        }
    }

    private fun setupSwipeGesture() {
        val handle = findViewById<View>(R.id.btnSwipeHandle)
        handle.setOnTouchListener { v, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    startX = event.rawX
                    true
                }
                MotionEvent.ACTION_UP -> {
                    val deltaX = event.rawX - startX
                    if (deltaX > 180f) {
                        SNSActiveCall.currentCall?.answer(0)
                        switchToActiveUI()
                    } else if (deltaX < -180f) {
                        SNSActiveCall.currentCall?.reject(false, null)
                        finish()
                    }
                    true
                }
                else -> false
            }
        }
    }

    private fun switchToActiveUI() {
        incomingLayout.visibility = View.GONE
        activeLayout.visibility = View.VISIBLE
        tvStatus.text = "Connected"
        tvTimer.visibility = View.VISIBLE
        handler.post(timerRunnable)
    }

    override fun onDestroy() {
        handler.removeCallbacks(timerRunnable)
        super.onDestroy()
    }
}









