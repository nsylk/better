# Зависания при 31 касании на старте, D32

**Вывод, 02.01, 10:20, исправлен.** Зависание с полным журналом, `5e69104`, 09:20, объявила система, пока стоял её собственный диспетчер ввода. **Вызвал это, скорее всего, мой опрос `dumpsys input`:** поток самой системы зависал в 3 стартах из 3 с опросом и ни разу в 15 без него. Поэтому этот случай **не объясняет** два прежних, они снимались без опроса. Их причина не известна, оба считаются за сборкой.

Настоящее зависание лаунчера, после загрузки и без касаний, разобрано в `boot-focus.md`.

## Случай с полным журналом, `hard-taps-09-20.log`

Секунды от старта процесса лаунчера.

| Время | Что произошло |
|---|---|
| 18,2–23,2 | поток `android.anim` системы 5,0 с ждёт блокировку оконного менеджера |
| 21,5 | касание, из-за которого объявят зависание. Лаунчеру отдано в 21,8 |
| 21,7–24,4 | лаунчер собирает кадр, 2,7 с |
| 23,5 | диспетчер ввода объявляет зависшим **поток самой системы**, `PointerEventDispatcher0`, `Waited 5010ms`, и занимается им |
| 24,4–25,2 | лаунчер возвращается в очередь. Здесь он, вероятнее всего, и ответил, примерно через 3 с |
| 27,3 | диспетчер проверяет сроки раньше, чем читает ответы, и объявляет зависшим лаунчер, `Waited 5459ms` |
| 28,6–30,9 | лаунчер внутри одного кадра, отвечать не может |
| 30,4 | диспетчер освободился и разом принял ответы на четыре касания. Значит, они отправлены до 28,6 |
| 31,4 | только теперь отдано касание, поданное в 23,5 |
| 68,0 | строка `am_anr` в журнале. Она опоздала на 41 с: система сначала пишет дамп |

**Что доказано:** диспетчер стоял около 8 с, ответы лаунчера ждали его. **Что нет:** точная секунда ответа.

**Оговорка:** в этом прогоне я каждые 2 с вызывал `dumpsys input`. Касание ждало отправки до 9,7 с с опросом и до 1,2 с без него.

**Какие серии снимались с опросом:** только три старта 02.01, 09:08–09:27, `queue-1…3`. В прежних сериях касаний `dumpsys` во время старта не вызывался, проверил по сценариям.

## Пятнадцать стартов без опроса, `5e69104`, 08:55–09:55

Зависаний 0. Окно лаунчера держало касание не дольше 2,4 с, предел системы 5 с. Поток самой системы — до 4,8 с. Самый длинный кусок главного потока 2,1–3,6 с, медиана 2,5 с. Перед этими стартами сборку не переустанавливали, в прежней серии переустанавливали при смене сборки, поэтому куски двух серий сравнивать нельзя.

**Как мерить дальше:** кроме числа зависаний смотреть, сколько окно лаунчера держало касание. `tools/qa/hard-taps.sh`, `touch-wait.py`, `touch-timeline.py`. Строка `am_anr` опаздывает на десятки секунд, время брать из строки `InputDispatcher … is unresponsive`.

Эмулятор Android 12, release, `verify`. Записи системы, без правок, только нужные части. Полного журнала за эти минуты нет: его затёр следующий старт.

## `5e69104`, 02.01, 02:25:39. Старт в 02:24:29, последнее касание около 02:25:13, нагрузка до старта 2,38. Самые длинные куски `Slow dispatch`: 6,3 / 6,2 / 2,5 / 2,2 с

Subject целиком:

```
Subject: Input dispatching timed out (9bde94d dev.better.launcher/dev.better.launcher.MainActivity (server) is not responding. Waited 19325ms for MotionEvent(deviceId=2, eventTime=1351779913000, source=0x00005002, displayId=0, action=DOWN, actionButton=0x00000000, flags=0x00000000, metaState=0x00200000, buttonState=0x00000000, classification=NONE, edgeFlags=0x00000000, xPrecision=17.1, yPrecision=30.3, xCursorPosition=nan, yCursorPosition=nan, pointers=[0: (78.0, 924.0)]), policyFlags=0x62000000)
```

Поток `main` лаунчера:

