#!/usr/bin/env python3
"""Apply the Canva MJ icon (docs/screenshots/mj-icon-canva.png, 1024px,
black background, white MJ mark, red accent) to every Android density,
adaptive foreground/background/monochrome, splash and repo assets.

The mark is extracted from the black background by unmultiplying
(alpha = max channel), so foreground/monochrome/splash are transparent.
Adaptive foreground keeps the mark inside the 66dp safe zone of 108dp.
"""
from PIL import Image, ImageDraw
import pathlib

ROOT = pathlib.Path(__file__).resolve().parent.parent
SRC = ROOT / "docs/screenshots/mj-icon-canva.png"
RES = ROOT / "app/src/main/res"

src = Image.open(SRC).convert("RGB")
assert src.size == (1024, 1024), src.size

# Extract mark with alpha (unmultiply from black).
px = src.load()
mark = Image.new("RGBA", src.size)
mp = mark.load()
for y in range(1024):
    for x in range(1024):
        r, g, b = px[x, y]
        a = max(r, g, b)
        if a < 16:  # Canva export has near-black noise pixels
            mp[x, y] = (0, 0, 0, 0)
        else:
            mp[x, y] = (r * 255 // a, g * 255 // a, b * 255 // a, a)
bbox = mark.getbbox()
mark_cropped = mark.crop(bbox)
mono_cropped = Image.new("RGBA", mark_cropped.size, (255, 255, 255, 0))
mono_cropped.putalpha(mark_cropped.getchannel("A"))
print("mark bbox", bbox)

def fit(img, canvas, fraction):
    """Center img scaled to fit fraction of a square transparent canvas."""
    out = Image.new("RGBA", (canvas, canvas), (0, 0, 0, 0))
    target = int(canvas * fraction)
    scale = min(target / img.width, target / img.height)
    resized = img.resize((round(img.width * scale), round(img.height * scale)), Image.LANCZOS)
    out.alpha_composite(resized, ((canvas - resized.width) // 2, (canvas - resized.height) // 2))
    return out

def round_mask(img):
    mask = Image.new("L", img.size, 0)
    ImageDraw.Draw(mask).ellipse((0, 0, img.width, img.height), fill=255)
    out = img.convert("RGBA")
    out.putalpha(mask)
    return out

DENSITIES = {"ldpi": 0.75, "mdpi": 1.0, "hdpi": 1.5, "xhdpi": 2.0, "xxhdpi": 3.0, "xxxhdpi": 4.0}
for name, scale in DENSITIES.items():
    folder = RES / f"mipmap-{name}"
    legacy = round(48 * scale)
    adaptive = round(108 * scale)
    src.resize((legacy, legacy), Image.LANCZOS).save(folder / "ic_launcher.png")
    round_mask(src.resize((legacy, legacy), Image.LANCZOS)).save(folder / "ic_launcher_round.png")
    Image.new("RGB", (adaptive, adaptive), (0, 0, 0)).save(folder / "ic_launcher_background.png")
    fit(mark_cropped, adaptive, 0.62).save(folder / "ic_launcher_foreground.png")
    fit(mono_cropped, adaptive, 0.62).save(folder / "ic_launcher_monochrome.png")
    print(name, legacy, adaptive)

# Splash mark (transparent, on black splash background).
nodpi = RES / "drawable-nodpi"
nodpi.mkdir(exist_ok=True)
fit(mark_cropped, 512, 0.78).save(nodpi / "ic_splash_canva.png")

# Repo/store assets.
assets = ROOT / "assets"
src.save(assets / "icon.png")
src.resize((512, 512), Image.LANCZOS).save(assets / "mj-icon-512.png")
src.resize((512, 512), Image.LANCZOS).save(ROOT / "docs/screenshots/icon-512.png")
Image.new("RGB", (1024, 1024), (0, 0, 0)).save(assets / "icon-background.png")
fit(mark_cropped, 1024, 0.62).save(assets / "icon-foreground.png")
fit(mono_cropped, 512, 0.78).save(assets / "mj-icon-monochrome.png")
splash = Image.new("RGB", (1024, 1024), (0, 0, 0))
splash.paste(fit(mark_cropped, 1024, 0.62), (0, 0), fit(mark_cropped, 1024, 0.62))
splash.save(assets / "mj-splash.png")
src.resize((512, 512), Image.LANCZOS).save(assets / "mj-badge.png")
print("done")
