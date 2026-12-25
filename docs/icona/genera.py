#!/usr/bin/env python3
"""Disegna le proposte di icona (SVG 108x108, come le icone adattive) e il foglio di confronto.
Uso: python3 genera.py   ->  proposta-*.svg e proposte.png (serve google-chrome)"""
import os, subprocess, pathlib
QUI = pathlib.Path(__file__).resolve().parent
INK = "#3B2A3F"

def p(d, fill="none", stroke=None, w=0, extra=""):
    s = f' stroke="{stroke}" stroke-width="{w}" stroke-linecap="round" stroke-linejoin="round"' if stroke else ""
    return f'<path d="{d}" fill="{fill}"{s} {extra}/>'

EAR_L = "M35,36 C29,30 20,25 12,23 C12,36 16,49 28,54 Z"
EAR_R = "M65,36 C71,30 80,25 88,23 C88,36 84,49 72,54 Z"
EAR_LI = "M32,38 C27,33 21,29 16,28 C17,37 20,46 28,50 Z"
EAR_RI = "M68,38 C73,33 79,29 84,28 C83,37 80,46 72,50 Z"
EAR_LS = "M31,41 C28,38 25,36 22,35 C23,41 25,46 29,48 Z"
EAR_RS = "M69,41 C72,38 75,36 78,35 C77,41 75,46 71,48 Z"
HEAD = "M50,29 C66,29 76,40 77,56 C78,68 74,78 68,84 L32,84 C26,78 22,68 23,56 C24,40 34,29 50,29 Z"
CHEEK_L = "M23.3,60 C30,60 33,67 32,84 C26,78 23,70 23.3,60 Z"
CHEEK_R = "M76.7,60 C70,60 67,67 68,84 C74,78 77,70 76.7,60 Z"
TUFT = "M42,30 L45,37 L48,31 L51,38 L54,31 L57,36 L59,30.5 C54,28.6 46,28.6 42,30 Z"
SNOUT = "M50,54 C61,54 67,59 67,66 C67,74 60,78 50,78 C40,78 33,74 33,66 C33,59 39,54 50,54 Z"
SNOUT_LO = "M33.2,68 C38,74 62,74 66.8,68 C65.6,75 59,78 50,78 C41,78 34.4,75 33.2,68 Z"

def ell(cx, cy, rx, ry, fill, stroke=None, w=0):
    s = f' stroke="{stroke}" stroke-width="{w}"' if stroke else ""
    return f'<ellipse cx="{cx}" cy="{cy}" rx="{rx}" ry="{ry}" fill="{fill}"{s}/>'

def pig():
    o = p(EAR_L, "#FBD9C4") + p(EAR_R, "#FBD9C4") + p(EAR_LI, "#F58F6C") + p(EAR_RI, "#F58F6C")
    o += p(EAR_LS, "#C2473F") + p(EAR_RS, "#C2473F")
    o += p(HEAD, "#FDE9DA") + p(CHEEK_L, "#F9BFA3") + p(CHEEK_R, "#F9BFA3") + p(TUFT, "#F9CDB4")
    o += p(SNOUT, "#F57F86") + p(SNOUT_LO, "#D9545F")
    o += ell(43.5, 65, 2.8, 3.9, "#7A2340") + ell(56.5, 65, 2.8, 3.9, "#7A2340")
    for x in (36, 64):
        o += ell(x, 48, 4, 4.8, INK) + ell(x + 1.3, 46.2, 1.4, 1.6, "#fff")
    return o

def pig_lines(numbers=True):
    L = "#9A8FA0"
    o = "".join(p(d, "#FFFDF8", L, .8) for d in (EAR_L, EAR_R, EAR_LI, EAR_RI, HEAD, CHEEK_L, CHEEK_R, TUFT, SNOUT, SNOUT_LO))
    o += ell(43.5, 65, 2.8, 3.9, "#FFFDF8", L, .8) + ell(56.5, 65, 2.8, 3.9, "#FFFDF8", L, .8)
    for x in (36, 64):
        o += ell(x, 48, 4, 4.8, "#FFFDF8", L, .8)
    if numbers:
        for x, y, n in ((78, 36, 5), (62, 38.5, 3), (72, 73, 2), (61.5, 62, 4), (50, 46, 3)):
            o += f'<text x="{x}" y="{y}" font-family="Arial" font-size="5" font-weight="bold" fill="{L}" text-anchor="middle">{n}</text>'
    return o

