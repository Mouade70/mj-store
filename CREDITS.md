# Credits — ready-made open-source pieces

MJ Store uses licensed, ready-made components instead of hand-drawing
everything. This file credits each piece actually shipped in the app,
with its license. Checked 2027-01-01.

## Icons — Material Symbols (Google)

- What: outlined 24px icons (calendar_month, grid_view, sports_esports,
  live_tv, search, library_books, movie, music_note, code, palette,
  chevron_left, chevron_right, star, download, favorite, ios_share,
  refresh, close, check, delete, open_in_new, shopping_bag), embedded as
  SVG path data in `MjIcons.kt` and tinted at the use site.
- Source: https://github.com/google/material-design-icons
  (`symbols/web/<name>/materialsymbolsoutlined/<name>_24px.svg`)
- License: Apache License 2.0 — https://www.apache.org/licenses/LICENSE-2.0
  (Google's Material Symbols guide states the Apache 2.0 licensing;
  attribution is welcomed by Google but not required.)

## Animation — Lottie for Android (Airbnb)

- What: `com.airbnb.android:lottie-compose` 6.7.1 renders the shipped
  `mj_logo_animation.json` (MJ's own logo animation asset) in loading,
  empty and onboarding states.
- Source: https://github.com/airbnb/lottie-android
- License: Apache License 2.0.
- Note: no third-party LottieFiles animation is bundled — per-asset
  licensing there varies, so only MJ's own animation ships. The runtime
  is the ready-made piece.

## Images — Coil 3

- What: `io.coil-kt.coil3:coil-compose` / `coil-network-okhttp` load,
  downsample, crossfade and cache all catalog artwork.
- Source: https://github.com/coil-kt/coil
- License: Apache License 2.0.

## UI toolkit — Jetpack Compose & Material 3 (Google / AndroidX)

- What: Compose UI, Material 3 components, Compose Animation (springs,
  pager, transitions), activity/lifecycle/core AndroidX libraries.
- Source: https://developer.android.com/jetpack/compose
- License: Apache License 2.0.

## Networking — OkHttp (Square)

- What: catalog/release HTTP, DNS-over-HTTPS fallback.
- Source: https://github.com/square/okhttp
- License: Apache License 2.0.

## Store engine — Orion Store (RookieEnough)

- What: MJ Store is a fork of Orion Store; the catalog, download,
  install and update engine keeps its original attribution in source.
- Source: https://github.com/RookieEnough/Orion-Store
- License: GPL-3.0 (see `LICENSE`). MJ Store as a whole is GPL-3.0;
  the Apache-2.0 pieces above are compatible with that.

## Not used

- Hugeicons free icons are MIT-licensed, but there is no official
  Android/Compose artifact; rather than embed an unvetted community AAR,
  MJ Store uses Material Symbols above. No Hugeicons assets ship.

- Inter Variable font — SIL Open Font License 1.1 (docs/Inter-OFL.txt). SF Pro-style typography; Apple SF fonts are not redistributable in Android APKs.
- Catalog sources: Guardian Project, microG and IzzyOnDroid F-Droid repositories (app metadata/icons from their public indexes).
