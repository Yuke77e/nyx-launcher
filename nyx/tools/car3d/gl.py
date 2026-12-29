"""Offscreen render of the launcher's real GLSL (taken from Car3DView.java) with Mesa GLES2."""
import os,re,sys,math,struct,ctypes
os.environ['PYOPENGL_PLATFORM']='egl'; os.environ['EGL_PLATFORM']='surfaceless'; os.environ['LIBGL_ALWAYS_SOFTWARE']='1'
import numpy as np
from OpenGL import EGL
from OpenGL.GLES2 import *
from PIL import Image
import os; NOIR_=os.environ.get('NOIR',os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__)))))
J=open(NOIR_+'/src/dev/noir/launcher/Car3DView.java').read()
def src(n):
    m=re.search(r'static final String '+n+r' =\s*(.*?);\n(?=\s*(?://|static|/\*|\n))',J,re.S)
    return ''.join(re.findall(r'"((?:[^"\\]|\\.)*)"',m.group(1))).replace('\\n','\n')
d=EGL.eglGetDisplay(EGL.EGL_DEFAULT_DISPLAY); EGL.eglInitialize(d,None,None); EGL.eglBindAPI(EGL.EGL_OPENGL_ES_API)
cfg=(EGL.EGLConfig*1)(); n=ctypes.c_long()
EGL.eglChooseConfig(d,[EGL.EGL_SURFACE_TYPE,EGL.EGL_PBUFFER_BIT,EGL.EGL_RENDERABLE_TYPE,EGL.EGL_OPENGL_ES2_BIT,EGL.EGL_RED_SIZE,8,EGL.EGL_GREEN_SIZE,8,EGL.EGL_BLUE_SIZE,8,EGL.EGL_ALPHA_SIZE,8,EGL.EGL_DEPTH_SIZE,24,EGL.EGL_NONE],cfg,1,n)
W,H=2600,2000
sf=EGL.eglCreatePbufferSurface(d,cfg[0],[EGL.EGL_WIDTH,W,EGL.EGL_HEIGHT,H,EGL.EGL_NONE])
cx=EGL.eglCreateContext(d,cfg[0],EGL.EGL_NO_CONTEXT,[EGL.EGL_CONTEXT_CLIENT_VERSION,2,EGL.EGL_NONE]); EGL.eglMakeCurrent(d,sf,sf,cx)
def prog(v,f):
    p=glCreateProgram()
    for t,n_ in((GL_VERTEX_SHADER,v),(GL_FRAGMENT_SHADER,f)):
        s=glCreateShader(t); glShaderSource(s,src(n_)); glCompileShader(s)
        if not glGetShaderiv(s,GL_COMPILE_STATUS): raise SystemExit(n_+': '+str(glGetShaderInfoLog(s)))
        glAttachShader(p,s)
    glLinkProgram(p); assert glGetProgramiv(p,GL_LINK_STATUS),glGetProgramInfoLog(p); return p
QP=prog('QVS','QFS'); PP=prog('PVS','PFS'); P=prog('VS','FS'); D=prog('DVS','DFS'); S=prog('SVS','SFS'); BL=prog('BVS','BFS') if 'String BVS' in J else None
def load(path):
    global hinge
    b=open(path,'rb').read(); _,ver,ng=struct.unpack_from('<4sii',b,0); o=12; hinge=[None]; M=[]
    for k in range(6): hinge.append(struct.unpack_from('<7f',b,o)); o+=28
    for g in range(ng):
        mat,part,nv,ni=struct.unpack_from('<iiii',b,o); o+=16
        vb,ib=glGenBuffers(2); glBindBuffer(GL_ARRAY_BUFFER,vb); glBufferData(GL_ARRAY_BUFFER,nv*20,b[o:o+nv*20],GL_STATIC_DRAW); o+=nv*20
        glBindBuffer(GL_ELEMENT_ARRAY_BUFFER,ib); glBufferData(GL_ELEMENT_ARRAY_BUFFER,ni*2,b[o:o+ni*2],GL_STATIC_DRAW); o+=ni*2+(ni%2)*2
        M.append((mat,part,vb,ib,ni))
    return M
