# VYRO: roadmap

Elke fase eindigt met een werkende app en akkoord van Marijn. De groepen A tot en met I staan in het [verwijderplan](VYRO_REMOVAL_PLAN.md). Zie ook de [architectuur](VYRO_ARCHITECTURE.md).

| Fase | Onderwerp | Status |
|---|---|---|
| 0 | Audit | Klaar |
| 1 | Architectuur en verwijderplan | Bezig |
| 2 | Mac en emulator | Bezig |
| 3 | Lichte basis en AIOStreams | Niet begonnen |
| 4 | Designsystem | Niet begonnen |
| 5 | Homepage | Niet begonnen |
| 6 | Detailpagina's | Niet begonnen |
| 7 | Zoeken | Niet begonnen |
| 8 | Artwork | Niet begonnen |
| 9 | Ontdekken en aanbevelen | Niet begonnen |
| 10 | Nederlandse trends | Niet begonnen |
| 11 | Player | Niet begonnen |
| 12 | Updates | Niet begonnen |
| 13 | Prestaties en afronding | Niet begonnen |

Van Marijn nodig: een gratis TMDB-sleutel voor fase 3, en in fase 3 de AIOStreams-URL, die Marijn zelf in de app invoert en nergens deelt.

## Fase 0: audit

- **Doel:** weten wat er is.
- **Taken:** repository lezen, koppelingen tellen, externe voorwaarden nagaan.
- **Afhankelijk van:** niets.
- **Klaar als:** Marijn het plan goedkeurt. Dat is gebeurd.
- **Testen:** geen, er is geen code gewijzigd.

## Fase 1: architectuur en verwijderplan

- **Doel:** besluiten vastleggen in de repository.
- **Taken:** de documenten schrijven in de hoofdmap (Git negeert `docs/`): [architectuur](VYRO_ARCHITECTURE.md), [verwijderplan](VYRO_REMOVAL_PLAN.md), deze roadmap, [designsystem](VYRO_DESIGN_SYSTEM.md), [ontdekken](VYRO_DISCOVERY_ENGINE.md), [zoeken](VYRO_SEARCH_ENGINE.md), [artwork](VYRO_ARTWORK_ENGINE.md), [player](VYRO_PLAYER.md), [updates](VYRO_UPDATE_SYSTEM.md) en [ontwikkelen op de Mac](VYRO_MAC_DEVELOPMENT.md). Tag `nuvio-baseline` zetten.
- **Afhankelijk van:** fase 0.
- **Klaar als:** elke te verwijderen functie een bewijs, vervanging en terugweg heeft.
- **Testen:** controleren dat bestandsnamen en verwijzingen kloppen.

## Fase 2: Mac en emulator

- **Doel:** lokaal bouwen, testen en installeren.
- **Taken:** [omgeving op de Mac en de emulator](VYRO_MAC_DEVELOPMENT.md) inrichten, debugondertekening zonder sleutelbestand, eerste metingen, updates van Nuvio uitzetten in VYRO-builds.
- **Afhankelijk van:** fase 1 en toegang tot de Mac van Marijn.
- **Klaar als:** een schone kloon met de gedocumenteerde stappen bouwt en start op de emulator.
- **Testen:** bestaande unittests draaien en bekende fouten vastleggen als beginpunt.

## Fase 3: lichte basis en AIOStreams

- **Doel:** een kleinere app waarin AIOStreams veilig werkt.
- **Taken:** nieuwe app-id en naam, `StreamRepositoryImpl` splitsen, AIOStreams-bron en koppelscherm, versleutelde opslag, gemaskeerde logs, TMDB-basis en Room. De huidige Nuvio-bibliotheek van Marijn importeren en controleren. Daarna de groepen A tot en met E, elk met akkoord. Groep C begint pas als de import gecontroleerd is.
- **Afhankelijk van:** fase 2, de TMDB-sleutel, de AIOStreams-configuratie op het eigen apparaat en het antwoord op de vraag waar de bibliotheek nu staat (Trakt, Nuvio-account of alleen op de tv).
- **Klaar als:** koppelen, zoeken, starten en hervatten werkt, de bibliotheek is overgezet, en geen privé-URL staat in logs, back-ups of Git.
- **Testen:** protocoltests met nagemaakte antwoorden, migratie- en importtest, vaste controle na elke groep.

## Fase 4: designsystem

- **Doel:** één stijl voor alle schermen.
- **Taken:** tokens, componenten, focusgedrag, navigatie, previews, app-icoon en banner. Zie het [designsystem](VYRO_DESIGN_SYSTEM.md).
- **Afhankelijk van:** fase 2. Kan deels naast fase 3.
- **Klaar als:** alle componenten goedgekeurd zijn op emulator en tv.
- **Testen:** schermafbeeldingstests, focustests, contrast en TalkBack.

## Fase 5: homepage

- **Doel:** hero en rijen op TMDB in plaats van addoncatalogi.
- **Taken:** hero, rijen, Alles/Films/Series, ontdubbelen, Verder kijken aansluiten, lege en offline toestand. Films zonder digitale, fysieke of tv-release verbergen. Zonder Nederlandse gegevens telt de Amerikaanse releasedatum of de beschikbaarheid op een streamingdienst.
- **Afhankelijk van:** fasen 3 en 4.
- **Klaar als:** de homepage zonder Cinemeta werkt, focus niet verspringt tijdens laden en geen film zonder thuisrelease in een catalogusrij staat.
- **Testen:** ontdubbeling, D-padnavigatie, releasefilter met ontbrekende gegevens, opstart- en scrollmeting.

