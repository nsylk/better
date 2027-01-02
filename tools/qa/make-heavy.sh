#!/usr/bin/env bash
# Тестовое приложение с заданным поведением для проверок слота: долгий старт, долгий первый кадр, запрет снимков, падение.
# Свойства описаны в heavy/MainActivity.java, задаются через adb shell setprop debug.qa.<имя> <число>.
#   ANDROID_HOME=... ADB_SERIAL=emulator-5554 tools/qa/make-heavy.sh <пакет> <имя>
#   HEIGHTS=1 перед командой    разные ресурсы через каждые 20 dp высоты: Android пересоздаёт приложение при смене высоты слота, D53
# Имя пакета можно взять настоящее, чтобы лаунчер узнал приложение. Ставится только на эмулятор.
set -euo pipefail
PKG=${1:?пакет} LABEL=${2:?имя}; SDK=${ANDROID_HOME:?}; BT=$SDK/build-tools/35.0.0; JAR=$SDK/platforms/android-35/android.jar
ADB=("$SDK/platform-tools/adb" -s "${ADB_SERIAL:-emulator-5554}"); SRC=$(cd "$(dirname "$0")/heavy" && pwd); W=$(mktemp -d); trap 'rm -rf "$W"' EXIT
if [[ -z "${ONLY_BUILD:-}" ]]; then
    hardware=$("${ADB[@]}" shell getprop ro.hardware | tr -d '\r')
    [[ "$hardware" == ranchu || "$hardware" == goldfish ]] || { echo "Это не эмулятор ($hardware): замена настоящего приложения отменена" >&2; exit 1; }
fi
mkdir -p "$W/classes"
javac -nowarn -source 11 -target 11 -classpath "$JAR" -d "$W/classes" "$SRC"/*.java 2>&1 | grep -v -E "^(warning|Note|Picked)|warnings?$" || true
"$BT/d8" --lib "$JAR" --min-api 29 --output "$W" $(find "$W/classes" -name '*.class') 2>&1 | grep -v Picked || true
cat > "$W/AndroidManifest.xml" <<X
<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="$PKG" android:versionCode="2" android:versionName="2">
  <uses-sdk android:minSdkVersion="29" android:targetSdkVersion="33"/>
  <application android:label="$LABEL" android:appCategory="maps">
    <activity android:name="dev.better.qa.heavy.MainActivity" android:exported="true" android:launchMode="singleTask">
      <intent-filter><action android:name="android.intent.action.MAIN"/><category android:name="android.intent.category.LAUNCHER"/></intent-filter>
    </activity>
  </application>
</manifest>
X
RES=()
if [[ -n "${HEIGHTS:-}" ]]; then
    for h in "" $(seq -f -h%gdp 500 20 760); do
        mkdir -p "$W/res/values$h"; echo "<resources><string name=\"height\">${h:-base}</string></resources>" > "$W/res/values$h/height.xml"
    done
    "$BT/aapt2" compile --dir "$W/res" -o "$W/res.zip"; RES=("$W/res.zip")
fi
"$BT/aapt2" link -I "$JAR" --manifest "$W/AndroidManifest.xml" -o "$W/raw.apk" ${RES[@]+"${RES[@]}"}
(cd "$W" && zip -q raw.apk classes.dex); "$BT/zipalign" -f 4 "$W/raw.apk" "$W/aligned.apk"
"$BT/apksigner" sign --ks "$HOME/.android/debug.keystore" --ks-pass pass:android --out "$W/$PKG.apk" "$W/aligned.apk" 2>&1 | grep -v Picked || true
if [[ -n "${ONLY_BUILD:-}" ]]; then cp "$W/$PKG.apk" "$ONLY_BUILD/"; else "${ADB[@]}" install -r "$W/$PKG.apk"; fi
