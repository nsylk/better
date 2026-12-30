"""Страница «Компоненты»: токены, элементы, силуэт, иконки, акценты."""
from parts import *
import screens as S
import tokens as tk

FAM = 'font-family: Inter, system-ui, sans-serif'


def board(T, w, h, inner):
    return f'<div style="width: {w}px; height: {h}px; box-sizing: border-box; padding: 40px; background: {T["bg"]}; color: {T["ink"]}; {FAM}; position: relative; overflow: hidden">{ambient(T)}<div style="position: relative; display: flex; flex-direction: column; gap: 32px">{inner}</div></div>'


def h2(T, s):
    return tx(s, 'title')


def surf(T, inner, extra=''):
    return f'<div style="background: {T["sheet"]}; box-shadow: inset 0 0 0 1px {T["sheet_border"]}; border-radius: {T["r"]["sheet"]}px; padding: 24px; box-sizing: border-box; {extra}">{inner}</div>'


def tokens_board(T):
    R = tk.THEMES[T['key']]
    names = [('bg', 'Фон'), ('menu', 'Меню'), ('sheet', 'Лист'), ('card', 'Карточка'), ('ctl', 'Кнопка'), ('line', 'Линия'), ('ink', 'Текст'), ('mute', 'Второй текст'), ('acc', 'Акцент'), ('on_acc', 'Текст на акценте'), ('acc_ink', 'Акцент, линии'), ('on_fill', 'Включено'), ('on_ink', 'Иконка включено'), ('warn', 'Внимание'), ('warn_ink', 'Внимание, текст'), ('danger', 'Удаление'), ('ok', 'Свободно'), ('ok_ink', 'Свободно, текст')]
    sw = ''
    for k, nm in names:
        v = R[k]
        short = v.replace('linear-gradient(165deg, ', '').replace(' 0%', '').replace(' 100%)', '').replace(', ', ' ') if v.startswith('linear') else v.replace('rgba(', '').rstrip(')') if v.startswith('rgba') else v
        sw += f'<div style="width: 186px"><div style="height: 64px; border-radius: 16px; background: {T[k]}; box-shadow: inset 0 0 0 1px {T["line"]}"></div><div style="font-size: 16px; line-height: 22px; font-weight: 600; margin-top: 8px">{nm}</div><div style="font-size: 14px; line-height: 20px; color: {T["mute"]}; {NUM}">{k}<br>{short}</div></div>'
    ty = ''.join(f'<div style="display: flex; align-items: baseline; gap: 20px"><span style="width: 150px; font-size: 16px; color: {T["mute"]}; {NUM}">{k} {s}/{l}</span>{tx({"display": "258", "value": "62 %", "title": "Зарядные станции", "body": "Вернуть после сна", "caption": "приборка 375", "clock": "09:41", "hero": "Подтвердите", "num": "2,4", "action": "Заряжаться в пятницу", "strong": "Станция 1"}[k], k)}</div>' for k, (s, l, w) in tk.TYPE.items())
    rr_ = ''.join(f'<div style="text-align: center"><div style="width: 96px; height: 96px; border-radius: {v}px; background: {T["ctl"]}"></div><div style="font-size: 16px; line-height: 24px; color: {T["mute"]}">{k} {v}</div></div>' for k, v in R['r'].items())
    return board(T, 1280, 1120, f'<div style="display: flex; flex-wrap: wrap; gap: 24px 16px">{sw}</div><div style="display: flex; gap: 24px">{surf(T, col(ty, 14), "flex: 1")}{surf(T, col(f"<div style={chr(34)}display: flex; flex-wrap: wrap; gap: 16px{chr(34)}>{rr_}</div>", 20), "flex: 1")}</div>')


def st(T, name, el, w=None):
    return f'<div style="display: flex; flex-direction: column; align-items: center; gap: 10px; {f"width: {w}px;" if w else ""}">{el}<span style="font-size: 16px; line-height: 20px; color: {T["mute"]}; white-space: nowrap">{name}</span></div>'


