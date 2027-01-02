# Разбор кадров full-screen.sh: когда появились заряд, кнопка плеера, название, обложка, приложение в большом слоте
import glob,re,sys
from PIL import Image
i,v,l,D,anr,t0,mark=sys.argv[1:8]; lime=lambda q:q[1]>200 and q[2]<140; S=[]
for d in sorted(glob.glob(D+'/*/')):
    f=glob.glob(d+'*.png'); a,b=map(float,open(d+'t').read().split())
    if not f: continue
    try: im=Image.open(f[0]).convert('RGB')
    except Exception: continue
    ring=sum(lime(im.getpixel((x,y))) for x in range(45,112,2) for y in range(195,272,2))>25
    c=im.getpixel((260,200)); title=sum(sum(im.getpixel((x,y)))>600 for x in range(230,660,2) for y in range(610,636,2))>40
    S.append((a-b,ring,lime(im.getpixel((410,882))),title,c[0]>170 and c[2]<90,sum(im.getpixel((1200,700)))>600))
gone=next((i for i,x in enumerate(S) if not any(x[1:])),0); S=S[gone:]
N=('заряд','плеер','название','обложка','большой'); first=lambda k:next((s[0] for s in S if s[k+1]),None); f=lambda x:'—' if x is None else f'{x:.1f}'
full=next((s[0] for s in S if all(s[1:])),None); nocover=next((s[0] for s in S if s[1] and s[2] and s[3] and s[5]),None); part=sum(1 for s in S if s[2]!=s[3])
print(('' if float(l)<2.5 else 'НЕЗАЧЁТ ')+f"{i} {v} нагр {l}: "+' '.join(f'{n} {f(first(k))}' for k,n in enumerate(N))+f" | без обложки {f(nocover)} | ПОЛНЫЙ {f(full)} | кадров {len(S)}, половина виджета в {part} | ANR {anr} | "+' '.join(f"{m[1]} {float(m[0])-float(t0):.0f}" for m in re.findall(r'(\d+\.\d+)[^;]*: (\S+)',mark)),flush=True)
