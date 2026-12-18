from PIL import Image
import os
# Ronak icon (scenario A: black triangle with light edge + white R, floating on transparent background)
# BG: 'transparent' (floating) or 'black'. Change this one word if a launcher looks bad.
BG='transparent'
res='android/app/src/main/res'
fgs=Image.open('icon_fg.png').convert('RGBA')      # colour foreground
mono=Image.open('icon_mono.png').convert('RGBA')   # white silhouette, R cut out (Android 13 themed icon)
def fit(src,size,frac):
    bb=src.getbbox();c=src.crop(bb);h=int(size*frac);w=int(c.width*h/c.height)
    c=c.resize((w,h),Image.LANCZOS);o=Image.new('RGBA',(size,size),(0,0,0,0))
    # centre of the visible mass (triangle bbox centre), canvas already shifted for optical balance
    o.paste(c,((size-w)//2,(size-h)//2),c);return o
dens={'mdpi':48,'hdpi':72,'xhdpi':96,'xxhdpi':144,'xxxhdpi':192}
for d,px in dens.items():
    p=f'{res}/mipmap-{d}';os.makedirs(p,exist_ok=True)
    big=int(px*108/48)
    fit(fgs,big,.56).save(f'{p}/ic_launcher_foreground.png')
    fit(mono,big,.56).save(f'{p}/ic_launcher_monochrome.png')
    leg=Image.new('RGBA',(px,px),(0,0,0,255));leg.alpha_composite(fit(mono,px,.66))
    leg.save(f'{p}/ic_launcher.png');leg.save(f'{p}/ic_launcher_round.png')
for root,_,fs in os.walk(res):
    for f in fs:
        if f=='splash.png':Image.new('RGB',(480,800),(0,0,0)).save(os.path.join(root,f))
col='#000000' if BG=='black' else '#00000000'
open(f'{res}/values/ic_launcher_background.xml','w').write(f'<?xml version="1.0" encoding="utf-8"?><resources><color name="ic_launcher_background">{col}</color></resources>')
ad=f'{res}/mipmap-anydpi-v26';os.makedirs(ad,exist_ok=True)
x='<?xml version="1.0" encoding="utf-8"?><adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android"><background android:drawable="@color/ic_launcher_background"/><foreground android:drawable="@mipmap/ic_launcher_foreground"/><monochrome android:drawable="@mipmap/ic_launcher_monochrome"/></adaptive-icon>'
open(f'{ad}/ic_launcher.xml','w').write(x);open(f'{ad}/ic_launcher_round.xml','w').write(x)
print('icons ok')
