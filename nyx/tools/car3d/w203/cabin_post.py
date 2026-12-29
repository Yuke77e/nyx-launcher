# the engine bay is its own part (9): the launcher draws it only when the bonnet is open
groups[B0:]=[(g_[0],9 if g_[1]==0 else g_[1])+tuple(g_[2:]) for g_ in groups[B0:]]
# ---- cabin and boot details, laid on the model's own shell
cab=(0,.9,.0)
# --- dashboard: centre stack, vents, switches, head unit, climate
lin=np.linspace
for y0_,y1_,m_ in((.862,.925,'bay'),(.56,.862,'alu')): sheet(lambda x,y:(x,y,fz(x*np.interp(y,[.55,.75,.93],[.80,.92,1]),y)+.007),m_,lin(-.112,.112,15),lin(y0_,y1_,18),ao=.7,toward=cab)
def vent(cx,cy,w,h):
    z=float(np.nanmax(fz(np.array([cx-w,cx,cx+w]),np.array([cy]*3))))+.010
    boxes('black',[((cx,cy,z),(w,h,.004))],ao=.4); boxes('bay',[((cx,cy-h+(k_+.5)*2*h/5,z+.007),(w*.94,.0022,.005)) for k_ in range(5)],ao=.75)
    boxes('trim',[((cx,cy+s_*(h+.003),z+.004),(w+.006,.003,.007)) for s_ in(-1,1)]+[((cx+s_*(w+.003),cy,z+.004),(.003,h,.007)) for s_ in(-1,1)],ao=.6); boxes('chrome',[((cx,cy,z+.013),(.009,.004,.003))],ao=.6)
for x_,w_ in((-.052,.040),(.052,.040)): vent(x_,.893,w_,.024)
for sx in(-1,1):
    vent(sx*.600,.880,.034,.022); z=float(fz(sx*.665,.880)); disc('black',(sx*.662,.880,z+.004),(0,0,1),.022,.008,ao=.4); ring('trim',(sx*.662,.880,z+.012),(0,0,1),.022,.003); boxes('bay',[((sx*.662,.880+k_*.009,z+.014),(.018,.0015,.002)) for k_ in(-1,0,1)],ao=.75)
zf0=float(np.nanmax(fz(np.zeros(8),lin(.62,.86,8))))+.010
boxes('bay',[((-.078+k_*.026,.838,zf0+.003),(.0115,.010,.004)) for k_ in range(7) if k_!=3],ao=.9); boxes('redplastic',[((0,.838,zf0+.004),(.0115,.010,.004))],ao=.9)
boxes('black',[((0,.752,zf0+.002),(.098,.062,.004))],ao=.8); boxes('screen',[((0,.757,zf0+.0055),(.083,.049,.001))],ao=1)
boxes('black',[((-.040,.757,zf0+.0068),(.030,.030,.0006)),((.036,.773,zf0+.0068),(.034,.014,.0006)),((.036,.739,zf0+.0068),(.034,.012,.0006))],ao=1)
for sx in(-1,1): disc('bay',(sx*.074,.655,zf0),(0,0,1),.021,.014,ao=.9); ring('chrome',(sx*.074,.655,zf0+.013),(0,0,1),.020,.0022)
boxes('black',[((0,.655,zf0+.002),(.046,.018,.003))],ao=.8); boxes('screen',[((0,.661,zf0+.0055),(.020,.007,.0006))],ao=1); boxes('trim',[((-.036+k_*.018,.644,zf0+.0055),(.006,.004,.0012)) for k_ in range(5)],ao=.9)
# glove box lid and its lock, light switch on the driver's side
sheet(lambda x,y:(x,y,fz(x,y)+.010*np.clip(np.minimum(np.minimum(x-.17,.57-x),np.minimum(y-.655,.80-y))/.006,0,1)),'bay',lin(.17,.57,60),lin(.655,.80,30),ao=.45,toward=cab)
disc('chrome',(.37,.785,float(fz(.37,.785))+.010),(0,0,1),.008,.004)
z=float(fz(-.60,.76)); disc('bay',(-.60,.76,z+.002),(0,.1,1),.026,.006); disc('trim',(-.60,.76,z+.008),(0,.1,1),.014,.012)
# instruments
zc=-.583
for x_,r_ in((-.404,.041),(-.286,.041),(-.463,.0195),(-.227,.0195)):
    disc('black',(x_,.905,zc),(0,.12,1),r_,.004,ao=.6); ring('chrome',(x_,.905,zc+.005),(0,.12,1),r_,.0016,ao=.9)
    for k_ in range(13 if r_>.03 else 7):
        a=np.radians(-125+250*k_/(12 if r_>.03 else 6)); d1=np.array([np.sin(a),np.cos(a),0]); p_=np.array([x_,.905,zc+.0055]); tube('screen',[p_+d1*r_*.76,p_+d1*r_*.84,p_+d1*r_*.92],.0009,ao=1,n=5)
    a=np.radians(-125 if r_>.03 else -60); d1=np.array([np.sin(a),np.cos(a),0]); p_=np.array([x_,.905,zc+.008]); tube('redplastic',[p_,p_+d1*r_*.4,p_+d1*r_*.8],[.0018,.0014,.0008],ao=1,n=6)
boxes('screen',[((-.345,.905,zc+.004),(.017,.030,.001))],ao=1)
# steering wheel (from photos): four spokes, wide airbag pad, almond-shaped button pods, star on the wheel's own axis.
# Outlines measured on a front-on photo, half of the wheel, in units of the outer radius, origin on the star.
from scipy.interpolate import splprep,splev
from scipy.spatial import Delaunay,cKDTree
from shapely.geometry import Polygon,Point
from shapely import contains_xy
SC=np.array([-.345,.8745,-.402]); SX_=np.array([1.,0,0]); SN=np.array([0,.37,.93]); SN/=np.linalg.norm(SN); SY=np.cross(SN,SX_); RO=.190
sw=lambda x,y,n: SC+np.multiply.outer(x,SX_)*RO+np.multiply.outer(y,SY)*RO+np.multiply.outer(n,SN)
def plate(nm,poly,hgt,drop,wid,ao,step=.018):
    """plate filling 'poly', standing at hgt(x,y) (metres), its border rounded off by 'drop' over 'wid'"""
    bd=[]
    for d_ in(0,.08,.22,.42,.7,1.):
        g_=poly.buffer(-d_*wid) if d_ else poly
        for q_ in(g_.geoms if hasattr(g_,'geoms') else [g_]):
            for r_ in [q_.exterior]+list(q_.interiors):
                n_=max(12,int(r_.length/(step*.6))); bd.append(np.array([r_.interpolate(k_/n_,normalized=True).coords[0] for k_ in range(n_)]))
    bd=np.concatenate(bd); x0,y0,x1,y1=poly.bounds; gx,gy=np.meshgrid(np.arange(x0,x1,step),np.arange(y0,y1,step)); gp=np.stack([gx.ravel(),gy.ravel()],1); inn=poly.buffer(-wid*1.15); gp=gp[contains_xy(inn,gp[:,0],gp[:,1])]
    p_=np.concatenate([bd,gp]); keep_=np.ones(len(p_),bool)
    for a_,b_ in cKDTree(p_).query_pairs(wid*.035): keep_[max(a_,b_)]=False
    p_=p_[keep_]; edge=[poly.exterior]+list(poly.interiors); fine=np.concatenate([np.array([r_.interpolate(t_).coords[0] for t_ in np.arange(0,r_.length,.0012)]) for r_ in edge]); kt=cKDTree(fine)
    H=lambda q_: hgt(q_[:,0],q_[:,1])-drop*(1-np.sqrt(np.clip(1-(1-np.clip(kt.query(q_)[0]/wid,0,1))**2,0,1)))
    t_=Delaunay(p_).simplices; c_=p_[t_].mean(1); t_=t_[contains_xy(poly.buffer(.0004),c_[:,0],c_[:,1])]
    e_=.003; gxh=(H(p_+[e_,0])-H(p_-[e_,0]))/(2*e_*RO); gyh=(H(p_+[0,e_])-H(p_-[0,e_]))/(2*e_*RO); n_=SN-np.multiply.outer(gxh,SX_)-np.multiply.outer(gyh,SY); n_/=np.linalg.norm(n_,axis=1,keepdims=True)
    add(nm,0,sw(p_[:,0],p_[:,1],H(p_)),n_,t_,ao)
