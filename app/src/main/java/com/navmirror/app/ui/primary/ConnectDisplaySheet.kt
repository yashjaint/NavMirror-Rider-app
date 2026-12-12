package com.navmirror.app.ui.primary

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CastConnected
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.navmirror.app.data.mirror.WebSocketMirrorTransport
import com.navmirror.app.ui.theme.NavColors
import com.navmirror.domain.model.ConnectionState
import com.navmirror.domain.model.DisplayInfo

/** Bottom sheet allowing NSD auto-discovery or direct IP:Port pairing to a secondary display. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConnectDisplaySheet(
    connectionState: ConnectionState,
    discoveredDisplays: List<DisplayInfo>,
    onDismiss: () -> Unit,
    onRefreshDiscovery: () -> Unit,
    onSelectDisplay: (DisplayInfo) -> Unit,
    onConnectManual: (host: String, port: Int) -> Unit,
    onDisconnect: () -> Unit,
) {
    var manualIp by rememberSaveable { mutableStateOf("") }
    var manualPort by rememberSaveable {
        mutableStateOf(WebSocketMirrorTransport.DEFAULT_PORT.toString())
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column {
                    Text(
                        text = "Connect Secondary Display",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "Open Secondary Mode on the other device on the same Wi-Fi",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = onRefreshDiscovery) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Rescan displays")
                }
            }

            when (connectionState) {
                is ConnectionState.Connected -> {
                    Surface(
                        color = NavColors.NavGreen.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CastConnected,
                                contentDescription = null,
                                tint = NavColors.NavGreen,
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Connected: ${connectionState.display.name}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = "${connectionState.display.host}:${connectionState.display.port}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            OutlinedButton(onClick = onDisconnect) {
                                Icon(
                                    Icons.Rounded.LinkOff,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(Modifier.width(4.dp))
                                Text("Disconnect")
                            }
                        }
                    }
                }

                is ConnectionState.Connecting -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        Text(
                            text = "Connecting to ${connectionState.targetName}...",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }

                is ConnectionState.Error -> {
                    Surface(
                        color = NavColors.NavRed.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = connectionState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = NavColors.NavRed,
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                }

                else -> Unit
            }

            Text(
                text = "Nearby Displays (mDNS / NSD)",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
            )

            if (discoveredDisplays.isEmpty()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(vertical = 6.dp),
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Text(
                        text = "Scanning local Wi-Fi for Vehicle Displays...",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    discoveredDisplays.forEach { display ->
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectDisplay(display) },
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DirectionsCar,
                                    contentDescription = null,
                                    tint = NavColors.NavBlue,
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = display.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    val resolution = if (display.widthPx > 0 && display.heightPx > 0) {
                                        " • ${display.widthPx}x${display.heightPx}"
                                    } else {
                                        ""
                                    }
                                    Text(
                                        text = "${display.host}:${display.port}$resolution",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Text(
                                    text = "Connect",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = NavColors.NavBlue,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider()

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Manual IP : Port (Hotspot / ADB)",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                TextButton(
                    onClick = {
                        manualIp = "127.0.0.1"
                        manualPort = WebSocketMirrorTransport.DEFAULT_PORT.toString()
                    },
                ) {
                    Text("Use USB (127.0.0.1)")
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = manualIp,
                    onValueChange = { manualIp = it },
                    label = { Text("Display IP") },
                    placeholder = { Text("192.168.1.20") },
                    singleLine = true,
                    modifier = Modifier.weight(1.7f),
                )
                OutlinedTextField(
                    value = manualPort,
                    onValueChange = { manualPort = it.filter(Char::isDigit) },
                    label = { Text("Port") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(0.9f),
                )
            }

            Button(
                onClick = {
                    val port = manualPort.toIntOrNull() ?: WebSocketMirrorTransport.DEFAULT_PORT
                    onConnectManual(manualIp.trim(), port)
                },
                enabled = manualIp.isNotBlank() && connectionState !is ConnectionState.Connecting,
                colors = ButtonDefaults.buttonColors(containerColor = NavColors.NavBlue),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Connect via IP")
            }

            Spacer(Modifier.height(6.dp))
        }
    }
}
