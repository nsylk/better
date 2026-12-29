# better — спецификация

Kotlin + Jetpack Compose, minSdk 29, targetSdk 33, ландшафт 1920×1080.
Статус: черновик на согласование. Основания: [03-research.md](03-research.md), [04-design-references.md](04-design-references.md).

## 0. Допущения, которые нужно проверить на машине

Открытые проекты описывают DiLink 5.0 на других моделях и расходятся в базовых фактах. До Этапа 2 нужен замер на конкретном ГУ.

| Что проверить | Как | Что известно по другим машинам | На что влияет |
|---|---|---|---|
| Версия Android | `getprop ro.build.version.sdk` | Android 11 (Sealion 7, Shark 6) и Android 12 (Song L, Leopard 3) | Фолбэк в split, скрытие баров |
| Платформа | `getprop ro.vehicle.type` | Ожидается `Di5.0_*`. Надпись «DiLink 5.0 UI» бывает на платформе DiLink 100 | Путь к телеметрии |
| Размер и плотность | `wm size`, `wm density` | 1920×1080, плотность 1.5 | Сетка, DPI виртуальных дисплеев |
| Область приложения | скриншот в immersive | 1920×990; штатные полосы 56 dp сверху и 64 dp снизу | Выбор раскладки А или Б |
| Включение ADB | инженерное меню | Выключен по умолчанию | Всё, что требует привилегий |
| ADB после перезагрузки | `adb connect` после холодного старта | На прошивках «2606» порт закрывается | Процедура восстановления |
| Остановка при сне | `dumpsys package <pkg>` после стоянки | Сторонние приложения принудительно останавливаются | Восстановление слотов |
| OEM SDK | `pm path com.byd.data.collect` | Есть на Sealion 7 | Источник классов `bydauto` |
| Смена HOME | `cmd package set-home-activity`, перезагрузка | Работает на Shark 6; после задней камеры система возвращает штатный экран | Роль домашнего экрана |

Результаты фиксируются в `docs/DEVICE.md`. Это предлагаемый Этап 0, см. раздел 13.

## 1. Архитектура

### 1.1 Модули

| Модуль | Содержимое | Зависимости |
|---|---|---|
| `:app` | `MainActivity`, экран рабочего стола, бары, виджеты, ярлыки, настройки | все ниже |
| `:core:design` | Токены, тема, базовые компоненты, `LayoutConfig` | Compose |
| `:core:shell` | `ShellCommandExecutor`, бэкенды, типизированные команды | корутины |
| `:core:vehicle` | `VehicleDataRepository`, модель, источники, таблица сигналов | `:core:shell` |
| `:core:pip` | Движок слотов: `VirtualDisplay`, запуск, ввод, восстановление | `:core:shell` |

DI ручной, через контейнер в `Application`. Состояние экранов в `ViewModel` и `StateFlow`.

### 1.2 Стек

Kotlin 2.x, AGP 8.x, JDK 17, compileSdk 35, Compose BOM + Material 3, DataStore Preferences, kotlinx.serialization, OkHttp, Coil 3 (`coil-compose`, `coil-svg`), dadb.

### 1.3 Потоки данных

```
OEM SDK / shell-хелпер ─► VehicleDataRepository ─► StateFlow<VehicleState> ─► навбар, виджет телеметрии
BroadcastReceiver, ConnectivityManager, BluetoothAdapter ─► ConnectivityRepository ─► статус-бар
ShellCommandExecutor ◄─ команды из репозиториев и движка слотов (UI напрямую его не вызывает)
DataStore ─► SettingsRepository ─► раскладка, слоты, ярлыки, тема
```

## 2. Система и полноэкранный режим

1. `MainActivity`: `MAIN` + `HOME` + `DEFAULT` + `LAUNCHER`, `launchMode="singleTask"`, `screenOrientation="landscape"`, `configChanges` покрывает смену размера и ночного режима.
2. Immersive: `WindowCompat.setDecorFitsSystemWindows(window, false)`, `hide(systemBars())`, `BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE`. Повторное применение в `onWindowFocusChanged` и `onResume`.
3. `LayoutConfig` в `:core:design`:

