from pathlib import Path
from PIL import Image, ImageDraw, ImageFont
import json, math, random

ROOT = Path(__file__).resolve().parents[1]
CYAN = '#8cece5'
GOLD = '#e2bd80'
VIOLET = '#c4a1f2'
RED = '#ff85a9'
PALE = '#f4e6cf'
MUTED = '#aabbcc'
ASSETS, ANIMS, LAYOUTS = {}, {}, {}
TAU = math.tau

def blank(w, h):
    image = Image.new('RGBA', (w,h))
    return image, ImageDraw.Draw(image)

def rgb(color):
    return tuple(bytes.fromhex(color.lstrip('#')))

def mix(a,b,t):
    return tuple(round(x+(y-x)*max(0,min(1,t))) for x,y in zip(rgb(a),rgb(b)))

def save(im, path):
    out = ROOT / path
    out.parent.mkdir(parents=True,exist_ok=True)
    im.save(out,optimize=True)

def asset(key, im, **metadata):
    path = 'assets/'+key+'.png'
    save(im,path)
    ASSETS[key] = dict(file=path,size=list(im.size),source_rect=[0,0,*im.size], **metadata)

def load(key):
    return Image.open(ROOT/ASSETS[key]['file']).convert('RGBA')

def diamond(d,x,y,r,color,fill=None):
    d.polygon([(x,y-r),(x+r,y),(x,y+r),(x-r,y)],outline=color,fill=fill)

def bevel(w,h,accent='#8c674b',fill='#151728',rim=5,ornate=False):
    img,d=blank(w,h)
    for s,c in enumerate(['#080910','#463149',accent,'#392838','#0a0e19',fill]):
        b=max(0,rim-s)
        r=w-1-s
        q=h-1-s
        if r<s or q<s:
            break
        d.polygon([(s+b,s),(r-b,s),(r,s+b),(r,q-b),(r-b,q),(s+b,q),(s,q-b),(s,s+b)],fill=c)
    if ornate:
        for x,y in [(7,7),(w-8,7),(7,h-8),(w-8,h-8)]:
            diamond(d,x,y,3,accent,'#211b2a')
            d.point((x,y),GOLD)
        d.line((12,4,w-13,4),fill='#57394c')
        d.line((12,h-5,w-13,h-5),fill='#362939')
    return img

for key,w,h,a,f,m in [
    ('frames/window',36,36,'#9a6a4d','#111321',12),
    ('frames/header',32,26,'#9e7354','#211b30',11),
    ('frames/footer',32,20,'#644b50','#191929',8),
    ('frames/modal',36,36,'#bc8d61','#201830',12),
    ('frames/arcane_border',30,30,'#815e88','#171326',11),
    ('panels/inner',26,26,'#604854','#151927',11),
    ('panels/tooltip',28,24,'#9e7389','#251e32',11),
    ('panels/tab_container',28,24,'#604b52','#10131e',8),
    ('panels/viewport_bezel',36,36,'#88614e','#090e1d',11),
]:
    asset(key,bevel(w,h,a,f,6,key not in {'frames/footer','panels/tab_container'}),nine_slice=[m]*4)

im,d=blank(22,22)
d.line([(1,20),(1,9),(9,1),(20,1)],fill='#53405a',width=3)
d.line([(3,18),(3,10),(10,3),(18,3)],fill=GOLD)
d.line([(5,17),(5,12),(12,5),(17,5)],fill='#80566d')
diamond(d,9,9,4,'#a4776b','#282039')
d.point((9,9),CYAN)
asset('frames/corner',im)
im,d=blank(32,5)
d.line((0,2,31,2),fill='#664b52')
d.line((1,3,30,3),fill='#10101b')
diamond(d,15,2,2,GOLD,'#5e4a6d')
asset('frames/separator',im)

