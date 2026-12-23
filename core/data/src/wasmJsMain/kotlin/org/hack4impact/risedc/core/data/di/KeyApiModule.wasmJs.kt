@file:OptIn(ExperimentalWasmJsInterop::class)

package org.hack4impact.risedc.core.data.di

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.await
import kotlinx.io.IOException
import org.hack4impact.risedc.core.data.network.AppCheckTokenResult
import org.hack4impact.risedc.core.data.network.AppCheckTokens
import org.hack4impact.risedc.core.data.network.FirebaseClient
import org.hack4impact.risedc.core.data.network.ReCaptchaEnterpriseProvider
import org.hack4impact.risedc.core.data.network.getToken
import org.hack4impact.risedc.core.data.network.initializeApp
import org.hack4impact.risedc.core.data.network.initializeAppCheck
import org.koin.core.scope.Scope

internal actual fun Scope.platformAppCheck(firebase: FirebaseClient): AppCheckTokens = RecaptchaAppCheck(firebase)

/** Firebase App Check with reCAPTCHA Enterprise, which scores the visit without showing the person a puzzle. */
private class RecaptchaAppCheck(firebase: FirebaseClient) : AppCheckTokens {
    // Lazy, so Google's script only loads once something needs the key API.
    private val appCheck: JsAny by lazy {
        val app = initializeApp(firebaseOptions(firebase.projectId, firebase.appId, firebase.apiKey), "key-api")
        initializeAppCheck(app, appCheckOptions(ReCaptchaEnterpriseProvider(firebase.recaptchaSiteKey)))
    }

    // The SDK caches the token and renews it when it's about to expire. Broad, because a refused or failed exchange
    // arrives as a JavaScript error.
    @Suppress("TooGenericExceptionCaught")
    override suspend fun token(): String = try {
        getToken(appCheck, forceRefresh = false).await<AppCheckTokenResult>().token
    } catch (e: CancellationException) {
        throw e
    } catch (e: Throwable) {
        throw IOException("App Check failed", e)
    }
}

@Suppress("UnusedParameter") // Used inside js().
private fun firebaseOptions(projectId: String, appId: String, apiKey: String): JsAny =
    js("({ projectId: projectId, appId: appId, apiKey: apiKey })")

@Suppress("UnusedParameter")
private fun appCheckOptions(provider: JsAny): JsAny = js("({ provider: provider, isTokenAutoRefreshEnabled: false })")
