"""Экраны. Каждая функция получает тему и возвращает тело артборда 1280 x 720."""
from parts import *

DAYS = ['ср', 'чт', 'пт', 'сб', 'вс', 'пн', 'вт']


# ================= Главный =================
def main(T):
    return home(T)


def main_right(T):
    return frame(T, slot(T, 'map') + slot(T, 'music', 384) + menu(T), right=True)


def floating(T, inner, style, pad='8px'):
    bg = SOLID.get(T['key'], T['menu'])
    r = 36 if T['theme'] == 'rivian' else 28
    return f'<div style="position: absolute; {style} box-sizing: border-box; padding: {pad}; border-radius: {r}px; background: {bg}; box-shadow: {T["shadow"]}, inset 0 0 0 1px {T["sheet_border"]}; color: {T["ink"]}; display: flex; align-items: center; gap: 8px; z-index: 5">{inner}</div>'


def slot_controls(T, full=False):
    b = (ibtn(T, 'back', 'Назад') + ibtn(T, 'restart', 'Перезапустить') + ibtn(T, 'apps', 'Сменить приложение')
         + ibtn(T, 'expand', 'На весь экран') + ibtn(T, 'external', 'Открыть в системе'))
    return floating(T, b, 'left: 50%; top: 16px; transform: translateX(-50%);')


def ratio_bar(T, sel, x):
    s = seg(T, ['1:2', '1:1', '2:1'], sel, 'Пропорции', w=216)
    return floating(T, s + ibtn(T, 'swap-sides', 'Поменять стороны'), f'left: {x}px; top: 536px; transform: translateX(-50%);')


def divider(T, x):
    return f'<span aria-hidden="true" style="position: absolute; left: {x - 4}px; top: 276px; width: 8px; height: 112px; border-radius: 4px; background: {T["on_fill"] if not (T["light"] and T["theme"] == "rivian") else T["acc"]}; {glow(T, 18, "99")} z-index: 5"></span>'


def controls(T):
    return home(T, music=slot_controls(T), overlay=divider(T, 490) + ratio_bar(T, 0, 490))


def ratio_11(T):
    return frame(T, menu(T) + slot(T, 'music', 576, slot_controls(T)) + slot(T, 'map'), divider(T, 682) + ratio_bar(T, 1, 682))


def ratio_swap(T):
    return frame(T, menu(T) + slot(T, 'map', 768) + slot(T, 'music', None, slot_controls(T)), divider(T, 874) + ratio_bar(T, 2, 874))


def veil(T, img, letter, tone, w=None):
    """Завеса, пока слот меняет размер: вместо растянутого или чёрного кадра."""
    r = T['r']['slot']
    size = f'width: {w}px; flex: none;' if w else 'flex: 1; min-width: 0;'
    bl = f'<img aria-hidden="true" alt="" src="{img}" style="position: absolute; left: -40px; top: -40px; width: calc(100% + 80px); height: calc(100% + 80px); object-fit: cover; filter: blur({T["blur"]}px) saturate(1.3)">' if T['blur'] else ''
    return f'<div style="{size} height: 632px; position: relative; overflow: hidden; border-radius: {r}px; background: {T["bg"]}">{bl}<div style="position: absolute; inset: 0; background: {T["sheet"]}; border-radius: {r}px; box-shadow: inset 0 0 0 1px {T["sheet_border"]}; display: flex; align-items: center; justify-content: center">{app_tile(T, letter, 88, None, tone)}</div></div>'


def drag(T):
    return frame(T, menu(T) + veil(T, MUSIC, 'Y', 2, 488) + veil(T, MAP, '2', 0), divider(T, 594) + ratio_bar(T, 1, 594))


def map_full(T, page=False):
    """Карта на весь экран. Открыта боковая страница: мини-плеер встаёт справа от неё."""
    cover = f'<span aria-hidden="true" style="flex: none; width: 56px; height: 56px; border-radius: {28 if T["theme"] == "rivian" else 18}px; background: {T["ctl"]}; display: flex; align-items: center; justify-content: center">{ic(T, "music", 26)}</span>'
    names = f'<div style="width: 208px; padding: 0 4px">{tx("Stairway to Heaven", "strong", extra="white-space: nowrap; overflow: hidden; text-overflow: ellipsis")}{tx("Led Zepagain", "caption", T["mute"], "white-space: nowrap")}</div>'
    pl = floating(T, cover + names + ibtn(T, 'pause', 'Пауза', on=True) + ibtn(T, 'next', 'Следующий') + ibtn(T, 'collapse', 'Вернуть два слота'), f'left: {400 if page else 16}px; bottom: 16px;')
    if page:
        first, rows = stations(T, parts=True)
        return frame(T, menu(T, active='station') + slot(T, 'map', None, pl), sheet(T, head(T, 'Станции', ibtn(T, 'restart', 'Обновить')) + first + rows, under=MAP, label='Станции'))
    return frame(T, menu(T) + slot(T, 'map', None, pl))


VARIANTS = [('base', None, 'Обычное'), ('base', 'station', 'Открыт раздел'), ('charging', None, 'Зарядка'), ('low', None, 'Ниже порога'),
            ('warn', None, 'Внимание'), ('wait', None, 'Wi-Fi включается'), ('offline', None, 'Нет сети'), ('nodata', None, 'Нет данных'), ('three', None, 'Три раздела')]


def menu_variants(T):
    cols = ''
    for v, act, name in VARIANTS:
        cols += f'<div style="width: 128px; display: flex; flex-direction: column; align-items: center; gap: 12px">{menu(T, v, act)}{tx(name, "caption", T["mute"], "text-align: center; line-height: 22px; height: 44px")}</div>'
    return f'<div style="width: 1280px; height: 720px; box-sizing: border-box; padding: 16px 16px 0; background: {T["bg"]}; color: {T["ink"]}; font-family: Inter, system-ui, sans-serif; position: relative; overflow: hidden">{ambient(T)}<div style="position: relative; display: flex; justify-content: space-between">{cols}</div></div>'


# ================= Боковые страницы =================
def soc_bar(T, pct, thr=20, warn=False, stale=False, goal=None):
    c = T['mute'] if stale else (T['warn'] if warn else T['acc'])
    dark = T['light'] and T['theme'] == 'rivian'
    tr = '#14161A' if dark else T['ctl']
    p = 4 if dark else 0
    if dark and warn:
        c = WARN_ON_DARK
    return f'<div role="img" aria-label="Заряд {pct} %, порог {thr} %" style="position: relative; height: 24px; box-sizing: border-box; padding: {p}px; border-radius: 12px; background: {tr}; flex: none"><div style="width: {pct}%; height: 100%; border-radius: 12px; background: {c}; {glow(T, 16, "66") if not warn and not stale else ""}"></div><span style="position: absolute; left: {goal or thr}%; top: -5px; width: 4px; height: 34px; margin-left: -2px; border-radius: 2px; background: {T["ink"] if goal else T["warn"]}; box-shadow: 0 0 0 2px {"#F1F2ED" if T["light"] else "#15171B"}"></span></div>'


def tile2(T, label, value, sub='', w=None, icon=None, about=''):
    if icon:  # значок места зарядки справа от подписи
        label = f'<span style="display: flex; align-items: center; justify-content: space-between">{label}<span role="img" aria-label="{about}" style="display: flex">{ic(T, icon, 24)}</span></span>'
    s = f'<span style="font-size: 18px; font-weight: 500; color: {T["mute"]}"> {sub}</span>' if sub else ''
    return card(T, tx(label, 'caption', T['mute'], 'white-space: nowrap') + tx(value + s, 'num', extra='white-space: nowrap'), '14px 16px', 4, 'flex: 1; min-width: 0;')


def bars(T, vals, sel, h=64, labels=None, gap=6):
    m = max(vals)
    dark = T['light'] and T['theme'] == 'rivian'
    out = ''
    for i, v in enumerate(vals):
        c = T['on_fill'] if i == sel else T['ctl']
        l = f'<span style="{ROLE["caption"]}; color: {T["ink"] if i == sel else T["mute"]}">{labels[i]}</span>' if labels else ''
        out += f'<div style="flex: 1; display: flex; flex-direction: column; align-items: center; justify-content: flex-end; gap: 6px"><span style="width: 100%; height: {round(h * v / m)}px; border-radius: 8px; background: {c}"></span>{l}</div>'
    return f'<div style="display: flex; align-items: flex-end; gap: {gap}px; height: {h + (30 if labels else 0)}px; flex: none">{out}</div>'


CONS = [17, 20, 22, 18, 24, 21, 19, 22, 18, 16, 19, 21]


def charge_low(T):
    low = dict(km='58', pct=14, dash='85', plan='Зарядить сегодня', t80='35 мин', t100='10 ч 42')
    return charge(T, low=low)


def range_stale(T):
    return charge(T, rstale=True)


def charge(T, stale=False, body_only=False, low=None, parts=False, rstale=False):
    D = low or dict(km='258', pct=62, dash='375', plan='Зарядить в субботу', t80='12 мин', t100='4 ч 44')
    c = T['mute'] if stale else T['ink']
    full, T = T, (muted(T) if stale else T)
    old = row(ic(T, 'clock', 22, T['warn_ink']) + tx('12 мин назад', 'caption', T['warn_ink']), 8) if stale else ''
    right = f'<div style="text-align: right">{tx(f"{D['pct']} %", "value", c)}{"" if rstale else tx("приборка " + D["dash"], "caption", T["mute"], "white-space: nowrap")}</div>'
    km = tx(D["km"] + f"<span style={chr(34)}font-size: 26px; letter-spacing: 0{chr(34)}> км</span>", "display", T['mute'] if rstale else c)
    if rstale:  # процент свежий, запас посчитан по старому числу: часы без возраста
        km = f'<div role="img" aria-label="Запас {D["km"]} км, данные устарели" style="display: flex; align-items: flex-end; gap: 10px">{km}<span style="display: flex; padding-bottom: 16px">{ic(T, "clock", 28, T["mute"])}</span></div>'
    top = f'<div style="display: flex; align-items: flex-end; justify-content: space-between; margin-top: -8px">{km}{right}</div>'
    plan = card(T, row(ic(T, 'bolt', 24, T['warn_ink'] if low else T['acc_ink']) + tx(D['plan'], 'action', extra='white-space: nowrap'), 10), '0 12px 0 16px', 0, 'height: 64px; justify-content: center; flex: none;')
    cons = col(f'<div style="display: flex; align-items: baseline; justify-content: space-between">{tx("Расход", "body", T["mute"])}{tx("20,9 кВт·ч/100 км", "action", c)}</div>' + bars(T, CONS, 11, 52), 8)
    tiles = f'<div style="display: flex; gap: 12px">{tile2(T, "До 80 %", D["t80"], icon="station", about="на станции, 120 кВт")}{tile2(T, "До 100 %", D["t100"], icon="home", about="дома, 7 кВт")}</div>'
    cta = btn(T, 'Маршрут', 'route', tail='3,2 км', extra='width: 100%;')
    if stale:
        body = head(full, 'Заряд') + old + top + soc_bar(T, 62, stale=True) + cons + tiles + SP + btn(full, 'Обновить', 'restart', 'ghost', extra='width: 100%;')
    else:
        body = head(T, 'Заряд') + top + soc_bar(T, D['pct'], warn=bool(low)) + plan + cons + tiles + SP + cta
    if parts:
        return top, soc_bar(T, D['pct'], warn=bool(low)), plan, tiles, cta
    if body_only:
        return body
    return home(full, 'stale' if stale else 'range-stale' if rstale else 'low' if low else 'base', 'charge', sheet(full, body, label='Заряд'))


