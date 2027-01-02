# touch-timeline.py <журнал> <с> <по>: главный поток, касания и опоздания кадров по секундам от старта процесса.
# «Не измерено» — время между сообщениями, в него попадает и обработка касаний.
import re,sys
f=sys.argv[1]; L=[l for l in open(f,errors='replace').read().split('\n') if re.match(r'\s*\d+\.\d+',l)]; T=lambda l:float(re.match(r'\s*(\d+\.\d+)',l)[1])
p=next(l for l in L if 'am_proc_start' in l and 'better.launcher/dev' in l); t0=T(p); pid=re.search(r'\[0,(\d+),',p)[1]; A,B=float(sys.argv[2]),float(sys.argv[3])
# uptime -> часы: по строкам spent: время строки ~ dispatch+spent, событие+spent <= строка
up=[(T(l)-t0,int(m[2])/1e9,int(m[1])/1000) for l in L for m in [re.search(r'spent (\d+)ms processing MotionEvent\(deviceId=\d+, eventTime=(\d+)',l)] if m]
off=min(t-s-e for t,e,s in up) if up else None
print('uptime = время от старта −',None if off is None else round(off,2))
ev=[]
for l in L:
    t=T(l)-t0
    if re.search(rf'\s{pid}\s+{pid}\s',l):
        m=re.search(r'Slow dispatch took (\d+)ms main h=(\S+) c=(\S+)',l)
        if m: ev.append((t-int(m[1])/1000,t,'кусок '+m[2].split('.')[-1]+' '+m[3].split('$')[0].split('.')[-1][:34]))
        m=re.search(r'Skipped (\d+)',l)
        if m: ev.append((t,t,f'   кадр опоздал на {int(m[1])/60:.1f} с'))
    m=re.search(r'MainActivity \(server\) spent (\d+)ms.*eventTime=(\d+).*?action=(\w+)',l)
    if m: ev.append((t,t,f'   касание {m[3]} подано в {int(m[2])/1e9+off:.1f}, ждало {int(m[1])/1000:.1f} с'))
ev.sort(key=lambda e:(e[0],e[1])); last=None
for a,b,n in ev:
    if b<A or a>B: continue
    if n.startswith('кусок'):
        if last is not None and a-last>0.25: print(f'      … {last:.1f}–{a:.1f} НЕ ИЗМЕРЕНО {a-last:.1f} с')
        last=max(last or b,b)
    print(f'{a:.1f}–{b:.1f} {n}')
