package org.hack4impact.risedc.core.data.transit

import org.hack4impact.risedc.core.data.model.RailLine
import kotlin.test.Test
import kotlin.test.assertEquals

class RailLineStationsTest {
    /** Stations trains serve that WMATA's own station list, and so the bundled one, doesn't give the line. */
    private val missingFromWmata = mapOf(
        RailLine.YL to setOf("E07", "E08", "E09", "E10"),
        RailLine.SV to setOf("D09", "D10", "D11", "D12", "D13"),
    )

    private fun codes(line: RailLine) = pathsOf(line).map { path -> path.map { it.code } }

    @Test
    fun everyLineHasTheStationsWmataListsForItAndTheKnownMissingOnes() {
        for (line in RailLine.entries) {
            for (path in codes(line)) assertEquals(path.distinct(), path, "$line repeats a station")
            val listed = BundledStations.all.filter { line in it.lines }.map { it.code }.toSet()
            val ours = codes(line).flatten().toSet()
            assertEquals(emptySet(), listed - ours, "$line lacks stations")
            assertEquals(missingFromWmata[line].orEmpty(), ours - listed, "$line has extra stations")
        }
    }

    @Test
    fun everyPathRunsBetweenItsLinesEnds() {
        val ends = mapOf(
            RailLine.RD to listOf("A15" to "B11"),
            RailLine.OR to listOf("K08" to "D13"),
            RailLine.SV to listOf("N12" to "G05", "N12" to "D13"),
            RailLine.BL to listOf("J03" to "G05"),
            RailLine.GR to listOf("F11" to "E10"),
            RailLine.YL to listOf("C15" to "E10"),
        )
        for (line in RailLine.entries) {
            assertEquals(ends[line], codes(line).map { it.first() to it.last() }, "$line")
        }
    }

    /** Within a letter, codes count up or down along the track. Everywhere else, the neighbours are listed here. */
    @Test
    fun stationsAreInTrackOrder() {
        val joins = mapOf(
            RailLine.RD to listOf("A01-B01", "B03-B35", "B35-B04"),
            RailLine.OR to listOf("K01-C05", "C01-D01"),
            RailLine.SV to listOf("N06-N04", "N01-K05", "K01-C05", "C01-D01", "D08-G01"),
            RailLine.BL to listOf("J02-C13", "C01-D01", "D08-G01"),
            RailLine.GR to listOf("F01-E01"),
            RailLine.YL to listOf("C07-F03", "F01-E01"),
        )
        for (line in RailLine.entries) {
            val found = codes(line).flatMap { path ->
                path.zipWithNext().filterNot { (a, b) ->
                    a.first() == b.first() && a.drop(1).toInt() - b.drop(1).toInt() in setOf(-1, 1)
                }
            }
            assertEquals(joins[line], found.map { (a, b) -> "$a-$b" }.distinct(), "$line")
        }
    }
}
