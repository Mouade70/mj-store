#!/usr/bin/env python3
"""MJ Store icon v3 - premium black/red/white geometric MJ monogram.

The bag is formed by the letters: white rim + left wall + base are the M's
outer leg, the white chevron is the M's V (negative triangle under the rim
= A counter), the red right wall curves into the J hook and breaks the base
line. Red handle arch + rivets complete the store-bag read. Thick strokes
(>=30/512) keep it legible at 36px. No blue, no purple, no Apple assets.

Regenerates SVG, PNG assets, all mipmap densities (launcher/round/fg/bg/
monochrome), adaptive XML, monochrome+splash vectors (light/night),
animated splash, Lottie JSON, preview sheet.
"""
import json, math, os
from PIL import Image, ImageDraw, ImageFont

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SS = 4; S = 512 * SS
RED = (232, 17, 45); WHITE = (255, 255, 255); INK = (16, 16, 19)
BG_TOP = (32, 32, 39); BG_BOT = (6, 6, 7)
RED_HEX, INK_HEX = "#E8112D", "#101013"
# Geometry (512 grid): handle M182,212 L182,188 A74,74 0 0 1 330,188 L330,212
# sw30 red | rim rect 120,194 272x40 rx12 | left M146,220 L168,390 sw42
# base M168,390 L272,390 sw42 | chevron M192,238 L256,314 L320,238 sw38
# J M366,220 L358,344 A46,46 0 0 1 266,344 sw42 red | rivets (182/330,214) r9

def arc_pts(cx, cy, rx, ry, a0, a1, n=48):
    return [(cx + rx * math.cos(math.radians(a0 + (a1 - a0) * i / n)),
             cy + ry * math.sin(math.radians(a0 + (a1 - a0) * i / n)))
            for i in range(n + 1)]

def mark(d, scale=1.0, cx=256, cy=256, mono=False, dark=False):
    main = INK if dark else WHITE
    accent = RED
    rivet = WHITE if dark else (17, 17, 20)
    if mono: main = accent = WHITE
    def P(x, y): return ((cx + (x - 256) * scale) * SS, (cy + (y - 256) * scale) * SS)
    def W(w): return max(1, int(round(w * scale * SS)))
    def stroke(pts, w, fill):
        pp = [P(x, y) for x, y in pts]
        d.line(pp, fill=fill, width=W(w), joint="curve")
        r = W(w) / 2
        for x, y in pp:
            d.ellipse([x - r, y - r, x + r, y + r], fill=fill)
    stroke([(182, 212), (182, 188)] + arc_pts(256, 188, 74, 74, 180, 360) + [(330, 212)], 30, accent)
    stroke([(146, 220), (168, 390)], 42, main)
    stroke([(168, 390), (272, 390)], 42, main)
    stroke([(194, 252), (256, 310), (318, 252)], 38, main)
    stroke([(366, 220), (358, 344)] + arc_pts(312, 344, 46, 46, 0, 160), 42, accent)
    x0, y0 = P(120, 194); x1, y1 = P(392, 234)
    d.rounded_rectangle([x0, y0, x1, y1], radius=12 * scale * SS, fill=main)
    if not mono:
        for x in (182, 330):
            px, py = P(x, 214); r = 9 * scale * SS
            d.ellipse([px - r, py - r, px + r, py + r], fill=rivet)

def bg_img(size=S):
    img = Image.new("RGB", (size, size)); px = img.load()
    for y in range(size):
        t = y / size
        c = tuple(int(BG_TOP[i] + (BG_BOT[i] - BG_TOP[i]) * t) for i in range(3))
        for x in range(size): px[x, y] = c
    return img

def masked(img, kind):
    mask = Image.new("L", img.size, 0); d = ImageDraw.Draw(mask)
    if kind == "squircle":
        d.rounded_rectangle([0, 0, img.size[0] - 1, img.size[1] - 1], radius=115 * SS, fill=255)
    else:
        d.ellipse([0, 0, img.size[0] - 1, img.size[1] - 1], fill=255)
    out = Image.new("RGBA", img.size, (0, 0, 0, 0))
    out.paste(img, (0, 0)); out.putalpha(mask); return out

