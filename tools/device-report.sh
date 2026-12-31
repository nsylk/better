#!/usr/bin/env bash
# Отчёт с ГУ для docs/DEVICE.md. Настройки машины не меняются.
#
#   tools/device-report.sh [адрес:порт] > report.txt            только чтение, меньше минуты
#   tools/device-report.sh [адрес:порт] --start[=10] > start.txt серия холодных стартов
#
# Серия останавливает и запускает сам лаунчер, больше ничего. Экран на это время занят, приложения в слотах
# перезапускаются. Касаний скрипт не делает, журналы не чистит, файлов на ГУ не оставляет.
#
# Нужны: adb на компьютере, включённая отладка на ГУ, установленный better.
# Запускать на стоящей машине с включённым питанием: спящие блоки не отвечают.
set -euo pipefail

command -v adb >/dev/null || { echo "Нет adb: установите Android platform-tools и добавьте в PATH" >&2; exit 1; }
ADB=(adb)
STARTS=0
for arg in "$@"; do
    case $arg in
        --start) STARTS=10 ;;
        --start=*) STARTS=${arg#*=} ;;
        -*) echo "Неизвестный параметр: $arg" >&2; exit 2 ;;
        *) [[ $arg == emulator-* ]] || adb connect "$arg" >&2; ADB=(adb -s "$arg") ;;
    esac
done
[[ $STARTS =~ ^[0-9]+$ ]] || { echo "Число стартов: --start=10" >&2; exit 2; }
run() { "${ADB[@]}" shell "$@" </dev/null 2>&1 | tr -d '\r' || true; }

PKG=dev.better.launcher
online() { [[ $("${ADB[@]}" get-state 2>/dev/null) == device ]]; }
online || { echo "ГУ не отвечает по adb: проверьте адрес и запрос отладки на экране" >&2; exit 1; }
APK=$(run pm path "$PKG" | grep -m1 ^package: | cut -d: -f2 || true)
if [[ -z "$APK" ]]; then
    echo "better не установлен: сначала установите приложение, см. docs/SETUP_ADB.md" >&2
    exit 1
fi

# --- Старт (D32) ---

compile_state() {
    # speed — подготовлен командой из SETUP_ADB.md, verify или run-from-apk — нет
    run dumpsys package dexopt | sed -n "/\[$PKG\]/,/^  \[/p" | grep -oE "status=[^]]+|reason=[^]]+" | sort -u | paste -sd ' '
}

# reason 4 и 5 — сбой, 6 — зависание, 10 и 11 — остановлен системой или человеком
exits() {
    run dumpsys activity exit-info "$PKG" | grep -E "timestamp=|reason=|description=" | sed 's/^ *//' | paste -sd ' ' |
        sed 's/ timestamp=/\ntimestamp=/g' | cut -c1-200 | head -12 || true
}

# Последний системный отчёт о зависании better: причина, загрузка процессора, потоки лаунчера. Доступен без root.
# Потоки других процессов не выводятся. $1 — сколько строк потоков показать.
anr_reports() {
    run dumpsys dropbox --print data_app_anr | awk -v pkg="$PKG" -v max="$1" '
        function flush() { if (keep) last = head (threads ? threads : "(потоков лаунчера в отчёте нет: процесс не ответил системе)\n") }
        /^=+$/ { flush(); head = threads = ""; keep = inside = lines = 0; cpu = 0; next }
        $0 == "Process: " pkg { keep = 1 }
        /data_app_anr|^Subject:|^Process-Runtime:|^Load:/ { head = head $0 "\n"; next }
        /^CPU usage from/ { cpu = head ~ /CPU usage/ ? 0 : 12 }
        cpu > 0 { head = head $0 "\n"; cpu--; next }
        /^Cmd line: / { inside = ($3 == pkg && threads == ""); next }
        /^----- end/ { inside = 0 }
        inside && /^"/ { named = 1; main = /^"main"/ }
        inside && named && ++lines <= max { if (main) first = first $0 "\n"; else rest = rest $0 "\n" }
        !inside && named { threads = first rest; first = rest = ""; named = 0 }
        END { flush(); printf "%s", last }' | cut -c1-220
}
anr_count() { run dumpsys dropbox data_app_anr --print | grep -c "^Process: $PKG" || true; }

