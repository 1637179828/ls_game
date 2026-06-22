package com.luo163.ls_game

import android.content.pm.ActivityInfo
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.luo163.ls_game.data.PlayerProfileStore
import com.luo163.ls_game.model.PlayerProfile
import com.luo163.ls_game.ui.SystemUiHelper
import com.luo163.ls_game.ui.game.GameScreen
import com.luo163.ls_game.ui.start.StartScreen
import com.luo163.ls_game.ui.theme.Ls_gameTheme

class MainActivity : ComponentActivity() {

    private lateinit var profileStore: PlayerProfileStore

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        profileStore = PlayerProfileStore(applicationContext)
        enableEdgeToEdge()
        SystemUiHelper.applyImmersive(this)
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT

        setContent {
            Ls_gameTheme(darkTheme = true, dynamicColor = false) {
                var currentProfile by remember { mutableStateOf(profileStore.load()) }

                LaunchedEffect(currentProfile) {
                    requestedOrientation = if (currentProfile == null) {
                        ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                    } else {
                        ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                    }
                    SystemUiHelper.applyImmersive(this@MainActivity)
                }

                if (currentProfile == null) {
                    StartScreen(
                        onStartGame = { profile ->
                            profileStore.save(profile)
                            currentProfile = profile
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    GameScreen(
                        profile = currentProfile!!,
                        onBack = {
                            profileStore.clear()
                            currentProfile = null
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            SystemUiHelper.applyImmersive(this)
        }
    }
}
