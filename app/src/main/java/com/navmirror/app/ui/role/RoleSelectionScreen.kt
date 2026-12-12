package com.navmirror.app.ui.role

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.TwoWheeler
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.navmirror.app.BuildConfig
import com.navmirror.app.ui.theme.NavColors
import com.navmirror.domain.model.DeviceRole

/** Entry screen allowing the user to run this device as Driver Phone or Vehicle Display. */
@Composable
fun RoleSelectionScreen(
    onSelectRole: (DeviceRole) -> Unit,
) {
    val apiKeyMissing = BuildConfig.MAPS_API_KEY.isBlank() ||
        BuildConfig.MAPS_API_KEY.startsWith("REPLACE_WITH")

    val clusterCyan = Color(0xFF00E5FF)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(NavColors.CockpitBg, Color(0xFF0D1522)),
                ),
            )
            .systemBarsPadding()
            .padding(horizontal = 24.dp, vertical = 20.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 20.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Surface(
                        color = clusterCyan.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, clusterCyan.copy(alpha = 0.28f)),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Navigation,
                            contentDescription = null,
                            tint = clusterCyan,
                            modifier = Modifier
                                .padding(12.dp)
                                .size(26.dp),
                        )
                    }
                    Column {
                        Text(
                            text = "NavMirror",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = NavColors.TextPrimaryLight,
                        )
                        Text(
                            text = "Ride Connect • TFT Cluster",
                            style = MaterialTheme.typography.bodySmall,
                            color = NavColors.TextSecondaryLight,
                        )
                    }
                }

                if (apiKeyMissing) {
                    Surface(
                        color = NavColors.NavAmber.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, NavColors.NavAmber.copy(alpha = 0.5f)),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                tint = NavColors.NavAmber,
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(
                                text = "Add your Google Maps API key to local.properties (MAPS_API_KEY=...) before testing maps.",
                                style = MaterialTheme.typography.bodySmall,
                                color = NavColors.TextPrimaryLight,
                            )
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))

                Text(
                    text = "Select Device Mode",
                    style = MaterialTheme.typography.labelLarge,
                    color = NavColors.TextSecondaryLight,
                )

                RoleCard(
                    title = "Driver Phone",
                    subtitle = "Search route & stream live navigation",
                    icon = Icons.Rounded.PhoneAndroid,
                    accentColor = NavColors.NavBlue,
                    onClick = { onSelectRole(DeviceRole.PRIMARY) },
                )

                RoleCard(
                    title = "Vehicle Display",
                    subtitle = "TFT instrument cluster with live turn HUD",
                    icon = Icons.Rounded.TwoWheeler,
                    accentColor = clusterCyan,
                    onClick = { onSelectRole(DeviceRole.SECONDARY) },
                )
            }

            Text(
                text = "Google Navigation SDK • WebSocket Mirror",
                style = MaterialTheme.typography.labelSmall,
                color = NavColors.TextSecondaryLight.copy(alpha = 0.65f),
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )
        }
    }
}

@Composable
private fun RoleCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accentColor: Color,
    onClick: () -> Unit,
) {
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = NavColors.CockpitSurface),
        border = BorderStroke(1.dp, NavColors.CockpitBorder),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                color = accentColor.copy(alpha = 0.14f),
                shape = RoundedCornerShape(14.dp),
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier
                        .padding(12.dp)
                        .size(26.dp),
                )
            }
            Spacer(Modifier.width(16.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = NavColors.TextPrimaryLight,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = NavColors.TextSecondaryLight,
                )
            }
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = NavColors.TextSecondaryLight.copy(alpha = 0.7f),
            )
        }
    }
}
