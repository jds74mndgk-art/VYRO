# VYRO: verwijderplan

**Verwijderd op 2 januari 2027: groep A, B en D.** Elke andere groep hieronder heeft een apart akkoord van Marijn nodig. Dat een onderdeel overbodig lijkt, bewijst nog niet dat het los kan. De cijfers komen van commit `268a3bc`.

Zie ook: [architectuur](VYRO_ARCHITECTURE.md) en [roadmap](VYRO_ROADMAP.md).

## Hoe er geteld is

- **Pakket:** aantal `.kt`-bestanden onder `app/src`, buiten de eigen map van het pakket, dat `com.nuvio.tv.<pakket>` importeert. Tussen haakjes: alleen `app/src/main`.
- **Naam:** aantal andere `.kt`-bestanden onder `app/src` dat de klassenaam als los woord noemt. Dit is een zoekresultaat, geen volledige analyse van afhankelijkheden.
- Paden beginnen bij `app/src/main/java/com/nuvio/tv`, tenzij anders vermeld.

## Vaste stappen per groep

1. Alle verwijzingen zoeken: imports, Hilt, navigatie, manifest, instellingen, Gradle, tests.
2. Vastleggen wat de gebruiker verliest en wat ervoor in de plaats komt.
3. De functie eerst uitzetten met een schakelaar en de app testen.
4. Code, tests, teksten, rechten en bibliotheken samen verwijderen.
5. Build, tests en de vaste controle draaien: opstarten, AIOStreams koppelen, zoeken, afspelen, hervatten.
6. Samenvoegen als één commit per groep, in een eigen branch en pull request.

## Terugweg

De hele groep gaat terug met `git revert <commit van de groep>`. Daarnaast is er de tag `nuvio-baseline` op `268a3bc`, de commit van de audit. Die moet op GitHub staan voordat groep A begint. Daarmee is elk bestand terug te halen met `git checkout nuvio-baseline -- <pad>`. Bij elk onderdeel hieronder staat "revert of tag" voor deze weg.

## Volgorde en voorwaarden

| Groep | Wat | Harde voorwaarde | Fase |
|---|---|---|---|
| A | Supporters, party, afspeelrapporten, Sentry | Geen | 3 |
| B | Plugins en CloudStream | Cookies losgemaakt van `NuvioApplication` | 3 |
| C | Account, Supabase, synchronisatie | Lokale profielen en opstarten werken zonder account, **en de bibliotheekimport is gebouwd en gecontroleerd** | 3 |
| D | Mediaservers | `StreamRepositoryImpl` gesplitst | 3 |
| E | Debrid, cloud, usenet, torrent | Bewezen dat AIOStreams alleen directe links geeft | 3 |
| F | Cinemeta, OpenSubtitles, meerdere addons | TMDB voedt homepage, zoeken en details | 7 |
| G | Oude layouts, iconen, thema's, agenda, collecties | Nieuwe VYRO-schermen klaar | 9 |
| H | Oude playerpanelen en automatische synchronisatie | Nieuwe player getest op een echte tv | 11 |
| I | Trakt, Simkl, MDBList | Voortgang en watchlist volledig lokaal, **en de bibliotheekimport is gebouwd en gecontroleerd** | 9 |

### Bibliotheekimport (voorwaarde voor C en I)

Marijn wil de huidige Nuvio-bibliotheek meenemen naar VYRO. Waar die nu staat (Trakt, Nuvio-account of alleen op de tv) is nog niet beantwoord. Zolang de import niet gebouwd en met de echte bibliotheek gecontroleerd is, wordt er geen code van groep C of groep I verwijderd. Die code kan namelijk de bron van de import zijn.

## Groep A: diensten van Nuvio

