package pl.getdatrip

import android.content.SharedPreferences
import androidx.compose.runtime.*
import org.json.JSONArray
import pl.getdatrip.data.Place
import java.text.Normalizer
import java.util.Calendar
import java.util.Locale
import kotlin.math.*

/** A local calendar day is saved at capture time, before offline reverse geocoding. */
internal fun localDay(at: Long = System.currentTimeMillis()): Int = Calendar.getInstance().run {
    timeInMillis = at
    get(Calendar.YEAR) * 10000 + (get(Calendar.MONTH) + 1) * 100 + get(Calendar.DAY_OF_MONTH)
}

internal fun monday(day: Int): Int = Calendar.getInstance().run {
    clear()
    set(day / 10000, day / 100 % 100 - 1, day % 100, 12, 0)
    add(Calendar.DAY_OF_YEAR, -((get(Calendar.DAY_OF_WEEK) + 5) % 7))
    localDay(timeInMillis)
}

internal data class Visit(val placeId: String, val at: Long, val day: Int)
internal data class OfflineFix(val lat: Double, val lon: Double, val at: Long, val day: Int, val credit: Boolean, val explicit: Boolean)
internal enum class Startup { Ribbons, Orbit, Off }
internal enum class Backdrop { Stripes, Aurora, Sunset, Photo }
enum class Frame { Plain, Tide, Dusk, Solar, Poland, Aurora, Meridian }
internal val Frame.secret get() = this == Frame.Aurora || this == Frame.Meridian

internal fun secretAwards(places: List<Place>, visits: List<Visit>): Set<String> {
    val valid = places.filterNot { it.manuallyAdded }
    val ids = valid.mapTo(hashSetOf()) { it.id }
    val days = visits.filter { it.day > 0 && it.placeId in ids }.groupBy { it.day }
    return buildSet {
        if (days.values.any { day -> day.distinctBy { it.placeId }.size >= 3 }) add(GlobeIcon.Comet.name)
        if (valid.map { it.countryCode.uppercase(Locale.ROOT) }.filter { it.length == 2 }.distinct().size >= 2) add(GlobeIcon.Compass.name)
        if (days.size >= 3) add(Frame.Aurora.name)
        if (ids.size >= 5) add(Frame.Meridian.name)
    }
}
internal const val FRAME_PRICE = 2

internal class TravelJournal(private val prefs: SharedPreferences) {
    private fun array(name: String) = runCatching { JSONArray(prefs.getString(name, "[]")) }.getOrElse { JSONArray() }
    var visits by mutableStateOf(array("journeys_v14").let { rows ->
        (0 until rows.length()).mapNotNull { i ->
            val row = rows.optJSONArray(i) ?: return@mapNotNull null
            Visit(row.optString(0), row.optLong(1), row.optInt(2))
        }
    })
        private set
    var pending by mutableStateOf(array("offline_v14").let { rows ->
        (0 until rows.length()).mapNotNull { i ->
            val row = rows.optJSONArray(i) ?: return@mapNotNull null
            OfflineFix(row.optDouble(0), row.optDouble(1), row.optLong(2), row.optInt(3), row.optBoolean(4), row.optBoolean(5))
        }
    })
        private set
    var background by mutableStateOf(Backdrop.entries.find { it.name == prefs.getString("backdrop_v14", null) } ?: Backdrop.Stripes)
        private set
    var animateBackground by mutableStateOf(prefs.getBoolean("animate_background", true))
        private set
    var intro by mutableStateOf(Startup.entries.find { it.name == prefs.getString("intro_v14", null) } ?: Startup.Ribbons)
        private set
    var wallpaperVersion by mutableIntStateOf(0)
        private set

    fun chooseBackdrop(style: Backdrop) {
        background = style
        if (style == Backdrop.Photo) wallpaperVersion++
        prefs.edit().putString("backdrop_v14", style.name).apply()
    }

    fun changeBackgroundMotion(enabled: Boolean) {
        if (animateBackground == enabled) return
        animateBackground = enabled
        prefs.edit().putBoolean("animate_background", enabled).apply()
    }

    fun chooseIntro(style: Startup) {
        intro = style
        prefs.edit().putString("intro_v14", style.name).apply()
    }

    fun record(id: String, at: Long, day: Int) {
        // GPS polling in the same town must not inflate history, challenges or XP.
        val existing = visits.indexOfLast { it.placeId == id && it.day == day }
        if (existing >= 0 && visits[existing].at <= at) return
        val visit = Visit(id, at, day)
        visits = if (existing < 0) visits + visit else visits.toMutableList().apply { set(existing, visit) }
        val rows = JSONArray()
        visits.forEach { rows.put(JSONArray().put(it.placeId).put(it.at).put(it.day)) }
        prefs.edit().putString("journeys_v14", rows.toString()).apply()
    }

    fun enqueue(lat: Double, lon: Double, credit: Boolean, explicit: Boolean, at: Long = System.currentTimeMillis()) {
        val today = localDay(at)
        val fix = OfflineFix((lat*1e4).roundToInt()/1e4, (lon*1e4).roundToInt()/1e4, at, today, credit, explicit)
        val last = pending.lastOrNull()
        if (last != null && last.day == today && last.credit == credit && last.explicit == explicit &&
            hypot(last.lat-lat, (last.lon-lon)*cos(Math.toRadians(lat))) < 0.0025) return
        saveQueue((pending + fix).takeLast(500))
    }

