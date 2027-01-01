# MJ Store Design v2.0.0 — UI rebuilt from zero

Mouade, 2027-01-01: delete everything Orion made and its UI, keep only the
engine/core, design everything ours with MJ identity.

## Deleted (Orion UI, not reskinned)
All 28 old screen files in `com.orion.store.ui` except the engine state
holder: About, AiChat, ApkInstall, Common, Community, Detail, Games, Gate,
Guide, Inspect, MagiskScreen, MyApps, OrbitScreen, PaletteMaker, Palettes,
Pixel, PixelGrids, RelayScreen, Root, Settings, Sheets, StoreScreen, Sweep,
Swipe, Symbols, Theme, Wrapped, WrappedShareStudio, Xtra.
Also deleted: CacheCleaner + CacheCleanerOverlay (accessibility overlay UI),
OrionAi + LocalLlm (Orion AI), Orion web-migration import, cloud identity
backup and leaderboard sync in the view model.

## Kept core (engine only)
Catalog fetch/parse/cache/mirrors (`data/`), download service, install
ladder (system/Shizuku/Dhizuku/root/wireless ADB in `platform/`),
update detection, OTA against `Mouade70/mj-store` releases only,
`MainViewModel` as state/engine orchestration (no screens), GPL-3.0
attribution in README/LICENSE/docs, catalog data from the public
Orion-Data feed (no MJ catalog exists yet — documented, not hidden).

## New MJ UI (`mj.store.ui`, first line of code)
- MjTheme: tokens — canvas #F5F5F7 / #000, ink #1D1D1F, MJ red #E31B23,
  link blue #0071E3, no purple, 20dp margins, 34sp large title, 22sp
  section, 58dp chart artwork / 14dp squircle radius, 22dp cards, pills.
- MjIcons: original geometric line icons, 24dp grid, 1.8 stroke. No emoji.
- MjStoreUi: floating Liquid Glass tab bar (glass only on chrome),
  GET/OPEN/UPDATE pills with live download %, chart rows, honest
  loading/empty/error states with retry.
- MjScreens: Today editorial hero cards (real screenshots/icons) +
  From MJ + Trending charts + Fresh Finds; Apps/Games with category
  chips and numbered Top Charts; Search with glass field and trending;
  Library with downloads, updates, favorites, installed, MJ settings.
- MjDetail: glass back/favorite/share, 118dp artwork, stats card,
  Preview screenshots, About, Information, uninstall, similar apps.
- MjInstallActivity: new MJ installer sheet over the kept install engine.
- MjFeatured: MJ Music inside MJ Store — real icon/screenshots, GET
  downloads the verified v5.8.1 APK from Mouade70/mj-music releases.

Skills: REA (evidence-first audit; source available, no protected assets
copied), Apple Design HIG (Liquid Glass on floating chrome only, 44dp
targets, clarity/deference/depth), Copy Any UI (measured tokens above),
Frontend Design Taste + UI/UX Design System (semantic tokens, states),
Open UI Interactions (spring tab/detail transitions, interruptible).
RTL/Arabic via Compose layout direction; light primary, dark supported.
