#!/usr/bin/env python3
"""Traduce la proposta scelta (B) nei tre disegni dell'icona adattiva: sfondo, primo piano, monocromatica.
Uso: python3 docs/icona/in_android.py   (riscrive app/src/main/res/drawable/ic_launcher_*.xml)"""
import re, pathlib, xml.etree.ElementTree as ET
import genera as g

RES = pathlib.Path(__file__).resolve().parents[2] / "app/src/main/res/drawable"
n = lambda v: f"{float(v):.3f}".rstrip("0").rstrip(".") or "0"

def rect(a):
    x, y, w, h, r = (float(a.get(k, 0)) for k in ("x", "y", "width", "height", "rx"))
    if not r:
        return f"M{n(x)},{n(y)}h{n(w)}v{n(h)}h{n(-w)}z"
    arc = lambda dx, dy: f"a{n(r)},{n(r)} 0 0 1 {n(dx)},{n(dy)}"
    return (f"M{n(x+r)},{n(y)}h{n(w-2*r)}{arc(r,r)}v{n(h-2*r)}{arc(-r,r)}h{n(2*r-w)}{arc(-r,-r)}v{n(2*r-h)}{arc(r,-r)}z")

def ellisse(a):
    cx, cy, rx, ry = (float(a[k]) for k in ("cx", "cy", "rx", "ry"))
    return f"M{n(cx-rx)},{n(cy)}a{n(rx)},{n(ry)} 0 1 0 {n(2*rx)},0a{n(rx)},{n(ry)} 0 1 0 {n(-2*rx)},0z"

def gruppi(t):
    """In Android un gruppo applica scala, poi rotazione, poi spostamento: ogni passo SVG diventa un gruppo."""
    out = []
    for nome, val in re.findall(r"(\w+)\(([^)]*)\)", t):
        v = [n(x) for x in val.split(",")]
        out.append({"translate": lambda: f'android:translateX="{v[0]}" android:translateY="{v[1]}"',
                    "rotate": lambda: f'android:rotation="{v[0]}"',
                    "scale": lambda: f'android:scaleX="{v[0]}" android:scaleY="{v[0]}"'}[nome]())
    return out

def colore(c):
    c = c.lstrip("#").upper()
    return "#" + ("".join(x * 2 for x in c) if len(c) == 3 else c)

def traduci(nodo, clips, liv=1):
    pad, tag, a = "    " * liv, nodo.tag.split("}")[1], nodo.attrib
    if tag == "clipPath":
        clips[a["id"]] = nodo[0].attrib["d"]
        return ""
    gr = gruppi(a.get("transform", ""))
    apri, chiudi = "".join(f"{pad}<group {x}>\n" for x in gr), f"{pad}</group>\n" * len(gr)
    if tag == "g":
        dentro = "".join(traduci(f, clips, liv + 1) for f in nodo)
        if "clip-path" in a:
            d = clips[a["clip-path"][5:-1]]
            return f'{pad}<group>\n{pad}    <clip-path android:pathData="{d}" />\n{dentro}{pad}</group>\n'
        return apri + dentro + chiudi
    d = {"path": lambda: a["d"], "rect": lambda: rect(a), "ellipse": lambda: ellisse(a)}[tag]()
    s = f'{pad}<path\n{pad}    android:pathData="{d}"'
    if a.get("fill", "none") != "none":
        s += f'\n{pad}    android:fillColor="{colore(a["fill"])}"'
        if "opacity" in a: s += f'\n{pad}    android:fillAlpha="{a["opacity"]}"'
    if "stroke" in a:
        s += f'\n{pad}    android:strokeColor="{colore(a["stroke"])}"\n{pad}    android:strokeWidth="{n(a["stroke-width"])}"'
        if "stroke-linecap" in a: s += f'\n{pad}    android:strokeLineCap="round"\n{pad}    android:strokeLineJoin="round"'
    return apri + s + " />\n" + chiudi

def scrivi(nome, corpo):
    radice, clips = ET.fromstring(g.svg(corpo)), {}
    xml = "".join(traduci(f, clips) for f in radice)
    (RES / f"{nome}.xml").write_text(
        '<?xml version="1.0" encoding="utf-8"?>\n<!-- Generato da docs/icona/in_android.py: non modificare a mano. -->\n'
        '<vector xmlns:android="http://schemas.android.com/apk/res/android"\n    android:width="108dp"\n    android:height="108dp"\n'
        '    android:viewportWidth="108"\n    android:viewportHeight="108">\n' + xml + "</vector>\n")

def mono():
    """Un solo colore: Android guarda solo cosa e' pieno e cosa e' vuoto. Tratti, e uno spazio vuoto intorno alla mano."""
    N = "#000000"
    t = g.p("M1,0 H99 a5,5 0 0 1 5,5 V93 a5,5 0 0 1 -5,5 H1 a5,5 0 0 1 -5,-5 V5 a5,5 0 0 1 5,-5 Z", "none", N, 5)
    # orecchie e testa sono un solo contorno, senza linee interne
    t += g.p("M36,35 C30,29 20,25 12,23 C12,36 16,47 24,52 C22,62 24,73 29,80 M36,35 C44,28.5 56,28.5 64,35 "
             "C70,29 80,25 88,23 C88,36 84,47 76,52 C78,62 76,73 71,80", "none", N, 4)
    t += g.p(g.SNOUT, "none", N, 4) + g.ell(43.5, 66, 2.8, 4, N) + g.ell(56.5, 66, 2.8, 4, N)
    t += g.ell(36, 47, 4, 4.8, N) + g.ell(64, 47, 4, 4.8, N) + g.p("M4,82 C12,79 20,85 30,82 C42,79 50,85 58,82", "none", N, 4)
    tela = f'<g transform="translate(51,49) rotate(-5) scale(.54) translate(-50,-49)">{t}</g>'
    # vuoto: tutto tranne la fascia occupata da pennello e mano
    tela = g.clip("m", "M0,0 H108 V56 L92,58 L80,59 L66,51 L58,53 L59,64 L64,76 L62,108 H0 Z", tela)
    m = g.p("M0,-2 C2.5,2 4.2,5 2.9,9 L-2.9,9 C-4.2,5 -2.5,2 0,-2 Z", N, N, 1.6) + g.p("M-2,13 L2,13 L2.3,20 L-2.3,20 Z", N, N, 1)
    m += g.p("M10,41 C10,34 7,30 3.5,26.5", "none", N, 7) + g.p("M-6,45 C-8,39 -6.5,35 -3,31", "none", N, 7)
    m += g.p("M20,45 L15,33", "none", N, 7) + g.p("M-9,41 C-10,50 -8,57 -6,62 L17,59 C22,53 25,47 23,40 C16,36 8,38 1,42 Z", N, N, 1)
    m += g.p("M-6,67 L20,63 L27,110 L-3,112 Z", N, N, 1)
    return tela + f'<g transform="translate(64,57) rotate(-38) scale(.58)">{m}</g>'

if __name__ == "__main__":
    b = g.B()
    taglio = b.index('<g transform="translate(51,49)')
    scrivi("ic_launcher_background", b[:taglio])
    scrivi("ic_launcher_foreground", b[taglio:])
    scrivi("ic_launcher_monochrome", mono())
    (g.QUI / "monocromatica.svg").write_text(g.svg(mono()))