def controls_board(T):
    line = lambda items, g=28: f'<div style="display: flex; flex-wrap: wrap; align-items: flex-end; gap: {g}px">{"".join(items)}</div>'
    pr = lambda x: f'<span style="position: relative; display: block; transform: scale(0.97)">{x}<span style="position: absolute; inset: 0; border-radius: {T["r"]["btn"]}px; background: rgba(0,0,0,0.16)"></span></span>'
    m = line([st(T, 'выключено', mbtn(T, 'wifi-off', 'x', off=True)), st(T, 'включено', mbtn(T, 'wifi', 'x', True)), st(T, 'ожидание', mbtn(T, 'wifi', 'x', wait=True)), st(T, 'раздел', mbtn(T, 'car', 'x')), st(T, 'открыт', mbtn(T, 'car', 'x', opened=True)), st(T, 'внимание', mbtn(T, 'car', 'x', badge='warn')), st(T, 'есть место', mbtn(T, 'station', 'x', badge='free')), st(T, 'нажато', pr(mbtn(T, 'apps', 'x')))], 36)
    b = line([st(T, 'главная', btn(T, 'Маршрут', 'route')), st(T, 'нажата', pr(btn(T, 'Маршрут', 'route'))), st(T, 'вторая', btn(T, 'Обновить', 'restart', 'ghost')), st(T, 'недоступна', btn(T, 'Маршрут', 'route', dis=True)), st(T, 'ожидание', btn(T, 'Проверить', 'check', wait=True)), st(T, 'значение', btn(T, 'Маршрут', 'route', tail='3,2 км'))])
    c = line([st(T, 'включён', switch(T, True)), st(T, 'выключен', switch(T, False)), st(T, 'недоступен', switch(T, True, dis=True)), st(T, 'выбор', seg(T, ['1:2', '1:1', '2:1'], 0, w=232)), st(T, 'шаг', stepper(T, '20 %', '')), st(T, 'метки', f'<span style="display: flex; gap: 6px">{chip(T, "GB/T")}{chip(T, "120 кВт")}</span>'), st(T, 'места', f'<span style="display: flex; gap: 20px; align-items: center">{plugs3(T)}</span>')])
    tl = f'<div style="display: flex; gap: 16px">' + ''.join(f'<div style="width: 166px">{x}<div style="font-size: 16px; line-height: 20px; text-align: center; margin-top: 10px; color: {T["mute"]}">{n_}</div></div>' for n_, x in (('выключено', S.act(T, 'steering-heat', 'Руль')), ('включено', S.act(T, 'steering-heat', 'Руль', on=True)), ('ожидание', S.act(T, 'car-window', 'Окна', wait=True)), ('в движении', S.act(T, 'trunk', 'Багажник', dis=True)))) + '</div>'
    tl = tl.replace('text-align: left"', 'text-align: left; width: 166px"')
    br = f'<div style="display: grid; grid-template-columns: repeat(4, 1fr); gap: 28px">' + ''.join(f'<div>{x}<div style="font-size: 16px; line-height: 20px; margin-top: 14px; color: {T["mute"]}">{n_}</div></div>' for n_, x in (('заряд', S.soc_bar(T, 62)), ('ниже порога', S.soc_bar(T, 14, warn=True)), ('зарядка, цель', S.soc_bar(T, 62, goal=80)), ('устарело', S.soc_bar(T, 62, stale=True)))) + '</div>'
    return board(T, 1280, 1430, surf(T, col(h2(T, 'Кнопка меню') + m, 20)) + surf(T, col(h2(T, 'Кнопка') + b, 20)) + surf(T, col(h2(T, 'Переключатели') + c, 20)) + surf(T, col(h2(T, 'Действие') + tl, 20)) + surf(T, col(h2(T, 'Полоса заряда') + br, 24)))


def plugs3(T):
    return S.plugs(T, 2, 4, big=True) + S.plugs(T, 0, 2, True, big=True)


def car_board(T):
    items = [('всё закрыто', dict(), S.OK_W, ()), ('двери', dict(doors=('FL', 'FR', 'RL', 'RR')), S.OK_W, ()), ('окна', dict(windows=('FL', 'RR')), S.OK_W, ()), ('багажник, капот', dict(trunk=True, hood=True), S.OK_W, ()), ('низкое давление', dict(), dict(S.OK_W, RL=('1,8', '12°')), ('RL',))]
    out = ''.join(surf(T, S.car_box(T, d, low, **k) + f'<div style="text-align: center; {ROLE["body"]}; color: {T["mute"]}">{n_}</div>', 'width: 384px; padding: 20px;') for n_, k, d, low in items)
    return board(T, 2080, 620, f'<div style="display: flex; gap: 20px">{out}</div>')


