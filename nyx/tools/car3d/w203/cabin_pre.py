exec(open(HERE+'/seam.py').read())
# ---- cabin, before the groups are written: sort the model's own interior into materials, free the boot
names+=['bay','leather','liner','trim','screen','yellow','redplastic','alu','alloy']
from scipy.sparse import coo_matrix
from scipy.sparse.csgraph import connected_components
from scipy.spatial import cKDTree
IN=np.where(mid==10)[0]; _,Wk=np.unique(np.round(P*20000).astype(np.int64),axis=0,return_inverse=True); Wk=Wk.ravel()
q=Wk[F[IN]]; e_=np.concatenate([q[:,:2],q[:,1:]]); nW=Wk.max()+1
lab=connected_components(coo_matrix((np.ones(len(e_)),(e_[:,0],e_[:,1])),(nW,nW)),False)[1][q[:,0]]
big=np.bincount(lab).argmax(); shell=IN[lab==big]
C_=P[F].mean(1); fnn=np.cross(P[F[:,1]]-P[F[:,0]],P[F[:,2]]-P[F[:,0]]); fnn/=np.linalg.norm(fnn,axis=1,keepdims=True)+1e-12
keep=mid!=4; wheel=[]
for c in np.unique(lab):
    if c==big: continue
    t=IN[lab==c]; lo,hi=P[F[t]].reshape(-1,3).min(0),P[F[t]].reshape(-1,3).max(0)
    if hi[2]<-.3 and lo[2]>-.66 and hi[1]<1.1: keep[t]=False     # replaced by our own wheel
    elif lo[2]>-.5 and hi[1]<1.21: mid[t]=names.index('leather')
SHT=P[F[shell]].copy()                                   # the bare shell, to lay details on
sc=C_[shell]; sn=fnn[shell]
mid[shell[(sc[:,1]>1.10)|((sc[:,1]>1.02)&((np.abs(sn[:,1])<.8)|(sc[:,2]>1.0))&(sc[:,2]>-.9))]]=names.index('liner')
shelf=(sc[:,2]>1.235)&(sc[:,1]>.96)&(sc[:,1]<1.065)&(np.abs(sn[:,1])>.80); keep[shell[shelf]]=False; tv_=P[F[shell]]; keep[shell[(sc[:,2]>1.235)&(tv_[:,:,1].max(1)<1.10)&(tv_[:,:,1].min(1)>.92)&(np.abs(tv_[:,:,0]).min(1)<.52)]]=False
keep[mid==11]=False      # plates are drawn by the launcher (editable text)
for cz_ in(-1.5058,1.1802): keep[(mid==3)&(np.hypot(C_[:,1]-.316,C_[:,2]-cz_)<.23)&(np.abs(C_[:,0])>.6)]=False; keep[np.isin(mid,(0,2))&(PART==0)&(np.hypot(C_[:,1]-.316,C_[:,2]-cz_)<.205)&(np.abs(C_[:,0])>.78)]=False      # its hubcap and its valve, which would not turn
SB=P[F[shell[shelf]]].reshape(-1,3); zb=np.linspace(1.24,2.0,20); sill=np.array([np.abs(SB[np.abs(SB[:,2]-z_)<.03,0]).max() for z_ in zb]); g_=sill>.60; sill=np.polyval(np.polyfit(zb[g_],sill[g_],2),zb)
tg=(PART==6)&((mid==1)|(mid==0)); d_,_=cKDTree(P[np.unique(F[tg])]).query(C_[shell]); fr=(d_<.08)&(sc[:,2]>1.60)&keep[shell]&(np.abs(sc[:,0])<.568)&(sn@np.array([0,.80,.60])>.50)&(sc[:,1]>.9)      # only the frame laid under the rear window
_a=np.intersect1d(np.unique(Wk[F[shell[fr]]]),np.unique(Wk[F[shell[~fr&keep[shell]]]])); _u,_i=np.unique(Wk,return_index=True); FOLD=P[_i[np.searchsorted(_u,_a)]]      # rear edge of the cabin lining, once the frame has left with the tailgate
PART[shell[fr]]=6; mid[shell[fr]]=names.index('trim')
rp_=shell[sc[:,2]>1.02]; zr_=C_[rp_]; mid[rp_]=np.where((sn[sc[:,2]>1.02][:,1]<-.30)&(zr_[:,1]>1.18)&(np.abs(zr_[:,0])<.56),names.index('liner'),10)      # behind the rear doors only the roof lining stays light, up to a clean curve
F,mid,PART=F[keep],mid[keep],PART[keep]
# straight edge between the dark trim and the light lining: cut the triangles that straddle y = 1.02
il,ii=names.index('liner'),10; tv_=P[F]; n_=np.cross(tv_[:,1]-tv_[:,0],tv_[:,2]-tv_[:,0]); n_/=np.linalg.norm(n_,axis=1,keepdims=True)+1e-12; cz_=tv_[:,:,2].mean(1)
cr=np.where(((mid==il)|(mid==ii))&(PART==0)&(tv_[:,:,1].min(1)<1.02)&(tv_[:,:,1].max(1)>1.02)&((np.abs(n_[:,1])<.8)|(cz_>1.0))&(cz_>-.9))[0]
def split(cr,g,hi,lo):
    """cuts the triangles 'cr' along g(points)=0; the positive side takes the material hi, the other lo"""
    global P,N,AO,F,mid,PART
    nP,nN,nA,nF,nM,nQ=[],[],[],[],[],[]; b_=len(P); g_=g(P)
    for t in cr:
        f_=F[t]; up=g_[f_]>0; k_=int(np.where(up==(up.sum()==1))[0][0]); f_=np.roll(f_,-k_); lone=g_[f_[0]]>0
        for o_ in(1,2):
            w_=g_[f_[0]]/(g_[f_[0]]-g_[f_[o_]]); m_=N[f_[0]]*(1-w_)+N[f_[o_]]*w_
            nP.append(P[f_[0]]*(1-w_)+P[f_[o_]]*w_); nN.append(m_/(np.linalg.norm(m_)+1e-12)); nA.append(AO[f_[0]]*(1-w_)+AO[f_[o_]]*w_)
        a_,c_=b_+len(nP)-2,b_+len(nP)-1; nF+=[[f_[0],a_,c_],[a_,f_[1],f_[2]],[a_,f_[2],c_]]; nM+=[hi if lone else lo]+[lo if lone else hi]*2; nQ+=[0]*3
    if len(cr): k_=np.ones(len(F),bool); k_[cr]=False; F=np.concatenate([F[k_],np.array(nF)]); mid=np.concatenate([mid[k_],nM]); PART=np.concatenate([PART[k_],nQ]); P=np.concatenate([P,nP]); N=np.concatenate([N,nN]); AO=np.concatenate([AO,nA]).astype(AO.dtype)