def curve(P_,s=0.,n=160):
    """smooth closed outline through the points"""
    P_=np.array(P_+[P_[0]],float); k_,_=splprep(P_.T,s=s,per=1); return Polygon(np.array(splev(np.linspace(0,1,n,endpoint=False),k_)).T).buffer(0)
rnd=lambda g_,r_: g_.buffer(-r_).buffer(2*r_).buffer(-r_)       # rounds every corner
mir=lambda L_: L_+[(-x,y) for x,y in L_[::-1] if x>0]
def line(P_,n=24):
    P_=np.array(P_,float); d_=np.r_[0,np.cumsum(np.hypot(*np.diff(P_,axis=0).T))]; f_=PchipInterpolator(d_,P_); return [tuple(q_) for q_ in f_(np.linspace(0,d_[-1],n))]
arc=lambda a0,a1,r_,n=30: [(r_*np.cos(a_),r_*np.sin(a_)) for a_ in np.radians(np.linspace(a0,a1,n))]
# rim, thicker at ten to two, with its seam at the bottom
from scipy.interpolate import PchipInterpolator
lin=np.linspace
th,ph=np.meshgrid(lin(0,2*np.pi,121),lin(0,2*np.pi,25),indexing='ij'); rr=.0155+.0016*np.exp(-((np.abs(np.abs(th-np.pi/2)-np.pi/3))/.25)**2)
rd=np.multiply.outer(np.cos(th),SX_)+np.multiply.outer(np.sin(th),SY); nn=np.cos(ph)[...,None]*rd+np.sin(ph)[...,None]*SN; v=SC+rd*.1745+nn*rr[...,None]; I,J=np.meshgrid(np.arange(120),np.arange(24),indexing='ij'); q=(I*25+J).ravel()
SW0=len(groups)
add('leather',0,v.reshape(-1,3),nn.reshape(-1,3),np.concatenate([np.stack([q,q+25,q+26],1),np.stack([q,q+26,q+1],1)]),.85)
ring('black',SC-SY*.1745,SX_,.0154,.0006,ao=.5,n=40)
# leather spokes: the disc inside the rim minus the four openings
top=Polygon(arc(166,14,.86)+line([(.86,.17),(.76,.185),(.62,.215),(.36,.315),(0,.345)])+[(-x,y) for x,y in line([(.86,.17),(.76,.185),(.62,.215),(.36,.315),(0,.345)])[::-1]])
sR=Polygon(line([(.90,-.13),(.80,-.055),(.71,-.065),(.60,-.185),(.558,-.30),(.562,-.42),(.60,-.60)],40)+arc(-45,-8,.86))
bot=Polygon(line([(0,-.522),(.09,-.523),(.18,-.532),(.31,-.565),(.365,-.64),(.35,-.79)],30)+arc(-66,-114,.86)+[(-x,y) for x,y in line([(0,-.522),(.09,-.523),(.18,-.532),(.31,-.565),(.365,-.64),(.35,-.79)],30)[::-1]])
from shapely.affinity import scale as shs
openings=[rnd(g_.buffer(0),.045) for g_ in(top,sR,shs(sR,-1,1,origin=(0,0)),bot)]
base=Point(0,0).buffer(.905,quad_segs=48)
for g_ in openings: base=base.difference(g_)
hb=lambda x,y: np.interp(np.hypot(x,y),[.45,.62,.80,.92],[-.0185,-.0165,-.0075,-.002])
plate('leather',base,hb,.013,.055,.8)
# airbag pad: soft dome, with a crease where it turns down towards the lower spokes
pk,_=splprep(np.array([(.625,.232),(.560,.172),(.492,.088),(.455,-.010),(.478,-.112),(.552,-.188)]).T,s=0); podin=[tuple(q_) for q_ in np.array(splev(np.linspace(0,1,26),pk)).T]
half=line([(0,.368),(.20,.358),(.42,.312),(.625,.232)],22)+podin[1:]+line([podin[-1],(.545,-.30),(.548,-.40),(.572,-.475)],14)[1:]+line([(.572,-.475),(.45,-.562),(.30,-.545),(.10,-.518),(0,-.517)],18)[1:]
pad=rnd(Polygon(half+[(-x,y) for x,y in half[::-1] if x>0]).buffer(0),.010)
cx_=PchipInterpolator([-.60,-.45,-.28,-.10,.0,.4],[.455,.425,.400,.425,.60,.90])
hp=lambda x,y: -.0015-.0120*np.abs(x/.62)**2.4-.0130*np.abs((y+.07)/.44)**2.6-.0011*np.log1p(np.exp(np.clip((np.abs(x)-cx_(np.clip(y,-.6,.4)))/.016,-30,30)))
plate('leather',pad,hp,.0075,.030,.9)
# button pods
podR=rnd(curve(podin[::3]+podin[-1:]+[(.612,-.128),(.668,-.045),(.722,.035),(.700,.135),(.655,.205)]),.012)
hd=lambda x,y: -.0100-.014*np.clip(np.abs(x)-.45,0,1)
for sx in(-1,1):
    pd=podR.buffer(-.007) if sx>0 else shs(podR.buffer(-.007),-1,1,origin=(0,0)); plate('bay',pd,hd,.006,.022,.9,.014)
    plate('black',(podR if sx>0 else shs(podR,-1,1,origin=(0,0))).buffer(.006),lambda x,y: 0*x-.0150,.001,.01,.5,.03)
    for k_,(bx,by) in enumerate(((.617,.112),(.655,.018),(.507,.000),(.567,-.090))):
        h_=float(hd(np.array([bx]),0)[0]); disc('bay',sw(sx*bx,by,h_-.0006),SN,.0068,.0022,ao=.95,n=28); c_=lambda a_,b_: sw(sx*bx+a_*.024,by+b_*.024,h_+.0019)
        G=[[(-.6,0),(.6,0)],[(0,-.6),(0,.6)]] if sx>0 and k_==0 else [[(-.6,0),(.6,0)]] if sx>0 and k_==2 else [[(-.7,.1),(-.35,.4),(.35,.4),(.7,.1)]] if sx>0 else [[(-.6,-.3),(0,.45),(.6,-.3)]] if k_==0 else [[(-.6,.3),(0,-.45),(.6,.3)]] if k_==2 else [[(-.5,-.35),(.5,-.35),(.5,.35),(-.5,.35),(-.5,-.35)]]
        for g_ in G:
            for a_,b_ in zip(g_[:-1],g_[1:]): tube('chrome',[c_(*a_),(c_(*a_)+c_(*b_))/2,c_(*b_)],.0006,ao=1,n=5)
