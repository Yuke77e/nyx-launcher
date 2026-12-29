import os,sys,ctypes
os.environ['PYOPENGL_PLATFORM']='egl'; os.environ['EGL_PLATFORM']='surfaceless'; os.environ['LIBGL_ALWAYS_SOFTWARE']='1'
import numpy as np
from OpenGL import EGL
from OpenGL.GLES3 import *
from PIL import Image
D=os.path.dirname(os.path.dirname(os.path.abspath(__file__)))+'/assets/shaders/'
d=EGL.eglGetDisplay(EGL.EGL_DEFAULT_DISPLAY); EGL.eglInitialize(d,None,None); EGL.eglBindAPI(EGL.EGL_OPENGL_ES_API)
cfg=(EGL.EGLConfig*1)(); n=ctypes.c_long(); EGL.eglChooseConfig(d,[EGL.EGL_SURFACE_TYPE,EGL.EGL_PBUFFER_BIT,EGL.EGL_RENDERABLE_TYPE,EGL.EGL_OPENGL_ES3_BIT if hasattr(EGL,'EGL_OPENGL_ES3_BIT') else 0x40,EGL.EGL_RED_SIZE,8,EGL.EGL_GREEN_SIZE,8,EGL.EGL_BLUE_SIZE,8,EGL.EGL_ALPHA_SIZE,8,EGL.EGL_NONE],cfg,1,n)
sf=EGL.eglCreatePbufferSurface(d,cfg[0],[EGL.EGL_WIDTH,16,EGL.EGL_HEIGHT,16,EGL.EGL_NONE]); cx=EGL.eglCreateContext(d,cfg[0],EGL.EGL_NO_CONTEXT,[EGL.EGL_CONTEXT_CLIENT_VERSION,3,EGL.EGL_NONE]); EGL.eglMakeCurrent(d,sf,sf,cx)
R=lambda n:open(D+n+'.glsl').read()
V='#version 300 es\nout vec2 vAt; void main(){ vec2 c=vec2(gl_VertexID==1?3.0:-1.0,gl_VertexID==2?3.0:-1.0); vAt=vec2(c.x*0.5+0.5,0.5-c.y*0.5); gl_Position=vec4(c,0,1);}'
def prog(f):
    p=glCreateProgram()
    for t,s_ in((GL_VERTEX_SHADER,V),(GL_FRAGMENT_SHADER,f)):
        s=glCreateShader(t); glShaderSource(s,s_); glCompileShader(s)
        if not glGetShaderiv(s,GL_COMPILE_STATUS): raise SystemExit(glGetShaderInfoLog(s).decode())
        glAttachShader(p,s)
    glLinkProgram(p); assert glGetProgramiv(p,GL_LINK_STATUS); return p
P={}
def usemap(p):
    if 'map' not in P:
        b=open(D+'plan.map','rb').read(); w,h=b[0]<<8|b[1],b[2]<<8|b[3]; t=glGenTextures(1); glActiveTexture(GL_TEXTURE3); glBindTexture(GL_TEXTURE_2D,t); glPixelStorei(GL_UNPACK_ALIGNMENT,1); glTexImage2D(GL_TEXTURE_2D,0,GL_R8,w,h,0,GL_RED,GL_UNSIGNED_BYTE,b[4:])
        for a,c in((GL_TEXTURE_MIN_FILTER,GL_LINEAR),(GL_TEXTURE_MAG_FILTER,GL_LINEAR),(GL_TEXTURE_WRAP_S,GL_CLAMP_TO_EDGE),(GL_TEXTURE_WRAP_T,GL_CLAMP_TO_EDGE)): glTexParameteri(GL_TEXTURE_2D,a,c)
        glActiveTexture(GL_TEXTURE0); P['map']=t
    glUniform1i(glGetUniformLocation(p,'uMap'),3)
