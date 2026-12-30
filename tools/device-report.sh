#!/usr/bin/env bash
# Отчёт с ГУ для docs/DEVICE.md. Только чтение, настройки машины не меняются.
#
#   tools/device-report.sh [адрес:порт] > report.txt
#
# Нужны: adb на компьютере, включённая отладка на ГУ, установленный better.
# Запускать на стоящей машине с включённым питанием: спящие блоки не отвечают.
set -euo pipefail

ADB=(adb)
if [[ $# -gt 0 ]]; then
    adb connect "$1" >&2
    ADB=(adb -s "$1")
fi
run() { "${ADB[@]}" shell "$@" </dev/null 2>&1 | tr -d '\r' || true; }

PKG=dev.better.launcher
APK=$(run pm path "$PKG" | head -1 | cut -d: -f2)
if [[ -z "$APK" ]]; then
    echo "better не установлен: сначала установите приложение, см. docs/SETUP_ADB.md" >&2
    exit 1
fi

echo "# Отчёт ГУ, $(date +%F)"
echo
echo "## Система (раздел 0 спецификации)"
echo "sdk: $(run getprop ro.build.version.sdk)"
echo "vehicle.type: $(run getprop ro.vehicle.type)"
echo "прошивка: $(run getprop ro.build.display.id)"
run wm size
run wm density
echo "порт adb: $(run getprop service.adb.tcp.port) / $(run getprop persist.adb.tcp.port)"
echo "беспроводная отладка: $(run settings get global adb_wifi_enabled)"
echo "OEM SDK: $(run pm path com.byd.data.collect)"
echo "домашний экран: $(run cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME | tail -1)"
echo
echo "## Дисплеи (раздел 4.7 документа о приборке)"
run dumpsys display | grep -E "mDisplayId=|DisplayDeviceInfo\{" | cut -c1-200 || true
echo
echo "## Полосы системы"
run dumpsys window displays | grep -E "mStable=|mUnrestricted|statusBars|navigationBars|init=" | cut -c1-200 | head -20 || true
echo
echo "## Старт и завершения better"
# reason 4 и 5 — сбой, 6 — зависание, 10 и 11 — остановлен системой или человеком
run logcat -d -v time -s ActivityTaskManager | grep -E "Displayed $PKG" | tail -5 | cut -c1-160 || true
run dumpsys activity exit-info "$PKG" | grep -E "timestamp=|reason=|description=" | sed 's/^ *//' | paste -sd ' ' | sed 's/ timestamp=/\ntimestamp=/g' | cut -c1-200 | head -12 || true
echo "последний сбой:"
run cat "/sdcard/Android/data/$PKG/files/crash.txt" | head -30 | cut -c1-200 || true
echo
echo "## Плееры"
# Названия треков в отчёт не попадают: только состояние сессии и способы запуска
for player in com.google.android.apps.youtube.music ru.yandex.music; do
    echo "$player: $(run dumpsys package "$player" | grep -m1 -oE "versionName=[^ ]+" || echo "не установлен")"
    echo "  приёмник кнопок: $(run cmd package query-receivers --brief -a android.intent.action.MEDIA_BUTTON "$player" | grep / | head -1 | sed 's/^ *//')"
    echo "  служба для чужих: $(run cmd package query-services --brief -a android.media.browse.MediaBrowserService "$player" | grep / | head -1 | sed 's/^ *//')"
done
run dumpsys media_session | grep -E "^ +package=|active=|state=PlaybackState" | sed -E 's/, updated=.*//; s/^ +/  /' | head -24 || true
echo
run "CLASSPATH=$APK app_process /system/bin dev.better.core.vehicle.dilink5.VehicleReport --catalog"
