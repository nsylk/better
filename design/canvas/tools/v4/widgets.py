"""Виджеты в слоте: карусель, музыкальный виджет, те же разделы, что на боковых страницах, и настройка набора.
Ширина слота: 384 (1:2), 576 (1:1), 768 (2:1). До 720 dp одна колонка, шире две по 352."""
from parts import *
import screens as S

SET = [('music', 'Музыка'), ('bolt', 'Заряд'), ('station', 'Станции'), ('snow', 'Погода'), ('car', 'Машина')]
MENU_OF = {1: 'charge', 2: 'station', 3: 'weather', 4: 'car'}
TRACK, ARTIST = 'Stairway to Heaven', 'Led Zepagain'
ART = 'radial-gradient(circle at 28% 24%, #FFD9A0 0, #FF8A5C 18%, rgba(255,138,92,0) 42%), radial-gradient(circle at 78% 70%, #5B7BFF 0, rgba(91,123,255,0) 46%), linear-gradient(150deg, #3A1C4A, #A03358 52%, #14203F)'


def dots(T, i, n=5):
    """Положение в карусели. Зона 56 dp переключает на следующий виджет."""
    if n < 2:
        return ''
    d = ''.join(f'<span style="width: {24 if k == i else 8}px; height: 8px; border-radius: 4px; background: {T["on_fill"] if k == i else T["mute"]}"></span>' for k in range(n))
    return f'<button type="button" aria-label="Виджет {i + 1} из {n}, следующий" style="flex: none; height: 56px; min-width: 56px; background: transparent; display: flex; align-items: center; justify-content: flex-end"><span style="display: flex; align-items: center; gap: 8px">{d}</span></button>'


def whead(T, i, n=5, extra=''):
    return f'<header style="display: flex; align-items: center; gap: 12px; height: 56px; flex: none"><h1 style="margin: 0; flex: 1; min-width: 0; {ROLE["title"]}; white-space: nowrap">{SET[i][1]}</h1>{extra}{dots(T, i, n)}</header>'


def wslot(T, inner, w=None, art=False, extra='', gap=16, grip=True, label='Виджет'):
    r = T['r']['slot']
    size = f'width: {w}px; flex: none;' if w else 'flex: 1; min-width: 0;'
    bg = SOLID.get(T['key'], T['sheet'])
    back = ''
    if art and T['blur']:  # Rivian: под листом размытая обложка
        back = f'<span aria-hidden="true" style="position: absolute; inset: -60px; background: {ART}; filter: blur({T["blur"] + 14}px) saturate(1.2)"></span>'
        bg = T['sheet'].replace('0.85', '0.76').replace('0.90', '0.80')
    halo = f'<span aria-hidden="true" style="position: absolute; inset: 6px; border-radius: {r}px; background: {ART}; filter: blur(34px) saturate(1.5); opacity: {0.35 if T["light"] else 0.5}"></span>' if art and T['glow'] else ''
    return (f'<div style="{size} height: 632px; position: relative">{halo}<section aria-label="{label}" style="position: absolute; inset: 0; border-radius: {r}px; overflow: hidden; background: {T["bg"]}">{back}'
            f'<div style="position: absolute; inset: 0; box-sizing: border-box; padding: 20px; background: {bg}; border-radius: {r}px; box-shadow: inset 0 0 0 1px {T["sheet_border"]}; display: flex; flex-direction: column; gap: {gap}px">{inner}</div></section>{handle(T, True) if grip else ""}{extra}</div>')


def two(a, b, top='flex-start', wa=352, wb=352):
    c = lambda w: f'width: {w}px; flex: none; display: flex; flex-direction: column; gap: 16px'
    return f'<div style="flex: 1; min-height: 0; display: flex; gap: 24px; align-items: {top}"><div style="{c(wa)}">{a}</div><div style="{c(wb)}">{b}</div></div>'


