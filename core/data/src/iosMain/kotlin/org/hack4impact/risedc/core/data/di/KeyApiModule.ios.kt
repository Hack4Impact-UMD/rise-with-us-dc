package org.hack4impact.risedc.core.data.di

import org.hack4impact.risedc.core.data.network.AppCheckTokens
import org.hack4impact.risedc.core.data.network.FirebaseClient
import org.koin.core.module.Module
import org.koin.core.qualifier.named
import org.koin.core.scope.Scope
import org.koin.dsl.module

private val native = named("nativeAppCheck")

/** App Attest runs in Swift (iosApp/<App>/iosApp/AppCheck.swift), so the entry point hands it over with this. */
fun nativeAppCheckModule(appCheck: AppCheckTokens): Module = module { single(native) { appCheck } }

/** The Swift side has the same Firebase values, in its AppCheck.swift. */
internal actual fun Scope.platformAppCheck(firebase: FirebaseClient): AppCheckTokens = get(native)
