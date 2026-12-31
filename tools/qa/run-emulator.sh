#!/usr/bin/env bash
# Запуск эмулятора на заданный срок: загрузка, установка APK, ожидание проверок, остановка.
# Завершается сам: по файлу STOP или когда выйдет срок.
#
#   ANDROID_HOME=... ANDROID_AVD_HOME=... tools/qa/run-emulator.sh <avd> <порт> <минуты> <apk>
#   WIPE=1 перед командой    начать с чистых данных: после многих прогонов образ перезапускается по кругу
#   NOCOMPILE=1                без предварительной компиляции, на release она идёт 5–9 минут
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
  ${WIPE:+-wipe-data} -no-window -no-audio -no-boot-anim -no-snapshot-load -no-snapshot-save -gpu swiftshader_indirect -accel off -no-metrics \
  > "/tmp/qa-emulator-$PORT.log" 2>&1 &

until [ "$(timeout 20 $A shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = 1 ]; do
  expired && { echo "не загрузился"; exit 1; }
  sleep 5
done
echo "boot $(passed)s"
# Запускайте один эмулятор за раз и остановите Gradle: под нагрузкой система образа убивает
# com.android.networkstack.process за ANR и перезапускается с «Lost network stack», иногда по кругу.
stable() { # pid system_server не меняется 80 с, 15 минут самое большее
  local pid last="" same=0
  for _ in $(seq 90); do
    { [ -f "$STOP" ] || expired; } && exit
    pid=$(timeout 20 $A shell pidof system_server 2>/dev/null | tr -d '\r')
    if [ -n "$pid" ] && [ "$pid" = "$last" ]; then same=$((same + 1)); else same=0; last=$pid; fi
    [ "$same" -ge 8 ] && return
    sleep 10
  done
}
# Телефония образа не успевает поднять отладочную службу и два приёмника событий SIM. Система убивает её раз
# в 30–80 с, и нагрузка держится около 8. Отключаются только эти три части. Весь пакет отключать нельзя: после
# перезапуска системы он падает каждые 10–40 с.
# hide_error_dialogs 1 убивает зависшее приложение без вопроса, поэтому включается только в конце.
tame() {
  $A shell 'for c in TelephonyDebugService vvm.VvmSimStateTracker otasp.OtaspSimStateReceiver; do
      su 0 pm disable com.android.phone/com.android.phone.$c; done
    settings put global hide_error_dialogs 0
    settings put global window_animation_scale 0; settings put global transition_animation_scale 0
    svc power stayon true' >/dev/null 2>&1
}
quiet() { # нагрузка ниже 3 две минуты подряд, 12 минут самое большее: сразу после загрузки замеры ничего не значат
  local same=0
  for _ in $(seq 36); do
    { [ -f "$STOP" ] || expired; } && exit
    [ "$(timeout 20 $A shell cat /proc/loadavg 2>/dev/null | cut -d. -f1)" -lt 3 ] 2>/dev/null && same=$((same + 1)) || same=0
    [ "$same" -ge 6 ] && return
    sleep 20
  done
}
tame; sleep 20; stable; tame
$A push "$APK" /data/local/tmp/better.apk >/dev/null
for _ in 1 2 3; do
  stable
  $A shell pm install -r /data/local/tmp/better.apk | tee /dev/stderr | grep -q Success && break
done
# Без компиляции помощник слотов стартует десятки секунд.
[ -n "${NOCOMPILE:-}" ] || $A shell cmd package compile -m speed -f dev.better.launcher
tame; quiet
$A shell settings put global hide_error_dialogs 1
echo "ready $(passed)s, нагрузка $($A shell cat /proc/loadavg | cut -c1-14)"
until [ -f "$STOP" ] || expired; do sleep 5; done
