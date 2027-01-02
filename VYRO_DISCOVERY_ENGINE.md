# VYRO ontdekken: homepage, ranglijsten en aanbevelingen

Dit document hoort bij onderdeel 13 (homepage en Nederlandse ranglijsten) en onderdeel 14 van het bouwplan, en bij fase 5, 9 en 10. Zie ook [zoeken](VYRO_SEARCH_ENGINE.md), [artwork en metadata](VYRO_ARTWORK_ENGINE.md), [architectuur](VYRO_ARCHITECTURE.md), [roadmap](VYRO_ROADMAP.md) en [verwijderplan](VYRO_REMOVAL_PLAN.md).

Paden staan onder `app/src/main/java/com/nuvio/tv/`. Gecontroleerd op commit `268a3bc`.

## Wat er nu is

| Onderdeel | Bestanden | Stand |
|---|---|---|
| Homepage | `ui/screens/home/` met `ClassicHomeContent.kt`, `GridHomeContent.kt` en `ModernHomeContent.kt` | Drie layouts op addoncatalogi |
| Verder kijken | `ui/screens/home/HomeViewModelContinueWatching.kt` | Aanwezig |
| Standaardaddons | `data/local/AddonPreferences.kt` | Cinemeta en OpenSubtitles |
| Tv-startscherm | `core/recommendations/TvRecommendationManager.kt`, `ProgramBuilder.kt` | Vult alleen rijen van Android TV. Geen basis voor de engine |
| TMDB-discover | `data/remote/api/TmdbApi.kt` | Films en series, ook met `watch_region` |
| Trending, populair, best beoordeeld, kijkaanbieders | `data/tmdb/TmdbCatalogRepository.kt`, `data/tmdb/FilmReleaseRepository.kt` | Aanwezig sinds fase 3 en 5 |
| Releasedatums | `data/tmdb/FilmReleaseRepository.kt` | Aanwezig sinds fase 5 |

## Hergebruiken, verbeteren en bouwen

Hergebruiken: focusgedrag, hero-overgangen, Verder kijken en de bestaande TMDB-client.

Verbeteren: laden en ontdubbelen. Twee van de drie layouts verdwijnen later.

Nieuw bouwen: gepersonaliseerde rijen, het ranglijstmodel en de aanbevelingsengine (sinds fase 9 in `data/recommend/`).

Cinemeta kan pas weg als TMDB de homepage, het zoeken en de details voedt. Nu blijft zonder Cinemeta vrijwel alleen over wat AIOStreams zelf aan catalogi levert.

## Homepage

| Rij | Bron |
|---|---|
| Top Picks | Aanbevelingsengine |
| Trending in Nederland, Top 10 Nederland | Ranglijstmodel hieronder |
| Verder kijken, Jouw volgende binge | Lokale voortgang |
| Omdat je keek naar | Recente, grotendeels bekeken titel |
| Verborgen parels | Hoge score en weinig stemmen boven een ondergrens |
| Recent toegevoegd | Recente releases via TMDB. AIOStreams heeft geen eigen mediatheek om uit te lezen |
| Hoog gewaardeerd, Iets nieuws ontdekken | Engine met kwaliteits- en variatieregels |
| Persoonlijke collecties | Thema's uit het smaakprofiel |

De schakelaar Alles, Films, Series filtert de hele pagina. Een titel staat hooguit in één gewone rij. Verder kijken en de top 10 mogen wel overlappen.

## Films die nog niet thuis te zien zijn

Marijn wil films zonder digitale, fysieke of tv-release in catalogi verbergen. Dit kwam na het bouwplan.

TMDB kent de releasetypes 1 (première), 2 (beperkte bioscooprelease), 3 (bioscoop), 4 (digitaal), 5 (fysiek) en 6 (tv). Een film verschijnt in catalogi als er een datum van type 4, 5 of 6 is die niet in de toekomst ligt.

Ontbreken de Nederlandse datums, dan valt VYRO terug op de Amerikaanse releasedatum of op beschikbaarheid bij streamingdiensten (watch providers).

Zoeken toont zulke films wel, met een label dat ze in de bioscoop draaien. Zie [zoeken](VYRO_SEARCH_ENGINE.md).

Een tabblad Binnenkort voor verwachte films en films in de bioscoop is alleen een idee. Daarover is niets besloten.

Sinds fase 5 doet `data/tmdb/FilmReleaseRepository.kt` dit met één aanroep per film. Het antwoord blijft in de database. Een film die nog niet thuis te zien is, wordt na een dag opnieuw nagekeken. Films ouder dan twee jaar tellen zonder aanroep als thuis te zien. Ontbreken de gegevens van een recente film, dan blijft die uit de rijen.

## Rijen in de code (fase 5)

`data/home/HomeSources.kt` beschrijft de rijen als ingebouwde bron, zodat laden, bladeren en focus hetzelfde blijven. `data/home/HomeCatalogs.kt` vult ze vanuit TMDB. Zonder TMDB-sleutel blijven de catalogi van de addons staan.

| Rij | Bron nu |
|---|---|
| Top Picks | TMDB-aanbevelingen bij de zes laatst bekeken titels. Zonder kijkgeschiedenis recente titels met een hoge score |
| Trending in Nederland | TMDB-populariteit van titels die nu op een Nederlandse streamingdienst staan. Geen echte Nederlandse ranglijst, die komt in fase 10 |
| Trending | TMDB-weeklijst, wereldwijd |
| Populair | TMDB-populariteit, zonder nieuws, soaps en talkshows |
| Binnenkort te streamen | Films met een datum voor thuis, daarna films in de bioscoop zonder datum |

