package org.hack4impact.risedc.core.data.di

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseException
import com.google.firebase.FirebaseOptions
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.io.IOException
import org.hack4impact.risedc.core.data.network.AppCheckTokens
import org.hack4impact.risedc.core.data.network.FirebaseClient
import org.hack4impact.risedc.core.data.network.NoAppCheckTokenException
import org.koin.core.scope.Scope
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

internal actual fun Scope.platformAppCheck(firebase: FirebaseClient): AppCheckTokens =
    PlayIntegrityAppCheck(get<Context>(), firebase)

/**
 * Firebase App Check with Play Integrity, which only vouches for a build installed from Google Play. Firebase is set
 * up here in code, so there's no google-services.json or plugin; App Check is all of Firebase the app uses.
 */
private class PlayIntegrityAppCheck(context: Context, firebase: FirebaseClient) : AppCheckTokens {
    private val appCheck: FirebaseAppCheck by lazy {
        val options = FirebaseOptions.Builder()
            .setProjectId(firebase.projectId)
            .setApplicationId(firebase.appId)
            .setApiKey(firebase.apiKey)
            // Play Integrity reads the project number from here.
            .setGcmSenderId(firebase.projectNumber)
            .build()
        val app = FirebaseApp.initializeApp(context.applicationContext, options, "key-api")
        FirebaseAppCheck.getInstance(app).apply {
            installAppCheckProviderFactory(PlayIntegrityAppCheckProviderFactory.getInstance())
        }
    }

    // The SDK caches the token and renews it when it's about to expire.
    override suspend fun token(): String = suspendCancellableCoroutine { continuation ->
        appCheck.getAppCheckToken(false)
            .addOnSuccessListener { continuation.resume(it.token) }
            .addOnFailureListener { continuation.resumeWithException(it.asTokenFailure()) }
    }

    /** The SDK reports an HTTP refusal, such as a build Play doesn't know, as a FirebaseException. */
    private fun Exception.asTokenFailure(): IOException = when (this) {
        is FirebaseException -> NoAppCheckTokenException("Firebase refused App Check", this)
        else -> IOException("App Check failed", this)
    }
}