split(cr,lambda p:p[:,1]-1.02,il,ii)
XB=lambda p: np.where(p[:,2]<1.0,9.,np.interp(p[:,2],[1.02,1.10,1.20,1.32,1.45,1.55,1.60,1.66],[.545,.530,.505,.470,.445,.435,.430,.425]))-np.abs(p[:,0])
g_=XB(P)[F]; roof=(mid==il)&(PART==0)&(P[F].mean(1)[:,2]>1.02)&(P[F].mean(1)[:,1]>1.18); out_=roof&(g_.max(1)<=0); mid[out_]=ii; split(np.where(roof&(g_.min(1)<0)&(g_.max(1)>0))[0],XB,il,ii)
# tyres: both sides centred on the car, lower sidewalls for 17 inch rims
tv=np.unique(F[mid==5]); P=P.copy(); P[tv,0]-=.0121
for cz_ in(-1.5058,1.1802):
    t_=tv[np.abs(P[tv,2]-cz_)<.4]; dy,dz=P[t_,1]-.316,P[t_,2]-cz_; r_=np.hypot(dy,dz); ok=(r_<.309)&(r_>.19)&(np.abs(P[t_,0])>.60); k_=np.where(ok,(.2265+(r_-.209).clip(0)*(.309-.2265)/.1)/r_,1); P[t_,1]=.316+dy*k_; P[t_,2]=cz_+dz*k_
# wheels turn on their own (parts 7 front, 8 rear): their occlusion must not depend on the angle
tm=mid==5; PART[tm]=np.where(P[F[tm]].mean(1)[:,2]<0,7,8); AO=AO.copy()
for cz_ in(-1.5058,1.1802):
    t_=tv[np.abs(P[tv,2]-cz_)<.4]; k_=np.round(P[t_,0]/.004).astype(int)*1000+np.round(np.hypot(P[t_,1]-.316,P[t_,2]-cz_)/.003).astype(int); _,iv_=np.unique(k_,return_inverse=True); AO[t_]=(np.bincount(iv_,AO[t_])/np.bincount(iv_))[iv_]

