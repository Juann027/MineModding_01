from collections import Counter
from pathlib import Path
from PIL import Image
import hashlib
import json
import math

ROOT=Path(__file__).resolve().parents[1]

def read(name):
    return json.loads((ROOT/'manifests'/f'{name}.json').read_text())

def png(path):
    im=Image.open(ROOT/path)
    im.load()
    assert im.format=='PNG' and im.mode=='RGBA',path
    return im

def crop(im,rect):
    x,y,w,h=rect
    assert x>=0 and y>=0 and w>0 and h>0
    assert x+w<=im.width and y+h<=im.height
    return im.crop((x,y,x+w,y+h))

def intersects(a,b):
    x,y,w,h=a
    i,j,u,v=b
    return x<i+u and i<x+w and y<j+v and j<y+h

assets=read('assets')['assets']
animations=read('animations')['animations']
layouts=read('layouts')['layouts']
atlas_cache={}
taken={}
counts=Counter()
for key,item in assets.items():
    im=png(item['file'])
    assert list(im.size)==item['size']
    assert im.getbbox(),key
    assert crop(im,item['source_rect']).size==im.size
    alpha_min,alpha_max=im.getchannel('A').getextrema()
    if item.get('opaque_intent'):
        assert (alpha_min,alpha_max)==(255,255),key
    else:
        assert alpha_min==0 and alpha_max>0,key
    if 'nine_slice' in item:
        l,t,r,b=item['nine_slice']
        assert l+r<im.width and t+b<im.height,key
    if 'item_anchor' in item:
        x,y=item['item_anchor']
        assert x+16<=im.width and y+16<=im.height,key
    if 'atlas' in item:
        a=item['atlas']
        file=a['file']
        if file not in atlas_cache:
            atlas_cache[file]=png(file)
            taken[file]=[]
        atlas=atlas_cache[file]
        assert list(atlas.size)==a['texture_size']
        assert crop(atlas,a['rect']).tobytes()==im.tobytes(),key
        assert not any(intersects(a['rect'],rect) for rect in taken[file]),key
        taken[file].append(a['rect'])
    counts[key.split('/')[0]]+=1

for name,a in animations.items():
    im=png(assets[a['asset']]['file'])
    w,h=a['frame_size']
    assert a['total_ms']==a['frame_ms']*a['frame_count']
    assert im.size==(w*a['columns'],h*a['rows'])
    assert len(a['source_rects'])==len(a['sequence'])==a['frame_count']
    seen=set()
    for i,(rect,file) in enumerate(zip(a['source_rects'],a['sequence'])):
        assert rect==[i%a['columns']*w,i//a['columns']*h,w,h]
        frame=crop(im,rect)
        assert frame.getbbox() and frame.getchannel('A').getextrema()[0]==0
        assert frame.tobytes()==png(file).tobytes()
        seen.add(hashlib.sha256(frame.tobytes()).digest())
    assert len(seen)==a['frame_count'],name
    counts['frames_in_sequences']+=len(seen)

for name,variants in layouts.items():
    for mode in ['standard','compact']:
        layout=variants[mode]
        w,h=layout['size']
        mockup='mockups/'+name+('_compact' if mode=='compact' else '')+'.png'
        shell=png(mockup)
        assert shell.size==(w,h)
        for key,element in layout['elements'].items():
            crop(shell,element['rect'])
            if 'asset' in element:
                asset=assets[element['asset']]
                if 'nine_slice' in asset:
                    l,t,r,b=asset['nine_slice']
                    ew,eh=element['rect'][2:]
                    assert ew>l+r and eh>t+b,(name,mode,key)
            if 'animation' in element:
                assert element['animation'] in animations
            if element.get('role','').startswith('viewport') or key=='fx':
                vx,vy,vw,vh=layout['preview_clip']
                x,y,ew,eh=element['rect']
                assert x>=vx and y>=vy and x+ew<=vx+vw and y+eh<=vy+vh,(name,mode,key)
            if key.startswith(('card_','scroll_thumb')) and 'scroll_clip' in layout and not key.startswith('scroll_thumb'):
                vx,vy,vw,vh=layout['scroll_clip']
                x,y,ew,eh=element['rect']
                # Font backing rectangles may extend below a row, but the text baseline fits.
                assert x>=vx and y>=vy and x+ew<=vx+vw and y+(9 if element.get('kind')=='dynamic_text' else eh)<=vy+vh
        counts['layouts']+=1

print('Inventory:',dict(sorted(counts.items())))
print('Atlas pages:',{file:im.size for file,im in atlas_cache.items()})
print('Resolution checks (framebuffer, effective integer scale, logical viewport, layout)')
for width,height,scales in [(854,480,[1,2]),(1024,768,[2,3]),(1280,720,[2,3,4]),(1366,768,[2,3]),
                            (1920,1080,[2,3,4,5]),(2560,1440,[3,4,6]),(3840,2160,[4,6,9])]:
    for requested in scales:
        scale=min(requested,width//320,height//240)
        w,h=math.ceil(width/scale),math.ceil(height/scale)
        mode='standard' if w>=384 else 'compact'
        layout=layouts['navigation'][mode]['size']
        assert w>=layout[0] and h>=layout[1]
        print(f'{width}×{height} | {scale} | {w}×{h} | {mode}')
print('All checks passed.')
