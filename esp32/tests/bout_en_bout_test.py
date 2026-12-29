# bout en bout : vraie kombi.py, fausse voiture, un faux Nyx qui mesure debit et retard
import os,pty,tty,sys,subprocess,threading,time,tempfile,socket
port=sys.argv[1] if len(sys.argv)>1 else '3980'; d=tempfile.mkdtemp(); m,s=pty.openpty(); tty.setraw(m); tty.setraw(s)
env=dict(os.environ,KOMBI_DIR=d,KOMBI_PORT=port,KOMBI_LIVI=str(int(port)+3000),KOMBI_TTY=os.ttyname(s),PYTHONDONTWRITEBYTECODE='1',KOMBI_REC=d)
k=subprocess.Popen([sys.executable,os.path.join(os.path.dirname(os.path.abspath(__file__)),'..','kombi.py'),'-f'],env=env,stdout=open(d+'/e','w'),stderr=subprocess.STDOUT)
V=[0]; key=[0x0F]; sent={}; seen=[]
def hb():
    n=0
    while 1:
        n+=1
        if n%5==0: os.write(m,b'S:can=1,x\r\nR:on=1,mode=2,passe=0\r\nF:1 0D4 7 00 00 12 D6 87 01 F4\r\nF:1 090 3 64 50 14\r\n')
        r=780+n%7; os.write(m,b'F:12 000 1 %02X\r\nF:12 00C 2 11 %02X\r\nF:12 003 2 80 75\r\nF:1 016 1 8F\r\nF:12 002 8 00 00 %02X %02X 6F FF FF 00\r\n'%(key[0],V[0],r>>8,r&255)); sent.setdefault(V[0],time.time()); time.sleep(.1)
threading.Thread(target=hb,daemon=True).start(); time.sleep(1); c=socket.create_connection(('127.0.0.1',int(port)))
def rd():
    for l in c.makefile(): seen.append((time.time(),l.strip()))
threading.Thread(target=rd,daemon=True).start(); time.sleep(3)
q=[x for t,x in seen if x[:2]=='M:']; print('a l arret : %d lignes M en 3 s, ex %s'%(len(q),q[-1])); print({x for _,x in seen if x[:2]=='F:'})
for v in range(1,40): V[0]=v; time.sleep(.1)
time.sleep(.5); lag=[next((t for t,x in seen if x.startswith('M:v=%d,'%v)),0)-sent[v] for v in range(1,40) if v in sent]
print('retard vitesse max %.2f s, manquees %d'%(max(l for l in lag if l>=0),sum(l<0 for l in lag)))
key[0]=3; time.sleep(.5); n=len(seen); time.sleep(1.5); print('contact coupe, lignes M :',sum(x[:2]=='M:' for _,x in seen[n:])); print('vivant',k.poll() is None); k.kill()
