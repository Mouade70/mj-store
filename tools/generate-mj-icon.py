#!/usr/bin/env python3
"""
MJ Store geometric icon generator.

One original mark, defined once as vector-like geometry on a 512 grid and
rendered (supersampled, PIL) to every launcher density, plus the SVG source
and the Android vector drawables (monochrome / splash).

Mark: a tapered white store bag on near-black. The red handle legs disappear
behind the bag's top fold band and are pinned by two ink rivets. Inside the
bag a bold geometric "MJ" monogram: M in ink, J in red with a flat top bar
and a hooked foot, tying the J to the handle. No purple, no borrowed logo.

Usage: python3 tools/generate-mj-icon.py
"""
import math
import os

from PIL import Image, ImageDraw, ImageFont

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SS = 4                      # supersampling factor for the 512 master
S = 1.16                    # mark scale about the canvas centre
INK = (10, 10, 12)
RED = (227, 27, 35)         # #E31B23 brand red
WHITE = (255, 255, 255)


def T(p):
    """Base 512-grid point -> scaled about centre (256, 256)."""
    return (256 + (p[0] - 256) * S, 256 + (p[1] - 256) * S)


# ---------------------------------------------------------------- geometry
def rounded_poly(verts, radii, seg=14):
    """Sampled points of a convex polygon with rounded corners (quad-bezier)."""
    pts = []
    n = len(verts)
    for i, v in enumerate(verts):
        r = radii[i]
        if r <= 0:
            pts.append(v)
            continue
        prev, nxt = verts[(i - 1) % n], verts[(i + 1) % n]
        def trim(to):
            dx, dy = to[0] - v[0], to[1] - v[1]
            d = math.hypot(dx, dy)
            # trim distance for a corner radius r (approx via angle)
            return (v[0] + dx / d * r * 1.15, v[1] + dy / d * r * 1.15)
        a, b = trim(prev), trim(nxt)
        pts.append(a)
        for k in range(1, seg):
            t = k / seg
            pts.append(((1 - t) ** 2 * a[0] + 2 * (1 - t) * t * v[0] + t * t * b[0],
                        (1 - t) ** 2 * a[1] + 2 * (1 - t) * t * v[1] + t * t * b[1]))
        pts.append(b)
    return pts


def arc_pts(cx, cy, r, a0, a1, seg=40):
    return [(cx + r * math.cos(math.radians(a0 + (a1 - a0) * k / seg)),
             cy + r * math.sin(math.radians(a0 + (a1 - a0) * k / seg)))
            for k in range(seg + 1)]


def circle_pts(cx, cy, r, seg=36):
    return arc_pts(cx, cy, r, 0, 360, seg)


# Base shapes (512 grid, before T)
BAG_V = [(130, 182), (382, 182), (364, 402), (148, 402)]
BAG_R = [18, 18, 30, 30]
BAND_V = [(130, 182), (382, 182), (379.4, 214), (132.6, 214)]
BAND_R = [18, 18, 0, 0]
HANDLE = ([(184, 192), (184, 182)] + arc_pts(256, 182, 72, 180, 360)
          + [(328, 192), (298, 192), (298, 182)]
          + arc_pts(256, 182, 42, 0, -180) + [(214, 192)])
M_POLY = [(170, 362), (170, 236), (196, 236), (212, 282), (228, 236),
          (254, 236), (254, 362), (228, 362), (228, 292), (212, 320),
          (196, 292), (196, 362)]
# J: flat top bar, straight stem, semicircular hook foot
J_POLY = ([(292, 236), (340, 236), (340, 330)]
          + arc_pts(308, 330, 32, 0, 180)          # outer hook -> (276, 330)
          + [(302, 330)]                            # hook tip
          + arc_pts(308, 330, 6, 180, 0)            # inner hook -> (314, 330)
          + [(314, 262), (292, 262)])
RIVETS = [(199, 198), (313, 198)]
RIVET_R = 7


