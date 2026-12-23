package org.hack4impact.risedc.core.data.snap

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.hack4impact.risedc.core.data.model.MealType
import org.hack4impact.risedc.core.data.model.StepVerb
import org.hack4impact.risedc.core.data.model.StoreSection
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * The Snap & Cook server (functions/src/snap) builds Gemini's prompt and schema from the app's own sticker catalog and
 * enums, so the ids Gemini picks are ones the app can show. This keeps functions/src/snap/catalog.generated.json in
 * step with them. After changing a sticker or an enum, run with UPDATE_SNAP_CATALOG=1 to rewrite the file.
 */
class SnapCatalogExportTest {
    @Test
    fun serverCatalogMatchesTheApp() {
        val file = File("../../functions/src/snap/catalog.generated.json")
        val expected = json.encodeToString(
            ExportedCatalog(
                mealTypes = MealType.entries.map { it.name },
                storeSections = StoreSection.entries.map { it.name },
                stepVerbs = StepVerb.entries.map { it.name },
                stickerList = SnapCatalog.STICKER_LIST,
            ),
        ) + "\n"
        if (System.getenv("UPDATE_SNAP_CATALOG") == "1") file.writeText(expected)
        assertEquals(
            expected,
            file.readText(),
            "functions/src/snap/catalog.generated.json is out of date: run this test with UPDATE_SNAP_CATALOG=1",
        )
    }

    @Serializable
    private data class ExportedCatalog(
        val generatedBy: String = "core/data SnapCatalogExportTest. Do not edit.",
        val mealTypes: List<String>,
        val storeSections: List<String>,
        val stepVerbs: List<String>,
        val stickerList: String,
    )

    private val json = Json {
        prettyPrint = true
        encodeDefaults = true
    }
}