### Supporters en lidmaatschap
- **Bewijs:** `data/repository/SupportersRepository.kt` (naam: 3), `ui/screens/settings/SupportersContributorsScreen.kt` (2), `SupporterMembershipPanel.kt` (3), `data/remote/api/SupportersApi.kt`, map `ui/membership` (pakket: 3, main 3), route `SupportersContributors` in `ui/navigation/Screen.kt`.
- **Verlies:** supporterslijst, lidmaatschap en de bijbehorende voordelen.
- **Vervanging:** geen. De licentiepagina blijft en noemt de herkomst.
- **Voorwaarde:** nagaan welke thema's en functies aan lidmaatschap hangen (`ui/theme/SupporterThemeColors.kt`).
- **Terugweg:** revert of tag.

### Samen kijken (party)
- **Bewijs:** `core/party` (pakket: 16, main 15), `ui/screens/party` (pakket: 5), `ui/screens/player/PlayerRuntimeControllerParty.kt`, `PartyRepository` (9). Ongeveer 3.600 regels in de twee mappen.
- **Verlies:** samen tegelijk kijken met anderen.
- **Vervanging:** geen.
- **Voorwaarde:** de haak in de player losmaken.
- **Terugweg:** revert of tag.

### Afspeelrapporten
- **Bewijs:** `data/repository/PlaybackIssueReportRepository.kt` (naam: 3), `data/remote/api/PlaybackIssueReportApi.kt` (3), `data/remote/dto/PlaybackIssueReportDto.kt`.
- **Verlies:** een afspeelprobleem naar Nuvio melden.
- **Vervanging:** lokale foutmelding en Logcat met gemaskeerde URL's.
- **Voorwaarde:** geen.
- **Terugweg:** revert of tag.

### Sentry
- **Bewijs:** `core/diagnostics` (pakket: 2), `SentryInitializer` (2), `data/local/SentrySettingsDataStore.kt` (4), de Sentry-plugin en `libs.sentry.android` in `app/build.gradle.kts`, metadata in `AndroidManifest.xml`.
- **Verlies:** automatische crashrapporten.
- **Vervanging:** lokale logs en de profiler.
- **Voorwaarde:** geen.
- **Terugweg:** revert of tag.

## Groep B: plugins

### Scrapers (plugins)
- **Bewijs:** `app/src/full/java/com/nuvio/tv/core/plugin` en `core/plugin` (pakket: 15, main 12), `PluginManager` (16), `data/local/PluginDataStore.kt` (10), `ui/screens/plugin` (pakket: 1), `app/src/full/java/com/nuvio/tv/di/PluginModule.kt`, `core/server/RepositoryConfigServer.kt`, `core/sync/PluginSyncService.kt`. Ongeveer 5.000 regels, zonder het scherm.
- **Verlies:** extra bronnen die externe code uitvoeren.
- **Vervanging:** AIOStreams.
- **Voorwaarde:** `StreamRepositoryImpl` gebruikt `PluginManager` niet meer.
- **Terugweg:** revert of tag.

### CloudStream-uitbreidingen
- **Bewijs:** `app/src/full/java/com/nuvio/tv/core/plugin/cloudstream`, `app/src/full/java/com/lagradost/cloudstream3`, `ExternalExtensionLoader` (5), 7 bestanden buiten die map importeren `com.lagradost`.
- **Verlies:** CloudStream-uitbreidingen.
- **Vervanging:** AIOStreams.
- **Voorwaarde:** `extensionCookieJar` in `NuvioApplication.kt:92` wordt ook door `ui/screens/player/PlayerMediaSourceFactory.kt` en `core/runtime/PluginRuntimeHooks.kt` (in `app/src/full`) gebruikt. Eerst losmaken.
- **Terugweg:** revert of tag.

## Groep C: account en synchronisatie

Voorwaarde voor alle drie: de bibliotheekimport is gebouwd en gecontroleerd, en de app start en werkt met lokale profielen zonder account. Het risico is hoog, want dit raakt opstarten en profielen.

### Nuvio-account
- **Bewijs:** `core/auth` (pakket: 44, main 28), `AuthManager` (46), `ui/screens/account` (pakket: 6), routes `Account`, `AuthSignIn`, `AuthQrSignIn`, `SyncCodeGenerate`, `SyncCodeClaim`.
- **Verlies:** inloggen bij Nuvio en alles wat aan het account hangt.
- **Vervanging:** lokale profielen.
- **Voorwaarde:** zie boven. `ui/screens/account` bevat ook `ServerConnectionDialogs.kt`, dat bij groep D hoort.
- **Terugweg:** revert of tag.