def down(img, px): return img.resize((px, px), Image.LANCZOS)

def save(img, rel):
    path = os.path.join(ROOT, rel); os.makedirs(os.path.dirname(path), exist_ok=True)
    img.save(path, optimize=True); print(" ", rel, img.size)

def write(rel, text):
    path = os.path.join(ROOT, rel); os.makedirs(os.path.dirname(path), exist_ok=True)
    open(path, "w").write(text); print(" ", rel)

def build_rasters():
    full = bg_img(); mark(ImageDraw.Draw(full), scale=1.12); icon = masked(full, "squircle")
    rnd_src = bg_img(); mark(ImageDraw.Draw(rnd_src), scale=1.02); rnd = masked(rnd_src, "circle")
    fg = Image.new("RGBA", (S, S), (0, 0, 0, 0)); mark(ImageDraw.Draw(fg), scale=0.82)
    bg = bg_img().convert("RGBA")
    mono = Image.new("RGBA", (S, S), (0, 0, 0, 0)); mark(ImageDraw.Draw(mono), scale=0.82, mono=True)
    splash = Image.new("RGBA", (S, S), (0, 0, 0, 0)); mark(ImageDraw.Draw(splash), dark=True)
    save(down(icon, 512), "assets/mj-icon-512.png")
    save(down(icon, 1024), "assets/icon.png")
    save(down(fg, 432), "assets/icon-foreground.png")
    save(down(bg, 432), "assets/icon-background.png")
    save(down(mono, 512), "assets/mj-icon-monochrome.png")
    save(down(splash, 512), "assets/mj-splash.png")
    badge = Image.new("RGBA", (1280, 320), (0, 0, 0, 0)); bd = ImageDraw.Draw(badge)
    bd.rounded_rectangle([0, 0, 1279, 319], radius=80, fill=(10, 10, 12, 255))
    mini = Image.new("RGBA", (S, S), (0, 0, 0, 0)); mark(ImageDraw.Draw(mini))
    badge.alpha_composite(down(mini, 300), (36, 10))
    font = ImageFont.truetype("/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf", 108)
    x = 356
    for ch in "MJ STORE":
        bd.text((x, 104), ch, font=font, fill=WHITE)
        x += bd.textlength(ch, font=font) + 20
    bd.ellipse([x + 4, 176, x + 48, 220], fill=RED)
    save(badge.resize((640, 160), Image.LANCZOS), "assets/mj-badge.png")
    for density, px in [("ldpi", 36), ("mdpi", 48), ("hdpi", 72), ("xhdpi", 96),
                        ("xxhdpi", 144), ("xxxhdpi", 192)]:
        base = f"app/src/main/res/mipmap-{density}"
        save(down(icon, px), f"{base}/ic_launcher.png")
        save(down(rnd, px), f"{base}/ic_launcher_round.png")
        save(down(fg, px), f"{base}/ic_launcher_foreground.png")
        save(down(bg, px), f"{base}/ic_launcher_background.png")
        save(down(mono, px), f"{base}/ic_launcher_monochrome.png")
    return icon, rnd, fg, bg, mono, splash

SVG = """<?xml version="1.0" encoding="UTF-8"?>
<!-- MJ Store icon v3: premium black/red/white geometric MJ monogram.
     The bag is formed by the letters: white rim + left wall + base are the
     M's outer leg, the white chevron is the M's V (negative triangle under
     the rim = A counter), the red right wall curves into the J hook and
     breaks the base line. Red handle arch + rivets. Original geometry,
     inspired by App Store stroke construction; no Apple assets. -->
<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 512 512" width="512" height="512">
  <defs><linearGradient id="bg" x1="0" y1="0" x2="0" y2="1">
    <stop offset="0%" stop-color="#202027"/><stop offset="100%" stop-color="#060607"/>
  </linearGradient></defs>
  <rect width="512" height="512" rx="115" fill="url(#bg)"/>
  <g transform="translate(256 256) scale(1.12) translate(-256 -256)">
  <path d="M182 212 L182 188 A74 74 0 0 1 330 188 L330 212" fill="none" stroke="#E8112D" stroke-width="30" stroke-linecap="round"/>
  <path d="M146 220 L168 390 L272 390" fill="none" stroke="#FFFFFF" stroke-width="42" stroke-linecap="round" stroke-linejoin="round"/>
  <path d="M194 252 L256 310 L318 252" fill="none" stroke="#FFFFFF" stroke-width="38" stroke-linecap="round" stroke-linejoin="round"/>
  <path d="M366 220 L358 344 A46 46 0 0 1 269 360" fill="none" stroke="#E8112D" stroke-width="42" stroke-linecap="round"/>
  <rect x="120" y="194" width="272" height="40" rx="12" fill="#FFFFFF"/>
  <circle cx="182" cy="214" r="9" fill="#111114"/>
  <circle cx="330" cy="214" r="9" fill="#111114"/>
  </g>
</svg>
"""

