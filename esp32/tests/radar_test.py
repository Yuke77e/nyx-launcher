"""Lecture des radars selon le levier et la vitesse, et quand le module ne repond pas."""
import os,pty,tty,sys,subprocess,threading,time,tempfile,socket,random
port=sys.argv[1] if len(sys.argv)>1 else '3970'; d=tempfile.mkdtemp(); m,s=pty.openpty(); tty.setraw(m); tty.setraw(s)
env=dict(os.environ,KOMBI_DIR=d,KOMBI_PORT=port,KOMBI_LIVI=str(int(port)+3000),KOMBI_TTY=os.ttyname(s),PYTHONDONTWRITEBYTECODE='1',KOMBI_REC=d,KOMBI_STILL='4')
K=os.path.join(os.path.dirname(os.path.abspath(__file__)),'..','kombi.py')
k=subprocess.Popen([sys.executable,K,'-f'],env=env,stdout=open(d+'/e','w'),stderr=subprocess.STDOUT)
S={'g':8,'v':0,'deaf':0}; got=[]; seen=[]
def hb():
    while 1: os.write(m,b'S:can=1,x\r\nR:on=1,mode=2,navok=5,navnok=1,navmuet=0,passe=0\r\nF:12 00C 2 11 %02X\r\nF:12 003 2 80 %02X\r\n'%(S['v'],0x70|S['g'])); time.sleep(.1)
def rx():
    ses=0
    for l in os.fdopen(os.dup(m),'rb',0):
        l=l.strip().decode(); t=time.time(); got.append((t,l))
        if l=='G:1092' or l=='G:3E02' and t<ses: ses=t+2.5
        if l[:2]=='K:' : time.sleep(.09); os.write(m,('K:'+('- pas de reponse' if S['deaf'] else '7F2180' if t>ses else '6102FFFF%02X518582FF503CFF'%random.randint(80,95))+'\r\n').encode())
c=None
def nyx():
    global c
    time.sleep(1); c=socket.create_connection(('127.0.0.1',int(port)))
    for l in c.makefile():
        if l[:2]=='P:': seen.append((time.time(),l.strip()))
for f in (hb,rx,nyx): threading.Thread(target=f,daemon=True).start()
time.sleep(2.5)
def step(n,t=2,**kw):
    S.update(kw); a=len(got); b=len(seen); t0=time.time(); time.sleep(t); g=[x for x in got[a:] if x[1][:2] in('G:','K:')]; q=seen[b:]
    print('%-34s G/K %3d  P %3d  premier %s dernier %s %s'%(n,len(g),len(q),'%.2f'%(q[0][0]-t0) if q else '-','%.2f'%(g[-1][0]-t0) if g else '-',q[-1][1] if q else ''))
step('P'); step('R',3,g=7); step('R 14 km/h',v=14); step('R 18 km/h',v=18); step('R 14 (pas encore)',v=14); step('R 10',v=10); step('D 10',g=5); step('D 11',v=11); step('D 9 (pas encore)',v=9); step('D 7',v=7); step('D 50',v=50)
step('D arret 1',v=0); step('D arret 2',3); step('D arret, pause',2); step('D repart',v=3); step('N',g=6); step('R trop court',.2,g=7,v=0); step('N',1.5,g=6)
c.sendall(b'radar auto 0\n'); time.sleep(.2); step('R, coupe',g=7); print(open(d+'/kombi-radar').read()); c.sendall(b'radar auto 1\n'); step('R, remis'); step('P',g=8)
step('R sourd',6,g=7,deaf=1); step('D sourd, abandonne',2,g=5); step('P',1,g=8,deaf=0); step('R de nouveau',g=7); step('P',1,g=8)
c.sendall(b'essai radar\n'); step('essai a la main en P',2); c.sendall(b'essai stop\n'); step('stop',1)
step('R',1.5,g=7); c.sendall(b'essai ecoute\n'); step('R, valise a l ecoute',2); c.sendall(b'essai stop\n'); step('R, ecoute finie',3)
print('vivant',k.poll() is None); print(open(d+'/e').read()[-1500:]); k.kill()
