#!/usr/bin/env python3
"""go.py шаг...  Шаги на устройстве одной командой: tap:x,y  hold:x,y[,с]  down:x,y  move:x,y  up:x,y  key:N  wait:с  shot:имя  sh:команда. Координаты dp."""
import os, subprocess, sys
from PIL import Image
S=os.environ.get("ADB_SERIAL","emulator-5554"); OUT=os.environ.get("QA_OUT","qa-out"); os.makedirs(OUT,exist_ok=True); p=lambda s:" ".join(str(round(float(v)*1.5)) for v in s.split(",")[:2])
out=[]; names=[]
for a in sys.argv[1:]:  # старый кадр не должен сойти за новый
    if a.startswith("shot:") and os.path.exists(f"{OUT}/{a[5:]}.png"): os.remove(f"{OUT}/{a[5:]}.png")
for a in sys.argv[1:]:
    k,_,v=a.partition(":")
    if k=="tap": out.append(f"input tap {p(v)}")
    elif k=="hold": t=v.split(",")[2] if v.count(",")>1 else "1.2"; out.append(f"input motionevent DOWN {p(v)}; sleep {t}; input motionevent UP {p(v)}")
    elif k in("down","move","up"): out.append(f"input motionevent {k.upper()} {p(v)}")
    elif k=="key": out.append(f"input keyevent {v}")
    elif k=="wait": out.append(f"sleep {v}")
    elif k=="shot": out.append(f"screencap /data/local/tmp/{v}.raw; date +%M:%S"); names.append(v)
    elif k=="sh": out.append(v)
r=subprocess.run(["adb","-s",S,"shell","; ".join(out)],capture_output=True,timeout=540); print((r.stdout+r.stderr).decode("utf-8","replace").strip().replace("\n"," | ")[:900])
for n in names:
    d=subprocess.run(["adb","-s",S,"exec-out",f"cat /data/local/tmp/{n}.raw"],capture_output=True,timeout=40).stdout
    if len(d)<16: print("нет кадра",n); continue
    w,h=int.from_bytes(d[:4],"little"),int.from_bytes(d[4:8],"little"); Image.frombytes("RGBA",(w,h),d[-w*h*4:]).convert("RGB").save(f"{OUT}/{n}.png",compress_level=1)