mesh=load(os.environ.get('MESH',NOIR_+'/assets/car/car3d.bin')); mirmesh=load(os.environ['MIR']) if 'MIR' in os.environ else mesh
consts={n:int(v) for n,v in re.findall(r'\b([A-Z]+) = (\d+)\b',J)}
mats={}
for m in re.finditer(r'case ([A-Z]+):(.*?)break;',J[J.index('void material(int m)'):],re.S):
    v=dict(re.findall(r'\b(r|g|b|metal|gloss|rough|mode|grain) = ([\d.]+)f?;',m.group(2))); mats[consts[m.group(1)]]={k:float(x) for k,x in v.items()}|{'paint':m.group(1)=='PAINT'}
halos=re.findall(r'(if \(.*?\)[^\n]*?)?\s*halo\((sg \* [^;]*?)\);',J)
_u={}
def u(p,n):
    if (p,n) not in _u: _u[p,n]=glGetUniformLocation(p,n)
    return _u[p,n]
_r=np.random.RandomState(7).rand(900,3).astype('f'); DROPS=np.zeros((1800,4),'f'); DROPS[0::2,:3]=_r; DROPS[1::2,:3]=_r; DROPS[1::2,3]=1
WIPE0=dict(s=600.,gap=600.,T=1.5)
def reach(a): d=a-.829; return 0. if a<.001 else .218*math.exp(-d*d/.1296) if d<0 else .048+.170*math.exp(-d*d/.046)
def wangle(w): return 0. if w['s']>=w['T'] else .85*(1-math.cos(2*math.pi*w['s']/w['T']))
def rangle(w): return 0. if w['s']>=w['T'] else 1.5*(1-math.cos(2*math.pi*w['s']/w['T']))
RWIPE0=dict(s=600.,gap=600.,T=1.6)
CUR=dict(wipe=0.,steer=0.,rear=0.)
STUDIO=dict(rain=0.,flakes=0.,wet=0.,frost=0.,ground=0.,snow=0.,amb=(1,1,1),sun=(0,0,0),dir=(-.5,.6,.6))
def rotp(M,part,wheel):      # wheels, same as partMatrix
    z=-1.5058 if part==7 else 1.1802; c,s=math.cos(-wheel),math.sin(-wheel); R=np.eye(4); R[1:3,1:3]=[[c,-s],[s,c]]; pv=np.array([0,.316,z]); R[:3,3]=pv-R[:3,:3]@pv; return R
def hand():
    x,yy,z=0.,.36966,.92915; a=math.radians(CUR['steer']); c,s=math.cos(a),math.sin(a); M=np.eye(4); M[:3,:3]=[[c+x*x*(1-c),x*yy*(1-c)-z*s,x*z*(1-c)+yy*s],[yy*x*(1-c)+z*s,c+yy*yy*(1-c),yy*z*(1-c)-x*s],[z*x*(1-c)-yy*s,z*yy*(1-c)+x*s,c+z*z*(1-c)]]; o=np.array([-.345,.8745,-.402]); M[:3,3]=o-M[:3,:3]@o; return M
def persp(f,a,n_,z):
    t=1/math.tan(math.radians(f)/2); return np.array([[t/a,0,0,0],[0,t,0,0],[0,0,(z+n_)/(n_-z),2*z*n_/(n_-z)],[0,0,-1,0]],'f')
def look(e,c):
    f=c-e; f/=np.linalg.norm(f); s=np.cross(f,[0,1,0]); s/=np.linalg.norm(s); q=np.cross(s,f)
    m=np.eye(4); m[0,:3]=s; m[1,:3]=q; m[2,:3]=-f; m[:3,3]=-m[:3,:3]@e; return m.astype('f')
