package org.hack4impact.risedc.transit.location

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

private val LocationPermissions = arrayOf(
    Manifest.permission.ACCESS_FINE_LOCATION,
    Manifest.permission.ACCESS_COARSE_LOCATION,
)

@Composable
actual fun rememberLocationPermission(): LocationPermission {
    val context = LocalContext.current
    // Remembered so the dialog's answer reaches the caller that asked, across recompositions.
    val pending = remember { PendingAnswer() }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
        // The trip summary needs a precise position; approximate only counts as no.
        pending.callback?.invoke(results[Manifest.permission.ACCESS_FINE_LOCATION] == true)
        pending.callback = null
    }
    return remember(context, launcher, pending) {
        object : LocationPermission {
            override val granted: Boolean get() = context.hasFineLocation()

            override fun request(onResult: (granted: Boolean) -> Unit) {
                if (context.hasFineLocation()) {
                    onResult(true)
                } else {
                    pending.callback = onResult
                    launcher.launch(LocationPermissions)
                }
            }
        }
    }
}

private class PendingAnswer {
    var callback: ((Boolean) -> Unit)? = null
}

private fun Context.hasFineLocation() =
    checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
