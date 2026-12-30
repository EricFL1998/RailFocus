"""Rail Focus 4.0 • 这一程，有人同行. Animated artwork and the two portrait layouts."""
from math import sin, cos, pi, exp
import art as g
from art import (W,H,FPS,INK,DAY,DUSK,ORANGE,PAPER,ASSETS,TEMP,OUT,SRC,sk,
                 R,AA,clamp,mix,lin,blend,ease,out,pop,fill,grad,glow,
                 rect,circle,path,line,shadow,clip,push,end,pic,tw,text,typein,
                 brand,landscape,train,hills,touch)
from bots import bot
from reels import frame
from story import SCENES, CUTS, STILLS, cut_for, scenes

def oval(x,y,rx,ry,v,a=1):
    g.c.drawOval(R(x-rx,y-ry,2*rx,2*ry),fill(v,a))

def card(asset, x, y, w, h, src=None, r=62, tilt=0, scale=1, shade=.19):
    push(x,y,scale,tilt,w/2,h/2)
    shadow(0,0,w,h,r,22,30,shade)
    clip(0,0,w,h,r)
    pic(asset,0,0,w,h,src)
    end()

def cover(q, compact):
    rail=908 if compact else 1220
    feet=1310 if compact else 1744
    landscape(q, DAY, rail, 64+251*q+136*out(q,0,1.66),.91 if compact else 1.055,.89)
    # Front platform. The scenery and catenary remain in motion behind the cast.
    y=feet-(65 if compact else 88)
    rect(0,y,W,310,grad(0,y,0,feet+200,[0xFAE8BB,0xF6DCAB,0xDFB487]))
    rect(0,y,W,7,0xFFF2CA)
    rect(0,y+13,W,12,0xEF9B48)
    for i in range(7):
        u=60+i*163
        line(u,y+2,u+.76*(u-540),feet+209,0xBD9460,2,.32)
    line(0,feet+44,W,feet+44,0xB9986E,3,.36)
    rect(0,feet+61,W,220,INK)
    rect(0,feet+68,W,10,0x63968A)
    for i,(kind,x,h) in enumerate([("bow",271,333),("blue",810,333),("captain",540,411)]):
        h*=.805 if compact else 1
        p=pop(q,.18+i*.13,.94+i*.13,.75)
        fy=feet+(7 if i==2 else -6)
        oval(x,fy+2,h*.33,h*.044,INK,.20*p)
        push(x,fy,max(p,.001),6*(p-1))
        bot(g.c,0,0,h,kind,q+.51*i,wave=(i==2))
        end()
    brand(77,81 if compact else 164,INK,0xB3E3D9,1.06)
    if compact:
        text('这一程，',71,268,125,INK,900,ls=-3)
        text('有人同行',67,445,167,INK,900,ls=-4)
    else:
        typein('这一程，',71,414,143,INK,q,-.23,900,-3,.07,.54)
        typein('有人同行',65,627,193,INK,q,.33,900,-5,.089,.56)

def close(q, compact):
    r=1118 if compact else 1348
    landscape(q+.21,DAY,r,137+227*q+135*out(q,0,1.3),1.04,.94)
    push(540,-120 if compact else 0)
    p=pop(q,-.1,.59,1.04)
    if p>0:
        push(0,300,p,-14*(1-p))
        shadow(-89,-89,178,178,47,10,16,.14)
        clip(-89,-89,178,178,47)
        pic('ic_launcher.webp',-89,-89,178)
        end()
    a=out(q,.05,.61)
    text('Rail Focus 4.0',0,558+64*(1-a),130,INK,'seguibl','c',-3,a)
    a=out(q,.34,.94)
    text('铁道专注   ·   下一站见',0,672+38*(1-a),53,INK,650,'c',2,a)
    end()

# The five stations are shared with 3.3. Darken the sky as the lights come on.
def colors(i):
    return [0,.0,.02,.05,.09,.15,.16,.25,.45,.68,.81,.90,1,0][i]

