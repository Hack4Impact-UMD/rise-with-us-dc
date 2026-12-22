package org.hack4impact.risedc.core.data.transit

import org.hack4impact.risedc.core.data.model.RailLine
import kotlin.test.Test
import kotlin.test.assertEquals

class RailLineStationsTest {
    @Test
    fun everyLineHasExactlyTheStationsWmataListsForIt() {
        for (line in RailLine.entries) {
            val codes = stationsAlong(line).map { it.code }
            assertEquals(codes.distinct(), codes, "$line repeats a station")
            val listed = BundledStations.all.filter { line in it.lines }.map { it.code }
            assertEquals(listed.toSet(), codes.toSet(), "$line")
        }
    }
}
