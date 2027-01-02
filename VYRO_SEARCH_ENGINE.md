# VYRO zoeken

Dit document hoort bij onderdeel 6 en onderdeel 13 (zoeken) van het bouwplan, en bij fase 7. Zie ook [ontdekken](VYRO_DISCOVERY_ENGINE.md), [artwork en metadata](VYRO_ARTWORK_ENGINE.md), [architectuur](VYRO_ARCHITECTURE.md), [roadmap](VYRO_ROADMAP.md) en [verwijderplan](VYRO_REMOVAL_PLAN.md).

Paden staan onder `app/src/main/java/com/nuvio/tv/`. Gecontroleerd op commit `268a3bc`.

## Wat er nu is

Het zoeken stuurt de zoekterm naar elke addoncatalogus die zoeken ondersteunt en toont per catalogus een rij.

| Onderdeel | Bestanden | Stand |
|---|---|---|
| Scherm en logica | `ui/screens/search/SearchScreen.kt`, `SearchViewModel.kt` | Bestaand |
| Vertraging en annuleren | `SearchViewModel.kt` | 150 ms voor suggesties, 350 ms voor resultaten |
| Recente zoekopdrachten | `data/local/SearchHistoryDataStore.kt` | Laatste 8 |
| Spraak zoeken | Zoekscherm | Aanwezig |
| Suggesties | `SearchViewModel.kt` | Maximaal 8 titels uit addoncatalogi, als tekst zonder poster of jaar |
| Rangschikking | `suggestionRank` in `SearchViewModel.kt` | Exact, begin van titel, bevat, begin van woord |
| TMDB zoeken | `data/remote/api/TmdbApi.kt` | Series, bedrijven, collecties en trefwoorden. Geen films, personen of alles tegelijk |

## Hergebruiken, verbeteren en bouwen

Hergebruiken: vertraging, annuleren, geschiedenis en spraak.

Verbeteren: suggesties en rangschikking.

Nieuw bouwen: films en series in één lijst, personen, genres, alternatieve titels, typefouten, sorteren, filters en trending titels. De motor wordt vervangen, de bediening blijft bruikbaar.

## De zoekmachine (fase 7, deel 1)

De logica staat in `data/search/` en wordt nog niet door een scherm gebruikt. `SearchEngine.search(tekst, filter)` geeft eerst wat al op het apparaat staat, dan het antwoord van TMDB en daarna hetzelfde antwoord met het bioscooplabel (`SearchHit.release`). Een leeg zoekveld geeft trending films en series, zonder films die thuis nog niet te zien zijn. Het scherm verzamelt met `flatMapLatest` of `collectLatest`, zodat een nieuwe letter de vorige zoekopdracht annuleert.

Typefouten worden opgevangen met een index in het geheugen van populaire en eerder gevonden titels, en door TMDB opnieuw te vragen met een deel van de tekst. Sorteren zit er niet in: het goedgekeurde schermontwerp heeft er geen knop voor.

## Ontwerp

Zoeken toont films, series en personen meteen door elkaar. Filters komen erna en zijn nooit verplicht.

1. Na de eerste letters verschijnen treffers uit de lokale index: geschiedenis, watchlist en eerder geladen titels.
2. Na 250 ms rust volgt één gecombineerde TMDB-zoekopdracht. Een nieuwe letter annuleert de vorige.
3. Resultaten worden ontdubbeld op type en TMDB-nummer en daarna opnieuw gerangschikt.
4. De lijst verspringt niet terwijl de focus erop staat.

| Onderdeel | Ontwerp |
|---|---|
| Relevantie | Tekstovereenkomst 60%, populariteit 20%, beoordeling 10%, eigen smaak 10%. Een exacte titel staat altijd bovenaan |
| Typefouten | TMDB-resultaten plus een lokale index met lettergroepen, getest met een vaste lijst foute zoektermen |
| Titels | Nederlands, Engels, origineel en alternatief |
| Genres | Woorden zoals "thriller" openen een genreresultaat |
| Filters | Alles, films, series, personen |
| Sorteren | Relevantie, populariteit, nieuwste, hoogst beoordeeld |
| Trending | TMDB publiceert geen zoektermen. VYRO toont trending titels en noemt ze ook zo |
| Bediening | Op tv toetsenbord links en resultaten rechts. Een mobiele layout volgt later |

## Films die nog in de bioscoop draaien

Catalogi verbergen films zonder digitale, fysieke of tv-release (TMDB-types 4, 5 en 6). Zoeken verbergt ze niet. Zulke films krijgen in de resultaten een label dat ze in de bioscoop draaien.

Ontbreken de Nederlandse datums, dan geldt de Amerikaanse releasedatum of de beschikbaarheid bij streamingdiensten. De volledige regel staat in [ontdekken](VYRO_DISCOVERY_ENGINE.md#films-die-nog-niet-thuis-te-zien-zijn).

## Acceptatie en tests (fase 7)

Fase 7 hangt af van fase 3, 4 en 6. Na het bouwen volgt verwijdergroep F.

Klaar als een vaste lijst zoektermen, ook met typefouten, de juiste titel bij de eerste vijf resultaten toont.

Testen: rangschikking, annuleren, trage verbinding, bediening en spraak.

Fase 13 heeft als startdoel dat suggesties uit de lokale index binnen 100 ms verschijnen.

## Open vragen

Welk label krijgt een film die nog niet in de bioscoop draait? "In de bioscoop" klopt dan niet. De interfacetaal is Engels, dus ook de Engelse tekst van het label moet nog gekozen worden.

Een tabblad Binnenkort is alleen een idee en niet besloten.
