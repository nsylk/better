import json, os, math, hashlib, sys

OUT = sys.argv[1]
IMG = sys.argv[2]
os.makedirs(os.path.join(OUT, 'project'), exist_ok=True)
meta = json.load(open(os.path.join(IMG, 'meta.json')))

names1 = "bydmate-1 bydsplit-1 bydsplit-2 bydsplit-3 cl-bydmate-1 cl-bydmate-2 cl-esmer-1 cl-kim-1 cl-kim-2 cl-yoldas-1 esmer-1 esmer-2 esmer-3 kim-1 kim-2 kim-3 pano-1".split()
ids1 = "b576eb268af2ac3002743538a0dc56b0 0e77264f3d1bffc675f8e47c8f91a73e c644a8fc52aa27d6ef65e80db9f1957c 6490724ba5483ad039f3cdb67f66e8b6 7327ddd79cf5a21b806ed1cf7816a43e b9aec6de00d00ef2df5dd9bebf80847d 52d8d90d3cf8f9f0273f1ad3501c83ca 7cd8e1790d1f9baae6f9e1312f5fdbf5 c341eaf732531ccff599c36275936a10 412e80cc706b8cfd9b4cea03b62eaf69 28316908be59c764ffe226dc5c5bd681 fa960641c1f18cfe2d201f60b7c09b5b d4e16e697b75dee028b186aad477ae3f 17114a19776e90dc599c529b41cf8698 bd6052ac5c77446d3a60b94c225df108 8ca22ca3ddb2a7e69602060abf442f17 4007224d6fe20f2d6670927c4e13eaf9".split()
names2 = "pano-2 rivian-1 rivian-2 rivian-3 shark-1 shark-2 shark-3 songdesk-1 tesla-1 tesla-2 tesla-3 yoldas-1 yoldas-2 zeekr-1 zeekr-2 zeekr-3".split()
ids2 = "2793f5bc0a48900ada276c7181dba548 ad2ec7a9927e1a512b369a9b75f23946 0b549c913748dad153ebf50465debda8 d681986f6252563b98f973b1d0c4a609 f2ef137d76e7738fa8f0672b990eb095 c802be467809de53af5920ffd0ca551a 93e9d9e79deaeefc47cf9af02ceb415b 57c38e78ecae74c9b14d72ac42837b4a 6f25639484b4d9fa43218d22b4416115 e0192d3af5f0f6a5e7935b7068115a27 cc17fd2d1806d06d5778f66667dc1661 3773378e8a7d69712f211431713ac074 bebc88139c51c17e82c12a848bef2f50 7b5090149a5a1e191f48d5f03927b14f d572747ae8b42ed1ac719de18dc8fcc7 79a503cc8d9367fbe1493f3682c05810".split()
BLOB = dict(zip(names1 + names2, ids1 + ids2))
assert len(BLOB) == 33 and set(BLOB) == set(meta), set(meta) ^ set(BLOB)

INK = '#1D1D1B'; SUB = '#55554F'; LINE = '#BDBDB7'; FILL = '#E9E9E5'; BG = '#F3F3F1'; BLUE = '#1F4FD8'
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
button{{font:inherit;color:inherit;cursor:pointer}}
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

boards = {}; order = []; files = {}

def add(path, title, w, h, body, pg, x, y):
    files[path] = page(title, w, h, body)
    boards[path] = {"x": x, "y": y, "w": w, "h": h, "title": title, "page": pg}
    order.append(path)

# ---------- reference boards ----------
RW = 1400; PAD = 48; INNER = RW - 2 * PAD

def lines(text, cpl):
    return max(1, math.ceil(len(text) / cpl))

def ref_board(kind, name, metaline, src_label, src_url, imgs, cols):
    """cols: list of (heading, [bullets])"""
    h = PAD + 22 + 8 + 56 + 10 + 26 + 28
    parts = []
    parts.append(f'<div style="font-size: 14px; font-weight: 600; letter-spacing: 0.04em; text-transform: uppercase; color: {SUB}">{kind}</div>')
    parts.append(f'<h1 style="margin: 8px 0 10px; font-size: 44px; line-height: 56px; font-weight: 700">{name}</h1>')
    parts.append(f'<div style="font-size: 17px; line-height: 26px; color: {SUB}; margin-bottom: 28px">{metaline} · <a href="{src_url}">{src_label}</a></div>')
    # images
    first = imgs[0]
    w0, h0 = meta[first[0]]
    ih = round(INNER * h0 / w0)
    parts.append(f'<img src="/_blob/{BLOB[first[0]]}" alt="{first[1]}" style="display: block; width: {INNER}px; height: {ih}px; object-fit: cover; border: 1px solid {LINE}; border-radius: 8px">')
    h += ih + 2
    rest = imgs[1:]
    if rest:
        cw = (INNER - 16) // 2
        cells = []; rowh = 0
        for k, alt in rest:
            w1, h1 = meta[k]
            ch = round(cw * h1 / w1)
            cells.append((k, alt, ch))
        parts.append(f'<div style="display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 16px; margin-top: 16px; align-items: start">')
        for k, alt, ch in cells:
            parts.append(f'<img src="/_blob/{BLOB[k]}" alt="{alt}" style="display: block; width: 100%; height: {ch}px; object-fit: cover; border: 1px solid {LINE}; border-radius: 8px">')
        parts.append('</div>')
        nrows = math.ceil(len(cells) / 2)
        for r in range(nrows):
            rowh = max(c[2] for c in cells[r * 2:r * 2 + 2])
            h += 16 + rowh + 2
    # text columns
    n = len(cols)
    colw = (INNER - 32 * (n - 1)) / n
    cpl = int(colw / 9.4)
    parts.append(f'<div style="display: grid; grid-template-columns: repeat({n}, minmax(0, 1fr)); gap: 32px; margin-top: 32px; align-items: start">')
    maxc = 0
    for head, bullets in cols:
        ch = 30 + 10
        parts.append('<div>')
        parts.append(f'<h2 style="margin: 0 0 10px; font-size: 20px; line-height: 30px; font-weight: 600">{head}</h2>')
        parts.append(f'<ul style="font-size: 17px; line-height: 26px; color: {INK}">')
        for b in bullets:
            parts.append(f'<li style="margin-bottom: 8px">{b}</li>')
            ch += lines(b, cpl - 3) * 26 + 8
        parts.append('</ul></div>')
        maxc = max(maxc, ch)
    parts.append('</div>')
    h += 32 + maxc + PAD + 28
    body = f'<div style="width: {RW}px; height: {h}px; box-sizing: border-box; padding: {PAD}px; background: #FFFFFF">\n' + '\n'.join(parts) + '\n</div>'
    return h, body

