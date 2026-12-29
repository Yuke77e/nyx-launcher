import os,sys,math,ctypes
os.environ.setdefault('NOIR',os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))); sys.path.insert(0,os.path.dirname(os.path.abspath(__file__)))
import numpy as np, gl as G
from OpenGL.GLES2 import *
from PIL import Image
c=G.consts; w,h,ss=1280,720,2
FQ="""precision highp float; varying vec3 vN; varying vec3 vW; varying float vA; varying vec3 vO; uniform vec3 uEye; uniform vec3 uColor; uniform float uGloss,uMetal,uEmitMode,uPick,uBack;
void main(){ vec3 N=normalize(vN), V=normalize(uEye-vW); if(dot(N,V)<0.0) N=-N; vec3 R=reflect(-V,N); float nv=max(dot(N,V),0.0), fr=0.04+0.96*pow(1.0-nv,5.0);
 if(uPick<0.5){ vec2 a=vW.xy, d=R.xy; float A=dot(d,d)+1e-4, B=dot(a,d), C=dot(a,a)-14.0; float t=(-B+sqrt(max(B*B-A*C,0.0)))/A; float z=clamp((vW.z+t*R.z+24.0)/48.0,0.0,0.999999);
  vec3 e=fract(z*vec3(1.0,255.0,65025.0)); e-=e.yzz*vec3(1.0/255.0,1.0/255.0,0.0); gl_FragColor=vec4(e,1.0); }
 else { bool pnt=uGloss>0.95&&uMetal>0.75, gls=uEmitMode>4.5&&uEmitMode<5.5; float ao=clamp(vA*1.35+0.05,0.0,1.0);
  float g=pnt?0.50+0.50*fr:gls?0.16+0.84*fr:uMetal>0.6?0.80*uGloss:uGloss*(0.10+0.9*fr); if(R.y<-0.05) g*=smoothstep(-0.75,-0.05,R.y); gl_FragColor=vec4(g*ao,pnt?1.0:0.0,gls?1.0:0.0,1.0);} }"""
_s=G.src; G.src=lambda n: FQ if n=='FQ' else _s(n); PQ=G.prog('VS','FQ')
def view(yaw,pitch,dist,target,fov):
    y,p=math.radians(yaw),math.radians(pitch); t=np.array(target,float); eye=t+dist*np.array([math.sin(y)*math.cos(p),math.sin(p),math.cos(y)*math.cos(p)]); return G.persp(fov,w/h,.5,60)@G.look(eye,t),eye
def qpass(VP,eye,pick,mir):
    W,H=w*ss,h*ss; glViewport(0,0,W,H); glClearColor(0,0,0,0); glClear(GL_COLOR_BUFFER_BIT|GL_DEPTH_BUFFER_BIT); glEnable(GL_DEPTH_TEST); glDisable(GL_BLEND); glUseProgram(PQ); u=lambda n:glGetUniformLocation(PQ,n)
    G.mat4(u('uMVP'),VP); glUniform3f(u('uEye'),*eye); glUniform1f(u('uPick'),pick); ap,an=glGetAttribLocation(PQ,'aPos'),glGetAttribLocation(PQ,'aNor'); glEnableVertexAttribArray(ap); glEnableVertexAttribArray(an)
    for mat,part,vb,ib,ni in G.mesh:
        if part==9 or (mir and mat in G.SKIPM): continue
        M=G.rotp(None,part,0.) if part in(7,8) else G.hand() if part==13 else np.eye(4); glUniform1f(u('uSteer'),G.math.radians(STEER) if part in(7,12) else 0.); glUniform3f(u('uWiper'),0,0,0); glUniform4f(u('uReach'),0,0,0,0)
        G.mat4(u('uModel'),M); glUniformMatrix3fv(u('uNorm'),1,False,np.ascontiguousarray(M[:3,:3].T,'f')); k=G.mats[mat]; glUniform1f(u('uMetal'),k.get('metal',0)); glUniform1f(u('uGloss'),k.get('gloss',.2)); glUniform1f(u('uEmitMode'),k.get('mode',0))
        glBindBuffer(GL_ARRAY_BUFFER,vb); glVertexAttribPointer(ap,3,GL_FLOAT,False,20,ctypes.c_void_p(0)); glVertexAttribPointer(an,4,GL_SHORT,True,20,ctypes.c_void_p(12)); glBindBuffer(GL_ELEMENT_ARRAY_BUFFER,ib); glDrawElements(GL_TRIANGLES,ni,GL_UNSIGNED_SHORT,ctypes.c_void_p(0))
    glDisableVertexAttribArray(ap); glDisableVertexAttribArray(an); glBindBuffer(GL_ARRAY_BUFFER,0); glBindBuffer(GL_ELEMENT_ARRAY_BUFFER,0)
    return np.frombuffer(glReadPixels(0,0,W,H,GL_RGBA,GL_UNSIGNED_BYTE),'u1').reshape(H,W,4)[::-1].astype('f')/255
STEER=14.
def luma(yaw,pitch,dist,target,fov,flip=False):
    y,p=math.radians(yaw),math.radians(pitch); t=np.array(target,float); eye=t+dist*np.array([math.sin(y)*math.cos(p),math.sin(p),math.cos(y)*math.cos(p)])
    L=G.look
    if flip: G.look=lambda e,c: L(e,c)@np.diag([1.,-1.,1.,1.]).astype('f')
    glDisable(GL_CULL_FACE)
    r=G.render((), 0,0,w=w*ss,h=h*ss,ss=ss,target=t,eye=eye,fov=fov,ground=None,disc=(0,0,0),ring=(0,0,0),steer=STEER*14.5); G.look=L; return r
if __name__=='__main__':
    G.W,G.H
    tiles=[]
    for v in ((212,7,8.4,(0,.55,0),30),(222,9,8.4,(0,.55,0),30),(148,6,8.4,(0,.55,0),30),(40,7,8.4,(0,.6,0),30)):
        r=luma(*v); print(r.shape,r.max()); tiles.append(Image.fromarray((np.clip(r[...,:3],0,255)).astype('u1')).resize((640,360)))
    s=Image.new('RGB',(1280,720)); [s.paste(t,(i%2*640,i//2*360)) for i,t in enumerate(tiles)]; s.save('/tmp/show.png')
