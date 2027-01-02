# VYRO – wegwijzer voor agents

VYRO is een Android TV-app (Kotlin, Compose), een fork van NuvioTV. Kotlin-pakket: `com.nuvio.tv`.

## Mappen
- `app/` – de app: `src/main` (code), `src/test` (unittests), `src/androidTest` (instrumentatietests)
- `assets/` – logo's en merkbestanden (`assets/brand`)
- `baselineprofile/` – meting voor de baseline profile
- `DV7/` – libdovi-bibliotheken voor Dolby Vision
- `gradle/` – versiecatalogus en wrapper
- `scripts/` – release- en hulpscripts

## Bouwen en testen
- Compileren: `./gradlew :app:compileFullDebugKotlin`
- Installeren op emulator of tv: `./gradlew :app:installFullDebug`
- Unittests: `./gradlew :app:testFullDebugUnitTest`
- Eén groep: `./gradlew :app:testFullDebugUnitTest --tests "com.nuvio.tv.updater.*"`
- Trakt-tests falen zonder `TRAKT_CLIENT_ID` en `TRAKT_CLIENT_SECRET` in `local.properties`

## Documentatie
- Ontwerp en plan: `VYRO_ARCHITECTURE.md`, `VYRO_ROADMAP.md`
- Per onderwerp: `VYRO_PLAYER.md`, `VYRO_SEARCH_ENGINE.md`, `VYRO_DISCOVERY_ENGINE.md`, `VYRO_ARTWORK_ENGINE.md`, `VYRO_DESIGN_SYSTEM.md`, `VYRO_UPDATE_SYSTEM.md`
- Mac-omgeving: `VYRO_MAC_DEVELOPMENT.md`

## Regels
- Geheimen (TMDB-sleutel, tokens, privé-URL's) nooit in code, tests, logs of commits. Zie `local.properties`.
- VYRO-documenten staan in de root; `docs/` is in `.gitignore`.
