"""Детали артбордов: цвета темы, текст, меню, слоты, лист, силуэт машины."""
import json, os, sys
sys.dont_write_bytecode = True
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import icons
import tokens as tk

BAR = {False: '/_blob/e8ecd32cd4942968aa7db5ebeb1938a4', True: '/_blob/2868e3f13b96cae258e0cd08ebcdb5f9'}
MUSIC = '/_blob/e964a3367dadd4c75d21f298cb7df8fd'
MAP = '/_blob/7028fea3522ae60de76c29d81362806d'
FONT = '<link href="https://fonts.googleapis.com/css2?family=Inter:wght@400;500;600;700&display=swap" rel="stylesheet">'
NUM = 'font-variant-numeric: tabular-nums;'
MUSIC_ALT = 'Окно плеера в слоте, снимок приложения на DiLink 5.0'
MAP_ALT = 'Окно навигатора в слоте, снимок приложения на DiLink 5.0'


class Th(dict):
    """Токены темы с подстановкой акцента: в Rivian акцент живой ({{accent}}), в HyperOS фиксированный."""
    __getattr__ = dict.__getitem__


def theme(key):
    T = Th(tk.THEMES[key])
    T['key'] = key
    if T['theme'] == 'rivian':
        for k in ('acc', 'acc_ink', 'on_fill', 'on_ink'):
            if T[k] == tk.THEMES[key]['acc']:
                T[k] = '{{accent}}'
        if T['light']:
            T['acc_ink'] = '{{accentInk}}'
    return T


SOLID = {'RD': '#151619', 'RL': '#F3F4EF'}  # Rivian без снимка под собой: плавающие панели и состояния слота
WARN_ON_DARK = '#FFB52E'  # светлая Rivian: кольцо и полоса лежат на тёмной дорожке


def muted(T):
    """Тема для устаревших данных: всё содержимое цветом mute, без прозрачности, чтобы не терять контраст."""
    M = Th(T)
    M['ink'] = M['ok'] = M['on_fill'] = M['acc_ink'] = T['mute']
    return M


def a(T, hex2):
    """акцент с прозрачностью"""
    return T['acc'] + hex2


def page(title, w, h, body, T):
    riv = T['theme'] == 'rivian'
    if riv:
        opts = ['#C8F560', '#7CD4FF', '#A08BFF', '#FFB52E']
        props = {'accent': {'editor': 'color', 'default': '#C8F560', 'options': opts}, '$preview': {'width': w, 'height': h}}
        js = ("const INK = " + json.dumps({k.upper(): v for k, v in tk.INKS.items()}) + ";\n"
              "const c = this.props.accent ?? '#C8F560';\n"
              "return { accent: c, accentInk: INK[String(c).toUpperCase()] ?? '#3C4148' };")
    else:
        props = {'$preview': {'width': w, 'height': h}}
        js = 'return {};'
    return f'''<!doctype html>
<html lang="ru">
<head>
<meta charset="utf-8">
<title>{title}</title>
<script src="./support.js"></script>
</head>
<body>
<x-dc>
<helmet>
{FONT}
<style>
body{{margin:0}}
button{{font:inherit;border:0;padding:0;margin:0;cursor:pointer}}
a{{color:#6C9DFF}}a:hover{{color:#85B1FF}}
</style>
</helmet>
{body}
</x-dc>
<script type="text/x-dc" data-dc-script data-props='{json.dumps(props, ensure_ascii=False)}'>
class Component extends DCLogic {{
renderVals() {{
{js}
}}
}}
</script>
</body>
</html>
'''


# ---------- текст ----------
ROLE = {k: f'font-size: {s}px; line-height: {l}px; font-weight: {w}' for k, (s, l, w) in tk.TYPE.items()}
ROLE['hero'] += '; letter-spacing: -0.02em'
ROLE['display'] += '; letter-spacing: -0.03em'
ROLE['value'] += '; letter-spacing: -0.015em'


def tx(s, role='body', color=None, extra='', tag='div'):
    c = f' color: {color};' if color else ''
    return f'<{tag} style="{ROLE[role]}; {NUM}{c} {extra}">{s}</{tag}>'


def ic(T, name, size=24, color=None):
    s = icons.svg(T['icons'], name, size)
    return f'<span style="display: flex; flex: none; color: {color}">{s}</span>' if color else s


