#!/usr/bin/env python3
"""Прогон better на эмуляторе или ГУ через adb. Координаты в dp, экран 1280 x 720 dp, плотность 1,5.

    python3 tools/qa/qa.py shot имя              снимок в $QA_OUT/имя.png
    python3 tools/qa/qa.py snap имя              то же, но после остановки картинки
    python3 tools/qa/qa.py tap 640 300           касание
    python3 tools/qa/qa.py text "Настройки"      касание по тексту или описанию из дерева доступности
    python3 tools/qa/qa.py swipe 300 300 700 300     
    python3 tools/qa/qa.py hold 300 300 [мс]     удержание
    python3 tools/qa/qa.py drag 300 300 300 500  удержание и перенос
    python3 tools/qa/qa.py tree                  узлы: текст, описание, границы в dp, состояние
    python3 tools/qa/qa.py cmd --es slot A --es do restart     команда отладочному приёмнику
    python3 tools/qa/qa.py state                 каналы, слоты, конфигурация
    python3 tools/qa/qa.py key back|home|sleep|wake
    python3 tools/qa/qa.py log [строк]

Переменные: ADB_SERIAL (по умолчанию emulator-5554), QA_OUT (папка снимков), QA_WAIT (пауза после касания, с).
"""

import os
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

SERIAL = os.environ.get("ADB_SERIAL", "emulator-5554")
OUT = os.environ.get("QA_OUT", "qa-out")
WAIT = float(os.environ.get("QA_WAIT", "4"))
SCALE = 1.5
PKG = "dev.better.launcher"
RECEIVER = f"{PKG}/dev.better.core.data.debug.DebugCommandReceiver"
KEYS = {"back": "4", "home": "3", "sleep": "223", "wake": "224", "enter": "66", "recents": "187"}
TAGS = ["BetterDebug", "BetterAdb", "BetterSlots", "BetterHelper", "BetterMain"]


def adb(*args, binary=False, timeout=180):
    done = subprocess.run(["adb", "-s", SERIAL, *args], capture_output=True, timeout=timeout)
    return done.stdout if binary else (done.stdout + done.stderr).decode("utf-8", "replace")


def shell(command, timeout=180):
    return adb("shell", command, timeout=timeout)


def px(value):
    return str(round(float(value) * SCALE))


def shot(name):
    os.makedirs(OUT, exist_ok=True)
    path = os.path.join(OUT, f"{name}.png")
    with open(path, "wb") as file:
        file.write(adb("exec-out", "screencap", "-p", binary=True))
    return path


def snap(name, limit=16):
    """Снимок после того, как два кадра подряд совпали: на медленном эмуляторе касание отрабатывает не сразу."""
    end, last = time.time() + limit, b""
    while True:
        frame = adb("exec-out", "screencap", "-p", binary=True)
        if frame == last or time.time() > end:
            break
        last = frame
        time.sleep(1)
    os.makedirs(OUT, exist_ok=True)
    path = os.path.join(OUT, f"{name}.png")
    with open(path, "wb") as file:
        file.write(frame)
    return path


def tap(x, y):
    shell(f"input tap {px(x)} {px(y)}")
    time.sleep(WAIT)


def hold(x, y, ms=1500):
    shell(f"input motionevent DOWN {px(x)} {px(y)}; sleep {float(ms) / 1000}; input motionevent UP {px(x)} {px(y)}")
    time.sleep(WAIT)


def swipe(x1, y1, x2, y2):
    """Явные шаги: `input swipe` на медленном эмуляторе успевает создать только DOWN и UP."""
    drag(x1, y1, x2, y2, hold_ms=0)


def drag(x1, y1, x2, y2, hold_ms=900):
    """Удержание, затем перенос: списки и ярлыки начинают перенос только после удержания."""
    x1, y1, x2, y2 = (int(px(v)) for v in (x1, y1, x2, y2))
    steps = "; ".join(
        f"input motionevent MOVE {x1 + (x2 - x1) * i // 8} {y1 + (y2 - y1) * i // 8}" for i in range(1, 9)
    )
    shell(f"input motionevent DOWN {x1} {y1}; sleep {hold_ms / 1000}; {steps}; input motionevent UP {x2} {y2}")
    time.sleep(WAIT)


def tree():
    for _ in range(3):
        shell("rm -f /sdcard/qa.xml; uiautomator dump /sdcard/qa.xml")
        raw = shell("cat /sdcard/qa.xml")
        start = raw.find("<?xml")
        if start >= 0:
            break
        time.sleep(2)
    else:
        raise SystemExit("дерево не получено")
    nodes = []
    for node in ET.fromstring(raw[start:].strip()).iter("node"):
        box = [int(v) / SCALE for v in re.findall(r"-?\d+", node.get("bounds"))]
        nodes.append({
            "text": node.get("text") or "",
            "desc": node.get("content-desc") or "",
            "box": box,
            "click": node.get("clickable") == "true",
            "on": node.get("checked") == "true" or node.get("selected") == "true",
            "enabled": node.get("enabled") == "true",
            "pkg": node.get("package"),
        })
    return nodes


def show(nodes):
    for n in nodes:
        if not (n["text"] or n["desc"] or n["click"]):
            continue
        x1, y1, x2, y2 = n["box"]
        flags = ("K" if n["click"] else "-") + ("*" if n["on"] else "-") + ("" if n["enabled"] else " выкл")
        print(f"{x1:6.0f} {y1:5.0f} {x2 - x1:5.0f}x{y2 - y1:<5.0f} {flags} {n['text']!r} {n['desc']!r}")


def tap_text(label, index=0):
    found = [n for n in tree() if label in (n["text"], n["desc"])]
    if len(found) <= index:
        raise SystemExit(f"нет на экране: {label}")
    x1, y1, x2, y2 = found[index]["box"]
    tap((x1 + x2) / 2, (y1 + y2) / 2)


def command(*args):
    quoted = " ".join("'" + a.replace("'", "'\\''") + "'" for a in args)
    print(shell(f"am broadcast -n {RECEIVER} {quoted}").strip().splitlines()[-1])
    time.sleep(WAIT)


def logs(lines=40):
    return "\n".join(adb("logcat", "-d", "-v", "time", "-s", *TAGS).splitlines()[-int(lines):])


def main():
    name, args = sys.argv[1], sys.argv[2:]
    if name == "shot":
        print(shot(args[0]))
    elif name == "snap":
        print(snap(args[0]))
    elif name == "tap":
        tap(*args)
    elif name == "text":
        tap_text(args[0], int(args[1]) if len(args) > 1 else 0)
    elif name == "swipe":
        swipe(*args)
    elif name == "hold":
        hold(*args)
    elif name == "drag":
        drag(*args)
    elif name == "tree":
        show(tree())
    elif name == "cmd":
        command(*args)
    elif name == "state":
        adb("logcat", "-c")
        command()
        print(logs(10))
    elif name == "key":
        shell(f"input keyevent {KEYS.get(args[0], args[0])}")
        time.sleep(WAIT)
    elif name == "log":
        print(logs(*args))
    else:
        raise SystemExit(__doc__)


if __name__ == "__main__":
    main()
