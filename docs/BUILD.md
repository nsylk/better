# better — сборка и запуск

Проверено: сборка, модульные тесты, установка и слоты на эмуляторах Android 12 (API 32) и Android 11 (API 30), образы `default`, x86_64. Сборка для машины проверена на Android 12: слоты, касание, гибель приложения, обрыв канала, остановка лаунчера. На машине ничего не запускалось.

## 1. Что нужно

| Инструмент | Версия |
|---|---|
| JDK | 17 или новее, проверено на 21 |
| Android SDK | `platforms;android-35`, `build-tools;35.0.0`, `platform-tools` |
| Gradle | ставить не нужно, `./gradlew` скачает 8.14.3 |

Версии библиотек лежат в `gradle/libs.versions.toml`. compileSdk 35 задан спецификацией, поэтому AndroidX взят в версиях, которые его поддерживают. Более новые требуют 36.

Библиотеки, которые едут в машину, перечислены в `gradle/release-libraries.txt`. По этому списку берут версии тесты всех модулей.

| Проверка, идёт перед тестами | Падает, когда |
|---|---|
| `:app:checkReleaseLibraries` | release разошёлся со списком хоть в одной библиотеке. Так задумано — скопируйте отчёт в список, команда есть в сообщении |
| `checkSameLibraries` в каждом модуле | тесты взяли не ту версию, что едет в машину |

Версия Compose задана одним числом, `composeBom` в `libs.versions.toml`.

Обход ошибки DataStore 1.1.7 (`safeData` в `JsonPreferences.kt`): подписка во время записи теряет новое значение, потому что номер версии растёт раньше, чем записан файл. Обход можно убрать, когда на новой версии DataStore `SubscriptionDuringWriteTest` пройдёт без него.

## 2. Android SDK

### Рабочая машина с Android Studio

SDK уже стоит. Откройте папку проекта в Android Studio: она сама создаст `local.properties`. Для терминала укажите путь:

```bash
export ANDROID_HOME="$HOME/Library/Android/sdk"   # macOS
export ANDROID_HOME="$HOME/Android/Sdk"           # Linux
```

Windows, PowerShell: `$env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk"`, вместо `./gradlew` — `.\gradlew.bat`.

Если `java` в терминале не найдена, подойдёт JDK из Android Studio. На macOS:

```bash
export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
```

### Linux без Android Studio, в том числе контейнер

```bash
export ANDROID_HOME="$HOME/android-sdk"
mkdir -p "$ANDROID_HOME/cmdline-tools" && cd "$ANDROID_HOME"
curl -sS -o clt.zip https://dl.google.com/android/repository/commandlinetools-linux-17093898_latest.zip
unzip -q clt.zip -d cmdline-tools && mv cmdline-tools/cmdline-tools cmdline-tools/latest && rm clt.zip
yes | cmdline-tools/latest/bin/sdkmanager --licenses
cmdline-tools/latest/bin/sdkmanager --install "platform-tools" "platforms;android-35" "build-tools;35.0.0"
```

Нужны хосты `dl.google.com`, `repo.maven.apache.org`, `plugins.gradle.org`, `services.gradle.org`, `github.com`.

## 3. Сборка и тесты

```bash
./gradlew assembleDebug testDebugUnitTest
```

APK: `app/build/outputs/apk/debug/app-debug.apk`. Отчёты тестов: `<модуль>/build/reports/tests/testDebugUnitTest/index.html`.

Один модуль: `./gradlew :core:pip:testDebugUnitTest`.

Перед push запускайте ещё `./gradlew lintDebug`. Модульные тесты идут на обычной Java и не видят вызовов, которых нет в Android 10–12: так лаунчер однажды падал на `BigInteger.TWO`. Lint такие вызовы находит.

Из облака Maven Central иногда отвечает `429 Too Many Requests`. Это временное ограничение: повторяйте сборку с паузой, скачанное остаётся в кеше. Помогает `--max-workers=2`. Та же причина иногда видна как `Cannot invoke "java.util.List.get(int)" because "path" is null`.

### Сборка для машины

```bash
./gradlew assembleRelease
```

**Для машины собирайте начисто:** `./gradlew clean assembleRelease --no-build-cache`. Без `clean` поведение то же, но в коде остаются лишние проверки Compose: классы из соседних файлов он проверяет во время работы.

Чистая сборка одного коммита даёт один и тот же код: проверено на двух компьютерах. Хеш всего APK для сверки не годится, он зависит от ключа подписи:

```bash
unzip -p app-release.apk 'classes*.dex' | sha256sum                  # код
unzip -p app-release.apk META-INF/version-control-info.textproto     # из какого коммита собран
```

