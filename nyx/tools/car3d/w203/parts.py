import numpy as np
def pip(z,y,poly):
    poly=np.asarray(poly); n=len(poly); inside=np.zeros(z.shape,bool)
    j=n-1
    for i in range(n):
        zi,yi=poly[i]; zj,yj=poly[j]
        c=((yi>y)!=(yj>y)) & (z < (zj-zi)*(y-yi)/(yj-yi+1e-12)+zi)
        inside^=c; j=i
    return inside
# (z,y) outlines from the side view
FRONT=[(-0.85, 0.295), (-0.867, 0.4), (-0.881, 0.473), (-0.89, 0.567), (-0.891, 0.667), (-0.887, 0.8), (-0.877, 0.85), (-0.847, 0.9), (-0.807, 0.943), (-0.787, 0.957), (-0.75, 0.96), (-0.683, 1.013), (-0.617, 1.063), (-0.55, 1.11), (-0.483, 1.163), (-0.417, 1.2), (-0.35, 1.23), (-0.283, 1.26), (-0.217, 1.287), (-0.15, 1.31), (-0.083, 1.323), (-0.017, 1.333), (0.05, 1.343), (0.117, 1.351), (0.183, 1.355), (0.247, 1.36), (0.181, 0.935), (0.168, 0.87), (0.16, 0.75), (0.163, 0.55), (0.18, 0.3)]
REAR=[(0.18, 0.3), (0.163, 0.55), (0.16, 0.75), (0.168, 0.87), (0.181, 0.935), (0.247, 1.36), (0.955, 1.347), (1.195, 0.975), (1.177, 0.929), (1.132, 0.856), (1.059, 0.765), (0.986, 0.684), (0.923, 0.629), (0.868, 0.575), (0.832, 0.529), (0.795, 0.438), (0.768, 0.356), (0.757, 0.31)]
TAILGATE=[(-0.52,1.345),(-0.565,1.29),(-0.567,0.98),(-0.561,0.894),(-0.533,0.761),(-0.506,0.65),(-0.472,0.572),(-0.46,0.562),(0.46,0.562),(0.472,0.572),(0.506,0.65),(0.533,0.761),(0.561,0.894),(0.567,0.98),(0.565,1.29),(0.52,1.345)]
def classify(P,mat,mats):
    """part per point: 0 body, 1 FL, 2 FR, 3 RL, 4 RR, 5 bonnet, 6 tailgate. mat carries the owner of the piece (see owners.py): material + 100*owner"""
    x,y,z=P[:,0],P[:,1],P[:,2]; own=mat//100; mat=mat%100; ax=np.abs(x); left=x<0
    part=np.where(own<=6,own,0).astype(np.int8)
    # window pillar covers: cut at the bottom of the groove between the two doors, and between the rear door and the wing
    b=own==8; part[b]=np.where(z<.1895+.164*(y-1.),np.where(left,1,2),np.where(left,3,4))[b]
    b=(own==9)&(z<1.189-.644*(y-1.)); part[b]=np.where(left,3,4)[b]
    # door cards: only the part of the cabin shell near the skin moves with the door
    inr=mat==mats.index('interior'); low=np.interp(z,[.16,.5,.62,.68,.72],[.445,.452,.470,.520,.600])
    card=inr&np.where((z>.10)&(z<.72),(ax>.672)&(y>low),ax>=.70);      # rear doors: straight lower edge, level with the top of the sill trim
    f=pip(z,y,FRONT)&card; r=pip(z,y,REAR)&card
    part[f]=np.where(left,1,2)[f]; part[r]=np.where(left,3,4)[r]
    # bonnet: real shut line = wing seams, inner edge of the headlights, then down to the lower corners of the grille,
    # so the grille and the star lift with it (saloon/estate W203)
    side_=np.interp(z,[-1.89,-1.52,-1.13,-.91],[.7125,.7235,.7275,.7255])
    low=np.interp(ax,[0,.309,.355,.387,.417,.72],[.540,.550,.578,.604,.610,.612])
    part[(own==7)&(z<-0.905)&(ax<side_)&(y>low)]=5
    return part