# Время ответа главного потока, мс. На запрос отвечает он сам, касание не нужно. Дольше 5 с система не ждёт.
# «ждёт N» — самое старое невыполненное дело в его очереди. Время считает компьютер: на ГУ арифметика 32-битная.
main_thread() {
    local out begin end ms late
    out=$(run "date +%s%N; dumpsys activity $PKG/.MainActivity 2>&1 | grep -E 'Looper .main|when=-'; date +%s%N")
    begin=$(head -1 <<<"$out")
    end=$(tail -1 <<<"$out")
    [[ $begin =~ ^[0-9]+$ && $end =~ ^[0-9]+$ ]] || { echo "?"; return; }
    ms=$(( (end - begin) / 1000000 ))
    late=$(grep -oE "when=-[0-9a-z]+" <<<"$out" | head -1 | cut -c7- || true)
    if grep -q "Looper" <<<"$out"; then
        echo "$ms${late:+ (ждёт $late)}"
    elif (( ms >= 4500 )); then
        echo "НЕ ОТВЕТИЛ за $ms"
    else
        echo "ещё нет экрана"
    fi
}

# Чем занят главный поток, пока не отвечает: считает (код лаунчера тяжёлый) или ждёт (диск, система, блокировка).
# Стеки без root даёт только системный отчёт, а до первого кадра система зависания не замечает: окна ещё нет.
main_state() {
    run "for i in 1 2; do cat /proc/$1/task/$1/stat; sleep 1; done" | sed -E 's/^[0-9]+ \(.*\) //' | awk '
        { state = $1; now = $12 + $13; if (NR > 1) used = now - before; before = now }
        END { what = "R считает,D ждёт диск,S ждёт,T остановлен,t остановлен"; n = split(what, w, ",")
              for (k = 1; k <= n; k++) if (substr(w[k], 1, 1) == state) name = substr(w[k], 3)
              if (length(state) != 1) printf "процесс завершён"; else printf "%s, процессор %d %%", name ? name : state, used }'
}

# Загрузка за секунду и самые занятые процессы.
busy() {
    run "top -b -n 2 -d 1 -m 6 -s 1 -o %CPU,ARGS" | awk '
        /%cpu/ { total = $1; idle = ""; for (k = 1; k <= NF; k++) if ($k ~ /%idle/) idle = $k; rows = ""; next }
        /^%CPU/ || /^Tasks|Mem:|Swap:/ || /top -b/ || NF < 2 { next }
        { sub(/^ +/, ""); rows = rows (rows ? "; " : "") substr($0, 1, 44) }
        END { printf "свободно %s из %s; %s", idle, total, rows }' | sed 's/%idle/ %/; s/%cpu/ %/'
}

# Первый кадр от рождения процесса и на что ушло время, с. Строка Displayed в журнале есть не всегда: домашний
# экран система поднимает сама. Кадры считаются по часам без сна машины, рождение процесса — со сном.
first_frame() {
    run "dumpsys gfxinfo $PKG framestats; echo STAT \$(cat /proc/$1/stat)" | awk '
        /^Uptime: / { asleep = $4 - $2 }
        /^Flags,/ { n = split($0, h, ","); for (k = 1; k <= n; k++) col[h[k]] = k; next }
        /^[0-9]+,[0-9]/ { split($0, f, ","); end = f[col["FrameCompleted"]] / 1e6; begin = f[col["IntendedVsync"]] / 1e6
            if (end > 0 && (!first || end < first)) {
                first = end; wait = f[col["HandleInputStart"]] / 1e6 - begin
                layout = (f[col["DrawStart"]] - f[col["HandleInputStart"]]) / 1e6; draw = end - f[col["DrawStart"]] / 1e6
            } }
        /^STAT / { sub(/^STAT [0-9]+ \(.*\) /, ""); born = $20 * 10 }
        END { if (first && born) printf "%.1f с от старта процесса; ждал главный поток %.1f с, разметка %.1f с, отрисовка %.1f с", (first + asleep - born) / 1000, wait / 1000, layout / 1000, draw / 1000; else printf "нет" }'
}

