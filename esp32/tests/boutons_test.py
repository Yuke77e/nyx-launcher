"""Boutons du volant : appui court au relachement, appui long des qu'il dure, deux boutons a la fois ignores."""
import os, sys, tempfile
os.environ['KOMBI_DIR'] = tempfile.mkdtemp(); sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), '..')); sys.dont_write_bytecode = True
import kombi


def run(*presses):
    """presses : (duree en secondes, octet 0 de 0x1A8)"""
    out = []; k = kombi.Keys(lambda s: out.append(s.strip())); t = 0
    for hold, b in presses:
        k.frame(0x1A8, bytes([b, 0]), t)
        for _ in range(int(hold * 20)): t += .05; k.tick(t); k.frame(0x1A8, bytes([b, 0]), t)
    return out


for what, want, presses in (
        ('court', ['B:08=1'], ((.3, 8), (1, 0))),
        ('long', ['B:08=2'], ((2, 8), (1, 0))),
        ('deux a la fois', [], ((.2, 8), (.3, 12), (2, 8), (1, 0))),
        ('deux courts', ['B:08=1', 'B:08=1'], ((.2, 8), (.2, 0), (.2, 8), (.2, 0)))):
    got = run(*presses); assert got == want, (what, got)
print('ok')
