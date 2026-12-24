package com.mrt.jarvis.vehicle

/** Pure trip math for GPS-based distance (only used for SPEED/TRIP_KM, source «GPS»). */
object TripMath {
    /** whether a GPS step counts toward distance: moving, accurate, physically plausible */
    fun acceptStep(kmh: Float, accuracyM: Float, stepM: Float, dtMs: Long): Boolean {
        if (kmh <= 3f) return false
        if (accuracyM > 0f && accuracyM >= 40f) return false
        return dtMs in 1..9_999 && stepM < 90f * dtMs / 1000f
    }

    /** speed is only trusted from a recent fix that actually carries speed */
    fun gpsSpeedKmh(hasSpeed: Boolean, mps: Float, fixAgeMs: Long): Double? =
        if (!hasSpeed || fixAgeMs > 3_000 || mps < 0f || mps > 90f) null else mps * 3.6

    fun kmToMi(km: Double) = km * 0.621371
}