| Константа | По умолчанию | Назначение |
|---|---|---|
| `statusBarHeight` | 56 dp | Высота своего статус-бара |
| `navBarHeight` | 88 dp | Высота своего навбара |
| `systemTopReserve` | 0 dp, запасное 56 dp | Отступ, если штатная верхняя полоса не скрылась |
| `systemBottomReserve` | 0 dp, запасное 64 dp | Отступ, если штатная панель климата не скрылась |
| `gutter` | 12 dp | Промежуток между блоками |
| `widgetRailWidth` | 22 % ширины | Колонка виджетов |
| `slotRatio` | 2:1 | Пропорция слотов A:B |
| `barLayout` | `Horizontal` | Вариант А или Б из дизайн-референсов |

Резервы редактируются в настройках без пересборки. На Android 11 и новее `wm overscan` и `policy_control` удалены, скрыть штатные полосы в обход Insets API нельзя. Если полосы остаются, по высоте теряется около 180 px, и предпочтительным становится вариант Б с вертикальной панелью.

4. Живучесть:
   - исключение из оптимизации батареи: запрос `ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` и `cmd deviceidle whitelist +<pkg>`;
   - ручной шаг в настройках DiLink: «Disable background Apps» выключить для better;
   - `BootReceiver` (`BOOT_COMPLETED`, `QUICKBOOT_POWERON`) поднимает shell-канал и хелперы;
   - **каждое пробуждение считается холодным стартом.** На DiLink 5.0 сторонние приложения принудительно останавливаются при сне и не получают событий загрузки и включения экрана. Расчёт на то, что система сама запускает домашний экран. Если better не назначен HOME, восстановление начнётся только при ручном запуске;
   - восстановление слотов описано в разделе 5.5.

## 3. ShellCommandExecutor

Привилегированный канал нужен не только для Wi-Fi и Bluetooth. На нём держатся слоты (запуск чужих приложений на виртуальном дисплее и инъекция касаний), выдача разрешений и запись климата. Без него слоты не работают. Это главная зависимость проекта.

### 3.1 Контракт

```kotlin
interface ShellCommandExecutor {
    val state: StateFlow<ShellState>          // Unavailable, NeedsAuthorization, Ready(backend)
    suspend fun exec(command: ShellCommand): ShellResult
}

sealed interface ShellCommand {              // только типизированные команды, без сырых строк из UI
    data class SetWifi(val enabled: Boolean) : ShellCommand
    data class SetBluetooth(val enabled: Boolean) : ShellCommand
    data class GrantPermission(val permission: String) : ShellCommand
    data class StartOnDisplay(val component: ComponentName, val displayId: Int) : ShellCommand
    data class StartHelper(val mainClass: String, val args: List<String>) : ShellCommand
    data object ToggleNativeSplit : ShellCommand
    // расширение: второй экран, приборка
}
```

### 3.2 Бэкенды

| Бэкенд | Назначение | Примечание |
|---|---|---|
| `MockShellBackend` | Эмулятор и превью | Имитирует задержку и меняет состояние в `ConnectivityRepository` |
| `LocalAdbBackend` | Основной | dadb к `127.0.0.1:5555`, RSA-ключ в приватном хранилище. Первый запуск требует подтвердить диалог отладки на экране ГУ |
| `ShizukuBackend` | Запасной, позже | Используется в arter97/BYDSplit на Android 10. На DiLink 5.0 не подтверждён |

### 3.3 Команды

| Действие | Основная | Запасная |
|---|---|---|
| Wi-Fi | `svc wifi enable\|disable` | `cmd wifi set-wifi-enabled enabled\|disabled` |
| Bluetooth | `svc bluetooth enable\|disable` | `cmd bluetooth_manager enable\|disable` |
| Хелпер | `CLASSPATH=<apk> app_process /system/bin <MainClass> <args>` | — |
| Штатный split | `am broadcast -a byd.intent.action.toggleSplitScreen` | — |

