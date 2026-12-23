package org.hack4impact.risedc.transit

import android.app.Application
import android.content.Context
import android.content.pm.ApplicationInfo
import org.hack4impact.risedc.core.common.di.androidLocationModule
import org.koin.android.ext.koin.androidContext

class TransitApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        initTransitKoin(debugBuild = isDebugBuild, debugToken = BuildConfig.APPCHECK_DEBUG_TOKEN) {
            androidContext(this@TransitApplication)
            modules(androidLocationModule())
        }
    }
}

/** A debug build: staff mode and the Dev page are on until there is a real staff gate (task 19). */
val Context.isDebugBuild: Boolean get() = applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
