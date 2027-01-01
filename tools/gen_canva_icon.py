#!/usr/bin/env python3
"""Apply the Canva MJ icon (docs/screenshots/mj-icon-canva.png, 1024px,
black background, white MJ mark, red accent) to EVERY icon surface:

- legacy launcher + round PNGs in all mipmap densities
- adaptive background/foreground/monochrome PNGs in all densities
  (mipmap-anydpi-v26 + v33 XML point at these; monochrome = themed icons)
- alternate theme icons (midnight/sunset/ocean/mint/neon/gold): the Canva
  MJ silhouette recoloured per theme over each theme's gradient background,
  as drawable-nodpi mark PNGs + drawable/ic_icon_<theme>_fg.xml bitmap
  wrappers + mipmap-anydpi-v26 adaptive XML + legacy mipmap layer-lists.
  Their monochrome layer points at the Canva monochrome mipmap, NOT the
  old v3 vector (that was why the old icon still showed on the phone when
  an alternate alias / themed icons were active).
- drawable/ic_launcher_monochrome.xml: bitmap wrapper over the Canva
  monochrome mipmap (notification small icon uses this resource).
- splash: drawable-nodpi/ic_splash_canva.png + ic_splash.xml,
  drawable-night/ic_splash.xml and ic_splash_logo.xml bitmap wrappers.
  ic_splash_animated.xml (animated-vector over the old v3 mark) is removed;
  values-v31/themes.xml points the Android 12+ splash at ic_splash_canva.
- TV banner (drawable/tv_banner.xml -> ic_splash_logo).
- repo assets (icon/512/badge/foreground/background/monochrome/splash,
  mj-icon.svg with the raster embedded, mj_logo_animation.json Lottie with
  the mark embedded) and docs/screenshots/icon-512.png.
- composite verification sheet docs/screenshots/mj-icon-canva-preview.png.

The mark is extracted from the black background by unmultiplying
(alpha = max channel), so foreground/monochrome/splash are transparent.
Adaptive foreground fit is 0.52 of the 108dp canvas (mark ~56dp tall),
inside the 66dp safe zone, so circle masks never clip the M/J feet.
(0.62 filled 93% of the visible 72dp area and clipped at circle corners.)
tools/generate-mj-icon.py (old v3 bag mark) must NOT be run again: it
would overwrite all of this with the old icon.
"""
import base64
import io
import json
import pathlib

from PIL import Image, ImageDraw, ImageFont

ROOT = pathlib.Path(__file__).resolve().parent.parent
SRC = ROOT / "docs/screenshots/mj-icon-canva.png"
RES = ROOT / "app/src/main/res"
CHANGED = []


def save(img, path):
    path.parent.mkdir(parents=True, exist_ok=True)
    img.save(path)
    CHANGED.append(str(path.relative_to(ROOT)))


def write(path, text):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(text)
    CHANGED.append(str(path.relative_to(ROOT)))


src = Image.open(SRC).convert("RGB")
assert src.size == (1024, 1024), src.size