L = 'refs-launcher'; C = 'refs-cluster'; K = 'concept'

launcher_refs = [
 ('Ref-Tesla', 'Заводская система', 'Tesla v11', 'Model 3 / Y, 15,4″', 'Not a Tesla App', 'https://www.notateslaapp.com/news/663/first-look-at-teslas-new-v11-ui',
  [('tesla-1', 'Tesla v11: визуализация машины слева, приложение справа, нижняя панель'), ('tesla-2', 'Tesla v11: меню управления машиной'), ('tesla-3', 'Tesla v11: всплывающая панель быстрых действий над иконкой машины')],
  [('Раскладка', ['Слева около 39 % ширины: визуализация и состояние машины. Справа около 61 %: карта или приложение.', 'Нижняя панель около 10 % высоты: машина, температура водителя, свои приложения, недавние, температура пассажира, громкость.', 'Над иконкой машины открывается вертикальная панель быстрых действий.']),
   ('Берём', ['Температура как самая крупная цифра панели, стрелки по бокам.', 'Правка панели долгим нажатием и перетаскиванием.', 'Один акцентный цвет для активного состояния.']),
   ('Не повторяем', ['Индикаторы Wi-Fi и Bluetooth скрыты в обычном режиме.', 'Дворники, обогревы и карточки убраны с панели в меню.', 'Разнородные цветные иконки приложений.'])]),
 ('Ref-Rivian', 'Заводская система', 'RivianOS 2', 'R2 и R1, 15,6″', 'RivianTrackr', 'https://riviantrackr.com/news/r2-ui-preview-shows-rivians-next-gen-design/',
  [('rivian-1', 'RivianOS 2: настройки, вертикальная панель слева, нижняя панель с климатом'), ('rivian-2', 'RivianOS 2: панель машины слева и музыка справа'), ('rivian-3', 'RivianOS 2: навигация с карточками манёвров поверх карты')],
  [('Раскладка', ['Слева вертикальная панель-«пилюля», около 5 % ширины: профиль, время, сигнал, ассистент, уведомления, настройки, замок.', 'Содержимое вставлено карточкой со скруглёнными углами на чёрном фоне.', 'Нижняя панель около 9 %: климат по углам, приложения в центре, активное отмечено чертой.']),
   ('Берём', ['Вертикальная панель вместо верхней строки: основа варианта Б.', 'Обогревы стёкол и сиденья рядом с температурой, без меню.', 'Панели и плеер переносятся на сторону водителя.']),
   ('Не повторяем', ['До обновления скорость вентилятора была только в меню климата.'])]),
 ('Ref-Zeekr', 'Заводская система', 'Zeekr OS 6', 'Zeekr 7X, 16″', 'обзор xchuxing', 'https://www.xchuxing.com/article/136333',
  [('zeekr-1', 'Zeekr OS 6: рабочий стол с машиной, подписаны верхняя строка, левая колонка и нижний док'), ('zeekr-2', 'Zeekr OS 6: рабочий стол с картой, слева колонка карточек'), ('zeekr-3', 'Zeekr OS 6: зона частых действий у левого края')],
  [('Раскладка', ['Верхняя строка около 6 %: профиль, запас хода, замок, охрана; ассистент по центру; связь и время справа.', 'Левая колонка около 5 %: пять настраиваемых кнопок управления машиной.', 'Нижний док около 8 %, климат в центре. На столе с картой слева колонка карточек шириной около 30 %.']),
   ('Берём', ['Колонка карточек у водителя: состояние сверху, медиа снизу.', 'До карты, температуры, медиа и заряда одно касание.', 'Частые действия у края со стороны водителя.']),
   ('Не повторяем', ['Док не редактируется.', 'Состав карточек нельзя менять, только порядок.'])]),
 ('Ref-Kim', 'Лаунчер для DiLink · закрытый', 'Kim Launcher', 'DiLink 3–5, Song Plus EV в списке моделей', 'kimlauncher.pro', 'https://kimlauncher.pro/',
  [('kim-1', 'Kim Launcher: домашний экран, слева карточки состояния и медиа, в центре сцена с машиной'), ('kim-2', 'Kim Launcher: светлая тема с картой'), ('kim-3', 'Kim Launcher: виджеты управления окнами, климатом, сиденьями, багажником')],
  [('Раскладка', ['Верхняя строка около 8 %. Левая колонка около 25 %: состояние, медиа, ряд ярлыков с кнопкой «Добавить».', 'Основная область: сцена с машиной или карта, под ней переключатель режимов.', 'Нижняя панель около 8 %: назад, домой, температуры со стрелками, деление экрана, приложения.']),
   ('Берём', ['Анатомия карточки состояния: главное число, запас хода, заряд с полосой, шины сеткой 2×2.', 'Неизвестное состояние подписано словами.', 'Ряд ярлыков сразу под карточками.']),
   ('Не повторяем', ['Трёхмерная сцена в основной области.', 'Полупрозрачные карточки с размытием.'])]),
 ('Ref-Yoldas', 'Лаунчер для DiLink · закрытый', 'yoldas', 'DiLink 3–5', 'репозиторий yoldas', 'https://github.com/yoldas-io/yoldas',
  [('yoldas-1', 'yoldas: домашний экран, запас хода крупным числом, машина в центре, полосы виджетов снизу'), ('yoldas-2', 'yoldas: редактор домашнего экрана с сеткой и размерами виджетов')],
  [('Раскладка', ['Запас хода самым крупным числом без подложки, под ним полоса заряда и строка единиц.', 'Показатели верхней строки идут подряд без контейнеров. Давление в шинах подписано у колёс.', 'Редактор: сетка, размеры от 1×1 до 4×2, три стиля виджета, вкладки стоянка, движение, зарядка.']),
   ('Берём', ['Главное число виджета без подложки.', 'Климат единым блоком в нижней панели.', 'Раскладки по состоянию машины: после первой версии.']),
   ('Не повторяем', ['Трёхмерная машина как основа экрана.', 'Свободная сетка в первой версии.'])]),
 ('Ref-BYD-Split', 'Лаунчер для DiLink · Apache-2.0', 'BYD-Split', 'Song L DM-i, DiLink 5, Android 12', 'репозиторий BYD-Split', 'https://github.com/hix83/BYD-Split',
  [('bydsplit-3', 'BYD-Split: панель машины слева и страница климата справа'), ('bydsplit-1', 'BYD-Split: библиотека кнопок и виджетов для нижней панели'), ('bydsplit-2', 'BYD-Split: два встроенных приложения в демо-режиме')],
  [('Раскладка', ['Панель машины занимает треть, встроенное приложение две трети. Приложение живёт на виртуальном дисплее.', 'Нижняя панель от 2 до 20 кнопок, собирается из библиотеки.', 'Климат и сиденья открываются внутри лаунчера поверх приложения.']),
   ('Берём', ['Механику встроенного окна и передачи касаний.', 'Библиотеку кнопок для нижней панели.', 'Мгновенный отклик с подтверждением от машины.']),
   ('Не повторяем', ['Одно встроенное приложение: нам нужны два.', 'Не является домашним экраном.'])]),
 ('Ref-BYDMate', 'Приложение для DiLink · GPL-3.0', 'BYDMate', 'Leopard 3, DiLink 5.0', 'репозиторий BYDMate', 'https://github.com/AndyShaman/BYDMate',
  [('bydmate-1', 'BYDMate: Яндекс Музыка на трети экрана и навигатор на двух третях, внизу штатная панель DiLink')],
  [('Раскладка', ['Деление 1/3 + 2/3 средствами прошивки или freeform-окнами.', 'Внизу видна штатная панель DiLink: домой, назад, сиденье, температуры со стрелками, приложения, рециркуляция, вентилятор, обогрев.']),
   ('Берём', ['Пропорцию 1/3 + 2/3 как пресет по умолчанию.', 'Штатную панель как ориентир привычек водителя.', 'Телематический слой: основа работы с данными машины.']),
   ('Не повторяем', ['Работа поверх штатного экрана вместо домашнего.'])]),
 ('Ref-ESMER', 'Лаунчер для DiLink · MIT', 'ESMER-UI', 'DiLink 3.0, Android 10', 'репозиторий ESMER-UI', 'https://github.com/akyuznet/ESMER-UI',
  [('esmer-1', 'ESMER-UI: домашний экран с сеткой приложений, строкой показателей и нижней панелью климата'), ('esmer-3', 'ESMER-UI: режим правки домашнего экрана'), ('esmer-2', 'ESMER-UI: выбор стандартного виджета Android')],
  [('Раскладка', ['Верхняя строка с показателями машины: передача, скорость, шины, запас хода, температуры.', 'Сетка со свободным размещением, справа колонка ярлыков.', 'Нижняя панель климата. Всего до четырёх своих баров.']),
   ('Берём', ['Стандартные виджеты Android через AppWidgetHost.', 'Режим правки с подсказкой в верхней строке.']),
   ('Не повторяем', ['Высокая плотность мелких значков в барах.'])]),
 ('Ref-SharkOS', 'Лаунчер для DiLink · GPL-3.0', 'SharkOS-CE', 'Shark 6, DiLink 5.0, Android 11', 'репозиторий SharkOS-CE', 'https://github.com/xopticghostx/SharkOS-CE',
  [('shark-1', 'SharkOS-CE: домашний экран с карточками машины, климата, медиа и карты'), ('shark-2', 'SharkOS-CE: быстрые переключатели'), ('shark-3', 'SharkOS-CE: экран климата с пресетами')],
  [('Раскладка', ['Слева узкая вертикальная навигация. Основная область из карточек: машина, климат, медиа, карта.', 'Внизу видна штатная панель DiLink 5.0: деление, приложения, обогрев, температуры, обдув, вентилятор, машина, домой, назад.']),
   ('Берём', ['Вид штатной панели DiLink 5.0: её учитывает вариант Б.', 'Запись с проверкой чтением.', 'Пресеты климата: после первой версии.']),
   ('Не повторяем', ['Мелкий текст в плотных карточках.'])]),
 ('Ref-Pano-SongDesk', 'Лаунчеры для DiLink', 'Pano и SongDesk', 'DiLink 3.0', 'репозиторий Pano', 'https://github.com/batuhankul61-hub/Pano',
  [('pano-1', 'Pano: колонка машины слева, карта в основной области, нижняя панель с температурами'), ('pano-2', 'Pano: лист климата'), ('songdesk-1', 'SongDesk: домашний экран со строкой статуса, сценариями и сеткой приложений')],
  [('Раскладка', ['Pano: слева колонка машины (передача, скорость, запас хода), карта во всю основную область.', 'Pano: в нижней панели температуры по краям, приложения в центре.', 'SongDesk: строка статуса с погодой, ряд быстрых сценариев, сетка приложений, док.']),
   ('Берём', ['Климат отдельным листом поверх рабочего стола (Pano).', 'Скорость и передачу крупно в колонке водителя как вариант виджета.']),
   ('Не повторяем', ['Быстрые сценарии: за рамками первой версии.'])]),
]

