package com.luminia.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        PlayerHub.init(applicationContext)
        // Starts the media service so playback keeps going with the screen off.
        startService(Intent(this, PlaybackService::class.java))
        setContent { LuminiaApp() }
    }
}
