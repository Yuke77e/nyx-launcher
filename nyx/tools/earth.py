import json,zipfile,io,numpy as np
from PIL import Image; from scipy import ndimage as nd
Image.MAX_IMAGE_PIXELS=None
z=zipfile.ZipFile('basemap_data-2.0.0-py3-none-any.whl'); P='mpl_toolkits/basemap_data/'
L0,L1,B0,B1=-44.,60.,22.,80.
K=15; W,H=int((L1-L0)*K),int((B1-B0)*K)
im=Image.open(io.BytesIO(z.read(P+'bmng.jpg'))).convert('RGB'); print(im.size)
def crop(im,w,h):
    q=im.size[0]/360; return im.resize((w,h),Image.LANCZOS,box=((L0+180)*q,(90-B1)*q,(L1+180)*q,(90-B0)*q))
rgb=np.asarray(crop(im,W,H)).astype('f'); sr=Image.open(io.BytesIO(z.read(P+'etopo1.jpg'))).convert('RGB'); print(sr.size); Image.fromarray(rgb.astype('u1')).save('col.png'); crop(sr,W,H).save('topo.png')
c=json.loads(zipfile.ZipFile('geonamescache-3.0.2-py3-none-any.whl').read('geonamescache/data/cities1000.json')); c=list(c.values()); print(len(c),c[0])
S=2; li=np.zeros((H*S,W*S),'f'); 
for q in c:
    x=(q['longitude']-L0)*K*S; y=(B1-q['latitude'])*K*S; p=q['population']
    if 0<=x<W*S-1 and 0<=y<H*S-1 and p>900: li[int(y),int(x)]+=p**.80
big=nd.gaussian_filter(li,.85)+nd.gaussian_filter(li,2.4)*1.1+nd.gaussian_filter(li,7)*.45
v=big; v=1-np.exp(-v/ (np.percentile(v[v>1e-3],97.5)))
v=v.reshape(H,S,W,S).mean((1,3)); li=(np.clip(v,0,1)*255).astype('u1'); Image.fromarray(li).save('lights.png'); print(W,H)
np.savez_compressed('map.npz',rgb=rgb.astype('u1'),li=li)
import struct,zlib
a=np.dstack([rgb,li]).round().astype('u1'); o=struct.pack('>HH',W,H)+a.tobytes(); open(os.path.dirname(os.path.dirname(os.path.abspath(__file__)))+'/assets/shaders/earth.map','wb').write(o); print(len(o),len(zlib.compress(o)))
