"""Rail Focus 3.3 · 说走就走 | 54 s and 30 s portrait motion design.
All coordinates are in the 1080x1920 master frame. Time is in seconds.
"""
from pathlib import Path
from math import sin,cos,pi,sqrt,exp,floor
from functools import lru_cache
import sys,os,subprocess,shutil,random
SRC=Path(__file__).resolve().parent
ASSETS=SRC/'assets'
OUT=SRC.parent
TEMP=SRC.parents[2]/'build'/'film33'
sys.path.insert(0,str(TEMP/'lib'))
import skia as sk
import numpy as np
W,H,FPS=1080,1920,30
FULL=False
R=sk.Rect.MakeXYWH
AA=sk.Paint(AntiAlias=True)
LINEAR=sk.SamplingOptions(sk.FilterMode.kLinear)
def clamp(t):return max(0,min(t,1))
def lin(t,a,b):return clamp((t-a)/(b-a))
def ease(t,a=0,b=1):
    u=lin(t,a,b)
    return u*u*(3-2*u)
def out(t,a=0,b=1):return 1-(1-lin(t,a,b))**3
def pop(t,a=0,b=1,amount=1.35):
    v=lin(t,a,b)-1
    return 1+v*v*((amount+1)*v+amount)
def mix(a,b,f):return a+(b-a)*f
def blend(a,b,f):
    return sum(round(mix((a>>i)&255,(b>>i)&255,f))<<i for i in (0,8,16))
def color(v,alpha=1):
    return (round(clamp(alpha)*255)<<24)|v
def fill(v,a=1):
    if isinstance(v,sk.Paint):return v
    return sk.Paint(AntiAlias=True,Color=color(v,a))
def grad(x,y,x2,y2,colors,pos=None,alpha=None):
    cs=[color(col,alpha[i] if alpha else 1) for i,col in enumerate(colors)]
    return sk.Paint(AntiAlias=True,Shader=sk.GradientShader.MakeLinear([(x,y),(x2,y2)],cs,pos))
def glow(x,y,r,v,a):
    p=sk.Paint(Shader=sk.GradientShader.MakeRadial((x,y),r,[color(v,a),color(v,0)]))
    c.drawRect(R(x-r,y-r,r*2,r*2),p)
def rect(x,y,w,h,v,r=0,a=1):
    p=fill(v,a)
    if r:c.drawRoundRect(R(x,y,w,h),r,r,p)
    else:c.drawRect(R(x,y,w,h),p)
def circle(x,y,r,v,a=1):c.drawCircle(x,y,r,fill(v,a))
def path(data,v,a=1,width=0):
    p=sk.Path().moveTo(*data[0])
    for i in data[1:]:
        if len(i)==2:p.lineTo(*i)
        elif len(i)==4:p.quadTo(*i)
        else:p.cubicTo(*i)
    b=fill(v,a)
    if width:
        b.setStyle(sk.Paint.kStroke_Style);b.setStrokeWidth(width);b.setStrokeCap(sk.Paint.kRound_Cap);b.setStrokeJoin(sk.Paint.kRound_Join)
    else:p.close()
    c.drawPath(p,b)
def line(x,y,x2,y2,v,w=2,a=1):
    p=fill(v,a);p.setStrokeCap(sk.Paint.kRound_Cap);p.setStrokeWidth(w)
    c.drawLine(x,y,x2,y2,p)
def shadow(x,y,w,h,r,dy=18,blur=26,a=.16,v=0x0B3732):
    p=sk.Paint(AntiAlias=True,Color=color(v,a),MaskFilter=sk.MaskFilter.MakeBlur(sk.kNormal_BlurStyle,blur))
    c.drawRoundRect(R(x,y+dy,w,h),r,r,p)
def clip(x,y,w,h,r):
    c.clipRRect(sk.RRect.MakeRectXY(R(x,y,w,h),r,r),doAntiAlias=True)
def push(x=0,y=0,z=1,rot=0,cx=0,cy=0):
    c.save();c.translate(x,y)
    if rot:c.rotate(rot)
    c.scale(z,z);c.translate(-cx,-cy)
def end():c.restore()
@lru_cache(None)
def img(name):return sk.Image.open(str(ASSETS/name)).makeRasterImage()
def pic(name,x,y,w,h=None,src=None,a=1):
    im=img(name)
    if src is None:src=(0,0,im.width(),im.height())
    if h is None:h=w*src[3]/src[2]
    p=sk.Paint(AntiAlias=True,Alphaf=clamp(a))
    c.drawImageRect(im,R(*src),R(x,y,w,h),LINEAR,p)
@lru_cache(None)
def face(weight):
    base=Path(os.environ.get("WINDIR","C:/Windows"))/'Fonts'
    if isinstance(weight,str):return sk.Typeface.MakeFromFile(str(base/(weight+'.ttf')))
    f=sk.Typeface.MakeFromFile(str(base/'NotoSansSC-VF.ttf'))
    v=sk.FontArguments.VariationPosition
    coords=v.Coordinates([v.Coordinate(0x77676874,weight)])
    return f.makeClone(sk.FontArguments().setVariationDesignPosition(v(coords)))
