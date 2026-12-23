package org.hack4impact.risedc.recipes

import kotlinx.browser.localStorage
import kotlinx.browser.window

/** A page on a developer's own machine uses the dev key API; anywhere else is a release build. */
internal val isLocalPage: Boolean get() = window.location.hostname == "localhost"

/** Local pages only: run localStorage.setItem("APPCHECK_DEBUG_TOKEN", "...") once in the browser's console. */
internal val localDebugToken: String get() = localStorage.getItem("APPCHECK_DEBUG_TOKEN").orEmpty()