В открытых проектах для DiLink переключение Wi-Fi и Bluetooth через `svc` не встречается. Команды проверяются на машине на Этапе 3.

### 3.4 Hidden API

Сначала исключение внутри процесса (`VMRuntime.setHiddenApiExemptions` или библиотека HiddenApiBypass): оно не меняет глобальные настройки и не сбрасывается при перезагрузке. Если его недостаточно для вызовов OEM SDK, применяется глобальная настройка `hidden_api_blacklist_exemptions 'Lcom/ts/,Ldalvik/system/'` при каждом старте. Код в хелперах под `app_process` ограничениям не подчиняется.

### 3.5 Требования

- Аргументы команд проверяются по шаблонам (имя пакета, компонент, displayId).
- Хелпер ввода слушает только loopback, токен генерируется на сессию.
- Самовосстановление: при старте проверка `127.0.0.1:5555`. Если порт закрыт после перезагрузки, включается беспроводная отладка (нужен `WRITE_SECURE_SETTINGS` и подключённый Wi-Fi), затем `tcpip:5555` по TLS. Реализации в референсах под GPL-3.0 и некоммерческой лицензией, пишется заново.
- Результат команды Wi-Fi или Bluetooth не считается новым состоянием. Состояние приходит из системных источников (раздел 4).

## 4. Статус-бар

| Элемент | Источник | Поведение |
|---|---|---|
| Часы, дата | `ACTION_TIME_TICK`, локаль системы | Формат 24 ч |
| Связь, интернет | `ConnectivityManager.NetworkCallback`, `NET_CAPABILITY_VALIDATED` | Тип сети и признак «есть интернет» |
| Wi-Fi | `WifiManager.WIFI_STATE_CHANGED_ACTION` | Тап отправляет `SetWifi`, иконка в ожидании до события, таймаут 5 с, затем возврат и сообщение |
| Bluetooth | `BluetoothAdapter.ACTION_STATE_CHANGED` | То же. На API 31+ нужен `BLUETOOTH_CONNECT` |
| SoC, t° за бортом | `VehicleDataRepository` | Только чтение |

## 5. Рабочий стол и слоты (AppPipSlot)

Два интерактивных окна на виртуальных дисплеях внутри домашнего экрана в открытых проектах не встречаются. BYD-Split встраивает одно приложение и служит образцом механики.

### 5.1 Механика

1. `DisplayManager.createVirtualDisplay(name, w, h, dpi, surface, OWN_CONTENT_ONLY | PRESENTATION | SUPPORTS_TOUCH)`. Поверхность берётся из `SurfaceView` внутри слота. Дисплей создаёт само приложение.
2. Запуск чужого приложения на таком дисплее обычному приложению запрещён. Запуск идёт через shell: `am start --display <id> -f 0x10210000 -n <component>`.
3. Сначала попытка восстановления: если задача приложения уже существует, она переносится на нужный дисплей (`IActivityTaskManager.moveRootTaskToDisplay` из хелпера). Новый экземпляр запускается только при отсутствии задачи.
4. Во время запуска хелпер слушает `ITaskStackListener`: часть приложений открывается на дисплее 0 вопреки `--display`, такие задачи сразу переносятся.
5. Касания: слот перехватывает `MotionEvent` и отправляет их демону под UID shell. Демон вызывает `InputManager.injectInputEvent` с `setDisplayId`. Из процесса приложения инъекция невозможна, она требует подписи платформы. Мультитач до 10 указателей, события MOVE объединяются, частота не выше 60 Гц.

### 5.2 Координаты и DPI

- Размер виртуального дисплея равен размеру слота в пикселях, `densityDpi` берётся от основного экрана. Координаты совпадают 1:1, масштаб интерфейса приложения такой же, как на полном экране.
- Масштаб слота `s` (0.75–1.25, по умолчанию 1.0) нужен приложениям, которым тесно в малом слоте. Дисплей создаётся размером `slot / s`, координаты пересчитываются `x_vd = x_view / s`, `y_vd = y_view / s` с округлением и ограничением границами дисплея.
- Пропорции: пресеты 2:1, 1:2, 1:1 и замена сторон. Граница при перетаскивании прилипает к пресетам. После отпускания вызывается `VirtualDisplay.resize(w, h, dpi)`, дисплей не пересоздаётся.
- Пересчёт покрывается модульными тестами.

