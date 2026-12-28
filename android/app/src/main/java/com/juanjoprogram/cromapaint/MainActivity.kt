package com.juanjoprogram.cromapaint

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import com.juanjoprogram.cromapaint.ui.CromaApp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // El color de los iconos de las barras lo pone la app según el tema elegido.
        enableEdgeToEdge()
        setContent { CromaApp(viewModel()) }
    }
}
