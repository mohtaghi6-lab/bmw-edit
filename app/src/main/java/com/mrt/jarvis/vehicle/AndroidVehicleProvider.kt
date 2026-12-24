package com.mrt.jarvis.vehicle

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import com.mrt.jarvis.dashboard.Link
import com.mrt.jarvis.diagnostics.AppLog
import com.mrt.jarvis.settings.AppSettings

/**
 * Real Android-side sources: GPS speed and GPS trip distance only (labelled «GPS»).
 * The head unit's own battery/power level is NOT the car battery and is never used as such.
 */
class AndroidVehicleProvider(private val ctx: Context, private val repo: VehicleDataRepository, private val settings: AppSettings) {
    private val lm = ctx.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    private var last: Location? = null
    @Volatile var lastFixElapsed = 0L; private set
    private val gpsThread = HandlerThread("mrt-gps").apply { start() }
    private val gpsHandler = Handler(gpsThread.looper)
    private var running = false
    private var tripKm = settings.tripKm
    private var lastSave = 0L

    val gpsLink: Link
        get() = when {
            ctx.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED -> Link.NO_PERMISSION
            !try { lm.isProviderEnabled(LocationManager.GPS_PROVIDER) } catch (t: Throwable) { false } -> Link.OFF
            lastFixElapsed > 0 && SystemClock.elapsedRealtime() - lastFixElapsed < 5_000 -> Link.OK
            else -> Link.SEARCHING
        }

    private val listener = object : LocationListener {
        override fun onLocationChanged(l: Location) = onFix(l)
        @Deprecated("") override fun onStatusChanged(p: String?, s: Int, b: Bundle?) {}
        override fun onProviderEnabled(p: String) {}
        override fun onProviderDisabled(p: String) { repo.clear(Source.GPS, Signal.SPEED) }
    }

    init { repo.put(Source.GPS, Signal.TRIP_KM, tripKm) }

    @SuppressLint("MissingPermission")
    fun start() {
        if (running) return
        if (ctx.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            AppLog.w("gps", "no location permission"); return
        }
        try {
            // Use the head unit's Android GPS provider, but never run location callbacks on the UI thread.
            // 500 ms gives a responsive speed display without polling the GPS excessively.
            try { lm.getLastKnownLocation(LocationManager.GPS_PROVIDER)?.let { onFix(it) } } catch (ignored: Throwable) {}
            lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 500L, 0f, listener, gpsHandler.looper)
            running = true
            AppLog.i("gps", "started")
        } catch (t: Throwable) { AppLog.e("gps", "start failed", t) }
    }

    fun stop() {
        if (!running) return
        try { lm.removeUpdates(listener) } catch (ignored: Throwable) {}
        running = false
        settings.tripKm = tripKm
    }

    fun resetTrip() {
        tripKm = 0.0; settings.tripKm = 0.0
        repo.put(Source.GPS, Signal.TRIP_KM, 0.0)
    }

    private fun onFix(l: Location) {
        val now = System.currentTimeMillis()
        val ageMs = ((SystemClock.elapsedRealtimeNanos() - l.elapsedRealtimeNanos) / 1_000_000).coerceAtLeast(0L)
        lastFixElapsed = (SystemClock.elapsedRealtime() - ageMs).coerceAtLeast(0L)
        val kmh = TripMath.gpsSpeedKmh(l.hasSpeed(), l.speed, ageMs)
        if (kmh != null) repo.put(Source.GPS, Signal.SPEED, kmh, now) else repo.clear(Source.GPS, Signal.SPEED)
        val p = last
        if (p != null) {
            val step = p.distanceTo(l)
            val dt = l.time - p.time
            if (TripMath.acceptStep((kmh ?: 0.0).toFloat(), if (l.hasAccuracy()) l.accuracy else 0f, step, dt)) {
                tripKm += step / 1000.0
                repo.put(Source.GPS, Signal.TRIP_KM, tripKm, now)
                if (now - lastSave > 30_000) { settings.tripKm = tripKm; lastSave = now }
            }
        }
        last = l
    }
}
