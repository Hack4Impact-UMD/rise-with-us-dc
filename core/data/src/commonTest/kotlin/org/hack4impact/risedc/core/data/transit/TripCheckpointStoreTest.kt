package org.hack4impact.risedc.core.data.transit

import com.russhwolf.settings.MapSettings
import org.hack4impact.risedc.core.data.network.RiseJson
import org.hack4impact.risedc.core.data.transit.progress.Phase
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class TripCheckpointStoreTest {
    @Test
    fun savesReplacesAndClearsTheOneCheckpoint() {
        val settings = MapSettings()
        val store = TripCheckpointStore(settings, RiseJson)
        assertNull(store.get())
        store.save(TripCheckpoint("a", 1, Phase.WAIT))
        store.save(TripCheckpoint("b", 2, Phase.RIDE, 3))
        assertEquals(TripCheckpoint("b", 2, Phase.RIDE, 3), store.get())
        assertEquals(
            """{"tripId":"b","stepIndex":2,"phase":"RIDE","lastStopPassed":3}""",
            settings.getString("trip_checkpoint.v1", ""),
        )
        store.clear()
        assertNull(store.get())
    }

    @Test
    fun unreadableCheckpointIsIgnored() {
        val settings = MapSettings("trip_checkpoint.v1" to "not json")
        assertNull(TripCheckpointStore(settings, RiseJson).get())
    }
}
