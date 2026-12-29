"""Full-resolution export: every triangle of the source, its own smooth normals, baked ambient occlusion."""
import numpy as np, struct, sys, os
HERE=os.path.dirname(os.path.abspath(__file__)); WORK=os.environ.get('CAR_WORK','.'); sys.path.insert(0,HERE)
from parts import classify
from rastlib import raster
d=np.load(WORK+'/car.npz'); mats=list(d['mats']); M=d['M']
C=lambda a: np.stack([-a[:,0],a[:,2],a[:,1]],1)
P0=C(d['V'])/100.; N0=C(d['N']); N0/=np.linalg.norm(N0,axis=1,keepdims=True)+1e-12
key=np.stack([d['F'].ravel(),d['FN'].ravel()],1); uq,inv=np.unique(key,axis=0,return_inverse=True)
P=P0[uq[:,0]]; N=N0[uq[:,1]]; F=inv.reshape(-1,3).astype(np.int64)
# winding agrees with the normals?
fn=np.cross(P[F[:,1]]-P[F[:,0]],P[F[:,2]]-P[F[:,0]]); print('winding ok',((fn*N[F].sum(1)).sum(1)>0).mean())
_,W=np.unique(np.round(P*20000).astype(np.int64),axis=0,return_inverse=True); W=W.ravel()
def refine(P,N,W,F,M,min_edge=0.006,it=9):
    for i in range(it):
        t=P[F]; cl=np.stack([classify(t[:,k],M,mats) for k in range(3)],1)
        e=np.max(np.linalg.norm(t-np.roll(t,1,1),axis=2),1)
        red=((cl[:,0]!=cl[:,1])|(cl[:,1]!=cl[:,2]))&(e>min_edge)
        if not red.any(): break
        E=np.stack([F,np.roll(F,-1,1)],2); nw=W.max()+1; nv=len(P)
        we=W[E]; KW=we.min(2)*nw+we.max(2); K=E.min(2)*nv+E.max(2)
        while True:
            S=np.unique(KW[red]); inS=np.isin(KW,S); g=(~red)&(inS.sum(1)>=2)
            if not g.any(): break
            red|=g
        green=(~red)&(inS.sum(1)==1)
        U=np.unique(K[inS]); a,b=U//nv,U%nv; nm=N[a]+N[b]; nm/=np.linalg.norm(nm,axis=1,keepdims=True)+1e-12
        kw=np.minimum(W[a],W[b])*nw+np.maximum(W[a],W[b])
        P=np.concatenate([P,(P[a]+P[b])/2]); N=np.concatenate([N,nm]); W=np.concatenate([W,nw+np.searchsorted(S,kw)])
        m=lambda k: nv+np.searchsorted(U,k)
        r=F[red]; A,B,D=r.T; ab,bd,da=[m(K[red][:,j]) for j in range(3)]
        out=[F[~red&~green],np.stack([A,ab,da],1),np.stack([ab,B,bd],1),np.stack([da,bd,D],1),np.stack([ab,bd,da],1)]; oM=[M[~red&~green]]+[M[red]]*4
        for j in range(3):
            s=green&inS[:,j]; q=F[s]; mm=m(K[s][:,j]); v0,v1,v2=q[:,j],q[:,(j+1)%3],q[:,(j+2)%3]
            out+=[np.stack([v0,mm,v2],1),np.stack([mm,v1,v2],1)]; oM+=[M[s]]*2
        F=np.concatenate(out); M=np.concatenate(oM)
    # last pass: the small triangles that still straddle a boundary are cut exactly on it
    t=P[F]; cl=np.stack([classify(t[:,k],M,mats) for k in range(3)],1); cs=np.where((cl!=cl[:,:1]).any(1))[0]; f=F[cs]; c=cl[cs]; m=M[cs]
    nP,nN=[],[]; X=np.full(f.shape,-1); b=len(P)
    for j in range(3):
        i,k=j,(j+1)%3; d=np.where(c[:,i]!=c[:,k])[0]; sw=f[d,i]>f[d,k]; ia=np.where(sw,f[d,k],f[d,i]); ib=np.where(sw,f[d,i],f[d,k]); ca=np.where(sw,c[d,k],c[d,i])
        lo,hi=np.zeros(len(d)),np.ones(len(d))
        for _ in range(12):
            h=(lo+hi)/2; same=classify(P[ia]+(P[ib]-P[ia])*h[:,None],m[d],mats)==ca; lo=np.where(same,h,lo); hi=np.where(same,hi,h)
        h=((lo+hi)/2)[:,None]; q=N[ia]*(1-h)+N[ib]*h; X[d,j]=b+sum(map(len,nP)); X[d,j]+=np.arange(len(d)); nP.append(P[ia]*(1-h)+P[ib]*h); nN.append(q/(np.linalg.norm(q,axis=1,keepdims=True)+1e-12))
    P=np.concatenate([P]+nP); N=np.concatenate([N]+nN); out=[]; oM=[]; oC=[]
    three=(X>=0).all(1); q=X[three]; g=f[three]; h=c[three]
    for tr,cc in(((g[:,0],q[:,0],q[:,2]),h[:,0]),((q[:,0],g[:,1],q[:,1]),h[:,1]),((q[:,2],q[:,1],g[:,2]),h[:,2]),((q[:,0],q[:,1],q[:,2]),h[:,0])): out.append(np.stack(tr,1)); oM.append(m[three]); oC.append(cc)
    for j in range(3):     # vertex j alone on its side
        s=(X[:,j]>=0)&(X[:,(j+2)%3]>=0)&(X[:,(j+1)%3]<0); v0,v1,v2=f[s][:,j],f[s][:,(j+1)%3],f[s][:,(j+2)%3]; p,r=X[s][:,j],X[s][:,(j+2)%3]
        for tr,cc in(((v0,p,r),c[s][:,j]),((p,v1,v2),c[s][:,(j+1)%3]),((p,v2,r),c[s][:,(j+1)%3])): out.append(np.stack(tr,1)); oM.append(m[s]); oC.append(cc)
    k=np.ones(len(F),bool); k[cs]=False; Q=np.concatenate([classify(P[F[k]].mean(1),M[k],mats)]+oC); F=np.concatenate([F[k]]+out); M=np.concatenate([M[k]]+oM)
    return P,N,F,M,Q