```
"main" prio=5 tid=1 Native
  | group="main" sCount=1 ucsCount=0 flags=1 obj=0x71994848 self=0x7fa51a2d37b0
  | sysTid=5383 nice=-10 cgrp=top-app sched=0/0 handle=0x7fa6602d44f8
  | state=S schedstat=( 39594302739 24163491834 3373 ) utm=2939 stm=1019 core=2 HZ=100
  | stack=0x7ffd08e74000-0x7ffd08e76000 stackSize=8188KB
  | held mutexes=
  native: #00 pc 00000000000b395a  /apex/com.android.runtime/lib64/bionic/libc.so (__epoll_pwait+10)
  native: #01 pc 000000000001809a  /system/lib64/libutils.so (android::Looper::pollInner(int)+250)
  native: #02 pc 0000000000017f3e  /system/lib64/libutils.so (android::Looper::pollOnce(int, int*, int*, void**)+126)
  native: #03 pc 000000000016a363  /system/lib64/libandroid_runtime.so (android::android_os_MessageQueue_nativePollOnce(_JNIEnv*, _jobject*, long, int)+35)
  at android.os.MessageQueue.nativePollOnce(Native method)
  at android.os.MessageQueue.next(MessageQueue.java:335)
  at android.os.Looper.loopOnce(Looper.java:161)
  at android.os.Looper.loop(Looper.java:288)
  at android.app.ActivityThread.main(ActivityThread.java:7870)
  at java.lang.reflect.Method.invoke(Native method)
  at com.android.internal.os.RuntimeInit$MethodAndArgsCaller.run(RuntimeInit.java:548)
  at com.android.internal.os.ZygoteInit.main(ZygoteInit.java:1003)
```

Диспетчер ввода в `system_server`, та же запись:

```
"InputDispatcher" prio=10 tid=65 Native
  | group="main" sCount=1 ucsCount=0 flags=1 obj=0x131c2768 self=0x7fa51a37a5b0
  | sysTid=931 nice=-8 cgrp=foreground sched=0/0 handle=0x7fa322cbecf0
  | state=S schedstat=( 5053674478 13571889043 1944 ) utm=239 stm=265 core=2 HZ=100
  | stack=0x7fa322bc8000-0x7fa322bca000 stackSize=987KB
  | held mutexes=
  native: #00 pc 00000000000b395a  /apex/com.android.runtime/lib64/bionic/libc.so (__epoll_pwait+10)
  native: #01 pc 000000000001809a  /system/lib64/libutils.so (android::Looper::pollInner(int)+250)
  native: #02 pc 0000000000017f3e  /system/lib64/libutils.so (android::Looper::pollOnce(int, int*, int*, void**)+126)
  native: #03 pc 000000000003cd40  /system/lib64/libinputflinger.so (android::inputdispatcher::InputDispatcher::dispatchOnce()+192)
  native: #04 pc 0000000000009a22  /system/lib64/libinputflinger_base.so (android::(anonymous namespace)::InputThreadImpl::threadLoop()+18)
  native: #05 pc 0000000000013b10  /system/lib64/libutils.so (android::Thread::_threadLoop(void*)+224)
  native: #06 pc 00000000000df63c  /system/lib64/libandroid_runtime.so (android::AndroidRuntime::javaThreadShell(void*)+140)
  native: #07 pc 00000000000133d9  /system/lib64/libutils.so (thread_data_t::trampoline(thread_data_t const*)+425)
```

Загрузка процессора, из архива `dropbox`:

```
CPU usage from 219ms to -15506ms ago (2027-01-02 02:25:38.788 to 2027-01-02 02:25:54.513):
  47% 717/system_server: 23% user + 23% kernel / faults: 2643 minor 2 major
  29% 5383/dev.better.launcher: 17% user + 11% kernel / faults: 2782 minor 26 major
  26% 5089/app_process: 17% user + 8.9% kernel / faults: 2616 minor
  9.1% 13/rcu_preempt: 0% user + 9.1% kernel
  7.5% 1093/com.android.systemui: 3.8% user + 3.6% kernel / faults: 485 minor
  6.6% 380/android.hardware.sensors@2.1-service.multihal: 1.9% user + 4.7% kernel
  0.3% 474/media.swcodec: 0.1% user + 0.2% kernel / faults: 2687 minor 1 major
  4.8% 3199/kworker/u6:0-phy0: 0% user + 4.8% kernel
  3.5% 368/android.hardware.graphics.composer@2.4-service: 0.9% user + 2.5% kernel
  3.5% 1313/com.android.phone: 2.3% user + 1.1% kernel / faults: 237 minor
  0.1% 465/media.extractor: 0% user + 0.1% kernel / faults: 872 minor 3 major
  2.6% 1237/com.android.networkstack.process: 1.3% user + 1.2% kernel / faults: 168 minor
  2.2% 200/logd: 0.5% user + 1.7% kernel / faults: 7 minor
  …
54% TOTAL: 23% user + 25% kernel + 0.1% iowait + 3.4% irq + 1.5% softirq
```

