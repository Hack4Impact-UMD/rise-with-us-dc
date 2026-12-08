package org.hack4impact.risedc.transit.navigation

import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.SerialDescriptor
import org.hack4impact.risedc.core.data.model.PhotoRef
import org.hack4impact.risedc.core.data.model.Place
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TransitRouteTest {
    /** Navigation builds its graph from routes' fields and crashes at launch on anything but simple values. */
    private fun assertSimple(descriptor: SerialDescriptor) {
        for (i in 0 until descriptor.elementsCount) {
            val field = descriptor.getElementDescriptor(i)
            assertTrue(
                field.kind is PrimitiveKind,
                "${descriptor.serialName}.${descriptor.getElementName(i)} is ${field.kind}",
            )
        }
    }

    @Test
    fun routesHoldOnlySimpleValues() {
        // Every route with fields (the others are objects); add new ones here.
        assertSimple(TransitRoute.TripOverview.serializer().descriptor)
        assertSimple(TransitRoute.TripStep.serializer().descriptor)
        assertSimple(TransitRoute.YouMadeIt.serializer().descriptor)
        assertSimple(TransitRoute.TripBuilder.serializer().descriptor)
    }

    private companion object {
        val SIMPLE = setOf(
            PrimitiveKind.STRING,
            PrimitiveKind.INT,
            PrimitiveKind.LONG,
            PrimitiveKind.FLOAT,
            PrimitiveKind.DOUBLE,
            PrimitiveKind.BOOLEAN,
        )
    }

    @Test
    fun anUnsavedPlaceTravelsWholeAndASavedOneByIdOnly() {
        val place = Place("p", "Eastern Market", 38.8865, -76.9965, PhotoRef("place-photos/p.jpg"))
        assertEquals(place, TransitRoute.TripOverview.to(place, saved = false).unsaved)
        val saved = TransitRoute.TripOverview.to(place, saved = true)
        assertEquals("p", saved.placeId)
        assertNull(saved.unsaved)
    }
}