APK: `app/build/outputs/apk/release/app-release.apk`. Compose в отладочной сборке заметно медленнее, поэтому на машину ставится эта. Отладочных команд из раздела 7 в ней нет. Сжатие кода в первой версии выключено.

Подпись:

| Есть `keystore.properties` | Ключ | Поверх чего ставится |
|---|---|---|
| нет | отладочный ключ компьютера | поверх `app-debug.apk` с того же компьютера |
| да | ключ владельца | поверх сборок с этим же ключом с любого компьютера |

Свой ключ создаётся один раз. `keytool` входит в JDK, пароли он спросит сам:

```bash
keytool -genkeypair -v -keystore "$HOME/better.jks" -alias better -keyalg RSA -keysize 4096 -validity 10000
```

Затем в корне проекта создайте файл `keystore.properties`:

```properties
storeFile=/полный/путь/better.jks
storePassword=…
keyAlias=better
keyPassword=…
```

Файл с паролями и ключ в репозиторий не попадают, они указаны в `.gitignore`. Храните копию ключа отдельно: потерянный ключ не восстановить.

**Установка** — `tools/install.sh <адрес ГУ>:5555`, подробно в `docs/SETUP_ADB.md`, раздел 2. Передавать сборку нужно папкой `app/build/outputs/apk/release` целиком: рядом с APK лежат профили, по которым система готовит код при установке.

| Файл | Для чего |
|---|---|
| `app-release.apk` | приложение |
| `baselineProfiles/0/app-release.dm` | профиль для Android 12 и новее |
| `baselineProfiles/1/app-release.dm` | профиль для Android 9–11 |

Сборка создаёт профили сама. Сейчас в них только библиотеки, прежде всего Compose. Имя профиля должно совпадать с именем APK, иначе система его не заметит. При обычном `adb install` код остаётся неподготовленным: система проверяет классы приложения при каждом запуске, это до 68 % работы главного потока на старте.

| Состояние | Код | Откуда |
|---|---|---|
| `speed-profile`, `install-dm` | 14 МБ и образ классов | установка с профилем |
| `speed`, `cmdline` | 53 МБ | команда `compile -m speed`, запасной путь |
| `verify` | не подготовлен | обычная установка |

Проверить: `tools/device-report.sh`, строка «компиляция», или напрямую:

```bash
adb shell dumpsys package dexopt | grep -A3 "\[dev.better.launcher\]"
```

**Смена ключа требует переустановки.** Система не ставит сборку с другим ключом поверх прежней. Нужно `adb uninstall dev.better.launcher`, при этом настройки better стираются. Поэтому свой ключ лучше создать до первой установки на машину.

### Собрать кандидата

На машину ставится проверенный коммит, а не последний. Какой именно и с какой контрольной суммой, написано в шапке `docs/TEST-REPORT.md`. Пример для `a7a02eb`, команды из папки проекта:

```bash
git clone "$(git remote get-url origin)" ../better-a7a02eb
cp local.properties keystore.properties ../better-a7a02eb/
cd ../better-a7a02eb
git checkout a7a02eb
./gradlew clean assembleRelease --no-build-cache
unzip -p app/build/outputs/apk/release/app-release.apk 'classes*.dex' | shasum -a 256
```

1. Кандидат собирается в соседней папке, основной проект не меняется. Нужен именно клон: из `git worktree` номер коммита в APK не попадает.
2. Два файла настроек в репозиторий не входят, поэтому копируются. Если какого-то нет, `cp` об этом скажет, это не ошибка. Без `keystore.properties` сборка подпишется отладочным ключом и не встанет поверх сборки с вашим.
3. Последняя команда печатает сумму кода. Для `a7a02eb` она `d46bf25b53f972bfb6ed000d1b355a54000ae95802d8b78f033e4aadc2761543`. Другая — это не тот код, ставить нельзя.

Установка, из основного проекта: у кандидата своего `install.sh` может не быть.

```bash
cd ../better
tools/install.sh <адрес ГУ>:5555 ../better-a7a02eb
```

Скрипт напишет, какой коммит ставит: `сборка a7a02eb`. Папку кандидата потом можно просто удалить.

## 4. Эмулятор под экран DiLink

Экран 1920 × 1080, плотность 1.5 (240 dpi), альбомная ориентация. API 32 соответствует Android 12, API 30 — Android 11.

`ABI`: `arm64-v8a` на Mac с Apple Silicon, `x86_64` на Intel и AMD.

