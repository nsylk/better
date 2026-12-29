import json, os, sys, math, hashlib
OUT = sys.argv[1]; IMG = sys.argv[2]
os.makedirs(os.path.join(OUT, 'project'), exist_ok=True)
meta = json.load(open(os.path.join(IMG, 'meta.json')))
names = json.load(open(os.path.join(IMG, 'order.json')))
ids = '2c620596ad6b8fff4152988a1062a225 fc528ee9fd29729bd67a70a550513ca4 9f4b8037f4ea35d4f82c237ad512fdbf 76f35d2fc40cb300042cbc4f43d68cb9 c10f456e3980cf95c98e2eafe98da013 13d591d8ff442bc3b7f56f657f443f98 0575875df491fe5d9b83186011590f1c 84c284b75033abff7539312237e7c61d a53551a326f9168d382d69101261539d f59bb6c26ef4113e96880c837caf66e4 c2430f0983680966df22264d49f65e24 5c4f28d713d35b127287b8297b6403f9 e75c35c9c9ee71227c6a835dc8e30589 0ee27381e341e2663c44a9e5dbdb885f e4101ed786da9237bc68f288977c80ae 0444d816c99815718bfc1920b80147e2 5ea856ad6b6a636f760cd2d5b222129f 3935cb5b05a522d1717162272c07c45c 47a783980c761869560e1f35c2240c93 6eb4ad9a0e4694b4255ee85fb1084de6 8bdccd48f2f4b3934ba27df2431a56b0'.split()
assert len(names) == len(ids) == 21
BLOB = dict(zip(names, ids))
CHK = {'r3-tesla-list': 'bc1ee1cd', 'r3-tesla-energy': '4a4c9399', 'r3-bm-settings': '60a9a97a', 'r3-sh-car': '977e4fa5'}
for k, pre in CHK.items():
    assert hashlib.sha256(open(os.path.join(IMG, k + '.jpg'), 'rb').read()).hexdigest().startswith(pre), k

INK = '#1D1D1B'; SUB = '#55554F'; LINE = '#BDBDB7'; BLUE = '#1F4FD8'
FONT = '<link href="https://fonts.googleapis.com/css2?family=Inter:wght@400;500;600;700&display=swap" rel="stylesheet">'

