package com.navmirror.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.navmirror.app.ui.primary.PrimaryScreen
import com.navmirror.app.ui.role.RoleSelectionScreen
import com.navmirror.app.ui.secondary.SecondaryScreen
import com.navmirror.app.ui.theme.NavMirrorTheme
import com.navmirror.domain.model.DeviceRole
import dagger.hilt.android.AndroidEntryPoint

/** Single-Activity host switching cleanly between Role Selection, Primary Phone, and Cluster Display. */
@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            var activeRole by rememberSaveable { mutableStateOf<DeviceRole?>(null) }

            BackHandler(enabled = activeRole != null) {
                activeRole = null
            }

            NavMirrorTheme(darkTheme = activeRole != DeviceRole.PRIMARY) {
                when (activeRole) {
                    null -> RoleSelectionScreen(onSelectRole = { activeRole = it })
                    DeviceRole.PRIMARY -> PrimaryScreen(onBackToRoles = { activeRole = null })
                    DeviceRole.SECONDARY -> SecondaryScreen(onBackToRoles = { activeRole = null })
                }
            }
        }
    }
}
