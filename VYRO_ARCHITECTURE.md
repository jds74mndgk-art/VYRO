# VYRO: architectuur

VYRO is een fork van NuvioTV: een Android TV-app in Kotlin en Compose. Dit document beschrijft de huidige code en de voorgestelde opbouw. De audit is gedaan op commit `268a3bc` (gelijk aan `dev` van NuvioMedia/NuvioTV). Er is nog niets verwijderd.

Zie ook: [verwijderplan](VYRO_REMOVAL_PLAN.md), [roadmap](VYRO_ROADMAP.md), [designsystem](VYRO_DESIGN_SYSTEM.md), [ontdekken](VYRO_DISCOVERY_ENGINE.md), [zoeken](VYRO_SEARCH_ENGINE.md), [artwork](VYRO_ARTWORK_ENGINE.md), [player](VYRO_PLAYER.md), [updates](VYRO_UPDATE_SYSTEM.md) en [ontwikkelen op de Mac](VYRO_MAC_DEVELOPMENT.md).

## Samenvatting

De fork is een goede basis: de player, de sporenkeuze, de voortgang en de updater zijn sterk. De homepage, het zoeken en een deel van de metadata hangen aan andere addons dan AIOStreams. Daarom neemt TMDB eerst die rol over. Pas daarna kan er iets weg.

## Huidige architectuur

De app is één grote module met ongeveer 328.000 regels Kotlin in `app/src/main`. De lagen zijn mappen onder `app/src/main/java/com/nuvio/tv`, geen aparte modules. Niets dwingt dus af dat schermen en afspeelcode gescheiden blijven.

| Laag | Inhoud |
|---|---|
| `ui/` | Schermen, componenten, thema, navigatie |
| `domain/` | Modellen en repository-interfaces |
| `data/` | Addon-, TMDB-, Trakt-, Simkl- en mediaserverclients, lokale opslag |
| `core/` | Player, streams, debrid, torrent, usenet, synchronisatie, lokale webserver |
| `updater/` | Controle, download en installatie van updates (ook in `app/src/full`) |

| Onderwerp | Stand |
|---|---|
| Techniek | Kotlin 2.3.0, Android Gradle Plugin 8.13.2, Gradle 8.13, tv-material 1.1.0-rc01, Hilt, Retrofit, Coil 3.3.0, Navigation Compose 2.8.8 |
| Android | minimaal SDK 24 (Android 7), doel 36 |
| Varianten | `full` (met plugins en updater) en `playstore` (zonder). VYRO begint vanuit `full` |
| Opslag | DataStore en JSON per profiel, geen database |
| Navigatie | Tekstroutes in `ui/navigation/Screen.kt`. De playerroute geeft stream-URL's en headers mee als argument |
| Tests | ongeveer 4.700 unittests, 44 bestanden in `androidTest`, module `:baselineprofile` voor metingen |

Het grootste risico is de omvang van enkele onderdelen:

- `ui/screens/player` telt ruim 82.000 regels.
- `PlayerUiState` heeft ongeveer 180 velden.
- `MetaDetailsScreen` (3.983 regels), `MetaDetailsViewModel` (3.657 regels, ongeveer 30 afhankelijkheden) en `MainActivity` (2.728 regels) doen veel tegelijk.

## Modules en afhankelijkheden

Er zijn drie Gradle-modules: `:app`, `:baselineprofile` en `:ffmpeg-decoder-downmix`. De laatste doet alleen mee met `USE_LOCAL_FFMPEG_DECODER=true`. De echte koppelingen zitten tussen pakketten binnen `:app`.

Telmethode: het aantal `.kt`-bestanden onder `app/src`, buiten de eigen map van het pakket, dat `com.nuvio.tv.<pakket>` importeert. De kolom "alle bronsets" telt ook tests. De kolom "main" telt alleen `app/src/main`. Hoe hoger het getal, hoe later een pakket veilig weg kan.

