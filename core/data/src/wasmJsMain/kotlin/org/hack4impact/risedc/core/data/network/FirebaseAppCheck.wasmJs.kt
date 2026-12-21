@file:JsModule("@firebase/app-check")
@file:OptIn(ExperimentalWasmJsInterop::class)

package org.hack4impact.risedc.core.data.network

import kotlin.js.Promise

internal external class ReCaptchaEnterpriseProvider(siteKey: String) : JsAny

internal external fun initializeAppCheck(app: JsAny, options: JsAny): JsAny

internal external interface AppCheckTokenResult : JsAny {
    val token: String
}

internal external fun getToken(appCheck: JsAny, forceRefresh: Boolean): Promise<AppCheckTokenResult>