def vec(vp, main, accent, rivet, named=False, mono=False, outer_scale=1.0):
    k = vp / 512
    def n(v): return f"{v * k:.2f}"
    def grp(name, inner):
        if not named: return inner
        return (f'    <group android:name="{name}" android:pivotX="{vp/2:.0f}"'
                f' android:pivotY="{vp/2:.0f}">\n{inner}    </group>\n')
    def path(name, color, w, data, join=None):
        j = f' android:strokeLineJoin="{join}"' if join else ""
        nm = f' android:name="{name}"' if named else ""
        return (f'        <path{nm} android:strokeColor="{color}" android:strokeWidth="{n(w)}"'
                f' android:strokeLineCap="round"{j}\n'
                f'            android:fillColor="#00000000" android:pathData="{data}"/>\n')
    handle = path("handlePath", accent, 30, f"M{n(182)},{n(212)} L{n(182)},{n(188)} A{n(74)},{n(74)} 0 0,1 {n(330)},{n(188)} L{n(330)},{n(212)}")
    walls = path("wallsPath", main, 42, f"M{n(146)},{n(220)} L{n(168)},{n(390)} L{n(272)},{n(390)}", join="round")
    chev = path("mPath", main, 38, f"M{n(194)},{n(252)} L{n(256)},{n(310)} L{n(318)},{n(252)}", join="round")
    jpath = path("jPath", accent, 42, f"M{n(366)},{n(220)} L{n(358)},{n(344)} A{n(46)},{n(46)} 0 0,1 {n(269)},{n(360)}")
    x, y, w2, h, r = 120, 194, 272, 40, 12
    rim_data = (f"M{n(x+r)},{n(y)} L{n(x+w2-r)},{n(y)} A{n(r)},{n(r)} 0 0,1 {n(x+w2)},{n(y+r)} "
                f"L{n(x+w2)},{n(y+h-r)} A{n(r)},{n(r)} 0 0,1 {n(x+w2-r)},{n(y+h)} "
                f"L{n(x+r)},{n(y+h)} A{n(r)},{n(r)} 0 0,1 {n(x)},{n(y+h-r)} "
                f"L{n(x)},{n(y+r)} A{n(r)},{n(r)} 0 0,1 {n(x+r)},{n(y)} Z")
    rim = f'        <path android:fillColor="{main}" android:pathData="{rim_data}"/>\n'
    rivets = ""
    if not mono:
        for cx in (182, 330):
            rivets += (f'        <path android:fillColor="{rivet}" android:pathData="'
                       f'M{n(cx-9)},{n(214)} a{n(9)},{n(9)} 0 1,0 {n(18)},0 a{n(9)},{n(9)} 0 1,0 -{n(18)},0"/>\n')
    body = grp("handle", handle) + grp("bag", walls) + grp("m", chev) + grp("j", jpath) + grp("rim", rim + rivets)
    if outer_scale != 1.0:
        body = (f'    <group android:pivotX="{vp/2:.0f}" android:pivotY="{vp/2:.0f}"'
                f' android:scaleX="{outer_scale}" android:scaleY="{outer_scale}">\n{body}    </group>\n')
    return f"""<?xml version="1.0" encoding="utf-8"?>
<!-- MJ Store mark v3: black/red/white geometric MJ monogram forming a store bag. -->
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="{vp}dp" android:height="{vp}dp"
    android:viewportWidth="{vp}" android:viewportHeight="{vp}">
{body}</vector>
"""