star(sw(0.,0.,-.0004),SN,SY,.0262)
groups[SW0:]=[(g_[0],13)+tuple(g_[2:]) for g_ in groups[SW0:]]      # the steering wheel turns
# stalks, both on the left on this car: cruise control above, indicators and wipers below
tube('black',[SC-SN*.075+SY*.040-SX_*.045,SC-SN*.060+SY*.048-SX_*.120,SC-SN*.050+SY*.052-SX_*.165],[.0055,.0060,.0075],ao=.8,n=14)
tube('black',[SC-SN*.075-SY*.012-SX_*.045,SC-SN*.062-SY*.016-SX_*.120,SC-SN*.050-SY*.018-SX_*.160,SC-SN*.044-SY*.019-SX_*.200],[.0070,.0080,.0125,.0115],ao=.8,n=16)
tube('interior',[SC-SN*.022,SC-SN*.06,SC-SN*.12,SC-SN*.19],[.050,.048,.055,.060],ao=.6,n=28)
# tunnel: shifter, trim plate, armrest
yt=float(ty(0,-.36)); zz=lin(-.50,-.10,24)
sheet(lambda x,z:(x,ty(0*x,z)+.008-.010*(np.abs(x)/.066)**6,z),'alu',lin(-.066,.066,13),zz,ao=.8,toward=(0,2,-.3))
boxes('chrome',[((s_*.043,yt+.010,-.37),(.003,.004,.062)) for s_ in(-1,1)]+[((0,yt+.010,-.37+s_*.062),(.046,.004,.003)) for s_ in(-1,1)],ao=.7)
tube('leather',[(0,yt+.005,-.365),(0,yt+.03,-.363),(0,yt+.055,-.360),(0,yt+.075,-.357)],[.040,.030,.017,.011],ao=.7,n=20)
tube('chrome',[(0,yt+.075,-.357),(0,yt+.085,-.356),(0,yt+.095,-.355)],.010,ao=.8); tube('leather',[(0,yt+.095,-.355),(0,yt+.105,-.354),(0,yt+.135,-.349),(0,yt+.153,-.345),(0,yt+.158,-.344)],[.013,.019,.021,.017,.002],ao=.8,n=20)
put('leather',(0,.565,.075),(.082,.045,.165),.022,ao=.75,bulge=.010); put('bay',(0,.495,.075),(.076,.045,.158),.012,ao=.5)
boxes('trim',[((-.41,.40,-.715),(.030,.026,.008)),((-.31,.40,-.70),(.018,.045,.008))],ao=.6)
# seat belts and buckles
PY,PX=[.32,.60,.92,1.00,1.10,1.20,1.30],[.78,.78,.77,.73,.69,.645,.585]; pin=lambda y: np.interp(y,PY,PX)-.09; pzc=lambda y: .17+.065*np.clip((y-.92)/.38,0,1)
for sx in(-1,1):
    # belt lying flat on the pillar trim, from its upper guide to the anchor at the sill
    sheet(lambda y,b:(sx*(pin(y)-.009),y,pzc(y)+b),'bay',lin(.40,1.135,40),lin(-.023,.023,3),ao=.75,toward=(0,.8,.2))
    yt_=1.14; put('trim',(sx*(pin(yt_)-.010),yt_,float(pzc(yt_))),(.010,.016,.034),.006,ao=.75); boxes('chrome',[((sx*(pin(yt_)-.021),yt_-.004,float(pzc(yt_))),(.0015,.004,.025))],ao=.8)
    put('trim',(sx*(pin(.40)-.010),.40,.17),(.011,.030,.034),.008,ao=.6); boxes('chrome',[((sx*(pin(.62)-.0105),.62,.17),(.0015,.026,.020))],ao=.8); boxes('black',[((sx*(pin(.655)-.0115),.655,.17),(.0035,.010,.026))],ao=.8)
    boxes('black',[((sx*.103,.430,.16),(.009,.066,.016))],ao=.7); boxes('redplastic',[((sx*.103,.500,.16),(.0075,.004,.012))],ao=.9)
RB=P[F[mid==names.index('leather')]]; RB=RB[RB[:,:,2].min(1)>.35]
for x_ in(-.17,.17):
    t=cast((x_,.95,.70),(0,-1,0),RB); y_=.95-t if t==t else .52; boxes('black',[((x_,y_+.012,.70),(.011,.022,.011))],ao=.8); boxes('redplastic',[((x_,y_+.036,.70),(.009,.004,.009))],ao=.9)
# --- door cards (they swing with the doors)
for part,sx,z0,z1,zh in((1,-1,-.70,.10,-.45),(2,1,-.70,.10,-.45),(3,-1,.32,.88,.42),(4,1,.32,.88,.42)):
    aim=(0,.75,(z0+z1)/2); L_=z1-z0; X_=lambda y,z: np.maximum(sxf(y,z),.712)
    zi=lin(z0+.10,z1-.06,30); sheet(lambda z,y:(sx*(X_(y,z)-.014*np.clip(np.minimum(np.minimum(z-zi[0],zi[-1]-z)/.05,np.minimum(y-.655,.815-y)/.02),0,1)),y,z),'leather',zi,lin(.655,.815,18),part,.62,aim)
    zm=(z0+z1)/2+.06; xm=float(X_(.66,zm)); put('leather',(sx*(xm-.022),.660,zm),(.036,.022,L_*.30),.018,part=part,ao=.75)
    tube('trim',[(sx*(xm-.012),.675,zm-L_*.27),(sx*(xm-.036),.712,zm-L_*.27),(sx*(xm-.038),.760,zm-L_*.24),(sx*(xm-.010),.800,zm-L_*.20)],[.011,.012,.012,.010],part=part,ao=.75,n=14)
    xh=float(X_(.885,zh)); put('black',(sx*(xh-.004),.890,zh),(.007,.022,.052),.006,part=part,ao=.5); put('chrome',(sx*(xh-.014),.890,zh+.004),(.005,.010,.036),.004,part=part,ao=.8)
    put('alu',(sx*(xm-.036),.682,zm-.008),(.019,.003,.075 if part<3 else .035),.0025,part=part,ao=.8)
    boxes('black',[((sx*(xm-.036),.686,zm-.05+k_*.028),(.009,.003,.009)) for k_ in range(4 if part<3 else 1)],part,.9)
    zs=z0+.12 if part<3 else z0+.14; xs_=float(X_(.52,zs)) if part<3 else float(sxf(.52,zs))+.002; disc('black',(sx*(xs_+.004),.520,zs),(-sx,.1,0),.068 if part<3 else .050,.012,part,.45); ring('trim',(sx*(xs_-.008),.520,zs),(-sx,.1,0),.068 if part<3 else .050,.004,part)
    for k_ in(1,2,3): ring('bay',(sx*(xs_-.009),.520,zs),(-sx,.1,0),(.017 if part<3 else .0125)*k_,.0015,part,.7)
    if part<3: put('bay',(sx*(float(X_(.47,-.10))-.020),.475,-.10),(.028,.055,.21),.014,part=part,ao=.5)
# --- boot
_sk=np.unique(F[(mid==0)|(mid==1)]); _kt=cKDTree(P[_sk])
def tuck(p,dep,it=4):
    """pushes points under the outer skin until they lie at least 'dep' below it"""
    p=np.array(p,float); sh=p.shape; p=p.reshape(-1,3)
    for _ in range(it):
        d_,i_=_kt.query(p,k=6); n_=N[_sk][i_]; h_=((P[_sk][i_]-p[:,None])*n_).sum(2); k_=h_.argmin(1); r=np.arange(len(p)); m_=(d_[:,0]<.12)&(h_[r,k_]<dep); p[m_]+=-n_[r,k_][m_]*(dep-h_[r,k_][m_])[:,None]
    return p.reshape(sh)
