import json, os, sys, math, tempfile
OUT = sys.argv[1]
os.makedirs(os.path.join(OUT, 'project'), exist_ok=True)
HERE = os.path.dirname(os.path.abspath(__file__))
_argv = sys.argv[:]
sys.argv = [_argv[0], tempfile.mkdtemp()]
sys.path.insert(0, HERE)
import build_visual2 as v2
sys.argv = _argv

ACC = v2.ACC; NUM = v2.NUM; DARK = v2.DARK; LIGHT = v2.LIGHT; ic = v2.ic; P = v2.P
G, AMB, OFFC = '#3CCB7F', '#FFB020', '#8D8D96'

P.update({
 'lock': '<rect x="5.5" y="10.5" width="13" height="9.5" rx="2.2"/><path d="M8.5 10.5V8a3.5 3.5 0 0 1 7 0v2.5"/>',
 'trunk': '<path d="M3.5 16.5V13l2-4.5h8l4.5 4.5 2.5 1v2.5zM7 19v-2.5M17 19v-2.5M13.5 8.5L17 4"/>',
 'window': '<path d="M5 19V10a6 6 0 0 1 6-6h8v15zM5 12h14"/>',
 'shade': '<rect x="4" y="5" width="16" height="12" rx="2"/><path d="M4 9h16M4 13h16M12 17v3"/>',
 'wheel': '<circle cx="12" cy="12" r="8"/><circle cx="12" cy="12" r="2"/><path d="M4.3 10.5h5.9M13.8 10.5h5.9M12 14v6"/>',
 'seat': '<path d="M8 4.5V13h7M8 13l-1.5 6H16"/><path d="M13 4c-1 1 1 2 0 3M16 4c-1 1 1 2 0 3"/>',
 'phone': '<path d="M6 4h3l1.5 4-2 1.5a11 11 0 0 0 6 6l1.5-2 4 1.5v3a2 2 0 0 1-2 2A15 15 0 0 1 4 6a2 2 0 0 1 2-2z"/>',
 'camera': '<rect x="3.5" y="7" width="12" height="10" rx="2.2"/><path d="M15.5 10.5l5-2.5v8l-5-2.5z"/>',
 'moon': '<path d="M19 14.5A7.5 7.5 0 0 1 9.5 5a7.5 7.5 0 1 0 9.5 9.5z"/>',
 'grip': '<path d="M9 6h.01M15 6h.01M9 12h.01M15 12h.01M9 18h.01M15 18h.01" stroke-width="2.8"/>',
 'clock': '<circle cx="12" cy="12" r="8"/><path d="M12 7.5V12l3 2"/>',
 'layout': '<rect x="3.5" y="5" width="17" height="14" rx="2.5"/><path d="M9.5 5v14"/>',
 'terminal': '<rect x="3.5" y="5" width="17" height="14" rx="2.5"/><path d="M7.5 10l3 2.5-3 2.5M13 15h3.5"/>',
 'info': '<circle cx="12" cy="12" r="8"/><path d="M12 11v5M12 8h.01"/>',
 'widgets': '<rect x="4" y="4" width="7" height="7" rx="2"/><rect x="13" y="4" width="7" height="4" rx="1.6"/><rect x="13" y="11" width="7" height="9" rx="2"/><rect x="4" y="14" width="7" height="6" rx="2"/>',
 'drop': '<path d="M12 3.5s6 6.3 6 10.5a6 6 0 0 1-12 0c0-4.2 6-10.5 6-10.5z"/>',
 'homepin': '<path d="M4 11.5L12 4.5l8 7V20h-5.5v-5.5h-5V20H4z"/>',
 'work': '<rect x="4" y="8" width="16" height="11" rx="2"/><path d="M9 8V6a1.5 1.5 0 0 1 1.5-1.5h3A1.5 1.5 0 0 1 15 6v2M4 13h16"/>',
 'bell': '<path d="M6 16.5V11a6 6 0 0 1 12 0v5.5l1.5 2h-15zM10 20.5a2 2 0 0 0 4 0"/>',
 'wifioff': P['wifi'] + '<path d="M4 4l16 16"/>',
 'chev': '<path d="M9.5 6l6 6-6 6"/>',
 'search': '<circle cx="11" cy="11" r="6.5"/><path d="M16 16l4 4"/>',
 'road': '<path d="M7 20L9.5 4M17 20L14.5 4M12 6v2M12 11v2M12 16v2"/>',
})

FONT = v2.FONT
OPTS = '["#C8F560","#4F8CFF","#8B6CFF","#FF7A59"]'

def page(title, w, h, body, accent='#C8F560'):
    html = f'''<!doctype html>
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
body{{margin:0;font-family:Inter,system-ui,sans-serif;-webkit-font-smoothing:antialiased}}
button{{font:inherit;color:inherit;cursor:pointer;border:0;padding:0;background:none}}
svg,img{{display:block;flex:none}}
ul{{margin:0;padding-left:20px}}
a{{color:#1F4FD8}}a:hover{{color:#16379A}}
</style>
</helmet>
{body}
</x-dc>
<script type="text/x-dc" data-dc-script data-props='{{"accent":{{"editor":"color","default":"{accent}","options":{OPTS}}},"$preview":{{"width":{w},"height":{h}}}}}'>
class Component extends DCLogic {{
renderVals() {{
return {{ accent: this.props.accent ?? '{accent}' }};
}}
}}
</script>
</body>
</html>
'''
    return html.replace(ACC, '{{accent}}')

T = DARK
cap = v2.cap; mbtn = v2.mbtn; ring = v2.ring; slot = v2.slot; frame = v2.frame
glassbtn = v2.glassbtn; carsvg = v2.carsvg; dim_rest = v2.dim_rest
MUSIC_IMG, NAV_IMG = v2.MUSIC_IMG, v2.NAV_IMG

