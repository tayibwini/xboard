# SPDX-License-Identifier: GPL-3.0-only
# Creates letter_costs.bin for TypingModel: costs of letters depending on the two previous ones, for Indonesian and English.
# Word frequencies are from the wordfreq package (https://github.com/rspeer/wordfreq, data CC BY-SA 4.0).
import wordfreq as wf,math,re
ok=re.compile(r'^[a-z]+$')
D={}
for lang,w in(('id',.8),('en',.2)):
    d=wf.get_frequency_dict(lang,'best')
    # favor spoken words a bit less extremely, so rare words count too
    s=[(k,v) for k,v in d.items() if ok.match(k)]
    t=sum(v for _,v in s)
    for k,v in s: D[k]=D.get(k,0)+w*v/t
N=27
import collections
tri=[[[0.]*N for _ in range(N)] for _ in range(N)]
for k,v in D.items():
    a=b=0
    for ch in k:
        c=ord(ch)-96; tri[a][b][c]+=v; a,b=b,c
bi=[[sum(tri[a][b][c] for a in range(N)) for c in range(N)] for b in range(N)]
uni=[sum(bi[b][c] for b in range(N)) for c in range(N)]; U=sum(uni[1:])
out=bytearray()
for a in range(N):
    for b in range(N):
        st=sum(tri[a][b][1:]); sb=sum(bi[b][1:])
        for c in range(1,N):
            pb=.9*(bi[b][c]/sb if sb else 0)+.1*uni[c]/U
            lam=st/(st+2e-5)
            p=lam*(tri[a][b][c]/st if st else 0)+(1-lam)*pb
            p=.9*p+.07*pb+.03/26
            out.append(min(255,round(-math.log(p)*32)))
open('app/src/main/assets/letter_costs.bin','wb').write(out); print(len(out),min(out),max(out))