def charge_21(T):
    body = charge(T, body_only=True)
    return frame(T, menu(T, 'base', 'charge') + slot(T, 'map', 768) + slot(T, 'music'), sheet(T, body, x=880, label='Заряд'))


def battery(T, pct, w=344):
    """Батарея на странице «Зарядка». Заливка всегда равна проценту. Не входит молния: остаётся число. Не входит число: стоит справа от заливки."""
    dark = T['light'] and T['theme'] == 'rivian'
    p = 6 if dark else 0
    fill = (w - 2 * p) * pct / 100
    inside = fill >= 136
    bolt = fill >= 184
    num = lambda c: f'<span style="font-size: 40px; line-height: 48px; font-weight: 600; letter-spacing: -0.02em; {NUM} white-space: nowrap; color: {c}">{pct} %</span>'
    body = (ic(T, 'bolt', 40) if bolt else '') + num(T['on_acc']) if inside else ''
    out = '' if inside else f'<span style="position: absolute; left: {round(p + max(fill, 28)) + 16}px; top: 0; bottom: 0; display: flex; align-items: center">{num("#FFFFFF" if dark else T["ink"])}</span>'
    goal = f'<span style="position: absolute; left: 80%; top: 16px; bottom: 16px; width: 4px; margin-left: -2px; border-radius: 2px; background: {"#FFFFFF" if dark else T["ink"]}"></span>' if pct < 80 else ''
    return f'<div role="img" aria-label="Заряд {pct} %{", цель 80 %" if pct < 80 else ""}" style="position: relative; height: 120px; box-sizing: border-box; padding: {p}px; border-radius: 28px; background: {"#14161A" if dark else T["ctl"]}; flex: none"><div style="width: {pct}%; min-width: 28px; height: 100%; box-sizing: border-box; padding: 0 {20 if inside else 0}px; border-radius: {28 - p}px; background: {T["acc"]}; color: {T["on_acc"]}; {glow(T, 26, "66")} display: flex; align-items: center; justify-content: {"space-between" if bolt else "center"}">{body}</div>{out}{goal}</div>'


# вариант меню, время до цели, цель, кВт, до 100 %, процент, запас, энергия
CHARGING = {
    'dc': ('charging', '20', 80, '47', '50 мин', 62, '258', '54,0'),
    'home': ('charging-home', '2 ч 15', 80, '7', '4 ч 44', 62, '258', '54,0'),
    'low': ('charging-low', '1 ч 13', 80, '47', '1 ч 44', 14, '58', '12,2'),
    'past': ('charging-past', '1 ч 45', 100, '7', None, 86, '358', '74,9'),
    'full': ('charging-full', None, None, '1', None, 100, '416', '87,0'),
}


def charging(T, kind='dc', parts=False):
    """После 80 % цель 100 %: метки и плитки «До 100 %» нет. На 100 % нет и строки времени."""
    v, left, goal, power, t100, pct, km, kwh = CHARGING[kind]
    big = tx(left, 'hero') if left and 'ч' in left else tx(left or '', 'display') + tx('мин', 'title')
    top = f'<div style="display: flex; align-items: baseline; gap: 8px; margin-top: -8px; min-height: 68px">{big}{tx(f"до {goal} %", "body", T["mute"], "white-space: nowrap")}</div>' if left else ''
    cell = battery(T, pct)
    tiles = col(f'<div style="display: flex; gap: 12px">{tile2(T, "Мощность", power, "кВт")}{tile2(T, "Запас", km, "км")}</div><div style="display: flex; gap: 12px">{tile2(T, "Энергия", kwh, "кВт·ч")}{tile2(T, "До 100 %", t100) if t100 else ""}</div>')
    if parts:
        return top, cell, tiles
    return home(T, v, 'charge', sheet(T, head(T, 'Зарядка') + top + cell + tiles, label='Зарядка'))


def plugs(T, free, total, off=False, big=False):
    w, h = (22, 34) if big else (12, 20)
    r = 7 if big else 4
    if total > 6:  # больше шести мест: шесть значков в той же доле
        free, total = (6 if free == total else min(5, max(1, round(6 * free / total))) if free else 0), 6
    out = ''
    for i in range(total):
        if off:
            st = f'box-shadow: inset 0 0 0 2px {T["line"]};'
        elif i < free:
            st = f'background: {T["ok"]};'
        else:
            st = f'background: {T["ctl"]};'
        out += f'<span style="width: {w}px; height: {h}px; border-radius: {r}px; {st}"></span>'
    return f'<span aria-hidden="true" style="display: flex; gap: {6 if big else 4}px">{out}</span>'


def st_row(T, name, vals, free, total, off=False, last=False):
    v = tx('нет связи', 'caption', T['mute']) if off else f'<div style="{ROLE["action"]}; {NUM} color: {T["ink"] if free else T["mute"]}; white-space: nowrap">{free} из {total}</div>'
    ln = '' if last else f'box-shadow: inset 0 -1px 0 {T["line"]};'
    return f'<button type="button" style="height: 76px; flex: none; background: transparent; color: {T["ink"]}; text-align: left; {ln}"><span style="display: flex; align-items: center; gap: 12px"><span style="flex: 1; min-width: 0">{tx(name, "action", extra="overflow: hidden; text-overflow: ellipsis; white-space: nowrap")}{meta(T, *vals)}</span><span style="display: flex; flex-direction: column; align-items: flex-end; gap: 6px">{plugs(T, free, total, off)}{v}</span></span></button>'


def stations(T, offline=False, v='base', overlay='', parts=False, more=False):
    m = T['mute']
    if offline:
        top = card(T, row(ic(T, 'no-data', 28, T['warn_ink']) + col(tx('Нет сети', 'action') + tx('данные за 09:10', 'caption', m), 0), 14) + btn(T, 'Включить Wi-Fi', 'wifi', h=64, extra='width: 100%;'), '16px', 16, 'flex: none;')
        rows = ''.join(st_row(muted(T), n, d, f, t, o, l) for n, d, f, t, o, l in (('Станция 1', ('120 кВт', '3,2 км'), 2, 4, False, False), ('Станция 2', ('150 кВт', '5,8 км'), 1, 2, False, False), ('Станция 3', ('60 кВт', '6,4 км'), 0, 3, False, False), ('Станция 4', ('22 кВт', '9,1 км'), 0, 2, True, True)))
        return home(T, 'offline', 'station', sheet(T, head(T, 'Станции') + top + f'<div style="display: flex; flex-direction: column">{rows}</div>', gap=12, label='Станции'))
    first = card(T, f'<div style="display: flex; align-items: center; justify-content: space-between; gap: 12px"><div style="min-width: 0">{tx("Станция 1", "action", extra="display: -webkit-box; -webkit-box-orient: vertical; -webkit-line-clamp: 2; overflow: hidden")}{meta(T, "3,2 км", "7 мин")}</div>{plugs(T, 2, 4, big=True)}</div>'
                 + f'<div style="display: flex; align-items: center; justify-content: space-between">{tx("2 из 4", "value")}<span style="display: flex; gap: 6px">{chip(T, "GB/T")}{chip(T, "120 кВт")}</span></div>'
                 + btn(T, 'Маршрут', 'route', extra='width: 100%;'), '16px', 14, 'flex: none;')
    rows = st_row(T, 'Станция 2', ('150 кВт', '5,8 км'), 1, 2) + st_row(T, 'Станция 3', ('60 кВт', '6,4 км'), 0, 3) + st_row(T, 'Станция 4', ('22 кВт', '9,1 км'), 0, 2, True, True)
    if more:  # широкий виджет: пять строк
        rows = (st_row(T, 'Станция 2', ('150 кВт', '5,8 км'), 1, 2) + st_row(T, 'Станция 5', ('60 кВт', '11 км'), 2, 4) + st_row(T, 'Станция 6', ('120 кВт', '14 км'), 1, 3)
                + st_row(T, 'Станция 3', ('60 кВт', '6,4 км'), 0, 3) + st_row(T, 'Станция 4', ('22 кВт', '9,1 км'), 0, 2, True, True))
    if parts:
        return first, col(rows, 0)
    return home(T, v, 'station', sheet(T, head(T, 'Станции', ibtn(T, 'restart', 'Обновить')) + first + col(rows, 0), label='Станции') + overlay)


WEEK = (('ср', 'cloud-sun', '−9°', '−3°'), ('чт', 'sun', '−12°', '−6°'), ('пт', 'snow', '−7°', '−1°'), ('сб', 'cloud', '−5°', '0°'), ('вс', 'rain', '−1°', '2°'), ('пн', 'cloud', '−3°', '1°'))


