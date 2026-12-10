"""Forward kinematics matching Blockbench edit space (three.js, Euler ZYX, degrees)."""
import math
import numpy as np
import rifter as R


def rot_m(rx, ry, rz):
    x, y, z = map(math.radians, (rx, ry, rz))
    cx, sx, cy, sy, cz, sz = math.cos(x), math.sin(x), math.cos(y), math.sin(y), math.cos(z), math.sin(z)
    Rx = np.array([[1, 0, 0], [0, cx, -sx], [0, sx, cx]])
    Ry = np.array([[cy, 0, sy], [0, 1, 0], [-sy, 0, cy]])
    Rz = np.array([[cz, -sz, 0], [sz, cz, 0], [0, 0, 1]])
    return Rz @ Ry @ Rx


def T(v):
    m = np.eye(4)
    m[:3, 3] = v
    return m


def M3(r3, s=(1, 1, 1)):
    m = np.eye(4)
    m[:3, :3] = r3 @ np.diag(s)
    return m


class Pose:
    def __init__(self, anim=None, t=0.0):
        self.anim, self.t = anim, t
        self.cache = {}
        self.exp = {}
        if anim:
            for b, chs in anim.tracks.items():
                for ch, pts in chs.items():
                    self.exp[(b, ch)] = R.expand(pts)

    def chan(self, b, ch, default):
        e = self.exp.get((b, ch))
        if e is None:
            return default
        return R.sample(e, self.t)

    def bone(self, name):
        if name in self.cache:
            return self.cache[name]
        b = R.BONES[name]
        par = self.bone(b['parent']) if b['parent'] else np.eye(4)
        o = np.array(b['origin'])
        rot = self.chan(name, 'rotation', (0, 0, 0))
        pos = self.chan(name, 'position', (0, 0, 0))
        scl = self.chan(name, 'scale', (1, 1, 1))
        r = rot_m(b['rot'][0] + rot[0], b['rot'][1] + rot[1], b['rot'][2] + rot[2])
        m = par @ T(pos) @ T(o) @ M3(r, scl) @ T(-o)
        self.cache[name] = m
        return m

    def cube(self, c):
        o = np.array(c['origin'])
        return self.bone(c['bone']) @ T(o) @ M3(rot_m(*c['rot'])) @ T(-o)


def corners(c):
    f, t = c['frm'], c['to']
    return np.array([[x, y, z] for x in (f[0], t[0]) for y in (f[1], t[1]) for z in (f[2], t[2])])


FACE_CORNERS = {
    # (top-left, top-right, bottom-right, bottom-left) as seen from outside, matching Blockbench UV orientation
    'north': lambda f, t: [(t[0], t[1], f[2]), (f[0], t[1], f[2]), (f[0], f[1], f[2]), (t[0], f[1], f[2])],
    'south': lambda f, t: [(f[0], t[1], t[2]), (t[0], t[1], t[2]), (t[0], f[1], t[2]), (f[0], f[1], t[2])],
    'east': lambda f, t: [(t[0], t[1], t[2]), (t[0], t[1], f[2]), (t[0], f[1], f[2]), (t[0], f[1], t[2])],
    'west': lambda f, t: [(f[0], t[1], f[2]), (f[0], t[1], t[2]), (f[0], f[1], t[2]), (f[0], f[1], f[2])],
    'up': lambda f, t: [(f[0], t[1], f[2]), (t[0], t[1], f[2]), (t[0], t[1], t[2]), (f[0], t[1], t[2])],
    'down': lambda f, t: [(f[0], f[1], t[2]), (t[0], f[1], t[2]), (t[0], f[1], f[2]), (f[0], f[1], f[2])],
}
