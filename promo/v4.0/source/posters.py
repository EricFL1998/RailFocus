"""Export all fourteen posters, with publication archives and contact sheets."""
import zipfile
from film import draw, sk, g, R, OUT, TEMP
from story import SCENES, STILLS
from reels import prepare

def export():
    prepare()
    for ratio,folder,h in [('9x16','vertical',448),('3x4','social',336)]:
        directory=OUT/folder
        directory.mkdir(exist_ok=True)
        sheet=sk.Surface(4*256+8,4*(h+4)+8)
        canvas=sheet.getCanvas()
        canvas.clear(0xFFF6F2E9)
        with zipfile.ZipFile(OUT/f'RailFocus-4.0-{ratio}.zip','w') as archive:
            for i,(time,scene) in enumerate(zip(STILLS,SCENES)):
                im=draw(time,poster=True,compact=folder=='social')
                name=f'{i+1:02d}-{scene[0]}.png'
                dst=directory/name
                im.save(str(dst),sk.kPNG)
                if i==0 and folder=='vertical':im.save(str(OUT/'RailFocus-4.0-Cover.png'),sk.kPNG)
                archive.write(dst,name)
                canvas.drawImageRect(im,R(8+i%4*256,8+i//4*(h+4),252,h),g.LINEAR)
        sheet.makeImageSnapshot().save(str(TEMP/f'proof-{ratio}.jpg'),sk.kJPEG,95)
        print(folder,len(SCENES),flush=True)
if __name__=='__main__':export()
