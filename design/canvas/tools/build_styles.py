import json, os, sys, re, tempfile
OUT = sys.argv[1]
os.makedirs(os.path.join(OUT, 'project'), exist_ok=True)
HERE = os.path.dirname(os.path.abspath(__file__))
_argv = sys.argv[:]
sys.argv = [_argv[0], tempfile.mkdtemp()]
sys.path.insert(0, HERE)
import build_v3 as v3
sys.argv = _argv
v2 = v3.v2
P = v2.P
BAR_DARK = v2.BAR_IMG
BAR_LIGHT = '/_blob/2868e3f13b96cae258e0cd08ebcdb5f9'
A = r'\{\{accent\}\}'

# ---------- icon sets (own drawings) ----------
CAR_BODY = 'M5.2 9.2A2.6 2.6 0 0 1 7.6 7.5h8.8a2.6 2.6 0 0 1 2.4 1.7l1.3 3.4c.6.4.9 1 .9 1.8v3.1a1 1 0 0 1-1 1h-1.4a1 1 0 0 1-1-1v-.7H6.4v.7a1 1 0 0 1-1 1H4a1 1 0 0 1-1-1v-3.1c0-.8.3-1.4.9-1.8z'
CLOUD = 'M7.5 15.5h9a3.6 3.6 0 0 0 .4-7.2 5.4 5.4 0 0 0-10.4 1.2A3.1 3.1 0 0 0 7.5 15.5z'
def grid(rx, fill):
    f = 'fill="currentColor" stroke="none"' if fill else ''
    if fill:
        return ''.join(f'<rect x="{x}" y="{y}" width="7" height="7" rx="{rx}" {f}/>' for x, y in ((4, 4), (13, 4), (4, 13), (13, 13)))
    return ''.join(f'<rect x="{x}" y="{y}" width="6.4" height="6.4" rx="{rx}"/>' for x, y in ((4.3, 4.3), (13.3, 4.3), (4.3, 13.3), (13.3, 13.3)))

OUTLINE = {
 'car': f'<path d="{CAR_BODY}"/><path d="M4.6 12.4h14.8M6.8 15.2h1.4M15.8 15.2h1.4"/>',
 'bolt': '<path d="M13.2 2.8L5.6 13.6h5.1l-.9 7.4 8.1-11.3h-5.3z"/>',
 'grid': grid(1.6, False),
}
def filled(grid_rx, soft):
    edge = ' stroke="currentColor" stroke-width="1.4"' if soft else ' stroke="none"'
    return {
     'wifi': '<path d="M3.5 9.9a12 12 0 0 1 17 0M6.7 13.2a7.5 7.5 0 0 1 10.6 0" stroke-width="2.7" stroke-linecap="' + ('round' if soft else 'butt') + '"/><path d="M12 19.8l-3.1-3.5a4.4 4.4 0 0 1 6.2 0z" fill="currentColor" stroke="currentColor" stroke-width="1" stroke-linejoin="round"/>',
     'snow': f'<path d="{CLOUD}" fill="currentColor"{edge}/><path d="M8.5 19.5h.01M12 20.5h.01M15.5 19.5h.01" stroke-width="2.6"/>',
     'car': f'<path fill-rule="evenodd" fill="currentColor" stroke="none" d="{CAR_BODY}M6.9 12l.9-2.3h8.4l.9 2.3z"/>',
     'bolt': f'<path d="M13.2 2.8L5.6 13.6h5.1l-.9 7.4 8.1-11.3h-5.3z" fill="currentColor"{edge}/>',
     'grid': grid(grid_rx, True),
     'lock': '<rect x="5" y="10.5" width="14" height="10" rx="2.6" fill="currentColor" stroke="none"/><path d="M8.5 10.5V8a3.5 3.5 0 0 1 7 0v2.5"/>',
     'nav': f'<path d="M12 3.5l6.6 16-6.6-3.8-6.6 3.8z" fill="currentColor"{edge}/>',
     'sliders': '<path d="M4 7h9M17 7h3M4 12h3M11 12h9M4 17h11M19 17h1"/><circle cx="15" cy="7" r="2.2" fill="currentColor" stroke="none"/><circle cx="9" cy="12" r="2.2" fill="currentColor" stroke="none"/><circle cx="17" cy="17" r="2.2" fill="currentColor" stroke="none"/>',
    }

