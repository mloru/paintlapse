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
def pick(C,chroma,low,need):
    """Guadagno di consenso tra le foto in cui il punto e' piu' chiaro con lo stesso colore; 0 dove non ce ne sono abbastanza."""
    lum=C.mean(-1); c=np.abs(C-lum[...,None]).max(-1); ok=(lum>low)&(c<chroma*np.maximum(1,lum/0.35)); n=ok.sum(0)
    q=np.nan_to_num(np.nanpercentile(np.where(ok,lum,np.nan),60,axis=0)); idx=np.argmin(np.where(ok,np.abs(lum-q),np.inf),axis=0)
    g=np.take_along_axis(C,idx[None,...,None],0)[0]; return g*(n>=need)[...,None]
def light_at(a):
    L,t,chroma,low,win,tex=a; T=len(L); zero=np.zeros_like(L[t])
    D=lambda s:med(L[s]-L[t],win)
    if t==T-1: return zero
    later=np.stack([D(s) for s in range(t+1,T)]); F=pick(later,chroma,low,min(2,T-1-t))
    # divieto: se resta uguale anche dopo, e' pittura
    same=(np.abs(later).max(-1)<VETO); paint=same.mean(0)>=.5; paint|=same[0]
    paint=nd.binary_dilation(paint,iterations=2)
    A=pick(np.stack([D(s) for s in range(max(0,t-3),t)]),chroma,low,1) if t else zero   # appena prima: disegno piu' simile
    f=F.mean(-1); p=A.mean(-1)
    sure=(f>0)&(p>0)&(np.abs(F-A).max(-1)<TOL); sure=nd.binary_opening(sure,iterations=2)
    if EXT and sure.sum()>60:
        w=nd.gaussian_filter(sure.astype(float),REACH); near=np.stack([nd.gaussian_filter(np.where(sure,A[...,c],0),REACH) for c in range(3)],-1)/(w[...,None]+1e-6)
        has=w>0.03
        dA=np.abs(A-near).max(-1); dF=np.abs(F-near).max(-1)
        useA=has&~paint&(p>0)&(dA<TOL*1.5)&((f==0)|(dA<dF))
        g=np.where(useA[...,None],A,F)
    else: g=F
    q=g.mean(-1); g=g*np.clip((q-low)/low,0,1)[...,None]
    return nd.gaussian_filter(med(g,5),(.7,.7,0))
TOL=.10; REACH=14; EXT=True; VETO=.08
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
    for EXT,TOL,VETO in ((False,.1,.08),(True,.07,.06),(True,.07,.10),(True,.10,.08),(True,.10,.12)):
        r,_=uniform(R,.16,.05); v,_=uniform(V,.16,.05); n=f'est {EXT} tol {TOL} veto {VETO}'; mis(n,r,v); dett(n,v)
        if (EXT,TOL,VETO)==(True,.10,.12): sheet([R,r],S+'/luce_vere.jpg',[0,10,12,13,15,17]); sheet([V,v,W],S+'/luce_sim.jpg',[2,5,6,7,8,9]); np.savez(S+'/luce.npz',R=R,r=r,V=V,v=v,W=W)