ADAPTIVE = """<?xml version="1.0" encoding="utf-8"?>
<!-- MJ Store v3 adaptive icon: full-bleed black background, MJ foreground
     already inside the safe zone, monochrome for themed icons. -->
<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@mipmap/ic_launcher_background" />
    <foreground android:drawable="@mipmap/ic_launcher_foreground" />
    <monochrome android:drawable="@drawable/ic_launcher_monochrome" />
</adaptive-icon>
"""

ANIMATED_SPLASH = """<?xml version="1.0" encoding="utf-8"?>
<!-- Android 12+ splash (900ms): bag settles, handle arcs over, M chevron
     draws, red J hooks last, rim drops in. Targets match named
     groups/paths in ic_splash.xml (and the drawable-night variant). -->
<animated-vector xmlns:android="http://schemas.android.com/apk/res/android"
    xmlns:aapt="http://schemas.android.com/aapt"
    android:drawable="@drawable/ic_splash">
    <target android:name="bag">
        <aapt:attr name="android:animation">
            <set android:ordering="together">
                <objectAnimator android:propertyName="alpha" android:valueFrom="0" android:valueTo="1" android:duration="250" />
                <objectAnimator android:propertyName="scaleX" android:valueFrom="0.88" android:valueTo="1" android:duration="520" android:interpolator="@android:anim/overshoot_interpolator" />
                <objectAnimator android:propertyName="scaleY" android:valueFrom="0.88" android:valueTo="1" android:duration="520" android:interpolator="@android:anim/overshoot_interpolator" />
            </set>
        </aapt:attr>
    </target>
    <target android:name="handlePath">
        <aapt:attr name="android:animation">
            <objectAnimator android:propertyName="trimPathEnd" android:valueFrom="0" android:valueTo="1" android:startOffset="140" android:duration="420" android:interpolator="@android:interpolator/fast_out_slow_in" />
        </aapt:attr>
    </target>
    <target android:name="mPath">
        <aapt:attr name="android:animation">
            <objectAnimator android:propertyName="trimPathEnd" android:valueFrom="0" android:valueTo="1" android:startOffset="300" android:duration="340" android:interpolator="@android:interpolator/fast_out_slow_in" />
        </aapt:attr>
    </target>
    <target android:name="jPath">
        <aapt:attr name="android:animation">
            <objectAnimator android:propertyName="trimPathEnd" android:valueFrom="0" android:valueTo="1" android:startOffset="420" android:duration="380" android:interpolator="@android:interpolator/fast_out_slow_in" />
        </aapt:attr>
    </target>
    <target android:name="rim">
        <aapt:attr name="android:animation">
            <set android:ordering="together">
                <objectAnimator android:propertyName="alpha" android:valueFrom="0" android:valueTo="1" android:startOffset="80" android:duration="200" />
                <objectAnimator android:propertyName="translateY" android:valueFrom="-3" android:valueTo="0" android:startOffset="80" android:duration="420" android:interpolator="@android:anim/overshoot_interpolator" />
            </set>
        </aapt:attr>
    </target>
</animated-vector>
"""

def build_vectors():
    write("assets/mj-icon.svg", SVG)
    write("app/src/main/res/drawable/ic_launcher_monochrome.xml", vec(108, "#FFFFFF", "#FFFFFF", "#FFFFFF", mono=True, outer_scale=0.82))
    write("app/src/main/res/drawable/ic_splash.xml", vec(100, INK_HEX, RED_HEX, "#FFFFFF", named=True))
    write("app/src/main/res/drawable-night/ic_splash.xml", vec(100, "#FFFFFF", RED_HEX, "#111114", named=True))
    write("app/src/main/res/drawable/ic_splash_logo.xml", vec(100, "#FFFFFF", RED_HEX, "#111114"))
    write("app/src/main/res/drawable/ic_splash_animated.xml", ANIMATED_SPLASH)
    for d in ("mipmap-anydpi-v26", "mipmap-anydpi-v33"):
        for name in ("ic_launcher.xml", "ic_launcher_round.xml"):
            write(f"app/src/main/res/{d}/{name}", ADAPTIVE)