### Supabase (servers van Nuvio)
- **Bewijs:** `data/remote/supabase` (pakket: 33, main 27), `core/di/SupabaseModule.kt`, `libs.supabase.*` in `app/build.gradle.kts`. Ook agenda, avatars en lidmaatschap gebruiken dit.
- **Verlies:** gegevens op de servers van Nuvio, online avatars en profielachtergronden.
- **Vervanging:** lokale opslag en Room.
- **Voorwaarde:** zie boven.
- **Terugweg:** revert of tag.

### Synchronisatie
- **Bewijs:** `core/sync` (pakket: 39, main 23, ongeveer 6.000 regels), `StartupSyncService` (10), `ProfileSyncService` (7), `AddonSyncService` (6), `WatchProgressSyncService` (9), `LibrarySyncService` (6).
- **Verlies:** bibliotheek, voortgang, profielen en addons delen tussen apparaten.
- **Vervanging:** lokaal opslaan, plus de eenmalige import.
- **Voorwaarde:** zie boven. `core/sync/androidtv` (kanalen op het tv-startscherm) blijft tot anders besloten.
- **Terugweg:** revert of tag.

## Groep D: mediaservers

### Plex, Jellyfin, Emby en Silo
- **Bewijs:** `data/mediaserver` (pakket: 56, main 49, ongeveer 7.500 regels), `core/di/MediaServerModule.kt`, `core/sync/MediaServerSyncService.kt` (3), `ui/screens/settings/MediaServersSettingsScreen.kt`, `ui/screens/player/PlayerRuntimeControllerServer.kt`, `ui/screens/ServerCatalogViewModel.kt`.
- **Verlies:** eigen mediaservers als bron, inclusief hun catalogi en kijkstatus.
- **Vervanging:** AIOStreams via het addonprotocol.
- **Voorwaarde:** `StreamRepositoryImpl` gesplitst. Nagaan of Marijn AIOStreams via de Jellyfin-interface gebruikt: die herkenning zit in `mediabrowser/MediaBrowserProvider.kt`.
- **Terugweg:** revert of tag.

## Groep E: eigen streamers

**Status:** verwijderd in fase 4. Marijn gebruikt AIOStreams met debrid. Resultaten zonder directe link worden nu weggelaten.

Voorwaarde voor alle vier: het is bewezen dat de AIOStreams-configuratie alleen directe links geeft. Geeft die ook torrents zonder debrid (`infoHash`) of usenetlinks (`nzbUrl`), dan speelt de app die nu via de ingebouwde streamers af en mogen die niet weg.

### Eigen debridkoppeling
- **Bewijs:** `core/debrid` (pakket: 30, main 24, ongeveer 2.800 regels), `LocalDebridAvailabilityService` (4), `data/remote/api/RealDebridApi.kt` (4), `ui/screens/settings/DebridSettingsScreen.kt`, `core/server/DebridFormatterConfigServer.kt`.
- **Verlies:** debridaccounts in de app zelf koppelen en eigen streamopmaak.
- **Vervanging:** AIOStreams regelt debrid.
- **Voorwaarde:** zie boven.
- **Terugweg:** revert of tag.

### Cloudbibliotheek
- **Bewijs:** `core/cloud` (pakket: 6, ongeveer 900 regels), `CloudLibraryRepository` (5).
- **Verlies:** eigen cloudbestanden van TorBox en Premiumize bekijken.
- **Vervanging:** geen in de app.
- **Voorwaarde:** zie boven.
- **Terugweg:** revert of tag.

### Usenet
- **Bewijs:** `core/usenet` (pakket: 29, main 22, ongeveer 5.800 regels), `BuiltInUsenetService` (14), `core/di/UsenetModule.kt`, map `native/usenet` met het gedownloade programma, usenetschermen in `ui/screens/settings`, stappen in `.github/workflows/android-release.yml`.
- **Verlies:** rechtstreeks van usenet afspelen met een eigen provider.
- **Vervanging:** links van AIOStreams.
- **Voorwaarde:** zie boven.
- **Terugweg:** revert of tag.

