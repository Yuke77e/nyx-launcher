"""The model's doors, tailgate and bonnet trims are separate pieces: each connected piece goes whole to its moving part, only a few are cut."""
import numpy as np
from scipy.sparse import coo_matrix
from scipy.sparse.csgraph import connected_components
BODY,BONNET,BPILLAR,CPILLAR=0,7,8,9        # 7: body with the bonnet shut line; 8 and 9: window pillar covers, cut in their groove
def owners(P,F,M,mats):
    _,W=np.unique(np.round(P*20000).astype(np.int64),axis=0,return_inverse=True); W=W.ravel(); own=np.zeros(len(F),int); n=W.max()+1
    for m in('carpaint','black','windowglass','chrome','clearglass','orangeglass','redglass','mirror'):
        k=np.where(M==mats.index(m))[0]; q=W[F[k]]; e=np.concatenate([q[:,:2],q[:,1:]]); l=connected_components(coo_matrix((np.ones(len(e)),(e[:,0],e[:,1])),(n,n)),False)[1][q[:,0]]
        for c in np.unique(l):
            t=k[l==c]; v=P[F[t]].reshape(-1,3); lo,hi=v.min(0),v.max(0); a,b=(lo[0],hi[0]) if lo[0]+hi[0]>0 else (-hi[0],-lo[0]); L=lo[0]+hi[0]<0; y0,y1,z0,z1=lo[1],hi[1],lo[2],hi[2]; wide=lo[0]<-.05<.05<hi[0]
            fr,re=(1,3) if L else (2,4); o=BODY
            if m=='carpaint':
                if len(t)>50000: o=BONNET
                elif wide: o=6 if z0>1.5 else 5 if z1<-1.1 else BODY
                elif z1<-1.1 and y0>.9: o=5
                elif a>.75 and z1<-.5 and y0>.8 or z1<.26 and -.95<z0<-.8: o=fr
                elif z0>.15 and z1<1.21 and y0<.5 or z0>.2 and z1<.97 or z0>.7 and z1<.83: o=re
                elif z0>.05 and z1<.30: o=BPILLAR
                elif z0>.9 and z1<1.29: o=CPILLAR
            elif m=='black':
                if z0>.05 and z1<.30 and y1>1.3: o=BPILLAR
                elif z0>.9 and z1<1.29 and y1>1.3: o=CPILLAR
                elif z0>.7 and z1<.83 and y1>1.3: o=re
                elif a>.75 and z0>-.73 and z1<.2 and y0>.85 or a>.55 and z0>-.62 and z1<.26 and y1>1.3: o=fr
                elif a>.62 and z0>.15 and z1<1.24 and .85<y0 and y1<1.1: o=re
                elif z1<-2.03 and y0>.53 and b<.36: o=5
                elif z1<-1.14 and y0>.90: o=5
                elif z0>1.6 and b<.2: o=6
            elif m=='windowglass':
                if z0>1.6 and wide: o=6
                elif a>.55 and z0>-.6 and z1<.2: o=fr
                elif a>.55 and z0>.2 and z1<1.14: o=re
            elif m=='chrome':
                if z1<-2.04 and y0>.53 and b<.36: o=5
                elif z0>1.6 and b<.2: o=6
                elif a>.75 and z1<.2 and z0>-.9 and y0>.5: o=fr
                elif a>.75 and z0>.15 and(z1<.88 or y0>.7 and z1<1.04)and y0>.5: o=re
            elif m=='redglass': o=6 if wide else BODY
            elif m in('clearglass','orangeglass','mirror') and a>.75 and z0>-.75 and z1<-.55 and y0>.85: o=fr
            own[t]=o
    return own
