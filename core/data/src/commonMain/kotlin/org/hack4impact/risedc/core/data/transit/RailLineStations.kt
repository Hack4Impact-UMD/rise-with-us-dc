package org.hack4impact.risedc.core.data.transit

import org.hack4impact.risedc.core.data.model.RailLine
import org.hack4impact.risedc.core.data.model.Station

/**
 * Each line's stations from one end to the other, which tells train directions apart. Built in, because WMATA's own
 * line and path answers can't be relied on: on 2026-12-21 its Orange path had 4 of 26 stations and its Blue path 6 of
 * 28, and its Silver line stopped at Wiehle. Update it when WMATA opens a station; RailLineStationsTest compares it
 * with the bundled station list.
 */
internal fun stationsAlong(line: RailLine): List<Station> = LINES.getValue(line)

private const val DOWNTOWN = "C05 C04 C03 C02 C01 D01 D02 D03 D04 D05 D06 D07 D08"
private const val LARGO_BRANCH = "G01 G02 G03 G04 G05"

private val LINES: Map<RailLine, List<Station>> = mapOf(
    RailLine.RD to "A15 A14 A13 A12 A11 A10 A09 A08 A07 A06 A05 A04 A03 A02 A01 " +
        "B01 B02 B03 B35 B04 B05 B06 B07 B08 B09 B10 B11",
    RailLine.OR to "K08 K07 K06 K05 K04 K03 K02 K01 $DOWNTOWN D09 D10 D11 D12 D13",
    RailLine.SV to "N12 N11 N10 N09 N08 N07 N06 N04 N03 N02 N01 K05 K04 K03 K02 K01 $DOWNTOWN $LARGO_BRANCH",
    RailLine.BL to "J03 J02 C13 C12 C11 C10 C09 C08 C07 C06 $DOWNTOWN $LARGO_BRANCH",
    RailLine.GR to "F11 F10 F09 F08 F07 F06 F05 F04 F03 F02 F01 E01 E02 E03 E04 E05 E06 E07 E08 E09 E10",
    RailLine.YL to "C15 C14 C13 C12 C11 C10 C09 C08 C07 F03 F02 F01 E01 E02 E03 E04 E05 E06",
).mapValues { (_, codes) -> codes.split(" ").map { code -> BundledStations.all.first { it.code == code } } }
