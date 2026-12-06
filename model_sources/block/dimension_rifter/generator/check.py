"""Validation: rest-pose bounds, pixel-size, and animated clipping (OBB SAT) for every animation."""
import itertools
import numpy as np
import rifter as R
import fk

SHRINK = 0.04
STEP = 0.05


def obb(pose, c):
    M = pose.cube(c)
    f, t = np.array(c['frm']), np.array(c['to'])
    ctr = (f + t) / 2
    half = (t - f) / 2 - SHRINK
    half = np.maximum(half, 0.01)
    A = M[:3, :3]
    axes = []
    hs = []
    for i in range(3):
        v = A[:, i]
        n = np.linalg.norm(v)
        axes.append(v / n)
        hs.append(half[i] * n)
    return (A @ ctr + M[:3, 3]), np.array(axes), np.array(hs)


def sat(a, b):
    ca, Aa, ha = a
    cb, Ab, hb = b
    T = cb - ca
    axes = list(Aa) + list(Ab)
    for i in range(3):
        for j in range(3):
            cr = np.cross(Aa[i], Ab[j])
            if np.linalg.norm(cr) > 1e-6:
                axes.append(cr / np.linalg.norm(cr))
    for L in axes:
        ra = np.sum(ha * np.abs(Aa @ L))
        rb = np.sum(hb * np.abs(Ab @ L))
        if abs(T @ L) > ra + rb:
            return False
    return True


def main():
    R.build(); R.build_anims()
    cubes = R.CUBES
    animated = set()
    for a in R.ANIMS:
        animated |= set(a.tracks)

    def dyn(b):
        while b:
            if b in animated:
                return True
            b = R.BONES[b]['parent']
        return False
    isdyn = np.array([dyn(c['bone']) for c in cubes])
    bone_of = [c['bone'] for c in cubes]

    # ---------- rest bounds
    rest = fk.Pose()
    lo, hi = np.full(3, 1e9), np.full(3, -1e9)
    out = []
    for c in cubes:
        M = rest.cube(c)
        P = fk.corners(c)
        W = (M[:3, :3] @ P.T).T + M[:3, 3]
        lo, hi = np.minimum(lo, W.min(0)), np.maximum(hi, W.max(0))
        if (W[:, 0].min() < -8.01 or W[:, 0].max() > 8.01 or W[:, 2].min() < -8.01 or W[:, 2].max() > 8.01
                or W[:, 1].min() < -0.01 or W[:, 1].max() > 32.01):
            out.append((c['name'], W.min(0).round(2).tolist(), W.max(0).round(2).tolist()))
    print('REST bounds', lo.round(2), hi.round(2))
    print('  outside 16x32x16 volume:', out or 'none')

    # ---------- rest overlaps between different bones (intentional contacts, reported)
    def overlaps(pose):
        ob = [obb(pose, c) for c in cubes]
        C = np.array([o[0] for o in ob])
        rad = np.array([np.linalg.norm(o[2]) for o in ob])
        D = np.linalg.norm(C[:, None] - C[None], axis=-1)
        cand = np.argwhere(np.triu(D < rad[:, None] + rad[None], 1))
        res = set()
        for i, j in cand:
            if bone_of[i] == bone_of[j]:
                continue
            if not (isdyn[i] or isdyn[j]):
                continue
            if sat(ob[i], ob[j]):
                res.add((i, j))
        return res
    rest_ov = overlaps(rest)
    print('REST contacts between moving parts (accepted joints):', sorted({(cubes[i]['name'], cubes[j]['name']) for i, j in rest_ov}))

    # ---------- per animation
    total = 0
    for a in R.ANIMS:
        hits = {}
        ext_lo, ext_hi = np.full(3, 1e9), np.full(3, -1e9)
        for t in np.arange(0, a.length + 1e-6, STEP):
            pose = fk.Pose(a, float(t))
            for i, j in overlaps(pose) - rest_ov:
                key = (cubes[i]['name'], cubes[j]['name'])
                hits.setdefault(key, []).append(round(float(t), 2))
            for c in cubes:
                if not isdyn[cubes.index(c)] if False else False:
                    pass
        # animated extents
        for t in np.arange(0, a.length + 1e-6, 0.1):
            pose = fk.Pose(a, float(t))
            for k, c in enumerate(cubes):
                if not isdyn[k]:
                    continue
                M = pose.cube(c)
                W = (M[:3, :3] @ fk.corners(c).T).T + M[:3, 3]
                ext_lo, ext_hi = np.minimum(ext_lo, W.min(0)), np.maximum(ext_hi, W.max(0))
        total += len(hits)
        print(f'{a.short:15s} clips={len(hits):3d} extents={ext_lo.round(2).tolist()}..{ext_hi.round(2).tolist()}')
        for k, ts in sorted(hits.items(), key=lambda kv: -len(kv[1]))[:12]:
            print(f'      {k[0]} x {k[1]} @ {ts[0]}..{ts[-1]} ({len(ts)} samples)')
    print('TOTAL clip pairs:', total)


if __name__ == '__main__':
    main()
