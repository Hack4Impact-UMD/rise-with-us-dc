package org.hack4impact.risedc.recipes

import android.app.Application
import android.content.pm.ApplicationInfo
import org.koin.android.ext.koin.androidContext

class RecipesApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        // A debug build uses the dev key API, or the fake Snap & Cook when it has no debug token.
        val debugBuild = applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
        initRecipesKoin(debugBuild = debugBuild, debugToken = BuildConfig.APPCHECK_DEBUG_TOKEN) {
            androidContext(this@RecipesApplication)
        }
    }
}
