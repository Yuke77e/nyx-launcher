"""python3 lod.py in.bin full.bin motion.bin [err_mm] [normal weight] [paint factor] [tyre error factor]
full.bin: same triangles and vertices, only reordered for the GPU. motion.bin: lighter mesh drawn while something moves,
at most err_mm away from the full one (a pixel is 4 to 8 mm on the head unit)."""
import sys,struct,ctypes,numpy as np,meshoptimizer as mo
from meshoptimizer.simplifier import lib
_v=ctypes.c_void_p; _z=ctypes.c_size_t; S_=lib.meshopt_simplifyWithAttributes; S_.restype=_z      # called directly: the Python wrapper passes a bare float
S_.argtypes=[_v,_v,_z,_v,_z,_z,_v,_z,_v,_z,_v,_z,ctypes.c_float,ctypes.c_uint,_v]
b=open(sys.argv[1],'rb').read(); err=float(sys.argv[4])/1000 if len(sys.argv)>4 else .001; wn=float(sys.argv[5]) if len(sys.argv)>5 else .006
head=b[:4]; ver,ng=struct.unpack_from('<ii',b,4); o=12+28*6; hinges=b[12:o]; G=[]
for g in range(ng):
    m,p,nv,ni=struct.unpack_from('<iiii',b,o); o+=16; V=np.frombuffer(b,np.uint8,nv*20,o).reshape(nv,20); o+=nv*20; I=np.frombuffer(b,'<u2',ni,o).astype(np.uint32); o+=(ni+ni%2)*2; G.append((m,p,V,I))
def order(V,I):
    a=np.zeros(len(I),np.uint32); mo.optimize_vertex_cache(a,np.ascontiguousarray(I),len(I),len(V))
    _,first=np.unique(a,return_index=True); used=a[np.sort(first)]; mp=np.zeros(len(V),np.uint32); mp[used]=np.arange(len(used)); return V[used],mp[a]
def write(path,G):
    f=open(path,'wb'); f.write(head+struct.pack('<ii',ver,len(G))+hinges)
    for m,p,V,I in G:
        f.write(struct.pack('<iiii',m,p,len(V),len(I))+V.tobytes()+I.astype('<u2').tobytes()+(b'\0\0' if len(I)%2 else b''))
    f.close(); print(path,len(G),'groups',sum(len(g[2]) for g in G),'vertices',sum(len(g[3]) for g in G)//3,'triangles')
full=[(m,p,*order(V,I)) for m,p,V,I in G]
assert sum(len(g[3]) for g in full)==sum(len(g[3]) for g in G); write(sys.argv[2],full)
keys=[]; [keys.append((m,p)) for m,p,_,_ in G if (m,p) not in keys]; L=[]; st=[]
for k in keys:
    Vs,Is,n=[],[],0
    for m,p,V,I in G:
        if (m,p)==k: Vs.append(V); Is.append(I+n); n+=len(V)
    V=np.concatenate(Vs); I=np.concatenate(Is); vd=np.ascontiguousarray(V).view('V20').ravel(); _,ix,inv=np.unique(vd,return_index=True,return_inverse=True); V=V[ix]; I=inv.ravel()[I].astype(np.uint32)
    P=np.ascontiguousarray(V[:,:12]).view('<f4').reshape(-1,3).copy(); A=(np.ascontiguousarray(V[:,12:]).view('<i2').reshape(-1,4)/32767.).astype(np.float32)
    if k[0]==5 and len(sys.argv)>7:      # tyres, seen from afar: every facet has its own normals, which blocks the simplifier: one smooth normal per point instead
        _,ix,inv=np.unique(np.ascontiguousarray(P).view('V12').ravel(),return_index=True,return_inverse=True); inv=inv.ravel(); T=inv[I.reshape(-1,3)]; T=T[(T[:,0]!=T[:,1])&(T[:,1]!=T[:,2])&(T[:,0]!=T[:,2])]
        Q=P[ix]; fn=np.cross(Q[T[:,1]]-Q[T[:,0]],Q[T[:,2]]-Q[T[:,0]]); N=np.zeros((len(Q),3)); ref=np.zeros((len(Q),3)); np.add.at(ref,inv,A[:,:3]); [np.add.at(N,T[:,j],fn) for j in range(3)]
        N*=np.where((N*ref).sum(1)<0,-1,1)[:,None]; N/=np.linalg.norm(N,axis=1,keepdims=True)+1e-12; W=np.bincount(inv,A[:,3])/np.bincount(inv)
        P=Q.copy(); A=np.column_stack([N,W]).astype(np.float32); V=np.zeros((len(P),20),np.uint8); V[:,:12]=P.view(np.uint8).reshape(-1,12); V[:,12:]=np.round(A*32767).astype('<i2').view(np.uint8).reshape(-1,8); I=T.ravel().astype(np.uint32)
    d=np.zeros(len(I),np.uint32); r=np.zeros(1,np.float32)
    w=wn*(.4 if k[0]==5 else float(sys.argv[6]) if k[0]==0 and len(sys.argv)>6 else 4 if k[0]==0 else 1)      # paint reflects the studio: its normals count most; tyres hardly
    w_=np.array([w,w,w,w*.5],np.float32); n=S_(d.ctypes.data,I.ctypes.data,len(I),P.ctypes.data,len(P),12,A.ctypes.data,16,w_.ctypes.data,4,None,0,err*(float(sys.argv[7]) if k[0]==5 and len(sys.argv)>7 else 1),mo.SIMPLIFY_ERROR_ABSOLUTE,r.ctypes.data)
    J=d[:n].copy(); st.append((k,len(I)//3,n//3))
    if n==0: continue
    V,J=order(V,J)
    while len(J):      # 16-bit indices
        T=J.reshape(-1,3); 
        if len(V)<=65535: L.append((*k,V,J)); break
        cut=np.searchsorted(np.maximum.accumulate(T.max(1)),65535); a,J=J[:cut*3],J[cut*3:]; L.append((*k,*order(V,a))); V,J=order(V,J)
for k,a,c in sorted(st,key=lambda x:-x[2])[:14]: print(k,a,'->',c)
write(sys.argv[3],L)
