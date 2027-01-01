import json, os, math
from PIL import Image, ImageDraw
import random
ROOT=os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
MD=os.path.join(ROOT,'src/main/resources/assets/wheelcha/models/entity')
TD=os.path.join(ROOT,'src/main/resources/assets/wheelcha/textures/entity')
os.makedirs(MD,exist_ok=True);os.makedirs(TD,exist_ok=True)
def box(mat,a,b,**kw):
 d={'type':'box','mat':mat,'from':[min(x,y) for x,y in zip(a,b)],'to':[max(x,y) for x,y in zip(a,b)]};d.update(kw);return d
def cyl(mat,axis,c,r,hw,sides=8):return {'type':'cyl','mat':mat,'axis':axis,'c':list(c),'r':r,'hw':hw,'sides':sides}
def group(n,p):return {'name':n,'parts':p}
def write_model(n,groups):
 with open(os.path.join(MD,n+'.json'),'w',encoding='utf8') as f:json.dump({'format':1,'tile':32,'texture_size':128,'px_per_block':16,'groups':groups},f,separators=(',',':'))
# Forged overseer: broad shoulders, chest plate, horned mask, one arm visibly grips an oversized vertical hammer.
p=[]
# tapered silhouette via layered armor plates
p += [box('darkmetal',(-.48,.32,-.28),(.48,1.42,.28)),box('plate',(-.38,.40,-.36),(.38,1.30,-.29)),box('darkmetal',(-.60,1.10,-.28),(.60,1.52,.26)),box('accent_dk',(-.72,1.18,-.20),(-.48,1.42,.20)),box('accent_dk',(.48,1.18,-.20),(.72,1.42,.20))]
# collar / helmet, distinct face planes
p += [cyl('darkmetal','y',(0,1.60,0),.38,.19,8),box('accent_dk',(-.40,1.68,-.34),(.40,1.94,.24)),box('plate',(-.32,1.70,-.40),(.32,1.88,-.34)),box('darkmetal',(-.34,1.90,-.32),(.34,2.02,.22))]
# mask brow, eyes, slit mouth
p += [box('accent',(-.37,1.86,-.41),(.37,1.92,-.37)),box('gem',(-.24,1.76,-.44),(-.08,1.83,-.40),color='FFB02E',emissive=True),box('gem',(.08,1.76,-.44),(.24,1.83,-.40),color='FFB02E',emissive=True),box('glow',(-.11,1.68,-.44),(.11,1.72,-.40),color='FF6B18',emissive=True)]
# chest molten fissure and belly rivets
p += [box('accent_dk',(-.29,.58,-.40),(.29,1.18,-.35)),box('glow',(-.20,.70,-.43),(-.14,1.08,-.40),color='FF6B18',emissive=True),box('glow',(-.14,.70,-.43),(.15,.76,-.40),color='FF6B18',emissive=True),box('glow',(.15,.76,-.43),(.21,1.02,-.40),color='FF6B18',emissive=True),box('accent_lt',(-.36,.43,-.42),(.36,.49,-.37),color='FFB02E',emissive=True)]
# arms and gauntlet holding hammer on right side
p += [box('darkmetal',(-.78,.55,-.12),(-.54,1.20,.16),rot=[0,0,12],origin=[-.66,1.12,0]),box('darkmetal',(.52,.68,-.10),(.72,1.22,.14),rot=[0,0,-12],origin=[.62,1.15,0]),box('accent_dk',(.50,.70,-.16),(.75,.92,.20)),box('accent_lt',(.55,.74,-.20),(.72,.82,-.16),color='FFB02E',emissive=True)]
# legs / heavy feet
p += [box('darkmetal',(-.38,.05,-.18),(-.08,.38,.18)),box('darkmetal',(.08,.05,-.18),(.38,.38,.18)),box('accent_dk',(-.42,.02,-.30),(-.04,.13,.24)),box('accent_dk',(.04,.02,-.30),(.42,.13,.24))]
h=[]
# handle runs through gauntlet and remains connected to hammer head
h += [box('accent_dk',(.62,.82,-.02),(.76,2.12,.12)),box('steel',(.59,.90,-.06),(.79,1.02,.16)),box('steel',(.59,1.55,-.06),(.79,1.68,.16))]
# massive hammer head, metal end caps and glowing cracks
h += [box('darkmetal',(.34,2.02,-.34),(1.04,2.62,.42)),box('steel',(.26,2.12,-.40),(1.12,2.52,.48)),box('accent_dk',(.28,2.06,-.42),(.38,2.58,.50)),box('accent_dk',(1.00,2.06,-.42),(1.10,2.58,.50)),box('glow',(.48,2.18,-.45),(.55,2.43,-.41),color='FF6B18',emissive=True),box('glow',(.69,2.20,-.45),(.76,2.40,-.41),color='FF6B18',emissive=True),box('glow',(.88,2.16,-.45),(.95,2.46,-.41),color='FF6B18',emissive=True),box('accent_lt',(.44,2.55,-.32),(.94,2.60,.36),color='FFB02E',emissive=True)]
write_model('soulforge_overseer',[group('body',p),group('grip_and_hammer',h)])
# Wraith: recognizable carved idol face, broad cloak panels, bright inset heart.
p=[]
p += [cyl('accent_dk','y',(0,1.25,0),.34,.58,6),box('accent_dk',(-.38,.74,-.25),(.38,1.70,.22)),box('accent',(-.34,.82,-.31),(-.26,1.62,-.25)),box('accent',(.26,.82,-.31),(.34,1.62,-.25))]
# head crown and mask distinct from torso
p += [box('darkmetal',(-.34,1.62,-.30),(.34,2.06,.22)),box('accent_dk',(-.40,1.92,-.34),(.40,2.06,.24)),box('accent_lt',(-.32,2.00,-.14),(-.22,2.34,.04),rot=[0,0,-12],origin=[-.27,2.02,-.05],color='B9FFFF',emissive=True),box('accent_lt',(.22,2.00,-.14),(.32,2.34,.04),rot=[0,0,12],origin=[.27,2.02,-.05],color='B9FFFF',emissive=True),box('gem',(-.23,1.76,-.38),(-.08,1.86,-.33),color='A8FFFF',emissive=True),box('gem',(.08,1.76,-.38),(.23,1.86,-.33),color='A8FFFF',emissive=True)]
# chest framing and suspended soul core
p += [box('accent',(-.28,1.00,-.36),(-.20,1.48,-.31)),box('accent',(.20,1.00,-.36),(.28,1.48,-.31)),box('accent',(-.20,1.42,-.36),(.20,1.50,-.31)),box('accent',(-.20,.98,-.36),(.20,1.06,-.31)),box('gem',(-.15,1.16,-.42),(.15,1.39,-.36),color='6FE8E1',emissive=True),box('accent_dk',(-.22,1.10,-.35),(-.15,1.45,-.31)),box('accent_dk',(.15,1.10,-.35),(.22,1.45,-.31))]
# shoulder talismans and small shards
p += [box('accent_lt',(-.52,1.40,-.12),(-.38,1.62,.02),rot=[0,0,-20],origin=[-.46,1.50,-.05],color='A8FFFF',emissive=True),box('accent_lt',(.38,1.40,-.12),(.52,1.62,.02),rot=[0,0,20],origin=[.46,1.50,-.05],color='A8FFFF',emissive=True)]
r=[]
# broad asymmetric hanging ribbons and tapered wisps
r += [box('accent_dk',(-.68,.38,-.05),(-.48,1.62,.10),rot=[0,0,-15],origin=[-.56,1.54,.02]),box('accent_dk',(.48,.38,-.05),(.68,1.62,.10),rot=[0,0,15],origin=[.56,1.54,.02]),box('accent_lt',(-.66,.55,-.10),(-.60,1.40,-.04),color='82E9E2',emissive=True),box('accent_lt',(.60,.55,-.10),(.66,1.40,-.04),color='82E9E2',emissive=True),box('accent_dk',(-.39,.04,.04),(-.24,.68,.17),rot=[0,0,-18],origin=[-.31,.62,.10]),box('accent_dk',(-.08,.00,.04),(.08,.58,.17),rot=[0,0,2],origin=[0,.55,.10]),box('accent_dk',(.24,.04,.04),(.39,.68,.17),rot=[0,0,18],origin=[.31,.62,.10]),box('gem',(-.68,1.74,.10),(-.52,1.90,.24),color='82E9E2',emissive=True),box('gem',(.52,1.48,.12),(.68,1.64,.26),color='82E9E2',emissive=True)]
write_model('totem_wraith',[group('idol',p),group('ribbons_and_soul_wisps',r)])
# Dragonkin: clear head/body/tail; wings root-connected with segmented membrane silhouette and ivory spurs.
p=[]
p += [cyl('accent_dk','z',(0,1.34,-.22),.34,.60,8),box('accent',(-.29,1.05,-.78),(.29,1.62,-.22)),box('accent_dk',(-.22,1.12,-1.24),(.22,1.52,-.76)),box('accent_dk',(-.20,1.08,-1.56),(.20,1.38,-1.22)),box('accent',(-.24,1.12,-1.42),(.24,1.22,-1.20)),box('accent_lt',(-.12,1.42,-1.20),(-.04,1.70,-.98),rot=[18,0,0],origin=[-.08,1.44,-1.08],color='C77DFF',emissive=True),box('accent_lt',(.04,1.42,-1.20),(.12,1.70,-.98),rot=[18,0,0],origin=[.08,1.44,-1.08],color='C77DFF',emissive=True),box('gem',(-.20,1.28,-1.30),(-.08,1.42,-1.22),color='73E8FF',emissive=True),box('gem',(.08,1.28,-1.30),(.20,1.42,-1.22),color='73E8FF',emissive=True)]
# dorsal spines follow back and neck
for i in range(6):
 z=-.72+i*.30; y=1.60-(i*.035)
 p.append(box('accent_lt',(-.055,y,z-.10),(.055,y+.32,z+.02),rot=[20,0,0],origin=[0,y,z-.06],color='C77DFF',emissive=True))