cluster_refs = [
 ('Ref-Cluster-Yoldas', 'Своя приборка целиком', 'yoldas · приборка', 'экран 1280×480', 'репозиторий yoldas', 'https://github.com/yoldas-io/yoldas',
  [('cl-yoldas-1', 'yoldas: приборка со скоростью в центре, шкалами-крыльями и строкой манёвра')],
  [('Раскладка', ['В центре скорость самым крупным кеглем, над ней строка следующего манёвра.', 'Слева шкала скорости, справа шкала мощности и рекуперации.', 'По нижнему краю: запас хода, время, передача, режим, температура.']),
   ('Берём', ['Чёрный фон и один акцентный цвет.', 'Манёвр как главный элемент после скорости.']),
   ('Не повторяем', ['Свои шкалы и скорость: в план не входят.', 'Около десяти значений одновременно.'])]),
 ('Ref-Cluster-Kim', 'Своя приборка целиком', 'Kim Launcher · Custom IC', 'платная функция', 'kimlauncher.pro', 'https://kimlauncher.pro/',
  [('cl-kim-1', 'Kim Launcher: тема приборки Aurora Blue с двумя круглыми приборами'), ('cl-kim-2', 'Kim Launcher: тема приборки Carbon GT')],
  [('Раскладка', ['Два круглых прибора: скорость слева, мощность мотора справа. Между ними сцена с машиной.', 'Сверху время, трек, передача и режим. Под ними чипы: режим, климат, запас хода.']),
   ('Берём', ['Чипы для второстепенных показателей.', 'Явное действие возврата: «Restore OEM IC».']),
   ('Не повторяем', ['Замену штатной приборки целиком.'])]),
 ('Ref-Cluster-BYDMate', 'Окно в штатной приборке', 'BYDMate · проекция', 'Sea Lion 07', 'репозиторий BYDMate', 'https://github.com/AndyShaman/BYDMate',
  [('cl-bydmate-1', 'BYDMate: навигатор в правой трети штатной приборки Sea Lion 07'), ('cl-bydmate-2', 'BYDMate: пять ползунков окна на приборке')],
  [('Раскладка', ['Штатная приборка остаётся целиком: скорость, передача, давление в шинах, заряд.', 'Навигатор занимает зону проекции, здесь это правая треть.', 'Окно подгоняется пятью ползунками: ширина, высота, два сдвига, масштаб.']),
   ('Берём', ['Это согласованный объём Этапа 4: навигатор в зоне проекции.', 'Пять параметров окна и применение на лету.', 'Трек и обложку в штатной музыкальной карточке.']),
   ('Не повторяем', ['Запуск окна напрямую на дисплее приборки, пока работает зеркалирование.'])]),
 ('Ref-Cluster-ESMER', 'Проекция приложения', 'ESMER-UI · проекция', 'DiLink 3.0', 'репозиторий ESMER-UI', 'https://github.com/akyuznet/ESMER-UI',
  [('cl-esmer-1', 'ESMER-UI: настройки проекции на приборку с зеркалом приложения на основном экране')],
  [('Раскладка', ['Настройка: какое приложение на приборке, кнопки «повторить» и «остановить».', 'На основном экране показано зеркало проекции, им управляют касанием.']),
   ('Берём', ['Понятное состояние проекции и кнопку остановки на основном экране.']),
   ('Не повторяем', ['Зеркало с управлением: за рамками Этапа 4.'])]),
]

