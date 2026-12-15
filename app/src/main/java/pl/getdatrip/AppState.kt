package pl.getdatrip

import android.content.Context
import android.location.Location
import android.net.Uri
import android.os.SystemClock
import androidx.annotation.MainThread
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.text.Normalizer
import java.util.Locale
import java.util.concurrent.TimeUnit
import pl.getdatrip.data.DEVICE_FALLBACK_NAME
import pl.getdatrip.data.DEVICE_PLACE_ID
import pl.getdatrip.data.Forecast
import pl.getdatrip.data.LOCALITY_ACCURACY_METERS
import pl.getdatrip.data.LocationUnavailableException
import pl.getdatrip.data.isRecentFix
import pl.getdatrip.data.Place
import pl.getdatrip.data.WeatherException
import pl.getdatrip.data.WeatherRepository

@Stable
class AppState private constructor(context: Context, private val scope: CoroutineScope) {
    private val preferences = context.applicationContext.getSharedPreferences(
        "getdatrip_preferences",
        Context.MODE_PRIVATE,
    )
    private val appContext = context.applicationContext
    internal val journal = TravelJournal(preferences)
    internal val placePhotos = PlacePhotoStore(context.applicationContext)
    private var placePhotoAliases by mutableStateOf(readPlacePhotoAliases())
    private var selectedLanguage by mutableStateOf(readLanguage())
    val language: AppLanguage get() = selectedLanguage
    internal val repository = WeatherRepository(context.applicationContext) { language }

    private var selectedTheme by mutableStateOf(readTheme())
    val theme: AppThemeMode get() = selectedTheme

    private var glassEnabled by mutableStateOf(preferences.getBoolean("liquid_glass", false))
    val liquidGlass: Boolean get() = glassEnabled

    private val migrateAccentOwnership = !preferences.getBoolean("accent_catalog_099", false)
    private val migrateIconOwnership = !preferences.contains(STORE_ICONS_KEY)
    private var store by mutableStateOf(readStore())
    internal val prices: BadgePrices get() = BadgePrices(discoveredCount, premiumGlobeIcons.count { !isIconOwned(it) })
    val ownsIconPack: Boolean get() = store.iconPackOwned || store.icons.containsAll(premiumGlobeIcons)

    private var selectedAccent by mutableStateOf(readAccent())
    val accent: AppAccent get() = selectedAccent

    private var rewards by mutableStateOf(preferences.getStringSet("secret_rewards", null).orEmpty().toSet())
    private var selectedIcon by mutableStateOf(readIcon())
    var seasonal by mutableStateOf(preferences.getBoolean("seasonal_icon", false))
        private set
    private var season by mutableStateOf(seasonIcon(localDay() / 100 % 100))
    val appIcon: GlobeIcon get() = if (seasonal) season else selectedIcon

    internal fun refreshSeason() { season = seasonIcon(localDay() / 100 % 100) }
    fun enableSeasonal(value: Boolean) {
        seasonal = value
        preferences.edit().putBoolean("seasonal_icon", value).apply()
    }

    internal fun unlockSecrets() {
        val earned = rewards + secretAwards(verified, journal.visits)
        if (earned == rewards) return
        rewards = earned
        preferences.edit().putStringSet("secret_rewards", earned).apply()
    }

    private var satelliteEnabled by mutableStateOf(preferences.getBoolean("map_satellite", false))
    val satelliteMap: Boolean get() = satelliteEnabled

    private var glassTransparencyValue by mutableFloatStateOf(readGlassTransparency())
    val glassTransparency: Float get() = glassTransparencyValue

    private var animationSpeedValue by mutableIntStateOf(
        (preferences.all[ANIMATION_SPEED_KEY] as? Int ?: DEFAULT_ANIMATION_SPEED).coerceIn(0, 200),
    )
    val animationSpeed: Int get() = animationSpeedValue

    private var countryFlagsEnabled by mutableStateOf(preferences.getBoolean("country_flags", false))
    val showCountryFlags: Boolean get() = countryFlagsEnabled

    private var automaticAddingEnabled by mutableStateOf(preferences.getBoolean("auto_add_places", false))
    val autoAddPlaces: Boolean get() = automaticAddingEnabled
    var autoTrackingActive by mutableStateOf(false)
        private set

    private var distancesEnabled by mutableStateOf(preferences.getBoolean("show_distances", false))
    val showDistances: Boolean get() = distancesEnabled

    var selectedPlace by mutableStateOf(readPlace(SELECTED_PLACE_KEY))
        private set
    var devicePlace by mutableStateOf(
        readPlace(DEVICE_PLACE_KEY) ?: selectedPlace?.takeIf { it.id == DEVICE_PLACE_ID },
    )
        private set
    var unlockedPlaces by mutableStateOf(readPlaces(UNLOCKED_PLACES_KEY).orEmpty())
        private set
    val savedPlaces: List<Place> get() = unlockedPlaces
    private var excludedPlaces = readPlaces(EXCLUDED_PLACES_KEY).orEmpty()
    private var discoveryHistory by mutableStateOf(readPlaces(SCORE_DISCOVERIES_KEY).orEmpty())
    internal val verified get() = discoveryHistory
    var wishlist by mutableStateOf(readPlaces("wishlist_v14").orEmpty())
        private set
    fun wished(place: Place) = wishlist.any { it.sameCity(place) }
    fun toggleWish(place: Place) {
        setWishes(if (wished(place)) wishlist.filterNot { it.sameCity(place) } else listOf(place.asSnapshot()) + wishlist)
    }
    private fun setWishes(wishes: List<Place>) {
        wishlist = wishes
        preferences.edit().putString("wishlist_v14", wishes.toJsonArray()).apply()
        refreshWidgets()
    }
    internal fun refreshWidgets() = refreshTravelWidgets(appContext, this)
    var frame by mutableStateOf(Frame.entries.find { it.name == preferences.getString("frame_v14", null) } ?: Frame.Plain)
        private set
    val frameConfigured get() = preferences.contains("frame_v14")
    fun ownsFrame(value: Frame) = when(value) {
        Frame.Plain -> true
        Frame.Aurora, Frame.Meridian -> value.name in rewards
        Frame.Poland -> verified.mapNotNull(::province).distinct().size == 16
        else -> value in store.frames
    }
    @Synchronized fun selectFrame(value: Frame): Boolean {
        if (!ownsFrame(value) && (value.secret || value == Frame.Poland || !purchase(prices.frame, store.copy(frames = store.frames + value)))) return false
        frame = value
        preferences.edit().putString("frame_v14", value.name).apply()
        return true
    }

