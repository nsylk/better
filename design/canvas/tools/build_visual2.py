import json, os, sys

OUT = sys.argv[1]
os.makedirs(os.path.join(OUT, 'project'), exist_ok=True)
ACC = '\u00a7A\u00a7'
BAR_IMG = '/_blob/e8ecd32cd4942968aa7db5ebeb1938a4'
MUSIC_IMG = '/_blob/e964a3367dadd4c75d21f298cb7df8fd'
NAV_IMG = '/_blob/7028fea3522ae60de76c29d81362806d'
FONT = '<link href="https://fonts.googleapis.com/css2?family=Inter:wght@400;500;600;700&display=swap" rel="stylesheet">'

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
</style>
</helmet>
{body}
</x-dc>
<script type="text/x-dc" data-dc-script data-props='{{"accent":{{"editor":"color","default":"{accent}","options":["#C8F560","#7CD4FF","#FF7A59","#B79CFF"]}},"$preview":{{"width":{w},"height":{h}}}}}'>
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

P = {
 'wifi': '<path d="M3.2 9.6a12.4 12.4 0 0 1 17.6 0M6.4 13a7.9 7.9 0 0 1 11.2 0M9.6 16.3a3.4 3.4 0 0 1 4.8 0"/><circle cx="12" cy="19.4" r="1.3" fill="currentColor" stroke="none"/>',
 'bt': '<path d="M7 7.5l10 9-5 4.5V3l5 4.5-10 9"/>',
 'signal': '<path d="M5 19v-3M10 19v-7M15 19V8M20 19V4" stroke-width="2.6"/>',
 'nosignal': '<path d="M5 19v-3M10 19v-7M15 19V8M20 19V4" stroke-width="2.6" opacity="0.35"/><path d="M4 4l16 16" stroke-width="2.2"/>',
 'snow': '<path d="M7.5 15.5h9a3.6 3.6 0 0 0 .4-7.2 5.4 5.4 0 0 0-10.4 1.2A3.1 3.1 0 0 0 7.5 15.5z"/><path d="M8.5 19.5h.01M12 20.5h.01M15.5 19.5h.01" stroke-width="2.6"/>',
 'car': '<path d="M5.2 9.2A2.6 2.6 0 0 1 7.6 7.5h8.8a2.6 2.6 0 0 1 2.4 1.7l1.3 3.4c.6.4.9 1 .9 1.8v3.1a1 1 0 0 1-1 1h-1.4a1 1 0 0 1-1-1v-.7H6.4v.7a1 1 0 0 1-1 1H4a1 1 0 0 1-1-1v-3.1c0-.8.3-1.4.9-1.8z" fill="currentColor" stroke="none"/><path d="M6.6 12.2l1-2.6h8.8l1 2.6z" fill="#0B0B0C" stroke="none" opacity="0.55"/>',
 'bolt': '<path d="M13.2 2.5L5.5 13.6h5.2l-1 7.9 8.3-11.6h-5.4z" fill="currentColor" stroke="none"/>',
 'grid': '<rect x="4" y="4" width="7" height="7" rx="2.2" fill="currentColor" stroke="none"/><rect x="13" y="4" width="7" height="7" rx="2.2" fill="currentColor" stroke="none"/><rect x="4" y="13" width="7" height="7" rx="2.2" fill="currentColor" stroke="none"/><rect x="13" y="13" width="7" height="7" rx="2.2" fill="currentColor" stroke="none"/>',
 'sliders': '<path d="M4 7h9M17 7h3M4 12h3M11 12h9M4 17h11M19 17h1"/><circle cx="15" cy="7" r="2"/><circle cx="9" cy="12" r="2"/><circle cx="17" cy="17" r="2"/>',
 'left': '<path d="M14.5 6l-6 6 6 6"/>', 'right': '<path d="M9.5 6l6 6-6 6"/>',
 'home': '<path d="M4 11.5L12 4.5l8 7V20h-5.5v-5.5h-5V20H4z"/>',
 'back': '<path d="M9 6L4 11l5 5M4 11h10.5a4.5 4.5 0 0 1 0 9H12"/>',
 'defrostF': '<path d="M4 9.5c5-3.3 11-3.3 16 0l-1.6 6.5H5.6L4 9.5z"/><path d="M9 21v-7M12 21v-7M15 21v-7"/>',
 'defrostR': '<rect x="4" y="6" width="16" height="9" rx="2"/><path d="M9 20.5v-8M12 20.5v-8M15 20.5v-8"/>',
 'fan': '<circle cx="12" cy="12" r="1.6"/><path d="M12 10.4c-.8-3 .3-6 2.6-6 2.4 0 2.6 3.6-.6 5.6M13.6 12c3-.8 6 .3 6 2.6 0 2.4-3.6 2.6-5.6-.6M12 13.6c.8 3-.3 6-2.6 6-2.4 0-2.6-3.6.6-5.6M10.4 12c-3 .8-6-.3-6-2.6 0-2.4 3.6-2.6 5.6.6"/>',
 'ac': '<path d="M12 3v18M4.2 7.5l15.6 9M19.8 7.5l-15.6 9"/>',
 'recirc': '<path d="M5 17v-3l1.2-3.6A2 2 0 0 1 8.1 9h7.8a2 2 0 0 1 1.9 1.4L19 14v3z"/><path d="M9 5.5h6M12.5 3L15 5.5 12.5 8"/>',
 'play': '<path d="M8 5.2v13.6l11-6.8z" fill="currentColor" stroke="none"/>',
 'next': '<path d="M17.5 5.5v13"/><path d="M6 5.8v12.4l8.8-6.2z" fill="currentColor" stroke="none"/>',
 'prev': '<path d="M6.5 5.5v13"/><path d="M18 5.8v12.4l-8.8-6.2z" fill="currentColor" stroke="none"/>',
 'nav': '<path d="M12 3l7 17-7-4-7 4z"/>',
 'check': '<path d="M5 12.5l4.5 4.5L19 7.5"/>',
 'swap': '<path d="M4 8h14M14.5 4.5L18 8l-3.5 3.5M20 16H6M9.5 12.5L6 16l3.5 3.5"/>',
 'restart': '<path d="M19 12a7 7 0 1 1-2.2-5.1M19 4v4h-4"/>',
 'expand': '<path d="M9 4H4v5M15 4h5v5M9 20H4v-5M15 20h5v-5"/>',
 'external': '<path d="M13 5h6v6M19 5l-8 8M10 6H6a1 1 0 0 0-1 1v11a1 1 0 0 0 1 1h11a1 1 0 0 0 1-1v-4"/>',
 'close': '<path d="M6 6l12 12M18 6L6 18"/>',
 'refresh': '<path d="M19 12a7 7 0 1 1-2.2-5.1M19 4v4h-4"/>',
 'plus': '<path d="M12 5v14M5 12h14"/>',
 'note': '<path d="M9 18V6l10-2v12"/><circle cx="6.5" cy="18" r="2.5"/><circle cx="16.5" cy="16" r="2.5"/>',
 'pin': '<path d="M12 21s6-5.5 6-10.5a6 6 0 1 0-12 0C6 15.5 12 21 12 21z"/><circle cx="12" cy="10.5" r="2.2"/>',
 'wind': '<path d="M3 9h10.5a2.5 2.5 0 1 0-2.5-2.5M3 13h15a2.5 2.5 0 1 1-2.5 2.5M3 17h7"/>',
}

