# MJ Design System v5

Single source of truth: `Mj` tokens + `MjLayout` in
`app/src/main/java/mj/store/ui/MjTheme.kt`. Screens reference tokens,
never raw dp/sp literals.

## Tokens
- Spacing: 4 / 8 / 12 / 16 / 20 / 24 / 32 / 40 dp; page margin 16dp.
- Type (Inter, OFL, SF-tuned metrics): 32 display / 28 title /
  22 section / 18 subhead / 15 body / 13 caption / 12 footnote.
  Large titles collapse 28 → 22 on scroll.
- Radii: 8 / 12 / 16 / 20 (cards) / 24 / 28 (sheets, detail artwork) / pill.
- Artwork: 40 / 48 / 56 (rows) / 72 (hero wide) / 104 (detail);
  hero art band 128dp compact, 152dp wide; screenshots 216×384.
- Navigation bar 64dp, rail 88dp, minimum touch target 48dp
  (GET pill stays 32dp visual inside a 48dp hit area).
- MJ red accent, blue links, no purple, glass only on floating chrome,
  light/dark/dynamic color, RTL throughout.

## Adaptive layout (`MjLayout`, computed in `MjRoot`)
- Compact (<600dp): floating glass bottom bar; content bottom padding =
  bar 64 + gap 14 + navigation-bar inset + 24 + OTA banner height when
  visible, so content never hides under chrome. Detail (no tab bar)
  pads only for the safe area.
- Medium (600–839dp): navigation rail + centered content max 840dp,
  2-column grids (3 for small cards).
- Expanded (≥840dp): navigation rail + centered content max 1040dp,
  3-column grids (4 for small cards).
- Grids use `mjGridItems` inside each screen's LazyColumn; Today
  section rails become grids when wide. Tab/detail transitions flip
  direction in RTL.

## Accessibility
- `pressScale(label, role, selected)` on every pressable: TalkBack name,
  Button/Tab/RadioButton/Checkbox roles, selected state on tabs/chips.
- Settings toggles are whole-row `Role.Switch`; headings on large
  titles/section headers; artwork decorative inside labeled rows;
  rating lines merge into one spoken summary; 48dp targets everywhere.
