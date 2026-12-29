# the wheel arch flare starts right at the rear door's edge, with a 25 degree step of the normals: the paint changed tone
# abruptly along the shut line. The step is spread over both panels (normals only, the shape stays the model's).
def soften(P,N,F,mid,PART,wd=.13,wb=.045):
    N=N.copy(); ys=np.arange(.34,.90,.01)
    for sx,dp in((-1,3),(1,4)):
        dv,bv=[np.unique(F[(mid==0)&(PART==p)]) for p in(dp,0)]
        out=lambda i,a: i[(P[i,0]*sx>.77)&(N[i,0]*sx>a)&(P[i,1]>.33)&(P[i,1]<.92)&(P[i,2]>.55)&(P[i,2]<1.25)]
        d_,b_=out(dv,.80),out(bv,.55); zs,D=[],[]
        for y in ys:
            q=d_[abs(P[d_,1]-y)<.012]
            if len(q)<3: zs.append(np.nan); D.append([np.nan]*3); continue
            z=P[q,2].max(); zs.append(z); r=b_[(abs(P[b_,1]-y)<.02)&(P[b_,2]>z)&(P[b_,2]<z+.03)]; e=q[P[q,2]>z-.03]
            D.append(N[r].mean(0)-N[e].mean(0) if len(r)>2 else [np.nan]*3)
        zs,D=np.array(zs),np.array(D); ok=~np.isnan(zs); zs=np.interp(ys,ys[ok],zs[ok]); ok=~np.isnan(D[:,0]); k=np.exp(-.5*(np.arange(-9,10)/4.)**2); k/=k.sum()
        D=np.stack([np.convolve(np.pad(np.interp(ys,ys[ok],D[ok,j]),9,'edge'),k,'valid') for j in range(3)],1); print('seam',dp,[(round(y,2),round(z,3),d.round(2).tolist()) for y,z,d in zip(ys[::8],zs[::8],D[::8])])
        for idx,sg,w in((d_,.5,wd),(b_,-.5,wb)):
            t=np.clip(abs(P[idx,2]-np.interp(P[idx,1],ys,zs))/w,0,1); a=(1-t*t*(3-2*t))*np.clip((.90-P[idx,1])/.12,0,1)
            if sg<0: a*=P[idx,2]>np.interp(P[idx,1],ys,zs)-.01
            N[idx]+=sg*a[:,None]*np.stack([np.interp(P[idx,1],ys,D[:,j]) for j in range(3)],1); N[idx]/=np.linalg.norm(N[idx],axis=1,keepdims=True)
    return N
N=soften(P,N,F,mid,PART)
