package com.controldeasis.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import com.controldeasis.app.ui.screens.MainAppScaffold
import com.controldeasis.app.ui.theme.ControlDeAsistenciaTheme
import com.controldeasis.app.ui.viewmodel.MainViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            ControlDeAsistenciaTheme {
                val vm: MainViewModel = viewModel()
                MainAppScaffold(viewModel = vm)
            }
        }
    }
}