def ic(name, size=24, sw=1.9):
    return f'<svg aria-hidden="true" width="{size}" height="{size}" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="{sw}" stroke-linecap="round" stroke-linejoin="round">{P[name]}</svg>'

# ---------- theme ----------
DARK = dict(frame='#070708', ink='#F4F4F5', mute='#A9A9B2', glass='rgba(255,255,255,0.07)', glassb='rgba(255,255,255,0.10)', off='rgba(255,255,255,0.09)', sheet='rgba(16,16,20,0.62)', line='rgba(255,255,255,0.10)', onacc='#0B0B0C', amb=0.34)
LIGHT = dict(frame='#E9E8E3', ink='#141416', mute='#5A5A62', glass='rgba(255,255,255,0.66)', glassb='rgba(255,255,255,0.9)', off='rgba(20,20,22,0.07)', sheet='rgba(244,243,239,0.70)', line='rgba(20,20,22,0.10)', onacc='#0B0B0C', amb=0.42)

NUM = 'font-variant-numeric: tabular-nums; letter-spacing: -0.01em;'

def cap(T, inner, pad='8px 0', gap=6, extra=''):
    return f'<div style="width: 72px; box-sizing: border-box; padding: {pad}; border-radius: 36px; background: {T["glass"]}; border: 1px solid {T["glassb"]}; backdrop-filter: blur(28px) saturate(1.3); -webkit-backdrop-filter: blur(28px) saturate(1.3); display: flex; flex-direction: column; align-items: center; gap: {gap}px; {extra}">{inner}</div>'

def mbtn(T, icon, label, on=False, badge=None, ring=False, dim=False):
    if on:
        st = f'background: {ACC}; color: {T["onacc"]}; box-shadow: 0 0 22px {ACC}99, 0 0 2px {ACC};'
    else:
        st = f'background: {T["off"]}; color: {T["ink"]};' + (' opacity: 0.55;' if dim else '')
    b = ''
    if badge:
        b = f'<span aria-hidden="true" style="position: absolute; top: 4px; right: 4px; width: 11px; height: 11px; border-radius: 50%; background: {badge}; box-shadow: 0 0 10px {badge}; border: 2px solid #17171A"></span>'
    r = f'<span aria-hidden="true" style="position: absolute; inset: -4px; border-radius: 50%; border: 2px solid {ACC}; box-shadow: 0 0 16px {ACC}88"></span>' if ring else ''
    return f'<button type="button" aria-label="{label}" style="position: relative; width: 52px; height: 52px; border-radius: 50%; display: flex; align-items: center; justify-content: center; {st}">{ic(icon)}{b}{r}</button>'

