package org.hack4impact.risedc.recipes

import android.app.Application
import android.content.pm.ApplicationInfo
import org.koin.android.ext.koin.androidContext

class RecipesApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        // A debug build binds the fake Snap & Cook (no Gemini), as Transit's debug builds bind its dev planners.
        val debugBuild = applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
        initRecipesKoin(debugBuild = debugBuild) { androidContext(this@RecipesApplication) }
    }
}
