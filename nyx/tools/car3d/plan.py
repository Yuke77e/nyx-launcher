"""The sheet behind the theme Atelier: the car from the side, from above and from the front as lines, with its measures.
Writes assets/shaders/plan.map (two bytes width, two bytes height, then one byte a point) and a picture to look at."""
import sys,os; os.environ.setdefault('NOIR',os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__)))))
sys.path.insert(0,os.path.dirname(os.path.abspath(__file__)))
import gl; from gl import *
from scipy import ndimage as nd
from PIL import Image,ImageDraw,ImageFont
NOIR=os.environ['NOIR']; SS=3
VS='attribute vec3 aPos;attribute vec4 aNor;uniform mat4 uMVP;varying vec3 n;varying vec3 q;void main(){gl_Position=uMVP*vec4(aPos,1.);n=aNor.xyz;q=aPos;}'
FS='precision highp float;varying vec3 n;varying vec3 q;uniform float uM,uPass;uniform vec3 uEye;void main(){vec3 k=normalize(n);if(dot(k,uEye)<0.)k=-k;if(uPass<.5)gl_FragColor=vec4(uM/255.,k*.5+.5);else{float v=clamp(dot(q,uEye)/6.+.5,0.,1.)*255.;gl_FragColor=vec4(floor(v)/255.,fract(v),0.,1.);}}'
p=glCreateProgram()
for t,s_ in((GL_VERTEX_SHADER,VS),(GL_FRAGMENT_SHADER,FS)):
    s=glCreateShader(t); glShaderSource(s,s_); glCompileShader(s); assert glGetShaderiv(s,GL_COMPILE_STATUS),glGetShaderInfoLog(s); glAttachShader(p,s)
