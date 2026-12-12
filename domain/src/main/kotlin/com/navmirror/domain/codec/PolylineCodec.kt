package com.navmirror.domain.codec

import com.navmirror.domain.model.LatLngPoint
import kotlin.math.roundToInt

/**
 * Google Encoded Polyline Algorithm codec used to compress route geometry
 * before streaming over the WebSocket mirroring channel.
 */
object PolylineCodec {

    fun encode(points: List<LatLngPoint>): String {
        if (points.isEmpty()) return ""
        val result = StringBuilder()
        var lastLat = 0
        var lastLng = 0
        for (point in points) {
            val lat = (point.latitude * 1e5).roundToInt()
            val lng = (point.longitude * 1e5).roundToInt()
            encodeValue(lat - lastLat, result)
            encodeValue(lng - lastLng, result)
            lastLat = lat
            lastLng = lng
        }
        return result.toString()
    }

    fun decode(encoded: String): List<LatLngPoint> {
        if (encoded.isEmpty()) return emptyList()
        val path = mutableListOf<LatLngPoint>()
        var index = 0
        var lat = 0
        var lng = 0

        while (index < encoded.length) {
            val (dLat, nextAfterLat) = decodeValue(encoded, index)
            index = nextAfterLat
            val (dLng, nextAfterLng) = decodeValue(encoded, index)
            index = nextAfterLng
            lat += dLat
            lng += dLng
            path.add(LatLngPoint(lat / 1e5, lng / 1e5))
        }
        return path
    }

    private fun encodeValue(value: Int, out: StringBuilder) {
        var v = if (value < 0) (value shl 1).inv() else (value shl 1)
        while (v >= 0x20) {
            out.append(((0x20 or (v and 0x1f)) + 63).toChar())
            v = v ushr 5
        }
        out.append((v + 63).toChar())
    }

    private fun decodeValue(encoded: String, startIndex: Int): Pair<Int, Int> {
        var index = startIndex
        var shift = 0
        var result = 0
        while (index < encoded.length) {
            val b = encoded[index++].code - 63
            result = result or ((b and 0x1f) shl shift)
            shift += 5
            if (b < 0x20) break
        }
        val delta = if ((result and 1) != 0) (result ushr 1).inv() else (result ushr 1)
        return delta to index
    }
}
