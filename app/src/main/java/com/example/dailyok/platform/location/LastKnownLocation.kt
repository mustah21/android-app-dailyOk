package com.example.dailyok.platform.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.dailyok.domain.location.LocationText
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/**
 * The phone's last known location, for the alert SMS.
 *
 * Tries to get a fresh position for a few seconds; if that does not work (indoors, no signal,
 * older Android), uses the newest position the phone already knows. Uses Android's own
 * LocationManager, so no Google Play services are needed.
 */
object LastKnownLocation {

    private const val TAG = "LastKnownLocation"
    private const val FRESH_FIX_TIMEOUT_MS = 5_000L

    fun hasPermission(context: Context): Boolean =
        granted(context, Manifest.permission.ACCESS_FINE_LOCATION) ||
            granted(context, Manifest.permission.ACCESS_COARSE_LOCATION)

    /** Google Maps link plus how old it is, e.g. "https://maps.google.com/?q=60.1699,24.9384 (5 min ago)". Null if unknown. */
    suspend fun forSms(context: Context): String? {
        val location = current(context) ?: return null
        return LocationText.forSms(location.latitude, location.longitude, location.time, System.currentTimeMillis())
    }

    /** A fresh position if one comes within a few seconds, else the newest one the phone knows. */
    suspend fun current(context: Context): Location? {
        if (!hasPermission(context)) {
            Log.w(TAG, "Location permission not granted: SMS is sent without a location")
            return null
        }
        val fresh = runCatching { withTimeoutOrNull(FRESH_FIX_TIMEOUT_MS) { freshFix(context) } }.getOrNull()
        return fresh ?: lastKnown(context).also {
            if (it == null) Log.w(TAG, "No location known yet")
        }
    }

    /** The newest position any location provider already has. Does not switch on GPS. */
    @SuppressLint("MissingPermission") // checked in hasPermission
    fun lastKnown(context: Context): Location? {
        if (!hasPermission(context)) return null
        val manager = context.getSystemService(LocationManager::class.java) ?: return null
        return manager.getProviders(true)
            .mapNotNull { provider -> runCatching { manager.getLastKnownLocation(provider) }.getOrNull() }
            .maxByOrNull { it.time }
    }

    /** Asks for one new position (Android 11+). Null if no provider is on. */
    @SuppressLint("MissingPermission") // checked in hasPermission
    private suspend fun freshFix(context: Context): Location? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        val manager = context.getSystemService(LocationManager::class.java) ?: return null
        val provider = providersInOrder(context).firstOrNull { runCatching { manager.isProviderEnabled(it) }.getOrDefault(false) }
            ?: return null
        return suspendCancellableCoroutine { cont ->
            val signal = CancellationSignal()
            cont.invokeOnCancellation { signal.cancel() }
            try {
                manager.getCurrentLocation(provider, signal, ContextCompat.getMainExecutor(context)) { location ->
                    if (cont.isActive) cont.resume(location)
                }
            } catch (e: Exception) {
                Log.w(TAG, "Could not ask for a fresh location", e)
                if (cont.isActive) cont.resume(null)
            }
        }
    }

    /** Fastest first. GPS only with precise-location permission. */
    private fun providersInOrder(context: Context): List<String> = buildList {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) add(LocationManager.FUSED_PROVIDER)
        add(LocationManager.NETWORK_PROVIDER)
        if (granted(context, Manifest.permission.ACCESS_FINE_LOCATION)) add(LocationManager.GPS_PROVIDER)
    }

    private fun granted(context: Context, permission: String) =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
}
