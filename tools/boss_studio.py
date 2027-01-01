from pathlib import Path
import json,math,random
import numpy as np
from PIL import Image,ImageDraw,ImageFont,ImageFilter,ImageChops
import preview_entity_models as P
from math import sin,cos,radians,atan2,degrees,hypot
out=Path(P.HERE).parent/'boss_studio';out.mkdir(exist_ok=True)
# model units: sixteenths. Face -Z.
D='darkmetal';A='plate';B='carbon';G='steel';H='white';L='gloss';V='tire';F='cushion';J='rubber'
def group(n):
 global parts
 parts=[];groups.append(dict(name=n,parts=parts))
def b(m,x,y,z,w,h,d,r=0,t=0,u=0):
 c=np.array([x,y,z])/16;a=np.array([w,h,d])/32
 assert min(a)>0
 q=dict(type='box',mat=m,**{'from':(c-a).round(5).tolist(),'to':(c+a).round(5).tolist()})
 if len(m)==6 and m not in P.MATERIALS:q.update(mat='glow',color=m,emissive=True)
 if r or t or u:q.update(rot=[t,u,r],origin=c.round(5).tolist())
 parts.append(q)
def rod(m,a,e,w,d=None):
 x,y,z=np.subtract(e,a);b(m,*np.mean([a,e],0),w,np.linalg.norm([x,y,z])+.25,d or w,-degrees(atan2(x,y)),degrees(atan2(z,hypot(x,y))))
def disk(m,x,y,z,r,d,n=10):parts.append(dict(type='cyl',axis='z',mat=m,c=[x/16,y/16,z/16],r=r/16,hw=d/32,sides=n))
def ring(m,x,y,z,r,w,n=12,start=0,end=None):
 for i in range(start,end or n):
  a=i*math.tau/n;b(m,x+sin(a)*r,y+cos(a)*r,z,2*r*math.tan(math.pi/n)+.05,w,w,-degrees(a))
def spike(m,a,e,w,tip):
 a=np.array(a);v=np.subtract(e,a)
 for i,k in enumerate([1,.68,.36]):rod(m if i<2 else tip,a+i*v/3,a+(i+1)*v/3,w*k)