def place_refs(refs, pg, ncols, gap=460):
    x0 = 0; y = 0; rowh = 0
    for i, r in enumerate(refs):
        key, kind, name, metaline, sl, su, imgs, cols = r
        h, body = ref_board(kind, name, metaline, sl, su, imgs, cols)
        col = i % ncols
        if col == 0 and i > 0:
            y += rowh + gap; rowh = 0
        add(f'{key}.dc.html', name, RW, h, body, pg, x0 + col * (RW + 80), y)
        rowh = max(rowh, h)
    return y + rowh

# ---------- concept wireframes ----------
B = f'border: 1px solid {LINE}; border-radius: 10px; background: {FILL}; box-sizing: border-box;'
BTN = f'border: 1px solid #8E8E88; border-radius: 8px; background: #FFFFFF; height: 44px; min-width: 44px; padding: 0 12px; font-size: 13px; line-height: 16px; box-sizing: border-box;'
LAB = f'font-size: 12px; line-height: 16px; font-weight: 600; letter-spacing: 0.04em; text-transform: uppercase; color: {SUB};'
NOTE = f'font-size: 12px; line-height: 16px; color: {BLUE};'

def statusbar():
    return f'''<div style="height: 56px; flex: none; display: flex; align-items: center; justify-content: space-between; padding: 0 20px; border-bottom: 1px solid {LINE}; background: #FFFFFF">
<div style="display: flex; align-items: baseline; gap: 12px"><span style="font-size: 22px; font-weight: 600">09:41</span><span style="font-size: 13px; color: {SUB}">вт, 29 дек</span></div>
<div style="display: flex; align-items: center; gap: 12px"><span style="font-size: 13px; color: {SUB}">LTE · интернет есть</span><button type="button" style="{BTN}">Wi-Fi</button><button type="button" style="{BTN}">Bluetooth</button></div>
<div style="display: flex; align-items: baseline; gap: 16px"><span style="font-size: 18px; font-weight: 600">62 %</span><span style="font-size: 18px; font-weight: 600">−4 °C</span></div>
</div>'''

def navbar():
    sc = ''.join(f'<button type="button" aria-label="Ярлык {i}" style="width: 52px; height: 52px; border: 1px solid #8E8E88; border-radius: 12px; background: #FFFFFF; font-size: 12px; color: {SUB}">{i}</button>' for i in range(1, 7))
    return f'''<div style="height: 80px; flex: none; display: flex; align-items: center; justify-content: space-between; padding: 0 20px; border-top: 1px solid {LINE}; background: #FFFFFF">
<div style="display: flex; align-items: center; gap: 8px"><button type="button" aria-label="Температура ниже" style="{BTN}">‹</button><span style="font-size: 28px; font-weight: 600; width: 64px; text-align: center">22°</span><button type="button" aria-label="Температура выше" style="{BTN}">›</button><span style="width: 8px"></span><button type="button" style="{BTN}">A/C</button><button type="button" style="{BTN}">Рецирк.</button><button type="button" style="{BTN}">Лобовое</button><button type="button" style="{BTN}">Заднее</button></div>
<div style="display: flex; align-items: center; gap: 10px">{sc}</div>
<div style="display: flex; align-items: center; gap: 8px"><button type="button" style="{BTN}">Приложения</button><button type="button" style="{BTN}">Домой</button></div>
</div>'''

def w_telemetry(h):
    return f'''<div style="{B} height: {h}px; flex: none; padding: 12px; display: flex; flex-direction: column; gap: 6px">
<div style="{LAB}">Телеметрия</div>
<div style="display: flex; align-items: baseline; gap: 12px"><span style="font-size: 34px; line-height: 40px; font-weight: 700">62 %</span><span style="font-size: 18px; font-weight: 600">248 км</span></div>
<div style="height: 4px; background: #FFFFFF; border: 1px solid {LINE}; border-radius: 2px"><div style="width: 62%; height: 100%; background: #8E8E88"></div></div>
<div style="display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 4px 12px; font-size: 13px; line-height: 18px"><span>ПЛ 2,4 бар</span><span>ПП 2,4 бар</span><span>ЗЛ 2,3 бар</span><span>ЗП 2,3 бар</span></div>
<div style="font-size: 13px; line-height: 18px; color: {SUB}">Двери и багажник закрыты</div>
</div>'''

def w_media(h):
    return f'''<div style="{B} height: {h}px; flex: none; padding: 12px; display: flex; flex-direction: column; gap: 8px">
<div style="display: flex; gap: 12px; align-items: center"><div style="width: 56px; height: 56px; flex: none; border: 1px solid #8E8E88; border-radius: 6px; background: #FFFFFF; font-size: 11px; color: {SUB}; display: flex; align-items: center; justify-content: center">обложка</div><div style="min-width: 0"><div style="font-size: 15px; line-height: 20px; font-weight: 600">Название трека</div><div style="font-size: 13px; line-height: 18px; color: {SUB}">Исполнитель</div></div></div>
<div style="display: flex; gap: 8px"><button type="button" aria-label="Предыдущий трек" style="{BTN} height: 40px; flex: 1">‹‹</button><button type="button" aria-label="Пауза" style="{BTN} height: 40px; flex: 1">II</button><button type="button" aria-label="Следующий трек" style="{BTN} height: 40px; flex: 1">››</button></div>
</div>'''