@lru_cache(None)
def font(size,wt):
    f=sk.Font(face(wt),size)
    f.setSubpixel(True);f.setLinearMetrics(True);f.setHinting(sk.FontHinting.kNone);f.setEdging(sk.Font.Edging.kAntiAlias)
    return f
def tw(s,size,wt,ls=0):return font(size,wt).measureText(s)+ls*(len(s)-1)
def text(s,x,y,size,v,wt=700,align='l',ls=0,a=1):
    if a<=0:return
    f=font(size,wt);paint=fill(v,a)
    if align!='l':x-=tw(s,size,wt,ls)*(.5 if align=='c' else 1)
    if ls:
        for ch in s:
            c.drawString(ch,x,y,f,paint)
            x+=f.measureText(ch)+ls
    else:c.drawString(s,x,y,f,paint)
def typein(s,x,y,size,v,t,start,wt=900,ls=0,dt=.05,duration=.44):
    for i,ch in enumerate(s):
        delay=start+dt*i
        p=pop(t,delay,delay+duration,.84)
        text(ch,x,y+size*.55*(1-p),size,v,wt,a=ease(t,delay,delay+.22))
        x+=tw(ch,size,wt)+ls
def glyph(x,y,size,v,bg):
    push(x,y,size/72)
    path([(0,0),(42,0),(49,0,53,5),(68,20),(77,30,70,41,60,41),(0,41)],v)
    for u in (5,23):rect(u,9,13,14,bg,3)
    path([(41,13),(41,9,45,9),(49,9),(51,9,53,11),(62,21),(64,23,60,23),(44,23),(41,23,41,19)],bg)
    rect(0,46,72,4,v,2)
    end()
INK=0x103F3D
PAPER=0xFFF9EA
ORANGE=0xEE6939
def brand(x,y,v=INK,bg=0xC4E9DD,scale=1,version=True):
    push(x,y,scale)
    glyph(0,0,57,v,bg)
    text('RAIL FOCUS',77,30,32,v,'seguibl',ls=3)
    if version:
        rect(324,-3,85,44,v,24)
        text('3.3',366,29,28,bg,'seguibl','c')
    end()
def cloud(x,y,z,a=.63):
    push(x,y,z)
    path([(0,0),(30,-9,61,-9),(74,-26,104,-31,131,-13),(150,-18,172,-14,181,-9),(222,-8,258,0)],0xFFFCF2,a)
    end()
def birds(t,x,y,v=INK,z=1):
    for i,(dx,dy,s) in enumerate([(0,0,1),(-56,41,.78),(61,21,.66)]):
        xx=x+(dx+33*t)*z; yy=y+(dy-9*t+2.5*sin(i+4*t))*z
        push(xx,yy,z*s,-9)
        r=sin(t*5.9+i*.8)
        path([(-18,-6-8*r),(-7,-8-5*r,-3,-3,0,5),(3,-4,9,-8-5*r,19,-5-9*r)],v,.8,3.5)
        end()
def fir(x,y,h,v):
    push(x,y,h/100)
    path([(0,-100),(-14,-56),(-8,-60),(-22,-23),(-13,-27),(-26,0),(25,0),(12,-26),(20,-23),(8,-59),(13,-55)],v)
    end()
def train(x,y,z=1,accent=ORANGE,light=0xFFE2AE):
    # Nose is the origin on the rails. Bogies, glass, passenger windows and catenary shoe.
    push(x,y,z)
    glass=0x143549
    rect(-2220,-24,2106,24,0x142F39,10)
    path([(-2200,-128),(-302,-128),(-185,-128,-165,-84,-62,-58),(-7,-44,7,-28,-4,-20),(-12,-12,-52,-11,-77,-11),(-2200,-11)],grad(0,-128,0,-10,[0xFFFFFC,0xFFFEF2,0xD3E4DF],[0,.75,1]))
    path([(-274,-125),(-183,-122,-153,-80,-80,-63),(-124,-63),(-175,-67,-224,-93,-274,-125)],glass)
    path([(-244,-117),(-185,-106,-160,-82,-125,-74),(-154,-76),(-190,-86,-221,-99,-244,-117)],0x64969F,.87)
    path([(-2200,-52),(-485,-52),(-309,-52,-160,-13,-21,-33),(-67,-9,-265,-28,-340,-32),(-473,-39),(-2200,-39)],accent)
    path([(-62,-50),(-21,-44,-14,-35,-39,-39),(-79,-49)],glass)
    line(-55,-46,-30,-41,light,4)
    for k in range(4):
        u=-728-492*k
        rect(u,-125,13,114,glass)
        rect(u+2,-113,2,95,0x547579)
        rect(u+23,-111,46,94,0x779EA8,8,.26)
        rect(u+32,-104,25,44,glass,6)
        rect(u+79,-106,357,47,glass,13)
        for j in range(7):
            dx=u+91+49*j
            rect(dx,-99,39,32,grad(0,-99,0,-67,[0x528094,0x8DB4BA]) if (j+k)%5 else light,6)
            path([(dx+4,-72),(dx+29,-98),(dx+36,-98),(dx+11,-72)],0xFFFFFF,.17)
        rect(u+449,-105,20,42,glass,4)
        line(u+38,-127,u+384,-127,0xDDE6E4,4)
    path([(-796,-127),(-853,-160),(-777,-187)],glass,1,5)
    line(-811,-187,-751,-187,glass,6)
    end()


