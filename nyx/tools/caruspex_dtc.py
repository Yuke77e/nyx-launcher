# Caruspex (MIT) fault codes and help, French texts only -> one compact text file for Nyx
import json,glob,os,sys,re
R=sys.argv[1]; out=sys.argv[2]
tr={}
for s in glob.glob(R+'/translations/source/*.json'):
    n=os.path.basename(s); f=R+'/translations/fr/'+n
    if not os.path.exists(f): continue
    fr=json.load(open(f)); src=json.load(open(s))
    for e in (src if isinstance(src,list) else []):
        if e['id'] in fr:
            j=lambda v: '\n'.join(v) if isinstance(v,list) else v
            de,en,f_=j(e['de']),j(e['en']),j(fr[e['id']])
            tr.setdefault((de,en),f_); tr.setdefault(en,f_)
            if isinstance(e['de'],list) and len(e['de'])==len(fr[e['id']]):
                for a,b_,c_ in zip(e['de'],e['en'],fr[e['id']]): tr.setdefault((a,b_),c_); tr.setdefault(b_,c_)
miss=[]
def t(de,en):
    v=tr.get((de,en)) or tr.get(en)
    if v is None: miss.append(en); return en
    return re.sub(r'\s+',' ',v).strip() if '\n' not in v else v
d=json.load(open(R+'/app/src/api/mock/data/dtc.json')); b=json.load(open(R+'/app/src/api/mock/data/dtc-brands.json'))
ph=[t(*p) for p in d['phrases']]
def compose(what,args,how,lead):
    p=ph[what]
    for i,a in enumerate(args.split('|') if args else []): p=p.replace('%%%d'%(i+1),a)
    if how<0: return p
    h=ph[how]; return h+' : '+p if lead else p+' - '+h
rows={}
for c,de,en,sev,sy,det,thr in d['codes']: rows[c]=[t(de,en),sev,sy,det,'']
for c in d['composed']:
    code,what,args,how,lead,single,sev,sy,det=c; rows[code]=[compose(what,args,how,lead),sev,sy,det,'1' if single else '']
bench=[f for f in b['families'] if f[0]=='MERCEDES'][0]
n=0
for c in bench[4]:
    code,de,en,sev,sy,det,thr,single,what,args,how,lead=(list(c)+[-1,'',-1,False])[:12]
    text=t(de,en) if de else compose(what,args,how,lead)
    if code in bench[5]: text+=' ('+t(*bench[5][code])+')'
    rows[code]=[text,sev,sy,det,'2' if single else '3']; n+=1
with open(out,'w') as f:
    for i,(de,en) in enumerate(d['systemNames']): f.write('S\t%s\n'%t(de,en))
    for x in d['details']:
        # advice, causes, checks, cost ; the lists are translated as a whole or line by line
        def lst(de,en):
            v=tr.get(('\n'.join(de),'\n'.join(en))) or tr.get('\n'.join(en))
            return v.split('\n') if v else [t(a,b) for a,b in zip(de,en)]
        f.write('D\t%s\t%s\t%s\t%d\n'%(t(x[0],x[1]),'|'.join(lst(x[2],x[3])),'|'.join(lst(x[4],x[5])),x[6]))
    for c in sorted(rows):
        r=rows[c]; assert '\t' not in r[0] and '\n' not in r[0],c
        f.write('%s\t%s\t%d\t%d\t%d\t%s\n'%(c,r[0],r[1],r[2],r[3],r[4]))
print(len(rows),'codes',n,'mercedes; missing',len(miss),miss[:8], os.path.getsize(out))