def ring(T, pct, center, size=46, color=None):
    c = color or ACC
    r = 19; circ = 2 * 3.14159 * r; dash = circ * pct / 100
    glow = f'filter: drop-shadow(0 0 5px {c});'
    return f'''<div style="position: relative; width: {size}px; height: {size}px; display: flex; align-items: center; justify-content: center">
<svg aria-hidden="true" width="{size}" height="{size}" viewBox="0 0 46 46" style="position: absolute; inset: 0; transform: rotate(-90deg); {glow}"><circle cx="23" cy="23" r="{r}" fill="none" stroke="{T['off']}" stroke-width="4"/><circle cx="23" cy="23" r="{r}" fill="none" stroke="{c}" stroke-width="4" stroke-linecap="round" stroke-dasharray="{dash:.1f} {circ:.1f}"/></svg>
{center}</div>'''

def menu(T, variant='base', active=None):
    ink, mute = T['ink'], T['mute']
    time = f'<div style="text-align: center"><div style="font-size: 19px; line-height: 22px; font-weight: 600; {NUM}">09:41</div><div style="font-size: 12px; line-height: 16px; color: {mute}">вт 29</div></div>'
    weather = f'<div style="display: flex; flex-direction: column; align-items: center; gap: 2px">{ic("snow", 20)}<div style="font-size: 15px; line-height: 18px; font-weight: 600; {NUM}">−4°</div></div>'
    if variant == 'charging':
        batt = ring(T, 62, f'<span style="color: {ACC}">{ic("bolt", 18)}</span>') + f'<div style="font-size: 13px; line-height: 16px; font-weight: 600; {NUM}">62%</div><div style="font-size: 12px; line-height: 15px; color: {mute}; text-align: center; {NUM}">47 кВт<br>24 мин</div>'
        status = cap(T, time + batt, '12px 0 12px', 8)
    else:
        batt = ring(T, 62, f'<span style="font-size: 15px; font-weight: 600; {NUM}">62</span>') + f'<div style="font-size: 12px; line-height: 16px; color: {mute}; {NUM}">248 км</div>'
        status = cap(T, time + weather + batt, '12px 0 12px', 8)
    net_on = variant not in ('offline',)
    if variant == 'offline':
        sig = f'<div style="display: flex; flex-direction: column; align-items: center; gap: 1px; color: {mute}; height: 34px; justify-content: center">{ic("nosignal", 18)}<span style="font-size: 12px; line-height: 14px; font-weight: 500">нет сети</span></div>'
    else:
        sig = f'<div style="display: flex; align-items: center; gap: 4px; color: {mute}; height: 26px">{ic("signal", 16)}<span style="font-size: 12px; font-weight: 600">LTE</span></div>'
    toggles = cap(T, mbtn(T, 'wifi', 'Wi-Fi', net_on, dim=not net_on) + mbtn(T, 'bt', 'Bluetooth', net_on, dim=not net_on) + sig, '8px 0', 6)
    car_badge = '#FFB020' if variant == 'warning' else None
    panels = cap(T, mbtn(T, 'car', 'Машина', False, car_badge, active == 'car') + mbtn(T, 'bolt', 'Зарядные станции', False, '#3CCB7F' if variant != 'offline' else None, active == 'bolt'), '8px 0', 6)
    system = cap(T, mbtn(T, 'grid', 'Все приложения') + mbtn(T, 'sliders', 'Настройки'), '8px 0', 6)
    return f'<div style="width: 72px; flex: none; display: flex; flex-direction: column; gap: 8px; color: {ink}; position: relative; z-index: 3">{status}{toggles}{panels}<div style="flex: 1"></div>{system}</div>'

def ambient(T):
    a = T['amb']
    return f'<div aria-hidden="true" style="position: absolute; left: -60px; top: 20px; width: 220px; height: 260px; border-radius: 50%; background: {ACC}; opacity: {a}; filter: blur(70px)"></div><div aria-hidden="true" style="position: absolute; left: -40px; bottom: 60px; width: 180px; height: 200px; border-radius: 50%; background: {ACC}; opacity: {a * 0.55:.2f}; filter: blur(80px)"></div>'

def slot(img, w, alt, glow=True, extra='', flex=None):
    size = f'width: {w}px; flex: none;' if flex is None else f'flex: {flex}; min-width: 0;'
    g = f'<img aria-hidden="true" alt="" src="{img}" style="position: absolute; inset: 6px; width: calc(100% - 12px); height: calc(100% - 12px); object-fit: cover; border-radius: 28px; filter: blur(34px) saturate(1.5); opacity: 0.55">' if glow else ''
    return f'<div style="{size} position: relative">{g}<img src="{img}" alt="{alt}" style="position: relative; width: 100%; height: 100%; object-fit: cover; object-position: bottom; border-radius: 28px">{extra}</div>'

def stockbar():
    return f'<img src="{BAR_IMG}" alt="Штатная нижняя панель DiLink 5.0: домой, назад, сиденье, температура, приложения, рециркуляция, вентилятор, обогрев" style="width: 1280px; height: 64px; flex: none">'