## `51739cf`, 01.01, 23:50:50. Старт в 23:49:28, касания закончились на 45-й секунде, нагрузка до старта 2,37. Куски: 10,9 / 9,4 / 3,3 / 3,2 с

Subject целиком:

```
Subject: Input dispatching timed out (da1704b dev.better.launcher/dev.better.launcher.MainActivity (server) is not responding. Waited 24157ms for MotionEvent(deviceId=2, eventTime=5818015945000, source=0x00005002, displayId=0, action=DOWN, actionButton=0x00000000, flags=0x00000000, metaState=0x00200000, buttonState=0x00000000, classification=NONE, edgeFlags=0x00000000, xPrecision=17.1, yPrecision=30.3, xCursorPosition=nan, yCursorPosition=nan, pointers=[0: (78.0, 924.0)]), policyFlags=0x62000000)
```

Поток `main` лаунчера:

```
"main" prio=5 tid=1 Native
  | group="main" sCount=1 ucsCount=0 flags=1 obj=0x7160c2a8 self=0x7c823dcdabe0
  | sysTid=10623 nice=-10 cgrp=top-app sched=0/0 handle=0x7c838876c4f8
  | state=S schedstat=( 46721487118 31558182797 4080 ) utm=3454 stm=1217 core=1 HZ=100
  | stack=0x7ffce3da6000-0x7ffce3da8000 stackSize=8188KB
  | held mutexes=
  native: #00 pc 00000000000b395a  /apex/com.android.runtime/lib64/bionic/libc.so (__epoll_pwait+10)
  native: #01 pc 000000000001809a  /system/lib64/libutils.so (android::Looper::pollInner(int)+250)
  native: #02 pc 0000000000017f3e  /system/lib64/libutils.so (android::Looper::pollOnce(int, int*, int*, void**)+126)
  native: #03 pc 000000000016a363  /system/lib64/libandroid_runtime.so (android::android_os_MessageQueue_nativePollOnce(_JNIEnv*, _jobject*, long, int)+35)
  at android.os.MessageQueue.nativePollOnce(Native method)
  at android.os.MessageQueue.next(MessageQueue.java:335)
  at android.os.Looper.loopOnce(Looper.java:161)
  at android.os.Looper.loop(Looper.java:288)
  at android.app.ActivityThread.main(ActivityThread.java:7870)
  at java.lang.reflect.Method.invoke(Native method)
  at com.android.internal.os.RuntimeInit$MethodAndArgsCaller.run(RuntimeInit.java:548)
  at com.android.internal.os.ZygoteInit.main(ZygoteInit.java:1003)
```

Диспетчер ввода в `system_server`, та же запись:

```
"InputDispatcher" prio=10 tid=64 Native
  | group="main" sCount=1 ucsCount=0 flags=1 obj=0x146c2d30 self=0x7c823dd2e2e0
  | sysTid=1932 nice=-8 cgrp=foreground sched=0/0 handle=0x7c80487c5cf0
  | state=S schedstat=( 17195825204 77524993132 15050 ) utm=682 stm=1037 core=1 HZ=100
  | stack=0x7c80486cf000-0x7c80486d1000 stackSize=987KB
  | held mutexes=
  native: #00 pc 00000000000b395a  /apex/com.android.runtime/lib64/bionic/libc.so (__epoll_pwait+10)
  native: #01 pc 000000000001809a  /system/lib64/libutils.so (android::Looper::pollInner(int)+250)
  native: #02 pc 0000000000017f3e  /system/lib64/libutils.so (android::Looper::pollOnce(int, int*, int*, void**)+126)
  native: #03 pc 000000000003cd40  /system/lib64/libinputflinger.so (android::inputdispatcher::InputDispatcher::dispatchOnce()+192)
  native: #04 pc 0000000000009a22  /system/lib64/libinputflinger_base.so (android::(anonymous namespace)::InputThreadImpl::threadLoop()+18)
  native: #05 pc 0000000000013b10  /system/lib64/libutils.so (android::Thread::_threadLoop(void*)+224)
  native: #06 pc 00000000000df63c  /system/lib64/libandroid_runtime.so (android::AndroidRuntime::javaThreadShell(void*)+140)
  native: #07 pc 00000000000133d9  /system/lib64/libutils.so (thread_data_t::trampoline(thread_data_t const*)+425)
```

Загрузки процессора нет: запись вытеснена из архива.

