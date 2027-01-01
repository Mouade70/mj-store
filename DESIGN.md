# MJ Store Design — iOS 26 / App Store inspired (original)

Skills applied: REA (evidence-first audit of shipped fork; source available so no binary REA, no protected assets copied), Apple Design HIG (Liquid Glass only on floating chrome, 44pt targets, clarity/deference/depth), Copy Any UI (tokens: 20dp margins, 34sp large title, 56dp rows/44dp+ artwork, white/black canvas), Frontend Design Taste + UI/UX Design System (semantic tokens, states), Open UI Interactions (spring tab/search, interruptible), Spec-Driven (acceptance below), Diagnosing Bugs (catalog repro first).

## Tokens
- Canvas light #FFFFFF / grouped #F5F5F7; dark #000000 / #1C1C1E. Ink #1D1D1F / #F5F5F7. Accent MJ red #E31B23, link blue #0071E3. No purple. No emoji icons.
- Radius: cards 22dp, artwork 14dp (squircle-ish), pills 999. Margin 20dp. Large title 34sp bold, section 22sp bold, body 15sp, caption 12sp grey.
- Glass: floating tab bar + search circle only — translucent surface, 0.5dp hairline border, soft shadow. Content cards solid.

## Structure (Apple Store pattern, original assets/copy)
Today (editorial hero + collections) · Apps (charts/list) · Search (glass circle) · Library/Updates · Settings. Legacy Orion tabs (PC/TV/Orbit/Relay/Magisk/Dev) removed from primary navigation.
Detail: large artwork, GET pill, screenshots row, info list. States: skeleton, empty with retry, error with retry — never fake apps.

## Acceptance
Apps load from real catalog or honest error+retry; OTA points to Mouade70/mj-store; no Orion branding in UI; icon geometric MJ; light+dark; no overlap at 360-430dp.