def menu(T, variant='base', active=None, time='09:41', date='вт 29', extra=None, net='pair'):
    ink, mute = T['ink'], T['mute']
    tm = f'<div style="text-align: center"><div style="font-size: 19px; line-height: 22px; font-weight: 600; {NUM}">{time}</div><div style="font-size: 12px; line-height: 16px; color: {mute}">{date}</div></div>'
    weather = f'<div style="display: flex; flex-direction: column; align-items: center; gap: 2px">{ic("snow", 20)}<div style="font-size: 15px; line-height: 18px; font-weight: 600; {NUM}">−4°</div></div>'
    act = f'<span aria-hidden="true" style="position: absolute; inset: -5px; border-radius: 50%; border: 2px solid {ACC}; box-shadow: 0 0 16px {ACC}88"></span>' if active == 'charge' else ''
    if variant == 'charging':
        center = f'<span style="color: {ACC}">{ic("bolt", 18)}</span>'
        under = f'<div style="font-size: 13px; line-height: 16px; font-weight: 600; {NUM}">62%</div><div style="font-size: 12px; line-height: 15px; color: {mute}; text-align: center; {NUM}">47 кВт<br>24 мин</div>'
        mid = ''
    elif variant == 'low':
        center = f'<span style="font-size: 15px; font-weight: 600; color: {AMB}; {NUM}">14</span>'
        under = f'<div style="font-size: 12px; line-height: 16px; color: {AMB}; {NUM}">48 км</div>'
        mid = weather
    else:
        center = f'<span style="font-size: 15px; font-weight: 600; {NUM}">62</span>'
        under = f'<div style="font-size: 12px; line-height: 16px; color: {mute}; {NUM}">212 км</div>'
        mid = weather
    pct = 14 if variant == 'low' else 62
    rg = f'<button type="button" aria-label="Заряд {pct} %, открыть страницу заряда" style="position: relative; border-radius: 50%">{ring(T, pct, center, 46, AMB if variant == "low" else None)}{act}</button>'
    status = cap(T, tm + mid + rg + under, '20px 0 12px', 8)
    on = variant != 'offline'
    if net == 'single':
        netc = cap(T, mbtn(T, 'wifi', 'Сети: Wi-Fi и Bluetooth включены', on), '8px 0', 6)
    else:
        netc = cap(T, mbtn(T, 'wifi' if on else 'wifioff', 'Wi-Fi', on, dim=not on) + mbtn(T, 'bt', 'Bluetooth', on, dim=not on), '8px 0', 6)
    badge = AMB if variant == 'warning' else None
    items = mbtn(T, 'car', 'Машина', False, badge, active == 'car') + mbtn(T, 'bolt', 'Зарядные станции', False, G if on else None, active == 'bolt')
    if extra:
        for i, l in extra:
            items += mbtn(T, i, l)
    panels = cap(T, items, '8px 0', 6)
    system = cap(T, mbtn(T, 'grid', 'Все приложения') + mbtn(T, 'sliders', 'Настройки', ring=(active == 'settings')), '8px 0', 6)
    return f'<div style="width: 72px; flex: none; display: flex; flex-direction: column; gap: 8px; color: {ink}; position: relative; z-index: 3">{status}{netc}{panels}<div style="flex: 1"></div>{system}</div>'

MUSIC_ALT, NAV_ALT = v2.MUSIC_ALT, v2.NAV_ALT

def base(T, variant='base', active=None, overlay='', music_extra='', time='09:41'):
    return frame(T, menu(T, variant, active, time) + slot(MUSIC_IMG, 384, MUSIC_ALT, True, music_extra) + slot(NAV_IMG, 0, NAV_ALT, True, '', flex=1), None, overlay)

def sp(*items, gap=10):
    return '<span style="display: inline-flex; gap: ' + str(gap) + 'px; align-items: baseline">' + ''.join(f'<span>{i}</span>' for i in items) + '</span>'

LAB = lambda T: f'font-size: 12px; line-height: 16px; font-weight: 600; letter-spacing: 0.06em; text-transform: uppercase; color: {T["mute"]}'

def shell(T, title, right, body, left=100, w=384):
    return f'''<div style="position: absolute; left: {left}px; top: 16px; bottom: 8px; width: {w}px; box-sizing: border-box; border-radius: 28px; padding: 20px 22px 22px; background: {T['sheet']}; border: 1px solid {T['glassb']}; backdrop-filter: blur(38px) saturate(1.5); -webkit-backdrop-filter: blur(38px) saturate(1.5); box-shadow: 0 24px 60px rgba(0,0,0,0.5); color: {T['ink']}; display: flex; flex-direction: column; z-index: 2">
<div style="display: flex; align-items: center; justify-content: space-between; height: 44px; flex: none"><span style="font-size: 22px; line-height: 28px; font-weight: 600; letter-spacing: -0.01em">{title}</span>{right}</div>
{body}
</div>'''

def tile(T, k, v, sub=''):
    s = f'<div style="font-size: 12px; line-height: 15px; color: {T["mute"]}; {NUM}">{sub}</div>' if sub else ''
    return f'<div style="flex: 1; min-width: 0; border-radius: 18px; background: {T["off"]}; padding: 10px 14px; box-sizing: border-box"><div style="font-size: 12px; line-height: 16px; color: {T["mute"]}">{k}</div><div style="font-size: 20px; line-height: 26px; font-weight: 600; {NUM}">{v}</div>{s}</div>'

# ---------- charge page ----------
def spark(vals, w=300, h=44, hi=None):
    n = len(vals); bw = (w - (n - 1) * 4) / n; mx = max(vals)
    out = ''
    for i, v in enumerate(vals):
        bh = max(4, h * v / mx); x = i * (bw + 4)
        col = ACC if i == n - 1 else 'rgba(255,255,255,0.22)'
        out += f'<rect x="{x:.1f}" y="{h - bh:.1f}" width="{bw:.1f}" height="{bh:.1f}" rx="3" fill="{col}"/>'
    return f'<svg aria-hidden="true" width="{w}" height="{h}" viewBox="0 0 {w} {h}">{out}</svg>'

def charge_sheet(T):
    body = f'''<div style="display: flex; align-items: flex-end; justify-content: space-between; margin-top: 8px">
<div><div style="{LAB(T)}">Реальный запас</div><div style="display: flex; align-items: baseline; gap: 6px"><span style="font-size: 64px; line-height: 66px; font-weight: 600; letter-spacing: -0.03em; {NUM}">212</span><span style="font-size: 22px; font-weight: 500; color: {T['mute']}">км</span></div></div>
<div style="text-align: right; padding-bottom: 8px"><div style="font-size: 26px; line-height: 30px; font-weight: 600; {NUM}">62%</div><div style="font-size: 13px; line-height: 16px; color: {T['mute']}; {NUM}">по приборке 248 км</div></div></div>
<div style="position: relative; height: 10px; border-radius: 5px; background: {T['off']}; margin-top: 12px"><div style="width: 62%; height: 100%; border-radius: 5px; background: {ACC}; box-shadow: 0 0 16px {ACC}AA"></div><div aria-hidden="true" style="position: absolute; left: 20%; top: -4px; width: 2px; height: 18px; border-radius: 1px; background: {AMB}"></div></div>
<div style="display: flex; justify-content: space-between; font-size: 12px; line-height: 18px; color: {T['mute']}; margin-top: 4px; {NUM}"><span>0</span><span style="color: {AMB}">порог 20 %</span><span>100 %</span></div>
<div style="border-radius: 20px; padding: 14px 16px; margin-top: 12px; background: {T['off']}; border: 1px solid {ACC}66; box-shadow: 0 0 24px {ACC}22"><div style="display: flex; align-items: center; gap: 10px"><span style="color: {ACC}">{ic('bolt', 22)}</span><span style="font-size: 18px; line-height: 22px; font-weight: 600">Заряжаться в пятницу</span></div><div style="font-size: 14px; line-height: 20px; color: {T['mute']}; margin-top: 6px">143 км до порога</div></div>
<div style="margin-top: 14px"><div style="display: flex; justify-content: space-between; align-items: baseline"><span style="{LAB(T)}">Расход за 50 км</span><span style="font-size: 15px; font-weight: 600; {NUM}">20,9 кВт·ч/100 км</span></div><div style="margin-top: 8px">{spark([19, 21, 24, 20, 25, 22, 19, 23, 20, 18, 22, 21], 338, 40)}</div></div>
<div style="display: flex; gap: 8px; margin-top: 12px">{tile(T, 'До 80 % на быстрой', '9 мин', '120 кВт')}{tile(T, 'До 100 % дома', '3 ч 50', '7 кВт')}</div>
<div style="flex: 1"></div>
<button type="button" style="height: 52px; border-radius: 26px; background: {ACC}; color: #0B0B0C; font-size: 15px; font-weight: 600; display: flex; align-items: center; justify-content: center; gap: 8px; box-shadow: 0 0 20px {ACC}66">{ic('nav', 18)}Станция 1<span style="font-weight: 500; opacity: 0.7">3,2 км</span></button>'''
    return shell(T, 'Заряд', glassbtn(T, 'close', 'Закрыть'), body)