def frame(T, inner, bar=None, overlay=''):
    bar = stockbar() if bar is None else bar
    return f'''<div style="width: 1280px; height: 720px; box-sizing: border-box; display: flex; flex-direction: column; background: {T['frame']}; position: relative; overflow: hidden">
{ambient(T)}
<div style="flex: 1; min-height: 0; display: flex; gap: 12px; padding: 16px 16px 8px; position: relative">
{inner}
{overlay}
</div>
{bar}
</div>'''

MUSIC_ALT = 'Окно плеера в малом слоте: реальный скриншот приложения на DiLink 5.0'
NAV_ALT = 'Окно навигатора в большом слоте: реальный скриншот приложения на DiLink 5.0'

def base(T, variant='base', active=None, overlay='', music_extra='', nav_extra=''):
    return frame(T, menu(T, variant, active) + slot(MUSIC_IMG, 384, MUSIC_ALT, True, music_extra) + slot(NAV_IMG, 0, NAV_ALT, True, nav_extra, flex=1), None, overlay)

# ---------- sheets ----------
def glassbtn(T, icon, label, size=44):
    return f'<button type="button" aria-label="{label}" style="width: {size}px; height: {size}px; border-radius: 50%; background: {T["off"]}; color: {T["ink"]}; display: flex; align-items: center; justify-content: center">{ic(icon, 20)}</button>'

def carsvg(T, w=132, h=264, open_door=False):
    s = 'rgba(255,255,255,0.78)'; f = 'rgba(255,255,255,0.06)'
    return f'''<svg aria-hidden="true" width="{w}" height="{h}" viewBox="0 0 132 264" fill="none" stroke="{s}" stroke-width="2" stroke-linejoin="round" stroke-linecap="round">
<path d="M34 14c8-6 56-6 64 0 10 8 14 24 14 44v136c0 22-4 38-12 48-10 8-58 8-68 0-8-10-12-26-12-48V58c0-20 4-36 14-44z" fill="{f}"/>
<path d="M30 92c10-8 62-8 72 0l-5 34H35zM36 176h60l4 30c-12 7-56 7-68 0z" fill="rgba(255,255,255,0.10)"/>
<path d="M35 126v50M97 126v50" stroke-width="1.5" opacity="0.6"/>
<path d="M20 78l-9 5M112 78l9 5" stroke-width="3"/>
<path d="M16 44v30M116 44v30M16 188v30M116 188v30" stroke-width="7" stroke="rgba(255,255,255,0.9)"/>
<path d="M44 20c12-3 32-3 44 0" opacity="0.6"/>
</svg>'''

def sheet_shell(T, title, right, body, w=384):
    return f'''<div style="position: absolute; left: 100px; top: 16px; bottom: 8px; width: {w}px; box-sizing: border-box; border-radius: 28px; padding: 22px 22px 22px; background: {T['sheet']}; border: 1px solid {T['glassb']}; backdrop-filter: blur(38px) saturate(1.5); -webkit-backdrop-filter: blur(38px) saturate(1.5); box-shadow: 0 24px 60px rgba(0,0,0,0.5); color: {T['ink']}; display: flex; flex-direction: column; z-index: 2">
<div style="display: flex; align-items: center; justify-content: space-between; height: 44px; flex: none"><span style="font-size: 13px; line-height: 16px; font-weight: 600; letter-spacing: 0.06em; text-transform: uppercase; color: {T['mute']}">{title}</span>{right}</div>
{body}
</div>'''

def tyre(T, v, align='left', warn=False):
    col = '#FFB020' if warn else T['ink']
    return f'<div style="text-align: {align}"><span style="font-size: 20px; line-height: 24px; font-weight: 600; color: {col}; {NUM}">{v}</span><span style="font-size: 12px; color: {T["mute"]}"> бар</span></div>'