def chip(t):
    return f'<span style="border: 1px solid #8E8E88; border-radius: 6px; background: #FFFFFF; padding: 1px 6px; font-size: 12px; line-height: 16px; white-space: nowrap">{t}</span>'

def w_stations(h):
    rows = [('Станция 1', 'GB/T DC 120', 'свободен'), ('Станция 2', 'GB/T DC 60', 'занят'), ('Станция 3', 'CCS 150', 'не в сети')]
    r = ''.join(f'<div style="display: flex; align-items: center; justify-content: space-between; gap: 6px; height: 32px"><span style="font-size: 13px; font-weight: 600; white-space: nowrap">{a}</span><span style="display: flex; gap: 4px">{chip(b)}{chip(c)}</span></div>' for a, b, c in rows)
    return f'''<div style="{B} height: {h}px; flex: none; padding: 12px; display: flex; flex-direction: column; gap: 2px">
<div style="display: flex; justify-content: space-between"><span style="{LAB}">Зарядные станции</span><span style="font-size: 12px; color: {SUB}">1 мин</span></div>
{r}
</div>'''

def w_weather():
    return f'''<div style="{B} flex: 1; min-height: 0; padding: 0 12px; display: flex; align-items: center; justify-content: space-between">
<span style="{LAB}">Погода</span><span style="font-size: 20px; font-weight: 600">−4°</span><span style="font-size: 13px; color: {SUB}">снег</span>
</div>'''

def rail(w, a=190, b=132, c=146):
    return f'''<div style="width: {w}px; flex: none; display: flex; flex-direction: column; gap: 12px">
{w_telemetry(a)}
{w_media(b)}
{w_stations(c)}
{w_weather()}
</div>'''

def slot(name, app, size, flex, full=True, extra=''):
    if full:
        ctl = ''.join(f'<button type="button" style="{BTN} height: 32px; min-width: 0; padding: 0 8px; font-size: 12px">{t}</button>' for t in ['Назад', 'Перезапуск', 'Сменить', 'Развернуть', 'В систему'])
    else:
        ctl = f'<button type="button" style="{BTN} height: 32px; min-width: 0; padding: 0 8px; font-size: 12px">Назад</button><button type="button" aria-label="Ещё действия" style="{BTN} height: 32px; min-width: 32px; padding: 0 8px; font-size: 12px">···</button>'
    return f'''<div style="flex: {flex}; min-width: 0; display: flex; flex-direction: column; border: 1.5px dashed #8E8E88; border-radius: 12px; background: #FAFAF8; overflow: hidden">
<div style="height: 44px; flex: none; display: flex; align-items: center; justify-content: space-between; gap: 8px; padding: 0 10px; border-bottom: 1px solid {LINE}; background: #FFFFFF"><span style="font-size: 13px; font-weight: 600; white-space: nowrap">{name} · {app}</span><span style="display: flex; gap: 4px">{ctl}</span></div>
<div style="flex: 1; display: flex; flex-direction: column; align-items: center; justify-content: center; gap: 6px; text-align: center; padding: 12px"><div style="font-size: 18px; font-weight: 600">Окно приложения</div><div style="font-size: 13px; color: {SUB}">виртуальный дисплей · {size}</div>{extra}</div>
</div>'''

HANDLE = f'<div aria-hidden="true" style="width: 4px; flex: none; align-self: center; height: 72px; border-radius: 2px; background: #8E8E88"></div>'

def frame(inner, w=1280, h=720):
    return f'<div style="width: {w}px; height: {h}px; box-sizing: border-box; display: flex; flex-direction: column; background: {BG}; font-size: 14px">\n{inner}\n</div>'

# C1 variant A
c1 = frame(statusbar() + f'''
<div style="flex: 1; min-height: 0; display: flex; gap: 12px; padding: 12px">
{rail(296)}
{slot('Слот A', 'навигатор', '613 × 516 dp', 2, True, f'<div style="{NOTE}">пресеты 2:1 · 1:2 · 1:1, граница прилипает</div>')}
{HANDLE}
{slot('Слот B', 'плеер', '307 × 516 dp', 1, False, f'<div style="{NOTE}">узкий слот: действия в меню</div>')}
</div>
''' + navbar())

# C2 variant B
def stock(label, h):
    return f'<div style="height: {h}px; flex: none; display: flex; align-items: center; justify-content: center; background: #D2D2CC; border-top: 1px solid #A9A9A3; border-bottom: 1px solid #A9A9A3; font-size: 13px; color: {INK}">{label}</div>'

sideshort = ''.join(f'<button type="button" aria-label="Ярлык {i}" style="width: 52px; height: 48px; border: 1px solid #8E8E88; border-radius: 12px; background: #FFFFFF; font-size: 12px; color: {SUB}">{i}</button>' for i in range(1, 4))
sidepanel = f'''<div style="width: 96px; flex: none; display: flex; flex-direction: column; align-items: center; gap: 8px; padding: 12px 0; border: 1px solid {LINE}; border-radius: 16px; background: #FFFFFF; box-sizing: border-box">
<div style="font-size: 20px; font-weight: 600">09:41</div><div style="font-size: 12px; color: {SUB}">29 дек</div>
<div style="font-size: 12px; color: {SUB}">LTE</div>
<button type="button" style="{BTN} width: 76px; padding: 0">Wi-Fi</button><button type="button" style="{BTN} width: 76px; padding: 0; font-size: 12px">Bluetooth</button>
<div style="font-size: 16px; font-weight: 600; margin-top: 4px">62 %</div><div style="font-size: 16px; font-weight: 600">−4 °C</div>
<div style="flex: 1"></div>
{sideshort}
<button type="button" style="{BTN} width: 76px; padding: 0">Все</button><button type="button" style="{BTN} width: 76px; padding: 0">Домой</button>
</div>'''
c2 = frame(stock('Штатная полоса DiLink · 56 dp · не скрылась', 56) + f'''
<div style="flex: 1; min-height: 0; display: flex; gap: 12px; padding: 12px">
{sidepanel}
{rail(280, 190, 132, 146)}
{slot('Слот A', 'навигатор', '557 × 532 dp', 2, True, f'<div style="{NOTE}">климат остаётся штатной панели</div>')}
{HANDLE}
{slot('Слот B', 'плеер', '279 × 532 dp', 1, False)}
</div>
''' + stock('Штатная панель климата DiLink · 64 dp · не скрылась', 64))

