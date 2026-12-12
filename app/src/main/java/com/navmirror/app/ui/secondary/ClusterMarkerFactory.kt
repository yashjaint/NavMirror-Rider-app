package com.navmirror.app.ui.secondary

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import com.google.android.gms.maps.model.BitmapDescriptor
import com.google.android.gms.maps.model.BitmapDescriptorFactory

/** Creates high-contrast automotive cluster markers rendered onto Google MapView. */
object ClusterMarkerFactory {

    fun createVehiclePuckDescriptor(sizePx: Int = 112): BitmapDescriptor {
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val cx = sizePx / 2f
        val cy = sizePx / 2f
        val radius = sizePx * 0.40f

        val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(72, 43, 127, 255)
            style = Paint.Style.FILL
        }
        canvas.drawCircle(cx, cy, sizePx * 0.48f, haloPaint)

        val circlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(16, 28, 46)
            style = Paint.Style.FILL
        }
        canvas.drawCircle(cx, cy, radius, circlePaint)

        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.STROKE
            strokeWidth = sizePx * 0.055f
        }
        canvas.drawCircle(cx, cy, radius, strokePaint)

        val arrowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(43, 165, 255)
            style = Paint.Style.FILL
        }
        val arrowPath = Path().apply {
            moveTo(cx, cy - radius * 0.66f)
            lineTo(cx + radius * 0.50f, cy + radius * 0.45f)
            lineTo(cx, cy + radius * 0.18f)
            lineTo(cx - radius * 0.50f, cy + radius * 0.45f)
            close()
        }
        canvas.drawPath(arrowPath, arrowPaint)

        return BitmapDescriptorFactory.fromBitmap(bitmap)
    }

    fun createDestinationMarkerDescriptor(sizePx: Int = 88): BitmapDescriptor {
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val cx = sizePx / 2f
        val cy = sizePx / 2f

        val outerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(29, 185, 84)
            style = Paint.Style.FILL
        }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.STROKE
            strokeWidth = sizePx * 0.08f
        }
        val innerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.FILL
        }

        canvas.drawCircle(cx, cy, sizePx * 0.34f, outerPaint)
        canvas.drawCircle(cx, cy, sizePx * 0.34f, borderPaint)
        canvas.drawCircle(cx, cy, sizePx * 0.12f, innerPaint)

        return BitmapDescriptorFactory.fromBitmap(bitmap)
    }
}
