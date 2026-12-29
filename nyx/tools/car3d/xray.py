"""Lays the X-ray view of the diagnostic page (XrayView.java) over a picture made by tests/java/DiagTest.java.
python3 tools/car3d/xray.py <folder of the shots> <name, e.g. d-xray> <x> <y> <output>"""
import json, os, struct, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import gl
from gl import *
shots, name, X, Y, out = sys.argv[1], sys.argv[2], int(sys.argv[3]), int(sys.argv[4]), sys.argv[5]
s = json.load(open('%s/%s.json' % (shots, name))); w, h = s['w'] * 2, s['h'] * 2
gl.J = open(NOIR_ + '/src/dev/noir/launcher/XrayView.java').read()
G, P_, S_ = prog('GVS', 'GFS'), prog('PVS', 'PFS'), prog('SVS', 'SFS')
b = open(shots + '/parts.bin', 'rb').read(); o = 0; parts = []
while o < len(b):
    layer, n_ = struct.unpack_from('>ii', b, o); o += 8; v = np.frombuffer(b, '>f4', n_, o).astype('f'); o += n_ * 4
    vb = glGenBuffers(1); glBindBuffer(GL_ARRAY_BUFFER, vb); glBufferData(GL_ARRAY_BUFFER, v.nbytes, v, GL_STATIC_DRAW); parts.append((layer, vb, n_ // 6))
def begin(p):
    glUseProgram(p); glUniformMatrix4fv(u(p, 'uMVP'), 1, False, np.array(s['mvp'], 'f')); glUniform3f(u(p, 'uEye'), *s['eye'])
    if p != P_: [glUniform4f(u(p, k), *t) for k, t in zip(('uFl', 'uFr', 'uRl', 'uRr'), s['tyre'])]
    a = glGetAttribLocation(p, 'aPos'), glGetAttribLocation(p, 'aNor'); [glEnableVertexAttribArray(k) for k in a]; return a
def part(a, i, alpha):
    glUniform1f(u(P_, 'uAlpha'), alpha); glUniform3f(u(P_, 'uColor'), *s['part'][i][:3]); glUniform1f(u(P_, 'uHot'), s['part'][i][3])
    glBindBuffer(GL_ARRAY_BUFFER, parts[i][1]); glVertexAttribPointer(a[0], 3, GL_FLOAT, False, 24, ctypes.c_void_p(0)); glVertexAttribPointer(a[1], 3, GL_FLOAT, False, 24, ctypes.c_void_p(12)); glDrawArrays(GL_TRIANGLES, 0, parts[i][2])
def shell(a, vb, ib, ni):
    glBindBuffer(GL_ARRAY_BUFFER, vb); glVertexAttribPointer(a[0], 3, GL_FLOAT, False, 20, ctypes.c_void_p(0)); glVertexAttribPointer(a[1], 4, GL_SHORT, True, 20, ctypes.c_void_p(12))
    glBindBuffer(GL_ELEMENT_ARRAY_BUFFER, ib); glDrawElements(GL_TRIANGLES, ni, GL_UNSIGNED_SHORT, ctypes.c_void_p(0))
glViewport(0, 0, w, h); glDepthMask(True); glClearColor(*s['bg'], 1); glClear(GL_COLOR_BUFFER_BIT | GL_DEPTH_BUFFER_BIT); glEnable(GL_DEPTH_TEST); glDisable(GL_BLEND); TIRE = consts['TIRE']
if s['solid']:
    a = begin(S_); glUniform1f(u(S_, 'uGhost'), 0)
    for mat, p, vb, ib, ni in mesh:
        if p == 9: continue
        k = s['mat'][str(mat)]; glUniform1f(u(S_, 'uTyre'), float(mat == TIRE)); glUniform3f(u(S_, 'uColor'), *k[:3]); glUniform3f(u(S_, 'uKind'), *k[3:6]); shell(a, vb, ib, ni)
    glClear(GL_DEPTH_BUFFER_BIT); glEnable(GL_BLEND); glBlendFunc(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA); a = begin(P_)
    for i in range(len(parts)):
        if s['part'][i][3] > 0: part(a, i, .62)
else:
    a = begin(P_); on = [i for i in range(len(parts)) if s['layers'][parts[i][0]] and s['part'][i][3] >= 0]
    for i in on: part(a, i, 1)
    glEnable(GL_BLEND); glBlendFunc(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA); glDepthFunc(GL_GREATER); glDepthMask(False)
    for i in on:
        if s['part'][i][3] > 0: part(a, i, .38)
    glDepthFunc(GL_LESS); glBlendFunc(*(GL_ZERO, GL_ONE_MINUS_SRC_COLOR) if s['light'] else (GL_ONE, GL_ONE)); a = begin(G); glUniform3f(u(G, 'uColor'), *s['skin']); glUniform1f(u(G, 'uScan'), s['scan'])
    for mat, p, vb, ib, ni in mesh:
        k = s['glow'].get('%d,%d' % (mat, p))
        if k and (p in (7, 8) or s['layers'][0]): glUniform2f(u(G, 'uGlow'), *k); glUniform1f(u(G, 'uTyre'), float(mat == TIRE)); shell(a, vb, ib, ni)
car = Image.frombytes('RGBA', (w, h), glReadPixels(0, 0, w, h, GL_RGBA, GL_UNSIGNED_BYTE)).transpose(Image.FLIP_TOP_BOTTOM).convert('RGB').resize((w // 2, h // 2), Image.LANCZOS)
page = Image.open('%s/diag-%s.png' % (shots, name)).convert('RGBA'); full = Image.new('RGBA', page.size, (0, 0, 0, 255)); full.paste(car, (X, Y)); full.alpha_composite(page); full.convert('RGB').save(out)
