"""Dimension Rifter (RespectCraft) — reproducible GeckoLib asset generator.

Run:  python3 rifter.py            -> writes out/dimension_rifter.bbmodel + PNGs
      python3 check.py             -> bounds + animated clipping validation

All geometry uses Blockbench edit-space conventions (three.js, Euler ZYX,
degrees). Animation tracks are authored as three.js-space deltas and converted
to Blockbench/GeckoLib keyframe space (rot X,Y and pos X negated) on export.
"""
import json, math, uuid, base64, io
import numpy as np
from PIL import Image
import paint

NS = uuid.UUID('9a3c51e4-2f6b-4d7e-8c1a-5b0f3e7d2a61')
PX = 2            # texels per Blockbench unit
ATLAS = 256


def uid(s):
    return str(uuid.uuid5(NS, s))


# =================================================================== rig data
BONES = {}
BONE_ORDER = []
CUBES = []


def bone(name, parent, origin, rot=(0, 0, 0)):
    assert name not in BONES, name
    BONES[name] = dict(name=name, parent=parent, origin=list(map(float, origin)),
                       rot=list(map(float, rot)), children=[], cubes=[])
    BONE_ORDER.append(name)
    if parent:
        BONES[parent]['children'].append(name)
    return name


DIRS = ['north', 'east', 'south', 'west', 'up', 'down']


def _norm(a):
    a = ((a + 180) % 360) - 180
    return 180.0 if a == -180 else float(a)


def cube(b, name, frm, to, mat='metal', origin=None, rot=(0, 0, 0), ov=None, hide=(), var=None):
    frm = [float(v) for v in frm]
    to = [float(v) for v in to]
    for i in range(3):
        s = to[i] - frm[i]
        assert s > 0, (name, frm, to)
        assert abs(s * PX - round(s * PX)) < 1e-6, ('non pixel size', name, s)
    if origin is None:
        origin = [(frm[i] + to[i]) / 2 for i in range(3)]
    faces = {}
    for d in DIRS:
        if d in hide:
            faces[d] = None
        else:
            faces[d] = (ov or {}).get(d, mat)
    c = dict(name=name, bone=b, frm=frm, to=to, origin=[float(v) for v in origin],
             rot=[_norm(r) for r in rot], faces=faces, var=var)
    CUBES.append(c)
    BONES[b]['cubes'].append(c)
    return c


def boxc(b, name, center, size, **kw):
    frm = [center[i] - size[i] / 2 for i in range(3)]
    to = [center[i] + size[i] / 2 for i in range(3)]
    return cube(b, name, frm, to, **kw)


def ring_xz(b, prefix, center, n, r_in, radial, L, height, mats, offset=0.0, clamp=None):
    """Segmented ring lying in the XZ plane (normal +Y). Inner face = west."""
    cx, cy, cz = center
    rm = r_in + radial / 2
    for k in range(n):
        th = offset + 360.0 * k / n
        boxc(b, f'{prefix}_seg{k:02d}', (cx + rm, cy, cz), (radial, height, L), mat=mats['side'],
             origin=center, rot=(0, th, 0), ov={'west': mats['in'], 'east': mats['out']}, var=prefix)
    if clamp:
        for k, th in enumerate(clamp['angles']):
            boxc(b, f'{prefix}_clamp{k}', (cx + clamp['r_in'] + clamp['radial'] / 2, cy, cz),
                 (clamp['radial'], clamp['height'], clamp['L']), mat='gold', origin=center,
                 rot=(0, th, 0), ov={'west': clamp.get('in', 'gold')}, var=prefix + 'c')


def ring_yz(b, prefix, center, n, r_in, radial, L, axial, mats, offset=0.0, clamp=None):
    """Segmented ring lying in the YZ plane (normal +X, spins about X). Inner face = down."""
    cx, cy, cz = center
    rm = r_in + radial / 2
    for k in range(n):
        th = offset + 360.0 * k / n
        boxc(b, f'{prefix}_seg{k:02d}', (cx, cy + rm, cz), (axial, radial, L), mat=mats['side'],
             origin=center, rot=(th, 0, 0), ov={'down': mats['in'], 'up': mats['out']}, var=prefix)
    if clamp:
        for k, th in enumerate(clamp['angles']):
            boxc(b, f'{prefix}_clamp{k}', (cx, cy + clamp['r_in'] + clamp['radial'] / 2, cz),
                 (clamp['axial'], clamp['radial'], clamp['L']), mat='gold', origin=center,
                 rot=(th, 0, 0), ov={'down': clamp.get('in', 'gold')}, var=prefix + 'c')


# =================================================================== geometry
C = (0.0, 17.0, 0.0)          # reactor centre
CORNERS = {'ne': (1, -1), 'nw': (-1, -1), 'se': (1, 1), 'sw': (-1, 1)}   # north = -Z
ARM_YAW = {'se': 45, 'sw': -45, 'ne': 135, 'nw': -135}