def page(title, w, h, body):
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
body{{margin:0;font-family:Inter,system-ui,sans-serif;color:{INK}}}
a{{color:{BLUE}}}a:hover{{color:#16379A}}
ul{{margin:0;padding-left:20px}}
</style>
</helmet>
{body}
</x-dc>
<script type="text/x-dc" data-dc-script data-props='{{"$preview":{{"width":{w},"height":{h}}}}}'>
class Component extends DCLogic {{
renderVals() {{
return {{}};
}}
}}
</script>
</body>
</html>
'''

RW = 1400; PAD = 48; INNER = RW - 2 * PAD

def lines(text, cpl):
    return max(1, math.ceil(len(text) / cpl))

def ref_board(kind, name, sources, imgs, cols, H=420):
    h = PAD + 22 + 8 + 56 + 10 + 26 + 28
    parts = [f'<div style="font-size: 14px; font-weight: 600; letter-spacing: 0.04em; text-transform: uppercase; color: {SUB}">{kind}</div>',
             f'<h1 style="margin: 8px 0 10px; font-size: 44px; line-height: 56px; font-weight: 700">{name}</h1>']
    src = ' · '.join(f'<a href="{u}">{l}</a>' for l, u in sources)
    parts.append(f'<div style="font-size: 17px; line-height: 26px; color: {SUB}; margin-bottom: 28px">Источники: {src}</div>')
    rows = []; cur = []; curw = 0
    for k, alt, cap in imgs:
        w0, h0 = meta[k]; w = round(H * w0 / h0)
        if cur and curw + 16 + w > INNER / 0.6:
            rows.append(cur); cur = []; curw = 0
        cur.append((k, alt, cap, w)); curw += (16 if curw else 0) + w
    if cur:
        rows.append(cur)
    for row in rows:
        tot = sum(c[3] for c in row) + 16 * (len(row) - 1)
        sc = min(1.0, INNER / tot)
        rh = round(H * sc)
        parts.append('<div style="display: flex; gap: 16px; margin-bottom: 20px; align-items: flex-start">')
        for k, alt, cap, w in row:
            ww = round(w * sc)
            parts.append(f'<div style="width: {ww}px; flex: none"><img src="/_blob/{BLOB[k]}" alt="{alt}" style="display: block; width: {ww}px; height: {rh}px; object-fit: cover; border: 1px solid {LINE}; border-radius: 8px; box-sizing: border-box"><div style="font-size: 14px; line-height: 20px; color: {SUB}; margin-top: 6px; height: 40px; overflow: hidden">{cap}</div></div>')
        parts.append('</div>')
        h += rh + 6 + 40 + 20
    n = len(cols)
    colw = (INNER - 32 * (n - 1)) / n
    cpl = int(colw / 9.4)
    parts.append(f'<div style="display: grid; grid-template-columns: repeat({n}, minmax(0, 1fr)); gap: 32px; margin-top: 12px; align-items: start">')
    maxc = 0
    for head, bullets in cols:
        ch = 40
        parts.append(f'<div><h2 style="margin: 0 0 10px; font-size: 20px; line-height: 30px; font-weight: 600">{head}</h2><ul style="font-size: 17px; line-height: 26px; color: {INK}">')
        for b in bullets:
            parts.append(f'<li style="margin-bottom: 8px">{b}</li>')
            ch += lines(b, cpl - 3) * 26 + 8
        parts.append('</ul></div>')
        maxc = max(maxc, ch)
    parts.append('</div>')
    h += 12 + maxc + PAD + 28
    body = f'<div style="width: {RW}px; height: {h}px; box-sizing: border-box; padding: {PAD}px; background: #FFFFFF">\n' + '\n'.join(parts) + '\n</div>'
    return h, body

NTA = 'https://www.notateslaapp.com/news/'
refs = [
 ('Ref3-Charging', 'Зарядные станции', 'Список и карточка станции',
  [('Not a Tesla App: список зарядок', NTA + '757/tesla-app-now-displays-additional-supercharger-details'), ('Not a Tesla App: план площадки', NTA + '3393/first-look-at-teslas-3d-supercharger-maps'), ('EVMap, открытый код', 'https://github.com/ev-map/EVMap')],
  [('r3-tesla-list', 'Приложение Tesla: список ближайших зарядок', 'Tesla, приложение: список ближайших'),
   ('r3-tesla-detail', 'Приложение Tesla: карточка зарядки', 'Tesla, приложение: карточка станции'),
   ('r3-tesla-site', 'Tesla: трёхмерный план площадки с занятыми местами', 'Tesla, экран машины: план площадки'),
   ('r3-evaa-fav', 'EVMap в Android Auto: избранные станции списком рядом с картой', 'EVMap, Android Auto: избранное'),
   ('r3-evaa-detail', 'EVMap в Android Auto: карточка станции', 'EVMap, Android Auto: карточка'),
   ('r3-evmap-fav', 'EVMap на телефоне: избранные станции', 'EVMap, телефон: избранное'),
   ('r3-evmap-detail', 'EVMap на телефоне: карточка станции', 'EVMap, телефон: карточка')],
  [('Что видно', ['Tesla, список: название, максимальная мощность и «10/10 available» одной строкой, расстояние справа у маркера.', 'Tesla, карточка: адрес, удобства значками, «7 of 8 Stalls Available», одна главная кнопка.', 'Tesla, план площадки: занятые места показаны машинами, свободные пустые.', 'EVMap в машине: нумерованный список, вторая строка «0,2 km · 11 kW · 1/2», счётчик окрашен по статусу.', 'EVMap, карточка: «Navigate» главной кнопкой, разъёмы с количеством.']),
   ('Берём', ['Число свободных мест главной цифрой в виде «2 из 4».', 'Ряд значков мест вместо текста статуса по каждому разъёму: упрощённый план площадки.', 'Одна главная кнопка «Маршрут» у ближайшей свободной станции.', 'Расстояние и мощность второй строкой.']),
   ('Не берём', ['Карту внутри страницы: карта уже открыта в большом слоте.', 'Цены и удобства: в первой версии для них нет источника данных.', 'Трёхмерный план: таких данных у сторонних сетей нет.'])], 470),
 ('Ref3-Energy', 'Заряд и запас хода', 'Страница заряда',
  [('Not a Tesla App: Energy', NTA + '992/the-new-energy-app-in-action-with-update-2022-36-video'), ('Not a Tesla App: планировщик', NTA + '2392/tesla-improves-trip-planner-arrival-state-of-charge-coming'), ('BYDMate', 'https://github.com/AndyShaman/BYDMate'), ('TeslaMate', 'https://github.com/teslamate-org/teslamate')],
  [('r3-tesla-energy', 'Tesla Energy: график заряда по дистанции с прогнозом и разбором расхода', 'Tesla Energy: прогноз заряда по маршруту'),
   ('r3-tesla-cons', 'Tesla Energy: график расхода и прогноз запаса хода', 'Tesla Energy: расход и прогноз запаса'),
   ('r3-bm-dash', 'BYDMate: кольцо заряда, расчётный запас хода, совет и таблица поездок', 'BYDMate: главная'),
   ('r3-bm-widget', 'Виджет BYDMate: заряд, расчётный запас, расход, температуры', 'BYDMate: виджет поверх экрана'),
   ('r3-tm-web', 'TeslaMate: таблица состояния машины рядом с картой', 'TeslaMate: состояние')],
  [('Что видно', ['Tesla Energy: линия прогноза и линия факта на одном графике, справа прибытие.', 'Tesla: разбор, куда ушла энергия (движение, климат, батарея, рельеф), и советы словами.', 'Tesla, расход: окна 5, 15 и 30 миль, среднее и прогноз запаса.', 'BYDMate: расчётный запас «~305 км» по фактическому расходу, совет одной строкой.', 'TeslaMate: таблица из двенадцати строк без иерархии.']),
   ('Берём', ['Расчётный запас по фактическому расходу крупной цифрой, рядом число с приборки.', 'Вывод словами: в какой день заряжаться при текущем пробеге.', 'Расход за последние километры столбиками без осей.', 'Время до 80 и до 100 %.']),
   ('Не берём', ['График с осями и легендой: на странице шириной 384 dp он не читается.', 'Разбор на категории: машина таких данных не отдаёт.', 'Таблицу поездок: она относится к вкладке «Поездка».'])], 400),
 ('Ref3-Car', 'Страница машины', 'Состояние и действия',
  [('SharkOS-CE', 'https://github.com/xopticghostx/SharkOS-CE'), ('BYD-Split', 'https://github.com/hix83/BYD-Split'), ('BYDMate', 'https://github.com/AndyShaman/BYDMate')],
  [('r3-sh-car', 'SharkOS-CE: машина сверху, давление в шинах по углам, список состояний справа', 'SharkOS-CE: машина'),
   ('r3-bs-ev', 'BYD-Split: изометрия машины с подписями на узлах и ряд быстрых действий', 'BYD-Split: EV-панель'),
   ('r3-bm-tech', 'BYDMate: три колонки показателей батареи и систем', 'BYDMate: техника')],
  [('Что видно', ['SharkOS-CE: вид сверху, давление по углам, полосы заряда и топлива, справа пятнадцать строк состояний.', 'BYD-Split: изометрия с подписями прямо на узлах, под ней ряд быстрых действий.', 'BYDMate: три колонки чисел для тех, кому важна диагностика.', 'Tesla и Rivian показаны на странице «Референсы · лаунчер».']),
   ('Берём', ['Силуэт сверху и одна строка вывода.', 'Вкладки по интересу: сводка, поездка, действия, техника.', 'Действия плитками с подписью состояния.']),
   ('Не берём', ['Всё на одном экране.', 'Мелкие подписи поверх рисунка.', 'Списки длиннее шести строк.'])], 400),
 ('Ref3-Settings', 'Настройки лаунчера', 'Слоты, состав панелей, оформление',
  [('BYDMate', 'https://github.com/AndyShaman/BYDMate'), ('BYD-Split', 'https://github.com/hix83/BYD-Split'), ('SharkOS-CE', 'https://github.com/xopticghostx/SharkOS-CE'), ('ESMER-UI', 'https://github.com/akyuznet/ESMER-UI')],
  [('r3-bm-split', 'BYDMate: настройка деления экрана', 'BYDMate: деление экрана'),
   ('r3-bs-settings', 'BYD-Split: расположение панелей и оформление', 'BYD-Split: экран и тема'),
   ('r3-sh-settings', 'SharkOS-CE: тема, цвет акцента, положение меню', 'SharkOS-CE: оформление'),
   ('r3-es-items', 'ESMER-UI: состав панели списком с перетаскиванием', 'ESMER-UI: состав панели'),
   ('r3-es-bars', 'ESMER-UI: панели по краям экрана', 'ESMER-UI: панели'),
   ('r3-bm-settings', 'BYDMate: разделы настроек слева, карточки справа', 'BYDMate: разделы')],
  [('Что видно', ['BYDMate: разделы слева, карточки справа. Деление экрана: тумблер, приложение для широкой и узкой части, сброс пары.', 'BYD-Split: пропорции 1:2 и 2:1 двумя кнопками, оформление «как в DiLink», дневное, ночное.', 'SharkOS-CE: сторона водителя, положение меню, тема, акцент кружками.', 'ESMER-UI: состав панели списком, каждую строку можно перетащить или убрать.']),
   ('Берём', ['Разделы слева, карточки справа.', 'Слот: приложение, способ открытия, масштаб, автозапуск.', 'Состав меню списком с перетаскиванием и тумблерами.', 'Акцент кружками, сразу с предпросмотром на меню.']),
   ('Не берём', ['Строки и переключатели меньше 44 dp.', 'Настройки доступа и диагностики вперемешку с оформлением.'])], 360),
]
index = {}
for key, name, kind, sources, imgs, cols, H in refs:
    h, body = ref_board(kind, name, sources, imgs, cols, H)
    open(os.path.join(OUT, 'project', key + '.dc.html'), 'w', encoding='utf-8').write(page(name, RW, h, body))
    index[key + '.dc.html'] = [name, RW, h]
json.dump(index, open(os.path.join(OUT, 'refs-index.json'), 'w'), ensure_ascii=False)
print(index)
