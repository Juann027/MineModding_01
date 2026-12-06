"""Tiny software rasteriser for preview renders and animation GIFs (orthographic)."""
import sys
import numpy as np
from PIL import Image, ImageFilter
import rifter as R
import fk

VIEWS = {
    'front': (0, 0, 1),
    'rear': (0, 0, -1),
    'side': (-1, 0, 0),
    'left': (1, 0, 0),
    'persp': (-0.62, -0.42, 0.66),     # from front-right, slightly above
    'persp2': (0.62, -0.35, -0.70),    # from rear-left
    'top': (0.0001, -1, 0.0002),
}
LIGHT = np.array([0.35, 1.0, -0.55]); LIGHT /= np.linalg.norm(LIGHT)


def load_tex():
    a = np.array(Image.open('out/dimension_rifter.png').convert('RGBA')).astype(np.float32)
    g = np.array(Image.open('out/dimension_rifter_glowmask.png').convert('RGBA'))[..., 3] > 0
    return a, g


def render(pose, view='persp', W=520, H=760, ppu=19.0, center=(0, 16, 0), bloom=True, bg=(24, 26, 33)):
    tex, glow = load_tex()
    d = np.array(VIEWS[view] if isinstance(view, str) else view, float)
    d /= np.linalg.norm(d)
    up = np.array([0, 1.0, 0])
    right = np.cross(d, up); right /= np.linalg.norm(right)
    cup = np.cross(right, d)
    cen = np.array(center, float)
    col = np.zeros((H, W, 3), np.float32); col[:] = bg
    gl = np.zeros((H, W, 3), np.float32)
    zb = np.full((H, W), np.inf, np.float32)
    for c in R.CUBES:
        M = pose.cube(c)
        for dname, mat in c['faces'].items():
            if mat is None:
                continue
            P = np.array(fk.FACE_CORNERS[dname](c['frm'], c['to']), float)
            Pw = (M[:3, :3] @ P.T).T + M[:3, 3]
            rel = Pw - cen
            sx = W / 2 + (rel @ right) * ppu
            sy = H / 2 - (rel @ cup) * ppu
            sz = rel @ d
            n = np.cross(Pw[3] - Pw[0], Pw[1] - Pw[0])
            nn = np.linalg.norm(n)
            if nn < 1e-9:
                continue
            n /= nn
            if n @ d >= 0:          # back-face
                continue
            shade = 0.42 + 0.58 * max(0.0, float(n @ LIGHT)) + 0.08 * max(0.0, float(-n @ d))
            u1, v1, u2, v2 = c['uv'][dname]
            uv = np.array([[u1, v1], [u2, v1], [u2, v2], [u1, v2]], float)
            for tri in ((0, 1, 2), (0, 2, 3)):
                _tri(col, gl, zb, tex, glow, sx[list(tri)], sy[list(tri)], sz[list(tri)], uv[list(tri)],
                     (u1, v1, u2, v2), shade)
    out = col
    if bloom:
        g = Image.fromarray(np.clip(gl, 0, 255).astype(np.uint8)).filter(ImageFilter.GaussianBlur(ppu * 0.35))
        out = out + np.asarray(g, np.float32) * 0.85
    return Image.fromarray(np.clip(out, 0, 255).astype(np.uint8))


def _tri(col, gl, zb, tex, glow, xs, ys, zs, uv, rect, shade):
    H, W = zb.shape
    x0, x1 = int(max(0, np.floor(xs.min()))), int(min(W - 1, np.ceil(xs.max())))
    y0, y1 = int(max(0, np.floor(ys.min()))), int(min(H - 1, np.ceil(ys.max())))
    if x1 < x0 or y1 < y0:
        return
    X, Yg = np.meshgrid(np.arange(x0, x1 + 1) + 0.5, np.arange(y0, y1 + 1) + 0.5)
    (ax, bx, cx), (ay, by, cy) = xs, ys
    den = (by - cy) * (ax - cx) + (cx - bx) * (ay - cy)
    if abs(den) < 1e-9:
        return
    w0 = ((by - cy) * (X - cx) + (cx - bx) * (Yg - cy)) / den
    w1 = ((cy - ay) * (X - cx) + (ax - cx) * (Yg - cy)) / den
    w2 = 1 - w0 - w1
    eps = -1e-4
    m = (w0 >= eps) & (w1 >= eps) & (w2 >= eps)
    if not m.any():
        return
    z = w0 * zs[0] + w1 * zs[1] + w2 * zs[2]
    sub = zb[y0:y1 + 1, x0:x1 + 1]
    m &= z < sub - 1e-4
    if not m.any():
        return
    u = w0 * uv[0, 0] + w1 * uv[1, 0] + w2 * uv[2, 0]
    v = w0 * uv[0, 1] + w1 * uv[1, 1] + w2 * uv[2, 1]
    u1, v1, u2, v2 = rect
    ui = np.clip(np.floor(u), min(u1, u2), max(u1, u2) - 1).astype(int)
    vi = np.clip(np.floor(v), min(v1, v2), max(v1, v2) - 1).astype(int)
    px = tex[vi, ui]
    gm = glow[vi, ui]
    rgb = px[..., :3] * np.where(gm, 1.0, shade)[..., None]
    sub[m] = z[m]
    col[y0:y1 + 1, x0:x1 + 1][m] = rgb[m]
    g = gl[y0:y1 + 1, x0:x1 + 1]
    g[m] = np.where(gm[m][:, None], px[..., :3][m], 0)


def sheet(pose, views=('front', 'side', 'rear', 'persp'), **kw):
    ims = [render(pose, v, **kw) for v in views]
    W = sum(i.width for i in ims)
    out = Image.new('RGB', (W, ims[0].height))
    x = 0
    for i in ims:
        out.paste(i, (x, 0)); x += i.width
    return out


if __name__ == '__main__':
    R.build(); R.build_anims(); R.build_atlas()
    anim = None
    t = 0.0
    if len(sys.argv) > 2:
        anim = next(a for a in R.ANIMS if a.short == sys.argv[1]); t = float(sys.argv[2])
    pose = fk.Pose(anim, t)
    sheet(pose).save(sys.argv[-1] if sys.argv[-1].endswith('.png') else '/tmp/sheet.png')
