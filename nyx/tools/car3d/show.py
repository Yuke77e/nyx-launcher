from bake import *
import zlib
G.plates=lambda *a: None
yaw,pitch,dist,tgt,fov=[eval(x) for x in sys.argv[1:6]] if len(sys.argv)>5 else (221,5.0,6.9,(0.12,.62,-.05),27)
VP,eye=view(yaw,pitch,dist,tgt,fov); SH=np.eye(4); SH[0,3]=.19; SH[1,3]=.015; VP=(SH@VP)
def layer(flip):
    V=VP@np.diag([1.,-1.,1.,1.]).astype('f') if flip else VP; e=eye*np.array([1,-1,1]) if flip else eye
    a=qpass(V,e,0.,flip); z=(a[...,0]+a[...,1]/255+a[...,2]/65025)*48-24; m=qpass(V,e,1.,flip); cov=m[...,3]; 
    B=lambda x:x.reshape(h,ss,w,ss).mean((1,3)); g=B(m[...,0]*cov); cv=B(cov); zz=z.reshape(h,ss,w,ss).transpose(0,2,1,3).reshape(h,w,4); cc=cov.reshape(h,ss,w,ss).transpose(0,2,1,3).reshape(h,w,4); zz=np.where(cc>0,zz,np.nan); 
    with np.errstate(all='ignore'): zs=np.nan_to_num(np.nanmedian(zz,2))
    return zs,g,cv,B(m[...,1]*cov)
z,g,cv,pnt=layer(False); z2,g2,cv2,_=layer(True)
_pp=G.persp; G.persp=lambda *a: (SH@_pp(*a)).astype('f')
lu=luma(yaw,pitch,dist,tgt,fov); Y=(lu[...,:3]@np.array([.3,.59,.11],'f'))/255
# the reflected one: the same picture seen from under the floor
lm=G.car
def mirrored():
    y,p=math.radians(yaw),math.radians(pitch); W_,H_=w*ss,h*ss; glViewport(0,0,W_,H_); glClearColor(0,0,0,0); glClear(GL_COLOR_BUFFER_BIT|GL_DEPTH_BUFFER_BIT); glEnable(GL_DEPTH_TEST); glDisable(GL_BLEND); glDepthMask(True); G.CUR.update(wipe=0.,rear=0.,steer=STEER*14.5)
    glUseProgram(G.P); glUniform1f(G.u(G.P,'uPx'),2*math.tan(math.radians(fov/2))/h); lm(VP@np.diag([1.,-1.,1.,1.]).astype('f'),eye*np.array([1,-1,1]),(),(),(),0.,True)
    a=np.frombuffer(glReadPixels(0,0,W_,H_,GL_RGBA,GL_UNSIGNED_BYTE),'u1').reshape(H_,W_,4)[::-1].astype('f')/255; return a.reshape(h,ss,w,ss,4).mean((1,3))
r=mirrored(); Yr=r[...,:3]@np.array([.3,.59,.11],'f')
import struct
from scipy import ndimage as nd
yy=(np.arange(h)+.5)/h; yy=yy[:,None]*np.ones((1,w))
# the floor is satin: what it shows is softer and fainter the further it is from the ground line of the car
bot=np.array([np.max(np.where(cv[:,x]>.5)[0]) if (cv[:,x]>.5).any() else -1 for x in range(w)],'f'); bot=np.where(bot<0,np.nan,bot); ok=~np.isnan(bot); bot=np.interp(np.arange(w),np.where(ok)[0],bot[ok]); bot=nd.gaussian_filter1d(bot,30)
far=np.clip((np.arange(h)[:,None]-bot[None])/h,0,1); fade=.62*np.exp(-far*5.5)
def soft(a): 
    b=nd.gaussian_filter(a,1.2); d=nd.gaussian_filter(a,5.); k=np.clip(far*6,0,1); return b*(1-k)+d*k
Yr_=soft(Yr)*fade; gr=soft(g2)*fade*.8; cr=soft(cv2)*fade
keep=1-cv
Yo=Y+Yr_*keep; go=g+gr*keep; co=cv+cr*keep; zo=np.where(cv>.4,z,z2)
co=np.maximum(co,0)
sh=nd.gaussian_filter(np.maximum(cv,cv2),(9,26)); 
o=struct.pack('>HH',w,h)+np.stack([zo,go],2).astype('<f2').tobytes()+(np.clip(np.stack([Yo,co],2),0,1)*255+.5).astype('u1').tobytes()
open(os.environ['NOIR']+'/assets/shaders/body.map','wb').write(o); import zlib; print(len(o),len(zlib.compress(o)))
Image.fromarray((np.clip(Yo+go*np.exp(-np.abs((zo+.5)%6-3)*3),0,1)*255).astype('u1')).save('/tmp/show.png')
