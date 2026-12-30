"""Render both cuts, or select a single cut with --seconds 54 or --seconds 30."""
import argparse, subprocess, os, sys
from concurrent.futures import ProcessPoolExecutor, as_completed
from pathlib import Path
import film as f
from film import TEMP,OUT,SRC,ASSETS,W,H,FPS
import skia as sk

def shoot(t):
    return f.longcut(t) if f.FULL else f.draw(t)

def render_frame(t):
    # Short shutter while the object focuses. Use subframes for faster cuts.
    fast=[(3.7,4.29),(6.95,7.35),(10.45,10.96),(12.8,13.18),(15.98,16.23),(18.3,18.77),(20.65,21.07),(23.12,23.62),(25.63,26.52)]
    if f.FULL:
        fast=[(3.7,4.29),(8.88,9.28),(14.15,14.75),(17.95,18.3),(21.68,22.12),(25.65,26.06),(29.6,30.08),(33.35,33.96),(37.5,37.98),(41.76,42.46),(46.06,46.78),(49.63,50.52)]
    if any(a<=t<b for a,b in fast):
        m=sk.Surface(W,H)
        for j in range(3):
            frame=shoot(t+(j-1)*.176/FPS)
            m.getCanvas().drawImage(frame,0,0,paint=sk.Paint(Alphaf=1/(j+1)))
        return m.makeImageSnapshot()
    return shoot(t)

def partpath(length,sec):
    return TEMP/f'v{length}_{sec:02d}.mp4'

def render_part(length,sec):
    f.FULL=(length==54)
    dst=partpath(length,sec)
    args=['ffmpeg','-hide_banner','-v','error','-y','-threads','1','-f','rawvideo','-pixel_format','bgra',
          '-video_size','1080x1920','-framerate',str(FPS),'-i','pipe:0','-an','-filter_threads','1',
          '-vf','scale=out_color_matrix=bt709:out_range=tv,format=yuv420p','-c:v','libx264','-preset','fast',
          '-crf','15','-pix_fmt','yuv420p','-threads','2','-colorspace','bt709','-color_primaries','bt709',
          '-color_trc','bt709','-g','60','-bf','2','-sc_threshold','0',str(dst)]
    with subprocess.Popen(args, stdin=subprocess.PIPE) as proc:
        for i in range(sec*FPS,(sec+2)*FPS):
            proc.stdin.write(render_frame(i/FPS).tobytes())
        proc.stdin.close()
        if proc.wait():raise RuntimeError(dst)
    return str(dst.name)

def mux(length):
    listing=TEMP/f'cuts-{length}.txt'
    for s in range(0,length,2):
        frames=subprocess.check_output(['ffprobe','-v','error','-select_streams','v:0','-show_entries',
            'stream=nb_frames','-of','csv=p=0',str(partpath(length,s))],text=True)
        if int(frames.strip())!=2*FPS:raise RuntimeError('Incomplete segment '+str(s))
    listing.write_text(''.join("file '"+partpath(length,s).name+"'\n" for s in range(0,length,2)),encoding='ascii')
    subprocess.run(['ffmpeg','-hide_banner','-loglevel','error','-xerror','-y','-f','concat','-safe','0','-i',str(listing),
       '-i',str(TEMP/f'mix{length}.wav'),'-c:v','copy','-c:a','aac','-b:a','224k','-ar','48000',
       '-movflags','+faststart','-metadata','title=Rail Focus 3.3 · 说走就走','-metadata','artist=Rail Focus',
       '-t',str(length),str(OUT/f'RailFocus-3.3-{length}s.mp4')],check=True)

def run():
    p=argparse.ArgumentParser()
    p.add_argument('--seconds',type=int,choices=[30,54],nargs='+',default=[54,30])
    p.add_argument('--workers',type=int,default=min(12,os.cpu_count() or 2))
    p.add_argument('--parts',type=int,nargs='+')
    p.add_argument('--mode',choices=['all','video','mux'],default='all')
    args=p.parse_args()
    TEMP.mkdir(parents=True,exist_ok=True)
    if args.mode!='mux':
        f.draw(2.58,True).save(str(OUT/'RailFocus-3.3-Cover.png'),sk.kPNG)
        tasks=[(l,s) for l in args.seconds for s in range(0,l,2) if not args.parts or s in args.parts]
        with ProcessPoolExecutor(max_workers=args.workers) as pool:
            proc=[pool.submit(render_part,*task) for task in tasks]
            for i,d in enumerate(as_completed(proc)):
                print(f'{i+1}/{len(tasks)} {d.result()}',flush=True)
    if args.mode!='video':
        for length in args.seconds:
            if args.mode=='all':
                subprocess.run([sys.executable,str(SRC/'mix.py'),str(length)],check=True)
            mux(length)
if __name__=='__main__':run()