from owners import owners
M=M+100*owners(P,F,M,mats); P,N,F,M,PART=refine(P,N,W,F,M); M=M%100
order=['carpaint','windowglass','black','chrome','rim','tire','clearglass','redglass','orangeglass','mirror','interior']; names=order+['plate']
F=F[~np.isin(M,[mats.index('Material__%d'%k) for k in (2,3,4)])]; K_=~np.isin(M,[mats.index('Material__%d'%k) for k in (2,3,4)]); PART=PART[K_]; M=M[K_]   # no lettering on the plates
mid=np.array([names.index(n) if n in names else 11 for n in mats])[M]
pl=mid==11; rear=pl&(P[F].mean(1)[:,2]>0); PART[pl]=0; PART[rear]=6
P[np.unique(F[rear]),2]+=0.002; P[np.unique(F[pl&~rear]),2]-=0.002
# ambient occlusion (doors closed; windows and lenses let light through)
occ=np.ascontiguousarray(F[(mid!=1)&(mid!=6)].astype(np.int32)); K=220; g=np.arange(K)+.5; ph=np.pi*(1+5**.5)*g; yy=1-1.35*g/K
D=np.stack([np.cos(ph)*np.sqrt(1-yy**2),yy,np.sin(ph)*np.sqrt(1-yy**2)],1)
num=np.zeros(len(P)); den=np.full(len(P),1e-6); R=1100; s=R/5.4
Pb=P+N*0.006
for dv in D:
    w=np.clip(N@dv,0,1)*(1. if dv[1]>0 else .35); a=np.cross(dv,[0.3,.2,1.]); a/=np.linalg.norm(a); b=np.cross(dv,a)
    ctr=np.array([0,.7,0]); q=lambda X: np.stack([(X-ctr)@a*s+R/2,(X-ctr)@b*s+R/2,X@dv],1)
    zb=np.full((R,R),-1e18); fid=np.full((R,R),-1,np.int64); raster(q(P),occ,R,R,zb,fid)
    t=q(Pb); vis=t[:,2]+0.012>=zb[np.clip(t[:,1].astype(int),0,R-1),np.clip(t[:,0].astype(int),0,R-1)]
    num+=w*vis; den+=w
