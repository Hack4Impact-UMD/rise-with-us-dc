package org.hack4impact.risedc.core.data.snap

import com.russhwolf.settings.MapSettings
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.io.IOException
import org.hack4impact.risedc.core.data.model.Ingredient
import org.hack4impact.risedc.core.data.model.MealType
import org.hack4impact.risedc.core.data.model.RecipeSource
import org.hack4impact.risedc.core.data.model.StepAction
import org.hack4impact.risedc.core.data.model.StepItem
import org.hack4impact.risedc.core.data.model.StepParam
import org.hack4impact.risedc.core.data.model.StepVerb
import org.hack4impact.risedc.core.data.model.StoreSection
import org.hack4impact.risedc.core.data.model.Utensil
import org.hack4impact.risedc.core.data.network.AppCheckTokens
import org.hack4impact.risedc.core.data.network.NoAppCheckTokenException
import org.hack4impact.risedc.core.data.network.RiseJson
import org.hack4impact.risedc.core.data.network.testApi
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

/** The app's half of Snap & Cook. The prompt, policy and validator are tested in functions/src/snap. */
class SnapAndCookTest {
    private val recipe = GeneratedRecipe(
        title = "Beans",
        mealType = MealType.LUNCH,
        minutes = 2,
        servings = 1,
        ingredients = listOf(GeneratedIngredient("canned beans", "1 can", StoreSection.PANTRY)),
        utensils = tools("spoon"),
        steps = listOf(step("Mix the beans.")),
    )

    @Test
    fun sendsOnlyThePhotoAndTheTokenAndMapsTheRecipes() = runTest {
        val service = service(answer = { request ->
            assertEquals("https://api.test/snap", request.url.toString())
            assertEquals("token", request.headers["X-Firebase-AppCheck"])
            assertEquals("image/jpeg", request.body.contentType.toString())
            assertContentEquals(byteArrayOf(1), request.body.toByteArray())
            json(SnapReply(SnapReply.Outcome.RECIPES, listOf(recipe, recipe)))
        })
        val recipes = assertIs<SnapResult.Recipes>(service.recipesFrom(byteArrayOf(1))).recipes
        assertEquals(2, recipes.size)
        assertEquals("Mix the beans.", recipes.first().steps.single().instruction)
        assertEquals(RecipeSource.GENERATED, recipes.first().source)
    }

    @Test
    fun everyAnswerTheServerCanGiveHasAResult() = runTest {
        val cases = mapOf(
            """{"result":"BAD_PHOTO"}""" to SnapResult.BadPhoto,
            """{"result":"LIMIT_REACHED"}""" to SnapResult.LimitReached,
            """{"result":"TIMED_OUT"}""" to SnapResult.TimedOut,
            """{"result":"FAILED","reason":"NOT_CONFIGURED"}""" to SnapResult.Failed(FailureReason.NOT_CONFIGURED),
            """{"result":"FAILED","reason":"BLOCKED"}""" to SnapResult.Failed(FailureReason.BLOCKED),
            """{"result":"RECIPES","recipes":[]}""" to SnapResult.Failed(FailureReason.INVALID_REPLY),
            "<html>" to SnapResult.Failed(FailureReason.INVALID_REPLY),
            "{}" to SnapResult.Failed(FailureReason.INVALID_REPLY),
        )
        for ((body, expected) in cases) {
            assertEquals(expected, service(answer = { respond(body) }).recipesFrom(byteArrayOf(1)), body)
        }
    }

    @Test
    fun httpErrorsAndNoNetworkAreFailures() = runTest {
        val cases = mapOf(
            HttpStatusCode.BadRequest to FailureReason.REQUEST,
            HttpStatusCode.Unauthorized to FailureReason.SERVICE_UNAVAILABLE,
            HttpStatusCode.TooManyRequests to FailureReason.RATE_LIMITED,
            HttpStatusCode.InternalServerError to FailureReason.SERVICE_UNAVAILABLE,
        )
        for ((status, reason) in cases) {
            val result = service(answer = { respond("{}", status) }).recipesFrom(byteArrayOf(1))
            assertEquals(SnapResult.Failed(reason), result, "$status")
        }
        val offline = service(answer = { throw IOException("offline") })
        assertEquals(SnapResult.Failed(FailureReason.NETWORK), offline.recipesFrom(byteArrayOf(1)))
    }

