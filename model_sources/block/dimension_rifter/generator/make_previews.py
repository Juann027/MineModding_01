"""Static renders + animated GIF previews (software renderer, matches Blockbench FK exactly)."""
import os
from PIL import Image, ImageDraw
import rifter as R, fk, render

os.makedirs('out/renders', exist_ok=True)
os.makedirs('out/previews', exist_ok=True)


def label(im, text):
    d = ImageDraw.Draw(im)
    d.text((12, 10), text, fill=(200, 205, 220))
    return im


def statics():
    p = fk.Pose()
    views = [('front', 'front'), ('side', 'side'), ('rear', 'rear'), ('perspective', 'persp'), ('perspective_rear', 'persp2')]
    ims = []
    for name, v in views:
        im = render.render(p, v, W=600, H=900, ppu=25)
        im.save(f'out/renders/dimension_rifter_{name}.png')
        ims.append(label(im.copy(), name))
    sheet = Image.new('RGB', (600 * len(ims), 900))
    for i, im in enumerate(ims):
        sheet.paste(im, (600 * i, 0))
    sheet.save('out/renders/dimension_rifter_sheet.png')


def gif(name, segments, fps=10, view='persp', W=380, H=540, ppu=15.5):
    frames = []
    for anim, t0, t1 in segments:
        a = next(x for x in R.ANIMS if x.short == anim) if anim else None
        n = max(1, int(round((t1 - t0) * fps)))
        for i in range(n):
            t = t0 + (t1 - t0) * i / n
            im = render.render(fk.Pose(a, t), view, W=W, H=H, ppu=ppu)
            label(im, f'{anim or "rest"}  {t:4.2f}s')
            frames.append(im.convert('P', palette=Image.ADAPTIVE, colors=128))
    frames[0].save(f'out/previews/{name}.gif', save_all=True, append_images=frames[1:], duration=int(1000 / fps), loop=0,
                   optimize=True, disposal=2)
    return len(frames)


if __name__ == '__main__':
    R.build(); R.build_anims(); R.build_atlas()
    statics()
    for a in R.ANIMS:
        hold = 0.6 if a.loop != 'loop' else 0
        segs = [(a.short, 0, a.length)]
        if hold:
            segs.append((a.short, a.length, a.length + hold))
        print(a.short, gif(a.short, segs))
    print('rift_sequence', gif('rift_sequence', [('idle', 0, 1.0), ('rift_opening', 0, 5.0), ('rift_active', 0, 6.0),
                                                 ('rift_closing', 0, 3.0), ('idle', 0, 1.0)]))
