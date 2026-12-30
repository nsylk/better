"""Таблицы docs/06-ui-spec.md из токенов и списка артбордов: python3 spec_tables.py. Меняет только блоки между метками <!-- auto:имя -->."""
import os, re, sys
sys.dont_write_bytecode = True
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import build, icons, tokens as tk

DOC = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..', '..', '..', 'docs', '06-ui-spec.md')
NAMES = dict(bg='Фон экрана', menu='Капсула меню', menu_border='Кромка капсулы', sheet='Боковая страница', panel='Панель на всю область', sheet_border='Кромка листа', card='Карточка на листе', ctl='Неактивная кнопка, дорожка', line='Линия',
             ink='Текст', mute='Второй текст', acc='Главная кнопка, кольцо, полоса', on_acc='Текст на главной кнопке', acc_ink='Акцентные линии и иконки', on_fill='Включённое состояние', on_ink='Иконка на включённом',
             warn='Внимание, заливка', warn_ink='Внимание, текст', danger='Удаление', ok='Свободно, заливка', ok_ink='Свободно, текст')


def val(v):
    if v.startswith('linear'):
        a, b = re.findall(r'#[0-9A-F]{6}', v)
        return f'`{a}` → `{b}`, 165°'
    m = re.match(r'rgba\((\d+),(\d+),(\d+),([\d.]+)\)', v)
    if m:
        r, g, b, al = m.groups()
        return f'`#{int(r):02X}{int(g):02X}{int(b):02X}` {round(float(al) * 100, 1):g} %'.replace('.', ',')
    return f'`{v}`'


def colors():
    o = ['| Токен | Назначение | Rivian тёмная | Rivian светлая | HyperOS тёмная | HyperOS светлая |', '|---|---|---|---|---|---|']
    for k, n in NAMES.items():
        o.append(f'| `{k}` | {n} | ' + ' | '.join(val(tk.THEMES[t][k]) for t in tk.ORDER) + ' |')
    return o


def accents():
    o = ['| Акцент | Заливка | Линии на светлом, `acc_ink` | Главная кнопка на светлом |', '|---|---|---|---|']
    for n, i, c in tk.ACCENTS:
        o.append(f'| {n} | `{c}` | `{tk.INKS[c]}` | ' + ('`#14161A`, текст `#FFFFFF`' if i == 'white' else f'`{c}`, текст `#12150A`') + ' |')
    return o


def types():
    use = dict(display='Запас хода, время до цели, температура', hero='Заголовок шага первого запуска', value='Второе число страницы', num='Давление у колеса, число в плитке', title='Заголовок страницы, сообщение слота', action='Главная кнопка, названия и числа на боковых страницах', clock='Часы в меню', strong='Выбранный пункт, число в настройках', body='Строка настроек, подпись строки', caption='Дата, запас хода в меню, подпись плитки')
    mm = lambda s, d: s * 0.727 * d
    arc = lambda h: h / 750 * 3437.7
    o = ['| Роль | sp | Строка | Насыщенность | Где | Высота прописной, мм | Угловая высота |', '|---|---|---|---|---|---|---|']
    for k, (s, l, w) in tk.TYPE.items():
        o.append(f'| `{k}` | {s} | {l} | {w} | {use[k]} | {mm(s, 0.2698):.1f}'.replace('.', ',') + f' | {arc(mm(s, 0.2698)):.0f}′ |')
    return o


def radii():
    use = dict(menu='Капсула меню', btn='Кнопка 56 dp', sheet='Лист, панель', slot='Слот', card='Карточка, плитка действия', pill='Кнопка 64 dp', small='Плитка мелкая')
    o = ['| Токен | Где | Rivian | HyperOS |', '|---|---|---|---|']
    for k, n in use.items():
        r = tk.THEMES['RD']['r'][k]
        o.append(f'| `{k}` | {n} | {r if k != "pill" else "32 (половина высоты)"} | {tk.THEMES["HD"]["r"][k]} |')
    return o


def contrast():
    o = ['| Пара | Rivian тёмная | Rivian светлая | HyperOS тёмная | HyperOS светлая | Норма |', '|---|---|---|---|---|---|']
    rep = {}
    for t, fg, g, c, need, ok in tk.report():
        rep.setdefault((fg, g), {})[t] = (c, need)
    for (fg, g), v in rep.items():
        if g in ('card', 'acc') or (fg == 'warn'):
            o.append(f'| `{fg}` на `{g}` | ' + ' | '.join(f'{v[t][0]:.1f}'.replace('.', ',') for t in tk.ORDER) + f' | {str(v["RD"][1]).replace(".", ",")} |')
    return o


def boards():
    o = ['| Экран | Артборд, вместо `*` код темы | Страница холста |', '|---|---|---|']
    for pid, pname, groups in build.GROUPS:
        if pid == 'archive':
            continue
        for g, rows in groups:
            for stem, title, _ in rows:
                o.append(f'| {title.replace(" · ", ": ", 1)} | `{stem}-*` | {pname} |')
    for stem, t in (('Comp-Tokens-*', 'Токены'), ('Comp-Accents-RD, -RL', 'Акценты Rivian'), ('Comp-Controls-*', 'Элементы и состояния'), ('Comp-Car-*', 'Силуэт машины'), ('Comp-Icons-RD, -HD', 'Иконки')):
        o.append(f'| {t} | `{stem}` | Компоненты |')
    return o


def iconlist():
    return [', '.join(f'`{k}`' for k in icons.NAMES)]


if __name__ == '__main__':
    s = open(DOC, encoding='utf-8').read()
    for name, fn in dict(colors=colors, accents=accents, types=types, radii=radii, contrast=contrast, boards=boards, icons=iconlist).items():
        pat = re.compile(rf'(<!-- auto:{name} -->\n).*?(<!-- /auto:{name} -->)', re.S)
        assert pat.search(s), name
        s = pat.sub(lambda m: m.group(1) + '\n'.join(fn()) + '\n' + m.group(2), s)
    open(DOC, 'w', encoding='utf-8').write(s)
    print('таблицы обновлены')
