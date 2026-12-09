package com.example

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.screen.TerminalScreen
import com.example.ui.theme.BtcPulseTheme
import com.example.viewmodel.AiAnalysisViewModel
import com.example.viewmodel.TerminalViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        setContent {
            BtcPulseTheme {
                val terminalViewModel: TerminalViewModel = viewModel()
                val aiViewModel: AiAnalysisViewModel = viewModel()
                TerminalScreen(
                    viewModel = terminalViewModel,
                    aiViewModel = aiViewModel
                )
            }
        }
    }
}