def car_sheet(T):
    chipst = f'height: 36px; padding: 0 12px 0 10px; border-radius: 18px; background: {T["off"]}; display: flex; align-items: center; gap: 6px; font-size: 13px; line-height: 16px; font-weight: 500; white-space: nowrap'
    tile = lambda k, v: f'<div style="flex: 1; height: 62px; border-radius: 18px; background: {T["off"]}; padding: 10px 14px; box-sizing: border-box"><div style="font-size: 12px; line-height: 16px; color: {T["mute"]}">{k}</div><div style="font-size: 20px; line-height: 24px; font-weight: 600; {NUM}">{v}</div></div>'
    body = f'''<div style="display: flex; align-items: flex-end; justify-content: space-between; margin-top: 10px"><div style="display: flex; align-items: baseline; gap: 4px"><span style="font-size: 72px; line-height: 70px; font-weight: 600; letter-spacing: -0.03em; {NUM}">62</span><span style="font-size: 28px; line-height: 32px; font-weight: 500; color: {T['mute']}">%</span></div><div style="text-align: right; padding-bottom: 6px"><div style="font-size: 24px; line-height: 28px; font-weight: 600; {NUM}">248 км</div><div style="font-size: 13px; line-height: 16px; color: {T['mute']}">запас хода</div></div></div>
<div aria-hidden="true" style="height: 6px; border-radius: 3px; background: {T['off']}; margin-top: 14px"><div style="width: 62%; height: 100%; border-radius: 3px; background: {ACC}; box-shadow: 0 0 14px {ACC}AA"></div></div>
<div style="display: grid; grid-template-columns: 1fr 132px 1fr; align-items: center; gap: 12px; margin-top: 18px; height: 264px"><div style="display: flex; flex-direction: column; justify-content: space-between; height: 190px">{tyre(T, '2,4', 'right')}{tyre(T, '2,3', 'right')}</div>{carsvg(T)}<div style="display: flex; flex-direction: column; justify-content: space-between; height: 190px">{tyre(T, '2,4')}{tyre(T, '2,3')}</div></div>
<div style="display: flex; gap: 8px; margin-top: 16px"><div style="{chipst}">{ic('check', 16, 2.4)}Двери закрыты</div><div style="{chipst}">{ic('check', 16, 2.4)}Багажник закрыт</div></div>
<div style="display: flex; gap: 8px; margin-top: 12px">{tile('За бортом', '−4°')}{tile('В салоне', '21°')}</div>'''
    return sheet_shell(T, 'Машина', glassbtn(T, 'close', 'Закрыть'), body)

def station_card(T, name, op, conns):
    rows = ''
    for label, status, col in conns:
        rows += f'<div style="display: flex; align-items: center; justify-content: space-between; height: 26px; font-size: 14px; line-height: 18px"><span style="color: {T["mute"]}; {NUM}">{label}</span><span style="display: flex; align-items: center; gap: 7px; font-weight: 600"><span aria-hidden="true" style="width: 8px; height: 8px; border-radius: 50%; background: {col}; box-shadow: 0 0 8px {col}"></span>{status}</span></div>'
    return f'''<div style="border-radius: 20px; background: {T['off']}; padding: 14px 14px 12px 16px">
<div style="display: flex; align-items: center; justify-content: space-between; gap: 8px"><div style="min-width: 0"><div style="font-size: 18px; line-height: 22px; font-weight: 600">{name}</div><div style="font-size: 13px; line-height: 16px; color: {T['mute']}">{op}</div></div><button type="button" aria-label="Маршрут до станции {name}" style="width: 44px; height: 44px; border-radius: 50%; background: {ACC}; color: {T['onacc']}; display: flex; align-items: center; justify-content: center; flex: none; box-shadow: 0 0 16px {ACC}77">{ic('nav', 20)}</button></div>
<div style="margin-top: 6px">{rows}</div>
</div>'''

G, B, O = '#3CCB7F', '#FFB020', '#8D8D96'

def stations_sheet(T):
    body = f'''<div style="font-size: 13px; line-height: 16px; color: {T['mute']}; margin-top: 2px">Обновлено минуту назад</div>
<div style="display: flex; flex-direction: column; gap: 10px; margin-top: 14px">
{station_card(T, 'Станция 1', 'Оператор А', [('GB/T DC · 120 кВт', 'свободен', G), ('GB/T AC · 22 кВт', 'свободен', G)])}
{station_card(T, 'Станция 2', 'Оператор Б', [('GB/T DC · 60 кВт', 'занят', B), ('CCS · 150 кВт', 'свободен', G)])}
{station_card(T, 'Станция 3', 'Оператор А', [('GB/T DC · 120 кВт', 'не в сети', O)])}
</div>
<div style="flex: 1"></div>
<button type="button" style="height: 48px; border-radius: 24px; background: {T['off']}; font-size: 15px; font-weight: 600; display: flex; align-items: center; justify-content: center; gap: 8px">{ic('plus', 18, 2.2)}Добавить станцию</button>'''
    return sheet_shell(T, 'Зарядные станции', glassbtn(T, 'refresh', 'Обновить'), body)

def dim_rest(left=496):
    return f'<div aria-hidden="true" style="position: absolute; left: {left}px; top: 16px; right: 16px; bottom: 8px; border-radius: 28px; background: rgba(4,4,6,0.42); z-index: 1"></div>'