DAY=(0xA8E0DB,0xFFF0C5,0x85B9AB,0x338477,INK,ORANGE)
DUSK=(0xFBBEAA,0xFFE096,0xE39975,0x99546A,0x482C48,0xEB593D)
def landscape(t,colors=DAY,rail=1320,nose=800,scale=1,speed=1):
    sky,haze,ridge,forest,ink,accent=colors
    q=t*speed
    rect(0,0,W,H,grad(0,0,0,rail-72,[sky,blend(sky,haze,.35),haze],[0,.59,1]))
    glow(811,rail-443,532,haze,.82)
    for x,y,z in [(-118,-544,1.65),(812,-673,1.54),(317,-445,.65),(980,-368,1),(-137,-352,1.48)]:
        cloud(x-10*q,rail+y,z,.76)
    birds(t,456,rail-566+max(0,t-3)*7,ink,1.15)
    push(-16*q,rail)
    path([(-100,-160),(204,-374),(306,-305),(405,-347),(490,-311),(720,-485),(785,-426),(815,-437),(1085,-248),(1405,-369),(1440,55),(-100,55)],blend(haze,ridge,.68))
    path([(720,-485),(639,-372),(711,-413),(735,-375),(760,-398),(856,-341),(815,-437),(785,-426)],haze,.94)
    path([(720,-485),(649,-381),(544,-290),(608,-392)],haze,.43)
    path([(204,-374),(125,-310),(177,-320),(197,-308),(214,-337),(250,-341)],haze,.95)
    end()
    push(-36*q,rail)
    path([(-110,-438),(41,-371),(136,-389),(364,-256),(411,-272),(540,-240),(835,-340),(906,-310),(1130,-415),(1198,-378),(1450,-436),(1450,70),(-110,70)],grad(0,-390,0,-40,[ridge,blend(haze,ridge,.52)]))
    path([(835,-340),(769,-276),(688,-234),(612,-231)],haze,.25)
    path([(-50,-315),(192,-297,305,-123,563,-117),(760,-113,947,-292,1115,-280),(1197,-273,1384,-246,1450,-226),(1450,52),(-50,52)],grad(0,-310,0,0,[forest,blend(forest,ridge,.60)]))
    for i in range(39):
        xx=4+i*35;hh=27+19*sin(i*51)
        fir(xx,-184-81*cos(xx/184)+hh*.76,hh,blend(forest,ridge,.22))
    end()
    # Reservoir and reflections.
    rect(0,rail-45,W,720,grad(0,rail-45,0,rail+540,[haze,blend(ridge,haze,.45),ridge]))
    for i in range(58):
        x=(i*743-50*q)%1320-133;y=rail+34+i*79%433
        line(x,y,x+12+(i*37%118),y,0xFFFBDF,2+i%4,.5+.24*sin(i*11+2*t))
    push(0,rail)
    for i in range(-1,6):
        x=i*360+92-(q*116)%360
        path([(x-53,32),(x+53,32),(x+23,83),(x+23,710),(x-23,710),(x-23,83)],ink)
        rect(x+9,83,14,620,0xFFFFFF,a=.23)
        path([(x+9,83),(x+23,83),(x+53,32),(x+42,32)],0xFFFFFF,.14)
    rect(0,0,1080,38,ink);rect(0,7,1080,7,ridge,a=.82)
    line(0,-187*scale,1080,-187*scale,ink,2.8,.75)
    for i in range(-1,5):
        x=i*508+146-(q*116)%508
        line(x,-226*scale,x,0,ink,8)
        line(x,-214*scale,x+75,-187*scale,ink,4)
        line(x,-187*scale,x+85,-187*scale,ink,5)
    train(nose,0,scale,accent)
    end()
    # Closer ridges drift faster than the distant tree line.
    for layer in [0,1]:
        period=1098
        col=blend(forest,ink,.15) if not layer else ink
        phase=q*(133 if layer==0 else 218)
        points=[]
        for i in range(-1,41):
            x=i*34-(phase%34)
            a=i+floor(phase/34)
            y=rail+405+52*layer+65*sin((a-6)*.23+layer*1.62)+48*sin(a*.36+layer)
            points.append((x,y))
            h=98+86*(1+sin(a*22.9))*.5+(52 if layer else 0)
            fir(x,y+10,h,col)
        path([(-102,2140),*points,(1460,2140)],col)
    for i in range(11):
        x=i*162-(q*352%162)-77
        idx=i+floor(q*352/162)
        fir(x,rail+674,224+145*(1+sin(idx*13.2))*.5,blend(ink,0x071D27,.39))

def opening(t,still=False):
    landscape(t,DAY,1325+26*exp(-1.5*t),154+223*t+159*out(t,0,1.6),1.03,1.02)
    push(80,0)
    brand(0,183)
    if still:
        text('说走就走',-6,475,172,INK,900,ls=-4)
        text('这趟专注，会开到哪儿？',2,580,59,INK,600,ls=1)
    else:
        typein('这趟专注，',-5,430,132,INK,t,-.2,900,-2,.068,.52)
        typein('会开到哪儿',-5,599,143,INK,t,.51,900,-2,.076,.54)
        v=pop(t,1.02,1.56,1.65)
        if v>0:
            push(771,546,v,12*(1-v))
            text('？',0,55,146,0xBD481F,900,'c')
            end()
    end()