### 5.3 Состояния слота

`Empty → Starting → Running → Lost → Restoring → Running`, отдельная ветка `Fallback`.
`Empty` показывает выбор приложения, `Lost` и ошибка показывают причину и кнопку повтора.

### 5.4 Контролы

| Контрол | Действие |
|---|---|
| Назад | Клавиша BACK на дисплей слота. В исходном списке его нет, но системная кнопка «назад» относится к дисплею 0 |
| Перезапуск | Закрыть задачу и запустить заново |
| Смена приложения | Список установленных приложений, выбор сохраняется в DataStore |
| На весь экран | Слот занимает рабочую область, дисплей меняет размер, приложение не перезапускается |
| Открыть в системе | Перенос задачи на дисплей 0 или фолбэк из раздела 5.7 |

Контролы появляются по тапу на заголовок слота и скрываются через 4 с.

### 5.5 Восстановление

- Виртуальные дисплеи принадлежат объекту уровня приложения, а не Activity. При уходе по Home поверхность отсоединяется (`setSurface(null)`), при возврате подключается новая.
- После сна процесс, скорее всего, остановлен. Дисплеи и хелперы создаются заново, приложения запускаются по сохранённой конфигурации. Состояние внутри приложений (открытый экран, позиция в плейлисте) при этом не гарантируется.
- Если процесс пережил сон, дисплей существует, а задачи на нём может не быть. Признак «нужно восстановление» снимается только после успешного ответа хелпера.
- Каждая команда запуска привязана к поколению активности. Команда, отменённая перед сном, после пробуждения не исполняется.
- Одна повторная попытка через 350 мс. Постоянного watchdog нет.
- Порядок после старта: shell-канал, хелперы, слот A, слот B.
- После закрытия задней камеры система показывает штатный домашний экран. Возврат в better нужно проверить на машине.

### 5.6 Известные ограничения виртуальных дисплеев

| Ограничение | Решение |
|---|---|
| Клавиатура открывается на основном дисплее или не открывается | Для ввода текста использовать «Открыть в системе» |
| `FLAG_SECURE` и DRM-видео дают чёрный кадр | Фолбэк |
| Часть приложений не поддерживает малый размер или вторичный дисплей | Масштаб слота, затем фолбэк |
| Камеры и парковочные оверлеи забирают поверхность | Повторное подключение поверхности при возврате |

### 5.7 Фолбэк

Порядок попыток для приложения, которое не работает в слоте:

1. Штатный split DiLink 5.0: запуск приложения и интент `byd.intent.action.toggleSplitScreen`. В BYDMate отмечен как проверенный на машине, деление 50/50, вторую панель заполняет системный выбор.
2. Системный split Android: `ActivityOptions.setLaunchWindowingMode(3)` и `FLAG_ACTIVITY_LAUNCH_ADJACENT`. Используется в SharkOS-CE на Android 11.
3. Запуск на весь экран.

Freeform-окна (BYDMate, Pano, BYD-autoSplit) не планируются: требуют `enable_freeform_support` и перезагрузки, на части прошивок флаг игнорируется, на Android 10 известен сбой `system_server` при касании рамки окна.

Режим выбирается для каждого приложения отдельно и запоминается.

## 6. Навбар и климат

| Тоггл | Символьное имя | Запись |
|---|---|---|
| A/C | `AC_COMPRESSOR_MODE` | `AC_COMPRESSOR_MODE_SET` или `setAcCompressorMode` |
| Рециркуляция | `AC_CYCLE_MODE` | `AC_CYCLE_MODE_SET` или `setAcCycleMode` |
| Обдув лобового | `AC_DEFROST_FRONT_STATE` | `AC_DEFROST_FRONT_STATE_SET` или `setAcDefrostState(1, v)` |
| Обогрев заднего | `AC_DEFROST_REAR_STATE` | `AC_DEFROST_REAR_STATE_SET` или `setAcDefrostState(2, v)` |