# --- extract mark + white/red masks (unmultiply from black) ----------------
px = src.load()
mark = Image.new("RGBA", src.size)          # full-colour mark, transparent bg
white_mask = Image.new("L", src.size)       # alpha of the white M/J strokes
red_mask = Image.new("L", src.size)         # alpha of the red accent
mp, wp, rp = mark.load(), white_mask.load(), red_mask.load()
for y in range(1024):
    for x in range(1024):
        r, g, b = px[x, y]
        a = max(r, g, b)
        if a < 16:  # Canva export has near-black noise pixels
            mp[x, y] = (0, 0, 0, 0)
            wp[x, y] = rp[x, y] = 0
        else:
            mp[x, y] = (r * 255 // a, g * 255 // a, b * 255 // a, a)
            wp[x, y] = min(r, g, b)                    # white part
            rp[x, y] = max(0, r - max(g, b))           # red accent part
bbox = mark.getbbox()
mark_cropped = mark.crop(bbox)
white_cropped = white_mask.crop(bbox)
red_cropped = red_mask.crop(bbox)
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


def hex_rgb(h):
    return tuple(int(h[i:i + 2], 16) for i in (1, 3, 5))


def recoloured(mark_hex, accent_hex, size=432, fraction=0.52):
    """Canva MJ silhouette in theme colours (accent may be a gradient tuple)."""
    def layer(mask, colour):
        if isinstance(colour, tuple):  # diagonal gradient
            grad = Image.new("RGB", mask.size)
            gp = grad.load()
            c0, c1 = hex_rgb(colour[0]), hex_rgb(colour[1])
            for yy in range(mask.height):
                for xx in range(mask.width):
                    t = (xx + yy) / max(1, mask.width + mask.height - 2)
                    gp[xx, yy] = tuple(round(c0[i] + (c1[i] - c0[i]) * t) for i in range(3))
            out = grad.convert("RGBA")
        else:
            out = Image.new("RGBA", mask.size, hex_rgb(colour) + (255,))
        out.putalpha(mask)
        return out
    img = layer(white_cropped, mark_hex)
    img.alpha_composite(layer(red_cropped, accent_hex))
    return fit(img, size, fraction)


# --- default icon: every density -------------------------------------------
DENSITIES = {"ldpi": 0.75, "mdpi": 1.0, "hdpi": 1.5, "xhdpi": 2.0, "xxhdpi": 3.0, "xxxhdpi": 4.0}
for name, scale in DENSITIES.items():
    folder = RES / f"mipmap-{name}"
    legacy, adaptive = round(48 * scale), round(108 * scale)
    save(src.resize((legacy, legacy), Image.LANCZOS), folder / "ic_launcher.png")
    save(round_mask(src.resize((legacy, legacy), Image.LANCZOS)), folder / "ic_launcher_round.png")
    save(Image.new("RGB", (adaptive, adaptive), (0, 0, 0)), folder / "ic_launcher_background.png")
    save(fit(mark_cropped, adaptive, 0.52), folder / "ic_launcher_foreground.png")
    save(fit(mono_cropped, adaptive, 0.52), folder / "ic_launcher_monochrome.png")
    print(name, legacy, adaptive)

ADAPTIVE = """<?xml version="1.0" encoding="utf-8"?>
<!-- MJ Store Canva icon: full-bleed black background, white MJ + red accent
     foreground inside the safe zone, Canva monochrome for themed icons. -->
<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@mipmap/ic_launcher_background" />
    <foreground android:drawable="@mipmap/ic_launcher_foreground" />
    <monochrome android:drawable="@mipmap/ic_launcher_monochrome" />
</adaptive-icon>
"""
for folder in ("mipmap-anydpi-v26", "mipmap-anydpi-v33"):
    for name in ("ic_launcher.xml", "ic_launcher_round.xml"):
        write(RES / folder / name, ADAPTIVE)

# Monochrome drawable (notification small icon + any drawable reference):
# was the old v3 vector; now the Canva silhouette mipmap.
write(RES / "drawable/ic_launcher_monochrome.xml", """<?xml version="1.0" encoding="utf-8"?>
<!-- Canva MJ monochrome silhouette (themed icons / notification small icon).
     Bitmap over the per-density monochrome mipmap; the old v3 vector mark
     that used to live here is gone. -->
<bitmap xmlns:android="http://schemas.android.com/apk/res/android"
    android:src="@mipmap/ic_launcher_monochrome"
    android:gravity="fill" />
""")

# --- alternate theme icons --------------------------------------------------
# theme: (bg gradient start, bg gradient end, mark colour, accent colour)
THEMES = {
    "midnight": ("#1E1B3A", "#05050A", "#FFFFFF", "#E8112D"),
    "sunset":   ("#FFB347", "#FF2E7E", "#FFFFFF", "#101013"),
    "ocean":    ("#00D2B4", "#0049E6", "#FFFFFF", "#E8112D"),
    "mint":     ("#E8FFF4", "#B5F5D6", "#0B0B0D", "#E8112D"),
    "neon":     ("#2A0B5E", "#0A0118", "#00F0FF", "#FF2BD6"),
    "gold":     ("#2B2416", "#0B0906", ("#FFE9A8", "#C8922B"), ("#FFE9A8", "#C8922B")),
}
theme_marks = {}
for theme, (bg0, bg1, mark_c, accent_c) in THEMES.items():
    # background gradient vector (unchanged colours, rewritten for the record)
    write(RES / f"drawable/ic_icon_{theme}_bg.xml", f"""<?xml version="1.0" encoding="utf-8"?>
<vector xmlns:android="http://schemas.android.com/apk/res/android" xmlns:aapt="http://schemas.android.com/aapt"
    android:width="108dp" android:height="108dp" android:viewportWidth="108" android:viewportHeight="108">
    <path android:pathData="M0,0h108v108h-108z">
        <aapt:attr name="android:fillColor">
            <gradient android:type="linear" android:startX="0" android:startY="0" android:endX="108" android:endY="108" android:startColor="{bg0}" android:endColor="{bg1}" />
        </aapt:attr>
    </path>
</vector>
""")
    # foreground: Canva MJ silhouette recoloured for the theme (432px nodpi)
    fg = recoloured(mark_c, accent_c)
    theme_marks[theme] = fg
    save(fg, RES / f"drawable-nodpi/ic_icon_{theme}_mark.png")
    write(RES / f"drawable/ic_icon_{theme}_fg.xml", f"""<?xml version="1.0" encoding="utf-8"?>
<!-- Canva MJ mark recoloured for the {theme} alternate icon. -->
<bitmap xmlns:android="http://schemas.android.com/apk/res/android"
    android:src="@drawable/ic_icon_{theme}_mark"
    android:gravity="fill" />
""")
    # adaptive (API 26+) incl. Canva monochrome for themed icons
    write(RES / f"mipmap-anydpi-v26/ic_launcher_{theme}.xml", f"""<?xml version="1.0" encoding="utf-8"?>
<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@drawable/ic_icon_{theme}_bg" />
    <foreground android:drawable="@drawable/ic_icon_{theme}_fg" />
    <monochrome android:drawable="@mipmap/ic_launcher_monochrome" />
</adaptive-icon>
""")
    # legacy (pre-API 26) layer-list
    write(RES / f"mipmap/ic_launcher_{theme}.xml", f"""<?xml version="1.0" encoding="utf-8"?>
<layer-list xmlns:android="http://schemas.android.com/apk/res/android">
    <item android:drawable="@drawable/ic_icon_{theme}_bg" />
    <item android:drawable="@drawable/ic_icon_{theme}_fg" />
</layer-list>
""")

# --- splash + TV banner ------------------------------------------------------
save(fit(mark_cropped, 512, 0.68), RES / "drawable-nodpi/ic_splash_canva.png")
SPLASH_WRAPPER = """<?xml version="1.0" encoding="utf-8"?>
<!-- Canva MJ splash mark (transparent, on the black splash background).
     Replaces the old v3 vector mark. -->
<bitmap xmlns:android="http://schemas.android.com/apk/res/android"
    android:src="@drawable/ic_splash_canva"
    android:gravity="fill" />
"""
write(RES / "drawable/ic_splash.xml", SPLASH_WRAPPER)
write(RES / "drawable-night/ic_splash.xml", SPLASH_WRAPPER)
write(RES / "drawable/ic_splash_logo.xml", SPLASH_WRAPPER)
animated = RES / "drawable/ic_splash_animated.xml"
if animated.exists():  # animated-vector over the old v3 mark; splash now uses the Canva bitmap
    animated.unlink()
    CHANGED.append(str(animated.relative_to(ROOT)) + " (deleted)")
write(RES / "drawable/tv_banner.xml", """<?xml version="1.0" encoding="utf-8"?>
<!-- Android TV launcher banner (320 x 180 dp): Canva MJ mark on black. -->
<layer-list xmlns:android="http://schemas.android.com/apk/res/android">
    <item>
        <shape android:shape="rectangle">
            <size android:width="320dp" android:height="180dp" />
            <gradient android:angle="270" android:startColor="#202027" android:endColor="#060607" />
        </shape>
    </item>
    <item android:width="120dp" android:height="120dp" android:gravity="center" android:drawable="@drawable/ic_splash_logo" />
</layer-list>
""")

# --- repo assets -------------------------------------------------------------
assets = ROOT / "assets"
save(src, assets / "icon.png")
save(src.resize((512, 512), Image.LANCZOS), assets / "mj-icon-512.png")
save(src.resize((512, 512), Image.LANCZOS), ROOT / "docs/screenshots/icon-512.png")
save(Image.new("RGB", (1024, 1024), (0, 0, 0)), assets / "icon-background.png")
save(fit(mark_cropped, 1024, 0.52), assets / "icon-foreground.png")
save(fit(mono_cropped, 512, 0.78), assets / "mj-icon-monochrome.png")
splash = Image.new("RGB", (1024, 1024), (0, 0, 0))
splash.paste(fit(mark_cropped, 1024, 0.62), (0, 0), fit(mark_cropped, 1024, 0.62))
save(splash, assets / "mj-splash.png")
save(src.resize((512, 512), Image.LANCZOS), assets / "mj-badge.png")

# mj-icon.svg: Canva raster embedded (the mark is a raster design, not vectors)
buf = io.BytesIO()
src.resize((512, 512), Image.LANCZOS).save(buf, "PNG")
b64 = base64.b64encode(buf.getvalue()).decode()
write(assets / "mj-icon.svg", f"""<?xml version="1.0" encoding="UTF-8"?>
<!-- MJ Store Canva icon (black background, white MJ, red accent), raster
     embedded from docs/screenshots/mj-icon-canva.png by
     tools/gen_canva_icon.py. Replaces the old v3 vector mark. -->
<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 512 512" width="512" height="512">
  <image width="512" height="512" href="data:image/png;base64,{b64}"/>
</svg>
""")

# mj_logo_animation.json: Lottie with the Canva mark embedded, gentle
# scale breathing so the in-app logo loops seamlessly (old v3 bag is gone).
buf = io.BytesIO()
fit(mark_cropped, 512, 0.82).save(buf, "PNG")
b64 = base64.b64encode(buf.getvalue()).decode()
ease_out = {"x": [0.22], "y": [1.0]}
ease_in = {"x": [0.36], "y": [0.0]}
lottie = {
    "v": "5.7.4", "fr": 60, "ip": 0, "op": 72, "w": 512, "h": 512,
    "nm": "mj-logo-animation-canva", "ddd": 0,
    "assets": [{"id": "mj-canva", "w": 512, "h": 512, "u": "",
                "p": f"data:image/png;base64,{b64}", "e": 1}],
    "layers": [{
        "ddd": 0, "ind": 1, "ty": 2, "nm": "mj-canva-mark", "refId": "mj-canva",
        "sr": 1, "ao": 0, "ip": 0, "op": 72, "st": 0, "bm": 0,
        "ks": {
            "o": {"a": 1, "k": [
                {"i": ease_out, "o": ease_in, "t": 0, "s": [0]},
                {"i": ease_out, "o": ease_in, "t": 18, "s": [100]},
                {"i": ease_out, "o": ease_in, "t": 60, "s": [100]},
                {"t": 72, "s": [0]}]},
            "r": {"a": 0, "k": 0},
            "p": {"a": 0, "k": [256, 256, 0]},
            "a": {"a": 0, "k": [256, 256, 0]},
            "s": {"a": 1, "k": [
                {"i": ease_out, "o": ease_in, "t": 0, "s": [88, 88, 100]},
                {"i": ease_out, "o": ease_in, "t": 24, "s": [100, 100, 100]},
                {"i": ease_out, "o": ease_in, "t": 48, "s": [96, 96, 100]},
                {"t": 72, "s": [88, 88, 100]}]},
        },
    }],
}
# Opacity fades back out and scale returns to its start value, so the
# UI's IterateForever loop pulses seamlessly instead of jumping.
lottie_text = json.dumps(lottie) + "\n"
write(ROOT / "app/src/main/assets/mj_logo_animation.json", lottie_text)
write(assets / "mj_logo_animation.json", lottie_text)

# --- composite verification preview -----------------------------------------
def gradient(size, c0, c1):
    img = Image.new("RGB", (size, size))
    d = ImageDraw.Draw(img)
    a, b = hex_rgb(c0), hex_rgb(c1)
    for i in range(size * 2):
        t = i / (size * 2 - 1)
        d.line([(i, 0), (0, i)], fill=tuple(round(a[j] + (b[j] - a[j]) * t) for j in range(3)))
    return img


def masked(img, shape):
    """Crop centre 72/108 (launcher visible area) and apply mask shape."""
    s = img.width
    c = s // 6
    img = img.crop((c, c, s - c, s - c)).resize((s, s), Image.LANCZOS).convert("RGBA")
    mask = Image.new("L", (s, s), 0)
    d = ImageDraw.Draw(mask)
    if shape == "circle":
        d.ellipse((0, 0, s, s), fill=255)
    else:
        d.rounded_rectangle((0, 0, s, s), radius=int(s * 0.28), fill=255)
    img.putalpha(mask)
    return img


S = 432
default_comp = Image.new("RGBA", (S, S), (0, 0, 0, 255))
default_comp.alpha_composite(fit(mark_cropped, S, 0.52))
mono_comp = Image.new("RGBA", (S, S), (38, 38, 44, 255))  # themed-icon tint bg
mono_comp.alpha_composite(fit(mono_cropped, S, 0.52))
tiles = [
    ("Adaptive squircle", masked(default_comp, "squircle")),
    ("Adaptive circle", masked(default_comp, "circle")),
    ("Round legacy", round_mask(src.resize((S, S), Image.LANCZOS))),
    ("Themed mono", masked(mono_comp, "squircle")),
]
for theme, (bg0, bg1, _m, _a) in THEMES.items():
    comp = gradient(S, bg0, bg1).convert("RGBA")
    comp.alpha_composite(theme_marks[theme])
    tiles.append((theme.capitalize(), masked(comp, "squircle")))
splash_tile = Image.new("RGBA", (S, S), (0, 0, 0, 255))
splash_tile.alpha_composite(fit(mark_cropped, S, 0.68))
tiles.append(("Splash", splash_tile))

cols, tile, pad, label_h = 4, 300, 36, 44
rows = (len(tiles) + cols - 1) // cols
sheet_w = pad + cols * (tile + pad)
sheet_h = 120 + rows * (tile + label_h + pad) + 300
sheet = Image.new("RGB", (sheet_w, sheet_h), (238, 238, 240))
d = ImageDraw.Draw(sheet)
fb = "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf"
d.text((pad, 32), "MJ Store Canva icon — all surfaces", font=ImageFont.truetype(fb, 40), fill=(12, 12, 14))
for i, (label, img) in enumerate(tiles):
    x = pad + (i % cols) * (tile + pad)
    y = 120 + (i // cols) * (tile + label_h + pad)
    small = img.resize((tile, tile), Image.LANCZOS)
    sheet.paste(small, (x, y), small)
    d.text((x, y + tile + 10), label, font=ImageFont.truetype(fb, 26), fill=(12, 12, 14))
# TV banner 320x180
banner_y = 120 + rows * (tile + label_h + pad)
banner = gradient(640, "#060607", "#202027").resize((640, 360))
banner_mark = fit(mark_cropped, 240, 0.68)
banner.paste(banner_mark, ((640 - 240) // 2, (360 - 240) // 2), banner_mark)
sheet.paste(banner, (pad, banner_y))
d.text((pad, banner_y + 368), "TV banner 320x180dp", font=ImageFont.truetype(fb, 26), fill=(12, 12, 14))
# legacy sizes
x = pad + 700
for px_size in (192, 96, 48, 36):
    small = src.resize((px_size, px_size), Image.LANCZOS)
    sheet.paste(small, (x, banner_y))
    d.text((x, banner_y + px_size + 8), f"{px_size}px", font=ImageFont.truetype(fb, 22), fill=(12, 12, 14))
    x += px_size + 56
save(sheet, ROOT / "docs/screenshots/mj-icon-canva-preview.png")

print(f"\n{len(CHANGED)} files written:")
for f in CHANGED:
    print(" ", f)
print("done")
