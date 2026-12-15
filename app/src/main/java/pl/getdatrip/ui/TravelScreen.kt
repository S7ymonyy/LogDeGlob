package pl.getdatrip.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import pl.getdatrip.*
import pl.getdatrip.data.Place
import pl.getdatrip.ui.theme.*
import java.util.Locale

@Composable internal fun word(pl: String, en: String): String {
    val language = LocalAppLanguage.current
    return if (language == AppLanguage.Polish) pl else if (language == AppLanguage.English) en
        else AppTranslations.translate(language.code,en)
}

@Composable internal fun Panel(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().tripSurface(RoundedCornerShape(24.dp)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
}

@Composable internal fun Muted(value: String) {
    Text(value,color=GetDaTripDesign.colors.mutedText,style=MaterialTheme.typography.bodyMedium)
}

@Composable internal fun PageTitle(value: String, onBack: () -> Unit, action: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(8.dp),verticalAlignment=Alignment.CenterVertically) {
        IconButton(onClick=onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack,word("Wstecz","Back")) }
        Text(value,Modifier.weight(1f),style=MaterialTheme.typography.headlineSmall,fontWeight=FontWeight.Bold,maxLines=2,overflow=TextOverflow.Ellipsis)
        action()
    }
}

@Composable internal fun PassportEntry(state: AppState, open: () -> Unit) {
    val colors = GetDaTripDesign.colors
    val day = localDay()
    val stats = remember(state.verified,state.journal.visits,day) { TravelStats(state.verified,state.journal.visits,day) }
    Row(Modifier.fillMaxWidth().softPress().clip(RoundedCornerShape(23.dp))
        .background(Brush.linearGradient(listOf(colors.accent.copy(.18f),colors.mint.copy(.10f))))
        .clickable(onClick=open).padding(14.dp), verticalAlignment=Alignment.CenterVertically,
        horizontalArrangement=Arrangement.spacedBy(13.dp)) {
        Box(Modifier.size(46.dp).rotate(-9f).border(1.6.dp,colors.accent,RoundedCornerShape(12.dp)),contentAlignment=Alignment.Center) {
            Icon(Icons.Rounded.Public,null,tint=colors.accent)
        }
        Column(Modifier.weight(1f)) {
            Text(word("Mój paszport","My passport"),fontWeight=FontWeight.Bold,style=MaterialTheme.typography.titleMedium)
            Text(word("Poziom","Level") + " ${stats.level}   ·   ${stats.xp} XP   ·   ${stats.countries.size}/195",
                color=colors.mutedText,style=MaterialTheme.typography.bodySmall)
            if (state.journal.pending.isNotEmpty()) Text("Offline · ${state.journal.pending.size}",color=colors.accent)
        }
        Icon(Icons.Rounded.ChevronRight,null,tint=colors.accent)
    }
}

internal fun dateLabel(day: Int) = "%02d.%02d.%04d".format(Locale.ROOT,day%100, day/100%100, day/10000)