WATER = "M-20,80 C-8,77 4,83 16,80 C28,77 40,82 52,80 C64,77 76,83 88,80 C100,77 114,82 130,80 L130,130 L-20,130 Z"
def scene():
    o = '<rect x="-20" y="-20" width="150" height="150" fill="#A9D3E6"/>'
    o += p("M-20,20 C0,14 18,20 30,16 C20,12 0,8 -20,10 Z", "#DDF0F6") + p("M70,14 C84,8 104,12 125,9 L125,17 C104,19 88,20 70,14 Z", "#DDF0F6")
    return o
def water():
    o = p(WATER, "#6E6A97")
    o += p("M30,86 C42,83 58,83 70,86 C62,90 40,90 30,86 Z", "#F2A08C") + p("M38,94 C46,92 56,92 63,94 C56,97 45,97 38,94 Z", "#F2A08C")
    o += p("M4,90 C12,88 18,88 24,90", "none", "#A9D3E6", 1.6) + p("M76,91 C84,89 90,89 97,91", "none", "#A9D3E6", 1.6)
    return o
def water_lines():
    return p(WATER, "#FFFDF8", "#9A8FA0", .8) + p("M30,86 C42,83 58,83 70,86 C62,90 40,90 30,86 Z", "#FFFDF8", "#9A8FA0", .8)

def hand(x, y, k, rot, paint="#F57F86", sleeve="#2F8F8B"):
    """Mano destra vista da chi dipinge: punta del pennello in (x,y), pennello lungo l'asse y."""
    S, D, W = "#F3B78F", "#D98F68", 1.7
    def cap(d, w): return p(d, "none", INK, w + 2 * W) + p(d, "none", S, w)
    o = p("M-7,64 L19,60 L27,110 L-3,112 Z", sleeve, INK, W) + p("M-8.5,62 L20,57.5 L21.5,65 L-7.5,69.5 Z", "#FFFFFF", INK, W)
    o += cap("M21,45 L16,34", 7) + cap("M16,40 L9.5,27", 7.5)
    o += p("M-9,41 C-10,50 -8,57 -6,62 L17,59 C22,53 25,47 23,40 C20,34 12,32 6,35 C0,37 -8,34 -9,41 Z", S, INK, W)
    o += p("M20.5,44 L16.4,35", "none", S, 6.6) + p("M15.6,40 L11,31", "none", S, 7)
    o += p("M18.2,45 L15.6,39.5", "none", D, 1.3)
    # pennello
    o += p("M-1.6,14 L1.6,14 L2.4,40 L.9,74 L-.9,74 L-2.4,40 Z", "#E8B23A", INK, W)
    o += p("M-2.7,8.5 L2.7,8.5 L2.2,16 L-2.2,16 Z", "#D5DCE2", INK, W * .8)
    o += p("M0,-2 C2.5,2 4.2,5 2.9,9 L-2.9,9 C-4.2,5 -2.5,2 0,-2 Z", paint, INK, W * .8)
    o += cap("M10,41 C10,34 7,28 2.6,22.5", 6.6) + cap("M-6,45 C-8,38 -6.5,32 -2.4,27.5", 6.6)
    o += p("M11,45 L10,39", "none", S, 6.6) + p("M-4.5,49 L-6,44", "none", S, 6.6)
    return f'<g transform="translate({x},{y}) rotate({rot}) scale({k})">{o}</g>'

def clip(id, d, inner):
    return f'<clipPath id="{id}"><path d="{d}"/></clipPath><g clip-path="url(#{id})">{inner}</g>'

def A():  # mezzo dipinto, a tutta icona
    full = lambda s: f'<g transform="translate(54,51) scale(.8) translate(-50,-54)">{s}</g>'
    edge = "M-20,-20 L66,-20 C60,4 70,18 61,32 C54,43 66,52 58,63 C52,72 60,84 52,130 L-20,130 Z"
    bg = '<rect width="108" height="108" fill="#FFFDF8"/>'
    return bg + full(pig_lines() + water_lines()) + clip("a", edge, full(scene() + pig() + water())) + hand(61, 60, .62, -38)

def quadro():
    inner = scene() + pig() + water()
    return inner