```bash
ABI=arm64-v8a
TOOLS="$ANDROID_HOME/cmdline-tools/latest/bin"
"$TOOLS/sdkmanager" --install emulator "system-images;android-32;google_apis;$ABI"
echo no | "$TOOLS/avdmanager" create avd -n better_dilink -k "system-images;android-32;google_apis;$ABI"

cat >> "$HOME/.android/avd/better_dilink.avd/config.ini" <<CONF
hw.lcd.width=1920
hw.lcd.height=1080
hw.lcd.density=240
hw.initialOrientation=landscape
hw.keyboard=yes
CONF

"$ANDROID_HOME/emulator/emulator" -avd better_dilink -no-snapshot
```

Если папки `cmdline-tools` нет, поставьте её в Android Studio: Settings → Languages & Frameworks → Android SDK → SDK Tools → Android SDK Command-line Tools. Эмулятор с теми же параметрами можно создать и в Device Manager.

Проверка: `adb shell wm size` показывает `1920x1080`, `adb shell wm density` — `240`. Если значения другие:

```bash
adb shell wm size 1920x1080 && adb shell wm density 240
```

## 5. Установка и запуск

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell am start -n dev.better.launcher/.MainActivity
```

Назначить домашним экраном и вернуть прежний:

```bash
adb shell cmd package resolve-activity --brief -c android.intent.category.HOME   # записать прежний
adb shell cmd package set-home-activity dev.better.launcher/.MainActivity
adb shell cmd package set-home-activity <прежний компонент>
```

## 6. Сценарии Mock

Данные машины — заглушка. Сценарий выбирается в настройках или при запуске отладочной сборки и сохраняется:

```bash
adb shell am start -n dev.better.launcher/.MainActivity --es scenario charging
```

| Ключ | Что показывает |
|---|---|
| `normal` | 62 %, всё закрыто |
| `charging` | Быстрая зарядка, 47 кВт, 24 минуты до 80 % |
| `low_battery` | 14 %, ниже порога |
| `door_open` | Открыты дверь водителя и багажник |
| `low_tyre` | Заднее правое колесо 1,8 бар |
| `no_data` | Машина не отвечает |
| `stale` | Показания десятиминутной давности |

## 7. Слоты с настоящими приложениями

По умолчанию работает Mock. Настоящие слоты включает режим канала `local_adb`: лаунчер подключается к отладчику этого же устройства, `127.0.0.1:5555`. На эмуляторе с Android 12 этот порт открыт сразу, путь тот же, что на машине. На Android 11 его открывает отдельная команда, она ниже.

Отладочная сборка принимает команды через приёмник, доступный только `adb shell`:

```bash
R=dev.better.launcher/dev.better.core.data.debug.DebugCommandReceiver

