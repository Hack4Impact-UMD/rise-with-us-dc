package org.hack4impact.risedc.core.data.network

/** The two apps, each registered with Firebase on its own (the web builds share one registration). */
enum class RiseApp { RECIPES, TRANSIT }

internal enum class ClientPlatform { ANDROID, IOS, WEB }

internal expect val clientPlatform: ClientPlatform

/** On web, where the page came from, such as "https://example.org"; null in the native apps. */
internal expect val pageOrigin: String?

/**
 * How one app on one platform names itself to Firebase. None of this is secret: Firebase's API key only identifies
 * the project, and App Check is what protects the key API (decision 0017).
 */
internal data class FirebaseClient(
    val projectId: String,
    val projectNumber: String,
    val apiKey: String,
    val appId: String,
    /** Web only: which reCAPTCHA Enterprise key scores the visit. Public, and tied to our own domains. */
    val recaptchaSiteKey: String,
)

/** Where the key API (functions/) runs. Debug builds use [DEV], release builds [PROD]. */
internal enum class ApiEnvironment(
    private val projectId: String,
    private val projectNumber: String,
    private val recaptchaSiteKey: String,
    private val apiKeys: Map<ClientPlatform, String>,
    private val recipesIds: Map<ClientPlatform, String>,
    private val transitIds: Map<ClientPlatform, String>,
) {
    DEV(
        projectId = "rise-dc-dev",
        projectNumber = "646295519897",
        recaptchaSiteKey = "6Lc7bkwuAAAAAOt7TjGtFXbrDwVQrLub9pW44jUU",
        apiKeys = mapOf(
            ClientPlatform.ANDROID to "AIzaSyAxuGLsvY-a5wSAkGnKqKimKmu-tF7MwYE",
            ClientPlatform.IOS to "AIzaSyD0IY1LRF5bOeDhp4r6E8DjOF_4efE6Pzo",
            ClientPlatform.WEB to "AIzaSyA1m9qMqi9a4CfXwPo8EhQTV76_la6KTok",
        ),
        recipesIds = mapOf(
            ClientPlatform.ANDROID to "1:646295519897:android:95cff73470616a751e6e08",
            ClientPlatform.IOS to "1:646295519897:ios:4b0cbb12a0a2d4cf1e6e08",
            ClientPlatform.WEB to "1:646295519897:web:7e395c0e9941a8041e6e08",
        ),
        transitIds = mapOf(
            ClientPlatform.ANDROID to "1:646295519897:android:10c1b31c335de1e91e6e08",
            ClientPlatform.IOS to "1:646295519897:ios:8c0330415dda44991e6e08",
            ClientPlatform.WEB to "1:646295519897:web:7e395c0e9941a8041e6e08",
        ),
    ),
    PROD(
        projectId = "rise-dc-prod",
        projectNumber = "309747500902",
        recaptchaSiteKey = "6LdlWEwuAAAAAC0XABOMmSWwIdPr6RS5MFGeLkox",
        apiKeys = mapOf(
            ClientPlatform.ANDROID to "AIzaSyDyjc9LUIEbdgqOwlSLc6Wn9mj6yQ5CNNE",
            ClientPlatform.IOS to "AIzaSyDLIkYYScQJsYAcSHpG95Buw3IRO-BBL94",
            ClientPlatform.WEB to "AIzaSyAdNeHLpzcw8hIoYkaqhyTlotMLI4DvU2w",
        ),
        recipesIds = mapOf(
            ClientPlatform.ANDROID to "1:309747500902:android:c5a33ee6a1b2d738e4eaa7",
            ClientPlatform.IOS to "1:309747500902:ios:32d44fb320880f55e4eaa7",
            ClientPlatform.WEB to "1:309747500902:web:78a2a2c5b9f097bde4eaa7",
        ),
        transitIds = mapOf(
            ClientPlatform.ANDROID to "1:309747500902:android:d1aeb7f375bde71ce4eaa7",
            ClientPlatform.IOS to "1:309747500902:ios:ada8f768da71694de4eaa7",
            ClientPlatform.WEB to "1:309747500902:web:78a2a2c5b9f097bde4eaa7",
        ),
    ),
    ;

    /**
     * A deployed web page calls its own [origin], where Hosting sends /api to the function (firebase.json); prod
     * refuses other origins. Everything else, and a dev page on localhost, calls the function's own address.
     */
    fun baseUrl(origin: String? = pageOrigin): String =
        if (this == PROD && origin != null) "$origin/api" else "https://us-east4-$projectId.cloudfunctions.net/api"

    fun firebase(app: RiseApp, platform: ClientPlatform = clientPlatform): FirebaseClient {
        val ids = if (app == RiseApp.RECIPES) recipesIds else transitIds
        return FirebaseClient(
            projectId = projectId,
            projectNumber = projectNumber,
            apiKey = apiKeys.getValue(platform),
            appId = ids.getValue(platform),
            recaptchaSiteKey = recaptchaSiteKey,
        )
    }
}