glLinkProgram(p)
def view(right,up,eye,a0,a1,b0,b1,ppm):
    w,h=int(round((a1-a0)*ppm))*SS,int(round((b1-b0)*ppm))*SS
    M=np.zeros((4,4),'f'); r,u,e=(np.array(v,'f') for v in(right,up,eye))
    M[0,:3]=r*2/(a1-a0); M[0,3]=-(a1+a0)/(a1-a0); M[1,:3]=u*2/(b1-b0); M[1,3]=-(b1+b0)/(b1-b0); M[2,:3]=-e/3.2; M[3,3]=1
    out=[]
    for ps in(0,1):
        glViewport(0,0,w,h); glDisable(GL_BLEND); glEnable(GL_DEPTH_TEST); glDepthMask(True); glDepthFunc(GL_LESS); glClearColor(1,0,0,0) if ps==0 else glClearColor(0,0,0,0); glClear(GL_COLOR_BUFFER_BIT|GL_DEPTH_BUFFER_BIT)
        glUseProgram(p); mat4(glGetUniformLocation(p,'uMVP'),M); glUniform1f(glGetUniformLocation(p,'uPass'),ps); glUniform3f(glGetUniformLocation(p,'uEye'),*[float(x) for x in e])
        a,n_=glGetAttribLocation(p,'aPos'),glGetAttribLocation(p,'aNor'); glEnableVertexAttribArray(a)
        if n_>=0: glEnableVertexAttribArray(n_)
        for mat,part,vb,ib,ni in gl.mesh:
            glUniform1f(glGetUniformLocation(p,'uM'),mat+1); glBindBuffer(GL_ARRAY_BUFFER,vb); glVertexAttribPointer(a,3,GL_FLOAT,False,20,ctypes.c_void_p(0))
            if n_>=0: glVertexAttribPointer(n_,4,GL_SHORT,True,20,ctypes.c_void_p(12))
            glBindBuffer(GL_ELEMENT_ARRAY_BUFFER,ib); glDrawElements(GL_TRIANGLES,ni,GL_UNSIGNED_SHORT,ctypes.c_void_p(0))
        out.append(np.frombuffer(glReadPixels(0,0,w,h,GL_RGBA,GL_UNSIGNED_BYTE),'u1').reshape(h,w,4)[::-1].copy())
    a,b=out; m=a[...,0].astype(int)-1; n=a[...,1:4].astype('f')/127.5-1; y=(b[...,0]+b[...,1]/255.)/255*6; on=b[...,3]>127
    g=np.where(np.isin(m,[2,3,10,12,13,14,15,16,17,18,19]),2,m); g[~on]=-1; e=np.zeros(m.shape,bool)
    for ax in(0,1):
        d=np.diff(g,axis=ax)!=0; dy=np.abs(np.diff(y,axis=ax))>.035; dn=np.abs(np.diff(n,axis=ax)).sum(-1)>.42
        dn&=(np.take(on,range(1,on.shape[ax]),ax)&np.take(on,range(on.shape[ax]-1),ax))
        k=(d|dy|dn)&~((np.take(g,range(1,g.shape[ax]),ax)==2)&(np.take(g,range(g.shape[ax]-1),ax)==2)&~dy)
        if ax==0: e[1:]|=k
        else: e[:,1:]|=k
    lab,c=nd.label(e,np.ones((3,3))); sz=nd.sum(e,lab,range(1,c+1)); keep=np.zeros(c+1,bool); keep[1:]=sz>SS*26; e=keep[lab]
    e=nd.binary_dilation(e,iterations=1).astype('f')*255
    return np.clip(e.reshape(h//SS,SS,w//SS,SS).mean((1,3))*1.15,0,255)
W,H=1280,720; T=np.zeros((H,W),'f')
def lay(a,x,y): T[y:y+a.shape[0],x:x+a.shape[1]]=np.maximum(T[y:y+a.shape[0],x:x+a.shape[1]],a)
P=156
Z=(-2.45,2.45); side=view((0,0,-1),(0,1,0),(1,0,0),*Z,-.05,1.65,P); top=view((0,0,-1),(-1,0,0),(0,1,0),*Z,-1.10,1.10,P); front=view((1,0,0),(0,1,0),(0,0,1),-1.10,1.10,-.05,1.65,P)
sx,sy,ty,fx=452,58,346,66; lay(side,sx,sy); lay(top,sx,ty); lay(front,fx,sy)
# axes, measures
im=Image.fromarray(T.astype('u1')); big=im.resize((W*2,H*2),1); d=ImageDraw.Draw(big); F=ImageFont.truetype(NOIR+'/assets/fonts/ShareTech-Regular.ttf',30)
def ext(a,lo=40): ys,xs=np.nonzero(a>lo); return xs.min(),xs.max(),ys.min(),ys.max()
def ln(x0,y0,x1,y1,v=150,wd=2): d.line((x0*2,y0*2,x1*2,y1*2),fill=v,width=wd)
def axis(x0,y0,x1,y1):
    n=int(max(abs(x1-x0),abs(y1-y0))/26)
    for i in range(n+1):
        for a,b in((0,.62),(.76,.86)):
            f,g=min(1,(i+a)/n),min(1,(i+b)/n); ln(x0+(x1-x0)*f,y0+(y1-y0)*f,x0+(x1-x0)*g,y0+(y1-y0)*g,105)
def dim(a,b,at,text,upright=False,foot=0):
    q=lambda x,y:(y,x) if upright else (x,y)
    for e in(a,b): ln(*q(e,at-7),*q(e,at+5),130)
    if foot: [ln(*q(e,min(foot,at)),*q(e,max(foot,at)),80) for e in(a,b)]
    ln(*q(a,at),*q(b,at),150)
    for e,s_ in((a,1),(b,-1)): d.polygon([(2*u,2*v) for u,v in(q(e,at),q(e+s_*11,at-2.6),q(e+s_*11,at+2.6))],fill=175)
    w=d.textlength(text,font=F); m=Image.new('L',(int(w)+20,38),0); ImageDraw.Draw(m).text((10,2),text,font=F,fill=205)
    if upright: m=m.rotate(90,expand=True)
    cx,cy=q((a+b),at*2); big.paste(m,(int(cx-m.width/2),int(cy-m.height/2)))
a0,a1,b0,b1=ext(side); x0,x1,y0,y1=sx+a0,sx+a1,sy+b0,sy+b1
c0,c1,d0,d1=ext(top); t0,t1=ty+d0,ty+d1
e0,e1,g0,g1=ext(front); f0,f1=fx+e0,fx+e1
wheel=lambda z:sx+(2.45-z)*P
ln(28,y1,1252,y1,120)
axis(x0-30,(t0+t1)/2,x1+30,(t0+t1)/2); axis((f0+f1)/2,y0-22,(f0+f1)/2,y1+22)
dim(x0,x1,y0-26,'4541',foot=y0+10); dim(t0,t1,x1+44,'1980',True,foot=x1-20); dim(f0,f1,y1+30,'1980',foot=y1)
import json; Wz=json.loads(os.environ.get('AXLES','[1.36,-1.355]')); r=.31*P
for z in Wz:
    x=wheel(z); axis(x,y1-r-52,x,y1+26); axis(x-52,y1-r,x+52,y1-r)
dim(wheel(max(Wz)),wheel(min(Wz)),y1+30,'2715')
# the corner where a drawing says what it is
bx,by=66,y1+92; ln(bx,by,bx+300,by); ln(bx,by+118,bx+300,by+118); ln(bx,by,bx,by+118); ln(bx+300,by,bx+300,by+118); ln(bx,by+44,bx+300,by+44,110); ln(bx+190,by+44,bx+190,by+118,110); ln(bx,by+80,bx+300,by+80,110)
d.text((2*bx+22,2*by+22),os.environ.get('PLAN_NAME','NYX  Break'),font=ImageFont.truetype(NOIR+'/assets/fonts/ShareTech-Regular.ttf',42),fill=215)
for (x,y,s_) in((12,50,os.environ.get('PLAN_SUB','Voiture libre')),(202,50,'1 : 25'),(12,87,'Nyx'),(202,87,'A1')): d.text(((bx+x)*2,(by+y)*2),s_,font=F,fill=170)
im=big.resize((W,H),1); o=sys.argv[1] if len(sys.argv)>1 else '/tmp/plan'; im.save(o+'.png')
open(NOIR+'/assets/shaders/plan.map','wb').write(bytes((W>>8,W&255,H>>8,H&255))+im.tobytes())
print(x0,x1,f0,f1,(x1-x0)/P,(f1-f0)/P)
