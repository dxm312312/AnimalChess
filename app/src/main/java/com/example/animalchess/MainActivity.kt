package com.example.animalchess

import android.media.MediaPlayer
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Scaffold
import androidx.compose.ui.Modifier
import com.example.animalchess.ui.game.AnimalChessApp
import com.example.animalchess.ui.theme.AnimalChessTheme

class MainActivity : ComponentActivity() {
    private var bgmPlayer: MediaPlayer? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        bgmPlayer = MediaPlayer.create(this, R.raw.cheerful_long)?.apply {
            isLooping = true
            setVolume(0.35f, 0.35f)
        }
        setContent {
            AnimalChessTheme {
                Scaffold(modifier = Modifier.fillMaxSize()) {
                    AnimalChessApp()
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        bgmPlayer?.start()
    }

    override fun onStop() {
        super.onStop()
        if (bgmPlayer?.isPlaying == true) {
            bgmPlayer?.pause()
        }
    }

    override fun onDestroy() {
        bgmPlayer?.release()
        bgmPlayer = null
        super.onDestroy()
    }
}