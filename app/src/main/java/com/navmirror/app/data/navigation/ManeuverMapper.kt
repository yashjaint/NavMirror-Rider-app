package com.navmirror.app.data.navigation

import com.google.android.libraries.mapsplatform.turnbyturn.model.Maneuver
import com.google.android.libraries.mapsplatform.turnbyturn.model.NavState
import com.navmirror.domain.model.ManeuverType
import com.navmirror.domain.model.NavSessionStatus

/** Maps Navigation SDK turn-by-turn model constants into pure domain enums. */
object ManeuverMapper {

    fun mapManeuver(sdkManeuver: Int): ManeuverType = when (sdkManeuver) {
        Maneuver.DEPART -> ManeuverType.DEPART
        Maneuver.DESTINATION,
        Maneuver.DESTINATION_LEFT,
        Maneuver.DESTINATION_RIGHT,
        -> ManeuverType.DESTINATION
        Maneuver.STRAIGHT,
        Maneuver.NAME_CHANGE,
        -> ManeuverType.STRAIGHT
        Maneuver.TURN_SLIGHT_LEFT,
        Maneuver.TURN_KEEP_LEFT,
        -> ManeuverType.SLIGHT_LEFT
        Maneuver.TURN_SLIGHT_RIGHT,
        Maneuver.TURN_KEEP_RIGHT,
        -> ManeuverType.SLIGHT_RIGHT
        Maneuver.TURN_LEFT -> ManeuverType.TURN_LEFT
        Maneuver.TURN_RIGHT -> ManeuverType.TURN_RIGHT
        Maneuver.TURN_SHARP_LEFT -> ManeuverType.SHARP_LEFT
        Maneuver.TURN_SHARP_RIGHT -> ManeuverType.SHARP_RIGHT
        Maneuver.TURN_U_TURN_COUNTERCLOCKWISE -> ManeuverType.UTURN_LEFT
        Maneuver.TURN_U_TURN_CLOCKWISE -> ManeuverType.UTURN_RIGHT
        Maneuver.MERGE_LEFT,
        Maneuver.MERGE_RIGHT,
        Maneuver.MERGE_UNSPECIFIED,
        -> ManeuverType.MERGE
        Maneuver.FORK_LEFT -> ManeuverType.FORK_LEFT
        Maneuver.FORK_RIGHT -> ManeuverType.FORK_RIGHT
        Maneuver.ON_RAMP_LEFT,
        Maneuver.ON_RAMP_KEEP_LEFT,
        Maneuver.ON_RAMP_SLIGHT_LEFT,
        Maneuver.ON_RAMP_SHARP_LEFT,
        Maneuver.ON_RAMP_U_TURN_COUNTERCLOCKWISE,
        Maneuver.OFF_RAMP_LEFT,
        Maneuver.OFF_RAMP_KEEP_LEFT,
        Maneuver.OFF_RAMP_SLIGHT_LEFT,
        Maneuver.OFF_RAMP_SHARP_LEFT,
        Maneuver.OFF_RAMP_U_TURN_COUNTERCLOCKWISE,
        -> ManeuverType.RAMP_LEFT
        Maneuver.ON_RAMP_RIGHT,
        Maneuver.ON_RAMP_KEEP_RIGHT,
        Maneuver.ON_RAMP_SLIGHT_RIGHT,
        Maneuver.ON_RAMP_SHARP_RIGHT,
        Maneuver.ON_RAMP_U_TURN_CLOCKWISE,
        Maneuver.OFF_RAMP_RIGHT,
        Maneuver.OFF_RAMP_KEEP_RIGHT,
        Maneuver.OFF_RAMP_SLIGHT_RIGHT,
        Maneuver.OFF_RAMP_SHARP_RIGHT,
        Maneuver.OFF_RAMP_U_TURN_CLOCKWISE,
        Maneuver.ON_RAMP_UNSPECIFIED,
        Maneuver.OFF_RAMP_UNSPECIFIED,
        -> ManeuverType.RAMP_RIGHT
        Maneuver.ROUNDABOUT_CLOCKWISE,
        Maneuver.ROUNDABOUT_EXIT_CLOCKWISE,
        Maneuver.ROUNDABOUT_LEFT_CLOCKWISE,
        Maneuver.ROUNDABOUT_RIGHT_CLOCKWISE,
        Maneuver.ROUNDABOUT_SLIGHT_LEFT_CLOCKWISE,
        Maneuver.ROUNDABOUT_SLIGHT_RIGHT_CLOCKWISE,
        Maneuver.ROUNDABOUT_SHARP_LEFT_CLOCKWISE,
        Maneuver.ROUNDABOUT_SHARP_RIGHT_CLOCKWISE,
        Maneuver.ROUNDABOUT_STRAIGHT_CLOCKWISE,
        Maneuver.ROUNDABOUT_U_TURN_CLOCKWISE,
        -> ManeuverType.ROUNDABOUT_RIGHT
        Maneuver.ROUNDABOUT_COUNTERCLOCKWISE,
        Maneuver.ROUNDABOUT_EXIT_COUNTERCLOCKWISE,
        Maneuver.ROUNDABOUT_LEFT_COUNTERCLOCKWISE,
        Maneuver.ROUNDABOUT_RIGHT_COUNTERCLOCKWISE,
        Maneuver.ROUNDABOUT_SLIGHT_LEFT_COUNTERCLOCKWISE,
        Maneuver.ROUNDABOUT_SLIGHT_RIGHT_COUNTERCLOCKWISE,
        Maneuver.ROUNDABOUT_SHARP_LEFT_COUNTERCLOCKWISE,
        Maneuver.ROUNDABOUT_SHARP_RIGHT_COUNTERCLOCKWISE,
        Maneuver.ROUNDABOUT_STRAIGHT_COUNTERCLOCKWISE,
        Maneuver.ROUNDABOUT_U_TURN_COUNTERCLOCKWISE,
        -> ManeuverType.ROUNDABOUT_LEFT
        else -> ManeuverType.UNKNOWN
    }

    fun mapNavState(sdkNavState: Int): NavSessionStatus = when (sdkNavState) {
        NavState.ENROUTE -> NavSessionStatus.ENROUTE
        NavState.REROUTING -> NavSessionStatus.REROUTING
        NavState.STOPPED -> NavSessionStatus.STOPPED
        else -> NavSessionStatus.ENROUTE
    }
}
