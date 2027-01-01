#!/usr/bin/env python3
"""MJ Store icon v2.1 — original geometric mark inspired by App Store geometry.
Blue gradient squircle; white store-bag built from three App-Store-like
geometric strokes (two diagonals + crossbar forming an A/MJ monogram),
red handle arc + red crossbar dot. No Apple assets, no purple.
Regenerates mipmaps, adaptive fg/bg, assets, SVG, monochrome/splash vectors.
"""
import os, math
from PIL import Image, ImageDraw
ROOT=os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SS=4; S=512*SS
def lerp(a,b,t): return tuple(int(a[i]+(b[i]-a[i])*t) for i in range(3))
def bg(size=S):
    img=Image.new('RGB',(size,size))
    px=img.load(); top=(10,132,255); bot=(0,64,221)
    for y in range(size):
        c=lerp(top,bot,y/size)
        for x in range(0,size,8):
            for dx in range(8):
                if x+dx<size: px[x+dx,y]=c
    return img
def mark(d, scale=1.0, cx=256, cy=256, mono=False, dark=False):
    # coordinates on 512 grid, scaled about centre; d is supersampled draw
    def P(x,y): return ((cx+(x-256)*scale)*SS,(cy+(y-256)*scale)*SS)
    def W(w): return int(w*scale*SS)
    white=(16,16,19) if dark else (255,255,255)
    red=(227,27,35)
    if mono: white=red=(255,255,255)
    # handle arc
    d.arc([P(176,96),P(336,256)],180,360,fill=red,width=W(30))
    d.line([P(176,176),P(176,214)],fill=red,width=W(30))
    d.line([P(336,176),P(336,214)],fill=red,width=W(30))
    # bag body: tapered trapezoid outline (thick geometric strokes)
    bag=[P(128,196),P(384,196),P(362,414),P(150,414)]
    for i in range(4):
        d.line([bag[i],bag[(i+1)%4]],fill=white,width=W(34))
    for pt in bag:
        r=W(17); d.ellipse([pt[0]-r,pt[1]-r,pt[0]+r,pt[1]+r],fill=white)
    # A/MJ monogram: two diagonals + crossbar inside bag
    d.line([P(196,368),P(256,248),P(316,368)],fill=white,width=W(32),joint='curve')
    d.line([P(218,326),P(294,326)],fill=red,width=W(26))
    # rivets
    for x in (176,336):
        r=11*scale*SS; cxp,cyp=P(x,214)
        d.ellipse([cxp-r,cyp-r,cxp+r,cyp+r],fill=red)
def rounded(img,radius=115):
    mask=Image.new('L',img.size,0); d=ImageDraw.Draw(mask)
    d.rounded_rectangle([0,0,img.size[0],img.size[1]],radius=radius*SS,fill=255)
    out=Image.new('RGBA',img.size,(0,0,0,0)); out.paste(img,(0,0)); out.putalpha(mask); return out
def icon():
    img=bg(); d=ImageDraw.Draw(img); mark(d); return rounded(img)
def fg():
    img=Image.new('RGBA',(S,S),(0,0,0,0)); d=ImageDraw.Draw(img); mark(d,scale=0.78); return img
def down(img,px): return img.resize((px,px),Image.LANCZOS)
def save(img,rel):
    path=os.path.join(ROOT,rel); os.makedirs(os.path.dirname(path),exist_ok=True)
    img.save(path,optimize=True); print(' ',rel)
