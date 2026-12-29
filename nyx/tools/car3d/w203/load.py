import numpy as np, sys
V=[];N=[];F=[];FN=[];M=[];mats={};cm=0
for line in open(sys.argv[1],errors='ignore'):
    if line.startswith('v '): p=line.split(); V.append((float(p[1]),float(p[2]),float(p[3])))
    elif line.startswith('vn'): p=line.split(); N.append((float(p[1]),float(p[2]),float(p[3])))
    elif line.startswith('f '):
        t=[c.split('/') for c in line.split()[1:]]
        a=[int(c[0]) for c in t]; b=[int(c[2]) for c in t]
        a=[i-1 if i>0 else len(V)+i for i in a]; b=[i-1 if i>0 else len(N)+i for i in b]
        for k in range(1,len(a)-1): F.append((a[0],a[k],a[k+1])); FN.append((b[0],b[k],b[k+1])); M.append(cm)
    elif line.startswith('usemtl'): cm=mats.setdefault(line.split()[1],len(mats))
np.savez(sys.argv[2],V=np.array(V),N=np.array(N),F=np.array(F),FN=np.array(FN),M=np.array(M,np.int16),mats=np.array(list(mats)))
print(len(V),len(N),len(F))