def icons_board(T):
    cells = ''.join(f'<div style="height: 104px; border-radius: 16px; background: {T["card"]}; display: flex; flex-direction: column; align-items: center; justify-content: center; gap: 10px">{ic(T, k, 40)}<span style="font-size: 14px; line-height: 16px; color: {T["mute"]}">{k}</span></div>' for k in icons.NAMES)
    return board(T, 1280, 980, f'<div style="display: grid; grid-template-columns: repeat(10, minmax(0, 1fr)); gap: 10px">{cells}</div>')


def app_icon_board(T):
    """Иконка приложения: маски, размеры, один цвет."""
    import appicon as ai
    n_ = [0]

    def one(size, r, inner=None):
        n_[0] += 1
        s = ai.svg(inner or ai.back(f'g{n_[0]}') + ai.front(), '18 18 72 72', size)
        return f'<span style="display: block; flex: none; width: {size}px; height: {size}px; border-radius: {r}; overflow: hidden">{s}</span>'
    mono = f'<path fill="{T["ctl"]}" d="M0 0H108V108H0Z"/>' + ai.front(T['ink'], T['ink'])
    small = ''.join(one(s, r) for s, r in ((96, '28%'), (72, '32%'), (56, '50%'), (48, '28%'), (36, '50%')))
    return board(T, 1280, 420, f'<div style="display: flex; align-items: center; justify-content: space-between; height: 340px">{one(288, "28%")}{one(192, "50%")}<div style="display: flex; align-items: center; gap: 28px">{small}</div>{one(144, "28%", mono)}</div>')


def accents_board(T):
    out = ''
    for nm, i, c in tk.ACCENTS:
        ink = tk.INKS[c]
        X = Th({k: (v.replace('{{accentInk}}', ink).replace('{{accent}}', c) if isinstance(v, str) else v) for k, v in T.items()})
        if nm == 'Белый' and T['light']:
            cta = btn(Th(X, acc='#14161A', on_acc='#FFFFFF'), 'Маршрут', 'route', extra='width: 100%;')
        else:
            cta = btn(X, 'Маршрут', 'route', extra='width: 100%;')
        cell = f'<div>{tx(nm, "strong")}{tx(c, "caption", T["mute"])}</div><div style="display: flex; gap: 12px; align-items: center">{mbtn(X, "wifi", "x", True)}{ring(X, 62, f"<span style={chr(34)}font-size: 20px; font-weight: 600{chr(34)}>62</span>")}{mbtn(X, "car", "x", opened=True)}</div>{S.soc_bar(X, 62)}<div style="display: flex">{cta}</div>'
        out += surf(T, col(cell, 18), 'width: 226px; padding: 18px;')
    return board(T, 1280, 700, f'<div style="display: flex; flex-wrap: wrap; gap: 16px">{out}</div>')


def build(out):
    pd = os.path.join(out, 'project')
    idx = []

    def put(stem, title, fn, w, h, keys, group, colf=None):
        for n_, key in enumerate(keys):
            T = theme(key)
            full = f'{title} · {T["name"]}'
            f = f'{stem}-{key}.dc.html'
            open(os.path.join(pd, f), 'w', encoding='utf-8').write(page(full, w, h, fn(T), T))
            idx.append(dict(file=f, title=full, page='components', page_name='Компоненты', group=group, row=stem, col=n_, w=w, h=h))
    put('Comp-Tokens', 'Компоненты · токены', tokens_board, 1280, 1120, tk.ORDER, 'Токены')
    put('Comp-Accents', 'Компоненты · акценты', accents_board, 1280, 700, ['RD', 'RL'], 'Токены')
    put('Comp-Controls', 'Компоненты · элементы и состояния', controls_board, 1280, 1430, tk.ORDER, 'Элементы')
    put('Comp-Car', 'Компоненты · силуэт машины', car_board, 2080, 620, tk.ORDER, 'Силуэт машины')
    put('Comp-Icons', 'Компоненты · иконки', icons_board, 1280, 980, ['RD', 'HD'], 'Иконки')
    put('Comp-App-Icon', 'Компоненты · иконка приложения', app_icon_board, 1280, 420, ['RD', 'RL'], 'Иконки')
    return idx
