package com.example.sound

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.SoundPool
import android.os.Build
import android.util.Log

class SoundManager(private val context: Context) {

    private var soundPool: SoundPool? = null

    // Maps sound NAME -> soundPool resource ID
    private val soundIds = mutableMapOf<String, Int>()

    // Tracks which sound IDs have finished loading (ready to play)
    private val loadedSounds = mutableSetOf<Int>()

    // If user taps before load is ready, queue the name here
    private var pendingPlay: String? = null

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    init {
        setupSoundPool()
    }

    private fun setupSoundPool() {
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()

        soundPool = SoundPool.Builder()
            .setMaxStreams(5)
            .setAudioAttributes(audioAttributes)
            .build()

        // Listen for when each sound has finished loading
        soundPool?.setOnLoadCompleteListener { _, sampleId, status ->
            if (status == 0) {
                loadedSounds.add(sampleId)
                Log.d("SoundManager", "Sound loaded: sampleId=$sampleId")

                // If the user already tapped a sound while it was loading, play it now
                val pending = pendingPlay
                if (pending != null && soundIds[pending] == sampleId) {
                    pendingPlay = null
                    playNow(sampleId)
                }
            } else {
                Log.e("SoundManager", "Failed to load sound sampleId=$sampleId, status=$status")
            }
        }
    }

    fun loadSound(name: String, resourceId: Int) {
        val id = soundPool?.load(context, resourceId, 1) ?: return
        if (id != -1) {
            soundIds[name] = id
            Log.d("SoundManager", "Queued load: $name -> sampleId=$id")
        }
    }

    fun playSound(name: String) {
        val id = soundIds[name]
        if (id == null) {
            Log.e("SoundManager", "Sound not found: $name")
            return
        }

        if (id in loadedSounds) {
            // Sound is ready — play immediately
            playNow(id)
        } else {
            // Sound still loading — save it and play as soon as it's ready
            Log.d("SoundManager", "Sound not ready yet, queuing: $name")
            pendingPlay = name
        }
    }

    private fun playNow(soundId: Int) {
        soundPool?.play(soundId, 1.0f, 1.0f, 1, 0, 1.0f)
    }

    /**
     * Toggle "mic overlay" mode.
     * When enabled, switches the audio mode to MODE_IN_COMMUNICATION so the
     * Android audio stack keeps the mic path open — giving a better chance
     * for the sound to bleed into VOIP apps like Discord / WhatsApp.
     */
    fun enableCommunicationMode(enable: Boolean) {
        try {
            if (enable) {
                audioManager.mode = AudioManager.MODE_IN_COMMUNICATION

                @Suppress("DEPRECATION")
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S &&
                    audioManager.isBluetoothScoAvailableOffCall
                ) {
                    audioManager.startBluetoothSco()
                    audioManager.isBluetoothScoOn = true
                }
            } else {
                audioManager.mode = AudioManager.MODE_NORMAL

                @Suppress("DEPRECATION")
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
                    audioManager.stopBluetoothSco()
                    audioManager.isBluetoothScoOn = false
                }

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    audioManager.clearCommunicationDevice()
                }
            }
        } catch (e: Exception) {
            Log.e("SoundManager", "Error setting communication mode", e)
        }
    }

    fun getSoundNames(): List<String> = soundIds.keys.toList()

    fun release() {
        enableCommunicationMode(false)
        soundPool?.release()
        soundPool = null
    }
}
