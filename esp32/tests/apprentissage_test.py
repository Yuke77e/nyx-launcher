"""Apprentissage des commandes, de bout en bout : vrai kombi.py, fausse voiture qui obeit aux consignes. Environ 1 min."""

import importlib.util,os,pty,tty,sys,json,threading,time,socket,tempfile,re,struct,ssl,subprocess
d=tempfile.mkdtemp(); os.environ.update(KOMBI_DIR=d,KOMBI_PORT='3999',KOMBI_LIVI='6999')
m,s=pty.openpty(); tty.setraw(m); os.environ['KOMBI_TTY']=os.ttyname(s)
sys.dont_write_bytecode=True
sp=importlib.util.spec_from_file_location('kombi',os.path.join(os.path.dirname(os.path.abspath(__file__)),'..','kombi.py')); K=importlib.util.module_from_spec(sp); sp.loader.exec_module(K)
K.PHASE,K.REACT=1.3,.6
# une voiture au repos, inventee : contact mis, levier sur P, tout eteint
base={i:bytearray.fromhex(x) for i,x in {0x000:'0400',0x002:'0000030C54FFFF00',0x003:'80780000000000',0x004:'00000000000000',0x006:'0000000400000000',
    0x00A:'000000000000',0x00C:'1100',0x00E:'00',0x014:'0054000000000000',0x016:'8F',0x017:'5F0000',0x030:'00000000000000',0x070:'00',0x130:'000000'}.items()}
base[0x003][1]=(base[0x003][1]&0xF0)|8
sent=[]; lock=threading.Lock()
def out(t):
    with lock: os.write(m,(t+'\r\n').encode())
def fr(i): out('F:%d %03X %d %s'%(time.time()*1000%1e8,i,len(base[i]),' '.join('%02X'%x for x in base[i])))
def rx():
    b=b''
    while 1:
        b+=os.read(m,999)
        *l,b=b.split(b'\n')
        for x in l:
            sent.append(x.decode()); 
            if x==b'd': [fr(i) for i in base]
            if x==b'R1': out('I:radio en marche'); out('R:on=1,boite=1')
def hb():
    n=0
    while 1:
        out('S:can=1,n=5,err=0'); n+=1
        base[0x014][1]^=1; fr(0x014); time.sleep(1)
threading.Thread(target=rx,daemon=True).start(); threading.Thread(target=hb,daemon=True).start()
threading.Thread(target=K.main,daemon=True).start(); time.sleep(1.5)
c=socket.create_connection(('127.0.0.1',3999)); r=c.makefile()
def setb(i,by,mask,v): 
    base[i][by]=base[i][by]|mask if v else base[i][by]&~mask; fr(i)
def wheel(n): 
    v=int.from_bytes(base[6],'big'); L=len(base[6])*8
    v&=~(0x1FFF<<(L-40)); v|=((1<<11 if n<0 else 0)|abs(n))<<(L-40); base[6][:]=v.to_bytes(L//8,'big'); fr(6)
blink=[None]
def bl():
    x=0
    while 1:
        time.sleep(.37); x^=1
        if blink[0]: setb(*blink[0],x)
threading.Thread(target=bl,daemon=True).start()
def learn(k,act):
    c.sendall(b'learn start '+k.encode()+b'\n')
    for l in r:
        if not l.startswith('J:'): continue
        j=json.loads(l[2:])
        if j['t']=='step': threading.Timer(.35,act,(j,)).start()
        if j['t'] in('res','err'): time.sleep(.5); return j
def bit(i,b,mk,bk=False,decoy=None):
    def a(j):
        if bk:
            blink[0]=(i,b,mk) if j['on'] else None
            if not j['on']: time.sleep(.05); setb(i,b,mk,0)
        else: setb(i,b,mk,j['on'])
        if decoy: setb(*decoy,j['on'])
    return a
print('lb std',learn('lb',bit(0x00A,1,0x20)))
print('tl std',learn('tl',bit(0x00E,0,0x40,True)))
print('hr moved',learn('hr',bit(0x030,3,0x04)))
print('ff nothing',learn('ff',lambda j:None))
def gear(j):
    if j['i']==1:return
    n={'P':8,'R':7,'N':6,'D':5}[j['m'][-1]]; base[3][1]=base[3][1]&0xF0|n; fr(3)
print('rev',learn('rev',gear))
def st(j): wheel({'Volant droit':4,'Un quart de tour à gauche':185,'Un quart de tour à droite':-174}.get(j['m'],4))
print('st',learn('st',st))
print(open(d+'/kombi-map.json').read())
wheel(100); setb(0x030,3,4,1); time.sleep(2)
c.setblocking(False)
import select
c.settimeout(.5); buf=b''
try:
    t9=time.time()
    while time.time()-t9<2: buf+=c.recv(60000)
except Exception: pass
print('\n'.join(buf.decode().split('\n')[-14:]))
print("sent",sent,flush=True); os._exit(0)
