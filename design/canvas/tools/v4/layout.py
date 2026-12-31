"""Раскладка холста: python3 layout.py LIVE_canvas.json INDEX.json OUT_canvas.json
Правила: страница на раздел, сверху «Ждут утверждения», ниже группы с заголовками, строка = экран, столбцы = темы.
Затем Компоненты, Приборка, Референсы, Архив, Журнал изменений."""
import json, sys

live, index, out = sys.argv[1:4]
c = json.load(open(live, encoding='utf-8'))
idx = json.load(open(index, encoding='utf-8'))
B, OLD = {}, c['boards']
N = {}
order = []
GAP_X, GAP_ROW, TITLE_UP = 80, 120, 300


def title(k, text, page, x, y, w):
    N[k] = dict(kind='title1', text=text, page=page, x=x, y=y, w=240, maxW=w)


def sticky(k, text, page, x, y, w=380, fill='gray', **kw):
    N[k] = dict(text=text, page=page, x=x, y=y, w=w, fill=fill, **kw)


def groups(page, rows_by_group, first_title='Ждут утверждения', y=0):
    """rows_by_group: [(заголовок, [[(file, entry)...]...])]"""
    if first_title:
        title(f't_{page}', first_title, page, 0, 0, 5360)
        y = 560
    for gi, (g, rows) in enumerate(rows_by_group):
        width = max(sum(e['w'] for _, e in r) + GAP_X * (len(r) - 1) for r in rows)
        title(f's_{page}_{gi}', g, page, 0, y, width)
        y += TITLE_UP
        for r in rows:
            x = 0
            for f, e in r:
                B[f] = dict(e, x=x, y=y, page=page)
                order.append(f)
                x += e['w'] + GAP_X
            y += max(e['h'] for _, e in r) + GAP_ROW
        y += 140
    return y


# --- новые страницы ---
pages = []
seen = {}
for b in idx:
    p = seen.setdefault(b['page'], dict(name=b['page_name'], groups={}))
    p['groups'].setdefault(b['group'], {}).setdefault(b['row'], []).append((b['file'], dict(w=b['w'], h=b['h'], title=b['title'], radius=28)))
later = seen.pop('archive', None)
for pid, p in seen.items():
    pages.append(dict(id=pid, name=p['name']))
    groups(pid, [(g, list(rows.values())) for g, rows in p['groups'].items()])

sticky('n_shots', 'В слотах настоящие снимки окон на DiLink 5.0 (Яндекс Музыка и Навигатор, из BYDMate). Это не YouTube Music и не 2ГИС. На экранах 1:1 и «карта на весь экран» снимок растянут и обрезан, настоящее окно перестроится само.', 'home', -460, 860)
sticky('n_icons', 'Буквы на плитках стоят вместо системных иконок приложений. В сборке будут настоящие.', 'apps', -460, 860)
sticky('n_setup', 'Проверить на машине: путь к инженерному меню и точный текст системного запроса отладки.', 'setup', -460, 860, fill='orange')
sticky('n_nums', 'Числа условные, но согласованы: 62 % батареи 87,04 кВт·ч, расход 20,9 кВт·ч на 100 км, средний пробег 38 км в день, порог 20 %.', 'pages', -460, 860)


def old(pred):
    return [f for f in c['order'] if f in OLD and pred(f)]


def entry(f):
    return {k: v for k, v in OLD[f].items() if k not in ('x', 'y', 'page')}


def by_row(files):
    rows = {}
    for f in files:
        rows.setdefault((OLD[f].get('page'), OLD[f]['y']), []).append(f)
    return [[(f, entry(f)) for f in sorted(r, key=lambda f: OLD[f]['x'])] for r in rows.values()]


# --- приборка и референсы: положение не меняется ---
MOVED = ('Concept-Cluster-Full.dc.html', 'Concept-Cluster-Small.dc.html', 'Ref4-Styles.dc.html')  # ставятся ниже отдельно


def keep(page):
    for f in old(lambda f: OLD[f].get('page') == page and f not in MOVED):
        B[f] = dict(OLD[f])
        order.append(f)
    for k, v in c['notes'].items():
        if v.get('page') == page and k != 't-c2':
            N[k] = dict(v)
    return max(v['y'] + v['h'] for v in B.values() if v['page'] == page)


y = keep('refs-cluster')
title('t-c2', 'Концепт приборки, Этап 4', 'refs-cluster', 0, y + 260, 2640)
for i, f in enumerate(('Concept-Cluster-Full.dc.html', 'Concept-Cluster-Small.dc.html')):
    B[f] = dict(entry(f), x=i * 1360, y=y + 560, page='refs-cluster')
    order.append(f)