def font(fam):
    return f'<link href="https://fonts.googleapis.com/css2?family={fam}:wght@400;500;600;700&display=swap" rel="stylesheet">'

DARK_FRAME, LIGHT_FRAME = '#050505', '#EEF0F3'

STYLES = [
 dict(key='Li', name='Li Auto', font='Manrope', icons=OUTLINE, sw='1.7', caps='round', weight=500, upper=False,
      r=dict(cap=20, btn=14, gbtn=12, sheet=20, slot=20, tile=14, pill=12), menu_on='fill', menu_off='tile',
      dark=dict(frame=DARK_FRAME, ink='#EDEFF3', mute='#8E939D', glass='#1B1C20', glassb='rgba(255,255,255,0.05)', off='rgba(255,255,255,0.08)', sheet='#1B1C20', line='rgba(255,255,255,0.09)', onacc='#FFFFFF', amb=0, acc='#3B7BFF'),
      light=dict(frame=LIGHT_FRAME, ink='#1D2129', mute='#6B7280', glass='#FFFFFF', glassb='rgba(20,30,60,0.04)', off='rgba(29,33,41,0.06)', sheet='#F9FAFC', line='rgba(29,33,41,0.09)', onacc='#FFFFFF', amb=0, acc='#2468F2'),
      opts=['#3B7BFF', '#2468F2', '#19B38A', '#F2A33A']),
 dict(key='Hyper', name='HyperOS', font='Inter', icons=filled(3.2, True), sw='2.2', caps='round', weight=600, upper=False,
      r=dict(cap=30, btn=20, gbtn=16, sheet=32, slot=32, tile=22, pill=None), menu_on='fill', menu_off='tile',
      dark=dict(frame=DARK_FRAME, ink='#FFFFFF', mute='#9AA3B5', glass='linear-gradient(165deg, #232A3A 0%, #141823 100%)', glassb='rgba(255,255,255,0.07)', off='rgba(255,255,255,0.10)', sheet='linear-gradient(165deg, #252D3F 0%, #131722 100%)', line='rgba(255,255,255,0.09)', onacc='#FFFFFF', amb=0, acc='#3A82F7'),
      light=dict(frame=LIGHT_FRAME, ink='#10131A', mute='#667085', glass='#FFFFFF', glassb='rgba(16,19,26,0.04)', off='rgba(30,50,90,0.07)', sheet='linear-gradient(165deg, #FFFFFF 0%, #F3F6FB 100%)', line='rgba(16,19,26,0.08)', onacc='#FFFFFF', amb=0, acc='#2F7BF5'),
      opts=['#3A82F7', '#FF6A1A', '#34C759', '#8B6CFF']),
 dict(key='DiLink', name='DiLink', font='Roboto', icons=OUTLINE, sw='1.4', caps='round', weight=500, upper=False,
      r=dict(cap=16, btn=12, gbtn=10, sheet=16, slot=16, tile=12, pill=10), menu_on='icon', menu_off='plain',
      dark=dict(frame=DARK_FRAME, ink='#FFFFFF', mute='#9A9A9A', glass='#1C1C1C', glassb='rgba(255,255,255,0.04)', off='rgba(255,255,255,0.08)', sheet='#313131', line='rgba(255,255,255,0.12)', onacc='#FFFFFF', amb=0, acc='#3D88E6'),
      light=dict(frame=LIGHT_FRAME, ink='#16181C', mute='#5E636B', glass='#FFFFFF', glassb='rgba(22,24,28,0.05)', off='rgba(22,24,28,0.06)', sheet='#FFFFFF', line='rgba(22,24,28,0.10)', onacc='#FFFFFF', amb=0, acc='#1F6FD0'),
      opts=['#3D88E6', '#1F6FD0', '#50AB66', '#F5F5F6']),
 dict(key='Tesla', name='Tesla', font='Montserrat', icons=filled(0.8, False), sw='2', caps='round', weight=500, upper=False,
      r=dict(cap=12, btn=8, gbtn=8, sheet=12, slot=12, tile=8, pill=6), menu_on='fill', menu_off='tile',
      dark=dict(frame=DARK_FRAME, ink='#EEEEEE', mute='#9B9DA1', glass='#1D1E21', glassb='rgba(255,255,255,0.03)', off='rgba(255,255,255,0.09)', sheet='#1D1E21', line='rgba(255,255,255,0.10)', onacc='#FFFFFF', amb=0, acc='#3E6AE1'),
      light=dict(frame=LIGHT_FRAME, ink='#171A20', mute='#5C5E62', glass='#FFFFFF', glassb='rgba(23,26,32,0.05)', off='rgba(23,26,32,0.06)', sheet='#FFFFFF', line='rgba(23,26,32,0.10)', onacc='#FFFFFF', amb=0, acc='#3E6AE1'),
      opts=['#3E6AE1', '#E82127', '#EEEEEE', '#12BB5E']),
]

