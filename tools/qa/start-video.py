# flash.py <имя>: когда экран целиком светлый, и что в журнале окон рядом
import subprocess,sys,re
N=sys.argv[1]; W,H=480,270
raw=subprocess.run(['ffmpeg','-v','error','-i',f'qa-out/{N}.webm','-vf',f'fps=30,scale={W}:{H}','-f','rawvideo','-pix_fmt','rgb24','-'],capture_output=True).stdout
n=len(raw)//(W*H*3); st=[]; prev=None
def px(i,x,y): o=i*W*H*3+(y*W+x)*3; return raw[o:o+3]
for i in range(n):
    p=[px(i,*q) for q in ((15,75),(15,200),(75,75),(175,30),(300,125),(450,200))]; s=[sum(c) for c in p]
    k='ЧЁРНЫЙ' if max(s)<30 else 'СВЕТЛЫЙ '+p[2].hex() if min(s)>550 else 'иное'
    if k!=prev: st.append([i/30,k]); prev=k
print(N,n,'кадров:',' → '.join(f'{t:.2f} {k}' for t,k in st))
