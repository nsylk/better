#!/usr/bin/env bash
# Отчёт с ГУ для docs/DEVICE.md. Настройки машины не меняются.
#
#   tools/device-report.sh [адрес:порт] > report.txt            только чтение, меньше минуты
#   tools/device-report.sh [адрес:порт] --start[=10] > start.txt серия холодных стартов
#   tools/device-report.sh [адрес:порт] --boot > boot.txt        первая минута после полной перезагрузки
#
# --boot только смотрит: ГУ перезагружает человек, лаунчер поднимает система. Запустить до перезагрузки.
# Серия останавливает и запускает сам лаунчер, больше ничего. Экран на это время занят, приложения в слотах
# перезапускаются. Касаний скрипт не делает, журналы не чистит, файлов на ГУ не оставляет.
#
# Нужны: adb на компьютере, включённая отладка на ГУ, установленный better.
# Запускать на стоящей машине с включённым питанием: спящие блоки не отвечают.
set -euo pipefail

command -v adb >/dev/null || { echo "Нет adb: установите Android platform-tools и добавьте в PATH" >&2; exit 1; }
ADB=(adb)
STARTS=0
BOOT=""
ADDRESS=""
for arg in "$@"; do
    case $arg in
        --start) STARTS=10 ;;
        --start=*) STARTS=${arg#*=} ;;
        --boot) BOOT=1 ;;
        -*) echo "Неизвестный параметр: $arg" >&2; exit 2 ;;
        *) ADDRESS=$arg; ADB=(adb -s "$arg") ;;
    esac
done
[[ $STARTS =~ ^[0-9]+$ ]] || { echo "Число стартов: --start=10" >&2; exit 2; }
run() { "${ADB[@]}" shell "$@" </dev/null 2>&1 | tr -d '\r' || true; }

PKG=dev.better.launcher
online() { [[ $("${ADB[@]}" get-state 2>/dev/null) == device ]]; }
connect() { [[ -z $ADDRESS || $ADDRESS == emulator-* ]] || adb connect "$ADDRESS"; }
uptime_s() { run cat /proc/uptime | grep -oE "^[0-9]+" || echo 0; }

# У каждой загрузки свой номер
boot_id() { run cat /proc/sys/kernel/random/boot_id | grep -oE "^[0-9a-f-]{36}$" || true; }

PORT_AT=""
PORT_REFUSED=0
if [[ -n $BOOT ]]; then
    connect >/dev/null 2>&1 || true
    before=""
    if online; then before=$(boot_id); fi
    echo "Перезагрузите ГУ полностью. Жду до 15 минут, экран не трогайте." >&2
    for (( waited = 0; waited < 900; waited += 3 )); do
        answer=$(connect 2>&1 || true)
        if online; then
            up=$(uptime_s)
            # Что было до скрипта, неизвестно — тогда новая загрузка узнаётся по времени работы системы
            if [[ -n $before ]]; then
                now=$(boot_id); [[ -n $now && $now != "$before" ]] && { PORT_AT=$up; break; }
            elif (( up > 0 && up < 900 )); then
                PORT_AT=$up; break
            fi
        elif [[ $answer == *refused* ]]; then
            # ГУ уже в сети, а порт закрыт: сама прошивка его не откроет
            PORT_REFUSED=$(( PORT_REFUSED + 1 ))
            (( PORT_REFUSED == 20 )) && echo "ГУ в сети, но порт 5555 закрыт. Нажмите в better «Подключить», затем «Allow». Жду." >&2
        fi
        sleep 3
    done
    (( waited < 900 )) || { echo "Перезагрузки не было или отладка после неё не включилась" >&2; exit 1; }
    # Список приложений система открывает не сразу
    for (( waited = 0; waited < 300; waited += 2 )); do
        [[ $(run pm path "$PKG") == package:* ]] && break
        sleep 2
    done
else
    connect >&2 || true
fi
online || { echo "ГУ не отвечает по adb: проверьте адрес и запрос отладки на экране" >&2; exit 1; }
APK=$(run pm path "$PKG" | grep -m1 ^package: | cut -d: -f2 || true)
if [[ -z "$APK" ]]; then
    echo "better не установлен: сначала установите приложение, см. docs/SETUP_ADB.md" >&2
    exit 1
fi

# --- Старт (D32) ---