def background(i,t,compact):
    if i in (0,13): return
    if i in (3,6):
        rail=1256 if compact else 1600
        when=t-(12.6 if i==3 else 24.6)
        landscape(when,DAY,rail,55+254*when,.80,.76)
    else:
        push(0,-480 if compact else 0)
        hills(6+.53*t, colors(i))
        end()

def heading(i,q,compact):
    _,title,sub,sz=SCENES[i]
    y=254 if compact else 371
    typein(title,70,y,sz,INK,q,-.03,900,-2,.036,.47)
    a=out(q,.21,.68)
    size=46 if compact else 47
    while tw(sub,size,560,.55)>932:size-=1
    text(sub,77,y+(81 if compact else 96)+23*(1-a),size,INK,560,ls=.55,a=a)

def progress(t,length,compact,i):
    bg=blend(0xCDE8DF,0xFFDCBF,colors(i))
    brand(76,77 if compact else 150,INK,bg,.96 if compact else .93)
    if compact:return
    x=759
    line(x,169,x+228,169,INK,4,.23)
    p=x+sum(57*ease(t,at-.26,at+.26) for at,j in CUTS[length] if j in (3,5,7,12))
    line(x,169,p,169,INK,4)
    for k in range(5):circle(x+57*k,169,7,INK,1 if x+57*k<=p else .36)
    circle(p,169,13,ORANGE)

def avatar(q,d):
    # A turntable of the three onboarding appearances, with a separate headwear change.
    z=pop(q,-.05,.72,.64)
    push(540,1125+790*(1-z),.93+.07*z)
    a=clamp(q/d)
    choice=ease(a,.21,.34)+ease(a,.43,.56)
    index=round(choice)
    names=('blue','bow','captain')
    tones=(0xCCE6FD,0xAFE9DA,0xFFE1A0)
    for j in sorted(range(-1,4),key=lambda j:-abs(j-choice)):
        diff=j-choice
        if abs(diff)>1.64:continue
        x=diff*392
        v=ease(abs(diff),0,1)
        h=1-.46*v
        push(x,-23+75*v,h,-5*diff)
        circle(0,-59,293,tones[j%3],.96)
        oval(0,226,127,16,INK,.15)
        hat=names[j%3]
        if j==2 and a<.646:hat='none'
        bounce=sin(pi*lin(a,.646,.76)) if j==2 else 0
        bot(g.c,0,223-16*bounce, (508 if hat=='none' else 562)+bounce*18,
            names[j%3],q+j*.47,hat=hat,wave=(j==2 and a>.7))
        end()
    # Nameplate stays outside the original app UI.
    labels=('钴蓝号','青碧号','复兴金号')
    rect(-188,327,376,96,INK,48)
    circle(-128,375,20,tones[index])
    text(labels[index],24,392,46,PAPER,820,'c',1)
    for k in range(3):
        x=(k-1)*53
        if k==index:rect(x-19,464,38,14,INK,7)
        else:circle(x,471,7,INK,.27)
    end()

def seat(q,d):
    a=q/d
    px=pop(a,.35,.5,.88)
    z=1.023+.018*sin(q*.86)-.025*px
    push(540,1090+48*px+830*(1-pop(q,-.09,.63,.65)),z,0,432,475)
    shadow(0,0,864,950,78,24,36,.18)
    g.c.save();clip(0,0,864,950,78)
    pic('seat.png',0,0,864,950,(0,1520,1440,1583))
    if px>0:pic('selected.png',434,524,339,101,(724,2393,565,168),min(1,px*1.8))
    end()
    if px>0:
        push(432,164+110*(1-px),px,0,389.4,306)
        shadow(0,0,778.8,612,62,23,24,.2)
        clip(0,0,778.8,612,62)
        pic('selected.png',0,0,778.8,612,(71,1284,1298,1020))
        end()
    touch(671,578,q,.34*d,90)
    touch(602,250,q,d-.32,90)
    end()

def ticket(q,d):
    v=pop(q,-.05,.73,.78)
    press=sin(pi*lin(q,d-.45,d-.09))
    push(540,973+1140*(1-v)-14*q+14*press,.88+.12*v+.021*q-.069*press,
         10*(1-v)-4+1.21*q,444,289)
    shadow(0,0,888,578,52,37,37,.21)
    clip(0,0,888,578,52)
    pic('checkin.png',0,0,888,578,(87,1189,1266,822))
    touch(448,381,q,d-.28,106)
    end()