    var syncingOffline by mutableStateOf(false)
        private set

    internal fun saveOffline(fix: Location, credit: Boolean, explicit: Boolean): Boolean {
        if (!fix.isRecentFix(60_000L, LOCALITY_ACCURACY_METERS)) return false
        journal.enqueue(fix.latitude, fix.longitude, credit, explicit)
        return true
    }

    private var lastOfflineTry: OfflineFix? = null
    private var nextOfflineAttempt = 0L
    internal fun retryOffline(force: Boolean = false) {
        if (syncingOffline || journal.pending.isEmpty() || !hasNetwork(appContext)) return
        if (!force && SystemClock.elapsedRealtimeNanos() < nextOfflineAttempt) return
        syncingOffline = true
        scope.launch {
            try {
                val queue = journal.pending
                if (queue.isEmpty()) return@launch
                val start = (queue.indexOf(lastOfflineTry) + 1) % queue.size
                var resolvedAny = false
                for (i in 0 until minOf(30,queue.size)) {
                    val fix = queue[(start+i) % queue.size]
                    if (fix !in journal.pending || !hasNetwork(appContext)) break
                    lastOfflineTry = fix
                    val resolved = try { repository.resolveQueued(fix.lat, fix.lon) }
                        catch (e: CancellationException) { throw e }
                        catch (_: Exception) { null }
                    ensureActive()
                    if (fix !in journal.pending) break
                    if (resolved != null && resolved.name != DEVICE_FALLBACK_NAME) {
                        resolvedAny = true
                        if (fix.explicit || !isExcluded(resolved)) {
                            addUnlocked(resolved, fix.credit, !fix.credit, fix.at, fix.day)
                        }
                        journal.discard(fix)
                    }
                    if (journal.pending.isNotEmpty()) delay(1400)
                }
                nextOfflineAttempt = if (resolvedAny || journal.pending.isEmpty()) 0L
                    else SystemClock.elapsedRealtimeNanos() + 120_000_000_000L
            } finally { syncingOffline = false }
        }
    }

    val discoveredCount: Int get() = discoveryHistory.size
    val earnedPoints: Int get() = discoveredCount / DISCOVERIES_PER_POINT
    val pointBalance: Int get() = (earnedPoints - store.spentPoints).coerceAtLeast(0)

    var forecast by mutableStateOf<Forecast?>(null)
        private set
    var weatherLoading by mutableStateOf(false)
        private set
    var weatherError by mutableStateOf<String?>(null)
        private set

    var locationLoading by mutableStateOf(false)
        private set
    var locationError by mutableStateOf<String?>(null)
        private set

    var mapLocation by mutableStateOf<Location?>(null)
        private set
    var mapLocationLoading by mutableStateOf(false)
        private set

    private var distanceOrigin by mutableStateOf<DistanceOrigin?>(null)
    var distanceLoading by mutableStateOf(false)
        private set
    var distanceError by mutableStateOf<String?>(null)
        private set

    var query by mutableStateOf("")
        private set
    var searchResults by mutableStateOf(emptyList<Place>())
        private set
    var searchLoading by mutableStateOf(false)
        private set
    var searchError by mutableStateOf<String?>(null)
        private set

    private var weatherJob: Job? = null
    private var selectAfterLocation = false
    private var unlockAfterLocation = false
    private var creditAfterLocation = false
    private var manualAfterLocation = false
    private var searchJob: Job? = null
    private var countryMetadataJob: Job? = null
    private var distanceJob: Job? = null
    private var distanceExpiryJob: Job? = null
    private var mapLocationJob: Job? = null

    init {
        val previousAccent = preferences.all["accent"] as? String
        val needsAccentMigration = previousAccent != null && previousAccent != selectedAccent.name
        if (needsAccentMigration || migrateAccentOwnership || migrateIconOwnership) {
            val editor = preferences.edit()
            if (needsAccentMigration) editor.putString("accent", selectedAccent.name)
            if (migrateAccentOwnership) {
                editor.putStringSet("store_accents", store.accents.mapTo(mutableSetOf()) { it.name })
                editor.putBoolean("accent_catalog_099", true)
            }
            if (migrateIconOwnership) {
                editor.putStringSet(STORE_ICONS_KEY, store.icons.mapTo(mutableSetOf()) { it.name })
                editor.putString("app_icon", selectedIcon.name)
            }
            editor.apply()
        }
    }

    fun setLanguage(language: AppLanguage) {
        if (selectedLanguage == language) return

        selectedLanguage = language
        refreshWidgets()
        preferences.edit().putString("language", language.code).apply()

        val retryForecast = weatherError != null && forecast == null && selectedPlace != null
        weatherError = null
        locationError = null
        distanceError = null
        searchForQuery()
        if (retryForecast) refreshWeather()
    }

    fun setTheme(theme: AppThemeMode) {
        if (selectedTheme == theme) return
        selectedTheme = theme
        preferences.edit().putString("app_theme", theme.name).apply()
    }

    fun setLiquidGlass(enabled: Boolean) {
        glassEnabled = enabled
        preferences.edit().putBoolean("liquid_glass", enabled).apply()
    }

    fun setAccent(accent: AppAccent) {
        if (selectedAccent == accent || !isAccentOwned(accent)) return

        selectedAccent = accent
        refreshWidgets()
        preferences.edit().putString("accent", accent.name).apply()
    }

