#!/usr/bin/env bash
# Установка или обновление better вместе с профилем: систему он избавляет от подготовки кода при каждом старте.
#
#   tools/install.sh [адрес:порт] [папка]
#
# Папка — проект, из которого собирали, или сама сборка: app-release.apk и baselineProfiles рядом с ним.
# Без папки берётся сборка этого проекта. Кандидата собирают отдельно: docs/BUILD.md, «Собрать кандидата».
# Без адреса берётся единственное подключённое устройство. Настройки better сохраняются.
#
# Прошивка может не принять профиль. Тогда скрипт ставит приложение как обычно и готовит код отдельной командой.
set -euo pipefail

PKG=dev.better.launcher
DIR="$(cd "$(dirname "$0")/.." && pwd)/app/build/outputs/apk/release"
command -v adb >/dev/null || { echo "Нет adb: установите Android platform-tools и добавьте в PATH" >&2; exit 1; }

ADB=(adb)
for arg in "$@"; do
    if [[ -d $arg ]]; then
        DIR=$arg
        [[ -f $arg/app-release.apk ]] || DIR="$arg/app/build/outputs/apk/release"
    elif [[ $arg == */* ]]; then
        echo "Нет папки $arg" >&2
        exit 1
    else
        [[ $arg == emulator-* ]] || adb connect "$arg"
        ADB=(adb -s "$arg")
    fi
done
APK="$DIR/app-release.apk"
[[ -f $APK ]] || { echo "Нет $APK. Сборка: docs/BUILD.md, раздел 3" >&2; exit 1; }
[[ $("${ADB[@]}" get-state 2>/dev/null) == device ]] ||
    { echo "ГУ не отвечает по adb: проверьте адрес и запрос отладки на экране" >&2; exit 1; }

run() { "${ADB[@]}" shell "$@" </dev/null 2>&1 | tr -d '\r' || true; }

# «speed-profile install-dm»: в каком виде код и кто его готовил. Пусто — приложения нет.
state() {
    run dumpsys package dexopt | sed -n "/\[$PKG\]/,/^  \[/p" |
        grep -oE "\[status=[^]]+\]( \[reason=[^]]+\])?" | head -1 | sed -E 's/\[(status|reason)=//g; s/\]//g'
}
installed() { [[ $(run pm path "$PKG") == package:* ]]; }

SDK=$(run getprop ro.build.version.sdk)
[[ $SDK =~ ^[0-9]+$ ]] || { echo "Не удалось узнать версию Android: $SDK" >&2; exit 1; }
# У Android 12 свой формат профиля, сборка кладёт оба.
PROFILE="$DIR/baselineProfiles/$(( SDK >= 31 ? 0 : 1 ))/app-release.dm"

echo "Папка: $DIR"
echo "Android $(run getprop ro.build.version.release), сборка $(unzip -p "$APK" META-INF/version-control-info.textproto 2>/dev/null |
    sed -n 's/.*revision: "\([0-9a-f]\{7\}\).*/\1/p' | head -1)"
echo "Идёт установка, до нескольких минут"

done_with_profile=""
if [[ -f $PROFILE ]]; then
    # Система узнаёт профиль по имени: оно должно совпадать с именем APK и лежать рядом.
    PAIR=$(mktemp -d)
    trap 'rm -rf "$PAIR"' EXIT
    cp "$APK" "$PROFILE" "$PAIR/"
    if answer=$("${ADB[@]}" install-multiple -r "$PAIR/app-release.apk" "$PAIR/app-release.dm" 2>&1) && [[ $answer == *Success* ]]; then
        done_with_profile=1
    else
        echo "С профилем не вышло: $(tail -1 <<<"$answer")"
    fi
else
    echo "Профиля рядом со сборкой нет: $PROFILE"
fi
if [[ -z $done_with_profile ]]; then
    answer=$("${ADB[@]}" install -r "$APK" 2>&1) || true
    if [[ $answer != *Success* ]]; then
        echo "Не установлено: $(tail -1 <<<"$answer")" >&2
        [[ $answer != *UPDATE_INCOMPATIBLE* ]] ||
            echo "На ГУ сборка с другим ключом. Её нужно удалить, настройки better сотрутся: adb uninstall $PKG" >&2
        exit 1
    fi
fi
installed || { echo "Система ответила «готово», но приложения нет" >&2; exit 1; }

now=$(state)
if [[ $now != speed* ]]; then
    echo "Код не подготовлен (${now:-неизвестно}), готовлю отдельной командой. Это ещё несколько минут"
    run cmd package compile -m speed -f "$PKG" | tail -1
    now=$(state)
fi
if [[ $now == speed* ]]; then
    echo "Готово. Код: $now"
else
    echo "Приложение установлено, но код не подготовлен (${now:-неизвестно}): старт будет дольше." \
        "Повторите позже: adb shell cmd package compile -m speed -f $PKG"
    exit 2
fi
