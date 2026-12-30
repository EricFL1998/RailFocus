"""Export clean key art directly from the motion project in both social ratios."""
from pathlib import Path
import zipfile,sys
import film as f
import skia as sk
from film import ASSETS, OUT, TEMP, INK, DAY, DUSK, W, R, push, end, text, rect, clip, pic, shadow

# Source time in the main film. Short IDs are also the publication order.
FRAMES=[
    ('01-cover',2.58),
    ('02-just-go',6.12),
    ('03-seat',10.50),
    ('04-reading',12.90),
    ('05-ticket',17.00),
    ('06-focus-ui',23.25),
    ('07-arrival',27.25),
    ('08-wallet',31.55),
    ('09-mileage',34.70),
    ('10-footprint',36.74),
    ('11-calendar',40.75),
    ('12-metal-cards',44.72),
    ('13-year-pass',48.72),
    ('14-next-stop',53.64),
]
cap=[
    None,
    ('说走就走','不用定时长，也不用选终点。',121),
    ('挑个靠窗位','车厢里的 A 座和 F 座都靠窗。',115),
    ('今天读会儿书','选好座位，再挑一个专注场景。',112),
    ('轻点车票，发车','从南京南出发，终点还是个问号。',107),
    ('新版专注界面','暂停就在手边，提前结束要长按。',110),
    ('到站了','停靠时下车，或是再坐一站。',119),
    ('读了 8 分钟','从南京南，到仙林。',115),
    ('数据页换新','轻点「总旅程」，展开铁路足迹。',115),
    ('铁路足迹','走过的路，在地图上连了起来。',117),
    ('旅程月历','颜色越深，那天专注得越久。',120),
    ('会反光的会员卡','轻轻拖动，看看金属光泽的变化。',101),
    None,None,
]
def layers(fn,time,center,newcenter,scale):
    push(540,newcenter,scale,0,540,center)
    fn(time);end()

def compact(i,t):
    # Rearrange the scenery, headline and UI independently, keeping the UI's aspect ratio.
    surf=sk.Surface(1086,1448);f.c=surf.getCanvas()
    c=f.c;c.scale(1086/1080,1086/1080)
    c.clear(0xffcce6db)
    if i in (0,13):
        push(540,1116,1,0,540,1325);f.landscape(2.58,DAY,1325,885,1.03,1.02);end()
        if i==0:
            f.brand(77,85,INK,0xB1E2DD,1.08)
            text('说走就走',68,326,164,INK,900,ls=-3)
            text('这趟专注，会开到哪儿？',79,423,56,INK,590,ls=1)
        else:
            push(540,0)
            shadow(-70,93,140,140,36,10,16,.12)
            c.save();clip(-70,93,140,140,36);pic('ic_launcher.webp',-70,93,140);end()
            text('Rail Focus 3.3',0,365,130,INK,'seguibl','c',-3)
            text('铁道专注   ·   下一站见',0,461,48,INK,650,'c',2);end()
        return surf.makeImageSnapshot()
    tau=next(f.mix(u,v,f.lin(t,a,b)) for (a,u),(b,v) in zip(f.KEYS,f.KEYS[1:]) if t<=b)
    if i not in (4,5,6):
        warm=[0,0,.03,.05,0,0,0,.15,.26,.39,.57,.8,1,0][i]
        push(0,-464)
        f.hills(7+t*.47,warm)
        end()
    if i in (1,2,3):
        layers(f.choice if i==1 else f.seating,tau,1089 if i!=3 else 1072,850,.85 if i!=3 else .81)
    elif i==4:
        push(0,-420)
        f.landscape(1.9,DAY,1630,849,.83,.72)
        end()
        layers(f.boarding,12.18,934,698,.94)
    elif i in (5,6):
        draw_timer=f.ticker
        timer=[]
        f.ticker=lambda *args:timer.append(args)
        try:
            push(0,-251 if i==6 else -264)
            f.ride(tau)
            end()
        finally:
            f.ticker=draw_timer
        push(540,1104 if i==6 else 1135,.964,0,540,1430)
        draw_timer(*timer[0]);end()
        rect(0,0,1080,426,f.grad(0,0,0,426,[0xFFF4DD,0xF2ECE0,0xF2ECE0],[0,.8,1],[1,1,0]))
    elif i==7:
        layers(f.wallet,tau,1144,848,.94)
    elif i==8:
        layers(f.overview,t,1094,822,1.03)
    elif i==9:
        layers(f.overview,t,1094,865,.80)
    elif i==10:
        layers(f.month,tau,1090,861,.838)
    elif i==11:
        layers(f.metallic,t,1079,871,.825)
    elif i==12:
        text('把这一年，收进车票',540,173,97,DUSK[4],900,'c',-2)
        push(540,803,.643,1.9,540,834)
        shadow(0,0,1080,1668,54,23,46,.25,DUSK[4])
        clip(0,0,1080,1668,54);pic('dusk.png',0,0,1080);end()
        return surf.makeImageSnapshot()
    head,sub,size=cap[i]
    f.brand(75,75,INK,0xF9F1E1,.96)
    text(head,69,254,size,INK,900,ls=-1)
    text(sub,76,334,47,INK,560,ls=.5)
    return surf.makeImageSnapshot()

def main():
    f.FULL=True
    original_header,original_hills,original_progress=f.header,f.hills,f.progress
    for dirname in ['vertical','social']:
        folder=OUT/dirname;folder.mkdir(exist_ok=True)
        files=[]
        for i,(slug,t) in enumerate(FRAMES):
            p=folder/(slug+'.png')
            if dirname=='vertical':
                im=f.draw(t,True) if i==0 else f.longcut(t)
            else:
                f.header=f.progress=lambda *a,**kw:None
                def sky(q,warm=0):
                    # Each compact poster supplies its own edge-to-edge background.
                    if not hiding[0]:original_hills(q,warm)
                    hiding[0]=True
                hiding=[False];f.hills=sky
                im=compact(i,t)
            im.save(str(p),sk.kPNG)
            files.append(p)
        f.header,f.hills,f.progress=original_header,original_hills,original_progress
        ratio='3x4' if dirname=='social' else '9x16'
        with zipfile.ZipFile(OUT/f'RailFocus-3.3-{ratio}.zip','w',compression=zipfile.ZIP_STORED) as zf:
            for fp in files:zf.write(fp,arcname=fp.name)
        sheet=sk.Surface(4*216,4*(288 if dirname=='social' else 384))
        canvas=sheet.getCanvas();canvas.clear(0xfff2f2f2)
        for index,path in enumerate(files):
            im=sk.Image.open(str(path));h=288 if dirname=='social' else 384
            canvas.drawImageRect(im,R(index%4*216,index//4*h,215,h-1),f.LINEAR)
        sheet.makeImageSnapshot().save(str(TEMP/f'proof-{ratio}.jpg'),sk.kJPEG,94)
        print(dirname,len(files))
if __name__=='__main__':main()
