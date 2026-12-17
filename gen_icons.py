from PIL import Image
import os
res='android/app/src/main/res'
logo=Image.open('logo.png').convert('RGBA')
dens={'mdpi':48,'hdpi':72,'xhdpi':96,'xxhdpi':144,'xxxhdpi':192}
def put(c,w):
    h=int(logo.height*w/logo.width);l=logo.resize((w,h),Image.LANCZOS)
    c.paste(l,((c.width-w)//2,(c.height-h)//2),l);return c
for d,px in dens.items():
    p=f'{res}/mipmap-{d}';os.makedirs(p,exist_ok=True)
    big=int(px*108/48)
    put(Image.new('RGBA',(big,big),(0,0,0,0)),int(big*.58)).save(f'{p}/ic_launcher_foreground.png')
    leg=put(Image.new('RGBA',(px,px),(0,0,0,255)),int(px*.78))
    leg.save(f'{p}/ic_launcher.png');leg.save(f'{p}/ic_launcher_round.png')
for root,_,fs in os.walk(res):
    for f in fs:
        if f=='splash.png':Image.new('RGB',(480,800),(0,0,0)).save(os.path.join(root,f))
open(f'{res}/values/ic_launcher_background.xml','w').write('<?xml version="1.0" encoding="utf-8"?><resources><color name="ic_launcher_background">#000000</color></resources>')
print('icons ok')
