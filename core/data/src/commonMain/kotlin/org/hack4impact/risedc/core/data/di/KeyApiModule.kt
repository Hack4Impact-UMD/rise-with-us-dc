package org.hack4impact.risedc.core.data.di

import org.hack4impact.risedc.core.data.network.ApiEnvironment
import org.hack4impact.risedc.core.data.network.AppCheckTokens
import org.hack4impact.risedc.core.data.network.ClientPlatform
import org.hack4impact.risedc.core.data.network.DebugAppCheck
import org.hack4impact.risedc.core.data.network.FirebaseClient
import org.hack4impact.risedc.core.data.network.KeyApi
import org.hack4impact.risedc.core.data.network.RiseApp
import org.hack4impact.risedc.core.data.network.clientPlatform
import org.koin.core.module.Module
import org.koin.core.scope.Scope
import org.koin.dsl.module

/**
 * The key API for [app] (decision 0017). A debug build calls `rise-dc-dev` with [debugToken], a debug token
 * registered for this app in the Firebase console; without one, arrivals are unavailable, except on web, where
 * reCAPTCHA also works on localhost. A release build calls
 * `rise-dc-prod` with the platform's own App Check, and ignores [debugToken].
 */
fun keyApiModule(app: RiseApp, debugBuild: Boolean, debugToken: String = ""): Module {
    val environment = if (debugBuild) ApiEnvironment.DEV else ApiEnvironment.PROD
    return module {
        single<AppCheckTokens> {
            val firebase = environment.firebase(app)
            val useDebugToken = debugBuild && (debugToken.isNotBlank() || clientPlatform != ClientPlatform.WEB)
            if (useDebugToken) DebugAppCheck(get(), firebase, debugToken) else platformAppCheck(firebase)
        }
        single { KeyApi(get(), environment.baseUrl(), get()) }
    }
}

/** App Check from the platform: Play Integrity, App Attest or reCAPTCHA Enterprise. */
internal expect fun Scope.platformAppCheck(firebase: FirebaseClient): AppCheckTokens
