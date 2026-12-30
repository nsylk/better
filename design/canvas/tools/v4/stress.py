"""Самые длинные строки: python3 stress.py OUT. Пишет OUT/project/*.dc.html для preview.js --audit, на холст не идут."""
import os, sys
sys.dont_write_bytecode = True
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import parts, screens as S, tokens as tk

DAYS = ['сегодня', 'завтра', 'в понедельник', 'в воскресенье', '30 сентября']
LONG = {'Ёмкость': '109,99 кВт·ч', 'Быстрая зарядка': '300 кВт', 'Зарядка дома': '21,5 кВт', 'Паспортный запас': '1000 км', 'Минимум в шинах': '260 кПа'}


def data(T):
    old = S.param
    S.param = lambda T, label, value, edited=False, field=None: old(T, label, LONG[label], True)
    try:
        return S.set_data(T)
    finally:
        S.param = old


def main(out):
    pd = os.path.join(out, 'project')
    os.makedirs(pd, exist_ok=True)
    sets = {'Long-Data': data}
    for i, d in enumerate(DAYS):
        sets[f'Long-Charge-{i}'] = lambda T, d=d: S.charge(T, low=dict(km='1000', pct=100, dash='1000', plan='Зарядить ' + d, t80='59 мин', t100='21 ч 59'))
    for stem, fn in sets.items():
        for key in tk.ORDER:
            T = parts.theme(key)
            open(os.path.join(pd, f'{stem}-{key}.dc.html'), 'w', encoding='utf-8').write(parts.page(stem, 1280, 720, fn(T), T))
    print(len(sets) * 4, 'проверочных')


if __name__ == '__main__':
    main(sys.argv[1])
