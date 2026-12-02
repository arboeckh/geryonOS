"""The launcher mark: the pit from above, with one red seal on its rim.

Run it here; it writes ic_launcher_foreground.xml and ic_launcher_monochrome.xml (copy them into
android/app/src/main/res/drawable/), icon.svg, a preview inside the round mask, and icon_ios.svg,
the square iOS icon (rasterise it to ios/Geryon/Resources/Assets.xcassets/AppIcon.appiconset/icon.png
with render_ios_icon.sh).
"""
import math, sys
PAPER="#DDD6C6"; INK="#17130F"; RED="#8C1710"; PITCH="#070605"
C=54
def P(r,a): return (C+r*math.cos(a), C+r*math.sin(a))
def circle_path(cx,cy,r):
    return f"M{cx-r:.2f},{cy:.2f}a{r:.2f},{r:.2f} 0 1,0 {2*r:.2f},0a{r:.2f},{r:.2f} 0 1,0 {-2*r:.2f},0z"
def build():
    """returns list of (kind, d, color, width) ; kind fill|stroke"""
    out=[]
    out.append(("stroke", circle_path(C,C,30), INK, 2.2))
    out.append(("stroke", circle_path(C,C,26.6), INK, 0.6))
    edges=[23.5,18.2,13.6,9.8]
    counts=[40,36,32]; widths=[1.05,1.15,1.25]
    for k in range(3):
        ro,ri=edges[k],edges[k+1]; rm=(ro+ri)/2
        lean=math.tan(math.radians(42))*(ro-ri)/rm
        d=""
        for i in range(counts[k]):
            a=i*2*math.pi/counts[k]+k*0.4
            x0,y0=P(ro,a); x1,y1=P(ri,a+lean)
            d+=f"M{x0:.2f},{y0:.2f}L{x1:.2f},{y1:.2f}"
        out.append(("stroke", d, INK, widths[k]))
        out.append(("stroke", circle_path(C,C,ro), INK, 0.9 if k else 1.3))
    out.append(("fill", circle_path(C,C,edges[-1]), PITCH, 0))
    # the risen one: a red seal standing on the limb, upper right
    x,y=P(30, math.radians(-48))
    out.append(("fill", circle_path(x,y,7.4), PAPER, 0))
    out.append(("fill", circle_path(x,y,5.6), RED, 0))
    out.append(("stroke", circle_path(x,y,5.6), INK, 1.1))
    return out
def svg(items, bg=True, mask=True):
    o=['<svg xmlns="http://www.w3.org/2000/svg" width="432" height="432" viewBox="0 0 108 108">']
    o.append('<defs><radialGradient id="g" cx="50%" cy="46%" r="60%"><stop offset="0" stop-color="#E7E1D2"/><stop offset="1" stop-color="#CFC7B3"/></radialGradient><clipPath id="m"><circle cx="54" cy="54" r="36"/></clipPath></defs>')
    o.append('<g clip-path="url(#m)">' if mask else '<g>')
    o.append('<rect width="108" height="108" fill="url(#g)"/>')
    for kind,d,col,w in items:
        if kind=="fill": o.append(f'<path d="{d}" fill="{col}"/>')
        else: o.append(f'<path d="{d}" fill="none" stroke="{col}" stroke-width="{w}"/>')
    o.append('</g></svg>'); return "\n".join(o)
def vector(items, mono=False):
    o=['<?xml version="1.0" encoding="utf-8"?>',
       '<!-- The pit from above, one seal risen on its rim. Generated; see ui/PitArt.kt for the full engraving. -->' if not mono else '<!-- The launcher mark in one colour, for themed icons. -->',
       '<vector xmlns:android="http://schemas.android.com/apk/res/android"','    android:width="108dp"','    android:height="108dp"','    android:viewportWidth="108"','    android:viewportHeight="108">']
    for kind,d,col,w in items:
        if mono:
            if col==PAPER: continue
            col="#000000"
        if kind=="fill": o.append(f'    <path android:fillColor="{col}" android:pathData="{d}" />')
        else: o.append(f'    <path android:strokeColor="{col}" android:strokeWidth="{w}" android:pathData="{d}" />')
    o.append('</vector>'); return "\n".join(o)+"\n"
items=build()
def ios_svg(items):
    """Full bleed: iOS masks the corners itself, so the paper runs to the edge of the square."""
    o=['<svg xmlns="http://www.w3.org/2000/svg" width="1024" height="1024" viewBox="17 17 74 74">']
    o.append('<defs><radialGradient id="g" cx="50%" cy="46%" r="60%"><stop offset="0" stop-color="#E7E1D2"/><stop offset="1" stop-color="#CFC7B3"/></radialGradient></defs>')
    o.append('<rect x="17" y="17" width="74" height="74" fill="url(#g)"/>')
    for kind,d,col,w in items:
        if kind=="fill": o.append(f'<path d="{d}" fill="{col}"/>')
        else: o.append(f'<path d="{d}" fill="none" stroke="{col}" stroke-width="{w}"/>')
    o.append('</svg>'); return "\n".join(o)
open("icon.svg","w").write(svg(items))
open("icon_ios.svg","w").write(ios_svg(items))
open("ic_launcher_foreground.xml","w").write(vector(items))
open("ic_launcher_monochrome.xml","w").write(vector(items, mono=True))