def shapes():
    """All mark shapes in final 512 coordinates."""
    return {
        "handle": [T(p) for p in HANDLE],
        "bag": [T(p) for p in rounded_poly(BAG_V, BAG_R)],
        "band": [T(p) for p in rounded_poly(BAND_V, BAND_R)],
        "m": [T(p) for p in M_POLY],
        "j": [T(p) for p in J_POLY],
        "rivets": [[T(p) for p in circle_pts(cx, cy, RIVET_R)] for cx, cy in RIVETS],
    }


# ---------------------------------------------------------------- PIL render
def vgrad(size, top, bottom):
    img = Image.new("RGB", (1, size))
    for y in range(size):
        t = y / max(size - 1, 1)
        img.putpixel((0, y), tuple(round(top[i] + (bottom[i] - top[i]) * t)
                                   for i in range(3)))
    return img.resize((size, size))


def radial(size, centre, edge):
    small = 256
    img = Image.new("RGB", (small, small))
    px = img.load()
    for y in range(small):
        for x in range(small):
            d = min(math.hypot(x - small / 2, y - small / 2) / (small * 0.72), 1)
            px[x, y] = tuple(round(centre[i] + (edge[i] - centre[i]) * d)
                             for i in range(3))
    return img.resize((size, size), Image.BICUBIC)


def mask_of(size, polys):
    m = Image.new("L", (size, size), 0)
    d = ImageDraw.Draw(m)
    k = size / 512
    for poly in polys:
        d.polygon([(x * k, y * k) for x, y in poly], fill=255)
    return m


def paint(base, poly, fill):
    """fill: RGB tuple or full-size RGB image (gradient)."""
    size = base.size[0]
    layer = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    if isinstance(fill, tuple):
        layer.paste(Image.new("RGB", (size, size), fill), (0, 0))
    else:
        layer.paste(fill.resize((size, size)), (0, 0))
    layer.putalpha(mask_of(size, [poly]))
    base.alpha_composite(layer)


def render_mark(size, variant="light"):
    """Transparent mark. variant light = white bag (on black);
    dark = ink bag (on light splash / paper)."""
    sh = shapes()
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    if variant == "light":
        bag_fill = vgrad(size, (255, 255, 255), (231, 231, 236))
        band, m_fill, rivet = (227, 227, 233), (16, 16, 19), INK
    else:
        bag_fill = vgrad(size, (28, 28, 33), (10, 10, 12))
        band, m_fill, rivet = (42, 42, 48), WHITE, WHITE
    paint(img, sh["handle"], vgrad(size, (240, 42, 48), (200, 16, 24)))
    paint(img, sh["bag"], bag_fill)
    paint(img, sh["band"], band)
    for r in sh["rivets"]:
        paint(img, r, rivet)
    paint(img, sh["m"], m_fill)
    paint(img, sh["j"], RED)
    return img


def render_background(size):
    img = radial(size, (26, 26, 30), (6, 6, 7)).convert("RGBA")
    return img


def render_icon(size, mask="squircle"):
    """Full standalone icon at master resolution `size` (pre-downscale)."""
    img = render_background(size)
    img.alpha_composite(render_mark(size, "light"))
    m = Image.new("L", (size, size), 0)
    d = ImageDraw.Draw(m)
    if mask == "circle":
        d.ellipse([0, 0, size - 1, size - 1], fill=255)
    elif mask == "squircle":
        d.rounded_rectangle([0, 0, size - 1, size - 1],
                            radius=size * 0.225, fill=255)
    else:
        m.paste(255, [0, 0, size, size])
    img.putalpha(m)
    return img


def down(img, size):
    return img.resize((size, size), Image.LANCZOS)


def save(img, rel):
    path = os.path.join(ROOT, rel)
    os.makedirs(os.path.dirname(path), exist_ok=True)
    img.save(path, optimize=True)
    print(" ", rel, img.size)


# ---------------------------------------------------------------- SVG source
def path_d(poly):
    return "M" + " L".join(f"{x:.1f} {y:.1f}" for x, y in poly) + " Z"


