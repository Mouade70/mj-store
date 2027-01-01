# MJ Store Design — v2.1.0 polish

Mouade's phone verdict on v2.0.0 (2027-01-01): boring, unorganized,
inconsistent, no animation, not smooth. v2.1.0 answers each point:

## Motion (spring-first, interruptible, 60fps-minded)
- Tab transitions: directional slide + scale + fade (spring 380/0.95).
- Detail open/close: slide + scale 0.96 + fade, spring 300/0.92.
- Hero: HorizontalPager with page scale/alpha falloff + animated dots.
- Cards/rows/chips/tab items: press-scale spring (0.965, 520/0.78).
- Lists: staggered entrances via LazyColumn animateItem.
- Large titles collapse 34sp -> 25sp as you scroll.
- GET pill morphs size (animateContentSize) and fills with live progress.
- Glass tab bar: animated selected pill + icon scale; content bottom
  padding 132dp so it never overlaps sections (v2.0.0 bug).

## Organized divisions (real catalog mapping, counts 2027-01-01)
Today: hero, From MJ, Trending, then Movies & Video (141), Music & Audio
(233), Developer Tools (56), Customize Your Phone (111), TV Apps (51),
Games (54), Anime (48), Privacy & Security (94), Social (85), Reading (80),
Productivity (217), Education (46), Health & Fitness (45), Browsers (35),
Media (280), Utilities (763), Fresh Finds. Apps shows division rows with
counts + chips + Top Charts; TV is its own tab. Empty sections hide.
Mapping lives in MjSections.kt; Movies = Media film/video subset.

## Fixes from screenshots
- Duplicate "Music / Music": rating line no longer repeats the category.
- Date truncated: shorter kicker (EEEE · d MMM), single line, no wrap.
- Ugly cropped hero screenshots: editorial artwork hero (accent gradient +
  large artwork); only MJ Music uses its real screenshot.
- Dark/boring: light is primary; dark keeps the same tokens, polished.

## Icon v2.1
Original geometric mark inspired by App Store geometry: blue gradient
squircle, white bag from geometric strokes, A/MJ monogram, red handle arc
and crossbar. tools/generate-mj-icon.py regenerates every density,
adaptive foreground/background, monochrome, splash and assets.

---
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

## v3.0.0 — MJ Design System
Stack: Kotlin, Jetpack Compose, Material 3 (technical base only), Custom MJ
Design System (MjDesignSystem.kt), Coil 3 (optimized downsampled WebP,
cache-hit warm-up URLs), Compose Animation (spring, shared/detail/tab
transitions, pager), ProfileInstaller baseline profile.
Apple Editorial + Liquid Glass: glass only on floating chrome (tab bar,
sheets, OTA banner) as layered tint/gradient/hairline custom drawing —
real backdrop blur needs content capture and janks over scrolling lists
on mid-range phones, so it is deliberately not used.
Dynamic theming: Material You dynamic color (API 31+) under MJ red brand.
Icons: original geometric MJ vectors (MjIcons) in Hugeicons/Material
Symbols rounded-outline style — Hugeicons has no official Maven artifact
and the community AAR is 21MB unlicensed; Material Symbols has no Compose
artifact. Lottie: hand-authored mj_logo_animation.json shipped; runtime
not added (0.57MB + appcompat transitive) — Canvas animated logo covers
loading/empty/onboarding at zero cost. Honest tradeoffs, documented.
Icon v3: black/red/white geometric MJ monogram forming a store bag,
adaptive + monochrome + animated splash + in-app animated logo.
Launcher icons cannot animate on Android.
Perf: Coil optimized URLs matching warm-up, sized requests remembered,
profileinstaller, glass without blur, spring press deferred to graphicsLayer.

## v3.1.0 — screenshot fixes + ready-made pieces
Measured tokens in `Mj` (MjTheme.kt): 20dp margin, 34sp title, 22sp
section, 22dp card radius, 58/14dp artwork, tab 64h/32r/16 margin,
GET 32h, 140dp bottom padding on every LazyColumn. Glass is near-opaque
(95%) over a canvas scrim so scrolling text is never readable behind
the tab bar. Hero = artwork only, title below image (no screenshot
text collisions). Light editorial default; dark = layered blue-black.
Icons: Google Material Symbols path data (Apache-2.0). Animation:
Airbnb Lottie runtime (Apache-2.0) + own MJ logo JSON. Images: Coil.
All credits/licenses in CREDITS.md.

Figma design file (measurements reference, 390x844): https://www.figma.com/design/5bGPiiPDNlOYLVptpeM3Dq
Canva icon: `docs/screenshots/mj-icon-canva.png` (1024px) applied to all
mipmap densities, adaptive foreground/background/monochrome (themed
icons), round, alternate theme icons (midnight/sunset/ocean/mint/neon/
gold — Canva MJ silhouette recoloured per theme), splash (black
background, incl. Android 12+ `values-v31`), TV banner, notification
monochrome, Lottie logo asset and repo assets via
`tools/gen_canva_icon.py`. Preview:
`docs/screenshots/mj-icon-canva-preview.png`. Do not rerun
`tools/generate-mj-icon.py` — it regenerates the old v3 bag mark.