# ---------- stations ----------
def stalls(free, busy, off=0, big=False):
    w, h, g = (16, 26, 5) if big else (9, 15, 3)
    out = ''
    for _ in range(free):
        out += f'<span style="width: {w}px; height: {h}px; border-radius: {4 if big else 3}px; background: {ACC}; box-shadow: 0 0 {10 if big else 6}px {ACC}AA"></span>'
    for _ in range(busy):
        out += f'<span style="width: {w}px; height: {h}px; border-radius: {4 if big else 3}px; background: rgba(255,255,255,0.22)"></span>'
    for _ in range(off):
        out += f'<span style="width: {w}px; height: {h}px; border-radius: {4 if big else 3}px; box-sizing: border-box; border: 1.5px dashed rgba(255,255,255,0.35)"></span>'
    return f'<span aria-hidden="true" style="display: flex; gap: {g}px">{out}</span>'

def st_row(T, name, sub, free, total, off=0):
    if off == total:
        txt, col = 'не в сети', T['mute']
    elif free == 0:
        txt, col = f'0 из {total}', AMB
    else:
        txt, col = f'{free} из {total}', T['ink']
    return f'''<button type="button" style="display: flex; align-items: center; justify-content: space-between; gap: 10px; width: 100%; height: 64px; padding: 0 4px; text-align: left; border-top: 1px solid {T['line']}">
<span style="min-width: 0"><span style="display: block; font-size: 17px; line-height: 22px; font-weight: 600">{name}</span><span style="display: block; font-size: 13px; line-height: 17px; color: {T['mute']}; {NUM}">{sub}</span></span>
<span style="display: flex; flex-direction: column; align-items: flex-end; gap: 5px; flex: none">{stalls(free, total - free - off, off)}<span style="font-size: 13px; line-height: 15px; font-weight: 600; color: {col}; {NUM}">{txt}</span></span>
</button>'''

def stations_sheet(T):
    chip = lambda t: f'<span style="height: 28px; padding: 0 10px; border-radius: 14px; background: {T["off"]}; display: inline-flex; align-items: center; font-size: 13px; font-weight: 500; {NUM}">{t}</span>'
    hero = f'''<div style="border-radius: 24px; padding: 16px 16px 16px 18px; background: {T['off']}; margin-top: 10px">
<div style="display: flex; align-items: flex-start; justify-content: space-between"><div><div style="{LAB(T)}">Ближайшая свободная</div><div style="font-size: 22px; line-height: 28px; font-weight: 600; margin-top: 2px">Станция 1</div><div style="font-size: 14px; line-height: 18px; color: {T['mute']}; {NUM}">{sp('3,2 км', '7 минут')}</div></div><div style="text-align: right"><div style="font-size: 40px; line-height: 42px; font-weight: 600; letter-spacing: -0.02em; {NUM}">2<span style="font-size: 20px; font-weight: 500; color: {T['mute']}"> из 4</span></div></div></div>
<div style="display: flex; align-items: center; justify-content: space-between; margin-top: 12px">{stalls(2, 2, 0, True)}<span style="display: flex; gap: 6px">{chip('GB/T DC')}{chip('120 кВт')}</span></div>
<button type="button" style="margin-top: 14px; width: 100%; height: 48px; border-radius: 24px; background: {ACC}; color: #0B0B0C; font-size: 15px; font-weight: 600; display: flex; align-items: center; justify-content: center; gap: 8px; box-shadow: 0 0 20px {ACC}66">{ic('nav', 18)}Маршрут</button>
</div>'''
    body = f'''{hero}
<div style="margin-top: 12px">{st_row(T, 'Станция 2', sp('CCS', '150 кВт', '5,8 км'), 1, 2)}{st_row(T, 'Станция 3', sp('GB/T DC', '60 кВт', '6,4 км'), 0, 3)}{st_row(T, 'Станция 4', sp('GB/T AC', '22 кВт', '9,1 км'), 0, 2, 2)}</div>
<div style="flex: 1"></div>
<div style="display: flex; align-items: center; justify-content: space-between"><span style="font-size: 13px; color: {T['mute']}">Обновлено минуту назад</span><button type="button" style="height: 44px; padding: 0 16px; border-radius: 22px; background: {T['off']}; font-size: 14px; font-weight: 600; display: flex; align-items: center; gap: 6px">{ic('plus', 16, 2.2)}Станция</button></div>'''
    return shell(T, 'Зарядные станции', glassbtn(T, 'refresh', 'Обновить'), body)

def stations_tiles(T):
    def t(name, power, free, total, km, off=0):
        if off == total:
            big, col = '<span style="font-size: 26px; font-weight: 500">нет связи</span>', T['mute']; cap_ = ''
        else:
            big, col = str(free), (T['ink'] if free else AMB); cap_ = f'из {total} свободно'
        glow = f'border: 1px solid {ACC}55; box-shadow: 0 0 22px {ACC}22;' if free and off != total else f'border: 1px solid {T["line"]};'
        return f'''<button type="button" style="text-align: left; border-radius: 22px; background: {T['off']}; padding: 14px 14px 12px; box-sizing: border-box; height: 168px; display: flex; flex-direction: column; {glow}">
<span style="display: flex; align-items: baseline; gap: 6px"><span style="font-size: 44px; line-height: 44px; font-weight: 600; letter-spacing: -0.02em; color: {col}; {NUM}">{big}</span><span style="font-size: 13px; color: {T['mute']}">{cap_}</span></span>
<span style="margin-top: 8px">{stalls(free, total - free - off, off)}</span>
<span style="flex: 1"></span>
<span style="font-size: 16px; line-height: 20px; font-weight: 600">{name}</span>
<span style="font-size: 13px; line-height: 17px; color: {T['mute']}; {NUM}">{sp(power, km)}</span>
</button>'''
    body = f'''<div style="display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 10px; margin-top: 10px">{t('Станция 1', 'DC 120 кВт', 2, 4, '3,2 км')}{t('Станция 2', 'CCS 150 кВт', 1, 2, '5,8 км')}{t('Станция 3', 'DC 60 кВт', 0, 3, '6,4 км')}{t('Станция 4', 'AC 22 кВт', 0, 2, '9,1 км', 2)}</div>
<div style="flex: 1"></div>
<div style="display: flex; align-items: center; justify-content: space-between"><span style="font-size: 13px; color: {T['mute']}">Обновлено минуту назад</span><button type="button" style="height: 44px; padding: 0 16px; border-radius: 22px; background: {T['off']}; font-size: 14px; font-weight: 600; display: flex; align-items: center; gap: 6px">{ic('plus', 16, 2.2)}Станция</button></div>'''
    return shell(T, 'Зарядные станции', glassbtn(T, 'refresh', 'Обновить'), body)