    fun isAccentOwned(accent: AppAccent): Boolean = accent !in premiumAppAccents || accent in store.accents

    fun setAppIcon(icon: GlobeIcon) {
        if (!isIconOwned(icon)) return
        if (seasonal) enableSeasonal(false)
        if (selectedIcon == icon) return

        selectedIcon = icon
        preferences.edit().putString("app_icon", icon.name).apply()
    }

    fun isIconOwned(icon: GlobeIcon): Boolean = when {
        icon == GlobeIcon.Og -> true
        icon.seasonal -> false
        icon.secret -> icon.name in rewards
        else -> store.iconPackOwned || icon in store.icons
    }

    fun setSatelliteMap(enabled: Boolean) {
        if (satelliteEnabled == enabled) return

        satelliteEnabled = enabled
        preferences.edit().putBoolean("map_satellite", enabled).apply()
    }

    @MainThread
    @Synchronized
    fun purchaseAccent(accent: AppAccent): Boolean {
        if (isAccentOwned(accent)) return true
        return purchase(ACCENT_PRICE, store.copy(accents = store.accents + accent))
    }

    @MainThread
    @Synchronized
    fun purchaseIcon(icon: GlobeIcon): Boolean {
        if (isIconOwned(icon)) return true
        if (icon !in premiumGlobeIcons) return false
        return purchase(prices.icon, store.copy(icons = store.icons + icon))
    }

    @MainThread
    @Synchronized
    fun purchaseIconPack(): Boolean {
        if (ownsIconPack) return true
        return purchase(prices.pack, store.copy(iconPackOwned = true))
    }

    private fun purchase(price: Int, ownership: Store): Boolean {
        if (pointBalance < price) return false

        val previous = store
        val purchased = ownership.copy(spentPoints = previous.spentPoints + price)
        if (!editStore(purchased).commit()) {
            editStore(previous).apply()
            return false
        }

        store = purchased
        refreshWidgets()
        return true
    }

    private fun editStore(store: Store) = preferences.edit()
        .putInt(SCORE_SPENT_POINTS_KEY, store.spentPoints)
        .putStringSet("store_accents", store.accents.mapTo(mutableSetOf()) { it.name })
        .putStringSet("store_frames_v14", store.frames.mapTo(mutableSetOf()) { it.name })
        .putStringSet(STORE_ICONS_KEY, store.icons.mapTo(mutableSetOf()) { it.name })
        .putBoolean("store_icon_pack", store.iconPackOwned)

    fun setAnimationSpeed(percent: Int) {
        val speed = percent.coerceIn(0, 200)
        if (animationSpeedValue == speed) return

        animationSpeedValue = speed
        preferences.edit().putInt(ANIMATION_SPEED_KEY, speed).apply()
    }

    fun setGlassTransparency(transparency: Float) {
        if (!transparency.isFinite()) return
        glassTransparencyValue = transparency.coerceIn(0f, 1f)
    }

    fun saveGlassTransparency() = preferences.edit().putFloat("glass_transparency", glassTransparencyValue).apply()

    fun setShowCountryFlags(enabled: Boolean) {
        countryFlagsEnabled = enabled
        preferences.edit().putBoolean("country_flags", enabled).apply()
    }

    fun setAutoAddPlaces(enabled: Boolean) {
        automaticAddingEnabled = enabled
        preferences.edit().putBoolean("auto_add_places", enabled).apply()
    }

    @MainThread
    internal fun setAutoTrackingActive(active: Boolean) {
        autoTrackingActive = active
    }

    fun setShowDistances(enabled: Boolean) {
        if (distancesEnabled == enabled) return

        distancesEnabled = enabled
        preferences.edit().putBoolean("show_distances", enabled).apply()
        if (!enabled) clearDistanceOrigin()
    }

    fun refreshMapLocation() {
        if (mapLocationLoading) return

        mapLocationLoading = true
        mapLocationJob = scope.launch {
            try {
                val fix = repository.currentLocation(maxCachedAgeMillis = 25_000)
                ensureActive()
                mapLocation = Location(fix)
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                mapLocation = null
            } finally {
                if (isActive) mapLocationLoading = false
            }
        }
    }

    fun clearMapLocation() {
        mapLocationJob?.cancel()
        mapLocationJob = null
        mapLocation = null
        mapLocationLoading = false
    }

    fun refreshDistanceOrigin() {
        if (!showDistances || distanceLoading) return

        distanceError = null
        distanceLoading = true
        distanceJob = scope.launch {
            try {
                val location = repository.currentLocation()
                ensureActive()
                onDistanceOrigin(location)
                if (distanceOrigin == null) distanceError = distanceFailure
            } catch (error: CancellationException) {
                throw error
            } catch (error: LocationUnavailableException) {
                ensureActive()
                distanceError = if (error.locationDisabled) {
                    language.text(
                        "Włącz lokalizację telefonu, aby wyświetlać odległości.",
                        "Turn on your phone’s location to see distances.",
                        "Aktiviere den Standort deines Geräts, um Entfernungen zu sehen.",
                        "Activa la ubicación del teléfono para ver las distancias.",
                    )
                } else {
                    distanceFailure
                }
            } catch (_: SecurityException) {
                ensureActive()
                distanceError = language.text(
                    "Zezwól na dostęp do lokalizacji, aby wyświetlać odległości.",
                    "Allow location access to see distances.",
                    "Erlaube den Standortzugriff, um Entfernungen zu sehen.",
                    "Permite el acceso a la ubicación para ver las distancias.",
                )
            } catch (_: Exception) {
                ensureActive()
                distanceError = distanceFailure
            } finally {
                if (isActive) distanceLoading = false
            }
        }
    }

    fun clearDistanceOrigin() {
        distanceJob?.cancel()
        distanceJob = null
        distanceExpiryJob?.cancel()
        distanceExpiryJob = null
        distanceOrigin = null
        distanceLoading = false
        distanceError = null
    }

