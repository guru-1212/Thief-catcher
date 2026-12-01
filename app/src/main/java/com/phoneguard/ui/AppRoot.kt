package com.phoneguard.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Home
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector

enum class Tab { HOME, INTRUDERS, EMAIL }

@Composable
fun AppRoot(vm: GuardViewModel) {
    var tab by rememberSaveable { mutableStateOf(Tab.HOME) }
    var openId by rememberSaveable { mutableStateOf<Long?>(null) }

    BackHandler(enabled = openId != null) { openId = null }
    BackHandler(enabled = openId == null && tab != Tab.HOME) { tab = Tab.HOME }

    val id = openId
    if (id != null) {
        IntruderDetailScreen(vm, id, onBack = { openId = null })
        return
    }

    val items: List<Triple<Tab, String, ImageVector>> = listOf(
        Triple(Tab.HOME, "Home", Icons.Filled.Home),
        Triple(Tab.INTRUDERS, "Intruders", Icons.Filled.Face),
        Triple(Tab.EMAIL, "Email", Icons.Filled.Email),
    )
    Scaffold(
        bottomBar = {
            NavigationBar {
                items.forEach { (t, label, icon) ->
                    NavigationBarItem(
                        selected = tab == t,
                        onClick = { tab = t },
                        icon = { Icon(icon, contentDescription = null) },
                        label = { Text(label) },
                    )
                }
            }
        },
    ) { inner ->
        Box(Modifier.fillMaxSize().padding(inner)) {
            when (tab) {
                Tab.HOME -> HomeScreen(
                    vm,
                    openEmail = { tab = Tab.EMAIL },
                    openIntruders = { tab = Tab.INTRUDERS },
                    openItem = { openId = it },
                )
                Tab.INTRUDERS -> IntrudersScreen(vm, openItem = { openId = it })
                Tab.EMAIL -> EmailScreen(vm)
            }
        }
    }
}
