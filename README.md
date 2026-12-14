# LogDeGlobe

[Polski](#polski) · [English](#english) · [GitHub](https://github.com/S7ymonyy/LogDeGlob) · [Wydania / Releases](https://github.com/S7ymonyy/LogDeGlob/releases)

Android 6.0+ · Kotlin · Jetpack Compose · Material 3

## Polski

**LogDeGlobe to dziennik podróży na Androida.** Zapisuj odwiedzone miejscowości na mapie i dodawaj do nich zdjęcia. Planujesz wrócić na Hel? Dotknij pinezki, żeby sprawdzić prognozę i obejrzeć zdjęcia z poprzedniego wyjazdu.

- **Miejsca i mapa.** Wyszukaj miejscowość przyciskiem **+** albo włącz automatyczne dodawanie na podstawie lokalizacji telefonu. Przełączaj się między mapą drogową a satelitarną i sprawdzaj odległość w linii prostej.
- **Zdjęcia.** Każda zapisana miejscowość ma własną galerię. Galeria miejsca jest przechowywana na telefonie. Samodzielnie wybierasz zdjęcia udostępniane grupie.
- **Znajomi.** Po zalogowaniu przez Google możesz zapraszać znajomych kodem lub przez NFC, wymieniać wiadomości i porównywać wyniki w rankingu.
- **Punkty.** Za każde 3 różne miejscowości potwierdzone lokalizacją telefonu dostajesz 1 punkt. Ręczne dodanie miejsca przyciskiem **+** nie daje punktów.
- **Wygląd.** Przy starcie Twoją ikonę odsłaniają Paski lub Orbita. W sekcji **Ustawienia → Wygląd** znajdziesz motyw AMOLED, efekt Liquid Glass i suwak szybkości animacji. Aplikacja obsługuje 12 języków.

### Co nowego w 3.0

- **Paszport w Profilu.** Otwórz **Profil → Mój paszport**, aby zobaczyć swój poziom, XP, stemple i podróże. Nie musisz się logować. Widżety prowadzą do Profilu, a lista miejsc zaczyna się od Twoich miejscowości.
- **Animacje tła.** W sekcji **Ustawienia → Wygląd → Tło aplikacji** przełącznik **Animacje tła** zatrzymuje paski, gradienty i falę odświeżania na tapecie. Wybór zostaje zapisany. Przyciski, lista i ekran startowy nadal mogą się animować.
- **Paski i Orbita.** Paski płyną równoległymi łukami. W animacji **Orbita** światło obiega ikonę po elipsie i trafia w jej gwiazdę lub punkt. Wybierz styl w sekcji **Animacja startowa** i dotknij **Podgląd**.

#### Podróże i wspomnienia

- **Odtwórz podróż.** Otwórz **Profil → Mój paszport → Historia**, wybierz dni pierwszej i ostatniej wizyty, a następnie odtwórz trasę. Linia łączy zapisane miejscowości w kolejności wizyt. Nie odtwarza śladu GPS. Wpisy bez daty i miejsca dodane wyłącznie ręcznie są pomijane. Bez internetu zobaczysz uproszczone granice i rzeki z Natural Earth. Mapa uliczna OpenStreetMap korzysta z sieci lub z pamięci podręcznej.
- **Film z podróży.** Przycisk **Udostępnij film** przygotuje na telefonie pionowy MP4 z mapą, nazwami i datami. Możesz wyłączyć zdjęcia. Przy włączonej opcji aplikacja wybiera ostatnio dodane zdjęcie z galerii każdego miejsca, także z innego wyjazdu. Obejrzyj podgląd przed udostępnieniem. Dłuższe wycieczki są odtwarzane szybciej, aby film trwał najwyżej 30 sekund.
- **Rok temu tutaj.** W rocznicę wizyty w paszporcie pojawiają się odwiedzone tego dnia miejscowości. Dotknij karty zapisanego miejsca, aby obejrzeć jego galerię.
- **Wspólny album.** Przejdź do **Profil → Grupy podróżnicze**, otwórz grupę i wybierz **Wspólny album**. Obejrzyj zdjęcie i potwierdź udostępnienie. Do Firestore trafia pomniejszona kopia JPEG bez metadanych GPS, nazwa profilu, identyfikator autora i czas dodania. Zdjęcia widzą członkowie aktywnej grupy. Autor lub właściciel grupy może je usuwać. Usuń swoje zdjęcia przed odejściem, jeśli chcesz je wycofać. Zamknięcie grupy blokuje dostęp do zdjęć, ale nie kasuje ich z bazy.
- **Ikony.** Każda z sześciu ikon ma teraz trzy falujące paski. Przy starcie paski zwężają się i układają w tło wybranej ikony, a świetlny punkt trafia na swoje miejsce. Wybierz **Paski** jako animację startową i sprawdź efekt w sklepie przyciskiem **Animacja**.

### Co nowego w 2.0

- **Ikony i animacje.** W sklepie dotknij **Animacja** pod ikoną, aby obejrzeć ją przed zakupem. Wybierz ikonę w ustawieniach. Przy następnym uruchomieniu zobaczysz animację pinezki OG, Globusa, Oceanu, Lasu, Zachodu lub Nocy.
- **Ruch w aplikacji.** Paski falują w tle. Dotknięcie odświeżania wywołuje falę, która przechodzi przez listę. Prognoza otwiera się od dotkniętej karty, a zakładki przewijają się w kierunku wybranej ikony. Liquid Glass obejmuje również menu i okna dialogowe.
- **Mniej ruchu.** Suwak szybkości ustawiony na 0% wyłącza efekty. Aplikacja uwzględnia też wyłączenie animacji w systemie. Na starszych telefonach tło odświeża się rzadziej. Na mapie paski znikają, aby nie zasłaniać miejsc.

| Potwierdzone miejscowości | Cena ikony | Cena ramki w sklepie |
| --- | --- | --- |
| 0–9 | 5 pkt | 2 pkt |
| 10–49 | 4 pkt | 1 pkt |
| 50–99 | 3 pkt | 1 pkt |
| 100–999 | 2 pkt | 1 pkt |
| 1000 i więcej | 1 pkt | 1 pkt |

Zniżki włączają się automatycznie po zdobyciu odznaki. Pakiet obejmuje wyłącznie brakujące ikony po bieżącej cenie. Wcześniejsze zakupy i saldo pozostają zapisane. Ramka Polska jest nagrodą za odwiedzenie 16 województw.

### 1.4 · Travel Update

Otwórz **Profil → Mój paszport**. Przewijaj zakładki w bok. Przycisk **Wrapped** znajdziesz obok tytułu paszportu.

| Zakładka | Co w niej znajdziesz |
| --- | --- |
| Stemple | Każda miejscowość potwierdzona lokalizacją telefonu ma własny stempel. Sprawdź daty wizyt i postęp w odkrywaniu 195 państw i 7 kontynentów. |
| Historia | Zobacz, gdzie byłeś danego dnia. Powtórne odczyty w tej samej miejscowości tego samego dnia tworzą jeden wpis. |
| Chcę odwiedzić | Zaznacz zakładkę obok wyniku wyszukiwania. Po potwierdzeniu wizyty miejscowość zniknie z planów. |
| Wyzwania | Zbieraj odznaki za 10, 50, 100 i 1000 miejscowości. Odwiedź wszystkie 16 województw i wybierz w sklepie biało-czerwoną ramkę profilu. |
| Wrapped | Wybierz rok, obejrzyj podsumowanie i udostępnij pionową grafikę JPEG ze zdjęciem lub bez. Zdjęcia pochodzą z galerii odwiedzonych miejsc i mogą być z innego roku. |

**Poziomy.** Nowa miejscowość daje 10 XP, pierwszy wpis w danym dniu 5 XP, a trzy różne miejscowości w tygodniu od poniedziałku 20 XP. Co 100 XP awansujesz o poziom. Wydawanie punktów w sklepie nie obniża XP.

**Wyjazd ze znajomymi.** W profilu utwórz grupę z maksymalnie pięcioma znajomymi i ustal cel. Członkowie mają wspólny czat. Po dołączeniu do wyzwania użyj przycisku **Udostępnij wynik**, aby pokazać swój postęp. Grupa widzi nazwę profilu i liczbę różnych miejscowości odwiedzonych od dołączenia. W wiadomościach prywatnych możesz reagować emoji.

**Personalizacja.** Wybierz animację startową, animowany gradient lub własne zdjęcie w tle. Na ekranie głównym telefonu możesz umieścić widżety paszportu i planów.

**Bez internetu.** Jeśli nie uda się rozpoznać nazwy miejscowości, telefon przechowa lokalnie do 500 ostatnich oczekujących pozycji. Po powrocie sieci otwórz aplikację, aby ponowić wyszukiwanie nazw. W paszporcie możesz usunąć kolejkę. Wyszukiwanie, prognozy i pobieranie nowych fragmentów mapy wymagają połączenia.

**Kopia zapasowa.** W ustawieniach zapisz ZIP z miejscami, planami, współrzędnymi i zdjęciami. To prywatne, nieszyfrowane archiwum. Przywracanie łączy dane z obecną listą. Stemple, daty wizyt, punkty, zakupy i wiadomości nie są przenoszone przez ZIP.

**Prywatność.** Automatyczne dodawanie miejsc może działać w tle za Twoją zgodą. Udostępnianie pozycji znajomym włączasz osobno. Po włączeniu tej funkcji aplikacja wysyła przybliżoną pozycję tylko wtedy, gdy jest otwarta. Tylko zaakceptowani znajomi widzą tę pozycję i to przez maksymalnie 15 minut od ostatniej aktualizacji.

<details>
<summary>Pierwsze kroki i sklep</summary>

Dotknij **+**, wyszukaj miejscowość i wybierz **+** obok wyniku. Dotknij zapisanej miejscowości, aby otworzyć prognozę, lub ikony zdjęć, aby dodać zdjęcia z telefonu. Przytrzymaj nazwę miejscowości na liście, aby ją usunąć.

Każdy płatny kolor akcentu kosztuje 1 punkt. Przed pierwszą odznaką ikona kosztuje 5 punktów, a pełny pakiet pięciu ikon 25 punktów. Oryginalna ikona **GetDaTrip OG** jest bezpłatna.

Aktualizacja z 1.3, 1.4, 2.0 lub testowej 2.1 do 3.0 zachowuje miejsca, zdjęcia, punkty i zakupy. Zainstaluj APK z tym samym podpisem bez odinstalowywania aplikacji. Starsze potwierdzone miejsca otrzymują stemple bez daty. Nowe daty zapisują się od wersji 1.4.

</details>

<details>
<summary>Android Studio, Firebase i aktualizacje</summary>

1. Otwórz w Android Studio folder zawierający `settings.gradle.kts`. Użyj Android SDK 36 i JDK 17.
2. Zsynchronizuj projekt z Gradle i kliknij **Run**. Aby zbudować APK, uruchom `./gradlew assembleDebug` lub w Windows PowerShell `.\gradlew.bat assembleDebug`.
3. Gotowy plik znajdziesz w `app/build/outputs/apk/debug/app-debug.apk`.

**Funkcje społecznościowe we własnej kompilacji**

1. W [konsoli Firebase](https://console.firebase.google.com/) zarejestruj aplikację Android z identyfikatorem `pl.getdatrip`. Dodaj odciski SHA-1 i SHA-256 swojego certyfikatu z raportu `./gradlew signingReport`.
2. W **Authentication → Sign-in method** włącz Google. Utwórz bazę Cloud Firestore i w zakładce **Rules** opublikuj reguły z pliku `firestore.rules`. Album wymaga reguł z wydania 3.0. Są takie same jak w testowej wersji 2.1. Zachowują one obsługę starszych grup, reakcji i ramek. Przed wdrożeniem sprawdź reguły i porównaj je z własnymi zmianami. Plik zawiera pełny zestaw reguł, więc zastąp zawartość edytora. Liczby miejsc i zakupów kosmetycznych pochodzą z klienta i nie stanowią dowodu wizyty ani płatności.
3. Pobierz zaktualizowany plik `google-services.json` i umieść go w katalogu `app/`. Zsynchronizuj Gradle i ponownie zbuduj aplikację.
4. Aby sprawdzić zaproszenia i czat, zaloguj się na dwa różne konta Google na urządzeniach z usługami Google Play. Użyj kodu z zakładki **Profil** i zaakceptuj zaproszenie na drugim koncie.

Przycisk **Sprawdź dostępne aktualizacje** sprawdza najnowsze stabilne wydanie w repozytorium [S7ymonyy/LogDeGlob](https://github.com/S7ymonyy/LogDeGlob). Aby udostępnić aktualizację, opublikuj wydanie z tagiem takim jak `v3.0` i dołącz podpisany plik APK. Adres repozytorium możesz zmienić we właściwości `globelog.github.repository` w `gradle.properties`.

</details>

## English

**LogDeGlobe is a travel journal for Android.** Pin the places you visit and keep a photo gallery for each one. Heading back to a favorite seaside town? Tap its pin to check the forecast and look through photos from your last trip.

- **Places and maps.** Search with **+** or let your phone add places automatically using your location. Switch between street and satellite views and check straight-line distances.
- **Photos.** Each saved place has its own gallery. Place galleries stay on your phone. You choose which photos to share with a group.
- **Friends.** Sign in with Google to invite friends by code or NFC, exchange messages and compare scores on the leaderboard.
- **Points.** Earn 1 point for every 3 distinct places confirmed by your phone’s location. Adding a place manually with **+** earns no points.
- **Appearance.** Choose Ribbons or Orbit to reveal your icon at launch. Open **Settings → Appearance** to select the AMOLED theme, enable Liquid Glass or adjust animation speed. The app supports 12 languages.

### New in 3.0

- **Passport in Profile.** Open **Profile → My passport** to see your level, XP, stamps and trips, even when signed out. Widgets open Profile. Your places list starts with your saved places.
- **Background animations.** Under **Settings → Appearance → App background**, switch off **Background animations** to pause the ribbons, gradients and wallpaper ripple. Your choice is saved. Buttons, list transitions and launch animations keep their existing behavior.
- **Ribbons and Orbit.** Ribbons follow smooth parallel curves. In **Orbit**, a light sweeps around your icon on an ellipse and settles into its star or dot. Choose a style under **Launch animation** and tap **Preview**.

#### Trips and memories

- **Replay trip.** Open **Profile → My passport → Timeline**, select your first and last visit dates and play the journey. The line connects towns in visit order and approximates the route. Undated stamps and manual entries without confirmed visits are skipped. Natural Earth boundaries and rivers provide an offline overview. Street tiles from OpenStreetMap load from the network or cache.
- **Trip video.** Tap **Share video** to create a portrait MP4 on your phone, including a map, place names and dates. You can turn photos off. When enabled, the most recently added photo from each place gallery is used, even if it is from another trip. Check the preview before sharing. Longer trips play faster to fit into 30 seconds.
- **A year ago today.** On the anniversary of a visit, your passport shows the places you visited on that day. Tap a saved place to open its gallery.
- **Shared album.** Under **Profile → Travel groups**, open the group and select **Shared album**. Review your photo and confirm sharing. A resized JPEG without GPS metadata is sent to Firestore with your display name, author ID and upload time. Only members of the active group can view it. The author or group owner can delete it. Remove your photos before leaving if you want to withdraw them. Closing a group revokes access but leaves records in the database.
- **Icons.** All six icons now feature three flowing ribbons. At launch, the ribbons settle into the background of your chosen icon as a glint lands in place. Select **Ribbons** as the launch animation and tap **Animation** in the shop to preview each icon.

### New in 2.0

- **Launcher animations.** Tap **Animation** below an icon in the shop to preview it before buying. Select your icon in Settings. On the next cold start, see the OG pin, Globe, Ocean, Forest, Sunset or Night come to life.
- **Motion.** Ribbons move in the background. Refresh sends a wave through the list. Forecasts open from the tapped card and the tabs roll in the direction of your selection. Liquid Glass also applies to menus and dialogs.
- **Reduced motion.** Set animation speed to 0% or disable system animations to stop these effects. Older phones use a lower background frame rate. The ribbons are hidden on the map for readability.

| Confirmed places | Icon price | Shop frame price |
| --- | --- | --- |
| 0–9 | 5 pts | 2 pts |
| 10–49 | 4 pts | 1 pt |
| 50–99 | 3 pts | 1 pt |
| 100–999 | 2 pts | 1 pt |
| 1000+ | 1 pt | 1 pt |

Badge discounts apply automatically. The bundle only charges for missing icons at the current price. Purchases and balance carry over. The Poland frame is a reward for visiting all 16 Polish provinces.

### 1.4 · Travel Update

Open **Profile → My passport**. Swipe the tabs sideways to explore. Open **Wrapped** next to the passport title.

| Tab | What you can do |
| --- | --- |
| Stamps | Collect a stamp for every town confirmed by your phone’s location. Check visit dates and track your progress across 195 countries and 7 continents. |
| Timeline | Look back at trips by date. Multiple readings in the same town on the same day count as one visit. |
| Wishlist | Bookmark a search result. Confirming a visit clears that destination from your wishlist. |
| Challenges | Earn badges for 10, 50, 100 and 1,000 places. Visit all 16 Polish provinces to unlock a white and red profile frame in the shop. |
| Wrapped | Select a year, view your recap and share a vertical JPEG with or without a photo. Photos come from the galleries of places you visited and may be from another year. |

**Levels.** Earn 10 XP per new place, 5 XP for the first visit each day and 20 XP for visiting three distinct places in a week starting Monday. Every 100 XP earns a level. Spending shop points leaves XP intact.

**Travel together.** Create a group with up to five friends from your profile and pick a goal. Chat with the group, join the challenge and tap **Share score** to update your progress. Members see your profile name and the number of distinct towns visited since joining. You can also react to private messages with emoji.

**Personalize your phone.** Choose a launch animation, an animated gradient or a photo background. Add passport and wishlist widgets to your Android home screen.

**Offline visits.** If the place name lookup fails, the phone keeps up to 500 pending locations locally. Reopen the app once connected to retry. You can clear the queue in your passport. Search, forecasts and new map tiles require a connection.

**Backup.** Open Settings to export saved places, plans, coordinates and photos as a ZIP. Keep this unencrypted archive private. Restoring merges the contents with your existing collection. Stamps, dates, points, purchases and messages are excluded.

**Privacy.** With your permission, the app can add places in the background. Sharing your location with friends is a separate choice. If enabled, the app sends your approximate location only while it’s open. Only confirmed friends can see it, for up to 15 minutes after the last update.

<details>
<summary>Getting started and using the shop</summary>

Tap **+**, search for a place and tap **+** next to the result. Tap a saved place to open the forecast or the photo icon to add pictures from your phone. Long-press a place in the list to remove it.

Each paid accent color costs 1 point. Before your first badge, icons cost 5 points each or 25 points for all five. The original **GetDaTrip OG** icon is free.

To keep your places, photos, points and purchases, install the 3.0 APK over 1.3, 1.4, 2.0 or the 2.1 preview using the same signing certificate. Previously confirmed places receive undated stamps. Visit dates are recorded starting with version 1.4.

</details>

<details>
<summary>Android Studio, Firebase and updates</summary>

1. Open the folder containing `settings.gradle.kts` in Android Studio. Use Android SDK 36 and JDK 17.
2. Sync the project with Gradle and click **Run**. To build an APK, run `./gradlew assembleDebug` or `.\gradlew.bat assembleDebug` in Windows PowerShell.
3. Find the APK in `app/build/outputs/apk/debug/app-debug.apk`.

**Social features in your own build**

1. Register the Android app in the [Firebase console](https://console.firebase.google.com/) using the application ID `pl.getdatrip`. Run `./gradlew signingReport` and add your signing certificate’s SHA-1 and SHA-256 fingerprints.
2. Enable Google under **Authentication → Sign-in method**. Create a Cloud Firestore database and publish the contents of `firestore.rules` under **Rules**. The album requires the 3.0 rules (unchanged since the 2.1 preview), which retain support for existing groups, reactions and frames. Review them against your current policy before deployment. The file replaces the entire rules editor content. Counts and cosmetics are reported by the client and are not proof of travel or payment.
3. Download the updated `google-services.json` file and place it in `app/`. Sync Gradle and rebuild the app.
4. To test invitations and chat, sign in with two different Google accounts on devices with Google Play services. Use the code from **Profile** and accept the invitation on the second account.

**Check for updates** looks for the latest stable release in [S7ymonyy/LogDeGlob](https://github.com/S7ymonyy/LogDeGlob). To distribute an update, publish a release with a tag such as `v3.0` and attach the signed APK. You can change the repository by setting `globelog.github.repository` in `gradle.properties`.

</details>

<details>
<summary>Podpis APK 3.0 · APK 3.0 signing certificate</summary>

| Parametr / Setting | Wartość / Value |
| --- | --- |
| Firebase | `globelog-e0c82` |
| Android application ID | `pl.getdatrip` |
| Build | `debug` |
| SHA-1 | `E1:D9:94:4E:A9:DF:BD:8F:35:30:32:4C:EA:7F:B5:10:C3:FB:A4:9B` |
| SHA-256 | `E9:0A:DE:5F:27:D7:C6:40:4A:24:6E:82:35:9C:32:97:19:8A:30:B2:AC:05:1A:22:0A:85:61:C6:79:DC:9C:C8` |

</details>

## Źródła danych · Data sources

- [OpenStreetMap](https://www.openstreetmap.org/copyright) · mapa drogowa / street map
- [Natural Earth](https://www.naturalearthdata.com/) · uproszczone granice i rzeki na mapie offline / offline boundary and river data (public domain)
- [NASA GIBS](https://nasa-gibs.github.io/gibs-api-docs/#data-use-guidance-and-acknowledgements) · archiwalne zdjęcia satelitarne / satellite imagery archive
- [Open-Meteo](https://open-meteo.com/) · prognozy i wyszukiwanie miejsc / weather forecasts and place search
- Android Geocoder, [BigDataCloud](https://www.bigdatacloud.com/), [Photon](https://photon.komoot.io/) · nazwy miejscowości / reverse geocoding

## Autor · Author

**Szymon Nawrocki**

Inspiracją była aplikacja **GetDaTrip**. · Inspired by **GetDaTrip**.
