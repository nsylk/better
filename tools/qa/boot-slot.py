#!/usr/bin/env python3
"""Полные загрузки: сколько большой слот был чёрным, когда показал приложение, были ли зависания.

boot-slot.py <папка снимков> <команда запуска эмулятора> имя=apk [имя=apk ...]

Сборки идут в заданном порядке. Каждая ставится на спокойный образ, затем эмулятор запускается заново.
Команда запуска завершается сама по сроку или по файлу /tmp/qa-stop-5554.
Экран снимается со стороны компьютера раз в секунду: образ этим не нагружается.
Окно «isn't responding» приложения из слота открывается на дисплее слота, а не посередине экрана: такие загрузки видно по
строке «зависания приложения в слоте», чёрное время в них сравнивать нельзя.
Раскладка: пропорции 1:2, в большом слоте светлое приложение, меню слева.
"""
import glob, hashlib, os, re, subprocess, sys, time
from PIL import Image

OUT, RUN, JOBS = sys.argv[1], sys.argv[2], [j.split("=", 1) for j in sys.argv[3:]]
P, STOP, LIMIT, AFTER = "dev.better.launcher", "/tmp/qa-stop-5554", 900, 240
APP = os.environ.get("QA_SLOT_APP", "ru.dublgis.dgismobile")
# Точки большого слота мимо окна «isn't responding», которое закрывает середину экрана.
SLOT = ((1700, 850), (1500, 250), (1000, 850), (1800, 500))


def adb(*a, t=40):
    try:
        return subprocess.run(["adb", *a], capture_output=True, text=True, timeout=t, errors="replace").stdout.strip()
    except subprocess.TimeoutExpired:
        return ""


def sh(c, t=40): return adb("shell", c, t=t)
def say(*a): print(time.strftime("%T"), *a, flush=True)


def look(f):
    im = Image.open(f).convert("RGB")
    bar = [im.getpixel((78, y)) for y in (366, 396, 426)]
    if max(p[1] for p in bar) < 45: return "лаунчера нет"
    m = [sum(im.getpixel(p)) for p in SLOT]
    return "ЧЁРНЫЙ" if max(m) < 12 else "приложение" if min(m) > 250 else "карточка"


def focus_frame(log):
    """Самое большое опоздание кадра, с: между фокусом окна и каркасом, и у следующего за каркасом кадра. Там зависает D32."""
    L = [(float(m[1]), l) for l in log.split("\n") for m in [re.match(r"\s*(\d+\.\d+)", l)] if m]
    start = next(((t, re.search(r"\[0,(\d+),", l)[1]) for t, l in L if "am_proc_start" in l and f"{P}/{P}.MainActivity" in l), None)
    if not start: return None
    t0, pid = start
    focus = next((t for t, l in L if t > t0 and "Focus entering" in l and f"{P}/" in l), None)
    frame = next((t for t, l in L if t > t0 and "BetterStart" in l and "каркас" in l), None)
    if not focus or not frame: return None
    late = [(t, int(m[1]) / 60) for t, l in L for m in [re.search(rf"\s{pid}\s+{pid}\s.*Skipped (\d+) frames", l)] if m]
    after = [x for t, x in late if t > frame]
    return round(max([x for t, x in late if focus < t <= frame] or [0]), 1), round(after[0], 1) if after else None


def sizes(log):
    """Сколько раз слот A сменил размер, D53. Строка «changed» приходит и без смены, такие не в счёт."""
    s = re.findall(r"Display device (?:added|changed).*?better-slot-A.*?(\d+ x \d+)", log)
    return sum(a != b for a, b in zip(s, s[1:]))


def calm(limit, t=1500):
    t0 = time.time()
    while time.time() - t0 < t:
        l = sh("cut -d' ' -f1 /proc/loadavg")
        if re.match(r"[\d.]+$", l) and float(l) < limit: return float(l)
        for _ in range(3):
            if sh("dumpsys window windows | grep -c 'Application Not Responding'") in ("0", ""): break
            sh("input tap 684 588"); time.sleep(2)
        time.sleep(10)
    return None


def stop():
    open(STOP, "w").close()
    for _ in range(60):
        if subprocess.run(["pgrep", "-f", "[q]emu-system"], capture_output=True).returncode: break
        time.sleep(2)
    if os.path.exists(STOP): os.remove(STOP)