# ---------- музыка ----------
def sources(T, sel=0, n=2, wait=None, bad=None):
    out = ''
    for k, (l, nm, tone) in enumerate((('Y', 'YouTube Music', 2), ('М', 'Яндекс Музыка', 3))[:n]):
        ring_ = f'box-shadow: inset 0 0 0 3px {T["on_fill"]};' if k == sel else ''
        mark = f'<span aria-hidden="true" style="position: absolute; inset: 0">{spinner(T, 56, 3)}</span>' if k == wait else ''
        if k == bad:
            mark = f'<span aria-hidden="true" style="position: absolute; top: 0; right: 0; width: 22px; height: 22px; border-radius: 50%; background: {T["warn"]}; color: {"#FFFFFF" if T["light"] else "#1A1204"}; box-shadow: 0 0 0 3px {"#FFFFFF" if T["light"] else "#1A1D23"}; font-size: 16px; line-height: 22px; font-weight: 700; text-align: center">!</span>'
        out += f'<button type="button" aria-label="{nm}" aria-pressed="{"true" if k == sel else "false"}" style="position: relative; width: 56px; height: 56px; border-radius: 20px; background: transparent; display: flex; align-items: center; justify-content: center; {ring_}">{app_tile(T, l, 40, None, tone)}{mark}</button>'
    return f'<div role="group" aria-label="Источник" style="display: flex; gap: 8px; flex: none">{out}</div>'


def cover(T, size, art=True):
    r = T['r']['card']
    if art:
        return f'<span role="img" aria-label="Обложка" style="flex: none; width: {size}px; height: {size}px; border-radius: {r}px; background: {ART}; box-shadow: {"0 16px 40px rgba(0,0,0,0.35)" if not T["light"] else "0 14px 32px rgba(20,22,26,0.22)"}"></span>'
    return f'<span aria-hidden="true" style="flex: none; width: {size}px; height: {size}px; border-radius: {r}px; background: {T["ctl"]}; color: {T["mute"]}; display: flex; align-items: center; justify-content: center">{ic(T, "music", 96)}</span>'


def progress(T, k=0.35, now='1:24', total='3:58'):
    th = f'<span style="position: absolute; left: {k * 100}%; top: -6px; width: 20px; height: 20px; margin-left: -10px; border-radius: 50%; background: {T["ink"]}"></span>'
    bar = f'<div role="slider" aria-label="Ход трека" aria-valuetext="{now} из {total}" style="position: relative; height: 8px; border-radius: 4px; background: {T["ctl"]}"><div style="width: {k * 100}%; height: 100%; border-radius: 4px; background: {T["on_fill"]}"></div>{th}</div>'
    return f'<div style="flex: none; display: flex; flex-direction: column; gap: 10px; padding-top: 6px">{bar}<div style="display: flex; justify-content: space-between; {NUM}">{tx(now, "caption", T["mute"])}{tx(total, "caption", T["mute"])}</div></div>'


def buttons(T, playing=True):
    big = f'<button type="button" aria-label="{"Пауза" if playing else "Играть"}" style="flex: none; width: 88px; height: 88px; border-radius: {44 if T["theme"] == "rivian" else 30}px; background: {T["acc"]}; color: {T["on_acc"]}; {glow(T, 26, "66")} display: flex; align-items: center; justify-content: center">{ic(T, "pause" if playing else "play", 40)}</button>'
    return f'<div style="flex: none; display: flex; align-items: center; justify-content: center; gap: 28px">{ibtn(T, "prev", "Предыдущий", 64, isz=32)}{big}{ibtn(T, "next", "Следующий", 64, isz=32)}</div>'


def names(T, center=True):
    al = 'text-align: center' if center else ''
    ell = 'overflow: hidden; text-overflow: ellipsis; white-space: nowrap'
    return f'<div style="flex: none; {al}">{tx(TRACK, "title", extra=ell)}{tx(ARTIST, "body", T["mute"], ell)}</div>'


def music(T, w=384, playing=True, art=True, n_src=2, wait=None, bad=None, **k):
    h = whead(T, 0, extra=sources(T, 0, n_src, wait, bad) if n_src > 1 else '')
    if w >= 720:
        right = names(T, False) + progress(T) + buttons(T, playing)
        body = h + two(cover(T, 400, art), f'<div style="height: 400px; display: flex; flex-direction: column; justify-content: center; gap: 32px">{right}</div>', 'center', 400, 304)
    else:
        body = h + f'<div style="flex: 1; min-height: 0; display: flex; flex-direction: column; justify-content: space-between"><div style="display: flex; justify-content: center">{cover(T, 272, art)}</div>{names(T)}{progress(T)}{buttons(T, playing)}</div>'
    return wslot(T, body, None if w == 0 else w, art=art, label='Музыка', **k)


def say(T, icon, title, buttons_, i=0, warn=True):
    m = f'<div style="flex: 1; display: flex; flex-direction: column; align-items: center; justify-content: center; gap: 24px; text-align: center; padding-bottom: 40px">{S.msg(T, icon, title, buttons_, T["warn_ink"] if warn else None)}</div>'
    return wslot(T, whead(T, i) + m, 384, label='Музыка')