def meta(T, *vals, role='caption', color=None, gap=12):
    """Значения через интервал, без точек-разделителей."""
    return f'<span style="display: flex; gap: {gap}px; {ROLE[role]}; {NUM} color: {color or T["mute"]}; white-space: nowrap">' + ''.join(f'<span>{v}</span>' for v in vals) + '</span>'


def row(inner, gap=12, extra=''):
    return f'<div style="display: flex; align-items: center; gap: {gap}px; {extra}">{inner}</div>'


def col(inner, gap=12, extra=''):
    return f'<div style="display: flex; flex-direction: column; gap: {gap}px; {extra}">{inner}</div>'


SP = '<div style="flex: 1"></div>'


# ---------- элементы управления ----------
def glow(T, px=22, k='88'):
    return f'box-shadow: 0 0 {px}px {a(T, k)};' if T['glow'] and not T['light'] else ''


def ibtn(T, icon, label, size=56, on=False, isz=24, bg=None, extra='', dis=False):
    b = bg or (T['on_fill'] if on else T['ctl'])
    c = T['on_ink'] if on else T['ink']
    r = T['r']['btn'] if size == 56 else round(size * (0.5 if T['theme'] == 'rivian' else 0.36))
    d = ' opacity: 0.4;' if dis else ''
    return f'<button type="button" aria-label="{label}"{" disabled" if dis else ""} style="flex: none; width: {size}px; height: {size}px; border-radius: {r}px; background: {b}; color: {c}; display: flex; align-items: center; justify-content: center;{d} {glow(T) if on else ""}{extra}">{ic(T, icon, isz)}</button>'


def btn(T, label, icon=None, kind='main', h=64, extra='', tail='', dis=False, wait=False):
    if kind == 'main':
        st = f'background: {T["acc"]}; color: {T["on_acc"]}; {glow(T, 26, "66")}'
    elif kind == 'warn':
        st = f'background: {T["warn"]}; color: {"#FFFFFF" if T["light"] else "#1A1204"};'
    else:
        st = f'background: {T["ctl"]}; color: {T["ink"]};'
    i = ic(T, icon, 24) if icon else ''
    if wait:  # дуга встаёт на место иконки, ширина кнопки не меняется
        i = spinner(T, 24, 3, T['on_acc'] if kind == 'main' else T['ink'])
    t = f'<span style="font-weight: 500; opacity: 0.8">{tail}</span>' if tail else ''
    r = h // 2 if T['theme'] == 'rivian' else T['r']['pill']
    d = ' opacity: 0.45;' if dis else ''
    return f'<button type="button"{" disabled" if dis else ""} style="height: {h}px; padding: 0 24px; border-radius: {r}px; display: flex; align-items: center; justify-content: center; gap: 10px; {ROLE["action" if h >= 64 else "strong"]}; {NUM} white-space: nowrap; {st}{d} {extra}"><span style="display: contents">{i}<span>{label}</span>{t}</span></button>'


def switch(T, on, label='', dis=False):
    tr = T['on_fill'] if on else T['ctl']
    kn = T['on_ink'] if on else (T['mute'])
    x = 'flex-end' if on else 'flex-start'
    return f'<button type="button" role="switch" aria-checked="{"true" if on else "false"}" aria-label="{label}" style="flex: none; width: 88px; height: 56px; background: transparent; display: flex; align-items: center; justify-content: flex-end;{" opacity: 0.45;" if dis else ""}"><span style="width: 64px; height: 36px; box-sizing: border-box; padding: 4px; border-radius: 18px; background: {tr}; display: flex; justify-content: {x}"><span style="width: 28px; height: 28px; border-radius: 14px; background: {kn}"></span></span></button>'


def seg(T, items, sel, label='', h=56, w=None, fs='body'):
    r = h // 2 if T['theme'] == 'rivian' else 18
    out = ''
    for i, it in enumerate(items):
        o = i == sel
        body = it if not isinstance(it, tuple) else ic(T, it[0], 24)
        al = f' aria-label="{it[1]}"' if isinstance(it, tuple) else ''
        out += f'<button type="button"{al} aria-pressed="{"true" if o else "false"}" style="flex: 1; min-width: 56px; height: {h}px; padding: 0 12px; border-radius: {r}px; background: {T["on_fill"] if o else "transparent"}; color: {T["on_ink"] if o else T["ink"]}; {ROLE["strong" if o else "body"]}; {NUM} white-space: nowrap; display: flex; align-items: center; justify-content: center">{body}</button>'
    ww = f'width: {w}px; ' if w else ''
    return f'<div role="group" aria-label="{label}" style="{ww}box-sizing: border-box; display: flex; gap: 4px; background: {T["ctl"]}; border-radius: {r}px">{out}</div>'


