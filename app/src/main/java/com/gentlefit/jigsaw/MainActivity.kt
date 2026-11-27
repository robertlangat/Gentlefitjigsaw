package com.gentlefit.jigsaw

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.gentlefit.jigsaw.ui.GentleFitNavHost
import com.gentlefit.jigsaw.ui.theme.GentleFitTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            GentleFitTheme {
                GentleFitNavHost()
            }
        }
    }
}