@Composable internal fun TravelScreen(state: AppState, page: Int, change: (Int) -> Unit, back: () -> Unit,
                                     place: (Place)->Unit, gallery: (Place)->Unit, shop: ()->Unit) {
    val colors = GetDaTripDesign.colors
    var today by remember { mutableIntStateOf(localDay()) }
    LaunchedEffect(Unit) { while(true) { delay(60000); today = localDay() } }
    val stats = remember(state.verified,state.journal.visits,today) { TravelStats(state.verified,state.journal.visits,today) }
    val route = remember(stats) { stats.route() }
    val memories = remember(route, today) { route.oneYearAgo(today) }
    var replay by rememberSaveable { mutableStateOf(false) }
    if (replay && route.isNotEmpty()) {
        ReplayScreen(state, route) { replay = false }
        return
    }
    val tabs = listOf(word("Stemple","Stamps"),word("Historia","Timeline"),word("Chcę odwiedzić","Wishlist"),
        word("Wyzwania","Challenges"))
    val tabState=rememberLazyListState(initialFirstVisibleItemIndex=if(page in tabs.indices) page else 0)
    LaunchedEffect(page) {
        if (page in tabs.indices && tabState.layoutInfo.visibleItemsInfo.none { it.index==page && it.offset>=0 && it.offset+it.size<=tabState.layoutInfo.viewportEndOffset })
            tabState.scrollToItem(page)
    }
    var stamp by rememberSaveable { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxSize()) {
        PageTitle(word("Mój paszport","My passport"),back) {
            FilterChip(selected=page==4,onClick={change(4)},label={Text("Wrapped")},
                leadingIcon={Icon(Icons.Rounded.AutoAwesome,null,Modifier.size(18.dp))})
        }
        LazyRow(state=tabState,horizontalArrangement=Arrangement.spacedBy(6.dp),contentPadding=PaddingValues(horizontal=8.dp)) {
            itemsIndexed(tabs) { index, text ->
                FilterChip(selected=page==index,onClick={change(index)}, label={Text(text)})
            }
        }
        key(page) {
            LazyColumn(Modifier.fillMaxWidth().weight(1f).opening(), contentPadding=PaddingValues(16.dp,8.dp,16.dp,48.dp),
                verticalArrangement=Arrangement.spacedBy(12.dp)) {
                if (state.journal.pending.isNotEmpty() && page == 0) item { OfflineQueue(state) }
                if (page == 0 || page == 1) {
                    if (memories.isNotEmpty()) item {
                        Memories(state, memories) { p -> if (state.isSaved(p)) gallery(p) else stamp = p.id }
                    }
                    if (route.isNotEmpty() || page == 1) item {
                        FilledTonalButton({ replay = true }, Modifier.fillMaxWidth(), enabled = route.isNotEmpty()) {
                            Icon(Icons.Rounded.SlowMotionVideo, null)
                            Spacer(Modifier.width(8.dp))
                            Text(word("Odtwórz podróż", "Replay trip"))
                        }
                        if (route.isEmpty() && stats.places.isNotEmpty()) {
                            Muted(word("Potrzebujesz wizyty z datą.", "Record a dated visit first."))
                        }
                    }
                }
                when (page) {
                    0 -> {
                        item { PassportCover(stats) }
                        if (stats.places.isEmpty()) item { EmptyStamps() }
                        items(stats.stamped.chunked(2)) { row ->
                            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                                row.forEach { p ->
                                    val first = stats.dates[p.id]?.minByOrNull { it.at }
                                    Box(Modifier.weight(1f)) { StampCard(p,first?.day,state.showCountryFlags) { stamp=p.id } }
                                }
                                if (row.size==1) Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                    1 -> {
                        if (stats.places.isEmpty()) item { EmptyStamps() }
                        val sorted = stats.visits.sortedByDescending { it.at }.groupBy { it.day }
                        sorted.forEach { (day, rows) ->
                            item { Text(dateLabel(day),color=colors.accent,fontWeight=FontWeight.Bold) }
                            items(rows) { visit ->
                                stats.index[visit.placeId]?.let { p -> TimelineRow(p) { stamp=p.id } }
                            }
                        }
                        val old = stats.places.filterNot { it.id in stats.dates }
                        if (old.isNotEmpty()) {
                            item { Muted(word("Bez daty · wcześniejsze wersje","Undated · earlier versions")) }
                            items(old) { p -> TimelineRow(p) { stamp=p.id } }
                        }
                    }
                    2 -> {
                        item {
                            Panel {
                                OutlinedTextField(state.query, state::updateQuery, singleLine=true,
                                    label={ Text(word("Wyszukaj miejscowość","Search places")) }, modifier=Modifier.fillMaxWidth(),
                                    trailingIcon={ if (state.query.isNotEmpty()) IconButton({state.updateQuery("")}) {
                                        Icon(Icons.Rounded.Close,word("Wyczyść","Clear"))
                                    } })
                                if (state.searchLoading) LinearProgressIndicator(Modifier.fillMaxWidth())
                                state.searchError?.let { Muted(it) }
                                if (state.query.trim().length>=2 && !state.searchLoading && state.searchError==null && state.searchResults.isEmpty())
                                    Muted(word("Brak wyników","No results"))
                                state.searchResults.forEach { p ->
                                    Row(verticalAlignment=Alignment.CenterVertically) {
                                        Column(Modifier.weight(1f)) { Text(p.name); Muted(p.region) }
                                        WishButton(state,p)
                                    }
                                }
                            }
                        }
                        if (state.wishlist.isNotEmpty()) item { WeekendPanel(state, place) }
                        item { Muted(word("Zapisane cele","Saved destinations")+"  ·  ${state.wishlist.size}") }
                        if (state.wishlist.isEmpty()) item { Muted(word("Dotknij zakładki przy wyniku wyszukiwania. Wizyta potwierdzona przez GPS usuwa cel z planów.",
                            "Tap a bookmark in search results. A GPS-confirmed visit clears that destination.")) }
                        items(state.wishlist) { p ->
                            Row(Modifier.fillMaxWidth().tripSurface(RoundedCornerShape(22.dp)).padding(12.dp),
                                verticalAlignment=Alignment.CenterVertically) {
                                Column(Modifier.weight(1f).clickable { place(p) }) {
                                    Text(p.name,fontWeight=FontWeight.Bold); Muted(p.displayCountry(state.language))
                                }
                                WishButton(state,p)
                            }
                        }
                    }
                    3 -> {
                        item { SecretRewards(state) }
                        item { Challenges(stats,shop) }
                    }
                    4 -> item { WrappedPanel(state,stats) }
                }
            }
        }
    }
    stamp?.let { stats.index[it] }?.let { p ->
        val visits = stats.dates[p.id].orEmpty().sortedByDescending { it.at }
        TripDialog(onDismissRequest={ stamp=null },title={Text(p.name)},text={
            Column {
                Muted(p.displayCountry(state.language))
                Text(word("Dni z wizytą","Days visited")+" · ${visits.size}")
                visits.forEach { Text(dateLabel(it.day),Modifier.padding(top=6.dp)) }
                if (visits.isEmpty()) Muted(word("Bez daty","Undated"))
            }
        },confirmButton={TextButton({stamp=null;place(p)}) { Text(word("Pogoda","Weather")) }},
            dismissButton={if (state.isSaved(p)) TextButton({stamp=null;gallery(p)}) { Text(word("Zdjęcia","Photos")) }
                else TextButton({ stamp=null }) { Text(word("Zamknij","Close")) }})
    }
}

@Composable private fun EmptyStamps() = Panel {
    Icon(Icons.Rounded.Explore,null,tint=GetDaTripDesign.colors.accent, modifier=Modifier.size(36.dp))
    Text(word("Czas na pierwszy stempel","Time for your first stamp"),fontWeight=FontWeight.Bold)
    Muted(word("Użyj odświeżania na liście lub włącz automatyczne dodawanie. Ręczne wpisy pozostają na liście bez stempla.",
        "Refresh your list or enable automatic tracking. Manual entries stay on the list without a stamp."))
}

@Composable private fun TimelineRow(p: Place, open: () -> Unit) {
    Row(Modifier.fillMaxWidth().tripSurface(RoundedCornerShape(18.dp)).clickable(onClick=open).padding(14.dp),
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
        Icon(Icons.Rounded.LocationOn,null,tint=GetDaTripDesign.colors.accent)
        Column(Modifier.weight(1f)) { Text(p.name,fontWeight=FontWeight.SemiBold); Muted(p.displayCountry(LocalAppLanguage.current)) }
        Icon(Icons.Rounded.ChevronRight,null)
    }
}

@Composable internal fun WishButton(state: AppState,p: Place) {
    val on=state.wished(p)
    IconButton(onClick={state.toggleWish(p)},modifier=Modifier.popOnChange(on)) {
        Icon(if (on) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
            if (on) word("Usuń z planów","Remove from wishlist") else word("Chcę odwiedzić","Wishlist"),
            tint=GetDaTripDesign.colors.accent)
    }
}

@Composable private fun PassportCover(stats: TravelStats) {
    val colors=GetDaTripDesign.colors
    val ink = Color(0xFFF9F7FF)
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(Brush.linearGradient(
        listOf(Color(0xFF151B33),lerp(Color(0xFF161A36),colors.accent,.35f)))).padding(20.dp),
        verticalArrangement=Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment=Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("LOGDEGLOBE   /   "+word("PASZPORT","PASSPORT"),fontSize=11.sp,letterSpacing=1.6.sp,color=ink)
                Text(word("Poziom","Level")+" ${stats.level}",fontSize=30.sp,fontWeight=FontWeight.Bold,color=ink)
                Text("${stats.xp} XP   ·   "+word("Miejsca","Places")+" ${stats.places.size}",color=ink.copy(.86f))
            }
            Icon(Icons.Rounded.Public,null,Modifier.size(72.dp).rotate(-15f),tint=ink.copy(.78f))
        }
        LinearProgressIndicator(progress={stats.xp%100/100f},modifier=Modifier.fillMaxWidth(),color=ink,trackColor=ink.copy(.2f))
        Row(horizontalArrangement=Arrangement.spacedBy(10.dp)) {
            listOf(Triple(word("Państwa","Countries"),stats.countries.size,195),
                Triple(word("Kontynenty","Continents"),stats.continents.size,7)).forEach { (label,count,total) ->
                Column(Modifier.weight(1f).background(ink.copy(.09f),RoundedCornerShape(16.dp)).padding(12.dp)) {
                    Text(label,color=ink,fontSize=13.sp)
                    Text("%.1f%%".format(LocalAppLanguage.current.locale,100.0*count/total),color=ink,fontWeight=FontWeight.Bold,fontSize=23.sp)
                    Text("$count / $total",color=ink.copy(.82f),fontSize=13.sp)
                }
            }
        }
    }
}