# ---------- car variants ----------
def tabs(T, active):
    names = ['Сводка', 'Поездка', 'Действия', 'Техника']
    out = ''
    for n in names:
        if n == active:
            out += f'<button type="button" aria-pressed="true" style="height: 36px; padding: 0 11px; border-radius: 18px; background: {ACC}; color: #0B0B0C; font-size: 13px; font-weight: 600; box-shadow: 0 0 14px {ACC}66">{n}</button>'
        else:
            out += f'<button type="button" aria-pressed="false" style="height: 36px; padding: 0 11px; border-radius: 18px; background: {T["off"]}; font-size: 13px; font-weight: 600">{n}</button>'
    return f'<div style="display: flex; gap: 6px; margin-top: 8px">{out}</div>'

def qrow(T, icon, k, v):
    return f'<div style="display: flex; align-items: center; gap: 12px; height: 48px; border-top: 1px solid {T["line"]}"><span style="color: {T["mute"]}">{ic(icon, 20)}</span><span style="flex: 1; font-size: 15px; line-height: 20px">{k}</span><span style="font-size: 15px; line-height: 20px; font-weight: 600; {NUM}">{v}</span></div>'

def car_summary(T):
    body = tabs(T, 'Сводка') + f'''<div style="position: relative; display: flex; justify-content: center; margin-top: 14px; height: 216px"><div aria-hidden="true" style="position: absolute; left: 50%; top: 50%; width: 150px; height: 190px; margin: -95px 0 0 -75px; border-radius: 50%; background: {ACC}; opacity: 0.22; filter: blur(36px)"></div><div style="position: relative">{carsvg(T, 108, 216)}</div></div>
<div style="display: flex; align-items: center; gap: 10px; margin-top: 12px"><span style="width: 32px; height: 32px; border-radius: 50%; background: {ACC}; color: #0B0B0C; display: flex; align-items: center; justify-content: center; box-shadow: 0 0 16px {ACC}88">{ic('check', 18, 2.6)}</span><span style="font-size: 20px; line-height: 26px; font-weight: 600">Всё в порядке</span></div>
<div style="margin-top: 10px">{qrow(T, 'lock', 'Двери и багажник', 'закрыты')}{qrow(T, 'wheel', 'Шины', '2,3–2,4 бар')}{qrow(T, 'window', 'Окна', 'закрыты')}</div>
<div style="flex: 1"></div>
<div style="display: flex; gap: 8px">{tile(T, 'За бортом', '−4°')}{tile(T, 'В салоне', '21°')}</div>'''
    return shell(T, 'Машина', glassbtn(T, 'close', 'Закрыть'), body)

def week(T, vals, today=6):
    days = ['ср', 'чт', 'пт', 'сб', 'вс', 'пн', 'вт']; mx = max(vals); out = ''
    for i, v in enumerate(vals):
        h = max(6, round(96 * v / mx))
        st = f'background: {ACC}; box-shadow: 0 0 14px {ACC}88;' if i == today else 'background: rgba(255,255,255,0.20);'
        lab = T['ink'] if i == today else T['mute']
        out += f'<div style="flex: 1; display: flex; flex-direction: column; align-items: center; gap: 6px; justify-content: flex-end; height: 132px"><span style="font-size: 12px; color: {lab}; {NUM}">{v}</span><span aria-hidden="true" style="width: 100%; height: {h}px; border-radius: 8px; {st}"></span><span style="font-size: 12px; color: {lab}">{days[i]}</span></div>'
    return f'<div style="display: flex; gap: 8px; align-items: flex-end">{out}</div>'

def car_trip(T):
    body = tabs(T, 'Поездка') + f'''<div style="margin-top: 16px"><div style="{LAB(T)}">Сегодня</div><div style="display: flex; align-items: baseline; gap: 14px; margin-top: 2px"><span style="font-size: 56px; line-height: 58px; font-weight: 600; letter-spacing: -0.03em; {NUM}">38<span style="font-size: 22px; font-weight: 500; color: {T['mute']}"> км</span></span><span style="font-size: 20px; font-weight: 600; {NUM}">52 мин</span></div></div>
<div style="display: flex; gap: 8px; margin-top: 12px">{tile(T, 'Расход', '20,9', 'кВт·ч на 100 км')}{tile(T, 'Потрачено', '7,9', 'кВт·ч')}</div>
<div style="margin-top: 16px"><div style="display: flex; justify-content: space-between; align-items: baseline; margin-bottom: 6px"><span style="{LAB(T)}">7 дней, км</span><span style="font-size: 14px; font-weight: 600; {NUM}">{sp('266 км', '55,6 кВт·ч')}</span></div>{week(T, [42, 51, 18, 64, 9, 44, 38])}</div>
<div style="flex: 1"></div>
<div>{qrow(T, 'road', 'Пробег', '12 480 км')}</div>'''
    return shell(T, 'Машина', glassbtn(T, 'close', 'Закрыть'), body)

def car_actions(T):
    def act(icon, name, state, on=False, levels=None):
        st = f'background: {ACC}; color: #0B0B0C; box-shadow: 0 0 20px {ACC}66;' if on else f'background: {T["off"]};'
        sub = '#0B0B0C' if on else T['mute']
        lv = ''
        if levels is not None:
            lv = '<span aria-hidden="true" style="display: flex; gap: 4px; margin-top: 6px">' + ''.join(f'<span style="width: 14px; height: 4px; border-radius: 2px; background: {"#0B0B0C" if (on and i < levels) else ("rgba(11,11,12,0.25)" if on else "rgba(255,255,255,0.22)")}"></span>' for i in range(3)) + '</span>'
        return f'<button type="button" aria-pressed="{"true" if on else "false"}" style="height: 112px; border-radius: 24px; padding: 14px; box-sizing: border-box; text-align: left; display: flex; flex-direction: column; {st}">{ic(icon, 26)}<span style="flex: 1"></span><span style="font-size: 16px; line-height: 20px; font-weight: 600">{name}</span><span style="font-size: 13px; line-height: 16px; color: {sub}">{state}</span>{lv}</button>'
    body = tabs(T, 'Действия') + f'''<div style="display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 10px; margin-top: 14px">
{act('lock', 'Замки', 'закрыты', True)}{act('trunk', 'Багажник', 'закрыт')}{act('window', 'Проветрить', 'окна закрыты')}{act('shade', 'Шторка', 'закрыта')}{act('wheel', 'Руль', 'подогрев выкл')}{act('seat', 'Сиденье', 'подогрев 2', True, 2)}</div>'''
    return shell(T, 'Машина', glassbtn(T, 'close', 'Закрыть'), body)