def stepper(T, val, label, w=196):
    return f'<div role="group" aria-label="{label}" style="width: {w}px; flex: none; display: flex; align-items: center; justify-content: space-between">{ibtn(T, "minus", "Меньше")}{tx(val, "strong", extra="white-space: nowrap")}{ibtn(T, "plus", "Больше")}</div>'


def spinner(T, size=40, w=4, color=None):
    c = color or T['acc_ink']
    r = (size - w) / 2
    L = 2 * 3.14159 * r
    return f'<svg aria-hidden="true" width="{size}" height="{size}" viewBox="0 0 {size} {size}" style="flex: none; display: block"><circle cx="{size / 2}" cy="{size / 2}" r="{r}" fill="none" stroke="{T["line"]}" stroke-width="{w}"/><circle cx="{size / 2}" cy="{size / 2}" r="{r}" fill="none" stroke="{c}" stroke-width="{w}" stroke-linecap="round" stroke-dasharray="{L * 0.28:.1f} {L:.1f}" transform="rotate(-60 {size / 2} {size / 2})"/></svg>'


def card(T, inner, pad='16px', gap=8, extra='', r=None):
    return f'<div style="background: {T["card"]}; color: {T["ink"]}; border-radius: {r or T["r"]["card"]}px; padding: {pad}; box-sizing: border-box; display: flex; flex-direction: column; gap: {gap}px; {extra}">{inner}</div>'


def chip(T, s, icon=None):
    i = ic(T, icon, 20) if icon else ''
    return f'<span style="display: inline-flex; align-items: center; gap: 6px; height: 36px; padding: 0 12px; border-radius: {18 if T["theme"] == "rivian" else 12}px; background: {T["ctl"]}; {ROLE["caption"]}; {NUM} white-space: nowrap">{i}{s}</span>'


def app_tile(T, letter, size=56, mono=None, tone=0):
    """Нейтральная плитка на месте системной иконки приложения."""
    tones = [('#3F4754', '#FFFFFF'), ('#4E4458', '#FFFFFF'), ('#38524C', '#FFFFFF'), ('#57483C', '#FFFFFF')]
    bg, fg = tones[tone % 4]
    r = round(size * (0.28 if T['theme'] == 'rivian' else 0.32))
    if mono:
        return f'<span style="flex: none; width: {size}px; height: {size}px; border-radius: {r}px; background: {T["ctl"]}; color: {T["ink"]}; display: flex; align-items: center; justify-content: center">{ic(T, mono, round(size * 0.52))}</span>'
    return f'<span aria-hidden="true" style="flex: none; width: {size}px; height: {size}px; border-radius: {r}px; background: {bg}; color: {fg}; display: flex; align-items: center; justify-content: center; font-size: {round(size * 0.42)}px; font-weight: 600">{letter}</span>'


# ---------- меню ----------
def capsule(T, inner, pad='8px 0', gap=4, extra=''):
    bl = 'backdrop-filter: blur(28px); -webkit-backdrop-filter: blur(28px);' if T['blur'] else ''
    return f'<div style="width: 72px; box-sizing: border-box; padding: {pad}; border-radius: {T["r"]["menu"]}px; background: {T["menu"]}; box-shadow: inset 0 0 0 1px {T["menu_border"]}; {bl} display: flex; flex-direction: column; align-items: center; gap: {gap}px; {extra}">{inner}</div>'