@Composable private fun StampCard(p: Place, day: Int?, flags: Boolean, click: () -> Unit) {
    val c = GetDaTripDesign.colors
    val color = if (p.id.hashCode()%2==0) c.accent else if (GetDaTripDesign.darkTheme) c.mint else c.text
    Column(Modifier.fillMaxWidth().softPress().tripSurface(RoundedCornerShape(24.dp)).clickable(onClick=click).padding(14.dp),
        horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(6.dp)) {
        Box(Modifier.rotate(if (p.id.hashCode()%2==0) -7f else 6f).size(72.dp)
            .border(1.6.dp,color,CircleShape).padding(4.dp).border(.7.dp,color.copy(.65f),CircleShape),contentAlignment=Alignment.Center) {
            Column(horizontalAlignment=Alignment.CenterHorizontally) {
                Icon(Icons.Rounded.FlightTakeoff,null,tint=color,modifier=Modifier.size(23.dp))
                Text(p.countryCode.ifBlank { "GPS" },letterSpacing=2.sp,color=color,fontWeight=FontWeight.Bold,fontSize=12.sp)
            }
        }
        Text((if (flags) countryFlag(p.countryCode)?.plus(" ").orEmpty() else "")+p.name,
            maxLines=1,overflow=TextOverflow.Ellipsis,fontWeight=FontWeight.Bold)
        Text(day?.let(::dateLabel) ?: word("Bez daty","Undated"),color=color,fontSize=13.sp)
    }
}