def overview_modal(T):
    col = f'border-radius: 24px; background: {T["off"]}; padding: 18px 18px 16px; box-sizing: border-box; display: flex; flex-direction: column'
    lab = f'font-size: 13px; line-height: 16px; font-weight: 600; letter-spacing: 0.06em; text-transform: uppercase; color: {T["mute"]}'
    def srow(name, sub, status, c):
        return f'<div style="display: flex; align-items: center; justify-content: space-between; height: 56px; border-top: 1px solid {T["line"]}"><div><div style="font-size: 16px; line-height: 20px; font-weight: 600">{name}</div><div style="font-size: 13px; line-height: 16px; color: {T["mute"]}; {NUM}">{sub}</div></div><span style="display: flex; align-items: center; gap: 7px; font-size: 14px; font-weight: 600"><span aria-hidden="true" style="width: 8px; height: 8px; border-radius: 50%; background: {c}; box-shadow: 0 0 8px {c}"></span>{status}</span></div>'
    def hour(t, v):
        return f'<div style="flex: 1; text-align: center"><div style="font-size: 13px; line-height: 16px; color: {T["mute"]}; {NUM}">{t}</div><div style="font-size: 17px; line-height: 24px; font-weight: 600; {NUM}">{v}</div></div>'
    carcol = f'''<div style="{col}; width: 300px; flex: none"><div style="{lab}">Машина</div>
<div style="display: flex; align-items: baseline; gap: 10px; margin-top: 8px"><span style="font-size: 52px; line-height: 54px; font-weight: 600; letter-spacing: -0.03em; {NUM}">62%</span><span style="font-size: 20px; font-weight: 600; {NUM}">248 км</span></div>
<div aria-hidden="true" style="height: 6px; border-radius: 3px; background: {T['off']}; margin-top: 10px"><div style="width: 62%; height: 100%; border-radius: 3px; background: {ACC}; box-shadow: 0 0 14px {ACC}AA"></div></div>
<div style="display: grid; grid-template-columns: 1fr 96px 1fr; align-items: center; gap: 10px; margin-top: 14px; flex: 1"><div style="display: flex; flex-direction: column; justify-content: space-between; height: 138px">{tyre(T, '2,4', 'right')}{tyre(T, '2,3', 'right')}</div>{carsvg(T, 96, 192)}<div style="display: flex; flex-direction: column; justify-content: space-between; height: 138px">{tyre(T, '2,4')}{tyre(T, '2,3')}</div></div>
<div style="display: flex; align-items: center; gap: 8px; font-size: 14px; line-height: 18px">{ic('check', 16, 2.4)}Двери и багажник закрыты</div></div>'''
    stcol = f'''<div style="{col}; flex: 1; min-width: 0"><div style="display: flex; justify-content: space-between"><span style="{lab}">Зарядные станции</span><span style="font-size: 13px; color: {T['mute']}">1 мин назад</span></div>
<div style="margin-top: 10px">{srow('Станция 1', 'GB/T DC · 120 кВт', 'свободен', G)}{srow('Станция 2', 'GB/T DC · 60 кВт', 'занят', B)}{srow('Станция 3', 'CCS · 150 кВт', 'не в сети', O)}{srow('Станция 4', 'GB/T AC · 22 кВт', 'свободен', G)}</div>
<div style="flex: 1"></div><button type="button" style="height: 44px; border-radius: 22px; background: {ACC}; color: {T['onacc']}; font-size: 15px; font-weight: 600; box-shadow: 0 0 18px {ACC}66">Маршрут до ближайшей свободной</button></div>'''
    wcol = f'''<div style="{col}; width: 236px; flex: none"><div style="{lab}">Погода</div>
<div style="display: flex; align-items: center; gap: 12px; margin-top: 8px">{ic('snow', 40, 1.6)}<span style="font-size: 52px; line-height: 54px; font-weight: 600; letter-spacing: -0.03em; {NUM}">−4°</span></div>
<div style="font-size: 15px; line-height: 20px; margin-top: 8px">Снег</div><div style="display: flex; align-items: center; gap: 6px; font-size: 14px; line-height: 20px; color: {T['mute']}; {NUM}">{ic('wind', 16)}5 м/с, ощущается −9°</div>
<div style="flex: 1"></div><div style="display: flex; padding-top: 12px; border-top: 1px solid {T['line']}">{hour('12:00', '−3°')}{hour('15:00', '−2°')}{hour('18:00', '−5°')}</div></div>'''
    return f'''<div style="position: absolute; left: 100px; top: 16px; right: 16px; bottom: 8px; border-radius: 28px; background: rgba(6,6,8,0.38); backdrop-filter: blur(26px) saturate(1.2); -webkit-backdrop-filter: blur(26px) saturate(1.2); z-index: 1"></div>
<div style="position: absolute; left: 148px; right: 64px; top: 72px; bottom: 64px; border-radius: 32px; padding: 20px; box-sizing: border-box; background: {T['sheet']}; border: 1px solid {T['glassb']}; box-shadow: 0 30px 80px rgba(0,0,0,0.55); color: {T['ink']}; display: flex; flex-direction: column; gap: 14px; z-index: 2">
<div style="display: flex; align-items: center; justify-content: space-between; height: 44px; flex: none; padding-left: 6px"><span style="font-size: 24px; line-height: 28px; font-weight: 600">Обзор</span>{glassbtn(T, 'close', 'Закрыть')}</div>
<div style="flex: 1; min-height: 0; display: flex; gap: 12px">{carcol}{stcol}{wcol}</div>
</div>'''