def maps(p,kind):
    if kind+'m' not in P:
        b=open(D+{'body':'body','orbit':'earth'}[kind]+'.map','rb').read(); w,h=b[0]<<8|b[1],b[2]<<8|b[3]; n=w*h; glPixelStorei(GL_UNPACK_ALIGNMENT,1); L=[]
        for u,(f,g,t,o) in enumerate([(GL_RG16F,GL_RG,GL_HALF_FLOAT,4),(GL_RG8,GL_RG,GL_UNSIGNED_BYTE,4+4*n)] if kind=='body' else [(GL_RGBA8,GL_RGBA,GL_UNSIGNED_BYTE,4)]):
            i=glGenTextures(1); glActiveTexture(GL_TEXTURE3+u); glBindTexture(GL_TEXTURE_2D,i); glTexImage2D(GL_TEXTURE_2D,0,f,w,h,0,g,t,b[o:o+n*4 if u==0 else None]); L.append(i)
            for a,c in((GL_TEXTURE_MIN_FILTER,GL_LINEAR),(GL_TEXTURE_MAG_FILTER,GL_LINEAR),(GL_TEXTURE_WRAP_S,GL_CLAMP_TO_EDGE),(GL_TEXTURE_WRAP_T,GL_CLAMP_TO_EDGE)): glTexParameteri(GL_TEXTURE_2D,a,c)
        P[kind+'m']=L
    for u,i in enumerate(P[kind+'m']): glActiveTexture(GL_TEXTURE3+u); glBindTexture(GL_TEXTURE_2D,i)
    glActiveTexture(GL_TEXTURE0); glUniform1i(glGetUniformLocation(p,'uMap'),3); glUniform1i(glGetUniformLocation(p,'uMap2'),4)
def target(w,h):
    t=glGenTextures(1); glBindTexture(GL_TEXTURE_2D,t); glTexImage2D(GL_TEXTURE_2D,0,GL_RGBA,w,h,0,GL_RGBA,GL_UNSIGNED_BYTE,None)
    for a,b in((GL_TEXTURE_MIN_FILTER,GL_LINEAR),(GL_TEXTURE_MAG_FILTER,GL_LINEAR),(GL_TEXTURE_WRAP_S,GL_CLAMP_TO_EDGE),(GL_TEXTURE_WRAP_T,GL_CLAMP_TO_EDGE)): glTexParameteri(GL_TEXTURE_2D,a,b)
    f=glGenFramebuffers(1); glBindFramebuffer(GL_FRAMEBUFFER,f); glFramebufferTexture2D(GL_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_TEXTURE_2D,t,0); return t,f,w,h
def rgb(c): return [(c>>16&255)/255,(c>>8&255)/255,(c&255)/255]
def scene(kind,hues,bg,light,t,w=1280,h=720,speed=0.,sky=None,push=0.):
    if kind not in P: P[kind]=prog(R('common')+R(kind)+R('finish'))
    p=P[kind]; k=(w,h)
    if k not in P: P[k]=target(w,h)
    glBindFramebuffer(GL_FRAMEBUFFER,P[k][1]); glViewport(0,0,w,h); glUseProgram(p); L=lambda n:glGetUniformLocation(p,n)
    glUniform2f(L('uSize'),w,h); glUniform1f(L('uTime'),t); glUniform1f(L('uLight'),float(light)); glUniform1f(L('uSpeed'),speed); glUniform1f(L('uPush'),push); glUniform1f(L('uUnit'),h/720.); glUniform3f(L('uBg'),*rgb(bg)); glUniform1i(L('uHues'),len(hues)); glUniform3fv(L('uHue'),len(hues),np.array([rgb(c) for c in hues],'f'))
    if kind=='orbit' and sky is None: sky=ORB.get('now',[46.6,.4,-23.3,82.])+[.35,0,0,0,0,0,0,0]
    if sky is not None: glUniform4fv(L('uSky'),3,np.array(sky,'f'))
    if kind=='plan': usemap(p)
    if kind in('body','orbit'): maps(p,kind)
    glDrawArrays(GL_TRIANGLES,0,3); return np.frombuffer(glReadPixels(0,0,w,h,GL_RGBA,GL_UNSIGNED_BYTE),'u1').reshape(h,w,4)[::-1,:,:3]
