# touch-wait.py <журналы>: сколько окно лаунчера и поток самой системы обрабатывали касания, сколько касание ждало отправки.
# Берёт строки InputDispatcher «spent … ms», система пишет их только от 2 с. Число — верхняя граница: в него входит и задержка диспетчера.
import re,sys,glob
for f in sys.argv[1:]:
    L=[l for l in open(f,errors='replace').read().split('\n') if re.match(r'\s*\d+\.\d+',l)]; T=lambda l:float(re.match(r'\s*(\d+\.\d+)',l)[1])
    p=next((l for l in L if 'am_proc_start' in l and 'better.launcher/dev' in l),None)
    if not p: continue
    t0=T(p); X=[]
    for l in L:
        m=re.search(r'\(server\) spent (\d+)ms.*eventTime=(\d+).*?action=(\w+)',l)
        if m: X.append((T(l)-t0,int(m[1])/1000,int(m[2])/1e9,m[3],'MainActivity (server) spent' in l))
    # Объявления берём из строки диспетчера: am_anr опаздывает на десятки секунд.
    U=[(T(l)-t0,'лаунчер' if 'better.launcher.MainActivity' in l else 'поток системы') for l in L if re.search(r'InputDispatcher: .* is unresponsive:',l) and ('better.launcher.MainActivity' in l or 'Monitor' in l)]
    print(f.split('/')[-1],'| зависания:',' '.join(f'{n}@{t:.0f}' for t,n in U) or 'нет',end=' | ')
    if not X: print('касания дольше 2 с нет ни у кого'); continue
    off=min(t-s-e for t,s,e,_,_ in X); D=[(t-s-e-off,t,s,e+off,a,w) for t,s,e,a,w in X]
    b=max(D); print('строк',len(X),'| самая большая задержка отправки',round(b[0],1),'с, касание',round(b[3],1),'| дольше всего у лаунчера',max([s for _,_,s,_,_,w in D if w] or [0]),'| у потока системы',max([s for _,_,s,_,_,w in D if not w] or [0]))