def mbtn(T, icon, label, on=False, badge=None, opened=False, off=False, wait=False):
    st = f'background: {T["on_fill"]}; color: {T["on_ink"]}; {glow(T, 20, "77")}' if on else f'background: {T["ctl"]}; color: {T["mute"] if off else T["ink"]};'
    b = ''
    if badge == 'free':
        b = f'<span aria-hidden="true" style="position: absolute; top: 5px; right: 5px; width: 12px; height: 12px; border-radius: 50%; background: {T["ok"]}; box-shadow: 0 0 0 3px {"#FFFFFF" if T["light"] else "#1A1D23"}"></span>'
    if badge == 'warn':
        b = f'<span aria-hidden="true" style="position: absolute; top: -2px; right: -2px; width: 22px; height: 22px; border-radius: 50%; background: {T["warn"]}; color: {"#FFFFFF" if T["light"] else "#1A1204"}; box-shadow: 0 0 0 3px {"#FFFFFF" if T["light"] else "#1A1D23"}; font-size: 16px; line-height: 22px; font-weight: 700; text-align: center">!</span>'
    o = f'<span aria-hidden="true" style="position: absolute; inset: 0; border-radius: {T["r"]["btn"]}px; box-shadow: inset 0 0 0 3px {T["on_fill"]}"></span>' if opened else ''
    w = f'<span aria-hidden="true" style="position: absolute; inset: 0">{spinner(T, 56, 3)}</span>' if wait else ''
    return f'<button type="button" aria-label="{label}" style="position: relative; width: 56px; height: 56px; border-radius: {T["r"]["btn"]}px; display: flex; align-items: center; justify-content: center; {st}">{ic(T, icon, 28)}{o}{w}{b}</button>'


def ring(T, pct, center, size=54, warn=False, stale=False):
    c = T['warn'] if warn else T['acc']
    if stale:
        c = T['mute']
    w, tr, tw = 5, T['ctl'], 5
    if T['light'] and T['theme'] == 'rivian' and not stale:
        tr, tw, w = '#14161A', 7, 4
        c = WARN_ON_DARK if warn else c
    r = (size - 7) / 2
    L = 2 * 3.14159 * r
    arc = '' if pct is None else f'<circle cx="{size / 2}" cy="{size / 2}" r="{r}" fill="none" stroke="{c}" stroke-width="{w}" stroke-linecap="round" stroke-dasharray="{L * pct / 100:.1f} {L:.1f}" transform="rotate(-90 {size / 2} {size / 2})"/>'
    if pct is None:
        tr = T['ctl']
    return f'<span style="position: relative; width: {size}px; height: {size}px; display: flex; align-items: center; justify-content: center"><svg aria-hidden="true" width="{size}" height="{size}" viewBox="0 0 {size} {size}" style="position: absolute; inset: 0"><circle cx="{size / 2}" cy="{size / 2}" r="{r}" fill="none" stroke="{tr}" stroke-width="{tw}"/>{arc}</svg>{center}</span>'


MENU_CHARGING = {'charging': ('47 кВт', '20 мин', 62), 'charging-home': ('7 кВт', '2 ч 15', 62), 'charging-low': ('47 кВт', '1 ч 13', 14), 'charging-past': ('7 кВт', '1 ч 45', 86), 'charging-full': ('1 кВт', '', 100)}


