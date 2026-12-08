package org.hack4impact.risedc.core.data.transit

import io.ktor.client.HttpClient
import io.ktor.client.call.NoTransformationFoundException
import io.ktor.client.call.body
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.ResponseException
import io.ktor.client.plugins.expectSuccess
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.http.HttpHeaders
import io.ktor.http.isSuccess
import io.ktor.serialization.ContentConvertException
import kotlinx.coroutines.CancellationException
import kotlinx.io.IOException
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException

/**
 * [PlaceSearch] over Photon (photon.komoot.io), komoot's search-as-you-type over OpenStreetMap. No key; "please
 * be fair": the app searches only after a pause in typing. Results are biased to downtown DC and limited to the
 * WMATA area. OpenStreetMap is credited where results are shown.
 *
 * Never throws except for cancellation: a failure is null.
 */
internal class PhotonPlaceSearch(httpClient: HttpClient, private val userAgent: String) : PlaceSearch {
    private val http = httpClient.config {
        install(HttpTimeout) {
            requestTimeoutMillis = TIMEOUT_MILLIS
            socketTimeoutMillis = TIMEOUT_MILLIS
        }
    }

    // Broad on purpose: a wasmJs fetch failure is a plain Error. Cancellation is rethrown; so is anything that
    // isn't the network or a bad answer (a bug).
    @Suppress("TooGenericExceptionCaught")
    override suspend fun suggest(text: String): List<PlaceSuggestion>? = if (text.isBlank()) {
        emptyList()
    } else {
        try {
            val response = http.get(URL) {
                expectSuccess = false
                if (sendsUserAgent) header(HttpHeaders.UserAgent, userAgent)
                parameter("q", text)
                parameter("limit", PlaceSearch.MAX_SUGGESTIONS)
                parameter("lang", "en")
                parameter("lat", DOWNTOWN_LAT)
                parameter("lon", DOWNTOWN_LNG)
                parameter("bbox", BBOX)
            }
            if (response.status.isSuccess()) {
                response.body<PhotonReply>().features.mapNotNull { it.toSuggestion() }
                    // The list is keyed by id: the same place twice would be one row, not two.
                    .distinctBy { it.id }
                    .take(PlaceSearch.MAX_SUGGESTIONS)
            } else {
                null
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            if (e.isSearchFailure()) null else throw e
        }
    }

    private companion object {
        const val URL = "https://photon.komoot.io/api/"
        const val TIMEOUT_MILLIS = 10_000L
        const val DOWNTOWN_LAT = 38.9007
        const val DOWNTOWN_LNG = -77.0300

        /** WmataServiceArea's box: west, south, east, north. */
        const val BBOX = "-77.55,38.70,-76.75,39.20"
    }
}

private fun Throwable.isSearchFailure() = this is IOException ||
    this is HttpRequestTimeoutException ||
    this is ResponseException ||
    this is SerializationException ||
    this is ContentConvertException ||
    this is NoTransformationFoundException ||
    isNonIoNetworkFailure()

private fun PhotonFeature.toSuggestion(): PlaceSuggestion? {
    val lng = geometry.coordinates.getOrNull(0)
    val lat = geometry.coordinates.getOrNull(1)
    fun String?.clean() = this?.trim()?.ifEmpty { null }
    val street = listOfNotNull(properties.housenumber.clean(), properties.street.clean()).joinToString(" ").ifBlank {
        null
    }
    val name = properties.name.clean() ?: street
    val inArea = lat != null && lng != null && WmataServiceArea.contains(lat, lng)
    if (!inArea || name == null) return null
    val address = listOfNotNull(street.takeIf { properties.name.clean() != null }, properties.city.clean())
        .joinToString(", ").ifBlank { null }
    // OpenStreetMap's id when given; else where it is, so every match has its own.
    val id = if (properties.osmType != null &&
        properties.osmId != null
    ) {
        "${properties.osmType}${properties.osmId}"
    } else {
        "$lat,$lng"
    }
    return PlaceSuggestion(id, name, address, lat!!, lng!!)
}

@Serializable
private data class PhotonReply(val features: List<PhotonFeature> = emptyList())

@Serializable
private data class PhotonFeature(val geometry: PhotonGeometry, val properties: PhotonProperties)

/** GeoJSON: longitude first. */
@Serializable
private data class PhotonGeometry(val coordinates: List<Double> = emptyList())

@Serializable
private data class PhotonProperties(
    val name: String? = null,
    val housenumber: String? = null,
    val street: String? = null,
    val city: String? = null,
    @kotlinx.serialization.SerialName("osm_type") val osmType: String? = null,
    @kotlinx.serialization.SerialName("osm_id") val osmId: Long? = null,
)
