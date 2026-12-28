package com.juanjoprogram.cromapaint

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.ViewModelProvider
import com.juanjoprogram.cromapaint.ui.CromaApp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // El color de los iconos de las barras lo pone la app según el tema elegido.
        enableEdgeToEdge()
        val model = ViewModelProvider(this)[AppViewModel::class.java]
        model.updates.hello()
        setContent { CromaApp(model) }
    }
}
