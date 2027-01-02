package com.sns.phone

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

class InCallActivity : AppCompatActivity() {

    private var isMuted = false
    private var isSpeakerOn = false

    private var secondsElapsed = 0
    private val timerHandler = Handler(Looper.getMainLooper())
    private var timerRunnable: Runnable? = null

    private lateinit var tvCallStatus: TextView
    private lateinit var tvCallerNumber: TextView
    private lateinit var tvCallTimer: TextView
    private lateinit var activeControlsLayout: LinearLayout
    private lateinit var incomingSwipeLayout: LinearLayout

    private var callerNumber: String = "+91 9876543210"
    private var callerName: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_in_call)

        val audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager

        callerNumber = intent.getStringExtra("PHONE_NUMBER") ?: "+91 9876543210"
        callerName = intent.getStringExtra("CONTACT_NAME") ?: callerNumber

        tvCallStatus = findViewById(R.id.tvCallStatus)
        tvCallerNumber = findViewById(R.id.tvCallerNumber)
        tvCallTimer = findViewById(R.id.tvCallTimer)
        activeControlsLayout = findViewById(R.id.activeControlsLayout)
        incomingSwipeLayout = findViewById(R.id.incomingSwipeLayout)

        tvCallerNumber.text = callerName

        val btnSwipeHandle = findViewById<TextView>(R.id.btnSwipeHandle)
        var startX = 0f

        btnSwipeHandle.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    startX = event.rawX
                    true
                }
                MotionEvent.ACTION_UP -> {
                    val deltaX = event.rawX - startX
                    if (deltaX > 150) {
                        answerCall()
                    } else if (deltaX < -150) {
                        endCall()
                    }
                    true
                }
                else -> false
            }
        }

        val btnSpeaker = findViewById<Button>(R.id.btnSpeaker)
        btnSpeaker.setOnClickListener {
            isSpeakerOn = !isSpeakerOn
            @Suppress("DEPRECATION")
            audioManager.isSpeakerphoneOn = isSpeakerOn
            btnSpeaker.text = if (isSpeakerOn) "Speaker ON" else "Speaker"
        }

        val btnMute = findViewById<Button>(R.id.btnMute)
        btnMute.setOnClickListener {
            isMuted = !isMuted
            audioManager.isMicrophoneMute = isMuted
            btnMute.text = if (isMuted) "Muted" else "Mute"
        }

        val btnRecord = findViewById<Button>(R.id.btnRecord)
        btnRecord.setOnClickListener {
            if (!CallRecorderHelper.isRecording) {
                val started = CallRecorderHelper.startRecording(this, callerNumber)
                if (started) {
                    btnRecord.text = "REC ●"
                    Toast.makeText(this, "कॉल रिकॉर्डिंग शुरू हो गई", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(this, "रिकॉर्डिंग शुरू नहीं हो पाई", Toast.LENGTH_SHORT).show()
                }
            } else {
                CallRecorderHelper.stopRecording()
                btnRecord.text = "Record"
                Toast.makeText(this, "रिकॉर्डिंग सेव हो गई", Toast.LENGTH_SHORT).show()
            }
        }

        findViewById<Button>(R.id.btnEndCall).setOnClickListener {
            endCall()
        }
    }

    private fun answerCall() {
        tvCallStatus.text = "Connected"
        incomingSwipeLayout.visibility = View.GONE
        activeControlsLayout.visibility = View.VISIBLE
        tvCallTimer.visibility = View.VISIBLE
        startTimer()
    }

    private fun startTimer() {
        secondsElapsed = 0
        timerRunnable = object : Runnable {
            override fun run() {
                val mins = secondsElapsed / 60
                val secs = secondsElapsed % 60
                tvCallTimer.text = String.format("%02d:%02d", mins, secs)
                secondsElapsed++
                timerHandler.postDelayed(this, 1000)
            }
        }
        timerRunnable?.let { timerHandler.post(it) }
    }

    private fun endCall() {
        if (CallRecorderHelper.isRecording) {
            CallRecorderHelper.stopRecording()
        }
        timerRunnable?.let { timerHandler.removeCallbacks(it) }
        val durationText = tvCallTimer.text.toString()
        val endIntent = Intent(this, CallEndedActivity::class.java).apply {
            putExtra("PHONE_NUMBER", callerNumber)
            putExtra("CALL_DURATION", durationText)
        }
        startActivity(endIntent)
        finish()
    }

    override fun onDestroy() {
        super.onDestroy()
        timerRunnable?.let { timerHandler.removeCallbacks(it) }
    }
}
