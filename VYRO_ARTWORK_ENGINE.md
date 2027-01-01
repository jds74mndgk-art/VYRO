# VYRO artwork en metadata

Dit document hoort bij onderdeel 5 en 15 van het bouwplan, en bij fase 8. De TMDB-basis en Room komen al in fase 3. Zie ook [designsystem](VYRO_DESIGN_SYSTEM.md), [ontdekken](VYRO_DISCOVERY_ENGINE.md), [architectuur](VYRO_ARCHITECTURE.md), [roadmap](VYRO_ROADMAP.md) en [verwijderplan](VYRO_REMOVAL_PLAN.md).

Paden staan onder `app/src/main/java/com/nuvio/tv/`. Gecontroleerd op commit `268a3bc`.

## Wat er nu is

TMDB zit al in de app, als optionele verrijking die standaard uit staat. VYRO maakt TMDB de hoofdbron.

| Onderdeel | Bestanden | Stand |
|---|---|---|
| Details, cast, afbeeldingen, seizoenen, personen, collecties, discover | `data/remote/api/TmdbApi.kt`, `core/tmdb/TmdbMetadataService.kt`, `core/tmdb/TmdbService.kt` | Aanwezig |
| Aan of uit | `data/local/TmdbSettingsDataStore.kt` | Standaard uit |
| Aantal aanroepen | Detailpagina | Ongeveer zes losse aanroepen per detailpagina, plus één per aanbevolen titel voor afbeeldingen |
| HTTP-cache | `core/di/NetworkModule.kt` | 50 MB. Daarnaast onbegrensde lijsten in het geheugen. Geen database |
| Afbeeldingskeuze | `selectBestLocalizedImagePath` in `TmdbMetadataService.kt` | Alleen op taal en regio |
| Afbeeldingsgegevens | `TmdbImage` in `TmdbApi.kt` | Alleen pad, taal en regio. Breedte, hoogte en stemmen worden niet gelezen |
| Afbeeldingsmaten | `core/tmdb/` | Vast, onder andere w500, w780 en w1280 |
| Coil | `NuvioApplication.kt` | 200 MB schijfcache en een geheugenlimiet per apparaatklasse |
| Eigen keuze | `customPosterUrlPattern` | Alleen een eigen URL-patroon voor posters |
| MDBList-beoordelingen | `data/repository/MDBListRepository.kt` | Vraagt een extra sleutel |

## Hergebruiken, verbeteren en bouwen

Hergebruiken: de TMDB-aanroepen en Coil.

Verbeteren: caching, het aantal aanroepen, de keuze en de maten van beelden.

Nieuw bouwen: TMDB als hoofdbron, een metadatacache in Room en handmatige beeldkeuze per titel.

Verwijderen kan later: MDBList, als onderdeel van verwijdergroep I. De TMDB-score blijft.

## Voorwaarden en sleutel

TMDB is gratis voor niet-commercieel gebruik. De app toont het TMDB-logo en de zin "This product uses the TMDB API but is not endorsed or certified by TMDB." ([TMDB FAQ](https://developer.themoviedb.org/docs/faq)).

De build zet de TMDB-sleutel in de APK. Wie de APK heeft, kan de sleutel eruit halen. Voor eigen gebruik is dat te overzien. Bij openbare releases is het beter dat elke gebruiker een eigen sleutel invoert. De sleutel staat in `local.properties` en nooit in Git.

## Keuzeregels

1. Filter op beeldverhouding en minimale breedte voor de plek.
2. Geef punten voor resolutie, stemmen en taal.
3. Kies voor posters eerst Nederlands, dan Engels, dan tekstloos.
4. Kies voor hero's tekstloos, met een los titellogo.
5. Een eigen keuze van de gebruiker wint altijd.
6. Ontbreekt een beeld, dan volgt een VYRO-vlak met de titel, nooit een uitgerekte poster.

De engine onthoudt de keuze. Hiervoor moet `TmdbImage` ook breedte, hoogte en stemmen lezen. TMDB levert die al mee.

| Plek | Beeld | Maat |
|---|---|---|
| Hero | Backdrop | w1280. Het origineel alleen op 4K-apparaten met genoeg geheugen |
| Brede kaart | Backdrop met logo | w780 |
| Poster | Poster 2:3 | w342 of w500 |
| Cast | Portret | w185 |

## Cache en geheugen

Coil blijft, met de bestaande 200 MB op schijf en de oudste beelden eerst weg.

Vooraf laden doet VYRO alleen voor de volgende hero en de eerstvolgende kaarten in de focusrichting.

Beelden worden op kaartgrootte gedecodeerd. De placeholder is een effen kleur zonder zwaar animerend effect.

## Acceptatie en tests (fase 8)

Fase 8 hangt af van fase 5 en 6.

Klaar als geen beeld uitgerekt is en het geheugen binnen de grens blijft.

Testen: keuzeregels, ontbrekend beeld, volle cache en een lange scrolltest.

Fase 6 hoort hierbij voor het aantal aanroepen: het eerste scherm van een detailpagina laadt met maximaal twee TMDB-aanroepen.

## Open vragen

Welke bewaartermijn staat TMDB toe voor gegevens in de cache?

Moet elke gebruiker een eigen TMDB-sleutel invoeren zodra releases openbaar zijn?