one_start() {
    local n=$1 from pid at answer answers="" slow="" out am shown
    from=$(run "date '+%m-%d %H:%M:%S.000'")
    out=$(run "am force-stop $PKG; echo \"load: \$(uptime | sed 's/.*average: //')\"; am start -W -n $PKG/.MainActivity")
    # Домашний экран система поднимает раньше, и am start сообщает ноль.
    am=$(grep -oE "TotalTime: [0-9]+" <<<"$out" | grep -oE "[0-9]+" || echo "-")
    for at in 1 2 3 4 5 6; do
        pid=$(run pidof "$PKG")
        answer=$(main_thread)
        [[ $answer == НЕ* && -n $pid ]] && answer+=" [$(main_state "$pid")]"
        answers+="${answers:+, }$answer"
        if (( at == 1 )); then slow=$(busy); else sleep 2; fi
    done
    if [[ $answers == *НЕ* ]]; then
        # Дождаться конца зависания: видно, сколько оно длилось, и система успевает записать отчёт с потоками
        for at in $(seq 12); do
            answer=$(main_thread); answers+=", $answer"
            [[ $answer == [0-9]* ]] && break
            sleep 3
        done
        sleep 20
    fi
    shown=$(run "logcat -d -v time -T '$from' -s ActivityTaskManager" | grep -oE "Displayed $PKG/[^ ]*MainActivity[^:]*: \+[0-9a-z]+" | head -1 | sed 's/.*+//' || true)
    echo "$n. первый кадр: $([[ -n $pid ]] && first_frame "$pid" || echo "процесса нет")"
    echo "   по журналу системы: ${shown:-строки нет}, am start $am мс, загрузка до старта $(grep -oE "load: .*" <<<"$out" | cut -c7-)"
    echo "   главный поток отвечал, мс: $answers"
    echo "   процессор в момент старта: $slow"
    if [[ -n $pid ]]; then
        # Время процессора с начала процесса по потокам, с: видно, кто занят на старте
        echo "   потоки, с: $(run "cat /proc/$pid/task/*/stat" | sed -E 's/^[0-9]+ \((.*)\) [A-Z] /\1|/' | awk -F'|' '
            { split($2, f, " "); name = $1; gsub(/[-_ ]?[0-9:]+(_[0-9A-F]+)?$/, "", name)
              if (name == "better.launcher") name = "главный"
              cpu[name] += (f[11] + f[12]) / 100 }
            END { for (k in cpu) if (cpu[k] >= 0.1) printf "%.1f %s\n", cpu[k], k }' | sort -rn | head -6 | paste -sd ',' | sed 's/,/, /g')"
        echo "   кадры: $(run dumpsys gfxinfo "$PKG" | grep -E "Total frames rendered|Janky frames:|9[05]th percentile|Number Slow UI|Number Frame deadline" | sed 's/^ *//' | paste -sd ';' | sed 's/;/; /g')"
    fi
    run "logcat -d -v time -T '$from' -s BetterAdb BetterHelper BetterVehicle BetterSlots BetterMedia" | grep -vE "beginning|^$" |
        head -6 | cut -c7-130 | sed 's/^/   /' || true
}

if (( STARTS > 0 )); then
    echo "# Старт better, $(date +%F)"
    echo "Android $(run getprop ro.build.version.release), $(run getprop ro.vehicle.type), $(run getprop ro.build.display.id)"
    echo "better: $(run dumpsys package "$PKG" | grep -m1 -oE "versionName=[^ ]+"), компиляция: $(compile_state)"
    echo "система включена:$(run uptime | sed 's/.*up/ /; s/,  *[0-9]* user.*//')"
    before=$(anr_count)
    began=$(date +%s)
    for (( n = 1; n <= STARTS; n++ )); do
        echo
        online || { echo "Связь с ГУ потеряна перед стартом $n, серия не закончена"; exit 1; }
        one_start "$n"
    done
    online || { echo "Связь с ГУ потеряна, число зависаний неизвестно"; exit 1; }
    after=$(anr_count)
    echo
    echo "Стартов $STARTS, новых зависаний $(( after - before )), серия заняла $(( ($(date +%s) - began + 30) / 60 )) мин"
    echo
    echo "## Завершения better, кроме остановок этим скриптом"
    exits | grep -v "USER REQUESTED.*from pid" || echo "нет"
    if (( after > before )); then
        echo
        echo "## Системный отчёт о последнем зависании"
        anr_reports 500
    fi
    exit 0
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
echo "компиляция: $(compile_state)"
run logcat -d -v time -s ActivityTaskManager | grep -E "Displayed $PKG" | tail -5 | cut -c1-160 || true
exits
echo "зависаний better в системном журнале: $(anr_count), последнее:"
anr_reports 60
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