states = ['normal','hovered','pressed','selected','disabled']
families = [
    ('buttons/primary',62,20,'#b3946b'),('buttons/secondary',54,20,'#8d768d'),
    ('buttons/travel',68,22,'#8cece5'),('buttons/discovery',64,22,'#c4a1f2'),
    ('buttons/confirmation',56,20,'#e2bd80'),('buttons/return',46,20,'#8baac6'),
    ('tabs/navigation',54,19,'#adc9df'),('buttons/toggle',32,18,'#99c9d0'),
    ('inputs/text',58,19,'#8ba6bf'),('inputs/search',58,19,'#8ba6bf'),
    ('inputs/dropdown',54,19,'#b3946b'),('inputs/checkbox',14,14,'#8cece5'),
    ('scrollbars/thumb',9,18,'#b3946b'),('indicators/slider_handle',13,15,'#c4a1f2'),
    ('panels/card',48,26,'#c6a27b')
]
for key,w,h,tint in families:
    for state in states:
        a,f = {
            'normal':(mix(tint,'#615063',.44),'#202439'),
            'hovered':(tint,'#313951'),
            'pressed':(mix(tint,'#100c19',.36),'#14162a'),
            'selected':(tint,'#263d4d'),
            'disabled':('#555060','#1b1c29'),
        }[state]
        im=bevel(w,h,a,f,4)
        d=ImageDraw.Draw(im)
        if w>=28 and key!='panels/card':
            d.line((7,4,w-8,4),fill=mix('#262037',tint,.31) if state!='disabled' else '#37313f')
            for x in [4,w-5]:
                d.point((x,h//2),a)
        if state=='selected':
            if key=='inputs/checkbox':
                d.line([(4,7),(6,9),(9,5)],fill=CYAN)
            elif key=='panels/card':
                d.line((4,7,4,h-8),fill=CYAN)
            else:
                d.line((6,h-4,w-7,h-4),fill=a)
        if key=='inputs/dropdown':
            d.line([(w-12,8),(w-9,11),(w-6,8)],fill=a)
        margins=[6,5,14,5] if key=='inputs/dropdown' else [6,5,6,5]
        asset(key+'_'+state,im,**({'nine_slice':margins} if w>=28 else {}))

for key,w,h,a in [('scrollbars/track',9,20,'#6d505c'),('indicators/slider_track',32,9,'#7d5c74'),
                  ('indicators/progress_track',36,10,'#624a57')]:
    asset(key,bevel(w,h,a,'#121524',2),nine_slice=[3]*4)
for name,c in [('stability',CYAN),('danger',RED),('scan',VIOLET),('authorization',GOLD)]:
    im,d=blank(4,4)
    d.rectangle((0,0,3,3),fill=mix(c,'#261c3a',.4))
    d.line((0,0,2,0),fill=c)
    asset('indicators/fill_'+name,im,tile=True,opaque_intent='progress_fill_tile')
for name,c in [('rare',CYAN),('epic',VIOLET),('secret',GOLD),('granted',CYAN),('denied',RED)]:
    im,d=blank(16,16)
    diamond(d,7,7,6,c,'#221c34')
    if name=='granted':
        d.line([(4,7),(6,9),(10,5)],fill=c,width=2)
    elif name=='denied':
        d.line((5,5,9,9),fill=c,width=2)
        d.line((5,9,9,5),fill=c,width=2)
    else:
        diamond(d,7,7,3,c,c)
    asset('indicators/'+name,im)

for name,s,c in [('standard',22,'#7b6975'),('dimensional_key',32,GOLD),('catalyst',26,VIOLET),
                 ('locked',26,'#8e6685'),('active',26,CYAN),('rare_artifact',34,'#e5b09c')]:
    im=bevel(s,s,c,'#111622',6)
    d=ImageDraw.Draw(im)
    if name in ['dimensional_key','rare_artifact','catalyst']:
        for x,y in [(s//2,4),(s//2,s-5),(4,s//2),(s-5,s//2)]:
            diamond(d,x,y,2,c,'#382d43')
    asset('slots/'+name,im,item_anchor=[(s-16)//2]*2)
for name,c in [('valid',CYAN),('invalid',RED)]:
    im,d=blank(22,22)
    for x,y,dx,dy in [(1,1,1,1),(20,1,-1,1),(1,20,1,-1),(20,20,-1,-1)]:
        d.line([(x+dx*6,y),(x,y),(x,y+dy*6)],fill=c)
    asset('slots/highlight_'+name,im)
for name in ['standard','dimensional_key','catalyst','locked','rare_artifact']:
    im,d=blank(16,16)
    color='#685870'
    if name=='dimensional_key':
        d.ellipse((2,4,8,10),outline=color)
        d.line([(8,7),(13,7),(13,10),(11,10)],fill=color)
    elif name=='locked':
        d.arc((5,2,10,9),180,360,fill=color)
        d.rectangle((4,6,11,12),outline=color)
    else:
        diamond(d,7,7,5,color)
        if name!='standard':
            diamond(d,7,7,2,color)
    asset('slots/empty_'+name,im)

# Glyph grammar is authored on a 13-pixel grid and shares a one-pixel shadow.
GLYPHS = {
'temperature': ['6,1 8,1 8,8 10,10 9,12 5,12 4,10 6,8 6,1','7,5 7,10','10,3 12,3','10,6 11,6'],
'gravity':['2,10 11,10','3,12 10,12','7,1 7,8','4,5 7,8 10,5'],
'atmosphere':['1,9 12,9','2,6 4,4 9,4 11,6','4,2 9,2','4,12 9,12'],
'radiation':['7,6 7,7','5,5 3,2 1,5 4,6','9,5 11,2 13,5 10,6','6,9 4,12 10,12 8,9'],
'weather':['2,7 1,5 3,3 5,3 6,1 9,1 11,4 13,4 13,7 2,7','6,8 5,10 8,10 6,13'],
'water':['7,1 3,7 3,10 5,12 9,12 11,10 11,7 7,1','5,8 5,10 7,11'],
'lava':['2,12 2,8 5,5 6,7 8,1 12,8 12,12 2,12','5,11 7,8 9,11'],
'vegetation':['3,12 6,9 9,6','6,9 3,8 2,4 6,5 7,8','6,9 8,3 12,1 12,6 9,9 6,9'],
'hostile_creatures':['2,4 4,2 10,2 12,4 12,9 10,9 10,12 4,12 4,9 2,9 2,4','4,6 5,7','10,6 9,7','6,10 8,10'],
'boss_presence':['1,3 4,6 7,1 10,6 13,3 11,10 3,10 1,3','3,12 11,12','7,5 7,7'],
'rare_resources':['7,1 12,5 10,11 7,13 4,11 2,5 7,1','2,5 12,5','7,1 5,5 7,13 9,5 7,1'],
'structures':['1,12 13,12','2,4 7,1 12,4 2,4','3,6 3,10','7,6 7,10','11,6 11,10'],
'dimensional_stability':['1,7 4,7 6,3 8,10 10,7 13,7','2,12 12,12'],
'dimensional_corruption':['7,1 4,5 7,6 3,10 5,12','10,3 8,7 11,8 9,13','1,6 2,7','11,1 12,2'],
'unknown_properties':['4,4 4,2 9,2 10,3 10,5 7,7 7,9','7,12 7,12'],
'safe_destination':['2,3 7,1 12,3 11,9 7,13 3,9 2,3','4,7 6,9 10,5'],
'dangerous_destination':['7,1 13,12 1,12 7,1','7,5 7,8','7,10 7,10'],
'extreme_danger':['4,1 10,1 13,4 13,10 10,13 4,13 1,10 1,4 4,1','4,4 10,10','4,10 10,4'],
'discovered':['1,7 4,4 10,4 13,7 10,10 4,10 1,7','7,5 9,7 7,9 5,7 7,5'],
'undiscovered':['1,7 3,5','5,4 9,4','11,5 13,7','13,7 11,9','9,10 5,10','3,9 1,7','7,7 7,7'],
'unlocked':['4,6 4,3 6,1 9,1 11,3','3,6 11,6 11,12 3,12 3,6','7,8 7,10'],
'locked':['4,6 4,3 6,1 8,1 10,3 10,6','3,6 11,6 11,12 3,12 3,6','7,8 7,10'],
'visited':['2,7 5,10 12,3','2,12 12,12'],
'favorite':['7,1 9,5 13,5 10,8 11,12 7,10 3,12 4,8 1,5 5,5 7,1'],
'secret':['7,1 13,7 7,13 1,7 7,1','7,4 10,7 7,10 4,7 7,4','7,7 7,7'],
'procedural_destination':['2,4 7,1 12,4 12,10 7,13 2,10 2,4 7,7 12,4','7,7 7,13'],
'authored_destination':['2,12 5,6 11,1 13,3 8,9 2,12','5,6 8,9','5,12 12,12'],
'temporary_destination':['3,1 11,1','3,13 11,13','4,2 4,4 10,10 10,12','10,2 10,4 4,10 4,12'],
'return_destination':['6,2 2,6 6,10','2,6 10,6 12,8 12,11'],
'dimensional_key':['1,5 4,2 7,5 4,8 1,5','6,7 12,13','8,9 10,7','10,11 12,9'],
'destination_code':['4,3 1,7 4,11','10,3 13,7 10,11','8,3 6,11'],
'scan':['1,5 1,1 5,1','9,1 13,1 13,5','13,9 13,13 9,13','5,13 1,13 1,9','7,3 7,11','3,7 11,7'],
'travel':['2,11 12,2 9,12 7,8 2,11','7,8 12,2'],
'teleportation':['1,7 4,7 4,3 10,3 10,11 4,11 4,9','7,7 13,7','11,5 13,7 11,9'],
'connection_lost':['2,7 5,4 9,4 12,7','4,9 7,7 10,9','7,11 7,12','2,2 12,12'],
'paste':['5,3 3,3 3,12 11,12 11,3 9,3','5,2 9,2 9,5 5,5 5,2','5,8 9,8','5,10 8,10'],
'search':['2,2 7,2 9,4 9,7 7,9 4,9 2,7 2,2','8,8 12,12'],
'filter':['1,2 13,2 9,7 9,11 5,13 5,7 1,2'],
'journal':['2,2 7,4 12,2 12,11 7,13 2,11 2,2','7,4 7,13'],
'navigation':['7,1 13,7 7,13 1,7 7,1','7,3 9,9 5,9 7,3'],
'close':['3,3 11,11','3,11 11,3'],
}
for name, strokes in GLYPHS.items():
    color=RED if name in ['extreme_danger','dangerous_destination','connection_lost','dimensional_corruption','lava'] else GOLD if name in ['favorite','secret','dimensional_key','boss_presence','authored_destination'] else CYAN
    im,d=blank(16,16)
    for offset,shade in [(2,'#30283d'),(1,color)]:
        for stroke in strokes:
            points=[tuple(int(v)+offset for v in item.split(',')) for item in stroke.split()]
            if points[0]==points[-1] and len(points)==2:
                d.point(points[0],shade)
            else:
                d.line(points,fill=shade)
    asset('icons/'+name+'_16',im)
    if name in ['scan','navigation','secret','dimensional_key','rare_resources','boss_presence','teleportation']:
        large=im.resize((32,32),Image.Resampling.NEAREST)
        ld=ImageDraw.Draw(large)
        for x,y in [(1,6),(6,1),(25,1),(30,6),(30,25),(25,30),(6,30),(1,25)]:
            ld.point((x,y),'#80667b')
        asset('icons/'+name+'_32',large)

def curve(d,cx,cy,rx,ry,angle,start,end,c,width=1):
    points=[]
    for i in range(121):
        a=start+(end-start)*i/120
        x,y=rx*math.cos(a),ry*math.sin(a)
        points.append((round(cx+x*math.cos(angle)-y*math.sin(angle)),round(cy+x*math.sin(angle)+y*math.cos(angle))))
    d.line(points,fill=c,width=width)

def noise(x,y,s):
    return (math.sin(.17*x+.12*y+s)+.57*math.sin(.35*x-.21*y+s*2)+
            .34*math.sin(.65*x+.51*y+s*3)+.17*math.sin(1.51*x-.67*y+s))/2.08

TERRAIN = {
    'temperate': (['#272a40','#755362','#61875f','#a7cd82'],
        [(8,56),(17,50),(21,41),(29,43),(39,27),(46,34),(52,31),(64,45),(76,44),(88,52),(80,64),(58,70),(30,65)],78),
    'frozen': (['#243254','#516e9e','#8bc0d7','#e8fbff'],
        [(10,57),(20,47),(28,48),(37,27),(43,41),(54,20),(63,43),(69,37),(79,51),(87,57),(73,66),(44,72),(24,65)],83),
    'volcanic': (['#29182b','#73434b','#71485a','#d78872'],
        [(9,62),(20,50),(32,46),(39,27),(51,27),(59,33),(66,48),(81,53),(88,63),(67,73),(33,71),(17,68)],82),
    'oceanic': (['#102440','#2c4e71','#276f9e','#85dfe0'],
        [(7,49),(23,42),(39,46),(55,40),(69,46),(86,46),(90,53),(80,59),(66,61),(52,68),(28,62),(12,60)],82),
    'desert': (['#3b2946','#8b5356','#c68861','#f4c58c'],
        [(8,59),(21,52),(28,37),(44,33),(51,45),(59,45),(64,28),(77,26),(81,44),(88,53),(79,62),(49,70),(20,65)],81),
    'forest': (['#142a37','#4e555c','#45745b','#91c687'],
        [(8,56),(21,48),(29,48),(39,40),(55,38),(64,44),(81,43),(89,54),(79,62),(58,71),(34,68),(18,64)],80),
    'corrupted': (['#281b39','#5c3e73','#82588f','#ce82bb'],
        [(8,57),(24,45),(22,37),(36,41),(44,26),(52,38),(65,33),(62,47),(80,41),(89,54),(80,64),(65,61),(61,72),(40,64),(31,70),(18,63)],82),
    'shadow': (['#14162c','#373552','#4b496a','#9392bd'],
        [(11,61),(24,47),(23,33),(33,32),(35,45),(47,39),(54,45),(57,26),(69,22),(74,46),(84,51),(88,58),(70,66),(50,69),(36,63),(19,69)],83),
    'blood': (['#301833','#783151','#9b3e5c','#eb8094'],
        [(9,53),(16,44),(27,39),(29,28),(39,34),(40,42),(57,42),(65,35),(65,27),(75,33),(80,47),(89,54),(80,64),(53,70),(25,66)],82),
    'storm': (['#212640','#514c77','#66769a','#a9b9d1'],
        [(9,57),(20,48),(36,46),(42,49),(55,44),(64,47),(81,44),(88,53),(78,62),(65,61),(56,71),(38,64),(22,65)],81),
}

def terrain(name,palette,top,base,index):
    im,d=blank(96,96)
    dark,rock,surface,edge=palette
    rng=random.Random(521+index)
    front=top[-5:]
    x0,y0=top[0]
    x1,y1=front[0]
    base_edge=[(x1-7,base-10),(65,base-7),(53,base),(37,base-5),(23,base-7),(x0+5,y0+12)]
    d.polygon(top+base_edge,fill=dark,outline=rock)
    for shift in [5,9,13]:
        ridge=[(max(x0+5,min(x1-7,x)),min(base-abs(x-51)//5,y+shift)) for x,y in front]
        d.line(ridge,fill=rock if shift==5 else mix(dark,rock,.5),width=1)
    d.polygon(top,fill=surface,outline=edge)
    mask=im.copy()
    for _ in range(310):
        x,y=rng.randrange(10,89),rng.randrange(20,72)
        if mask.getpixel((x,y))[:3]==rgb(surface):
            c=mix(surface,edge,rng.choice([.18,.30,.48])) if rng.randrange(3) else mix(surface,dark,.32)
            d.line((x,y,min(x+1,88),y),fill=c)
    if name=='temperate':
        d.polygon([(38,44),(44,40),(53,43),(55,47),(50,50),(55,55),(68,59),(59,62),(48,57),(45,51)],fill='#579eaa',outline='#9addca')
        for x,y in [(20,49),(28,53),(66,43),(73,50),(37,55)]:
            d.polygon([(x,y-5),(x-3,y+1),(x+3,y+1)],fill='#32554e',outline='#a8cd85')
        d.line([(67,59),(66,68),(64,74)],fill='#8ae2d0')
    elif name=='frozen':
        for points in [[(54,21),(51,37),(44,46),(55,49),(46,60)],[(37,28),(34,43),(27,50)],[(69,38),(66,50),(73,56)]]:
            d.line(points,fill='#f0ffff',width=2)
        for x,y in [(27,60),(42,68),(59,69),(73,62)]:
            d.polygon([(x,y),(x+4,y),(x+1,y+8)],fill='#a4def0')
    elif name=='volcanic':
        d.ellipse((39,26,54,33),fill='#342238',outline='#faac74')
        d.line([(49,32),(43,42),(50,47),(41,53),(44,58),(29,65),(29,72)],fill='#ef664e',width=5)
        d.line([(49,32),(43,42),(50,47),(41,53),(44,58),(29,65),(29,72)],fill='#ffca80',width=2)
        for x,y in [(38,19),(45,15),(49,20),(51,10),(57,17)]:
            d.point((x,y),'#ff9a72')
    elif name=='oceanic':
        for x,y,w in [(16,51,14),(35,52,19),(55,47,19),(61,54,14),(39,59,13)]:
            d.line([(x,y),(x+3,y-1),(x+7,y),(x+w,y-1)],fill='#b5f3ec')
        for x,y in [(18,59),(66,61),(80,58)]:
            d.line([(x,y),(x,y+10),(x-3,y+15)],fill='#55b7c5',width=2)
        d.polygon([(33,49),(38,45),(46,47),(48,50),(42,52)],fill='#9da780',outline=edge)
    elif name=='desert':
        d.polygon([(27,38),(44,34),(45,41),(33,44),(29,52),(23,51)],fill='#a45d50')
        d.polygon([(64,29),(76,27),(78,34),(70,37),(68,48),(60,49)],fill='#a45d50')
        for x,y in [(28,46),(65,39),(38,57),(67,55)]:
            d.line([(x-4,y+2),(x,y),(x+8,y-2)],fill='#f3c187')
    elif name=='forest':
        for x,y,k in [(40,43,8),(59,47,7),(77,49,9),(22,53,7),(34,57,9),(50,59,10),(65,61,8)]:
            d.line((x,y-3,x,y+3),fill='#cfaa7d',width=2)
            d.polygon([(x,y-k-5),(x-3,y-k+1),(x-2,y-k+1),(x-6,y-1),(x+6,y-1),(x+2,y-k+1),(x+3,y-k+1)],fill='#234f4d',outline='#80b582')
    elif name=='corrupted':
        d.line([(44,28),(37,42),(49,49),(42,54),(55,59),(49,65),(53,80)],fill='#461b53',width=6)
        d.line([(44,28),(37,42),(49,49),(42,54),(55,59),(49,65),(53,80)],fill='#f191d6',width=2)
        for x,y in [(29,50),(61,43),(73,51)]:
            d.polygon([(x+2,y-12),(x-4,y-2),(x,y+3),(x+5,y-2)],fill='#834c9b',outline='#b1f1cf')
    elif name=='shadow':
        for x,y in [(32,34),(66,26)]:
            d.line((x,y,x-1,y+19),fill='#26243f',width=4)
            d.point((x-1,y+7),'#e2bdf5')
        for x,y in [(21,60),(39,55),(54,61),(69,54)]:
            d.line((x,y,x+11,y-2),fill='#a59ebf')
    elif name=='blood':
        d.ellipse((29,44,69,62),fill='#681d46',outline='#ec839c')
        d.arc((35,47,61,59),4,340,fill='#a64269')
        d.arc((43,49,57,56),34,339,fill='#ffd0ad')
        for x,y in [(34,34),(72,36)]:
            d.polygon([(x,y-6),(x-3,y+8),(x+4,y+9)],fill='#6c314e',outline=edge)
    else:
        for x,y,w in [(26,28,22),(44,23,30),(62,31,21)]:
            d.polygon([(x-w//2,y),(x-7,y-6),(x+4,y-7),(x+w//2,y-2),(x+w//2,y+3),(x-5,y+5)],fill='#544568',outline='#9b98bb')
        d.line([(52,31),(44,42),(53,42),(43,54),(51,53),(47,59)],fill='#f4e3b6',width=2)
        d.line([(68,33),(62,39),(69,39),(64,44)],fill='#aaa0eb')
    return im

for i,(name,(palette,top,base)) in enumerate(TERRAIN.items()):
    asset('destinations/'+name,terrain(name,palette,top,base,i),anchor=[48,48])

def shard(d,x,y,w,h,dark,mid,light,tilt=0):
    peak=(x+tilt,y-h)
    d.polygon([peak,(x-w,y-h//3),(x-w//2,y),(x+w//2,y),(x+w,y-h//3)],fill=mid,outline=dark)
    d.polygon([peak,(x,y-h//3),(x-w//2,y),(x-w,y-h//3)],fill=light)
    d.line([peak,(x,y-h//3),(x+w//2,y)],fill=dark)

def island(d,x,y,w,h,palette,ruins=False):
    dark,stone,top,edge=palette
    d.polygon([(x-w,y),(x-w//2,y-6),(x+w//3,y-8),(x+w,y-2),(x+w//2,y+6),(x+2,y+h),(x-w//3,y+h//2)],fill=dark,outline=stone)
    d.polygon([(x-w,y),(x-w//2,y-6),(x+w//3,y-8),(x+w,y-2),(x+w//3,y+4),(x-w//3,y+5)],fill=top)
    d.line([(x-w,y),(x-w//3,y+5),(x+w//3,y+4),(x+w,y-2)],fill=edge)
    for k in range(-w//2,w//2,5):
        d.line([(x+k,y+6),(x+k//2,y+max(7,h-abs(k)))],fill=stone)
    if ruins:
        for k,t in [(-w//3,13),(-1,20),(w//4,10)]:
            d.rectangle((x+k-2,y-t,x+k+2,y-3),fill=stone,outline=edge)
            d.line((x+k,y-t+1,x+k,y-2),fill=dark)
        d.line((x-w//3,y-13,x,y-19),fill=edge,width=2)

SPECIAL = ['crystalline','void','astral','floating_island','nether_like','end_like','ancient_ruined','unknown','secret','unstable_rift']
for i,name in enumerate(SPECIAL):
    im,d=blank(96,96)
    rng=random.Random(371+i)
    if name=='crystalline':
        island(d,48,62,32,17,('#1c193e','#474477','#444980','#9c8dcc'))
        for x,y,w,h,t in [(28,63,8,30,-9),(45,66,9,48,-4),(63,62,8,38,12),(52,69,9,28,3),(71,63,6,20,7),(36,70,6,20,-8)]:
            shard(d,x,y,w,h,'#45336c','#7976d3','#9ff5e9',t)
    elif name=='void':
        for r in range(37,11,-3):
            curve(d,47,47,r,r*.57,-.35,0,TAU,mix('#2a1a4a','#d3a3ff',(37-r)/26))
        d.ellipse((25,26,69,68),fill='#090918',outline='#5a468c')
        curve(d,47,47,41,13,-.35,0,math.pi,'#efb7f5',2)
        curve(d,47,47,45,16,-.35,.13,math.pi-.2,'#7160a3')
    elif name=='astral':
        pts=[(13,51),(31,37),(42,47),(53,24),(69,33),(83,24),(78,56),(60,67),(68,79),(30,70)]
        d.line(pts+[pts[0],pts[2],pts[7],pts[4],pts[2]],fill='#6e68ad')
        curve(d,48,48,43,20,-.53,0,TAU,'#384679')
        for j,(x,y) in enumerate(pts):
            diamond(d,x,y,5 if j in [2,4,7] else 2,VIOLET,'#536eb0')
            d.point((x,y),'#eeffff')
    elif name=='floating_island':
        colors=('#29233c','#69516a','#598f70','#a3ddb3')
        for x,y,w,h in [(27,29,15,15),(69,38,14,13),(47,52,27,26),(24,68,10,11),(69,67,12,18)]:
            island(d,x,y,w,h,colors)
        d.line([(37,55),(35,60),(35,71),(32,76),(32,81)],fill=CYAN,width=2)
    elif name=='nether_like':
        pts=[(13,59),(25,44),(33,47),(29,29),(43,43),(49,23),(58,40),(65,35),(72,52),(84,61),(70,72),(46,79),(23,70)]
        d.polygon(pts,fill='#51243d',outline='#ac484e')
        for x,y,h in [(27,63,22),(38,64,34),(49,68,44),(62,64,31),(73,65,20)]:
            d.polygon([(x-5,y),(x-4,y-h),(x+1,y-h-4),(x+5,y-h+1),(x+5,y+2)],fill='#3c273e',outline='#9f5750')
        d.line([(16,62),(29,65),(44,58),(56,66),(73,59),(81,63)],fill='#ff9660',width=2)
    elif name=='end_like':
        colors=('#29203b','#625273','#c5bb88','#f6dfac')
        for x,y,w,h in [(22,55,12,14),(49,55,22,20),(75,49,11,13)]:
            island(d,x,y,w,h,colors)
        for x,y in [(38,51),(51,53),(61,52)]:
            d.rectangle((x-2,y-18,x+2,y-1),fill='#242035',outline='#554470')
            diamond(d,x,y-21,3,'#de99ef','#ac67b7')
    elif name=='ancient_ruined':
        island(d,48,55,34,24,('#322640','#815c63','#846e72','#d9af85'),True)
        curve(d,48,46,33,30,0,3.25,6.05,'#9d7377',2)
        for x,y in [(71,40),(76,46),(20,41),(27,29)]:
            diamond(d,x,y,2,GOLD,'#694d65')
    elif name=='unknown':
        for r in [18,26,34]:
            curve(d,48,48,r,r,0,.2,2.2,'#38576e')
            curve(d,48,48,r,r,0,3.35,5.36,'#567e93')
        d.polygon([(26,58),(28,41),(41,28),(57,31),(69,44),(66,59),(54,68),(37,66)],fill='#151e37',outline='#586984')
        d.line([(41,42),(45,38),(52,38),(56,42),(56,46),(48,51),(48,55)],fill=CYAN,width=2)
        diamond(d,48,61,2,CYAN)
    elif name=='secret':
        for r in [23,32,40]:
            diamond(d,47,47,r,'#604969')
        d.polygon([(47,20),(66,43),(59,65),(47,75),(35,64),(28,43)],fill='#251b37',outline=GOLD)
        diamond(d,47,45,11,'#b48184','#412842')
        d.arc((42,37,52,49),180,360,fill=GOLD,width=2)
        d.rectangle((41,44,53,53),outline=GOLD)
    else:
        path=[(70,11),(51,28),(58,35),(39,43),(45,52),(29,66),(39,68),(24,84)]
        d.line(path,fill='#462348',width=12)
        d.line(path,fill='#8a3f83',width=7)
        d.line(path,fill='#e88bd5',width=3)
        d.line(path,fill='#fff1ec')
        d.line([(58,35),(70,38),(76,51)],fill='#a95692',width=2)
        d.line([(29,66),(20,65),(16,72)],fill='#a95692')
    for k in range(11):
        x,y=rng.randint(11,84),rng.randint(13,82)
        if im.getpixel((x,y))[3]==0:
            d.point((x,y),'#665480')
    asset('destinations/'+name,im,anchor=[48,48])

for name in ['rings','moons','stars','asteroids','orbit','fractures','markers','constellations','grid']:
    im,d=blank(128,96)
    rng=random.Random(20)
    if name in ['rings','orbit']:
        for r in ([43,46,49] if name=='rings' else [33,46,57]):
            curve(d,64,48,r,r*.27,-.28,0,TAU,('#ad91b5' if name=='rings' else (76,115,144,120)))
    elif name=='moons':
        for x,y,r in [(28,27,8),(94,62,12)]:
            d.ellipse((x-r,y-r,x+r,y+r),fill='#34415b',outline='#7588ae')
            d.arc((x-r,y-r,x+r,y+r),178,289,fill='#c1c5d5')
            d.ellipse((x-2,y-3,x+3,y+2),fill='#222f48',outline='#5c6a87')
    elif name in ['stars','asteroids']:
        for _ in range(96 if name=='stars' else 24):
            x,y=rng.randrange(2,126),rng.randrange(2,94)
            if name=='stars':
                d.point((x,y),rng.choice(['#4b507b','#637999','#a6a4c8']))
                if rng.random()<.09:
                    diamond(d,x,y,2,'#9cc4d0')
            else:
                r=rng.randrange(1,4)
                d.polygon([(x-r,y),(x-1,y-r),(x+r,y-1),(x+r,y+1),(x,y+r)],fill='#463951',outline='#806685')
    elif name=='grid':
        for x in range(0,128,8):
            d.line((x,0,x,95),fill=(75,107,144,43))
        for y in range(0,96,8):
            d.line((0,y,127,y),fill=(75,107,144,43))
    elif name=='fractures':
        for x,y in [(28,22),(102,34),(36,73),(94,79)]:
            d.line([(x-8,y-8),(x,y),(x-4,y+2),(x+9,y+9)],fill='#b56eaa')
    else:
        pts=[(20,21),(43,32),(60,20),(84,30),(106,15),(98,67),(73,80),(33,67)]
        if name=='constellations':
            d.line(pts,fill=(104,153,172,140))
        for x,y in pts:
            diamond(d,x,y,2,'#89c3cb')
    asset('celestial/'+name,im,anchor=[64,48])
    if name in ['rings','orbit']:
        for part,box in [('back',(0,0,128,48)),('front',(0,48,128,96))]:
            layer=Image.new('RGBA',im.size)
            layer.paste(im.crop(box),box[:2])
            asset('celestial/'+name+'_'+part,layer,anchor=[64,48])

for name in ['observatory','violet_nebula','cold_nebula']:
    im,d=blank(176,120)
    rng=random.Random(815)
    tint={'observatory':'#403457','violet_nebula':'#543465','cold_nebula':'#244e65'}[name]
    for y in range(120):
        for x in range(176):
            n=noise(x//2,y//2,20)
            glow=max(0,1-abs(y-45+17*math.sin(x*.034))/45)
            level=round(max(0,glow*(.29+n*.35))*12)/12
            im.putpixel((x,y),(*mix('#090d1c',tint,level),255))
    for i in range(115):
        x,y=rng.randrange(4,172),rng.randrange(4,116)
        d.point((x,y),rng.choice(['#302d4b','#4d4d6b','#647587','#8880a0']))
        if i%23==0:
            diamond(d,x,y,2,'#71818f')
            d.point((x,y),'#c2c7cb')
    asset('backgrounds/'+name,im,opaque_intent='viewport_base')
    layer,ld=blank(176,120)
    for y in range(120):
        for x in range(176):
            level=max(0,(noise(x//2,y//2,20)+.35)*(1-abs(y-60)/60))
            if level>.15:
                layer.putpixel((x,y),(*rgb(tint),min(125,round(level*125))))
    asset('celestial/'+name+'_mist',layer,anchor=[88,60])

SPECS = [
 ('rotating_scanner','scanner',16,80,True),('rotating_sigil','sigil',12,100,True),
 ('pulsating_rift','rift',12,85,True),('holographic_activation','activate',8,60,False),
 ('destination_discovery','discovery',10,80,False),('dimensional_synchronization','sync',12,90,True),
 ('scanning_progress','progress',12,75,True),('authorization_success','success',10,65,False),
 ('authorization_failure','failure',10,65,False),('travel_preparation','travel',12,75,True),
 ('active_connection','active',12,105,True),('connection_interruption','lost',8,75,False),
 ('unknown_world_reveal','reveal',10,70,False),('dimensional_instability','unstable',12,75,True),
 ('energy_accumulation','energy',12,80,False),
]
for name,style,count,ms,loop in SPECS:
    cols=4
    size=64
    sheet=Image.new('RGBA',(size*cols,size*math.ceil(count/cols)))
    sequence=[]
    for i in range(count):
        im,d=blank(size,size)
        c=31
        p=i/(count if loop else count-1)
        phase=p*TAU
        tint=RED if style in ['failure','lost','unstable'] else VIOLET if style in ['rift','sigil','discovery','reveal','travel','energy'] else CYAN
        dim=(*rgb(tint),110)
        if style in ['scanner','sync','sigil','progress','travel','active']:
            d.ellipse((8,8,54,54),outline=dim)
            d.ellipse((13,13,49,49),outline=(*rgb(tint),72))
        if style=='scanner':
            for j in range(12):
                a=j*TAU/12
                d.line([(round(c+25*math.cos(a)),round(c+25*math.sin(a))),(round(c+28*math.cos(a)),round(c+28*math.sin(a)))],fill=dim)
            d.polygon([(c,c)]+[(round(c+23*math.cos(phase+j*.035)),round(c+23*math.sin(phase+j*.035))) for j in range(16)],fill=(*rgb(tint),54))
            curve(d,c,c,25,25,0,phase,phase+.53,tint,2)
            d.line((c,c,round(c+23*math.cos(phase+.53)),round(c+23*math.sin(phase+.53))),fill=tint)
        elif style=='sigil':
            pts=[(round(c+20*math.cos(phase+j*TAU/6)),round(c+20*math.sin(phase+j*TAU/6))) for j in range(6)]
            d.line([pts[j] for j in [0,2,4,0,3,5,1,3]],fill=tint)
            for x,y in pts:
                diamond(d,x,y,2,tint)
            diamond(d,*pts[0],4,GOLD)
        elif style in ['rift','unstable','lost']:
            if style=='lost':
                jitter=round(math.sin(i*2.9)*p*8)
            else:
                jitter=round(math.sin(phase)*4)
            path=[(47,8),(33+jitter,22),(38,26),(25-jitter,37),(30,42),(16,55)]
            d.line(path,fill=(*rgb(tint),75),width=7)
            d.line(path,fill=tint,width=2)
            d.line([(38,26),(47+jitter,31),(52,37)],fill=dim)
            if style!='lost':
                d.point((round(32+23*math.cos(phase)),round(32+23*math.sin(phase))),tint)
            if style=='lost':
                d.rectangle((14,30,50,34),fill=(0,0,0,0))
                d.line((18+jitter,34,45+jitter,34),fill=tint)
                d.line((17+i*4,35,20+i*4,35),fill=tint)
        elif style in ['activate','reveal']:
            y=round(11+p*42)
            d.line((9,y,54,y),fill=tint,width=2)
            for row in range(12,y,4):
                d.line((12,row,51,row),fill=(*rgb(tint),70))
            for x,y0,sx,sy in [(9,9,1,1),(54,9,-1,1),(9,54,1,-1),(54,54,-1,-1)]:
                d.line([(x+sx*7,y0),(x,y0),(x,y0+sy*7)],fill=tint)
        elif style in ['discovery','success','failure']:
            r=round(13+12*p)
            diamond(d,c,c,r,dim)
            diamond(d,c,c,13,tint)
            pts={'discovery':[(24,31),(29,31),(31,24),(34,37),(37,31),(40,31)],
                 'success':[(23,31),(29,37),(40,25)],
                 'failure':[(25,25),(37,37)]}[style]
            d.line(pts,fill=tint,width=2)
            if style=='failure':
                d.line((25,37,37,25),fill=tint,width=2)
            for j in range(8):
                a=j*TAU/8
                d.point((round(c+math.cos(a)*(r+4)),round(c+math.sin(a)*(r+4))),tint)
        elif style in ['sync','progress','travel','active','energy']:
            if style=='sync':
                for j in range(3):
                    a=phase+j*TAU/3
                    curve(d,c,c,23,23,0,a,a+.82,tint,2)
                    curve(d,c,c,16,16,0,-a,-a+.82,dim,2)
                diamond(d,round(c+19*math.cos(phase)),round(c+19*math.sin(phase)),2,GOLD)
            elif style=='progress':
                for j in range(12):
                    a=j*TAU/12
                    curve(d,c,c,23,23,0,a,a+.28,tint if (j-i)%12<4 else dim,2)
            elif style=='travel':
                for j in range(4):
                    r=9+round(15*((p+j/4)%1))
                    diamond(d,c,c,r,dim if j%2 else tint)
                curve(d,c,c,27,27,0,phase,phase+.26,tint)
            elif style=='active':
                for j in range(2):
                    curve(d,c,c,25,18,j*math.pi/2,phase,phase+1.5,tint,2)
                diamond(d,c,c,5,tint)
            else:
                for j in range(10):
                    a=j*TAU/10
                    r=26-16*p+2*math.sin(a+i)
                    x,y=round(c+r*math.cos(a)),round(c+r*math.sin(a))
                    diamond(d,x,y,2,tint)
                diamond(d,c,c,round(3+8*p),tint)
        x,y=(i%cols)*size,(i//cols)*size
        sheet.paste(im,(x,y))
        path='sequences/'+name+f'/{i:02d}.png'
        save(im,path)
        sequence.append(path)
    asset('animations/'+name,sheet)
    if loop:
        save(sheet.crop((0,0,size,size)),'assets/effects/'+name+'_still.png')
        ASSETS['effects/'+name+'_still']=dict(file='assets/effects/'+name+'_still.png',size=[64,64],source_rect=[0,0,64,64])
    ANIMS[name]=dict(asset='animations/'+name,frame_size=[64,64],frame_count=count,columns=cols,
                     rows=math.ceil(count/cols),order='left_to_right_top_to_bottom',
                     source_rects=[[(i%cols)*64,(i//cols)*64,64,64] for i in range(count)],
                     frame_ms=ms,total_ms=count*ms,loop=loop,blend='straight_alpha_source_over',
                     layer='viewport_fx_above_subject_below_labels',end_behavior='wrap' if loop else 'hide',
                     reduced_motion_asset='effects/'+name+'_still' if loop else None,sequence=sequence)

def nine(im,w,h,m):
    l,t,r,b=m
    a=Image.new('RGBA',(w,h))
    sx=[0,l,im.width-r,im.width]
    sy=[0,t,im.height-b,im.height]
    dx=[0,l,w-r,w]
    dy=[0,t,h-b,h]
    for j in range(3):
        for i in range(3):
            tile=im.crop((sx[i],sy[j],sx[i+1],sy[j+1]))
            block=tile.resize((dx[i+1]-dx[i],dy[j+1]-dy[j]),Image.Resampling.NEAREST)
            a.paste(block,(dx[i],dy[j]))
    return a

FONT_DIR = Path('/usr/share/fonts/truetype/dejavu')
FONTS = {
    'title':ImageFont.truetype(str(FONT_DIR/'DejaVuSerif-Bold.ttf'),18),
    'heading':ImageFont.truetype(str(FONT_DIR/'DejaVuSerif-Bold.ttf'),13),
    'body':ImageFont.truetype(str(FONT_DIR/'DejaVuSans.ttf'),9),
    'small':ImageFont.truetype(str(FONT_DIR/'DejaVuSansMono.ttf'),8),
}

class Screen:
    def __init__(self,name,w):
        self.w=w
        self.im,self.draw=blank(w,240)
        self.data={'size':[w,240],'padding':12,'elements':{},'preview_clip':None}
        self.e=self.data['elements']
        self.put('window','frames/window',0,0,w,240)
        for anchor,(x,y,flipx,flipy) in enumerate([(1,1,0,0),(w-23,1,1,0),(1,217,0,1),(w-23,217,1,1)]):
            self.put('corner_'+str(anchor),'frames/corner',x,y,flip_x=bool(flipx),flip_y=bool(flipy))
        self.put('header','frames/header',8,7,w-16,30)
        self.put('crest','icons/navigation_32',11,6)
        self.label('title','Dimension Rifter',48,13,178,PALE,'title')
        self.put('close','buttons/toggle_normal',w-34,13,22,18,interactive=True)
        self.icon('close_glyph','close',w-31,14)
        self.put('tabs_background','panels/tab_container',8,41,w-16,26)
        for j,(tab,icon) in enumerate([('Navigation','navigation'),('Discovery','scan'),('Journal','journal'),('Authorization','locked')]):
            tw=(w-28)//4
            x=12+j*tw
            state='selected' if tab.lower()==name else 'normal'
            self.put('tab_'+tab.lower(),'tabs/navigation_'+state,x,44,tw-3,19,interactive=True)
            self.icon('tab_icon_'+tab.lower(),icon,x+3,45)
            self.label('tab_text_'+tab.lower(),('Authorize' if tab=='Authorization' and w==320 else tab),x+19,49,tw-23,PALE)
        self.put('footer','frames/footer',8,211,w-16,21)
        self.icon('return_icon','return_destination',13,213)
        self.label('return_destination','Return  /  Overworld',32,217,131,MUTED,'small')
        self.icon('current_icon','navigation',w-138,213)
        self.label('current_dimension','Current  /  Overworld',w-119,217,105,CYAN,'small')

    def put(self,id,key,x,y,w=None,h=None,**extra):
        src=load(key)
        w,h=w or src.width,h or src.height
        if src.size!=(w,h):
            src=nine(src,w,h,ASSETS[key]['nine_slice']) if 'nine_slice' in ASSETS[key] else src.resize((w,h),Image.Resampling.NEAREST)
        if extra.get('flip_x'):
            src=src.transpose(Image.Transpose.FLIP_LEFT_RIGHT)
        if extra.get('flip_y'):
            src=src.transpose(Image.Transpose.FLIP_TOP_BOTTOM)
        self.im.alpha_composite(src,(x,y))
        self.e[id]=dict(rect=[x,y,w,h],asset=key,**extra)

    def icon(self,id,name,x,y):
        self.put(id,'icons/'+name+'_16',x,y)

    def label(self,id,text,x,y,w,color=PALE,font='body',align='left'):
        f=FONTS[font]
        display=text
        if f.getlength(display)>w:
            display=text
            while display and f.getlength(display+'…')>w:
                display=display[:-1]
            display+='…'
        offset=round((w-f.getlength(display))/2) if align=='center' else 0
        pixel=Image.new('RGBA',(w,19 if font=='title' else 13))
        ImageDraw.Draw(pixel).text((offset,0),display,fill=color,font=f,anchor='lt')
        self.im.alpha_composite(pixel,(x,y))
        self.e[id]=dict(rect=[x,y,*pixel.size],kind='dynamic_text',align=align,color=color,example=text,overflow='ellipsis')

    def button(self,id,kind,text,x,y,w,h=20,state='normal',icon=None):
        self.put(id,'buttons/'+kind+'_'+state,x,y,w,h,interactive=True)
        if icon:
            self.icon(id+'_icon',icon,x+4,y+(h-16)//2)
        self.label(id+'_text',text,x+(17 if icon else 4),y+(h-9)//2,w-(21 if icon else 8),PALE,'body','center')

    def progress(self,id,kind,x,y,w,value):
        self.put(id+'_track','indicators/progress_track',x,y,w,10)
        filled=round((w-8)*value)
        tile=load('indicators/fill_'+kind)
        for j in range(0,filled,4):
            self.im.alpha_composite(tile.crop((0,0,min(4,filled-j),4)),(x+4+j,y+3))
        self.e[id+'_fill']=dict(asset='indicators/fill_'+kind,rect=[x+4,y+3,w-8,4],mode='tile_and_clip',example_fraction=value)

    def viewport(self,x,y,w,h,world,back='observatory',fx=None):
        self.put('viewport','panels/viewport_bezel',x,y,w,h)
        self.data['preview_clip']=[x+6,y+6,w-12,h-12]
        self.put('sky','backgrounds/'+back,x+6,y+6,w-12,h-12,role='viewport_background')
        cx,cy=x+w//2,y+h//2
        self.put('grid','celestial/grid',cx-64,cy-48,role='viewport_background')
        self.put('orbit','celestial/orbit',cx-64,cy-48,role='viewport_backdrop')
        self.put('subject','destinations/'+world,cx-48,cy-48,role='viewport_subject')
        if fx:
            a=ANIMS[fx]
            layer=load(a['asset']).crop(tuple([64,0,128,64]))
            self.im.alpha_composite(layer,(cx-32,cy-32))
            self.e['fx']=dict(animation=fx,rect=[cx-32,cy-32,64,64],mock_frame=1)

def make_screen(name,w,status=None):
    s=Screen(name,w)
    lx=12
    lw=(w*51)//100
    rx=lx+lw+5
    rw=w-rx-12
    right=rx+9
    textw=rw-18
    if name=='navigation':
        s.viewport(lx,72,lw,134,'temperate')
        s.label('chart_label','CELESTIAL PROJECTION',lx+11,82,lw-22,GOLD,'small')
        s.label('chart_status','Route calculated',lx+11,188,lw-22,CYAN,'small')
        s.put('details','panels/inner',rx,72,rw,134)
        s.label('selected_destination','Vesper Reach',right,80,textw,PALE,'heading')
        s.label('destination_category','Procedural destination',right,96,textw,CYAN,'small')
        for i,(key,label) in enumerate([('temperature','Temperate' if w==384 else 'Mild'),('gravity','Normal' if w==384 else '1 g'),('atmosphere','Breathable')]):
            px=right+(i%2)*(textw//2)
            py=109+(i//2)*17
            s.icon(key+'_icon',key,px,py)
            s.label(key,label,px+17,py+4,textw//2-18 if i<2 else textw-18,MUTED)
        s.label('stability','Stable',right,143,textw//2,CYAN)
        s.label('danger','Low danger',right+textw//2,143,textw//2,RED)
        s.progress('stability','stability',right,153,textw//2-3,.85)
        s.progress('danger','danger',right+textw//2,153,textw//2,.27)
        s.put('key_slot','slots/dimensional_key',right,168,interactive=True)
        s.put('empty_key','slots/empty_dimensional_key',right+8,176)
        s.label('requirement','Key optional',right+37,168,textw-37,MUTED,'small')
        s.button('travel','travel','Travel' if w==320 else 'Travel ready',right+36,181,textw-36,20,icon='travel')
    elif name=='discovery':
        s.viewport(lx,72,lw,134,'crystalline' if status=='discovered' else 'unknown','cold_nebula',
                   'destination_discovery' if status=='discovered' else 'rotating_scanner')
        s.label('scanner_label','LONG-RANGE SCANNER',lx+11,82,lw-22,GOLD,'small')
        s.label('signature','New destination found' if status=='discovered' else 'Unresolved signature',lx+11,188,lw-22,CYAN,'small')
        s.put('details','panels/inner',rx,72,rw,134)
        s.label('scan_title','Signal Analysis',right,80,textw,PALE,'heading')
        s.label('scan_progress_text','Signal resolved  /  100%' if status=='discovered' else 'Resolving signal  /  68%',right,98,textw,VIOLET,'small')
        s.progress('scan_progress','scan',right,109,textw,1 if status=='discovered' else .68)
        s.label('environment','Atmosphere  /  Trace' if status=='discovered' else 'Atmosphere  /  Unknown',right,124,textw,MUTED)
        s.label('stability','Stability  /  Stable' if status=='discovered' else 'Stability  /  Variable',right,137,textw,CYAN)
        s.label('danger','Danger  /  Moderate' if status=='discovered' else 'Danger  /  Unknown',right,150,textw,RED)
        s.label('result','Glass Expanse' if status=='discovered' else 'Result pending',right,163,textw,GOLD,'small')
        s.button('scan','discovery','Open journal' if status=='discovered' else 'Scanning',right,177,textw,22,
                 'normal' if status=='discovered' else 'disabled','journal' if status=='discovered' else 'scan')
    elif name=='journal':
        s.put('list_panel','panels/inner',lx,72,lw,134)
        s.put('search','inputs/search_normal',lx+6,78,lw-70,19,interactive=True)
        s.icon('search_icon','search',lx+8,79)
        s.label('search_text','Search worlds',lx+26,83,lw-92,MUTED)
        s.put('filter','inputs/dropdown_normal',lx+lw-62,78,56,19,interactive=True)
        s.label('filter_text','All',lx+lw-55,83,28,PALE)
        s.put('scroll_track','scrollbars/track',lx+lw-15,100,9,98)
        s.put('scroll_thumb','scrollbars/thumb_normal',lx+lw-15,104,9,18,interactive=True)
        s.data['scroll_clip']=[lx+6,100,lw-23,99]
        for i,(title,world,status,icon) in enumerate([
            ('Vesper Reach','temperate','Visited','favorite'),
            ('Glass Expanse','crystalline','Unexplored','rare_resources'),
            ('Veiled Archive','secret','Secret / Locked','locked')]):
            y=100+33*i
            s.put('card_'+str(i),'panels/card_'+('selected' if i==0 else 'normal'),lx+6,y,lw-23,31,interactive=True)
            s.put('card_art_'+str(i),'destinations/'+world,lx+10,y+1,27,27)
            s.label('card_name_'+str(i),title,lx+40,y+5,lw-83,PALE)
            s.label('card_status_'+str(i),status,lx+40,y+17,lw-83,MUTED,'small')
            s.icon('card_icon_'+str(i),icon,lx+lw-37,y+8)
        s.put('details','panels/inner',rx,72,rw,134)
        s.label('selected_destination','Vesper Reach',right,80,textw,PALE,'heading')
        s.label('category','Procedural / Rare',right,98,textw,GOLD,'small')
        s.label('visited','Visited · Favorite',right,113,textw,CYAN)
        s.label('environment','Temperate woodland',right,128,textw,MUTED)
        s.label('notes','Stable return passage',right,142,textw,MUTED)
        s.button('plot','primary','Plot route',right,177,textw,22,icon='navigation')
    else:
        s.viewport(lx,72,lw,134,'secret','violet_nebula','rotating_sigil')
        s.label('preview_label','SEALED DESTINATION',lx+11,82,lw-22,GOLD,'small')
        s.label('preview_state','Signature masked',lx+11,188,lw-22,VIOLET,'small')
        s.put('details','panels/inner',rx,72,rw,134)
        s.label('code_title','Destination Code' if w==384 else 'Enter Code',right,80,textw,PALE,'heading')
        s.put('code','inputs/text_normal',right,98,textw-22,19,interactive=True)
        s.label('code_value','XXXX–XXXX',right+6,103,textw-34,MUTED,'small')
        s.put('paste','buttons/toggle_normal',right+textw-20,98,20,19,interactive=True)
        s.icon('paste_icon','paste',right+textw-18,99)
        for i,(key,y) in enumerate([('dimensional_key',122),('catalyst',125)]):
            sx=right+i*37
            s.put('slot_'+key,'slots/'+key,sx,y,interactive=True)
            off=8 if i==0 else 5
            s.put('empty_'+key,'slots/empty_'+key,sx+off,y+off)
        s.label('requirement_1','Use key' if w==320 else 'Key required',right+66,126,textw-67,GOLD)
        s.label('requirement_2','Catalyst' if w==320 else 'Catalyst slot',right+66,139,textw-67,MUTED)
        s.label('authorization_state','Awaiting authorization',right,159,textw,VIOLET,'small')
        s.progress('authorization_progress','authorization',right,170,textw,0)
        s.button('validate','confirmation','Validate',right,182,textw,19,icon='destination_code')
    return s

for name in ['navigation','discovery','journal','authorization']:
    LAYOUTS[name]={}
    for variant,w in [('standard',384),('compact',320)]:
        s=make_screen(name,w)
        LAYOUTS[name][variant]=s.data
        path='mockups/'+name+('' if variant=='standard' else '_compact')+'.png'
        save(s.im,path)
        if variant=='standard':
            save(s.im.resize((w*3,720),Image.Resampling.NEAREST),'previews/'+name+'.png')
    if name=='discovery':
        LAYOUTS[name]['result_states']={}
        for variant,w in [('standard',384),('compact',320)]:
            s=make_screen(name,w,'discovered')
            LAYOUTS[name]['result_states'][variant]=s.data
            if variant=='standard':
                save(s.im,'mockups/discovery_result.png')
    if name=='authorization':
        LAYOUTS[name]['authorization_states']={}
        for state,icon,label,color,fill in [('granted','granted','Access granted',CYAN,1),('denied','denied','Access denied',RED,0)]:
            variants={}
            for variant,w in [('standard',384),('compact',320)]:
                s=make_screen(name,w)
                x,y,text_width,h=s.e['authorization_state']['rect']
                s.draw.rectangle((x,y,x+text_width-1,y+10),fill='#151927')
                s.put('authorization_badge','indicators/'+icon,x,y-3)
                s.label('authorization_state',label,x+18,y,text_width-18,color,'small')
                s.progress('authorization_progress','authorization',x,170,text_width,fill)
                animation='authorization_success' if state=='granted' else 'authorization_failure'
                fx=s.e['fx']
                replacement=load(ANIMS[animation]['asset']).crop((64,0,128,64))
                s.im.alpha_composite(replacement,tuple(fx['rect'][:2]))
                fx.update(transition_animation=animation)
                variants[variant]={key:s.e[key] for key in ['authorization_badge','authorization_state','authorization_progress_fill','fx']}
                if variant=='standard':
                    save(s.im,'mockups/authorization_'+state+'.png')
            LAYOUTS[name]['authorization_states'][state]=variants


def atlas(name,keys):
    width=512
    x=y=2
    row_height=0
    entries=[]
    for key in sorted(keys,key=lambda key: (-ASSETS[key]['size'][1],key)):
        w,h=ASSETS[key]['size']
        if x+w+2>width:
            x,y,row_height=2,y+row_height+4,0
        entries.append((key,x,y,w,h))
        x+=w+4
        row_height=max(row_height,h)
    height=1 << (y+row_height+2-1).bit_length()
    im=Image.new('RGBA',(width,height))
    file='atlases/'+name+'.png'
    for key,x,y,w,h in entries:
        sprite=load(key)
        im.paste(sprite,(x,y))
        # Replicate edge texels into a one-pixel gutter.
        for crop,point in [((0,0,w,1),(x,y-1)),((0,h-1,w,h),(x,y+h)),
                           ((0,0,1,h),(x-1,y)),((w-1,0,w,h),(x+w,y))]:
            im.paste(sprite.crop(crop),point)
        ASSETS[key]['atlas']=dict(file=file,rect=[x,y,w,h],texture_size=[width,height])
    save(im,file)
    return dict(file=file,size=[width,height],gutter=2)

atlases={
    'interface':atlas('interface',[k for k in ASSETS if k.split('/')[0] in {'frames','panels','buttons','tabs','slots','inputs','scrollbars','indicators','icons'}]),
    'destinations':atlas('destinations',[k for k in ASSETS if k.startswith('destinations/')]),
    'celestial':atlas('celestial',[k for k in ASSETS if k.startswith('celestial/') or k.startswith('backgrounds/')]),
}

def sheet(name,keys,cols,cell,image_for):
    cw,ch=cell
    im=Image.new('RGBA',(cols*cw,math.ceil(len(keys)/cols)*ch),'#101421')
    d=ImageDraw.Draw(im)
    for i,key in enumerate(keys):
        x,y=i%cols*cw,i//cols*ch
        d.rectangle((x+2,y+2,x+cw-3,y+ch-3),fill='#171d2d',outline='#353148')
        pic=image_for(key)
        im.alpha_composite(pic,(x+(cw-pic.width)//2,y+(ch-15-pic.height)//2))
        label=key.split('/')[-1].replace('_',' ')
        d.text((x+cw//2,y+ch-7),label,fill=PALE,font=FONTS['small'],anchor='ms')
    save(im,'previews/'+name+'.png')

sheet('destinations',[k for k in ASSETS if k.startswith('destinations/')],5,(112,116),load)
sheet('icons',[k for k in ASSETS if k.startswith('icons/')],5,(132,45),
      lambda key:load(key).resize((24,24),Image.Resampling.NEAREST))
sheet('celestial',[k for k in ASSETS if k.startswith(('celestial/','backgrounds/'))],4,(184,140),load)
sheet('controls',[k for k in ASSETS if k.split('/')[0] in {'frames','panels','buttons','tabs','slots','inputs','scrollbars','indicators'}],5,(122,61),load)
sheet('animations',list(ANIMS),5,(134,87),
      lambda key:load(ANIMS[key]['asset']).crop((64,0,128,64)))

def write_json(name,data):
    (ROOT/'manifests'/name).write_text(json.dumps(data,indent=2)+'\n')

write_json('assets.json',dict(schema_version=1,alpha='straight',filter='nearest',atlases=atlases,assets=ASSETS))
write_json('animations.json',dict(schema_version=1,animations=ANIMS))
write_json('layouts.json',dict(schema_version=1,coordinate_system='integer logical pixels; top-left origin; xywh',
    minimum_screen=[320,240],standard_at=[384,240],origin='floor((scaledScreen-layoutSize)/2) per axis',
    layer_order=['shell','backgrounds','celestial_back','destination','celestial_front','viewport_fx','controls','items','text','tooltips','modal'],
    layouts=LAYOUTS))