def timer(q,d):
    # Real 03F demonstration, with a time-compressed clock and a moving wave.
    w=904
    p=pop(q,.08,.8,.81)
    push(540,1409+746*(1-p),w/660,0,330,139.5)
    shadow(0,0,660,279,56,13,22,.16)
    clip(0,0,660,279,55)
    pic('riding.png',0,0,660,279,(60,2513,1320,558))
    rect(9,86,358,117,0xFFFFFF)
    rect(12,210,640,48,0xFFFFFF)
    n=round(4+119*clamp(q/d))
    for i,ch in enumerate(f'{n//60:02d}:{n%60:02d}'):
        text(ch,(67,135,188,240,308)[i],181,111 if ch!=':' else 104,
             0x191D19 if ch!=':' else 0x5A6059,900,'c')
    line(37,238,623,238,0xDCE1DB,8)
    path([(37+j,238+4.4*sin(j*.145-7*q)) for j in range(0,int(7+578*n/482),3)],0x2D7B35,1,8)
    end()

def count(q,d):
    a=q/d
    v=pop(q,-.13,.68,.57)
    z=.993+.025*sin(q*.59)
    push(540,912-72*(1-v),z,0,470,203)
    card('normal.png',470,203,940,406,(0,20,1240,536),62)
    # Bring the original passenger counter forward, then return it to its corner.
    b=pop(a,.16,.36,.81)*(1-ease(a,.76,.93))
    if b>0:
        x,y=mix(792,470,b),mix(37,-30,b)
        push(x,y,.758*(1+b*2.21),-4*b,91,25)
        shadow(0,0,182,51,25,6,10,.19*b)
        clip(0,0,182,51,25)
        pic('normal.png',0,0,182,51,(954,43,182,51))
        end()
    end()
    timer(q,d)

def neighbours(q,d):
    # Three animated close-ups from the same moment, framed around each passenger.
    asset=frame('window-transition',.09+1.1*q)
    idx=[(0,72,244,458),(429,74,261,458),(659,74,247,458)]
    for k,(sx,sy,sw,sh) in enumerate(idx):
        p=pop(q,.1*k-.09,.65+.11*k,.93)
        x=540+(k-1)*319
        y=1114+63*abs(k-1)+620*(1-p)+13*sin(q*1.3+k*2.05)
        w=299 if k!=1 else 317
        h=w*sh/sw
        card(asset,x,y,w,h,(sx,sy,sw,sh),w*.42,(k-1)*(4+6*(1-p)),.85+.15*p)
    # Individual task captions live inside the original footage.

def panorama(q,d):
    a=q/d
    p=pop(q,-.06,.73,.7)
    v=ease(a,.02,.37)
    asset=frame('carriage-junctions',.09+6.7*a)
    push(540,951+746*(1-p),.972+.026*p+.014*a,-4.8+6.4*v,494,232)
    # A softly reflective chassis with physical buttons, surrounding the landscape UI.
    shadow(0,0,988,464,78,37,42,.26)
    rect(274,-5,138,14,0x455D5B,7)
    rect(432,-5,68,14,0x455D5B,7)
    rect(0,0,988,467,grad(0,0,934,393,[0x102627,0x758984,0x1E3137,0x526966,0x183330]),75)
    rect(4,4,980,455,0x0E1D20,72)
    clip(17,17,954,430,61)
    pic(asset,17,17,954,430,(0,20,1240,536))
    end()

def tunnel(q,d):
    # Track a single window through the join. The wall travels past each pane in turn.
    a=clamp(q/d)
    moment=mix(6.79,15.42,a)
    im=frame('carriage-junctions',moment)
    scale=1.83+.073*sin(pi*a)
    x=649+75*sin(a*3.3)
    w,h=922,924
    push(540,1105+24*(1-ease(q,0,.6)),1,0,w/2,h/2)
    shadow(0,0,w,h,96,23,35,.2)
    clip(0,0,w,h,96)
    pic(im,0,0,w,h,(x-w/(2*scale),278-h/(2*scale),w/scale,h/scale))
    end()