def weather(T, offline=False, parts=False, n_days=3):
    m = T['mute']
    c = m if offline else T['ink']
    full, T = T, (muted(T) if offline else T)
    now = f'<div style="display: flex; align-items: center; justify-content: space-between">{tx("−4°", "display", c)}<span style="color: {c}">{ic(T, "snow", 72)}</span></div>'
    today = card(T, tx('Сегодня', 'caption', m) + f'<div style="display: flex; gap: 14px">{tx("−7°", "num", m)}{tx("−3°", "num")}</div>', '14px 16px', 4, 'flex: 1; min-width: 0;')
    meta_ = f'<div style="display: flex; gap: 12px">{tile2(T, "Ощущается", "−9°")}{today}</div>'
    hours = ''.join(f'<div style="flex: 1; display: flex; flex-direction: column; align-items: center; gap: 6px">{tx(h, "caption", m)}{ic(T, i, 28)}{tx(t, "action")}</div>' for h, i, t in (('12', 'snow', '−3°'), ('15', 'cloud', '−2°'), ('18', 'cloud', '−5°'), ('21', 'moon', '−8°')))
    days = ''.join(f'<div style="display: flex; align-items: center; height: 56px; {"" if k == n_days - 1 else "box-shadow: inset 0 -1px 0 " + T["line"] + ";"}">{tx(d, "body", extra="width: 56px")}{ic(T, i, 28)}{SP}{tx(lo, "body", m, "width: 56px; text-align: right")}{tx(hi, "action", extra="width: 64px; text-align: right")}</div>' for k, (d, i, lo, hi) in enumerate(WEEK[:n_days]))
    note = row(ic(T, 'no-data', 24, T['warn_ink']) + tx('Нет сети', 'action', T['warn_ink']) + SP + tx('за 09:10', 'body', m), 10, 'height: 26px; margin: -6px 0 -10px; flex: none;') if offline else ''
    if parts:
        return now, meta_, card(T, f'<div style="display: flex">{hours}</div>', '16px 8px'), f'<div>{days}</div>'
    body = head(full, 'Погода') + note + now + f'<div style="display: flex; flex-direction: column; gap: 16px; color: {T["ink"]}">{meta_}{card(T, f"<div style={chr(34)}display: flex{chr(34)}>{hours}</div>", "16px 8px")}<div>{days}</div></div>'
    return home(full, 'offline' if offline else 'base', 'weather', sheet(full, body, label='Погода'))


# ----- Машина -----
TABS = [('car-top', 'Сводка'), ('trip', 'Поездка'), ('hand', 'Действия'), ('chip', 'Техника')]


def car_tabs(T, sel, count=4):
    """1 вкладка: ряда нет. 2: обе с подписью. 3-4: подпись у открытой, остальные иконкой."""
    r = 28 if T['theme'] == 'rivian' else 18
    out = ''
    for i, (icn, name) in enumerate(TABS[:count]):
        o = i == sel
        lab = o or count == 2
        out += f'<button type="button" role="tab" aria-selected="{"true" if o else "false"}" aria-label="{name}" style="{"flex: 1" if lab else "flex: none; width: 56px"}; height: 56px; border-radius: {r}px; background: {T["on_fill"] if o else T["ctl"]}; color: {T["on_ink"] if o else T["ink"]}; {ROLE["strong"]}; display: flex; align-items: center; justify-content: center"><span style="display: flex; align-items: center; gap: 8px">{ic(T, icn, 26)}{name if lab else ""}</span></button>'
    return f'<div role="tablist" aria-label="Вкладки страницы «Машина»" style="display: flex; gap: {8 if count == 2 else 6}px; flex: none">{out}</div>'


OK_W = {'FL': ('2,4', '14°'), 'FR': ('2,4', '14°'), 'RL': ('2,3', '12°'), 'RR': ('2,3', '12°')}


def car_box(T, data=OK_W, low=(), stale=False, cab='21°', **k):
    sv, kk = car(T, low=low, stale=stale, h=406, **k)
    cabin = f'<div style="position: absolute; left: 0; width: 344px; top: {214 * kk - 22:.0f}px; text-align: center; {ROLE["num"]}; {NUM} color: {T["ink"] if not stale else T["mute"]}">{cab}</div>' if cab else ''
    return f'<div style="position: relative; width: 344px; height: 434px; margin-top: 6px; flex: none">{sv}{cabin}{wheels(T, data, kk, low=low, stale=stale)}</div>'


def car_main(T):
    return home(T, 'base', 'car', sheet(T, head(T, 'Машина') + car_tabs(T, 0, 2) + car_box(T), gap=12, label='Машина'))


def car_open(T):
    d = dict(OK_W, FR=('1,9', '14°'))
    return home(T, 'warn', 'car', sheet(T, head(T, 'Машина') + car_tabs(T, 0, 2) + car_box(T, d, ('FR',), doors=('RL',), windows=('FR',), trunk=True), gap=12, label='Машина'))


def car_nodata(T):
    sv, kk = car(T, stale=True, h=300)
    body = (head(T, 'Машина') + car_tabs(T, 0, 2) + f'<div style="position: relative; height: 320px; margin-top: 8px; flex: none">{sv}</div>'
            + row(ic(T, 'no-data', 28, T['warn_ink']) + tx('Нет данных от машины', 'action'), 10, 'justify-content: center; height: 32px;') + btn(T, 'Подключить', 'restart', extra='width: 100%;'))
    return home(T, 'nodata', 'car', sheet(T, body, gap=12, label='Машина'))


def car_trip(T, parts=False):
    top = f'<div style="display: flex; align-items: baseline; justify-content: space-between"><div style="display: flex; align-items: baseline; gap: 8px">{tx("38", "display")}{tx("км", "title")}</div>{tx("52 мин", "value")}</div>'
    week = card(T, f'<div style="display: flex; align-items: baseline; justify-content: space-between">{tx("7 дней", "body", T["mute"])}{tx("266 км", "action")}</div>' + bars(T, [44, 31, 62, 18, 12, 61, 38], 6, 104, DAYS, 8), '16px', 14)
    ln = lambda l, v, last=False: f'<div style="display: flex; align-items: center; justify-content: space-between; height: 48px; {"" if last else "box-shadow: inset 0 -1px 0 " + T["line"] + ";"}">{tx(l, "body", T["mute"])}{tx(v, "action")}</div>'
    rows = f'<div>{ln("Расход", "20,9 кВт·ч/100 км")}{ln("Энергия", "7,9 кВт·ч")}{ln("Пробег", "18 240 км", True)}</div>'
    if parts:
        return top + week + rows
    return home(T, 'base', 'car', sheet(T, head(T, 'Машина') + car_tabs(T, 1, 2) + top + week + rows, gap=12, label='Машина'))


def act(T, icon, name, val='', on=False, wait=False, dis=False):
    bg = T['on_fill'] if on else T['card']
    c = T['on_ink'] if on else T['ink']
    r = T['r']['card']
    right = spinner(T, 32, 4) if wait else (ic(T, 'lock', 24, T['mute']) if dis else (tx(val, 'action') if val else ''))
    return f'<button type="button"{" disabled" if dis else ""} aria-pressed="{"true" if on else "false"}" style="height: 128px; border-radius: {r}px; padding: 16px; background: {bg}; color: {T["mute"] if dis else c}; text-align: left"><span style="height: 100%; display: flex; flex-direction: column; justify-content: space-between"><span style="display: flex; align-items: center; justify-content: space-between">{ic(T, icon, 36)}{right}</span>{tx(name, "action")}</span></button>'


def car_actions(T, moving=False):
    g = (act(T, 'trunk', 'Багажник', dis=moving) + act(T, 'car-window', 'Окна', wait=not moving) + act(T, 'shade', 'Шторка') + act(T, 'steering-heat', 'Руль', on=True))
    seat = card(T, f'<div style="display: flex; align-items: center; justify-content: space-between">{row(ic(T, "seat-heat", 36) + tx("Сиденье", "action"), 10)}</div>' + seg(T, ['0', '1', '2'], 2, 'Обогрев сиденья', h=64), '16px', 14, 'flex: none;')
    return home(T, 'base', 'car', sheet(T, head(T, 'Машина') + car_tabs(T, 2) + f'<div style="display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 12px">{g}</div>' + seat, gap=12, label='Машина'))


def car_actions_moving(T):
    return car_actions(T, True)


def car_tech(T):
    items = [('Батарея', '18', '°C'), ('Ресурс', '98', '%'), ('Ячейки', '12', 'мВ'), ('Бортсеть', '14,0', 'В'), ('Мощность', '16', 'кВт'), ('Мотор', '42', '°C')]
    g = ''.join(card(T, tx(l, 'caption', T['mute']) + tx(f'{v}<span style="font-size: 18px; font-weight: 500; color: {T["mute"]}"> {u}</span>', 'value'), '16px', 6, 'height: 104px; justify-content: center;') for l, v, u in items)
    pack = card(T, f'<div style="display: flex; align-items: baseline; justify-content: space-between">{tx("Энергия", "body", T["mute"])}{tx("54,0 из 87 кВт·ч", "strong", extra="white-space: nowrap")}</div>' + soc_bar(T, 62), '18px 16px', 14)
    return home(T, 'base', 'car', sheet(T, head(T, 'Машина') + car_tabs(T, 3) + pack + f'<div style="display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 12px">{g}</div>', gap=12, label='Машина'))


# ================= Панели на всю область =================
def panel(T, inner, active, v='base', under=MAP, **k):
    return frame(T, menu(T, v, active), sheet(T, inner, 1164, 100, under, panel=True, **k))


APPS = [('2', '2ГИС', 'в окне'), ('Я', 'Навигатор', 'в окне'), ('Y', 'YouTube Music', 'в окне'), ('М', 'Яндекс Музыка', 'в окне'), ('T', 'Telegram', 'пополам'), ('В', 'ВКонтакте', 'в окне'), ('К', 'Кинопоиск', 'весь экран'),
        ('Y', 'YouTube', 'весь экран'), ('П', 'Погода', 'в окне'), ('К', 'Камера', 'весь экран'), ('Р', 'Радио', 'весь экран'), ('Т', 'Телефон', 'весь экран'), ('Б', 'Браузер', 'в окне'), ('Ф', 'Файлы', 'в окне'), ('Н', 'Настройки', 'весь экран'), ('З', 'Заметки', 'в окне'), ('К', 'Календарь', 'в окне'), ('П', 'Подкасты', 'в окне'), ('К', 'Книги', 'в окне'), ('Д', 'Диктофон', 'в окне'), ('Р', 'Рутуб', 'весь экран')]


def app_btn(T, letter, name, i=0, mono=None, sel=False, cust=None):
    o = f'box-shadow: inset 0 0 0 3px {T["on_fill"]};' if sel else ''
    return f'<button type="button" style="width: 152px; height: 124px; border-radius: {T["r"]["card"]}px; background: {T["card"] if sel else "transparent"}; color: {T["ink"]}; {o}"><span style="display: flex; flex-direction: column; align-items: center; gap: 10px">{app_tile(T, letter, 72, mono, i)}<span style="{ROLE["caption"]}; width: 144px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap">{name}</span></span></button>'


