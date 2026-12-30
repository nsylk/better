#!/usr/bin/env bash
# Имитация машины на эмуляторе: значения лежат в файле, служба перечитывает его при каждом запросе.
#   tools/qa/car.sh start            поднять службу (нужен образ default)
#   tools/qa/car.sh set SPEED 60f    изменить один сигнал
#   tools/qa/car.sh pause 25        машина не отвечает 25 с
#   tools/qa/car.sh stop
set -euo pipefail
A="adb -s ${ADB_SERIAL:-emulator-5554}"; F=/data/local/tmp/car.txt
case $1 in
  start)
    cat > /tmp/car.txt <<T
POWER_STATE 2
GEAR 1
SPEED 0f
SOC 62f
RANGE_KM 248
DOOR_FL 0
DOOR_FR 0
DOOR_RL 0
DOOR_RR 0
TRUNK 2
TYRE_FL 240
TYRE_FR 240
TYRE_RL 230
TYRE_RR 230
CABIN_TEMP 21
OUTSIDE_TEMP -4
DAY_NIGHT 1
AC_ON 1
AC_TEMP 22
AC_CYCLE 0
AC_FRONT_DEFROST 0
CHARGE_GUN 1
BMS_STATE 0
T
    $A push /tmp/car.txt $F >/dev/null
    APK=${CAR_APK:-$($A shell pm path dev.better.launcher | cut -d: -f2 | tr -d "\r")}  # CAR_APK: путь к отладочному APK на устройстве, если установлена сборка release
    $A shell su 0 setenforce 0
    exec $A shell "su 0 sh -c 'CLASSPATH=$APK exec app_process /system/bin dev.better.core.vehicle.debug.FakeAutoservice $F'" ;;
  set) $A shell "sed -i 's/^$2 .*/$2 $3/' $F; grep '^$2 ' $F" ;;
  # [F] не даёт шаблону совпасть с самой командой
  pause) $A shell "su 0 pkill -STOP -f '[F]akeAutoservice'; sleep $2; su 0 pkill -CONT -f '[F]akeAutoservice'" ;;
  stop) $A shell "su 0 pkill -f '[F]akeAutoservice'" ;;
esac