    fun discard(fix: OfflineFix) = saveQueue(pending - fix)
    fun clearQueue() = saveQueue(emptyList())
    private fun saveQueue(items: List<OfflineFix>) {
        pending = items
        val rows = JSONArray()
        items.forEach { rows.put(JSONArray().put(it.lat).put(it.lon).put(it.at).put(it.day).put(it.credit).put(it.explicit)) }
        prefs.edit().putString("offline_v14", rows.toString()).apply()
    }
}

// 193 UN member countries, the Holy See and Palestine. Territories contribute to continent coverage only.
internal val worldRegions = listOf(
    "AD AL AT BA BE BG BY CH CZ DE DK EE ES FI FR GB GR HR HU IE IS IT LI LT LU LV MC MD ME MK MT NL NO PL PT RO RS RU SE SI SK SM UA VA",
    "AE AF AM AZ BD BH BN BT CN CY GE ID IL IN IQ IR JO JP KG KH KP KR KW KZ LA LB LK MM MN MV MY NP OM PH PK PS QA SA SG SY TH TJ TL TM TR UZ VN YE",
    "AO BF BI BJ BW CD CF CG CI CM CV DJ DZ EG ER ET GA GH GM GN GQ GW KE KM LR LS LY MA MG ML MR MU MW MZ NA NE NG RW SC SD SL SN SO SS ST SZ TD TG TN TZ UG ZA ZM ZW",
    "AG BB BS BZ CA CR CU DM DO GD GT HN HT JM KN LC MX NI PA SV TT US VC",
    "AR BO BR CL CO EC GY PE PY SR UY VE",
    "AU FJ FM KI MH NR NZ PG PW SB TO TV VU WS",
    ""
).map { it.split(' ').filter(String::isNotBlank).toSet() }

private val territoryRegions = listOf("AX FO GI GG IM JE SJ XK", "HK MO TW", "RE YT SH EH", "GL PR AW CW BQ SX AI BM KY VG VI MS MQ GP PM TC BL MF", "GF FK", "GU PF NC AS CK NU WF MP TK PN NF", "AQ BV GS TF")
    .flatMapIndexed { i, names -> names.split(' ').map { it to i } }.toMap()
internal fun continent(code: String): Int? = worldRegions.indexOfFirst { code in it }.takeIf { it >= 0 } ?: territoryRegions[code]

internal val provinces = linkedMapOf(
    "02" to "Dolnośląskie", "04" to "Kujawsko-pomorskie", "06" to "Lubelskie", "08" to "Lubuskie",
    "10" to "Łódzkie", "12" to "Małopolskie", "14" to "Mazowieckie", "16" to "Opolskie",
    "18" to "Podkarpackie", "20" to "Podlaskie", "22" to "Pomorskie", "24" to "Śląskie",
    "26" to "Świętokrzyskie", "28" to "Warmińsko-mazurskie", "30" to "Wielkopolskie", "32" to "Zachodniopomorskie",
)
private fun cleanRegion(name: String) = Normalizer.normalize(name.lowercase(Locale.ROOT).replace('ł','l'), Normalizer.Form.NFD)
    .replace(Regex("[^a-z]"), "").removePrefix("wojewodztwo").removeSuffix("voivodeship")
private val provinceNames = provinces.entries.associate { cleanRegion(it.value) to it.key } +
    listOf("lower silesia","kuyavian pomeranian","lublin","lubusz","lodz","lesser poland","masovian","opole","subcarpathian","podlaskie","pomeranian","silesian","holy cross","warmian masurian","greater poland","west pomeranian")
        .map(::cleanRegion).zip(provinces.keys).toMap() +
    mapOf("lowersilesian" to "02","kuyaviapomerania" to "04","mazovia" to "14","pomerania" to "22","silesia" to "24","westpomerania" to "32")
private val legacyCodes = "DS KP LU LB LD MA MZ OP PK PD PM SL SK WN WP ZP".split(' ').zip(provinces.keys).toMap()
internal fun province(place: Place): String? {
    if (!place.countryCode.equals("PL", true) && !place.subdivisionCode.startsWith("PL-")) return null
    val code = place.subdivisionCode.substringAfter('-').uppercase(Locale.ROOT)
    return code.takeIf(provinces::containsKey) ?: legacyCodes[code] ?: provinceNames[cleanRegion(place.region.substringBefore(','))]
}

internal class TravelStats(val places: List<Place>, val visits: List<Visit>, today: Int) {
    val index = places.associateBy { it.id }
    val dates = visits.groupBy { it.placeId }
    val stamped = places.sortedByDescending { place -> dates[place.id]?.maxOfOrNull { it.at } ?: 0L }
    private val codes = places.map { it.countryCode.uppercase(Locale.ROOT) }.toSet()
    val countries = codes.filter { c -> worldRegions.any { c in it } }.toSet()
    val continents = codes.mapNotNull(::continent).toSet()
    val regions = places.mapNotNull(::province).toSet()
    val daily = visits.any { it.day == today }
    private val days = visits.map { it.day }.distinct().associateWith(::monday)
    private val weeks = visits.groupBy { days.getValue(it.day) }.mapValues { (_, v) -> v.distinctBy { it.placeId }.size }
    val weekCount = weeks[monday(today)] ?: 0
    val xp = places.size*10 + days.size*5 + weeks.values.count { it >= 3 }*20
    val level = 1 + xp / 100
    val years = (visits.map { it.day / 10000 } + today/10000).distinct().sortedDescending()
}
