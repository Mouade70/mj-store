# MJ Store logo — Canva MJ mark (supersedes v3 below)

Current icon: `docs/screenshots/mj-icon-canva.png` (black background,
white MJ, red accent), applied to every density, adaptive/round/
monochrome, alternate theme icons, splash, TV banner, Lottie asset and
repo assets by `python3 tools/gen_canva_icon.py`. Preview:
`docs/screenshots/mj-icon-canva-preview.png`. The Lottie asset now embeds
the Canva mark with a fade/scale pulse; the Android 12+ splash uses the
Canva bitmap (`ic_splash_canva`, black background) — the old animated-
vector splash is deleted. Everything below describes the retired v3 bag
mark and is kept for history only; do not regenerate from it.

---

# MJ Store logo v3 — identity + animated logo spec (retired)

Preview: `docs/screenshots/mj-icon-v3.png` · Source: `assets/mj-icon.svg` ·
Regenerate everything: `python3 tools/generate-mj-icon.py`

## Mark

Premium black / red / white geometric MJ monogram that **forms the store
bag** (original geometry, App-Store-style stroke construction, no Apple
assets, no blue/purple):

- White rim + left wall + base = the **M**'s outer leg.
- White chevron inside = the **M**'s V; the negative triangle between rim
  and chevron is the **A** counter.
- Red right wall curves under and breaks the base line = the **J** hook.
- Red handle arch + two rivets on the rim complete the bag read.

| Token | Value |
|---|---|
| Background | vertical gradient `#202027` → `#060607` |
| Signal red | `#E8112D` (handle + J only) |
| White | `#FFFFFF` (M / rim) |
| Ink (mark on light) | `#101013`, red unchanged, rivets white |

Rules: clear space = rim height (40/512) on all sides; minimum size 24px
(verified legible at 36px — strokes are 30–42/512); never recolour the J,
never put the white mark on a light background (use the ink variant,
`assets/mj-splash.png` / `drawable/ic_splash.xml`), never add a drop shadow
or outline. Adaptive foreground/monochrome sit at 0.82 scale inside the
108dp canvas so circle/squircle masks never clip the rim or base.

## Animated logo (Lottie)

File: `app/src/main/assets/mj_logo_animation.json`
(mirror: `assets/mj_logo_animation.json`) — hand-authored, 512×512,
60fps, 72 frames = **1.2s**, plays once, ends on the static icon.

| Frames | Time | Motion |
|---|---|---|
| 0–30 | 0–500ms | `bg` squircle settles 94% → 101% → 100% |
| 0–30 | 0–500ms | `bag-walls` trim-draws down the left wall, across the base |
| 6–16 | 100–267ms | `rim` fades in |
| 8–38 | 133–633ms | `handle` trim-draws left foot → arch → right foot |
| 18–42 | 300–700ms | `m-chevron` trim-draws arm → point → arm |
| 26–52 | 433–867ms | `j-hook` trim-draws down the red wall, under into the hook |
| 44–52 | 733–867ms | `rivet-1/2` fade/pop in |
| 52–72 | 867–1200ms | hold on finished mark (safe loop/transition point) |

Easing: cubic-bezier in `(0.36, 0)`, out `(0.22, 1)` (fast-out, soft land).
For a transparent in-app logo (headers, empty states, about screen), hide
or delete the `bg` layer — the mark layers are already centred; on light
surfaces swap white fills/strokes (`rim`, `m-chevron`, `bag-walls`) to
`#101013` and rivets to white, keep red.

### In-app usage (spec only — no Kotlin changed by the icon task)

- Splash → home handoff, onboarding header, About screen: play once at
  96–160dp, `iterations = 1`, then keep the last frame; do not loop.
- Respect reduced-motion / animator-duration scale: if animations are off,
  show the static `mj-icon-512` / vector mark instead.
- Compose (when wired): `rememberLottieComposition(LottieCompositionSpec.Asset("mj_logo_animation.json"))`
  with `animateLottieCompositionAsState(iterations = 1)`; add the Lottie
  Compose dependency only if not already present — the Android 12+ splash
  does **not** need it (see below).

## Splash (no Lottie dependency)

`drawable/ic_splash_animated.xml` is an animated-vector over
`drawable/ic_splash.xml` (ink mark for the light `splash_bg`) with a
`drawable-night/ic_splash.xml` white-mark variant for the black night
background. Named groups/paths (`bag`, `handlePath`, `mPath`, `jPath`,
`rim`) drive a 900ms draw-on/settle matching the Lottie choreography:
bag scales in with overshoot, handle/M/J trim-draw, rim drops in.
Theme already points `windowSplashScreenAnimatedIcon` at it with
`windowSplashScreenAnimationDuration=900`.