def menu(T, v='base', active=None):
    power, left, soc = MENU_CHARGING.get(v, ('', '', 0))
    v = 'charging' if v in MENU_CHARGING else v
    ink, mute = T['ink'], T['mute']
    cap18 = 'font-size: 18px; line-height: 20px; font-weight: 500'
    t = f'<div style="text-align: center"><div style="{ROLE["clock"]}; {NUM} letter-spacing: -0.02em">09:41</div><div style="{cap18}; color: {mute}">вт 29</div></div>'
    wx_icon, wx_t, wx_c = 'snow', '−4°', ink
    if v == 'offline':
        wx_c = mute
    wb = f'<button type="button" aria-label="Погода, {wx_t}" style="width: 72px; background: transparent; color: {wx_c}; display: flex; flex-direction: column; align-items: center"><span style="display: flex">{ic(T, wx_icon, 24)}</span><span style="{cap18}; font-weight: 600; {NUM}">{wx_t}</span></button>'
    pct, rng, rc, ctr = 62, '258 км', ink, '62'
    kw = {}
    if v == 'low':
        pct, rng, rc, ctr, kw = 14, '58 км', T['warn_ink'], '14', dict(warn=True)
    if v == 'nodata':
        pct, rng, rc, ctr = None, '', mute, ''
    if v == 'stale':
        rc, kw = mute, dict(stale=True)
    if v == 'charging':
        ctr = None
    inner_c = ic(T, 'bolt', 26, T['acc_ink'] if not (T['light'] and T['theme'] == 'rivian') else ink) if ctr is None else (ic(T, 'no-data', 26, mute) if v == 'nodata' else f'<span style="font-size: 20px; line-height: 24px; font-weight: 600; {NUM} color: {rc}">{ctr}</span>')
    op = f'box-shadow: 0 0 0 2px {"#FFFFFF" if T["light"] else "#15181E"}, 0 0 0 5px {T["on_fill"]};' if active == 'charge' else ''
    if v == 'charging':
        pct, rng = soc, f'{soc} %'
    cb = f'<button type="button" aria-label="Заряд" style="width: 72px; background: transparent; color: {rc}; display: flex; flex-direction: column; align-items: center; gap: 4px"><span style="display: flex; border-radius: 50%; {op}">{ring(T, pct, inner_c, 54, **kw)}</span><span style="{cap18}; height: 20px; {NUM} white-space: nowrap{"; color: " + mute if v == "range-stale" else ""}">{rng}</span></button>'
    if v == 'charging':
        wb = f'<div style="{cap18}; {NUM} text-align: center; height: 44px; display: flex; flex-direction: column; justify-content: center"><span style="font-weight: 600; line-height: 22px; letter-spacing: -0.02em">{power}</span>{f'<span style="color: {mute}; line-height: 22px">{left}</span>' if left else ''}</div>'
    if active == 'weather':
        wb = wb.replace('width: 72px;', f'width: 58px; border-radius: 18px; box-shadow: 0 0 0 3px {T["on_fill"]};')
    status = capsule(T, t + wb + cb, '10px 0', 6, 'color: ' + ink + ';')
    if v == 'three':
        nets = capsule(T, mbtn(T, 'networks', 'Сети', True))
        secs = capsule(T, mbtn(T, 'car', 'Машина', opened=active == 'car') + mbtn(T, 'station', 'Станции', badge='free', opened=active == 'station') + mbtn(T, 'phone', 'Телефон'))
    else:
        w_off = v in ('offline',)
        nets = capsule(T, mbtn(T, 'wifi-off' if w_off else 'wifi', 'Wi-Fi выключен' if w_off else 'Wi-Fi включён', on=not w_off and v != 'wait', off=w_off, wait=v == 'wait') + mbtn(T, 'bluetooth', 'Bluetooth включён', True))
        secs = capsule(T, mbtn(T, 'car', 'Машина', badge='warn' if v == 'warn' else None, opened=active == 'car', off=v == 'nodata') + mbtn(T, 'station', 'Станции', badge=None if v == 'offline' else 'free', opened=active == 'station', off=v == 'offline'))
    system = capsule(T, mbtn(T, 'apps', 'Приложения', opened=active == 'apps') + mbtn(T, 'settings', 'Настройки', opened=active == 'settings'))
    return f'<nav aria-label="Меню" style="width: 72px; height: 632px; flex: none; display: flex; flex-direction: column; gap: 12px; position: relative; z-index: 3">{status}{nets}{secs}<div style="margin-top: auto">{system}</div></nav>'


# ---------- экран ----------
def ambient(T, right=False):
    if not T['glow']:
        return ''
    o = 0.36 if not T['light'] else 0.55
    side = 'right' if right else 'left'
    return (f'<div aria-hidden="true" style="position: absolute; {side}: -70px; top: 0; width: 230px; height: 280px; border-radius: 50%; background: {T["acc"]}; opacity: {o}; filter: blur(72px)"></div>'
            f'<div aria-hidden="true" style="position: absolute; {side}: -60px; bottom: 40px; width: 200px; height: 220px; border-radius: 50%; background: {T["acc"]}; opacity: {o * 0.6:.2f}; filter: blur(80px)"></div>')


def handle(T, own=False):
    c = f'background: {T["mute"]}' if own else 'background: #FFFFFF; box-shadow: 0 0 0 2px rgba(0,0,0,0.55)'
    return f'<span aria-hidden="true" style="position: absolute; top: 8px; left: 50%; margin-left: -28px; width: 56px; height: 6px; border-radius: 3px; {c}"></span>'


def slot(T, kind, w=None, extra='', grip=True):
    img, alt = (MUSIC, MUSIC_ALT) if kind == 'music' else (MAP, MAP_ALT)
    size = f'width: {w}px; flex: none;' if w else 'flex: 1; min-width: 0;'
    r = T['r']['slot']
    halo = f'<img aria-hidden="true" alt="" src="{img}" style="position: absolute; left: 6px; top: 6px; width: calc(100% - 12px); height: calc(100% - 12px); object-fit: cover; border-radius: {r}px; filter: blur(34px) saturate(1.5); opacity: {0.35 if T["light"] else 0.5}">' if T['glow'] else ''
    return f'<div style="{size} height: 632px; position: relative">{halo}<img src="{img}" alt="{alt}" style="position: relative; display: block; width: 100%; height: 100%; object-fit: cover; object-position: bottom; border-radius: {r}px">{handle(T) if grip else ""}{extra}</div>'


