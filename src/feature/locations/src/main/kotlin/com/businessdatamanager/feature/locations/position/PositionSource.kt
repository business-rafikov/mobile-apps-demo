package com.businessdatamanager.feature.locations.position

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.Looper
import android.os.SystemClock
import androidx.core.content.ContextCompat
import androidx.core.location.LocationListenerCompat
import androidx.core.location.LocationManagerCompat
import androidx.core.location.LocationRequestCompat
import com.businessdatamanager.core.data.Coordinates
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import kotlin.math.abs
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

/** The device's own position (`claude/features/locations.md`, *Coordinates*). */
internal interface PositionSource {
    /** Location is turned on in the device's settings. */
    val isOn: Boolean

    /** The app may read the position: [precise], or at least approximately. */
    fun isAllowed(precise: Boolean): Boolean

    /**
     * Readings while collected, and only then. They need at least approximate access; without any provider the flow
     * stays empty.
     *
     * @param precise `false` coarsens each reading ([coarsened]), also when the app may read precise positions
     */
    fun readings(precise: Boolean): Flow<Coordinates>
}

/** Android's `LocationManager`; no Google Play services (`claude/main/rejections.md`). */
internal class DevicePositionSource @Inject constructor(@param:ApplicationContext private val context: Context) :
    PositionSource {
    private val manager = context.getSystemService(LocationManager::class.java)

    override val isOn: Boolean get() = LocationManagerCompat.isLocationEnabled(manager)

    override fun isAllowed(precise: Boolean): Boolean = isGranted(Manifest.permission.ACCESS_FINE_LOCATION) ||
        (!precise && isGranted(Manifest.permission.ACCESS_COARSE_LOCATION))

    @SuppressLint("MissingPermission") // The caller checks isAllowed; a revoked permission ends the flow with an error.
    override fun readings(precise: Boolean): Flow<Coordinates> = callbackFlow {
        val listener = LocationListenerCompat { location ->
            if (location.isUsable()) trySend(location.toCoordinates().let { if (precise) it else it.coarsened() })
        }
        val quality =
            if (precise) LocationRequestCompat.QUALITY_HIGH_ACCURACY else LocationRequestCompat.QUALITY_LOW_POWER
        val request = LocationRequestCompat.Builder(INTERVAL_MS).setQuality(quality).build()
        try {
            providers().forEach {
                LocationManagerCompat.requestLocationUpdates(manager, it, request, listener, Looper.getMainLooper())
            }
        } catch (e: SecurityException) {
            close(e)
        }
        awaitClose { LocationManagerCompat.removeUpdates(manager, listener) }
    }

    // Before Android 12, the satellite provider needs precise access.
    private fun providers(): List<String> = manager.getProviders(true).filter {
        when (it) {
            LocationManager.PASSIVE_PROVIDER -> false

            LocationManager.GPS_PROVIDER ->
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.S || isGranted(Manifest.permission.ACCESS_FINE_LOCATION)

            else -> true
        }
    }

    private fun isGranted(permission: String) =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    /** Not a remembered position from before the button was tapped. */
    private fun Location.isUsable(): Boolean {
        val age = SystemClock.elapsedRealtimeNanos() - elapsedRealtimeNanos
        // No other value is a position; such a one, also "not a number", has no exact decimals.
        val isPosition = abs(latitude) <= MAX_LATITUDE && abs(longitude) <= MAX_LONGITUDE && accuracy.isFinite()
        return isPosition && hasAccuracy() && age < TimeUnit.SECONDS.toNanos(MAX_AGE_SECONDS)
    }

    private companion object {
        const val INTERVAL_MS = 1_000L
        const val MAX_AGE_SECONDS = 10L
        const val MAX_LATITUDE = 90
        const val MAX_LONGITUDE = 180
    }
}

/** The platform reports degrees in binary floating point; they become exact decimals here, once. */
internal fun Location.toCoordinates() = Coordinates(
    latitude = BigDecimal.valueOf(latitude).setScale(Coordinates.FRACTION_DIGITS, RoundingMode.HALF_EVEN),
    longitude = BigDecimal.valueOf(longitude).setScale(Coordinates.FRACTION_DIGITS, RoundingMode.HALF_EVEN),
    accuracyMeters = BigDecimal(accuracy.toString()).setScale(0, RoundingMode.CEILING).toInt().coerceAtLeast(1),
    takenAt = Instant.ofEpochMilli(time)
)

/** Rounded to about a kilometre, with the rounding added to the accuracy. */
internal fun Coordinates.coarsened(): Coordinates {
    fun round(value: BigDecimal) = value.setScale(COARSE_DIGITS, RoundingMode.HALF_EVEN)
        .setScale(Coordinates.FRACTION_DIGITS)
    return copy(
        latitude = round(latitude),
        longitude = round(longitude),
        accuracyMeters = accuracyMeters + COARSE_ERROR_METERS
    )
}

private const val COARSE_DIGITS = 2

/** The most that rounding both degrees to [COARSE_DIGITS] digits moves a point. */
private const val COARSE_ERROR_METERS = 800

@Module
@InstallIn(SingletonComponent::class)
internal interface PositionModule {
    @Binds
    fun bindPositionSource(source: DevicePositionSource): PositionSource
}