Правила доступа:

1. Идентификаторы ищутся по символьному имени в `BYDAutoFeatureIds$Ac` во время работы. Числовые значения зависят от прошивки и протокола шины.
2. Кодировки значений хранятся в таблице сигналов `signals.json`, которую можно переопределить без пересборки. Пример расхождения: рециркуляция кодируется как 1/0 в BYDMate и как 2/1 в SharkOS-CE.
3. Значения `65535`, `-10011`, `-10013` означают «нет данных» и не показываются как состояние.
4. Запись идёт одним пакетом `setIntArray` вместе с `AC_CTRL_SOURCE_SET`. Команды, отправленные подряд по одной, шина отбрасывает.
5. До первой записи на машине каждая команда проверяется вручную на стоящем автомобиле.

Поведение тоггла:

1. Вид определяется только `VehicleState.climate`.
2. Тап отправляет команду и переводит элемент в ожидание.
3. Подтверждением считается совпадение значения из машины. Нет подтверждения за 2.5 с: возврат к фактическому значению и короткое сообщение.
4. Данные старше 5 с показываются как недоступные, тоггл отключён.
5. Быстрые повторные нажатия объединяются до последнего значения.

Состав навбара: климат и температура со стороны водителя, ярлыки в центре, «домой» и список приложений с другой стороны. Порядок ярлыков меняется долгим нажатием и перетаскиванием. Тап по температуре открывает штатное приложение климата.

## 7. VehicleDataRepository

```kotlin
interface VehicleDataRepository {
    val state: StateFlow<VehicleState>
    val source: StateFlow<VehicleSource>                  // Mock | DiLink5
    suspend fun setSource(source: VehicleSource)
    suspend fun send(command: ClimateCommand): CommandResult
}

data class VehicleState(
    val battery: Reading<Battery>,       // socPercent, rangeKm
    val tyres: Reading<Tyres>,           // давление по четырём колёсам, температура при наличии
    val doors: Reading<Doors>,           // четыре двери, багажник, капот
    val climate: Reading<Climate>,       // acOn, recirculation, frontDefrost, rearDefrost, tempDriver
    val outsideTempC: Reading<Float>,
)
sealed interface Reading<out T> { data class Value<T>(val value: T, val at: Instant) : Reading<T>; data object Unavailable : Reading<Nothing> }
```

### 7.1 Источники

| Источник | Устройство |
|---|---|
| `MockVehicleSource` | Правдоподобные значения, задержка команд и внешние изменения климата (имитация шторки и голоса) для проверки синхронизации |
| `DiLink5VehicleSource` | Реальные данные, транспорт выбирается по результатам Этапа 0 |

Переключатель Mock / DiLink 5 Real Data находится в настройках и хранится в DataStore. В debug-сборке на эмуляторе по умолчанию Mock. В интерфейсе виден бейдж источника.

### 7.2 Транспорты для DiLink 5

Проекты расходятся в том, что доступно обычному приложению, поэтому транспорт скрыт за интерфейсом и выбирается пробой при старте.

| Транспорт | Как работает | Подтверждено | Доставка состояния |
|---|---|---|---|
| OEM SDK в процессе | dex из `com.byd.data.collect` добавляется в загрузчик классов; `pm grant BYDAUTO_*`; исключение hidden API | byd-trip-stats, Sealion 7, чтение | Типизированные слушатели `AbsBYDAuto*Listener` |
| `autoservice` из shell | `app_process`-хелпер, транзакции get и set по паре (устройство, идентификатор) | BYDMate, BYD-Split, чтение и запись | Слушатели в хелпере или опрос 1 Гц |
| `CarAdapterService` | привязка к `com.ts.appservice.caradapter`, адаптеры `hvac`, `body`, `general` | SharkOS-CE, Shark 6 | Опрос |

Порядок выбора доставки: слушатели в процессе, слушатели в хелпере, опрос раз в секунду. Запись всегда подтверждается чтением.

