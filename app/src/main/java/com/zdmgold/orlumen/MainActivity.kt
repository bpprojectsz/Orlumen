package com.zdmgold.orlumen

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.zdmgold.orlumen.platform.monetization.AdActionTracker
import com.zdmgold.orlumen.ui.OrlumenApp
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var adActionTracker: AdActionTracker

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        adActionTracker.attach(this)
        enableEdgeToEdge()
        setContent { OrlumenApp(adActionTracker) }
    }
}
