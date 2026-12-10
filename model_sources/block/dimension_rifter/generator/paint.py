"""Dimension Rifter — procedural pixel-art face painter.

Every face is painted at 2 px per Blockbench unit with a fixed palette,
directional bevels (light from top-left), painted AO and intentional
pixel clusters. Returns RGB, a boolean glow mask and is fully deterministic.
"""
import numpy as np

def hx(s):
    s = s.lstrip('#')
    return (int(s[0:2], 16), int(s[2:4], 16), int(s[4:6], 16))

STONE = [hx(c) for c in ['#0a0b10', '#101219', '#171923', '#1e2130', '#262a3b', '#30354a']]
METAL = [hx(c) for c in ['#141820', '#1d212d', '#262c3b', '#303647', '#3c4458', '#4b546a', '#657084', '#8c97ab']]
GOLD = [hx(c) for c in ['#3a2f1d', '#5a4b2e', '#7a6741', '#988251', '#B29A65', '#ccb67f', '#e6d6a3']]
CYAN = [hx(c) for c in ['#0a3442', '#126680', '#1fa2c6', '#48E4FF', '#a2f3ff', '#e9fdff']]
VIOL = [hx(c) for c in ['#1f1038', '#382070', '#5a38ad', '#8756E8', '#ab8cf6', '#ddd0ff']]
MAG = [hx(c) for c in ['#360d42', '#66217d', '#9e3cc0', '#D35DF5', '#ea9bff', '#fbe3ff']]
GLASS = [hx(c) for c in ['#07090f', '#0b0e17', '#10141f']]
ENERGY = {'cyan': CYAN, 'violet': VIOL, 'magenta': MAG}


def P(pal, i):
    return pal[max(0, min(len(pal) - 1, i))]


# ---------------------------------------------------------------- glyphs
def _circle(n):
    c = (n - 1) / 2
    pts = []
    for y in range(n):
        for x in range(n):
            d = ((x - c) ** 2 + (y - c) ** 2) ** 0.5
            if abs(d - c) < 0.62:
                pts.append((x, y))
    return pts


def glyph(rng, n):
    """Procedural 'dimensional symbol' on an n x n grid (n odd)."""
    m = n // 2
    prims = {
        'ring': _circle(n),
        'v': [(m, y) for y in range(n)],
        'h': [(x, m) for x in range(n)],
        'd1': [(i, i) for i in range(n)],
        'd2': [(n - 1 - i, i) for i in range(n)],
        'dot': [(m, m)],
        'tri': [(m, 0)] + [(m - k, k * 2) for k in range(1, m + 1) if k * 2 < n] +
               [(m + k, k * 2) for k in range(1, m + 1) if k * 2 < n] + [(x, n - 1) for x in range(n)],
        'chev': [(i, abs(m - i)) for i in range(n)],
        'bar2': [(x, 1) for x in range(1, n - 1)] + [(x, n - 2) for x in range(1, n - 1)],
        'corner': [(0, 0), (1, 0), (0, 1), (n - 1, n - 1), (n - 2, n - 1), (n - 1, n - 2)],
    }
    keys = list(prims)
    first = rng.choice(['ring', 'tri', 'chev', 'bar2', 'v'])
    chosen = {first}
    for _ in range(rng.integers(1, 3)):
        chosen.add(rng.choice(keys))
    pts = set()
    for k in chosen:
        pts.update(prims[k])
    return [(x, y) for x, y in pts if 0 <= x < n and 0 <= y < n]