@Composable private fun Challenges(stats: TravelStats,shop: () -> Unit) {
    Column(verticalArrangement=Arrangement.spacedBy(14.dp)) {
        Panel {
            Text(word("Wyzwania","Challenges")+"   ·   ${stats.xp} XP",style=MaterialTheme.typography.titleLarge)
            Muted(word("Nowe miejsce daje 10 XP. Co 100 XP zdobywasz kolejny poziom.",
                "Each new place earns 10 XP. Level up every 100 XP."))
            Goal(word("Dziś · odwiedź miejsce","Today · visit a place"),if (stats.daily) 1 else 0,1,"+5 XP")
            Goal(word("Od poniedziałku · 3 różne miejsca","Since Monday · 3 distinct places"),stats.weekCount,3,"+20 XP")
        }
        Panel {
            Text(word("Odznaki","Badges"),style=MaterialTheme.typography.titleLarge)
            placeBadges.forEachIndexed { index, goal ->
                val name = listOf(word("Odkrywca","Explorer"),word("Wędrowiec","Wanderer"),word("Globetrotter","Globetrotter"),
                    word("Legenda","Legend"))[index]
                Goal(name,stats.places.size,goal,"")
                Muted(word("Ikona","Icon")+" · ${BadgePrices(goal,1).icon} "+word("pkt","pts")+
                    if(index==0) "   ·   "+word("Ramka","Frame")+" · 1 "+word("pkt","pts") else "")
            }
        }
        Panel {
            Goal(word("Cała Polska","All of Poland"),stats.regions.size,16,"")
            Muted(word("Odwiedź wszystkie województwa, aby odblokować biało-czerwoną ramkę profilu.",
                "Visit every Polish province to unlock the white and red profile frame."))
            provinces.forEach { (code,name) ->
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    val done=code in stats.regions
                    Icon(if (done) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,null,
                        tint=if (done) GetDaTripDesign.colors.accent else GetDaTripDesign.colors.line,modifier=Modifier.size(20.dp))
                    Text(name)
                }
            }
            if (stats.regions.size==16) Button(shop) { Text(word("Odbierz ramkę","Claim your frame")) }
        }
    }
}