def restyle(s, S, T, light):
    r = S['r']
    # no glow in these styles
    s = re.sub(r'box-shadow: 0 0 \d+px ' + A + r'[0-9A-Fa-f]{2}(, 0 0 \d+px ' + A + r')?', 'box-shadow: none', s)
    s = re.sub(r'filter: drop-shadow\(0 0 \d+px [^)]*\);?', '', s)
    s = re.sub(r'(border: 1px solid ' + A + r')66', r'\g<1>', s)
    # menu buttons
    def mb(m):
        on = re.search(A, m.group(2)) is not None and 'background: {{accent}}' in m.group(2)
        st = m.group(2)
        if on and S['menu_on'] == 'icon':
            st = 'background: transparent; color: {{accent}};'
        if not on and S['menu_off'] == 'plain':
            st = re.sub(r'background: [^;]+;', 'background: transparent;', st)
        return f'{m.group(1)}border-radius: {r["btn"]}px; display: flex; align-items: center; justify-content: center; {st}"'
    s = re.sub(r'(width: 52px; height: 52px; )border-radius: 50%; display: flex; align-items: center; justify-content: center; ([^"]*)"', mb, s)
    s = s.replace('inset: -4px; border-radius: 50%', f'inset: -4px; border-radius: {r["btn"] + 4}px')
    s = re.sub(r'(width: 44px; height: 44px; )border-radius: 50%', rf'\g<1>border-radius: {r["gbtn"]}px', s)
    # radii
    def rad(m):
        v = int(m.group(1))
        if v <= 8:
            n = v
        elif v == 36:
            n = r['cap']
        elif v == 28:
            n = r['sheet']
        elif v in (24, 22, 20, 18) and m.group(0).startswith('TILE'):
            n = r['tile']
        else:
            n = v
        return f'border-radius: {n}px'
    s = re.sub(r'border-radius: (\d+)px', rad, s)
    tile_r = r['tile']
    for v in (24, 22, 20):
        s = re.sub(rf'border-radius: {v}px; (background|padding)', rf'border-radius: {tile_r}px; \1', s)
    s = s.replace('min-width: 0; border-radius: 18px; background', f'min-width: 0; border-radius: {tile_r}px; background')
    if r['pill'] is not None:
        for h, v in ((52, 26), (48, 24), (44, 22), (36, 18), (28, 14)):
            s = s.replace(f'height: {h}px; border-radius: {v}px', f'height: {h}px; border-radius: {r["pill"]}px')
            s = s.replace(f'height: {h}px; padding: 0 16px; border-radius: {v}px', f'height: {h}px; padding: 0 16px; border-radius: {r["pill"]}px')
            s = s.replace(f'height: {h}px; padding: 0 10px; border-radius: {v}px', f'height: {h}px; padding: 0 10px; border-radius: {r["pill"]}px')
            s = s.replace(f'height: {h}px; padding: 0 11px; border-radius: {v}px', f'height: {h}px; padding: 0 11px; border-radius: {r["pill"]}px')
        s = s.replace('margin-top: 14px; width: 100%; height: 48px; border-radius: 24px', f'margin-top: 14px; width: 100%; height: 48px; border-radius: {r["pill"]}px')
    # icons, type
    s = s.replace('stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round"', f'stroke-width="{S["sw"]}" stroke-linecap="{S["caps"]}" stroke-linejoin="round"')
    s = s.replace('font-weight: 600', f'font-weight: {S["weight"]}')
    if not S['upper']:
        s = s.replace('letter-spacing: 0.06em; text-transform: uppercase;', '')
    s = s.replace(v3.FONT, font(S['font'])).replace('font-family:Inter,', f"font-family:'{S['font']}',")
    if S['font'] == 'Montserrat':
        s = s.replace('padding: 0 11px; border-radius', 'padding: 0 8px; border-radius').replace('font-size: 64px; line-height: 66px', 'font-size: 58px; line-height: 66px')
    # colours
    s = s.replace('#101014', T['frame']).replace('#17171A', '#FFFFFF' if light else '#1C1C1C')
    s = s.replace('#0B0B0C', T['onacc'])
    if light:
        s = re.sub(r'rgba\(255,255,255,(0\.\d+)\)', r'rgba(22,24,28,\1)', s)
        s = s.replace('0 24px 60px rgba(0,0,0,0.5)', '0 16px 40px rgba(22,24,28,0.14)')
        s = s.replace('rgba(4,4,6,0.42)', 'rgba(22,24,28,0.28)')
        s = s.replace(BAR_DARK, BAR_LIGHT)
    return s

