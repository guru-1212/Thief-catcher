package com.phoneguard

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.phoneguard.ui.AppRoot
import com.phoneguard.ui.GuardTheme
import com.phoneguard.ui.GuardViewModel

class MainActivity : ComponentActivity() {
    private val vm: GuardViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            GuardTheme { AppRoot(vm) }
        }
    }
}
