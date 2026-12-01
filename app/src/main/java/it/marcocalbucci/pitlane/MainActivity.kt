package it.marcocalbucci.pitlane

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import it.marcocalbucci.pitlane.ui.navigation.PitlaneApp
import it.marcocalbucci.pitlane.ui.theme.PitlaneTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as PitlaneApplication).container
        setContent {
            PitlaneTheme {
                PitlaneApp(container = container)
            }
        }
    }
}