# экран с двумя слотами без интерфейса лаунчера
adb shell am start -n dev.better.launcher/dev.better.core.data.debug.SlotDebugActivity
# включить настоящий канал, процесс перезапустится сам; откройте экран ещё раз
adb shell am broadcast -n $R --es shell local_adb
# приложения в слоты
adb shell am broadcast -n $R --es slot A --es app com.android.settings/.Settings
adb shell am broadcast -n $R --es slot B --es app com.android.deskclock/.DeskClock
```

| Параметр | Значения |
|---|---|
| `--es slot A --es do …` | `restart`, `retry`, `back`, `expand`, `system`, `clear`, `widgets`, `app` |
| `--es slot A --es scale` | от `0.75` до `1.25` |
| `--es layout` | `swap`, `1:2`, `1:1`, `2:1`, `collapse` |
| `--es scenario` | ключи из раздела 6 |
| `--es media` | `play`, `next`, `previous` или пакет: касание источника в музыкальном виджете |
| `--es music` | вид виджета на Mock: `playing`, `paused`, `no_artwork`, `live`, `buffering`, `starting`, `switching`, `failed`, `returned`, `idle`, `no_channel`, `no_access`, `no_players` |
| `--es resume` | `on`, `off`: «Играть после сна» |
| `--es launch` | компонент: открыть приложение на весь экран, как из каталога |
| `--es wifi` | `on`, `off` |
| `--es grant` | `home`, `location`, `media` |
| `--es shell` | `mock`, `local_adb` |
| `--es car` | `mock`, `dilink5` |
| `--es probe` | `wireless`: подключение к порту беспроводной отладки, порт 5555 не трогает |

Каждая команда печатает состояние: `adb logcat -s BetterDebug BetterAdb BetterSlots BetterHelper`.

### Музыка без настоящих плееров

YouTube Music и Яндекс Музыки на образах нет. `make-player.sh` собирает и ставит две беззвучные замены с теми же именами пакетов. Скрипт работает только с эмулятором: на машине он заменил бы настоящее приложение.

```bash
ADB_SERIAL=emulator-5554 tools/qa/make-player.sh
adb shell am broadcast -n $R --es grant media
adb shell am broadcast -n $R --es slot B --es app com.google.android.apps.youtube.music/dev.better.qa.player.MainActivity
```

| Замена | Поведение |
|---|---|
| YouTube Music | упрямая: чужих к своей службе не пускает, сессия видна только после первого «играть» |
| Яндекс Музыка | обычная |

Что делает плеер: `adb logcat -s QaPlayer`. Чтобы оба перестали отвечать на «играть»: `adb shell setprop log.tag.QaSilent DEBUG`, обратно `INFO`. Только один: `log.tag.QaSilent.ru.yandex.music`. Замолкать без видимого экрана, как версия без подписки: `log.tag.QaNeedsScreen`. Отвечать на команды через 14 с, позже предела: `log.tag.QaSlow.ru.yandex.music`.

Помехи самого эмулятора:

- `settings put global hide_error_dialogs 1` прячет системные окна об ошибках. Зависший процесс при этом завершается молча.
- На API 32 телефония образа падает по кругу и грузит процессор. `pm disable` до перезагрузки не помогает, останавливает её `adb shell 'su 0 kill -STOP $(pidof libgoldfish-rild)'`.

Если порт закрыт (`PORT_CLOSED` в журнале): `adb tcpip 5555`. На образах с Google API при первом подключении появится запрос отладки, подтвердите его на экране эмулятора.

На образе Android 11 отладчик работает через внутренний канал эмулятора, `adb tcpip` порт не открывает. Вместо него направьте порт к тому же отладчику через компьютер, то же делает `tools/qa/adb-bridge.sh`. Число справа — порт эмулятора на компьютере, для `emulator-5554` это 5555. После перезапуска эмулятора команду повторяют.

```bash
adb reverse tcp:5555 tcp:5555
```

Одиночный сбой лаунчер обрабатывает сам, системного окна не будет. Ищите его по метке `BetterCrash` или в файле:

```bash
adb shell cat /sdcard/Android/data/dev.better.launcher/files/crash.txt
```

Сон DiLink, при котором лаунчер останавливают принудительно, повторяется так:

```bash
adb shell am force-stop dev.better.launcher
adb shell am start -n dev.better.launcher/.MainActivity
```

### Данные машины на эмуляторе

В отладочной сборке есть имитация службы `autoservice`: отвечает теми же словами, что машина, через настоящий Binder. Значения лежат в файле, его можно менять на ходу. Нужен образ `default`, где есть `su`.

```bash
printf 'POWER_STATE 2\nGEAR 1\nSPEED 0f\nSOC 62f\nRANGE_KM 248\nDOOR_FL 1\nDOOR_FR 0\nDOOR_RL 0\nDOOR_RR 0\n' > car.txt
adb push car.txt /data/local/tmp/car.txt
APK=$(adb shell pm path dev.better.launcher | cut -d: -f2)
# только на эмуляторе: чистый Android не пускает shell к незнакомой службе
adb shell su 0 setenforce 0
adb shell "su 0 sh -c 'CLASSPATH=$APK exec app_process /system/bin dev.better.core.vehicle.debug.FakeAutoservice /data/local/tmp/car.txt'" &
adb shell am broadcast -n $R --es car dilink5
adb logcat -s BetterVehicle BetterDebug
```

Имена сигналов — в `core/vehicle/.../dilink5/Signal.kt`, полный пример — `core/vehicle/src/test/resources/dilink5/parked-and-charging.rec`. Вещественные значения пишутся с буквой `f`. Служба живёт, пока открыта команда; `adb root` и `adb unroot` её останавливают.

### Эмулятор без аппаратной виртуализации

Так слоты проверялись в облачном контейнере: 4 ядра, 15 ГБ памяти, `/dev/kvm` нет. Эмулятор 37.3.10 без ускорения не запускается, пока его не попросить явно.

```bash
export ANDROID_HOME="$HOME/android-sdk" ANDROID_AVD_HOME="$HOME/avd"
mkdir -p "$ANDROID_AVD_HOME"
TOOLS="$ANDROID_HOME/cmdline-tools/latest/bin"
"$TOOLS/sdkmanager" --install emulator "system-images;android-32;default;x86_64"
echo no | "$TOOLS/avdmanager" create avd -n better_dilink -k "system-images;android-32;default;x86_64"

cat >> "$ANDROID_AVD_HOME/better_dilink.avd/config.ini" <<CONF
hw.lcd.width=1920
hw.lcd.height=1080
hw.lcd.density=240
hw.initialOrientation=landscape
hw.keyboard=yes
hw.ramSize=4096
hw.cpu.ncore=3
hw.audioInput=no
hw.audioOutput=no
hw.camera.back=none
hw.camera.front=none
CONF