def frame(T, inner, overlay='', right=False, bar=True):
    b = f'<img src="{BAR[T["light"]]}" alt="Штатная нижняя панель DiLink 5.0" style="position: relative; display: block; width: 1280px; height: 64px; flex: none">' if bar else ''
    return (f'<div style="width: 1280px; height: 720px; box-sizing: border-box; display: flex; flex-direction: column; background: {T["bg"]}; color: {T["ink"]}; position: relative; overflow: hidden; font-family: Inter, system-ui, sans-serif">'
            f'{ambient(T, right)}<div style="flex: 1; min-height: 0; display: flex; gap: 12px; padding: 16px 16px 8px; position: relative">{inner}{overlay}</div>{b}</div>')


def home(T, v='base', active=None, overlay='', music='', nav=''):
    return frame(T, menu(T, v, active) + slot(T, 'music', 384, music) + slot(T, 'map', None, nav), overlay)


def sheet(T, inner, w=384, x=100, under=MUSIC, gap=16, pad=20, panel=False, label='', solid=False):
    """Боковая страница 384 dp или панель на всю область. В Rivian под листом размытый снимок слота."""
    r = T['r']['sheet']
    bl = f'<img aria-hidden="true" alt="" src="{under}" style="position: absolute; left: -40px; top: -40px; width: calc(100% + 80px); height: calc(100% + 80px); object-fit: cover; filter: blur({T["blur"]}px) saturate(1.3)">' if T['blur'] else ''
    bg = T['panel'] if panel else T['sheet']
    sh = f'box-shadow: {T["shadow"]}; ' if w > 384 else ''  # боковая страница лежит в плоскости слота и не бросает тень на карту
    if solid and T['key'] in SOLID:
        bl, bg = '', SOLID[T['key']]
    return (f'<section aria-label="{label}" style="position: absolute; left: {x}px; top: 16px; width: {w}px; height: 632px; border-radius: {r}px; overflow: hidden; background: {T["bg"]}; {sh}z-index: 4">{bl}'
            f'<div style="position: absolute; inset: 0; box-sizing: border-box; padding: {pad}px; background: {bg}; border-radius: {r}px; box-shadow: inset 0 0 0 1px {T["sheet_border"]}; display: flex; flex-direction: column; gap: {gap}px">{inner}</div></section>')


def head(T, title, extra=''):
    return f'<header style="display: flex; align-items: center; gap: 8px; height: 56px; flex: none"><h1 style="margin: 0; flex: 1; min-width: 0; {ROLE["title"]}; white-space: nowrap">{title}</h1>{extra}{ibtn(T, "close", "Закрыть")}</header>'


# ---------- силуэт машины ----------
CAR = {  # координаты в dp при масштабе 1: начало в центре носа, x вправо, y к корме. Длина кузова 381, ширина 150, с зеркалами 186
 'body': 'M0 2C28 2 48 5 58 16C68 27 73 48 74 78C74.5 100 72 118 72 140V250C72 270 75 285 75 305C75 338 71 358 60 369C48 379 26 381 0 381C-26 381 -48 379 -60 369C-71 358 -75 338 -75 305C-75 285 -72 270 -72 250V140C-72 118 -74.5 100 -74 78C-73 48 -68 27 -58 16C-48 5 -28 2 0 2Z',
 'mirrors': 'M-70 128C-78 124 -90 124 -93 130C-94 135 -88 138 -70 139ZM70 128C78 124 90 124 93 130C94 135 88 138 70 139Z',
 'headlights': 'M-60 24C-54 17 -44 13 -34 12M60 24C54 17 44 13 34 12',
 'taillights': 'M-58 364C-40 373 40 373 58 364',
 'hood': 'M-52 30C-30 22 30 22 52 30L57 104C36 94 -36 94 -57 104Z',
 'windshield': 'M-59 116C-36 104 36 104 59 116L49 156C30 149 -30 149 -49 156Z',
 'roof': 'M-46 164C-28 158 28 158 46 164L47 268C28 273 -28 273 -47 268Z',
 'rear_glass': 'M-48 280C-28 285 28 285 48 280L54 312C32 321 -32 321 -54 312Z',
 'window_FL': 'M-65 130L-54 162V207H-65Z', 'window_RL': 'M-65 213H-54V262L-65 280Z',
 'seams': 'M-73 122L-65 128M-72 210H-65M-73 284L-65 280M73 122L65 128M72 210H65M73 284L65 280',
 'tailgate_seam': 'M-58 330C-32 339 32 339 58 330',
 'tailgate_open': 'M-56 330C-30 338 30 338 56 330L60 392C40 408 -40 408 -60 392Z',
 'tailgate_open_glass': 'M-44 350C-24 356 24 356 44 350L46 372C24 379 -24 379 -46 372Z',
}
CAR_WHEELS = {'FL': (-82, 50), 'FR': (66, 50), 'RL': (-82, 272), 'RR': (66, 272)}  # 16 x 56, радиус 6
CAR_DOORS = {'FL': (124, 84), 'RL': (212, 72)}  # петля спереди: y петли, длина. x = -72 и 72, открыта на 52 градуса, толщина 11