def weather(q,d):
    for i,name in enumerate(('rain.png','snow.png')):
        p=pop(q,-.07+.125*i,.64+.125*i,.82)
        offset=1 if i else -1
        cx=540+offset*(43+1142*(1-p))
        push(cx,1093+offset*260+7*sin(q*1.2+i*2),1,offset*3.5,427,236)
        shadow(0,0,854,472,59,23,33,.23)
        clip(0,0,854,472,59)
        # A pair of camera moves over day & night cabin captures.
        sx=243
        pic(name,0,0,854,472,(sx,52,939,519))
        for k in range(34):
            u=(k*127+sin(2.2*q+k)*9-q*(10 if i else 147))%854
            y=(k*581+q*(36+6*(k%5) if i else 586))%387-40
            if not 42<y<171 or u<48 or any(abs(u-b)<28 for b in [348,684]):continue
            if i:circle(u,y,2.2+k%3,0xFFFAEE,.63)
            else:line(u,y,u-11,y+18,0xFFFFFF,3,.31)
        end()

def orbit(q,d):
    a=clamp(q/d)
    p=pop(q,-.14,.56,.67)
    im=frame('orbit',.09+4.87*a)
    # A real perspective orbit of the app's 3D cabin.
    card(im,540,1082+(1-p)*837,960,632,(0,0,1182,778),80,
         -2.4+4.9*ease(a),.95+.071*p+.019*sin(a*pi))

def solo(q,d):
    p=pop(q,-.13,.65,.64)
    z=1+.052*ease(q,0,d)
    push(540,1101+(1-p)*830,z,-2+3*clamp(q/d),434,370)
    shadow(0,0,868,740,81,27,46,.26)
    clip(0,0,868,740,81)
    pic('seated.png',0,0,868,740,(21+36*ease(q,0,d),69,469,400))
    end()

def watch(q,d):
    # Model the watch in camera space, using the Android companion's own control glyphs.
    a=clamp(q/d)
    p=pop(q,-.09,.74,.63)
    stop=ease(a,.50,.59)
    push(540,1108+895*(1-p),.94+.067*p+.036*sin(pi*a),-12+16*ease(a,0,.91))
    ax,ay=.22*sin(3.6*a+.23),-.28*cos(4.9*a)
    src=[(-350,-350),(350,-350),(350,350),(-350,350)]
    dst=[]
    for x,y in src:
        px=x*cos(ay)+y*sin(ax)*sin(ay)
        py=y*cos(ax)
        z=-x*sin(ay)+y*sin(ax)*cos(ay)
        dst.append((px*2200/(2200-z),py*2200/(2200-z)))
    mat=sk.Matrix();mat.setPolyToPoly(src,dst)
    g.c.concat(mat)
    shadow(-193,-550,386,1100,110,33,45,.2)
    rect(-192,-550,384,1100,grad(-192,0,192,0,[0x1A3736,0x488071,0x37665D,0x143C3B]),100)
    for y in range(-524,540,19):
        if abs(y)>286:
            line(-154,y,154,y,0xA6C8B6,2,.135)
    for y in range(392,528,57):rect(-31,y,62,16,0x163F37,8)
    rect(323,-51,43,107,grad(0,-51,0,56,[0x36464B,0xDEE2CF,0x445458,0x15262C]),14)
    for k in range(12):line(341,-43+k*8,362,-43+k*8,0x0A1F2F,2,.38)
    shadow(-344,-329,688,688,344,27,37,.36,0x211915)
    circle(0,10,346,0x182B30)
    circle(0,0,346,grad(-340,-315,317,316,[0x435856,0xE9F3E8,0x5F746E,0x102027,0xA0ADA7,0x303D3F]))
    circle(0,0,336,0x132125)
    circle(0,0,323,0x030506)
    circle(0,0,308,0)
    push(0,0,1.565,0,189,189)
    clip(0,0,378,378,189)
    # Match the illustrated trip: the watch reaches Xianlin with the same time as the ticket.
    total=round(mix(471,482,lin(a,0,.54)))
    text('16:02' if total>=480 else '16:01',189,32,29,0xC7CBC8,'segoeui','c')
    for start,sweep,col in [(287,326,0x233630),(287,mix(281,326,lin(a,0,.54)),blend(0x98E8A9,0x628D6C,stop))]:
        ink=fill(col);ink.setStyle(sk.Paint.kStroke_Style)
        ink.setStrokeWidth(8);ink.setStrokeCap(sk.Paint.kRound_Cap)
        g.c.drawArc(R(10,10,358,358),start,sweep,False,ink)
    pic('roam.png',78,69,36,33,(68,69,36,33))
    text('停靠 仙林' if stop>.5 else '下一站 仙林',203,99,31,0x9AE9AB,620,'c')
    text(f'{total//60:02d}:{total%60:02d}',189,181,80,0xFAFFFA,'segoeuib','c',-1)
    text('已专注',189,231,26,0xBDC8C1,560,'c')
    circle(140,294,44,0x133D2B)
    for x in (132,148):line(x,282,x,306,0x9DE9AE,8)
    circle(244,294,44,blend(0x4E2625,0x9CE9AB,stop))
    for direction in (-1,1):
        line(231,294+direction*13,257,294-direction*13,0xFFB9B0,8,1-stop)
    path([(237,277),(228,277),(228,311),(237,311)],0x174B2E,stop,4)
    path([(239,294),(259,294),(250,285)],0x174B2E,stop,4)
    line(259,294,250,303,0x174B2E,4,stop)
    touch(243,294,q,d-.32,58,0xAAF7BB)
    end()
    u=580-1340*a
    circle(0,0,329,grad(u-315,0,u+260,350,[0xE9FFF4]*4,[0,.39,.49,1],[0,.07,.032,0]))
    end()

