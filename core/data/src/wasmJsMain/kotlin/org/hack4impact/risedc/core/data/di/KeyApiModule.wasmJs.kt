package org.hack4impact.risedc.core.data.di

import org.hack4impact.risedc.core.data.network.AppCheckTokens
import org.hack4impact.risedc.core.data.network.FirebaseClient
import org.koin.core.scope.Scope

// TODO(ticket 1): reCAPTCHA Enterprise. Until then a deployed web build gets no token, so no arrivals.
internal actual fun Scope.platformAppCheck(firebase: FirebaseClient): AppCheckTokens = AppCheckTokens { null }