def apps_body(T, pop=''):
    h = head(T, 'Приложения', ibtn(T, 'search', 'Поиск'))
    favs = [('', 'Карты', 'map'), ('', 'Навигатор', 'route'), ('', 'Телефон', 'phone'), ('', 'Музыка', 'music'), ('', 'Камера', 'camera'), ('2', '2ГИС', None)]
    fr = ''.join(app_btn(T, l, nm, i, mo, sel=bool(pop) and nm == 'Музыка') for i, (l, nm, mo) in enumerate(favs))
    fr += f'<button type="button" aria-label="Добавить ярлык" style="width: 152px; height: 124px; background: transparent; color: {T["mute"]}"><span style="display: flex; flex-direction: column; align-items: center; gap: 10px"><span style="width: 72px; height: 72px; border-radius: {20 if T["theme"] == "rivian" else 23}px; box-shadow: inset 0 0 0 2px {T["line"]}; display: flex; align-items: center; justify-content: center">{ic(T, "plus", 32)}</span><span style="{ROLE["caption"]}">Добавить</span></span></button>'
    grid = ''.join(app_btn(T, l, nm, i) for i, (l, nm, _) in enumerate(APPS[:21]))
    g = 'display: grid; grid-template-columns: repeat(7, 152px); justify-content: space-between; row-gap: 4px'
    return (h + f'<div style="{g}; padding-bottom: 12px; box-shadow: inset 0 -1px 0 {T["line"]}">{fr}</div><div style="{g}">{grid}</div>' + pop)


def apps(T):
    return panel(T, apps_body(T), 'apps', gap=12, pad=24, label='Приложения')


def apps_widget(T):
    favs = [('Карты', 'map'), ('Телефон', 'phone'), ('Музыка', 'music'), ('Камера', 'camera')]
    add = apps_body(T)
    add = add[add.index('<button type="button" aria-label="Добавить ярлык"'):]
    add = add[:add.index('</button>') + 9]
    g = 'display: grid; grid-template-columns: repeat(5, 144px); justify-content: space-between; row-gap: 4px'
    fr = ''.join(app_btn(T, '', nm, i, mo).replace('width: 152px', 'width: 144px') for i, (nm, mo) in enumerate(favs)) + add.replace('width: 152px', 'width: 144px')
    grid = ''.join(app_btn(T, l, nm, i).replace('width: 152px', 'width: 144px') for i, (l, nm, _) in enumerate(APPS[:15]))
    left = f'<div style="width: 756px; flex: none; display: flex; flex-direction: column; gap: 12px"><div style="{g}; padding-bottom: 12px; box-shadow: inset 0 -1px 0 {T["line"]}">{fr}</div><div style="{g}">{grid}</div></div>'
    w = f'<div data-picture-slot style="width: 336px; height: 516px; flex: none; border-radius: {T["r"]["card"]}px; background: {T["card"]}; color: {T["mute"]}; display: flex; align-items: center; justify-content: center; {ROLE["body"]}">Виджет Android</div>'
    return panel(T, head(T, 'Приложения', ibtn(T, 'search', 'Поиск')) + f'<div style="display: flex; justify-content: space-between">{left}{w}</div>', 'apps', gap=12, pad=24, label='Приложения')


def menu_item(T, icon, name, right='', danger=False, sw=False):
    c = T['danger'] if danger else T['ink']
    if sw:
        return f'<div style="height: 60px; padding: 0 4px 0 16px; display: flex; align-items: center; gap: 14px">{ic(T, icon, 26)}<span style="{ROLE["body"]}; flex: 1">{name}</span>{right}</div>'
    return f'<button type="button" style="height: 60px; width: 100%; padding: 0 16px; background: transparent; color: {c}; border-radius: 16px"><span style="display: flex; align-items: center; gap: 14px">{ic(T, icon, 26)}<span style="{ROLE["body"]}; flex: 1; text-align: left">{name}</span>{right}</span></button>'


def shortcut_menu(T):
    bg = {'RD': '#24262B', 'RL': '#FFFFFF', 'HD': '#2A344B', 'HL': '#FFFFFF'}[T['key']]
    items = (menu_item(T, 'pencil', 'Переименовать') + menu_item(T, 'image', 'Своя картинка') + menu_item(T, 'icon-pack', 'Набор иконок', ic(T, 'chevron-right', 24, T['mute']))
             + menu_item(T, 'monochrome', 'Монохром', switch(T, True, 'Монохром'), sw=True) + menu_item(T, 'reset', 'Сбросить иконку') + menu_item(T, 'trash', 'Убрать ярлык', danger=True))
    pop = f'<div role="menu" aria-label="Ярлык «Музыка»" style="position: absolute; left: 676px; top: 100px; width: 344px; box-sizing: border-box; padding: 8px; border-radius: {T["r"]["sheet"]}px; background: {bg}; box-shadow: {T["shadow"]}, inset 0 0 0 1px {T["sheet_border"]}; z-index: 6">{items}</div>'
    return panel(T, apps_body(T, pop), 'apps', gap=12, pad=24, label='Приложения')


def icon_pack(T):
    glyphs = ['music', 'play', 'widget', 'data', 'bell', 'home', 'map', 'route', 'place', 'phone', 'camera', 'image', 'cloud', 'sun', 'moon', 'bolt', 'station', 'battery', 'car', 'key', 'search', 'palette', 'clock', 'trip', 'wifi', 'bluetooth', 'icon-pack', 'terminal']
    cells = ''.join(f'<button type="button" aria-label="Иконка {i + 1}" style="width: 88px; height: 88px; border-radius: 24px; background: {T["card"]}; color: {T["ink"]}; display: flex; align-items: center; justify-content: center; {"box-shadow: inset 0 0 0 3px " + T["on_fill"] + ";" if i == 0 else ""}">{ic(T, g, 40)}</button>' for i, g in enumerate(glyphs))
    packs = ''.join(f'<button type="button" style="height: 64px; padding: 0 16px; border-radius: 18px; background: {T["ctl"] if i == 0 else "transparent"}; color: {T["ink"]}; text-align: left; {ROLE["strong" if i == 0 else "body"]}">{p}</button>' for i, p in enumerate(('Набор 1', 'Набор 2', 'Набор 3')))
    left = f'<div style="width: 260px; flex: none; display: flex; flex-direction: column; gap: 8px">{packs}{SP}{card(T, row(app_tile(T, "", 72, "music") + tx("Музыка", "strong"), 16), "16px")}</div>'
    search = f'<div style="display: flex; align-items: center; gap: 12px; height: 56px; padding: 0 18px; border-radius: 28px; background: {T["ctl"]}; color: {T["mute"]}; flex: none">{ic(T, "search", 24)}<label style="{ROLE["body"]}">Поиск</label></div>'
    right = f'<div style="flex: 1; min-width: 0; display: flex; flex-direction: column; gap: 16px">{search}<div style="display: grid; grid-template-columns: repeat(7, 88px); justify-content: space-between; row-gap: 14px">{cells}</div></div>'
    h = f'<header style="display: flex; align-items: center; gap: 12px; height: 56px; flex: none">{ibtn(T, "chevron-left", "Назад")}<h1 style="margin: 0; flex: 1; {ROLE["title"]}">Набор иконок</h1>{btn(T, "Готово", h=56)}</header>'
    return panel(T, h + f'<div style="display: flex; gap: 24px; flex: 1; min-height: 0">{left}{right}</div>', 'apps', gap=20, pad=24, label='Набор иконок')


# ================= Настройки =================
SECTIONS = [('layout', 'Слоты'), ('widget', 'Меню и вкладки'), ('palette', 'Оформление'), ('data', 'Машина и данные'), ('key', 'Доступ')]


def settings(T, sel, title, content, back=False, extra='', v='base'):
    nav = ''
    for i, (icn, n_) in enumerate(SECTIONS):
        o = i == sel
        nav += f'<button type="button" aria-current="{"page" if o else "false"}" style="height: 64px; padding: 0 16px; border-radius: {32 if T["theme"] == "rivian" else 20}px; background: {T["ctl"] if o else "transparent"}; color: {T["ink"]}"><span style="display: flex; align-items: center; gap: 14px">{ic(T, icn, 26, T["acc_ink"] if o else None)}<span style="{ROLE["strong" if o else "body"]}; white-space: nowrap">{n_}</span></span></button>'
    left = f'<div style="width: 256px; flex: none; display: flex; flex-direction: column; gap: 8px"><div style="height: 56px; display: flex; align-items: center; padding-left: 16px; margin-bottom: 8px">{tx("Настройки", "title")}</div>{nav}</div>'
    b = ibtn(T, 'chevron-left', 'Назад') if back else ''
    h = f'<header style="display: flex; align-items: center; gap: 12px; height: 56px; flex: none">{b}<h1 style="margin: 0; flex: 1; {ROLE["title"]}">{title}</h1>{extra}{ibtn(T, "close", "Закрыть")}</header>'
    right = f'<div style="flex: 1; min-width: 0; display: flex; flex-direction: column; gap: 16px">{h}{content}</div>'
    return panel(T, f'<div style="display: flex; gap: 24px; flex: 1; min-height: 0">{left}{right}</div>', 'settings', v, pad=20, label='Настройки')


def srow(T, label, ctrl, icon=None, last=False, h=64, mute=False):
    ln = '' if last else f'box-shadow: inset 0 -1px 0 {T["line"]};'
    i = ic(T, icon, 26, T['mute'] if mute else None) if icon else ''
    return f'<div style="display: flex; align-items: center; gap: 14px; height: {h}px; flex: none; {ln}">{i}{tx(label, "body", T["mute"] if mute else None, "flex: 1; min-width: 0; white-space: nowrap")}{ctrl}</div>'


def two(T, a_, b_, last=False):
    ln = '' if last else f'box-shadow: inset 0 -1px 0 {T["line"]};'
    half = lambda x: f'<div style="flex: 1; display: flex; align-items: center; justify-content: space-between; gap: 12px">{tx(x[0], "body", extra="white-space: nowrap")}{x[1]}</div>'
    return f'<div style="display: flex; align-items: center; gap: 40px; height: 64px; flex: none; {ln}">{half(a_)}{half(b_)}</div>'


