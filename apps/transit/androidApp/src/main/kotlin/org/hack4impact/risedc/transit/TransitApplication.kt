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

/** A debug build: the only kind that shows the Dev page. */
val Context.isDebugBuild: Boolean get() = applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
