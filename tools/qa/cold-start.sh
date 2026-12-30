#!/usr/bin/env bash
# Холодные старты: tools/qa/cold-start.sh <число> [касание]
# Каждый раз: остановка процесса, запуск «Домой», 25 с ожидания, касание меню, ещё 10 с, счёт ANR.
# Печатает по строке на запуск: время до первого кадра (Displayed), процессорное время, ANR.
set -uo pipefail
N=${1:-10}; S=${ADB_SERIAL:-emulator-5554}; P=dev.better.launcher; A="adb -s $S"
anr() { $A shell "logcat -b events -d | grep -c 'am_anr.*$P'" | tr -d '\r'; }
total=0
for i in $(seq "$N"); do
  before=$(anr)
  $A shell "am force-stop $P; sleep 3; logcat -b main -b system -c; am start -W -n $P/.MainActivity | grep -E 'TotalTime' ; sleep 20; input tap 78 924; sleep 12" > /tmp/cold.$$ 2>&1
  cpu=$($A shell "p=\$(pidof $P); [ -n \"\$p\" ] && awk '{print (\$14+\$15)/100}' /proc/\$p/stat" | tr -d '\r')
  after=$(anr); bad=$((after - before)); total=$((total + bad))
  echo "$i  $(tr -d '\r\n' < /tmp/cold.$$)  cpu=${cpu:-нет процесса}  anr=$bad"
done
rm -f /tmp/cold.$$
echo "запусков $N, ANR $total"
