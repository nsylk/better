#!/usr/bin/env bash
# Серия запусков лаунчера и счёт зависаний.
#   ADB_SERIAL=emulator-5554 tools/qa/cold-start.sh <число>          холодный старт: остановка процесса и запуск
#   ADB_SERIAL=emulator-5554 tools/qa/cold-start.sh <число> <apk>    первый запуск: удаление, чистая установка, запуск
# После запуска 20 с ожидания, касание, ещё 12 с. Касание ловит занятый главный поток за 5 с.
# Запуск службы MediaAccessService система ждёт 20 с и сообщает о нём сама, без касания.
# Строка на запуск: время до первого кадра (если система его назвала), процессорное время, число ANR.
set -uo pipefail
N=${1:?число запусков} APK=${2:-} S=${ADB_SERIAL:-emulator-5554} P=dev.better.launcher
A="adb -s $S" OUT=$(mktemp); trap 'rm -f "$OUT"' EXIT
anr() { $A shell "logcat -b events -d | grep -c 'am_anr.*$P'" | tr -d '\r'; }
[ -n "$APK" ] && $A push "$APK" /data/local/tmp/cold.apk >/dev/null
total=0
for i in $(seq "$N"); do
  if [ -n "$APK" ]; then
    $A shell "pm uninstall $P; pm install /data/local/tmp/cold.apk" >/dev/null
  else
    $A shell "am force-stop $P"
  fi
  sleep 3; before=$(anr)
  $A shell "am start -W -n $P/.MainActivity | grep TotalTime; sleep 20; input tap 78 924; sleep 12" > "$OUT" 2>&1
  cpu=$($A shell "p=\$(pidof $P); [ -n \"\$p\" ] && awk '{print (\$14+\$15)/100}' /proc/\$p/stat" | tr -d '\r')
  bad=$(( $(anr) - before )); total=$((total + bad))
  echo "$i  $(tr -d '\r\n' < "$OUT")  cpu=${cpu:-нет процесса}  anr=$bad"
done
echo "запусков $N, ANR $total"
