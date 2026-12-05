#!/usr/bin/env python3
"""Sigilos do menu da tecla K (Etapa 4.15.1, Arcane Interface Redesign).

Gera texturas brancas com alfa (o jogo tinge com a cor da secao/Element) em
src/main/resources/assets/respectcraft/textures/gui/holo/:

  sigil_<secao>.png  256x256  um sigilo por secao (identidade), desenhado ao fundo da placa
  rune_ring.png      256x256  anel de runas (medalhao do cabecalho, fita e janelas)
  orb.png            256x256  disco cheio (fundo dos medalhoes)

Desenho a 4x e reducao com filtro (bordas suaves). Deterministico: rodar de novo da o mesmo arquivo.
Uso: python3 tools/holo/make_sigils.py [--check]
"""
import math
import random
import sys
from pathlib import Path

from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parents[2]
OUT = ROOT / "src/main/resources/assets/respectcraft/textures/gui/holo"
SIZE = 256
SS = 4
S = SIZE * SS
C = S / 2


def canvas():
    img = Image.new("L", (S, S), 0)
    return img, ImageDraw.Draw(img)


def W(px):
    return max(1, int(px * SS))


def circle(d, r, w, a=255):
    d.ellipse([C - r * SS, C - r * SS, C + r * SS, C + r * SS], outline=a, width=W(w))


def disc(d, x, y, r, a=255):
    d.ellipse([x - r * SS, y - r * SS, x + r * SS, y + r * SS], fill=a)


def pt(r, deg):
    a = math.radians(deg - 90)
    return C + math.cos(a) * r * SS, C + math.sin(a) * r * SS


def line(d, p, q, w, a=255):
    d.line([p, q], fill=a, width=W(w))


def poly(d, pts, w, a=255):
    d.line(pts + [pts[0]], fill=a, width=W(w), joint="curve")


def ngon(r, n, rot=0):
    return [pt(r, rot + i * 360 / n) for i in range(n)]


def ticks(d, r0, r1, n, w, a=255, long_every=0, long_r=0):
    for i in range(n):
        rr = long_r if long_every and i % long_every == 0 else r0
        line(d, pt(rr, i * 360 / n), pt(r1, i * 360 / n), w, a)


def arc(d, r, start, end, w, a=255):
    d.arc([C - r * SS, C - r * SS, C + r * SS, C + r * SS], start - 90, end - 90, fill=a, width=W(w))


def finish(img):
    return img.resize((SIZE, SIZE), Image.LANCZOS)


# ---------------------------------------------------------------- sigilos

def overview():  # astrolabio: aneis graduados, estrela de oito pontas, eixos
    img, d = canvas()
    circle(d, 122, 3)
    circle(d, 112, 1.4, 200)
    ticks(d, 104, 112, 72, 1.2, 220, long_every=6, long_r=96)
    poly(d, ngon(78, 4, 0), 2)
    poly(d, ngon(78, 4, 45), 2)
    circle(d, 54, 1.6, 210)
    circle(d, 20, 2.4)
    for a in (0, 90, 180, 270):
        line(d, pt(24, a), pt(96, a), 1.2, 170)
    disc(d, *pt(90, 30), 4)
    disc(d, *pt(66, 200), 3, 220)
    return finish(img)


def character():  # espelho: vesica, olho, aneis
    img, d = canvas()
    circle(d, 122, 2.4)
    circle(d, 116, 1, 160)
    for dx in (-36, 36):
        d.ellipse([C + (dx - 78) * SS, C - 78 * SS, C + (dx + 78) * SS, C + 78 * SS], outline=230, width=W(2))
    d.ellipse([C - 40 * SS, C - 20 * SS, C + 40 * SS, C + 20 * SS], outline=255, width=W(2.2))
    circle(d, 11, 2.4)
    disc(d, C, C, 4)
    line(d, pt(122, 0), pt(80, 0), 1.6, 200)
    line(d, pt(122, 180), pt(80, 180), 1.6, 200)
    ticks(d, 116, 122, 24, 1.2, 180)
    return finish(img)


