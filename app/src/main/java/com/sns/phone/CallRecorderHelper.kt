package com.sns.phone

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

object CallRecorderHelper {
    private var recorder: MediaRecorder? = null
    var isRecording = false
        private set
    var currentFilePath: String? = null
        private set

    fun startRecording(context: Context, phoneNumber: String): Boolean {
        if (isRecording) return true
        return try {
            val dir = File(context.getExternalFilesDir(null), "CallRecordings")
            if (!dir.exists()) dir.mkdirs()

            val time = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
            val safeNum = phoneNumber.replace(Regex("[^0-9+]"), "")
            val outFile = File(dir, "REC_${safeNum}_$time.m4a")
            currentFilePath = outFile.absolutePath

            recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }

            recorder?.apply {
                setAudioSource(MediaRecorder.AudioSource.VOICE_COMMUNICATION)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioSamplingRate(16000)
                setAudioEncodingBitRate(64000)
                setOutputFile(currentFilePath)
                prepare()
                start()
            }
            isRecording = true
            true
        } catch (e: Exception) {
            // Fallback to MIC if VOICE_COMMUNICATION is blocked by device OEM
            try {
                recorder?.reset()
                recorder?.apply {
                    setAudioSource(MediaRecorder.AudioSource.MIC)
                    setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                    setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                    setOutputFile(currentFilePath)
                    prepare()
                    start()
                }
                isRecording = true
                true
            } catch (ex: Exception) {
                stopRecording()
                false
            }
        }
    }

    fun stopRecording(): String? {
        return try {
            recorder?.stop()
            recorder?.release()
            recorder = null
            isRecording = false
            currentFilePath
        } catch (e: Exception) {
            recorder?.release()
            recorder = null
            isRecording = false
            null
        }
    }
}







                    
