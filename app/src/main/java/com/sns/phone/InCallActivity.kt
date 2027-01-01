package com.example.myapp

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.widget.Button
import android.widget.Chronometer
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

class InCallActivity : AppCompatActivity() {

    private lateinit var callRecorder: CallRecorder
    private var isRecording = false
    private var isMuted = false
    private var isSpeakerOn = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_in_call)

        callRecorder = CallRecorder(this)
        val audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager

        val number = intent.getStringExtra("PHONE_NUMBER") ?: "+91 98765 43210"
        val name = intent.getStringExtra("CONTACT_NAME") ?: number
        val photoUri = intent.getStringExtra("PHOTO_URI")

        findViewById<TextView>(R.id.tvInCallName).text = name
        findViewById<TextView>(R.id.tvInCallNumber).text = number
        photoUri?.let { findViewById<ImageView>(R.id.ivInCallPhoto).setImageURI(Uri.parse(it)) }

        val chronometer = findViewById<Chronometer>(R.id.callChronometer)
        chronometer.base = SystemClock.elapsedRealtime()
        chronometer.start()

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
            if (!isRecording) {
                callRecorder.startRecording(number)
                isRecording = true
                btnRecord.text = "REC ●"
                Toast.makeText(this, "कॉल रिकॉर्डिंग शुरू हो गई", Toast.LENGTH_SHORT).show()
            } else {
                callRecorder.stopRecording()
                isRecording = false
                btnRecord.text = "Record"
                Toast.makeText(this, "रिकॉर्डिंग सेव हो गई", Toast.LENGTH_SHORT).show()
            }
        }

        findViewById<TextView>(R.id.btnEndCall).setOnClickListener {
            if (isRecording) callRecorder.stopRecording()
            chronometer.stop()
            val durationText = chronometer.text.toString()
            val endIntent = Intent(this, CallEndedActivity::class.java).apply {
                putExtra("PHONE_NUMBER", number)
                putExtra("CALL_DURATION", durationText)
            }
            startActivity(endIntent)
            finish()
        }
    }
}


