package org.hack4impact.risedc.core.data.transit

import org.hack4impact.risedc.core.data.model.RailLine
import org.hack4impact.risedc.core.data.model.Station

/**
 * The ways a line's trains run, each from one end to the other, which tells train directions apart. Most lines have
 * one; every other Silver train goes to New Carrollton instead of Downtown Largo. A train stays on one path, so two
 * stations that are only on different paths have no train between them.
 *
 * Built in, because WMATA's own line and path answers can't be relied on: on 2026-12-21 its Orange path had 4 of 26
 * stations and its Blue path 6 of 28, its Silver line stopped at Wiehle, and it still leaves out Yellow trains to
 * Greenbelt and Silver trains to New Carrollton. Update it when WMATA opens a station or changes where trains go;
 * RailLineStationsTest compares it with the bundled station list.
 */
internal fun pathsOf(line: RailLine): List<List<Station>> = PATHS.getValue(line)

private const val DOWNTOWN = "C05 C04 C03 C02 C01 D01 D02 D03 D04 D05 D06 D07 D08"
private const val LARGO_BRANCH = "G01 G02 G03 G04 G05"
private const val NEW_CARROLLTON_BRANCH = "D09 D10 D11 D12 D13"
private const val GREENBELT_BRANCH = "E01 E02 E03 E04 E05 E06 E07 E08 E09 E10"
private const val SILVER_WEST = "N12 N11 N10 N09 N08 N07 N06 N04 N03 N02 N01 K05 K04 K03 K02 K01"

private val PATHS: Map<RailLine, List<List<Station>>> = mapOf(
    RailLine.RD to listOf(
        "A15 A14 A13 A12 A11 A10 A09 A08 A07 A06 A05 A04 A03 A02 A01 " +
            "B01 B02 B03 B35 B04 B05 B06 B07 B08 B09 B10 B11",
    ),
    RailLine.OR to listOf("K08 K07 K06 K05 K04 K03 K02 K01 $DOWNTOWN $NEW_CARROLLTON_BRANCH"),
    RailLine.SV to listOf(
        "$SILVER_WEST $DOWNTOWN $LARGO_BRANCH",
        "$SILVER_WEST $DOWNTOWN $NEW_CARROLLTON_BRANCH",
    ),
    RailLine.BL to listOf("J03 J02 C13 C12 C11 C10 C09 C08 C07 C06 $DOWNTOWN $LARGO_BRANCH"),
    RailLine.GR to listOf("F11 F10 F09 F08 F07 F06 F05 F04 F03 F02 F01 $GREENBELT_BRANCH"),
    RailLine.YL to listOf("C15 C14 C13 C12 C11 C10 C09 C08 C07 F03 F02 F01 $GREENBELT_BRANCH"),
).mapValues { (_, paths) ->
    paths.map { codes -> codes.split(" ").map { code -> BundledStations.all.first { it.code == code } } }
}