# ---------- floating controls ----------
def slot_controls(T):
    b = lambda i, l: f'<button type="button" aria-label="{l}" style="width: 48px; height: 48px; border-radius: 50%; display: flex; align-items: center; justify-content: center; color: #F4F4F5">{ic(i, 21)}</button>'
    return f'<div style="position: absolute; left: 50%; top: 14px; transform: translateX(-50%); display: flex; align-items: center; gap: 2px; padding: 4px 8px; border-radius: 28px; background: rgba(20,20,24,0.55); border: 1px solid rgba(255,255,255,0.14); backdrop-filter: blur(24px) saturate(1.4); -webkit-backdrop-filter: blur(24px) saturate(1.4); box-shadow: 0 8px 28px rgba(0,0,0,0.45)">{b("back", "Назад в приложении")}{b("restart", "Перезапустить")}{b("grid", "Сменить приложение")}{b("expand", "На весь экран")}{b("external", "Открыть в системе")}</div>'

def ratio_pill(left, top):
    seg = lambda t, on=False: f'<button type="button" style="height: 40px; padding: 0 14px; border-radius: 20px; font-size: 14px; font-weight: 600; {NUM} ' + (f'background: {ACC}; color: #0B0B0C; box-shadow: 0 0 16px {ACC}88' if on else 'color: #F4F4F5') + f'">{t}</button>'
    return f'<div style="position: absolute; left: {left}px; top: {top}px; display: flex; align-items: center; gap: 4px; padding: 4px; border-radius: 24px; background: rgba(20,20,24,0.55); border: 1px solid rgba(255,255,255,0.14); backdrop-filter: blur(24px) saturate(1.4); -webkit-backdrop-filter: blur(24px) saturate(1.4); box-shadow: 0 8px 28px rgba(0,0,0,0.45); z-index: 4">{seg("1:2", True)}{seg("1:1")}{seg("2:1")}<button type="button" aria-label="Поменять слоты местами" style="width: 40px; height: 40px; border-radius: 50%; display: flex; align-items: center; justify-content: center; color: #F4F4F5">{ic("swap", 19)}</button></div>'

def grip(left):
    return f'<div aria-hidden="true" style="position: absolute; left: {left}px; top: 50%; width: 6px; height: 88px; margin-top: -48px; border-radius: 3px; background: {ACC}; box-shadow: 0 0 18px {ACC}; z-index: 4"></div>'

def mini_player(T):
    b = lambda i, l, big=False: f'<button type="button" aria-label="{l}" style="width: {52 if big else 44}px; height: {52 if big else 44}px; border-radius: 50%; display: flex; align-items: center; justify-content: center; ' + (f'background: {ACC}; color: #0B0B0C; box-shadow: 0 0 18px {ACC}88' if big else 'color: #F4F4F5') + f'">{ic(i, 22)}</button>'
    return f'''<div style="position: absolute; left: 16px; bottom: 16px; width: 452px; height: 76px; box-sizing: border-box; padding: 0 12px 0 12px; border-radius: 38px; background: rgba(20,20,24,0.55); border: 1px solid rgba(255,255,255,0.14); backdrop-filter: blur(28px) saturate(1.4); -webkit-backdrop-filter: blur(28px) saturate(1.4); box-shadow: 0 12px 36px rgba(0,0,0,0.5); display: flex; align-items: center; gap: 12px; color: #F4F4F5">
<div aria-hidden="true" style="width: 52px; height: 52px; border-radius: 50%; background: rgba(255,255,255,0.12); display: flex; align-items: center; justify-content: center; flex: none">{ic('note', 22)}</div>
<div style="flex: 1; min-width: 0"><div style="font-size: 16px; line-height: 20px; font-weight: 600; white-space: nowrap; overflow: hidden; text-overflow: ellipsis">Stairway to Heaven</div><div style="font-size: 13px; line-height: 16px; color: #A9A9B2">Led Zepagain</div></div>
{b('play', 'Играть', True)}{b('next', 'Следующий трек')}{b('expand', 'Вернуть плеер в слот')}
</div>'''

def own_navbar(T):
    tog = lambda i, l, on=False: f'<button type="button" aria-label="{l}" style="width: 52px; height: 52px; border-radius: 50%; display: flex; align-items: center; justify-content: center; ' + (f'background: {ACC}; color: #0B0B0C; box-shadow: 0 0 20px {ACC}88' if on else f'background: {T["off"]}; color: {T["ink"]}') + f'">{ic(i, 23)}</button>'
    def app(i, l, on=False):
        m = f'<span aria-hidden="true" style="position: absolute; left: 16px; right: 16px; bottom: 5px; height: 3px; border-radius: 2px; background: {ACC}; box-shadow: 0 0 10px {ACC}"></span>' if on else ''
        return f'<button type="button" aria-label="{l}" style="position: relative; width: 56px; height: 56px; border-radius: 20px; background: {T["off"]}; color: {T["ink"]}; display: flex; align-items: center; justify-content: center">{ic(i, 24)}{m}</button>'
    plain = lambda i, l: f'<button type="button" aria-label="{l}" style="width: 52px; height: 52px; border-radius: 50%; display: flex; align-items: center; justify-content: center; color: {T["ink"]}">{ic(i, 24)}</button>'
    temp = f'<div style="height: 56px; border-radius: 28px; background: {T["off"]}; display: flex; align-items: center; padding: 0 4px; color: {T["ink"]}">{plain("left", "Температура ниже")}<span style="font-size: 26px; line-height: 30px; font-weight: 600; width: 56px; text-align: center; {NUM}">22°</span>{plain("right", "Температура выше")}</div>'
    return f'''<div style="height: 76px; flex: none; display: flex; align-items: center; justify-content: space-between; padding: 0 16px 6px; position: relative">
<div style="display: flex; align-items: center; gap: 8px">{temp}{tog('ac', 'A/C включён', True)}{tog('recirc', 'Рециркуляция')}{tog('defrostF', 'Обдув лобового')}{tog('defrostR', 'Обогрев заднего стекла')}</div>
<div style="display: flex; align-items: center; gap: 8px">{app('note', 'Плеер', True)}{app('pin', 'Карты', True)}{app('grid', 'Все приложения')}</div>
<div style="display: flex; align-items: center; gap: 4px">{tog('fan', 'Вентилятор')}{plain('home', 'Домой')}{plain('back', 'Назад')}</div>
</div>'''

