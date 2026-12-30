#!/usr/bin/env bash
# Запуск эмулятора на заданный срок: загрузка, установка APK, ожидание проверок, остановка.
# Завершается сам: по файлу STOP или когда выйдет срок.
#
#   ANDROID_HOME=... ANDROID_AVD_HOME=... tools/qa/run-emulator.sh <avd> <порт> <минуты> <apk>
#   WIPE=1 перед командой    начать с чистых данных: после многих прогонов образ перезапускается по кругу
#   touch /tmp/qa-stop-<порт>     закончить раньше
#
# Печатает «boot», «ready», «finished» с временем в секундах.
set -uo pipefail
AVD=$1 PORT=$2 MINUTES=$3 APK=$4
S=emulator-$PORT STOP=/tmp/qa-stop-$PORT T0=$(date +%s) END=$(( $(date +%s) + MINUTES * 60 ))
A="$ANDROID_HOME/platform-tools/adb -s $S"
passed() { echo $(( $(date +%s) - T0 )); }
expired() { [ "$(date +%s)" -gt "$END" ]; }
finish() { $A emu kill >/dev/null 2>&1; wait; echo "finished $(passed)s"; }

rm -f "$STOP"
trap finish EXIT
ANDROID_I_WANT_MY_TCG=yes "$ANDROID_HOME/emulator/emulator" -avd "$AVD" -port "$PORT" \
  ${WIPE:+-wipe-data} -no-window -no-audio -no-boot-anim -no-snapshot -gpu swiftshader_indirect -accel off -no-metrics \
  > "/tmp/qa-emulator-$PORT.log" 2>&1 &

until [ "$(timeout 20 $A shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = 1 ]; do
  expired && { echo "не загрузился"; exit 1; }
  sleep 5
done
echo "boot $(passed)s"
# Запускайте один эмулятор за раз: под нагрузкой система образа убивает com.android.networkstack.process
# за ANR и сама перезапускается с «Lost network stack».
# Телефонию образа не отключать: отключённый com.android.phone система всё равно запускает,
# и он падает каждые 40 с. Прошлые прогоны могли оставить его отключённым.
$A shell 'su 0 pm enable com.android.phone' >/dev/null 2>&1
# На API 32 она зависает на событиях SIM и перезапускается по кругу: события прекращает остановка rild.
[ "$($A shell getprop ro.build.version.sdk | tr -d '\r')" -ge 32 ] &&
  $A shell 'su 0 kill -STOP $(pidof libgoldfish-rild)' >/dev/null 2>&1
# hide_error_dialogs 1 убивает зависшее приложение без вопроса. При загрузке так гибнет SystemUI,
# стартует заново и зависает опять, поэтому настройка включается только на спокойной системе.
$A shell 'settings put global hide_error_dialogs 0' >/dev/null 2>&1
quiet() { # система загружена и спокойна: загрузка ниже 5, 8 минут самое большее
  for _ in $(seq 96); do
    { [ -f "$STOP" ] || expired; } && exit
    $A shell '[ "$(getprop sys.boot_completed)" = 1 ] && service check package | grep -q ": found" &&
      [ "$(cut -d. -f1 /proc/loadavg)" -lt 5 ]' && return
    sleep 5
  done
}
quiet
$A shell '
  settings put global window_animation_scale 0; settings put global transition_animation_scale 0
  svc power stayon true' >/dev/null 2>&1
$A push "$APK" /data/local/tmp/better.apk >/dev/null
for _ in 1 2 3; do
  quiet
  $A shell pm install -r /data/local/tmp/better.apk | tee /dev/stderr | grep -q Success && break
done
# Без компиляции помощник слотов стартует десятки секунд.
$A shell cmd package compile -m speed -f dev.better.launcher
$A shell settings put global hide_error_dialogs 1
echo "ready $(passed)s"
until [ -f "$STOP" ] || expired; do sleep 5; done
