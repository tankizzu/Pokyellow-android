import json,re,sys
P='/home/user/Pokyellow-android/battito/app/src/main/java/it/battito/game/Levels.kt'
def parse(kt):
    A=kt.index('        listOf(\n')+18; B=kt.index('        )\n    )')
    return A,B,kt[A:B].split('\n')
def current():
    A,B,lines=parse(open(P).read()); rows=['']*8; i=0
    while i<len(lines):
        s=lines[i].strip()
        if s.startswith('listOf("'):
            r=re.findall(r'"([^"]*)"',s)[0]; rows=[x+('.'*len(r) if k<7 else r) for k,x in enumerate(rows)]; i+=1
        elif s=='listOf(':
            c=[];i+=1
            while not lines[i].strip().startswith(')'): c.append(re.findall(r'"([^"]*)"',lines[i])[0]); i+=1
            w=max(map(len,c)); c=['']*(8-len(c))+c; rows=[x+c[k].ljust(w,'.') for k,x in enumerate(rows)]; i+=1
        else: i+=1
    return rows
def diff(new):
    old=current(); cols=sorted({x for y in range(8) for x in range(768) if old[y][x]!=new[y][x]})
    for x in cols: print(x,''.join(old[y][x] for y in range(8)),'->',''.join(new[y][x] for y in range(8)))
    print(len(cols),'colonne cambiate')
def apply(new):
    kt=open(P).read(); A,B,lines=parse(kt); out=[];x=0;i=0
    def emit(w):
        rows=[r[x:x+w] for r in new]
        if all(set(r)=={'.'} for r in rows[:7]): return ['            listOf("%s"),'%rows[7]]
        return ['            listOf(']+['                "%s",'%r for r in rows]+['            ),']
    while i<len(lines):
        s=lines[i].strip()
        if s.startswith('//') or s=='': out.append(lines[i]); i+=1
        elif s.startswith('listOf("'):
            w=len(re.findall(r'"([^"]*)"',s)[0]); out+=emit(w); x+=w; i+=1
        elif s=='listOf(':
            j=i+1;w=0
            while not lines[j].strip().startswith(')'): w=max(w,len(re.findall(r'"([^"]*)"',lines[j])[0])); j+=1
            out+=emit(w); x+=w; i=j+1
        else: raise Exception(s)
    assert x==768; open(P,'w').write(kt[:A]+'\n'.join(out)+kt[B:])
if __name__=='__main__':
    d=json.load(open(sys.argv[2])); new=d['righe']
    assert len(new)==8 and all(len(r)==768 for r in new)
    print(d.get('nome'),d.get('salvataIl'))
    diff(new) if sys.argv[1]=='diff' else apply(new)
