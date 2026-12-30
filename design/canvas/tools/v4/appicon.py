"""Иконка приложения: «b» из полосы меню и слота. Сетка 108 x 108 dp, видимая часть 72, безопасный круг 66.
Пишет design/app-icon: svg слоёв, готовые ресурсы Android и icon.svg для предпросмотра."""
import os

LIME, WHITE, BG = '#C8F560', '#F5F6F7', '#1B1F23'
GLOW = (18, 24, 70, 0.42)  # центр, радиус, плотность


def rr(x, y, w, h, r):
    return (f'M{x + r} {y}H{x + w - r}A{r} {r} 0 0 1 {x + w} {y + r}V{y + h - r}A{r} {r} 0 0 1 {x + w - r} {y + h}'
            f'H{x + r}A{r} {r} 0 0 1 {x} {y + h - r}V{y + r}A{r} {r} 0 0 1 {x + r} {y}Z')


RAIL, SLOT = rr(31, 28, 12, 52, 6), rr(48, 45, 29, 35, 9)


def back(uid='g'):
    x, y, r, a = GLOW
    return (f'<defs><radialGradient id="{uid}" gradientUnits="userSpaceOnUse" cx="{x}" cy="{y}" r="{r}"><stop offset="0" stop-color="{LIME}" stop-opacity="{a}"/>'
            f'<stop offset="1" stop-color="{LIME}" stop-opacity="0"/></radialGradient></defs><path fill="{BG}" d="M0 0H108V108H0Z"/><path fill="url(#{uid})" d="M0 0H108V108H0Z"/>')


def front(a=LIME, b=WHITE):
    return f'<path fill="{a}" d="{RAIL}"/><path fill="{b}" d="{SLOT}"/>'


def svg(inner, box='0 0 108 108', size=108):
    return f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="{box}" width="{size}" height="{size}">{inner}</svg>'


def vector(paths, ns=''):
    return ('<?xml version="1.0" encoding="utf-8"?>\n<vector xmlns:android="http://schemas.android.com/apk/res/android"' + ns
            + '\n    android:width="108dp"\n    android:height="108dp"\n    android:viewportWidth="108"\n    android:viewportHeight="108">\n' + paths + '</vector>\n')


def path(d, c):
    return f'    <path\n        android:fillColor="{c}"\n        android:pathData="{d}" />\n'


def export(folder):
    x, y, r, a = GLOW
    full = 'M0 0H108V108H0Z'
    lime = lambda k: f'#{round(k * 255):02X}{LIME[1:]}'
    grad = (f'    <path android:pathData="{full}">\n        <aapt:attr name="android:fillColor">\n            <gradient\n                android:centerX="{x}"\n                android:centerY="{y}"\n'
            f'                android:endColor="{lime(0)}"\n                android:gradientRadius="{r}"\n                android:startColor="{lime(a)}"\n                android:type="radial" />\n        </aapt:attr>\n    </path>\n')
    files = {
        'background.svg': svg(back()), 'foreground.svg': svg(front()), 'monochrome.svg': svg(front('#000000', '#000000')),
        'icon.svg': svg(back() + front(), '18 18 72 72', 512),
        'android/drawable/ic_launcher_background.xml': vector(path(full, BG) + grad, '\n    xmlns:aapt="http://schemas.android.com/aapt"'),
        'android/drawable/ic_launcher_foreground.xml': vector(path(RAIL, LIME) + path(SLOT, WHITE)),
        'android/drawable/ic_launcher_monochrome.xml': vector(path(RAIL, '#FF000000') + path(SLOT, '#FF000000')),
        'android/mipmap-anydpi-v26/ic_launcher.xml': '<?xml version="1.0" encoding="utf-8"?>\n<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">\n    <background android:drawable="@drawable/ic_launcher_background" />\n    <foreground android:drawable="@drawable/ic_launcher_foreground" />\n    <monochrome android:drawable="@drawable/ic_launcher_monochrome" />\n</adaptive-icon>\n',
    }
    for f, s in files.items():
        p = os.path.join(folder, f)
        os.makedirs(os.path.dirname(p), exist_ok=True)
        open(p, 'w', encoding='utf-8').write(s)
