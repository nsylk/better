"""Токены better. Источник правды: отсюда собираются design/tokens.json, артборды и таблицы спеки."""
import colorsys, json, math, os, re

ACCENTS = [('Лайм', 'lime', '#C8F560'), ('Мята', 'mint', '#5FE3C0'), ('Лёд', 'ice', '#7CD4FF'), ('Синий', 'blue', '#6C9DFF'),
           ('Фиолетовый', 'violet', '#A08BFF'), ('Лаванда', 'lavender', '#C6B2FF'), ('Розовый', 'pink', '#FF7EB6'),
           ('Коралл', 'coral', '#FF8568'), ('Янтарь', 'amber', '#FFB52E'), ('Белый', 'white', '#F4F5F6')]


def rgb(h):
    h = h.lstrip('#')
    return tuple(int(h[i:i + 2], 16) for i in (0, 2, 4))


def hx(c):
    return '#' + ''.join(f'{max(0, min(255, round(v))):02X}' for v in c)


def lum(c):
    f = lambda v: v / 12.92 if v <= 0.03928 else ((v + 0.055) / 1.055) ** 2.4
    r, g, b = (f(v / 255) for v in c)
    return 0.2126 * r + 0.7152 * g + 0.0722 * b


def contrast(a, b):
    a, b = (rgb(x) if isinstance(x, str) else x for x in (a, b))
    la, lb = sorted((lum(a), lum(b)), reverse=True)
    return (la + 0.05) / (lb + 0.05)


def over(top, alpha, base):
    return tuple(t * alpha + b * (1 - alpha) for t, b in zip(rgb(top) if isinstance(top, str) else top, rgb(base) if isinstance(base, str) else base))


def ink_for_light(acc, bg='#CDCEC9', target=4.6):
    """Затемняет акцент, пока линии и текст этого цвета не наберут контраст на светлой карточке."""
    h, l, s = colorsys.rgb_to_hls(*(v / 255 for v in rgb(acc)))
    if s < 0.2:
        return '#3C4148'
    while l > 0.05 and contrast(hx([v * 255 for v in colorsys.hls_to_rgb(h, l, min(s, 0.95))]), bg) < target:
        l -= 0.004
    return hx([v * 255 for v in colorsys.hls_to_rgb(h, l, min(s, 0.95))])


INKS = {a[2]: ink_for_light(a[2]) for a in ACCENTS}

TYPE = {  # sp / межстрочный / насыщенность
    'display': (64, 68, 600), 'hero': (40, 48, 600), 'value': (32, 38, 600), 'num': (28, 34, 600), 'title': (26, 32, 600),
    'action': (22, 28, 600), 'clock': (22, 26, 600), 'strong': (20, 26, 600), 'body': (20, 26, 500), 'caption': (18, 24, 500)}

SPACE = {'xs': 4, 's': 8, 'm': 12, 'l': 16, 'xl': 20, 'xxl': 24}

SIZE = {'screen': [1280, 720], 'work_height': 632, 'margin': 16, 'margin_bottom': 8, 'gutter': 12, 'menu': 72, 'small_slot': 384, 'stock_bar': 64,
        'touch_min': 56, 'touch_main': 64, 'touch_gap': 8, 'menu_button': 56, 'menu_zone': [94, 60], 'icon_menu': 28, 'icon': 24, 'icon_state': 40}

MOTION = {'press': 90, 'state': 150, 'page': 220, 'panel': 250, 'slot_resize': 250, 'controls_hide_after': 4000, 'page_auto_close': 30000,
          'easing_in': 'cubic-bezier(0.2, 0, 0, 1)', 'easing_out': 'cubic-bezier(0.3, 0, 1, 1)'}

COMMON_DARK = dict(warn='#FFB52E', warn_ink='#FFC45C', danger='#FF9486', ok='#43D18A', ok_ink='#5CDB9B')
COMMON_LIGHT = dict(warn='#C25A00', warn_ink='#7F4400', danger='#9F1E17', ok='#1B8A52', ok_ink='#0F5C35')