ANDROID_I_WANT_MY_TCG=yes nice -n 10 "$ANDROID_HOME/emulator/emulator" -avd better_dilink \
  -no-window -no-audio -no-boot-anim -no-snapshot -gpu swiftshader_indirect -accel off -no-metrics
```

| Шаг | Сколько занял |
|---|---|
| Загрузка эмулятора и образа | около 2 минут, 5 ГБ на диске |
| До ответа `adb` | 2 минуты |
| До `getprop sys.boot_completed` = 1 | около 9 минут |
| Установка APK | 20 с |
| Первый запуск экрана | 15–25 с |
| Слоты после запуска лаунчера | 30–40 с, на обычной машине это секунды |

Сразу после загрузки выключите то, что мешает снимкам:

```bash
adb shell settings put global hide_error_dialogs 1        # падает телефония самого образа
adb shell settings put global window_animation_scale 0
adb shell settings put global transition_animation_scale 0
```

После касания ждите 5–10 секунд до снимка: `adb exec-out screencap -p > shot.png`. Остановить: `adb emu kill`.

## 8. Модули

| Модуль | Содержимое | Кто ведёт |
|---|---|---|
| `:app` | Экран, настройки, `Application` | фронт |
| `:core:design` | Токены, тема, компоненты | фронт |
| `:core:data` | Настройки, погода, станции, сети, приложения, сборка `BackendServices` | бэкенд |
| `:core:shell` | Привилегированный канал | бэкенд |
| `:core:vehicle` | Состояние машины, расчёты заряда, команды | бэкенд |
| `:core:pip` | Слоты | бэкенд |
| `:core:cluster` | Приборка, заглушка до Этапа 4 | бэкенд |

`:core:data` добавлен к списку из раздела 1.1 спецификации: слой данных отделён от экрана, чтобы `:app` оставался у фронта.

## 9. Контракты для интерфейса

Всё приходит из `BackendServices`: в приложении это `BetterApp.backend`, в превью и тестах — `BackendServices.mock(scope, clock)` без `Context`.

| Поле | Контракт | Что даёт |
|---|---|---|
| `settings` | `core/data/.../settings/SettingsRepository.kt`, модель в `LauncherSettings.kt` | Тема, вариант, акцент, меню, вкладки «Машины», порог заряда, ярлыки, избранные станции |
| `vehicle` | `core/vehicle/.../VehicleDataRepository.kt`, модель в `model/VehicleState.kt` | Состояние машины, команды, их доступность |
| `slots` | `core/pip/.../SlotController.kt`, модель в `SlotModel.kt` | Состояния слотов, пропорции, обмен, запуск. Живая картинка — `SlotSurfaceView` |
| `stations` | `core/data/.../stations/StationsRepository.kt` | Станции по расстоянию, ближайшая свободная, маршрут |
| `weather` | `core/data/.../weather/WeatherRepository.kt` | Погода сейчас и на три дня |
| `connectivity` | `core/data/.../connectivity/ConnectivityRepository.kt` | Wi-Fi и Bluetooth |
| `media` | `core/data/.../media/MediaRepository.kt` | Текущий плеер и управление им |
| `access` | `core/data/.../access/AccessRepository.kt` | Домашний экран, геопозиция, доступ к плееру и их выдача |
| `apps` | `core/data/.../apps/InstalledAppsRepository.kt` | Список приложений, запуск |
| `shell` | `core/shell/.../ShellCommandExecutor.kt` | Состояние канала для раздела «Доступ» |
| `mock` | `MockControls` в `BackendServices.kt` | Сценарии и сбои заглушек |
| `restartRequired`, `restart()` | `BackendServices.kt` | Режим канала меняется только после перезапуска процесса |

Чистые функции: `ChargeCalculator.summary()` — числа и вывод страницы «Заряд», `VehicleState.alerts()` — предупреждения для меню и «Сводки», `MockVehicleStates.of()` — неподвижные снимки состояния.

Правила:

- `Reading.Unavailable` — данных нет, причина внутри. `Reading.Value.isStale` — данные есть, но устарели. Следить за временем интерфейсу не нужно.
- `Reading.Value.at` меняется раз в секунду. В Compose передавайте само значение, а не `Reading` целиком.
- Плитки вкладки «Действия» показываются только при `CommandAvailability.ALLOWED`. Пока `send()` не вернулась, плитка в ожидании.
- `SlotState.Running.display == null` означает Mock: живой картинки нет, слот рисует заглушку.
