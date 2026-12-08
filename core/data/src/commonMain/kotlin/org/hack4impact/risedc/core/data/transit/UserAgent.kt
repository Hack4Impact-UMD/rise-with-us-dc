package org.hack4impact.risedc.core.data.transit

/**
 * Whether requests may carry the app's own User-Agent. Not in a browser: a script-set User-Agent turns a plain GET
 * into a cross-origin preflight some services refuse, and the browser names the page (Referer) instead.
 */
internal expect val sendsUserAgent: Boolean
