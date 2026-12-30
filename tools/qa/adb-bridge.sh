#!/usr/bin/env bash
# Android 11 и старше: adbd эмулятора не слушает 127.0.0.1:5555, только канал QEMU.
# Мост внутри гостя отдаёт этот порт через хост (10.0.2.2), и better подключается как на машине.
#   ADB_SERIAL=emulator-5556 tools/qa/adb-bridge.sh
set -euo pipefail
S=${ADB_SERIAL:-emulator-5556}; PORT=$(( ${S#emulator-} + 1 ))
# nc иногда завершается вместе с оборванным соединением, поэтому цикл. Остановить: Ctrl+C или kill этого скрипта.
while true; do adb -s "$S" shell "su 0 nc -s 127.0.0.1 -p 5555 -L nc 10.0.2.2 $PORT" || true; sleep 1; done