def boot(name, apk, n):
    d = f"{OUT}/{n:02d}-{name}"; os.makedirs(d, exist_ok=True); shot = f"{d}/shot"; os.makedirs(shot, exist_ok=True)
    emu = subprocess.Popen(RUN, shell=True, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    t0 = time.time(); seen, prev, ready, last, dumped = [], None, None, 0, 0
    while time.time() - t0 < LIMIT and (ready is None or time.time() - ready < AFTER):
        t = time.time()
        for f in glob.glob(shot + "/*"): os.remove(f)
        adb("emu", "screenrecord", "screenshot", shot + "/", t=15)
        f = glob.glob(shot + "/*.png")
        if f:
            try: k = look(f[0])
            except Exception: k = prev
            if k != prev:
                seen.append((t, k)); prev = k
                Image.open(f[0]).convert("RGB").resize((960, 540)).save(f"{d}/{t - t0:05.0f}-{k.replace(' ', '_')}.jpg", quality=80)
        if ready is None and t - last > 8:
            last = t
            if sh("logcat -d -b main | grep -c 'BetterStart.*экран'", t=12) not in ("", "0"): ready = t
        # Слот закрыт или чёрный дольше 12 с: что думает система о повороте и снимке поверх приложения.
        if ready and prev in ("ЧЁРНЫЙ", "карточка") and t - seen[-1][0] > 12 and t - dumped > 15:
            dumped = t
            w = sh("dumpsys window displays | grep -A2 mScreenRotationAnimation; dumpsys window -a windows | grep mDisplayFrozen", t=20)
            open(f"{d}/windows.txt", "a").write(f"{t - t0:.0f} {prev}\n{w}\n")
        time.sleep(max(0, 1 - (time.time() - t)))
    seen.append((time.time(), "конец"))
    log = sh("date +%s; logcat -b events -b main -b system -b crash -d -v epoch", t=90); open(f"{d}/log.txt", "w").write(log)
    md5 = sh(f"md5sum $(pm path {P} | cut -d: -f2)").split(" ")[0]
    same = md5 == hashlib.md5(open(apk, "rb").read()).hexdigest()
    L = log.split("\n"); skew = time.time() - float(L[0]) if L[0].isdigit() else 0
    rel = lambda x: x - t0
    when = lambda pat: [float(m[1]) + 0 for l in L if re.search(pat, l) for m in [re.match(r"\s*(\d+\.\d+)", l)] if m]
    black = sum(b[0] - a[0] for a, b in zip(seen, seen[1:]) if a[1] == "ЧЁРНЫЙ")
    spans = [round(b[0] - a[0]) for a, b in zip(seen, seen[1:]) if a[1] == "ЧЁРНЫЙ"]
    say(f"{n} {name}", "сборка сверена" if same else "СБОРКА НЕ ТА", f"| чёрный слот {black:.0f} с {spans}",
        "|", " → ".join(f"{rel(t):.0f} {k}" for t, k in seen))
    drawn = [(rel(float(m[1])), m[2]) for l in L for m in [re.match(r"\s*(\d+\.\d+).*BetterHelper.*?: (BLANK|DRAWN)", l)] if m]
    say("   ответы:", " ".join(f"{t:.0f} {k}" for t, k in drawn[:14]),
        "| смен размера слота:", sizes(log), "| приложение пересоздано:", [round(rel(t)) for t in when(rf"wm_relaunch_resume_activity.*{APP}")],
        "| лаунчер пересоздан:", [round(rel(t)) for t in when(rf"wm_relaunch_resume_activity.*{re.escape(P)}/")],
        "| кадр между фокусом и каркасом, следующий, с:", focus_frame(log), "| лаунчер держал фокус или касание, мс:", re.findall(rf"{re.escape(P)}/\S+ \(server\) spent (\d+)ms", log), "| зависания лаунчера:", [round(rel(t)) for t in when(rf"InputDispatcher: Window .*{re.escape(P)}/.* is unresponsive:")],
        "| зависания приложения в слоте:", [round(rel(t)) for t in when(rf"am_anr.*,{re.escape(APP)},")],
        "| падений системы:", len(when("FATAL EXCEPTION IN SYSTEM PROCESS")), "| палитра системы:", [round(rel(t)) for t in when("configuration_changed: -2147483648")], "| снимок забыт:", len(when("система забыла снимок")), "| нагрузка", sh("cut -d' ' -f1 /proc/loadavg"))
    return emu


def put(apk):
    say("покой, нагрузка", calm(5))
    for _ in range(4):
        if "Success" in adb("install", "-r", apk, t=240): break
        time.sleep(10)
    sh("settings put secure anr_show_background 1; logcat -b all -c")
    sh(f"am start -n {P}/.MainActivity"); time.sleep(90)
    say("перед загрузкой:", calm(6), "в слоте", sh(f"dumpsys activity activities | grep -c 'topResumedActivity.*{APP}'"))
    sh("sync"); time.sleep(3); sh("sync")


emu = subprocess.Popen(RUN, shell=True, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
while sh("getprop sys.boot_completed", t=10) != "1": time.sleep(5)
say("образ загружен"); time.sleep(120)
for n, (name, apk) in enumerate(JOBS, 1):
    put(apk); stop(); emu.wait(); emu = boot(name, apk, n)
stop(); emu.wait(); say("ВСЁ")