def ratio_card(T, a_, b_, name, on):
    c = T['on_fill'] if on else T['mute']
    lb = f'<span style="flex: {a_}; border-radius: 8px; background: {c}; opacity: {1 if on else 0.7}"></span><span style="flex: {b_}; border-radius: 8px; background: {c}; opacity: {0.45 if on else 0.35}"></span>'
    o = f'box-shadow: inset 0 0 0 3px {T["on_fill"]};' if on else ''
    return f'<button type="button" aria-pressed="{"true" if on else "false"}" style="flex: 1; height: 88px; border-radius: 20px; background: {T["ctl"]}; color: {T["ink"]}; padding: 0 18px; {o}"><span style="display: flex; align-items: center; gap: 14px"><span style="flex: 1; height: 48px; display: flex; gap: 5px">{lb}</span><span style="{ROLE["strong"]}; {NUM}">{name}</span></span></button>'


def set_slots(T, widgets=False):
    top = f'<div style="display: flex; gap: 12px; flex: none">{ratio_card(T, 1, 2, "1:2", True)}{ratio_card(T, 1, 1, "1:1", False)}{ratio_card(T, 2, 1, "2:1", False)}<button type="button" aria-label="Поменять стороны" style="width: 88px; height: 88px; border-radius: 20px; background: {T["ctl"]}; color: {T["ink"]}; display: flex; align-items: center; justify-content: center">{ic(T, "swap-sides", 32)}</button></div>'

    def one(name, letter, app, i, scale):
        a1 = f'<button type="button" style="height: 80px; border-radius: 18px; padding: 0 14px; background: {T["ctl"]}; color: {T["ink"]}"><span style="display: flex; align-items: center; gap: 14px">{app_tile(T, letter, 52, None, i)}<span style="{ROLE["strong"]}; flex: 1; text-align: left; white-space: nowrap">{app}</span>{ic(T, "chevron-right", 24, T["mute"])}</span></button>'
        md = seg(T, ['Окно', 'Пополам', 'Экран'], 0, 'Как открывать')
        return card(T, tx(name, 'body', T['mute']) + a1 + md + f'<div>{srow(T, "Масштаб", stepper(T, scale, "Масштаб"))}{srow(T, "Автозапуск", switch(T, True, "Автозапуск"))}{srow(T, "Вернуть после сна", switch(T, True, "Вернуть после сна"), last=True)}</div>', '16px 18px 4px', 12, 'flex: 1; min-width: 0;')
    def wid():
        t = f'<span style="flex: none; width: 52px; height: 52px; border-radius: {15 if T["theme"] == "rivian" else 17}px; background: {T["card"]}; display: flex; align-items: center; justify-content: center">{ic(T, "widget", 30)}</span>'
        a1 = f'<button type="button" style="height: 80px; border-radius: 18px; padding: 0 14px; background: {T["ctl"]}; color: {T["ink"]}"><span style="display: flex; align-items: center; gap: 14px">{t}<span style="{ROLE["strong"]}; flex: 1; text-align: left; white-space: nowrap">Виджеты</span>{ic(T, "chevron-right", 24, T["mute"])}</span></button>'
        names = ('music', 'Музыка'), ('bolt', 'Заряд'), ('station', 'Станции'), ('snow', 'Погода'), ('car', 'Машина')
        line = ''.join(f'<span role="img" aria-label="{n_}" style="width: 56px; height: 56px; display: flex; align-items: center; justify-content: center">{ic(T, i, 30)}</span>' for i, n_ in names)
        return card(T, tx('Малый', 'body', T['mute']) + a1 + seg(T, ['Листать', 'Один'], 0, 'Показ') + f'<div style="display: flex; justify-content: space-between; height: 64px; align-items: center">{line}</div>', '16px 18px 4px', 12, 'flex: 1; min-width: 0;')
    if widgets:
        return settings(T, 0, 'Слоты', top + f'<div style="display: flex; gap: 12px">{wid()}{one("Большой", "2", "2ГИС", 0, "100 %")}</div>')
    return settings(T, 0, 'Слоты', top + f'<div style="display: flex; gap: 12px">{one("Малый", "Y", "YouTube Music", 2, "90 %")}{one("Большой", "2", "2ГИС", 0, "100 %")}</div>')


def content_seg(T, sel):
    """Что показывает слот. Стоит в шапке выбора."""
    return seg(T, ['Приложение', 'Виджеты'], sel, 'Содержимое слота', w=320)


def picker_body(T, sel_i, seg_w=572):
    s = f'<div style="display: flex; align-items: center; gap: 12px; height: 56px; padding: 0 18px; border-radius: 28px; background: {T["ctl"]}; color: {T["mute"]}; width: 260px; flex: none; box-sizing: border-box">{ic(T, "search", 24)}<label style="{ROLE["body"]}">Поиск</label></div>'
    f = f'<div style="display: flex; gap: 12px; flex: none">{s}{seg(T, ["Все", "Карты", "Музыка", "Видео", "Связь"], 0, "Тип", w=seg_w)}</div>'
    MODE = {'в окне': 'window', 'пополам': 'split', 'весь экран': 'expand'}
    it = ''
    for i, (l, nm, m) in enumerate(APPS[:12]):
        sel = i == sel_i
        it += f'<button type="button" style="height: 96px; border-radius: 20px; padding: 0 16px; background: {T["card"]}; color: {T["ink"]}; {"box-shadow: inset 0 0 0 3px " + T["on_fill"] + ";" if sel else ""}"><span style="display: flex; align-items: center; gap: 14px">{app_tile(T, l, 60, None, i)}<span style="flex: 1; min-width: 0; text-align: left">{tx(nm, "strong", extra="white-space: nowrap; overflow: hidden; text-overflow: ellipsis")}<span style="display: flex; align-items: center; gap: 6px; color: {T["mute"]}; {ROLE["caption"]}">{ic(T, MODE[m], 20)}{m}</span></span></span></button>'
    g = f'<div style="display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 12px">{it}</div>'
    return f + g


def set_picker(T):
    return settings(T, 0, 'Малый слот', picker_body(T, 2), back=True, extra=content_seg(T, 0))


def set_menu(T):
    rows = [('clock', 'Время и дата', None), ('snow', 'Погода', True), ('bolt', 'Заряд', True), ('networks', 'Wi-Fi и Bluetooth', True), ('car', 'Машина', True), ('station', 'Станции', True), ('phone', 'Телефон', False)]
    out = ''
    for i, (icn, nm, on) in enumerate(rows):
        g = f'<span style="color: {T["mute"]}; opacity: {0.35 if on is None else 1}; display: flex; width: 32px; height: 56px; align-items: center; justify-content: center">{ic(T, "grip", 26)}</span>'
        c = '' if on is None else switch(T, on, nm)
        ln = '' if i == len(rows) - 1 else f'box-shadow: inset 0 -1px 0 {T["line"]};'
        out += f'<div style="display: flex; align-items: center; gap: 14px; height: 62px; {ln}">{g}{ic(T, icn, 26)}{tx(nm, "body", extra="flex: 1; white-space: nowrap")}{c}</div>'
    left = f'<div style="flex: 1; min-width: 0">{card(T, out, "4px 18px 4px 10px", 0)}</div>'
    tabs = ''.join(srow(T, nm, switch(T, on, nm), icn, last=i == 3, h=60) for i, (icn, nm, on) in enumerate((('car-top', 'Сводка', True), ('trip', 'Поездка', True), ('hand', 'Действия', False), ('chip', 'Техника', False))))
    r1 = card(T, tx('Страница «Машина»', 'strong', extra='height: 44px; display: flex; align-items: center') + tabs, '8px 18px 4px', 0, 'flex: none;')
    return settings(T, 1, 'Меню и вкладки', f'<div style="display: flex; gap: 12px; align-items: flex-start">{left}<div style="flex: 1; min-width: 0">{r1}</div></div>')


def mini(kind, light):
    """Миниатюра темы в выборе: своя палитра, не зависит от текущей темы."""
    M = tk.THEMES[('R' if kind == 'rivian' else 'H') + ('L' if light else 'D')]
    acc = M['acc']
    r = 9 if kind == 'rivian' else 6
    g = f'<span style="position: absolute; left: -20px; top: -10px; width: 90px; height: 90px; border-radius: 50%; background: {acc}; opacity: 0.5; filter: blur(24px)"></span>' if kind == 'rivian' else ''
    pill = lambda h, on: f'<span style="width: 18px; height: {h}px; border-radius: {r}px; background: {M["on_fill"] if on else M["menu"]}"></span>'
    s1 = 'linear-gradient(160deg, #3b1030, #b0338a 55%, #d7c21c)'
    return f'<span style="position: relative; display: flex; gap: 6px; height: 92px; box-sizing: border-box; padding: 8px; border-radius: 16px; overflow: hidden; background: {M["bg"]}">{g}<span style="position: relative; display: flex; flex-direction: column; gap: 5px">{pill(34, False)}{pill(18, True)}{pill(18, True)}</span><span style="position: relative; width: 74px; border-radius: {12 if kind == "rivian" else 14}px; background: {s1}"></span><span style="position: relative; flex: 1; border-radius: {12 if kind == "rivian" else 14}px; background: #232C40"></span></span>'


