from boss_studio import *
import preview_boss_models as Q
sheet=Image.new('RGB',(1500,1440),'#101220')
for k,(name,yaw,pitch,tone) in enumerate([('soulforge_overseer',-23,9,'#ffb54d'),('totem_wraith',-13,7,'#5df7db'),('void_dragonkin',-36,18,'#d690ff')]):
 model=json.loads((Path(P.MODEL_DIR)/(name+'.json')).read_text());atlas=np.array(Image.open(Path(P.TEX_DIR)/(name+'.png')));accent,title=Q.BOSSES[name];_,_,_,dist,c=Q._fit_views(model)[0]
 w,h=(750,790) if k<2 else (1500,650);panel=Image.new('RGB',(w,h),'#171924');dr=ImageDraw.Draw(panel);col=bytes.fromhex(tone[1:]);cx=w//2;cy=h//2
 for r in range(800,0,-3):
  dr.ellipse((cx-r,cy-r,cx+r,cy+r),fill=tuple(int(v+(.21*j+15)*math.exp(-r*r/110000)) for v,j in zip((18,20,34),col)))
 for i,(a,p) in enumerate([(yaw,pitch),(0,2),(140,16)]):
  im=P.render(model,atlas,accent,a,p,dist,c,size=1850 if not i else 900,studio=True);bb=im.getbbox();assert min(bb[:2])>0 and max(bb[2:])<im.width
  im=im.crop(bb);im.save(out/f'{name}_{i}.png')
  if i:continue
  im.thumbnail((w-56,h-90),Image.Resampling.LANCZOS);x=(w-im.width)//2;y=(h-im.height)//2+18
  shadow=Image.new('L',panel.size);shadow.paste(im.getchannel('A'),(x,y+12));panel.paste((5,4,14),(0,0,w,h),shadow.filter(ImageFilter.GaussianBlur(13)));panel.paste(im,(x,y),im)
  dr.text((26,18),'0'+str(k+1)+'   /   '+title,font=P._font(26),fill=tone)
 panel.save(out/(name+'.png'));sheet.paste(panel,(750 if k==1 else 0,790 if k==2 else 0))
sheet.save(out/'Boss.png')
