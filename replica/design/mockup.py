#!/usr/bin/env python3
"""Disegna la proposta di stile (3 schermate da telefono) con la grafica originale di replica/art."""
import sys, os
from PIL import Image, ImageDraw
ART = os.path.join(os.path.dirname(__file__), '..', 'art')

def load_blocks(name, pad=None):
    blocks, cur, key = {}, None, None
    for line in open(os.path.join(ART, name), encoding='utf-8'):
        line = line.rstrip('\n')
        if line.startswith('#') and key is None and not line.startswith('#.') : continue
        if line.startswith('@'):
            key = line[1:]; cur = blocks[key] = []
        elif key is not None and line.strip() != '' :
            cur.append(line.replace(' ', '.'))
    return blocks

FONT = load_blocks('font.txt'); TILES = load_blocks('tiles.txt'); SPR = load_blocks('sprites.txt')

def hexrgb(h): h=h.lstrip('#'); return tuple(int(h[i:i+2],16) for i in (0,2,4))
PAL = {
 'green':  ['#F4F8E0','#A6D47E','#4C8F4E','#132116'],
 'roof':   ['#FBEFE4','#E8826A','#9E3B33','#22141A'],
 'house':  ['#FBF6E4','#E3D3B0','#8E7A62','#221A1C'],
 'water':  ['#EAF6FB','#8ACBEB','#3A7DBF','#14213A'],
 'town':   ['#FBF6E4','#E6BE8C','#9A6A4E','#221A1C'],
 'route':  ['#F2F7DE','#A9CF86','#4E8A57','#16231B'],
 'battle': ['#FFFDF6','#D9D4C4','#7A7468','#23202B'],
 'ui':     ['#FFFDF6','#D9D4C4','#5B5766','#23202B'],
 'player': ['#FFF4E6','#F2A487','#C2433A','#1C1416'],
 'npc':    ['#FFF4E6','#8FC1E8','#3D6FA8','#161A24'],
 'prof':   ['#FFFFFF','#D8D8D8','#8A8A8A','#1C1C1C'],
 'mascot': ['#D6F4F1','#86D6DE','#2C7E9E','#14181F'],
 'snail':  ['#F2F6D8','#9BCB6C','#4E8A3E','#1A2016'],
}
def blit(img, grid, x, y, pal, transparent=True, scale=1):
    px = img.load(); p = [hexrgb(c) for c in PAL[pal]]
    for j,row in enumerate(grid):
        for i,ch in enumerate(row):
            if ch in '.': 
                if transparent: continue
                ch='0'
            v=int(ch)
            for a in range(scale):
                for b in range(scale):
                    X,Y=x+i*scale+a,y+j*scale+b
                    if 0<=X<img.width and 0<=Y<img.height: px[X,Y]=p[v]

def text(img, s, x, y, color='#23202B'):
    d = ImageDraw.Draw(img); c = hexrgb(color); cx = x
    for ch in s:
        if ch == ' ': cx += ADV; continue
        g = FONT.get(ch) or FONT.get(ch.upper())
        if g:
            for j,row in enumerate(g):
                for i,v in enumerate(row):
                    if v=='#': d.point((cx+1+i, y+j), fill=c)
        cx += ADV

def frame(img, x, y, w, h, pal='ui'):
    d = ImageDraw.Draw(img); p=[hexrgb(c) for c in PAL[pal]]
    d.rectangle([x,y,x+w-1,y+h-1], fill=p[0])
    d.rectangle([x+1,y+1,x+w-2,y+h-2], outline=p[3], width=2)
    d.rectangle([x+4,y+4,x+w-5,y+h-5], outline=p[2], width=1)
    for (cx,cy) in [(x+1,y+1),(x+w-2,y+1),(x+1,y+h-2),(x+w-2,y+h-2)]: d.point((cx,cy), fill=p[0])

TPAL={'grass':'green','tallgrass':'green','tree':'green','flower':'green','ledge':'green','fence':'house',
      'path':'town','sign':'house','roof':'roof','roofedge':'roof','wall':'house','window':'house','door':'house','water':'water'}
def tilemap(img, rows, legend, pal, oy=0):
    for j,row in enumerate(rows):
        for i,ch in enumerate(row):
            n=legend[ch]; blit(img, TILES[n], i*16, oy+j*16, TPAL.get(n,pal), transparent=False)

W, H = 160, 288
ADV = 7
LEG = {'g':'grass','p':'path','T':'tree','t':'tallgrass','f':'flower','w':'water','l':'ledge','F':'fence','s':'sign',
       'r':'roof','R':'roofedge','W':'wall','N':'window','D':'door'}

