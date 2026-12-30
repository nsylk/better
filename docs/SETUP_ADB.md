# better — настройка ГУ через ADB

Статус: команды проверены на эмуляторе Android 12, если не отмечено иначе. На машине не проверялись.

`PKG=dev.better.launcher`. Команды выполняются с компьютера: `adb connect <адрес ГУ>:5555`, затем по таблицам.

## 1. Подготовка

1. Включить отладку в инженерном меню DiLink. Путь зависит от прошивки, фиксируется в `docs/DEVICE.md`.
2. Подключиться и подтвердить ключ компьютера на экране ГУ.
3. Записать нынешний домашний экран, он понадобится для отката:

```bash
adb shell cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME
```

## 2. Установка

| Команда | Зачем | Откат |
|---|---|---|
| `adb install -r app-release.apk` | Установка и обновление. Сборка: `docs/BUILD.md`, раздел 3 | `adb uninstall $PKG` |
| `adb shell cmd package compile -m speed $PKG` | Сразу после каждой установки и обновления, до первого запуска: код готовится заранее, старт легче. Ответ `Success`, проверка результата в `docs/BUILD.md`, раздел 3 | не нужен, исчезает с удалением better |
| `adb shell cmd package set-home-activity $PKG/.MainActivity` | better по кнопке «домой» | Та же команда с записанным компонентом |

После этого в настройках better, раздел «Доступ», включается настоящий канал. Лаунчер подключится к `127.0.0.1:5555`, и на экране ГУ появится второй запрос отладки: это ключ самого лаунчера.

## 3. Разрешения

Первые три строки лаунчер выдаёт себе сам кнопкой в разделе «Доступ», если канал работает.

| Команда | Зачем | Откат |
|---|---|---|
| `adb shell cmd package set-home-activity $PKG/.MainActivity` | Домашний экран | См. раздел 2 |
| `adb shell pm grant $PKG android.permission.ACCESS_FINE_LOCATION` | Погода и расстояние до станций | `pm revoke` с теми же аргументами |
| `adb shell cmd notification allow_listener $PKG/dev.better.core.data.media.MediaAccessService` | Текущий плеер. Уведомления не читаются | `disallow_listener` с тем же компонентом |
| `adb shell pm grant $PKG android.permission.WRITE_SECURE_SETTINGS` | Возврат порта ADB после перезагрузки. Лаунчер выдаёт его себе сам при первом подключении | `pm revoke` с теми же аргументами |
| `adb shell cmd deviceidle whitelist +$PKG` | Не усыплять лаунчер. Не проверено | `whitelist -$PKG` |

Вручную: в настройках DiLink выключить «Disable background Apps» для better.

## 4. Что лаунчер делает через канал сам

| Действие | Команда |
|---|---|
| Помощник слотов | `CLASSPATH=<apk> app_process /system/bin dev.better.core.pip.helper.SlotHelper` |
| Запуск приложения в слоте | `am start --display <N> -f 0x10210000 -n <компонент>` |
| Перезапуск зависшего приложения | `am force-stop <пакет>` |
| Android 12: вернуть музыку плееру, экран которого накрыт другим | `cmd deviceidle tempwhitelist -d 60000 <пакет>`, действует минуту и ничего не сохраняет |
| Wi-Fi | `svc wifi enable`, запасная `cmd wifi set-wifi-enabled enabled` |
| Bluetooth | `svc bluetooth enable`, запасная `cmd bluetooth_manager enable`. Не проверено |
| Штатное деление экрана | `am broadcast -a byd.intent.action.toggleSplitScreen`. Не проверено, есть только в DiLink |

Другие команды лаунчер выполнить не может: набор задан типами в `ShellCommand.kt`, аргументы проверяются.

### Порт ADB после перезагрузки

Прошивки «2606» закрывают порт 5555 при каждой перезагрузке. Лаунчер возвращает его сам: включает беспроводную отладку, подключается к ней тем же ключом, просит adbd открыть 5555 и возвращает переключатель в прежнее положение.

Условия: Android 11 или новее, ГУ в сети Wi-Fi, лаунчер хотя бы раз подключался раньше. В новой сети Wi-Fi система покажет запрос «Allow wireless debugging on this network?». Поставьте галочку «Always allow on this network» и подтвердите: без галочки запрос вернётся после каждой перезагрузки. Отключается настройкой `restoreAdbAfterReboot`.

Проверено модульными тестами с настоящим TLS против имитации adbd. На эмуляторе Android 12 с настоящим adbd подтверждены выдача разрешения, запрос системы, поиск порта в локальной сети и команда через TLS. Сам переход с закрытого порта на открытый там не воспроизвести, и проверка ключа на образе отключена. На ГУ не проверено.

## 5. Полный откат

```bash
adb shell cmd package set-home-activity <записанный компонент>
adb uninstall dev.better.launcher
```

Удаление стирает ключ отладки, настройки и выданные разрешения. Порт 5555, открытый лаунчером, закроется при следующей перезагрузке.
