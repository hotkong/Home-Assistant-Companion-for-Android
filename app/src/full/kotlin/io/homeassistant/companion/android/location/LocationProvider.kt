package io.homeassistant.companion.android.location

import android.Manifest
import android.content.Context
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import androidx.annotation.RequiresPermission
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.location.LocationServices
import io.homeassistant.companion.android.common.util.SdkVersion
import io.homeassistant.companion.android.common.util.instant
import io.homeassistant.companion.android.sensors.GeocodeSensorManager.Companion.LOCATION_OUTDATED_THRESHOLD
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlinx.coroutines.tasks.await
import timber.log.Timber

/**
 * Preferred platform provider: `fused` merges GPS/Wi-Fi/cell fixes and is available from
 * Android 12. Older platforms have no fused provider, so GPS is used instead.
 */
private val platformProvider: String = if (SdkVersion.isAtLeast(Build.VERSION_CODES.S)) {
    LocationManager.FUSED_PROVIDER
} else {
    LocationManager.GPS_PROVIDER
}

/**
 * CN fork: Play services is checked once and cached. On GMS-less devices (Huawei/HarmonyOS)
 * every fused call fails with `SERVICE_INVALID`, which spams a full stack trace on each sensor
 * update and keeps reconnecting to a service that will never work; skip it entirely instead.
 */
private object PlayServicesAvailabilityCheck {
    @Volatile
    private var cachedAvailability: Boolean? = null

    fun isUsable(context: Context): Boolean {
        cachedAvailability?.let { return it }
        val usable = try {
            GoogleApiAvailability.getInstance()
                .isGooglePlayServicesAvailable(context) == ConnectionResult.SUCCESS
        } catch (t: Throwable) {
            Timber.w(t, "Couldn't determine Play services availability, assuming unavailable")
            false
        }
        cachedAvailability = usable
        if (!usable) {
            Timber.i("Play services unavailable, using platform LocationManager only")
        }
        return usable
    }
}

@OptIn(ExperimentalTime::class)
@RequiresPermission(allOf = [Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION])
suspend fun getLastLocation(context: Context): Location? {
    val fusedLocation = if (PlayServicesAvailabilityCheck.isUsable(context)) {
        try {
            LocationServices.getFusedLocationProviderClient(context).lastLocation.await()
        } catch (t: Throwable) {
            // Also catch Throwable: some GMS-less devices fail with an Error instead of an Exception.
            Timber.w(t, "Failed to get fused location provider client")
            null
        }
    } else {
        null
    }

    // CN fork: on devices without Google Play services (e.g. Huawei/HarmonyOS) the fused
    // provider always fails and the geocoded location sensor stayed unknown forever. Vendors
    // do implement the platform LocationManager, so fall back to it when fused has no fix.
    return fusedLocation ?: getPlatformLastLocation(context)
}

@OptIn(ExperimentalTime::class)
@RequiresPermission(allOf = [Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION])
private suspend fun getPlatformLastLocation(context: Context): Location? {
    val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
    if (locationManager == null) {
        Timber.w("Couldn't get LocationManager from context")
        return null
    }

    val lastKnownLocation = try {
        locationManager.getLastKnownLocation(platformProvider)
    } catch (e: Exception) {
        Timber.w(e, "Couldn't get last known location from $platformProvider")
        null
    }

    /**
     * If the last known location is null or too old, get the current location.
     *
     * Note: In systems where no application or service actively requests location updates,
     * the last known location may never gets updated.
     */
    return if (lastKnownLocation == null ||
        Clock.System.now() - lastKnownLocation.instant() > LOCATION_OUTDATED_THRESHOLD
    ) {
        Timber.d("Platform last known location is null or too old, getting current location.")
        getCurrentPlatformLocation(context, locationManager)
    } else {
        lastKnownLocation
    }
}

private suspend fun getCurrentPlatformLocation(
    context: Context,
    locationManager: LocationManager,
): Location? {
    return suspendCoroutine { continuation ->
        try {
            LocationManagerCompat.getCurrentLocation(
                locationManager,
                platformProvider,
                CancellationSignal(),
                ContextCompat.getMainExecutor(context),
                continuation::resume,
            )
        } catch (e: Exception) {
            Timber.e(e, "Couldn't request current location from $platformProvider")
            continuation.resume(null)
        }
    }
}