    @Test
    fun switchedOffBadPhotoAndUsedUpBudgetSendNothing() = runTest {
        val never: Answer = { error("Unexpected request") }
        val off = service(isAvailable = false, answer = never)
        assertEquals(SnapResult.Failed(FailureReason.NOT_CONFIGURED), off.recipesFrom(byteArrayOf(1)))
        assertEquals(SnapResult.BadPhoto, service(prepare = { null }, answer = never).recipesFrom(byteArrayOf(1)))
        val spent = budget()
        repeat(50) { spent.reserve() }
        assertEquals(SnapResult.LimitReached, service(budget = spent, answer = never).recipesFrom(byteArrayOf(1)))
    }

    @Test
    fun withoutATokenNothingIsSentAndNoTryIsUsed() = runTest {
        val cases = listOf<Pair<AppCheckTokens, FailureReason>>(
            AppCheckTokens { null } to FailureReason.SERVICE_UNAVAILABLE,
            AppCheckTokens { throw NoAppCheckTokenException("refused") } to FailureReason.SERVICE_UNAVAILABLE,
            AppCheckTokens { throw IOException("offline") } to FailureReason.NETWORK,
        )
        for ((appCheck, reason) in cases) {
            val budget = budget()
            val service = service(budget, appCheck = appCheck, answer = { error("Unexpected request") })
            repeat(51) { assertEquals(SnapResult.Failed(reason), service.recipesFrom(byteArrayOf(1))) }
            // The whole day's allowance is still there.
            repeat(50) { assertTrue(budget.reserve()) }
        }
    }

    @Test
    fun aPhotoThatWasSentUsesATryEvenIfItFails() = runTest {
        val budget = budget()
        service(budget, answer = { throw IOException("offline") }).recipesFrom(byteArrayOf(1))
        repeat(49) { assertTrue(budget.reserve()) }
        assertFalse(budget.reserve())
    }

    @Test
    fun theDeadlineIsNinetySeconds() = runTest {
        val reply = SnapReply(SnapReply.Outcome.RECIPES, listOf(recipe))
        for ((seconds, inTime) in listOf(60 to true, 91 to false)) {
            val service = service(prepare = { photo.also { delay(seconds.seconds) } }, answer = { json(reply) })
            val result = service.recipesFrom(byteArrayOf(1))
            if (inTime) assertIs<SnapResult.Recipes>(result) else assertEquals(SnapResult.TimedOut, result)
        }
    }

    @Test
    fun aDebugLogHoldsTheLastReplyOnly() = runTest {
        val log = SnapDebugLog()
        val service = service(log = log, answer = { respond("""{"result":"FAILED","reason":"BLOCKED"}""") })
        repeat(2) { service.recipesFrom(byteArrayOf(1)) }
        assertEquals(1, Regex("HTTP 200").findAll(log.text).count())
        assertTrue("BLOCKED" in log.text)
        assertFalse("token" in log.text)
    }

    @Test
    fun concurrentReservationsNeverExceedFifty() = runTest {
        val budget = budget()
        val results = List(80) { async { budget.reserve() } }.awaitAll()
        assertEquals(50, results.count { it })
    }

    @Test
    fun differentDateResetsTheDailyAllowance() = runTest {
        var date = LocalDate(2026, 10, 26)
        val budget = GenerationBudget(MapSettings()) { date }
        repeat(50) { assertTrue(budget.reserve()) }
        assertFalse(budget.reserve())
        for (newDate in listOf(LocalDate(2026, 10, 25), LocalDate(2026, 10, 27))) {
            date = newDate
            repeat(50) { assertTrue(budget.reserve()) }
            assertFalse(budget.reserve())
        }
    }

    @Test
    fun corruptUsageRecordResetsTheDailyAllowance() = runTest {
        val settings = MapSettings()
        settings.putString("snap.dailyCallUsage", "not json")
        val budget = GenerationBudget(settings) { LocalDate(2026, 10, 26) }
        repeat(50) { assertTrue(budget.reserve()) }
        assertFalse(budget.reserve())
    }