keep('refs-launcher')
y = keep('refs-panels')
B['Ref4-Styles.dc.html'] = dict(entry('Ref4-Styles.dc.html'), x=0, y=y + 120, page='refs-panels')
order.append('Ref4-Styles.dc.html')
pages += [dict(id='refs-cluster', name='Приборка'), dict(id='refs-launcher', name='Референсы · лаунчер'), dict(id='refs-panels', name='Референсы · страницы, настройки, стили')]

# --- архив ---
rej = [('Li Auto', 'Style-Li-'), ('DiLink, нативный', 'Style-DiLink-'), ('Tesla', 'Style-Tesla-'), ('Тема DiLink', 'Visual-DiLink-')]
arch = [(n, by_row(old(lambda f, p=p: f.startswith(p)))) for n, p in rej]
draft = by_row(old(lambda f: (f.startswith('Visual-') and not f.startswith('Visual-DiLink-')) or f.startswith('Style-Hyper-')))
conc = by_row(old(lambda f: (f.startswith('Concept-') and 'Cluster' not in f) or f == 'Main.dc.html'))
arch += [('Черновик визуала', draft), ('Структурный концепт', conc)]
arch += [(g, list(rows.values())) for g, rows in (later or dict(groups={}))['groups'].items()]
groups('archive', arch, None)
ys = {i: N[f's_archive_{i}']['y'] + 300 for i in range(len(arch))}
sticky('n_arch_rej', 'Отвергнуто владельцем 29.12.2026. В продукте две темы: Rivian и HyperOS.', 'archive', -460, ys[0])
sticky('n_arch_draft', 'Заменён 29.12.2026 полным набором экранов обеих тем. Причины замены: кнопки меню 52 dp, подписи 13–15 sp, страница «Машина» со строками «всё в порядке».', 'archive', -460, ys[4])
sticky('n_arch_conc', 'Заменён 29.12.2026: верхней полосы и своего навбара нет, меню слева.', 'archive', -460, ys[5])
sticky('n_arch_next', 'Не входит в первую версию, решение менеджера 29.12.2026. Экран готов, вернуть при планировании следующей.', 'archive', -460, ys[6])
pages.append(dict(id='archive', name='Архив'))

