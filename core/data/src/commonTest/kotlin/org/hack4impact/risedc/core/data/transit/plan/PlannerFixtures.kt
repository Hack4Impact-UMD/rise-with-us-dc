package org.hack4impact.risedc.core.data.transit.plan

import org.hack4impact.risedc.core.data.model.LatLng
import org.hack4impact.risedc.core.data.model.Place
import org.hack4impact.risedc.core.data.model.RailLine

/*
 * Hand-written replies in the shapes Google Routes v2 (computeRoutes) and WMATA document, for a trip between
 * public places: Freedom Plaza to Eastern Market by the D10 bus and the Orange line, like the practice trip.
 * Stop ids and positions are the practice trip's (WMATA jRouteDetails D10, fetched 2026-12-05); instructions,
 * times and distances are made up.
 */

val FREEDOM_PLAZA = LatLng(38.89618, -77.03081)
val EASTERN_MARKET = Place("eastern-market", "Eastern Market", 38.8865549, -76.9965077)

private const val P13 = """{"latLng":{"latitude":38.895071,"longitude":-77.028878}}"""
private const val INDEPENDENCE_3 = """{"latLng":{"latitude":38.88745,"longitude":-77.016068}}"""
private const val FEDERAL_CENTER = """{"latLng":{"latitude":38.88497,"longitude":-77.01590}}"""
private const val EASTERN_MARKET_STATION = """{"latLng":{"latitude":38.88412,"longitude":-76.99535}}"""
private const val EASTERN_MARKET_PLACE = """{"latLng":{"latitude":38.8865549,"longitude":-76.9965077}}"""
private const val ORIGIN = """{"latLng":{"latitude":38.89618,"longitude":-77.03081}}"""

const val WALK_TO_BUS = """{
  "travelMode": "WALK",
  "distanceMeters": 173,
  "staticDuration": "120s",
  "startLocation": $ORIGIN,
  "endLocation": $P13,
  "navigationInstruction": {"maneuver": "DEPART", "instructions": "Head east on Pennsylvania Ave NW toward 13th St NW"}
}"""

/** D10's line along Pennsylvania Ave from 13th St to Independence Ave and 3rd St, as Google encodes it. */
const val D10_LINE = "euklFnucuMhEyU|CmQbBkKhKoO|S}H"

