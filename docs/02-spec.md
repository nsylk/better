# better — спецификация

Kotlin + Jetpack Compose, minSdk 29, targetSdk 33, ландшафт 1920×1080.
Статус: черновик на согласование. Основание: разбор референсов в [03-research.md](03-research.md).

## 0. Допущения, которые нужно проверить на машине

Референсы расходятся в базовых фактах о DiLink 5, поэтому до Этапа 2 нужен замер на конкретном ГУ.

| Что проверить | Команда | На что влияет |
|---|---|---|
| Версия Android | `getprop ro.build.version.sdk` | Референсы называют и Android 11 (Sealion 7), и Android 12 (Song L). От версии зависят фолбэк в split и скрытие баров |
| Платформа | `getprop ro.vehicle.type` | Надпись «DiLink 5.0 UI» бывает и на платформе DiLink 100, где путь к телеметрии другой. Ожидается значение `Di5.0_*` |
| Размер и плотность | `wm size`, `wm density` | Сетка, размеры слотов, DPI виртуальных дисплеев |
| ADB после перезагрузки | `adb connect <ip>:5555` после холодного старта | На новых прошивках порт закрывается, нужна процедура восстановления |
| Наличие OEM SDK | `pm path com.byd.data.collect` | Источник классов `android.hardware.bydauto.*` |
| Штатные бары | скриншот после входа в immersive | Скрывается ли нижняя панель климата DiLink |
| Смена домашнего экрана | `cmd package set-home-activity` и перезагрузка | Сохраняется ли выбор HOME |

Результаты замера фиксируются в `docs/DEVICE.md`. Это предлагаемый Этап 0, см. раздел 13.

## 1. Архитектура

### 1.1 Модули

| Модуль | Содержимое | Зависимости |
|---|---|---|
| `:app` | `MainActivity`, навигация, экран рабочего стола, бары, виджеты, ярлыки, настройки | все ниже |
| `:core:design` | Токены, тема, базовые компоненты, `LayoutConfig` | Compose |
| `:core:shell` | `ShellCommandExecutor`, бэкенды, типизированные команды | корутины |
| `:core:vehicle` | `VehicleDataRepository`, модель, Mock и DiLink 5 источники | `:core:shell` |
| `:core:pip` | Движок слотов: `VirtualDisplay`, запуск, ввод, восстановление | `:core:shell` |

DI ручной, через контейнер в `Application`. Состояние экранов в `ViewModel` и `StateFlow`. Hilt не используется, чтобы не усложнять сборку.

### 1.2 Стек

Kotlin 2.x, AGP 8.x, JDK 17, compileSdk 35, Compose BOM + Material 3, DataStore Preferences, kotlinx.serialization, OkHttp, Coil 3 (`coil-compose`, `coil-svg`), dadb (локальный ADB-клиент, Apache-2.0).

### 1.3 Потоки данных

```
OEM SDK / shell-хелпер ─► VehicleDataRepository ─► StateFlow<VehicleState> ─► навбар, виджет телеметрии
BroadcastReceiver, ConnectivityManager, BluetoothAdapter ─► ConnectivityRepository ─► статус-бар
ShellCommandExecutor ◄─ команды из репозиториев и движка слотов (UI напрямую его не вызывает)
DataStore ─► SettingsRepository ─► раскладка, слоты, ярлыки, тема
```

## 2. Система и полноэкранный режим

1. `MainActivity`: `MAIN` + `HOME` + `DEFAULT` + `LAUNCHER`, `launchMode="singleTask"`, `screenOrientation="landscape"`, `configChanges` покрывает смену размера и ночного режима, чтобы Activity не пересоздавалась.
2. Immersive: `WindowCompat.setDecorFitsSystemWindows(window, false)`, `hide(systemBars())`, `BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE`. Повторное применение в `onWindowFocusChanged` и `onResume`.
3. `LayoutConfig` в `:core:design`, значения по умолчанию уточняются после замера плотности:

| Константа | По умолчанию | Назначение |
|---|---|---|
| `statusBarHeight` | 56 dp | Высота своего статус-бара |
| `navBarHeight` | 88 dp | Высота своего навбара |
| `systemTopReserve` | 0 dp | Отступ, если штатный статус-бар не скрылся |
| `systemBottomReserve` | 0 dp | Отступ, если штатная панель климата не скрылась |
| `gutter` | 12 dp | Промежуток между блоками |
| `widgetRailWidth` | 22 % ширины | Колонка виджетов |
| `slotRatio` | 2:1 | Пропорция слотов A:B |

