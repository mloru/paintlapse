import sys,numpy as np
from concurrent.futures import ProcessPoolExecutor
from PIL import Image,ImageDraw,ImageFilter,ImageFont
from scipy import ndimage as nd
from scipy.cluster.vq import kmeans2
src,out=sys.argv[1:3]
W,H=1500,2000; CW,CH=1400,1100
Q=[(100,318),(1364,378),(1390,1371),(70,1382)]; R=[(0,0),(CW,0),(CW,CH),(0,CH)]
def hom(a,b): # a->b
    M=[];v=[]
    for (x,y),(X,Y) in zip(a,b):
        M+=[[x,y,1,0,0,0,-X*x,-X*y],[0,0,0,x,y,1,-Y*x,-Y*y]];v+=[X,Y]
    return tuple(np.linalg.solve(np.array(M,float),np.array(v,float)))
photo=Image.open(src).convert('RGB')
canvas=np.asarray(photo.transform((CW,CH),Image.PERSPECTIVE,hom(R,Q),Image.BICUBIC)).astype(float)
# luce di partenza appianata: rapporto con la zona più chiara (tela/acqua) intorno
yy,xx=np.mgrid[0:1:CH*1j,0:1:CW*1j]
fall=1/(1-0.42*np.clip(xx-0.45,0,1)**1.3)
canvas=np.clip(canvas*fall[...,None]*[1.06,1.0,0.94],0,255)
smooth=np.stack([nd.median_filter(canvas[...,c],7) for c in range(3)],-1)
np.random.seed(7)
px=smooth[::6,::6].reshape(-1,3); cen,_=kmeans2(px,9,seed=7,minit='++')
lab=np.argmin(((smooth[:,:,None,:]-cen)**2).sum(-1),-1)
lab=nd.median_filter(lab,15)
order=np.argsort(cen.sum(1))  # dai colori scuri ai chiari
rank=np.empty(9,int); rank[order]=np.arange(9); step=rank[lab]+1
g=smooth.mean(-1); e=np.hypot(nd.sobel(g,0),nd.sobel(g,1)); line=np.clip((nd.gaussian_filter(e,0.8)-45)/90,0,1)
edge=(nd.maximum_filter(lab,3)!=nd.minimum_filter(lab,3)).astype(float)
# Come un kit vero: contorni fitti (molti più colori di quanti ne servano per le sessioni) e un numero in ogni zona.
fine,_=kmeans2(px,24,seed=3,minit='++')
fl=nd.median_filter(np.argmin(((smooth[:,:,None,:]-fine)**2).sum(-1),-1),9)
edge=np.maximum(edge,(nd.maximum_filter(fl,2)!=nd.minimum_filter(fl,2)).astype(float))
num=Image.new('L',(CW,CH),0); dr=ImageDraw.Draw(num); font=ImageFont.truetype('/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf',13)
for y in range(18,CH-18,44):
    for x in range(18,CW-18,44):
        X0=x+np.random.randint(-14,15); Y0=y+np.random.randint(-14,15); dr.text((X0,Y0),str(fl[min(Y0,CH-1),min(X0,CW-1)]+1),fill=255,font=font,anchor='mm')
line=np.clip(nd.gaussian_filter(np.maximum(line,edge),0.6)+np.asarray(num)/255.*1.1,0,1)*0.75
grain=nd.gaussian_filter(np.random.normal(0,1,(CH,CW)),1.0)*5
blank=np.array([238,236,230])*(1-line[...,None])+np.array([95,110,135])*line[...,None]+grain[...,None]
Y,X=np.mgrid[0:1:H*1j,0:1:W*1j]
def shadow(poly,blur,dark):
    m=Image.new('L',(W,H),0); ImageDraw.Draw(m).polygon([(x*W,y*H) for x,y in poly],fill=255)
    return 1-dark*np.asarray(m.filter(ImageFilter.GaussianBlur(blur))).astype(float)/255
one=np.ones((H,W))
lights=[('luce buona',(1,1,1),one),
 ('lampada gialla',(1.0,.84,.60),1.02-.25*X),
 ('ombra netta a sinistra',(1,.97,.92),shadow([(.22,.1),(.36,.1),(.44,.8),(.30,.8)],5,.35)),
 ('mattina azzurra',(.80,.93,1.08),one),
 ('luce solo da destra',(1,.95,.88),.45+.65*X),
 ('ombra della mano',(1,1,.97),shadow([(.45,.8),(.52,.52),(.62,.47),(.74,.50),(.85,.8)],22,.45)),
 ('sera, lampada bassa',(1.0,.80,.55),.95-.5*Y),
 ('ombra diagonale',(.97,1,1.02),shadow([(.5,.1),(1.1,.1),(1.1,.55)],8,.42)),
 ('quasi buio',(.60,.60,.66),1-.2*X),
 ('finito, luce buona',(1.02,1,.97),one)]
base=np.asarray(photo).astype(float)
def one_shot(i):
    rng=np.random.default_rng(i); name,tint,f=lights[i]
    a=nd.gaussian_filter((step<=i).astype(float),0.8)[...,None]
    c=Image.fromarray(np.clip(canvas*a+blank*(1-a),0,255).astype('uint8'))
    k=hom(Q,R); w=c.transform((W,H),Image.PERSPECTIVE,k,Image.BICUBIC)
    m=Image.new('L',(W,H),0); ImageDraw.Draw(m).polygon(Q,fill=255)
    m=np.asarray(m.filter(ImageFilter.GaussianBlur(1)))[...,None]/255.
    im=(np.asarray(w)*m+base*(1-m))*np.array(tint)*f[...,None]
    im=Image.fromarray(np.clip(im+rng.normal(0,2.5,im.shape),0,255).astype('uint8'))
    if i:
        j=rng.uniform(-28,28,(4,2)); F=[(0,0),(W,0),(W,H),(0,H)]
        im=im.transform((W,H),Image.PERSPECTIVE,hom(F,[(x+dx,y+dy) for (x,y),(dx,dy) in zip(F,j)]),Image.BICUBIC)
    im.save(f'{out}/{i}.jpg',quality=90); return name
if __name__=='__main__':
    with ProcessPoolExecutor(5) as p: print(list(p.map(one_shot,range(10))))
    o=Image.new('RGB',(5*330,2*440))
    for i in range(10): o.paste(Image.open(f'{out}/{i}.jpg').resize((325,433)),(i%5*330,i//5*440))
    o.save(out+'/foglio.jpg')
