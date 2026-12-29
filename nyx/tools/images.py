"""Assemble les images de docs/images.
tests/run.sh ecrans Vitrine,DiagTest,LearnTest,CanLiveTest
python3 tools/car3d/home.py tests/target/shots /tmp/accueils
python3 tools/car3d/xray.py tests/target/shots d-xray 226 8 /tmp/rayons-x.png
python3 tools/images.py tests/target/shots /tmp/accueils /tmp/rayons-x.png ../docs/images"""
import os, sys
sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), 'car3d'))
from PIL import Image
shots, homes, xray, out = sys.argv[1:5]; os.makedirs(out, exist_ok=True)
def sheet(name, files, cols, w, gap=12, back=(24, 24, 27)):
    ims = [f if isinstance(f, Image.Image) else Image.open(f) for f in files]; h = w * ims[0].height // ims[0].width; rows = -(-len(ims) // cols)
    s = Image.new('RGB', (cols * w + (cols - 1) * gap, rows * h + (rows - 1) * gap), back)
    for i, im in enumerate(ims): s.paste(im.convert('RGB').resize((w, h), Image.LANCZOS), (i % cols * (w + gap), i // cols * (h + gap)))
    s.save('%s/%s.jpg' % (out, name), quality=88, optimize=True, progressive=True)
home = lambda n: '%s/%s.png' % (homes, n)
sheet('accueil', [home('nyx')], 1, 1280)
sheet('themes', [home(n) for n in 'papierL verre atelier heritage lagon tokyo rallye carbone orbite hexagone fluo cielL'.split()], 3, 640)
sheet('meteo', ['%s/f-%s-meteo.png' % (shots, n) for n in ('papierL', 'nyx')], 2, 800)
sheet('rayons-x', [xray], 1, 1280)
sheet('can', ['%s/%s.png' % (shots, n) for n in ('l1', 'v1')], 2, 800)
from gl import render
sheet('voiture', [render(('park', 'low'), 215, 14, w=1400, h=900), render(('park', 'low'), 325, 14, w=1400, h=900), render(('park',), 215, 22, opened=(1, 2, 3, 4, 5, 6), w=1400, h=900), render(('park', 'left', 'brake'), 325, 22, opened=(6,), w=1400, h=900)], 2, 700, 0, (0, 0, 0))
