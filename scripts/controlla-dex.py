import sys,re
# Uso: controlla-dex.py classes.txt  (chiamato da controlla-dex.sh)
# input: dexdump -l plain lines (Class descriptor / Access flags / Superclass), per class
cls=[];cur={}
for line in open(sys.argv[1]):
    m=re.match(r"\s+Class descriptor\s+:\s+'L(.*);'",line)
    if m: cur={'name':m.group(1)}; cls.append(cur); continue
    m=re.match(r"\s+Access flags\s+:\s+(0x[0-9a-f]+)",line)
    if m and 'flags' not in cur: cur['flags']=int(m.group(1),16); continue
    m=re.match(r"\s+Superclass\s+:\s+'L(.*);'",line)
    if m: cur['sup']=m.group(1)
byname={c['name']:c for c in cls}
pkg=lambda n: n.rsplit('/',1)[0] if '/' in n else ''
bad=0
for c in cls:
    s=byname.get(c.get('sup'))
    if s and not (s['flags']&1) and pkg(s['name'])!=pkg(c['name']):
        bad+=1; print("INACCESSIBILE:",c['name'],"extends",s['name'])
print("classi:",len(cls),"violazioni:",bad)
sys.exit(1 if bad else 0)
