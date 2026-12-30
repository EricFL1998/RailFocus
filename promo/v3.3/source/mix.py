"""Mix the two original movements with the project's train and ticket sounds."""
from pathlib import Path
import sys,subprocess
SRC=Path(__file__).resolve().parent
ASSETS=SRC/'assets'
RAW=SRC.parents[2]/'app/src/main/res/raw'
TEMP=SRC.parents[2]/'build/film33'

def mix(length):
    full=length==54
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
    gate=17.7 if full else 12.58
    stop=26.1 if full else 16.3
    bed(gate-1.52,stop-gate+2.65,8,-15.0,1.0,1.55,80,3400)
    bed(gate-.1,1.1,20,-10.2,.32,.73,95,4100)
    bed(length-4.87,4.81,17,-12.5,1.15,1.35,72,5200)
    # Use only one full ticket punch. Trim the transient for the light tap sounds.
    def click(at,level,rate,sec,hi):
        add(source(RAW/'ticket_punch.wav'),
            f'asetrate={rate},aresample=48000,atrim=duration={sec},afade=t=out:st={sec*.39}:d={sec*.6},lowpass=f={hi},volume={level}dB,adelay={round(at*1000)}:all=1')
    click(gate,-6,44100,.38,14000)
    for at in ([8.77,11.08,14.10,29.51,34.94,39.55] if full else [6.89,8.57,10.36,18.22,22.1]):
        click(at,-11.8,26800,.09,4700)
    click(stop,-12.5,48600,.33,7200)
    graph.append(''.join(tracks)+f'amix=inputs={len(tracks)}:normalize=0:duration=first,alimiter=limit=0.84:attack=5:release=80:level=0:latency=1,atrim=duration={length},afade=t=out:st={length-.35}:d=.35[out]'.replace('d=.35','d=0.35'))
    args.extend(['-filter_complex',';'.join(graph),'-map','[out]','-c:a','pcm_s16le','-ar','48000','-ac','2',str(TEMP/f'mix{length}.wav')])
    subprocess.run(args,check=True)
if __name__=='__main__':mix(int(sys.argv[1]))