### Torrent
- **Bewijs:** `core/torrent` (pakket: 9, ongeveer 1.000 regels), `TorrentService` (7), `ui/screens/player/TorrentOverlay.kt` (2), `app/libs/lib-nuvio-engine-android-0.1.9.aar`.
- **Verlies:** torrents zonder debrid afspelen en het torrentpaneel.
- **Vervanging:** directe links van AIOStreams.
- **Voorwaarde:** zie boven.
- **Terugweg:** revert of tag.

## Groep F: andere addons

Voorwaarde voor alle drie: TMDB voedt homepage, zoeken en details.

### Cinemeta
- **Bewijs:** standaardaddon in `data/local/AddonPreferences.kt:241` (`getDefaultAddons`).
- **Verlies:** catalogi en metadata van Cinemeta.
- **Vervanging:** TMDB.
- **Voorwaarde:** zie boven.
- **Terugweg:** revert of tag.

### OpenSubtitles
- **Bewijs:** standaardaddon op dezelfde plek in `AddonPreferences.kt`.
- **Verlies:** ondertitels van OpenSubtitles.
- **Vervanging:** ingebedde ondertitels en die van AIOStreams.
- **Voorwaarde:** zie boven, en de AIOStreams-configuratie levert ondertitels als Marijn die nodig heeft.
- **Terugweg:** revert of tag.

### Beheer van meerdere addons
- **Bewijs:** `ui/screens/addon` (pakket: 7, ongeveer 4.400 regels), `AddonPreferences` (5), `AddonRepository` (47), `core/server/AddonConfigServer.kt` (2).
- **Verlies:** zelf addons toevoegen, ordenen en catalogi beheren.
- **Vervanging:** het koppelscherm voor AIOStreams. Instellen via telefoon kan de bestaande webserver hergebruiken.
- **Voorwaarde:** zie boven. Risico is hoog tot TMDB de homepage voedt.
- **Terugweg:** revert of tag.

## Groep G: oude schermen

Voorwaarde voor alle vijf: de nieuwe VYRO-schermen zijn klaar.

### Oude layouts
- **Bewijs:** `ui/screens/home/ClassicHomeContent.kt` (naam: 6), `GridHomeContent.kt` (3), `ModernHomeContent.kt` (6), `domain/model/HomeLayout.kt` (20), `ui/screens/LayoutSelectionScreen.kt` (2), `data/local/LayoutPreferenceDataStore.kt` (53).
- **Verlies:** keuze tussen drie homepage-layouts.
- **Vervanging:** één VYRO-homepage.
- **Voorwaarde:** zie boven. De layoutinstellingen worden op veel plekken gelezen.
- **Terugweg:** revert of tag.

### Extra app-iconen
- **Bewijs:** map `launcher` (pakket: 3), vijf extra `activity-alias`-vermeldingen in `AndroidManifest.xml` (Arctic Blue, Emerald, Rose Gold, Copper, Graphite).
- **Verlies:** keuze van app-icoon.
- **Vervanging:** één VYRO-icoon.
- **Voorwaarde:** zie boven.
- **Terugweg:** revert of tag.

### Extra thema's
- **Bewijs:** `data/local/ThemeDataStore.kt` (naam: 7), `ui/theme/SupporterThemeColors.kt` (2), route `ThemeSettings`.
- **Verlies:** themakeuze.
- **Vervanging:** de donkere VYRO-stijl uit het [designsystem](VYRO_DESIGN_SYSTEM.md).
- **Voorwaarde:** zie boven.
- **Terugweg:** revert of tag.

### Agenda
- **Bewijs:** `core/calendar` (pakket: 6, main 2), `ui/screens/calendar` (pakket: 1), `CalendarRepository` (9), `data/local/CalendarStore.kt`. Ongeveer 2.400 regels in de twee mappen.
- **Verlies:** agenda met komende afleveringen en premières.
- **Vervanging:** geen vastgesteld. Een tabblad "Binnenkort" is alleen een idee.
- **Voorwaarde:** zie boven.
- **Terugweg:** revert of tag.

