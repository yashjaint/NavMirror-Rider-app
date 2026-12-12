package com.navmirror.app.data.navigation

import com.google.android.libraries.mapsplatform.turnbyturn.model.Maneuver
import com.google.android.libraries.mapsplatform.turnbyturn.model.NavState
import com.navmirror.domain.model.ManeuverType
import com.navmirror.domain.model.NavSessionStatus
import org.junit.Assert.assertEquals
import org.junit.Test

class ManeuverMapperTest {

    @Test
    fun `mapManeuver maps turns ramps and roundabouts accurately`() {
        assertEquals(ManeuverType.TURN_LEFT, ManeuverMapper.mapManeuver(Maneuver.TURN_LEFT))
        assertEquals(ManeuverType.TURN_RIGHT, ManeuverMapper.mapManeuver(Maneuver.TURN_RIGHT))
        assertEquals(ManeuverType.SLIGHT_LEFT, ManeuverMapper.mapManeuver(Maneuver.TURN_SLIGHT_LEFT))
        assertEquals(ManeuverType.SHARP_RIGHT, ManeuverMapper.mapManeuver(Maneuver.TURN_SHARP_RIGHT))
        assertEquals(ManeuverType.RAMP_LEFT, ManeuverMapper.mapManeuver(Maneuver.OFF_RAMP_LEFT))
        assertEquals(ManeuverType.ROUNDABOUT_RIGHT, ManeuverMapper.mapManeuver(Maneuver.ROUNDABOUT_CLOCKWISE))
        assertEquals(ManeuverType.ROUNDABOUT_LEFT, ManeuverMapper.mapManeuver(Maneuver.ROUNDABOUT_COUNTERCLOCKWISE))
        assertEquals(ManeuverType.DESTINATION, ManeuverMapper.mapManeuver(Maneuver.DESTINATION))
    }

    @Test
    fun `mapNavState maps SDK NavState values to domain statuses`() {
        assertEquals(NavSessionStatus.ENROUTE, ManeuverMapper.mapNavState(NavState.ENROUTE))
        assertEquals(NavSessionStatus.REROUTING, ManeuverMapper.mapNavState(NavState.REROUTING))
        assertEquals(NavSessionStatus.STOPPED, ManeuverMapper.mapNavState(NavState.STOPPED))
    }
}
