"""Render both cuts, or select a single cut with --seconds 54 or --seconds 30."""
import argparse, subprocess, os, sys
from concurrent.futures import ProcessPoolExecutor, as_completed
from pathlib import Path
import film as f
from film import TEMP,OUT,SRC,ASSETS,W,H,FPS
from story import CUTS
from reels import prepare
import skia as sk

def render_frame(t,length):
    # Short shutter while the object focuses. Use subframes for faster cuts.
    if any(abs(t-at)<.27 for at,i in CUTS[length][1:]):
        m=sk.Surface(W,H)
        for j in range(3):
            frame=f.draw(t+(j-1)*.176/FPS,length)
            m.getCanvas().drawImage(frame,0,0,paint=sk.Paint(Alphaf=1/(j+1)))
        return m.makeImageSnapshot()
    return f.draw(t,length)

def partpath(length,sec):
    return TEMP/f'v{length}_{sec:02d}.mp4'

def render_part(length,sec):
    dst=partpath(length,sec)
    args=['ffmpeg','-hide_banner','-v','error','-y','-threads','1','-f','rawvideo','-pixel_format','bgra',
          '-video_size','1080x1920','-framerate',str(FPS),'-i','pipe:0','-an','-filter_threads','1',
          '-vf','scale=out_color_matrix=bt709:out_range=tv,format=yuv420p','-c:v','libx264','-preset','fast',
          '-crf','15','-pix_fmt','yuv420p','-threads','2','-colorspace','bt709','-color_primaries','bt709',
          '-color_trc','bt709','-g','60','-bf','2','-sc_threshold','0',str(dst)]
    with subprocess.Popen(args, stdin=subprocess.PIPE) as proc:
        for i in range(sec*FPS,(sec+2)*FPS):
            proc.stdin.write(render_frame(i/FPS,length).tobytes())
        proc.stdin.close()
        if proc.wait():raise RuntimeError(dst)
    return str(dst.name)

def mux(length):
    listing=TEMP/f'cuts-{length}.txt'
    listing.write_text(''.join("file '"+partpath(length,s).name+"'\n" for s in range(0,length,2)),encoding='ascii')
    frames=subprocess.check_output(['ffprobe','-v','error','-f','concat','-safe','0','-i',str(listing),
            '-select_streams','v:0','-count_packets','-show_entries','stream=nb_read_packets',
            '-of','csv=p=0'],text=True)
    if int(frames.strip())!=length*FPS:raise RuntimeError('Incomplete edit: '+str(length))
    subprocess.run(['ffmpeg','-hide_banner','-loglevel','error','-xerror','-y','-f','concat','-safe','0','-i',str(listing),
       '-i',str(TEMP/f'mix{length}.wav'),'-c:v','copy','-c:a','aac','-b:a','224k','-ar','48000',
       '-movflags','+faststart','-metadata','title=Rail Focus 4.0 · 这一程，有人同行','-metadata','artist=Rail Focus',
       '-t',str(length),str(OUT/f'RailFocus-4.0-{length}s.mp4')],check=True)

def run():
    p=argparse.ArgumentParser()
    p.add_argument('--seconds',type=int,choices=[30,54],nargs='+',default=[54,30])
    p.add_argument('--workers',type=int,default=min(6,os.cpu_count() or 2))
    p.add_argument('--parts',type=int,nargs='+')
    p.add_argument('--mode',choices=['all','video','mux'],default='all')
    args=p.parse_args()
    TEMP.mkdir(parents=True,exist_ok=True)
    if args.mode!='mux':
        prepare()
        f.draw(2.58,poster=True).save(str(OUT/'RailFocus-4.0-Cover.png'),sk.kPNG)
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