RAIN=[0xE0A04A,0xD6467E,0x7A4DF0,0x2F7DF2,0x22BFC4,0x35B57A,0x7A4DF0,0xD6467E]
ORB={}
S={'silk':[(RAIN,0x0B0B0E,0),(RAIN,0xEFEFF4,1)],
'mesh':[([0x0F3A52,0x1C6A7E,0x46345F,0xB0604A,0x101E3C,0xCB9A70],0x0A1118,0),([0xA9D3E2,0x86C2CB,0xC9B8E4,0xF3B79A,0xB4C6EA,0xF8DDB8],0xE9EFF3,1)],
'dots':[([0xF5F5F3],0x050505,0),([0x111110],0xEDEDEA,1)],'metal':[([0x97A3AD],0x0C0E10,0),([0xB4BEC7],0xCDD4DA,1)],
'leaves':[([0xFFC48A,0x3B2A1C],0x16110D,0),([0xFFF9EC,0x3B2A1C],0xE9DFCE,1)],
'shapes':[([0x7C9A58,0xB98A52,0x4E8A86,0x7E769F,0xA8705E],0x11140F,0),([0xB5D08F,0xF0C794,0xA5D3CC,0xCDC3EA,0xF0B9A6],0xEEF1E4,1)],
'grid':[([0x4589FF,0x3DDBD9],0x121212,0),([0x0F62FE,0x007D79],0xFFFFFF,1)],
'chrome':[([0x6E7BFF,0xB06BE8,0xFF8FB0,0xFFC98A,0x8FE8D0,0x5AA8FF],0x050507,0),([0xAEB8FF,0xE0B4FF,0xFFC4D6,0xFFE2B8,0xBDF5E6,0xA9D4FF],0xE6E8EE,1)],
'trails':[([0xFF2B2B,0xFFE3B8,0xFF9A3C],0x07080B,0),([0xD8332E,0xF0A33A,0x6F86A8],0xEBE9E6,1)],
'water':[([0x07384A,0x0E6E80,0xA8FFF0],0x04141C,0),([0x2FA9BE,0x8FE0E4,0xFFFFFF],0xDDF3F4,1)],
'relief':[([0xFAFAFA,0xFAFAFA],0x09090B,0),([0x18181B,0x18181B],0xFAFAFA,1)],
'fibre':[([0xFFD400,0xF4F4F2],0x08090A,0),([0xFFC800,0x17181A],0xEDEEF0,1)],
'quilt':[([0x1F4538,0xE8C48E],0x070D0A,0),([0xD3DBCB,0xA87C46],0xE3E6DB,1)],
'lamps':[([0xFFB45E,0xE0603A,0xD88FA0],0x17100E,0),([0xFFCF96,0xF2A07E,0xF5C6C0],0xF6EADD,1)],
'wood':[([0x8A5428,0x2E170B],0x120A06,0),([0xC99459,0x7C4A22],0xE9DCC6,1)],
'plan':[([0xDCEBFF,0x14467F],0x0C3059,0),([0x1C4E8C,0xFFFFFF],0xEEF2F6,1)],
'segment':[([0x3DF5C4,0xFF9A2E],0x030706,0),([0x1E2A20,0x1E2A20],0xBFC9B4,1)],
'lanes':[([0xF2F3EF,0xFFE9C4],0x17191C,0),([0xFFFFFF,0xFFFFFF],0xA9ADB2,1)],
'neon':[([0xFF3D9A,0x2FE0FF,0x8A5CFF],0x07060F,0),([0xFF6FB5,0x5CC9F2,0xA98BFF],0xEDE8F4,1)],
'dust':[([0xC98A4E,0x8A5A34,0xFFE3AE],0x0E0A07,0),([0xD9AC74,0xA9743F,0xFFFFFF],0xEFE4D3,1)],
'headup':[([0x7DF9D8,0xFFC45E],0x000000,0),([0x0D6E66,0xB45A00],0xF7F8F8,1)],
'night':[([0x8CCBEA,0xFF7A1A,0xFFF2DC],0x070A10,0),([0x7FB4D6,0xF07A2A,0xFFFFFF],0xE6ECF1,1)],
'telemetry':[([0xB45CFF,0x35D07F,0xFFD02E,0xE8ECF2],0x08090C,0),([0x8A35E0,0x12924F,0xC98A00,0x20242C],0xF1F3F5,1)],
'livery':[([0x00A79D,0x1D3F8F,0xE5322D,0xF4F5F6],0x17191C,0),([0x00A79D,0x24489C,0xE5322D,0x24272B],0xD6D9DC,1)],
'pixels':[([0xFFD23E,0xFF4F8B,0x5B3FD6,0x8C86B8],0x120B2E,0),([0xFFB52E,0xFF7FA8,0x8FA6F2,0x6A6690],0xF4ECF8,1)],
'boost':[([0xFF3B22,0xFF8A2A,0xF2EFEA],0x0A0A0B,0),([0xD8301A,0xF08A3A,0x1A1A1C],0xE9E8E6,1)],
'spectrum':[([0x3CFFD0,0x7A3DFF],0x0B0813,0),([0x5B21E6,0x00A383],0xE9E6F5,1)],
'dyno':[([0xFF4B3E,0x4FA3FF,0xDDE3EA],0x0E1114,0),([0xCF2A1E,0x1F62C4,0x2A3038],0xF4F2ED,1)],
'flow':[([0x5CC8FF,0x4CF0A0,0x2A5CFF],0x04060A,0),([0x1E7FE0,0x10A060,0x8FB8FF],0xEDF1F6,1)],
'alu':[([0xC9CBCE,0xC8AC74,0x7A5232],0x1A1A1A,0),([0xB9B9B5,0xB39A6B,0xC79A64],0xE4E2DD,1)],
'steps':[([0xE2382B,0xF07A1E,0xF2C431,0xEDE6D6,0xFF3B2A],0x1A1917,0),([0xD9362A,0xE8731C,0xECBB2A,0xFBF7EE,0xE0301F],0xD8D2C6,1)],
'dial':[([0x14406E,0xE6EDF2,0xD8203A],0x050C17,0),([0x1E3A78,0xFFFFFF,0xC8102E],0xEDEEEC,1)],
'tacho':[([0xE8101F,0xF5F6FA,0xD5D8DE],0x08090B,0),([0xD5001C,0x1A1B1F,0xC4C8CE],0xE6E7E9,1)],
'body':[([0xF4F8FF,0x9DB8D8,0xC4CCD6],0x08090B,0),([0xFFFFFF,0x8FA3BC,0xD6DBE2],0xE9EBEE,1)],
'cells':[([0xFFC21A,0xFFF0B8,0xC9CDD4],0x0B0B0C,0),([0xD79A00,0xFFE9A8,0x8E939C],0xE6E6E4,1)],
'orbit':[([0x7FE0FF,0x4C9BFF,0xFFB95C],0x02040A,0),([0x0B5CAD,0x8EC2F2,0xE08A1E],0xE3EDF7,1)],
'plates':[([0x2D3760,0x12173A,0xFFB52E,0x0C1024],0x11152B,0),([0xAEBFE6,0x3D4F97,0xF2A21C,0x23283A],0xC3CFEA,1)],
'aurora':[([0x39F0A0,0x7A5CFF,0x1A3A6E],0x05070F,0),([0x7FE3BE,0xB9A8F5,0xBFD4F2],0xEEF3FA,1)]}
if __name__=='__main__':      # python3 tools/grounds.py body plan : the still pictures shown when the chip cannot draw
    for k in sys.argv[1:] or S:
        for h,b,l in S[k]: Image.fromarray(scene(k,h,b,l,14.,speed=.25,push=.55)).resize((640,360),Image.LANCZOS if k!='pixels' else Image.BOX).save(D+k+('-light' if l else '-dark')+'.jpg',quality=88)
