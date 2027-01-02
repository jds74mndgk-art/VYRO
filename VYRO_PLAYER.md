# VYRO player

Dit document hoort bij onderdeel 4, 8 en 16 van het bouwplan, en bij fase 11. Zie ook [architectuur](VYRO_ARCHITECTURE.md), [roadmap](VYRO_ROADMAP.md), [verwijderplan](VYRO_REMOVAL_PLAN.md) en [designsystem](VYRO_DESIGN_SYSTEM.md).

Paden staan onder `app/src/main/java/com/nuvio/tv/`. Gecontroleerd op commit `268a3bc`.

## Wat er nu is

De Media3-basis is een aangepaste versie van 1.8.0 in `app/libs`, die de standaardbibliotheken vervangt. Een Media3-update is daardoor geen simpele versiewijziging. mpv is de tweede engine.

| Onderdeel | Bestanden (in `ui/screens/player/` tenzij anders) | Stand |
|---|---|---|
| Engine en decoders | `app/libs`, `core/player/` | Dolby Vision, AV1, FFmpeg-audio en libass |
| MediaSession, beeldfrequentie, hervatten | `SafeMediaSessionPlayer.kt`, `PlayerRuntimeControllerAfrPreflight.kt` en andere | Aanwezig |
| Bron wisselen | `switchToSourceStream`, onder andere gebruikt in `PlayerRuntimeControllerSourceFallback.kt` | Bewaart de positie en zet de sporen opnieuw op |
| Automatisch kiezen | `data/local/PlayerSettingsDataStore.kt` | `FIRST_STREAM` bestaat, standaard is `MANUAL` |
| Automatische fallback | `PlayerRuntimeControllerSourceFallback.kt` | Staat standaard uit. Standaard 15 seconden en maximaal 3 bronnen. Alleen voor automatisch gekozen bronnen en alleen vóór het eerste beeld |
| Verlopen link | `PlayerRuntimeControllerExpiredLinkRefresh.kt` | Link verversen bestaat |
| Werkelijke kwaliteit | `PlayerMediaInfo.kt`, `PlayerBadges.kt` | De eerste leest het actieve formaat. De tweede mengt dat met bestandsnamen |
| Audiotaal | `PlayerRuntimeControllerInitialization.kt` | Standaard `DEVICE`. `ORIGINAL` bestaat via TMDB en valt bij een onbekende taal terug op de apparaattaal |
| Ondertitels | `SubtitleSelectionOverlay.kt`, `SubtitleSdhFilter.kt` | Taal volgt de systeemtaal. Geforceerde ondertitels en SDH-filter staan standaard aan |
| Voorkeur per titel | `data/local/TrackPreferenceDataStore.kt` | Aanwezig |
| Automatische synchronisatie | `PlayerRuntimeControllerAutomaticSubtitleSync.kt`, `audiosync/`, `autosync/` | Spraakherkenning, ruim 21.000 regels plus sherpa-onnx |
| Interface | `PlayerScreen.kt`, `PlayerUiState.kt`, `PlayerRuntimeController*.kt` | Interface en engine lopen door elkaar |

De player telt ruim 82.000 regels en is het grootste risico in het project.

## Hergebruiken, verbeteren en bouwen

Hergebruiken: engine, sporenkeuze, hervatten, bronwissel, handmatige vertraging en de ondertitels van AIOStreams (via het addonprotocol, de enige externe bron).

Verbeteren: de standaardtalen, de fallback en de badges.

Nieuw bouwen: de interface met drie functies en de `PlaybackSession`-interface.

Verwijderen kan later (groep H): statistieken, party, parental guide, uitgebreide synchronisatie en automatische ondertitelsynchronisatie. mpv blijft tot de test op de eigen tv.

## Gebouwd (fase 11, interface)

De balk heeft play/pauze, Geluid, Ondertiteling en Info (bij series ook Afleveringen en Volgende). Panelen rechts staan in `VyroPlayerPanels.kt`; bronkeuze zit onder Info. Het pauzescherm toont kwaliteitsbadges (`VyroPlayerLabels.kt`). Snelheid, beeldverhouding, hoofdstukken, schijftitels, enginewissel, externe speler, statistieken, ondertitelopmaak behalve grootte, geluidsversterking en middenmix zitten niet meer in het menu. De oude schermcode staat nog in de map en kan met groep H weg.