C_b=P[F].mean(1); tgp_=P[F[(PART==6)&(mid==0)&(C_b[:,2]>1.9)]].reshape(-1,3); tgg_=P[F[(PART==6)&(mid==1)]].reshape(-1,3); ex=lambda V,y,d=.012: np.abs(V[np.abs(V[:,1]-y)<d,0]).max()
hy=np.r_[lin(.575,.965,24),lin(1.0,1.28,16)]; hx=np.array([ex(tgp_ if y<.98 else tgg_,y) for y in hy]); hx[24:]=np.polynomial.Polynomial.fit(hy[24:],hx[24:],4)(hy[24:]); TG=np.array([(-x,y) for x,y in zip(hx,hy)][::-1]+[(-.45,.566),(.45,.566)]+list(zip(hx,hy))+[(.47,1.298),(-.47,1.298)])      # outline of the tailgate, from its own skin
tgv=P[np.unique(F[(PART==6)&((mid==0)|(mid==1)|(mid==3))&((C_b[:,2]>1.66)|(mid==1))])]; tzL=LinearNDInterpolator(tgv[:,:2],tgv[:,2]); tzN=NearestNDInterpolator(tgv[:,:2],tgv[:,2])
def tz(x,y): a=tzL(x,y); return np.where(np.isnan(a),tzN(x,y),a)
half=lambda y: np.interp(y,hy,hx)
FL=.548; ao_=.75
ye=np.linspace(.60,.96,40); zE=np.polynomial.Polynomial.fit(ye,np.median([tz(s_*(half(ye)-o_),ye) for s_ in(-1,1) for o_ in(.03,.04,.05)],0),3)
lm_=P[F[(PART==0)&np.isin(mid,(0,2,3,7))&(C_b[:,2]>1.88)]].reshape(-1,3); ly=lin(.56,1.0,24); lx=np.array([min(np.abs(lm_[(np.abs(lm_[:,1]-y)<.014)&(np.abs(lm_[:,0])>.40),0]).min(),float(half(y))) for y in ly]); lx=np.minimum(np.minimum(lx,np.r_[lx[1:],1]),np.r_[1,lx[:-1]])      # inner side of the tail lamps
cf_=np.polynomial.Polynomial.fit(ly,lx,3); lx=cf_(ly)-np.maximum(cf_(ly)-lx,0).max()*.6
def wall(sx):
    def f(v,y):
        z_end=seal_z(np.clip(y,.56,1.1))-.002-.075*np.clip((.65-y)/.10,0,1)**2; z=1.225+(z_end-1.225)*v; w=np.interp(y,[FL,.80,1.0],[.560,.590,.60]); top=np.interp(z,zb,sill); w=w+(top-w)*np.clip((y-.90)/.10,0,1)**1.5
        k=np.clip((z-(z_end-.75))/.75,0,1); k=k*k*(3-2*k); return sx*(w+(np.interp(y,ly,lx)-.005-w)*k),y,z
    return f
sd=FOLD[(np.abs(FOLD[:,0])>.40)&(FOLD[:,1]>1.0)&(FOLD[:,1]<1.275)]; yf=lin(1.012,1.272,18); sd=sd[np.argsort(sd[:,1])]; print('fold',len(FOLD),len(sd),FOLD.min(0),FOLD.max(0)); xf,zf_=[np.polynomial.Polynomial.fit(sd[:,1],q_,4)(yf) for q_ in(np.abs(sd[:,0]),sd[:,2])]
from scipy.interpolate import PchipInterpolator
_ys=[.56,.62,.70,.80,.90,1.00,1.09,1.15,1.20,1.24,1.27]; _fx=lambda y: np.interp(y,yf,xf)
seal_x=PchipInterpolator(_ys,[.425,.468,.492,.503,.505,.494,.474]+[float(_fx(y))-.001 for y in(1.15,1.20,1.24,1.27)])      # half width of the opening, inside the seal
lx=np.minimum(lx,seal_x(ly)+.005)
_yz=np.r_[lin(.56,.90,8),1.11,1.15,1.20,1.24,1.27]; seal_z=PchipInterpolator(_yz,np.r_[zE(np.clip(lin(.56,.90,8),.58,1.0))-.014,np.interp([1.11,1.15,1.20,1.24,1.27],yf,zf_)-.002])
for sx in(-1,1):
    sheet(wall(sx),'interior',lin(0,1,50),lin(FL,1.012,30),ao=ao_,toward=(0,.8,1.6))
    g_=wall(sx)          # luggage net
    for k_ in range(-7,12):
        for d_ in(-1,1):
            s_=lin(0,1,12); u0=k_/11.+(s_ if d_>0 else 1-s_)*.62; ok=(u0>=0)&(u0<=1)
            if ok.sum()<3: continue
            x_,y_,z_=g_(.60+.27*u0[ok],.585+.20*s_[ok]); tube('trim',np.stack([x_-sx*.012,y_,z_],1),.0016,ao=.8,n=5)
    x_,y_,z_=g_(lin(.60,.87,14),np.full(14,.788)); tube('black',np.stack([x_-sx*.012,y_,z_],1),.005,ao=.8,n=8)
    ring('chrome',(sx*.30,FL+.006,1.36),(0,1,.15),.014,.0022)