fun busRide(stopCount: Int = 5, line: String = """"nameShort": "D10", "name": "Federal Triangle - Capitol Hill"""") =
    """{
  "travelMode": "TRANSIT",
  "distanceMeters": 1499,
  "staticDuration": "420s",
  "startLocation": $P13,
  "endLocation": $INDEPENDENCE_3,
  "navigationInstruction": {"instructions": "Bus towards Minnesota Ave Station"},
  "polyline": {"encodedPolyline": "$D10_LINE"},
  "transitDetails": {
    "stopDetails": {
      "departureStop": {"name": "Pennsylvania Av NW & 13 St NW", "location": $P13},
      "departureTime": "2026-12-07T15:05:00Z",
      "arrivalStop": {"name": "Independence Av SW & 3 St SW", "location": $INDEPENDENCE_3},
      "arrivalTime": "2026-12-07T15:12:00Z"
    },
    "headsign": "Minnesota Ave Station",
    "transitLine": {$line, "color": "#e21836", "vehicle": {"name": {"text": "Bus"}, "type": "BUS"}},
    "stopCount": $stopCount
  }
}"""

const val WALK_TO_RAIL = """{
  "travelMode": "WALK",
  "distanceMeters": 278,
  "staticDuration": "180s",
  "startLocation": $INDEPENDENCE_3,
  "endLocation": $FEDERAL_CENTER,
  "navigationInstruction": {"maneuver": "TURN_RIGHT", "instructions": "Turn right onto 3rd St SW\nDestination will be on the left"}
}"""

fun railRideStep(
    vehicle: String = "SUBWAY",
    lineName: String = "Orange Line",
    stopCount: Int = 2,
    headsign: String = "New Carrollton",
) = """{
  "travelMode": "TRANSIT",
  "distanceMeters": 1782,
  "staticDuration": "240s",
  "startLocation": $FEDERAL_CENTER,
  "endLocation": $EASTERN_MARKET_STATION,
  "transitDetails": {
    "stopDetails": {
      "departureStop": {"name": "Federal Center SW", "location": $FEDERAL_CENTER},
      "departureTime": "2026-12-07T15:19:00Z",
      "arrivalStop": {"name": "Eastern Market", "location": $EASTERN_MARKET_STATION},
      "arrivalTime": "2026-12-07T15:23:00Z"
    },
    "headsign": "$headsign",
    "transitLine": {"name": "$lineName", "color": "#ed8b00", "vehicle": {"name": {"text": "Subway"}, "type": "$vehicle"}},
    "stopCount": $stopCount
  }
}"""

const val WALK_TO_PLACE = """{
  "travelMode": "WALK",
  "distanceMeters": 289,
  "staticDuration": "240s",
  "startLocation": $EASTERN_MARKET_STATION,
  "endLocation": $EASTERN_MARKET_PLACE,
  "navigationInstruction": {"maneuver": "DEPART", "instructions": "Head north on 7th St SE"}
}"""

/** Freedom Plaza to Federal Center SW on foot, for a walk-only trip. */
const val WALK_ONLY_FIRST = """{
  "travelMode": "WALK",
  "distanceMeters": 420,
  "staticDuration": "330s",
  "endLocation": $P13,
  "navigationInstruction": {"maneuver": "DEPART", "instructions": "Head east on Pennsylvania Ave NW"}
}"""

const val WALK_ONLY_SECOND = """{
  "travelMode": "WALK",
  "distanceMeters": 50,
  "staticDuration": "40s",
  "endLocation": $FEDERAL_CENTER,
  "navigationInstruction": {"maneuver": "ROUNDABOUT_LEFT", "instructions": "Enter the roundabout"}
}"""

fun routes(duration: String, vararg steps: String) =
    """{"routes":[{"duration":"$duration","legs":[{"steps":[${steps.joinToString(",")}]}]}]}"""

// --- WMATA ---

private fun stop(id: String, name: String, lat: Double, lon: Double, routes: String) =
    """{"StopID":"$id","Name":"$name","Lon":$lon,"Lat":$lat,"Routes":[$routes]}"""

private val D10_EAST = listOf(
    stop("1001888", "Pennsylvania Av NW+15 St NW", 38.896172, -77.033043, "\"D10\""),
    stop("1000976", "Pennsylvania Av NW+13 St NW", 38.895071, -77.028878, "\"D10\",\"D10v1\",\"32\""),
    stop("1000944", "Pennsylvania Av NW+10 St NW", 38.894056, -77.025234, "\"D10\""),
    stop("1003033", "Pennsylvania Av NW+7 St NW", 38.893272, -77.022278, "\"D10\""),
    stop("1000889", "Pennsylvania Av NW+6 St NW", 38.892772, -77.020297, "\"D10\""),
    stop("1000833", "4 St NW+Madison Dr NW", 38.890799, -77.017662, "\"D10\""),
    stop("1000729", "Independence Av SW+3 St SW", 38.88745, -77.016068, "\"D10\",\"V4\""),
    stop("1000700", "Independence Av SW+1 St SW", 38.887601, -77.011804, "\"D10\""),
)

private val D10_WEST = listOf(
    stop("1000730", "Independence Av SW+3 St SW", 38.88752, -77.01580, "\"D10\""),
    stop("1000834", "4 St NW+Madison Dr NW", 38.89085, -77.01775, "\"D10\""),
    stop("1000977", "Pennsylvania Av NW+13 St NW", 38.89520, -77.02900, "\"D10\""),
)

/** Stops near the bus's boarding point: the right one and the one across the street. */
val STOPS_NEAR_BOARD = """{"Stops":[${D10_EAST[1]},${D10_WEST[2]}]}"""

/** Stops near the bus's exit point. */
val STOPS_NEAR_EXIT = """{"Stops":[${D10_EAST[6]},${D10_WEST[0]}]}"""

val D10_DETAILS = """{
  "RouteID": "D10",
  "Name": "D10 - FEDERAL TRIANGLE - MINNESOTA AVE STATION",
  "Direction0": {"TripHeadsign": "MINNESOTA AVE STATION", "DirectionText": "EAST", "DirectionNum": "0",
    "Shape": [], "Stops": [${D10_EAST.joinToString(",")}]},
  "Direction1": {"TripHeadsign": "FEDERAL TRIANGLE", "DirectionText": "WEST", "DirectionNum": "1",
    "Shape": [], "Stops": [${D10_WEST.joinToString(",")}]}
}"""

/** The D10v1 pattern: fewer stops between the same two. Made up, to test picking a variant. */
val D10V1_DETAILS = """{
  "RouteID": "D10v1",
  "Direction0": {"DirectionNum": "0", "Stops": [${D10_EAST[1]},${D10_EAST[4]},${D10_EAST[6]}]},
  "Direction1": {"DirectionNum": "1", "Stops": [${D10_WEST.joinToString(",")}]}
}"""

private val D10_EAST_EXIT_WITH_VARIANT =
    stop("1000729", "Independence Av SW+3 St SW", 38.88745, -77.016068, "\"D10\",\"D10v1\"")

/** As above, with D10v1 listed at both ends. */
val STOPS_NEAR_BOARD_WITH_VARIANT = """{"Stops":[${D10_EAST[1]}]}"""
val STOPS_NEAR_EXIT_WITH_VARIANT = """{"Stops":[$D10_EAST_EXIT_WITH_VARIANT]}"""

// Shortened: the real Orange line has every K and C station between Vienna and Federal Triangle.
private val ORANGE = listOf("K08", "C05", "D01", "D02", "D03", "D04", "D05", "D06", "D07", "D08", "D09", "D13")

/** Stands in for TransitArrivals.lineStations: WMATA's Orange line path, and no other line. */
@Suppress("RedundantSuspendModifier")
suspend fun orangeOnly(line: RailLine): List<String>? = ORANGE.takeIf { line == RailLine.OR }
