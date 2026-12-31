#!/usr/bin/env python3
"""Точные жесты: события пишутся прямо в сенсор эмулятора, без медленной команды input.
finger.py жест...    Координаты в dp, время в мс.
  x,y                              касание
  x,y>x,y:250                      сдвиг за 250 мс, движение каждые 12 мс
  x,y>x,y:0>x,y:300                первая точка держится столько, сколько задано у отрезка: 290,20>290,20:600 удержание
  wait:1.5                         пауза, с
  shot:имя                         сырой кадр на устройстве, забрать: go.py не нужен, снимок сразу кладётся в QA_OUT"""
import os, struct, subprocess, sys, time
from PIL import Image
S = os.environ.get("ADB_SERIAL", "emulator-5554"); OUT = os.environ.get("QA_OUT", "qa-out"); W, H, D = 1920, 1080, 1.5
# Номер сенсора основного экрана зависит от образа: API 30 event2, API 32 event3.
FIND = "for i in 0 1 2 3 4 5 6 7 8 9; do grep -q multi_touch_1$ /sys/class/input/event$i/device/name && echo /dev/input/event$i; done"
DEV = os.environ.get("QA_TOUCH") or subprocess.run(["adb", "-s", S, "shell", f"su 0 sh -c '{FIND}'"], capture_output=True, text=True).stdout.split()[0]
def ev(t, c, v): return struct.pack("<qqHHi", 0, 0, t, c, v)
def at(x, y): return ev(3, 0x35, round(x * D / W * 32767)) + ev(3, 0x36, round(y * D / H * 32767))
SYN = ev(0, 0, 0); pt = lambda s: tuple(float(v) for v in s.split(","))
pipe = subprocess.Popen(["adb", "-s", S, "shell", "-T", f"su 0 sh -c 'dd ibs=24 obs=24 conv=notrunc status=none of={DEV} >/dev/null'"], stdin=subprocess.PIPE)
time.sleep(1.5); ident = 100; shots = []
# Сдвиги проверены: 21 подряд, 3 раза, все дошли. Жесты с удержанием через этот мост ненадёжны,
# для них input motionevent DOWN, MOVE, UP.
# dd собирает события целиком: cat под нагрузкой режет их на куски, и сенсор отвечает «Invalid argument».
def send(b): pipe.stdin.write(b); pipe.stdin.flush()
for g in sys.argv[1:]:
    if g.startswith("wait:"): time.sleep(float(g[5:])); continue
    if g.startswith("shot:"):
        subprocess.run(["adb", "-s", S, "shell", f"screencap /data/local/tmp/{g[5:]}.raw"]); shots.append(g[5:]); continue
    parts = g.split(">"); x, y = pt(parts[0]); ident += 1
    send(ev(3, 0x2f, 0) + ev(3, 0x39, ident) + at(x, y) + ev(3, 0x30, 8) + ev(3, 0x3a, 512) + SYN); start = time.monotonic(); done = 0.0
    if len(parts) == 1: time.sleep(0.06)
    for p in parts[1:]:
        where, ms = p.split(":"); nx, ny = pt(where); ms = float(ms); n = max(1, round(ms / 12))
        for i in range(1, n + 1):
            time.sleep(max(0, start + (done + ms * i / n) / 1000 - time.monotonic()))
            send(at(x + (nx - x) * i / n, y + (ny - y) * i / n) + SYN)
        x, y, done = nx, ny, done + ms
    send(ev(3, 0x39, -1) + SYN); time.sleep(0.05)
time.sleep(0.3); pipe.stdin.close(); pipe.wait(timeout=20)
os.makedirs(OUT, exist_ok=True)
for n in shots:
    d = subprocess.run(["adb", "-s", S, "exec-out", f"cat /data/local/tmp/{n}.raw"], capture_output=True, timeout=60).stdout
    w, h = int.from_bytes(d[:4], "little"), int.from_bytes(d[4:8], "little")
    Image.frombytes("RGBA", (w, h), d[-w * h * 4:]).convert("RGB").save(f"{OUT}/{n}.png", compress_level=1)