THEMES = {
 'RD': dict(name='Rivian тёмная', theme='rivian', light=False, icons='rivian',
    bg='#08090A', ink='#F5F6F7', mute='#B9BCC2', menu='rgba(255,255,255,0.09)', menu_border='rgba(255,255,255,0.13)',
    sheet='rgba(17,18,21,0.85)', sheet_border='rgba(255,255,255,0.12)', panel='rgba(17,18,21,0.90)', card='rgba(255,255,255,0.07)', ctl='rgba(255,255,255,0.13)', line='rgba(255,255,255,0.12)',
    acc='#C8F560', on_acc='#12150A', acc_ink='#C8F560', on_fill='#C8F560', on_ink='#12150A',
    r=dict(menu=36, btn=28, sheet=28, slot=28, card=22, pill=28, small=12), shadow='0 24px 60px rgba(0,0,0,0.50)', blur=36, glow=0.6, **COMMON_DARK),
 'RL': dict(name='Rivian светлая', theme='rivian', light=True, icons='rivian',
    bg='#E6E7E1', ink='#14161A', mute='#4A4E55', menu='rgba(255,255,255,0.74)', menu_border='rgba(255,255,255,0.92)',
    sheet='rgba(246,247,242,0.90)', sheet_border='rgba(255,255,255,0.90)', panel='rgba(246,247,242,0.92)', card='rgba(20,22,26,0.055)', ctl='rgba(20,22,26,0.085)', line='rgba(20,22,26,0.13)',
    acc='#C8F560', on_acc='#12150A', acc_ink=INKS['#C8F560'], on_fill='#14161A', on_ink='#C8F560',
    r=dict(menu=36, btn=28, sheet=28, slot=28, card=22, pill=28, small=12), shadow='0 20px 48px rgba(20,22,26,0.18)', blur=36, glow=0.6, **COMMON_LIGHT),
 'HD': dict(name='HyperOS тёмная', theme='hyper', light=False, icons='hyper',
    bg='#05070B', ink='#FFFFFF', mute='#A9B4C8', menu='linear-gradient(165deg, #242C3E 0%, #151A26 100%)', menu_border='rgba(255,255,255,0.08)',
    sheet='linear-gradient(165deg, #262F43 0%, #131824 100%)', sheet_border='rgba(255,255,255,0.08)', panel='linear-gradient(165deg, #222A3C 0%, #11151F 100%)', card='rgba(150,178,230,0.10)', ctl='rgba(160,185,235,0.16)', line='rgba(170,195,240,0.14)',
    acc='#2E70EB', on_acc='#FFFFFF', acc_ink='#85B1FF', on_fill='#2E70EB', on_ink='#FFFFFF',
    r=dict(menu=28, btn=20, sheet=32, slot=32, card=22, pill=20, small=12), shadow='0 24px 60px rgba(0,0,0,0.55)', blur=0, glow=0, **COMMON_DARK),
 'HL': dict(name='HyperOS светлая', theme='hyper', light=True, icons='hyper',
    bg='#E3E9F2', ink='#10141D', mute='#4B5568', menu='linear-gradient(165deg, #FFFFFF 0%, #F0F4FA 100%)', menu_border='rgba(255,255,255,0.90)',
    sheet='linear-gradient(165deg, #FFFFFF 0%, #EEF3FA 100%)', sheet_border='rgba(255,255,255,0.90)', panel='linear-gradient(165deg, #FDFEFF 0%, #EDF2F9 100%)', card='rgba(38,72,130,0.065)', ctl='rgba(38,72,130,0.11)', line='rgba(28,50,90,0.13)',
    acc='#2566E0', on_acc='#FFFFFF', acc_ink='#1D55C4', on_fill='#2566E0', on_ink='#FFFFFF',
    r=dict(menu=28, btn=20, sheet=32, slot=32, card=22, pill=20, small=12), shadow='0 20px 48px rgba(30,50,90,0.20)', blur=0, glow=0, **COMMON_LIGHT),
}
ORDER = ['RD', 'RL', 'HD', 'HL']


def rgba(s):
    m = re.match(r'rgba\((\d+),(\d+),(\d+),([\d.]+)\)', s.replace(' ', ''))
    if m:
        return tuple(int(v) for v in m.groups()[:3]), float(m.group(4))
    return rgb(s), 1.0


def grounds(T):
    """Худшие фоны: лист поверх чужого окна (белого и чёрного), плюс карточка на листе."""
    out = {}
    for key in ('sheet', 'panel', 'menu'):
        v = T[key]
        if v.startswith('linear'):
            cols = re.findall(r'#[0-9A-F]{6}', v)
            out[key] = [rgb(c) for c in cols]
        else:
            c, a = rgba(v)
            # меню лежит на фоне оболочки, лист и панель на снимке чужого окна после размытия : от белого до чёрного
            unders = [rgb(T['bg'])] if key == 'menu' else [(255, 255, 255), (0, 0, 0)]
            out[key] = [over(c, a, u) for u in unders]
    cc, ca = rgba(T['card'])
    out['card'] = [over(cc, ca, g) for g in out['sheet']]
    kc, ka = rgba(T['ctl'])
    out['ctl'] = [over(kc, ka, g) for g in out['sheet']]
    return out


def report():
    rows = []
    for k in ORDER:
        T = THEMES[k]
        G = grounds(T)
        for fg, gs, need in (('ink', ('sheet', 'card', 'ctl', 'menu'), 4.5), ('mute', ('sheet', 'card', 'menu'), 4.5), ('acc_ink', ('sheet', 'card', 'menu'), 4.5),
                             ('warn_ink', ('sheet', 'card', 'menu'), 4.5), ('danger', ('sheet', 'card'), 4.5), ('ok_ink', ('sheet', 'card'), 4.5), ('warn', ('sheet', 'menu'), 3 if not T['light'] else 3)):
            for g in gs:
                c = min(contrast(rgb(T[fg]), b) for b in G[g])
                rows.append((k, fg, g, round(c, 1), need, c >= need))
        c = contrast(T['on_acc'], T['acc'])
        rows.append((k, 'on_acc', 'acc', round(c, 1), 4.5, c >= 4.5))
    return rows


def dump(path):
    json.dump({'type_sp': TYPE, 'space_dp': SPACE, 'size_dp': SIZE, 'motion': MOTION, 'accents': [dict(name=a, id=b, fill=c, on_fill='#12150A', ink_dark=c, ink_light=INKS[c], cta_light='#14161A' if b == 'white' else c, on_cta_light='#FFFFFF' if b == 'white' else '#12150A') for a, b, c in ACCENTS],
               'themes': {k: v for k, v in THEMES.items()}}, open(path, 'w', encoding='utf-8'), ensure_ascii=False, indent=1)


if __name__ == '__main__':
    bad = [r for r in report() if not r[-1]]
    for r in report():
        print(*r)
    print('ниже нормы:', len(bad), bad)
    print(INKS)
    dump(os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..', '..', 'tokens.json'))