# C3 fullscreen slot
c3 = frame(statusbar() + f'''
<div style="flex: 1; min-height: 0; display: flex; gap: 12px; padding: 12px">
<button type="button" style="width: 44px; flex: none; border: 1px solid #8E8E88; border-radius: 12px; background: #FFFFFF; font-size: 12px; line-height: 16px; padding: 0; writing-mode: vertical-rl">Виджеты</button>
<div style="flex: 1; min-width: 0; display: flex; flex-direction: column; border: 1.5px dashed #8E8E88; border-radius: 12px; background: #FAFAF8; overflow: hidden">
<div style="height: 44px; flex: none; display: flex; align-items: center; justify-content: space-between; gap: 8px; padding: 0 10px; border-bottom: 1px solid {LINE}; background: #FFFFFF"><span style="font-size: 13px; font-weight: 600">Слот A · навигатор · на весь экран</span><span style="display: flex; gap: 4px; align-items: center"><span style="font-size: 12px; color: {SUB}; margin-right: 8px">Слот B свёрнут: плеер продолжает играть</span><button type="button" style="{BTN} height: 32px; min-width: 0; padding: 0 8px; font-size: 12px">Назад</button><button type="button" style="{BTN} height: 32px; min-width: 0; padding: 0 8px; font-size: 12px">Свернуть</button><button type="button" style="{BTN} height: 32px; min-width: 0; padding: 0 8px; font-size: 12px">В систему</button></span></div>
<div style="flex: 1; display: flex; flex-direction: column; align-items: center; justify-content: center; gap: 6px"><div style="font-size: 18px; font-weight: 600">Окно приложения</div><div style="font-size: 13px; color: {SUB}">виртуальный дисплей меняет размер · 1200 × 516 dp · приложение не перезапускается</div><div style="{NOTE}">тап по виджету или бару не сбрасывает полноэкранный режим</div></div>
</div>
</div>
''' + navbar())

# C4 app drawer + shortcut menu
tiles = ''.join(f'<div style="display: flex; flex-direction: column; align-items: center; gap: 8px"><div style="width: 72px; height: 72px; border: 1px solid #8E8E88; border-radius: 16px; background: #FFFFFF"></div><span style="font-size: 13px; line-height: 16px">Приложение {i}</span></div>' for i in range(1, 22))
menu_items = ''.join(f'<button type="button" style="display: block; width: 100%; height: 44px; text-align: left; padding: 0 14px; border: 0; border-bottom: 1px solid {LINE}; background: #FFFFFF; font-size: 14px">{t}</button>' for t in ['Переименовать', 'Своя картинка (PNG, WebP, SVG)', 'Иконка из icon pack', 'Монохромный режим', 'В слот A', 'В слот B'])
c4 = frame(statusbar() + f'''
<div style="flex: 1; min-height: 0; display: flex; gap: 24px; padding: 20px 24px">
<div style="flex: 1; min-width: 0; display: flex; flex-direction: column; gap: 16px">
<div style="display: flex; align-items: center; gap: 12px"><label for="q" style="{LAB}">Все приложения</label><input id="q" type="search" placeholder="Поиск" style="flex: 1; height: 44px; border: 1px solid #8E8E88; border-radius: 10px; padding: 0 14px; font: inherit; background: #FFFFFF"><button type="button" style="{BTN}">Закрыть</button></div>
<div style="display: grid; grid-template-columns: repeat(7, minmax(0, 1fr)); gap: 22px 8px">{tiles}</div>
</div>
<div style="width: 300px; flex: none; display: flex; flex-direction: column; gap: 8px">
<div style="{LAB}">Меню ярлыка · долгое нажатие</div>
<div style="border: 1px solid #8E8E88; border-radius: 12px; overflow: hidden; background: #FFFFFF">{menu_items}<button type="button" style="display: block; width: 100%; height: 44px; text-align: left; padding: 0 14px; border: 0; background: #FFFFFF; font-size: 14px">Сбросить к системной</button></div>
<div style="{NOTE}">картинка копируется во внутреннее хранилище, ссылка на файл не хранится</div>
</div>
</div>
''' + navbar())

# C5 bars anatomy
def zone(title, items, flex, note):
    ch = ''.join(chip(i) for i in items)
    return f'<div style="flex: {flex}; min-width: 0; border: 1.5px dashed {BLUE}; border-radius: 10px; padding: 12px; display: flex; flex-direction: column; gap: 8px"><div style="font-size: 15px; font-weight: 600">{title}</div><div style="display: flex; flex-wrap: wrap; gap: 6px">{ch}</div><div style="{NOTE}">{note}</div></div>'

c5 = f'''<div style="width: 1280px; height: 520px; box-sizing: border-box; padding: 32px; display: flex; flex-direction: column; gap: 20px; background: #FFFFFF; font-size: 14px">
<div><h1 style="margin: 0; font-size: 24px; line-height: 32px; font-weight: 700">Статус-бар · 56 dp</h1><div style="font-size: 14px; color: {SUB}">Только чтение, кроме двух тогглов связи. Состояние приходит из системы, а не из нажатия.</div></div>
<div style="display: flex; gap: 12px">
{zone('Время', ['часы 24 ч', 'дата'], 1, 'слева')}
{zone('Связь', ['тип сети', 'интернет есть / нет', 'Wi-Fi: тоггл', 'Bluetooth: тоггл'], 2, 'тоггл: выкл · ожидание до 5 с · вкл · недоступно')}
{zone('Машина', ['заряд, %', 't° за бортом'], 1, 'справа, из VehicleDataRepository')}
</div>
<div style="margin-top: 8px"><h1 style="margin: 0; font-size: 24px; line-height: 32px; font-weight: 700">Навбар · 80 dp</h1><div style="font-size: 14px; color: {SUB}">Сторона климата зеркалится настройкой «сторона водителя».</div></div>
<div style="display: flex; gap: 12px">
{zone('Климат', ['‹ 22° ›', 'A/C', 'рециркуляция', 'обдув лобового', 'обогрев заднего'], 2, 'у водителя · тап по цифре открывает штатный климат')}
{zone('Ярлыки', ['до 6 ярлыков', 'своя иконка', 'монохром'], 1.5, 'долгое нажатие: меню · перетаскивание: порядок')}
{zone('Система', ['все приложения', 'домой'], 1, 'у дальнего края')}
</div>
</div>'''

