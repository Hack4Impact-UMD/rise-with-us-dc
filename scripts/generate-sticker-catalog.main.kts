#!/usr/bin/env kotlin

// Generates core/data/.../sticker/StickerCatalog.kt from the wiki's sticker manifest.
//
//   kotlin scripts/generate-sticker-catalog.main.kts            # write the catalog
//   kotlin scripts/generate-sticker-catalog.main.kts --check    # exit 1 if it is out of date
//   kotlin scripts/generate-sticker-catalog.main.kts --manifest <path/to/manifest.csv>
//
// Needs the Kotlin CLI (`brew install kotlin`). Rerun whenever manifest.csv changes and commit the result.

import java.io.File
import kotlin.system.exitProcess

/** Manifest folder prefixes that are ingredients. */
val ingredientFolders = setOf("01", "02", "03", "04", "05", "06", "07", "08", "09", "12", "17", "21")

/** Manifest folder prefixes that are utensils. */
val utensilFolders = setOf("10", "16")

/** Finished dishes, used as a recipe's picture. */
val dishFolders = setOf("14", "24")

/** Step action tiles (put, spread, mix...), used as a step's picture. */
val stepFolders = setOf("15", "19", "23")

/** 11 household, 13 app icons, 18 in-use food and 20 and 22 step inputs (InUseStickers, hand-kept). Any folder in none of these sets fails the run, so a new one isn't dropped silently. */
val skippedFolders = setOf("11", "13", "18", "20", "22")

/** Stickers redrawn under a new id (raw files aren't edited), left out of the catalog: 108 banana is 141. */
val retiredIds = setOf("108")

/** Manifest store_section text -> StoreSection enum constant. Unknown text fails the run. */
val sections = mapOf(
    "Produce" to "PRODUCE",
    "Bakery" to "BAKERY",
    "Deli" to "DELI",
    "Meat & seafood" to "MEAT_AND_SEAFOOD",
    "Dairy & eggs" to "DAIRY_AND_EGGS",
    "Frozen" to "FROZEN",
    "Pantry" to "PANTRY",
    "Snacks & drinks" to "SNACKS_AND_DRINKS",
    "Household" to "HOUSEHOLD",
)

/** Section for an ingredient whose manifest row has no store_section. */
val fallbackSection = "OTHER"

val repoRoot: File = File(__FILE__.absolutePath).parentFile.parentFile
val outFile = File(
    repoRoot,
    "core/data/src/commonMain/kotlin/org/hack4impact/risedc/core/data/sticker/StickerCatalog.kt",
)

val check = "--check" in args
val manifest: File = args.indexOf("--manifest").takeIf { it >= 0 }
    ?.let { File(args.getOrNull(it + 1) ?: fail("--manifest needs a path")) }
    ?: File(repoRoot, "../rise-dc-wiki/raw/design/stickers/manifest.csv")

fun fail(message: String): Nothing {
    System.err.println("error: $message")
    exitProcess(1)
}

/** RFC 4180 fields for one line: commas split, double quotes wrap, "" is a literal quote. No multi-line fields. */
fun parseCsvLine(line: String): List<String> {
    val fields = mutableListOf<String>()
    val field = StringBuilder()
    var quoted = false
    var i = 0
    while (i < line.length) {
        val c = line[i]
        when {
            quoted && c == '"' && line.getOrNull(i + 1) == '"' -> { field.append('"'); i++ }
            c == '"' -> quoted = !quoted
            !quoted && c == ',' -> { fields += field.toString(); field.clear() }
            else -> field.append(c)
        }
        i++
    }
    if (quoted) fail("unterminated quote in: $line")
    fields += field.toString()
    return fields
}

fun kotlinString(s: String): String =
    "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"").replace("$", "\\$") + "\""

data class Row(val id: String, val name: String, val section: String)

if (!manifest.isFile) fail("manifest not found: ${manifest.path}")

// Folders added after the first set keep their own <folder>/manifest.csv (the wiki's raw files are never edited),
// read after the main one in folder order.
val folderManifests = manifest.parentFile.listFiles().orEmpty()
    .filter { it.isDirectory }
    .map { File(it, "manifest.csv") }
    .filter { it.isFile }
    .sortedBy { it.parentFile.name }
val expected = listOf("file", "id", "name", "category", "store_section")
val lines = (listOf(manifest) + folderManifests).flatMap { file ->
    val fileLines = file.readLines().map { it.trimEnd('\r') }.filter { it.isNotBlank() }
    val header = parseCsvLine(fileLines.first())
    if (header != expected) fail("unexpected header $header in ${file.path}, expected $expected")
    fileLines.drop(1)
}

val ingredients = mutableListOf<Row>()
val utensils = mutableListOf<Row>()
val dishes = mutableListOf<Row>()
val steps = mutableListOf<Row>()
val seenIds = mutableSetOf<String>()
val unsectioned = mutableListOf<String>()

