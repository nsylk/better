"""Самые длинные строки: python3 stress.py OUT. Пишет OUT/project/*.dc.html для preview.js --audit, на холст не идут."""
import os, sys
sys.dont_write_bytecode = True
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import parts, screens as S, tokens as tk, widgets as W

DAYS = ['сегодня', 'завтра', 'в понедельник', 'в воскресенье', '30 сентября']
LONG = {'Ёмкость': '109,99 кВт·ч', 'Быстрая зарядка': '300 кВт', 'Зарядка дома': '21,5 кВт', 'Паспортный запас': '1000 км', 'Минимум в шинах': '260 кПа'}


def data(T):
    old = S.param
    S.param = lambda T, label, value, edited=False, field=None: old(T, label, LONG[label], True)
    try:
        return S.set_data(T)
    finally:
        S.param = old


APP = {'YouTube Music': 'Яндекс Навигатор', '2ГИС': 'Яндекс Навигатор', 'Кинопоиск': 'Яндекс Навигатор', 'Telegram': 'Яндекс Навигатор'}
MENU = {'258 км': '1240', '−4°': '−28°', '>62<': '>100<'}
SWAP = {  # экран: функция и замены строк на самые длинные
    'Long-Home': (S.main, MENU),
    'Long-Charging': (S.charging, {'47 кВт': '140 кВт', '20 мин': '10 ч 42', '>20<': '>45<', '>258': '>1000', '54,0': '109,9', '50 мин': '21 ч 59', '62 %': '100 %'}),
    'Long-Stations': (S.stations, {'Станция 1': 'Торговый центр «Северный»', 'Станция 2': 'Торговый центр «Северный»', 'Станция 3': 'Парковка вокзала', '3,2 км': '128 км', '7 мин': '2 ч 05', '2 из 4': '12 из 24', '120 кВт': '360 кВт', '150 кВт': '360 кВт', '5,8 км': '128 км', '1 из 2': '10 из 12', '0 из 3': '10 из 12'}),
    'Long-Stations-Offline': (S.stations_offline, {'Станция 1': 'Торговый центр «Северный»', '1 из 2': '10 из 12', '120 кВт': '360 кВт', '3,2 км': '128 км'}),
    'Long-Weather': (S.weather, {'−4°': '−28°', '−9°': '−38°', '−12°': '−38°', '−7°': '−38°'}),
    'Long-Trip': (S.car_trip, {'>38<': '>1248<', '266 км': '12 480 км', '20,9': '120,9', '7,9 кВт·ч': '109,9 кВт·ч', '18 240 км': '218 240 км'}),
    'Long-Tech': (S.car_tech, {'54,0 из 87 ': '109,9 из 109,9 ', '>18<': '>−28<', '>12<': '>120<', '>16<': '>160<', '>42<': '>120<'}),
    'Long-Toast': (S.toast, {'Wi-Fi не включился': 'Подогрев сиденья не сработал'}),
    'Long-Networks': (S.networks_open, {'Bluetooth не включился': 'Bluetooth не выключился'}),
    'Long-Crash': (S.slot_crash, APP), 'Long-NoWindow': (S.slot_nowindow, APP), 'Long-Fallback': (S.slot_fallback, APP), 'Long-NotStarted': (S.slot_notstarted, APP), 'Long-NoAccess': (S.slot_noaccess, APP), 'Long-Empty': (S.slot_empty, {'YouTube Music': 'Яндекс Навигатор'}),
    'Long-NoWindow-Small': (lambda T: parts.frame(T, parts.menu(T) + S.state_slot(T, 384, S.msg(T, 'window', 'Яндекс Навигатор не работает в окне', S.bcol(parts.btn(T, 'Открыть пополам', 'split', extra=S.FULL), parts.btn(T, 'Другое приложение', 'apps', 'ghost', extra=S.FULL)), T['warn_ink']), True) + parts.slot(T, 'map')), {}),
    'Long-Slots': (S.set_slots, APP), 'Long-Setup': (S.wiz_apps, dict(APP, **{'BYD Song Plus': 'BYD Song Plus DM-i', 'Flagship 605 км': 'Flagship Plus 605 км'})),
    'Long-Car': (S.set_car_list, {'BYD Song Plus': 'BYD Song Plus DM-i', '87,04 кВт·ч': '109,99 кВт·ч', '140 кВт': '300 кВт', '7 кВт': '21,5 кВт'}),
    'Long-Full': (S.map_full, {}),
    'Long-Music': (lambda T: W.small(T, W.music(T), 0), {'Stairway to Heaven': 'Симфония № 9 ре минор, соч. 125, часть четвёртая', 'Led Zepagain': 'Академический симфонический оркестр', '1:24': '1:12:24', '3:58': '1:58:03'}), 'Long-Music-11': (lambda T: W.small(T, W.music(T, 576), 0), {'Stairway to Heaven': 'Симфония № 9 ре минор, соч. 125, часть четвёртая', 'Led Zepagain': 'Академический симфонический оркестр', '1:24': '1:12:24', '3:58': '1:58:03'}), 'Long-Music-21': (lambda T: W.large(T, W.music(T, 768), 0), {'Stairway to Heaven': 'Симфония № 9 ре минор, соч. 125, часть четвёртая', 'Led Zepagain': 'Академический симфонический оркестр', '1:24': '1:12:24', '3:58': '1:58:03'}),
    'Width-Stations-11': (lambda T: W.small(T, W.w_stations(T, 576), 2), {}), 'Width-Weather-11': (lambda T: W.small(T, W.w_weather(T, 576), 3), {}), 'Width-Car-11': (lambda T: W.small(T, W.w_car(T, 576), 4), {}),
    'Long-Apps': (S.apps, {'>Навигатор<': '>Яндекс Навигатор<', '>Настройки<': '>Диспетчер файлов<', '>Погода<': '>Сбербанк Онлайн<', '>2ГИС<': '>Google Play Маркет<'}),
    'Long-Shortcut': (S.shortcut_menu, {'>Навигатор<': '>Яндекс Навигатор<'}), 'Long-Icon-Pack': (S.icon_pack, {'Музыка': 'Яндекс Навигатор', 'Набор 2': 'Material You Dark Icons'}),
    'Long-Picker': (S.set_picker, {'>Навигатор<': '>Яндекс Навигатор<', '>2ГИС<': '>Google Play Маркет<'}),
    'Long-Access': (S.set_access, {}), 'Long-Look': (S.set_look, {}), 'Long-Menu': (S.set_menu, {}), 'Long-Verify': (S.set_verify, {}),
}


def swapped(fn, pairs):
    def f(T):
        h = fn(T)
        for a, b in pairs.items():
            h = h.replace(a, b)
        return h
    return f


def main(out):
    pd = os.path.join(out, 'project')
    os.makedirs(pd, exist_ok=True)
    sets = {'Long-Data': data}
    sets.update({k: swapped(*v) for k, v in SWAP.items()})
    for i, d in enumerate(DAYS):
        sets[f'Long-Charge-{i}'] = lambda T, d=d: S.charge(T, low=dict(km='1000', pct=100, dash='1000', plan='Зарядить ' + d, t80='59 мин', t100='21 ч 59'))
    for stem, fn in sets.items():
        for key in tk.ORDER:
            T = parts.theme(key)
            open(os.path.join(pd, f'{stem}-{key}.dc.html'), 'w', encoding='utf-8').write(parts.page(stem, 1280, 720, fn(T), T))
    print(len(sets) * 4, 'проверочных')


if __name__ == '__main__':
    main(sys.argv[1])
