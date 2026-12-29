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
ACC = v3.ACC
BAR_DARK = v2.BAR_IMG
BAR_LIGHT = '/_blob/2868e3f13b96cae258e0cd08ebcdb5f9'

# colours sampled from DiLink 5.0 screenshots: bar background #050505, dialog #313131, toggle green #50AB66, bar glyph blue #5898D8
DL_DARK = dict(frame='#050505', ink='#F5F5F6', mute='#9A9CA1', glass='#1B1B1D', glassb='rgba(255,255,255,0.06)', off='rgba(255,255,255,0.10)', sheet='#262628', line='rgba(255,255,255,0.10)', onacc='#0B0B0C', amb=0)
DL_LIGHT = dict(frame='#EEF0F3', ink='#16181C', mute='#5E636B', glass='#FFFFFF', glassb='rgba(22,24,28,0.06)', off='rgba(22,24,28,0.07)', sheet='#FFFFFF', line='rgba(22,24,28,0.10)', onacc='#FFFFFF', amb=0)

def flatten(s, light):
    # no accent glows in this style
    A = r'\{\{accent\}\}'
    s = re.sub(r'box-shadow: 0 0 \d+px ' + A + r'[0-9A-Fa-f]{2}(, 0 0 \d+px ' + A + r')?', 'box-shadow: none', s)
    s = re.sub(r'(border: 1px solid ' + A + r')66', r'\g<1>', s)
    s = re.sub(r'filter: drop-shadow\(0 0 \d+px [^)]*\);?', '', s)
    s = s.replace('#101014', '#FFFFFF' if light else '#262628').replace('#17171A', '#FFFFFF' if light else '#1B1B1D')
    if light:
        s = re.sub(r'rgba\(255,255,255,(0\.\d+)\)', r'rgba(22,24,28,\1)', s)
        s = s.replace('#0B0B0C', '#FFFFFF')
        s = s.replace('0 24px 60px rgba(0,0,0,0.5)', '0 16px 40px rgba(22,24,28,0.16)')
        s = s.replace('rgba(4,4,6,0.42)', 'rgba(22,24,28,0.30)')
        s = s.replace(BAR_DARK, BAR_LIGHT)
    return s

def base(T, variant='base', active=None, overlay=''):
    inner = v3.menu(T, variant, active) + v2.slot(v3.MUSIC_IMG, 384, v3.MUSIC_ALT, False) + v2.slot(v3.NAV_IMG, 0, v3.NAV_ALT, False, '', flex=1)
    return v2.frame(T, inner, None, overlay)

OPTS_DARK = '["#5898D8","#50AB66","#F5F5F6","#C8F560"]'
OPTS_LIGHT = '["#1F6FD0","#2E8B4A","#16181C","#8B6CFF"]'

boards = {}
for key, T, light, acc, opts, word in (('Dark', DL_DARK, False, '#5898D8', OPTS_DARK, 'чёрная'), ('Light', DL_LIGHT, True, '#1F6FD0', OPTS_LIGHT, 'белая')):
    d = v3.dim_rest()
    set_ = [
        ('Main', f'DiLink {word}: основной экран', base(T)),
        ('Charge', f'DiLink {word}: заряд', base(T, active='charge', overlay=d + v3.charge_sheet(T))),
        ('Stations', f'DiLink {word}: зарядные станции', base(T, active='bolt', overlay=d + v3.stations_sheet(T))),
        ('Car', f'DiLink {word}: машина', base(T, active='car', overlay=d + v3.car_summary(T))),
    ]
    for name, title, body in set_:
        html = v3.page(title, 1280, 720, body, acc)
        html = html.replace(v3.OPTS, opts)
        html = flatten(html, light)
        assert '\u00a7' not in html
        p = f'Visual-DiLink-{key}-{name}.dc.html'
        open(os.path.join(OUT, 'project', p), 'w', encoding='utf-8').write(html)
        boards[p] = [title, 1280, 720]
json.dump(boards, open(os.path.join(OUT, 'dilink-index.json'), 'w'), ensure_ascii=False)
print(len(boards), 'dilink boards')