def car(T, doors=(), windows=(), trunk=False, hood=False, low=(), stale=False, h=420, cabin=''):
    """Вид сверху. doors/windows/low: FL FR RL RR. Координаты в dp, начало в центре носа, y вниз."""
    k = h / 384
    li = T['light']
    hy = T['theme'] == 'hyper'
    line = 'rgba(20,24,32,0.62)' if li else 'rgba(255,255,255,0.60)'
    thin = 'rgba(20,24,32,0.30)' if li else 'rgba(255,255,255,0.28)'
    body = ('#FFFFFF', '#C9D3E2') if (li and hy) else ('#FFFFFF', '#CFD1CB') if li else ('#46536E', '#1E2638') if hy else ('#3A3E45', '#17191D')
    glass = ('#5C6B86' if hy else '#5B6068') if li else ('#0C111C' if hy else '#0B0C0E')
    tyre = '#1C2028' if li else ('#66728C' if hy else '#6E737C')
    warn = T['warn']
    op = ' opacity="0.45"' if stale else ''
    o = []
    g = f'bodyfill{T["key"]}'
    o.append(f'<defs><linearGradient id="{g}" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="{body[0]}"/><stop offset="1" stop-color="{body[1]}"/></linearGradient></defs>')
    # колёса
    for nme, x, y in ((k_, *v_) for k_, v_ in CAR_WHEELS.items()):
        c = warn if nme in low else tyre
        o.append(f'<rect x="{x}" y="{y}" width="16" height="56" rx="6" fill="{c}"/>')
    # зеркала
    o.append(f'<path d="{CAR['mirrors']}" fill="{body[1]}" stroke="{line}" stroke-width="1.6"/>')
    # кузов
    o.append(f'<path d="{CAR['body']}" fill="url(#{g})" stroke="{line}" stroke-width="2"/>')
    # фары и фонари
    o.append(f'<path d="{CAR['headlights']}" fill="none" stroke="{T["ink"] if not li else line}" stroke-width="3.4" stroke-linecap="round"/>')
    o.append(f'<path d="{CAR['taillights']}" fill="none" stroke="{"#C2412E" if li else "#FF6A5A"}" stroke-width="3.4" stroke-linecap="round"/>')
    # капот
    if hood:
        o.append(f'<path d="{CAR['hood']}" fill="{warn}"/><path d="M-57 104C-36 94 36 94 57 104" fill="none" stroke="{body[1]}" stroke-width="5"/>')
    else:
        o.append(f'<path d="{CAR['hood']}" fill="none" stroke="{thin}" stroke-width="1.6"/>')
    # лобовое, крыша, заднее стекло
    o.append(f'<path d="{CAR['windshield']}" fill="{glass}"/>')
    o.append(f'<path d="{CAR['roof']}" fill="none" stroke="{thin}" stroke-width="1.6"/>')
    o.append(f'<path d="{CAR['rear_glass']}" fill="{glass}"/>')
    # боковые стёкла
    for nme in ('FL', 'RL'):
        for side, m in ((nme, ''), (nme[0] + 'R', ' transform="scale(-1 1)"')):
            if side in windows:
                o.append(f'<path d="{CAR['window_' + nme]}" fill="{warn}"{m}/>')
            else:
                o.append(f'<path d="{CAR['window_' + nme]}" fill="{glass}"{m}/>')
    # швы дверей
    o.append(f'<path d="{CAR['seams']}" stroke="{line}" stroke-width="1.6"/>')
    # открытые двери: петля спереди
    for nme, y, L in ((k_, *v_) for k_, v_ in CAR_DOORS.items()):
        for side, m in ((nme, 1), (nme[0] + 'R', -1)):
            if side in doors:
                x = -72 * m
                o.append(f'<path d="M{x} {y}V{y + L}" stroke="{T["bg"]}" stroke-width="6"/>')
                o.append(f'<g transform="translate({x} {y}) rotate({52 * m})"><rect x="{-11 if m == 1 else 0}" y="0" width="11" height="{L}" rx="5" fill="{warn}"/></g>')
    # пятая дверь
    if trunk:
        o.append(f'<path d="{CAR['tailgate_open']}" fill="{warn}" stroke="{T["bg"]}" stroke-width="3"/><path d="{CAR['tailgate_open_glass']}" fill="{glass}" opacity="0.55"/>')
    else:
        o.append(f'<path d="{CAR['tailgate_seam']}" fill="none" stroke="{thin}" stroke-width="1.6"/>')
    w = 344
    lab = f'<svg aria-hidden="true" width="{w}" height="{h + 28}" viewBox="{-172 / k:.1f} 0 {344 / k:.1f} {(h + 28) / k:.1f}" preserveAspectRatio="xMidYMin meet" style="position: absolute; left: 0; top: 0"><g{op}>{"".join(o)}</g></svg>'
    return lab, k