def car_tech(T):
    def row(k, v, sub=''):
        s = f'<span style="font-size: 12px; color: {T["mute"]}; margin-left: 6px; {NUM}">{sub}</span>' if sub else ''
        return f'<div style="display: flex; align-items: baseline; justify-content: space-between; height: 42px; border-top: 1px solid {T["line"]}"><span style="font-size: 15px; line-height: 20px">{k}</span><span><span style="font-size: 16px; font-weight: 600; {NUM}">{v}</span>{s}</span></div>'
    body = tabs(T, 'Техника') + f'''<div style="display: flex; gap: 8px; margin-top: 14px">{tile(T, 'Здоровье батареи', '98 %')}{tile(T, 'Мощность сейчас', '0 кВт')}</div>
<div style="margin-top: 14px"><div style="{LAB(T)}; margin-bottom: 6px">Батарея</div>{row('Температура', '18–21°')}{row('Разброс ячеек', '12 мВ', '3,262–3,274 В')}{row('Энергии в батарее', '44,2 кВт·ч')}</div>
<div style="margin-top: 12px"><div style="{LAB(T)}; margin-bottom: 6px">Системы</div>{row('Бортовая сеть', '13,8 В')}{row('Мотор', '24°')}{row('Инвертор', '27°')}</div>'''
    return shell(T, 'Машина', glassbtn(T, 'close', 'Закрыть'), body)

# ---------- settings ----------
def switch(T, on):
    if on:
        return f'<span aria-hidden="true" style="width: 46px; height: 28px; border-radius: 14px; background: {ACC}; box-shadow: 0 0 12px {ACC}77; display: inline-flex; align-items: center; justify-content: flex-end; padding: 0 3px; box-sizing: border-box; flex: none"><span style="width: 22px; height: 22px; border-radius: 50%; background: #0B0B0C"></span></span>'
    return f'<span aria-hidden="true" style="width: 46px; height: 28px; border-radius: 14px; background: rgba(255,255,255,0.16); display: inline-flex; align-items: center; padding: 0 3px; box-sizing: border-box; flex: none"><span style="width: 22px; height: 22px; border-radius: 50%; background: #F4F4F5"></span></span>'

def seg(T, items, active, h=40):
    out = ''
    for n in items:
        if n == active:
            out += f'<button type="button" aria-pressed="true" style="flex: 1; height: {h - 8}px; border-radius: {(h - 8) // 2}px; background: {ACC}; color: #0B0B0C; font-size: 13px; font-weight: 600; white-space: nowrap; padding: 0 10px">{n}</button>'
        else:
            out += f'<button type="button" aria-pressed="false" style="flex: 1; height: {h - 8}px; border-radius: {(h - 8) // 2}px; font-size: 13px; font-weight: 600; white-space: nowrap; padding: 0 10px">{n}</button>'
    return f'<div style="display: flex; gap: 2px; padding: 4px; border-radius: {h // 2}px; background: {T["off"]}; box-sizing: border-box; height: {h}px">{out}</div>'

def slider(T, pct, val):
    return f'<div style="display: flex; align-items: center; gap: 12px"><div style="position: relative; flex: 1; height: 6px; border-radius: 3px; background: rgba(255,255,255,0.16)"><div style="width: {pct}%; height: 100%; border-radius: 3px; background: {ACC}"></div><span aria-hidden="true" style="position: absolute; left: {pct}%; top: 50%; width: 22px; height: 22px; margin: -11px 0 0 -11px; border-radius: 50%; background: #F4F4F5; box-shadow: 0 0 12px {ACC}88"></span></div><span style="font-size: 14px; font-weight: 600; width: 48px; text-align: right; {NUM}">{val}</span></div>'

def setrow(T, label, control, sub=''):
    s = f'<span style="display: block; font-size: 12px; line-height: 16px; color: {T["mute"]}">{sub}</span>' if sub else ''
    return f'<div style="display: flex; align-items: center; justify-content: space-between; gap: 12px; min-height: 44px"><span><span style="display: block; font-size: 15px; line-height: 20px">{label}</span>{s}</span>{control}</div>'

NAVI = [('layout', 'Слоты'), ('widgets', 'Меню и виджеты'), ('drop', 'Оформление'), ('car', 'Машина и данные'), ('terminal', 'Доступ'), ('info', 'О приложении')]

def settings_shell(T, active, content):
    nav = ''
    for i, n in NAVI:
        if n == active:
            nav += f'<button type="button" aria-current="page" style="display: flex; align-items: center; gap: 12px; height: 48px; padding: 0 14px; border-radius: 24px; background: {T["off"]}; font-size: 15px; font-weight: 600; text-align: left"><span style="color: {ACC}">{ic(i, 20)}</span>{n}</button>'
        else:
            nav += f'<button type="button" style="display: flex; align-items: center; gap: 12px; height: 48px; padding: 0 14px; border-radius: 24px; font-size: 15px; font-weight: 500; text-align: left; color: {T["mute"]}">{ic(i, 20)}{n}</button>'
    return f'''<div aria-hidden="true" style="position: absolute; left: 100px; top: 16px; right: 16px; bottom: 8px; border-radius: 28px; background: rgba(6,6,8,0.30); backdrop-filter: blur(30px) saturate(1.3); -webkit-backdrop-filter: blur(30px) saturate(1.3); z-index: 1"></div>
<div style="position: absolute; left: 100px; top: 16px; right: 16px; bottom: 8px; border-radius: 28px; box-sizing: border-box; padding: 20px; background: {T['sheet']}; border: 1px solid {T['glassb']}; color: {T['ink']}; display: flex; gap: 20px; z-index: 2">
<div style="width: 216px; flex: none; display: flex; flex-direction: column; gap: 4px"><div style="font-size: 22px; line-height: 28px; font-weight: 600; padding: 8px 14px 12px">Настройки</div>{nav}</div>
<div style="flex: 1; min-width: 0; display: flex; flex-direction: column">{content}</div>
<div style="position: absolute; right: 20px; top: 20px">{glassbtn(T, 'close', 'Закрыть настройки')}</div>
</div>'''

def card(T, inner, extra=''):
    return f'<div style="flex: 1; min-width: 0; border-radius: 24px; background: {T["off"]}; padding: 16px 18px; box-sizing: border-box; display: flex; flex-direction: column; gap: 12px; {extra}">{inner}</div>'

