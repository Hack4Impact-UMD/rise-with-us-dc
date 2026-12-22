package org.hack4impact.risedc.core.data.snap

import org.hack4impact.risedc.core.data.model.StepVerb
import org.hack4impact.risedc.core.data.sticker.StickerCatalog

/** What the Snap & Cook server (functions/src/snap) tells Gemini about the app's stickers. */
internal object SnapCatalog {
    /** What Gemini returns for an imageId when no sticker fits. */
    const val NO_IMAGE = "NONE"

    /** The verbs Gemini may pick. */
    val VERBS: List<StepVerb> = StepVerb.entries.filterNot { it.cookbookOnly }

    /**
     * The sticker catalog as "id: name" lines, exported to functions/src/snap/catalog.generated.json by
     * SnapCatalogExportTest. It is the same on every call, so Gemini can cache it.
     */
    val STICKER_LIST: String by lazy {
        buildString {
            appendLine("Sticker lists (id: name). Use them only to pick imageIds.")
            appendSection("Dishes", StickerCatalog.dishes.values.map { it.id to it.name })
            appendSection("Ingredients", StickerCatalog.ingredients.values.map { it.id to it.name })
            appendSection("Utensils", StickerCatalog.utensils.values.map { it.id to it.name })
            appendLine("Step verbs (verb: what it shows; inputs). Use them only to pick step verbs.")
            VERBS.forEach { verb ->
                val shows = StickerCatalog.steps[verb.stickerId]?.name?.removePrefix("Step: ") ?: verb.name
                appendLine("${verb.name}: $shows; ${verb.params.joinToString { it.name.lowercase() }}")
            }
        }
    }

    private fun StringBuilder.appendSection(title: String, stickers: List<Pair<String, String>>) {
        appendLine("$title:")
        stickers.forEach { (id, name) -> appendLine("$id: $name") }
    }
}