def screen_town(dialog=True):
    img = Image.new('RGB',(W,H))
    rows = ['TTTTTTTTTT','TgggfgggfT','TrrrrggfgT','TRRRRgsggT','TNWDNgggpT','TgpppppppT','TgpgggfgpT',
            'TfpgrrrrgT','TgpgRRRRgT','TgpgNWDNgT','TgppppppgT','TggfgggpgT','TFFFFgpFFT','TttttgpttT',
            'TttttgpttT','TwwwlgplwT','TwwwggggwT','TTTTTTTTTT']
    tilemap(img, rows, LEG, 'town')
    blit(img, SPR['player_down'], 7*16, 9*16+12, 'player')   # giocatore sul sentiero
    blit(img, SPR['player_up'], 7*16, 10*16, 'player')
    # ridisegno pulito: giocatore e mascotte dietro
    tilemap(img, [rows[9], rows[10], rows[11]], LEG, 'town', oy=9*16)
    blit(img, SPR['mascot_down'], 7*16, 9*16, 'mascot')
    blit(img, SPR['player_down'], 7*16, 10*16, 'player')
    blit(img, SPR['npc_down'], 3*16, 6*16, 'npc')
    if not dialog: return img
    frame(img, 0, H-48, 160, 48)
    text(img, "Il tuo SCINTILLO ti", 9, H-36)
    text(img, "segue contento!", 8, H-20)
    text(img, "▼", 144, H-14)
    return img

def hpbar(img, x, y, w, frac):
    d=ImageDraw.Draw(img)
    text(img, "PV", x-18, y-2); d.rectangle([x,y,x+w,y+3], outline=hexrgb('#23202B'))
    col = '#3A9A4A' if frac>0.5 else ('#D9A400' if frac>0.2 else '#D23B2E')
    d.rectangle([x+1,y+1,x+1+int((w-2)*frac),y+2], fill=hexrgb(col))

def screen_battle():
    img = Image.new('RGB',(W,H), hexrgb(PAL['battle'][0])); d=ImageDraw.Draw(img)
    text(img, "FOGLIUMACA", 8, 6); text(img, ":L4", 40, 15)
    hpbar(img, 32, 26, 48, 0.62)
    d.line([8,32,88,32], fill=hexrgb('#23202B')); d.line([88,22,88,32], fill=hexrgb('#23202B'))
    blit(img, SPR['snail_front'], 104, 0, 'snail', scale=1)
    blit(img, SPR['mascot_back'], 6, 44, 'mascot', scale=2)
    text(img, "SCINTILLO", 88, 54); text(img, ":L5", 120, 63)
    hpbar(img, 96, 76, 56, 0.85); text(img, "19/ 22", 104, 82)
    d.line([152,70,152,92], fill=hexrgb('#23202B')); d.line([72,92,152,92], fill=hexrgb('#23202B'))
    frame(img, 0, 96, 160, 48)
    text(img, "Cosa deve fare", 8, 108); text(img, "SCINTILLO?", 8, 124)
    # pulsanti grandi in verticale (sotto la scena)
    moves=[("SCOSSETTA","ELETTRO","25/30"),("BECCATA","VOLANTE","35/35"),("RUGGITO","NORMALE","40/40"),("LAMPO","ELETTRO","20/20")]
    for k,(n,t,pp) in enumerate(moves):
        x=(k%2)*80; y=148+(k//2)*40
        frame(img, x, y, 80, 40); text(img, n, x+7, y+9); text(img, t[:5], x+7, y+23); text(img, pp[:2], x+57, y+23)
    for k,lab in enumerate(["SQUADRA","BORSA","FUGA"]):
        x=[0,56,112][k]; w=[56,56,48][k]; frame(img, x, 232, w, 32); text(img, lab, x+(w-len(lab)*ADV)//2, 244)
    return img

def screen_menu():
    img = screen_town(dialog=False)
    frame(img, 72, 8, 88, 128)
    items=["SQUADRA","DEX","BORSA","LUCA","SALVA","OPZIONI","ESCI"]
    for k,it in enumerate(items): text(img, it, 88, 20+k*16)
    text(img, "▶", 78, 20+2*16)
    # scheda squadra piccola in basso
    frame(img, 0, H-48, 160, 48)
    blit(img, SPR['mascot_down'], 8, H-40, 'mascot'); text(img, "SCINTILLO :L5", 28, H-38); hpbar(img, 48, H-26, 48, .85); text(img,"19/22",104,H-28)
    return img

shots=[screen_town(), screen_battle(), screen_menu()]
S=3; gap=12
out=Image.new('RGB',(len(shots)*(W*S+gap)+gap, H*S+2*gap), hexrgb('#2B2B33'))
for k,s in enumerate(shots): out.paste(s.resize((W*S,H*S), Image.NEAREST),(gap+k*(W*S+gap),gap))
dst=sys.argv[1] if len(sys.argv)>1 else 'proposta-stile.png'
out.save(dst); print(dst)