Особенности:

1. Геттеры возвращают 0, пока не зарегистрирован слушатель.
2. Вариант слушателя через `Proxy` событий не получает.
3. Сигнатуры отличаются от DiLink 3 (пробег `float` вместо `int`).
4. Класс `BYDAutoAudioDevice` загружать нельзя: по данным SharkOS-CE это роняет приложение.
5. В репозитории лежат только заглушки сигнатур для компиляции. OEM-код не копируется.

### 7.3 Соответствие полей

| Поле | Источник | Статус в референсах |
|---|---|---|
| SoC | `STATISTIC_ELEC_PERCENTAGE`, `getElecPercentageValue` | подтверждено на Sealion 7 и Leopard 3 |
| Запас хода | `STATISTIC_ELEC_DRIVING_RANGE` | подтверждено |
| Давление в шинах | `TYRE_PRESSURE_VALUE_*`, запасной путь `INSTRUMENT_2IN1_*_TYRE_PRESSURE` | подтверждено, единицы различаются (кПа, psi × 10) |
| Двери | `BODYWORK_*_HAND_*_DOOR`, 1 = открыта | подтверждено на DiLink 3 и Leopard 3 |
| Климат | раздел 6 | чтение подтверждено на Song L |
| t° за бортом | `BYDAutoInstrumentDevice.getOutCarTemperature` | нужен зарегистрированный слушатель |

Чтение активно, пока лаунчер виден и машина не спит.

## 8. Виджеты

Общие правила: единый контейнер карточки, состояния `Loading`, `Content`, `Stale`, `Error`, `Empty`, обновление только в foreground. Колонка виджетов имеет фиксированный набор, порядок меняется долгим нажатием.

| Виджет | Данные | Обновление | Действия |
|---|---|---|---|
| Погода | Open-Meteo `/v1/forecast`, координаты из `LocationManager` (без Google Play Services) | Кеш в DataStore на 30 минут, повторный запрос при смещении больше 10 км | Тап: обновить |
| Телеметрия | `VehicleState`: SoC, запас хода, TPMS, двери | Поток из репозитория | Тап: штатное приложение машины |
| Медиа | `MediaSessionManager.getActiveSessions` через `NotificationListenerService` | `MediaController.Callback` | Предыдущий, пауза, следующий. Тап по обложке открывает плеер |
| Зарядные станции | `ChargerProviderAdapter` | 60 с в foreground и ручное обновление | Тап по станции: `geo:` или приложение оператора |
| Стандартный виджет | `AppWidgetHost`, `appWidgetId` в DataStore | Системное | Долгое нажатие: заменить или удалить |

Особенности медиа на DiLink: экран настроек слушателя уведомлений скрыт, доступ выдаётся командой `cmd notification allow_listener`. Часть плееров отклоняет команды `MediaController`, для них запасной путь — клавиши `KEYCODE_MEDIA_*` через shell. Android Auto и CarPlay сессию не регистрируют.

### 8.1 Зарядные станции

```kotlin
data class StationStatus(
    val id: String, val operator: String, val customName: String?,
    val connectors: List<Connector>, val lastUpdated: Instant,
)
data class Connector(val type: ConnectorType, val powerKw: Float, val status: ConnectorStatus)
enum class ConnectorType { GBT_DC, GBT_AC, CCS2, TYPE2, CHADEMO }
enum class ConnectorStatus { FREE, BUSY, OFFLINE }

interface ChargerProviderAdapter {
    val operatorId: String
    suspend fun fetch(stationIds: List<String>): Result<List<StationStatus>>
    fun navigationIntent(station: StationStatus): Intent   // geo: или приложение оператора
}
```

`MockChargerProvider` возвращает 3–5 станций с меняющимися статусами. Реальные адаптеры не подключаются, в коде остаётся TODO. Словарь типов и статусов согласован с OCPI. Координаты станции добавляются в модель вместе с первым реальным адаптером.

Бейдж коннектора: тип, мощность, цвет статуса. Статус дублируется формой или подписью, а не только цветом.

