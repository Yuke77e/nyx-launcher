"""Top view of the car in layers (body, each door, bonnet, tailgate), for the door window: assets/car/doors/.
Each layer has the car as it is (…r.png) and a drawing of it (…m.png: red = lines, green = what it is made of, alpha = where it is)."""
import sys,os; os.environ.setdefault('NOIR',os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__)))))
sys.path.insert(0,os.path.dirname(os.path.abspath(__file__)))
import gl; from gl import *
from scipy import ndimage as nd
OUT=sys.argv[1]; os.makedirs(OUT,exist_ok=True)
SS=3; PPM=132*SS                                   # pixels for a metre, oversampled
X0,X1,Z0,Z1=-1.10,1.10,-2.42,2.42                  # the ground covered
w,h=int(round((X1-X0)*PPM)),int(round((Z1-Z0)*PPM)); w-=w%SS; h-=h%SS
print('size',w//SS,h//SS)
def ortho(x0,x1,z0,z1):
    # seen from above, the front at the top
    M=np.zeros((4,4),'f'); M[0,0]=2/(x1-x0); M[0,3]=-(x1+x0)/(x1-x0); M[1,2]=-2/(z1-z0); M[1,3]=(z1+z0)/(z1-z0); M[2,1]=-1/2.; M[2,3]=.6; M[3,3]=1; return M
VS='attribute vec3 aPos;attribute vec4 aNor;uniform mat4 uMVP,uModel;varying vec3 n;varying float y;void main(){vec4 p=uModel*vec4(aPos,1.);gl_Position=uMVP*p;n=mat3(uModel)*aNor.xyz;y=p.y;}'
FS='precision highp float;varying vec3 n;varying float y;uniform float uM,uPass;void main(){vec3 q=normalize(n);if(q.y<0.)q=-q;if(uPass<.5)gl_FragColor=vec4(uM/255.,q.x*.5+.5,q.z*.5+.5,1.);else{float v=clamp(y/2.,0.,1.)*255.;gl_FragColor=vec4(floor(v)/255.,fract(v),0.,1.);}}'
p=glCreateProgram()
for t,s_ in((GL_VERTEX_SHADER,VS),(GL_FRAGMENT_SHADER,FS)):
    s=glCreateShader(t); glShaderSource(s,s_); glCompileShader(s); assert glGetShaderiv(s,GL_COMPILE_STATUS),glGetShaderInfoLog(s); glAttachShader(p,s)
glLinkProgram(p)
def grab():
    return np.frombuffer(glReadPixels(0,0,w,h,GL_RGBA,GL_UNSIGNED_BYTE),'u1').reshape(h,w,4)[::-1]
VP=ortho(X0,X1,Z0,Z1)
def ids(want,opened):
    out=[]
    for ps in(0,1):
        glViewport(0,0,w,h); glDisable(GL_BLEND); glEnable(GL_DEPTH_TEST); glDepthMask(True); glDepthFunc(GL_LESS); glClearColor(1,0,0,0) if ps==0 else glClearColor(0,0,0,0); glClear(GL_COLOR_BUFFER_BIT|GL_DEPTH_BUFFER_BIT)
        glUseProgram(p); mat4(glGetUniformLocation(p,'uMVP'),VP); glUniform1f(glGetUniformLocation(p,'uPass'),ps)
        a,n_=glGetAttribLocation(p,'aPos'),glGetAttribLocation(p,'aNor'); glEnableVertexAttribArray(a)
        if n_>=0: glEnableVertexAttribArray(n_)
        for mat,part,vb,ib,ni in gl.mesh:
            if not want(part): continue
            M=partM(part,opened) if part in opened else partM(6,opened) if part==15 and 6 in opened else np.eye(4)
            mat4(glGetUniformLocation(p,'uModel'),M); glUniform1f(glGetUniformLocation(p,'uM'),mat+1)
            glBindBuffer(GL_ARRAY_BUFFER,vb); glVertexAttribPointer(a,3,GL_FLOAT,False,20,ctypes.c_void_p(0))
            if n_>=0: glVertexAttribPointer(n_,4,GL_SHORT,True,20,ctypes.c_void_p(12))
            glBindBuffer(GL_ELEMENT_ARRAY_BUFFER,ib); glDrawElements(GL_TRIANGLES,ni,GL_UNSIGNED_SHORT,ctypes.c_void_p(0))
        out.append(grab().copy())
    a,b=out; return a[...,0].astype(int)-1,a[...,1:3].astype('f')/127.5-1,(b[...,0]+b[...,1]/255.)/255*2,a[...,3]>127
def real(want,opened):
    gl.render((),0,80,1.,w=600,h=480,ss=1,compact=False)      # sets the shader's lights
    glViewport(0,0,w,h); glClearColor(0,0,0,0); glColorMask(True,True,True,True); glDepthMask(True); glEnable(GL_DEPTH_TEST); glDepthFunc(GL_LESS); glDisable(GL_BLEND); glClear(GL_COLOR_BUFFER_BIT|GL_DEPTH_BUFFER_BIT)
    hide=[q for q in range(1,16) if not want(q)]+([] if want(0) else [0])
    gl.car(VP,np.array([0.,7.,-3.4]),opened,hide,(),0.,False)
    return grab().astype('f')
def small(a): return a.reshape(h//SS,SS,w//SS,SS,-1).mean((1,3))
G={0:'paint',1:'glass'}
def lines(m,n,y,on,part=None):
    e=np.zeros(m.shape,bool)
    g=np.where(np.isin(m,[2,3,10,12,13,14,15,16,17,18,19]),2,m); g[~on]=-1       # plastics and trims together
    for ax in(0,1):
        d=np.diff(g,axis=ax)!=0; dy=np.abs(np.diff(y,axis=ax))>.030; dn=np.abs(np.diff(n,axis=ax)).sum(-1)>.30
        k=(d|dy|dn)&~( (np.take(g,range(1,g.shape[ax]),ax)==2)&(np.take(g,range(g.shape[ax]-1),ax)==2)&~dy )
        if ax==0: e[1:]|=k
        else: e[:,1:]|=k
    # specks go, lines are made of the same width
    lab,c=nd.label(e,np.ones((3,3))); sz=nd.sum(e,lab,range(1,c+1)); keep=np.zeros(c+1,bool); keep[1:]=sz>SS*22; e=keep[lab]
    return nd.binary_dilation(e,iterations=1)
KIND=np.zeros(64); KIND[:]=90
for k,v in {0:255,1:40,2:90,3:200,4:180,5:60,6:220,7:140,8:140,9:220,10:60,12:75,13:70,14:75,15:70,16:60}.items(): KIND[k]=v
def save(name,want,opened,clip=None):
    r=real(want,opened); m,n,y,on=ids(want,opened)
    if clip is not None: r=r*clip[...,None]; on=on&clip
    e=lines(m,n,y,on)&nd.binary_dilation(on,iterations=2)
    a=small(on.astype('f')*255)[...,0]; L=np.clip(small(e.astype('f')*255)[...,0]*1.25,0,255); g=small(np.where(on,KIND[np.clip(m,0,63)],0).astype('f'))[...,0]; g=np.where(a>0,g*255/np.maximum(a,1),0)
    mp=np.stack([L,g,np.zeros_like(g),np.maximum(a,L)],-1)
    r=small(r); al=r[...,3:4]; r=np.concatenate([np.where(al>0,r[...,:3]*255/np.maximum(al,1),0),al],-1)
    ys,xs=np.nonzero(np.maximum(mp[...,3],r[...,3])>3); box=(xs.min(),ys.min(),xs.max()+1,ys.max()+1)
    for s_,q in(('r',r),('m',mp)): Image.fromarray(np.clip(q,0,255).round().astype('u1'),'RGBA').crop(box).save('%s/%s%s.png'%(OUT,name,s_))
    print(name,*box); return box
doors=(1,2,3,4,5,6); tail=lambda q:q in(6,15)
owner=lambda q:6 if tail(q) else q if q in(1,2,3,4,5) else 0
# what each part covers when all is shut
_,_,yb,ob=ids(lambda q:owner(q)==0,{}); vis={}
allY=np.where(ob,yb,-1); own=np.where(ob,0,-1)
for k in doors:
    _,_,y,o=ids(lambda q,k=k:owner(q)==k,{}); f=o&(y>allY); allY[f]=y[f]; own[f]=k
save('body',lambda q:owner(q)==0,{})
for k in doors: save('shut%d'%k,lambda q,k=k:owner(q)==k,{},nd.binary_dilation(own==k,iterations=1))
for k in(1,2,3,4): save('open%d'%k,lambda q,k=k:owner(q)==k,{})
save('open5',lambda q:owner(q)==5,{5:1.}); save('open6',lambda q:owner(q)==6,{6:1.})
# the small car of the "Tableau" page, all shut: body 675 pixels long from y = 42, centred on x = 188.5 (Car.TopView), and its lamps
al=real(lambda q:True,{}); m,_,_,on=ids(lambda q:True,{}); body=on&np.isin(m,(0,1,2,5,6,7)); ys=np.nonzero(body[:,w//2-60:w//2+60].any(1))[0]; k=675/(ys.max()+1-ys.min()); size=(round(w*k),round(h*k)); at=(round(188.5-w*k/2),round(42-ys.min()*k))
def lay(img,name):
    c=Image.new('RGBA',(378,760)); c.paste(img.resize(size,Image.LANCZOS),at); c.save(os.path.join(os.path.dirname(OUT.rstrip('/')),name))
a=al[...,3:4]; lay(Image.fromarray(np.concatenate([np.where(a>0,al[...,:3]*255/np.maximum(a,1),0),a],-1).clip(0,255).round().astype('u1'),'RGBA'),'car_top.png')
for name,q in(('head',6),('tail',7)):
    z=np.zeros((h,w,4),'u1'); z[on&(m==q)]=255; lay(Image.fromarray(z,'RGBA'),'car_top_%s.png'%name)