def floor(x,v): ze=tz(np.clip(x*.44,-.44,.44),np.full(x.shape,.60))-.10; z_=1.215+(ze-1.215)*v; k_=np.clip((z_-(zE(.58)-.016-.75))/.75,0,1); k_=k_*k_*(3-2*k_); return x*(.562+(np.interp(.56,ly,lx)-.003-.562)*k_),np.full(x.shape,FL),z_
sheet(floor,'interior',lin(-1,1,30),lin(0,1,30),ao=ao_,toward=(0,2,1.7))
boxes('black',[((0,FL+.001,1.60),(.555,.0008,.0025))],ao=.6)
put('trim',(0,FL+.004,1.965),(.036,.007,.030),.006,ao=.8); boxes('black',[((0,FL+.0015,1.965),(.046,.001,.040))],ao=.7)
sheet(lambda x,v:(x*.462,FL+.012*np.sin(np.clip(v*3,0,1)*np.pi/2)+0*x,tz(x*.45,np.full(x.shape,.60))-.105+.095*v),'rim',lin(-1,1,40),lin(0,1,10),ao=.65,toward=(0,2,2))
for k_ in range(4): xx=lin(-.44,.44,24); tube('chrome',np.stack([xx,np.full(24,FL+.013),tz(xx,np.full(24,.60))-.075+k_*.014],1),.0018,ao=.7,n=6)
put('interior',(0,.775,1.222),(.575,.235,.012),.010,ao=ao_); boxes('black',[((.14,.775,1.2352),(.002,.225,.0006))],ao=.6)
# load cover: cassette and a short length pulled out
tube('trim',[(-.64,1.005,1.262),(-.3,1.005,1.262),(.3,1.005,1.262),(.64,1.005,1.262)],.026,ao=.75,n=18)
def cover(x,v): notch=1-.22*np.exp(-(x/.16)**4); L_=.30*notch-.05*np.abs(x)**3; return x*(.60-.05*v),1.012-.022*v-.075*v**2*(1-.4*np.abs(x)**2),1.27+L_*v
sheet(cover,'trim',lin(-1,1,50),lin(0,1,18),ao=.85,toward=(0,3,2)); x_,y_,z_=cover(lin(-1,1,50),np.ones(50)); tube('bay',np.stack([x_,y_,z_],1),.006,ao=.8,n=8)
# rear edge of the opening: painted gutter under the roof end, dark pillar trims from the skin to the lining, rubber seal
tp_=FOLD[(np.abs(FOLD[:,0])<.42)&(FOLD[:,1]>1.2)]; pt=np.polynomial.Polynomial.fit(tp_[:,0],tp_[:,1],2); zt_=float(np.median(tp_[:,2])); sp_=P[F[(PART==6)&(mid==0)&(C_b[:,2]<1.53)]].reshape(-1,3); sp_=sp_[sp_[:,2]<1.520]; ys_=np.array([sp_[np.abs(np.abs(sp_[:,0])-x)<.03,1].max() for x in lin(0,.52,14)])
print('boot edge',zt_,pt(0),pt(.4),ys_.round(3),xf.round(3),zf_.round(3))
gi_=np.unique(F[(PART==6)&(mid==1)]); gi_=gi_[(N[gi_,1]<-.5)&(P[gi_,2]<2.05)]; gb=lambda x,z: np.stack([0*x+1,z-1.66,(z-1.66)**2,(z-1.66)**3,x*x,x*x*(z-1.66),x*x*(z-1.66)**2,x**4,x**4*(z-1.66)],-1); gc_=np.linalg.lstsq(gb(P[gi_,0],P[gi_,2]),P[gi_,1],rcond=None)[0]; under=lambda x,z: gb(x,z)@gc_      # underside of the closed rear window
print('glass fit',len(gi_),np.abs(under(P[gi_,0],P[gi_,2])-P[gi_,1]).max())
# the opening: one painted surface all around, from the skin to the seal; behind the seal only the cabin itself
def outer(y): t=np.clip((y-.985)/.045,0,1); t=t*t*(3-2*t); return np.stack([half(y)-.003+.010*t,y,tz(half(y)-.03,y)-.014-.020*t],-1)
def inner(y): return np.stack([seal_x(y)+.008*np.clip((y-1.02)/.08,0,1),y,seal_z(y)],-1)
def along(p,n): d=np.r_[0,np.cumsum(np.linalg.norm(np.diff(p,axis=0),axis=1))]; u=lin(0,d[-1],n); return np.stack([np.interp(u,d,p[:,k]) for k in range(3)],1)
def roof(x): a=np.abs(x); return np.stack([x,np.interp(a,lin(0,.52,14),ys_)-.024,0*x+1.512],-1)
def edge(x): ye=pt(x); return np.stack([x,np.minimum(ye-.006,under(x,0*x+zt_)-.0135),0*x+zt_+.003],-1)
y1=1.215; xc=.375; ya=lin(.580,y1,60); a0,a2=inner(np.array([y1]))[0],edge(np.array([xc]))[0]; t0=inner(np.array([y1]))[0]-inner(np.array([y1-.01]))[0]; b0=a0+t0*(1.262-y1)/.01; b0[1]=a2[1]; b0[0]=max(b0[0],.43)
t=lin(0,1,31)[:,None]; arc=along((1-t)**2*a0+2*t*(1-t)*b0+t*t*a2,31)
oc=np.concatenate([along(np.concatenate([outer(lin(y1,1.274,12)),roof(np.array([.519]))]),16),along(roof(lin(.519,xc,10)),16)[1:]])
xt=lin(xc,0,24); O_=np.concatenate([outer(ya),oc[1:],roof(xt)[1:]]); I_=np.concatenate([inner(ya),arc[1:],edge(xt)[1:]])
for _ in range(14): O_[1:59]=(O_[:58]+2*O_[1:59]+O_[2:60])/4
g_=np.clip((I_[:,1]-1.09)/.05,0,1); I_[:,1]-=g_*np.maximum(I_[:,1]-under(I_[:,0],np.minimum(I_[:,2],2.05))+.0135,0)      # never through the closed window
top_=np.r_[np.zeros(59),lin(0,1,31),np.ones(23)][:,None]      # 0 on the sides, 1 under the roof
_f=.88+.10*np.clip(top_*3,0,1); _b=np.exp(-((np.arange(len(I_))-73)/9.)**2); I_[:,2]+=.004*_b; M_=O_*(1-_f)+I_*_f; M_[:,2]+=.006*_b; _r=np.clip(top_[:,0]*3,0,1); M_[:,1]=M_[:,1]*(1-_r)+_r*np.maximum(M_[:,1],pt(np.minimum(np.abs(I_[:,0]),.43))+.0015)
O0=O_+np.array([0,.013,0])*top_
def frame(sx):
    R=np.stack([O0,O_]+[O_*(1-w)+M_*w for w in lin(0,1,9)[1:]]+[I_],1); q=R[:,1:-1]; g=np.clip((q[...,1]-1.09)/.05,0,1)*(1-np.clip((top_-.86)/.14,0,1)); q[...,1]-=g*np.maximum(q[...,1]-under(np.minimum(q[...,0],.50),np.clip(q[...,2],1.62,2.05))+.004,0)*(q[...,2]>1.60); R=R*np.array([sx,1,1]); k=np.arange(len(R)); m=np.arange(R.shape[1]); return lambda a,b: tuple(R[a.astype(int),b.astype(int),q] for q in range(3)),k,m
for sx in(-1,1):          # body colour next to the skin, then the dark channel down to the seal (from a photo)
    f_,k_,m_=frame(sx); sheet(f_,'carpaint',k_,m_[:5],ao=.45,toward=(0,1.0,4)); sheet(f_,'black',k_,m_[4:],ao=.55,toward=(0,1.0,4))
for sx in(-1,1):          # rubber stops of the tailgate, in the channel; carpeted shelf between the side lining and the quarter window
    q_=(O_[30]*.45+I_[30]*.55)*np.array([sx,1,1]); put('trim',tuple(q_+np.array([0,0,-.012])),(.013,.020,.010),.004,ao=.8)
    def shelf(z,v): xw,yw,_=wall(sx)((z-1.225)/(float(np.ravel(seal_z(1.012))[0])-1.227),np.full(z.shape,1.006)); xw=np.abs(xw); xo=np.maximum(.668-.073*(z-1.72)-.10*np.clip(z-1.78,0,1),xw+.002); l_=np.clip((v-.85)/.15,0,1); return sx*(xw+(xo-xw)*np.clip(v/.85,0,1)),1.006-.029*np.clip(v/.8,0,1)**.8+.016*l_,z      # its outer lip hides the painted ledge under the window
    sheet(shelf,'interior',lin(1.27,1.93,40),np.r_[lin(0,.85,10),1.],ao=.45,toward=(0,3,1.6))
side_p=I_.copy(); xb_=lin(-.40,.40,40); bot_p=np.stack([xb_,np.full(40,.574),tz(xb_*.98,np.full(40,.60))-.024],1); top_p=side_p[-1:]
pp=np.concatenate([side_p,top_p,side_p[::-1]*np.array([-1,1,1]),bot_p]); d_=np.r_[0,np.cumsum(np.linalg.norm(np.diff(np.concatenate([pp,pp[:1]]),axis=0),axis=1))]; u_=lin(0,d_[-1],260)[:-1]; pp=np.stack([np.interp(u_,d_,np.r_[pp[:,k_],pp[0,k_]]) for k_ in range(3)],1)
for _ in range(9): pp=(np.roll(pp,1,0)+pp*2+np.roll(pp,-1,0))/4
m_=(pp[:,1]>1.14); pp[m_,1]=np.minimum(pp[m_,1],under(pp[m_,0],np.minimum(pp[m_,2],2.05))-.0135)
print('seal clearance',(under(pp[m_,0],pp[m_,2])-pp[m_,1]).min().round(4))
tube('trim',np.concatenate([pp,pp[:2]]),.0085,ao=.8,n=10)
def tgin(u_,y): x=u_*(half(y)-.035); return x,y,tz(x,y)-.034-.012*np.clip((1-np.abs(u_))/.1,0,1)
sheet(tgin,'trim',lin(-1,1,50),lin(.60,.965,26),6,.6,toward=(0,.8,1.2))
xx=lin(-.09,.09,9); zt=float(tz(0,.66)); put('black',(-.20,.665,zt-.055),(.055,.018,.012),.010,part=6,ao=.7); put('black',(0,.622,zt-.045),(.030,.016,.016),.008,part=6,ao=.7)
# --- engine cover: ribbed, bright tapering blade with the star, filler cap at the rear right
# ---- wheels: a 17 inch six-spoke alloy, measured on a photo (lengths in units of the rim radius)
FACE,RR=.840,.2290
from scipy.interpolate import PchipInterpolator
def smooth(a,b,x): t=np.clip((x-a)/(b-a),0,1); return t*t*(3-2*t)
CR=.68                                                    # the crease across each spoke
hA=PchipInterpolator([0,.24,.32,.45,.58,CR],[-.0230,-.0230,-.0205,-.0125,-.0040,.0020])
def hgt(s,t):
    r=np.hypot(s,t); k=smooth(.32,.52,s); rho=np.minimum(r*(1-k)+s*k,CR); return np.where(s<=CR,hA(rho),.0020-.0190*(s-CR)/.29)
