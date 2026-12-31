"""Page NAV : notification a la place du nom de la rue, musique sans guidage, manoeuvre proche."""
import os, sys, tempfile
os.environ['KOMBI_DIR'] = tempfile.mkdtemp(); sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), '..')); sys.dont_write_bytecode = True
import kombi as k
p=k.Phone(lambda o:None); c=k.Car({}); SMS='com.apple.MobileSMS'
def ev(uid,cat,who,text,t,app=SMS):
    h=lambda x:x.encode().hex() or '-'; p.event('+ %X %d 0 %s %s - %s x'.replace(' x','')%(uid,cat,h(app),h(who),h(text)),t)
def speed(v): c.f[0x00C]=bytes([0,v,0,0])
p.command('tel regle nav 1'); speed(50); r=lambda t,n=False:p.road(c,t,n)
assert r(0) is None
ev(1,4,'Zoé Martin','SECRET',10); assert r(10)=='Message Zoe Martin',r(10); assert r(15.9); assert r(16.1) is None and r(17) is None
ev(2,4,'Paul','x',20); assert r(20,True) is None; assert r(40)=='Message Paul'; assert r(42,True) is None; assert r(50)=='Message Paul'; assert r(57) is None and r(58) is None
ev(3,4,'Luc','x',100); assert r(100,True) is None and r(161) is None           # trop vieux
ev(4,4,'Eva','x',200); r(200); p.line('N:- 4 4',201); assert r(201) is None     # lu sur l'iPhone
ev(5,1,'','',300); assert r(300)=='Appel Inconnu'; assert r(340)=='Appel Inconnu'; assert r(341,True) is None and r(342); ev(5,12,'Zoé','',345); assert r(345)=='En appel Zoe'; assert r(352) is None; p.call=None
p.command('tel regle roule non'); ev(6,4,'Bob','x',400); assert r(400) is None; ev(7,2,'Bob','',410); assert r(410)=='Appel manque Bob'; p.command('tel regle roule nom')
p.command('tel regle nav 0'); ev(8,4,'Bob','x',500); assert r(500) is None and k.Phone(lambda o:None).set['nav']==0; p.command('tel regle nav 1'); assert r(501)=='Message Bob'
g={'Navigation.Guidance.IsActive':'true','Navigation.Guidance.ManeuverDistance':'650','Navigation.Guidance.Maneuver':'2','Navigation.Guidance.ManeuverRoad':'Rue de Paris'}
for a,b in ((k.guide(g),k.guide(g,'Message Zoe Martin')),(k.guide({}),k.guide({},'Message Zoe'))):
    A,B=bytes.fromhex(a[2:]),bytes.fromhex(b[2:]); print(A,B); assert A[1+A[1]:]==B[1+B[1]:]
assert len(bytes.fromhex(k.guide(g,'WhatsApp Business Jean Christophe de la Tour')[2:]))<=70
T=lambda m,v:(speed(v),k.turning(dict(g,**{'Navigation.Guidance.ManeuverDistance':str(m)}),c))[1]
assert T(300,50) and not T(320,50) and T(350,130) and not T(400,130) and not k.turning({},c)
# sans guidage : titre et artiste, page par page, apres une seconde de calme
v = {'Media.Played.Track': 'Un titre assez long pour deux pages', 'Media.Played.Artist': 'Artiste'}; s = k.Song()
assert s.text(v, 0) is None; seen = [s.text(v, t) for t in (1, 5, 9, 13)]; assert all(seen) and len(set(seen)) > 1 and any('Artiste' in x for x in seen), seen
assert k.Song().text({}, 5) is None
print('ok')
