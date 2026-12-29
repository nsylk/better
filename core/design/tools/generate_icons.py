"""Собирает Kotlin-наборы иконок из design/icons: python3 core/design/tools/generate_icons.py"""
import pathlib
import re

ROOT = pathlib.Path(__file__).resolve().parents[3]
OUT = ROOT / 'core/design/src/main/kotlin/dev/better/core/design/icon'
SETS = {'rivian': 'Rivian', 'hyper': 'Hyper'}
HEADER = '// Собрано core/design/tools/generate_icons.py из design/icons. Руками не править.\n'


def const(name):
    return name.upper().replace('-', '_')


def shapes(svg):
    for tag in re.findall(r'<path [^>]*/>', svg):
        d = re.search(r' d="([^"]*)"', tag).group(1)
        width = re.search(r'stroke-width="([\d.]+)"', tag)
        yield f'stroke({width.group(1)}f, "{d}")' if width else f'fill("{d}")'


names = sorted(p.stem for p in (ROOT / 'design/icons/rivian').glob('*.svg'))
assert names == sorted(p.stem for p in (ROOT / 'design/icons/hyper').glob('*.svg')), 'наборы расходятся'

entries = ''.join(f'    {const(n)}("{n}"),\n' for n in names)
(OUT / 'BetterIcon.kt').write_text(
    f'{HEADER}package dev.better.core.design.icon\n\n'
    '/** Иконки оболочки. Рисунок зависит от темы, имена совпадают с файлами в `design/icons`. */\n'
    f'enum class BetterIcon(val fileName: String) {{\n{entries}}}\n', encoding='utf-8')

for folder, title in SETS.items():
    rows = ''
    for n in names:
        svg = (ROOT / f'design/icons/{folder}/{n}.svg').read_text(encoding='utf-8')
        body = ''.join(f'        {s},\n' for s in shapes(svg))
        rows += f'    BetterIcon.{const(n)} to listOf(\n{body}    ),\n'
    (OUT / f'{title}Icons.kt').write_text(
        f'@file:Suppress("ktlint:standard:max-line-length", "MaxLineLength")\n\n{HEADER}'
        f'package dev.better.core.design.icon\n\n'
        f'internal val {title}Icons: Map<BetterIcon, List<IconShape>> = mapOf(\n{rows})\n', encoding='utf-8')
print(len(names), 'иконок')
