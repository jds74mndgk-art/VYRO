# VYRO ontwikkelen op de Mac

Dit document hoort bij onderdeel 18 en 19 van het bouwplan, en bij fase 2. Zie ook [architectuur](VYRO_ARCHITECTURE.md), [roadmap](VYRO_ROADMAP.md) en [updatesysteem](VYRO_UPDATE_SYSTEM.md).

Dagelijks werk gebeurt op de Mac en de emulator. De echte tv is nodig voor beeld, geluid, codecs, afstandsbediening en snelheid.

## Wat er nodig is

| Onderdeel | Versie |
|---|---|
| Android Studio | Nieuwste stabiele versie die Android Gradle Plugin 8.13 ondersteunt |
| JDK | 17, gelijk aan de buildserver |
| Android SDK | Platform 36, build-tools, platform-tools, emulator |
| NDK en CMake | NDK 29.0.14206865 en CMake 3.22.1, alleen met `DOVI_NATIVE_ENABLED=true` (Dolby Vision) |
| Gradle | 8.13, via de meegeleverde `./gradlew` |
| Geheugen | De build geeft Gradle maximaal 6 GB. 16 GB in de Mac is het praktische minimum |

Voor de eerste build is internet nodig. Gradle haalt dan bibliotheken op, plus een usenetprogramma en sherpa-onnx.

## Eenmalig instellen