# ---------------------------------------------------------------- canvas
class Face:
    def __init__(self, w, h, base):
        self.w, self.h = w, h
        self.rgb = np.zeros((h, w, 3), np.uint8)
        self.rgb[:] = base
        self.glow = np.zeros((h, w), bool)

    def px(self, x, y, c, glow=None):
        if 0 <= x < self.w and 0 <= y < self.h:
            self.rgb[y, x] = c
            if glow is not None:
                self.glow[y, x] = glow

    def rect(self, x0, y0, x1, y1, c, glow=None):
        x0, y0 = max(0, x0), max(0, y0)
        x1, y1 = min(self.w, x1), min(self.h, y1)
        if x1 > x0 and y1 > y0:
            self.rgb[y0:y1, x0:x1] = c
            if glow is not None:
                self.glow[y0:y1, x0:x1] = glow

    def bevel(self, pal, base_i, light=2, dark=-2, sides=True):
        w, h = self.w, self.h
        if h >= 2:
            self.rect(0, 0, w, 1, P(pal, base_i + light))
            self.rect(0, h - 1, w, h, P(pal, base_i + dark))
        if w >= 2 and sides:
            self.rect(0, 1, 1, h - 1, P(pal, base_i + light - 1))
            self.rect(w - 1, 1, w, h - 1, P(pal, base_i + dark + 1))

    def darken_rows(self, n, f=0.62):
        for i in range(min(n, self.h)):
            k = f + (1 - f) * (i / max(1, n))
            self.rgb[self.h - 1 - i] = (self.rgb[self.h - 1 - i] * k).astype(np.uint8)


def shift_of(d):
    return 1 if d == 'up' else (-1 if d == 'down' else 0)