# --- журнал ---
LOG = [
 ('29.12, решения владельца', 'green', [
   'Две темы\n• Rivian: стекло, размытие, свечение, акцент из палитры, по умолчанию лайм\n• HyperOS: сине-серые поверхности, залитые иконки, акцент фиксированный\n• У каждой темы тёмный и светлый вариант',
   'Лэйаут\n• Меню 72 dp, малый слот 384 dp, большой слот под карты\n• Пропорции 1:2, 1:1, 2:1 и обмен сторон\n• Верхней полосы и своего навбара нет\n• Индикатора сотовой сети нет',
   'Страница «Машина»\n• Силуэт несёт данные: давление и температура у каждого колеса, двери, багажник, окна\n• Строк «всё в порядке» нет\n• Вкладки настраиваются']),
 ('29.12, набор экранов v4', 'orange', [
   'Ждёт утверждения. Размеры\n• Зона нажатия не меньше 56 dp, это 12 мм на экране 12,8″\n• Подпись не меньше 18 sp, главное число страницы 64 sp\n• Кнопка меню 56 dp, зона 94 × 60 dp',
   'Ждёт утверждения. Поведение\n• Боковая страница не затемняет карту\n• У слота есть ручка сверху, она открывает контролы\n• Страница закрывается сама через 30 с, если машина едет\n• Подсказки и служебные строки убраны',
   'Ждёт утверждения. По данным, которые отдаёт машина\n• Зарядка: крупная батарея вместо графика\n• Действия: сиденье с уровнями 0, 1, 2, замков нет\n• Слот: «не запущено» и «открыто не в окне»\n• Камеры, «Погасить экран» и виджет Android ушли в следующую версию\n• Настройки: управление машиной, проверка команд, избранные станции, отступы',
   'Ждёт утверждения. После ревью фронта\n• Плавающие панели и состояния слота в Rivian непрозрачные\n• «Ниже порога» в светлой Rivian: янтарный на тёмной дорожке\n• Добавлен экран «Заряд · ниже порога»\n• Первый запуск: отказ в отладке, выбор приложения, непрозрачный лист\n• После эмулятора: завеса при смене размера слота, заметная ручка, страница без тени на карту',
   'Ждёт утверждения. Новое\n• Погода, зарядка, «открыто и низкое давление», «в движении»\n• Приложения, меню ярлыка, набор иконок\n• Первый запуск, семь состояний слота, четыре состояния данных\n• Компоненты: токены, элементы, силуэт, 78 иконок в двух наборах']),
 ('30.12, после живого прогона', 'orange', [
   'Ждёт утверждения. Поправки\n• «До 80 %» и «До 100 %» различаются значком: станция и дом\n• Раскрытые «Сети» непрозрачные, сообщение стоит рядом, а не поверх\n• Новое состояние слота «Окно не открылось» с кнопкой «Повторить»\n• Ярлык удалённого приложения скрывается и возвращается вместе с приложением\n• Своя картинка обрезается под форму плитки\n• Ручка слота не отбирает касания у приложения: контролы открывает протягивание вниз\n• Первый запуск: «Проверить» отвечает, что отладка выключена',
   'Ждёт утверждения. Иконка приложения\n• Полоса меню и слот складываются в «b»\n• Цвета не зависят от темы и акцента\n• Лежит на странице «Компоненты»']),
 ('30.12, ответы владельца', 'green', [
   'Машина владельца\n• Экран 15,6″: зона нажатия 15 мм, самый мелкий текст 3,5 мм. Размеры менять не нужно\n• Версия на 605 км, батарея 87,04 кВт·ч\n• Ёмкость владелец вводит сам: поле в «Машина и данные», рядом мощность быстрой зарядки\n• Нужен выбор автомобиля и комплектации, он заполняет характеристики',
   'Ждёт утверждения. Выбор автомобиля\n• Каталог: модели слева, комплектации справа\n• Изменённое вручную число получает кнопку возврата к значению комплектации\n• Новый выбор сбрасывает правки, шесть секунд их можно вернуть\n• Тот же выбор на третьем шаге первого запуска']),
 ('30.12, виджеты в слоте', 'orange', [
   'Ждёт утверждения. Слот\n• Один из двух слотов показывает приложение или виджеты\n• Набор: музыка, заряд, станции, погода, машина. Состав и порядок свои\n• Листать вбок по кругу или закрепить один\n• На любой ширине: 1:2, 1:1, 2:1',
   'Ждёт утверждения. Музыка\n• YouTube Music и Яндекс Музыка, переключатель источника\n• Обложка, ход, пауза, вперёд, назад\n• Источник включается касанием, без показа приложения\n• В Rivian фон и ореол берутся из обложки\n• Обложка на макетах нарисована, в сборке будет настоящая',
   'Ждёт утверждения. С меню\n• Кнопка раздела, который есть в карусели, листает к нему, а не открывает страницу\n• Разделы вне набора открываются страницей, как раньше']),
 ('30.12, после проверки вживую', 'orange', [
   'Ждёт утверждения. Музыка и мини-плеер\n• Второй плеер не ответил: первый сам продолжает, у значка второго «!»\n• Мини-плеер сдвигается вправо от открытой страницы',
   'Ждёт утверждения. Заряд\n• Заливка батареи всегда равна проценту, при низком заряде число стоит рядом\n• После 80 % цель меняется на 100 %, на 100 % времени нет\n• Процент свежий, а запас старый: запас приглушён, рядом часы']),
 ('30.12, решение менеджера', 'gray', [
   'Вариант «Как в машине»\n• Потеря данных машины не меняет день и ночь\n• Последнее значение хранится между запусками\n• Тема системы только до первого значения']),
]
for i, (t, fill, items) in enumerate(LOG):
    title(f't_log_{i}', t, 'changelog', i * 720, 0, 640)
    y = 300
    for j, s in enumerate(items):
        sticky(f'cl_{i}_{j}', s, 'changelog', i * 720, y, 640, fill, size=20)
        y += 100 + 34 * (s.count('\n') + 1 + sum(len(l) > 58 for l in s.split('\n')))
pages.append(dict(id='changelog', name='Журнал изменений'))

missing = [f for f in OLD if f not in B]
for f in missing:
    print('НЕ РАЗЛОЖЕН', f)
new = dict(c, boards=B, notes=N, pages=pages, order=order, launch=dict(view='canvas', page='home'))
new['noteOrder'] = list(N)
json.dump(new, open(out, 'w', encoding='utf-8'), ensure_ascii=False, indent=1)
# пересечения рамок
for p in pages:
    fs = [(f, v) for f, v in B.items() if v['page'] == p['id']]
    for i in range(len(fs)):
        for j in range(i + 1, len(fs)):
            a, b = fs[i][1], fs[j][1]
            if a['x'] < b['x'] + b['w'] and b['x'] < a['x'] + a['w'] and a['y'] < b['y'] + b['h'] and b['y'] < a['y'] + a['h']:
                print('ПЕРЕСЕЧЕНИЕ', fs[i][0], fs[j][0])
    print(p['id'], p['name'], len(fs))
print('всего', len(B), 'заметок', len(N), 'порядок', len(order), len(set(order)))
