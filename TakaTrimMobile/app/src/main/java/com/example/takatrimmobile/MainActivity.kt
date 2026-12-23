package com.example.takatrimmobile

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.remember
import com.example.takatrimmobile.ui.theme.TakaTrimTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            TakaTrimTheme {
                TakaTrimScreen(store = remember { FeeStore(applicationContext) })
            }
        }
    }
}
