#!/usr/bin/env python3
"""D45, D52 и D53 без загрузки: перезапуск системного интерфейса на ходу. Android 12, эмулятор с правами su.

system-ui-restart.py <папка> [повторов] [секунд]

Нижняя панель пропадает и появляется, слот меняет высоту, затем система заново накладывает палитру.
Первые 15–20 с экран закрывает сама система, её экран блокировки: это не лаунчер и в счёт не идёт.
Печатает смены размера слота, пересоздания приложения и лаунчера, сколько слот был чёрным и сколько лаунчера не было на экране.
Чтобы приложение реагировало на высоту, как настоящее: HEIGHTS=1 tools/qa/make-heavy.sh ru.dublgis.dgismobile 2ГИС
"""
import glob, os, re, subprocess, sys, time
from PIL import Image

P, APP = "dev.better.launcher", os.environ.get("QA_SLOT_APP", "ru.dublgis.dgismobile")
SLOT = ((1700, 850), (1500, 250), (1000, 850), (1800, 500))
OUT, N, SEC = sys.argv[1], int(sys.argv[2]) if len(sys.argv) > 2 else 1, int(sys.argv[3]) if len(sys.argv) > 3 else 120


def sh(c, t=60):
    return subprocess.run(["adb", "shell", c], capture_output=True, text=True, timeout=t, errors="replace").stdout.strip()


def look(f):
    im = Image.open(f).convert("RGB")
    if max(im.getpixel((78, y))[1] for y in (366, 396, 426)) < 45: return "лаунчера нет"
    m = [sum(im.getpixel(p)) for p in SLOT]
    return "ЧЁРНЫЙ" if max(m) < 12 else "приложение" if min(m) > 250 else "карточка"


for n in range(1, N + 1):
    d = f"{OUT}/{n:02d}"; shot = f"{d}/shot"; os.makedirs(shot, exist_ok=True)
    load = sh("cut -d' ' -f1 /proc/loadavg"); sh("logcat -b all -c; su 0 kill -9 $(pidof com.android.systemui)")
    t0 = time.time(); seen, prev = [], None
    while time.time() - t0 < SEC:
        t = time.time()
        for f in glob.glob(shot + "/*"): os.remove(f)
        subprocess.run(["adb", "emu", "screenrecord", "screenshot", shot + "/"], capture_output=True, timeout=20)
        f = glob.glob(shot + "/*.png")
        if f:
            k = look(f[0])
            if k != prev:
                seen.append((t - t0, k)); prev = k
                Image.open(f[0]).convert("RGB").resize((960, 540)).save(f"{d}/{t - t0:05.1f}-{k.replace(' ', '_')}.jpg", quality=80)
        time.sleep(max(0, 0.5 - (time.time() - t)))
    seen.append((time.time() - t0, "конец"))
    log = sh("logcat -b events -b main -b system -d -v epoch", 90); open(f"{d}/log.txt", "w").write(log)
    size = re.findall(r"Display device changed.*?better-slot-A.*?(\d+ x \d+)", log)
    part = lambda k, after=0: sum(b[0] - a[0] for a, b in zip(seen, seen[1:]) if a[1] == k and a[0] >= after)
    print(f"{n} нагрузка {load} | смен размера {sum(a != b for a, b in zip(size, size[1:]))}"
          f" | приложение пересоздано {len(re.findall(rf'wm_relaunch_resume_activity.*{APP}', log))}"
          f" | лаунчер пересоздан {len(re.findall(rf'wm_relaunch_resume_activity.*{re.escape(P)}/', log))}"
          f" | палитра {log.count('configuration_changed: -2147483648')}"
          f" | слот чёрный {part('ЧЁРНЫЙ'):.1f} с | лаунчера нет из-за пересоздания {part('лаунчера нет', 30):.1f} с"
          f" | зависания {len(re.findall(rf'InputDispatcher: Window .*{re.escape(P)}/.* is unresponsive:', log))}", flush=True)
    print("   ", " → ".join(f"{t:.0f} {k}" for t, k in seen), flush=True)
    time.sleep(45)