| Pakket | Alle bronsets | Alleen main | Betekenis |
|---|---:|---:|---|
| `core.tracking` | 175 | 110 | Verweven met voortgang, bibliotheek en detailpagina's |
| `data.mediaserver` | 56 | 49 | Plex, Jellyfin, Emby, Silo |
| `core.tmdb` | 52 | 24 | Blijft en wordt de basis |
| `core.auth` | 44 | 28 | Nuvio-account |
| `core.sync` | 39 | 23 | Synchronisatie van profielen, addons en voortgang |
| `data.remote.supabase` | 33 | 27 | Nuvio-servers |
| `core.debrid` | 30 | 24 | Eigen debridkoppeling |
| `core.usenet` | 29 | 22 | Ingebouwde usenetstreamer |
| `data.simkl` | 26 | 18 | Simkl |
| `core.party` | 16 | 15 | Samen kijken |
| `data.mdblist` | 16 | 8 | Externe beoordelingen |
| `core.plugin` | 15 | 12 | Scrapers en CloudStream |
| `core.server` | 10 | 9 | Instellen via telefoon, deels nodig |
| `core.torrent` | 9 | 9 | Ingebouwde torrentstreamer |

Een belangrijke knoop is `StreamRepositoryImpl`. Die klasse haalt streams op en kent plugins, debrid, usenet en mediaservers rechtstreeks. Ze moet eerst gesplitst worden.

Meegeleverde binaire onderdelen in `app/libs`: een aangepaste Media3-versie, decoders voor AV1, FFmpeg, MPEG-H en IAMF, libass en `nuvio-engine`. Daarnaast gebruikt de build mpv (`mpv-android-lib`) en libdovi voor Dolby Vision. De build downloadt ook een usenetprogramma en sherpa-onnx.

## Analyse AIOStreams

Er is geen aparte AIOStreams-integratie. AIOStreams werkt als gewone Stremio-addon via `data/remote/api/AddonApi.kt`, en dat protocol blijft de basis. De enige specifieke code herkent AIOStreams via de Jellyfin-interface (`data/mediaserver/mediabrowser/MediaBrowserProvider.kt`).

| Onderdeel | Status | Bevinding |
|---|---|---|
| Manifest, catalogus, meta, streams, ondertitels | Herbruikbaar | Algemeen protocol |
| Volgorde van streams | Herbruikbaar | Blijft binnen één addon behouden. De eigen debridkoppeling van de app kan de volgorde veranderen |
| Opslag van de addon-URL | Deels klaar | Versleuteld in de addonlijst en manifestcache. Bibliotheek, kijkvoortgang en HTTP-cache bewaren alleen adressen zonder configuratie (`AddonUrlPrivacy.kt`) |
| Logging | Klaar | `core/logging/Log.kt` toont van een URL alleen de host |
| Certificaten | Klaar | Addonverzoeken controleren het certificaat. Alleen losse ondertitelbestanden accepteren nog elk certificaat |
| Synchronisatie | Verwijderbaar | `core/sync/AddonSyncService.kt` stuurt addon-URL's naar Nuvio bij een ingelogd account |
| `streamData` van AIOStreams | Deels klaar | Alleen gebruikt om foutregels te herkennen. Kwaliteitslabels volgen bij de player |
| Status- en foutregels | Klaar | `AddonStreamSource` haalt ze uit de streamlijst. Zijn er geen streams, dan verschijnt de fout als melding |

Standaard installeert de app Cinemeta en OpenSubtitles (`data/local/AddonPreferences.kt:241`). Homepage en zoeken draaien op catalogi van addons. Zonder Cinemeta blijft vrijwel alleen over wat de AIOStreams van Marijn zelf aan catalogi levert.

Aanpak:

1. `AddonStreamSource` haalt streams op en staat los van `StreamRepositoryImpl`. Een interface komt er pas als er een tweede bron is.
2. Koppelen met de manifest-URL, via QR-code, korte lokale link of handmatig (`AioStreamsConnection`, `AioStreamsLinkServer`). Het manifest wordt gecontroleerd voor opslag.
3. De URL versleutelen met een sleutel uit Android Keystore. Dat patroon bestaat al in `data/simkl/AndroidSimklAuthStorage.kt`.
4. URL's maskeren in logs en foutmeldingen, en certificaten standaard controleren.
5. `streamData` gebruiken als de server het meestuurt (`PROVIDE_STREAM_DATA` op een eigen server). Anders de bestandsnaam, met het label "volgens bestandsnaam".

## Analyse metadata en artwork

TMDB staat sinds fase 3 standaard aan als er een sleutel is ingebouwd. VYRO maakt er de hoofdbron van: de homepage en het zoekscherm stappen over in fase 4 en later.

| Onderdeel | Status | Bevinding |
|---|---|---|
| Details, cast, afbeeldingen, seizoenen, personen, collecties, discover | Herbruikbaar | Aanwezig in `data/remote/api/TmdbApi.kt` |
| Zoeken naar alles, trending, populair, best beoordeeld | Klaar, nog zonder scherm | `TmdbCatalogRepository.kt`, bewaard in Room: lijsten 6 uur vers, zoeken 1 dag, bij storing tot 30 dagen oud |
| Kijkaanbieders en releasedatums voor het filter | Bouwen | Hoort bij fase 5 |
| Aantal aanroepen | Verbeteren | Ongeveer zes per detailpagina, plus één per aanbevolen titel voor afbeeldingen |
| Cache | Verbeteren | 50 MB HTTP-cache en onbegrensde lijsten in het geheugen |
| Afbeeldingskeuze en maten | Verbeteren | Kiest alleen op taal en regio, vaste maten w500, w780 en w1280 |
| Coil | Herbruikbaar | 200 MB schijfcache en een geheugenlimiet |
| Handmatige afbeeldingskeuze | Bouwen | Alleen een eigen poster-URL-patroon bestaat |
| MDBList-beoordelingen | Verwijderbaar | Vraagt een extra sleutel, de TMDB-score blijft |