    @MainThread
    fun onDistanceOrigin(location: Location) {
        if (!showDistances || location.latitude !in -90.0..90.0 || location.longitude !in -180.0..180.0) {
            return
        }

        val measuredAt = location.elapsedRealtimeNanos
        val age = SystemClock.elapsedRealtimeNanos() - measuredAt
        if (age !in 0L until DISTANCE_MAX_AGE_NANOS || measuredAt <= (distanceOrigin?.measuredAt ?: 0L)) {
            return
        }

        val origin = DistanceOrigin(location.latitude, location.longitude, measuredAt)
        distanceOrigin = origin
        distanceError = null
        distanceExpiryJob?.cancel()
        distanceExpiryJob = scope.launch {
            delay(TimeUnit.NANOSECONDS.toMillis(DISTANCE_MAX_AGE_NANOS - age) + 1)
            if (distanceOrigin == origin) distanceOrigin = null
        }
    }

    fun distanceTo(place: Place): Float? {
        if (!showDistances) return null
        val origin = distanceOrigin ?: return null
        val age = SystemClock.elapsedRealtimeNanos() - origin.measuredAt
        if (age !in 0L until DISTANCE_MAX_AGE_NANOS) return null

        val meters = FloatArray(1)
        Location.distanceBetween(origin.latitude, origin.longitude, place.latitude, place.longitude, meters)
        return meters[0].takeIf { it.isFinite() }
    }

    fun isSaved(place: Place): Boolean = unlockedPlaces.any { it.sameCity(place) }

    fun isCurrentDevicePlace(place: Place): Boolean = devicePlace?.sameCity(place) == true

    fun toggleSaved(place: Place) {
        if (isSaved(place)) removeUnlocked(place) else addUnlocked(place, manuallyAdded = true)
    }

    fun addSaved(place: Place) = addUnlocked(place, manuallyAdded = true)

    /** Bulk restores use the same GPS/alias checks as a single addition without scanning every pair. */
    private inner class RestoreIndex(seed: List<Place>) {
        val records = mutableListOf<Place>()
        private val index = hashMapOf<String, MutableList<Place>>()
        private val unknown = mutableListOf<Place>()

        init { seed.forEach(::add) }

        private fun keys(p: Place) = buildSet {
            add("id:" + p.id)
            val locality = p.localityId.ifBlank { p.id.takeIf { it.toLongOrNull() != null }.orEmpty() }
            if (locality.isNotBlank()) add("town:" + locality)
            add("geo:" + p.latitude + ":" + p.longitude)
            add("name:" + normalizeCity(p.name))
            p.localityAliases.forEach { add("name:" + normalizeCity(it)) }
        }

        fun add(p: Place) {
            records.add(p)
            if (p.name == DEVICE_FALLBACK_NAME) unknown.add(p)
            keys(p).forEach { index.getOrPut(it) { mutableListOf() }.add(p) }
        }

        fun find(p: Place): Place? {
            if (p.name == DEVICE_FALLBACK_NAME) return records.firstOrNull { it.sameCity(p) }
            keys(p).forEach { key -> index[key]?.firstOrNull { it.sameCity(p) }?.let { return it } }
            return unknown.firstOrNull { it.sameCity(p) }
        }
    }

    internal fun mergeImported(places: List<Place>, wishes: List<Place>): List<String> {
        val merged = RestoreIndex(unlockedPlaces)
        val ids = places.map { imported ->
            val saved = merged.find(imported) ?: imported.copy(manuallyAdded = true).also(merged::add)
            saved.id
        }
        val exclusions = if (excludedPlaces.isEmpty()) excludedPlaces else {
            val imported = RestoreIndex(places)
            excludedPlaces.filter { imported.find(it) == null }
        }
        val planned = RestoreIndex(wishlist)
        wishes.forEach { p -> if (planned.find(p) == null) planned.add(p) }
        writePlaceCollections(merged.records,exclusions)
        setWishes(planned.records)
        return ids
    }

    fun removeSaved(place: Place) = removeUnlocked(place)

    fun savedPhotoPlace(place: Place): Place? = unlockedPlaces.firstOrNull { it.id == place.id }
        ?: unlockedPlaces.firstOrNull { it.sameCity(place) }

    fun photosFor(place: Place): List<PlacePhoto> = savedPhotoPlace(place)?.let {
        placePhotos.photosFor(photoPlaceIds(it.id))
    }.orEmpty()

    suspend fun loadPlacePhotos(place: Place) {
        val saved = savedPhotoPlace(place) ?: return
        placePhotos.load(photoPlaceIds(saved.id))
    }

    suspend fun addPlacePhotos(place: Place, uris: List<Uri>): PhotoImportResult {
        val saved = savedPhotoPlace(place) ?: return PhotoImportResult(0, uris.size)
        return placePhotos.add(saved.id, photoPlaceIds(saved.id), uris)
    }

    suspend fun removePlacePhoto(place: Place, photo: PlacePhoto): Boolean {
        val saved = savedPhotoPlace(place) ?: return false
        return placePhotos.remove(photoPlaceIds(saved.id), photo.id)
    }

    internal fun photoPlaceIds(placeId: String): Set<String> = placePhotoAliases[placeId].orEmpty() + placeId