def wallet(q,d):
    a=q/d
    p=pop(q,-.08,.63,.62)
    pull=pop(a,.09,.35,.81)*(1-ease(a,.73,1.02))
    push(540,1124+945*(1-p)+15*sin(q*2),1.374+.076*a,6*(1-p)-3.6*a+2,360,767)
    shadow(29,705,662,368,45,20,19,.30)
    g.c.save();clip(29,705,662,368,45)
    pic('wallet21.png',29,705,662,368,(58,1410,1324,736))
    end()
    y=698-207*pull
    g.c.save();g.c.clipRect(R(0,0,720,985))
    push(360,y,1,-1.1*pull,360,0)
    shadow(64,0,594,405,32,5,8,.12)
    clip(64,0,594,410,32)
    pic('ticket21.png',64,0,594,410,(128,674,1188,820))
    end();end()
    g.c.save()
    pth=sk.Path().moveTo(29,902).lineTo(228,902).cubicTo(285,902,286,928,360,928).cubicTo(434,928,435,902,492,902).lineTo(691,902).lineTo(691,1073).lineTo(29,1073).close()
    g.c.clipPath(pth,doAntiAlias=True);clip(29,705,662,368,45)
    pic('wallet21.png',29,705,662,368,(58,1410,1324,736))
    end();end()

# Vertical and 3:4 artwork share type and animation but use separate composition anchors.
SHOTS = [None,avatar,seat,ticket,count,neighbours,panorama,tunnel,weather,orbit,solo,watch,wallet]
CROPS = [None,(1120,818,.84),(1080,844,.828),(948,720,.968),(1100,854,.85),
         (1110,824,.98),(948,725,.938),(1105,819,.899),(1093,855,.859),
         (1082,832,.943),(1101,827,.976),(1108,844,.792),(1115,843,.942)]

def scene(t,cue,compact=False):
    i,a,b=cue
    q=t-a
    if i==0:return cover(q,compact)
    if i==13:return close(q,compact)
    background(i,q+(12.6 if i==3 else 24.6) if i in (3,6) else t,compact)
    heading(i,q,compact)
    if compact:
        orig,dest,z=CROPS[i]
        push(540,dest,z,0,540,orig)
    SHOTS[i](q,b-a)
    if compact:end()