## Interface

Naast afspelen, pauzeren en spoelen zijn er drie functies: audio, ondertitels en streams.

| Plek | Inhoud |
|---|---|
| Linksboven | Titel, bij series ook seizoen en aflevering |
| Rechtsboven | Maximaal vier badges, bijvoorbeeld 4K, Dolby Vision, Atmos en 5.1 |
| Onder | Voortgangsbalk en drie knoppen |
| Rechts | Eén paneel tegelijk, terwijl de video doorloopt |

Ondertitels aan of uit, spoor, vertraging en grootte staan in hetzelfde paneel.

Er komt een `PlaybackSession`-interface tussen scherm en engine met alleen status, positie, sporen, streams en commando's. De oude en nieuwe interface kunnen daardoor tijdelijk naast elkaar bestaan, zodat vergelijken op een echte tv mogelijk is. De playerroute krijgt een interne sessiecode. Stream-URL's en headers blijven in het geheugen.

## Badges

| Bewijs | Weergave |
|---|---|
| Actief videoformaat of audiospoor meldt het | Badge in beeld |
| Alleen de bestandsnaam of AIOStreams meldt het | Alleen in de streamlijst, als "volgens bron" |
| De tv of ontvanger ondersteunt het niet | Geen badge. Dolby Vision dat als HDR10 speelt, heet HDR10 |

Nu wordt Atmos uit codec of labeltekst afgeleid en meldt `PlayerMediaInfo.kt` geen HDR10+. VYRO toont die twee pas als de decoder of het formaat ze bevestigt.

## Audio en ondertitels

| Instelling | VYRO |
|---|---|
| Originele audio | `ORIGINAL` als standaard |
| Originele taal onbekend | Eerst het standaardspoor van het bestand |
| Ondertiteltaal | Vast Engels, aan te passen |
| Geforceerde ondertitels, SDH herkennen, uitzetten, vertraging | Behouden |
| Voorkeur per titel | Behouden, ook na een bronwissel |
| Automatisch synchroniseren | Vervalt. Handmatige vertraging volstaat |

Volgorde voor ondertitels: de keuze voor deze titel, volledig Engels ingebed, volledig Engels van AIOStreams, Engels SDH, anders geen. Geforceerde Engelse ondertitels tellen niet als volledige ondertiteling.

## Streams en fallback

1. VYRO start de eerste afspeelbare stream in de volgorde van AIOStreams.
2. Start die niet binnen de tijdslimiet, dan volgt de volgende. Startvoorstel: 15 seconden en maximaal drie pogingen.
3. Daarna stopt het en toont VYRO de streamlijst met een duidelijke fout.
4. Valt een stream halverwege weg, dan probeert VYRO eerst dezelfde opnieuw. Daarna volgt één andere bron vanaf dezelfde positie.
5. Bij een wissel kiest VYRO de sporen opnieuw op taal en type, niet op volgnummer. Bij een andere versie van de film kan de positie iets verschillen.
6. Een verlopen link wordt eerst ververst. Een handmatig gekozen stream wisselt nooit ongevraagd.

Status- en foutregels van AIOStreams verschijnen als melding, niet als afspeelbare stream. De app leest het veld `streamData` nu niet. VYRO gebruikt het als de server het meestuurt, en anders de bestandsnaam met het label "volgens bestandsnaam".

Logregels mogen geen volledige stream- of addon-URL bevatten.

## Acceptatie en tests (fase 11)

Fase 11 hangt af van fase 3 en 4 en van de fysieke tv. Na fase 11 volgt groep H en een besluit over mpv.

Klaar als een streamwissel positie en taalkeuze behoudt en elke badge op het actieve formaat berust.

Testen: een set testbestanden met Dolby Vision, HDR10, Atmos, 5.1, meerdere talen, verlopen en kapotte links. De emulator kan streamwissel, sporen en hervatten testen met eenvoudige bestanden. Dolby Vision, HDR, Atmos en 4K alleen op de echte tv.

## Open vragen

Welke linksoorten geeft de AIOStreams van de eigenaar terug? Sinds groep E speelt de app alleen directe links af: resultaten met alleen `infoHash` of `nzbUrl` worden weggelaten.

Is mpv nodig voor bestanden die Media3 niet aankan?

Wat is de herkomst en broncode van de aangepaste Media3-bestanden in `app/libs`?