BIT=dict(park=1,low=2,high=4,fogF=8,fogR=16,left=32,right=64,rev=128,brake=256)
quad=np.array([-1,-1,-1,1,1,-1,1,1],'f')
LAMP=None
RF={}
def mat4(l,m): glUniformMatrix4fv(l,1,False,np.ascontiguousarray(m.T,'f'))
def _plate():
    from PIL import ImageDraw,ImageFont
    q=2; im=Image.new('RGBA',(1040*q,220*q),(243,243,238,255)); d_=ImageDraw.Draw(im); m=2*q; F_=NOIR_+'/assets/fonts/Inter-SemiBold.otf'
    for x in(0,476): d_.rectangle([x*m,0,(x+44)*m,110*m],fill=(10,58,156,255))
    for k in range(12):
        a=2*math.pi*k/12; cx_,cy_=22+math.sin(a)*13.5,30-math.cos(a)*13.5; d_.polygon([((cx_+math.sin(math.pi*i/5)*(3.3 if i%2==0 else 1.32))*m,(cy_-math.cos(math.pi*i/5)*(3.3 if i%2==0 else 1.32))*m) for i in range(10)],fill=(255,210,26,255))
    d_.text((22*m,94*m),'F',font=ImageFont.truetype(F_,42*m),fill='white',anchor='ms'); d_.text((498*m,94*m),'',font=ImageFont.truetype(F_,32*m),fill='white',anchor='ms')
    f=ImageFont.truetype(F_,106*m); T_='AB-123-CD'; w=f.getlength(T_)/m; k=min(.86,408/w); t=Image.new('L',(int(w*m)+8,110*m),0); ImageDraw.Draw(t).text((t.width/2,93.5*m),T_,font=f,fill=255,anchor='ms'); t=t.resize((int(t.width*k),t.height),Image.LANCZOS); im.paste((17,17,19,255),(int(260*m-t.width/2),0),t)
    r=Image.new('L',im.size,0); ImageDraw.Draw(r).rounded_rectangle([0,0,im.width-1,im.height-1],9*m,fill=255); im.putalpha(r); return im.resize((1024,256),Image.LANCZOS)
PLT=_plate(); ptx=glGenTextures(1); glBindTexture(GL_TEXTURE_2D,ptx); glTexImage2D(GL_TEXTURE_2D,0,GL_RGBA,1024,256,0,GL_RGBA,GL_UNSIGNED_BYTE,PLT.tobytes()); glGenerateMipmap(GL_TEXTURE_2D); glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_LINEAR_MIPMAP_LINEAR)
PLC=np.array([float(x) for x in re.findall(r'-?[\d.]+',re.search(r'PLATES = \{(.*?)\}',J,re.S).group(1).replace('f',''))],'f')
def plates(VP,opened,lit,amb=1.):
    glUseProgram(PP); a_,b_=glGetAttribLocation(PP,'aPos'),glGetAttribLocation(PP,'aUv'); glBindBuffer(GL_ARRAY_BUFFER,0); glEnableVertexAttribArray(a_); glEnableVertexAttribArray(b_); q=PLC.reshape(8,5); xyz=np.ascontiguousarray(q[:,:3]); uv=np.ascontiguousarray(q[:,3:])
    glVertexAttribPointer(a_,3,GL_FLOAT,False,0,xyz); glVertexAttribPointer(b_,2,GL_FLOAT,False,0,uv)
    for k in(0,1): mat4(u(PP,'uMVP'),VP@(partM(6,opened) if k and 6 in opened else np.eye(4))); glUniform1f(u(PP,'uLight'),(.80 if k==0 else .74+.22*lit)*min(1,amb+(0 if k==0 else .4*lit))); glDrawArrays(GL_TRIANGLE_STRIP,k*4,4)
    glDisableVertexAttribArray(a_); glDisableVertexAttribArray(b_)
def partM(part,opened):
    e_=opened[part] if isinstance(opened,dict) else 1.; e_=e_*e_*(3-2*e_)
    hh=hinge[part]; c,s=math.cos(math.radians(hh[6]*e_)),math.sin(math.radians(hh[6]*e_)); x,yy,z=hh[3:6]; M=np.eye(4)
    R=np.array([[c+x*x*(1-c),x*yy*(1-c)-z*s,x*z*(1-c)+yy*s],[yy*x*(1-c)+z*s,c+yy*yy*(1-c),yy*z*(1-c)-x*s],[z*x*(1-c)-yy*s,z*yy*(1-c)+x*s,c+z*z*(1-c)]]); M[:3,:3]=R; pv=np.array(hh[:3]); M[:3,3]=pv-R@pv; return M
