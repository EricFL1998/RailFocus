"""Extract frames from recorded Compose demonstrations for random access per cut."""
from pathlib import Path
import subprocess

ROOT = Path(__file__).resolve().parent
CACHE = ROOT.parents[2] / "build" / "film40" / "frames"
REELS = {"window-transition": (280, 31.25), "carriage-junctions": (545, 31.25),
         "orbit": (234, 125 / 6)}

def prepare():
    for name, (count, fps) in REELS.items():
        video = ROOT / "assets" / (name + ".mp4")
        folder = CACHE / name
        folder.mkdir(parents=True, exist_ok=True)
        if all((folder / f"{i}.jpg").is_file() and (folder / f"{i}.jpg").stat().st_mtime >= video.stat().st_mtime for i in range(count)):
            continue
        subprocess.run(["ffmpeg", "-v", "error", "-y", "-i", str(video), "-an",
                        "-q:v", "1", "-start_number", "0", str(folder / "%d.jpg")], check=True)
        assert (folder / f"{count - 1}.jpg").is_file(), name

def frame(name, t):
    count, fps = REELS[name]
    return CACHE / name / f"{min(count - 1, max(0, round(fps * t)))}.jpg"

if __name__ == "__main__":
    prepare()