def set_look(T):
    riv = T['theme'] == 'rivian'

    def tc(kind, name, on):
        o = f'box-shadow: inset 0 0 0 3px {T["on_fill"]};' if on else ''
        ch = f'<span style="width: 32px; height: 32px; border-radius: 16px; background: {T["on_fill"]}; color: {T["on_ink"]}; display: flex; align-items: center; justify-content: center">{ic(T, "check", 22)}</span>' if on else ''
        return f'<button type="button" aria-pressed="{"true" if on else "false"}" style="flex: 1; padding: 12px; border-radius: {T["r"]["card"]}px; background: {T["card"]}; color: {T["ink"]}; {o}"><span style="display: flex; flex-direction: column; gap: 10px">{mini(kind, T["light"])}<span style="display: flex; align-items: center; justify-content: space-between; height: 32px; padding: 0 4px; {ROLE["strong"]}">{name}{ch}</span></span></button>'
    themes = f'<div style="display: flex; gap: 12px; flex: none">{tc("rivian", "Rivian", riv)}{tc("hyper", "HyperOS", not riv)}</div>'
    var = 1 if not T['light'] else 2
    common = [srow(T, 'Вариант', seg(T, ['Как в машине', 'Тёмная', 'Светлая'], var, 'Вариант', w=496)), two(T, ('Меню', seg(T, ['Слева', 'Справа'], 0, 'Сторона меню', w=212)), ('Время', seg(T, ['24 ч', '12 ч'], 0, 'Формат времени', w=180)))]
    if riv:
        dots_ = ''
        for i, (nm, _, c) in enumerate(tk.ACCENTS):
            cc = '{{accent}}' if i == 0 else c
            rg = f'<span style="position: absolute; inset: 0; border-radius: 28px; box-shadow: inset 0 0 0 3px {T["ink"]}"></span>' if i == 0 else ''
            bd = f'box-shadow: 0 0 0 1px {T["line"]};' if nm == 'Белый' else ''
            dots_ += f'<button type="button" aria-label="{nm}" aria-pressed="{"true" if i == 0 else "false"}" style="position: relative; width: 56px; height: 56px; background: transparent; display: flex; align-items: center; justify-content: center"><span style="width: 40px; height: 40px; border-radius: 20px; background: {cc}; {bd}"></span>{rg}</button>'
        pal = f'<div style="display: flex; justify-content: space-between; height: 80px; align-items: center; box-shadow: inset 0 -1px 0 {T["line"]}">{dots_}</div>'
        sl = f'<div style="width: 496px; display: flex; align-items: center; gap: 16px"><span role="slider" aria-label="Свечение" aria-valuenow="60" style="position: relative; flex: 1; height: 56px; display: flex; align-items: center"><span style="width: 100%; height: 12px; border-radius: 6px; background: {T["ctl"]}"><span style="display: block; width: 60%; height: 12px; border-radius: 6px; background: {T["on_fill"]}"></span></span><span style="position: absolute; left: 60%; margin-left: -18px; width: 36px; height: 36px; border-radius: 18px; background: {"#FFFFFF"}; box-shadow: 0 2px 8px rgba(0,0,0,0.35)"></span></span>{tx("60 %", "strong", extra="width: 56px; text-align: right")}</div>'
        body = card(T, pal + ''.join(common) + srow(T, 'Свечение', sl) + two(T, ('Размытие', switch(T, True, 'Размытие')), ('Ореол слотов', switch(T, True, 'Ореол слотов')), last=True), '0 18px', 0, 'flex: none;')
    else:
        body = card(T, ''.join(common), '0 18px', 0, 'flex: none;')
    return settings(T, 2, 'Оформление', themes + body)


def edit_value(T, value, label):
    r = 28 if T['theme'] == 'rivian' else T['r']['pill']
    return f'<button type="button" aria-label="{label}, {value}, изменить" style="height: 56px; padding: 0 18px 0 20px; border-radius: {r}px; background: {T["ctl"]}; color: {T["ink"]}"><span style="display: flex; align-items: center; gap: 12px">{tx(value, "strong", extra=NUM + " white-space: nowrap")}{ic(T, "pencil", 24, T["mute"])}</span></button>'


def cap_field(T):
    r = 28 if T['theme'] == 'rivian' else T['r']['pill']
    cur = f'<span aria-hidden="true" style="width: 2px; height: 28px; margin: 0 8px 0 2px; background: {T["acc_ink"]}"></span>'
    f = f'<span role="textbox" aria-label="Ёмкость батареи" style="height: 56px; box-sizing: border-box; padding: 0 18px 0 20px; border-radius: {r}px; background: {T["ctl"]}; box-shadow: inset 0 0 0 2px {T["acc_ink"]}; display: flex; align-items: center">{tx("87,04", "strong", extra=NUM)}{cur}{tx("кВт·ч", "body", T["mute"])}</span>'
    return row(f + ibtn(T, 'check', 'Готово', on=True), 8)


def set_capacity(T):
    kb = f'<div data-picture-slot style="position: absolute; left: 0; right: 0; top: 344px; height: 312px; z-index: 6; background: {"#D5D8DE" if T["light"] else "#23262C"}; color: {T["mute"]}; display: flex; align-items: center; justify-content: center; {ROLE["body"]}">Системная клавиатура</div>'
    s = set_data(T, cap_field(T))
    i = s.rindex('</div><img') if '</div><img' in s else None
    return s[:i] + kb + s[i:]


CAR_NAME, TRIM = 'BYD Song Plus', 'Flagship 605 км'


def car_label(T, name=CAR_NAME, trim=TRIM, size=20):
    return f'<span style="display: flex; flex-direction: column; align-items: flex-start">{tx(name, "strong", extra=f"white-space: nowrap; font-size: {size}px")}{tx(trim, "caption", T["mute"], "white-space: nowrap")}</span>'


def param(T, label, value, edited=False, field=None):
    """Характеристика машины. Изменённое значение отличает кнопка возврата к значению комплектации."""
    r = ibtn(T, 'reset', f'{label}, вернуть значение комплектации') if edited else ''
    return srow(T, label, field or row(r + edit_value(T, value, label), 8))


def set_data(T, cap=None, edited=False, toast=''):
    ln = f'box-shadow: inset 0 -1px 0 {T["line"]}'
    pick = f'<button type="button" style="height: 80px; width: 100%; background: transparent; color: {T["ink"]}; {ln}"><span style="display: flex; align-items: center; gap: 14px">{ic(T, "car", 32)}<span style="flex: 1">{car_label(T)}</span>{ic(T, "chevron-right", 24, T["mute"])}</span></button>'
    c1 = card(T, pick + param(T, 'Ёмкость', '85,5 кВт·ч' if edited else '87,04 кВт·ч', edited, cap) + param(T, 'Быстрая зарядка', '120 кВт' if edited else '140 кВт', edited)
              + param(T, 'Зарядка дома', '3,5 кВт' if edited else '7 кВт', edited) + param(T, 'Паспортный запас', '605 км') + param(T, 'Минимум в шинах', '2,1 бар').replace(ln + ';', ''), '0 18px', 0, 'flex: none;')
    c2 = card(T, srow(T, 'Источник', seg(T, ['Машина', 'Демо'], 0, 'Источник данных', w=232)) + srow(T, 'Порог заряда', stepper(T, '20 %', 'Порог заряда')) + srow(T, 'Давление', seg(T, ['бар', 'кПа', 'psi'], 0, 'Единицы давления', w=232), last=True), '0 18px', 0, 'flex: none;')
    chk = f'<button type="button" style="height: 64px; width: 100%; background: transparent; color: {T["ink"]}; {ln}"><span style="display: flex; align-items: center; gap: 14px"><span style="{ROLE["body"]}; flex: 1; text-align: left; white-space: nowrap">Проверка команд</span>{tx("2 из 5", "body", T["mute"])}{ic(T, "chevron-right", 24, T["mute"])}</span></button>'
    fav = chk.replace('Проверка команд', 'Избранные станции').replace('2 из 5', '3').replace(ln, '')
    c3 = card(T, srow(T, 'Управление машиной', switch(T, True, 'Управление машиной')) + chk + fav, '0 18px', 0, 'flex: none;')
    return settings(T, 3, 'Машина и данные', f'<div style="display: flex; gap: 12px; align-items: flex-start"><div style="width: 452px; flex: none">{c1}</div><div style="flex: 1; min-width: 0; display: flex; flex-direction: column; gap: 12px">{c2}{c3}</div></div>{toast}')


def set_data_edited(T):
    return set_data(T, edited=True)


def set_data_reset(T):
    """После выбора комплектации: правки сброшены, их можно вернуть. Сообщение внизу по центру панели."""
    t = floating(T, ic(T, 'reset', 28) + tx('Правки сброшены', 'strong', extra='padding: 0 8px 0 4px; white-space: nowrap') + btn(T, 'Вернуть', kind='ghost', h=56), 'left: 50%; bottom: 16px; transform: translateX(-50%);', '8px 8px 8px 20px')
    return set_data(T, toast=t)


def cars_body(T, models, trims, sel):
    """Каталог: модели слева, комплектации справа. trims: [(имя, ёмкость, быстрая, от сети)]."""
    left = ''.join(f'<button type="button" style="height: 64px; padding: 0 16px; border-radius: 18px; background: {T["ctl"] if i == 0 else "transparent"}; color: {T["ink"]}; text-align: left; {ROLE["strong" if i == 0 else "body"]}">{m}</button>' for i, m in enumerate(models))
    v = lambda i, s: f'<span style="display: flex; align-items: center; gap: 6px; white-space: nowrap">{ic(T, i, 20)}{s}</span>'
    right = ''
    for i, (n_, c, f, a) in enumerate(trims):
        o = f'box-shadow: inset 0 0 0 3px {T["on_fill"]};' if i == sel else ''
        right += f'<button type="button" aria-pressed="{"true" if i == sel else "false"}" style="height: 88px; padding: 0 20px; border-radius: 20px; background: {T["card"]}; color: {T["ink"]}; flex: none; {o}"><span style="display: flex; align-items: center; gap: 16px"><span style="flex: 1; display: flex; flex-direction: column; align-items: flex-start; gap: 2px">{tx(n_, "strong", extra="white-space: nowrap")}<span style="display: flex; gap: 16px; {ROLE["caption"]}; color: {T["mute"]}">{v("battery", c)}{v("station", f)}{v("home", a)}</span></span>{ic(T, "check", 28) if i == sel else ""}</span></button>'
    return f'<div style="display: flex; gap: 24px; flex: 1; min-height: 0"><div style="width: 260px; flex: none; display: flex; flex-direction: column; gap: 8px">{left}</div><div style="flex: 1; min-width: 0; display: flex; flex-direction: column; gap: 12px">{right}</div></div>'


ONE_CAR = ([CAR_NAME], [(TRIM, '87,04 кВт·ч', '140 кВт', '7 кВт')], 0)


def set_car(T):
    return settings(T, 3, 'Автомобиль', cars_body(T, *ONE_CAR), back=True)


def set_car_list(T):
    """Каталог из нескольких машин: тот же экран."""
    trims = [(TRIM, '87,04 кВт·ч', '140 кВт', '7 кВт'), ('Комплектация 2', '71,8 кВт·ч', '90 кВт', '7 кВт')]
    return settings(T, 3, 'Автомобиль', cars_body(T, [CAR_NAME, 'Автомобиль 2', 'Автомобиль 3'], trims, 0), back=True)