def pick_source(T, starting=None, full=False, failed=None, on=None):
    """Строки приложений. Запуск: дуга вокруг крестика, повторное касание отменяет. Нет канала или не запустился: значок «на весь экран»."""
    def mark(k):
        if k == starting:
            return f'<span style="position: relative; width: 40px; height: 40px; margin-right: -6px; display: flex; align-items: center; justify-content: center"><span style="position: absolute; inset: 0">{spinner(T, 40, 3)}</span>{ic(T, "close", 20)}</span>'
        return ic(T, 'chevron-right' if k == on else 'expand' if full or k == failed else 'play', 26)
    return ''.join(f'<button type="button" style="height: 80px; border-radius: 20px; padding: 0 16px; background: {T["card"]}; color: {T["ink"]}"><span style="display: flex; align-items: center; gap: 14px">{app_tile(T, l, 52, None, t)}<span style="flex: 1; text-align: left">{tx(nm, "strong")}{tx("не отвечает", "caption", T["warn_ink"]) if k == failed else tx("играет", "caption", T["mute"]) if k == on else ""}</span>{mark(k)}</span></button>' for k, (l, nm, t) in enumerate((('Y', 'YouTube Music', 2), ('М', 'Яндекс Музыка', 3))))


# ---------- разделы ----------
def w_charge(T, w=384, **k):
    top, bar, plan, tiles, cta = S.charge(T, parts=True)
    cons = lambda h: col(f'<div style="display: flex; align-items: baseline; justify-content: space-between">{tx("Расход", "body", T["mute"])}{tx("20,9 кВт·ч/100 км", "action")}</div>' + S.bars(T, S.CONS, 11, h), 8 if h < 100 else 16)
    if w >= 720:
        more = f'<div style="display: flex; gap: 12px">{S.tile2(T, "До порога", "175", "км")}{S.tile2(T, "Энергия", "54,0", "кВт·ч")}</div>'
        body = two(top + bar + plan + S.stations(T, parts=True)[0], card(T, cons(172), '16px') + tiles + more)
    else:
        body = top + bar + plan + cons(52) + tiles + S.SP + cta
    return wslot(T, whead(T, 1) + body, w or None, label='Заряд', **k)


def w_charging_wide(T):
    top, cell, tiles = S.charging(T, parts=True)
    h = whead(T, 1).replace('>Заряд</h1>', '>Зарядка</h1>')
    return wslot(T, h + two(top + cell.replace('height: 120px', 'height: 176px'), tiles.replace('padding: 14px 16px', 'padding: 24px 16px'), 'center'), 768, label='Зарядка')


def w_stations(T, w=384, **k):
    first, rows = S.stations(T, parts=True, more=w >= 720)
    h = whead(T, 2, extra=ibtn(T, 'restart', 'Обновить'))
    return wslot(T, h + (two(first, rows) if w >= 720 else first + rows), w or None, label='Станции', **k)


def w_weather(T, w=384, n=5, **k):
    now, tiles, hours, days = S.weather(T, parts=True, n_days=6 if w >= 720 else 3)
    body = two(now + tiles + hours, days) if w >= 720 else now + tiles + hours + days
    return wslot(T, whead(T, 3, n) + body, w or None, label='Погода', **k)


def w_car(T, w=384, **k):
    box = f'<div style="display: flex; justify-content: center">{S.car_box(T)}</div>'
    if w >= 720:
        body = two(box, f'<div style="display: flex; flex-direction: column; gap: 12px">{S.car_trip(T, True)}</div>')
    else:
        body = S.car_tabs(T, 0, 2) + box
    return wslot(T, whead(T, 4) + body, w or None, gap=12, label='Машина', **k)


# ---------- экраны ----------
def small(T, wid, i, overlay=''):
    return frame(T, menu(T, active=MENU_OF.get(i)) + wid + slot(T, 'map'), overlay)


def large(T, wid, i, v='base'):
    return frame(T, menu(T, v, active=MENU_OF.get(i)) + slot(T, 'map', 384) + wid)


