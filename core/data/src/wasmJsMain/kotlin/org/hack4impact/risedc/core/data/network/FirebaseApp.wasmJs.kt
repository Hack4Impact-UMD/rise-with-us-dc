@file:JsModule("@firebase/app")
@file:OptIn(ExperimentalWasmJsInterop::class)

package org.hack4impact.risedc.core.data.network

internal external fun initializeApp(options: JsAny, name: String): JsAny