def lockup(t):
    q=t-26

    push(540,0)
    z=pop(q,0,.58,1.22)
    if z>0:
        push(0,293,z,-12*(1-z))
        shadow(-88,-88,176,176,49,12,15,.11)
        clip(-88,-88,176,176,46)
        pic('ic_launcher.webp',-88,-88,176)
        end()
    x=out(q,.1,.66)
    text('Rail Focus 3.3',0,563+(1-x)*72,132,INK,'seguibl','c',-3,x)
    text('铁道专注   ·   下一站见',0,677+45*(1-out(q,.53,1.02)),53,INK,650,'c',2,ease(q,.53,1.02))
    end()
def progress(t):
    v=INK
    bg=blend(0xCEE9E1,0xA8E0DB,ease(t,10.56,10.91))
    bg=blend(bg,0xFFF2DB,ease(t,12.92,13.16))
    bg=blend(bg,0xCEE9E1,ease(t,18.47,18.78))
    bg=blend(bg,0xFFDBBE,ease(t,19.3,23.48))
    brand(78,150,v,bg,.93)
    # A tiny station diagram advances with the story.
    stops=[759,816,873,930,987]
    line(stops[0],169,stops[-1],169,v,4,.23)
    pos=stops[0]+sum(57*ease(t,at,at+.51) for at in (6.97,10.5,12.83,18.35))
    if pos>759:line(stops[0],169,pos,169,v,4)
    for i,x in enumerate(stops):
        circle(x,169,7,v,1 if x<=pos else .36)
    circle(pos,169,13,ORANGE)
def header(t,start,title,sub,big=111):
    q=t-start
    v=INK
    typein(title,72,371,big,v,q,.015,900,-2,.035,.46)
    f=out(q,.24,.71)
    text(sub,79,467+24*(1-f),47,v,560,ls=1,a=f)
def hills(t,a=0):
    sky,base,ridge,ink=[blend(i,j,a) for i,j in zip((0xCEE9E1,0xFAF5DE,0x9AC6B3,0x549387),(0xFFDBBE,0xFFEAC1,0xE89F82,0xA65568))]
    rect(0,0,W,H,grad(0,0,0,1400,[sky,base]))
    glow(887,558,537,base,.64)
    q=t-4
    cloud(871-q*11,536,1.29,.69)
    cloud(-80-q*14,784,1.42)
    cloud(924-q*13,1034,1.25)
    push(-(q*26)%550,0)
    path([(-120,1416),(266,1603),(496,1478),(795,1640),(1012,1387),(1138,1492),(1242,1466),(1567,1626),(1818,1426),(1818,1950),(-120,1950)],ridge,.72)
    path([(1012,1387),(941,1520),(1012,1452),(1048,1491),(1079,1472)],base)
    end()
    path([(-20,1475+33*cos(t*.7)),(401,1720,642,1810,1100,1444+47*sin(t*.7)),(1100,1920),(-20,1920)],ridge)
    path([(0,1680+26*sin(t)),(324,1791,628,1860,1080,1647+35*cos(t*.75)),(1080,1920),(0,1920)],ink,.91)
    for i in range(27):
        x=i*48-((t*74)%48)
        idx=i+floor(t*74/48)
        h=140+47*sin(idx*4)+64*cos(idx*1.45)+max(0,abs(x-540)-226)*.31
        fir(x,1960,h,blend(ink,INK,.3))
def touch(x,y,t,at,r=90,v=0x2D7936):
    p=lin(t,at-.16,at+.4)
    if 0<p<1:
        circle(x,y,r*(.18+out(p)*.83),v,.26*(1-p))
        radius=r*(.25+.73*out(p))
        b=fill(v,.89*(1-p));b.setStyle(sk.Paint.kStroke_Style);b.setStrokeWidth(8*(1-p)+2)
        c.drawCircle(x,y,radius,b)
        circle(x,y,24*(1-ease(p,.22,.6)),0xFFFFFF,.8)
def choice(t):
    q=t-4
    leave=ease(t,6.95,7.35)
    push(-1090*leave,0)
    if FULL and t>5.58:
        header(t,3.92,'说走就走','',big=130)
        p=ease(t,5.58,5.89)
        text('不用定时长，也不用选终点。',79,467-p*28,47,INK,560,ls=1,a=1-p)
        text('在 15 分钟档，选中「???」。',79,467+(1-p)*28,47,INK,560,ls=1,a=p)
    else:
        header(t,3.92,'说走就走','不用定时长，也不用选终点。',big=130)
    # Animate the original destination carousel, then bring the unknown card forward.
    z=pop(q,0,.74,.7)
    push(540,1094+930*(1-z),.955+.047*z+.009*q,3.3*(1-z),452,500)
    shadow(0,0,904,1000,78,25,40,.23)
    c.save();clip(0,0,904,1000,78)
    pic('justgo.png',0,0,904,1000,(0,1516,1440,1593))
    a=ease(q,1,1.46)*(1-ease(q,2.12,2.57))
    if a>0:
        rect(0,0,904,1000,0x20392A,a=.24*a)
    end()
    if a>0:
        push(443,710-130*a,1+1.23*a,-4*a,103.6,109)
        shadow(0,0,207.2,218,56,8,13,.22*a)
        clip(0,0,207.2,218,56)
        pic('justgo.png',0,0,207.2,218,(542,2473,328,345))
        end()
    touch(457,910,t,6.89,86,0xAFEDB4)
    end();end()