def export_car(folder):
    """Контуры силуэта для фронта: car/silhouette.json и три готовых SVG для сверки."""
    os.makedirs(folder, exist_ok=True)
    json.dump(dict(note='dp, начало в центре носа, y к корме', paths=CAR, wheels=dict(size=[16, 56], radius=6, at=CAR_WHEELS),
                   doors=dict(hinge_x=72, thickness=11, open_deg=52, at={k: dict(y=y, length=l) for k, (y, l) in CAR_DOORS.items()}),
                   axle_y=dict(front=78, rear=300), cabin_text_y=214), open(os.path.join(folder, 'silhouette.json'), 'w', encoding='utf-8'), ensure_ascii=False, indent=1)
    T = Th(tk.THEMES['RD'])
    T['key'] = 'RD'
    for n_, k in (('closed', {}), ('open', dict(doors=('FL', 'FR', 'RL', 'RR'), windows=('FL', 'RR'), trunk=True, hood=True)), ('low-tyre', dict(low=('FR',)))):
        s, _ = car(T, h=384, **k)
        s = s[s.index('>') + 1:]
        open(os.path.join(folder, n_ + '.svg'), 'w', encoding='utf-8').write('<svg xmlns="http://www.w3.org/2000/svg" width="344" height="412" viewBox="-172 0 344 412">' + s + '\n')


def wheels(T, data, k, unit='бар', low=(), stale=False):
    """Давление и температура у каждого колеса. data: {FL: ('2,4', '14°')}"""
    out = ''
    for nme, (p, t) in data.items():
        cy = (78 if nme[0] == 'F' else 300) * k
        side = 'left: 0; align-items: flex-start' if nme[1] == 'L' else 'right: 0; align-items: flex-end'
        c = T['warn_ink'] if nme in low else (T['mute'] if stale or p == '—' else T['ink'])
        u = '' if p == '—' else f'<span style="font-size: 18px; font-weight: 500; letter-spacing: 0"> {unit}</span>'
        al = ic(T, 'alert', 22, T['warn_ink']) if nme in low else ''
        tt = f'<span style="{ROLE["body"]}; color: {T["mute"]}">{t}</span>' if t else ''
        order = (al + tt) if nme[1] == 'L' else (tt + al)
        out += f'<div style="position: absolute; {side}; top: {cy - 32:.0f}px; height: 64px; display: flex; flex-direction: column; justify-content: center; color: {c}; {NUM}"><div style="{ROLE["num"]}; letter-spacing: -0.02em; white-space: nowrap">{p}{u}</div><div style="display: flex; align-items: center; gap: 6px; height: 26px">{order}</div></div>'
    return out