# C6 widgets anatomy
def wcol(card, title, rows):
    li = ''.join(f'<li style="margin-bottom: 4px">{r}</li>' for r in rows)
    return f'<div style="display: flex; flex-direction: column; gap: 12px; min-width: 0"><div style="height: 200px; display: flex; flex-direction: column">{card}</div><div style="font-size: 15px; font-weight: 600">{title}</div><ul style="font-size: 13px; line-height: 18px; color: {INK}; padding-left: 16px">{li}</ul></div>'

appw = f'<div style="flex: 1; border: 1.5px dashed #8E8E88; border-radius: 10px; background: #FAFAF8; display: flex; align-items: center; justify-content: center; text-align: center; font-size: 13px; color: {SUB}; padding: 12px">виджет стороннего приложения</div>'
wth = f'''<div style="{B} flex: 1; padding: 12px; display: flex; flex-direction: column; gap: 6px"><div style="{LAB}">Погода</div><div style="font-size: 34px; line-height: 40px; font-weight: 700">−4°</div><div style="font-size: 13px; color: {SUB}">снег · ветер 5 м/с</div><div style="font-size: 13px; color: {SUB}">днём −2° · ночью −9°</div></div>'''
c6 = f'''<div style="width: 1280px; height: 560px; box-sizing: border-box; padding: 32px; display: flex; flex-direction: column; gap: 20px; background: #FFFFFF; font-size: 14px">
<div><h1 style="margin: 0; font-size: 24px; line-height: 32px; font-weight: 700">Колонка виджетов</h1><div style="font-size: 14px; color: {SUB}">Набор фиксированный, порядок меняется долгим нажатием. Колонка сворачивается.</div></div>
<div style="display: grid; grid-template-columns: repeat(5, minmax(0, 1fr)); gap: 20px">
{wcol(w_telemetry(200), 'Телеметрия', ['главное число без подложки', 'шины сеткой 2×2', 'открытая дверь названа словами', 'тап: штатное приложение машины'])}
{wcol(w_media(132), 'Медиа', ['активная медиасессия', 'три кнопки', 'тап по обложке: плеер', 'нет сессии: пустое состояние'])}
{wcol(w_stations(146), 'Зарядные станции', ['3–5 избранных', 'бейдж: тип, мощность, статус', 'обновление раз в 60 с и по тапу', 'тап: маршрут или приложение оператора'])}
{wcol(wth, 'Погода', ['Open-Meteo по координатам', 'кеш 30 минут', 'тап: обновить'])}
{wcol(appw, 'Стандартный виджет', ['один слот AppWidgetHost', 'долгое нажатие: заменить, убрать'])}
</div>
</div>'''

# C7 states
def mini(title, body, note):
    return f'<div style="display: flex; flex-direction: column; gap: 8px; min-width: 0"><div style="height: 150px; border: 1.5px dashed #8E8E88; border-radius: 12px; background: #FAFAF8; display: flex; flex-direction: column; align-items: center; justify-content: center; gap: 8px; text-align: center; padding: 10px; box-sizing: border-box">{body}</div><div style="font-size: 15px; font-weight: 600">{title}</div><div style="{NOTE}">{note}</div></div>'

def tgl(label, style, note):
    return f'<div style="display: flex; flex-direction: column; gap: 8px"><button type="button" style="{BTN} width: 120px; {style}">{label}</button><div style="{NOTE}">{note}</div></div>'

c7 = f'''<div style="width: 1280px; height: 640px; box-sizing: border-box; padding: 32px; display: flex; flex-direction: column; gap: 16px; background: #FFFFFF; font-size: 14px">
<h1 style="margin: 0; font-size: 24px; line-height: 32px; font-weight: 700">Состояния</h1>
<div style="{LAB}">Слот приложения</div>
<div style="display: grid; grid-template-columns: repeat(5, minmax(0, 1fr)); gap: 16px">
{mini('Пусто', f'<button type="button" style="{BTN}">Выбрать приложение</button>', 'первый запуск или после сброса')}
{mini('Запуск', '<div style="font-size: 15px; font-weight: 600">Навигатор</div><div style="font-size: 13px">запускается…</div>', 'до первого кадра')}
{mini('Работает', '<div style="font-size: 15px; font-weight: 600">Окно приложения</div><div style="font-size: 13px">контролы по тапу на заголовок, скрываются через 4 с</div>', 'основное состояние')}
{mini('Потеряно', f'<div style="font-size: 13px">Приложение закрылось</div><button type="button" style="{BTN}">Повторить</button>', 'причина словами и одно действие')}
{mini('В системе', f'<div style="font-size: 13px">Открыто на весь экран или в штатном делении</div><button type="button" style="{BTN}">Вернуть в слот</button>', 'фолбэк для приложений, которые не работают в окне')}
</div>
<div style="{LAB} margin-top: 8px">Тоггл климата и связи</div>
<div style="display: flex; gap: 32px">
{tgl('A/C', '', 'выключено')}
{tgl('A/C …', 'border-style: dashed', 'ожидание подтверждения, до 2,5 с')}
{tgl('A/C', f'background: {INK}; color: #FFFFFF; border-color: {INK}', 'включено, значение из машины')}
{tgl('A/C', 'color: #6E6E68; background: #EDEDEA; border-color: #BDBDB7', 'недоступно: данные старше 5 с')}
</div>
<div style="{LAB} margin-top: 8px">Карточка виджета</div>
<div style="display: flex; gap: 12px">{chip('загрузка')}{chip('данные')}{chip('устарело: показано время последнего обновления')}{chip('ошибка: причина и «повторить»')}{chip('пусто: что сделать')}</div>
</div>'''

# C8/C9 cluster
def cl_zone(l, t, w, h, text, style):
    return f'<div style="position: absolute; left: {l}%; top: {t}%; width: {w}%; height: {h}%; box-sizing: border-box; display: flex; align-items: center; justify-content: center; text-align: center; padding: 8px; font-size: 13px; line-height: 18px; {style}">{text}</div>'

