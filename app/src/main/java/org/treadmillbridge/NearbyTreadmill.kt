package org.treadmillbridge

import kotlin.math.pow

internal data class NearbyTreadmill(
    val name: String,
    val rssiDbm: Int,
    val transmitPowerDbm: Int?,
    val advertisesFtms: Boolean
) {
    val likelyTreadmill: Boolean get() = advertisesFtms || hasTreadmillName(name)
    val approximateMeters: Double
        get() {
            // Approximate 2.4 GHz loss at one meter, with a generic fallback for missing TX power.
            val referenceDbm = transmitPowerDbm?.minus(40) ?: -59
            return 10.0.pow((referenceDbm - rssiDbm) / 22.0)
        }
}

// Model and family hints from QZ's treadmill discovery. GATT discovery still verifies FTMS.
private val treadmillPrefixes = listOf(
    "FS-", "FITSHOW", "TOORX", "V-RUN", "I-RUNNING", "DKN RUN",
    "K80_", "XT900", "XT485", "F63", "TREADMILL", "WALKINGPAD"
)

internal fun hasTreadmillName(name: String): Boolean =
    treadmillPrefixes.any { name.trimStart().startsWith(it, ignoreCase = true) }