SKIPM=[consts[k] for k in('INTERIOR','LEATHER','LINER','TRIM','BAY','SCREEN')]
def car(VP,eye,opened,hide,hidemat,wheel,mirrored):
    glUseProgram(P); mat4(u(P,'uMVP'),VP); glUniform3f(u(P,'uEye'),*eye)
    ap,an=glGetAttribLocation(P,'aPos'),glGetAttribLocation(P,'aNor'); glEnableVertexAttribArray(ap); glEnableVertexAttribArray(an)
    tr=(consts['GLASS'],consts['CLEAR'])
    for mat,part,vb,ib,ni in [x for x in (mirmesh if mirrored else mesh) if x[0] not in tr]+[(-1-x[0],)+x[1:] for x in (mirmesh if mirrored else mesh) if x[0] in tr]+[x for x in (mirmesh if mirrored else mesh) if x[0] in tr]:
        glColorMask(*[mat>=0]*4); mat_=mat; mat=mat if mat>=0 else -1-mat
        if mat_ in tr: glDepthFunc(GL_LEQUAL); glEnable(GL_BLEND); glBlendFunc(GL_ONE,GL_ONE_MINUS_SRC_ALPHA); glDepthMask(False)
        if part in hide or mat in hidemat: continue
        if part==9 and (mirrored or not(5 in opened or 5 in hide)): continue
        if mirrored and mat in SKIPM: continue
        M=partM(part,opened) if part in opened else partM(6,opened) if part==15 and 6 in opened else rotp(None,part,wheel) if part in(7,8) else hand() if part==13 else np.eye(4)
        glUniform1f(u(P,'uSteer'),math.radians(max(-36,min(36,CUR['steer']/14.5))) if part in(7,12) else 0.); glUniform3f(u(P,'uWiper'),*((-.620,.030,CUR['wipe']*.7965) if part==10 else (-.0853,.0216,CUR['wipe']) if part in(11,14) else (.0035,-.0004,-CUR['rear']) if part==15 else (0,0,0)))
        mat4(u(P,'uModel'),M); glUniformMatrix3fv(u(P,'uNorm'),1,False,np.ascontiguousarray(M[:3,:3].T,'f'))
        glUniform4f(u(P,'uReach'),*((.97228,.23382,reach(CUR['wipe']),2. if part==11 else 100.) if part in(11,14) else (0,0,0,-1.) if part==15 else (0,0,0,0)))
        k=mats[mat]; glUniform3f(u(P,'uColor'),k['r'],k['g'],k['b']); glUniform1f(u(P,'uMetal'),k.get('metal',0)); glUniform1f(u(P,'uGloss'),k.get('gloss',.2)); glUniform1f(u(P,'uRough'),k.get('rough',.5)); glUniform1f(u(P,'uEmitMode'),k.get('mode',0)); glUniform1f(u(P,'uGrain'),k.get('grain',0)); glUniform1f(u(P,'uBack'),.92 if k['paint'] else 0)
        glBindBuffer(GL_ARRAY_BUFFER,vb); glVertexAttribPointer(ap,3,GL_FLOAT,False,20,ctypes.c_void_p(0)); glVertexAttribPointer(an,4,GL_SHORT,True,20,ctypes.c_void_p(12))
        glBindBuffer(GL_ELEMENT_ARRAY_BUFFER,ib); glDrawElements(GL_TRIANGLES,ni,GL_UNSIGNED_SHORT,ctypes.c_void_p(0))
    glColorMask(True,True,True,True); glDepthFunc(GL_LESS); glDisable(GL_BLEND); glDepthMask(True); glDisableVertexAttribArray(ap); glDisableVertexAttribArray(an); glBindBuffer(GL_ARRAY_BUFFER,0); glBindBuffer(GL_ELEMENT_ARRAY_BUFFER,0)