### 8.2 Слот стандартного виджета

Привязка через `AppWidgetManager.bindAppWidgetIdIfAllowed`. При отказе используется системный диалог `ACTION_APPWIDGET_BIND`, а в `SETUP_ADB.md` есть `appwidget grantbind`. Один слот фиксированного размера. `AppWidgetHost` на DiLink 3 работает в ESMER-UI, на DiLink 5.0 не проверялся.

## 9. Ярлыки и иконки

```kotlin
data class ShortcutItem(
    val id: String,
    val component: ComponentName,
    val customLabel: String?,
    val iconSource: IconSource,
    val isMonochromeTint: Boolean,
)
sealed interface IconSource {
    data object SystemDefault : IconSource
    data class LocalFile(val path: String) : IconSource
    data class IconPack(val packPkg: String, val drawableName: String) : IconSource
}
```

1. Хранение: список в DataStore в виде JSON.
2. Долгое нажатие открывает меню: переименовать, выбрать картинку, выбрать из icon pack, сбросить, переключить монохром.
3. Своя картинка: `ActivityResultContracts.OpenDocument` (`image/png`, `image/webp`, `image/svg+xml`), файл копируется в `filesDir/icons/<id>.<ext>`. URI `content://` не сохраняется. Старый файл удаляется при замене и сбросе.
4. Icon pack:
   - поиск паков по интент-фильтрам `org.adw.launcher.THEMES` и `com.novalauncher.THEME`;
   - `appfilter.xml` читается из `res/xml` пака, затем из `assets`;
   - разбор элементов `<item component="ComponentInfo{pkg/cls}" drawable="name"/>`, результат кешируется по версии пака;
   - в первой версии `iconback`, `iconmask`, `iconupon` и динамический календарь не поддерживаются;
   - экран выбора показывает подходящую иконку для приложения первой, затем весь пак с поиском.
5. Загрузка через Coil 3: свои `Fetcher` для `SystemDefault` и `IconPack`, `LocalFile` штатно. Ключ кеша включает источник и версию пакета.
6. `isMonochromeTint`: `ColorFilter.tint(onSurface)`. Корректно работает для одноцветных глифов с прозрачным фоном, в меню это указано подсказкой.
7. Видимость пакетов при targetSdk 33: блок `<queries>` для `MAIN/LAUNCHER` и интентов тем.

В открытых проектах для DiLink поддержки icon pack нет, образцы логики есть в Lawnchair и Kvaesitso.

## 10. Дизайн-система

- Токены: цвет, типографика, отступы, радиусы, высоты, длительности. Компоненты не используют значения вне токенов.
- Темы: светлая и тёмная. Режимы: вслед за системой (день и ночь DiLink), вручную.
- Типографика рассчитана на чтение с 70–80 см: основное значение не меньше 28 sp, подписи не меньше 18 sp. Числа табличные, в одну строку. Эмодзи в интерфейсе не используются.
- Зона нажатия не меньше 76 dp, контраст текста не ниже 4.5:1 в обеих темах.
- Каждый экран проверяется в двух темах и на масштабах шрифта 1.0, 1.15, 1.3.
- Базовые компоненты: `BarToggle`, `WidgetCard`, `SlotFrame`, `ShortcutTile`, `StatusBadge`, `StateMessage`. Компоненты баров работают в горизонтальной и вертикальной ориентации.
- Движение: переходы до 250 мс.

## 11. Хранение

| Ключ DataStore | Содержимое |
|---|---|
| `layout` | Вариант раскладки, пропорции слотов, сторона водителя, резервы системных полос |
| `slots` | Компонент, масштаб и режим фолбэка для A и B |
| `shortcuts` | Список `ShortcutItem` |
| `weather_cache` | Ответ Open-Meteo, время, координаты |
| `favorite_stations` | Идентификаторы и пользовательские имена |
| `appwidget` | `appWidgetId`, провайдер |
| `sources` | Mock или реальные данные для машины и shell |
| `theme` | Режим темы |

## 12. SETUP_ADB.md