    private fun addUnlocked(place: Place, creditVisit: Boolean = false, manuallyAdded: Boolean = false,
                            at: Long = System.currentTimeMillis(), day: Int = localDay(at)) {
        val candidate = place.copy(manuallyAdded = manuallyAdded || place.manuallyAdded)
        val matchingIndices = unlockedPlaces.indices.filter { unlockedPlaces[it].sameCity(candidate) }
        val existingIndex = matchingIndices.firstOrNull()
        val archivedMatches = excludedPlaces.filter { it.sameCity(candidate) }
        val discovered = if (existingIndex == null) {
            val snapshot = candidate.asSnapshot()
            archivedMatches.firstOrNull()?.let { snapshot.copy(id = it.id) } ?: snapshot
        } else {
            matchingIndices.drop(1).fold(unlockedPlaces[existingIndex].withDetailsFrom(candidate)) { merged, index ->
                merged.withDetailsFrom(unlockedPlaces[index])
            }
        }
        val places = if (existingIndex == null) {
            listOf(discovered) + unlockedPlaces
        } else {
            val matches = matchingIndices.toSet()
            unlockedPlaces.mapIndexedNotNull { index, place ->
                when {
                    index == existingIndex -> discovered
                    index in matches -> null
                    else -> place
                }
            }
        }
        val discoveries = if (creditVisit) historyWithVisit(candidate) else discoveryHistory
        val previousVisits = journal.visits
        val previousDiscoveries = discoveryHistory
        if (creditVisit && candidate.name != DEVICE_FALLBACK_NAME) {
            discoveries.firstOrNull { it.sameCity(candidate) }?.let { journal.record(it.id, at, day) }
            if (wished(candidate)) setWishes(wishlist.filterNot { it.sameCity(candidate) })
        }
        val mergedIds = matchingIndices.map { unlockedPlaces[it].id } + archivedMatches.map { it.id }
        writePlaceCollections(
            places,
            excludedPlaces - archivedMatches.toSet(),
            discoveries,
            photoAliases = mergePhotoAliases(discovered.id, mergedIds),
        )
        if (journal.visits !== previousVisits && previousDiscoveries === discoveries) refreshWidgets()
    }

    private fun historyWithVisit(place: Place): List<Place> {
        if (place.name == DEVICE_FALLBACK_NAME) return discoveryHistory
        val index = discoveryHistory.indexOfFirst { it.sameCity(place) }
        if (index == -1) return discoveryHistory + place.asSnapshot()

        val existing = discoveryHistory[index]
        val enriched = existing.withDetailsFrom(place)
        if (enriched == existing) return discoveryHistory
        return discoveryHistory.toMutableList().apply { this[index] = enriched }
    }

    fun removeUnlocked(place: Place) {
        val (removed, keptPlaces) = unlockedPlaces.partition { it.sameCity(place) }
        val archived = removed.firstOrNull() ?: return

        if (isCurrentDevicePlace(place)) unlockAfterLocation = false
        val previousExclusions = excludedPlaces.filter { it.sameCity(place) }
        val exclusions = excludedPlaces - previousExclusions.toSet() + archived
        val mergedIds = removed.map { it.id } + previousExclusions.map { it.id }
        writePlaceCollections(keptPlaces, exclusions, photoAliases = mergePhotoAliases(archived.id, mergedIds))
        if (selectedPlace?.sameCity(place) == true) clearSelection()
    }

    private fun mergePhotoAliases(placeId: String, mergedIds: List<String>): Map<String, Set<String>> {
        val merged = mergedIds.filterNot { it == placeId }.toSet()
        if (merged.isEmpty()) return placePhotoAliases

        val aliases = placePhotoAliases[placeId].orEmpty() + merged + merged.flatMap { placePhotoAliases[it].orEmpty() }
        return placePhotoAliases - merged + (placeId to (aliases - placeId))
    }

    fun selectPlace(place: Place) {
        selectAfterLocation = false
        clearLocationError()
        val liveDevicePlace = devicePlace?.takeIf { place.isDeviceSnapshot && it.sameCity(place) }
        applySelection(liveDevicePlace ?: place)
    }

    fun clearLocationError() {
        locationError = null
    }

    @MainThread
    fun onTrackedPlace(place: Place) {
        writeDevicePlace(place)
        if (autoAddPlaces && place.name != DEVICE_FALLBACK_NAME && !isExcluded(place)) {
            addUnlocked(place, creditVisit = true)
        }

        val selection = selectedPlace
        if (selection?.id == DEVICE_PLACE_ID && !selection.sameCity(place) && isSaved(place)) {
            applySelection(place)
        }
    }