def body():  # vaso: sal alquimico, pulso, quatro gotas
    img, d = canvas()
    circle(d, 122, 2.4)
    circle(d, 92, 2)
    line(d, (C - 92 * SS, C), (C - 40 * SS, C), 2)
    # pulso no meio (vaso que bate)
    pts = [(-40, 0), (-24, 0), (-16, -26), (-6, 30), (4, -44), (12, 18), (20, 0), (40, 0)]
    d.line([(C + x * SS, C + y * SS) for x, y in pts], fill=255, width=W(2.2), joint="curve")
    line(d, (C + 40 * SS, C), (C + 92 * SS, C), 2)
    for a in (0, 90, 180, 270):
        disc(d, *pt(107, a), 6, 230)
    for a in (45, 135, 225, 315):
        line(d, pt(92, a), pt(122, a), 1.2, 170)
    return finish(img)


def element():  # prisma: triangulos opostos, hexagono, ponto central
    img, d = canvas()
    circle(d, 122, 2.4)
    poly(d, ngon(112, 3, 0), 2.6)
    poly(d, ngon(70, 3, 180), 2)
    poly(d, ngon(56, 6, 30), 1.4, 200)
    circle(d, 28, 1.6, 220)
    disc(d, C, C, 7)
    for p in ngon(112, 3, 0):
        disc(d, *p, 6)
    ticks(d, 116, 122, 36, 1, 150)
    return finish(img)


def skills():  # constelacao: nos no anel ligados como uma arvore
    img, d = canvas()
    circle(d, 122, 2)
    circle(d, 100, 1, 140)
    nodes = [pt(100, a) for a in (0, 52, 103, 154, 206, 257, 308)]
    inner = [pt(46, a) for a in (26, 154, 270)]
    center = (C, C)
    links = [(0, 1), (1, 2), (3, 4), (5, 6), (6, 0)]
    for a, b in links:
        line(d, nodes[a], nodes[b], 1.6, 220)
    for i, p in enumerate(nodes):
        line(d, p, inner[i % 3], 1.2, 170)
    for p in inner:
        line(d, p, center, 1.6, 220)
    for p in nodes:
        disc(d, *p, 6)
        circle_at(d, p, 11, 1.2, 180)
    for p in inner:
        disc(d, *p, 5, 230)
    disc(d, *center, 8)
    return finish(img)


def circle_at(d, p, r, w, a=255):
    x, y = p
    d.ellipse([x - r * SS, y - r * SS, x + r * SS, y + r * SS], outline=a, width=W(w))


def alerts():  # farol: arcos irradiando de um losango
    img, d = canvas()
    circle(d, 122, 2)
    for r, a in ((40, 255), (64, 220), (88, 180), (110, 140)):
        arc(d, r, -55, 55, 2.4, a)
        arc(d, r, 125, 235, 2.4, a)
    poly(d, ngon(22, 4, 0), 2.6)
    disc(d, C, C, 6)
    line(d, pt(22, 0), pt(122, 0), 1.4, 200)
    line(d, pt(22, 180), pt(122, 180), 1.4, 200)
    return finish(img)


def bounty():  # selo: aneis tracejados, mira, laminas cruzadas
    img, d = canvas()
    circle(d, 122, 3)
    for i in range(48):
        if i % 2 == 0:
            arc(d, 112, i * 7.5, i * 7.5 + 5, 2.4, 220)
    circle(d, 100, 1.4, 200)
    circle(d, 36, 2.2)
    for a in (0, 90, 180, 270):
        line(d, pt(44, a), pt(96, a), 1.6, 210)
    for a in (45, 315):
        p, q = pt(88, a), pt(88, a + 180)
        line(d, p, q, 3)
        # guarda da lamina
        g1, g2 = pt(56, a + 180 - 12), pt(56, a + 180 + 12)
        line(d, g1, g2, 3)
    disc(d, C, C, 6)
    return finish(img)