# Подготовлен ли код и кем: при установке с профилем, командой или самой системой в простое.
compile_state() {
    local state
    state=$(run dumpsys package dexopt | sed -n "/\[$PKG\]/,/^  \[/p" | grep -oE "\[status=[^]]+\]( \[reason=[^]]+\])?" |
        head -1 | sed -E 's/\[(status|reason)=//g; s/\]//g')
    case $state in
        speed*install-dm) echo "$state — подготовлен при установке с профилем" ;;
        speed*cmdline) echo "$state — подготовлен отдельной командой" ;;
        speed*) echo "$state — подготовлен системой" ;;
        *) echo "${state:-неизвестно} — НЕ подготовлен, старт будет дольше: docs/SETUP_ADB.md, раздел 2" ;;
    esac
}

# reason 4 и 5 — сбой, 6 — зависание, 10 и 11 — остановлен системой или человеком
exits() {
    run dumpsys activity exit-info "$PKG" | grep -E "timestamp=|reason=|description=" | sed 's/^ *//' | paste -sd ' ' - |
        awk '{ gsub(/ timestamp=/, "\ntimestamp="); print }' | cut -c1-200 | head -12 || true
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
anr_count() { run dumpsys dropbox data_app_anr --print | grep -c "^Process: $PKG\$" || true; }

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

# Время процессора с начала процесса по потокам, с: видно, кто занят на старте. Для главного потока ещё и сколько
# он простоял в очереди к процессору: много — мешает система, мало — тяжёлый наш код.
threads() {
    run "cat /proc/$1/task/*/stat; echo WAIT \$(cat /proc/$1/task/$1/schedstat)" | sed -E 's/^[0-9]+ \((.*)\) [A-Z] /\1|/' | awk -F'|' '
        /^WAIT / { split($0, w, " "); queued = w[3] / 1e9; next }
        NF < 2 { next }
        { split($2, f, " "); name = $1; gsub(/[-_ ]?[0-9:]+(_[0-9A-F]+)?$/, "", name)
          if (name == "better.launcher") name = "главный"
          cpu[name] += (f[11] + f[12]) / 100 }
        END { for (k in cpu) if (cpu[k] >= 0.1) printf "%.1f %s%s\n", cpu[k], k, k == "главный" ? sprintf(" (и %.1f ждал процессор)", queued) : "" }' |
        sort -rn | head -6 | paste -sd ',' - | sed 's/,/, /g'
}

# Загрузка за секунду и самые занятые процессы.
busy() {
    run "top -b -n 2 -d 1 -m 6 -s 1 -o %CPU,ARGS" | awk '
        /%cpu/ { total = $1; idle = ""; for (k = 1; k <= NF; k++) if ($k ~ /%idle/) idle = $k; rows = ""; next }
        /^%CPU/ || /^Tasks|Mem:|Swap:/ || /top -b/ || NF < 2 { next }
        { sub(/^ +/, ""); rows = rows (rows ? "; " : "") substr($0, 1, 44) }
        END { printf "свободно %s из %s; %s", idle, total, rows }' | sed 's/%idle/ %/; s/%cpu/ %/'
}

# Кадры окна с начала процесса. Система помнит только последние 120, поэтому собираются по ходу наблюдения.
FRAMES=""
collect_frames() { FRAMES+=$(run dumpsys gfxinfo "$PKG" framestats | grep -E "^Uptime:|^Flags,|^[0-9]+,[0-9]" || true)$'\n'; }

# Когда от старта процесса $1 показаны первые кадры и какой из всех дольше. До a7a02eb включительно первый кадр —
# чёрное окно, экран виден со второго. В новых сборках об экране говорят метки BetterStart: «каркас» и «экран».
# Кадры считаются по часам без сна машины, рождение процесса — со сном.
frame_report() {
    local clock marks
    clock=$(run "echo STAT \$(cat /proc/$1/stat); echo NOW \$(date +%s.%N) \$(cat /proc/uptime)")
    marks=$(run "logcat -d -v epoch --pid=$1 -s BetterStart" | grep "BetterStart" | sed -E 's/^ *([0-9.]+) .*BetterStart *: */MARK \1 /' || true)
    printf '%s\n%s\n%s\n' "$clock" "$marks" "$FRAMES" | awk '
        /^STAT / { sub(/^STAT [0-9]+ \(.*\) /, ""); born = $20 / 100; next }
        /^NOW / { wall = $2 - ($3 - born); next }
        /^MARK / { t = $2; sub(/^MARK [0-9.]+ /, ""); marks = marks sprintf("; %s %.1f", $0, t - wall); next }
        /^Uptime: / { asleep = ($4 - $2) / 1000; next }
        /^Flags,/ { n = split($0, h, ","); for (k = 1; k <= n; k++) col[h[k]] = k; next }
        /^[0-9]+,/ {
            split($0, f, ","); id = f[col["IntendedVsync"]]; end = f[col["FrameCompleted"]] / 1e9
            # Кадр ещё рисуется: вместо времени ноль или мусор
            if (end <= 0 || end > id / 1e9 + 300 || id in seen) next
            seen[id] = 1
            at = end + asleep - born
            # Остался от прежнего процесса
            if (at < 0) next
            count++
            full = end - id / 1e9; own = end - f[col["HandleInputStart"]] / 1e9
            if (full > longest) longest = full
            if (own > longestOwn) longestOwn = own
            for (k = 1; k <= 4; k++) if (!(k in best) || at < best[k]) { for (m = 4; m > k; m--) if ((m - 1) in best) best[m] = best[m - 1]; best[k] = at; break }
        }
        END {
            if (!count) { printf "кадров нет%s", marks; exit }
            printf "показаны на"; for (k = 1; k <= 4; k++) if (k in best) printf "%s %.1f", (k > 1 ? "," : ""), best[k]
            printf " с%s; самый долгий %.1f с, с ожиданием %.1f с; всего %d", marks, longestOwn, longest, count
        }'
}

one_start() {
    local n=$1 from pid at answer answers="" slow="" out am shown
    FRAMES=""
    from=$(run "date '+%m-%d %H:%M:%S.000'")
    out=$(run "am force-stop $PKG; echo \"load: \$(uptime | sed 's/.*average: //')\"; am start -W -n $PKG/.MainActivity")
    # Домашний экран система поднимает раньше, и am start сообщает ноль.
    am=$(grep -oE "TotalTime: [0-9]+" <<<"$out" | grep -oE "[0-9]+" || echo "-")
    for at in 1 2 3 4 5 6; do
        pid=$(run pidof "$PKG")
        answer=$(main_thread)
        [[ $answer == НЕ* && -n $pid ]] && answer+=" [$(main_state "$pid")]"
        answers+="${answers:+, }$answer"
        collect_frames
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
    echo "$n. кадры: $([[ -n $pid ]] && frame_report "$pid" || echo "процесса нет")"
    echo "   по журналу системы: ${shown:-строки нет}, am start $am мс, загрузка до старта $(grep -oE "load: .*" <<<"$out" | cut -c7-)"
    echo "   главный поток отвечал, мс: $answers"
    echo "   процессор в момент старта: $slow"
    if [[ -n $pid ]]; then
        echo "   потоки, с: $(threads "$pid")"
        echo "   счётчики: $(run dumpsys gfxinfo "$PKG" | grep -E "Total frames rendered|Janky frames:|9[05]th percentile|Number Slow UI|Number Frame deadline" | sed 's/^ *//' | paste -sd ';' - | sed 's/;/; /g')"
    fi
    run "logcat -d -v time -T '$from' -s BetterAdb BetterHelper BetterVehicle BetterSlots BetterMedia" | grep -vE "beginning|^$" |
        head -6 | cut -c7-130 | sed 's/^/   /' || true
}

about() {
    echo "Android $(run getprop ro.build.version.release), $(run getprop ro.vehicle.type), $(run getprop ro.build.display.id)"
    echo "better: $(run dumpsys package "$PKG" | grep -m1 -oE "versionName=[^ ]+"), компиляция: $(compile_state)"
}

# Журнал событий начинается с загрузки, поэтому все зависания в нём — после неё.
# $1 — процесс. «$PKG:listener» держит доступ к музыке, на экран не влияет: система перезапускает его молча.
hangs() { run "logcat -b events -d -v time" | grep -E "am_anr.*\[[0-9]+,[0-9]+,$1," | sed -E 's/ [^ ]*am_anr[^[]*/ /' | cut -c1-220 || true; }

# Первые 75 с жизни процесса $pid. Ошибка — процесс умер раньше.
watch_process() {
    local born age answer snapshot=0
    FRAMES=""
    born=$(run "cat /proc/$pid/stat" | sed 's/.*) //' | cut -d' ' -f20)
    [[ $born =~ ^[0-9]+$ ]] || return 1
    born=$(( born / 100 ))
    echo
    echo "процесс $pid появился на $born-й секунде после включения системы"
    while age=$(( $(uptime_s) - born )); (( age < 75 )); do
        online || { echo "Связь с ГУ потеряна на $age-й секунде"; exit 1; }
        [[ $(run pidof "$PKG") == "$pid" ]] || { echo "$age с: процесс завершён"; return 1; }
        answer=$(main_thread)
        [[ $answer == НЕ* ]] && answer+=" [$(main_state "$pid")]"
        echo "$age с: главный поток ответил, мс: $answer; $(busy)"
        collect_frames
        if (( age >= snapshot )); then
            echo "   потоки, с: $(threads "$pid")"
            snapshot=$(( age + 20 ))
        fi
    done
    echo "кадры: $(frame_report "$pid")"
    echo "по журналу системы: $(run "logcat -d -v time -s ActivityTaskManager" | grep -oE "Displayed $PKG/[^ ]*MainActivity[^:]*: \+[0-9a-z]+" | tail -1 || true)"
}

# Вернулся ли порт 5555 и помнит ли система разрешённую сеть. Имя и адрес сети не выводятся.
channel_report() {
    local opened
    if [[ -n $PORT_AT ]]; then
        echo "компьютер подключился на $PORT_AT-й секунде после включения системы, до этого порт отвечал отказом: $PORT_REFUSED раз"
    fi
    opened=$(run "logcat -d -v time -s BetterAdb" | grep -m1 -E "adbd: .*5555" | cut -c7-14 || true)
    if [[ -n $opened ]]; then echo "порт открыл better, в $opened"; else echo "better порт не открывал: прошивка оставила его открытым либо журнал уже стёрт"; fi
    run "logcat -d -v time -s BetterAdb" | grep -E "Порт пока не вернуть|Нет подключения" | head -3 | cut -c7-130 | sed 's/^/   /' || true
    echo "свойства порта: '$(run getprop service.adb.tcp.port)' / '$(run getprop persist.adb.tcp.port)', беспроводная отладка: $(run settings get global adb_wifi_enabled)"
    echo "галочка «Always allow» для этой сети записана в системе: $(run "b=\$(cmd wifi status | grep -oE 'BSSID: [0-9a-fA-F:]{17}' | head -n 1 | cut -c 8-)
        if [ -z \"\$b\" ]; then echo 'нет Wi-Fi'; elif dumpsys adb | tr '\\000' '\\n' | grep -aqiF \"\$b\"; then echo да; else echo нет; fi")"
    if [[ $(run "logcat -d -s AdbDebuggingManager") == *"Expected keyStore"* ]]; then
        echo "система потеряла список разрешённых сетей при загрузке: ошибка Android 11 и 12, галочка не помогает"
    else
        echo "потери списка разрешённых сетей в журнале не видно; журнал мог уже стереться"
    fi
}

if [[ -n $BOOT ]]; then
    echo "# Старт better после перезагрузки, $(date +%F)"
    about
    # Систему может перезапустить и саму, вместе с лаунчером: тогда наблюдение начинается заново с новым процессом
    pid=""
    for (( life = 1; life <= 4; life++ )); do
        old=$pid
        for (( waited = 0; waited < 300; waited++ )); do
            pid=$(run pidof "$PKG"); [[ $pid =~ ^[0-9]+$ && $pid != "$old" ]] && break
            pid=""
            sleep 1
        done
        [[ -n $pid ]] || { echo "Система не подняла better за 5 минут. Он назначен домашним экраном?"; break; }
        watch_process && break
    done
    echo
    echo "## Порт 5555"
    channel_report
    # Система записывает отчёт о зависании не сразу
    sleep 20
    echo
    list=$(hangs "$PKG")
    echo "зависаний с загрузки: $(grep -c . <<<"$list" || true), служебного процесса: $(hangs "$PKG:listener" | grep -c . || true)"
    echo "$list"
    if [[ -n $list ]]; then
        echo "## Системный отчёт о последнем зависании"
        anr_reports 500
    fi
    exit 0
fi

if (( STARTS > 0 )); then
    echo "# Старт better, $(date +%F)"
    about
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
channel_report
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
