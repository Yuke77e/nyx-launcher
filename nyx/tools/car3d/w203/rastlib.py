import numpy as np, numba, sys
from numba import njit

@njit(cache=True)
def raster(P, F, W, H, zbuf, fid):
    # P: projected verts (x px, y px, depth larger = closer)
    for t in range(F.shape[0]):
        a=F[t,0]; b=F[t,1]; c=F[t,2]
        x0=P[a,0]; y0=P[a,1]; z0=P[a,2]
        x1=P[b,0]; y1=P[b,1]; z1=P[b,2]
        x2=P[c,0]; y2=P[c,1]; z2=P[c,2]
        minx=max(int(np.floor(min(x0,min(x1,x2)))),0); maxx=min(int(np.ceil(max(x0,max(x1,x2)))),W-1)
        miny=max(int(np.floor(min(y0,min(y1,y2)))),0); maxy=min(int(np.ceil(max(y0,max(y1,y2)))),H-1)
        den=(y1-y2)*(x0-x2)+(x2-x1)*(y0-y2)
        if abs(den)<1e-12: continue
        for y in range(miny,maxy+1):
            py=y+0.5
            for x in range(minx,maxx+1):
                px=x+0.5
                l0=((y1-y2)*(px-x2)+(x2-x1)*(py-y2))/den
                l1=((y2-y0)*(px-x2)+(x0-x2)*(py-y2))/den
                l2=1-l0-l1
                if l0<0 or l1<0 or l2<0: continue
                z=l0*z0+l1*z1+l2*z2
                if z>zbuf[y,x]:
                    zbuf[y,x]=z; fid[y,x]=t