def hnor(s,t,out):
    e=1e-4; s=np.where(out,np.maximum(s,CR+2e-4),np.minimum(s,CR-2e-4)); return -(hgt(s+e,t)-hgt(s-e,t))/(2*e*RR),-(hgt(s,t+e)-hgt(s,t-e))/(2*e*RR)
# window outline: F on the face, T at the foot of the sloping flank; both start on the line halfway between two spokes
Fk=np.array([(.2350,.1357),(.2460,.1210),(.2650,.1080),(.3000,.0970),(.3600,.0860),(.4600,.0760),(.5700,.0705),(CR,.0720),(.8200,.0960),(.9720,.1200)])
Tk=np.array([(.2720,.1570),(.2820,.1450),(.3000,.1350),(.3320,.1270),(.3900,.1200),(.4800,.1180),(.5800,.1230),(CR,.1330),(.8200,.1370),(.9720,.1390)])
kk=np.arange(10.); Fc,Tc=PchipInterpolator(kk,Fk),PchipInterpolator(kk,Tk); Cs=PchipInterpolator([0,1,2,3,4,5,6,7,8,9],[0,.09,.17,.255,.345,.46,.57,CR,.82,.972])
def spoke(sx,cz,rot):
    cr_,sr_=np.cos(rot),np.sin(rot)
    def put3(s,t,a,ns,nt,na,ao):
        L_=np.sqrt(ns**2+nt**2+na**2); y,z=(s*cr_-t*sr_)*RR,(s*sr_+t*cr_)*RR; v=np.stack([sx*(FACE+a),.316+y,cz+z],2); n_=np.stack([sx*na,ns*cr_-nt*sr_,ns*sr_+nt*cr_],2)/L_[...,None]
        A,B=s.shape; I,J=np.meshgrid(np.arange(A-1),np.arange(B-1),indexing='ij'); q=(I*B+J).ravel(); add('alloy',0,v.reshape(-1,3),n_.reshape(-1,3),np.concatenate([np.stack([q,q+B,q+B+1],1),np.stack([q,q+B+1,q+1],1)]),ao)
    for u0,u1,m in((0,7,57),(7,9,9)):
        out=u0==7; u=lin(u0,u1,m); f,t_=Fc(u),Tc(u); cs=Cs(u)
        for sd in(-1,1):
            w=lin(0,1,9); S=cs[:,None]+(f[:,:1]-cs[:,None])*w; T=f[:,1:]*w; a=hgt(S,T); ns,nt=hnor(S,T,out); put3(S,sd*T,a,ns,sd*nt,np.ones_like(a),.95)
            # flank, then the wall down into the wheel
            aF=hgt(f[:,0],f[:,1]); aT=aF-np.interp(u,[0,3,7,9],[.020,.021,.024,.020]); d=np.gradient(t_ if False else (f+t_)/2,axis=0); d/=np.linalg.norm(d,axis=1,keepdims=True); no=np.stack([-d[:,1],d[:,0]],1)
            wd=np.linalg.norm(t_-f,axis=1)*RR; dr=aF-aT; S=np.stack([f[:,0],t_[:,0]],1); T=np.stack([f[:,1],t_[:,1]],1); A2=np.stack([aF,aT],1)
            put3(S,sd*T,A2,np.stack([no[:,0]*dr]*2,1),sd*np.stack([no[:,1]*dr]*2,1),np.stack([wd]*2,1),.80)
            S=np.stack([t_[:,0]]*2,1); T=np.stack([t_[:,1]]*2,1); A2=np.stack([aT,aT-.040],1); put3(S,sd*T,A2,np.stack([no[:,0]]*2,1),sd*np.stack([no[:,1]]*2,1),np.full(S.shape,.12),.45)
def lathe(nm,prof,sx,cz,ao,n=96):
    """smooth surface of revolution, profile (radius, axial) walked from the lip inwards"""
    prof=np.array(prof,float); d=np.gradient(prof,axis=0); d/=np.linalg.norm(d,axis=1,keepdims=True); nr,na=d[:,1],-d[:,0]; th=lin(0,2*np.pi,n+1); m=len(prof)
    v=np.stack([np.repeat(sx*(FACE+prof[:,1:]),n+1,1),.316+prof[:,:1]*np.cos(th),cz+prof[:,:1]*np.sin(th)],2); nn=np.stack([np.repeat(sx*na[:,None],n+1,1),nr[:,None]*np.cos(th),nr[:,None]*np.sin(th)],2)
    I,J=np.meshgrid(np.arange(m-1),np.arange(n),indexing='ij'); q=(I*(n+1)+J).ravel(); b=n+1; aa=np.repeat(np.broadcast_to(ao,(m,)),n+1); add(nm,0,v.reshape(-1,3),nn.reshape(-1,3),np.concatenate([np.stack([q,q+b,q+b+1],1),np.stack([q,q+b+1,q+1],1)]),1.); g_=groups[-1]; groups[-1]=g_[:4]+(aa.astype(float),g_[5])
for sx in(-1,1):
    for cz in(-1.5058,1.1802):
        W0=len(groups)
        ax_=(sx,0,0); at=lambda r,t,a: (sx*(FACE+a),.316+r*np.cos(t),cz+r*np.sin(t)); z0=float(hA(0.))
        lathe('alloy',[(RR*q,a) for q,a in((.992,-.008),(1.0,-.004),(1.0,-.001),(.994,.0012),(.985,.0014),(.977,.0002),(.970,-.0025))],sx,cz,.95)
        lathe('alloy',[(RR*q,a) for q,a in((.970,-.0025),(.955,-.009),(.93,-.017),(.89,-.026),(.84,-.034),(.80,-.042),(.785,-.052),(.78,-.075),(.775,-.17))],sx,cz,np.array([.95,.95,.92,.88,.80,.70,.55,.40,.20]))
        disc('black',at(0,0,-.150),ax_,.180,.002,ao=.3,n=48); disc('trim',at(0,0,-.098),ax_,.146,.004,ao=.8,n=56); disc('black',at(0,0,-.094),ax_,.078,.012,ao=.5,n=40)
        for k_ in range(24): disc('black',at(.095+.018*(k_%3),2*np.pi*k_/24,-.0938),ax_,.0032,.0005,ao=.5,n=8)
        bt=np.pi/2*(1 if cz<0 else -1)
        for t_ in lin(-.42,.42,9): disc('bay',at(.122,bt+t_,-.092),ax_,.028,.020,ao=.6,n=16)
        for k_ in range(6): spoke(sx,cz,2*np.pi*k_/6)
        disc('alloy',at(0,0,z0),ax_,.0425,.0025,ao=.95,n=56)
        for k_ in range(5):
            t_=2*np.pi*(k_+.5)/5; ring('alloy',at(.0545,t_,z0+.0022),ax_,.0122,.0012,ao=.9,n=28); disc('trim',at(.0545,t_,z0),ax_,.0118,.0029,ao=.35,n=28); disc('chrome',at(.0545,t_,z0+.0029),ax_,.0068,.0010,ao=.6,n=6); disc('black',at(.0545,t_,z0+.0039),ax_,.0032,.0003,ao=.5,n=12)
        for k_ in range(6): disc('black',at(.0590,2*np.pi*k_/6,z0),ax_,.0030,.0006,ao=.5,n=12)
        disc('alloy',at(0,0,z0+.0025),ax_,.0350,.0030,ao=1,n=48); ring('black',at(0,0,z0+.0055),ax_,.0335,.0010,ao=.8,n=48); star(at(0,0,z0+.0058),ax_,(0,1,0),.0315,'black',ao=1)
        tv=np.radians(140); tube('black',[at(.187,tv,-.046),at(.184,tv,-.030),at(.181,tv,-.016)],[.0045,.0038,.0036],ao=.8,n=10)
        groups[W0:]=[(g_[0],12 if cz<0 else 0)+tuple(g_[2:]) if g_[0]==names.index('bay') else (g_[0],7 if cz<0 else 8)+tuple(g_[2:]) for g_ in groups[W0:]]      # all but the caliper turns; the front one follows the steering (12)