# front wipers: arms and blades are parts 10 (driver) and 11 (passenger), the launcher sweeps them over the glass
C_=P[F].mean(1); _,Wk=np.unique(np.round(P*20000).astype(np.int64),axis=0,return_inverse=True); Wk=Wk.ravel(); nW=Wk.max()+1
wp=np.where((C_[:,2]>-1.12)&(C_[:,2]<-.92)&(C_[:,1]>.88)&(C_[:,1]<1.03)&(np.abs(C_[:,0])<.70)&(mid==2)&(PART==0))[0]; q=Wk[F[wp]]; e_=np.concatenate([q[:,:2],q[:,1:]]); lab=connected_components(coo_matrix((np.ones(len(e_)),(e_[:,0],e_[:,1])),(nW,nW)),False)[1][q[:,0]]
for k_ in np.unique(lab):
    t_=wp[lab==k_]; v_=P[F[t_]].reshape(-1,3); lo,hi=v_.min(0),v_.max(0)
    if hi[0]-lo[0]>.6 or lo[2]<-1.10 or hi[2]>-.92 or hi[1]>1.02: continue
    PART[t_]=11 if lo[0]>.2 or(lo[0]>-.11 and hi[0]>.4) else 10
# the model's blades are too short (48 and 38 cm): real ones are 55 to 60 cm (photo, blade catalogues). Stretched along
# their own line, on the glass: u = x, v = up along the windscreen, height above the curved glass kept.
W0_=np.array([0,.938,-1.086]); WS=np.array([0,.43137801,.90217128]); WH=np.array([0,.90217128,-.43137801])
scr_=lambda u,v: .02388+.01371*v-.18076*u*u+.08333*v*v+.09468*u*u*v-.04822*u**4-.10691*v**3
WIP={10:((-.5192,.0817),(-.620,.030),.0768,.0787,(.23,.71),(.280,.875),1.18),11:((-.0853,.0216),(-.0853,.0216),.2360,0.,(.372,.757),(.185,.760),.86)}      # pivot before and after, direction, sideways shift of the blade, blade along it before and after, arm scale
for p_,(pv_,pn_,ps_,of_,(a0,a1),(b0,b1),sc_) in WIP.items():
    d_=np.array([np.cos(ps_),np.sin(ps_)]); arm=max(((lab==k_).sum(),k_) for k_ in np.unique(lab) if PART[wp[lab==k_][0]]==p_)[1]
    for k_ in np.unique(lab):
        t_=wp[lab==k_]
        if PART[t_[0]]!=p_: continue
        i_=np.unique(F[t_]); D_=P[i_]-W0_; q_=np.stack([D_[:,0],D_@WS],1); h_=D_@WH-scr_(q_[:,0],q_[:,1]); q_=q_-pv_; al=q_@d_
        new=al*sc_ if k_==arm else b0+(al-a0)*(b1-b0)/(a1-a0); q_=q_+np.multiply.outer(new-al,d_)+np.multiply.outer(of_*(np.clip(al/.49,0,1) if k_==arm else np.ones(len(al))),[-d_[1],d_[0]])+pn_; P[i_]=W0_+np.multiply.outer(q_[:,0],[1.,0,0])+np.multiply.outer(q_[:,1],WS)+np.multiply.outer(h_+scr_(q_[:,0],q_[:,1]),WH)
        if p_==11 and k_!=arm: PART[t_]=14      # passenger blade: slides outwards while its arm gets longer
print('wiper triangles',[(PART==k_).sum() for k_ in(10,11,14)])

# rear wiper: part 15, all its pieces (they used to stay behind when the tailgate opened)
C_=P[F].mean(1); wr=np.where((mid==2)&(C_[:,2]>2.08)&(C_[:,1]>.985)&(C_[:,1]<1.045)&(C_[:,0]>-.47)&(C_[:,0]<.05))[0]; PART[wr]=15; print('rear wiper',len(wr),P[F[wr]].reshape(-1,3).min(0),P[F[wr]].reshape(-1,3).max(0))
# scraps of the model's own lining that stood out of the boot trims
v_=P[F].mean(1); bad=np.isin(mid,(names.index('interior'),names.index('liner')))&(PART==0)&(np.abs(v_[:,0])>.50)&(np.abs(v_[:,0])<.60)&(v_[:,1]>.985)&(v_[:,1]<1.030)&(v_[:,2]>1.90)&(v_[:,2]<2.01); print('scraps',bad.sum()); F,mid,PART=F[~bad],mid[~bad],PART[~bad]

_c=P[F].mean(1); _x=np.abs(_c[:,0]); _q=P[F]; _g=np.cross(_q[:,1]-_q[:,0],_q[:,2]-_q[:,0]); _g/=np.linalg.norm(_g,axis=1,keepdims=True)+1e-12
# inner side of the post between the rear door and the quarter window: trim, not body colour
_n=N[F].mean(1); mid[(PART==0)&(mid==0)&(_x>.45)&(_x<.76)&(_c[:,1]>.975)&(_c[:,1]<1.34)&(_c[:,2]>1.08)&(_c[:,2]<1.32)&(_n[:,0]*np.sign(_c[:,0])<-.25)]=2