def save(name,palette,scale=False):
 model=dict(format=1,tile=32,texture_size=128,px_per_block=16,groups=groups.copy());groups.clear()
 im=Image.new('RGB',(128,128),'white');rng=random.Random(6)
 for mat,col in zip([D,A,B,G,H,L,V,F,J,'glow'],palette.split()+['f7f7f7']):
  i,j=P.MATERIALS[mat][:2];rgb=bytes.fromhex(col)
  for y in range(32):
   for x in range(32):
    k=rng.choice([-8,-4,0,0,0,4,8])+4*((y//2+x//4)%3-1)
    if scale and mat in [A,D,L,F]:
     u=(x+2*(y//4%2))%4;k+=(-18 if y%4==2+(u in [1,2]) else 12 if y%4==0 else 0)
    if mat==G:k+=12 if y%5==0 else -6
    im.putpixel((32*i+x,32*j+y),tuple(max(0,min(255,v+k)) for v in rgb))
 for g in model['groups']:
  for q in g['parts']:assert q['mat'] in P.MATERIALS and q['type'] in ['cyl','box']
 (Path(P.MODEL_DIR)/(name+'.json')).write_text(json.dumps(model,indent=1));im.save(Path(P.TEX_DIR)/(name+'.png'));print(name,sum(len(g['parts']) for g in model['groups']))
groups=[];hot='FF621D';sun='FFCE51';ice='44FFEE';vio='CB79FF';ss=(-1,1)
group('furnace')
b(B,0,21,0,15,15,10);b(D,0,28,0,21,9,12);b(G,0,16,0,16,2,11);b(A,0,16,-6,5,4,2,45);b(hot,0,16,-7.2,2,2,1,45)
for s in ss:
 x=s*6
 b(B,x,8,0,6,14,7);b(D,x,3,-1,8,6,10);b(A,x,2,-3,8.5,3,8);b(G,x,1,-2,8.8,1,11);b(G,x,6,0,8,1,8);b(A,x,9,-4,6,5,3,8*s);b(G,x,9,-5.6,3,3,1,45);b(B,x,13,-5,5,5,2,10*s);b(G,x,11,-6,5,.8,1,10*s)
 for i in range(3):
  b(A,s*(6+i),21+i*3,-5.5,6,3.5,3,22*s);b(G,s*(6+i),20+i*3,-7.1,6,.65,.65,22*s)
 b(D,s*6,27,6,5,14,5);b(G,s*6,34,6,5.5,1,5.5);b(B,s*6,35,6,4,1.2,4);b(hot,s*6,35.7,6,3,.4,3)
 for i in range(3):b(hot,6*s,26+i*2,8.6,3,.7,.4)
for m,r,z in [(B,6,-6),(G,5.4,-7),(D,4.6,-7.6),(hot,3.7,-8.1),(sun,2.7,-8.5)]:
 if m in [hot,sun]:b(m,0,25,z-.25,r*1.55,r*1.55,1,45)
 else:disk(m,0,25,z,r,2,8)
for i in range(-2,3):b(B,1.45*i,25,-9.3,.63,7-abs(i),.7)
group('visor');b(B,0,35,-2,11,10,10);b(A,0,39,-2,12,4,11);b(G,0,40.7,-2,9,1,10);b(D,0,33,-7,8,4,3);b(G,0,37,-8,2,5,2);b(sun,0,39,-9.3,1.7,1.7,.6,45)
for i in range(-2,3):b(hot,i*1.3,33,-8.6,.55,2.5-abs(i)*.4,.5)
for s in ss:
 b(sun,2.8*s,36,-7.7,4,1.2,1,16*s);b(A,3*s,37.5,-8,5,1.3,1.8,16*s);b(G,5*s,34,-7,1.4,5,2,-15*s)
 rod(G,(5*s,38,-2),(9*s,40,-2),3);spike(G,(9*s,40,-2),(11*s,45,0),2.8,H)
 group('pauldron'+str(s));x=s*15
 b(B,x,26,0,8,12,8);b(A,x,31,0,11,7,12,-14*s);b(G,x,29,-.1,12,1.4,12.6,-14*s);b(D,x,33,0,10,4,10,-14*s)
 for k in [-1,0,1]:b(G,x+k*3,31-k*s*.7,-6.2,1,1,.6,45)
 for i in range(2):spike(A,(x+s*i*3,34-i,0),(x+s*(3+i*5),40-i*3,0),3,G)
 y=15 if s<0 else 21;z=-5 if s<0 else -12
 rod(D,(x,24,0),(x,y,z),7);b(G,x,y+2,z,8.3,2,8);b(A,x,y,z,8,5,7)
 for i in range(4):b(D,x+i*1.8-2.7,y-1,z-3.7,1.55,4,2)
group('anvil_maul');x=15;z=-12
b(B,x,22,z,2.4,43,2.4)
for y in [2,5,9,13,17,25,29,33,36,45]:b(G,x,y,z,3.4,1.1,3.4)
b(D,x,40,z,21,10,10);b(A,x,40,z,10,12,11)
for s in ss:
 for i,m in enumerate([G,hot,B,A]):b(m,x+s*(7+i*1.65),40,z,1.8,11+i*.6,11+i*.6)
 for i in [-1,1]:b(G,x+s*4,40+4*i,-17.6,1,1,1,45)
for m,w,z in [(G,7,-18),(B,5.5,-18.6),(hot,4,-19.2),(sun,2,-19.8)]:b(m,x,40,z,w,w,1,45)
save('soulforge_overseer','343141 595466 211e2b e6a64a ffe1aa 94839a 794229 573434 493453')
group('sun_disc')
ring(G,0,29,5,10,.85,24);ring(D,0,29,5,11,1.3,24)
for i in range(13):
 a=radians(i*15-90);x=sin(a);y=cos(a);b(G,x*12,29+y*12,5,1.5,5 if i%2==0 else 2,1,-degrees(a));b(ice,x*10,29+y*10,4,1,1,.6,45)
group('mask');b(B,0,30,0,10,10,7);b(A,0,34,-1,12,3,7);b(G,0,34,-5,12,1,1);b(H,0,29,-4,7,7,2,45);b(B,0,30,-5.1,9,3,.6);b(G,0,32,-5.8,3,3,.7,45);b(ice,0,32,-6.3,1.4,1.4,.5,45)
for s in ss:
 b(H,4*s,30,-4.7,2,6,1,12*s);b(ice,2.4*s,30,-5.7,2.8,1.3,.6,12*s);b(G,s*1.5,27.5,-5.2,.55,2,.5);b(G,s*6,30,-2,1,7,1);b(ice,s*6,26,-2,1.6,1.6,1.6,45)
 for i in range(3):b(A,(2+2*i)*s,35-i*.6,-1,1.6,6-i,2,-s*(16+i*14))
spike(L,(0,34,-1),(0,41,-1),3,ice)
group('reliquary');b(B,0,20,1,8,10,5);ring(G,0,19,-4,5,1,8);ring(L,0,19,-4,4,.6,8)
for m,w,z in [(D,5,-5),(ice,3.8,-6),(H,2,-6.7)]:b(m,0,19,z,w,w,1.4,45)
for s in ss:
 group('mantle'+str(s));rod(G,(0,24,0),(11*s,22,0),2,5)
 for i in range(3):
  x=(7+i*2.7)*s;y=23-i*1.6;b(A,x,y,0,5,4,7,25*s);b(G,x,y-1.5,-.2,5,.6,7.4,25*s);b(ice,x,y,-3.6,1.4,1.4,.6,45)
 for i in range(3):
  a=((9+i*2)*s,21-i,1+i);e=((11+i*3)*s,13-i,2+i);f=((9+i*3)*s,6+i*2,4+i)
  rod([L,D,A][i],a,e,2.4,2);rod([L,D,A][i],e,f,2,1.8);spike(L,f,(f[0]-s*3,f[1]-4,7+i),1.8,ice)
  if i==0:rod(G,(a[0],a[1],a[2]-1.1),(e[0],e[1],e[2]-1.1),.55)
 for i in range(3):
  a=(s*(1+i*2),15,0);e=(s*(2+i*2),8+i*2,1);rod([A,D,L][i],a,e,2.4,3);spike(L,e,(s*(.5+i*3),1+i*3,4),2.3,ice)
 for i in range(4):b(ice if i%2==0 else G,s*(6+3*i),5+4*i+s,-2,1.1,1.1,1.1,45)
b(G,0,13,-3,3,3,1,45);b(ice,0,10,-3,1.4,1.4,1,45)
save('totem_wraith','144050 228784 102338 efb856 fff1ca 54c5b4 825931 47356c 3c2866')
group('wyrm');b(D,0,17,0,14,13,20);b(A,0,17,-8,13,12,10);b(B,0,14,8,11,9,10)
for i in range(5):
 z=-9-3*i;y=18+1.7*i;b(D,0,y,z,10-i*.6,9,5,0,25);b(G,0,y-3.2,z-1.5,7-i*.45,3,4,0,25)
group('maw');b(D,0,26,-24,12,10,11);b(A,0,25,-32,9,5,8);b(B,0,21,-31,8,2,10,0,-9);b(vio,0,22,-31,6,1,8);b(G,0,30,-28.4,4,3,3,45)
for s in ss:
 b(B,s*3,26,-36,2,1,.5);b(B,s*4,27,-29.6,4,3,1);b(ice,s*4,27,-30.2,3,1.4,.6,18*s);b(A,s*4,29,-30,5,2,2,20*s);b(ice,s*6,27,-27,1,1.6,4);b(A,s*6,29,-26,2,2,7,0,-10)
 for i in range(3):b(H,3.8*s,22.6,-34+2*i,1,2.5-i*.45,1)
 rod(G,(4*s,30,-23),(8*s,34,-19),3);spike(H,(8*s,34,-19),(11*s,37,-11),2.8,H);spike(G,(5*s,24,-24),(11*s,23,-16),3,H)
 for z in [-7,7]:
  x=7*s;y=9 if z<0 else 7;rod(A,(5*s,17,z),(x,y,z+3),5);rod(D,(x,y,z+3),(x,y-4,z-1),3.3);b(A,x,y-4,z-1,4,3,4)
  for i in [-1,0,1]:rod(H,(x+i*1.35,y-4,z-2),(x+i*1.5,y-5,z-5),.9)
for i in range(9):
 z=-17+i*3.5;y=23+max(0,-z-9)*.52-max(0,z)*.42;spike(L,(0,y-2,z),(0,y+4+i%3,z+4),3,vio)
group('scythe');a=(0,15,10)
for i,e in enumerate([(1,14,16),(4,13,22),(9,13,27),(15,14,30),(21,16,31),(26,19,30),(29,23,27)]):
 w=8-i;rod(D,a,e,w);spike(A,(e[0],e[1]+w*.3,e[2]),(e[0]+1,e[1]+w*.65+2,e[2]+2),w*.4,vio);a=e
spike(L,a,(31,29,20),3,vio)
for s in ss:
 group('torn_wing'+str(s));root=(s*5,21,-5);joint=(s*15,35,-1);peak=(s*24,41,2)
 rod(D,root,joint,4);rod(A,joint,peak,3);spike(H,peak,(s*26,47,1),2.4,H)
 for i in range(3):spike(L,(s*(6+i*2),23+i*3,-6),(s*(9+i*3),29+i*3,-9),2.5,vio)
 for i in range(31 if s==1 else 16):
  x=9+i;top=24+(x-9)*1.15 if x<24 else 41-(x-24)*.78
  low=15+abs((i%10)-5)*1.8 if s==1 else 19+abs(i%6-3)*2.7
  if i in (3,4,16,17,18,26):low+=4
  if top>low: b(F if i%10<7 else V,s*x,(top+low)/2,3+(36-(top+low)/2)*.37,1.04,(top-low)*1.07,1,0,-20)
 for x in ([10,19,29,39] if s==1 else [10,17,23]):
  y=24+(x-9)*1.15 if x<24 else 41-(x-24)*.78;rod(A,peak,(s*x,y,3+(36-y)*.37),1.9);spike(A,(s*x,y,3+(36-y)*.37),(s*x,16 if s==1 else 20,11),1.8,H)
 if s==1:spike(A,peak,(s*44,25,8),3,H)
 else:
  for j in range(3):spike(L,peak,(s*(31+j),36+3*j,3+j),2.5,vio)
save('void_dragonkin','392952 694493 211e39 b99dcc f2e2d2 9954e0 67328c 462c57',True)
def studio_palette(name,mode):
 path=Path(P.TEX_DIR)/(name+'.png'); im=Image.open(path); rng=random.Random(29)
 cells=([('darkmetal',(48,47,62)),('plate',(67,65,84)),('carbon',(31,29,43)),('steel',(176,130,58)),('white',(239,222,183)),('gloss',(103,77,119)),('tire',(51,43,57)),('cushion',(87,70,101)),('rubber',(42,38,52)),('glow',(255,115,35))] if mode=='forge' else [('darkmetal',(17,42,58)),('plate',(29,112,111)),('carbon',(17,57,68)),('steel',(221,169,73)),('white',(246,232,193)),('gloss',(66,160,152)),('tire',(30,79,83)),('cushion',(45,131,128)),('rubber',(23,64,69)),('glow',(61,244,221))] if mode=='wraith' else [('darkmetal',(34,27,55)),('plate',(82,55,113)),('carbon',(35,29,57)),('steel',(175,158,183)),('white',(229,222,211)),('gloss',(117,70,155)),('tire',(64,43,91)),('cushion',(82,52,114)),('rubber',(42,33,66)),('glow',(188,100,249))])
 for mat,c in cells:
  tx,ty=P.MATERIALS[mat][:2]
  for y in range(32):
   for x in range(32):
    grain=rng.choice([-10,-7,-4,0,0,0,4,7,10]); mark=(x+y*3)%11==0
    if mode=='dragon' and mat in ('plate','gloss','cushion'):
     scale=((x//4+y//4)%2==0);grain+=-18 if scale else 10
    if mode=='forge' and mat=='darkmetal' and (x*7+y*3)%23<2: grain-=17
    im.putpixel((tx*32+x,ty*32+y),tuple(max(0,min(255,v+grain)) for v in c))
  d=ImageDraw.Draw(im);ox,oy=tx*32,ty*32
  if mode=='forge' and mat in ('steel','glow'):
   d.line((ox+3,oy+26,ox+11,oy+17,ox+15,oy+20,ox+23,oy+5),fill=(255,193,70),width=2)
  if mode=='wraith' and mat=='steel':
   d.ellipse((ox+7,oy+7,ox+25,oy+25),outline=(255,214,108),width=2);d.ellipse((ox+12,oy+12,ox+20,oy+20),fill=(66,245,229))
  if mode=='dragon' and mat in ('plate','cushion','gloss'):
   for yy in range(3,30,7):
    for xx in range(4+(yy%2)*3,30,8):d.arc((ox+xx-3,oy+yy-2,ox+xx+3,oy+yy+4),180,350,fill=(145,102,178),width=1)

 im.save(path)
studio_palette('soulforge_overseer','forge');studio_palette('totem_wraith','wraith');studio_palette('void_dragonkin','dragon')
