#!/usr/bin/env bash
# Когда экран заполнен целиком. Кадры берутся на стороне компьютера, из самого эмулятора, два раза в секунду: образ они не нагружают.
#   QA_APKS=<папка с a.apk, b.apk> tools/qa/full-screen.sh <раундов> "a b b a" [метка]
# Условия: эмулятор, большой слот с приложением на белом фоне, в малом играет музыка с обложкой, данные машины приходят.
# Снимки изнутри образа, screencap, удлиняли запуск с 28 до 40 с, поэтому здесь не годятся.
HERE=$(cd "$(dirname "$0")" && pwd); APKS=${QA_APKS:?папка со сборками}; OUT=${QA_OUT:-/tmp/qa-frames}; P=dev.better.launcher; R=${3:-full}; adb shell 'logcat -b events -c; settings put global hide_error_dialogs 1'; last=
for i in $(seq $1); do k=0; for v in $2; do k=$((k+1)); D=$OUT/$R-$i-$k-$v; rm -rf $D; mkdir -p $D
 [ "$v" = "$last" ] || adb install -r $APKS/$v.apk 2>&1 | grep -v -E 'Success|Performing'; last=$v; adb shell "am force-stop $P"
 for w in $(seq 60); do sleep 6; l=$(adb shell 'cut -c1-4 /proc/loadavg' | tr -d '\r'); python3 -c "import sys; sys.exit(0 if float('$l')<2.5 else 1)" && break; done
 adb shell "logcat -b main -c; am force-stop $P"; t0=$(date +%s.%N); (adb shell "am start -n $P/.MainActivity" >/dev/null 2>&1 &)
 for n in $(seq -w 0 99); do mkdir $D/$n; echo "$(date +%s.%N) $t0" > $D/$n/t; adb emu screenrecord screenshot $D/$n/ >/dev/null 2>&1; python3 - "$t0" "$n" <<'PY'
import sys,time
d=float(sys.argv[1])+0.5*(int(sys.argv[2])+1)-time.time()
if d>0: time.sleep(d)
PY
 done
 anr=$(adb shell "logcat -b events -d | grep -cE 'am_anr.*,$P,'" | tr -d '\r'); mark=$(adb shell "logcat -d -v epoch -b main | grep BetterStart | sed 's/^ *//'" | tr '\n' ';')
 python3 $HERE/full-screen.py "$i" "$v" "$l" "$D" "$anr" "$t0" "$mark"
done; done; date +%T