def set_stations(T):
    data = [('Станция 1', ('120 кВт', '3,2 км'), True), ('Станция 2', ('150 кВт', '5,8 км'), True), ('Станция 3', ('60 кВт', '6,4 км'), True), ('Станция 4', ('22 кВт', '9,1 км'), False), ('Станция 5', ('60 кВт', '11 км'), False), ('Станция 6', ('120 кВт', '14 км'), False)]
    out = ''
    for i, (nm, v, on) in enumerate(data):
        ln = '' if i == len(data) - 1 else f'box-shadow: inset 0 -1px 0 {T["line"]};'
        pen = ibtn(T, 'pencil', f'Переименовать: {nm}', bg='transparent') if on else ''
        out += f'<div style="display: flex; align-items: center; gap: 14px; height: 80px; flex: none; {ln}">{ic(T, "station", 28)}{tx(nm, "body", extra="white-space: nowrap")}{meta(T, *v, role="body", gap=14)}{SP}{pen}{switch(T, on, nm)}</div>'
    return settings(T, 3, 'Избранные станции', card(T, out, '0 18px', 0, 'flex: none;'), back=True)


def set_verify(T):
    ok = row(tx('проверено', 'body', T['mute']) + ic(T, 'check', 26, T['ok_ink']), 10)
    go = btn(T, 'Проверить', kind='ghost', h=56, dis=True)  # пока ждём ответа по шторке, остальные недоступны
    bad = row(tx('не сработало', 'body', T['warn_ink'], 'white-space: nowrap') + ic(T, 'alert', 26, T['warn_ink']) + go, 12)
    ask = row(tx('Сработало?', 'strong') + btn(T, 'Да', h=56) + btn(T, 'Нет', kind='ghost', h=56), 12)
    rows = [('trunk', 'Багажник', ok), ('car-window', 'Окна', ok), ('shade', 'Шторка', ask), ('steering-heat', 'Руль', bad), ('seat-heat', 'Сиденье', go)]
    return settings(T, 3, 'Проверка команд', card(T, ''.join(srow(T, n_, c, i, last=k == 4, h=80) for k, (i, n_, c) in enumerate(rows)), '0 18px', 0, 'flex: none;'), back=True)


def set_access(T, off=False, yielded=False, connecting=False, until=False):
    ok = lambda s: row(tx(s, 'body', T['mute']) + ic(T, 'check', 26, T['ok_ink']), 10)
    rows = [('terminal', 'Отладка', ok('подключена')), ('window', 'Окна приложений', ok('работают')), ('car', 'Данные машины', ok('поступают')), ('home', 'Домашний экран', btn(T, 'Назначить', kind='main', h=56)), ('music', 'Управление плеером', ok('разрешено')), ('place', 'Геопозиция', btn(T, 'Разрешить', kind='ghost', h=56))]
    if off:  # одна причина, одна кнопка: у зависимых строк только слова
        no = lambda s: tx(s, 'body', T['mute'])
        rows[:3] = [('terminal', 'Отладка', btn(T, 'Подключить', kind='main', h=56)), ('window', 'Окна приложений', no('не работают')), ('car', 'Данные машины', no('не поступают'))]
        rows[3] = ('home', 'Домашний экран', ok('назначен'))
        rows[5] = ('place', 'Геопозиция', ok('разрешено'))
    if until:  # разрешение живёт до перезагрузки
        rows[0] = ('terminal', 'Отладка', ok('подключена до перезагрузки'))
        rows[3] = ('home', 'Домашний экран', ok('назначен'))
        rows[5] = ('place', 'Геопозиция', ok('разрешено'))
    if connecting:  # подключается сам, кнопка пробует сразу
        rows[0] = ('terminal', 'Отладка', row(tx('подключается', 'body', T['mute'], 'white-space: nowrap') + btn(T, 'Подключить', kind='main', h=56), 16))
    if yielded:  # кнопку «Домой» на время забрала система
        rows[3] = ('home', 'Домашний экран', row(tx('временно снят', 'body', T['warn_ink'], 'white-space: nowrap') + btn(T, 'Назначить', kind='main', h=56), 16))
        rows[5] = ('place', 'Геопозиция', ok('разрешено'))
    out = ''.join(srow(T, n_, c, i, last=k == 5) for k, (i, n_, c) in enumerate(rows))
    ft = f'<div style="display: flex; align-items: center; justify-content: space-between; padding: 0 18px">{tx("better 0.1.0", "body", T["mute"])}{btn(T, "Лицензии", kind="ghost", h=56)}</div>'
    ins = card(T, two(T, ('Отступ сверху', stepper(T, '0', 'Отступ сверху', 172)), ('Отступ снизу', stepper(T, '0', 'Отступ снизу', 172)), last=True), '0 18px', 0, 'flex: none;')
    return settings(T, 4, 'Доступ', col(card(T, out, '0 18px', 0, 'flex: none;') + ins + ft, 8), v='nodata' if off else 'base')


def set_access_off(T):
    return set_access(T, True)


def set_access_connecting(T):
    return set_access(T, True, connecting=True)


def set_access_until(T):
    return set_access(T, until=True)


def set_access_yielded(T):
    return set_access(T, yielded=True)


# ================= Первый запуск =================
def wizard(T, step, title, content, foot):
    pr = ''.join(f'<span style="flex: 1; height: 8px; border-radius: 4px; background: {T["on_fill"] if i <= step else T["ctl"]}"></span>' for i in range(3))
    inner = f'<div role="img" aria-label="Шаг {step + 1} из 3" style="display: flex; gap: 8px; flex: none">{pr}</div><h1 style="margin: 0; {ROLE["hero"]}; flex: none">{title}</h1><div style="flex: 1; min-height: 0; display: flex; flex-direction: column; gap: 12px">{content}</div><div style="display: flex; gap: 12px; justify-content: flex-end; flex: none">{foot}</div>'
    return frame(T, '', sheet(T, inner, 1248, 16, MAP, 24, 32, True, label=title, solid=True))


def num_row(T, k, s, warn=''):
    if warn:
        n_ = f'<span style="flex: none; width: 56px; height: 56px; border-radius: 28px; background: {T["ctl"]}; color: {T["warn_ink"]}; display: flex; align-items: center; justify-content: center">{ic(T, "alert", 28)}</span>'
        return card(T, row(n_ + tx(s, 'title', extra='font-weight: 500; flex: 1') + tx(warn, 'action', T['warn_ink'], 'white-space: nowrap'), 20), '0 24px 0 20px', 0, 'height: 96px; justify-content: center;')
    n_ = f'<span style="flex: none; width: 56px; height: 56px; border-radius: 28px; background: {T["ctl"]}; display: flex; align-items: center; justify-content: center; {ROLE["title"]}">{k}</span>'
    return card(T, row(n_ + tx(s, 'title', extra='font-weight: 500'), 20), '0 20px', 0, 'height: 96px; justify-content: center;')


def wiz_adb(T, warn=''):
    c = num_row(T, 1, 'Откройте инженерное меню DiLink') + num_row(T, 2, 'Включите отладку по USB', warn) + num_row(T, 3, 'Вернитесь в better')
    return wizard(T, 0, 'Доступ к окнам и данным машины', c, btn(T, 'Позже', kind='ghost', extra='min-width: 160px;') + btn(T, 'Проверить', 'check', extra='min-width: 220px;'))


def wiz_adb_off(T):
    return wiz_adb(T, 'Отладка выключена')


def wiz_key(T):
    c = f'<div style="flex: 1; display: flex; flex-direction: column; align-items: center; justify-content: center; gap: 28px">{spinner(T, 96, 8)}<div style="text-align: center">{tx("Отметьте «Всегда разрешать»", "title")}{tx("и нажмите «Разрешить»", "title")}</div></div>'
    return wizard(T, 0, 'Подтвердите отладку', c, btn(T, 'Позже', kind='ghost', extra='min-width: 160px;') + btn(T, 'Показать запрос снова', 'restart', 'ghost'))


def wiz_denied(T):
    ic_ = f'<span style="width: 96px; height: 96px; border-radius: {48 if T["theme"] == "rivian" else 32}px; background: {T["ctl"]}; color: {T["warn_ink"]}; display: flex; align-items: center; justify-content: center">{ic(T, "key", 44)}</span>'
    c = f'<div style="flex: 1; display: flex; flex-direction: column; align-items: center; justify-content: center; gap: 28px">{ic_}<div style="text-align: center">{tx("Отметьте «Всегда разрешать»", "title")}{tx("и нажмите «Разрешить»", "title")}</div></div>'
    return wizard(T, 0, 'Подтвердите отладку', c, btn(T, 'Позже', kind='ghost', extra='min-width: 160px;') + btn(T, 'Показать запрос снова', 'restart'))


def wiz_picker(T):
    h = f'<header style="display: flex; align-items: center; gap: 12px; height: 56px; flex: none">{ibtn(T, "chevron-left", "Назад")}<h1 style="margin: 0; flex: 1; {ROLE["title"]}">Большой слот</h1>{content_seg(T, 0)}</header>'
    return frame(T, '', sheet(T, h + picker_body(T, 0, 936), 1248, 16, MAP, 16, 20, True, label='Большой слот', solid=True))


def wiz_car(T):
    h = f'<header style="display: flex; align-items: center; gap: 12px; height: 56px; flex: none">{ibtn(T, "chevron-left", "Назад")}<h1 style="margin: 0; flex: 1; {ROLE["title"]}">Автомобиль</h1></header>'
    return frame(T, '', sheet(T, h + cars_body(T, *ONE_CAR), 1248, 16, MAP, 16, 20, True, label='Автомобиль', solid=True))


def wiz_perm(T):
    items = [('window', 'Окна приложений', 1), ('car', 'Данные машины', 1), ('networks', 'Wi-Fi и Bluetooth', 1), ('music', 'Управление плеером', 1), ('place', 'Геопозиция', 0), ('home', 'Домашний экран', 0)]
    cells = ''
    for icn, nm, ok in items:
        r = ic(T, 'check', 32, T['ok_ink']) if ok else btn(T, 'Разрешить' if icn == 'place' else 'Назначить', kind='ghost', h=56)
        cells += card(T, row(ic(T, icn, 32) + tx(nm, 'body', extra='flex: 1; font-size: 22px; white-space: nowrap') + r, 16), '0 20px', 0, 'height: 96px; justify-content: center;')
    return wizard(T, 1, 'Доступ получен', f'<div style="display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 12px">{cells}</div>', btn(T, 'Дальше', extra='min-width: 220px;'))