# tail extends backward in 3 overlapping segments, clearly connected
p += [box('accent_dk',(-.17,1.16,.25),(.17,1.48,.78)),box('accent_dk',(-.14,1.20,.70),(.14,1.42,1.26)),box('accent',(-.10,1.24,1.18),(.10,1.38,1.72)),box('accent_lt',(-.08,1.28,1.64),(.08,1.40,1.96),color='C77DFF',emissive=True)]
left=[];right=[]
# wing roots overlap torso, membrane panels are joined by spars
for side,out in [(-1,left),(1,right)]:
 # shoulder root + outer spar segments
 out += [box('accent_dk',(side*.22,1.38,-.10),(side*.68,1.68,.08),rot=[0,0,side*8],origin=[side*.25,1.48,0]),box('accent_dk',(side*.55,1.40,-.08),(side*1.30,1.58,.08),rot=[0,0,side*14],origin=[side*.62,1.50,0]),box('accent_dk',(side*1.18,1.35,-.06),(side*1.90,1.50,.06),rot=[0,0,side*20],origin=[side*1.20,1.44,0])]
 # membrane is subdivided into three overlapping panels, no disconnected floating chunks
 out += [box('accent',(side*.46,1.22,-.02),(side*.96,1.48,.04),rot=[0,0,side*8],origin=[side*.48,1.42,0]),box('accent',(side*.88,1.18,-.01),(side*1.42,1.40,.05),rot=[0,0,side*15],origin=[side*.90,1.38,0]),box('accent',(side*1.32,1.13,-.01),(side*1.84,1.34,.05),rot=[0,0,side*20],origin=[side*1.34,1.32,0])]
 # ivory leading-edge bone spurs
 for j in range(3):
  x=side*(.55+j*.43); y=1.52-j*.055
  out.append(box('white',(x-.045,y,-.04),(x+.045,y+.28,.04),rot=[0,0,side*(12+j*4)],origin=[x,y,0]))
 # violet crystal at each wing root
 out.append(box('gem',(side*.38,1.42,-.16),(side*.52,1.56,-.08),color='73E8FF',emissive=True))