def seating(t):
    q=t-7.18
    enter=ease(t,6.95,7.35)
    leave=ease(t,10.44,10.90)
    push(1090*(1-enter),-1760*leave)
    header(t,7.12,'挑个靠窗位','今天，就在车上读会儿书。',big=121)
    px=pop(q,1.46,1.99,1)
    z=1.032+.027*sin(q*.86)-.036*px
    push(540,1100+52*px,z,0,432,475)
    shadow(0,0,864,950,78,24,36,.18)
    c.save();clip(0,0,864,950,78)
    pic('seat.png',0,0,864,950,(0,1520,1440,1583))
    if px>0:pic('selected.png',434,524,339,101,(724,2393,565,168),min(1,px*1.8))
    end()
    if px>0:
        push(432,164+110*(1-px),px,0,389.4,306)
        shadow(0,0,778.8,612,62,23,24,.2)
        clip(0,0,778.8,612,62)
        pic('selected.png',0,0,778.8,612,(71,1284,1298,1020))
        end()
    touch(671,578,t,8.57,90)
    touch(602,250,t,10.36,90)
    end();end()

def boarding(t):
    q=t-10.68
    header(t,10.82,'轻点车票，发车','从南京南出发，终点还是个问号。',big=108)
    p=pop(q,0,.8,.82)
    hit=lin(q,1.74,2.08)
    z=.87+.13*p+.027*q-.078*sin(hit*pi)
    push(540,961+1330*(1-p)-15*q+16*sin(hit*pi),z,9*(1-p)-4+q*1.14,444,289)
    shadow(0,0,888,578,52,37,37,.21)
    clip(0,0,888,578,52)
    pic('checkin.png',0,0,888,578,(87,1189,1266,822))
    touch(448,381,t,12.58,110)
    end()
def boarding_bg(t):
    landscape(t-10.64,DAY,1633,2+376*(t-10.64),.73,.79)
def page(t):
    hills(t)
    if t>10.36:
        c.save();c.clipRect(R(0,H*(1-ease(t,10.36,10.94)),W,H))
        boarding_bg(t);end()
    if t<7.35:choice(t)
    if 6.95<t<10.9:
        c.save();c.clipRect(R(0,219,W,H));seating(t);end()
    if t>=10.68:boarding(t)


# Coordinates follow the filmed 3.3 Nanjing South to Xianlin leg.
ROUTE=[(40,1190),(63,1186),(117,1148),(282,1057),(423,862),(556,743),(568,710),(585,573),(510,415),(500,361),(516,332),(622,265)]
dist=[0.]
for p0,p1 in zip(ROUTE,ROUTE[1:]):
    dist.append(dist[-1]+sqrt((p1[0]-p0[0])**2+(p1[1]-p0[1])**2))
def follow(f):
    d=f*dist[-1]
    for i in range(1,len(ROUTE)):
        if d<=dist[i]:
            k=lin(d,dist[i-1],dist[i])
            return tuple(mix(x,y,k) for x,y in zip(ROUTE[i-1],ROUTE[i]))
    return ROUTE[-1]
def ticker(t,f,dwell):
    # Use the original app's controls. Only the counter and moving wave are time-compressed.
    w=925
    z=pop(t,12.93,13.58,1.03)
    push(540,1430+(1-z)*587+18*(1-dwell),w/660*(1+.018*dwell),0,330,140)
    h=279+51*dwell
    shadow(0,0,660,h,56,12,22,.19)
    c.save();clip(0,0,660,h,55)
    rect(0,0,660,h,0xFFFFFF)
    pic('riding.png',0,0,660,279,(60,2513,1320,558))
    rect(9,86,358,117,0xffffff)
    rect(12,210,640,48,0xffffff)
    n=round(482*f)
    value=f'{n//60:02d}:{n%60:02d}'
    for i,ch in enumerate(value):
        text(ch,(67,135,188,240,308)[i],181,111 if ch!=':' else 104,0x191D19 if ch!=':' else 0x5A6059,900,'c')
    line(37,238,623,238,0xDCE1DB,8)
    g=0x2D7B35 if n<345 else 0xF49D28
    length=7+578*f
    path([(37+j,238+4.4*sin(j*.145-7*t)) for j in range(0,int(length),3)],g,1,8)
    if dwell>0:
        pic('arrival.png',0,0,660,330,(60,2410,1320,660),ease(dwell,0,.84))
    end()
    if dwell>.9:touch(562,144,t,18.22,68,0xABE3B6)
    end()
