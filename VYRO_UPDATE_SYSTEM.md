# VYRO updatesysteem

Dit document hoort bij onderdeel 17 van het bouwplan, en bij fase 2 en 12. Zie ook [Mac-ontwikkeling](VYRO_MAC_DEVELOPMENT.md), [architectuur](VYRO_ARCHITECTURE.md), [roadmap](VYRO_ROADMAP.md) en [verwijderplan](VYRO_REMOVAL_PLAN.md).

## Huidige stand: updater uit

Sinds fase 2 staat de in-app updater in alle VYRO-builds uit:

- De BuildConfig-vlag `FEATURE_IN_APP_UPDATES_ENABLED` is `false` voor de variant `full`, en bleef dat voor `playstore`.
- `AppFeaturePolicy.inAppUpdatesEnabled` leest die vlag.
- `UpdateRepository` weigert contact met GitHub zolang de vlag uit staat.
- `GITHUB_OWNER` en `GITHUB_REPO` wijzen naar `jds74mndgk-art/VYRO` in plaats van `NuvioMedia/NuvioTV`.
- Bij het opstarten annuleert de app geplande updatetaken en wist hij eerder gedownloade update-APK's.
- De update-instellingen staan niet meer op het scherm Over.

De reden: de oude instellingen zouden in een VYRO-build updates van Nuvio aanbieden. De updater gaat pas weer aan in fase 12, als de controles op SHA-256, certificaat, app-id en versionCode bestaan.

`app/src/testFull/java/com/nuvio/tv/updater/UpdatesDisabledTest.kt` bewaakt dat de updater uit staat en niet naar Nuvio wijst. Die test wordt in fase 12 aangepast. De oude situatie is terug te zien op de tag `nuvio-baseline`.

## Wat er nu is

| Onderdeel | Bestanden | Stand |
|---|---|---|
| Releases ophalen, kanaal stabiel of beta | `app/src/full/java/com/nuvio/tv/updater/UpdateRepository.kt`, `app/src/main/java/com/nuvio/tv/updater/ReleaseSelector.kt`, `UpdateChannel.kt` | Herbruikbaar |
| Controle elke 12 uur | `app/src/full/java/com/nuvio/tv/updater/UpdateJobService.kt` | Herbruikbaar |
| APK per processortype, voortgang, releasenotes | `AbiSelector.kt`, `ApkDownloader.kt`, `ui/UpdateDialogs.kt` in dezelfde map | Herbruikbaar |
| Installatie via `PackageInstaller` | `ApkInstaller.kt` | Herbruikbaar |
| Stille installatie op Android 12 en hoger | `UpdatePreferences.kt`, `UpdateJobService.kt` | Bestaat als optie, standaard uit |
| Versievergelijking | `app/src/main/java/com/nuvio/tv/updater/VersionUtils.kt` | Op versienaam |
| SHA-256, certificaat, app-id, minimale Android-versie | Geen | Ontbreekt volledig |
| Releaseworkflow | `.github/workflows/android-release.yml` | Handmatig, met dry-run, draft en publish. Vraagt Trakt- en usenetonderdelen |
| Keuze per variant | `app/src/full/` en `app/src/playstore/` met elk een `AppFeaturePolicy.kt` | `playstore` heeft geen updater |

## Hergebruiken, verbeteren en bouwen

Hergebruiken: releases ophalen, kanalen, APK-keuze, download en installatie.

Verbeteren: vergelijken op versionCode en de releaseworkflow. Trakt- en usenetvereisten gaan eruit.

Nieuw bouwen: de controles vóór installatie, het bestand `vyro-release.json` en een eigen releaseproces.

## Controle vóór installatie

1. Lees `vyro-release.json` uit de release, met versionCode, minimale Android-versie en SHA-256 per APK.
2. Bied alleen een hogere versionCode aan die past bij het apparaat.
3. Download, controleer de SHA-256 en verwijder het bestand bij een verschil.
4. Vergelijk app-id en ondertekencertificaat met de geïnstalleerde VYRO.
5. Geef de APK aan Android. Android toont zelf de bevestiging en weigert een ander certificaat.

Een gewone app kan zichzelf niet altijd stil vervangen. Op Android 12 en hoger kan Android een eigen update soms zonder vraag toestaan. Dat blijft een optie die standaard uit staat, met de normale bevestiging als terugval.

## Releaseproces

Pull request: bouwen, tests, lint en een scan op sleutels en privé-URL's.

Release: handmatig gestart. De workflow controleert versie en tag, bouwt en ondertekent, maakt checksums en releasenotes en zet een conceptrelease klaar. Marijn publiceert.

Ondertekensleutel: nieuw en alleen voor VYRO. De sleutel staat in GitHub Secrets en in twee versleutelde back-ups op verschillende plekken, met het wachtwoord in een wachtwoordmanager. Raakt de sleutel kwijt, dan kunnen bestaande installaties niet meer updaten. `app/build.gradle.kts` heeft nu standaardwaarden voor de ondertekening van Nuvio. Die gaan eruit.

Terugdraaien: een herstelversie krijgt een hogere versionCode, omdat Android niet zomaar teruggaat.

Bij elke APK die gedeeld wordt hoort de broncode van die versie (GPL-3.0).

## Ontwikkelaarsverificatie

Google breidt de [verificatie van Android-ontwikkelaars](https://developer.android.com/developer-verification) in 2027 wereldwijd uit. Voor installatie buiten de Play Store kan dan registratie nodig zijn. Er is een gratis variant voor maximaal 50 apparaten, en installeren via ADB blijft werken. Android TV wordt op de gelezen pagina's niet apart genoemd. Dit wordt in fase 12 opnieuw gecontroleerd. Zie ook de [hulppagina van Google](https://support.google.com/android-developer-console/answer/16561738?hl=en).

## Acceptatie en tests

Fase 2: VYRO-builds bieden geen updates aan en nemen geen contact op met GitHub voor updates.

Fase 12 hangt af van fase 3 en een vastgelegde app-id. Klaar als versie 1 naar versie 2 updatet en een verkeerd certificaat of verkeerde checksum wordt geweigerd.

Testen: afgebroken download, weinig ruimte, lagere versie en geweigerde toestemming. Updaten wordt op de emulator en op de echte tv getest.

## Open vragen

Welke app-id krijgt VYRO? Het voorstel is `app.vyro.tv`. Na de eerste release ligt de app-id vast.

Geldt de ontwikkelaarsverificatie ook voor Android TV?
