package pl.getdatrip

import pl.getdatrip.data.Place
import kotlin.math.*

internal data class TripStop(val place: Place, val day: Int)

internal fun TravelStats.route(): List<TripStop> = visits.asSequence()
    .sortedBy { it.at }
    .mapNotNull { visit ->
        val p = index[visit.placeId] ?: return@mapNotNull null
        if (p.manuallyAdded || visit.day <= 0 || p.latitude !in -90.0..90.0 || p.longitude !in -180.0..180.0) null
        else TripStop(p, visit.day)
    }.toList()

// Match the recorded local day, even after the phone changes time zone.
// A leap day without a matching anniversary stays empty.
internal fun List<TripStop>.oneYearAgo(today: Int) = filter { it.day == today - 10000 }

internal data class TripCamera(val lat: Double, val lon: Double, val zoom: Double)

// Fit the smallest arc of longitude so a trip across the date line does not
// zoom out to the other side of the planet.
internal fun tripCamera(stops: List<TripStop>, width: Int, height: Int, tile: Int, maxZoom: Double = 12.0): TripCamera {
    require(stops.isNotEmpty())
    val x = stops.map { (it.place.longitude + 180.0) / 360.0 }.sorted()
    val y = stops.map {
        val latitude = Math.toRadians(it.place.latitude.coerceIn(-85.051128, 85.051128))
        (1.0 - asinh(tan(latitude)) / PI) / 2.0
    }
    var gap = 1.0 + x.first() - x.last()
    var start = x.first()
    for (i in 1 until x.size) {
        val length = x[i] - x[i - 1]
        if (length > gap) {
            start = x[i]
            gap = length
        }
    }
    val spanX = (1.0 - gap).coerceAtLeast(0.0)
    val spanY = y.max() - y.min()
    val middleY = y.min() + spanY * .5
    val scale = min(width * .80 / spanX.coerceAtLeast(1e-8), height * .71 / spanY.coerceAtLeast(1e-8))
    return TripCamera(Math.toDegrees(atan(sinh(PI * (1.0 - 2.0 * middleY)))),
        ((start + spanX * .5) % 1.0) * 360.0 - 180.0, log2(scale / tile.coerceAtLeast(1)).coerceIn(0.0, maxZoom))
}

// Each stop has a short hold for its photograph, followed by travel to the next.
internal fun routePosition(clock: Float, count: Int): Float {
    if (count < 2) return 0f
    val t = clock.coerceIn(0f, count.toFloat())
    val i = t.toInt()
    val p = ((t - i - .49f) / .51f).coerceIn(0f, 1f)
    return (i + p * p * (3f - 2f * p)).coerceAtMost(count - 1f)
}