AO=np.clip(num/den,0,1); print('ao',np.percentile(AO,[5,50,95]))
# baked with the doors closed: keep the cabin and the door edges readable once they open
AO[np.unique(F[mid==10])]=np.maximum(AO[np.unique(F[mid==10])],.5); AO=np.maximum(AO,.10)
exec(open(HERE+'/cabin_pre.py').read())
groups=[]
for m_ in range(len(names)):
    for p_ in range(16):
        f=F[(mid==m_)&(PART==p_)]
        if not len(f): continue
        f=f[np.argsort(np.round(P[f].mean(1)[:,2]*8)*100+np.round(P[f].mean(1)[:,1]*8),kind='stable')]
        st=0
        while st<len(f):
            lo,hi=st+1,len(f)
            while lo<hi:
                c=(lo+hi+1)//2
                if len(np.unique(f[st:c]))<=65000: lo=c
                else: hi=c-1
            u,iv=np.unique(f[st:lo],return_inverse=True); groups.append((m_,p_,P[u],N[u],AO[u],iv.reshape(-1,3))); st=lo
# ---- bonnet lining and engine bay (the model has neither)
from scipy.interpolate import LinearNDInterpolator,NearestNDInterpolator
SZ=[-1.89,-1.52,-1.13,-.91]; SX=[.7125,.7235,.7275,.7255]
BF=F[(PART==5)&(mid==0)]; bc=P[BF].mean(1); up=N[BF].mean(1)[:,1]>.12; inlet=(np.abs(bc[:,0])<.52)&(bc[:,2]>-1.33)&(bc[:,2]<-1.12)&(bc[:,1]>.9); BF=BF[up&~inlet]
u,iv=np.unique(BF,return_inverse=True); groups.append((0,5,P[u]-N[u]*.004,-N[u],np.full(len(u),.5),iv.reshape(-1,3)))   # painted inner skin
hu=P[u]; hu=hu[N[u][:,1]>.3]; _,i_=np.unique(np.round(hu[:,[0,2]],3),axis=0,return_index=True); hu=hu[i_]
Hl=LinearNDInterpolator(hu[:,[0,2]],hu[:,1]); Hn=NearestNDInterpolator(hu[:,[0,2]],hu[:,1])
def H(x,z): a=Hl(x,z); return np.where(np.isnan(a),Hn(x,z),a)
def grid(X,Y,Z,m_,p_,ao,flip=1):
    v=np.stack([X,Y,Z],2); n_=np.cross(np.gradient(v,axis=0),np.gradient(v,axis=1)); n_/=np.linalg.norm(n_,axis=2,keepdims=True)+1e-12; n_*=flip
    a,b=X.shape; I,J=np.meshgrid(np.arange(a-1),np.arange(b-1),indexing='ij'); q=(I*b+J).ravel()
    groups.append((names.index(m_),p_,v.reshape(-1,3),n_.reshape(-1,3),np.full(a*b,ao),np.concatenate([np.stack([q,q+b,q+b+1],1),np.stack([q,q+b+1,q+1],1)])))