Voor de schakelaar Alles, Films, Series bestaat `HomeMode`. Elke stand levert eigen rijen via `vyroHome(mode)`.

## Nederlandse ranglijsten

Elke ranglijst heeft een vast model: land, periode, type, plaats, bron, datum en het label "geverifieerd" of "VYRO-score".

| Bron | Gebruik | Label |
|---|---|---|
| TMDB trending, per dag en week | Basis voor Trending Now. Voor zover bekend wereldwijd, niet per land | VYRO-score |
| TMDB discover voor Nederland | Beschikbaarheid in Nederland meewegen | VYRO-score |
| [Netflix Top 10 Nederland](https://www.netflix.com/tudum/top10/es/netherlands) | Wekelijks, alleen als hergebruik toegestaan blijkt | Geverifieerd, alleen Netflix |

Een dag- of maandlijst "Top 10 Nederland" is dus een eigen VYRO-score met een zichtbare uitleg. VYRO schraapt geen websites en omzeilt geen toegang. De maandlijst ontstaat uit daglijsten die de app zelf bewaart en is pas na een maand compleet.

## Aanbevelingen

De engine rekent op het apparaat, zonder AI-dienst. TMDB krijgt alleen de titels te zien die VYRO er opzoekt. Kijkgedrag blijft in de bestaande kijkgeschiedenis.

| Signaal | Effect |
|---|---|
| 90% of meer gekeken | Sterk positief |
| Opnieuw gekeken | Sterk positief |
| Zelf hoog of laag beoordeeld | Sterk positief of negatief |
| Op watchlist gezet | Positief |
| Binnen 10 minuten gestopt en niet hervat | Licht negatief |
| Vaak getoond, nooit geopend | Tijdelijk lager |

Oudere signalen wegen minder. De halveringstijd is als start 90 dagen. Een mislukte stream telt nooit als stoppen.

| Deel van de score | Startgewicht |
|---|---|
| Genres, thema's en periode | 35% |
| Acteurs en regisseurs | 20% |
| Gelijkenis volgens TMDB | 20% |
| Kwaliteit, gecorrigeerd voor weinig stemmen | 15% |
| Populariteit in Nederland | 10% |

Variatie: maximaal drie titels met hetzelfde hoofdgenre achter elkaar, en ongeveer één op de tien titels buiten de vaste smaak.

Herhaling: bekeken titels vallen weg. Getoonde titels zakken enkele dagen.

Nieuwe gebruiker: drie tot vijf titels kiezen, of starten met kwaliteit en trending.

Elke rij kan uitleggen waarom een titel er staat. De gebruiker kan het profiel bekijken en wissen, en het bijhouden uitzetten.

VYRO heeft geen gegevens van andere kijkers. De aanbevelingen van TMDB vervangen collaboratief filteren. De gewichten zijn startwaarden. Vaste testprofielen bewaken dat een wijziging de uitkomst verbetert.

### In de code (fase 9, deel 1)

Nog niet aangesloten op de homepage: de rijen en de schermen volgen apart.

| Bestand in `data/recommend/` | Taak |
|---|---|
| `TasteSignals.kt` | Maakt van kijkgeschiedenis, bibliotheek en beoordelingen één mening per titel |
| `RecommendationEngine.kt` | Smaakprofiel, score, reden en variatie. Zonder netwerk of opslag |
| `TasteStore.kt` | Beoordelingen, getoonde titels, wisdatum en aan/uit, in een eigen bestand per profiel |
| `Recommender.kt` | Haalt de gegevens op en geeft de lijst: `recommend()`, `taste()`, `rate()`, `onShown()`, `onOpened()`, `clear()`, `setEnabled()` |

Elk profiel staat los van de andere. Elke opslagactie noemt het profiel, en wisselt het profiel tijdens het laden, dan telt de geschiedenis niet mee. Het antwoord noemt het profiel waar het bij hoort.

Wissen vergeet de smaak, niet de kijkgeschiedenis. Bekeken titels komen niet terug als suggestie.

Kandidaten komen uit de TMDB-aanbevelingen bij de acht sterkste titels, populair in Nederland, wereldwijd trending, goed beoordeelde titels en het werk van zes favoriete makers. Nederland telt twee keer zo zwaar als wereldwijd. Losse thema's (TMDB-trefwoorden) tellen nog niet mee, alleen genres en periode. Films die nog niet thuis te zien zijn vallen weg.

## Acceptatie en tests

| Fase | Klaar als | Testen |
|---|---|---|
| 5, homepage | De homepage werkt zonder Cinemeta en de focus verspringt niet tijdens laden | Ontdubbeling, D-padnavigatie, opstart- en scrollmeting |
| 9, aanbevelen | Testprofielen krijgen duidelijk verschillende, niet-herhalende rijen, ook offline | Vaste profielen, nieuwe gebruiker, grote geschiedenis, snelheid |
| 10, Nederlandse trends | Elke lijst toont bron, datum en soort | Normaliseren, uitval van een bron, verouderde gegevens |

Fase 5 hangt af van fase 3 en 4, fase 9 van 3 en 5, en fase 10 van 5 en 9. Na fase 9 volgen de verwijdergroepen G en I.

## Open vragen

Beperkt TMDB trending zich tot een regio?

Mag de Netflix-lijst worden hergebruikt?

Hoe lang mogen TMDB-gegevens bewaard worden? Dit wordt nagelezen voordat de cache gebouwd wordt.

Komt er een tabblad Binnenkort?

Geldt het filter op releasetype ook voor Verder kijken, de watchlist en de ranglijsten? En wat gebeurt er met een film zonder bioscoop- en thuisdatum?