def base(T, variant='base', active=None, overlay=''):
    inner = v3.menu(T, variant, active) + v2.slot(v3.MUSIC_IMG, 384, v3.MUSIC_ALT, False) + v2.slot(v3.NAV_IMG, 0, v3.NAV_ALT, False, '', flex=1)
    return v2.frame(T, inner, None, overlay)

boards = {}; order = []
for S in STYLES:
    saved = {k: P[k] for k in S['icons']}
    P.update(S['icons'])
    for theme, light, screens in (('dark', False, ('Main', 'Charge', 'Stations', 'Car')), ('light', True, ('Main', 'Charge'))):
        T = S[theme]
        d = v3.dim_rest()
        bodies = {'Main': ('основной экран', base(T)),
                  'Charge': ('заряд', base(T, active='charge', overlay=d + v3.charge_sheet(T))),
                  'Stations': ('зарядные станции', base(T, active='bolt', overlay=d + v3.stations_sheet(T))),
                  'Car': ('машина', base(T, active='car', overlay=d + v3.car_summary(T)))}
        for sc in screens:
            word, body = bodies[sc]
            title = f'{S["name"]}{", светлая" if light else ""}: {word}'
            html = v3.page(title, 1280, 720, body, T['acc'])
            html = html.replace(v3.OPTS, json.dumps([T['acc']] + [o for o in S['opts'] if o != T['acc']][:3]))
            html = restyle(html, S, T, light)
            assert '\u00a7' not in html and '\u00b7' not in html.replace('кВт\u00b7ч', '')
            p = f'Style-{S["key"]}-{"Light" if light else "Dark"}-{sc}.dc.html'
            open(os.path.join(OUT, 'project', p), 'w', encoding='utf-8').write(html)
            boards[p] = [title, 1280, 720]; order.append(p)
    P.update(saved)
json.dump({'boards': boards, 'order': order}, open(os.path.join(OUT, 'styles-index.json'), 'w'), ensure_ascii=False)
print(len(boards), 'style boards')