def swipe(T):
    """Палец ведёт виджет: видны оба, соседний приходит с промежутком 12 dp."""
    r = T['r']['slot']
    halo = f'<span aria-hidden="true" style="position: absolute; inset: 6px; border-radius: {r}px; background: {ART}; filter: blur(34px) saturate(1.5); opacity: {0.35 if T["light"] else 0.5}"></span>' if T['glow'] else ''
    pane = f'<div style="width: 384px; height: 632px; flex: none; position: relative">{halo}<div style="position: absolute; inset: 0; overflow: hidden; border-radius: {r}px"><div data-audit-skip style="display: flex; gap: 12px; width: 780px; transform: translateX(-168px)">{music(T, 384, grip=False)}{w_charge(T, 384, grip=False)}</div></div></div>'
    return frame(T, menu(T) + pane + slot(T, 'map'))


def wcontrols(T):
    p = S.floating(T, ibtn(T, 'apps', 'Сменить содержимое') + ibtn(T, 'pin', 'Закрепить виджет'), 'left: 50%; top: 16px; transform: translateX(-50%);')
    return small(T, music(T, 384, extra=p), 0, S.divider(T, 490) + S.ratio_bar(T, 0, 490))


def one_source(T):
    return small(T, music(T, 384, playing=False, art=False, n_src=1), 0)


def idle(T):
    return small(T, say(T, 'music', 'Включить музыку', S.bcol(pick_source(T), w=344), warn=False), 0)


def starting(T):
    return small(T, say(T, 'music', 'Включить музыку', S.bcol(pick_source(T, starting=0), w=344), warn=False), 0)


def failed(T):
    return small(T, say(T, 'music', 'Включить музыку', S.bcol(pick_source(T, failed=0), w=344), warn=False), 0)


def switching(T):
    return small(T, music(T, 384, playing=False, wait=1), 0)


def came_back(T):
    return small(T, music(T, 384, bad=1), 0)


def failed_playing(T):
    return small(T, say(T, 'music', 'Выберите приложение', S.bcol(pick_source(T, failed=1, on=0), w=344), warn=False), 0)


def access_small(T, kind='asked'):
    """Большой слот отдан виджетам: «Подключить» стоит в малом, где приложение."""
    return frame(T, menu(T, 'nodata') + S.access_small(T, kind) + w_weather(T, 768))


def no_channel(T):
    return small(T, say(T, 'music', 'Включить музыку', S.bcol(pick_source(T, full=True), w=344), warn=False), 0)


def no_access(T):
    return small(T, say(T, 'key', 'Нет доступа к плееру', S.bcol(btn(T, 'Разрешить', extra=S.FULL))), 0)


def no_apps(T):
    return small(T, say(T, 'music', 'Нет музыкальных приложений', S.bcol(btn(T, 'Настроить виджеты', 'widget', 'ghost', extra=S.FULL)), warn=False), 0)


# ---------- настройка ----------
def set_widgets(T, one=False):
    out = ''
    for i, (icn, nm) in enumerate(SET):
        ln = '' if i == len(SET) - 1 else f'box-shadow: inset 0 -1px 0 {T["line"]};'
        if one:
            sel = i == 0
            c = ic(T, 'check', 28, T['ok_ink']) if sel else ''
            out += f'<button type="button" aria-pressed="{"true" if sel else "false"}" style="height: 72px; width: 100%; background: transparent; color: {T["ink"]}; {ln}"><span style="display: flex; align-items: center; gap: 14px">{ic(T, icn, 28)}<span style="{ROLE["strong" if sel else "body"]}; flex: 1; text-align: left">{nm}</span>{c}</span></button>'
        else:
            g = f'<span style="color: {T["mute"]}; display: flex; width: 32px; height: 56px; align-items: center; justify-content: center">{ic(T, "grip", 26)}</span>'
            out += f'<div style="display: flex; align-items: center; gap: 14px; height: 72px; {ln}">{g}{ic(T, icn, 28)}{tx(nm, "body", extra="flex: 1; white-space: nowrap")}{switch(T, True, nm)}</div>'
    left = f'<div style="width: 480px; flex: none">{card(T, out, "4px 18px 4px 18px" if one else "4px 18px 4px 10px", 0)}</div>'
    right = f'<div style="flex: 1; min-width: 0">{card(T, seg(T, ["Листать", "Один"], 1 if one else 0, "Показ"), "16px", 0)}<div style="height: 12px"></div>{card(T, S.srow(T, "Играть после сна", switch(T, False, "Играть после сна"), "music", last=True), "0 18px", 0)}</div>'
    return S.settings(T, 0, 'Малый слот', f'<div style="display: flex; gap: 12px; align-items: flex-start">{left}{right}</div>', back=True, extra=S.content_seg(T, 1))


def set_widgets_one(T):
    return set_widgets(T, True)