def build_lottie():
    """Hand-authored valid Lottie: geometric draw-on + settle, 60fps, 1.2s."""
    def kf(t, s): return {"t": t, "s": s, "i": {"x": [0.22], "y": [1.0]}, "o": {"x": [0.36], "y": [0.0]}}
    def trim(t0, t1):
        return {"ty": "tm", "s": {"a": 0, "k": 0},
                "e": {"a": 1, "k": [kf(t0, [0]), {"t": t1, "s": [100]}]},
                "o": {"a": 0, "k": 0}, "m": 1, "nm": "trim"}
    def group(name, items):
        return {"ty": "gr", "nm": name, "it": items + [{
            "ty": "tr", "p": {"a": 0, "k": [0, 0]}, "a": {"a": 0, "k": [0, 0]},
            "s": {"a": 0, "k": [100, 100]}, "r": {"a": 0, "k": 0}, "o": {"a": 0, "k": 100}}]}
    ind = [0]
    def layer(name, shapes, scale_kf=None, opacity_kf=None):
        ind[0] += 1
        ks = {"o": {"a": 0, "k": 100}, "r": {"a": 0, "k": 0},
              "p": {"a": 0, "k": [256, 256, 0]}, "a": {"a": 0, "k": [256, 256, 0]},
              "s": {"a": 0, "k": [100, 100, 100]}}
        if scale_kf: ks["s"] = {"a": 1, "k": scale_kf}
        if opacity_kf: ks["o"] = {"a": 1, "k": opacity_kf}
        return {"ddd": 0, "ind": ind[0], "ty": 4, "nm": name, "sr": 1, "ks": ks,
                "ao": 0, "shapes": shapes, "ip": 0, "op": 72, "st": 0, "bm": 0}
    def stroke_layer(name, verts, tangents, color, width, t0, t1):
        path = {"ty": "sh", "ks": {"a": 0, "k": {"i": tangents[0], "o": tangents[1], "v": verts, "c": False}}, "nm": name}
        st = {"ty": "st", "c": {"a": 0, "k": color + [1]}, "o": {"a": 0, "k": 100},
              "w": {"a": 0, "k": width}, "lc": 2, "lj": 2, "nm": "stroke"}
        return layer(name, [group(name, [path, st, trim(t0, t1)])])
    zero = lambda pts: [[0, 0] for _ in pts]
    red_c = [232 / 255, 17 / 255, 45 / 255]; white_c = [1, 1, 1]
    layers = []
    for i, cx in enumerate((182, 330)):
        el = {"ty": "el", "p": {"a": 0, "k": [cx, 214]}, "s": {"a": 0, "k": [18, 18]}, "nm": "rivet"}
        fl = {"ty": "fl", "c": {"a": 0, "k": [0.067, 0.067, 0.078, 1]}, "o": {"a": 0, "k": 100}, "r": 1, "nm": "fill"}
        layers.append(layer(f"rivet-{i+1}", [group("rivet", [el, fl])],
                            opacity_kf=[kf(44, [0]), {"t": 52, "s": [100]}]))
    rim = {"ty": "rc", "d": 1, "s": {"a": 0, "k": [272, 40]}, "p": {"a": 0, "k": [256, 214]}, "r": {"a": 0, "k": 12}, "nm": "rim"}
    rim_fl = {"ty": "fl", "c": {"a": 0, "k": white_c + [1]}, "o": {"a": 0, "k": 100}, "r": 1, "nm": "fill"}
    layers.append(layer("rim", [group("rim", [rim, rim_fl])],
                        opacity_kf=[kf(6, [0]), {"t": 16, "s": [100]}]))
    jv = [[366, 220], [358, 344], [312, 390], [269, 360]]
    jt = ([[0, 0], [0, 0], [-26, 0], [-8, 20]], [[0, 0], [0, 26], [26, 0], [0, 0]])
    layers.append(stroke_layer("j-hook", jv, jt, red_c, 42, 26, 52))
    mv = [[194, 252], [256, 310], [318, 252]]
    layers.append(stroke_layer("m-chevron", mv, (zero(mv), zero(mv)), white_c, 38, 18, 42))
    wv = [[146, 220], [168, 390], [272, 390]]
    layers.append(stroke_layer("bag-walls", wv, (zero(wv), zero(wv)), white_c, 42, 0, 30))
    hv = [[182, 212], [182, 188], [256, 114], [330, 188], [330, 212]]
    ht = ([[0, 0], [0, 0], [-41, 0], [0, -41], [0, 0]],
          [[0, 0], [0, -41], [41, 0], [0, 0], [0, 0]])
    layers.append(stroke_layer("handle", hv, ht, red_c, 30, 8, 38))
    bg_rect = {"ty": "rc", "d": 1, "s": {"a": 0, "k": [512, 512]}, "p": {"a": 0, "k": [256, 256]}, "r": {"a": 0, "k": 115}, "nm": "bg"}
    bg_fl = {"ty": "fl", "c": {"a": 0, "k": [0.043, 0.043, 0.051, 1]}, "o": {"a": 0, "k": 100}, "r": 1, "nm": "fill"}
    layers.append(layer("bg", [group("bg", [bg_rect, bg_fl])],
                        scale_kf=[kf(0, [94, 94, 100]), kf(18, [101, 101, 100]), {"t": 30, "s": [100, 100, 100]}]))
    doc = {"v": "5.7.4", "fr": 60, "ip": 0, "op": 72, "w": 512, "h": 512,
           "nm": "mj-logo-animation-v3", "ddd": 0, "assets": [], "layers": layers}
    write("app/src/main/assets/mj_logo_animation.json", json.dumps(doc, indent=1) + "\n")
    write("assets/mj_logo_animation.json", json.dumps(doc, indent=1) + "\n")

