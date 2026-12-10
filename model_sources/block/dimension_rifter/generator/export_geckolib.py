"""Writes GeckoLib geo/animation JSON exactly as the Blockbench GeckoLib plugin exports them.

Verified against the plugin output captured inside Blockbench Web (canonical SHA-256 match,
see digest()). Bedrock conventions: X mirrored, rotation X/Y negated, up/down UVs flipped.
"""
import json, math, hashlib
import rifter as R


def jr(x, n=4):
    """JS-style Math.round(x*10^n)/10^n."""
    f = 10 ** n
    return math.floor(x * f + 0.5) / f


def num(x):
    x = float(x)
    if x == 0:
        return 0
    return int(x) if x.is_integer() else x


def dfs_bones():
    out = []

    def rec(b):
        out.append(b)
        for ch in R.BONES[b]['children']:
            rec(ch)
    rec('root')
    return out


def geo():
    bones = []
    for bn in dfs_bones():
        b = R.BONES[bn]
        o = {'name': bn}
        if b['parent']:
            o['parent'] = b['parent']
        o['pivot'] = [num(-b['origin'][0]), num(b['origin'][1]), num(b['origin'][2])]
        if any(b['rot']):
            o['rotation'] = [num(-b['rot'][0]), num(-b['rot'][1]), num(b['rot'][2])]
        cubes = []
        for c in b['cubes']:
            f, t = c['frm'], c['to']
            cc = {'origin': [num(-t[0]), num(f[1]), num(f[2])],
                  'size': [num(t[i] - f[i]) for i in range(3)]}
            if any(c['rot']):
                cc['pivot'] = [num(-c['origin'][0]), num(c['origin'][1]), num(c['origin'][2])]
                cc['rotation'] = [num(-c['rot'][0]), num(-c['rot'][1]), num(c['rot'][2])]
            uv = {}
            for d in R.DIRS:
                if c['faces'][d] is None:
                    continue
                u1, v1, u2, v2 = c['uv'][d]
                if d in ('up', 'down'):
                    uv[d] = {'uv': [u2, v2], 'uv_size': [u1 - u2, v1 - v2]}
                else:
                    uv[d] = {'uv': [u1, v1], 'uv_size': [u2 - u1, v2 - v1]}
            cc['uv'] = uv
            cubes.append(cc)
        if cubes:
            o['cubes'] = cubes
        bones.append(o)
    return {'format_version': '1.12.0', 'minecraft:geometry': [{
        'description': {'identifier': 'geometry.dimension_rifter', 'texture_width': R.ATLAS, 'texture_height': R.ATLAS,
                        'visible_bounds_width': 2, 'visible_bounds_height': 3, 'visible_bounds_offset': [0, 1.5, 0]},
        'bones': bones}]}


def tkey(t):
    s = repr(round(t, 4))
    return s if '.' in s else s + '.0'


def animations():
    out = {}
    for a in R.ANIMS:
        bones = {}
        for bn in dfs_bones():
            if bn not in a.tracks:
                continue
            chs = {}
            for ch in ('rotation', 'position', 'scale'):
                if ch not in a.tracks[bn]:
                    continue
                kf = {}
                for t, v in R.expand(a.tracks[bn][ch]):
                    k = R.to_kf(ch, v)
                    kf[tkey(t)] = {'vector': [num(jr(k['x'])), num(jr(k['y'])), num(jr(k['z']))]}
                chs[ch] = kf
            bones[bn] = chs
        o = {}
        if a.loop == 'loop':
            o['loop'] = True
        elif a.loop == 'hold':
            o['loop'] = 'hold_on_last_frame'
        o['animation_length'] = a.length
        o['bones'] = bones
        out[a.name] = o
    return {'format_version': '1.8.0', 'animations': out}


def canon(o):
    if isinstance(o, dict):
        return '{' + ','.join(json.dumps(k) + ':' + canon(o[k]) for k in sorted(o)) + '}'
    if isinstance(o, list):
        return '[' + ','.join(canon(x) for x in o) + ']'
    if isinstance(o, bool):
        return 'true' if o else 'false'
    if isinstance(o, (int, float)):
        v = math.floor(o * 1000 + 0.5) / 1000
        s = f'{v:.3f}'
        return '0.000' if s == '-0.000' else s
    return json.dumps(o)


def digest(o):
    return hashlib.sha256(canon(o).encode()).hexdigest()[:16]


def main():
    R.build(); R.build_anims(); R.build_atlas()
    g, an = geo(), animations()
    json.dump(g, open('out/dimension_rifter.geo.json', 'w'), indent='\t')
    json.dump(an, open('out/dimension_rifter.animation.json', 'w'), indent='\t')
    print('geo', digest(g))
    print('bones', {b['name']: digest(b) for b in g['minecraft:geometry'][0]['bones']} if False else '')
    print('anims', {k.split('.')[-1]: digest(v) for k, v in an['animations'].items()})


if __name__ == '__main__':
    main()