for ((index, line) in lines.withIndex()) {
    val lineNo = index + 2 // counted across the manifests, after the main one's header
    val fields = parseCsvLine(line)
    if (fields.size != expected.size) fail("line $lineNo has ${fields.size} fields, expected ${expected.size}")
    val (file, id, name, _, section) = fields.map { it.trim() }
    val folder = file.substringBefore('/').substringBefore('-')
    if (folder in skippedFolders || id in retiredIds) continue
    val isIngredient = folder in ingredientFolders
    val target = when (folder) {
        in ingredientFolders -> ingredients
        in utensilFolders -> utensils
        in dishFolders -> dishes
        in stepFolders -> steps
        else -> fail("line $lineNo is in folder $folder, which isn't listed; add it to a folder set at the top")
    }

    if (id.isEmpty()) fail("line $lineNo has no id")
    if (name.isEmpty()) fail("line $lineNo ($id) has no name")
    if (!seenIds.add(id)) fail("duplicate id $id on line $lineNo")

    if (isIngredient) {
        val enumName = if (section.isEmpty()) {
            unsectioned += id
            fallbackSection
        } else {
            sections[section] ?: fail("line $lineNo ($id) has unknown store_section \"$section\"")
        }
        target += Row(id, name, enumName)
    } else {
        target += Row(id, name, "")
    }
}

/** Natural order: S2 before S10, 60 before 60b. */
fun naturalKey(id: String): List<Comparable<*>> =
    Regex("""\d+|\D+""").findAll(id).map { it.value.toIntOrNull() ?: it.value }.toList()

val naturalOrder = Comparator<Row> { a, b ->
    val ka = naturalKey(a.id)
    val kb = naturalKey(b.id)
    for (i in 0 until minOf(ka.size, kb.size)) {
        val x = ka[i]
        val y = kb[i]
        val cmp = when {
            x is Int && y is Int -> x.compareTo(y)
            else -> x.toString().compareTo(y.toString())
        }
        if (cmp != 0) return@Comparator cmp
    }
    ka.size.compareTo(kb.size)
}

val manifestPath = "../rise-dc-wiki/raw/design/stickers/manifest.csv"
val output = buildString {
    appendLine("// GENERATED by scripts/generate-sticker-catalog.main.kts. Do not edit.")
    appendLine("// Source: $manifestPath")
    appendLine("@file:Suppress(\"LargeClass\")")
    appendLine()
    appendLine("package org.hack4impact.risedc.core.data.sticker")
    appendLine()
    appendLine("import org.hack4impact.risedc.core.data.model.StoreSection")
    appendLine()
    appendLine("/** An ingredient sticker. [id] is the manifest id and doubles as the image id. */")
    appendLine("data class IngredientSticker(val id: String, val name: String, val storeSection: StoreSection)")
    appendLine()
    appendLine("/** A utensil, dish or step sticker. [id] is the manifest id and doubles as the image id. */")
    appendLine("data class Sticker(val id: String, val name: String)")
    appendLine()
    appendLine("/** Every sticker the app can show for a recipe, ingredient, utensil or step, keyed by manifest id. */")
    appendLine("object StickerCatalog {")
    appendLine("    val ingredients: Map<String, IngredientSticker> = listOf(")
    for (r in ingredients.sortedWith(naturalOrder)) {
        appendLine(
            "        IngredientSticker(${kotlinString(r.id)}, ${kotlinString(r.name)}, StoreSection.${r.section}),",
        )
    }
    appendLine("    ).associateBy { it.id }")
    for ((property, rows) in listOf("utensils" to utensils, "dishes" to dishes, "steps" to steps)) {
        appendLine()
        appendLine("    val $property: Map<String, Sticker> = listOf(")
        for (r in rows.sortedWith(naturalOrder)) {
            appendLine("        Sticker(${kotlinString(r.id)}, ${kotlinString(r.name)}),")
        }
        appendLine("    ).associateBy { it.id }")
    }
    appendLine("}")
}

if (check) {
    if (!outFile.isFile || outFile.readText() != output) {
        fail("${outFile.relativeTo(repoRoot)} is out of date; rerun scripts/generate-sticker-catalog.main.kts")
    }
    println("StickerCatalog.kt is up to date.")
} else {
    outFile.parentFile.mkdirs()
    outFile.writeText(output)
    println(
        "Wrote ${outFile.relativeTo(repoRoot)}: ${ingredients.size} ingredients, ${utensils.size} utensils, " +
            "${dishes.size} dishes, ${steps.size} steps.",
    )
}
if (unsectioned.isNotEmpty()) {
    println("${unsectioned.size} ingredients have no store_section in the manifest, using $fallbackSection: ${unsectioned.joinToString()}")
}
