"""Secondo passo: dentro e attorno a ogni ombra gia' trovata, la luce si rimisura solo da foto che LI' non hanno ombra."""
import numpy as np,glob,scipy.ndimage as nd
from PIL import Image,ImageDraw,ImageFont
from multiprocessing import Pool
S='CARTELLA_DI_LAVORO'; Z=np.load(S+'/luce_n4.npz'); OFF=4
W,H=677,540
def load(d): return np.stack([np.asarray(Image.open(p).resize((W,H),Image.BOX)).astype(np.float32) for p in sorted(glob.glob(f'{S}/fot/{d}/*.jpg'))])
def up(a,o=Image.BILINEAR): return np.stack([np.asarray(Image.fromarray(a[...,c].astype(np.float32)).resize((W,H),o)) for c in range(a.shape[-1])],-1)
gs=lambda a,s: np.stack([nd.gaussian_filter(a[...,c],s) for c in range(3)],-1)
med=lambda a,k: np.stack([nd.median_filter(a[...,c],k) for c in range(3)],-1)
def prep(a,b):
    g=np.log(np.clip(Z[b],0,255)+OFF)-np.log(Z[a]+OFF); G=np.stack([up(x) for x in g]); M=np.stack([nd.binary_opening(x.max(-1)>.08,iterations=2) for x in G]); return G,M
def one(a):
    t,L,G,M=a; T=len(L); m=M[t]
    if m.mean()<.01: return np.zeros_like(L[t])
    near=[nd.binary_dilation(x,iterations=14) if x.any() else x for x in M]; zone=nd.binary_dilation(m,iterations=30)
    # forza e colore dell'ombra, presi dal suo interno e portati fino al bordo
    ins=nd.binary_erosion(m,iterations=8)&(G[t].max(-1)>.08); w=nd.gaussian_filter(ins.astype(float),25)+1e-6
    K=np.stack([nd.gaussian_filter(np.where(ins,G[t][...,c],0),25) for c in range(3)],-1)/w[...,None]; k2=(K**2).sum(-1)+1e-6
    y=L[t].mean(-1); e=nd.maximum_filter(np.hypot(nd.sobel(y,0),nd.sobel(y,1))/8,3)
    def side(order):
        vals=[];oks=[];free=np.zeros((H,W),bool)
        for s in order:
            D=med(L[s]-L[t],5); al=(D*K).sum(-1)/k2; res=np.abs(D-al[...,None]*K).max(-1); fr=~near[s]; free|=fr
            oks.append(fr&(al>-.35)&(al<1.25)&(res<.07)); vals.append(D)
        if not vals: return np.zeros_like(L[t]),np.zeros((H,W)),free
        V=np.stack(vals); O=np.stack(oks); return np.nan_to_num(np.nanmedian(np.where(O[...,None],V,np.nan),0)),O.sum(0),free
    F,nf,ff=side(range(t+1,T)); A,na,fa=side(range(max(0,t-4),t))
    flat=1/(1+(e/.08)**2); both=(nf>0)&(na>0); agree=both&(np.abs(F-A).max(-1)<.07)
    D=np.where(agree[...,None],(F+A)/2,0); known=agree.copy()
    # dove manca del tutto un lato (ombra in ogni foto prima, o ultima foto) basta l'altro, se piu' foto concordano
    solo=(~fa&(nf>=3)); D=np.where((solo&~known)[...,None],F,D); known|=solo
    known=nd.binary_opening(known,iterations=1)
    for step in range(30):
        w=nd.gaussian_filter(known*flat,4); nr=gs(D*(known*flat)[...,None],4)/(w[...,None]+1e-6); can=(w>.03)&~known
        dF=np.where(nf>0,np.abs(F-nr).max(-1),9); dA=np.where(na>0,np.abs(A-nr).max(-1),9); ok=can&(np.minimum(dF,dA)<.08)
        if ok.sum()<20: break
        D=np.where(ok[...,None],np.where((dA<dF)[...,None],A,F),D); known|=ok
    conf=known*flat
    f2=gs(D*conf[...,None],1.2)/(nd.gaussian_filter(conf,1.2)+1e-4)[...,None]; k=np.clip(nd.gaussian_filter(conf,1.2)/.15,0,1)[...,None]
    c5=nd.gaussian_filter(conf,5); wide=gs(D*conf[...,None],5)/(c5+1e-4)[...,None]; g=f2*k+wide*(1-k); c5=np.clip(c5/.03,0,1)[...,None]; g=g*c5+G[t]*(1-c5)
    d=nd.distance_transform_edt(~m); fade=np.clip((30-d)/18,0,1)
    return g*(fade*fade*(3-2*fade))[...,None]
def run(X,G,M):
    L=np.log(X+OFF)
    with Pool(8) as p: g=np.stack(p.map(one,[(t,L,G,M) for t in range(len(L))],chunksize=1))
    return g
import warnings; warnings.filterwarnings('ignore')
if __name__=='__main__':
    f=ImageFont.load_default(18); out={}
    for d,a,b,ts in (('1435','R','r',(5,12,13)),('1436','V','v',(2,5,7))):
        X=load(d); G,M=prep(a,b); g=run(X,G,M); out[a]=g; ap=lambda x,g:np.clip((x+OFF)*np.exp(g)-OFF,0,255)
        rows=[]
        for t in ts:
            truth=np.median(X[14:],0) if a=='R' else up(Z['W'][t].astype(np.float32),Image.BICUBIC); band=nd.binary_dilation(M[t],iterations=12)&~nd.binary_erosion(M[t],iterations=12); yy=truth.mean(-1); gr=nd.maximum_filter(np.hypot(nd.sobel(yy,0),nd.sobel(yy,1))/8,7); band&=gr<4; ims=[]
            for nome,gg in (('oggi',0*g[t]),('prima',G[t]),('bordi',g[t])):
                y=ap(X[t],gg); E=nd.gaussian_filter((y-truth).mean(-1),1.5); hp=E-nd.gaussian_filter(E,14)
                print(d,t+1,nome,'contorno %.2f'%np.sqrt((hp[band]**2).mean()),'zona %.2f'%np.abs(E[nd.binary_dilation(M[t],iterations=12)]).mean(),'fuori-chiari %.2f%%'%((E[M[t]]>12).mean()*100))
                ims.append(np.concatenate([y,np.repeat(np.clip(128+6*E,0,255)[...,None],3,-1)],0) if nome!='oggi' else np.concatenate([y,truth],0))
            rows.append(np.concatenate(ims,1))
        Image.fromarray(np.clip(np.concatenate(rows,0),0,255).astype('uint8')).resize((1500,int(1500*len(ts)*2*H/(3*W)))).save(f'{S}/bordi2_{d}.jpg',quality=92)
    np.savez(S+'/bordi2.npz',**out)
