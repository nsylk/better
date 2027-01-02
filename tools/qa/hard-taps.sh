# hard-taps.sh <стартов> <имя>: холодный старт, 31 касание «Настроек», полный журнал каждого старта в $QA_OUT.
# Во время стартов не запускать dumpsys: он держит диспетчер ввода и может сам вызвать зависание.
# Разбор: touch-wait.py, touch-timeline.py.
F="python3 $(dirname "$0")/finger.py"; P=dev.better.launcher; D=${QA_OUT:-qa-out}; mkdir -p $D; U=$(adb shell "dumpsys package $P | grep -m1 userId" | grep -oE '[0-9]+' | head -1); adb shell "su 0 setprop log.looper.$U.main.slow 50; settings put global hide_error_dialogs 1; settings put secure anr_show_background 0; logcat -G 16M"
TAPS=""; for n in $(seq 31); do TAPS="$TAPS 52,616 wait:0.9"; done
for i in $(seq $1); do adb shell "am force-stop $P"; for w in $(seq 90); do sleep 6; l=$(adb shell 'cut -c1-4 /proc/loadavg' | tr -d '\r'); python3 -c "import sys; sys.exit(0 if float('$l')<2.5 else 1)" 2>/dev/null && break; done
N=$D/$2-$i; adb shell "logcat -b all -c; am force-stop $P"; (adb shell "am start -n $P/.MainActivity" >/dev/null 2>&1 &); sleep 5; date +%s.%N > $N.taps; $F $TAPS > $N.finger 2>&1; date +%s.%N >> $N.taps
sleep 60; adb shell "logcat -b main -b system -b events -d -v epoch" > $N.log; adb shell "su 0 cat /proc/\$(pidof $P)/schedstat" > $N.sched
echo "$2-$i нагрузка $l: зависаний $(grep -acE 'am_anr.*,dev.better.launcher,' $N.log), строк $(wc -l < $N.log), $(date +%T)"; done