## Fase 6: detailpagina's

- **Doel:** rustige, complete pagina met weinig aanroepen.
- **Taken:** stapsgewijs laden, gecombineerde TMDB-aanroep, cast, personenpagina, seizoenen, vergelijkbare titels.
- **Afhankelijk van:** fasen 3 en 4.
- **Klaar als:** het eerste scherm met maximaal twee TMDB-aanroepen laadt en elke acteur te openen is.
- **Testen:** ontbrekende velden, lange titels, teruggaan naar de juiste plek.

## Fase 7: zoeken

- **Doel:** direct, gemengd en vergevingsgezind zoeken.
- **Taken:** de [zoekmachine](VYRO_SEARCH_ENGINE.md) bouwen. Films zonder thuisrelease blijven vindbaar, met het label "nu in de bioscoop". Daarna groep F.
- **Afhankelijk van:** fasen 3, 4 en 6.
- **Klaar als:** een vaste lijst zoektermen, ook met typefouten, de juiste titel bij de eerste vijf toont.
- **Testen:** rangschikking, annuleren, trage verbinding, bediening, spraak en het bioscooplabel.

## Fase 8: artwork

- **Doel:** scherp en passend beeld op elke plek.
- **Taken:** de [artwork-engine](VYRO_ARTWORK_ENGINE.md) bouwen, met eigen keuze per titel.
- **Afhankelijk van:** fasen 5 en 6.
- **Klaar als:** geen beeld uitgerekt is en het geheugen binnen de grens blijft.
- **Testen:** keuzeregels, ontbrekend beeld, volle cache, lange scrolltest.

## Fase 9: ontdekken en aanbevelen

- **Doel:** rijen die bij de smaak van de kijker passen.
- **Taken:** signalen opslaan, score, variatie, uitleg en wissen. Zie de [ontdekmotor](VYRO_DISCOVERY_ENGINE.md). Daarna groepen G en I. Groep I alleen als de bibliotheekimport gebouwd en gecontroleerd is.
- **Afhankelijk van:** fasen 3 en 5.
- **Klaar als:** testprofielen duidelijk verschillende, niet herhalende rijen krijgen, ook offline.
- **Testen:** vaste profielen, nieuwe gebruiker, grote geschiedenis, snelheid.

## Fase 10: Nederlandse trends

- **Doel:** dag-, week- en maandlijsten met eerlijke labels.
- **Taken:** ranglijstmodel, TMDB-bronnen, voorwaarden van officiële lijsten nagaan, bronnen instelbaar maken. Het releasefilter uit fase 5 geldt ook voor de lijsten.
- **Afhankelijk van:** fasen 5 en 9.
- **Klaar als:** elke lijst bron, datum en soort toont.
- **Testen:** normaliseren, uitval van een bron, verouderde gegevens.

## Fase 11: player

- **Doel:** minimale interface op de bestaande Media3-engine.
- **Taken:** `PlaybackSession`, nieuwe [interface](VYRO_PLAYER.md), badges, standaardtalen, fallback. Daarna groep H en een besluit over mpv.
- **Afhankelijk van:** fasen 3 en 4, en de fysieke tv.
- **Klaar als:** bij een streamwissel positie en taalkeuze behouden blijven en elke badge op het actieve formaat berust.
- **Testen:** testbestanden met Dolby Vision, HDR10, Atmos, 5.1, meerdere talen, verlopen en kapotte links.

## Fase 12: updates

- **Doel:** veilig updaten via GitHub.
- **Taken:** de [eigen updater](VYRO_UPDATE_SYSTEM.md) bouwen, ondertekensleutel en back-ups maken, workflows aanpassen, ontwikkelaarsverificatie van Google nagaan.
- **Afhankelijk van:** fase 3 en een vastgelegde app-id.
- **Klaar als:** versie 1 naar 2 updatet, en een verkeerd certificaat of verkeerde checksum geweigerd wordt.
- **Testen:** afgebroken download, weinig ruimte, lagere versie, geweigerde toestemming.

## Fase 13: prestaties en afronding

- **Doel:** een stabiele eerste release.
- **Taken:** knelpunten meten en oplossen, baseline profile vernieuwen, teksten, licentiepagina en documentatie afronden.
- **Afhankelijk van:** alle fasen.
- **Klaar als:** de prestatiedoelen op de eigen tv gehaald zijn.
- **Testen:** volledige testronde, twee uur afspelen, standby, netwerkuitval en toegankelijkheid.

## Prestatiedoelen

Dit zijn startdoelen. Fase 2 meet de huidige waarden, daarna worden de doelen zo nodig bijgesteld.

| Meting | Startdoel |
|---|---|
| Koude start tot bruikbare homepage met cache | Onder 2,5 seconden |
| Trage beelden tijdens scrollen | Onder 5% |
| Zoeksuggesties uit de lokale index | Onder 100 ms |
| Detailpagina uit cache | Onder 300 ms |
| Geheugengroei na 30 minuten bladeren | Geen blijvende groei |

## Nog niet besloten

- Een tabblad "Binnenkort" (komend en in de bioscoop) is alleen een idee en staat in geen fase.