### Zelfgemaakte collecties
- **Bewijs:** `ui/screens/collection` (pakket: 1, ongeveer 10.000 regels), `CollectionsDataStore` (15), `core/sync/CollectionSyncService.kt` (10).
- **Verlies:** eigen collecties en mappen.
- **Vervanging:** persoonlijke collecties uit de aanbevelingsengine, zonder handmatig beheer.
- **Voorwaarde:** zie boven. TMDB-collecties op detailpagina's blijven.
- **Terugweg:** revert of tag.

## Groep H: oude player

Voorwaarde voor alle drie: de nieuwe player is getest op een echte tv. Het besluit over mpv volgt in dezelfde fase en is geen onderdeel van deze groep.

### Statistieken
- **Bewijs:** `ui/screens/player/PlayerDebugStatsOverlay.kt`.
- **Verlies:** technische cijfers tijdens het afspelen.
- **Vervanging:** badges en de streamlijst.
- **Voorwaarde:** zie boven.
- **Terugweg:** revert of tag.

### Parental guide in de player
- **Bewijs:** `ui/screens/player/ParentalGuideOverlay.kt` (naam: 2), `data/repository/ParentalGuideRepository.kt`.
- **Verlies:** inhoudswaarschuwingen tijdens het afspelen.
- **Vervanging:** leeftijdsadvies op de detailpagina.
- **Voorwaarde:** zie boven.
- **Terugweg:** revert of tag.

### Automatische ondertitelsynchronisatie
- **Bewijs:** `ui/screens/player/autosync` (pakket: 15, main 12) en `audiosync` (pakket: 5), samen ruim 23.000 regels, `SubtitleSyncSidePanel.kt` (2), `AutomaticSubtitleSync` (9), sherpa-onnx in `app/build.gradle.kts` (download en afhankelijkheid).
- **Verlies:** ondertitels automatisch gelijkzetten, ook met spraakherkenning.
- **Vervanging:** handmatige vertraging.
- **Voorwaarde:** zie boven.
- **Terugweg:** revert of tag.

## Groep I: tracking

Voorwaarde voor alle drie: voortgang en watchlist zijn volledig lokaal, en de bibliotheekimport is gebouwd en gecontroleerd. Het risico is hoog: `core.tracking` (pakket: 175, main 110) zit verweven met voortgang, bibliotheek en detailpagina's. `data/trakt`, `data/simkl` en `data/mdblist` tellen samen ruim 15.000 regels, nog zonder de Trakt-bestanden in `data/repository`.

### Trakt
- **Bewijs:** `data/trakt` (pakket: 9, main 7), `core/trakt` (pakket: 9), `data/repository/Trakt*.kt`, `TraktAuthService` (21), `data/remote/api/TraktApi.kt`, sleutels in `app/build.gradle.kts` en in de releaseworkflow.
- **Verlies:** synchronisatie, scrobbelen, lijsten, beoordelingen en reacties van Trakt.
- **Vervanging:** lokale voortgang, watchlist en de eigen engine.
- **Voorwaarde:** zie boven.
- **Terugweg:** revert of tag.

### Simkl
- **Bewijs:** `data/simkl` (pakket: 26, main 18), `SimklAuthRepository` (15).
- **Verlies:** synchronisatie en scrobbelen met Simkl.
- **Vervanging:** lokale voortgang en watchlist.
- **Voorwaarde:** zie boven.
- **Terugweg:** revert of tag.

### MDBList
- **Bewijs:** `data/mdblist` (pakket: 16, main 8), `data/repository/MDBListRepository.kt` (11), `ui/components/MDBListRatingsRow.kt`, `core/di/MdbListModule.kt`.
- **Verlies:** externe beoordelingen en MDBList-lijsten.
- **Vervanging:** de TMDB-score.
- **Voorwaarde:** zie boven.
- **Terugweg:** revert of tag.