def build_preview(icon, rnd, fg, bg, mono, splash):
    sheet = Image.new("RGB", (1680, 1080), (238, 238, 240)); d = ImageDraw.Draw(sheet)
    fb = "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf"
    fr = "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf"
    f_big, f_lab, f_small = ImageFont.truetype(fb, 44), ImageFont.truetype(fb, 24), ImageFont.truetype(fr, 22)
    d.text((48, 36), "MJ Store icon v3", font=f_big, fill=(12, 12, 14))
    d.text((48, 94), "Black / red / white MJ monogram forming a store bag (M walls + chevron, red J hook, red handle)",
           font=f_small, fill=(70, 70, 76))
    def paste(img, px, x, y, label):
        im = down(img, px); sheet.paste(im, (x, y), im)
        d.text((x, y + px + 12), label, font=f_lab, fill=(12, 12, 14))
    paste(icon, 420, 48, 160, "Launcher 512")
    paste(rnd, 300, 540, 160, "Round")
    comp = bg.copy(); comp.alpha_composite(fg)
    c = S // 6; comp = comp.crop((c, c, S - c, S - c)).resize((S, S), Image.LANCZOS)
    paste(masked(comp.convert("RGB"), "circle"), 300, 920, 160, "Adaptive (crop)")
    tint = Image.new("RGBA", (S, S), (30, 30, 34, 255)); tint.alpha_composite(mono)
    paste(masked(tint.convert("RGB"), "squircle"), 300, 1300, 160, "Mono")
    x = 48
    for px in (192, 96, 48, 36):
        paste(icon, px, x, 680, f"{px}px"); x += px + 70
    big36 = down(icon, 36).resize((216, 216), Image.NEAREST)
    sheet.paste(big36, (760, 680), big36)
    d.text((760, 908), "36px x6 (pixel check)", font=f_lab, fill=(12, 12, 14))
    light = Image.new("RGBA", (S, S), (245, 245, 247, 255)); light.alpha_composite(splash)
    paste(light, 216, 1080, 680, "Splash light")
    dark_src = Image.new("RGBA", (S, S), (0, 0, 0, 0)); mark(ImageDraw.Draw(dark_src))
    dark = Image.new("RGBA", (S, S), (5, 5, 6, 255)); dark.alpha_composite(dark_src)
    paste(dark, 216, 1360, 680, "Splash night")
    save(sheet, "docs/screenshots/mj-icon-v3.png")

def main():
    assets = build_rasters(); build_vectors(); build_lottie(); build_preview(*assets)
    print("done")

if __name__ == "__main__":
    main()