def wiz_apps(T):
    riv = T['theme'] == 'rivian'

    def app(name, letter, ap, i):
        return card(T, tx(name, 'body', T['mute']) + f'<button type="button" style="height: 88px; border-radius: 20px; padding: 0 16px; background: {T["ctl"]}; color: {T["ink"]}"><span style="display: flex; align-items: center; gap: 16px">{app_tile(T, letter, 60, None, i)}<span style="{ROLE["strong"]}; font-size: 22px; flex: 1; text-align: left">{ap}</span>{ic(T, "chevron-right", 26, T["mute"])}</span></button>', '16px 18px 18px', 10, 'flex: 1;')

    def auto():
        t = f'<span style="flex: none; width: 60px; height: 60px; border-radius: {17 if riv else 19}px; background: {T["card"]}; display: flex; align-items: center; justify-content: center">{ic(T, "car", 34)}</span>'
        return card(T, tx('Автомобиль', 'body', T['mute']) + f'<button type="button" style="height: 88px; border-radius: 20px; padding: 0 16px; background: {T["ctl"]}; color: {T["ink"]}"><span style="display: flex; align-items: center; gap: 16px">{t}<span style="flex: 1">{car_label(T, size=22)}</span>{ic(T, "chevron-right", 26, T["mute"])}</span></button>', '16px 18px 18px', 10, 'flex: 1;')

    def th(kind, name, on):
        o = f'box-shadow: inset 0 0 0 3px {T["on_fill"]};' if on else ''
        return f'<button type="button" aria-pressed="{"true" if on else "false"}" style="flex: 1; padding: 14px; border-radius: {T["r"]["card"]}px; background: {T["card"]}; color: {T["ink"]}; {o}"><span style="display: flex; flex-direction: column; gap: 10px">{mini(kind, T["light"]).replace("height: 92px", "height: 124px")}<span style="display: flex; align-items: center; justify-content: space-between; padding: 0 4px; height: 28px; {ROLE["strong"]}">{name}{ic(T, "check", 26) if on else ""}</span></span></button>'
    c = f'<div style="display: flex; gap: 12px; flex: none">{auto()}{app("Малый слот", "Y", "YouTube Music", 2)}{app("Большой слот", "2", "2ГИС", 0)}</div><div style="display: flex; gap: 12px; flex: none">{th("rivian", "Rivian", riv)}{th("hyper", "HyperOS", not riv)}</div>'
    return wizard(T, 2, 'Машина, приложения, тема', c, btn(T, 'Начать', 'check', extra='min-width: 220px;'))


# ================= Состояния слота =================
def state_slot(T, w, inner, grip=False):
    size = f'width: {w}px; flex: none;' if w else 'flex: 1; min-width: 0;'
    return f'<div style="{size} height: 632px; box-sizing: border-box; padding: 32px; border-radius: {T["r"]["slot"]}px; background: {SOLID.get(T["key"], T["sheet"])}; box-shadow: inset 0 0 0 1px {T["sheet_border"]}; position: relative; display: flex; flex-direction: column; align-items: center; justify-content: center; gap: 24px; text-align: center">{handle(T, True) if grip else ""}{inner}</div>'


def msg(T, icon, title, buttons, color=None):
    return (f'<span style="width: 96px; height: 96px; border-radius: {48 if T["theme"] == "rivian" else 32}px; background: {T["ctl"]}; color: {color or T["ink"]}; display: flex; align-items: center; justify-content: center">{ic(T, icon, 48)}</span>'
            + tx(title, 'title', extra='max-width: 420px') + buttons)


def bcol(*b, w=320):
    return f'<div style="width: {w}px; max-width: 100%; display: flex; flex-direction: column; gap: 12px">{"".join(b)}</div>'


FULL = 'width: 100%;'


def slot_empty(T):
    sug = ''.join(f'<button type="button" style="height: 80px; border-radius: 20px; padding: 0 16px; background: {T["card"]}; color: {T["ink"]}"><span style="display: flex; align-items: center; gap: 14px">{app_tile(T, l, 52, None, i)}<span style="{ROLE["strong"]}">{nm}</span></span></button>' for l, nm, i in (('Y', 'YouTube Music', 2), ('М', 'Яндекс Музыка', 3), ('Р', 'Радио', 1)))
    inner = tx('Выберите приложение', 'title') + bcol(sug, btn(T, 'Все приложения', 'apps', 'ghost', extra=FULL))
    return frame(T, menu(T) + state_slot(T, 384, inner) + slot(T, 'map'))


def starting_icon(T, d=136, tile=88):
    return f'<span style="position: relative; width: {d}px; height: {d}px; display: flex; align-items: center; justify-content: center"><span style="position: absolute; inset: 0">{spinner(T, d, 5)}</span>{app_tile(T, "2", tile, None, 0)}</span>' + tx('2ГИС', 'title')


def slot_starting(T):
    return frame(T, menu(T) + slot(T, 'music', 384) + state_slot(T, None, starting_icon(T), True))


def slot_crash(T):
    inner = msg(T, 'app-crash', 'YouTube Music закрылся', bcol(btn(T, 'Запустить снова', 'restart', extra=FULL), btn(T, 'Другое приложение', 'apps', 'ghost', extra=FULL)), T['warn_ink'])
    return frame(T, menu(T) + state_slot(T, 384, inner, True) + slot(T, 'map'))


def slot_nowindow(T):
    b = bcol(btn(T, 'Открыть пополам', 'split', extra=FULL), btn(T, 'На весь экран', 'expand', 'ghost', extra=FULL), btn(T, 'Другое приложение', 'apps', 'ghost', extra=FULL), w=360)
    return frame(T, menu(T) + slot(T, 'music', 384) + state_slot(T, None, msg(T, 'window', 'Кинопоиск не работает в окне', b, T['warn_ink']), True))


def slot_notopened(T):
    b = bcol(btn(T, 'Повторить', 'restart', extra=FULL), btn(T, 'На весь экран', 'expand', 'ghost', extra=FULL))
    return frame(T, menu(T) + state_slot(T, 384, msg(T, 'window', 'Окно не открылось', b, T['warn_ink']), True) + slot(T, 'map'))


def access_small(T, kind='asked'):
    """Тот же вид в слоте 384: размеры и места кнопок как в большом."""
    b = bcol(btn(T, 'Подключить', 'restart', extra=FULL), btn(T, 'На весь экран', 'expand', 'ghost', extra=FULL))
    top = {'wait': lambda: starting_icon(T, 96, 64), 'asked': lambda: app_tile(T, '2', 96, None, 0) + tx('2ГИС', 'title')}
    return state_slot(T, 384, msg(T, 'unplugged', 'Доступ к окнам закрыт', b, T['warn_ink']) if kind == 'closed' else top[kind]() + b)


def slot_connecting(T):
    return slot_noaccess(T, True)


def slot_notasked(T):
    return slot_noaccess(T, True, asked=False)


def slot_noaccess(T, connecting=False, asked=True):
    """Канал закрыт. Пока лаунчер подключается сам, вместо причины приложение в дуге, кнопки на тех же местах."""
    s = lambda l, nm, i: f'<span style="opacity: 0.9">{app_tile(T, l, 96, None, i)}</span>' + tx(nm, 'title') + bcol(btn(T, 'На весь экран', 'expand', 'ghost', extra=FULL))
    big = msg(T, 'unplugged', 'Доступ к окнам закрыт', bcol(btn(T, 'Подключить', 'restart', extra=FULL), btn(T, 'Открыть 2ГИС на весь экран', 'expand', 'ghost', extra=FULL), w=380), T['warn_ink'])
    if connecting:
        big = (starting_icon(T, 96, 64) if asked else app_tile(T, '2', 96, None, 0) + tx('2ГИС', 'title')) + bcol(btn(T, 'Подключить', 'restart', extra=FULL), btn(T, 'На весь экран', 'expand', 'ghost', extra=FULL), w=380)
    return frame(T, menu(T, 'nodata' if connecting else 'base') + state_slot(T, 384, s('Y', 'YouTube Music', 2)) + state_slot(T, None, big))


def app_state(T, letter, tone, name, b, sub=''):
    t = f'<div>{tx(name, "title")}{tx(sub, "body", T["mute"]) if sub else ""}</div>'
    return app_tile(T, letter, 96, None, tone) + t + b


def slot_notstarted(T):
    return frame(T, menu(T) + state_slot(T, 384, app_state(T, 'Y', 2, 'YouTube Music', bcol(btn(T, 'Запустить', 'play', extra=FULL), btn(T, 'Другое приложение', 'apps', 'ghost', extra=FULL))), True) + slot(T, 'map'))


def slot_fallback(T):
    b = bcol(btn(T, 'Вернуть в окно', 'window', extra=FULL), btn(T, 'Другое приложение', 'apps', 'ghost', extra=FULL))
    return frame(T, menu(T) + slot(T, 'music', 384) + state_slot(T, None, app_state(T, 'T', 0, 'Telegram', b, 'открыто пополам'), True))


def charge_stale(T):
    return charge(T, True)


def stations_offline(T):
    return stations(T, True)


def weather_offline(T):
    return weather(T, True)


def toast(T):
    t = floating(T, ic(T, 'wifi-off', 28, T['warn_ink']) + tx('Wi-Fi не включился', 'strong', extra='padding: 0 8px 0 4px') + btn(T, 'Повторить', kind='ghost', h=56), 'left: 100px; top: 232px;', '8px 8px 8px 20px')
    return home(T, 'offline', overlay=t)


def networks_open(T):
    """Капсула «Сети» поверх страницы. Сообщение стоит справа от неё, а не на ней."""
    r = T['r']['menu']
    caps = f'<div role="group" aria-label="Сети" style="position: absolute; left: 100px; top: 228px; width: 72px; height: 132px; box-sizing: border-box; padding: 8px 0; border-radius: {r}px; background: {SOLID.get(T["key"], T["menu"])}; box-shadow: {T["shadow"]}, inset 0 0 0 1px {T["sheet_border"]}; display: flex; flex-direction: column; align-items: center; gap: 4px; z-index: 5">{mbtn(T, "wifi", "Wi-Fi включён", True)}{mbtn(T, "bluetooth-off", "Bluetooth выключен", off=True)}</div>'
    t = floating(T, ic(T, 'bluetooth-off', 28, T['warn_ink']) + tx('Bluetooth не включился', 'strong', extra='padding: 0 8px 0 4px; white-space: nowrap') + btn(T, 'Повторить', kind='ghost', h=56), 'left: 184px; top: 288px;', '8px 8px 8px 20px')
    return stations(T, v='three', overlay=caps + t)