write_model('void_dragonkin',[group('body_and_tail',p),group('left_wing',left),group('right_wing',right)])
# 4x4 pixel-art atlases with clear material families and visible hand-placed marks
random.seed(44)
def atlas(name, colors, style):
 im=Image.new('RGB',(128,128)); d=ImageDraw.Draw(im)
 for i,c in enumerate(colors):
  ox=(i%4)*32;oy=(i//4)*32
  for y in range(32):
   for x in range(32):
    n=random.randint(-8,8);im.putpixel((ox+x,oy+y),tuple(max(0,min(255,v+n)) for v in c))
  d=ImageDraw.Draw(im)
  if style=='iron':
   if i in (0,2,3,4,8,12,14):
    for k in range(7):
     x=ox+random.randint(2,29);y=oy+random.randint(2,29);d.line((x,y,x+random.randint(-3,3),y+random.randint(3,8)),fill=tuple(max(0,v-20) for v in c),width=1)
   if i in (5,7,11,15):
    for y in range(4,32,8):d.line((ox+3,oy+y,ox+14,oy+y-3,ox+18,oy+y+2,ox+28,oy+y-2),fill=(255,207,103),width=2)
  elif style=='jade':
   if i in (0,1,2,3,6,9,12,13,14):
    for y in range(5,30,7):d.line((ox+2,oy+y,ox+29,oy+y),fill=tuple(min(255,v+18) for v in c),width=1)
   if i in (8,11,15):
    d.polygon([(ox+16,oy+3),(ox+28,oy+16),(ox+16,oy+29),(ox+4,oy+16)],fill=(166,255,244),outline=(225,255,252))
  else:
   if i in (0,1,2,3,4,5,8,9,10,13,14,15):
    for y in range(4,30,7):
     for x in range(4+(y%2)*3,30,9):d.arc((ox+x-3,oy+y-2,ox+x+3,oy+y+3),180,350,fill=tuple(min(255,v+24) for v in c),width=1)
   if i in (7,11):
    for k in range(5):
     x=ox+7+k*5;d.polygon([(x,oy+4),(x+3,oy+13),(x+1,oy+25),(x-2,oy+14)],fill=(220,209,231))
 im.save(os.path.join(TD,name+'.png'))
atlas('soulforge_overseer',[(48,51,57),(165,79,25),(34,31,30),(59,56,52),(132,137,143),(247,101,20),(102,49,22),(236,170,49),(205,203,197),(100,66,42),(87,48,25),(255,190,67),(29,28,32),(182,83,22),(72,77,82),(226,194,121)],'iron')
atlas('totem_wraith',[(77,111,108),(59,91,90),(39,60,62),(68,116,111),(83,90,92),(28,37,40),(51,79,80),(92,153,147),(189,252,246),(65,122,119),(37,49,52),(126,212,205),(43,65,68),(79,126,122),(53,96,94),(171,242,233)],'jade')
atlas('void_dragonkin',[(54,39,75),(111,66,143),(39,31,54),(62,46,72),(89,66,105),(73,49,95),(80,65,78),(178,157,188),(76,57,108),(110,78,139),(58,47,72),(198,166,216),(222,215,197),(92,68,116),(45,37,58),(122,91,151)],'scale')
print('models and pixel atlases written')