Файл содержит команды с пояснением, зачем каждая и как откатить.

| Группа | Команды и шаги |
|---|---|
| Подготовка | Включение ADB через инженерное меню, подтверждение ключа |
| Установка | `adb install`, `cmd package set-home-activity <component>` |
| Разрешения | `pm grant` для `WRITE_SECURE_SETTINGS`, `ACCESS_FINE_LOCATION`, `POST_NOTIFICATIONS`, `BLUETOOTH_CONNECT`, набора `BYDAUTO_*` |
| Hidden API | `settings put global hidden_api_policy 1`, `hidden_api_blacklist_exemptions` |
| Слушатель уведомлений | `cmd notification allow_listener <component>` |
| Оверлей | `appops set <pkg> SYSTEM_ALERT_WINDOW allow` |
| Виджеты | `appwidget grantbind --package <pkg> --user 0` |
| Фон | `cmd deviceidle whitelist +<pkg>`; вручную выключить «Disable background Apps» для better |
| Окна | `settings put global force_resizable_activities 1` |
| Откат | `cmd package set-home-activity com.android.launcher3/.home.MainActivity` (уточнить имя на машине), удаление исключений, `pm uninstall` |

## 13. Этапы и приёмка

| Этап | Результат | Приёмка |
|---|---|---|
| 0. Замер ГУ (предлагается добавить) | `docs/DEVICE.md` с фактами из раздела 0 | Все строки таблицы заполнены |
| 1. Каркас | Проект, тема, immersive, бары, сетка с двумя заглушками слотов, виджеты на Mock, ярлыки с иконками, `SETUP_ADB.md` | `./gradlew assembleDebug` проходит; на эмуляторе 1920×1080 работают обе темы, Mock-тогглы, редактирование ярлыков |
| 2. Слоты | Движок на виртуальных дисплеях, ввод, восстановление, фолбэк | Критерии 1, 2, 4 из видения на машине |
| 3. Машина | Телеметрия и климат DiLink 5, Wi-Fi и Bluetooth через shell | Критерий 3 из видения; расхождений со штатной шторкой нет |

Этап 1 от замера не зависит и может идти параллельно с Этапом 0.

Тесты: пересчёт координат, разбор `appfilter.xml`, кеш погоды, редьюсер состояния тоггла, машина состояний слота, декодирование таблицы сигналов. Инструментальные проверки на эмуляторе API 30 и 32.

## 14. Риски

| Риск | Оценка | Мера |
|---|---|---|
| Принудительная остановка при сне | высокая | Холодный старт как основной сценарий, роль HOME, проверка на Этапе 0 |
| ADB выключен или закрывается после перезагрузки | высокая | Процедура восстановления, режим без привилегий |
| Штатные полосы не скрываются, остаётся 1920×990 | средняя | Резервы в `LayoutConfig`, вариант Б раскладки |
| Система возвращает штатный домашний экран (задняя камера, сброс выбора HOME) | средняя | Штатный лаунчер не отключается, проверка возврата |
| Приложение не работает на виртуальном дисплее | средняя | Фолбэк на уровне приложения |
| Отличия Song Plus EV от машин из референсов | средняя | Этап 0, чтение до записи, ручная проверка каждой команды климата |
| Обновление, пока better назначен HOME, не устанавливается | низкая, отмечено в Pano | Обновление через ADB |
| Обновление прошивки меняет OEM SDK | низкая | Поиск по именам, деградация до «недоступно» |
| Лицензии референсов | — | Перенос кода только из частей под MIT и Apache-2.0 |

## 15. Вопросы на решение

1. Нужен ли Этап 0 с замером на машине до Этапа 2.
2. Раскладка: вариант А (две горизонтальные полосы, как в задании) или вариант Б (вертикальная панель у водителя). Зависит от того, скроются ли штатные полосы.
3. Пропорции слотов: пресеты с прилипанием или полностью свободная граница.
4. Сторона руля.
5. Кнопка «назад» в контролах слота (рекомендуется).
6. Лицензия собственного кода и публичность репозитория: от этого зависит, что можно заимствовать.
