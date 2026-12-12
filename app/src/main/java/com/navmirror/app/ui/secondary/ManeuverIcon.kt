package com.navmirror.app.ui.secondary

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.ForkLeft
import androidx.compose.material.icons.rounded.ForkRight
import androidx.compose.material.icons.rounded.Merge
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.RampLeft
import androidx.compose.material.icons.rounded.RampRight
import androidx.compose.material.icons.rounded.RoundaboutLeft
import androidx.compose.material.icons.rounded.RoundaboutRight
import androidx.compose.material.icons.rounded.Straight
import androidx.compose.material.icons.rounded.TurnLeft
import androidx.compose.material.icons.rounded.TurnRight
import androidx.compose.material.icons.rounded.TurnSharpLeft
import androidx.compose.material.icons.rounded.TurnSharpRight
import androidx.compose.material.icons.rounded.TurnSlightLeft
import androidx.compose.material.icons.rounded.TurnSlightRight
import androidx.compose.material.icons.rounded.UTurnLeft
import androidx.compose.material.icons.rounded.UTurnRight
import androidx.compose.ui.graphics.vector.ImageVector
import com.navmirror.domain.model.ManeuverType

/** Maps domain [ManeuverType] values to high-legibility cluster vector icons. */
fun ManeuverType.toClusterIcon(): ImageVector = when (this) {
    ManeuverType.STRAIGHT -> Icons.Rounded.Straight
    ManeuverType.SLIGHT_LEFT -> Icons.Rounded.TurnSlightLeft
    ManeuverType.SLIGHT_RIGHT -> Icons.Rounded.TurnSlightRight
    ManeuverType.TURN_LEFT -> Icons.Rounded.TurnLeft
    ManeuverType.TURN_RIGHT -> Icons.Rounded.TurnRight
    ManeuverType.SHARP_LEFT -> Icons.Rounded.TurnSharpLeft
    ManeuverType.SHARP_RIGHT -> Icons.Rounded.TurnSharpRight
    ManeuverType.UTURN_LEFT -> Icons.Rounded.UTurnLeft
    ManeuverType.UTURN_RIGHT -> Icons.Rounded.UTurnRight
    ManeuverType.MERGE -> Icons.Rounded.Merge
    ManeuverType.FORK_LEFT -> Icons.Rounded.ForkLeft
    ManeuverType.FORK_RIGHT -> Icons.Rounded.ForkRight
    ManeuverType.RAMP_LEFT -> Icons.Rounded.RampLeft
    ManeuverType.RAMP_RIGHT -> Icons.Rounded.RampRight
    ManeuverType.ROUNDABOUT_LEFT -> Icons.Rounded.RoundaboutLeft
    ManeuverType.ROUNDABOUT_RIGHT -> Icons.Rounded.RoundaboutRight
    ManeuverType.DESTINATION -> Icons.Rounded.Flag
    ManeuverType.DEPART,
    ManeuverType.UNKNOWN,
    -> Icons.Rounded.Navigation
}