def ride(t):
    n=lin(t,13.15,16.22)
    f=.19*n+.81*ease(n)
    dwell=ease(t,16.18,16.49)
    x,y=follow(f)
    # Map is a continuous move with a single camera, following the original route.
    s=1.82-.266*f+.116*ease(t,16.1,18.61)
    camx=mix(-12,1080-720*s+12,f)
    camy=mix(1144,776,f)-y*s
    rect(0,0,W,H,0xF2ECE0)
    push(camx,camy,s)
    pic('riding.png',0,151,720,1101,(0,302,1440,2202))
    pic('midway.png',0,1112,135,135,(0,2224,270,270))
    circle(40,1190,10,0xFFFFFF)
    circle(40,1190,6,0x317B36)
    # The marker stays glued to the railway at bends.
    shadow(x-21,y-21,42,42,21,2,5,.25)
    circle(x,y,23,0x2C8030)
    circle(x,y,19.8,0xFFFFF6)
    from math import atan2,degrees
    a,b=follow(max(0,f-.025));u,v=follow(min(1,f+.025))
    push(x,y,1,degrees(atan2(v-b,u-a)))
    path([(-10,-10),(14,0),(-10,10),(-5,0)],0x2C8030);end()
    end()
    rect(0,0,W,691,grad(0,0,0,691,[0xFFF3D9,0xF2ECE0,0xF4EFE3],[0,.87,1],[1,1,0]))
    if f>.78:
        push(camx,camy,s)
        a=ease(f,.78,.99)
        c.save();clip(568,159,108.6,47,24)
        pic('riding.png',560,152,124,58,(1120,304,248,116),a)
        end()
        end()
    rect(0,1180,W,740,grad(0,1180,0,1920,[0xF2ECE0,0xF2ECE0,0xF5E6CA],[0,.14,1],[0,1,1]))
    if t<16.23:
        push(-1100*ease(t,15.98,16.23),0)
        if FULL and t<14.75:
            push(-1080*ease(t,14.53,14.75),0)
            header(t,12.97,'专注，正计时','你读你的书，列车往前开。',big=113)
            end()
        if not FULL or t>14.53:
            push(1080*(1-ease(t,14.53,14.75)) if FULL else 0,0)
            header(t,14.45 if FULL else 12.97,'新版专注界面','暂停就在手边，提前结束要长按。' if FULL else '正计时旁，可暂停或长按结束。',big=111)
            end()
        end()
    if t>=15.98:
        push(1100*(1-ease(t,15.98,16.23)),0)
        header(t,16.02,'到站了','停靠时下车，或是再坐一站。',big=129)
        end()
    ticker(t,f,dwell)
    if FULL:
        p=ease(t,14.84,15.09)*(1-ease(t,15.58,15.86))
        if p>0:
            push(788-248*p,1447-521*p,1.396*(1+p*.72),-2*p,122,52)
            shadow(-14,-14,273,134,32,8,17,.27*p)
            clip(-14,-14,273,134,32)
            pic('riding.png',-14,-14,273,134,(798,2666,546,268))
            end()
def wallet(t):
    q=t-18.48
    header(t,18.41,'读了 8 分钟','从南京南，到仙林。',big=122)
    p=pop(q,-.08,.63,.62)
    pull=pop(q,.19,1,.86)*(1-ease(q,1.75,2.29))
    push(540,1136+945*(1-p)+15*sin(q*2),1.37+.036*q,6*(1-p)-2*q+2,360,767)
    shadow(29,705,662,368,45,20,19,.30)
    c.save();clip(29,705,662,368,45)
    pic('wallet21.png',29,705,662,368,(58,1410,1324,736))
    end()
    # Counter-rotate the paper as it slides out of the leather pocket.
    y=698-207*pull
    c.save();c.clipRect(R(0,0,720,985))
    push(360,y,1,-1.1*pull,360,0)
    shadow(64,0,594,405,32,5,8,.12)
    clip(64,0,594,410,32)
    pic('ticket21.png',64,0,594,410,(128,674,1188,820))
    end();end()
    c.save()
    pth=sk.Path().moveTo(29,902).lineTo(228,902).cubicTo(285,902,286,928,360,928).cubicTo(434,928,435,902,492,902).lineTo(691,902).lineTo(691,1073).lineTo(29,1073).close()
    c.clipPath(pth,doAntiAlias=True);clip(29,705,662,368,45)
    pic('wallet21.png',29,705,662,368,(58,1410,1324,736))
    end();end()