`systemTopReserve` и `systemBottomReserve` редактируются в настройках без пересборки. На Android 11 и новее команды `wm overscan` и `policy_control` удалены, поэтому скрыть штатную панель в обход Insets API нельзя. Резерв остаётся единственным запасным вариантом.

4. Живучесть:
   - исключение из оптимизации батареи: запрос `ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` и дубль в `SETUP_ADB.md` (`dumpsys deviceidle whitelist +<pkg>`);
   - `BootReceiver` (`BOOT_COMPLETED`, `QUICKBOOT_POWERON`) поднимает shell-канал и хелперы;
   - восстановление слотов описано в разделе 5.5.

## 3. ShellCommandExecutor

Привилегированный канал нужен не только для Wi-Fi и Bluetooth. На нём держатся слоты (запуск чужих приложений на виртуальном дисплее и инъекция касаний), выдача разрешений и доступ к OEM SDK. Без него слоты не работают, это главная зависимость проекта.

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
    data object ApplyHiddenApiExemptions : ShellCommand
    data class StartOnDisplay(val component: ComponentName, val displayId: Int) : ShellCommand
    data class StartHelper(val mainClass: String, val args: List<String>) : ShellCommand
    // расширение: SecondDisplay, Cluster и другие
}
```

### 3.2 Бэкенды

| Бэкенд | Назначение | Примечание |
|---|---|---|
| `MockShellBackend` | Эмулятор и превью | Имитирует задержку и меняет состояние в `ConnectivityRepository` |
| `LocalAdbBackend` | Основной | dadb к `127.0.0.1:5555`, RSA-ключ в приватном хранилище. Первый запуск требует подтвердить диалог отладки на экране ГУ |
| `ShizukuBackend` | Запасной, позже | Работоспособность Shizuku на DiLink в открытых источниках не подтверждена |

### 3.3 Команды

| Действие | Основная | Запасная |
|---|---|---|
| Wi-Fi | `svc wifi enable\|disable` | `cmd wifi set-wifi-enabled enabled\|disabled` |
| Bluetooth | `svc bluetooth enable\|disable` | `cmd bluetooth_manager enable\|disable` |
| Hidden API | `settings put global hidden_api_blacklist_exemptions 'Lcom/ts/,Ldalvik/system/'` | сбрасывается при перезагрузке, применяется при каждом старте |
| Хелпер | `CLASSPATH=<apk> app_process /system/bin <MainClass> <args>` | — |

### 3.4 Требования

- Аргументы команд проверяются по шаблонам (имя пакета, компонент, displayId).
- Хелпер ввода слушает только loopback, токен генерируется на сессию. В референсе токен зашит в код, этот подход не переносится.
- Самовосстановление: при старте проверка `127.0.0.1:5555`. Если порт закрыт после перезагрузки, включается беспроводная отладка (нужен `WRITE_SECURE_SETTINGS`), затем `tcpip:5555` по TLS. Реализация в референсе под некоммерческой лицензией, пишется заново.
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

### 5.1 Механика (по BYD-Split)

1. `DisplayManager.createVirtualDisplay(name, w, h, dpi, surface, OWN_CONTENT_ONLY | PRESENTATION | SUPPORTS_TOUCH)`. Поверхность берётся из `SurfaceView` внутри слота. Дисплей создаёт само приложение, привилегии для этого не нужны.
2. Запуск чужого приложения на таком дисплее обычному приложению запрещён. Запуск идёт через shell: `am start --display <id> -f 0x10210000 -n <component>`.
3. Сначала попытка восстановления: если задача приложения уже существует, она переносится на нужный дисплей (`IActivityTaskManager.moveRootTaskToDisplay` из хелпера). Новый экземпляр запускается только при отсутствии задачи. Так приложение не перезапускается и не дублируется.
4. Во время запуска хелпер слушает `ITaskStackListener`: часть приложений открывается на дисплее 0 вопреки `--display`, такие задачи сразу переносятся.
5. Касания: слот перехватывает `MotionEvent` и отправляет их демону под UID shell. Демон вызывает `InputManager.injectInputEvent` с `setDisplayId`. Мультитач до 10 указателей, события MOVE объединяются (отправляется последнее), частота не выше 60 Гц.

### 5.2 Координаты и DPI

- Размер виртуального дисплея равен размеру слота в пикселях, `densityDpi` берётся от основного экрана. Тогда координаты совпадают 1:1 и масштаб интерфейса приложения такой же, как на полном экране.
- Масштаб слота `s` (0.75–1.25, по умолчанию 1.0) нужен приложениям, которым тесно в малом слоте. Дисплей создаётся размером `slot / s`, координаты пересчитываются `x_vd = x_view / s`, `y_vd = y_view / s` с округлением и ограничением границами дисплея.
- Смена пропорций: `VirtualDisplay.resize(w, h, dpi)` после окончания перетаскивания границы, без пересоздания дисплея.
- Пересчёт покрывается модульными тестами.

### 5.3 Состояния слота

`Empty → Starting → Running → Lost → Restoring → Running`, отдельная ветка `Fallback`.
`Empty` показывает выбор приложения, `Lost` и ошибка показывают причину и кнопку повтора.

### 5.4 Контролы

| Контрол | Действие |
|---|---|
| Назад | Клавиша BACK на дисплей слота. В исходном списке его нет, но без него из вложенных экранов приложения не выйти: системная кнопка «назад» относится к дисплею 0 |
| Перезапуск | Закрыть задачу и запустить заново |
| Смена приложения | Список установленных приложений, выбор сохраняется в DataStore |
| На весь экран | Слот занимает рабочую область, дисплей меняет размер, приложение не перезапускается |
| Открыть в системе | Перенос задачи на дисплей 0 или запуск через системный split |

Контролы появляются по тапу на заголовок слота и скрываются через 4 с.

### 5.5 Восстановление

- Виртуальные дисплеи принадлежат объекту уровня приложения, а не Activity. При уходе по Home поверхность отсоединяется (`setSurface(null)`), при возврате подключается новая.
- После сна дисплей существует, а задачи на нём может не быть. Признак «нужно восстановление» снимается только после успешного ответа хелпера.
- Каждая команда запуска привязана к поколению активности. Команда, отменённая перед сном, после пробуждения не исполняется.
- Одна повторная попытка через 350 мс. Постоянного watchdog нет.
- После перезагрузки порядок такой: shell-канал, хелперы, слот A, слот B.

### 5.6 Известные ограничения виртуальных дисплеев

| Ограничение | Решение |
|---|---|
| Клавиатура открывается на основном дисплее или не открывается | Для ввода текста использовать «Открыть в системе» |
| `FLAG_SECURE` и DRM-видео дают чёрный кадр | Фолбэк |
| Часть приложений не поддерживает малый размер или вторичный дисплей | Масштаб слота, затем фолбэк |
| Камеры и парковочные оверлеи забирают поверхность | Повторное подключение поверхности при возврате |

### 5.7 Фолбэк

1. Системный split: `ActivityOptions.setLaunchWindowingMode(3)` для первого приложения и `FLAG_ACTIVITY_LAUNCH_ADJACENT` для второго (по byd-split-launcher). Подтверждено на Android 9. На Android 12 и новее режимы окон менялись, работоспособность проверяется на машине.
2. Если split недоступен, приложение запускается на весь экран.

Режим выбирается для каждого приложения отдельно и запоминается.

## 6. Навбар и климат

| Тоггл | Поле OEM SDK | Команда |
|---|---|---|
| A/C | `AC_COMPRESSOR_MODE` | `setAcCompressorMode` |
| Рециркуляция | `AC_CYCLE_MODE` | `setAcCycleMode` |
| Обдув лобового | `AC_DEFROST_FRONT_STATE` | `setAcDefrostState(1, v)` |
| Обогрев заднего | `AC_DEFROST_REAR_STATE` | `setAcDefrostState(2, v)` |

Имена взяты из BYD-Split, проверенного на Song L DM-i. Для Song Plus EV значения полей и набор методов нужно подтвердить на машине.

Поведение тоггла:

1. Вид определяется только `VehicleState.climate`.
2. Тап отправляет команду и переводит элемент в ожидание.
3. Подтверждением считается совпадение значения из машины. Нет подтверждения за 2 с: возврат к фактическому значению и короткое сообщение.
4. Данные старше 5 с показываются как недоступные, тоггл отключён.
5. Быстрые повторные нажатия объединяются до последнего значения.

Остальное в навбаре: «домой», список приложений, закреплённые ярлыки.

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
    val climate: Reading<Climate>,       // acOn, recirculation, frontDefrost, rearDefrost
    val outsideTempC: Reading<Float>,
)
sealed interface Reading<out T> { data class Value<T>(val value: T, val at: Instant) : Reading<T>; data object Unavailable : Reading<Nothing> }
```

