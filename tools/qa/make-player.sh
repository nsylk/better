#!/usr/bin/env bash
# Два тестовых плеера без звука: собирает их и ставит на устройство.
#   вместо YouTube Music  упрямый: чужих к службе не пускает, сессия видна только после первого «играть»
#   вместо Яндекс Музыки  обычный
#   ANDROID_HOME=... ADB_SERIAL=emulator-5554 tools/qa/make-player.sh [папка для APK, тогда без установки]
set -euo pipefail
SDK=${ANDROID_HOME:?}; BT=$SDK/build-tools/35.0.0; JAR=$SDK/platforms/android-35/android.jar
SRC=$(cd "$(dirname "$0")/player" && pwd); W=$(mktemp -d); trap 'rm -rf "$W"' EXIT
mkdir -p "$W/classes"
javac -nowarn -source 11 -target 11 -classpath "$JAR" -d "$W/classes" "$SRC"/*.java 2>&1 | grep -v -E "^(warning|Note|Picked)|warnings?$" || true
"$BT/d8" --lib "$JAR" --min-api 29 --output "$W" $(find "$W/classes" -name '*.class') 2>&1 | grep -v Picked || true
build() { # пакет, имя, упрямый
    cat > "$W/AndroidManifest.xml" <<X
<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="$1" android:versionCode="1" android:versionName="1">
  <uses-sdk android:minSdkVersion="29" android:targetSdkVersion="33"/>
  <uses-permission android:name="android.permission.FOREGROUND_SERVICE"/>
  <application android:label="$2" android:appCategory="audio">
    <meta-data android:name="strictBrowser" android:value="$3"/>
    <meta-data android:name="lazySession" android:value="$3"/>
    <activity android:name="dev.better.qa.player.MainActivity" android:exported="true" android:launchMode="singleTask">
      <intent-filter><action android:name="android.intent.action.MAIN"/><category android:name="android.intent.category.LAUNCHER"/></intent-filter>
    </activity>
    <service android:name="dev.better.qa.player.PlayerService" android:exported="true" android:foregroundServiceType="mediaPlayback">
      <intent-filter><action android:name="android.media.browse.MediaBrowserService"/></intent-filter>
    </service>
    <receiver android:name="dev.better.qa.player.MediaButton" android:exported="true">
      <intent-filter><action android:name="android.intent.action.MEDIA_BUTTON"/></intent-filter>
    </receiver>
  </application>
</manifest>
X
    "$BT/aapt2" link -I "$JAR" --manifest "$W/AndroidManifest.xml" -o "$W/raw.apk"
    (cd "$W" && zip -q raw.apk classes.dex)
    "$BT/zipalign" -f 4 "$W/raw.apk" "$W/aligned.apk"
    "$BT/apksigner" sign --ks "$HOME/.android/debug.keystore" --ks-pass pass:android --out "$W/$1.apk" "$W/aligned.apk" 2>&1 | grep -v Picked || true
    if [[ -n "${OUT:-}" ]]; then cp "$W/$1.apk" "$OUT/"; else "$SDK/platform-tools/adb" -s "${ADB_SERIAL:-emulator-5554}" install -r "$W/$1.apk"; fi
}
OUT=${1:-}
if [[ -z "$OUT" ]]; then
    hardware=$("$SDK/platform-tools/adb" -s "${ADB_SERIAL:-emulator-5554}" shell getprop ro.hardware | tr -d '\r')
    [[ "$hardware" == ranchu || "$hardware" == goldfish ]] || { echo "Это не эмулятор ($hardware): замена настоящего плеера отменена" >&2; exit 1; }
fi
# Имена пакетов настоящие: лаунчер знает только эти источники. Ставить только на эмулятор.
build com.google.android.apps.youtube.music "YouTube Music" true
build ru.yandex.music "Яндекс Музыка" false
