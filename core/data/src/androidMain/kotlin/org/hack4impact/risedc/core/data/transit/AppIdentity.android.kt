package org.hack4impact.risedc.core.data.transit

import android.content.Context
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.os.Build
import org.koin.core.scope.Scope
import java.security.MessageDigest

internal actual fun Scope.appIdentityHeaders(): Map<String, String> {
    val context = getOrNull<Context>() ?: return emptyMap()
    return buildMap {
        put("X-Android-Package", context.packageName)
        signingCertSha1(context)?.let { put("X-Android-Cert", it) }
    }
}

/** SHA-1 of the signing certificate, upper-case hex without colons, as Google's key check expects. */
private fun signingCertSha1(context: Context): String? {
    val signer = try {
        signers(context).firstOrNull()
    } catch (_: PackageManager.NameNotFoundException) {
        null
    } ?: return null
    return MessageDigest.getInstance("SHA-1").digest(signer.toByteArray()).joinToString("") { "%02X".format(it) }
}

@Suppress("DEPRECATION")
private fun signers(context: Context): List<Signature> {
    val pm = context.packageManager
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
            .signingInfo?.apkContentsSigners?.toList().orEmpty()
    } else {
        pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES).signatures?.toList().orEmpty()
    }
}