def settings_slots(T):
    def slotcard(title, app, appicon, scale, pct):
        return card(T, f'''<div style="{LAB(T)}">{title}</div>
<div style="display: flex; align-items: center; gap: 12px"><span style="width: 52px; height: 52px; border-radius: 16px; background: rgba(255,255,255,0.12); display: flex; align-items: center; justify-content: center; flex: none">{ic(appicon, 24)}</span><span style="flex: 1; min-width: 0"><span style="display: block; font-size: 17px; line-height: 22px; font-weight: 600">{app}</span><span style="display: block; font-size: 13px; line-height: 16px; color: {T['mute']}">работает в окне</span></span><button type="button" style="height: 40px; padding: 0 16px; border-radius: 20px; background: rgba(255,255,255,0.12); font-size: 14px; font-weight: 600">Сменить</button></div>
<div><div style="font-size: 13px; line-height: 18px; color: {T['mute']}; margin-bottom: 6px">Как открывать</div>{seg(T, ['В окне', 'Деление DiLink', 'Весь экран'], 'В окне')}</div>
<div><div style="font-size: 13px; line-height: 18px; color: {T['mute']}; margin-bottom: 8px">Масштаб интерфейса</div>{slider(T, pct, scale)}</div>
{setrow(T, 'Запускать при включении', switch(T, True))}
{setrow(T, 'Возвращать после сна', switch(T, True))}''')
    prev = f'''<div aria-hidden="true" style="width: 220px; height: 116px; border-radius: 16px; background: #050506; padding: 8px; box-sizing: border-box; display: flex; gap: 5px; flex: none"><span style="width: 12px; border-radius: 6px; background: rgba(255,255,255,0.16)"></span><span style="flex: 1; border-radius: 8px; background: {ACC}; opacity: 0.9; display: flex; align-items: center; justify-content: center; color: #0B0B0C; font-size: 15px; font-weight: 700">A</span><span style="flex: 2; border-radius: 8px; background: rgba(255,255,255,0.18); display: flex; align-items: center; justify-content: center; font-size: 15px; font-weight: 700">B</span></div>'''
    content = f'''<div style="font-size: 22px; line-height: 28px; font-weight: 600; padding: 8px 0 12px">Слоты</div>
<div style="display: flex; gap: 20px; align-items: center; border-radius: 24px; background: {T['off']}; padding: 14px 18px">{prev}<div style="flex: 1; display: flex; flex-direction: column; gap: 10px"><div style="font-size: 13px; line-height: 18px; color: {T['mute']}">Пропорции A : B</div><div style="display: flex; gap: 10px; align-items: center"><div style="flex: 1">{seg(T, ['1 : 2', '1 : 1', '2 : 1'], '1 : 2')}</div><button type="button" style="height: 40px; padding: 0 16px; border-radius: 20px; background: rgba(255,255,255,0.12); font-size: 14px; font-weight: 600; display: flex; align-items: center; gap: 8px">{ic('swap', 18)}Поменять</button></div></div></div>
<div style="display: flex; gap: 12px; margin-top: 12px; flex: 1; min-height: 0">{slotcard(sp('Слот A', 'малый'), 'YouTube Music', 'note', '100 %', 50)}{slotcard(sp('Слот B', 'большой'), '2ГИС', 'pin', '110 %', 70)}</div>'''
    return settings_shell(T, 'Слоты', content)

def settings_menu(T):
    def mi(icon, name, on, fixed=False):
        ctl = f'<span style="font-size: 13px; color: {T["mute"]}">всегда</span>' if fixed else switch(T, on)
        return f'<div style="display: flex; align-items: center; gap: 10px; height: 44px"><span style="color: {T["mute"]}; opacity: {0.35 if fixed else 1}">{ic("grip", 18)}</span><span style="color: {T["ink"] if on or fixed else T["mute"]}">{ic(icon, 20)}</span><span style="flex: 1; font-size: 15px; line-height: 20px; color: {T["ink"] if on or fixed else T["mute"]}">{name}</span>{ctl}</div>'
    left = card(T, f'<div style="{LAB(T)}">Состав меню</div><div>' + mi('clock', 'Время и дата', True, True) + mi('snow', 'Погода', True) + mi('bolt', 'Заряд', True) + mi('wifi', 'Wi-Fi и Bluetooth', True) + mi('car', 'Машина', True) + mi('bolt', 'Зарядные станции', True) + mi('homepin', 'Куда ехать', False) + mi('phone', 'Телефон', False) + mi('camera', 'Камеры', False) + mi('moon', 'Погасить экран', False) + '</div>', 'gap: 6px;')
    def chip(n, on):
        if on:
            return f'<button type="button" aria-pressed="true" style="height: 36px; padding: 0 12px 0 10px; border-radius: 18px; background: {ACC}; color: #0B0B0C; font-size: 13px; font-weight: 600; display: inline-flex; align-items: center; gap: 4px">{ic("check", 16, 2.6)}{n}</button>'
        return f'<button type="button" aria-pressed="false" style="height: 36px; padding: 0 14px; border-radius: 18px; background: rgba(255,255,255,0.12); font-size: 13px; font-weight: 600">{n}</button>'
    def wt(icon, name, sub):
        return f'<button type="button" style="height: 60px; border-radius: 18px; background: rgba(255,255,255,0.08); padding: 10px 12px; box-sizing: border-box; text-align: left; display: flex; align-items: center; gap: 10px"><span style="width: 40px; height: 40px; border-radius: 12px; background: rgba(255,255,255,0.10); display: flex; align-items: center; justify-content: center; flex: none">{ic(icon, 20)}</span><span style="flex: 1; min-width: 0"><span style="display: block; font-size: 14px; line-height: 18px; font-weight: 600">{name}</span></span><span style="color: {T["mute"]}">{ic("plus", 18, 2.2)}</span></button>'
    right = f'''<div style="flex: 1; min-width: 0; display: flex; flex-direction: column; gap: 12px">
{card(T, f'<div style="{LAB(T)}">Страница «Машина»: вкладки</div><div style="display: flex; flex-wrap: wrap; gap: 8px">{chip("Сводка", True)}{chip("Поездка", True)}{chip("Действия", False)}{chip("Техника", False)}</div>', 'flex: none;')}
{card(T, f'<div style="{LAB(T)}">Виджеты на боковых страницах</div><div style="display: flex; flex-direction: column; gap: 8px">{wt("snow", "Погода на 3 дня", "")}{wt("note", "Мини-плеер", "")}{wt("clock", "Поездка за день", "")}{wt("widgets", "Виджет Android", "")}</div>')}
</div>'''
    content = f'''<div style="font-size: 22px; line-height: 28px; font-weight: 600; padding: 8px 0 12px">Меню и виджеты</div>
<div style="display: flex; gap: 12px; flex: 1; min-height: 0">{left}{right}</div>'''
    return settings_shell(T, 'Меню и виджеты', content)