### 7.1 Источники

| Источник | Устройство |
|---|---|
| `MockVehicleSource` | Генерирует правдоподобные значения, задержку команд и внешние изменения климата (имитация шторки и голоса), чтобы проверять синхронизацию |
| `DiLink5VehicleSource` | OEM SDK в процессе приложения, типизированные слушатели |
| `ShellVehicleGateway` | Запись климата через хелпер под UID shell, если прямой вызов из приложения отклоняется по правам |

Переключатель Mock / DiLink 5 Real Data находится в настройках и хранится в DataStore. В debug-сборке на эмуляторе по умолчанию Mock.

### 7.2 Особенности DiLink 5 (по byd-trip-stats)

1. Классы `android.hardware.bydauto.*` отсутствуют в boot classpath. Они загружаются из установленного `com.byd.data.collect` в загрузчик классов приложения. В репозитории лежат только заглушки сигнатур для компиляции, OEM-код не копируется.
2. Нужно исключение hidden API для `Lcom/ts/` и `Ldalvik/system/`. Настройка сбрасывается при перезагрузке и применяется заново при каждом старте.
3. Разрешения `BYDAUTO_*_GET` и `BYDAUTO_*_COMMON` выдаются через `pm grant`.
4. Геттеры возвращают 0, пока не зарегистрирован слушатель. Слушатели должны наследовать типизированные `AbsBYDAuto*Listener`, вариант через `Proxy` событий не получает.
5. Сигнатуры отличаются от DiLink 3 (например, пробег `float` вместо `int`).