T = DARK
boards = {}

boards['Visual-Day.dc.html'] = ('Основной экран', base(T), '#C8F560')
boards['Visual-Light.dc.html'] = ('Светлая оболочка', base(LIGHT), '#C8F560')
boards['Visual-Slot-Controls.dc.html'] = ('Контролы слота и пропорции', base(T, overlay=grip(499) + ratio_pill(379, 470), music_extra=slot_controls(T)), '#C8F560')

mapslot = f'<div style="flex: 1; min-width: 0; position: relative"><div data-picture-slot style="position: absolute; inset: 0; border-radius: 28px; background: #232B3E; color: #C9CFDD; display: flex; align-items: center; justify-content: center; font-size: 15px; font-weight: 500">Скриншот карт на весь экран · 1728 × 948 px</div>{mini_player(T)}</div>'
boards['Visual-Map-Full.dc.html'] = ('Карта на весь экран, плеер свёрнут', frame(T, menu(T) + mapslot), '#C8F560')

boards['Visual-Menu-Open.dc.html'] = ('Машина · боковая страница', base(T, active='car', overlay=dim_rest() + car_sheet(T)), '#C8F560')
boards['Visual-Stations.dc.html'] = ('Зарядные станции · боковая страница', base(T, active='bolt', overlay=dim_rest() + stations_sheet(T)), '#C8F560')
boards['Visual-Overview-Modal.dc.html'] = ('Обзор · окно с размытием фона', base(T, active='car', overlay=overview_modal(T)), '#C8F560')

# menu variants sheet
def mv(variant, title, text, active=None):
    return f'<div style="display: flex; gap: 16px; height: 100%"><div style="display: flex">{menu(T, variant, active)}</div><div style="width: 140px; padding-top: 14px"><div style="font-size: 17px; line-height: 22px; font-weight: 600; color: #F4F4F5">{title}</div><div style="font-size: 14px; line-height: 20px; color: #A9A9B2; margin-top: 6px">{text}</div></div></div>'
mvs = f'''<div style="width: 1280px; height: 720px; box-sizing: border-box; background: {T['frame']}; position: relative; overflow: hidden; padding: 16px 24px 16px 16px; display: flex; gap: 28px">
{ambient(T)}
{mv('base', 'База', 'Время, погода, заряд кольцом, тогглы сетей, машина, станции, приложения.')}
{mv('charging', 'Зарядка', 'Вместо погоды мощность и время до цели. Кольцо показывает заряд.')}
{mv('warning', 'Внимание', 'Жёлтая точка на машине: низкое давление или открыта дверь.')}
{mv('offline', 'Без сети', 'Тогглы погашены, вместо LTE подпись словами. Точки станций нет.')}
{mv('base', 'Раздел открыт', 'Кольцо вокруг иконки показывает открытую боковую страницу.', 'car')}
</div>'''
boards['Visual-Menu-Variants.dc.html'] = ('Меню: варианты наполнения', mvs, '#C8F560')

boards['Visual-Own-Navbar.dc.html'] = ('Вариант со своим навбаром', frame(T, menu(T) + slot(MUSIC_IMG, 384, MUSIC_ALT) + slot(NAV_IMG, 0, NAV_ALT, flex=1), own_navbar(T)), '#C8F560')
boards['Visual-Accent-Ice.dc.html'] = ('Акцент: лёд', base(T, active='car', overlay=dim_rest() + car_sheet(T)), '#7CD4FF')
boards['Visual-Accent-Coral.dc.html'] = ('Акцент: коралл', base(T, active='bolt', overlay=dim_rest() + stations_sheet(T)), '#FF7A59')
boards['Visual-Accent-Lavender.dc.html'] = ('Акцент: лаванда', base(T), '#B79CFF')

for p, (t, b, acc) in boards.items():
    s = page(t, 1280, 720, b, acc)
    assert '\u00a7' not in s
    open(os.path.join(OUT, 'project', p), 'w', encoding='utf-8').write(s)
    print(p, len(s))
json.dump({p: t for p, (t, b, a) in boards.items()}, open(os.path.join(OUT, 'visual-index.json'), 'w'), ensure_ascii=False)
