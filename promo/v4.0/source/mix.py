"""Mix the two original movements with the project's train and ticket sounds."""
from pathlib import Path
import sys,subprocess
from story import CUTS
SRC=Path(__file__).resolve().parent
ASSETS=SRC/'assets'
RAW=SRC.parents[2]/'app/src/main/res/raw'
TEMP=SRC.parents[2]/'build/film40'

def mix(length):
    full=length==54
    cue={i:t for t,i in CUTS[length]}
    TEMP.mkdir(parents=True,exist_ok=True)
    args=['ffmpeg','-hide_banner','-loglevel','error','-y']
    graph=[]
    tracks=[]
    def source(file):
        i=args.count('-i')
        args.extend(['-i',str(file)])
        return f'[{i}:a]'
    def add(signal,filt):
        name=f'[mix{len(tracks)}]'
        graph.append(signal+filt+name)
        tracks.append(name)
    start=source(ASSETS/'departure.wav')
    if full:
        rest=source(ASSETS/'reprise.wav')
        add(start+rest,'concat=n=2:v=0:a=1,volume=2.65dB')
    else:add(start,'volume=2.65dB')
    def bed(at,dur,seek,level,attack,release,low,high):
        add(source(RAW/'hsr_whitenoise.mp3'),
            f'atrim=start={seek}:duration={dur},asetpts=PTS-STARTPTS,aresample=48000,highpass=f={low},lowpass=f={high},'
            f'volume={level}dB,afade=t=in:d={attack}:curve=qsin,afade=t=out:st={dur-release}:d={release}:curve=qsin,adelay={round(at*1000)}:all=1')
    # Approach the camera, then pass right on the first change in the score.
    bed(0,4.52,2,-14,.56,.62,83,5100)
    bed(3.42,1.07,18.3,-4.4,.48,.56,70,8100)
    gate=cue[4]-.28
    stop=cue[12]-.32
    bed(gate-1.52,cue[7]-gate+2,6,-15.0,1.0,1.55,80,3400)
    bed(gate-.1,1.1,20,-10.2,.32,.73,95,4100)
    span=cue.get(8,cue[9])-cue[7]
    bed(cue[7]+span*.2,span*.66,11,-9.3,.28,.5,116,1600)
    bed(cue[7]+span*.74,1.48,18,-11.5,.3,.88,82,6100)
    bed(cue[9],stop-cue[9]+.2,7,-16.8,.65,.82,125,2400)
    bed(length-4.87,4.81,17,-12.5,1.15,1.35,72,5200)
    # Use only one full ticket punch. Trim the transient for the light tap sounds.
    def click(at,level,rate,sec,hi):
        add(source(RAW/'ticket_punch.wav'),
            f'asetrate={rate},aresample=48000,atrim=duration={sec},afade=t=out:st={sec*.39}:d={sec*.6},lowpass=f={hi},volume={level}dB,adelay={round(at*1000)}:all=1')
    click(gate,-6,44100,.38,14000)
    taps=[4+(cue.get(2,cue[3])-4)*x for x in (.29,.5,.65)]
    taps += [cue[4]+.78,cue[6]+.41]
    if full:taps += [cue[2]+1.4,cue[3]-.32,stop]
    for at in taps:
        click(at,-11.8,26800,.09,4700)
    click(cue[12]+.8,-12.5,48600,.33,7200)
    graph.append(''.join(tracks)+f'amix=inputs={len(tracks)}:normalize=0:duration=first,alimiter=limit=0.84:attack=5:release=80:level=0:latency=1,atrim=duration={length},afade=t=out:st={length-.35}:d=.35[out]'.replace('d=.35','d=0.35'))
    args.extend(['-filter_complex',';'.join(graph),'-map','[out]','-c:a','pcm_s16le','-ar','48000','-ac','2',str(TEMP/f'mix{length}.wav')])
    subprocess.run(args,check=True)
if __name__=='__main__':mix(int(sys.argv[1]))