def blur(VP,sc,om,wheel):
    k=min(1,max(0,(om-12)/50)); k=k*k*(3-2*k)
    if not BL or k<=0: return
    glUseProgram(BL); glDepthMask(False); glEnable(GL_BLEND); glBlendFuncSeparate(GL_SRC_ALPHA,GL_ONE_MINUS_SRC_ALPHA,GL_ONE,GL_ONE_MINUS_SRC_ALPHA); mat4(u(BL,'uVP'),VP); glUniform2f(u(BL,'uB'),k,wheel); glUniform3f(u(BL,'uL'),*[a_+.5*b_ for a_,b_ in zip(sc['amb'],sc['sun'])])
    l=glGetAttribLocation(BL,'aC'); glBindBuffer(GL_ARRAY_BUFFER,0); glEnableVertexAttribArray(l); glVertexAttribPointer(l,2,GL_FLOAT,False,8,quad); a=math.radians(max(-36,min(36,CUR['steer']/14.5)))
    for w in range(4): fr=w<2; glUniform4f(u(BL,'uW'),-1. if w%2==0 else 1.,-1.5058 if fr else 1.1802,math.cos(a) if fr else 1.,math.sin(a) if fr else 0.); glDrawArrays(GL_TRIANGLE_STRIP,0,4)
    glDisableVertexAttribArray(l); glDisable(GL_BLEND); glDepthMask(True)