def build():
    bone('root', None, (0, 0, 0))

    # ---------------------------------------------------------- foundation
    bone('foundation', 'root', (0, 0, 0))
    bone('base_plating', 'foundation', (0, 0, 0))
    bp = 'base_plating'
    cube(bp, 'plinth', (-8, 0, -8), (8, 2.5, 8), mat='plinth', ov={'up': 'stone'}, hide=('down',))
    cube(bp, 'plinth_trim', (-7.5, 2.5, -7.5), (7.5, 3.5, 7.5), mat='metal_plain', hide=('down',))
    cube(bp, 'body', (-6, 3.5, -4.5), (6, 8.5, 6), mat='stone_ao:gold', hide=('down',),
         ov={'north': 'stone', 'up': 'stone'})
    cube(bp, 'body_cap', (-6.5, 8.5, -5), (6.5, 9.5, 6.5), mat='metal', ov={'up': 'deck'})
    for k, (sx, sz) in CORNERS.items():
        x0, x1 = sorted((sx * 5.5, sx * 8))
        z0, z1 = sorted((sz * 5.5, sz * 8))
        cube(bp, f'corner_post_{k}', (x0, 2.5, z0), (x1, 10, z1), mat='metal', hide=('down',), var='post')
        x0, x1 = sorted((sx * 5, sx * 8))
        z0, z1 = sorted((sz * 5, sz * 8))
        cube(bp, f'corner_cap_{k}', (x0, 10, z0), (x1, 11, z1), mat='gold', var='cap')
    cube(bp, 'console_base', (-5, 3.5, -7.5), (5, 5, -4.5), mat='stone:cyan', hide=('down',),
         ov={'up': 'stone', 'east': 'stone', 'west': 'stone'})
    cube(bp, 'console_step', (-5, 5, -6), (5, 6.5, -4.5), mat='stone', hide=('down',))
    cube(bp, 'rear_housing', (-2, 3.5, 6), (2, 7.5, 7.5), mat='metal', ov={'south': 'vent'}, hide=('down',))

    bone('energy_channels', 'foundation', (0, 6, 0))
    ec = 'energy_channels'
    for s, nm in ((1, 'east'), (-1, 'west')):
        inner = 'west' if s > 0 else 'east'
        x0, x1 = sorted((s * 6, s * 6.5))
        cube(ec, f'channel_{nm}', (x0, 3.5, 0.25), (x1, 8.5, 1.25), mat='energy:cyan', hide=(inner, 'up', 'down'))
        x0, x1 = sorted((s * 6, s * 7))
        cube(ec, f'rail_{nm}_a', (x0, 3.5, -0.75), (x1, 8.5, 0.25), mat='metal_plain', hide=(inner, 'up', 'down'), var='rail')
        cube(ec, f'rail_{nm}_b', (x0, 3.5, 1.25), (x1, 8.5, 2.25), mat='metal_plain', hide=(inner, 'up', 'down'), var='rail')
    for s, nm in ((1, 'r'), (-1, 'l')):
        x0, x1 = sorted((s * 3.5, s * 4.5))
        cube(ec, f'channel_back_{nm}', (x0, 3.5, 6), (x1, 8.5, 6.5), mat='energy:violet', hide=('north', 'up', 'down'))
        for j, (a, bb) in enumerate(((2.5, 3.5), (4.5, 5.5))):
            x0, x1 = sorted((s * a, s * bb))
            cube(ec, f'rail_back_{nm}{j}', (x0, 3.5, 6), (x1, 8.5, 7), mat='metal_plain', hide=('north', 'up', 'down'), var='rail')

    # control console (tilted 40 deg toward the player)
    bone('control_console', 'foundation', (0, 8.5, -4.5), rot=(-40, 0, 0))
    cc = 'control_console'
    cube(cc, 'console_frame', (-5, 7, -9), (5, 8.5, -4.5), mat='metal')
    cube(cc, 'console_cheek_l', (-5.5, 6.5, -9), (-5, 8.5, -4.5), mat='gold', var='cheek')
    cube(cc, 'console_cheek_r', (5, 6.5, -9), (5.5, 8.5, -4.5), mat='gold', var='cheek')
    bone('console_display', cc, (-1.75, 8.75, -6))
    cube('console_display', 'display_glass', (-4.5, 8.5, -7.25), (1, 9, -4.75), mat='metal_plain',
         ov={'up': 'glass'}, hide=('down',), var='display')
    bone('console_glyphs', cc, (-2.25, 8.75, -8))
    for i, x in enumerate((-4.5, -3.25, -2, -0.75)):
        cube('console_glyphs', f'glyph_key_{i}', (x, 8.5, -8.5), (x + 1, 9, -7.5),
             mat='keycap:' + ('cyan' if i % 2 == 0 else 'violet'), hide=('down',), var=f'key{i % 2}')
    bone('key_receptacle', cc, (3, 8.5, -6))
    kr = 'key_receptacle'
    cube(kr, 'socket_wall_l', (1.5, 8.5, -7.5), (2, 10, -4.5), mat='gold', hide=('down',), var='sw')
    cube(kr, 'socket_wall_r', (4, 8.5, -7.5), (4.5, 10, -4.5), mat='gold', hide=('down',), var='sw')
    cube(kr, 'socket_wall_f', (2, 8.5, -7.5), (4, 9.5, -7), mat='gold', hide=('down',))
    cube(kr, 'socket_wall_b', (2, 8.5, -5), (4, 10, -4.5), mat='gold', hide=('down',))
    cube(kr, 'socket_core', (2, 8.5, -7), (4, 9, -5), mat='socket', hide=('down',))
    cube(kr, 'socket_tooth_l', (1.5, 10, -6.75), (2, 10.5, -5.75), mat='metal_plain', var='tooth')
    cube(kr, 'socket_tooth_r', (4, 10, -6.75), (4.5, 10.5, -5.75), mat='metal_plain', var='tooth')

    bone('lower_mechanisms', 'foundation', (0, 10, 0))
    lm = 'lower_mechanisms'
    cube(lm, 'reactor_pedestal', (-3.5, 9.5, -3.5), (3.5, 10, 3.5), mat='gold', ov={'up': 'emitter'}, hide=('down',))
    for k, (sx, sz) in CORNERS.items():
        yaw = 45 if sx * sz > 0 else -45
        boxc(lm, f'conduit_{k}', (sx * 4.25, 10, sz * 4.25), (1, 1, 3), mat='conduit', rot=(0, yaw, 0),
             hide=('down',), var='conduit')

    # ---------------------------------------------------------- front prongs (low, keep the reactor visible)
    for k in ('ne', 'nw'):
        sx, sz = CORNERS[k]
        px, pz = sx * 6.5, sz * 6.5
        tilt = (-15, 0, -15 * sx)
        cube(bp, f'front_prong_{k}', (px - 0.5, 11, pz - 0.5), (px + 0.5, 13.5, pz + 0.5), mat='gold',
             origin=(px, 11, pz), rot=tilt, hide=('down',), var='prong')
        cube(bp, f'front_prong_tip_{k}', (px - 0.25, 13.5, pz - 0.25), (px + 0.25, 14.5, pz + 0.25), mat='energy:cyan',
             origin=(px, 11, pz), rot=tilt, hide=('down',), var='prongtip')

    # ---------------------------------------------------------- support frame (two rear pylons = rear arch)
    bone('support_frame', 'root', (0, 11, 0))
    sf = 'support_frame'
    for k in ('se', 'sw'):
        sx, sz = CORNERS[k]

        def rng2(a, b_):
            return sorted((sx * a, sx * b_)), sorted((sz * a, sz * b_))
        (x0, x1), (z0, z1) = rng2(5.5, 8)
        cube(sf, f'pylon_low_{k}', (x0, 11, z0), (x1, 14.5, z1), mat='metal', hide=('down',), var='pylon_low')
        inner = {'north' if sz > 0 else 'south': 'metal_chan:cyan', 'west' if sx > 0 else 'east': 'metal_chan:cyan'}
        (x0, x1), (z0, z1) = rng2(6, 7.5)
        cube(sf, f'pylon_shaft_{k}', (x0, 14.5, z0), (x1, 21, z1), mat='metal_plain', ov=inner,
             hide=('up', 'down'), var='shaft')
        (x0, x1), (z0, z1) = rng2(5.5, 7.5)
        cube(sf, f'pylon_collar_{k}', (x0, 17, z0), (x1, 18, z1), mat='gold', var='collar')
        (x0, x1), (z0, z1) = rng2(5.75, 7.75)
        cube(sf, f'pylon_high_{k}', (x0, 21, z0), (x1, 24.5, z1), mat='metal', var='pylon_high')
        (x0, x1), (z0, z1) = rng2(5.5, 8)
        cube(sf, f'pylon_cap_{k}', (x0, 24.5, z0), (x1, 25.5, z1), mat='gold', var='pcap')
        (x0, x1), (z0, z1) = rng2(6.25, 7.25)
        cube(sf, f'pylon_spire_{k}', (x0, 25.5, z0), (x1, 28.5, z1), mat='metal', ov={'up': 'gold'}, var='spire')
        cube(sf, f'pylon_spire_gem_{k}', (x0 + 0.25, 28.5, z0 + 0.25), (x1 - 0.25, 29.5, z1 - 0.25), mat='energy:violet', var='sgem')
        boxc(sf, f'halo_bracket_{k}', (sx * 4.9, 25.5, sz * 4.9), (1, 1, 3), mat='metal_plain',
             ov={'up': 'gold'}, rot=(0, 45 * sx * sz, 0), var='bracket')

    # ---------------------------------------------------------- reactor
    bone('reactor', 'root', C)
    bone('core_float', 'reactor', C)
    bone('core_inner', 'core_float', C)
    boxc('core_inner', 'core_crystal_a', C, (2.5, 2.5, 2.5), mat='core:violet', rot=(45, 0, 35.264))
    boxc('core_inner', 'core_spindle', C, (1, 3.5, 1), mat='core:cyan', rot=(0, 45, 0))
    bone('core_outer', 'core_float', C)
    for s, nm in ((1, 'top'), (-1, 'bottom')):
        boxc('core_outer', f'core_cap_{nm}', (0, C[1] + s * 3.0, 0), (1.5, 0.5, 1.5), mat='shell', rot=(0, 45, 0), var='cap')
    bone('core_fragments', 'core_float', C)
    bone('fragments_a', 'core_fragments', C, rot=(20, 0, 0))
    bone('fragments_b', 'core_fragments', C, rot=(0, 0, -20))
    cols = ['cyan', 'violet', 'magenta']
    for g, base in (('a', 0), ('b', 60)):
        for i in range(3):
            th = math.radians(base + 120 * i)
            r = 3.3
            h = 0.35 if (i % 2 == 0) else -0.35
            ci = (i + (g == 'b')) % 3
            boxc(f'fragments_{g}', f'fragment_{g}{i}', (r * math.sin(th), C[1] + h, r * math.cos(th)), (0.5, 1, 0.5),
                 mat='core:' + cols[ci], rot=(0, base + 120 * i, 25), var=f'frag{ci}')

    bone('containment_ring_inner', 'reactor', C, rot=RING_REST['inner'])
    ring_yz('containment_ring_inner', 'ring_inner', C, 8, 4.35, 0.5, 2.0, 1.0,
            {'side': 'ring_face:violet', 'in': 'ring_in:violet', 'out': 'ring_out'}, offset=22.5,
            clamp={'angles': [0, 180], 'r_in': 4.35, 'radial': 0.5, 'axial': 1.5, 'L': 1.0})
    bone('containment_ring_middle', 'reactor', C, rot=RING_REST['middle'])
    ring_yz('containment_ring_middle', 'ring_middle', C, 10, 5.05, 1.0, 2.5, 1.0,
            {'side': 'ring_face:magenta', 'in': 'ring_in:magenta', 'out': 'ring_out'}, offset=0,
            clamp={'angles': [90, 270], 'r_in': 5.05, 'radial': 1.0, 'axial': 1.5, 'L': 1.0})
    bone('containment_ring_outer', 'reactor', C, rot=RING_REST['outer'])
    ring_xz('containment_ring_outer', 'ring_outer', C, 12, 6.3, 0.5, 2.5, 1.5,
            {'side': 'metal_plain', 'in': 'ring_in:cyan', 'out': 'ring_out'}, offset=15,
            clamp={'angles': [0, 90, 180, 270], 'r_in': 6.3, 'radial': 0.5, 'height': 2.5, 'L': 1.0})

    # rear stabilizer arms (hinged on the rear pylons)
    for k, nm in (('se', 'stabilizer_rear_east'), ('sw', 'stabilizer_rear_west')):
        sx, sz = CORNERS[k]
        px, py, pz = sx * 6.25, 23.0, sz * 6.25
        b = bone(nm, 'reactor', (px, py, pz), rot=(-12, ARM_YAW[k], 0))
        _arm(b, k, px, py, pz, 3.0)

    # ---------------------------------------------------------- upper assembly
    bone('upper_assembly', 'root', (0, 27, 0))
    bone('upper_halo', 'upper_assembly', (0, 26.5, 0))
    ring_xz('upper_halo', 'halo', (0, 26.5, 0), 12, 5.2, 1.0, 2.5, 1.0,
            {'side': 'metal', 'in': 'ring_in:violet', 'out': 'ring_out'}, offset=15,
            clamp={'angles': [0, 90, 180, 270], 'r_in': 5.0, 'radial': 1.5, 'height': 1.0, 'L': 1.0, 'in': 'energy:violet'})
    # front stabilizer arms hang from the halo toward the core
    for k, nm in (('ne', 'stabilizer_front_east'), ('nw', 'stabilizer_front_west')):
        sx, sz = CORNERS[k]
        px, py, pz = sx * 4.03, 26.0, sz * 4.03
        b = bone(nm, 'upper_halo', (px, py, pz), rot=(-70, ARM_YAW[k], 0))
        _arm(b, k, px, py, pz, 2.5)
    for i in range(3):
        th = 120.0 * i
        orb = bone(f'rune_plate_{i + 1:02d}', 'upper_assembly', (0, 25.75, 0))
        px, pz = 3.2 * math.sin(math.radians(th)), 3.2 * math.cos(math.radians(th))
        fb = bone(f'rune_plate_{i + 1:02d}_face', orb, (px, 25.75, pz), rot=(0, th, 0))
        cube(fb, f'rune_slab_{i + 1}', (px - 1.5, 24.25, pz - 0.25), (px + 1.5, 27.25, pz + 0.25), mat='metal_plain',
             ov={'south': 'rune:' + ['violet', 'cyan', 'magenta'][i], 'north': 'rune_back'}, var=f'rune{i}')
        cube(fb, f'rune_finial_{i + 1}', (px - 0.5, 27.25, pz - 0.25), (px + 0.5, 27.75, pz + 0.25), mat='gold', var='finial')
    bone('retractable_mechanisms', 'upper_assembly', (0, 27.5, 0))
    for nm, th in (('south', 0), ('east', 90), ('north', 180), ('west', -90)):
        px, pz = 5 * math.sin(math.radians(th)), 5 * math.cos(math.radians(th))
        pb = bone(f'petal_{nm}', 'retractable_mechanisms', (px, 27.5, pz), rot=(-30, th, 0))
        cube(pb, f'petal_plate_{nm}', (px - 1.5, 27.5, pz - 0.25), (px + 1.5, 31.5, pz + 0.25), mat='metal',
             ov={'north': 'petal_in'}, var='petal')
        cube(pb, f'petal_spine_{nm}', (px - 0.5, 27.75, pz + 0.25), (px + 0.5, 31.25, pz + 0.75), mat='gold',
             ov={'south': 'metal_chan:magenta'}, hide=('north',), var='spine')
    bone('aperture_ring', 'upper_assembly', (0, 31.5, 0))
    ring_xz('aperture_ring', 'aperture', (0, 31.5, 0), 8, 1.8, 0.5, 1.0, 1.0,
            {'side': 'gold', 'in': 'energy:magenta', 'out': 'gold'}, offset=22.5)

    # ---------------------------------------------------------- FX anchors
    bone('fx_anchors', 'root', (0, 0, 0))
    bone('fx_ground_sigil', 'fx_anchors', (0, 0, 0))
    bone('fx_rift_origin', 'fx_anchors', (0, 29, 0))
    bone('fx_energy_emission', 'fx_anchors', (0, 32, 0))
    bone('fx_core', 'core_float', C)
    bone('fx_console', 'console_display', (-1.75, 9, -6))
    bone('fx_key_insert', 'key_receptacle', (3, 9, -6))


