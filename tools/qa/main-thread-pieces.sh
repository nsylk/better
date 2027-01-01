#!/usr/bin/env bash
# Самые длинные непрерывные куски главного потока на холодном старте, по журналу Looper (Slow dispatch). Дольше 5 с — риск зависания при касании.
#   QA_APKS=<папка с a.apk, b.apk> tools/qa/main-thread-pieces.sh <раундов> "a a b b"
# Skipped из Choreographer складывает несколько кусков подряд, о зависании по нему не судят. Старт при нагрузке 2,5 и выше не зачётный.
APKS=${QA_APKS:?папка со сборками}; OUT=${QA_OUT:-/tmp/qa-pieces}; mkdir -p "$OUT"; export OUT; P=dev.better.launcher; U=$(adb shell "dumpsys package $P | grep -m1 userId" | grep -oE '[0-9]+' | head -1); adb shell "su 0 setprop log.looper.$U.main.slow 100; settings put global hide_error_dialogs 1; logcat -b events -c; logcat -G 8M"; last=
for i in $(seq $1); do for v in ${2:-new a7a02eb}; do
 [ "$v" = "$last" ] || adb install -r $APKS/$v.apk 2>&1 | grep -v -E 'Success|Performing'; last=$v; adb shell "am force-stop $P"
 for w in $(seq 45); do sleep 6; l=$(adb shell 'cut -c1-4 /proc/loadavg' | tr -d '\r'); python3 -c "import sys; sys.exit(0 if float('$l')<2.5 else 1)" && break; done
 adb shell "logcat -b main -b system -c; am force-stop $P; date +%s.%N; am start -n $P/.MainActivity >/dev/null 2>&1; sleep 42; p=\$(pidof $P); echo PID \$p; logcat -d -v epoch -b main -b system | grep -E \"BetterStart|Displayed $P| \$p +\$p .*(Slow dispatch|Skipped)|Помощник\"" > $OUT/$i-$v.log 2>/dev/null
 python3 - "$i" "$v" "$l" <<'PY'
import re,sys
L=open(__import__('os').environ['OUT']+f'/{sys.argv[1]}-{sys.argv[2]}.log',encoding='utf-8').read().split('\n'); a=float(L[0]); S=[]; K=[]; lab={}
for l in L[1:]:
    m=re.search(r'(\d+\.\d+)',l)
    if not m: continue
    t=float(m[1])-a; d=re.search(r'Slow dispatch took (\d+)ms main h=(\S+) c=(\S+)',l); k=re.search(r'Skipped (\d+)',l)
    if d: S.append((int(d[1])/1000,t-int(d[1])/1000,d[2].split('.')[-1],re.sub(r'@\w+','',d[3]).split('.')[-1][:46]))
    elif k: K.append(int(k[1]))
    else:
        for n in ('каркас','экран','Displayed'):
            if n in l: lab[n]=round(t)
S.sort(reverse=True); print(('' if float(sys.argv[3])<2.5 else 'НЕЗАЧЁТ ')+f"{sys.argv[1]} {sys.argv[2]} нагр {sys.argv[3]} {lab} Skipped {max(K) if K else 0}: куски "+', '.join(f"{x[0]:.1f}@{x[1]:.0f}" for x in S[:6])+f" | всего {sum(x[0] for x in S):.0f} с в {len(S)}; длинный: {S[0][2]} {S[0][3]}" if S else 'нет кусков',flush=True)
PY
done; done; echo "ANR $(adb shell "logcat -b events -d | grep -cE 'am_anr.*,$P,'")"; date +%T
