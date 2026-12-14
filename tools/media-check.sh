#!/bin/bash
set -euo pipefail
root=$(cd "$(dirname "$0")/.." && pwd)
tmp=$(mktemp -d)
cd "$tmp"
javac -d . "$root"/app/src/main/java/com/gif2sticker/app/{EditSpec,StickerFormat}.java "$root"/tools/MediaCheck.java
ffmpeg -loglevel error -f lavfi -i testsrc2=s=480x240:r=24 -f lavfi -i sine=frequency=400 -t 2 -c:v mpeg4 -c:a aac input.mp4
ffmpeg -loglevel error -i input.mp4 -an input.gif
ffmpeg -loglevel error -f lavfi -i "color=black@0:s=512x512,format=rgba,drawbox=x=200:y=200:w=100:h=100:c=white:t=fill:replace=1" -frames:v 1 caption.png
java com.gif2sticker.app.MediaCheck
python3 - <<'PY'
from PIL import Image
import subprocess
for i in range(4):
    im=Image.open(f'case{i}.webp')
    assert im.size==(512,512) and im.is_animated
    im.load()
    print(i,im.n_frames,im.getpixel((250,250)),im.info)
    if i==0: assert im.convert("RGBA").getpixel((240,30))[3]==0
    if i==1:
        im.seek(im.n_frames-1)
        im.load()
        assert 2900 <= im.info["timestamp"]+im.info["duration"] <= 3100
    if i==2: assert min(im.convert("RGB").getpixel((250,250)))>230
assert b'elst' not in open('sound.m4a','rb').read()
duration=float(subprocess.check_output(['ffprobe','-v','error','-show_entries','format=duration','-of','csv=p=0','sound.m4a']))
assert 2.9<duration<3.1
print("AAC duration",duration)
PY