def month(t):
    q=t-20.88
    header(t,20.83,'旅程月历','颜色越深，那天专注得越久。',big=122)
    z=pop(q,-.09,.51,.78)
    push(540,1090+810*(1-z),1.35+.042*q,0,360,890)
    shadow(28,534,664,718,47,20,22,.19)
    clip(28,534,664,718,47)
    pic('calendar_day.png',28,534,664,718,(56,1068,1328,1436))
    if q<1.9:
        rect(58,700,610,435,0xEFF2EB)
        for i in range(31):
            m=.16+i*.026;u=pop(q,m,m+.34,1.55)
            if u<=0:continue
            x=100.6+86.35*((i+1)%7);y=742.8+86.45*((i+1)//7)
            push(x,y-24*(1-u),.42+.58*u)
            pic('calendar_day.png',-41,-41,82,82,(x*2-82,y*2-82,164,164),lin(q,m,m+.11));end()
        rect(60,1144,605,80,0xEFF2EB,a=1-ease(q,1.23,1.49))
    touch(532,1000,t,22.10,52)
    end()



def record(t):
    hills(t,ease(t,19.3,23.48))
    shift=ease(t,20.65,21.07)
    if shift<1:
        push(-1120*shift,0)
        wallet(t)
        end()
    if shift>0:
        push(1120*(1-shift),0)
        month(t)
        end()

def year(t):
    q=t-23.34
    intro=pop(q,0,.69,.57)
    zoom=ease(t,25.66,26.5)
    colorchange=ease(t,26,27.36)
    palette=tuple(blend(x,y,colorchange) for x,y in zip(DUSK,DAY))
    if zoom<1:
        hills(t,1)
        if zoom<.8:
            a=out(q,.04,.44)
            text('把这一年，收进车票',540,323+66*(1-a)-635*zoom,100,DUSK[4],900,'c',-2,a*(1-ease(zoom,0,.28)))
    z=mix(.699+.021*min(2,q),1,zoom)
    x=540
    y=1068+(1-intro)*1460-16*q
    y=mix(y,1444,zoom)
    tilt=(4.7-1.46*q+6*(1-intro))*(1-zoom)
    push(x,y,z,tilt,540,834)
    cut=lin(t,25.48,25.66)
    top=384-1160*zoom;bottom=924+715*zoom
    if zoom<1:
        shadow(0,top-384,1080,1668+1875*zoom,54,34,46,.29,DUSK[4])
    clip(0,top-384,1080,1668+1875*zoom,54*(1-zoom))
    if cut<1:pic('dusk.png',0,0,1080)
    if cut>0:
        c.save()
        c.clipRect(R(0,top,1080,bottom-top))
        if cut<1:c.saveLayerAlpha(R(0,top,1080,bottom-top),int(255*ease(cut)))
        # As the frame opens out, the small painted valley takes over the whole screen.
        push(0,708+25*zoom,1,0,0,1338)
        pan=ease(t,25.65,26.62)
        landscape(t-25.51+3.83*pan,palette,1338,917+116*(t-25.51)-495*pan,.68+.36*zoom,1.1)
        end()
        if cut<1:end()
        end()
        if 0<zoom<1:
            pic('dusk.png',0,top-384,1080,384,(0,0,1080,384))
            pic('dusk.png',0,bottom,1080,744,(0,924,1080,744))
    end()
    if t>=26.3:lockup(t-.30)

def trainwipe(t):
    p=lin(t,3.70,4.27)
    head=-5+3110*p
    tail=head-2010
    if head<W:opening(t)
    if tail>0:
        page(t)
        progress(t)
    c.save()
    c.translate(tail,0)
    rect(0,0,2010,H,0xE4F3EB)
    rect(0,1238,2010,110,ORANGE)
    rect(0,1652,2010,268,INK)
    rect(0,303,2010,774,0x173E49)
    for k in range(3):
        a=90+645*k
        rect(a,384,531,612,grad(a,384,a+280,997,[0x2A625F,0x6DAEA2]),108)
        c.save();clip(a,384,531,612,108)
        path([(a+410,384),(a+555,384),(a+125,996),(a-18,996)],0xDDEFEA,.21)
        end()
    end()
def transition(t,at,span,a,b):
    p=ease(t,at-span/2,at+span/2)
    a(t)
    h=(H+225)*(1-p)
    c.save()
    c.clipRRect(sk.RRect.MakeRectXY(R(0,h,W,2300),106*(1-p),106*(1-p)),doAntiAlias=True)
    b(t)
    end()
def draw(t,poster=False):
    global c
    surf=sk.Surface(W,H);c=surf.getCanvas()
    c.clear(0xffc7e5dc)
    if poster:opening(t,True)
    elif t<3.70:opening(t)
    elif t<4.27:trainwipe(t)
    elif t<12.59:page(t)
    elif t<13.18:
        page(t)
        p=lin(t,12.59,13.18)
        r=20+1260*p**2.1
        circle(540,1022,r+20,0xFBCA78)
        circle(540,1022,r+6,INK)
        c.save()
        c.clipPath(sk.Path().addCircle(540,1022,r),doAntiAlias=True)
        ride(t);end()
    elif t<18.3:ride(t)
    elif t<18.77:transition(t,18.535,.47,ride,record)
    elif t<23.12:record(t)
    elif t<23.57:transition(t,23.345,.45,record,year)
    else:year(t)
    if 4.27<=t<23.46 and not poster:
        push(0,-235*ease(t,23.12,23.46))
        progress(t)
        end()
    return surf.makeImageSnapshot()


# Additional shots for the 54-second cut.
def overview(t):
    q=t-33.63
    hills(20+.34*q,.28)
    header(t,33.61,'数据页换新','轻点「总旅程」，展开铁路足迹。',big=119)
    p=pop(q,-.13,.68,.8)
    expand=ease(q,1.35,2.17)
    z=1.382+.028*q
    push(540,1094+900*(1-p),z,-2.8*(1-p),360,350)
    # Place the illustrated mileage card over the actual expanded journey map.
    w=654+22*expand; h=241+549*expand
    y=350-h/2
    shadow(360-w/2,y,w,h,48,19,28,.18)
    if expand>0:
        c.save()
        clip(360-w/2,y,w,h,47)
        pic('overview.png',360-w/2,y,w,h,(164,1290-401*expand,1112,410+890*expand))
        end()
    if expand<1:
        c.save()
        # Shape of the illustrated train which sits above the rounded card.
        c.clipPath(sk.Path().moveTo(28,288).cubicTo(28,261,50,240,76,240).lineTo(393,240).quadTo(418,208,446,209).lineTo(647,220).lineTo(647,241).cubicTo(671,241,691,263,691,289).lineTo(691,430).cubicTo(691,456,670,478,644,478).lineTo(76,478).cubicTo(49,478,28,457,28,430).close(),doAntiAlias=True)
        pic('calendar_day.png',28,200,664,279,(56,454,1328,558),1-ease(expand,0,.55))
        end()
    touch(567,386,t,34.94,65,0xAED159)
    end()
    if expand>.47:
        v=pop(expand,.47,1,.8)
        push(540,1554+(1-v)*115,v,0,422,121)
        shadow(0,0,844,242,51,16,19,.2)
        clip(0,0,844,242,51)
        pic('overview.png',0,0,844,242,(58,2688,1324,380))
        end()
    progress(20.42)

def metal_card(asset,q,x,y,tilt,spin,s,light):
    # Rotate a plane around its center in camera space and project all four corners.
    cx,cy=430,271
    coords=[(-cx,-cy),(cx,-cy),(cx,cy),(-cx,cy)]
    dst=[]
    rx=.19*sin(q*2.08+spin)
    ry=.33*sin(q*2.01+spin+.8)
    for px,py in coords:
        ax=px*cos(ry)+py*sin(rx)*sin(ry)
        ay=py*cos(rx)
        z=-px*sin(ry)+py*sin(rx)*cos(ry)
        d=1860/(1860-z)
        dst.append((ax*d,ay*d))
    m=sk.Matrix();m.setPolyToPoly(coords,dst)
    push(x,y,s,tilt)
    c.concat(m);c.translate(-cx,-cy)
    shadow(0,0,860,542,35,32,38,.34,0x311B0B)
    rect(-2,4,864,545,0x56412A if light else 0x34414D,38)
    clip(0,0,860,542,36)
    pic(asset,0,0,860,542,(73,647,1134,714))
    u=390+660*sin(q*2.08+spin-1)
    rect(0,0,860,542,grad(u-198,214,u+219,422,[0xFFF8E3]*6,[0,.38,.435,.465,.65,1],[0,.25,.48,.36,.15,0]))
    end()
def metallic(t):
    q=t-42.12
    hills(t/2,.77)
    header(t,42.09,'会反光的会员卡','轻轻拖动，看看金属光泽的变化。',big=105)
    a=pop(q,-.05,.77,.54);b=pop(q,.24,1.05,.61)
    metal_card('tier_2_silver.png',q,554-1210*(1-a),861+31*sin(q),-8+2*cos(q),.3,.99,False)
    metal_card('tier_3_gold.png',q,524+1210*(1-b),1282+31*cos(q),5+4*sin(q),2.7,1.04,True)
    progress(22.2)

# Retiming preserves the duration of quick camera moves and gives reading time to UI.
KEYS=[(0,0),(4.56,4.56),(6.4,5.57),(7.45,6.05),(8.88,6.95),(9.28,7.35),
      (11.08,8.57),(11.76,9.22),(14.10,10.36),(14.64,10.90),(15.34,11.60),
      (17.70,12.58),(18.30,13.18),(19.09,13.58),(21.68,14.53),(22.12,14.75),
      (25.65,15.98),(26.06,16.23),(26.64,16.66),(29.51,18.22),(30.07,18.77),
      (30.81,19.51),(33.35,20.50),(33.96,20.64),
      (37.5,20.76),(37.86,20.92),(38.40,21.46),(39.55,22.10),(41.76,22.96),(42.46,23.10),
      (46.06,23.12),(46.78,23.63),(47.35,24.15),(49.42,25.42),(54.,30.)]
def longcut(t):
    global c
    tau=next(mix(u,v,lin(t,a,b)) for (a,u),(b,v) in zip(KEYS,KEYS[1:]) if t<=b)
    if not (33.35<=t<=37.98 or 41.76<=t<=46.78):return draw(tau)
    surf=sk.Surface(W,H);c=surf.getCanvas()
    def exitwallet(_):
        record(tau);progress(tau)
    def cal(_):
        hills(tau,ease(tau,19.3,23.48))
        month(tau);progress(tau)
    if t<33.96:transition(t,33.655,.61,exitwallet,overview)
    elif t<37.5:overview(t)
    elif t<=37.98:transition(t,37.74,.48,overview,cal)
    elif t<42.46:transition(t,42.11,.7,cal,metallic)
    elif t<46.06:metallic(t)
    else:transition(t,46.42,.72,metallic,lambda _:year(tau))
    return surf.makeImageSnapshot()
