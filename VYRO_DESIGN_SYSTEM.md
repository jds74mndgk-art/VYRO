# VYRO designsystem

VYRO krijgt één donkere, filmische stijl voor alle schermen. Dit document hoort bij onderdeel 12 en fase 4 van het bouwplan. Zie ook [architectuur](VYRO_ARCHITECTURE.md), [roadmap](VYRO_ROADMAP.md) en [verwijderplan](VYRO_REMOVAL_PLAN.md).

Paden zonder voorvoegsel staan onder `app/src/main/java/com/nuvio/tv/`. Gecontroleerd op commit `268a3bc`.

## Wat er nu is

| Onderdeel | Bestanden | Stand |
|---|---|---|
| Tokens voor ruimte, vorm en maat | `ui/theme/SpacingTokens.kt`, `ShapeTokens.kt`, `SizeTokens.kt`, `PrimitiveTokens.kt`, `ComponentTokens.kt` | Bruikbaar als technische basis |
| Beweging en focus | `ui/theme/MotionFocusTokens.kt`, `FocusRingStyle.kt` | Focusschaal nu 1,02. Er bestaat een token `reducedMotionScale` |
| Kleur en thema | `ui/theme/Color.kt`, `ThemeColors.kt`, `Theme.kt`, `CustomThemePalette.kt` | Meerdere thema's |
| Lettertype | `ui/theme/Type.kt`, `app/src/main/res/font/` | Inter, DM Sans en Open Sans zijn aanwezig |
| Componenten | `ui/components/`, onder andere `ContentCard.kt`, `HeroCarousel.kt`, `NuvioDialog.kt`, `SidebarNavigation.kt`, `Skeletons.kt`, `ErrorState.kt`, `EmptyScreenState.kt` | Bestaand |
| Glaseffect | `SidebarGlassEffect.kt`, `ui/components/artwork/ArtworkGlass.kt` | Bestaand |
| Previews | Geen `@Preview` gevonden in `ui/` | Ontbreekt |

## Hergebruiken, verbeteren en bouwen

Hergebruiken: de tokenstructuur voor ruimte, vorm en beweging, en de bestaande focuscode.

Verbeteren: kleuren, focusschaal en typografie worden de VYRO-waarden hieronder. VYRO houdt één stijl over. De extra thema's en iconen verdwijnen later (groep G in het verwijderplan).

Nieuw bouwen: de module `:vyro:designsystem` met tokens, componenten en previews, plus een app-icoon en banner.

## Ontwerp

De waarden zijn een eerste voorstel. Ze worden op een tv beoordeeld.

| Token | Voorstel |
|---|---|
| Achtergrond | `#07080C`, verhoogd vlak `#12141C` |
| Tekst | `#F5F6FA`, rustig `#A6ABBA` |
| Accent | Eén verloop van violet `#7C5CFF` naar blauw `#2F9BFF`, alleen voor merk en voortgang |
| Lettertype | Inter. Hero 48 sp, rijtitel 22 sp, tekst 16 sp |
| Ruimte | Stappen van 8 dp, 48 dp veilige marge aan de zijkant |
| Poster | 2:3 met hoeken van 12 dp. Brede kaart 16:9 |
| Focus | Schaal 1,06, lichte rand en schaduw, 150 ms |
| Hero-overgang | Overvloeien in 400 ms, alleen na korte rust in de focus |

Componenten: posterkaart, brede kaart, top 10-kaart, hero, knop, filterchip, rij, dialoog, zijmenu, laadvlak, foutmelding en lege staat.

Het glaseffect komt alleen op kleine, stilstaande vlakken. Op zwakke apparaten wordt het een vlakke kleur.

Elke rij onthoudt de positie. Teruggaan zet de focus op dezelfde kaart.

Voor toegankelijkheid geldt een contrast van minimaal 4,5:1, TalkBack-labels en een instelling voor minder beweging.

Elk component krijgt previews voor rust, focus, laden, fout en lange titels.

Naam en logo van Nuvio gaan eruit. De interface is in het Engels.

## Logo

Marijn heeft op 1 januari 2027 dit logo gekozen als officieel VYRO-logo: [`assets/brand/vyro_logo_original.jpeg`](assets/brand/vyro_logo_original.jpeg). Het is een V met een afspeelpijl, in een verloop van roze-rood via oranje naar geel, op een bijna zwarte achtergrond. Het bestand is 1024 bij 1024 pixels, zonder transparantie.

Stand fase 4: de interface gebruikt de logokleuren (roze-rood, oranje, geel) in een standaardthema "VYRO", met de achtergrond-, tekst- en focuswaarden hierboven. De transparante vectorversie staat in `assets/brand/vyro_logo.svg` en `res/drawable/vyro_logo.xml`; de opstartanimatie is opnieuw gemaakt (`assets/brand/make_vector_logo.py`). Nog open: beoordeling op een echte tv, `:vyro:designsystem` met previews, en de extra thema's verwijderen (groep G).

## Acceptatie en tests (fase 4)

Fase 4 hangt af van fase 2 en kan deels naast fase 3 lopen.

Klaar als alle componenten zijn goedgekeurd op de emulator en op de tv.

Testen: schermafbeeldingstests, focustests, contrast en TalkBack.

## Open vragen

Besloten: de interface volgt de kleuren van het logo in plaats van het violet-blauwe voorstel.

De kleuren, maten en focusschaal moeten nog op een echte tv worden beoordeeld.

Een mobiele variant komt later. Het eerste doelapparaat is de tv.