def settings_picker(T):
    def app(name, cat, note, sel=False, warn=False):
        mark = f'<span aria-hidden="true" style="width: 24px; height: 24px; border-radius: 50%; background: {ACC}; color: #0B0B0C; display: flex; align-items: center; justify-content: center; flex: none; box-shadow: 0 0 12px {ACC}88">{ic("check", 16, 2.8)}</span>' if sel else '<span aria-hidden="true" style="width: 24px; height: 24px; border-radius: 50%; box-sizing: border-box; border: 2px solid rgba(255,255,255,0.28); flex: none"></span>'
        bd = f'border: 1px solid {ACC}66; box-shadow: 0 0 20px {ACC}22;' if sel else f'border: 1px solid transparent;'
        nc = AMB if warn else T['mute']
        return f'<button type="button" aria-pressed="{"true" if sel else "false"}" style="height: 68px; border-radius: 20px; background: {T["off"]}; padding: 0 14px 0 12px; box-sizing: border-box; display: flex; align-items: center; gap: 12px; text-align: left; {bd}"><span aria-hidden="true" style="width: 44px; height: 44px; border-radius: 14px; background: rgba(255,255,255,0.12); display: flex; align-items: center; justify-content: center; font-size: 17px; font-weight: 600; flex: none">{name[0]}</span><span style="flex: 1; min-width: 0"><span style="display: block; font-size: 15px; line-height: 20px; font-weight: 600">{name}</span><span style="display: block; font-size: 12px; line-height: 16px; color: {nc}">{note}</span></span>{mark}</button>'
    def fchip(n, on=False):
        st = f'background: {ACC}; color: #0B0B0C;' if on else f'background: {T["off"]};'
        return f'<button type="button" aria-pressed="{"true" if on else "false"}" style="height: 40px; padding: 0 16px; border-radius: 20px; font-size: 14px; font-weight: 600; {st}">{n}</button>'
    content = f'''<div style="display: flex; align-items: center; gap: 10px; padding: 0 0 12px"><button type="button" aria-label="Назад к слотам" style="width: 44px; height: 44px; border-radius: 50%; background: {T['off']}; display: flex; align-items: center; justify-content: center; transform: scaleX(-1)">{ic('chev', 20, 2.2)}</button><span style="font-size: 22px; line-height: 28px; font-weight: 600">Приложение для слота A</span></div>
<div style="display: flex; gap: 8px; align-items: center"><div style="flex: 1; height: 44px; border-radius: 22px; background: {T['off']}; display: flex; align-items: center; gap: 10px; padding: 0 16px; color: {T['mute']}; font-size: 15px">{ic('search', 18)}Найти приложение</div>{fchip('Все', True)}{fchip('Музыка')}{fchip('Карты')}{fchip('Видео')}</div>
<div style="display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 8px; margin-top: 12px">
{app('YouTube Music', 'музыка', 'работает в окне', True)}{app('Яндекс Музыка', 'музыка', 'работает в окне')}
{app('2ГИС', 'карты', 'работает в окне')}{app('Яндекс Навигатор', 'карты', 'работает в окне')}
{app('YouTube', 'видео', 'работает в окне')}{app('Telegram', 'общение', 'не проверено')}
{app('Камера', 'система', 'только на весь экран', warn=True)}{app('Браузер', 'интернет', 'только деление DiLink', warn=True)}
</div>'''
    return settings_shell(T, 'Слоты', content)

ACCENTS = [('Лайм', '#C8F560'), ('Мята', '#5FE3C0'), ('Лёд', '#7CD4FF'), ('Синий', '#4F8CFF'), ('Фиолетовый', '#8B6CFF'), ('Лаванда', '#B79CFF'), ('Розовый', '#FF6FB1'), ('Коралл', '#FF7A59'), ('Янтарь', '#FFB020'), ('Белый', '#F4F4F5')]

def settings_look(T):
    sw = ''
    for i, (n, c) in enumerate(ACCENTS):
        sel = f'box-shadow: 0 0 0 3px #101014, 0 0 0 5px {c}, 0 0 18px {c}88;' if i == 0 else ''
        sw += f'<button type="button" aria-label="Акцент: {n}" aria-pressed="{"true" if i == 0 else "false"}" style="display: flex; flex-direction: column; align-items: center; gap: 8px"><span style="width: 44px; height: 44px; border-radius: 50%; background: {c}; {sel}"></span><span style="font-size: 12px; line-height: 14px; color: {T["ink"] if i == 0 else T["mute"]}">{n}</span></button>'
    c1 = card(T, f'<div style="{LAB(T)}">Акцентный цвет</div><div style="display: grid; grid-template-columns: repeat(5, minmax(0, 1fr)); gap: 14px 6px">{sw}</div>', 'flex: none;')
    c2 = card(T, f'<div style="{LAB(T)}">Стиль</div>{seg(T, ["Свечение", "DiLink"], "Свечение")}<div style="{LAB(T)}">Тема</div>{seg(T, ["Как в машине", "Тёмная", "Светлая"], "Как в машине")}' + setrow(T, 'Сторона меню', f'<div style="width: 200px">{seg(T, ["Слева", "Справа"], "Слева")}</div>') + setrow(T, '24-часовой формат', switch(T, True)))
    c3 = card(T, f'<div style="{LAB(T)}">Эффекты</div><div><div style="font-size: 15px; line-height: 20px; margin-bottom: 8px">Свечение</div>{slider(T, 60, "60 %")}</div>' + setrow(T, 'Размытие фона', switch(T, True)) + setrow(T, 'Ореол вокруг слотов', switch(T, True)))
    content = f'''<div style="font-size: 22px; line-height: 28px; font-weight: 600; padding: 8px 0 12px">Оформление</div>
{c1}
<div style="display: flex; gap: 12px; margin-top: 12px; flex: 1; min-height: 0">{c2}{c3}</div>'''
    return settings_shell(T, 'Оформление', content)

# ---------- menu variants & palette ----------
def mv(variant, title, text, active=None, time='09:41', extra=None, net='pair'):
    return f'<div style="display: flex; gap: 12px; flex: none"><div style="display: flex; height: 632px">{menu(T, variant, active, time, extra=extra, net=net)}</div><div style="width: 112px; padding-top: 18px"><div style="font-size: 16px; line-height: 21px; font-weight: 600; color: #F4F4F5">{title}</div></div></div>'

def menu_variants():
    return f'''<div style="width: 1280px; height: 720px; box-sizing: border-box; background: {T['frame']}; position: relative; overflow: hidden; padding: 16px">
{v2.ambient(T)}
<div style="position: relative; display: flex; gap: 14px">
{mv('base', 'База', 'Без индикатора сети. Кольцо заряда открывает страницу «Заряд».')}
{mv('base', '23:58', 'Самое широкое время в 24-часовом формате: до краёв капсулы остаётся по 9 dp.', time='23:58')}
{mv('charging', 'Зарядка', 'Вместо погоды мощность и время до цели.')}
{mv('low', 'Мало заряда', 'Кольцо и запас хода жёлтые ниже порога.')}
{mv('offline', 'Wi-Fi выключен', 'Тогглы погашены, подписи нет: иконка перечёркнута.')}
{mv('warning', 'Три раздела', 'Третий раздел помещается, если сети свернуть в одну кнопку. Четвёртый уже нет.', extra=[('homepin', 'Куда ехать')], net='single')}
</div>
<div style="position: absolute; left: 16px; right: 16px; top: 656px; height: 48px; border-radius: 12px; border: 1px dashed rgba(255,255,255,0.28); display: flex; align-items: center; justify-content: center; font-size: 13px; color: #A9A9B2">Штатная панель DiLink</div>
</div>'''