### 7.3 Соответствие полей

| Поле | Источник | Статус в референсах |
|---|---|---|
| SoC | `BYDAutoStatisticDevice.getElecPercentageValue`, `onElecPercentageChanged` | подтверждено на Sealion 7 |
| Запас хода | `getElecDrivingRangeValue`, `onElecDrivingRangeChanged` | подтверждено |
| Давление в шинах | `BYDAutoTyreDevice`, `AbsBYDAutoTyreListener` | подтверждено, температура только в движении |
| Двери | `BYDAutoBodyworkDevice` | требует проверки |
| Климат | `BYDAutoAcDevice`, `AbsBYDAutoAcListener` | чтение подтверждено на Song L, запись через shell |
| t° за бортом | `BYDAutoInstrumentDevice.getOutCarTemperature` | нужен зарегистрированный слушатель |

Слушатели активны, пока лаунчер виден и машина не спит.

## 8. Виджеты

Общие правила: единый контейнер карточки, состояния `Loading`, `Content`, `Stale`, `Error`, `Empty`, обновление только в foreground.

| Виджет | Данные | Обновление | Действия |
|---|---|---|---|
| Погода | Open-Meteo `/v1/forecast`, координаты из `LocationManager` (без Google Play Services) | Кеш в DataStore на 30 минут, повторный запрос при смещении больше 10 км | Тап: обновить |
| Телеметрия | `VehicleState`: SoC, запас хода, TPMS, двери | Поток из репозитория | Тап: штатное приложение машины |
| Медиа | `MediaSessionManager.getActiveSessions` через `NotificationListenerService` | `MediaController.Callback` | Предыдущий, пауза, следующий. Тап по обложке открывает плеер |
| Зарядные станции | `ChargerProviderAdapter` | 60 с в foreground и ручное обновление | Тап по станции: `geo:` или приложение оператора |
| Стандартный виджет | `AppWidgetHost`, `appWidgetId` в DataStore | Системное | Долгое нажатие: заменить или удалить |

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

`MockChargerProvider` возвращает 3–5 станций с меняющимися статусами. Реальные адаптеры не подключаются, в коде остаётся TODO. Словарь типов и статусов согласован с OCPI, чтобы будущие адаптеры отображались без потерь. Координаты станции добавляются в модель вместе с первым реальным адаптером.

Бейдж коннектора: тип, мощность, цвет статуса (свободен, занят, не в сети). Статус дублируется формой или подписью, а не только цветом.

### 8.2 Слот стандартного виджета

Привязка через `AppWidgetManager.bindAppWidgetIdIfAllowed`. При отказе используется системный диалог `ACTION_APPWIDGET_BIND`, а в `SETUP_ADB.md` есть `appwidget grantbind`. Один слот фиксированного размера.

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
5. Загрузка через Coil 3: свои `Fetcher` для `SystemDefault` (иконка из `PackageManager`) и `IconPack` (drawable из ресурсов пака), `LocalFile` штатно. Ключ кеша включает источник и версию пакета.
6. `isMonochromeTint`: `ColorFilter.tint(onSurface)`. Корректно работает для одноцветных глифов с прозрачным фоном, в меню это указано подсказкой.
7. Видимость пакетов при targetSdk 33: блок `<queries>` для `MAIN/LAUNCHER` и интентов тем.

## 10. Дизайн-система

