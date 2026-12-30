"""Check the release set after a render and generate an index of the encoded frames."""
from pathlib import Path
from zipfile import ZipFile
import json
import subprocess
import struct
from story import SCENES
from art import OUT, TEMP, FPS

def check_images():
    for ratio, directory, size in [('9x16', 'vertical', (1080, 1920)), ('3x4', 'social', (1086, 1448))]:
        with ZipFile(OUT / f'RailFocus-4.0-{ratio}.zip') as package:
            files = [f'{index:02}-{item[0]}.png' for index, item in enumerate(SCENES, 1)]
            assert files == package.namelist() and package.testzip() is None
            for name in files:
                image = package.read(name)
                assert image == (OUT / directory / name).read_bytes()
                assert image[:8] == b'\x89PNG\r\n\x1a\n' and struct.unpack('>II', image[16:24]) == size
            print(ratio, len(files), 'PNGs OK')
    assert (OUT / 'RailFocus-4.0-Cover.png').read_bytes() == (OUT / 'vertical/01-cover.png').read_bytes()

def check_movie(n):
    path = OUT / f'RailFocus-4.0-{n}s.mp4'
    probe = json.loads(subprocess.check_output(['ffprobe','-v','error','-show_streams','-of','json',str(path)]))
    video, audio = probe['streams']
    assert (video['codec_name'],video['width'],video['height'],video['pix_fmt']) == ('h264',1080,1920,'yuv420p')
    assert video['r_frame_rate'] == f'{FPS}/1' and int(video['nb_frames']) == n*FPS
    assert (audio['codec_name'],audio['channels'],int(audio['sample_rate'])) == ('aac',2,48000)
    for stream in video, audio:
        assert abs(float(stream['duration'])-n)<.035 and abs(float(stream['start_time']))<.035
    subprocess.run(['ffmpeg','-loglevel','error','-xerror','-y','-i',str(path),
                    '-vf',f'fps=1,scale=160:-2,tile=9x{(n+8)//9}:padding=2:color=white',
                    '-frames:v','1','-q:v','2',str(TEMP / f'control{n}.jpg'),
                    '-map','0:a:0','-f','null','-'],check=True)
    print(n, 'seconds', video['nb_frames'], 'frames', audio['codec_name'], 'OK')

if __name__=='__main__':
    check_images()
    for n in (30,54):
        check_movie(n)