RING_REST = {'inner': (0, 40, -10), 'middle': (0, -50, 15), 'outer': (0, 0, 8)}


def _arm(b, k, px, py, pz, beam):
    cube(b, f'arm_beam_{k}_{b}', (px - 0.5, py - 0.5, pz - beam), (px + 0.5, py + 0.5, pz + 0.5), mat='metal_plain',
         ov={'up': 'metal_chan:cyan'}, var=f'arm{beam}')
    cube(b, f'arm_claw_{k}_{b}', (px - 0.75, py - 0.75, pz - beam - 1), (px + 0.75, py + 0.75, pz - beam), mat='gold', var='claw')
    cube(b, f'arm_crystal_{k}_{b}', (px - 0.25, py - 0.25, pz - beam - 1.5), (px + 0.25, py + 0.25, pz - beam - 1),
         mat='energy:cyan', var='armc')


# =================================================================== animations
ANIMS = []


def ease_fn(e):
    if e == 'lin':
        return lambda t: t
    if e == 'io':
        return lambda t: t * t * (3 - 2 * t)
    if e == 'in':
        return lambda t: t * t * t
    if e == 'out':
        return lambda t: 1 - (1 - t) ** 3
    if e == 'ob':          # out-back (small overshoot)
        s = 1.6
        return lambda t: 1 + (s + 1) * (t - 1) ** 3 + s * (t - 1) ** 2
    raise ValueError(e)


class Anim:
    def __init__(self, name, length, loop):
        self.name = 'animation.dimension_rifter.' + name
        self.short = name
        self.length = length
        self.loop = loop
        self.tracks = {}
        ANIMS.append(self)

    def key(self, bone_, ch, pts):
        """pts: list of (t, (x,y,z), ease) ; ease applies to the segment ending at this key."""
        assert bone_ in BONES, bone_
        self.tracks.setdefault(bone_, {})[ch] = pts
        return self

    def rot(self, b, *pts):
        return self.key(b, 'rotation', [_p(p) for p in pts])

    def pos(self, b, *pts):
        return self.key(b, 'position', [_p(p) for p in pts])

    def scl(self, b, *pts):
        return self.key(b, 'scale', [_p(p, scale=True) for p in pts])


def _p(p, scale=False):
    t, v = p[0], p[1]
    e = p[2] if len(p) > 2 else 'io'
    if isinstance(v, (int, float)):
        v = (v, v, v) if scale else v
    return (round(float(t), 3), tuple(float(x) for x in v), e)


def expand(pts, step=0.1):
    out = [(pts[0][0], pts[0][1])]
    for (t0, v0, _), (t1, v1, e) in zip(pts, pts[1:]):
        if e == 'lin' or v0 == v1:
            out.append((t1, v1))
            continue
        f = ease_fn(e)
        n = max(1, int(math.floor((t1 - t0) / step + 0.5)))
        for i in range(1, n + 1):
            u = i / n
            k = f(u)
            out.append((t0 + (t1 - t0) * u, tuple(a + (b - a) * k for a, b in zip(v0, v1))))
    res = []
    for t, v in out:
        t = math.floor(t * 20 + 0.5) / 20
        if res and abs(res[-1][0] - t) < 1e-6:
            res[-1] = (t, v)
        else:
            res.append((t, v))
    return res


def sample(pts, t):
    """Linear sample of an expanded track (three-space)."""
    e = pts
    if t <= e[0][0]:
        return e[0][1]
    for (t0, v0), (t1, v1) in zip(e, e[1:]):
        if t0 <= t <= t1:
            u = 0 if t1 == t0 else (t - t0) / (t1 - t0)
            return tuple(a + (b - a) * u for a, b in zip(v0, v1))
    return e[-1][1]


def R(x=0, y=0, z=0):
    return (x, y, z)


def Y(v):
    return (0, v, 0)


def build_anims():
    RI, RM, RO = 'containment_ring_inner', 'containment_ring_middle', 'containment_ring_outer'
    ARMS = ['stabilizer_rear_east', 'stabilizer_rear_west', 'stabilizer_front_east', 'stabilizer_front_west']
    PETALS = ['petal_south', 'petal_east', 'petal_north', 'petal_west']
    RUNES = [f'rune_plate_{i:02d}' for i in (1, 2, 3)]
    FACES = [f'rune_plate_{i:02d}_face' for i in (1, 2, 3)]
    # ring orientation deltas that bring the gimbal into a "locked" formation
    AI, AM, AO = (50, 10), (-40, -15), (-8,)          # inner+middle face the player (XY plane), outer level
    XI, XM = (50, 10), (50, -15)                      # rift: inner XY plane, middle YZ plane (orthogonal)

    # ------------------------------------------------ dormant (8 s loop)
    a = Anim('dormant', 8.0, 'loop')
    a.pos('core_float', (0, Y(-0.5)), (4, Y(-0.3)), (8, Y(-0.5)))
    a.scl('core_fragments', (0, 0.85), (8, 0.85))
    a.rot('core_outer', (0, R(0, 0, 0)), (8, R(0, 90, 0), 'lin'))
    a.scl('core_inner', (0, 0.9), (4, 0.96), (8, 0.9))
    for p in PETALS:
        a.rot(p, (0, R(-8)), (8, R(-8)))
    for r in RUNES:
        a.pos(r, (0, Y(-0.6)), (8, Y(-0.6)))
    for arm in ARMS:
        a.rot(arm, (0, R(-8)), (8, R(-8)))
    a.rot(RO, (0, R(0, 0, -8)), (8, R(0, 0, -8)))

    # ------------------------------------------------ idle (12 s loop)
    a = Anim('idle', 12.0, 'loop')
    a.pos('core_float', (0, Y(0)), (3, Y(0.2)), (6, Y(0)), (9, Y(-0.2)), (12, Y(0)))
    a.rot('core_inner', (0, R(0, 0, 0)), (12, R(0, 360, 0), 'lin'))
    a.scl('core_inner', (0, 1), (3, 1.06), (6, 1), (9, 1.06), (12, 1))
    a.rot('core_outer', (0, R(0, 0, 0)), (12, R(0, -180, 0), 'lin'))
    a.rot('core_fragments', (0, R(0, 0, 0)), (12, R(0, 360, 0), 'lin'))
    a.rot(RI, (0, R(0, 0, 0)), (3, R(180, 0, 5), 'lin'), (6, R(360, 0, 0), 'lin'), (9, R(540, 0, -5), 'lin'), (12, R(720, 0, 0), 'lin'))
    a.rot(RM, (0, R(0, 0, 0)), (6, R(-180, 10, 0), 'lin'), (12, R(-360, 0, 0), 'lin'))
    a.rot(RO, (0, R(0, 0, 0)), (12, R(0, 180, 0), 'lin'))
    a.rot('aperture_ring', (0, R(0, 0, 0)), (12, R(0, 180, 0), 'lin'))
    for i, r in enumerate(RUNES):
        a.rot(r, (0, R(0, 0, 0)), (12, R(0, 360, 0), 'lin'))
        ph = i * 4.0
        pts = [(t, Y(0.25 * math.sin(2 * math.pi * (t + ph) / 12))) for t in (0, 1.5, 3, 4.5, 6, 7.5, 9, 10.5, 12)]
        a.pos(r, *[(t, v, 'lin') for t, v in pts])
    for i, arm in enumerate(ARMS):
        ph = i * 1.5
        pts = [(float(t), R(2.5 * math.sin(2 * math.pi * (t + ph) / 6))) for t in np.arange(0, 12.01, 1.0)]
        a.rot(arm, *[(t, v, 'lin') for t, v in pts])
    for p in PETALS:
        a.rot(p, (0, R(0)), (6, R(3)), (12, R(0)))

    # ------------------------------------------------ interact (1.2 s once)
    a = Anim('interact', 1.2, 'once')
    a.rot('control_console', (0, R(0)), (0.25, R(6), 'ob'), (0.9, R(6)), (1.2, R(0)))
    a.pos('console_glyphs', (0, Y(0)), (0.15, Y(0.25), 'out'), (0.45, Y(0.05)), (0.75, Y(0)))
    a.pos('key_receptacle', (0, Y(0)), (0.3, Y(0.4), 'ob'), (0.9, Y(0.4)), (1.2, Y(0)))
    a.pos('core_float', (0, Y(0)), (0.15, Y(-0.15), 'out'), (0.45, Y(0.2), 'out'), (1.2, Y(0)))
    a.scl('core_inner', (0, 1), (0.4, 1.2, 'ob'), (1.2, 1))
    a.rot(RI, (0, R(0)), (0.3, R(-20, 12, 0), 'out'), (0.8, R(0)), (1.2, R(0)))
    a.rot(RM, (0, R(0)), (0.35, R(25, -10, 0), 'out'), (0.85, R(0)), (1.2, R(0)))
    a.rot(RO, (0, R(0)), (0.4, R(0, -15, -8), 'out'), (0.9, R(0)), (1.2, R(0)))
    for i, p in enumerate(PETALS):
        a.rot(p, (0, R(0)), (0.3 + 0.04 * i, R(7), 'out'), (1.2, R(0)))

    # ------------------------------------------------ scanning (4 s loop)
    a = Anim('scanning', 4.0, 'loop')
    a.rot(RI, (0, R(0)), (0.8, R(90, *AI)), (2.0, R(90, *AI)), (2.8, R(180, *AI)), (3.3, R(180, *AI)), (4.0, R(180, 0, 0)))
    a.rot(RM, (0, R(0)), (0.8, R(0, *AM)), (1.0, R(0, *AM)), (1.8, R(180, *AM)), (2.8, R(180, *AM)),
          (3.6, R(180, 0, 0)), (4.0, R(180, 0, 0)))
    a.rot(RO, (0, R(0)), (0.8, R(0, 0, *AO)), (1.0, R(0, 0, *AO)), (1.8, R(0, 90, *AO)), (2.8, R(0, 90, *AO)),
          (3.6, R(0, 180, 0)), (4.0, R(0, 180, 0)))
    a.rot('core_inner', (0, R(0)), (4, R(0, 720, 0), 'lin'))
    a.scl('core_inner', *[(float(t), 1.12 if int(round(t * 2)) % 2 == 1 else 1.0) for t in np.arange(0, 4.01, 0.5)])
    a.pos('core_float', (0, Y(0)), (0.6, Y(0.15)), (3.4, Y(0.15)), (4, Y(0)))
    a.rot('core_fragments', (0, R(0)), (4, R(0, 360, 0), 'lin'))
    for r in RUNES:
        a.rot(r, (0, R(0)), (0.8, R(0)), (1.4, R(0, 120, 0)), (2.0, R(0, 120, 0)), (2.6, R(0, 240, 0)),
              (3.2, R(0, 240, 0)), (3.8, R(0, 360, 0)), (4.0, R(0, 360, 0)))
    for f_ in FACES:
        a.rot(f_, (0, R(0)), (0.6, R(-30)), (3.4, R(-30)), (4.0, R(0)))
    for i, arm in enumerate(ARMS):
        a.rot(arm, (0, R(0)), (0.5 + 0.05 * i, R(-5)), (3.5, R(-5)), (4.0, R(0)))
    for p in PETALS:
        a.rot(p, (0, R(0)), (0.6, R(8)), (3.4, R(8)), (4.0, R(0)))
    a.rot('aperture_ring', (0, R(0)), (4, R(0, -360, 0), 'lin'))

    # ------------------------------------------------ access_granted (2 s once)
    a = Anim('access_granted', 2.0, 'once')
    for rb, s in ((RI, 1.06), (RM, 1.06), (RO, 1.04)):
        a.scl(rb, (0, 1), (0.35, 0.95, 'in'), (0.8, s, 'ob'), (1.4, s), (2.0, 1))
        a.pos(rb, (0, Y(0)), (0.35, Y(0)), (0.8, Y(0.3), 'out'), (1.4, Y(0.3)), (2.0, Y(0)))
    a.rot(RI, (0, R(0)), (0.35, R(-10), 'in'), (0.8, R(0, *AI), 'ob'), (1.4, R(0, *AI)), (2.0, R(0)))
    a.rot(RM, (0, R(0)), (0.35, R(0)), (0.8, R(0, *AM), 'ob'), (1.4, R(0, *AM)), (2.0, R(0)))
    a.rot(RO, (0, R(0)), (0.35, R(0)), (0.8, R(0, 45, *AO), 'ob'), (1.4, R(0, 45, *AO)), (2.0, R(0, 90, 0)))
    a.pos('core_float', (0, Y(0)), (0.35, Y(-0.25), 'in'), (0.9, Y(0.6), 'ob'), (1.4, Y(0.6)), (2.0, Y(0)))
    a.scl('core_inner', (0, 1), (0.35, 0.8, 'in'), (0.8, 1.22, 'ob'), (1.4, 1.15), (2.0, 1))
    a.scl('core_fragments', (0, 1), (0.35, 0.9), (1.6, 0.9), (2.0, 1))
    for i, p in enumerate(PETALS):
        t0 = 0.55 + 0.06 * i
        a.rot(p, (0, R(0)), (0.35, R(-5), 'in'), (t0, R(-5)), (t0 + 0.4, R(40), 'ob'), (1.45, R(40)), (2.0, R(0)))
    for i, arm in enumerate(ARMS):
        sg = -1 if 'front' in arm else 1
        a.rot(arm, (0, R(0)), (0.35, R(-4 * sg), 'in'), (0.9, R(20 * sg), 'ob'), (1.4, R(20 * sg)), (2.0, R(0)))
    for r in RUNES:
        a.pos(r, (0, Y(0)), (0.5, Y(0)), (0.9, Y(0.8), 'ob'), (1.4, Y(0.8)), (2.0, Y(0)))
    a.pos('key_receptacle', (0, Y(0)), (0.3, Y(0.35), 'ob'), (1.5, Y(0.35)), (2.0, Y(0)))

    # ------------------------------------------------ access_denied (1 s once)
    a = Anim('access_denied', 1.0, 'once')
    a.rot(RI, (0, R(0)), (0.1, R(12, 6, 0), 'out'), (0.25, R(-8, -4, 0)), (0.4, R(4, 2, 0)), (0.7, R(0)))
    a.rot(RM, (0, R(0)), (0.12, R(0, -10, 4), 'out'), (0.3, R(0, 6, -3)), (0.5, R(0, -2, 0)), (0.75, R(0)))
    a.rot(RO, (0, R(0)), (0.15, R(0, 0, 4), 'out'), (0.35, R(0, 0, -3)), (0.6, R(0)))
    a.pos('core_float', (0, Y(0)), (0.08, (0.1, -0.05, 0)), (0.18, (-0.1, 0.05, 0)), (0.3, (0.05, 0, 0)), (0.5, Y(0)))
    a.scl('core_inner', (0, 1), (0.1, 0.85, 'out'), (0.3, 1.1), (0.6, 1))
    for p in PETALS:
        a.rot(p, (0, R(0)), (0.12, R(-6), 'out'), (0.6, R(-6)), (1.0, R(0)))
    for arm in ARMS:
        a.rot(arm, (0, R(0)), (0.12, R(-6), 'out'), (0.6, R(-6)), (1.0, R(0)))
    a.pos('key_receptacle', (0, Y(0)), (0.1, Y(0.15), 'out'), (0.35, Y(0)))

    ACT = dict(ring_scale=1.08, ring_lift=0.8, core=1.3, frag=0.9, arm=18, farm=-40, petal=55, rune=1.5, face=-35,
               halo=0.5, ap=1.3)
    c = ACT['core']
    ap = ACT['ap']

    def arm_target(arm):
        return ACT['farm'] if 'front' in arm else ACT['arm']

    # ------------------------------------------------ rift_opening (5 s once, holds last frame)
    a = Anim('rift_opening', 5.0, 'hold')
    a.pos('core_float', (0, Y(0)), (0.8, Y(-0.3), 'io'), (2.6, Y(-0.3)), (3.8, Y(c), 'ob'), (5.0, Y(c)))
    for rb in (RI, RM, RO):
        a.scl(rb, (0, 1), (0.8, 0.96, 'io'), (2.0, 0.96), (3.2, ACT['ring_scale'], 'ob'), (5.0, ACT['ring_scale']))
        a.pos(rb, (0, Y(0)), (2.0, Y(0)), (3.2, Y(ACT['ring_lift']), 'io'), (5.0, Y(ACT['ring_lift'])))
    a.rot(RI, (0, R(0)), (0.8, R(0)), (1.8, R(40), 'in'), (2.6, R(160, 25, 5), 'lin'), (3.4, R(380, *XI), 'lin'),
          (4.2, R(640, *XI), 'lin'), (5.0, R(900, *XI), 'lin'))
    a.rot(RM, (0, R(0)), (0.8, R(0)), (1.8, R(-30, 0, 0), 'in'), (2.6, R(-120, 25, -7), 'lin'),
          (3.4, R(-300, *XM), 'lin'), (4.2, R(-520, *XM), 'lin'), (5.0, R(-720, *XM), 'lin'))
    a.rot(RO, (0, R(0)), (0.8, R(0)), (1.8, R(0, 20, 0), 'in'), (2.6, R(0, 90, -4), 'lin'), (3.4, R(0, 200, -8), 'lin'),
          (4.2, R(0, 330, -8), 'lin'), (5.0, R(0, 450, -8), 'lin'))
    a.scl('core_fragments', (0, 1), (2.0, 1), (2.8, ACT['frag']), (5.0, ACT['frag']))
    a.rot('fragments_a', (0, R(0)), (3.6, R(0)), (4.4, R(-20, 0, 0), 'ob'), (5.0, R(-20, 0, 0)))
    a.rot('fragments_b', (0, R(0)), (3.6, R(0)), (4.4, R(0, 0, 20), 'ob'), (5.0, R(0, 0, 20)))
    a.rot('core_fragments', (0, R(0)), (3.6, R(0, 120, 0), 'in'), (5.0, R(0, 360, 0), 'lin'))
    a.rot('core_inner', (0, R(0)), (5.0, R(0, 900, 0), 'in'))
    a.scl('core_inner', (0, 1), (0.8, 0.85), (3.8, 1.05), (4.4, 1.25, 'out'), (5.0, 1.15, 'io'))
    a.rot('core_outer', (0, R(0)), (5.0, R(0, -540, 0), 'in'))
    a.scl('core_outer', (0, 1), (4.2, 1), (4.5, 1.12, 'out'), (5.0, 1.05, 'io'))
    for i, arm in enumerate(ARMS):
        t0 = 0.8 + 0.12 * i
        tg = arm_target(arm)
        a.rot(arm, (0, R(0)), (0.8, R(-6), 'io'), (t0, R(-6)), (t0 + 1.0, R(tg), 'ob'),
              (4.3, R(tg)), (4.5, R(tg + 6), 'out'), (5.0, R(tg)))
    for i, p in enumerate(PETALS):
        t0 = 2.2 + 0.15 * i
        a.rot(p, (0, R(0)), (0.8, R(-5), 'io'), (t0, R(-5)), (t0 + 1.2, R(ACT['petal']), 'ob'), (5.0, R(ACT['petal'])))
    for r in RUNES:
        a.pos(r, (0, Y(0)), (0.8, Y(-0.3)), (1.6, Y(-0.3)), (2.6, Y(ACT['rune']), 'ob'), (5.0, Y(ACT['rune'])))
        a.rot(r, (0, R(0)), (1.6, R(0)), (5.0, R(0, 360, 0), 'in'))
    for f_ in FACES:
        a.rot(f_, (0, R(0)), (3.6, R(0)), (4.4, R(ACT['face']), 'ob'), (5.0, R(ACT['face'])))
    a.scl('aperture_ring', (0, 1), (3.4, (1, 1, 1)), (4.2, (1.45, 1, 1.45), 'out'), (5.0, (ap, 1, ap)))
    a.rot('aperture_ring', (0, R(0)), (3.0, R(0)), (5.0, R(0, 360, 0), 'in'))

    # ------------------------------------------------ rift_active (6 s loop)
    a = Anim('rift_active', 6.0, 'loop')
    a.pos('core_float', (0, Y(c)), (1.5, Y(c + 0.15)), (3, Y(c)), (4.5, Y(c - 0.15)), (6, Y(c)))
    a.rot('core_inner', (0, R(0)), (6, R(0, 720, 0), 'lin'))
    a.scl('core_inner', *[(t, 1.24 if k % 2 else 1.15) for k, t in enumerate(np.arange(0, 6.01, 0.75))])
    a.rot('core_outer', (0, R(0)), (6, R(0, -360, 0), 'lin'))
    a.scl('core_outer', (0, 1.05), (6, 1.05))
    a.scl('core_fragments', (0, ACT['frag']), (6, ACT['frag']))
    a.rot('core_fragments', (0, R(0)), (6, R(0, 720, 0), 'lin'))
    a.rot('fragments_a', (0, R(-20, 0, 0)), (6, R(-20, 0, 0)))
    a.rot('fragments_b', (0, R(0, 0, 20)), (6, R(0, 0, 20)))
    for rb in (RI, RM, RO):
        a.scl(rb, (0, ACT['ring_scale']), (6, ACT['ring_scale']))
        a.pos(rb, (0, Y(ACT['ring_lift'])), (6, Y(ACT['ring_lift'])))
    a.rot(RI, (0, R(0, *XI)), (6, R(1440, *XI), 'lin'))
    a.rot(RM, (0, R(0, *XM)), (6, R(-1440, *XM), 'lin'))
    a.rot(RO, (0, R(0, 0, -8)), (6, R(0, 720, -8), 'lin'))
    for i, arm in enumerate(ARMS):
        ph = i * 0.75
        tg = arm_target(arm)
        pts = [(float(t), R(tg + 2 * math.sin(2 * math.pi * (t + ph) / 3))) for t in np.arange(0, 6.01, 0.75)]
        a.rot(arm, *[(t, v, 'lin') for t, v in pts])
    for i, p in enumerate(PETALS):
        ph = i * 0.75
        pts = [(float(t), R(ACT['petal'] + 2 * math.sin(2 * math.pi * (t + ph) / 3))) for t in np.arange(0, 6.01, 0.75)]
        a.rot(p, *[(t, v, 'lin') for t, v in pts])
    for r in RUNES:
        a.rot(r, (0, R(0)), (6, R(0, 360, 0), 'lin'))
        a.pos(r, (0, Y(ACT['rune'])), (1.5, Y(ACT['rune'] + 0.2)), (3, Y(ACT['rune'])), (4.5, Y(ACT['rune'] - 0.2)), (6, Y(ACT['rune'])))
    for f_ in FACES:
        a.rot(f_, (0, R(ACT['face'])), (6, R(ACT['face'])))
    a.scl('aperture_ring', (0, (ap, 1, ap)), (1.5, (ap + 0.05, 1, ap + 0.05)), (3, (ap, 1, ap)),
          (4.5, (ap + 0.05, 1, ap + 0.05)), (6, (ap, 1, ap)))
    a.rot('aperture_ring', (0, R(0)), (6, R(0, 360, 0), 'lin'))

    # ------------------------------------------------ rift_closing (3 s once)
    a = Anim('rift_closing', 3.0, 'once')
    a.pos('core_float', (0, Y(c)), (0.6, Y(c)), (1.8, Y(0), 'io'), (3.0, Y(0)))
    a.rot('core_inner', (0, R(0)), (3.0, R(0, 360, 0), 'out'))
    a.scl('core_inner', (0, 1.15), (1.8, 1.0), (3.0, 1.0))
    a.rot('core_outer', (0, R(0)), (3.0, R(0, -180, 0), 'out'))
    a.scl('core_outer', (0, 1.05), (1.5, 1.0), (3.0, 1.0))
    a.scl('core_fragments', (0, ACT['frag']), (1.8, ACT['frag']), (2.6, 1.0), (3.0, 1.0))
    a.rot('core_fragments', (0, R(0)), (3.0, R(0, 240, 0), 'out'))
    a.rot('fragments_a', (0, R(-20, 0, 0)), (1.6, R(-20, 0, 0)), (2.6, R(0)), (3.0, R(0)))
    a.rot('fragments_b', (0, R(0, 0, 20)), (1.6, R(0, 0, 20)), (2.6, R(0)), (3.0, R(0)))
    for rb in (RI, RM, RO):
        a.scl(rb, (0, ACT['ring_scale']), (1.8, ACT['ring_scale']), (2.6, 1.0), (3.0, 1.0))
        a.pos(rb, (0, Y(ACT['ring_lift'])), (1.8, Y(ACT['ring_lift'])), (2.6, Y(0)), (3.0, Y(0)))
    a.rot(RI, (0, R(0, *XI)), (0.8, R(300, *XI), 'lin'), (1.6, R(480, 25, 5), 'lin'), (2.4, R(540, 0, 0), 'out'), (3.0, R(540)))
    a.rot(RM, (0, R(0, *XM)), (0.8, R(-200, *XM), 'lin'), (1.5, R(-320, 25, -7), 'lin'),
          (2.6, R(-360, 0, 0), 'out'), (3.0, R(-360, 0, 0)))
    a.rot(RO, (0, R(0, 0, -8)), (0.8, R(0, 120, -8), 'lin'), (1.6, R(0, 170, -4), 'lin'), (2.4, R(0, 180, 0), 'out'), (3.0, R(0, 180, 0)))
    for i, arm in enumerate(ARMS):
        tg = arm_target(arm)
        a.rot(arm, (0, R(tg)), (1.85 + 0.05 * i, R(tg)), (2.8 + 0.05 * i, R(0), 'io'), (3.0, R(0)))
    for i, p in enumerate(PETALS):
        a.rot(p, (0, R(ACT['petal'])), (0.2 + 0.08 * i, R(ACT['petal'])), (1.4 + 0.08 * i, R(-4), 'io'), (2.0, R(0)), (3.0, R(0)))
    for r in RUNES:
        a.pos(r, (0, Y(ACT['rune'])), (1.0, Y(ACT['rune'])), (2.2, Y(0), 'io'), (3.0, Y(0)))
        a.rot(r, (0, R(0)), (3.0, R(0, 120, 0), 'out'))
    for f_ in FACES:
        a.rot(f_, (0, R(ACT['face'])), (0.6, R(ACT['face'])), (1.6, R(0), 'io'), (3.0, R(0)))
    a.scl('aperture_ring', (0, (ap, 1, ap)), (0.8, (ap, 1, ap)), (1.8, (1, 1, 1), 'io'), (3.0, (1, 1, 1)))
    a.rot('aperture_ring', (0, R(0)), (3.0, R(0, 180, 0), 'out'))


# =================================================================== texture atlas
def face_dims(c, d):
    s = [c['to'][i] - c['frm'][i] for i in range(3)]
    if d in ('north', 'south'):
        return s[0], s[1]
    if d in ('east', 'west'):
        return s[2], s[1]
    return s[0], s[2]


def build_atlas(size=ATLAS):
    keys = {}
    for c in CUBES:
        c['uv'] = {}
        for d, mat in c['faces'].items():
            if mat is None:
                continue
            w, h = face_dims(c, d)
            w, h = int(round(w * PX)), int(round(h * PX))
            dcls = d if d in ('up', 'down') else 'side'
            unique = mat.startswith(('glass', 'stone', 'plinth', 'rune', 'deck')) or w * h >= 48
            var = c['name'] + d if unique else c['var']
            k = (mat, w, h, dcls, var)
            keys.setdefault(k, []).append((c, d))
    items = sorted(keys.items(), key=lambda kv: (-kv[0][2], -kv[0][1]))
    rgb = np.zeros((size, size, 3), np.uint8)
    alpha = np.zeros((size, size), np.uint8)
    glow = np.zeros((size, size), bool)
    x = y = 1
    row_h = 0
    seed = 1234
    placed = 0
    for k, users in items:
        mat, w, h, dcls, var = k
        if x + w + 1 > size:
            x = 1
            y += row_h + 2
            row_h = 0
        if y + h + 1 > size:
            raise RuntimeError(f'atlas overflow at {placed}/{len(items)}')
        rng = np.random.default_rng(seed)
        seed += 7
        f = paint.paint(mat, w, h, dcls if dcls != 'side' else 'side', rng)
        rgb[y:y + h, x:x + w] = f.rgb
        alpha[y:y + h, x:x + w] = 255
        glow[y:y + h, x:x + w] = f.glow
        # 1 px gutter (edge extrusion) against sampling bleed
        rgb[y - 1, x:x + w] = f.rgb[0]
        rgb[y + h, x:x + w] = f.rgb[-1]
        rgb[y:y + h, x - 1] = f.rgb[:, 0]
        rgb[y:y + h, x + w] = f.rgb[:, -1]
        for c, d in users:
            c['uv'][d] = [x, y, x + w, y + h]
        x += w + 2
        row_h = max(row_h, h)
        placed += 1
    used_h = y + row_h + 1
    img = Image.fromarray(np.dstack([rgb, alpha]), 'RGBA')
    g = np.zeros((size, size, 4), np.uint8)
    g[..., :3] = rgb
    g[..., 3] = np.where(glow, 255, 0)
    gimg = Image.fromarray(g, 'RGBA')
    return img, gimg, dict(regions=len(items), used_height=used_h, faces=sum(len(u) for u in keys.values()))


# =================================================================== bbmodel export
def to_kf(ch, v):
    if ch == 'rotation':
        return {'x': round(-v[0], 4), 'y': round(-v[1], 4), 'z': round(v[2], 4)}
    if ch == 'position':
        return {'x': round(-v[0], 4), 'y': round(v[1], 4), 'z': round(v[2], 4)}
    return {'x': round(v[0], 4), 'y': round(v[1], 4), 'z': round(v[2], 4)}


def png_b64(img):
    buf = io.BytesIO()
    img.save(buf, 'PNG', optimize=True)
    return 'data:image/png;base64,' + base64.b64encode(buf.getvalue()).decode()


def bbmodel(atlas, glowmask):
    elements = []
    for c in CUBES:
        faces = {}
        for d in DIRS:
            if c['faces'][d] is None:
                faces[d] = {'uv': [0, 0, 0, 0], 'texture': None}
            else:
                faces[d] = {'uv': c['uv'][d], 'texture': 0}
        e = {'name': c['name'], 'box_uv': False, 'rescale': False, 'locked': False, 'render_order': 'default',
             'allow_mirror_modeling': True, 'from': c['frm'], 'to': c['to'], 'autouv': 0, 'color': 0,
             'origin': c['origin'], 'faces': faces, 'type': 'cube', 'uuid': uid('cube:' + c['name'])}
        if any(c['rot']):
            e['rotation'] = c['rot']
        elements.append(e)

    def node(bn):
        b = BONES[bn]
        g = {'name': bn, 'origin': b['origin'], 'color': 0, 'uuid': uid('bone:' + bn), 'export': True,
             'mirror_uv': False, 'isOpen': False, 'locked': False, 'visibility': True, 'autouv': 0,
             'children': [uid('cube:' + c['name']) for c in b['cubes']] + [node(ch) for ch in b['children']]}
        if any(b['rot']):
            g['rotation'] = b['rot']
        return g

    anims = []
    for a in ANIMS:
        animators = {}
        for bn, chs in a.tracks.items():
            kfs = []
            for ch, pts in chs.items():
                for t, v in expand(pts):
                    kfs.append({'channel': ch, 'data_points': [to_kf(ch, v)], 'time': t, 'interpolation': 'linear'})
            animators[uid('bone:' + bn)] = {'name': bn, 'type': 'bone', 'keyframes': kfs}
        anims.append({'uuid': uid('anim:' + a.short), 'name': a.name, 'loop': a.loop, 'override': False,
                      'length': a.length, 'snapping': 20, 'selected': False, 'anim_time_update': '',
                      'blend_weight': '', 'start_delay': '', 'loop_delay': '', 'animators': animators})
    tex = {'path': '', 'name': 'dimension_rifter.png', 'folder': 'block', 'namespace': 'respectcraft', 'id': '0',
           'width': ATLAS, 'height': ATLAS, 'uv_width': ATLAS, 'uv_height': ATLAS, 'particle': False,
           'use_as_default': False, 'layers_enabled': False, 'sync_to_project': '', 'render_mode': 'default',
           'render_sides': 'auto', 'frame_time': 1, 'frame_order_type': 'loop', 'frame_order': '',
           'frame_interpolate': False, 'visible': True, 'internal': True, 'saved': True,
           'uuid': uid('tex:atlas'), 'source': png_b64(atlas)}
    return {'meta': {'format_version': '4.10', 'model_format': 'geckolib_model', 'box_uv': False},
            'name': 'dimension_rifter', 'model_identifier': 'dimension_rifter', 'visible_box': [1, 2, 1],
            'variable_placeholders': '', 'variable_placeholder_buttons': [], 'timeline_setups': [],
            'unhandled_root_fields': {}, 'resolution': {'width': ATLAS, 'height': ATLAS},
            'elements': elements, 'outliner': [node('root')], 'textures': [tex], 'animations': anims}


def main():
    build()
    build_anims()
    atlas, glowmask, stats = build_atlas()
    model = bbmodel(atlas, glowmask)
    atlas.save('out/dimension_rifter.png')
    glowmask.save('out/dimension_rifter_glowmask.png')
    with open('out/dimension_rifter.bbmodel', 'w') as f:
        json.dump(model, f, separators=(',', ':'))
    moving = [b for b in BONES if any(b in a.tracks for a in ANIMS)]
    print(f"cubes={len(CUBES)} bones={len(BONES)} animated_bones={len(moving)} anims={len(ANIMS)} atlas={stats}")


if __name__ == '__main__':
    main()
