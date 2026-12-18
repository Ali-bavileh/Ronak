from PIL import Image
import os
# Ronak icon. BG: 'transparent' (test) or 'black' (safe fallback). Change this one word if needed.
BG='transparent'
res='android/app/src/main/res'
src=Image.open('icon_fg.png').convert('RGBA')   # white triangle, R cut out (alpha)
def fg(size,h_frac,shift=.05):
    h=int(size*h_frac);w=int(src.width*h/src.height)
    s=src.resize((w,h),Image.LANCZOS)
    c=Image.new('RGBA',(size,size),(0,0,0,0))
    c.paste(s,((size-w)//2+int(size*shift*h_frac),(size-h)//2),s);return c
dens={'mdpi':48,'hdpi':72,'xhdpi':96,'xxhdpi':144,'xxxhdpi':192}
for d,px in dens.items():
    p=f'{res}/mipmap-{d}';os.makedirs(p,exist_ok=True)
    big=int(px*108/48)
    f=fg(big,.50)
    f.save(f'{p}/ic_launcher_foreground.png')
    f.save(f'{p}/ic_launcher_monochrome.png')
    leg=Image.new('RGBA',(px,px),(0,0,0,255));leg.alpha_composite(fg(px,.62,.04))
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