# dark lining with a clean outline, a painted border left visible round it
xs_=np.linspace(-1,1,81); vv=np.linspace(0,1,60); U_,V_=np.meshgrid(xs_,vv,indexing='ij'); X=U_*.655
zf=np.interp(np.abs(X),[0,.30,.38,.45,.55,.64,.70],[-1.99,-1.985,-1.955,-1.915,-1.875,-1.83,-1.79]); zr=np.interp(np.abs(X),[0,.25,.5,.72],[-1.15,-1.135,-1.08,-1.0])
Z=zf+(zr-zf)*V_; X=X*np.interp(V_,[0,.04,.96,1],[.985,1,1,.985]); Yl=np.min([H(np.clip(X+d_,-.70,.70),Z+e_) for d_ in(-.06,-.04,-.02,0,.02,.04,.06) for e_ in(-.02,0,.02)],0)
for _ in range(14): q_=np.pad(Yl,1,'edge'); Yl=(q_[:-2,1:-1]+q_[2:,1:-1]+q_[1:-1,:-2]+q_[1:-1,2:]+4*Yl)/8
grid(X,Yl-.018,Z,'bay',5,.45)
def rbox(c,h,r,n=7,tilt=0.):
    c,h=np.array(c,float),np.array(h,float); g=np.linspace(-1,1,n); vs,ns,fs=[],[],[]
    k=np.concatenate([[-1],np.linspace(-1,-1+1e-6,1),g[1:-1],[1]])[1:]
    for ax_ in range(3):
        for sg in(-1,1):
            # finer near the edges: the rounded corner gets its own samples
            def line(H): t=np.linspace(0,1,6)*r; return np.concatenate([-H+t,H-r+np.linspace(0,1,6)*r])
            b,d_=[q for q in range(3) if q!=ax_]; A,B=np.meshgrid(line(h[b]),line(h[d_]),indexing='ij'); X=np.zeros(A.shape+(3,)); X[...,ax_]=sg*h[ax_]; X[...,b]=A; X[...,d_]=B
            core=np.clip(X,-(h-r),h-r); nn=X-core; nn/=np.linalg.norm(nn,axis=2,keepdims=True)+1e-12; X=core+nn*r
            b0=sum(map(len,vs)); w_=A.shape[1]; I,J=np.meshgrid(np.arange(A.shape[0]-1),np.arange(w_-1),indexing='ij'); q=(b0+I*w_+J).ravel()
            vs.append(X.reshape(-1,3)); ns.append(nn.reshape(-1,3)); fs+=[np.stack([q,q+w_,q+w_+1],1),np.stack([q,q+w_+1,q+1],1)]
    v,n_=np.concatenate(vs),np.concatenate(ns); ca,sa=np.cos(tilt),np.sin(tilt); Rm=np.array([[1,0,0],[0,ca,-sa],[0,sa,ca]])
    return v@Rm.T+c,n_@Rm.T,np.concatenate(fs)
def put(name,*a,ao=None,part=0,bulge=0,**k):
    v,n_,f=rbox(*a,**k); c_,h_=a[0],a[1]
    if bulge:
        t=(v[:,0]-c_[0])/h_[0]; top=np.clip(n_[:,1],0,1); v[:,1]+=bulge*(1-t*t); n_[:,0]+=2*bulge*t/h_[0]*top; n_/=np.linalg.norm(n_,axis=1,keepdims=True)
    groups.append((names.index(name),part,v,n_,np.clip((v[:,1]-.42)/.42,.15,.85) if ao is None else np.full(len(v),ao),f))
def tube(name,pts,r,part=0,ao=.6,n=16):
    pts=np.array(pts,float); r=np.broadcast_to(r,len(pts)); T_=np.gradient(pts,axis=0); T_/=np.linalg.norm(T_,axis=1,keepdims=True)
    vs=[];ns=[]
    for p_,t_,r_ in zip(pts,T_,r):
        a_=np.cross(t_,[.31,.2,.93]); a_/=np.linalg.norm(a_); b_=np.cross(t_,a_); th=np.linspace(0,2*np.pi,n+1); q=np.outer(np.cos(th),a_)+np.outer(np.sin(th),b_); vs.append(p_+q*r_); ns.append(q)
    a=len(pts); I,J=np.meshgrid(np.arange(a-1),np.arange(n),indexing='ij'); q=(I*(n+1)+J).ravel(); b=n+1
    groups.append((names.index(name),part,np.concatenate(vs),np.concatenate(ns),np.full(a*b,ao),np.concatenate([np.stack([q,q+b,q+b+1],1),np.stack([q,q+b+1,q+1],1)])))