def main():
    ic=icon(); f=fg(); b=rounded(bg())
    # round: circle mask
    mask=Image.new('L',(S,S),0); ImageDraw.Draw(mask).ellipse([0,0,S,S],fill=255)
    rnd=ic.copy(); rnd.putalpha(mask)
    save(down(ic,512),'assets/mj-icon-512.png'); save(down(ic,1024),'assets/icon.png')
    save(down(f,432),'assets/icon-foreground.png'); save(down(b,432),'assets/icon-background.png')
    splash=Image.new('RGBA',(S,S),(0,0,0,0)); mark(ImageDraw.Draw(splash),dark=True)
    save(down(splash,512),'assets/mj-splash.png')
    badge=Image.new('RGBA',(640*SS//2,160*SS//2),(0,0,0,0))
    bd=ImageDraw.Draw(badge); bd.rounded_rectangle([0,0,badge.size[0],badge.size[1]],radius=36*SS//2,fill=(16,16,19,255))
    save(badge.resize((640,160),Image.LANCZOS),'assets/mj-badge.png')
    for density,px in [('ldpi',36),('mdpi',48),('hdpi',72),('xhdpi',96),('xxhdpi',144),('xxxhdpi',192)]:
        base=f'app/src/main/res/mipmap-{density}'
        save(down(ic,px),f'{base}/ic_launcher.png'); save(down(rnd,px),f'{base}/ic_launcher_round.png')
        save(down(f,px),f'{base}/ic_launcher_foreground.png'); save(down(b,px),f'{base}/ic_launcher_background.png')
    svg='''<?xml version="1.0" encoding="UTF-8"?>
<!-- MJ Store icon v2.1: original geometric mark inspired by App Store geometry.
     Blue gradient, white bag from geometric strokes, A/MJ monogram, red handle. -->
<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 512 512" width="512" height="512">
  <defs><linearGradient id="bg" x1="0" y1="0" x2="0" y2="1">
    <stop offset="0%" stop-color="#0A84FF"/><stop offset="100%" stop-color="#0040DD"/>
  </linearGradient></defs>
  <rect width="512" height="512" rx="115" fill="url(#bg)"/>
  <path d="M176 214 L176 176 A80 80 0 0 1 336 176 L336 214" fill="none" stroke="#E31B23" stroke-width="30" stroke-linecap="round"/>
  <path d="M128 196 L384 196 L362 414 L150 414 Z" fill="none" stroke="#FFFFFF" stroke-width="34" stroke-linejoin="round"/>
  <path d="M196 368 L256 248 L316 368" fill="none" stroke="#FFFFFF" stroke-width="32" stroke-linecap="round" stroke-linejoin="round"/>
  <path d="M218 326 L294 326" stroke="#E31B23" stroke-width="26" stroke-linecap="round"/>
  <circle cx="176" cy="214" r="11" fill="#E31B23"/><circle cx="336" cy="214" r="11" fill="#E31B23"/>
</svg>
'''
    open(os.path.join(ROOT,'assets/mj-icon.svg'),'w').write(svg)
    # monochrome + splash vectors (108 / 100 viewport, strokes scaled)
    def vec(vp,handle,bag,mono_color):
        k=vp/512
        def n(v): return f"{v*k:.2f}"
        return f'''<?xml version="1.0" encoding="utf-8"?>
<!-- MJ Store mark v2.1: geometric bag + A/MJ monogram. -->
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="{vp}dp" android:height="{vp}dp"
    android:viewportWidth="{vp}" android:viewportHeight="{vp}">
    <path android:strokeColor="{handle}" android:strokeWidth="{n(30)}" android:strokeLineCap="round"
        android:fillColor="#00000000"
        android:pathData="M{n(176)},{n(214)} L{n(176)},{n(176)} A{n(80)},{n(80)} 0 0,1 {n(336)},{n(176)} L{n(336)},{n(214)}"/>
    <path android:strokeColor="{bag}" android:strokeWidth="{n(34)}" android:strokeLineJoin="round"
        android:fillColor="#00000000"
        android:pathData="M{n(128)},{n(196)} L{n(384)},{n(196)} L{n(362)},{n(414)} L{n(150)},{n(414)} Z"/>
    <path android:strokeColor="{bag}" android:strokeWidth="{n(32)}" android:strokeLineCap="round" android:strokeLineJoin="round"
        android:fillColor="#00000000"
        android:pathData="M{n(196)},{n(368)} L{n(256)},{n(248)} L{n(316)},{n(368)}"/>
    <path android:strokeColor="{handle}" android:strokeWidth="{n(26)}" android:strokeLineCap="round"
        android:fillColor="#00000000"
        android:pathData="M{n(218)},{n(326)} L{n(294)},{n(326)}"/>
</vector>
'''
    open(os.path.join(ROOT,'app/src/main/res/drawable/ic_launcher_monochrome.xml'),'w').write(vec(108,'#FFFFFF','#FFFFFF',True))
    open(os.path.join(ROOT,'app/src/main/res/drawable/ic_splash_logo.xml'),'w').write(vec(100,'#E31B23','#101013',False))
    open(os.path.join(ROOT,'app/src/main/res/drawable/ic_splash.xml'),'w').write(vec(100,'#E31B23','#101013',False))
    print('done')
if __name__=='__main__': main()
