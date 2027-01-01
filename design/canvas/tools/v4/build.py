"""Сборка артбордов: python3 build.py OUT. Пишет OUT/project/*.dc.html и OUT/index.json (раскладка страниц)."""
import json, os, sys
sys.dont_write_bytecode = True
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import parts, screens as S, tokens as tk, widgets as W

GROUPS = [
 ('home', 'Главный экран', [
   ('Экран и пропорции', [('Home-Main', 'Главный · 1:2', S.main), ('Home-Right', 'Главный · меню справа', S.main_right), ('Home-Controls', 'Главный · контролы слота, пропорции', S.controls), ('Home-Ratio-11', 'Главный · пропорции 1:1', S.ratio_11), ('Home-Ratio-21', 'Главный · пропорции 2:1, стороны поменяны', S.ratio_swap), ('Home-Drag', 'Главный · слоты меняют размер', S.drag), ('Home-Map-Full', 'Главный · карта на весь экран, плеер свёрнут', S.map_full), ('Home-Map-Full-Page', 'Главный · карта на весь экран, открыта страница', lambda T: S.map_full(T, True))]),
   ('Меню', [('Home-Menu', 'Меню · варианты наполнения', S.menu_variants), ('Home-Toast', 'Меню · команда не выполнена', S.toast), ('Home-Networks', 'Меню · сети раскрыты, команда не выполнена', S.networks_open)])]),
 ('pages', 'Боковые страницы', [
   ('Заряд', [('Page-Charge', 'Заряд · обычный', S.charge), ('Page-Charge-Low', 'Заряд · ниже порога', S.charge_low), ('Page-Charging', 'Заряд · идёт зарядка', S.charging), ('Page-Charging-Low', 'Заряд · зарядка с низкого заряда', lambda T: S.charging(T, 'low')), ('Page-Charging-Past', 'Заряд · зарядка после 80 %', lambda T: S.charging(T, 'past')), ('Page-Charging-Full', 'Заряд · зарядка, 100 %', lambda T: S.charging(T, 'full')), ('Page-Charging-Home', 'Заряд · зарядка дома', lambda T: S.charging(T, 'home')), ('Page-Charge-21', 'Заряд · страница при пропорциях 2:1', S.charge_21)]),
   ('Станции и погода', [('Page-Stations', 'Станции · список', S.stations), ('Page-Weather', 'Погода', S.weather)]),
   ('Машина', [('Page-Car', 'Машина · сводка, всё закрыто', S.car_main), ('Page-Car-Open', 'Машина · сводка, открыто и низкое давление', S.car_open), ('Page-Car-Trip', 'Машина · поездка', S.car_trip), ('Page-Car-Actions', 'Машина · действия, стоянка', S.car_actions), ('Page-Car-Actions-Moving', 'Машина · действия, движение', S.car_actions_moving), ('Page-Car-Tech', 'Машина · техника', S.car_tech)])]),
 ('widgets', 'Виджеты', [
   ('Музыка', [('Widget-Music', 'Виджет · музыка, 1:2', lambda T: W.small(T, W.music(T), 0)), ('Widget-Music-11', 'Виджет · музыка, 1:1', lambda T: W.small(T, W.music(T, 576), 0)), ('Widget-Music-21', 'Виджет · музыка, 2:1', lambda T: W.large(T, W.music(T, 768), 0))]),
   ('Музыка, состояния', [('Widget-Music-Paused', 'Музыка · пауза, один источник, нет обложки', W.one_source), ('Widget-Music-Idle', 'Музыка · выбор источника, ничего не играет', W.idle), ('Widget-Music-Starting', 'Музыка · источник запускается', W.starting), ('Widget-Music-Failed', 'Музыка · источник не запустился', W.failed), ('Widget-Music-Switching', 'Музыка · переключение источника', W.switching), ('Widget-Music-Back', 'Музыка · второй не ответил, первый продолжает', W.came_back), ('Widget-Music-Failed-Playing', 'Музыка · выбор источника, один играет, другой не отвечает', W.failed_playing), ('Widget-Music-NoChannel', 'Музыка · нет канала, откроется на весь экран', W.no_channel), ('Widget-Music-NoAccess', 'Музыка · нет доступа к плееру', W.no_access), ('Widget-Music-NoApps', 'Музыка · нет приложений', W.no_apps)]),
   ('Карусель', [('Widget-Swipe', 'Карусель · листание', W.swipe), ('Widget-Controls', 'Карусель · контролы слота', W.wcontrols)]),
   ('Разделы, малый слот', [('Widget-Charge', 'Виджет · заряд, 1:2', lambda T: W.small(T, W.w_charge(T), 1)), ('Widget-Stations', 'Виджет · станции, 1:2', lambda T: W.small(T, W.w_stations(T), 2)), ('Widget-Weather', 'Виджет · погода, 1:2, закреплён', lambda T: W.small(T, W.w_weather(T, n=1), 3)), ('Widget-Car', 'Виджет · машина, 1:2', lambda T: W.small(T, W.w_car(T), 4))]),
   ('Разделы, широкий слот', [('Widget-Charge-11', 'Виджет · заряд, 1:1', lambda T: W.small(T, W.w_charge(T, 576), 1)), ('Widget-Charge-21', 'Виджет · заряд, 2:1', lambda T: W.large(T, W.w_charge(T, 768), 1)), ('Widget-Charging-21', 'Виджет · идёт зарядка, 2:1', lambda T: W.large(T, W.w_charging_wide(T), 1, 'charging')), ('Widget-Stations-21', 'Виджет · станции, 2:1', lambda T: W.large(T, W.w_stations(T, 768), 2)), ('Widget-Weather-21', 'Виджет · погода, 2:1', lambda T: W.large(T, W.w_weather(T, 768), 3)), ('Widget-Car-21', 'Виджет · машина, 2:1', lambda T: W.large(T, W.w_car(T, 768), 4))]),
   ('Настройка', [('Settings-Slots-Widgets', 'Настройки · слоты, малый с виджетами', lambda T: S.set_slots(T, True)), ('Settings-Widgets', 'Настройки · виджеты, листать', W.set_widgets), ('Settings-Widgets-One', 'Настройки · виджеты, один', W.set_widgets_one)])]),
 ('apps', 'Приложения', [
   ('Список и ярлыки', [('Apps-List', 'Приложения · список', S.apps), ('Apps-Shortcut', 'Приложения · меню ярлыка', S.shortcut_menu), ('Apps-Icon-Pack', 'Приложения · иконка из набора', S.icon_pack)])]),
 ('settings', 'Настройки', [
   ('Слоты и меню', [('Settings-Slots', 'Настройки · слоты', S.set_slots), ('Settings-Picker', 'Настройки · выбор приложения', S.set_picker), ('Settings-Menu', 'Настройки · меню и вкладки', S.set_menu)]),
   ('Оформление, данные, доступ', [('Settings-Look', 'Настройки · оформление', S.set_look), ('Settings-Data', 'Настройки · машина и данные', S.set_data), ('Settings-Capacity', 'Настройки · ввод ёмкости батареи', S.set_capacity), ('Settings-Data-Edited', 'Настройки · характеристики изменены вручную', S.set_data_edited), ('Settings-Car', 'Настройки · выбор автомобиля', S.set_car), ('Settings-Car-List', 'Настройки · выбор автомобиля, несколько в каталоге', S.set_car_list), ('Settings-Data-Reset', 'Настройки · комплектация выбрана заново, правки сброшены', S.set_data_reset), ('Settings-Stations', 'Настройки · избранные станции', S.set_stations), ('Settings-Verify', 'Настройки · проверка команд', S.set_verify), ('Settings-Access', 'Настройки · доступ', S.set_access), ('Settings-Access-Off', 'Настройки · доступ, отладка выключена', S.set_access_off), ('Settings-Access-Connecting', 'Настройки · доступ, отладка подключается', S.set_access_connecting), ('Settings-Access-Until', 'Настройки · доступ, отладка до перезагрузки', S.set_access_until), ('Settings-Access-Yielded', 'Настройки · доступ, домашний экран временно снят', S.set_access_yielded)])]),
 ('setup', 'Первый запуск', [
   ('Доступ ADB, права, приложения', [('Setup-Adb', 'Первый запуск · отладка выключена', S.wiz_adb), ('Setup-Adb-Off', 'Первый запуск · проверили, отладка выключена', S.wiz_adb_off), ('Setup-Key', 'Первый запуск · ждём подтверждения ключа', S.wiz_key), ('Setup-Key-Denied', 'Первый запуск · в отладке отказано', S.wiz_denied), ('Setup-Rights', 'Первый запуск · права', S.wiz_perm), ('Setup-Apps', 'Первый запуск · машина, приложения, тема', S.wiz_apps), ('Setup-Car', 'Первый запуск · выбор автомобиля', S.wiz_car), ('Setup-Picker', 'Первый запуск · выбор приложения', S.wiz_picker)])]),
 ('states', 'Состояния', [
   ('Слот', [('State-Slot-Empty', 'Слот · приложение не выбрано', S.slot_empty), ('State-Slot-Starting', 'Слот · запускается', S.slot_starting), ('State-Slot-NotStarted', 'Слот · не запущено', S.slot_notstarted), ('State-Slot-Fallback', 'Слот · открыто не в окне', S.slot_fallback), ('State-Slot-Crash', 'Слот · приложение закрылось', S.slot_crash), ('State-Slot-NoWindow', 'Слот · не работает в окне', S.slot_nowindow), ('State-Slot-NotOpened', 'Слот · окно не открылось', S.slot_notopened), ('State-Slot-Connecting', 'Слот · доступ подключается сам', S.slot_connecting), ('State-Slot-NotAsked', 'Слот · доступ в этой сети ещё не разрешали', S.slot_notasked), ('State-Slot-NoAccess', 'Слот · нет доступа ADB', S.slot_noaccess), ('State-Slot-Small-NotAsked', 'Слот · большой отдан виджетам, доступ не разрешали', W.access_small), ('State-Slot-Small-NoAccess', 'Слот · большой отдан виджетам, доступ закрыт', lambda T: W.access_small(T, 'closed'))]),
   ('Данные', [('State-Car-NoData', 'Данные · нет данных от машины', S.car_nodata), ('State-Charge-Stale', 'Данные · устарели', S.charge_stale), ('State-Range-Stale', 'Данные · процент свежий, запас устарел', S.range_stale), ('State-Stations-Offline', 'Данные · станции без сети', S.stations_offline), ('State-Weather-Offline', 'Данные · погода без сети', S.weather_offline)])]),
 ('archive', 'Архив', [
   ('Следующая версия', [('Apps-Widget', 'Приложения · с виджетом Android', S.apps_widget)])]),
]


