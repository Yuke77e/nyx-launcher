"""Une voiture inventee derriere le vrai kombi.py, sur le port 3160 : pour essayer Nyx et ses pages sans voiture ni ESP32.
Elle roule un peu, et obeit aux consignes de l'apprentissage. python3 fausse_voiture.py [port]   (Ctrl+C pour arreter)"""

import importlib.util,os,pty,tty,sys,json,threading,time,socket,tempfile,re,struct,ssl,subprocess
d=tempfile.mkdtemp(); os.environ.update(KOMBI_DIR=d,KOMBI_PORT=sys.argv[1] if len(sys.argv)>1 else '3160',KOMBI_LIVI='6999')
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
c=socket.create_connection(('127.0.0.1',int(os.environ['KOMBI_PORT']))); r=c.makefile()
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
def bit(i,b,mk,bk=False,decoy=None):
    def a(j):
        if bk:
            blink[0]=(i,b,mk) if j['on'] else None
            if not j['on']: time.sleep(.05); setb(i,b,mk,0)
        else: setb(i,b,mk,j['on'])
        if decoy: setb(*decoy,j['on'])
    return a
ACT={'lb':bit(0x00A,1,0x20),'pk':bit(0x00A,1,0x10),'hb':bit(0x00A,0,0x04),'ff':bit(0x00A,0,0x02),'rf':bit(0x00A,1,0x80),'br':bit(0x003,0,0x01),'tl':bit(0x00E,0,0x40,True),
     'tr':bit(0x00E,0,0x80,True),'mv':bit(0x070,0,0x02,True),'ri':bit(0x004,6,0x80),'rw':bit(0x006,1,0x02),'hr':bit(0x030,3,0x04)}
def drive():
    t=0
    while 1:
        t+=.2; v=int(35+30*__import__('math').sin(t/8)); base[0x00C][1]=v; r=int(900+v*28); base[2][2:4]=r.to_bytes(2,'big'); fr(0x00C); fr(2); time.sleep(.2)
if '-roule' in sys.argv: threading.Thread(target=drive,daemon=True).start()
print('pret',flush=True)
while 1:
    try: l=r.readline()
    except KeyboardInterrupt: os._exit(0)
    if not l.startswith('J:'): continue
    j=json.loads(l[2:])
    if j['t']=='step' and j['k'] in ACT: threading.Timer(.35,ACT[j['k']],(j,)).start()