exec(open(HERE+'/cabin_lib.py').read())
def cap(name,c,r,h,ao=.6): disc(name,(c[0],c[1]-h,c[2]),(0,1,0),r,h,ao=ao)
def cap_(name,c,r,h,ao=.6): x,y,z=c; tube(name,[(x,y-h,z),(x,y-1e-3,z),(x,y,z),(x,y+1e-4,z)],[r,r,r*.93,1e-4],ao=ao,n=28)
B0=len(groups)
T=.13   # the bay follows the bonnet slope
put('black',(0,.44,-1.52),(.62,.02,.46),.01)
put('bay',(0,.66,-1.105),(.68,.20,.02),.015)                       # bulkhead
put('bay',(0,.850,-1.165),(.62,.018,.05),.017)                     # scuttle
# engine: block, bulged cover, bright U band, filler cap, intake hoses
put('black',(0,.60,-1.49),(.21,.13,.32),.04,tilt=-T)
def ecov(x,z,rib=True):
    a=np.abs(x); y=.800+.13*(z+1.46)+.010*(1-(x/.15)**2)*(a<.15)-np.clip((a-.145)/.095,0,1)**1.4*.055
    y=y-np.clip((np.abs(z+1.455)-.205)/.035,0,1)**2*.035
    if rib: y=y-.0045*(.5+.5*np.sign(np.sin((z+1.46)*2*np.pi/.0125)))*((a>blade(z)+.004)&(a<.142)&(np.abs(z+1.455)<.205))
    return y
def blade(z): t=np.clip((z+1.655)/.42,0,1); return .066*np.clip(t/.10,0,1)**.5*(.58+.42*t)     # half width: rounded tip at the front, wider at the back
xg=np.unique(np.concatenate([np.linspace(-.24,.24,81),[-.142,-.1425,.142,.1425]])); zg=np.arange(-1.695,-1.2149,.0125/6)
Xc,Zc=np.meshgrid(xg,zg,indexing='ij'); grid(Xc,ecov(Xc,Zc),Zc,'bay',0,.72,-1)
for ed in(0,-1):
    grid(np.stack([Xc[ed]]*2),np.stack([ecov(Xc[ed],Zc[ed]),ecov(Xc[ed],Zc[ed])-.09]),np.stack([Zc[ed]]*2),'bay',0,.45,1 if ed==0 else -1)
    grid(np.stack([Xc[:,ed]]*2),np.stack([ecov(Xc[:,ed],Zc[:,ed]),ecov(Xc[:,ed],Zc[:,ed])-.09]),np.stack([Zc[:,ed]]*2),'bay',0,.45,1 if ed==0 else -1)
tb=np.linspace(-1,1,17); zb_=-1.655+.42*np.linspace(0,1,60)**1.5; Tb,Zb=np.meshgrid(tb,zb_,indexing='ij'); Xb=Tb*blade(Zb); grid(Xb,ecov(Xb,Zb,False)+.004,Zb,'rim',0,.62,-1)
cap('black',(.112,float(ecov(.112,-1.30,False))+.006,-1.30),.034,.02,ao=.4); cap('bay',(.112,float(ecov(.112,-1.30,False))+.016,-1.30),.022,.02,ao=.8)
for sx in(-1,1): tube('bay',[(sx*.39,.765,-1.24),(sx*.355,.785,-1.31),(sx*.325,.785,-1.40),(sx*.315,.770,-1.50),(sx*.318,.735,-1.60),(sx*.320,.68,-1.70),(sx*.315,.60,-1.80),(sx*.30,.54,-1.90)],.040,ao=.5,n=24)
# inner wings: the wheel arches seen from above, up to the painted rail
def arch(x,z): a=.316+np.sqrt(np.clip(.352**2-(z+1.506)**2,0,1)); k=np.clip((x-.36)/.09,0,1); k=k*k*(3-2*k); return .47+(np.maximum(a,.50)-.47)*k
xa,za=np.meshgrid(np.linspace(.36,.672,26),np.linspace(-1.90,-1.10,60),indexing='ij')
for sx in(-1,1): grid(sx*xa,arch(xa,za),za,'bay',0,.40,-sx)
# viewer's left (car right): battery box, coolant tank; viewer's right: cabin filter box, ABS block, washer filler
put('bay',(.47,.775,-1.245),(.135,.055,.075),.02); put('bay',(-.47,.775,-1.245),(.135,.055,.075),.02)
put('bay',(.47,.715,-1.60),(.105,.055,.085),.035,bulge=.012); cap('black',(.47,.795,-1.57),.030,.035)
for z_ in(-1.63,-1.57): put('bay',(.47,.773,z_),(.095,.006,.004),.0035)
put('bay',(-.45,.70,-1.60),(.075,.055,.060),.012); put('rim',(-.45,.765,-1.575),(.055,.018,.035),.008,ao=.4)
for q_ in range(4): tube('chrome',[(-.49+q_*.025,.775,-1.575),(-.492+q_*.025,.800,-1.572),(-.52+q_*.020,.806,-1.565+q_*.012),(-.575,.800,-1.555+q_*.018),(-.597,.780,-1.550+q_*.020),(-.603,.740,-1.550+q_*.020),(-.605,.650,-1.550+q_*.020)],.0032,ao=.4,n=8)
tube('bay',[(-.48,.50,-1.735),(-.48,.60,-1.735),(-.48,.716,-1.735)],.024,ao=.5,n=20); cap('yellow',(-.48,.735,-1.735),.030,.022,ao=.8); put('redplastic',(.40,.800,-1.345),(.022,.012,.018),.006,ao=.8)
for sx in(-1,1):
    disc('rim',(sx*.52,.750,-1.41),(0,1,-.13),.088,.026,ao=.55,n=36); disc('rim',(sx*.52,.774,-1.41),(0,1,-.13),.062,.014,ao=.6,n=32); disc('black',(sx*.52,.787,-1.41),(0,1,-.13),.030,.012,ao=.8)