def build(out):
    pd = os.path.join(out, 'project')
    os.makedirs(pd, exist_ok=True)
    index = []
    for pid, pname, groups in GROUPS:
        for gname, rows in groups:
            for stem, title, fn in rows:
                for key in tk.ORDER:
                    T = parts.theme(key)
                    full = f'{title} · {T["name"]}'
                    html = parts.page(full, 1280, 720, fn(T), T)
                    visible = html.split('<x-dc>')[1].split('</x-dc>')[0]
                    assert '·' not in visible.replace('кВт·ч', ''), stem
                    f = f'{stem}-{key}.dc.html'
                    open(os.path.join(pd, f), 'w', encoding='utf-8').write(html)
                    index.append(dict(file=f, title=full, page=pid, page_name=pname, group=gname, row=stem, col=tk.ORDER.index(key), w=1280, h=720))
    return index


if __name__ == '__main__':
    out = sys.argv[1]
    idx = build(out)
    root = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..', '..')
    parts.export_car(os.path.join(root, 'car'))
    parts.icons.export(os.path.join(root, 'icons'))
    import appicon
    appicon.export(os.path.join(root, 'app-icon'))
    tk.dump(os.path.join(root, 'tokens.json'))
    try:
        import boards
        idx += boards.build(out)
    except ImportError:
        pass
    json.dump(idx, open(os.path.join(out, 'index.json'), 'w', encoding='utf-8'), ensure_ascii=False, indent=1)
    print(len(idx), 'артбордов')