Zonder Homebrew: installeer dat eerst via [brew.sh](https://brew.sh).

```bash
brew install --cask android-studio temurin@17
git clone https://github.com/jds74mndgk-art/VYRO.git
cd VYRO
```

Zet deze regels in `~/.zshrc` en open daarna een nieuw Terminal-venster:

```bash
export JAVA_HOME=$(/usr/libexec/java_home -v 17)
export ANDROID_HOME="$HOME/Library/Android/sdk"
export PATH="$PATH:$ANDROID_HOME/platform-tools:$ANDROID_HOME/emulator"
```

Start Android Studio en doorloop de wizard, die de SDK installeert. Open daarna de map `VYRO`. Controleer in **Settings > Languages & Frameworks > Android SDK** dat Android 16 (API 36), Android SDK Build-Tools, Platform-Tools en Emulator zijn aangevinkt. Kies in **Settings > Build, Execution, Deployment > Build Tools > Gradle** JDK 17.

Android Studio maakt zelf `local.properties` met het pad naar de SDK. Voeg daar de TMDB-sleutel aan toe:

```properties
TMDB_API_KEY=eigen-sleutel
```

Git negeert dat bestand. De sleutel hoort nergens anders, ook niet in `local.example.properties`. Alle andere waarden mogen leeg blijven.

## Emulator

1. Open **Device Manager**, kies **Create Virtual Device** en daarna de categorie **TV**.
2. Kies een 1080p-profiel.
3. Kies een Android TV- of Google TV-image. Op een Mac met Apple-chip is dat een image met `arm64-v8a`. Die bestaan voor API 31, 33, 34 en 36. Begin met Google TV, API 36.
4. Start de emulator. De pijltoetsen, Enter en Escape werken als afstandsbediening.

Of maak de emulator in Terminal. De opdrachten staan in `$ANDROID_HOME/cmdline-tools/latest/bin` (aan te vinken als **Android SDK Command-line Tools**):

```bash
sdkmanager "system-images;android-36;google-tv;arm64-v8a"
avdmanager create avd -n vyro_tv -k "system-images;android-36;google-tv;arm64-v8a" -d tv_1080p
emulator -avd vyro_tv
```

Maak later een tweede emulator met API 31 en weinig geheugen, om oudere apparaten na te bootsen. API 31 is de oudste tv-image voor Apple-chips. VYRO ondersteunt Android 7 (API 24) en hoger, dus nog oudere versies zijn alleen op een echt toestel te testen.

## Dagelijks gebruik

```bash
# Bouwen en installeren op de draaiende emulator of verbonden tv
./gradlew :app:installFullDebug

# App starten
adb shell monkey -p app.vyro.tv.debug -c android.intent.category.LEANBACK_LAUNCHER 1

# Alleen controleren of de code compileert (snelst)
./gradlew :app:compileFullDebugKotlin

# Alle unittests (zie de Trakt-testwaarden onderaan)
./gradlew :app:testFullDebugUnitTest

# Eén groep tests
./gradlew :app:testFullDebugUnitTest --tests "com.nuvio.tv.updater.*"

# Logs van alleen deze app
adb logcat --pid=$(adb shell pidof -s app.vyro.tv.debug)

# Schermafbeelding
adb exec-out screencap -p > scherm.png
```

Android Studio doet hetzelfde met de groene startknop. Kies in **Build Variants** voor `:app` de variant `fullDebug`.

De debugversie heet `app.vyro.tv.debug` en staat los van een geïnstalleerde Nuvio. Een oude "Nuvio Debug" van voor fase 3 mag weg met `adb uninstall com.nuviodebug.com`.

## AIOStreams koppelen in de emulator

Een telefoon kan de emulator niet rechtstreeks bereiken, dus de QR-code werkt alleen op een echte tv. Open in VYRO **Settings > Content & Discovery > AIOStreams > Link with your phone** en laat het scherm openstaan. Stuur daarna de poort door, met het poortnummer uit de link op het scherm:

```bash
adb forward tcp:8120 tcp:8120
```

Open op de Mac `http://localhost:8120/<code>` met de code van het scherm en plak daar de URL.

## Ondertekening

Een debugbuild gebruikt de standaard debugsleutel van Android als `nuviotv.jks` ontbreekt. Een schone kloon bouwt daardoor zonder extra opties. Eerder was `-PprCi=true` nodig. Die optie bestaat nog voor de buildserver: daarmee komt er één APK in plaats van één per processortype.

Een releasebuild vraagt nog steeds een echte sleutel. Die maken we in fase 12.

## Foutopsporing

Een debugbuild is in dit project standaard **niet** debugbaar, omdat de app dan sneller draait. Breakpoints en de Layout Inspector werken pas met:

```bash
./gradlew :app:installFullDebug -Pdebuggable=true
```

Voor de startknop in Android Studio: zet `-Pdebuggable=true` in **Settings > Build, Execution, Deployment > Compiler > Command-line Options**. Haal de optie weg als je snelheid beoordeelt.

| Hulpmiddel | Waarvoor |
|---|---|
| Logcat | Fouten en meldingen |
| Layout Inspector | Opbouw en focus van schermen |
| Network Inspector | Netwerkverkeer |
| Profiler | Geheugen en snelheid |

De eigen logs van de app tonen van elke URL alleen de host. Meegeleverde bibliotheken zoals mpv loggen zelf, dus kijk een log na voor je het deelt. Zet de URL nooit in code, tests, schermafbeeldingen of issues.

## Waar test je wat

| Controle | Preview | Emulator | Echte tv |
|---|---|---|---|
| Losse componenten | Ja | Ja | Steekproef |
| Focus en D-pad | Nee | Ja | Ja |
| Zoeken, homepage, details | Nee | Ja | Ja |
| Streamwissel, sporen, hervatten | Nee | Ja, met eenvoudige testbestanden | Ja |
| Dolby Vision, HDR, Atmos, 4K | Nee | Nee | Ja |
| Vloeiendheid en geheugen | Nee | Alleen vergelijken | Ja |
| Updaten | Nee | Ja | Ja |

Previews bestaan nu nog niet in de code. Die komen met het [designsystem](VYRO_DESIGN_SYSTEM.md).

## Echte tv

Zet op de tv de ontwikkelaarsopties en draadloze foutopsporing aan. Verbind daarna met `adb pair <ip>:<poort>` en `adb connect <ip>:<poort>`, of alleen `adb connect <ip>` op oudere toestellen.

## Veelvoorkomende problemen

| Melding | Oplossing |
|---|---|
| `SDK location not found` | Open het project één keer in Android Studio, of zet `sdk.dir=...` in `local.properties` |
| `FFMPEG_SOURCE_DIR and FFMPEG_BUILD_DIR must be provided` | Haal de nieuwste `dev` op met `git pull` en kies **Sync Project with Gradle Files**. Zet `USE_LOCAL_FFMPEG_DECODER` niet aan |
| Verkeerde Java-versie | Controleer `java -version` en `JAVA_HOME`. Nodig is 17 |
| Gradle stopt door geheugentekort | Sluit andere programma's, of stop oude processen met `./gradlew --stop` |
| `INSTALL_FAILED_UPDATE_INCOMPATIBLE` | Er staat een debugversie met een andere sleutel. Verwijder die met `adb uninstall app.vyro.tv.debug`. Dat wist ook de gegevens van die debugversie |

## Status van de controle

Gecontroleerd op 1 januari 2027, op een Linux-machine met JDK 21:

| Controle | Uitkomst |
|---|---|
| `compileFullDebugKotlin` op een kloon zonder `local.properties`, zonder `-PprCi=true` | Geslaagd |
| `assembleFullDebug` | Geslaagd. De APK is met de debugsleutel ondertekend |
| `testFullDebugUnitTest` | 4.724 tests: 4.719 geslaagd, 3 overgeslagen, 2 mislukt. Die 2 slagen met de testwaarden hieronder |
| Bouwen op de Mac van Marijn | Geslaagd |
| Starten op de Android TV-emulator | Geslaagd |
| Eerste metingen van snelheid en geheugen | Nog te doen, op emulator en tv |

De twee tests in `TraktAuthServiceTest` vragen een ingevulde Trakt-sleutel. De buildserver gebruikt daarvoor verzonnen waarden. Zet deze regels in `local.properties` om ze lokaal te laten slagen:

```properties
TRAKT_CLIENT_ID=ci-test
TRAKT_CLIENT_SECRET=ci-test
```
