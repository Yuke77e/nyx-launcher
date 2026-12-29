"""Lays the 3D car over the pictures of the home screen made by tests/java/Fix53.java (Robolectric draws no OpenGL).
python3 tools/car3d/home.py <folder of the shots> <output folder> [names...]"""
import os, re, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from gl import *
shots, out = sys.argv[1:3]; os.makedirs(out, exist_ok=True); place = {}
for l in open(shots + '/fix53.txt'):
    m = re.match(r'CAR f-(\S+) (\d+) (\d+) (\d+) (\d+) \[(.*?)\]\[(.*?)\]', l)
    if m: place[m[1]] = [int(m[i]) for i in range(2, 6)], tuple(float(x) for x in m[6].split(',')), tuple(float(x) for x in m[7].split(','))
for n in sys.argv[3:] or sorted(place):
    (x, y, w, h), disc, ring = place[n]
    b = np.asarray(Image.open('%s/f-%s-home.png' % (shots, n)).convert('RGB')).astype('f').copy()
    a = np.asarray(render(('park', 'low'), 215, 14, w=w * 2, h=h * 2, ground=None, disc=disc, ring=ring)).astype('f')
    b[y:y + h, x:x + w] = b[y:y + h, x:x + w] * (1 - a[..., 3:] / 255) + a[..., :3]      # premultiplied
    Image.fromarray(b.clip(0, 255).astype('u1')).save('%s/%s.png' % (out, n))