def trainwipe(p):
    tail=(p*3150)-2040
    push(tail,0)
    rect(0,0,2040,H,0xE4F3EB)
    rect(0,1238,2040,110,ORANGE)
    rect(0,1652,2040,268,INK)
    rect(0,303,2040,774,0x173E49)
    for k in range(3):
        a=95+649*k
        rect(a,384,531,612,grad(a,384,a+280,997,[0x2A625F,0x6DAEA2]),108)
        g.c.save();clip(a,384,531,612,108)
        path([(a+410,384),(a+555,384),(a+125,996),(a-18,996)],0xDDEFEA,.21)
        end()
    end()

def between(t,old,new,p):
    j=new[0]
    r=ease(p)
    if j in (1,13):
        # The passing train hides the cut completely.
        scene(t,old if p<.5 else new)
        if j==1 and p>.5:progress(t,54,False,1)
        trainwipe(p)
    elif j in (2,5,9,10):
        push(-W*r,0);scene(t,old);end()
        push(W*(1-r),0);scene(t,new);end()
    elif j==4:
        scene(t,old)
        radius=18+1270*p**1.8
        circle(540,1022,radius+13,0xFBCA78)
        g.c.save()
        g.c.clipPath(sk.Path().addCircle(540,1022,radius),doAntiAlias=True)
        scene(t,new);end()
    elif j==7:
        # Follow the very same frame as we move through the phone into the middle pane.
        i,a,b=old
        k=(t-a)/(b-a)
        background(i,24.6+t-a,False)
        heading(i,t-a,False)
        g.c.saveLayerAlpha(R(0,0,W,H),round(255*r))
        background(j,t,False)
        heading(j,t-b,False)
        end()
        u=clamp((t-b)/(new[2]-b))
        sec=mix(.09+6.7*k,6.79+u*8.63,r)
        z=1.83+.073*sin(pi*u)
        src_w=mix(1240,922/z,r)
        src_h=mix(536,924/z,r)
        src_x=mix(620,649+75*sin(3.3*u),r)
        src_y=mix(288,278,r)
        w=mix(954*(.998+.014*k),922,r)
        h=mix(430*(.998+.014*k),924,r)
        edge=17*(1-r)
        corner=mix(61,96,r)
        y=mix(951,1105+24*(1-ease(t-b,0,.6)),r)
        push(540,y,1,1.6*(1-r),w/2,h/2)
        shadow(-edge,-edge,w+2*edge,h+2*edge,corner+edge,24,36,.22)
        rect(-edge,-edge,w+2*edge,h+2*edge,0x0F2424,corner+edge)
        clip(0,0,w,h,corner)
        pic(frame('carriage-junctions',sec),0,0,w,h,(src_x-src_w/2,src_y-src_h/2,src_w,src_h))
        end()
    else:
        scene(t,old)
        h=(H+130)*(1-r)
        g.c.save()
        g.c.clipRRect(sk.RRect.MakeRectXY(R(0,h,W,2240),106*(1-r),106*(1-r)),doAntiAlias=True)
        scene(t,new)
        end()

def draw(t,length=54,poster=False,compact=False):
    surf=sk.Surface(1086,1448) if compact else sk.Surface(W,H)
    g.c=surf.getCanvas()
    if compact:g.c.scale(1086/1080,1086/1080)
    g.c.clear(0xffc7e5dc)
    shots=scenes(length)
    now=shots[cut_for(t,length)]
    transition=None if poster else next((k for k in range(1,len(shots)) if abs(shots[k][1]-t)<.27),None)
    if transition:
        before,after=shots[transition-1:transition+1]
        p=(t-after[1]+.27)/.54
        between(t,before,after,p)
        show=after[0] not in (1,13)
        if after[0]==13 and p<.5:
            push(-2500*p,0)
            progress(t,length,compact,before[0]);end()
    else:
        scene(t,now,compact)
        show=now[0] not in (0,13)
    if show:progress(t,length,compact,now[0])
    return surf.makeImageSnapshot()
