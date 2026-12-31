"""Bout en bout : appels et messages de l'iPhone vers le compteur, avec un ESP32 simule (2 minutes environ). Usage : tel_test.py [port]"""
import os,pty,tty,sys,subprocess,threading,time,tempfile,socket,json
port=sys.argv[1] if len(sys.argv)>1 else '3199'; K=os.path.join(os.path.dirname(os.path.abspath(__file__)),'..','kombi.py'); d=tempfile.mkdtemp(); m,s=pty.openpty(); tty.setraw(m); tty.setraw(s)
env=dict(os.environ,KOMBI_DIR=d,KOMBI_PORT=port,KOMBI_LIVI=str(int(port)+3000),KOMBI_TTY=os.ttyname(s),PYTHONDONTWRITEBYTECODE='1',KOMBI_REC=d)
k=subprocess.Popen([sys.executable,K,'-f'],env=env,stdout=open(d+'/e','w'),stderr=subprocess.STDOUT)
S=dict(v=0,lien=3); got=[]; cmds=[]; page=[]; js=[]; bad=0
def hb():
    n=0
    while 1:
        n+=1
        if n%10==0: os.write(m,b'S:can=1,x\r\nR:on=1,mode=2,chocs=%d,telok=%d,telnok=0,telmuet=0,passe=0,txt=SECRET\r\nB:on=1,lien=%d,paires=1,fen=0,bat=83\r\n'%(n,n//10,S['lien']))
        os.write(m,b'F:12 000 1 0F\r\nF:12 002 8 00 00 00 00 6A FF FF 00\r\nF:1 00C 4 00 %02X 00 00\r\nF:1 1A4 8 03 05 53 45 43 52 45 54\r\n'%S['v']); time.sleep(.1)
def out():
    b=b''
    while 1:
        b+=os.read(m,4096); *l,b=b.split(b'\n')
        for x in l:
            x=x.decode()
            if x[:2]=='T:' : got.append(x[2:])
            elif x[:2]=='D:': got.append('('+''.join(p[4:] for p in x[2:].split('|')[::-1])+')')
            elif x[:2]=='Y:':
                y=bytes.fromhex(x[2:]); i=1; o=[]
                while i<len(y): o.append(y[i+2:i+y[i]].decode()); i+=y[i]
                assert len(y)<=54; page.append('/'.join(o).strip('/')); cmds.append(x)
            elif x[:2]=='B:': cmds.append(x)
for f in (hb,out): threading.Thread(target=f,daemon=True).start()
def h(t): return t.encode().hex().upper() or '-'
def notif(uid,cat,app,who,text='',flags=0):
    l='+ %X %d %X %s %s - %s'%(uid,cat,flags,h(app),h(who),h(text)); o=''; r=l
    while len(r)>120: o+='N:<'+r[:120]+'\r\n'; r=r[120:]
    os.write(m,(o+'N:>%d:%s\r\n'%(len(l),r)).encode())
def gone(uid,cat): os.write(m,b'N:- %X %d\r\n'%(uid,cat))
def tel(what,want,wait=1.2):
    global bad
    time.sleep(wait); g=[*page]; page.clear(); ok=want(g); bad+=not ok; print('ok  ' if ok else 'FAUX','TEL',what,'|',g)
def check(what,want,wait):
    global bad
    time.sleep(wait); g=' '.join(got); got.clear(); ok=g==want if isinstance(want,str) else want(g); bad+=not ok; print('ok  ' if ok else 'FAUX',what,'|',g)
time.sleep(1); c=socket.create_connection(('127.0.0.1',int(port)))
threading.Thread(target=lambda:[js.append(json.loads(l[2:])) for l in c.makefile() if l.startswith('J:')],daemon=True).start()
time.sleep(4); got.clear(); tel('repos',lambda g:g[-1]=='iPhone/Batterie 83',0); SMS='com.apple.MobileSMS'
notif(1,1,'com.apple.mobilephone','\u202aZoé Martin\u202c'); check('appel',lambda g:g=='(Appel) Zoé Martin',1.2); tel('appel',lambda g:g==['Zoe Martin/Appel'],0)
gone(1,1); check('fin',lambda g:'Eau' in g,1.5)
notif(2,4,SMS,'Zoé','On arrive dans dix minutes 😀, garde-nous une place'); check('texte a l arret',lambda g:g.startswith('(Zo') and 'On arrive dans dix' in g,1.2); tel('texte page par page',lambda g:len(g)==4 and g[1:]==['On arrive dans dix/Zoe','minutes, garde-/Zoe','nous une place/Zoe'],6.5)
S['v']=40; check('la voiture part : le texte disparait',lambda g:'arrive' not in g and '(Message) Zoé' in g or not g,1); tel('en roulant',lambda g:g and g[-1]=='Zoe/Message',0)
gone(2,4); tel('message lu',lambda g:g==['iPhone/Batterie 83']); time.sleep(.5); got.clear()
notif(3,4,SMS,'Paul','SECRET TEXTE'); check('en roulant : nom seul','(Message) Paul',1.2); check('puis musique',lambda g:'Eau' in g,6); tel('le nom reste',lambda g:g[-1]=='Paul/Message' and not any('SECRET' in x for x in g),0)
notif(4,4,'com.autre.appli','X','SECRET'); check('appli pas choisie','',1.2)
c.sendall(b'tel appli com.autre.appli 1\n'); time.sleep(.4); notif(5,4,'com.autre.appli','X','SECRET'); check('appli choisie','(appli) X',1.2); gone(5,4); time.sleep(1.5); got.clear()
c.sendall(b'tel regle roule non\n'); time.sleep(.4); notif(6,4,SMS,'Paul','SECRET'); check('rien en roulant','',1.2); notif(7,2,'com.apple.mobilephone','Paul'); time.sleep(4); check('appel manque',lambda g:'Appelmanque' in g,3)
time.sleep(5); got.clear(); c.sendall(b'tel regle roule nom\ntel regle roule n;x\ntel appli ../x 1\n')
os.write(m,b'N:<+ 9 4 0 zz\r\nN:>999:41\r\nN:>5:+ 1 1\r\nN:-\r\nN:- zz\r\nN:>\r\n'); notif(8,1,'a.b.c',''); check('lignes abimees, appel masque','(Appel) Inconnu',1.3); gone(8,1); time.sleep(1.5); got.clear()
notif(10,1,'a.b.c','Luc'); time.sleep(1); got.clear(); S['lien']=0; check('lien perdu pendant un appel',lambda g:'Eau' in g,3); S['lien']=3
S['v']=0; c.sendall(b'tel relier\ntel essai\n'); check('essai',lambda g:g.startswith('(Appel) Marie Dupont') and 'Ceci est un essai' in g,11)
tel('essai',lambda g:'Marie Dupont/Appel' in g and any('Ceci' in x for x in g),0); time.sleep(14); c.sendall(b'tel regle page audio\n'); tel('page audio seule',lambda g:g[-1]=='',1); c.sendall(b'tel regle page tel\n'); time.sleep(.5); got.clear(); notif(20,4,SMS,'Paul','ABC'); check('page TEL seule : AUDIO inchangee','',1.2); tel('page TEL seule',lambda g:'ABC/Paul' in g,0); cmds.clear(); c.sendall(b'essai tel\n'); time.sleep(47); print(cmds, [j['m'] for j in js if j['t']=='essai'])
t=[j for j in js if j['t']=='tel']; print(len(t),t[-1]); L=open(d+'/e').read()
leak=[x for x in ('SECRET','Zo','Paul','arrive','essai, je','ABC') if x in L]; files=[f for f in os.listdir(d) if 'SECRET' in open(d+'/'+f,errors='replace').read()]
print('noms ou textes dans le journal :',leak,'| dans les fichiers :',files); print(open(d+'/kombi-tel').read())
alive=k.poll() is None; k.kill(); assert alive and not bad and not leak and not files; print('ok')