# front: crossmember with its arms to the headlights, radiator with fins, horns, latch
put('bay',(0,.705,-1.905),(.33,.016,.045),.014)
for sx in(-1,1): tube('bay',[(sx*.28,.703,-1.905),(sx*.34,.706,-1.900),(sx*.42,.715,-1.875),(sx*.50,.728,-1.835),(sx*.58,.742,-1.785),(sx*.65,.750,-1.735),(sx*.70,.752,-1.70)],[.016,.021,.022,.022,.021,.020,.020],n=16)
put('black',(0,.585,-1.93),(.36,.095,.02),.01)
for q_ in range(17): put('bay',(0,.505+q_*.0105,-1.953),(.34,.0022,.004),.002,ao=.5)
for sx in(-1,1): disc('bay',(sx*.055,.575,-1.982),(0,0,-1),.045,.012,ao=.45,n=36); disc('black',(sx*.055,.575,-1.994),(0,0,-1),.030,.004,ao=.6,n=32); disc('bay',(sx*.055,.575,-1.998),(0,0,-1),.010,.004,ao=.8,n=20)
put('bay',(-.045,.64,-1.965),(.010,.055,.012),.005); put('bay',(.045,.64,-1.965),(.010,.055,.012),.005); put('chrome',(0,.665,-1.968),(.030,.005,.006),.004,ao=.4)
cw,sw=np.cos(np.radians(52)),np.sin(np.radians(52)); PV=np.array([0,.945,-.935])
shut=lambda p: PV+np.array([[1,0,0],[0,cw,sw],[0,-sw,cw]])@(np.array(p)-PV)      # where a point of the open bonnet sits when it is closed
for sx in(-1,1):
    zz=np.linspace(-1.878,-.965,120); tp=np.clip((zz+1.878)/.09,0,1)*np.clip((-.965-zz)/.20,0,1); tp=np.sqrt(tp*(2-tp)); xs=np.interp(zz,SZ,SX); yy_=np.polynomial.Polynomial.fit(zz,H(sx*(xs-.02),zz),4)(zz)-.046
    prof=[(xs-.006,yy_+.013),(xs-.012,yy_),(xs-.013-.042*tp,yy_-.004),(xs-.020-.042*tp,np.full(120,.44))]
    e_=slice(8,108); tube('black',np.stack([sx*(xs-.013-.042*tp),yy_-.002,zz],1)[e_],np.r_[.0008,np.full(98,.0055),.0008],n=10)      # bonnet seal on the rail
    for a_,nm,nn in((0,'carpaint',(-sx,.3,0)),(1,'carpaint',(0,1,0)),(2,'bay',(-sx,.1,0))):
        v=np.concatenate([np.stack([sx*prof[k_][0],prof[k_][1],zz],1) for k_ in(a_,a_+1)]); q=np.arange(119); n_=np.array(nn,float); n_/=np.linalg.norm(n_)
        groups.append((names.index(nm),0,v,np.tile(n_,(240,1)),np.full(240,.45),np.concatenate([np.stack([q,q+1,q+120],1),np.stack([q+1,q+121,q+120],1)])))
    # gas strut: rides with the bonnet, placed so that it stands on the wing once open
    lo=shut((sx*.635,.835,-1.20)); hi=np.array([sx*.635,float(H(sx*.635,-1.47))-.025,-1.47]); md=lo+(hi-lo)*.55
    put('bay',hi+np.array([0,.004,0]),(.012,.010,.022),.005,part=5,ao=.7); put('bay',(sx*.640,.822,-1.20),(.016,.012,.018),.005,ao=.6)
    tube('bay',[lo,lo+(md-lo)*.5,md],.011,part=5,n=14); disc('bay',md,hi-md,.011,.0015,part=5,ao=.7,n=14); tube('chrome',[md,md+(hi-md)*.5,hi],.0045,part=5,n=10)