- Токены: цвет, типографика, отступы, радиусы, высоты, длительности. Компоненты не используют значения вне токенов.
- Темы: светлая и тёмная. Режимы: вслед за системой (день и ночь DiLink), вручную.
- Типографика рассчитана на чтение с 70–80 см: основное значение не меньше 28 sp, подписи не меньше 18 sp.
- Зона нажатия не меньше 76 dp, контраст текста не ниже 4.5:1 в обеих темах.
- Базовые компоненты: `BarToggle`, `WidgetCard`, `SlotFrame`, `ShortcutTile`, `StatusBadge`, `StateMessage`.
- Движение: переходы до 250 мс, без анимаций во время движения выше настраиваемого порога скорости (опция, решается на Этапе 3).

## 11. Хранение

| Ключ DataStore | Содержимое |
|---|---|
| `layout` | Пропорции слотов, сторона колонки виджетов, резервы системных баров |
| `slots` | Компонент, масштаб и режим фолбэка для A и B |
| `shortcuts` | Список `ShortcutItem` |
| `weather_cache` | Ответ Open-Meteo, время, координаты |
| `favorite_stations` | Идентификаторы и пользовательские имена |
| `appwidget` | `appWidgetId`, провайдер |
| `sources` | Mock или реальные данные для машины и shell |
| `theme` | Режим темы |

## 12. SETUP_ADB.md

Файл содержит команды с пояснением, зачем каждая и как откатить.

| Группа | Команды |
|---|---|
| Установка | `adb install`, `cmd package set-home-activity` |
| Разрешения | `pm grant` для `WRITE_SECURE_SETTINGS`, `ACCESS_FINE_LOCATION`, `POST_NOTIFICATIONS`, `BLUETOOTH_CONNECT`, набора `BYDAUTO_*` |
| Hidden API | `settings put global hidden_api_blacklist_exemptions` |
| Слушатель уведомлений | `cmd notification allow_listener <component>` |
| Оверлей | `appops set <pkg> SYSTEM_ALERT_WINDOW allow` |
| Виджеты | `appwidget grantbind --package <pkg> --user 0` |
| Батарея | `dumpsys deviceidle whitelist +<pkg>` |
| Окна | `settings put global force_resizable_activities 1` |
| Откат | Возврат штатного HOME, удаление исключений, `pm uninstall` |

## 13. Этапы и приёмка

| Этап | Результат | Приёмка |
|---|---|---|
| 0. Замер ГУ (предлагается добавить) | `docs/DEVICE.md` с фактами из раздела 0 | Все строки таблицы заполнены |
| 1. Каркас | Проект, тема, immersive, бары, сетка с двумя заглушками слотов, виджеты на Mock, ярлыки с иконками, `SETUP_ADB.md` | `./gradlew assembleDebug` проходит; на эмуляторе 1920×1080 работают обе темы, Mock-тогглы, редактирование ярлыков |
| 2. Слоты | Движок на виртуальных дисплеях, ввод, восстановление, фолбэк | Критерии 1, 2, 4 из видения на машине |
| 3. Машина | Телеметрия и климат DiLink 5, Wi-Fi и Bluetooth через shell | Критерий 3 из видения; расхождений со штатной шторкой нет |

Тесты: пересчёт координат, разбор `appfilter.xml`, кеш погоды, редьюсер состояния тоггла, машина состояний слота. Инструментальные проверки на эмуляторе API 30 и 33.

## 14. Риски

| Риск | Вероятность | Мера |
|---|---|---|
| ADB закрывается после перезагрузки | высокая на новых прошивках | Процедура восстановления, режим без привилегий |
| DiLink не даёт сменить домашний экран или сбрасывает выбор | средняя | Автозапуск поверх штатного лаунчера, штатный не отключается |
| Штатная панель климата не скрывается | средняя | `systemBottomReserve` |
| Приложение не работает на виртуальном дисплее | средняя | Фолбэк на уровне приложения |
| Отличия Song Plus EV от проверенных в референсах моделей | средняя | Этап 0, чтение до записи, проверка каждой команды климата на стоящей машине |
| Обновление прошивки меняет OEM SDK | низкая | Рефлексия с проверкой наличия методов, деградация до «недоступно» |
| Лицензии референсов | — | Код не копируется из частей под BSL 1.1 и PolyForm Noncommercial, см. исследование |

## 15. Вопросы на решение

1. Нужен ли Этап 0 с замером на машине до Этапа 2.
2. Приоритет экрана: слоты или виджеты. В черновике слоты занимают 78 % ширины, виджеты идут сворачиваемой колонкой.
3. Сторона руля и расположение климата в навбаре.
4. Добавить ли кнопку «назад» в контролы слота (рекомендуется).
5. Лицензия собственного кода и публичность репозитория: от этого зависит, что можно заимствовать.
