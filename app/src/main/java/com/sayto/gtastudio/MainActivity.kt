package com.sayto.gtastudio

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.ui.graphics.toArgb
import com.sayto.gtastudio.core.di.AppContainer
import com.sayto.gtastudio.core.navigation.SaytoGtaStudioApp
import com.sayto.gtastudio.core.theme.SaytoColors

class MainActivity : ComponentActivity() {
    private val appContainer by lazy { AppContainer(applicationContext) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(SaytoColors.DeepCharcoal.toArgb()),
            navigationBarStyle = SystemBarStyle.dark(SaytoColors.CharcoalElevated.toArgb())
        )
        setContent {
            SaytoGtaStudioApp(
                appContext = applicationContext,
                container = appContainer
            )
        }
    }
}