TMDB is gratis voor niet-commercieel gebruik. De app moet het logo tonen met de zin "This product uses the TMDB API but is not endorsed or certified by TMDB." ([TMDB FAQ](https://developer.themoviedb.org/docs/faq)). De toegestane bewaartermijn is nog niet nagelezen en wordt gecontroleerd voor de cache wordt gebouwd.

De build zet de TMDB-sleutel in de APK, en wie de APK heeft kan hem eruit halen. Voor eigen gebruik is dat te overzien. Bij openbare releases is het beter dat elke gebruiker een eigen sleutel invoert.

Afspelen, zoeken, detailpagina's, sporen en updates zijn per onderwerp uitgewerkt in de documenten hierboven.

## Voorgestelde VYRO-architectuur

VYRO groeit naast de oude code in dezelfde app. Elk nieuw scherm vervangt een oud scherm, en pas daarna verdwijnt het oude. De app blijft zo na elke stap werken.

Ontdekken, details en zoeken delen dezelfde metadata. Kijkgedrag blijft in de lokale database. De updater staat hier los van en praat alleen met GitHub Releases.

| Module | Inhoud | Herkomst |
|---|---|---|
| `:vyro:designsystem` | Tokens, componenten, previews | Nieuw, met bestaande focuscode |
| `:vyro:model` | Titel, persoon, stream, ranglijst, kijkmoment | Nieuw |
| `:vyro:data` | Room, TMDB, AIOStreams-bron, veilige opslag | Deels overgenomen |
| `:vyro:discovery` | Zoeken, aanbevelingen, ranglijsten, artworkkeuze | Nieuw, pure Kotlin, los te testen |
| `:app` | Navigatie, schermen, player, updater | Bestaand, wordt kleiner |

Afhankelijkheden lopen van `:app` naar de VYRO-modules. `:vyro:model` hangt van geen andere module af.

### Catalogi en releases

Marijn wil films zonder digitale, fysieke of tv-release uit de catalogi verbergen. Ontbreken de Nederlandse gegevens, dan telt de Amerikaanse releasedatum of de beschikbaarheid op een streamingdienst. Zoeken toont die films wel, met het label "nu in de bioscoop". Dit hoort bij homepage, zoeken en trends (fasen 5, 7 en 10).

Een tabblad "Binnenkort" (komend en in de bioscoop) is alleen een idee en niet besloten.

## Besluiten

| Keuze | Besluit of voorstel | Waarom |
|---|---|---|
| Ondertitels | Alleen ingebedde en die van AIOStreams | OpenSubtitles is een tweede externe addon |
| Trakt, Simkl, MDBList | Verwijderen, als laatste groep | Niet gevraagd, maar veel code hangt aan `core.tracking` |
| Nuvio-account en synchronisatie | Verwijderen | Anders gaat de AIOStreams-URL bij inloggen naar de servers van Nuvio |
| mpv als tweede engine | Houden tot de test op de eigen tv | Mogelijk nodig voor bestanden die Media3 niet aankan |
| App-id | `app.vyro.tv`, debugversie `app.vyro.tv.debug` | VYRO kan naast Nuvio staan. Na de eerste release ligt dit vast |
| Taal van de interface | Engels | De 37 vertaalmappen hoeven niet mee |
| Doelapparaat | Eerst tv, mobiel later | De app is nu voor tv gebouwd |
| Updates van Nuvio | Uit in fase 2, eigen updater in fase 12 | De app keek standaard naar releases van NuvioMedia/NuvioTV |
| Films zonder thuisrelease | Verbergen in catalogi, wel vindbaar | Voorkeur van Marijn |
| Tabblad "Binnenkort" | Niet besloten | Alleen een idee |
| Huidige bibliotheek | Staat in het Nuvio-account. Importeren na fase 3, voor groep C en I | Marijn wil de Nuvio-bibliotheek meenemen |

## Regels

- Code logt via `com.nuvio.tv.core.logging.Log`, nooit via `android.util.Log`. Alleen de eerste maskeert URL's.
- Schermen praten alleen met interfaces, nooit direct met TMDB, AIOStreams of Media3.
- De playerroute krijgt een interne sessiecode. Stream-URL's en headers blijven in het geheugen.
- Room (`VyroDatabase.kt`) bewaart sinds fase 3 de metadatacache. Geschiedenis, zoekindex en ranglijsten volgen. Bestaande voortgang wordt één keer overgezet.
- Het pakket `com.nuvio.tv` blijft voorlopig staan. Alleen de app-id verandert, want alles hernoemen maakt updates vanuit NuvioTV onnodig lastig.
- Sleutels, tokens en privé-URL's staan nooit in code, tests, logs, schermafbeeldingen of issues.
- Verwijderen gaat alleen volgens het [verwijderplan](VYRO_REMOVAL_PLAN.md), met akkoord per groep.

## Licentie

NuvioTV valt onder GPL-3.0 (`LICENSE`), dus VYRO ook. Bij elke gedeelde APK hoort de broncode van die versie, met behoud van de licentie en vermelding van wijzigingen. Naam en logo van Nuvio gaan eruit. De herkomst en broncode van de aangepaste Media3-bestanden in `app/libs` moeten nog worden uitgezocht.

## Open vragen

- Hoe haalt VYRO de bibliotheek uit het Nuvio-account? De fork heeft geen toegangsgegevens voor de servers van Nuvio.
- Welke linksoorten geeft de AIOStreams van Marijn terug (directe links, `infoHash`, `nzbUrl`)?
- Wat is de bewaartermijn voor TMDB-gegevens, en is TMDB trending wereldwijd of per land?
- Mag de Netflix Top 10-lijst hergebruikt worden?
- Waar komen de aangepaste Media3-bestanden vandaan?
- Bouwt de huidige code op de Mac van Marijn, en slagen alle tests?
