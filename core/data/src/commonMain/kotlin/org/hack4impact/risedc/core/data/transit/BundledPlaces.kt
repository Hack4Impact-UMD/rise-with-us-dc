@file:Suppress("MagicNumber")

package org.hack4impact.risedc.core.data.transit

import org.hack4impact.risedc.core.data.model.Place

/**
 * Starter places that come with the app, so Transit Home is never empty (task 19). Public places only,
 * never anyone's home. They are read-only: staff can't remove them, and a saved place can't replace one.
 */
object BundledPlaces {
    val all: List<Place> = listOf(
        Place("bundled-union-station", "Union Station", 38.8977, -77.0063),
        Place("bundled-mlk-library", "MLK Library", 38.8988, -77.0249),
        Place("bundled-eastern-market", "Eastern Market", 38.8867, -76.9964),
        Place("bundled-giant-o-street", "Giant Food, O Street", 38.9087, -77.0219),
    )
}