    @Test
    fun toRecipeAttachesPicturesAndCopiesThemOntoSteps() {
        val generated = recipe.copy(
            title = " Toast with jelly ",
            servings = 2,
            imageId = "D01",
            ingredients = listOf(
                GeneratedIngredient("Bread", "2 slices", StoreSection.PANTRY, imageId = "R01"),
                GeneratedIngredient("Jelly", "1 tbsp", StoreSection.PANTRY, imageId = "made-up"),
            ),
            utensils = listOf(GeneratedUtensil("Knife", "K46"), GeneratedUtensil("Plate", SnapCatalog.NO_IMAGE)),
            steps = listOf(
                GeneratedStep(
                    instruction = "Spread 1 tbsp of jelly on the bread.",
                    verb = "SPREAD",
                    food = "Jelly ",
                    onto = "bread",
                    ingredients = listOf("jelly", "BREAD"),
                    utensils = listOf("knife"),
                ),
            ),
        )
        val mapped = generated.toRecipe("id-1")
        assertEquals("id-1", mapped.id)
        assertEquals("Toast with jelly", mapped.title)
        assertEquals(2, mapped.servings)
        assertEquals("D01", mapped.imageId)
        assertEquals(RecipeSource.GENERATED, mapped.source)
        assertEquals("R01", mapped.ingredients[0].imageId)
        assertNull(mapped.ingredients[1].imageId, "an id that isn't in the catalog becomes null")
        assertEquals(listOf(Utensil("Knife", "K46"), Utensil("Plate", null)), mapped.utensils)
        val step = mapped.steps.single()
        assertEquals("STEP02", step.imageId, "the verb's own tile")
        assertEquals(
            StepAction(
                StepVerb.SPREAD,
                mapOf(
                    StepParam.FOOD to StepItem("Jelly", null),
                    StepParam.ONTO to StepItem("Bread", "P01"),
                ),
            ),
            step.action,
        )
        assertEquals(listOf(StepItem("Jelly", null), StepItem("Bread", "R01")), step.ingredients)
        assertEquals(listOf(StepItem("Knife", "K46")), step.utensils)
    }

    @Test
    fun imageIdsMustComeFromTheMatchingList() {
        // A real id from the wrong list is still no picture: a dish isn't an ingredient, a step tile isn't a dish.
        val generated = recipe.copy(
            imageId = "STEP02",
            ingredients = listOf(GeneratedIngredient("Toast", "1 slice", imageId = "D01")),
            steps = listOf(step("Mix the beans.").copy(verb = "STEP09")),
        )
        val mapped = generated.toRecipe("id")
        assertNull(mapped.imageId)
        assertNull(mapped.ingredients.single().imageId)
        assertNull(mapped.steps.single().imageId, "a tile id isn't a verb")
        assertNull(mapped.steps.single().action)
    }

    @Test
    fun storeSectionComesFromTheStickerWhenItHasOne() {
        val ingredients = listOf(
            // Whole milk is Dairy & eggs in the manifest, whatever Gemini says.
            GeneratedIngredient("Milk", "1 cup", StoreSection.PANTRY, imageId = "308"),
            // No sticker: Gemini's section is kept.
            GeneratedIngredient("Mystery", "1 cup", StoreSection.DELI),
            // R09 has no section in the manifest, so Gemini's is kept.
            GeneratedIngredient("Berries", "1 cup", StoreSection.FROZEN, imageId = "R09"),
        )
        val sections = recipe.copy(ingredients = ingredients).toRecipe("id").ingredients.map(Ingredient::storeSection)
        assertEquals(listOf(StoreSection.DAIRY_AND_EGGS, StoreSection.DELI, StoreSection.FROZEN), sections)
    }

    private val photo = PreparedPhoto(byteArrayOf(1), "image/jpeg")

    private fun MockRequestHandleScope.json(reply: SnapReply) = respond(RiseJson.encodeToString(reply))

    // The mock server runs on the test's clock; on a real thread, the virtual 90 s deadline would pass first.
    private fun TestScope.service(
        budget: GenerationBudget = budget(),
        isAvailable: Boolean = true,
        prepare: suspend (ByteArray) -> PreparedPhoto? = { photo },
        log: SnapDebugLog? = null,
        appCheck: AppCheckTokens = AppCheckTokens { "token" },
        answer: Answer,
    ) = KeyApiSnapAndCook(testApi(HttpClient(engine(answer)), appCheck), budget, isAvailable, prepare, log)

    private fun TestScope.engine(answer: Answer) = MockEngine.create {
        dispatcher = StandardTestDispatcher(testScheduler)
        addHandler(answer)
    }

    private fun step(instruction: String, vararg safety: String) = GeneratedStep(instruction, safety = safety.toList())

    private fun tools(vararg names: String) = names.map { GeneratedUtensil(it) }

    private fun budget() = GenerationBudget(MapSettings()) { LocalDate(2026, 10, 26) }
}

private typealias Answer = suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData
