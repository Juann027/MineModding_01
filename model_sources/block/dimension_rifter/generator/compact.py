"""Compact transfer payload for building the same project inside Blockbench Web."""
import json, gzip, base64, io
import rifter as R

EC = {'lin': 0, 'io': 1, 'in': 2, 'out': 3, 'ob': 4}
CH = ['rotation', 'position', 'scale']


def r3(v):
    return [round(float(x), 3) for x in v]


def main():
    R.build(); R.build_anims(); atlas, glow, _ = R.build_atlas()
    bidx = {b: i for i, b in enumerate(R.BONE_ORDER)}
    B = [[b, bidx[R.BONES[b]['parent']] if R.BONES[b]['parent'] else -1, r3(R.BONES[b]['origin']), r3(R.BONES[b]['rot'])]
         for b in R.BONE_ORDER]
    E = []
    for c in R.CUBES:
        faces = [c['uv'][d] if c['faces'][d] else 0 for d in R.DIRS]
        E.append([c['name'], bidx[c['bone']], r3(c['frm']), r3(c['to']), r3(c['origin']), r3(c['rot']), faces])
    A = []
    for a in R.ANIMS:
        tr = []
        for bn, chs in a.tracks.items():
            for ch, pts in chs.items():
                kp = []
                for t, v, e in pts:
                    k = R.to_kf(ch, v)
                    kp.append([round(t, 3), k['x'], k['y'], k['z'], EC[e]])
                tr.append([bidx[bn], CH.index(ch), kp])
        A.append([a.name, a.length, a.loop, tr])
    buf = io.BytesIO(); atlas.save(buf, 'PNG', optimize=True)
    payload = {'B': B, 'E': E, 'A': A, 'T': base64.b64encode(buf.getvalue()).decode()}
    s = json.dumps(payload, separators=(',', ':')).encode()
    b = base64.b64encode(gzip.compress(s, 9)).decode()
    open('/tmp/payload.b64', 'w').write(b)
    print(len(s), len(b))


if __name__ == '__main__':
    main()