    fun useLocation(select: Boolean = true, unlock: Boolean = false, creditVisit: Boolean = true) {
        selectAfterLocation = selectAfterLocation || select
        unlockAfterLocation = unlockAfterLocation || unlock
        creditAfterLocation = creditAfterLocation || creditVisit
        manualAfterLocation = manualAfterLocation || !creditVisit
        if (locationLoading) return

        clearLocationError()
        locationLoading = true
        scope.launch {
            val requestLanguage = language
            try {
                val location = repository.currentLocation(forLocality = true)
                ensureActive()
                onDistanceOrigin(location)
                val place = repository.resolvePlace(location)
                ensureActive()
                if (place.name == DEVICE_FALLBACK_NAME) {
                    if (saveOffline(location, creditAfterLocation, true)) {
                        locationError = language.text("Pozycja zapisana. Ustalimy nazwę po odzyskaniu połączenia.",
                            "Location saved. We’ll retry when online.", "Standort gespeichert. Wir versuchen es später erneut.",
                            "Ubicación guardada. Lo intentaremos al recuperar la conexión.")
                        return@launch
                    }
                    if (devicePlace == null) writeDevicePlace(place)
                    locationError = if (!location.hasAccuracy() || location.accuracy > LOCALITY_ACCURACY_METERS) language.text(
                        "Nie udało się ustalić miejscowości. Włącz dokładną lokalizację i spróbuj ponownie.",
                        "Could not identify the place. Turn on precise location and try again.",
                        "Der Ort konnte nicht ermittelt werden. Aktiviere den genauen Standort und versuche es erneut.",
                        "No se pudo identificar la localidad. Activa la ubicación precisa e inténtalo de nuevo.",
                    ) else language.text(
                        "Nie udało się ustalić nazwy miejscowości. Sprawdź połączenie i spróbuj ponownie.",
                        "Could not find the name of this place. Check your connection and try again.",
                        "Der Ortsname konnte nicht ermittelt werden. Prüfe deine Verbindung und versuche es erneut.",
                        "No se pudo identificar el nombre de esta localidad. Comprueba tu conexión e inténtalo de nuevo.",
                    )
                    if (selectAfterLocation) applySelection(place)
                    return@launch
                }
                writeDevicePlace(place)
                if (unlockAfterLocation || !isExcluded(place)) {
                    addUnlocked(place, creditVisit = creditAfterLocation, manuallyAdded = manualAfterLocation)
                }
                if ((selectAfterLocation || selectedPlace?.id == DEVICE_PLACE_ID) && isSaved(place)) {
                    applySelection(place)
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: LocationUnavailableException) {
                ensureActive()
                locationError = error.message.takeIf { language == requestLanguage } ?: locationFailure
            } catch (_: SecurityException) {
                ensureActive()
                locationError = language.text(
                    "Zezwól na dostęp do lokalizacji w ustawieniach telefonu.",
                    "Allow location access in your phone’s settings.",
                    "Erlaube den Standortzugriff in den Einstellungen deines Geräts.",
                    "Permite el acceso a la ubicación en los ajustes del teléfono.",
                )
            } catch (_: Exception) {
                ensureActive()
                locationError = locationFailure
            } finally {
                if (isActive) {
                    selectAfterLocation = false
                    unlockAfterLocation = false
                    creditAfterLocation = false
                    manualAfterLocation = false
                    locationLoading = false
                    if (locationError != null && forecast == null && !weatherLoading) {
                        refreshWeather()
                    }
                }
            }
        }
    }

    fun refreshWeather() {
        val place = selectedPlace ?: return
        weatherJob?.cancel()
        weatherLoading = true
        weatherError = null
        weatherJob = scope.launch {
            val requestLanguage = language
            try {
                val result = repository.forecast(place)
                ensureActive()
                forecast = result.copy(place = selectedPlace ?: place)
            } catch (error: CancellationException) {
                throw error
            } catch (error: WeatherException) {
                ensureActive()
                weatherError = error.message.takeIf { language == requestLanguage } ?: weatherFailure
            } catch (_: Exception) {
                ensureActive()
                weatherError = weatherFailure
            } finally {
                if (isActive) weatherLoading = false
            }
        }
    }

    fun updateQuery(value: String) {
        if (query == value) return

        query = value
        searchForQuery()
    }

    private fun searchForQuery() {
        searchJob?.cancel()
        searchResults = emptyList()
        searchError = null
        val term = query.trim()
        searchLoading = term.length >= 2
        if (!searchLoading) return

        searchJob = scope.launch {
            try {
                delay(350)
                val results = repository.searchPlaces(term)
                ensureActive()
                searchResults = results
            } catch (error: CancellationException) {
                throw error
            } catch (error: WeatherException) {
                ensureActive()
                searchError = error.message ?: searchFailure
            } catch (_: Exception) {
                ensureActive()
                searchError = searchFailure
            } finally {
                if (isActive) searchLoading = false
            }
        }
    }

    fun enrichCountryMetadata() {
        if (countryMetadataJob?.isActive == true) return

        val candidates = (listOfNotNull(devicePlace, selectedPlace) + unlockedPlaces)
            .distinct()
            .filter { it.countryCode.isBlank() || it.countryName.isBlank() }
        if (candidates.isEmpty()) return

        countryMetadataJob = scope.launch {
            for (place in candidates) {
                val enriched = try {
                    repository.enrichPlaceCountry(place)
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Exception) {
                    continue
                }
                ensureActive()
                if (enriched == place) continue

                if (devicePlace == place) writeDevicePlace(enriched)
                if (selectedPlace == place) {
                    writeSelectedPlace(enriched)
                    forecast = forecast?.copy(place = enriched)
                }
                writePlaceCollections(unlockedPlaces.map { if (it == place) enriched else it })
            }
        }
    }

    private fun applySelection(place: Place) {
        if (selectedPlace != place) forecast = null
        writeSelectedPlace(place)
        refreshWeather()
    }

    private fun clearSelection() {
        weatherJob?.cancel()
        selectedPlace = null
        forecast = null
        weatherLoading = false
        weatherError = null
        preferences.edit().remove(SELECTED_PLACE_KEY).apply()
    }

    private fun writeDevicePlace(place: Place) {
        if (devicePlace == place && preferences.contains(DEVICE_PLACE_KEY)) return

        devicePlace = place
        preferences.edit().putString(DEVICE_PLACE_KEY, place.toJson().toString()).apply()
    }

    private fun writeSelectedPlace(place: Place) {
        selectedPlace = place
        preferences.edit().putString(SELECTED_PLACE_KEY, place.toJson().toString()).apply()
    }

    private fun writePlaceCollections(
        places: List<Place>,
        exclusions: List<Place> = excludedPlaces,
        discoveries: List<Place> = discoveryHistory,
        photoAliases: Map<String, Set<String>> = placePhotoAliases,
    ) {
        if (unlockedPlaces == places && excludedPlaces == exclusions && discoveryHistory == discoveries &&
            placePhotoAliases == photoAliases
        ) return

        val editor = preferences.edit()
            .putString(UNLOCKED_PLACES_KEY, places.toJsonArray())
            .putString(EXCLUDED_PLACES_KEY, exclusions.toJsonArray())
        if (discoveryHistory != discoveries) {
            editor.putString(SCORE_DISCOVERIES_KEY, discoveries.toJsonArray())
        }
        if (placePhotoAliases != photoAliases) {
            val stored = JSONObject()
            photoAliases.forEach { (id, aliases) -> stored.put(id, JSONArray(aliases)) }
            editor.putString(PHOTO_ALIASES_KEY, stored.toString())
        }
        editor.apply()
        unlockedPlaces = places
        excludedPlaces = exclusions
        discoveryHistory = discoveries
        placePhotoAliases = photoAliases
        refreshWidgets()
    }

    private fun readPlacePhotoAliases(): Map<String, Set<String>> {
        val encoded = preferences.all[PHOTO_ALIASES_KEY] as? String ?: return emptyMap()
        return try {
            val records = JSONObject(encoded)
            records.keys().asSequence().mapNotNull { id ->
                val values = records.optJSONArray(id) ?: return@mapNotNull null
                id to (0 until values.length()).mapNotNull { index ->
                    values.optString(index).takeIf { it.isNotBlank() && it != id }
                }.toSet()
            }.toMap()
        } catch (_: JSONException) {
            emptyMap()
        }
    }

    private fun readPlace(key: String): Place? {
        val json = preferences.all[key] as? String ?: return null
        return try {
            JSONObject(json).toPlace()
        } catch (_: JSONException) {
            null
        }
    }

    private fun readAccent(): AppAccent {
        val storedName = preferences.all["accent"] as? String
        return AppAccent.entries.firstOrNull { it.name == storedName && isAccentOwned(it) }
            ?: AppAccent.Lavender.takeIf(::isAccentOwned) ?: AppAccent.Purple
    }

    private fun readIcon(): GlobeIcon {
        val storedName = preferences.all["app_icon"] as? String
        val previousDefault = migrateIconOwnership && GlobeIcon.Default in store.icons
        return GlobeIcon.entries.firstOrNull { it.name == storedName && isIconOwned(it) }
            ?: if (previousDefault) GlobeIcon.Default else GlobeIcon.Og
    }

    private fun readStore(): Store {
        val stored = preferences.all
        val accents = stored["store_accents"] as? Set<*> ?: emptySet<String>()
        val icons = stored[STORE_ICONS_KEY] as? Set<*> ?: emptySet<String>()
        val ownedIcons = premiumGlobeIcons.filterTo(mutableSetOf()) { it.name in icons }
        if (migrateIconOwnership && stored.isNotEmpty()) {
            ownedIcons.add(GlobeIcon.Default)
        }
        val ownedAccents = premiumAppAccents.filterTo(mutableSetOf()) { it.name in accents }
        if (migrateAccentOwnership && ("discovery_history" in stored || "accent" in stored)) {
            val previousAccent = AppAccent.entries.firstOrNull {
                it.name == stored["accent"] && (it !in premiumAppAccents || it in newPremiumAppAccents || it in ownedAccents)
            } ?: AppAccent.Lavender
            if (previousAccent in newPremiumAppAccents) ownedAccents.add(previousAccent)
        }
        return Store(
            spentPoints = (stored[SCORE_SPENT_POINTS_KEY] as? Int ?: 0).coerceAtLeast(0),
            accents = ownedAccents,
            icons = ownedIcons,
            iconPackOwned = stored["store_icon_pack"] == true,
            frames = Frame.entries.filter { it.name in (stored["store_frames_v14"] as? Set<*> ?: emptySet<String>()) }.toSet(),
        )
    }

    private fun readLanguage(): AppLanguage {
        val storedCode = preferences.all["language"] as? String
        return AppLanguage.entries.firstOrNull { it.code == storedCode } ?: AppLanguage.Polish
    }

    private fun readTheme(): AppThemeMode {
        val stored = preferences.all
        return AppThemeMode.entries.firstOrNull { it.name == stored["app_theme"] }
            ?: if (stored["amoled"] == true) AppThemeMode.Amoled else AppThemeMode.System
    }

    private fun readGlassTransparency(): Float {
        val storedValue = preferences.all["glass_transparency"] as? Float
        return storedValue?.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: DEFAULT_GLASS_TRANSPARENCY
    }

    private fun readPlaces(key: String): List<Place>? {
        val json = preferences.all[key] as? String ?: return null
        return try {
            val storedPlaces = JSONArray(json)
            (0 until storedPlaces.length()).mapNotNull { index ->
                storedPlaces.optJSONObject(index)?.toPlace()
            }
        } catch (_: JSONException) {
            null
        }
    }

    private fun isExcluded(place: Place): Boolean = excludedPlaces.any { it.sameCity(place) }

    internal fun JSONObject.toPlace(): Place? {
        val id = optString("id")
        val name = optString("name")
        val latitude = optDouble("latitude")
        val longitude = optDouble("longitude")
        if (id.isBlank() || name.isBlank() || latitude !in -90.0..90.0 || longitude !in -180.0..180.0) {
            return null
        }
        return Place(
            id = id,
            name = name,
            latitude = latitude,
            longitude = longitude,
            region = optString("region"),
            countryName = optString("countryName"),
            countryCode = optString("countryCode"),
            localityId = optString("localityId", id.takeIf { it.toLongOrNull() != null }.orEmpty()),
            subdivisionCode = optString("subdivisionCode"),
            manuallyAdded = optBoolean("manuallyAdded", id.toLongOrNull() != null),
            localityAliases = optJSONArray("localityAliases")?.let { aliases ->
                (0 until aliases.length()).mapNotNull { index -> aliases.optString(index).takeIf(String::isNotBlank) }
            }.orEmpty(),
        )
    }

    internal fun Place.toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("name", name)
        .put("latitude", latitude)
        .put("longitude", longitude)
        .put("region", region)
        .put("countryName", countryName)
        .put("countryCode", countryCode)
        .put("localityId", localityId)
        .put("subdivisionCode", subdivisionCode)
        .put("manuallyAdded", manuallyAdded)
        .put("localityAliases", JSONArray(localityAliases))

    internal fun List<Place>.toJsonArray(): String = JSONArray().also { entries ->
        forEach { entries.put(it.toJson()) }
    }.toString()

    private val Place.isDeviceSnapshot: Boolean get() = id.startsWith("$DEVICE_PLACE_ID:")

    private fun Place.asSnapshot(): Place = if (id == DEVICE_PLACE_ID) {
        copy(id = "$DEVICE_PLACE_ID:${localityId.ifBlank { "$latitude:$longitude" }}")
    } else {
        this
    }

    private fun Place.withDetailsFrom(place: Place): Place {
        val isCanonicalGpsUpdate = (isDeviceSnapshot || id == DEVICE_PLACE_ID) &&
            place.localityId.isNotBlank() && localityId.isBlank()
        val hasBetterName = (name == DEVICE_FALLBACK_NAME && place.name != DEVICE_FALLBACK_NAME) || isCanonicalGpsUpdate
        return copy(
            name = if (hasBetterName) place.name else name,
            region = if (hasBetterName) place.region.ifBlank { region } else region.ifBlank { place.region },
            countryName = countryName.ifBlank { place.countryName },
            countryCode = countryCode.ifBlank { place.countryCode },
            localityId = localityId.ifBlank { place.localityId },
            subdivisionCode = subdivisionCode.ifBlank { place.subdivisionCode },
            manuallyAdded = manuallyAdded || place.manuallyAdded,
            localityAliases = (localityAliases + place.localityAliases).distinct(),
        )
    }

    internal fun Place.sameCity(place: Place): Boolean {
        if (id == place.id && id != DEVICE_PLACE_ID) return true
        if (countryCode.isNotBlank() && place.countryCode.isNotBlank() && countryCode != place.countryCode) {
            return false
        }
        val firstIdentity = localityId.ifBlank { id.takeIf { it.toLongOrNull() != null }.orEmpty() }
        val secondIdentity = place.localityId.ifBlank { place.id.takeIf { it.toLongOrNull() != null }.orEmpty() }
        val involvesDevice = id == DEVICE_PLACE_ID || place.id == DEVICE_PLACE_ID ||
            isDeviceSnapshot || place.isDeviceSnapshot
        val bothIdentified = firstIdentity.isNotBlank() && secondIdentity.isNotBlank()
        if (bothIdentified && firstIdentity == secondIdentity) return true
        if (bothIdentified && !involvesDevice) return false
        if (subdivisionCode.isNotBlank() && place.subdivisionCode.isNotBlank() && subdivisionCode != place.subdivisionCode) {
            return false
        }
        if (!bothIdentified && involvesDevice && latitude == place.latitude && longitude == place.longitude) return true

        val missingCity = name == DEVICE_FALLBACK_NAME || place.name == DEVICE_FALLBACK_NAME
        val firstName = normalizeCity(name)
        val secondName = normalizeCity(place.name)
        val sameName = firstName == secondName
        val aliasMatch = involvesDevice && (localityAliases.any { normalizeCity(it) == secondName } ||
            place.localityAliases.any { normalizeCity(it) == firstName })
        if (bothIdentified && !sameName) return false
        if (!missingCity && !sameName && !aliasMatch) return false

        val distance = FloatArray(1)
        Location.distanceBetween(latitude, longitude, place.latitude, place.longitude, distance)
        val maxDistance = when {
            missingCity -> 200f
            bothIdentified -> 500f
            aliasMatch && !sameName -> 1_000f
            else -> 4_000f
        }
        return distance[0] <= maxDistance
    }

    private fun normalizeCity(name: String): String = Normalizer.normalize(name.trim(), Normalizer.Form.NFD)
        .replace(DIACRITICS, "")
        .lowercase(Locale.ROOT)
        .replace('ł', 'l')

    private val distanceFailure: String get() = language.text(
        "Nie udało się ustalić położenia telefonu.",
        "Couldn’t determine your phone’s location.",
        "Der Standort deines Geräts konnte nicht ermittelt werden.",
        "No se pudo determinar la ubicación de tu teléfono.",
    )

    private val locationFailure: String get() = language.text(
        "Nie udało się ustalić lokalizacji. Spróbuj ponownie.",
        "Couldn’t determine your location. Try again.",
        "Dein Standort konnte nicht ermittelt werden. Versuche es erneut.",
        "No se pudo determinar tu ubicación. Inténtalo de nuevo.",
    )

    private val weatherFailure: String get() = language.text(
        "Nie udało się pobrać pogody. Sprawdź połączenie i spróbuj ponownie.",
        "Couldn’t load the weather. Check your connection and try again.",
        "Das Wetter konnte nicht geladen werden. Prüfe deine Verbindung und versuche es erneut.",
        "No se pudo cargar el tiempo. Comprueba tu conexión e inténtalo de nuevo.",
    )

    private val searchFailure: String get() = language.text(
        "Nie udało się wyszukać miejscowości. Spróbuj ponownie.",
        "Couldn’t search for towns. Try again.",
        "Die Ortssuche ist fehlgeschlagen. Versuche es erneut.",
        "No se pudieron buscar localidades. Inténtalo de nuevo.",
    )

    private data class DistanceOrigin(val latitude: Double, val longitude: Double, val measuredAt: Long)

    private data class Store(
        val spentPoints: Int,
        val accents: Set<AppAccent>,
        val icons: Set<GlobeIcon>,
        val iconPackOwned: Boolean,
        val frames: Set<Frame>,
    )

    companion object {
        private const val PHOTO_ALIASES_KEY = "place_photo_aliases_v1"
        private const val STORE_ICONS_KEY = "store_icons"
        // The 1.2 reset starts a new generation without copying places or points from earlier versions.
        private const val UNLOCKED_PLACES_KEY = "unlocked_places_v12"
        private const val EXCLUDED_PLACES_KEY = "excluded_places_v12"
        private const val SELECTED_PLACE_KEY = "selected_place_v12"
        private const val DEVICE_PLACE_KEY = "device_place_v12"
        private const val SCORE_DISCOVERIES_KEY = "discovery_history_v12"
        private const val SCORE_SPENT_POINTS_KEY = "store_spent_points_v12"
        private const val ANIMATION_SPEED_KEY = "animation_speed"
        private const val DEFAULT_ANIMATION_SPEED = 100
        private const val DISCOVERIES_PER_POINT = 3
        private val DIACRITICS = Regex("\\p{M}+")
        private val DISTANCE_MAX_AGE_NANOS = TimeUnit.MINUTES.toNanos(5)

        @Volatile
        private var instance: AppState? = null

        fun get(context: Context): AppState = instance ?: synchronized(this) {
            instance ?: AppState(
                context.applicationContext,
                CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
            ).also { instance = it }
        }
    }
}
