"""Rail Focus 4.0 · 这一程，有人同行 | 54 s and 30 s portrait motion design.
All coordinates are in the 1080x1920 master frame. Time is in seconds.
"""
from pathlib import Path
from math import sin,cos,pi,sqrt,exp,floor
from functools import lru_cache
import sys,os
SRC=Path(__file__).resolve().parent
ASSETS=SRC/'assets'
OUT=SRC.parent
TEMP=SRC.parents[2]/'build'/'film40'
sys.path.insert(0,str(TEMP/'lib'))
import skia as sk

W,H,FPS=1080,1920,30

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
@lru_cache(9)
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
        text('4.0',366,29,28,bg,'seguibl','c')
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
    birds(t,392,rail-(348 if rail<970 else 460 if rail<1270 else 559),ink,1.12)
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

def hills(t,a=0):
    sky,base,ridge,ink=[blend(i,j,a) for i,j in zip((0xCEE9E1,0xFAF5DE,0x9AC6B3,0x549387),(0xFFDBBE,0xFFEAC1,0xE89F82,0xA65568))]
    rect(0,0,W,H,grad(0,0,0,1400,[sky,base]))
    glow(887,558,537,base,.64)
    q=t-4
    cloud(871-q*11,536,1.29,.69)
    cloud(-80-q*14,784,1.42)
    cloud(924-q*13,1034,1.25)
    push(-q*18,0)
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