# cowl under the windscreen: closes the hole between the bulkhead and the glass, the wipers come out of it
xc=np.linspace(-.70,.70,57); vc=np.linspace(0,1,8); Uc,Vc=np.meshgrid(xc,vc,indexing='ij'); ft=.018+.25*Uc**2; hc=.02388+.01371*ft-.18076*Uc**2-.04822*Uc**4+.09468*Uc**2*ft
yb,zb0=.938+.43137801*ft+.90217128*(hc-.020),-1.086+.90217128*ft-.43137801*(hc-.020); grid(Uc,.858+(yb-.858)*Vc**1.3,-1.150+(zb0+1.150)*Vc,'bay',0,.40,-1)
for g_ in groups[B0:]:      # nothing may touch the closed bonnet
    if g_[1]==0: v=g_[2]; v[:,1]=np.minimum(v[:,1],H(v[:,0],v[:,2])-.028)
exec(open(HERE+'/cabin_post.py').read())
ys=float(ecov(0,-1.60,False)); disc('black',(0,ys+.0045,-1.60),(0,1,-.13),.021,.002,part=9,ao=.8); star((0,ys+.009,-1.60),(0,1,-.13),(0,0,-1),.015,part=9)
# one draw call per material and moving part (16-bit indices: 65k vertices at most)
MG={}
for g_ in groups:
    L_=MG.setdefault((g_[0],g_[1]),[[]])
    if sum(len(x[2]) for x in L_[-1])+len(g_[2])>65000: L_.append([])
    L_[-1].append(g_)
groups=[]
for (m_,p_),L_ in sorted(MG.items()):
    for q in L_:
        o_=np.cumsum([0]+[len(x[2]) for x in q]); groups.append((m_,p_,np.concatenate([x[2] for x in q]),np.concatenate([x[3] for x in q]),np.concatenate([x[4] for x in q]),np.concatenate([np.asarray(x[5]).reshape(-1,3)+k for x,k in zip(q,o_)])))
# pivot, axis, degrees when open: front left, front right, rear left, rear right, bonnet, tailgate
HINGES=[(-.87,.6,-.859,0,1,0,-62),(.87,.6,-.859,0,1,0,62),(-.839,.6,.192,0,1,0,-66),(.839,.6,.192,0,1,0,66),(0,.945,-.935,1,0,0,52),(0,1.350,1.513,1,0,0,-78)]
with open(sys.argv[1],'wb') as o:
    o.write(struct.pack('<4sii',b'NCAR',3,len(groups))); [o.write(struct.pack('<7f',*h)) for h in HINGES]; tot=0
    for m_,p_,v,n,ao,f in groups:
        o.write(struct.pack('<iiii',m_,p_,len(v),f.size)); vb=np.zeros(len(v),dtype=[('p','<f4',3),('n','<i2',4)]); vb['p']=v
        vb['n'][:,:3]=np.round(n*32767); vb['n'][:,3]=np.round(ao*32767); o.write(vb.tobytes()); o.write(f.astype('<u2').tobytes()); tot+=len(f)
        if f.size%2: o.write(b'\0\0')
    print('groups',len(groups),'tris',tot,'bytes',o.tell())
