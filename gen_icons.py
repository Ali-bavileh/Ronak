from PIL import Image
import os
# Ronak icon: orange-gradient play triangle on a very dark background.
BG_HEX='#0A0E12'
res='android/app/src/main/res'
fgs=Image.open('icon_fg.png').convert('RGBA')      # colour triangle, transparent around it
mono=Image.open('icon_mono.png').convert('RGBA')   # white silhouette (Android 13 themed icon)
def fit(src,size,frac,dx=0.0):
    bb=src.getbbox();c=src.crop(bb);h=int(size*frac);w=int(c.width*h/c.height)
    c=c.resize((w,h),Image.LANCZOS);o=Image.new('RGBA',(size,size),(0,0,0,0))
    o.paste(c,((size-w)//2+int(size*dx),(size-h)//2),c);return o
bgc=tuple(int(BG_HEX[i:i+2],16) for i in (1,3,5))+(255,)
dens={'mdpi':48,'hdpi':72,'xhdpi':96,'xxhdpi':144,'xxxhdpi':192}
for d,px in dens.items():
    p=f'{res}/mipmap-{d}';os.makedirs(p,exist_ok=True)
    big=int(px*108/48)
    fit(fgs,big,.34,.012).save(f'{p}/ic_launcher_foreground.png')
    fit(mono,big,.34,.012).save(f'{p}/ic_launcher_monochrome.png')
    leg=Image.new('RGBA',(px,px),bgc);leg.alpha_composite(fit(fgs,px,.34,.012))
    leg.save(f'{p}/ic_launcher.png');leg.save(f'{p}/ic_launcher_round.png')
for root,_,fs in os.walk(res):
    for f in fs:
        if f=='splash.png':Image.new('RGB',(480,800),bgc[:3]).save(os.path.join(root,f))
open(f'{res}/values/ic_launcher_background.xml','w').write(f'<?xml version="1.0" encoding="utf-8"?><resources><color name="ic_launcher_background">{BG_HEX}</color></resources>')
ad=f'{res}/mipmap-anydpi-v26';os.makedirs(ad,exist_ok=True)
x='<?xml version="1.0" encoding="utf-8"?><adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android"><background android:drawable="@color/ic_launcher_background"/><foreground android:drawable="@mipmap/ic_launcher_foreground"/><monochrome android:drawable="@mipmap/ic_launcher_monochrome"/></adaptive-icon>'
open(f'{ad}/ic_launcher.xml','w').write(x);open(f'{ad}/ic_launcher_round.xml','w').write(x)
print('icons ok')
# status-bar icon for the playback notification: white rounded play triangle
dr=f'{res}/drawable';os.makedirs(dr,exist_ok=True)
open(f'{dr}/ic_stat_ronak.xml','w').write('<?xml version="1.0" encoding="utf-8"?><vector xmlns:android="http://schemas.android.com/apk/res/android" android:width="24dp" android:height="24dp" android:viewportWidth="24" android:viewportHeight="24"><path android:fillColor="#FFFFFFFF" android:pathData="M8.2,5.2v13.6c0,0.8 0.9,1.3 1.6,0.9l10.6,-6.8c0.6,-0.4 0.6,-1.3 0,-1.7L9.8,4.3c-0.7,-0.4 -1.6,0.1 -1.6,0.9z"/></vector>')
print('stat icon ok')

def _vec(name,path):
    open(f'{dr}/{name}.xml','w').write('<?xml version="1.0" encoding="utf-8"?><vector xmlns:android="http://schemas.android.com/apk/res/android" android:width="24dp" android:height="24dp" android:viewportWidth="24" android:viewportHeight="24"><path android:fillColor="#FFFFFFFF" android:pathData="'+path+'"/></vector>')
_vec('ic_heart_on','M12,21.35l-1.45,-1.32C5.4,15.36 2,12.28 2,8.5 2,5.42 4.42,3 7.5,3c1.74,0 3.41,0.81 4.5,2.09C13.09,3.81 14.76,3 16.5,3 19.58,3 22,5.42 22,8.5c0,3.78 -3.4,6.86 -8.55,11.54L12,21.35z')
_vec('ic_heart_off','M16.5,3c-1.74,0 -3.41,0.81 -4.5,2.09C10.91,3.81 9.24,3 7.5,3 4.42,3 2,5.42 2,8.5c0,3.78 3.4,6.86 8.55,11.54L12,21.35l1.45,-1.32C18.6,15.36 22,12.28 22,8.5 22,5.42 19.58,3 16.5,3zM12.1,18.55l-0.1,0.1 -0.1,-0.1C7.14,14.24 4,11.39 4,8.5 4,6.5 5.5,5 7.5,5c1.54,0 3.04,0.99 3.57,2.36h1.87C13.46,5.99 14.96,5 16.5,5c2,0 3.5,1.5 3.5,3.5 0,2.89 -3.14,5.74 -7.9,10.05z')
_vec('ic_close_x','M19,6.41L17.59,5 12,10.59 6.41,5 5,6.41 10.59,12 5,17.59 6.41,19 12,13.41 17.59,19 19,17.59 13.41,12z')
print('action icons ok')