# ---- door openings: painted jamb, rubber seal and a clean inner trim, from the skin to the cabin (the model leaves a ragged gap there)
KS=P[F[(mid==10)&(PART==0)]]; KS=KS[(np.abs(KS[:,:,0]).max(1)>.45)&(KS[:,:,2].min(1)<1.35)&(KS[:,:,2].max(1)>-1.0)&(KS[:,:,1].min(1)<1.05)]; KL=KS*np.array([-1,1,1])
BD=P[F[(mid==0)&(PART==0)]]; BD=BD[(BD[:,:,0].max(1)>.6)&(BD[:,:,2].min(1)<1.45)&(BD[:,:,2].max(1)>-1.15)&(BD[:,:,1].min(1)<1.1)]; KR=KS[KS[:,:,0].max(1)>.45]; KL=KL[KL[:,:,0].max(1)>.45]
def opening(pts,wid,name):
    pts=np.array(pts,float); k_,_=splprep(pts.T,s=2e-4,k=3); u=lin(0,1,90); z_,y_=np.array(splev(u,k_)); dz,dy=np.array(splev(u,k_,der=1)); L_=np.hypot(dz,dy); nz,ny=dy/L_,-dz/L_       # to the inside of the opening
    if (nz*(np.mean(z_)*0+.0)+ny).sum()<0 and name=='sill': nz,ny=-nz,-ny
    c0=np.array([-.36,.70]) if pts[:,0].min()<-.5 else np.array([.62,.75])
    if ((c0[0]-z_)*nz+(c0[1]-y_)*ny).mean()<0: nz,ny=-nz,-ny
    # the skin just outside the edge
    xo=np.array([1.2-cast((1.2,yy-.014*n2,zz-.014*n1),(-1,0,0),BD) for zz,yy,n1,n2 in zip(z_,y_,nz,ny)]); ok=(xo>.70)&(xo<.95); xo=np.interp(u,u[ok],xo[ok]); xo=np.convolve(np.pad(xo,4,'edge'),np.ones(9)/9,'valid')
    W_=np.interp(u,*wid); prof=np.array([0,.02,.10,.30,.60,.85,1.]); xin=.716
    for sx in(-1,1):
        T_=KR if sx>0 else KL
        # jamb: carries on from the model's own flange (3 cm deep) down to the cabin
        x0=xo-.0315; ju=lambda s: .0125+.029*s**1.3; jamb=lambda i,s: (sx*(x0[i.astype(int)]-(x0[i.astype(int)]-xin)*s),y_[i.astype(int)]+ny[i.astype(int)]*ju(s),z_[i.astype(int)]+nz[i.astype(int)]*ju(s))
        sheet(jamb,'carpaint',np.arange(90),lin(0,1,14),ao=np.tile(lin(.35,.60,14),90),toward=(sx*2.,.8,float(np.mean(z_))+float(np.mean(nz))))
        tube('black',np.stack([np.full(90,sx*(xin+.003)),y_+ny*.043,z_+nz*.043],1),np.r_[.001,.006,np.full(86,.0085),.006,.001],ao=.6,n=10)
        zp=(-.62,.02) if name=='front' else (.32,.66); k_=np.where((ny>.97)&(z_>zp[0])&(z_<zp[1]))[0]      # sill plate, lying on the jamb
        if len(k_)>3: sheet(lambda i,s:(lambda q:(q[0],q[1]+.0025*np.clip(np.minimum((s-.30)/.04,(.86-s)/.04),0,1),q[2]))(jamb(i,s)),'rim',k_.astype(float),lin(.30,.86,12),ao=.7,toward=(sx*.74,3.,float(np.mean(z_))))
        tt=lin(0,1,16); G=np.zeros((90,16))
        for i in range(0,90,3):
            for j in range(16):
                w=.046+(W_[i]-.046)*tt[j]; h_=cast((.7155,y_[i]+ny[i]*w,z_[i]+nz[i]*w),(-1,0,0),T_); G[i,j]=.7155-h_ if h_==h_ else 0
        for i in range(90): a=i//3*3; b=min(a+3,87); G[i]=np.maximum(G[a],G[b])
        base=np.broadcast_to(xin-.004-.022*tt**1.5-.05*np.clip((tt-.86)/.14,0,1)**2,(90,16)); X_=np.maximum(base,np.minimum(G+.006,xin-.002))
        for _ in range(3): Xp=np.pad(X_,1,'edge'); X_=np.maximum(X_,(Xp[:-2,1:-1]+Xp[2:,1:-1]+Xp[1:-1,:-2]+Xp[1:-1,2:])/4)
        for _ in range(10): Xp=np.pad(X_,((2,2),(1,1)),'edge'); X_=np.minimum(np.maximum(X_-.004,(Xp[:-4,1:-1]+2*Xp[1:-3,1:-1]+2*Xp[3:-1,1:-1]+Xp[4:,1:-1]+2*X_)/8),xin-.002)
        w=.046+(W_[:,None]-.046)*tt[None]; YY,ZZ=y_[:,None]+ny[:,None]*w,z_[:,None]+nz[:,None]*w
        sheet(lambda i,j: (sx*X_[i.astype(int),j.astype(int)],YY[i.astype(int),j.astype(int)],ZZ[i.astype(int),j.astype(int)]),'leather',np.arange(90),np.arange(16),ao=.60,toward=(sx*3.,.8,float(np.mean(z_))))
import parts as _p
def rim(part,c0,a0,a1,n=60):
    """outline of a door in the side view, sampled round c0 (outermost point of the skin in each direction)"""
    t=P[F[(PART==part)&(mid==0)]]; t=t[(np.abs(t[:,:,0]).max(1)<.845)&(np.abs(t[:,:,0]).min(1)>.70)]; w=np.random.default_rng(1).dirichlet((.6,.6,.6),30); q=np.einsum('kj,ijl->kil',w,t).reshape(-1,3); q=np.concatenate([q,t.reshape(-1,3)])
    d=q[:,[2,1]]-c0; a=np.degrees(np.arctan2(d[:,1],d[:,0]))%360; r=np.hypot(*d.T); A=np.linspace(a0,a1,n); R=np.array([r[np.abs((a-x+180)%360-180)<1.0].max() for x in A]); A=np.radians(A); return np.stack([c0[0]+R*np.cos(A),c0[1]+R*np.sin(A)],1)
