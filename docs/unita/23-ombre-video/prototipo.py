import sys,glob,time,numpy as np
from PIL import Image
from scipy import ndimage as nd
S='CARTELLA_DI_LAVORO'
def load(d,k=4):
    fs=sorted(glob.glob(f'{S}/fot/{d}/*.jpg')); return np.stack([np.asarray(Image.open(f).resize((1354//k,1080//k),Image.BOX)).astype(np.float32) for f in fs])
OFF=4.
def med(a,n):  # mediana spaziale per canale
    return np.stack([nd.median_filter(a[...,c],n) for c in range(a.shape[-1])],-1)
from concurrent.futures import ProcessPoolExecutor
import warnings; warnings.simplefilter('ignore')
PCT=85; STEPS=10; TOL=.10; VETO=.08; HYST=True
def pick(C,chroma,low,need):
    """La foto piu' pulita tra quelle in cui il punto e' piu' chiaro con lo stesso colore (percentile alto, non il massimo: un riflesso isolato non vince)."""
    lum=C.mean(-1); c=np.abs(C-lum[...,None]).max(-1); ok=(lum>low)&(c<chroma*np.maximum(1,lum/0.35)); n=ok.sum(0)
    q=np.nan_to_num(np.nanpercentile(np.where(ok,lum,np.nan),PCT,axis=0)); idx=np.argmin(np.where(ok,np.abs(lum-q),np.inf),axis=0)
    g=np.take_along_axis(C,idx[None,...,None],0)[0]; return g*(n>=need)[...,None]
def light_at(a):
    L,t,chroma,low,win,tex=a; T=len(L); zero=np.zeros_like(L[t])
    if t==T-1: return zero
    D=lambda s:med(L[s]-L[t],win)
    later=np.stack([D(s) for s in range(t+1,T)]); lo=.02 if HYST else low
    F=pick(later,chroma,lo,min(2,T-1-t)); A=pick(np.stack([D(s) for s in range(max(0,t-3),t)]),chroma,lo,1) if t else zero
    same=np.abs(later).max(-1)<VETO; paint=(same.mean(0)>=.5)|same[0]
    f=F.mean(-1); p=A.mean(-1)
    sure=(f>low)&(p>low)&(np.abs(F-A).max(-1)<TOL); sure=nd.binary_opening(sure,iterations=2)
    g=F.copy()
    if sure.sum()>60:
        # la misura certa cresce a piccoli passi: ogni volta si confronta solo con i vicini, cosi' segue anche le ombre sfumate
        known=sure.copy(); g=np.where(sure[...,None],np.maximum(F,A),F)
        for _ in range(STEPS):
            w=nd.gaussian_filter(known.astype(float),3); near=np.stack([nd.gaussian_filter(np.where(known,g[...,c],0),3) for c in range(3)],-1)/(w[...,None]+1e-6)
            can=(w>.02)&~known; dA=np.abs(A-near).max(-1); dF=np.abs(F-near).max(-1)
            useA=can&(p>0)&(dA<TOL)&~(paint&(p>2*low))&((f==0)|((dA<=dF)&(p>f))); useF=can&~useA&(f>0)&(dF<TOL)
            if not (useA|useF).any(): break
            g=np.where(useA[...,None],A,g); known|=useA|useF
    q=g.mean(-1)
    # si corregge solo dove c'e' un'ombra vera: scura quanto basta ed estesa. Dentro e sul bordo per intero, altrove niente
    core=nd.binary_opening((g.max(-1)>STRONG)&(np.exp(L[t]).mean(-1)-OFF>DARK),iterations=2)
    whole=core; core=nd.binary_opening(core,iterations=NECK); lab,n=nd.label(core)
    if n:
        size=nd.sum(core,lab,range(1,n+1)); core=np.isin(lab,1+np.flatnonzero(size>AREA*core.size)); core=nd.binary_dilation(core,iterations=NECK,mask=whole)
    ramp=np.clip(nd.gaussian_filter(nd.binary_dilation(core,iterations=7).astype(float),1.5),0,1)
    g=med(g*ramp[...,None],3)
    # sui contorni forti i due scatti non combaciano al pixel: li' la luce si prende dai vicini
    # e nelle zone molto scure il rapporto non dice niente (riflessi della lampada, rumore)
    y=L[t].mean(-1); e=nd.maximum_filter(np.hypot(nd.sobel(y,0),nd.sobel(y,1))/8,3); lin=np.exp(y)-OFF
    conf=(1/(1+(e/.10)**2)+1e-3)*np.clip((lin-DARK)/40,.01,1); SG=2.2; soft=nd.gaussian_filter(conf,SG)
    s=np.stack([nd.gaussian_filter(g[...,c]*conf,SG) for c in range(3)],-1)/(soft+.01)[...,None]
    k=np.maximum(np.clip(e/.15,0,1),1-np.clip((lin-DARK)/40,0,1))[...,None]
    return s*k+nd.gaussian_filter(g,(.6,.6,0))*(1-k)
DARK=35; STRONG=.15; AREA=.02; NECK=4; STEPS=20
def uniform(I,chroma=0.10,low=0.04,win=5,tex=0.6):
    L=np.log(I+OFF)
    with ProcessPoolExecutor(10) as p: G=np.stack(list(p.map(light_at,[(L,t,chroma,low,win,tex) for t in range(len(I))])))
    return np.clip(np.exp(L+G)-OFF,0,255),G
def blur(a): return nd.uniform_filter(a,(0,5,5,0))
def sheet(rows,path,idx,w=330):
    h=int(w*1080/1354); o=Image.new('RGB',(w*len(idx),(h+4)*len(rows)))
    for r,R in enumerate(rows):
        for c,i in enumerate(idx): o.paste(Image.fromarray(R[i].astype('uint8')).resize((w-4,h)),(c*w,r*(h+4)))
    o.save(path,quality=90)
def truth():
    sys.argv=['x','testdata/2026-12-22-notte/20261222-000053-472.jpg',S+'/sim']
    g={'__name__':'gen'}; exec(open(S+'/genera.py').read().split('def one_shot')[0],g); out=[]
    for i in range(10):
        a=nd.gaussian_filter((g['step']<=i).astype(float),0.8)[...,None]; c=np.clip(g['canvas']*a+g['blank']*(1-a),0,255).astype('uint8')
        out.append(np.asarray(Image.fromarray(c).resize((338,270),Image.BOX)).astype(np.float32))
    return np.stack(out)
if __name__=='__main__':
    R=load('1435'); V=load('1436'); W=truth()
    import itertools
    m=(slice(None),slice(10,-10),slice(10,-10))
    def mis(n,r,v):
        sd=blur(r).std(0).mean(-1)[m[1:]]; e=np.abs(blur(v)-blur(W)).mean(-1)[m]
        print('%-22s vere: media %.2f p95 %.2f | simulate: media %.2f p95 %.2f'%(n,sd.mean(),np.percentile(sd,95),e.mean(),np.percentile(e,95)),np.round(e.mean((1,2)),1))
    mis('oggi',R,V)
    # pittura cancellata: punti resi piu' chiari del vero di oltre 25 livelli; ombra rimasta: piu' scuri di 25
    def dett(n,v):
        d=(blur(v)-blur(W)).mean(-1)[m]; b=(blur(V)-blur(W)).mean(-1)[m]
        print('   %-20s troppo chiari %.2f%% (oggi %.2f%%)  troppo scuri %.2f%% (oggi %.2f%%)'%(n,(d>25).mean()*100,(b>25).mean()*100,(d<-25).mean()*100,(b<-25).mean()*100),'per foto chiari',np.round((d>25).mean((1,2))*100,2))
    # zona d'ombra vera del simulato: dove oggi mancano piu' di 12 livelli; resti = quanta ne rimane scura di piu' di 6/12
    b=(blur(V)-blur(W)).mean(-1)[m]
    def resti(v):
        d=(blur(v)-blur(W)).mean(-1)[m]; o=[]
        for t in (2,5,7): z=b[t]<-12; o.append('foto %d: >6 %.1f%% >12 %.1f%%'%(t+1,(d[t][z]<-6).mean()*100,(d[t][z]<-12).mean()*100))
        return '   resti d\'ombra '+' | '.join(o)+' | troppo chiari >12: %.2f%% (oggi %.2f%%)'%((d>12).mean()*100,(b>12).mean()*100)
    old=np.load(S+'/luce.npz'); mis('prototipo di prima',old['r'],old['v']); print(resti(old['v']))
    def chiazze(r):  # differenze a macchie aggiunte in alto a destra, dove ombre non ce ne sono
        g=(np.log(r+4)-np.log(R+4)).mean(-1)[:14,14:80,240:324]; return '   chiazze %.4f'%np.abs(g-np.stack([nd.gaussian_filter(x,10) for x in g])).mean()
    print(chiazze(old['r']))
    clean=np.median(blur(R[14:]),0); br=blur(R); z0=(clean-br[0]).mean(-1)>12; z0=nd.binary_opening(z0,iterations=2); z0[:, :10]=False; z0[-10:]=False; z0[:10]=False
    lab,_n=nd.label(z0); z0=lab==1+np.argmax(nd.sum(z0,lab,range(1,_n+1)))
    zc=nd.binary_dilation(z0,iterations=3)
    def vere(r):
        d=np.abs(blur(r)-clean).max(-1)[:,zc]; return '   foto vere, scarto nella zona del pennello: ombra scura %.1f | colorata %.1f'%(d[:13].mean(),d[13].mean())
    print('oggi',vere(R)); print('prima',vere(old['r']))
    for STRONG,DARK in ((.15,35),):
        r,_=uniform(R,.16,.05); v,_=uniform(V,.16,.05); mis(f'forte {STRONG} scuro {DARK}',r,v); print(resti(v),chiazze(r)); print(vere(r))
        if True: best=(r,v)
    r,v=best
    sheet([R,r],S+'/lvn4.jpg',[0,10,12,13,15,17]); sheet([V,v,W],S+'/lsn4.jpg',[2,5,6,7,8,9]); np.savez(S+'/luce_n4.npz',R=R,r=r,V=V,v=v,W=W)