def B():  # la tela intera, la mano davanti
    o = '<rect width="108" height="108" fill="#F6B655"/>' + p("M0,72 L108,60 L108,108 L0,108 Z", "#EE9F3F")
    t = '<rect x="-3" y="1" width="106" height="98" rx="5" fill="#3B2A3F" opacity=".22" transform="translate(3,4)"/>'
    t += '<rect x="-4" y="0" width="108" height="98" rx="5" fill="#FFFDF8"/>'
    t += clip("b1", "M1,5 H99 V93 H1 Z", pig_lines(False) + water_lines())
    t += clip("b2", "M1,5 H99 V50 C90,46 84,58 76,54 C70,62 72,80 60,78 C56,86 60,90 54,93 H1 Z", quadro())
    t += p("M-4,5 a5,5 0 0 1 5,-5 H99 a5,5 0 0 1 5,5 V93 a5,5 0 0 1 -5,5 H1 a5,5 0 0 1 -5,-5 Z", "none", INK, 2.4)
    return o + f'<g transform="translate(51,49) rotate(-5) scale(.54) translate(-50,-49)">{t}</g>' + hand(64, 57, .58, -38)

def C():  # primo piano: il pennello colora il naso
    big = lambda s: f'<g transform="translate(51,52) scale(.98) translate(-50,-56)">{s}</g>'
    return big(scene() + pig() + water()) + hand(62, 63, .55, -40, "#D9545F", "#6E6A97")

def D():  # come C, ma con contorno scuro da fumetto
    big = lambda s: f'<g transform="translate(52,52) scale(.86) translate(-50,-56)">{s}</g>'
    out = "".join(p(d, "none", INK, 2) for d in (EAR_L, EAR_R))
    sky = '<rect width="108" height="108" fill="#8FD0C8"/>'
    body = p(EAR_L, INK, INK, 4.4) + p(EAR_R, INK, INK, 4.4) + p(HEAD, INK, INK, 4.4) + pig() + p(SNOUT, "none", INK, 2)
    return sky + big(body + p(WATER, INK, INK, 3) + water()) + hand(61, 61, .58, -38, "#D9545F", "#F2714F")

# Cifre disegnate a tratti (Android non ha testo nei disegni vettoriali), in un riquadro 4x6
CIFRE = {1: "M1,1.2 L2.4,0 V6", 2: "M.2,1.4 C.4,-.6 3.8,-.5 3.7,1.6 C3.6,3.2 1,4.4 .2,6 H3.9",
         3: "M.3,.6 C1.6,-.6 3.7,0 3.5,1.5 C3.4,2.6 2.4,2.8 1.6,2.8 C2.7,2.8 3.9,3.2 3.8,4.5 C3.6,6.4 1.2,6.4 .1,5.2",
         4: "M2.9,6 V0 L0,4.2 H4", 5: "M3.6,0 H.7 L.4,2.7 C2,1.9 3.9,2.5 3.8,4.2 C3.7,6.3 1.2,6.4 .1,5.3",
         6: "M3.2,0 C1.2,.8 .2,2.5 .2,4.2 C.3,6.6 3.8,6.6 3.8,4.2 C3.8,2.2 1,2.1 .3,3.8", 7: "M.1,0 H3.9 L1.4,6"}
GRIGIO = "#8A7C93"
def cifra(n, x, y, k):
    return f'<g transform="translate({x},{y}) scale({k}) translate(-2,-3)">{p(CIFRE[n], "none", GRIGIO, .95)}</g>'

