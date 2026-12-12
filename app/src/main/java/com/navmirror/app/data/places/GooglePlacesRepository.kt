package com.navmirror.app.data.places

import android.content.Context
import com.google.android.gms.maps.model.LatLng
import com.google.android.libraries.places.api.Places
import com.google.android.libraries.places.api.model.AutocompleteSessionToken
import com.google.android.libraries.places.api.model.Place
import com.google.android.libraries.places.api.model.RectangularBounds
import com.google.android.libraries.places.api.net.FetchPlaceRequest
import com.google.android.libraries.places.api.net.FindAutocompletePredictionsRequest
import com.google.android.libraries.places.api.net.PlacesClient
import com.navmirror.app.BuildConfig
import com.navmirror.domain.model.LatLngPoint
import com.navmirror.domain.model.PlaceSuggestion
import com.navmirror.domain.model.ResolvedPlace
import com.navmirror.domain.repository.PlaceSearchRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.cos

/** Places SDK (New) repository for destination autocomplete and coordinate lookup. */
@Singleton
class GooglePlacesRepository @Inject constructor(
    @ApplicationContext private val context: Context,
) : PlaceSearchRepository {

    private var sessionToken: AutocompleteSessionToken = AutocompleteSessionToken.newInstance()

    private fun getOrInitClient(): PlacesClient {
        if (!Places.isInitialized()) {
            val apiKey = BuildConfig.MAPS_API_KEY
            require(apiKey.isNotBlank() && !apiKey.startsWith("REPLACE_WITH")) {
                "Google Maps API key is not configured in local.properties."
            }
            Places.initializeWithNewPlacesApiEnabled(context, apiKey)
        }
        return Places.createClient(context)
    }

    override suspend fun searchPlaces(
        query: String,
        bias: LatLngPoint?,
    ): Result<List<PlaceSuggestion>> = runCatching {
        val trimmed = query.trim()
        if (trimmed.length < 2) return@runCatching emptyList()

        val client = getOrInitClient()
        val requestBuilder = FindAutocompletePredictionsRequest.builder()
            .setQuery(trimmed)
            .setSessionToken(sessionToken)

        if (bias != null) {
            requestBuilder.setLocationBias(buildBiasBounds(bias))
        }

        val response = client.findAutocompletePredictions(requestBuilder.build()).await()
        response.autocompletePredictions.map { prediction ->
            PlaceSuggestion(
                placeId = prediction.placeId,
                primaryText = prediction.getPrimaryText(null).toString(),
                secondaryText = prediction.getSecondaryText(null).toString(),
            )
        }
    }

    override suspend fun resolvePlace(placeId: String): Result<ResolvedPlace> = runCatching {
        val client = getOrInitClient()
        val fields = listOf(
            Place.Field.ID,
            Place.Field.DISPLAY_NAME,
            Place.Field.FORMATTED_ADDRESS,
            Place.Field.LOCATION,
        )
        val request = FetchPlaceRequest.builder(placeId, fields)
            .setSessionToken(sessionToken)
            .build()

        val place = client.fetchPlace(request).await().place
        // Rotate token after completing a full autocomplete + fetch cycle.
        sessionToken = AutocompleteSessionToken.newInstance()

        val location = place.location
            ?: error("Selected place does not include geographic coordinates.")
        ResolvedPlace(
            placeId = place.id ?: placeId,
            name = place.displayName ?: "Destination",
            address = place.formattedAddress.orEmpty(),
            location = LatLngPoint(location.latitude, location.longitude),
        )
    }

    private fun buildBiasBounds(center: LatLngPoint): RectangularBounds {
        val latDelta = 0.45 // ~50 km radius
        val lngDelta = 0.45 / cos(Math.toRadians(center.latitude)).coerceAtLeast(0.2)
        return RectangularBounds.newInstance(
            LatLng(center.latitude - latDelta, center.longitude - lngDelta),
            LatLng(center.latitude + latDelta, center.longitude + lngDelta),
        )
    }
}
