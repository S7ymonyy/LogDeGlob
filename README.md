# LogDeGlobe

[Polski](#polski) · [English](#english) · [GitHub](https://github.com/S7ymonyy/LogDeGlob) · [Wydania / Releases](https://github.com/S7ymonyy/LogDeGlob/releases)

Android 6.0+ · Kotlin · Jetpack Compose · Material 3

## Polski

**LogDeGlobe to dziennik podróży na Androida.** Zapisuj odwiedzone miejscowości na mapie i dodawaj do nich zdjęcia. Planujesz wrócić na Hel? Dotknij pinezki, żeby sprawdzić prognozę i obejrzeć zdjęcia z poprzedniego wyjazdu.

- **Miejsca i mapa.** Wyszukaj miejscowość przyciskiem **+** albo włącz automatyczne dodawanie na podstawie lokalizacji telefonu. Przełączaj się między mapą drogową a satelitarną i sprawdzaj odległość w linii prostej.
- **Zdjęcia.** Każda zapisana miejscowość ma własną galerię. Zdjęcia z galerii i lista miejsc pozostają na telefonie.
- **Znajomi.** Po zalogowaniu przez Google możesz zapraszać znajomych kodem lub przez NFC, wymieniać wiadomości i porównywać wyniki w rankingu.
- **Punkty.** Za każde 3 różne miejscowości potwierdzone lokalizacją telefonu dostajesz 1 punkt. Ręczne dodanie miejsca przyciskiem **+** nie daje punktów.
- **Wygląd.** Przy starcie paski w odcieniach wybranego koloru układają się w globus. W sekcji **Ustawienia → Wygląd** znajdziesz motyw AMOLED, efekt Liquid Glass i suwak szybkości animacji. Aplikacja obsługuje 12 języków.

**Prywatność.** Automatyczne dodawanie miejsc może działać w tle za Twoją zgodą. Udostępnianie pozycji znajomym włączasz osobno. Po włączeniu tej funkcji aplikacja wysyła przybliżoną pozycję tylko wtedy, gdy jest otwarta. Tylko zaakceptowani znajomi widzą tę pozycję i to przez maksymalnie 15 minut od ostatniej aktualizacji.

<details>
<summary>Pierwsze kroki i sklep</summary>

Dotknij **+**, wyszukaj miejscowość i wybierz **+** obok wyniku. Dotknij zapisanej miejscowości, aby otworzyć prognozę, lub ikony zdjęć, aby dodać zdjęcia z telefonu. Przytrzymaj nazwę miejscowości na liście, aby ją usunąć.

Każdy płatny kolor akcentu kosztuje 1 punkt. Pojedyncza ikona kosztuje 5 punktów, a pakiet pięciu ikon 25 punktów. Oryginalna ikona **GetDaTrip OG** jest bezpłatna.

Aktualizacja z wersji 1.2 lub 1.2.1 do 1.3 zachowuje miejsca, punkty i zakupy. Zainstaluj APK bez odinstalowywania poprzedniej wersji.

</details>

<details>
<summary>Android Studio, Firebase i aktualizacje</summary>

1. Otwórz w Android Studio folder zawierający `settings.gradle.kts`. Użyj Android SDK 36 i JDK 17.
2. Zsynchronizuj projekt z Gradle i kliknij **Run**. Aby zbudować APK, uruchom `./gradlew assembleDebug` lub w Windows PowerShell `.\gradlew.bat assembleDebug`.
3. Gotowy plik znajdziesz w `app/build/outputs/apk/debug/app-debug.apk`.

**Funkcje społecznościowe we własnej kompilacji**

1. W [konsoli Firebase](https://console.firebase.google.com/) zarejestruj aplikację Android z identyfikatorem `pl.getdatrip`. Dodaj odciski SHA-1 i SHA-256 swojego certyfikatu z raportu `./gradlew signingReport`.
2. W **Authentication → Sign-in method** włącz Google. Utwórz bazę Cloud Firestore i w zakładce **Rules** opublikuj reguły z pliku `firestore.rules`. Wersje 1.2 i 1.3 korzystają z tych samych reguł.
3. Pobierz zaktualizowany plik `google-services.json` i umieść go w katalogu `app/`. Zsynchronizuj Gradle i ponownie zbuduj aplikację.
4. Aby sprawdzić zaproszenia i czat, zaloguj się na dwa różne konta Google na urządzeniach z usługami Google Play. Użyj kodu z zakładki **Profil** i zaakceptuj zaproszenie na drugim koncie.

Przycisk **Sprawdź dostępne aktualizacje** sprawdza najnowsze stabilne wydanie w repozytorium [S7ymonyy/LogDeGlob](https://github.com/S7ymonyy/LogDeGlob). Aby udostępnić aktualizację, opublikuj wydanie z tagiem takim jak `v1.3.1` i dołącz podpisany plik APK. Adres repozytorium możesz zmienić we właściwości `globelog.github.repository` w `gradle.properties`.

</details>

## English

**LogDeGlobe is a travel journal for Android.** Pin the places you visit and keep a photo gallery for each one. Heading back to a favorite seaside town? Tap its pin to check the forecast and look through photos from your last trip.

- **Places and maps.** Search with **+** or let your phone add places automatically using your location. Switch between street and satellite views and check straight-line distances.
- **Photos.** Each saved place has its own gallery. Your travel photos and list of places stay on your phone.
- **Friends.** Sign in with Google to invite friends by code or NFC, exchange messages and compare scores on the leaderboard.
- **Points.** Earn 1 point for every 3 distinct places confirmed by your phone’s location. Adding a place manually with **+** earns no points.
- **Appearance.** At launch, ribbons in shades of your accent color form a globe. Open **Settings → Appearance** to select the AMOLED theme, enable Liquid Glass or adjust animation speed. The app supports 12 languages.

**Privacy.** With your permission, the app can add places in the background. Sharing your location with friends is a separate choice. If enabled, the app sends your approximate location only while it’s open. Only confirmed friends can see it, for up to 15 minutes after the last update.

<details>
<summary>Getting started and using the shop</summary>

Tap **+**, search for a place and tap **+** next to the result. Tap a saved place to open the forecast or the photo icon to add pictures from your phone. Long-press a place in the list to remove it.

Each paid accent color costs 1 point. App icons cost 5 points each or 25 points for all five. The original **GetDaTrip OG** icon is free.

Updating from version 1.2 or 1.2.1 to 1.3 keeps your places, points and purchases. Install the APK over the previous version.

</details>

<details>
<summary>Android Studio, Firebase and updates</summary>

1. Open the folder containing `settings.gradle.kts` in Android Studio. Use Android SDK 36 and JDK 17.
2. Sync the project with Gradle and click **Run**. To build an APK, run `./gradlew assembleDebug` or `.\gradlew.bat assembleDebug` in Windows PowerShell.
3. Find the APK in `app/build/outputs/apk/debug/app-debug.apk`.

**Social features in your own build**

1. Register the Android app in the [Firebase console](https://console.firebase.google.com/) using the application ID `pl.getdatrip`. Run `./gradlew signingReport` and add your signing certificate’s SHA-1 and SHA-256 fingerprints.
2. Enable Google under **Authentication → Sign-in method**. Create a Cloud Firestore database and publish the contents of `firestore.rules` under **Rules**. Versions 1.2 and 1.3 use the same rules.
3. Download the updated `google-services.json` file and place it in `app/`. Sync Gradle and rebuild the app.
4. To test invitations and chat, sign in with two different Google accounts on devices with Google Play services. Use the code from **Profile** and accept the invitation on the second account.

**Check for updates** looks for the latest stable release in [S7ymonyy/LogDeGlob](https://github.com/S7ymonyy/LogDeGlob). To distribute an update, publish a release with a tag such as `v1.3.1` and attach the signed APK. You can change the repository by setting `globelog.github.repository` in `gradle.properties`.

</details>

<details>
<summary>Podpis APK 1.3 · APK 1.3 signing certificate</summary>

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
- [NASA GIBS](https://nasa-gibs.github.io/gibs-api-docs/#data-use-guidance-and-acknowledgements) · archiwalne zdjęcia satelitarne / satellite imagery archive
- [Open-Meteo](https://open-meteo.com/) · prognozy i wyszukiwanie miejsc / weather forecasts and place search
- Android Geocoder, [BigDataCloud](https://www.bigdatacloud.com/), [Photon](https://photon.komoot.io/) · nazwy miejscowości / reverse geocoding

## Autor · Author

**Szymon Nawrocki**

Inspiracją była aplikacja **GetDaTrip**. · Inspired by **GetDaTrip**.