def write_svg():
    sh = shapes()
    rivets = "".join(f'<path d="{path_d(r)}" fill="#0A0A0C"/>' for r in sh["rivets"])
    svg = f'''<?xml version="1.0" encoding="UTF-8"?>
<!-- MJ Store icon: original geometric mark.
     Tapered store bag, red handle pinned by two rivets on the fold band,
     bold MJ monogram inside (M ink, J red with hooked foot). -->
<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 512 512" width="512" height="512">
  <defs>
    <radialGradient id="bg" cx="50%" cy="46%" r="72%">
      <stop offset="0%" stop-color="#1A1A1E"/>
      <stop offset="100%" stop-color="#060607"/>
    </radialGradient>
    <linearGradient id="bag" x1="0" y1="0" x2="0" y2="1">
      <stop offset="0%" stop-color="#FFFFFF"/>
      <stop offset="100%" stop-color="#E7E7EC"/>
    </linearGradient>
    <linearGradient id="handle" x1="0" y1="0" x2="0" y2="1">
      <stop offset="0%" stop-color="#F02A30"/>
      <stop offset="100%" stop-color="#C81018"/>
    </linearGradient>
  </defs>
  <rect width="512" height="512" rx="115" fill="url(#bg)"/>
  <path d="{path_d(sh['handle'])}" fill="url(#handle)"/>
  <path d="{path_d(sh['bag'])}" fill="url(#bag)"/>
  <path d="{path_d(sh['band'])}" fill="#E3E3E9"/>
  {rivets}
  <path d="{path_d(sh['m'])}" fill="#101013"/>
  <path d="{path_d(sh['j'])}" fill="#E31B23"/>
</svg>
'''
    path = os.path.join(ROOT, "assets/mj-icon.svg")
    with open(path, "w") as f:
        f.write(svg)
    print("  assets/mj-icon.svg")


# ------------------------------------------------------- Android vector XML
def xform(poly, scale, centre):
    return [(centre + (x - 256) * scale, centre + (y - 256) * scale)
            for x, y in poly]


def vpath(poly, fill, name=None, even_odd=False):
    name_attr = f' android:name="{name}"' if name else ""
    fill_type = ' android:fillType="evenOdd"' if even_odd else ""
    d = "M" + " L".join(f"{x:.2f},{y:.2f}" for x, y in poly) + " Z"
    return (f'    <path{name_attr} android:fillColor="{fill}"{fill_type}\n'
            f'        android:pathData="{d}"/>')


def write_vectors():
    sh = shapes()
    # --- monochrome (themed icon + notification): silhouette, MJ knocked out
    k = 108 / 512 * 0.94
    mono = [xform(sh["handle"], k, 54), xform(sh["bag"], k, 54)]
    cut = [xform(sh["m"], k, 54), xform(sh["j"], k, 54)] + \
          [xform(r, k, 54) for r in sh["rivets"]]
    d = " ".join("M" + " L".join(f"{x:.2f},{y:.2f}" for x, y in p) + " Z"
                 for p in mono + cut)
    xml = f'''<?xml version="1.0" encoding="utf-8"?>
<!-- MJ Store monochrome mark: bag + handle silhouette, MJ and rivets knocked out. -->
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="108dp" android:height="108dp"
    android:viewportWidth="108" android:viewportHeight="108">
    <path android:fillColor="#FFFFFF" android:fillType="evenOdd"
        android:pathData="{d}"/>
</vector>
'''
    write_file("app/src/main/res/drawable/ic_launcher_monochrome.xml", xml)

    # --- splash logo (dark bag for light splash) + animated splash final state
    k = 100 / 512
    g = {name: xform(poly, k, 50) for name, poly in sh.items()
         if name != "rivets"}
    riv = [xform(r, k, 50) for r in sh["rivets"]]
    logo_paths = "\n".join([
        vpath(g["handle"], "#E31B23"),
        vpath(g["bag"], "#101013"),
        vpath(g["band"], "#2A2A30"),
        *[vpath(r, "#FFFFFF") for r in riv],
        vpath(g["m"], "#FFFFFF"),
        vpath(g["j"], "#E31B23"),
    ])
    write_file("app/src/main/res/drawable/ic_splash_logo.xml", f'''<?xml version="1.0" encoding="utf-8"?>
<!-- MJ Store mark, dark-bag variant for light surfaces. -->
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="100dp" android:height="100dp"
    android:viewportWidth="100" android:viewportHeight="100">
{logo_paths}
</vector>
''')

    # ic_splash: same mark, grouped under the names ic_splash_animated targets
    def group(name, pivot, paths):
        body = "\n".join("    " + p for p in paths)
        return (f'    <group android:name="{name}" '
                f'android:pivotX="{pivot[0]}" android:pivotY="{pivot[1]}">\n'
                f'{body}\n    </group>')
    splash = "\n".join([
        group("blob", (50, 57), [vpath(g["bag"], "#101013"),
                                 vpath(g["band"], "#2A2A30")]),
        group("tri", (50, 30), [vpath(g["handle"], "#E31B23")]),
        group("circle", (40, 60), [vpath(g["m"], "#FFFFFF")]),
        group("square", (62, 60), [vpath(g["j"], "#E31B23")]),
        group("re", (50, 37), [vpath(r, "#FFFFFF") for r in riv]),
    ])
    write_file("app/src/main/res/drawable/ic_splash.xml", f'''<?xml version="1.0" encoding="utf-8"?>
<!-- Splash mark: MJ Store bag. Final state; ic_splash_animated springs it in. -->
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="108dp" android:height="108dp"
    android:viewportWidth="100" android:viewportHeight="100">
{splash}
</vector>
''')