FRp=rim(1,np.array([-.36,.70]),156,322); REp=rim(3,np.array([.60,.72]),223,383)
opening(FRp,([0,.12,.30,.45,.60,1],[.10,.165,.175,.15,.125,.125]),'front'); opening(REp,([0,.25,.45,.60,.85,1],[.125,.135,.185,.20,.15,.07]),'rear')
# ---- number plate holders (the plates themselves are textured by the launcher)
put('black',(.004,.430,-2.2425),(.2645,.0595,.0045),.0035,ao=.7)
v=len(groups); put('black',(0,0,0),(.2645,.0595,.0045),.0035,part=6,ao=.7,tilt=-np.arctan2(.0069,.110)); g_=groups[v]; g_[2][:]+=[.004,.7812,2.1467]

# ---- B pillars, between the doors (the model has none): rounded post, painted outside, trimmed inside
PZ=lambda y: .17+.065*np.clip((y-.92)/.38,0,1); PO=lambda y: np.interp(y,[.28,.60,.92,1.00,1.10,1.20,1.30,1.335],[.775,.78,.77,.73,.69,.645,.585,.562])
def post(sx,y0,y1,a0,a1,nm,n=22,ao=.55):
    yy=lin(y0,y1,n); th=lin(a0,a1,40); c,s=np.cos(th),np.sin(th); e=.28; ex_=np.sign(c)*np.abs(c)**e*.045; ez=np.sign(s)*np.abs(s)**e*.050
    v=np.stack([sx*(PO(yy)[:,None]-.045+ex_[None]),np.repeat(yy[:,None],40,1),PZ(yy)[:,None]+ez[None]],2); nn=np.stack([np.repeat(sx*(np.sign(c)*np.abs(c)**(2-e)/.045)[None],n,0),0*v[...,1],np.repeat((np.sign(s)*np.abs(s)**(2-e)/.050)[None],n,0)],2); nn/=np.linalg.norm(nn,axis=2,keepdims=True)+1e-12
    I,J=np.meshgrid(np.arange(n-1),np.arange(39),indexing='ij'); q=(I*40+J).ravel(); add(nm,0,v.reshape(-1,3),nn.reshape(-1,3),np.concatenate([np.stack([q,q+40,q+41],1),np.stack([q,q+41,q+1],1)]),ao)
for sx in(-1,1): h_=np.pi/2; post(sx,.285,.92,-h_,h_,'carpaint'); post(sx,.92,1.33,-h_,h_,'black'); post(sx,.285,1.33,h_,3*h_,'trim')
# end caps of the dashboard, seen with the front doors open (the model is hollow there)
cp=np.array([(-.892,.60),(-.888,.80),(-.868,.895),(-.815,.930),(-.762,.945),(-.700,.985),(-.672,.985),(-.648,.955),(-.632,.90),(-.625,.80),(-.625,.72),(-.70,.66),(-.80,.62)])
k_,_=splprep(np.r_[cp,cp[:1]].T,s=0,per=1,k=1); ring_=np.array(splev(lin(0,1,120),k_)).T; c0=np.array([-.74,.82])
for sx in(-1,1): sheet(lambda r,a:(sx*(.697-.020*np.clip((r-.8)/.2,0,1)**2),c0[1]+(ring_[a.astype(int),1]-c0[1])*r,c0[0]+(ring_[a.astype(int),0]-c0[0])*r),'interior',np.r_[lin(.02,.8,6),lin(.84,1,6)],np.arange(120),ao=.45,toward=(sx*3,.85,-.7))
# inner panel of the doors, behind the door cards: the back of the outer skin and of the handles stays hidden
for part,sx in((1,-1),(2,1),(3,-1),(4,1)):
    if part<3: q=np.concatenate([[(-.80,.905)],FRp[FRp[:,1]<.90],[(.166,.335),(.160,.60),(.166,.80),(.178,.905)]]); c0=np.array([-.36,.63])
    else: q=np.concatenate([[(.196,.955),(.176,.80),(.170,.60),(.180,.345)],REp[(REp[:,1]<.95)&(REp[:,0]>.21)],[(1.165,.955)]]); c0=np.array([.60,.68])
    q=c0+(q-c0)*(1-.008/np.hypot(*(q-c0).T))[:,None]; q=np.r_[q,q[:1]]; d_=np.r_[0,np.cumsum(np.hypot(*np.diff(q,axis=0).T))]; u_=lin(0,d_[-1],160); q=np.stack([np.interp(u_,d_,q[:,k_]) for k_ in(0,1)],1)
    sheet(lambda r,a:(0*r+sx*.744,c0[1]+(q[a.astype(int),1]-c0[1])*r,c0[0]+(q[a.astype(int),0]-c0[0])*r),'interior',np.r_[.02,lin(.2,1,8)],np.arange(160),part,.5,toward=(0,.7,c0[0]))
for sx,part in((-1,1),(1,2)):      # rear edge of the front doors, from the skin to the inner panel
    t=P[F[(PART==part)&(mid==0)]].reshape(-1,3); t=t[(np.abs(t[:,0])>.785)&(t[:,1]<.93)&(t[:,2]>0)]; ye_=lin(.337,.905,24); ze_=np.array([t[np.abs(t[:,1]-y)<.03,2].max() for y in ye_]); ze_=np.polynomial.Polynomial.fit(ye_,ze_,3)(ye_)-.007
    k_=t[t[:,2]>.10]; xe_=np.array([np.abs(k_[np.abs(k_[:,1]-y)<.03,0]).max() for y in ye_]); xe_=np.minimum(np.convolve(np.pad(xe_,2,'edge'),np.ones(5)/5,'valid'),xe_)-.006
    sheet(lambda i,s:(sx*(xe_[i.astype(int)]+(.742-xe_[i.astype(int)])*s),ye_[i.astype(int)],ze_[i.astype(int)]+0*s),'carpaint',np.arange(24),lin(0,1,5),part,.45,toward=(0,.6,3))

# base of the rear bench (the cushion floated above the floor)
sheet(lambda x,v:(x*.652,.482-.200*v,.408+.030*v),'leather',lin(-1,1,30),lin(0,1,8),ao=np.tile(lin(.55,.35,8),30),toward=(0,.4,-1))
# lower edge and hinge edge of the rear door cards, back to the inner panel
for part,sx in((3,-1),(4,1)):
    lo_=lambda z: np.interp(z,[.16,.5,.62,.68,.72],[.445,.452,.470,.520,.600])
    sheet(lambda z,v:(sx*(np.minimum(sxf(lo_(z),z),.744)*(1-v)+.744*v),lo_(z)+.001,z),'interior',lin(.185,.72,40),lin(0,1,3),part,.5,toward=(sx*.7,-1,.4))
# top rear corner of the side lining: from the seal down to the top of the side lining
for sx in(-1,1):
    fw=wall(sx); zw_=float(np.ravel(fw(np.ones(1),np.full(1,1.0))[2])[0])
    def foot(t,s):
        q_=inner(1.004+.10*t); ax_,ay_,az_=sx*q_[...,0],q_[...,1],q_[...,2]-.002; v_=(zw_-.20*t-1.225)/(zw_-1.225); bx_,by_,bz_=fw(v_,np.full(t.shape,1.004)); b_=.012*np.sin(np.pi*s)*t
        return ax_*(1-s)+bx_*s+sx*b_,ay_*(1-s)+by_*s,az_*(1-s)+bz_*s
    sheet(foot,'interior',lin(0,1,24),lin(0,1,12),ao=.6,toward=(0,1.2,2.2))
# underside of the front doors, between the skin and the inner panel
for part,sx in((1,-1),(2,1)): sheet(lambda z,v:(sx*(.744+.066*v),.338+0*z,z),'carpaint',lin(-.80,.155,30),lin(0,1,4),part,.35,toward=(sx*.8,-3,-.3))