def relics():  # relicario: tres engastes (os tres slots) em volta de uma gema, ligados ao anel
    img, d = canvas()
    circle(d, 122, 2.4)
    circle(d, 104, 1.2, 170)
    ticks(d, 112, 122, 30, 1.2, 170)
    poly(d, ngon(34, 4, 0), 2.6)
    poly(d, ngon(20, 4, 45), 1.6, 210)
    disc(d, C, C, 6)
    for a in (0, 120, 240):
        p = pt(74, a)
        line(d, pt(34, a), pt(60, a), 1.6, 210)
        line(d, pt(88, a), pt(104, a), 1.6, 210)
        poly(d, [(p[0] + (x - C), p[1] + (y - C)) for x, y in ngon(16, 6, 30)], 2.2)
        disc(d, *p, 5, 230)
    return finish(img)


def quests():  # rosa dos ventos: oito pontas, anel graduado, estrela polar
    img, d = canvas()
    circle(d, 122, 2.4)
    ticks(d, 108, 120, 32, 1.2, 180, long_every=4, long_r=100)
    circle(d, 46, 1.4, 200)
    for a in range(0, 360, 90):
        p, l, r = pt(96, a), pt(18, a - 45), pt(18, a + 45)
        poly(d, [p, l, (C, C), r], 2.4)
    for a in range(45, 360, 90):
        p, l, r = pt(62, a), pt(12, a - 45), pt(12, a + 45)
        poly(d, [p, l, (C, C), r], 1.6, 210)
    disc(d, C, C, 6)
    return finish(img)


def rune_ring():  # anel com runas geometricas (traços em celulas), deterministico
    img, d = canvas()
    rnd = random.Random(4151)
    circle(d, 124, 2.4)
    circle(d, 96, 2.4)
    n = 20
    for i in range(n):
        a0 = i * 360 / n
        cx, cy = pt(110, a0 + 360 / n / 2)
        # runa: 2-3 tracos entre pontos de uma grade 3x3 da celula, girada com o anel
        ang = math.radians(a0 + 360 / n / 2)
        grid = []
        for gy in (-1, 0, 1):
            for gx in (-1, 0, 1):
                lx, ly = gx * 5.5, gy * 7.5
                rx = lx * math.cos(ang) - ly * math.sin(ang)
                ry = lx * math.sin(ang) + ly * math.cos(ang)
                grid.append((cx + rx * SS, cy + ry * SS))
        strokes = rnd.randint(2, 3)
        used = rnd.sample(range(9), strokes + 1)
        for k in range(strokes):
            line(d, grid[used[k]], grid[used[k + 1]], 2, 235)
        line(d, pt(96, a0), pt(102, a0), 1.4, 180)
    return finish(img)


def orb():  # disco cheio de borda suave (fundo de medalhoes e gemas)
    img, d = canvas()
    circle_fill = [C - 124 * SS, C - 124 * SS, C + 124 * SS, C + 124 * SS]
    d.ellipse(circle_fill, fill=255)
    return finish(img)


SPRITES = {
    "sigil_overview.png": overview,
    "sigil_character.png": character,
    "sigil_body.png": body,
    "sigil_element.png": element,
    "sigil_skills.png": skills,
    "sigil_alerts.png": alerts,
    "sigil_bounty.png": bounty,
    "sigil_relics.png": relics,
    "sigil_quests.png": quests,
    "rune_ring.png": rune_ring,
    "orb.png": orb,
}


def render(name):
    mask = SPRITES[name]()
    rgba = Image.new("RGBA", (SIZE, SIZE), (255, 255, 255, 0))
    rgba.putalpha(mask)
    return rgba


def main():
    check = "--check" in sys.argv
    OUT.mkdir(parents=True, exist_ok=True)
    stale = []
    for name in SPRITES:
        img = render(name)
        path = OUT / name
        if check:
            if not path.exists() or Image.open(path).convert("RGBA").tobytes() != img.tobytes():
                stale.append(name)
        else:
            img.save(path, optimize=True)
            print("wrote", path.relative_to(ROOT))
    if check:
        if stale:
            print("stale sigils:", ", ".join(stale))
            return 1
        print("sigils up to date")
    return 0


if __name__ == "__main__":
    sys.exit(main())