@Composable internal fun Goal(label: String, count: Int, total: Int, reward: String) {
    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
        if (count>=total) Icon(Icons.Rounded.EmojiEvents,null,tint=GetDaTripDesign.colors.accent)
        Text(label,Modifier.weight(1f),fontWeight=FontWeight.SemiBold)
        Text("${count.coerceAtMost(total)}/$total  $reward",style=MaterialTheme.typography.labelLarge)
    }
    LinearProgressIndicator(progress={ (count.toFloat()/total.coerceAtLeast(1)).coerceIn(0f,1f) },modifier=Modifier.fillMaxWidth())
}

@Composable private fun OfflineQueue(state:AppState) {
    var confirm by remember { mutableStateOf(false) }
    Panel {
        Text(word("Pozycje oczekujące","Pending locations")+" · ${state.journal.pending.size}",fontWeight=FontWeight.Bold)
        Muted(word("Współrzędne czekają na telefonie. Po połączeniu aplikacja wyszuka nazwy miejsc i usunie przetworzone pozycje.",
            "Coordinates are queued on this phone. Once online, the app looks up place names and clears resolved entries."))
        Row {
            TextButton({state.retryOffline(force=true)},enabled=!state.syncingOffline) { Text(word("Ponów","Retry")) }
            TextButton({confirm=true}) { Text(word("Wyczyść","Clear")) }
        }
    }
    if (confirm) TripDialog(onDismissRequest={confirm=false},title={Text(word("Usunąć oczekujące pozycje?","Delete pending locations?"))},
        confirmButton={TextButton({state.journal.clearQueue();confirm=false}) {Text(word("Usuń","Delete"))}},
        dismissButton={TextButton({confirm=false}) {Text(word("Anuluj","Cancel"))}})
}

@Composable
private fun SecretRewards(state: AppState) {
    Panel {
        Text(word("Sekretne osiągnięcia","Secret achievements"), style=MaterialTheme.typography.titleLarge)
        val hints = listOf(
            word("3 miejsca w jeden dzień","3 places in one day"),
            word("2 kraje","2 countries"),
            word("3 dni z wizytami","3 days with visits"),
            word("5 miejsc z GPS","5 GPS places")
        )
        val icons = listOf(GlobeIcon.Comet, GlobeIcon.Compass)
        val frames = listOf(Frame.Aurora, Frame.Meridian)
        val labels = listOf(word("Zorza","Aurora"),word("Południk","Meridian"))
        hints.forEachIndexed { index, hint ->
            val icon = icons.getOrNull(index)
            val frame = frames.getOrNull(index - icons.size)
            val earned = if (icon != null) state.isIconOwned(icon) else state.ownsFrame(checkNotNull(frame))
            val active = if (icon != null) state.appIcon == icon else state.frame == frame
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (!earned) Icon(Icons.Rounded.Lock, null, Modifier.size(36.dp), tint=GetDaTripDesign.colors.mutedText)
                else if (icon != null) Image(androidx.compose.ui.res.painterResource(icon.drawable),null,Modifier.size(40.dp))
                else FrameRing(checkNotNull(frame)) { Icon(Icons.Rounded.Person, null) }
                Column(Modifier.weight(1f)) {
                    Text(if (earned) icon?.label(state.language) ?: labels[index - icons.size] else "???",
                        fontWeight=FontWeight.Bold)
                    Muted(hint)
                }
                if (earned) {
                    if (active) Icon(Icons.Rounded.CheckCircle, null, tint=GetDaTripDesign.colors.accent)
                    else TextButton({
                        if (icon != null) state.setAppIcon(icon) else state.selectFrame(checkNotNull(frame))
                    }) { Text(word("Wybierz","Select")) }
                }
            }
        }
    }
}
