package com.navmirror.domain.codec

import com.navmirror.domain.model.LatLngPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PolylineCodecTest {

    @Test
    fun `encode and decode empty path returns empty list`() {
        assertEquals("", PolylineCodec.encode(emptyList()))
        assertTrue(PolylineCodec.decode("").isEmpty())
    }

    @Test
    fun `encode matches Google standard polyline vector`() {
        val points = listOf(
            LatLngPoint(38.5, -120.2),
            LatLngPoint(40.7, -120.95),
            LatLngPoint(43.252, -126.453),
        )
        assertEquals("_p~iF~ps|U_ulLnnqC_mqNvxq`@", PolylineCodec.encode(points))
    }

    @Test
    fun `round trip preserves coordinates within 1e-5 precision`() {
        val original = listOf(
            LatLngPoint(28.61394, 77.20902),
            LatLngPoint(28.62011, 77.21540),
            LatLngPoint(28.63128, 77.21995),
        )
        val decoded = PolylineCodec.decode(PolylineCodec.encode(original))
        assertEquals(original.size, decoded.size)
        original.zip(decoded).forEach { (expected, actual) ->
            assertEquals(expected.latitude, actual.latitude, 1e-5)
            assertEquals(expected.longitude, actual.longitude, 1e-5)
        }
    }
}