STK = f'background: #D2D2CC; border: 1px solid #A9A9A3; border-radius: 8px; color: {INK};'
c8 = f'''<div style="width: 1280px; height: 480px; box-sizing: border-box; position: relative; background: #1D1D1B">
{cl_zone(0, 0, 100, 100, '', 'border: 1.5px dashed #FFFFFF; background: #3A3A37;')}
<div style="position: absolute; left: 16px; top: 12px; font-size: 13px; color: #FFFFFF">Зона проекции во весь экран: навигатор из слота A</div>
{cl_zone(1.5, 16, 31, 59, 'Штатные показания<br>давление в шинах, ADAS', STK)}
{cl_zone(35, 2, 30, 12, 'Штатные: скорость · передача · лампы', STK)}
{cl_zone(67.5, 16, 31, 59, 'Штатные показания<br>режим, ограничение скорости', STK)}
{cl_zone(35, 16, 29, 59, 'Безопасная зона<br>35–64 % × 16–75 %<br>маркер машины и манёвр навигатора', f'border: 2px solid #9DB6FF; border-radius: 8px; color: #FFFFFF; background: #2A2A28;')}
{cl_zone(1.5, 79, 31, 18, 'Штатные: заряд · запас хода', STK)}
{cl_zone(35, 79, 29, 18, 'Штатная карточка музыки<br>трек и обложка из better', f'border: 2px solid #9DB6FF; border-radius: 8px; color: #FFFFFF; background: #2A2A28;')}
{cl_zone(67.5, 79, 31, 18, 'Штатные: пробег поездки', STK)}
</div>'''
c9 = f'''<div style="width: 1280px; height: 480px; box-sizing: border-box; position: relative; background: #1D1D1B">
{cl_zone(1.5, 3, 63, 72, 'Штатная приборка целиком<br>скорость, передача, лампы, давление в шинах, ADAS', STK)}
{cl_zone(1.5, 79, 31, 18, 'Штатные: заряд · запас хода', STK)}
{cl_zone(34, 79, 30.5, 18, 'Штатная карточка музыки<br>трек и обложка из better', f'border: 2px solid #9DB6FF; border-radius: 8px; color: #FFFFFF; background: #2A2A28;')}
{cl_zone(66.5, 4, 32, 92, 'Окно навигатора<br>ширина 32 % · высота 92 %<br>сдвиг 100 % / 6 % · масштаб 90 %<br>(значения Sea Lion 07, до замера)', f'border: 2px solid #9DB6FF; border-radius: 8px; color: #FFFFFF; background: #2A2A28;')}
</div>'''

# ---------- assemble ----------
ymax_l = place_refs(launcher_refs, L, 3)
ymax_c = place_refs(cluster_refs, C, 2, 120)

GX = 1360
add('Main.dc.html', 'Вариант А · движение', 1280, 720, c1, K, 0, 0)
add('Concept-B.dc.html', 'Вариант Б · штатные полосы остаются', 1280, 720, c2, K, GX, 0)
add('Concept-Fullscreen.dc.html', 'Слот на весь экран', 1280, 720, c3, K, GX * 2, 0)
add('Concept-Apps.dc.html', 'Список приложений и меню ярлыка', 1280, 720, c4, K, 0, 1160)
add('Concept-Bars.dc.html', 'Анатомия баров', 1280, 520, c5, K, GX, 1160)
add('Concept-Widgets.dc.html', 'Анатомия виджетов', 1280, 560, c6, K, GX * 2, 1160)
add('Concept-States.dc.html', 'Состояния', 1280, 640, c7, K, 0, 2320)
add('Concept-Cluster-Full.dc.html', 'Приборка · полный режим', 1280, 480, c8, K, GX, 2320)
add('Concept-Cluster-Small.dc.html', 'Приборка · малое окно', 1280, 480, c9, K, GX * 2, 2320)

# Main first in order
order.remove('Main.dc.html'); order.insert(0, 'Main.dc.html')

rw3 = 3 * RW + 2 * 80
def rowy(refs_keys):
    return boards[refs_keys + '.dc.html']['y']
notes = {
 "t-l1": {"x": 0, "y": -300, "text": "Заводские системы", "kind": "title1", "maxW": rw3, "page": L},
 "t-l2": {"x": 0, "y": rowy('Ref-Kim') - 300, "text": "Лаунчеры для DiLink: закрытые и BYD-Split", "kind": "title1", "maxW": rw3, "page": L},
 "t-l3": {"x": 0, "y": rowy('Ref-BYDMate') - 300, "text": "Открытые проекты для DiLink", "kind": "title1", "maxW": rw3, "page": L},
 "s-l1": {"x": -460, "y": 0, "w": 380, "text": "Скриншоты взяты из открытых источников, источник указан на каждой карточке. Доли экрана оценены на глаз. Текстовый разбор: docs/04-design-references.md в репозитории.", "page": L, "fill": "gray"},
 "t-c1": {"x": 0, "y": -300, "text": "Приборка: примеры", "kind": "title1", "maxW": 2 * RW + 80, "page": C},
 "s-c1": {"x": -460, "y": 0, "w": 380, "text": "Согласованный объём Этапа 4: трек в штатной карточке и навигатор в зоне проекции. Свои шкалы и скорость не рисуем. Подробности: docs/05-cluster.md.", "page": C, "fill": "blue"},
 "t-k1": {"x": 0, "y": -300, "text": "Раскладка экрана · 1280 × 720 dp", "kind": "title1", "maxW": 3 * 1280 + 160, "page": K},
 "t-k2": {"x": 0, "y": 1160 - 300, "text": "Компоненты", "kind": "title1", "maxW": 3 * 1280 + 160, "page": K},
 "t-k3": {"x": 0, "y": 2320 - 300, "text": "Состояния и приборка", "kind": "title1", "maxW": 3 * 1280 + 160, "page": K},
 "s-k1": {"x": -460, "y": 0, "w": 380, "text": "Только структура: серые блоки, без цвета, иконок и типографики. Размеры в dp экрана ГУ (1920 × 1080 px при плотности 1,5). Вариант А или Б выбирается после замера на машине: скрываются ли штатные полосы.", "page": K, "fill": "gray"},
}
canvas = {
 "v": 3, "createdOnFiles": {"v": 1, "at": "2026-12-29T20:00:00Z"},
 "title": "better — референсы и структурный концепт",
 "launch": {"view": "canvas", "page": L},
 "pages": [{"id": L, "name": "Референсы · лаунчер"}, {"id": C, "name": "Референсы · приборка"}, {"id": K, "name": "Концепт · структура"}],
 "boards": boards, "order": order, "notes": notes, "designSystems": [],
}
json.dump(canvas, open(os.path.join(OUT, 'project', 'canvas.json'), 'w'), ensure_ascii=False, indent=1)
for p, s in files.items():
    assert '{{' not in s.split('<script type="text/x-dc"')[0], p
    open(os.path.join(OUT, 'project', p), 'w', encoding='utf-8').write(s)
print(len(files), 'boards')
for p in order:
    print(p, boards[p]['page'], boards[p]['x'], boards[p]['y'], boards[p]['w'], boards[p]['h'], len(files[p]))