def write_file(rel, content):
    path = os.path.join(ROOT, rel)
    with open(path, "w") as f:
        f.write(content)
    print(" ", rel)


# ---------------------------------------------------------------- badge
def render_badge():
    w, h, ss = 720, 240, 3
    img = radial(w * ss, (26, 26, 30), (6, 6, 7)).crop((0, 0, w * ss, h * ss))
    img = img.convert("RGBA")
    mark = render_mark(512 * ss, "light")
    # crop to mark bbox, scale to 156px tall in final badge
    bbox = mark.getbbox()
    mark = mark.crop(bbox)
    target_h = 156 * ss
    mark = mark.resize((round(mark.size[0] * target_h / mark.size[1]), target_h),
                       Image.LANCZOS)
    img.alpha_composite(mark, (52 * ss, (h * ss - target_h) // 2))
    d = ImageDraw.Draw(img)
    font_dir = "/usr/share/fonts/truetype/liberation"
    small = ImageFont.truetype(f"{font_dir}/LiberationSans-Regular.ttf", 33 * ss)
    big = ImageFont.truetype(f"{font_dir}/LiberationSans-Bold.ttf", 57 * ss)
    tx = 52 * ss + mark.size[0] + 44 * ss
    d.text((tx, 52 * ss), "Get it on", font=small, fill=(201, 201, 206, 255))
    d.text((tx, 96 * ss), "MJ Store", font=big, fill=(255, 255, 255, 255))
    return img.convert("RGB").resize((w, h), Image.LANCZOS)


# ---------------------------------------------------------------- main
def main():
    master = 512 * SS
    icon = render_icon(master, "squircle")
    icon_round = render_icon(master, "circle")
    fg = render_mark(master, "light")
    bg = render_background(master)

    print("assets:")
    write_svg()
    save(down(icon, 512), "assets/mj-icon-512.png")
    save(down(icon, 1024), "assets/icon.png")
    save(down(fg, 432), "assets/icon-foreground.png")
    save(down(bg, 432), "assets/icon-background.png")
    save(down(render_mark(master, "dark"), 512), "assets/mj-splash.png")
    save(render_badge(), "assets/mj-badge.png")

    print("mipmaps:")
    for density, px in [("ldpi", 36), ("mdpi", 48), ("hdpi", 72),
                        ("xhdpi", 96), ("xxhdpi", 144), ("xxxhdpi", 192)]:
        base = f"app/src/main/res/mipmap-{density}"
        save(down(icon, px), f"{base}/ic_launcher.png")
        save(down(icon_round, px), f"{base}/ic_launcher_round.png")
        save(down(fg, px), f"{base}/ic_launcher_foreground.png")
        save(down(bg, px), f"{base}/ic_launcher_background.png")

    print("vectors:")
    write_vectors()


if __name__ == "__main__":
    main()
