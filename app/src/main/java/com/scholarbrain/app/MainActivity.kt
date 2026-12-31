package com.scholarbrain.app

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.scholarbrain.app.tools.BriefingNotifier
import com.scholarbrain.app.ui.navigation.ScholarBrainRoot
import com.scholarbrain.app.ui.theme.ScholarBrainTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        )
        val appContainer = (application as ScholarBrainApp).container
        val initialTab = intent?.getStringExtra(BriefingNotifier.EXTRA_INITIAL_TAB)
        setContent {
            ScholarBrainTheme {
                ScholarBrainRoot(
                    container = appContainer,
                    initialTabRoute = initialTab
                )
            }
        }
    }
}