def palette():
    cols = ''
    for n, c in ACCENTS:
        r = 19; circ = 2 * 3.14159 * r; dash = circ * 0.62
        ringsvg = f'<svg aria-hidden="true" width="46" height="46" viewBox="0 0 46 46" style="transform: rotate(-90deg); filter: drop-shadow(0 0 5px {c})"><circle cx="23" cy="23" r="{r}" fill="none" stroke="rgba(255,255,255,0.09)" stroke-width="4"/><circle cx="23" cy="23" r="{r}" fill="none" stroke="{c}" stroke-width="4" stroke-linecap="round" stroke-dasharray="{dash:.1f} {circ:.1f}"/></svg>'
        capsule = f'<div style="width: 72px; padding: 12px 0; border-radius: 36px; background: rgba(255,255,255,0.07); border: 1px solid rgba(255,255,255,0.10); display: flex; flex-direction: column; align-items: center; gap: 8px; color: #F4F4F5">{ringsvg}<span style="width: 52px; height: 52px; border-radius: 50%; background: {c}; color: #0B0B0C; display: flex; align-items: center; justify-content: center; box-shadow: 0 0 22px {c}99">{ic("wifi")}</span><span style="width: 52px; height: 52px; border-radius: 50%; background: rgba(255,255,255,0.09); display: flex; align-items: center; justify-content: center">{ic("car")}</span></div>'
        bar = f'<div style="width: 96px; height: 8px; border-radius: 4px; background: rgba(255,255,255,0.09)"><div style="width: 62%; height: 100%; border-radius: 4px; background: {c}; box-shadow: 0 0 14px {c}AA"></div></div>'
        btn = f'<span style="width: 96px; height: 40px; border-radius: 20px; background: {c}; color: #0B0B0C; display: flex; align-items: center; justify-content: center; font-size: 14px; font-weight: 600; box-shadow: 0 0 18px {c}66">Маршрут</span>'
        glow = f'<div aria-hidden="true" style="position: absolute; left: 50%; top: 120px; width: 120px; height: 200px; margin-left: -60px; border-radius: 50%; background: {c}; opacity: 0.20; filter: blur(50px)"></div>'
        cols += f'<div style="position: relative; flex: 1; display: flex; flex-direction: column; align-items: center; gap: 18px; padding-top: 28px">{glow}<div style="position: relative; display: flex; flex-direction: column; align-items: center; gap: 18px">{capsule}{bar}{btn}<div style="text-align: center"><div style="font-size: 15px; line-height: 20px; font-weight: 600; color: #F4F4F5">{n}</div><div style="font-size: 12px; line-height: 16px; color: #A9A9B2; {NUM}">{c}</div></div></div></div>'
    return f'<div style="width: 1280px; height: 520px; box-sizing: border-box; background: {T["frame"]}; position: relative; overflow: hidden; padding: 28px 24px; display: flex; flex-direction: column"><div style="font-size: 24px; line-height: 30px; font-weight: 600; color: #F4F4F5">Акценты</div><div style="flex: 1; display: flex; gap: 4px">{cols}</div></div>'

# ---------- map full ----------
mapslot = f'<div style="flex: 1; min-width: 0; position: relative"><div data-picture-slot style="position: absolute; inset: 0; border-radius: 28px; background: #232B3E; color: #C9CFDD; display: flex; align-items: center; justify-content: center; font-size: 15px; font-weight: 500">Скриншот карт 1728 × 948 px</div>{v2.mini_player(T)}</div>'

boards = {}
def add(name, title, body, accent='#C8F560', w=1280, h=720):
    boards[name] = (title, body, accent, w, h)

add('Visual-Day.dc.html', 'Основной экран', base(T))
add('Visual-Light.dc.html', 'Светлая оболочка', frame(LIGHT, menu(LIGHT) + slot(MUSIC_IMG, 384, MUSIC_ALT) + slot(NAV_IMG, 0, NAV_ALT, flex=1)))
add('Visual-Slot-Controls.dc.html', 'Контролы слота и пропорции', base(T, overlay=v2.grip(487) + v2.ratio_pill(372, 470), music_extra=v2.slot_controls(T)))
add('Visual-Map-Full.dc.html', 'Карта на весь экран, плеер свёрнут', frame(T, menu(T) + mapslot))

add('Visual-Charge.dc.html', 'Заряд', base(T, active='charge', overlay=dim_rest() + charge_sheet(T)))
add('Visual-Stations.dc.html', 'Зарядные станции: список', base(T, active='bolt', overlay=dim_rest() + stations_sheet(T)))
add('Visual-Stations-Tiles.dc.html', 'Зарядные станции: плитки', base(T, active='bolt', overlay=dim_rest() + stations_tiles(T)))
add('Visual-Menu-Variants.dc.html', 'Меню: варианты наполнения', menu_variants())

add('Visual-Menu-Open.dc.html', 'Машина: сводка', base(T, active='car', overlay=dim_rest() + car_summary(T)))
add('Visual-Car-Trip.dc.html', 'Машина: поездка', base(T, active='car', overlay=dim_rest() + car_trip(T)))
add('Visual-Car-Actions.dc.html', 'Машина: действия', base(T, active='car', overlay=dim_rest() + car_actions(T)))
add('Visual-Car-Tech.dc.html', 'Машина: техника', base(T, active='car', overlay=dim_rest() + car_tech(T)))

add('Visual-Settings-Slots.dc.html', 'Настройки: слоты', base(T, active='settings', overlay=settings_slots(T)))
add('Visual-Settings-Picker.dc.html', 'Настройки: выбор приложения', base(T, active='settings', overlay=settings_picker(T)))
add('Visual-Settings-Menu.dc.html', 'Настройки: меню и виджеты', base(T, active='settings', overlay=settings_menu(T)))
add('Visual-Settings-Look.dc.html', 'Настройки: оформление', base(T, active='settings', overlay=settings_look(T)))

add('Visual-Accent-Palette.dc.html', 'Палитра акцентов', palette(), '#C8F560', 1280, 520)
add('Visual-Accent-Blue.dc.html', 'Акцент: синий', base(T, active='charge', overlay=dim_rest() + charge_sheet(T)), '#4F8CFF')
add('Visual-Accent-Violet.dc.html', 'Акцент: фиолетовый', base(T, active='bolt', overlay=dim_rest() + stations_sheet(T)), '#8B6CFF')
add('Visual-Accent-Ice.dc.html', 'Акцент: лёд', base(T, active='car', overlay=dim_rest() + car_summary(T)), '#7CD4FF')
add('Visual-Accent-Coral.dc.html', 'Акцент: коралл', base(T, active='car', overlay=dim_rest() + car_actions(T)), '#FF7A59')
add('Visual-Accent-Lavender.dc.html', 'Акцент: лаванда', base(T), '#B79CFF')
add('Visual-Accent-Pink.dc.html', 'Акцент: розовый', base(T, active='car', overlay=dim_rest() + car_trip(T)), '#FF6FB1')

for p, (t, b, acc, w, h) in boards.items():
    s = page(t, w, h, b, acc)
    assert '\u00a7' not in s
    open(os.path.join(OUT, 'project', p), 'w', encoding='utf-8').write(s)
json.dump({p: [t, w, h] for p, (t, b, a, w, h) in boards.items()}, open(os.path.join(OUT, 'visual-index.json'), 'w'), ensure_ascii=False)
print(len(boards), 'visual boards')