def zone(dipinte):
    """Il quadro a zone: ognuna e' tutta colorata oppure tutta bianca col suo numero. Il naso e' quella in corso."""
    def z(nome, d, col):
        return p(d, col) if nome in dipinte else p(d, "#FFFDF8", GRIGIO, 1.3)
    o = scene()
    for lato, a, b, c in (("sx", EAR_L, EAR_LI, EAR_LS), ("dx", EAR_R, EAR_RI, EAR_RS)):
        o += z("orecchio-" + lato, a, "#FBD9C4") + z("interno-" + lato, b, "#F58F6C")
        if "interno-" + lato in dipinte: o += p(c, "#C2473F")
    o += z("testa", HEAD, "#FDE9DA") + z("guancia-sx", CHEEK_L, "#F9BFA3") + z("guancia-dx", CHEEK_R, "#F9BFA3") + z("ciuffo", TUFT, "#F9CDB4")
    # zona in corso: rosa fino a dove e' arrivato il pennello
    o += p(SNOUT, "#FFFDF8", GRIGIO, 1.3)
    o += clip("naso", SNOUT, p("M30,50 H57 C61,54 56,58 60,63 C62,67 55,71 57,80 H30 Z", "#F57F86"))
    o += ell(43.5, 65, 2.8, 3.9, "#7A2340") + ell(56, 66, 2.8, 3.9, "#7A2340")
    for x in (36, 64):
        o += ell(x, 47, 4, 4.8, INK) + ell(x + 1.3, 45.2, 1.4, 1.6, "#fff")
    if "acqua" in dipinte:
        o += water()
    else:
        o += p(WATER, "#FFFDF8", GRIGIO, 1.3) + p("M30,86.5 C42,83.5 58,83.5 70,86.5 C62,90.5 40,90.5 30,86.5 Z", "#FFFDF8", GRIGIO, 1.2)
    for nome, n, x, y, k in (("testa", 2, 50, 47, 1.45), ("interno-dx", 4, 76.5, 37.5, 1.25), ("guancia-sx", 5, 27.6, 69, 1), ("acqua", 7, 15, 87.5, 1.1)):
        if nome not in dipinte: o += cifra(n, x, y, k)
    return o

def tela(dentro):
    o = '<rect width="108" height="108" fill="#F6B655"/>' + p("M0,72 L108,60 L108,108 L0,108 Z", "#EE9F3F")
    t = '<rect x="-3" y="1" width="106" height="98" rx="5" fill="#3B2A3F" opacity=".22" transform="translate(3,4)"/>'
    t += '<rect x="-4" y="0" width="108" height="98" rx="5" fill="#FFFDF8"/>' + clip("b1", "M1,5 H99 V93 H1 Z", dentro)
    t += p("M-4,5 a5,5 0 0 1 5,-5 H99 a5,5 0 0 1 5,5 V93 a5,5 0 0 1 -5,5 H1 a5,5 0 0 1 -5,-5 Z", "none", INK, 2.4)
    return o + f'<g transform="translate(51,49) rotate(-5) scale(.54) translate(-50,-49)">{t}</g>' + hand(58, 56, .58, -38)

SX = {"orecchio-sx", "interno-sx"}
def B1(): return tela(zone(SX | {"acqua", "guancia-sx", "ciuffo"}))
def B2(): return tela(zone(SX | {"ciuffo"}))

P = {"A": (A, "Mezzo dipinto"), "B": (B, "La tela intera"), "C": (C, "Primo piano"), "D": (D, "Fumetto")}
def svg(body, view="0 0 108 108", n=None):
    size = f' width="{n}" height="{n}"' if n else ""
    return f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="{view}"{size}>{body}</svg>'

def foglio(quali, file):
    P = quali
    cards = ""
    for k, (f, nome) in P.items():
        (QUI / f"proposta-{k}.svg").write_text(svg(f()))
        def ic(n, r): return f'<img src="proposta-{k}.svg#svgView(viewBox(18,18,72,72))" style="width:{n}px;height:{n}px;border-radius:{r}">'
        cards += f'<div class=c><h2>{k} · {nome}</h2>{ic(330,"50%")}<div class=r>{ic(150,"30%")}{ic(96,"50%")}{ic(48,"50%")}</div></div>'
    html = QUI / ".foglio.html"
    html.write_text(f'<meta charset=utf-8><style>body{{margin:0;padding:24px;background:#EDEAF0;font-family:sans-serif;display:grid;grid-template-columns:repeat({len(P)},360px);gap:16px}}.c{{text-align:center}}h2{{font-size:22px;color:#333}}.r{{display:flex;gap:18px;align-items:center;justify-content:center;margin-top:20px}}</style>{cards}')
    subprocess.run(["google-chrome", "--headless", "--disable-gpu", "--hide-scrollbars", f"--window-size={len(P)*376+32},640",
                    f"--screenshot={QUI/file}", html.as_uri()], check=True, stderr=subprocess.DEVNULL)
    html.unlink()

if __name__ == "__main__":
    foglio(P, "proposte.png")
    foglio({"B": P["B"], "B1": (B1, "A zone, acqua dipinta"), "B2": (B2, "A zone, acqua da dipingere")}, "proposte-b.png")
