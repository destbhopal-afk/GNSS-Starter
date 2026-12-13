package com.example.gnssstarter

/** Latest known position/quality, filled from GGA and GST sentences. */
data class Fix(
    var lat: Double = Double.NaN,
    var lon: Double = Double.NaN,
    var altMsl: Double = Double.NaN,   // height above geoid (MSL) from GGA
    var geoidSep: Double = 0.0,        // geoid separation from GGA
    var quality: Int = 0,              // GGA quality: 0 none, 1 single, 2 DGPS, 4 RTK fixed, 5 RTK float
    var sats: Int = 0,
    var hdop: Double = Double.NaN,
    var diffAge: Double = Double.NaN,
    var utc: String = "",
    var latStd: Double = Double.NaN,   // from GST
    var lonStd: Double = Double.NaN,
    var altStd: Double = Double.NaN
)

object Nmea {

    fun checksumOk(line: String): Boolean {
        val start = line.indexOf('$')
        val star = line.lastIndexOf('*')
        if (start < 0 || star < start || star + 3 > line.length) return false
        var cs = 0
        for (i in start + 1 until star) cs = cs xor line[i].code
        val given = line.substring(star + 1, star + 3).toIntOrNull(16) ?: return false
        return cs == given
    }

    fun qualityText(q: Int): String = when (q) {
        0 -> "No fix"
        1 -> "Single"
        2 -> "DGPS"
        4 -> "RTK Fixed"
        5 -> "RTK Float"
        else -> "Quality $q"
    }

    /** ddmm.mmmm / dddmm.mmmm -> signed decimal degrees */
    private fun coord(v: String, hemi: String): Double {
        val dot = v.indexOf('.')
        if (dot < 3) return Double.NaN
        val degLen = dot - 2
        val deg = v.substring(0, degLen).toDoubleOrNull() ?: return Double.NaN
        val min = v.substring(degLen).toDoubleOrNull() ?: return Double.NaN
        val r = deg + min / 60.0
        return if (hemi == "S" || hemi == "W") -r else r
    }

    /**
     * Parses one NMEA line into [fix]. Returns true when a valid GGA sentence
     * was applied (i.e. a new position epoch is available).
     */
    fun parse(line: String, fix: Fix): Boolean {
        if (!checksumOk(line)) return false
        val start = line.indexOf('$')
        val star = line.lastIndexOf('*')
        val f = line.substring(start + 1, star).split(",")
        if (f.isEmpty() || f[0].length < 5) return false
        val type = f[0].substring(f[0].length - 3)   // GGA, GST, ...

        when (type) {
            "GGA" -> {
                if (f.size < 14) return false
                fix.utc = f[1]
                fix.quality = f[6].toIntOrNull() ?: 0
                fix.sats = f[7].toIntOrNull() ?: 0
                fix.hdop = f[8].toDoubleOrNull() ?: Double.NaN
                fix.altMsl = f[9].toDoubleOrNull() ?: Double.NaN
                fix.geoidSep = f[11].toDoubleOrNull() ?: 0.0
                fix.diffAge = f[13].toDoubleOrNull() ?: Double.NaN
                if (fix.quality == 0 || f[2].isEmpty() || f[4].isEmpty()) {
                    fix.lat = Double.NaN
                    fix.lon = Double.NaN
                } else {
                    fix.lat = coord(f[2], f[3])
                    fix.lon = coord(f[4], f[5])
                }
                return true
            }
            "GST" -> {
                if (f.size >= 9) {
                    fix.latStd = f[6].toDoubleOrNull() ?: Double.NaN
                    fix.lonStd = f[7].toDoubleOrNull() ?: Double.NaN
                    fix.altStd = f[8].toDoubleOrNull() ?: Double.NaN
                }
            }
        }
        return false
    }
}
