# ---- mesh helpers
def cast(o,dv,T=SHT):
    """distance from o along dv to the first triangle (nan if none)"""
    o=np.array(o,float); dv=np.array(dv,float); e1,e2=T[:,1]-T[:,0],T[:,2]-T[:,0]; h=np.cross(dv,e2); a=(e1*h).sum(1); f=1/np.where(np.abs(a)<1e-12,1e-12,a)
    s=o-T[:,0]; u_=f*(s*h).sum(1); q=np.cross(s,e1); v_=f*(q@dv); t=f*(e2*q).sum(1); ok=(np.abs(a)>1e-12)&(u_>=-1e-5)&(v_>=-1e-5)&(u_+v_<=1+1e-5)&(t>1e-4)
    return t[ok].min() if ok.any() else np.nan
SF=SHT[(SHT[:,:,2].min(1)<-.45)&(SHT[:,:,1].max(1)>.4)&(SHT[:,:,1].min(1)<1.05)]; SR=SHT[(SHT[:,:,0].max(1)>.55)&(SHT[:,:,2].max(1)>-.9)&(SHT[:,:,2].min(1)<1.0)]
def fz(x,y): t=cast((x,y,-.20),(0,0,-1),SF); return -.20-t if t==t else -.577      # dashboard face
def ty(x,z,y0=.60): t=cast((x,y0,z),(0,-1,0)); return y0-t if t==t else .45     # tunnel / floor
def sx1(y,z): t=cast((.30,y,z),(1,0,0),SR); return .30+t if t==t else .74     # door card
fz,ty,sx1=[np.vectorize(g_) for g_ in(fz,ty,sx1)]
from scipy.interpolate import RegularGridInterpolator
yg_,zg_=np.linspace(.40,.98,24),np.linspace(-.72,.92,50); Yg,Zg=np.meshgrid(yg_,zg_,indexing='ij'); SXT=RegularGridInterpolator((yg_,zg_),sx1(Yg,Zg),bounds_error=False,fill_value=None)
def sxf(y,z): y,z=np.broadcast_arrays(y,z); a=SXT(np.stack([y,z],-1)); return a if np.ndim(y) else float(np.ravel(a)[0])
def add(nm,part,v,n_,f,ao): groups.append((names.index(nm),part,np.asarray(v,float),np.asarray(n_,float),np.broadcast_to(np.asarray(ao,float),len(v)).copy(),np.asarray(f)))
def boxes(nm,L,part=0,ao=.6):
    """plain boxes: (centre, half size)"""
    vs,ns,fs=[],[],[]
    for c,h in L:
        for ax_ in range(3):
            for sg in(-1,1):
                b,d_=[q for q in range(3) if q!=ax_]; m=len(vs)
                for i,j in((-1,-1),(1,-1),(1,1),(-1,1)): p_=np.zeros(3); p_[ax_]=sg; p_[b]=i; p_[d_]=j; vs.append(np.array(c)+p_*h); n_=np.zeros(3); n_[ax_]=sg; ns.append(n_)
                fs+=[[m,m+1,m+2],[m,m+2,m+3]]
    add(nm,part,vs,ns,fs,ao)
def sheet(fun,nm,a,b,part=0,ao=.6,toward=None):
    """surface fun(A,B)->(X,Y,Z); normals turned to face the point 'toward'"""
    A,B=np.meshgrid(a,b,indexing='ij'); v=np.stack(np.broadcast_arrays(*fun(A,B)),2).astype(float)
    n_=np.cross(np.gradient(v,axis=0),np.gradient(v,axis=1)); n_/=np.linalg.norm(n_,axis=2,keepdims=True)+1e-12
    if toward is not None: s_=np.sign(((np.array(toward)-v)*n_).sum(2)); s_[s_==0]=1; n_*=s_[...,None]
    I,J=np.meshgrid(np.arange(A.shape[0]-1),np.arange(A.shape[1]-1),indexing='ij'); q=(I*A.shape[1]+J).ravel(); w_=A.shape[1]
    add(nm,part,v.reshape(-1,3),n_.reshape(-1,3),np.concatenate([np.stack([q,q+w_,q+w_+1],1),np.stack([q,q+w_+1,q+1],1)]),ao)
def disc(nm,c,ax_,r,h=.004,part=0,ao=.6,n=28):
    """short cylinder standing on c along ax_, flat top"""
    c=np.array(c,float); ax_=np.array(ax_,float); ax_/=np.linalg.norm(ax_); a_=np.cross(ax_,[.31,.9,.17]); a_/=np.linalg.norm(a_); b_=np.cross(ax_,a_); th=np.linspace(0,2*np.pi,n+1)
    q=np.outer(np.cos(th),a_)+np.outer(np.sin(th),b_); m=n+1; i=np.arange(n)
    v=np.concatenate([c+q*r,c+ax_*h+q*r,c+ax_*h+q*r,[c+ax_*h]]); n_=np.concatenate([q,q,np.tile(ax_,(m+1,1))])
    add(nm,part,v,n_,np.concatenate([np.stack([i,i+1,i+m+1],1),np.stack([i,i+m+1,i+m],1),np.stack([2*m+i,2*m+i+1,np.full(n,3*m)],1)]),ao)
def ring(nm,c,ax_,R,r,part=0,ao=.6,n=40):
    c=np.array(c,float); ax_=np.array(ax_,float); ax_/=np.linalg.norm(ax_); a_=np.cross(ax_,[1,0,0]) if abs(ax_[0])<.9 else np.cross(ax_,[0,1,0]); a_/=np.linalg.norm(a_); b_=np.cross(ax_,a_)
    th,ph=np.meshgrid(np.linspace(0,2*np.pi,n+1),np.linspace(0,2*np.pi,9),indexing='ij'); rad=np.cos(th)[...,None]*a_+np.sin(th)[...,None]*b_; nn=np.cos(ph)[...,None]*rad+np.sin(ph)[...,None]*ax_; v=c+rad*R+nn*r
    I,J=np.meshgrid(np.arange(n),np.arange(8),indexing='ij'); q=(I*9+J).ravel(); add(nm,part,v.reshape(-1,3),nn.reshape(-1,3),np.concatenate([np.stack([q,q+9,q+10],1),np.stack([q,q+10,q+1],1)]),ao)
def star(c,ax_,up,R,nm='chrome',part=0,ao=.8):
    ax_=np.array(ax_,float); ax_/=np.linalg.norm(ax_); up=np.array(up,float); up-=ax_*(up@ax_); up/=np.linalg.norm(up); sd=np.cross(ax_,up); c=np.array(c,float); ring(nm,c,ax_,R,R*.09,part,ao,28)
    for k_ in range(3):
        a=np.radians(120*k_); tube(nm,[c,c+(up*np.cos(a)+sd*np.sin(a))*R*.5,c+(up*np.cos(a)+sd*np.sin(a))*R],[R*.13,R*.075,R*.03],part=part,ao=ao,n=8)
