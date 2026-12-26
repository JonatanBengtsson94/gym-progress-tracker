package com.jonatanbengtsson.liftnotes

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import com.jonatanbengtsson.liftnotes.ui.navigation.AppNavigation
import com.jonatanbengtsson.liftnotes.ui.theme.LiftnotesTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            LiftnotesTheme {
                AppNavigation(modifier = Modifier.fillMaxSize())
            }
        }
    }

    override fun onStart() {
        super.onStart()
        (application as LiftnotesApplication).container.autoSync.requestSync()
    }
}