# ---------------------------------------------------------------- materials
def p_stone(w, h, d, rng, engrave=None, band=None, ao=0):
    s = shift_of(d)
    b = 2 + s
    f = Face(w, h, P(STONE, b))
    if w >= 8 and h >= 6:
        bh = 8 if h >= 14 else h
        y, row = 0, 0
        while y < h:
            x = -int(rng.integers(3, 8)) if row % 2 else 0
            while x < w:
                bw = int(rng.integers(9, 17))
                x1, y1 = min(w, x + bw), min(h, y + bh)
                tone = P(STONE, b + (1 if rng.random() < 0.18 else 0))
                f.rect(x, y, x1, y1, tone)
                f.rect(x, y, x1, y + 1, P(STONE, b + 2))           # lit top lip
                f.rect(max(0, x), y + 1, max(0, x) + 1, y1 - 1, P(STONE, b + 1))
                f.rect(x, y1 - 2, x1, y1 - 1, P(STONE, b - 1))       # under-shadow
                f.rect(x, y1 - 1, x1, y1, P(STONE, 0))               # mortar
                f.rect(x1 - 1, y, x1, y1, P(STONE, 0))
                x += bw
            y += bh
            row += 1
    else:
        f.bevel(STONE, b, 2, -2)
    # intentional 2-px clusters (not noise)
    n = int(w * h * 0.025)
    for _ in range(n):
        x, y = int(rng.integers(1, max(2, w - 2))), int(rng.integers(1, max(2, h - 2)))
        if tuple(f.rgb[y, x]) != P(STONE, b):
            continue
        c = P(STONE, b + 1) if rng.random() < 0.5 else P(STONE, b - 1)
        f.px(x, y, c)
        if rng.random() < 0.5:
            f.px(x + 1, y, c)
        else:
            f.px(x, y + 1, c)
    if w * h >= 220 and rng.random() < 0.6:   # one hairline crack
        x, y = int(rng.integers(2, w - 2)), int(rng.integers(1, h // 2 + 1))
        for _ in range(int(rng.integers(4, 9))):
            f.px(x, y, P(STONE, 0))
            f.px(x + 1, y, P(STONE, b + 2))
            x += int(rng.integers(-1, 2))
            y += 1
    if engrave and w >= 9 and h >= 7:
        n = 7 if (w >= 14 and h >= 11) else 5
        count = 2 if w >= 3 * n + 6 else 1
        for k in range(count):
            cx = int(w * (k + 1) / (count + 1)) if count > 1 else w // 2
            ox, oy = cx - n // 2, (h - n) // 2
            for gx, gy in glyph(rng, n):
                x, y = ox + gx, oy + gy
                if engrave == 'carve':
                    f.px(x, y, P(STONE, 0))
                    if 0 <= y + 1 < h and tuple(f.rgb[y + 1, x]) != P(STONE, 0):
                        f.px(x, y + 1, P(STONE, b + 2))
                elif engrave == 'gold':
                    f.px(x, y, GOLD[4])
                    if 0 <= y + 1 < h:
                        f.px(x, y + 1, GOLD[1])
                else:
                    pal = ENERGY[engrave]
                    f.px(x, y, pal[3], True)
            if engrave in ENERGY:
                f.px(cx, oy + n // 2, ENERGY[engrave][5], True)
    if band is not None:
        r = band
        f.rect(0, r - 1, w, r, P(STONE, 0))
        f.rect(0, r + 1, w, r + 2, P(STONE, 0)) if r + 2 <= h else None
        for x in range(w):
            c = CYAN[4] if (x % 6) in (0, 1) else CYAN[3]
            f.px(x, r, c, True)
    if ao:
        f.darken_rows(ao)
    return f


def p_metal(w, h, d, rng, panel=True, chan=None, ticks=False, plain=False):
    s = shift_of(d)
    b = 3 + s
    f = Face(w, h, P(METAL, b))
    if h >= 4 and d not in ('up', 'down'):
        t = max(1, int(h * 0.3))
        f.rect(0, 0, w, t, P(METAL, b + 1))
        f.rect(0, h - t, w, h, P(METAL, b - 1))
        for x in range(0, w, 2):                       # dithered transition rows
            f.px(x, t, P(METAL, b + 1))
            f.px(x + 1, h - t - 1, P(METAL, b - 1))
    if not plain and w >= 6 and h >= 5:                # single directional streak
        x0 = int(w * 0.7)
        for y in range(h):
            x = x0 - int(y * 0.7)
            f.px(x, y, P(METAL, b + 1))
            f.px(x + 1, y, P(METAL, b + 2))
    if ticks and w >= 3:
        for x in range(1, w - 1, 3):
            f.rect(x, 1, x + 1, h - 1, P(METAL, b - 2))
    if panel and w >= 8 and h >= 8:
        m = 2
        f.rect(m, m, w - m, m + 1, P(METAL, b - 2))
        f.rect(m, m, m + 1, h - m, P(METAL, b - 2))
        f.rect(m, h - m - 1, w - m, h - m, P(METAL, b + 2))
        f.rect(w - m - 1, m + 1, w - m, h - m, P(METAL, b + 2))
        for (x, y) in [(1, 1), (w - 2, 1), (1, h - 2), (w - 2, h - 2)]:
            f.px(x, y, METAL[7])
            f.px(x, y + 1, METAL[0])
    f.bevel(METAL, b, 3, -2)
    if chan:
        pal = ENERGY[chan]
        if h >= w:
            cx = w // 2
            f.rect(cx - 1, 1, cx + 1, h - 1, METAL[0]) if w >= 4 else None
            for y in range(1, h - 1):
                f.px(cx, y, pal[4] if y % 5 == 0 else pal[3], True)
        else:
            cy = h // 2
            for x in range(1, w - 1):
                f.px(x, cy, pal[4] if x % 5 == 0 else pal[3], True)
    return f


def p_gold(w, h, d, rng):
    s = shift_of(d)
    b = 4 + s
    f = Face(w, h, P(GOLD, b))
    if h >= 6:
        cy = h // 2
        f.rect(0, cy, w, cy + 1, P(GOLD, b - 2))
        f.rect(0, cy + 1, w, cy + 2, P(GOLD, b + 2))
    if w >= 8 and h >= 4:
        for x in range(3, w - 3, 5):
            f.px(x, 1, P(GOLD, b + 2))
            f.px(x, h - 2, P(GOLD, b - 2))
    f.bevel(GOLD, b, 2, -3)
    return f


def p_energy(w, h, d, rng, col):
    pal = ENERGY[col]
    f = Face(w, h, pal[2])
    f.glow[:] = True
    lo = min(w, h)
    for k in range((lo + 1) // 2):
        idx = min(5, 1 + k)
        f.rect(k, k, w - k, h - k, pal[idx])
    if w >= 4 and h >= 4:
        long_h = w >= h
        for i in range(0, max(w, h), 4):
            if long_h:
                f.px(i, h // 2, pal[5], True)
            else:
                f.px(w // 2, i, pal[5], True)
    return f


def p_glass(w, h, d, rng, col='cyan'):
    f = Face(w, h, GLASS[1])
    for y in range(0, h, 2):
        f.rect(0, y, w, y + 1, GLASS[2])
    pal = ENERGY[col]
    if d == 'up':
        f.rect(0, 0, w, 1, METAL[5])
        f.rect(0, h - 1, w, h, METAL[1])
        f.rect(0, 0, 1, h, METAL[4])
        f.rect(w - 1, 0, w, h, METAL[2])
        # header bar + coordinate dial + glyph rows
        f.rect(1, 1, w - 1, 2, pal[1], True)
        dial = _circle(5)
        for x, y in dial:
            f.px(w - 7 + x, 2 + y if h > 7 else y, pal[3], True)
        f.px(w - 5, 4 if h > 7 else 2, VIOL[4], True)
        cx = 2
        while cx + 3 < w - 7:
            for gx, gy in glyph(rng, 3):
                c = pal[4] if rng.random() < 0.3 else pal[3]
                if rng.random() < 0.15:
                    c = MAG[4]
                f.px(cx + gx, 2 + gy if h > 6 else gy, c, True)
            cx += 4
    else:
        f.bevel(METAL, 2, 2, -1)
    return f


def p_core(w, h, d, rng, col):
    pal = ENERGY[col]
    f = Face(w, h, pal[3])
    f.glow[:] = True
    for y in range(h):
        for x in range(w):
            u, v = x / max(1, w - 1), y / max(1, h - 1)
            if u + v < 1 and u < v:
                c = pal[2]
            elif u + v < 1:
                c = pal[4]
            elif u > v:
                c = pal[3]
            else:
                c = pal[2]
            f.px(x, y, c, True)
    f.rect(0, 0, w, 1, pal[5], True)
    f.rect(0, 0, 1, h, pal[4], True)
    if w >= 3 and h >= 3:
        f.px(w // 2, h // 2, CYAN[5], True)
        f.px(w // 2 - 1, h // 2 + 1, CYAN[4], True)
    return f


def p_shell(w, h, d, rng):
    f = Face(w, h, METAL[1])
    for y in range(h):
        for x in range(w):
            if (x // 2 + y // 2) % 2 == 0:
                f.px(x, y, VIOL[1])
    for x in range(w):
        f.px(x, 0, CYAN[3], True)
        f.px(x, h - 1, CYAN[2], True)
    for y in range(h):
        f.px(0, y, CYAN[3], True)
        f.px(w - 1, y, CYAN[2], True)
    if w >= 3 and h >= 3:
        f.px(w // 2, h // 2, MAG[4], True)
    return f


def p_rune(w, h, d, rng, col='violet', back=False):
    f = Face(w, h, STONE[1])
    f.bevel(METAL, 4, 2, -3)
    if back:
        f.rect(1, 1, w - 1, h - 1, METAL[2])
        f.px(w // 2, h // 2, GOLD[4])
        return f
    pal = ENERGY[col]
    n = 5 if min(w, h) >= 7 else 3
    ox, oy = (w - n) // 2, (h - n) // 2
    for gx, gy in glyph(rng, n):
        f.px(ox + gx, oy + gy, pal[3], True)
    f.px(ox + n // 2, oy + n // 2, pal[5], True)
    return f


def p_socket(w, h, d, rng):
    f = Face(w, h, STONE[0])
    if d == 'up':
        cx, cy = (w - 1) / 2, (h - 1) / 2
        for y in range(h):
            for x in range(w):
                r = ((x - cx) ** 2 + (y - cy) ** 2) ** 0.5
                if r < 0.8:
                    f.px(x, y, CYAN[5], True)
                elif r < 1.6:
                    f.px(x, y, CYAN[3], True)
                elif r < 2.3:
                    f.px(x, y, CYAN[1], True)
    else:
        f.bevel(STONE, 1, 2, -1)
    return f


def p_emitter(w, h, d, rng):
    f = p_gold(w, h, d, rng)
    if d == 'up':
        cx, cy = (w - 1) / 2, (h - 1) / 2
        for y in range(h):
            for x in range(w):
                r = ((x - cx) ** 2 + (y - cy) ** 2) ** 0.5
                if r < 1.2:
                    f.px(x, y, CYAN[5], True)
                elif r < 2.4:
                    f.px(x, y, CYAN[3], True)
                elif r < 3.2:
                    f.px(x, y, STONE[0])
                elif 3.8 < r < 4.6 and (x + y) % 2 == 0:
                    f.px(x, y, CYAN[2], True)
    return f


def p_vent(w, h, d, rng):
    f = p_metal(w, h, d, rng, panel=False, plain=True)
    for y in range(2, h - 2, 2):
        f.rect(2, y, w - 2, y + 1, METAL[0])
        for x in range(3, w - 3, 3):
            f.px(x, y, VIOL[2], True)
    return f


def p_conduit(w, h, d, rng):
    f = p_metal(w, h, d, rng, panel=False, plain=True)
    if d == 'up':
        cx = w // 2
        for y in range(h):
            f.px(cx, y, CYAN[4] if y % 4 == 0 else CYAN[3], True)
    for y in range(1, h, 4):
        f.rect(0, y, w, y + 1, GOLD[3])
    return f


def p_ring_in(w, h, d, rng, col):
    f = p_metal(w, h, d, rng, panel=False, plain=True)
    pal = ENERGY[col]
    if h >= w:
        cx = w // 2
        for y in range(h):
            f.px(cx, y, pal[4] if y % 3 == 0 else pal[3], True)
    else:
        cy = h // 2
        for x in range(w):
            f.px(x, cy, pal[4] if x % 3 == 0 else pal[3], True)
    return f


def p_petal_in(w, h, d, rng):
    f = p_metal(w, h, d, rng, panel=False, plain=True)
    f.rect(1, 1, w - 1, h - 1, METAL[1])
    cx = w // 2
    for y in range(1, h - 1):
        f.px(cx, y, VIOL[3], True)
    for y in range(2, h - 2, 3):
        f.px(cx - 1, y, VIOL[2], True)
        f.px(cx + 1, y + 1, VIOL[2], True)
        if cx - 2 >= 1:
            f.px(cx - 2, y, CYAN[3], True)
        if cx + 2 < w - 1:
            f.px(cx + 2, y + 1, CYAN[3], True)
    f.px(cx, 1, MAG[5], True)
    return f


def p_keycap(w, h, d, rng, col):
    pal = ENERGY[col]
    if d == 'up':
        f = Face(w, h, pal[2])
        f.glow[:] = True
        f.px(0, 0, pal[4], True)
        f.px(w - 1, h - 1, pal[1], True)
        return f
    f = Face(w, h, METAL[2])
    f.bevel(METAL, 2, 2, -1)
    return f


def paint(mat, w, h, d, rng):
    m = mat.split(':')
    k = m[0]
    a = m[1] if len(m) > 1 else None
    if k == 'stone':
        return p_stone(w, h, d, rng, engrave=a)
    if k == 'stone_ao':
        return p_stone(w, h, d, rng, engrave=a, ao=3)
    if k == 'plinth':
        return p_stone(w, h, d, rng, band=2, ao=1) if d not in ('up', 'down') else p_stone(w, h, d, rng)
    if k == 'metal':
        return p_metal(w, h, d, rng)
    if k == 'metal_plain':
        return p_metal(w, h, d, rng, panel=False, plain=True)
    if k == 'metal_chan':
        return p_metal(w, h, d, rng, panel=False, chan=a or 'cyan')
    if k == 'ring_out':
        return p_metal(w, h, d, rng, panel=False, ticks=True, plain=True)
    if k == 'gold':
        return p_gold(w, h, d, rng)
    if k == 'energy':
        return p_energy(w, h, d, rng, a)
    if k == 'glass':
        return p_glass(w, h, d, rng)
    if k == 'core':
        return p_core(w, h, d, rng, a)
    if k == 'shell':
        return p_shell(w, h, d, rng)
    if k == 'rune':
        return p_rune(w, h, d, rng, a or 'violet')
    if k == 'rune_back':
        return p_rune(w, h, d, rng, back=True)
    if k == 'socket':
        return p_socket(w, h, d, rng)
    if k == 'emitter':
        return p_emitter(w, h, d, rng)
    if k == 'vent':
        return p_vent(w, h, d, rng)
    if k == 'conduit':
        return p_conduit(w, h, d, rng)
    if k == 'ring_in':
        return p_ring_in(w, h, d, rng, a)
    if k == 'petal_in':
        return p_petal_in(w, h, d, rng)
    if k == 'keycap':
        return p_keycap(w, h, d, rng, a)
    raise ValueError(mat)


def p_ring_face(w, h, d, rng, col):
    pal = ENERGY[col]
    f = Face(w, h, METAL[3])
    if h == 1:
        for x in range(w):
            f.px(x, 0, pal[3] if x % 2 == 0 else METAL[5], x % 2 == 0)
        return f
    if w == 1:
        for y in range(h):
            f.px(0, y, pal[3] if y % 2 == 0 else METAL[5], y % 2 == 0)
        return f
    f.bevel(METAL, 3, 3, -2)
    if w >= h:
        cy = h // 2
        for x in range(1, w - 1):
            f.px(x, cy, pal[4] if x % 3 == 0 else pal[3], True)
    else:
        cx = w // 2
        for y in range(1, h - 1):
            f.px(cx, y, pal[4] if y % 3 == 0 else pal[3], True)
    return f


_paint_base = paint


def paint(mat, w, h, d, rng):
    if mat.startswith('ring_face'):
        return p_ring_face(w, h, d, rng, mat.split(':')[1])
    return _paint_base(mat, w, h, d, rng)


def p_deck(w, h, d, rng):
    """Top deck of the foundation: dark plate with a gold-inlaid dimensional sigil."""
    f = p_metal(w, h, d, rng, panel=False, plain=True)
    f.rect(1, 1, w - 1, h - 1, STONE[2])
    cx, cy = (w - 1) / 2, (h - 1) / 2
    for y in range(h):
        for x in range(w):
            r = ((x - cx) ** 2 + (y - cy) ** 2) ** 0.5
            if abs(r - min(w, h) * 0.43) < 0.55:
                f.px(x, y, GOLD[4])
            elif abs(r - min(w, h) * 0.34) < 0.5 and (x + y) % 3 != 0:
                f.px(x, y, CYAN[2], True)
            elif r < min(w, h) * 0.3 and (x * 7 + y * 3) % 11 == 0:
                f.px(x, y, STONE[4])
    for k in range(8):
        import math as _m
        a = _m.pi / 4 * k + _m.pi / 8
        for t in range(int(min(w, h) * 0.44), int(min(w, h) * 0.5) + 2):
            f.px(int(round(cx + _m.cos(a) * t)), int(round(cy + _m.sin(a) * t)), GOLD[2])
    f.bevel(METAL, 3, 3, -2)
    return f


_paint_base2 = paint


def paint(mat, w, h, d, rng):
    if mat == 'deck':
        return p_deck(w, h, d, rng)
    return _paint_base2(mat, w, h, d, rng)