def render(state,yaw,pitch,zoom=1.,opened=(),w=1520,h=1240,ss=2,compact=True,target=None,eye=None,hide=(),hidemat=(),near=.5,fov=28,scene=STUDIO,wheel=0.,road=0.,drive=0.,blink=True,t=100.,wipe=WIPE0,rwipe=RWIPE0,melt=(0,0,0,0),steer=0.,speed=0.,driven=0.,ground=(0,0,0),disc=(.10,.10,.11),ring=(.3,.3,.32)):      # ground None: see-through, returns premultiplied RGBA
    OVER=lambda:glBlendFuncSeparate(GL_SRC_ALPHA,GL_ONE_MINUS_SRC_ALPHA,GL_ONE,GL_ONE_MINUS_SRC_ALPHA); G_=(0,0,0,0) if ground is None else (*ground,1)
    CUR.update(wipe=wangle(wipe),rear=rangle(rwipe),steer=steer); TT=t
    glViewport(0,0,w,h); on=lambda n:float(n in state)
    glClearColor(*G_); glClear(GL_COLOR_BUFFER_BIT|GL_DEPTH_BUFFER_BIT); glEnable(GL_DEPTH_TEST)
    a=w/h; fit=max(2.7/max(.6,min(a,2.2))*1.25,2.55); dist=fit/math.tan(math.radians(14))*(.92 if compact else 1)*zoom
    y,p=math.radians(yaw),math.radians(pitch); t=np.array([0,.55,0.]) if target is None else np.array(target,float)
    eye=np.array(eye,float) if eye is not None else t+dist*np.array([math.sin(y)*math.cos(p),math.sin(p),math.cos(y)*math.cos(p)])
    V=look(eye,t); VP=persp(fov,a,near,60)@V
    tail=max(on('brake'),.3*max(on('park'),on('low'))); bl,br=on('left')*blink,on('right')*blink; sc=scene; mirror=sc['wet']>.05
    if isinstance(opened,dict): opened={k_:v_ for k_,v_ in opened.items() if v_>.001}
    glUseProgram(P); glUniform1f(u(P,'uPx'),2*math.tan(math.radians(14))/(globals().get('PXH') or h/ss)); glUniform2f(u(P,'uBlink'),bl,br); glUniform4f(u(P,'uFront'),on('park'),on('low'),on('high'),on('fogF')); glUniform4f(u(P,'uRear'),tail,on('brake'),on('rev'),on('fogR')); glUniform3f(u(P,'uAmb'),*sc['amb']); glUniform3f(u(P,'uSun'),*sc['sun']); glUniform3f(u(P,'uSunDir'),*sc['dir']); glUniform1f(u(P,'uFrost'),sc['frost']); glUniform1f(u(P,'uTime'),TT); glUniform3f(u(P,'uWipe'),wipe['s'],wipe['gap'],wipe['T']); glUniform3f(u(P,'uWipeR'),rwipe['s'],rwipe['gap'],rwipe['T']); glUniform4f(u(P,'uMelt'),*melt); glUniform2f(u(P,'uFall'),sc['rain'],sc['snow'])
    if mirror and 'uRefl' in J:
        if (w,h) not in RF:
            t_=glGenTextures(1); glActiveTexture(GL_TEXTURE1); glBindTexture(GL_TEXTURE_2D,t_); glTexImage2D(GL_TEXTURE_2D,0,GL_RGBA,w,h,0,GL_RGBA,GL_UNSIGNED_BYTE,None)
            for k_,v_ in((GL_TEXTURE_MIN_FILTER,GL_LINEAR),(GL_TEXTURE_MAG_FILTER,GL_LINEAR),(GL_TEXTURE_WRAP_S,GL_CLAMP_TO_EDGE),(GL_TEXTURE_WRAP_T,GL_CLAMP_TO_EDGE)): glTexParameteri(GL_TEXTURE_2D,k_,v_)
            glActiveTexture(GL_TEXTURE0); old_=glGetIntegerv(GL_FRAMEBUFFER_BINDING); d_=glGenRenderbuffers(1); rb_=glGetIntegerv(GL_RENDERBUFFER_BINDING); glBindRenderbuffer(GL_RENDERBUFFER,d_); glRenderbufferStorage(GL_RENDERBUFFER,GL_DEPTH_COMPONENT16,w,h); glBindRenderbuffer(GL_RENDERBUFFER,rb_)
            b_=glGenFramebuffers(1); glBindFramebuffer(GL_FRAMEBUFFER,b_); glFramebufferTexture2D(GL_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_TEXTURE_2D,t_,0); glFramebufferRenderbuffer(GL_FRAMEBUFFER,GL_DEPTH_ATTACHMENT,GL_RENDERBUFFER,d_); assert glCheckFramebufferStatus(GL_FRAMEBUFFER)==GL_FRAMEBUFFER_COMPLETE; glBindFramebuffer(GL_FRAMEBUFFER,old_); RF[w,h]=(t_,b_)
        old_=glGetIntegerv(GL_FRAMEBUFFER_BINDING); glBindFramebuffer(GL_FRAMEBUFFER,RF[w,h][1]); glClear(GL_COLOR_BUFFER_BIT|GL_DEPTH_BUFFER_BIT); glUseProgram(P)
    if mirror: MV=VP@np.diag([1.,-1.,1.,1.]); glUniform2f(u(P,'uFall'),0,0); car(MV,eye*np.array([1,-1,1]),opened,hide,hidemat,wheel,True); glUniform2f(u(P,'uFall'),sc['rain'],sc['snow']); plates(MV,opened,max(on('park'),on('low')),sc['amb'][1])
    if mirror and 'uRefl' in J: glBindFramebuffer(GL_FRAMEBUFFER,old_)
    if 'uRefl' in J:
        glUseProgram(D); glUniform1i(u(D,'uRefl'),1); glUniform3f(u(D,'uSize'),1/w,1/h,float(mirror))
        if mirror: glActiveTexture(GL_TEXTURE1); glBindTexture(GL_TEXTURE_2D,RF[w,h][0]); glActiveTexture(GL_TEXTURE0)
    glDepthMask(False); glEnable(GL_BLEND); (glBlendFunc(GL_ONE,GL_ONE_MINUS_SRC_ALPHA) if ground is None else OVER()); glUseProgram(D); mat4(u(D,'uMVP'),VP)
    (glUniform4f(u(D,'uBg'),*G_) if 'uniform vec4 uBg' in J else glUniform3f(u(D,'uBg'),*G_[:3])); glUniform3f(u(D,'uDisc'),*disc); glUniform3f(u(D,'uRing'),*ring)
    glUniform3f(u(D,'uHead'),on('low'),on('high'),on('fogF')); glUniform2f(u(D,'uTail'),max(tail,on('fogR')),on('rev'))
    glUniform3f(u(D,'uAmb'),*[a_+.5*b_ for a_,b_ in zip(sc['amb'],sc['sun'])]); glUniform3f(u(D,'uEye'),*eye); (glUniform3f(u(D,'uMove'),road,drive,min(1.6,speed/3.6/30)) if BL else glUniform2f(u(D,'uMove'),road,drive)); glUniform2f(u(D,'uRain'),TT,sc['rain']); glUniform4f(u(D,'uWet'),sc['wet'],sc['ground'],sc['snow'],float(mirror))
    glBindBuffer(GL_ARRAY_BUFFER,0); s_=4.2; q=np.array([-s_,0,-s_,s_,0,-s_,-s_,0,s_,s_,0,s_],'f'); l=glGetAttribLocation(D,'aPos')
    glEnableVertexAttribArray(l); glVertexAttribPointer(l,3,GL_FLOAT,False,12,q); glDrawArrays(GL_TRIANGLE_STRIP,0,4); glDisableVertexAttribArray(l)
    glDisable(GL_BLEND); glDepthMask(True); car(VP,eye,opened,hide,hidemat,wheel,False); blur(VP,sc,speed/3.6/.316,wheel)
    glDisable(GL_BLEND); glDepthMask(True); plates(VP,opened,max(on('park'),on('low')),sc['amb'][1])
    k_=max(sc['rain'],sc['flakes'])
    if k_>0:
        sn_=sc['flakes']>0; glUseProgram(QP); glDepthMask(False); glEnable(GL_BLEND); OVER(); mat4(u(QP,'uVP'),VP); glUniform4f(u(QP,'uF'),TT,.75 if sn_ else 6.5,0. if sn_ else .22,driven); glUniform2f(u(QP,'uG'),h*.075 if sn_ else 0.,speed)
        lu=.35+.65*sc['amb'][1]; glUniform4f(u(QP,'uC'),.85*lu,.88*lu,.93*lu,.85 if sn_ else .38); glUniform1f(u(QP,'uDot'),float(sn_)); a_=glGetAttribLocation(QP,'aS'); glEnableVertexAttribArray(a_); glBindBuffer(GL_ARRAY_BUFFER,0)
        dd=DROPS[::2].copy() if sn_ else DROPS; glVertexAttribPointer(a_,4,GL_FLOAT,False,16,dd); n_=int(round(900*(.25+.75*k_))); glLineWidth(2.); glDrawArrays(GL_POINTS if sn_ else GL_LINES,0,n_ if sn_ else 2*n_); glDisableVertexAttribArray(a_); glDisable(GL_BLEND); glDepthMask(True)
    glUseProgram(S); glDepthMask(False); glEnable(GL_BLEND); glBlendFuncSeparate(GL_ONE,GL_ONE,GL_ZERO,GL_ONE); mat4(u(S,'uVP'),VP); glUniform3f(u(S,'uRight'),*V[0,:3]); glUniform3f(u(S,'uUp'),*V[1,:3])
    l=glGetAttribLocation(S,'aC'); glEnableVertexAttribArray(l); glVertexAttribPointer(l,2,GL_FLOAT,False,8,quad)
    env=dict(low=on('low'),high=on('high'),park=on('park'),fogF=on('fogF'),fogR=on('fogR'),revL=on('rev'),tail=tail,LED_R=.8,LED_G=.9,LED_B=1.)
    for sg in(-1,1):
        turn=(bl if sg<0 else br)>0
        seg=J[J.index('// front unit: dipped'):J.index('glDisableVertexAttribArray(sC)')]
        prev=True
        for line in seg.split('\n'):
            m=re.search(r'halo\((.*)\);',line)
            if not m: continue
            c=re.search(r'if \((\w+) > 0(?: && sg < 0)?\)',line)
            okc=turn if not c else env[c.group(1)]>0 and not('sg < 0' in line and sg>0)
            if 'else if (park' in line: okc=env['park']>0 and not env['high']
            if '0.930f' in line and (1 if sg<0 else 2) in opened: okc=False
            if not okc: continue
            v=[eval(x,{**env,'sg':sg}) for x in re.sub(r'(\d)f\b',r'\1',m.group(1)).split(',')]
            glUniform3f(u(S,'uCenter'),*v[:3]); glUniform1f(u(S,'uSize'),v[3]); glUniform3f(u(S,'uColor'),*[x*v[7] for x in v[4:7]]); glDrawArrays(GL_TRIANGLE_STRIP,0,4)
    glDisableVertexAttribArray(l); glDisable(GL_BLEND); glDepthMask(True)
    im=Image.frombytes('RGBA',(w,h),glReadPixels(0,0,w,h,GL_RGBA,GL_UNSIGNED_BYTE)).transpose(Image.FLIP_TOP_BOTTOM)
    if ground is None: q_=np.asarray(im,'f').reshape(h//ss,ss,w//ss,ss,4).mean((1,3)); return q_      # float premultiplied
    im=im.convert('RGB')
    return im.resize((w//ss,h//ss),Image.LANCZOS)
