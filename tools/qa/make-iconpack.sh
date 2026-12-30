#!/usr/bin/env bash
# Тестовый набор иконок: собирает APK без кода и ставит его на устройство.
#   ANDROID_HOME=... ADB_SERIAL=emulator-5554 tools/qa/make-iconpack.sh
set -euo pipefail
SDK=${ANDROID_HOME:?}; BT=$SDK/build-tools/35.0.0; JAR=$SDK/platforms/android-35/android.jar
W=$(mktemp -d); trap 'rm -rf "$W"' EXIT
mkdir -p "$W/res/drawable-nodpi" "$W/res/xml" "$W/res/values"
python3 - "$W/res/drawable-nodpi" <<'P'
import sys
from PIL import Image, ImageDraw
for name, color, shape in (("calendar", "#FFFFFF", "rect"), ("clock", "#FFFFFF", "circle"), ("folder", "#FFFFFF", "tri"), ("extra_star", "#FF7EB6", "circle")):
    image = Image.new("RGBA", (192, 192), (0, 0, 0, 0)); draw = ImageDraw.Draw(image)
    if shape == "rect": draw.rounded_rectangle((36, 36, 156, 156), 24, outline=color, width=14)
    if shape == "circle": draw.ellipse((36, 36, 156, 156), outline=color, width=14)
    if shape == "tri": draw.polygon([(96, 36), (156, 150), (36, 150)], fill=color)
    image.save(f"{sys.argv[1]}/{name}.png")
P
cat > "$W/res/xml/appfilter.xml" <<X
<resources>
  <item component="ComponentInfo{com.android.calendar/com.android.calendar.AllInOneActivity}" drawable="calendar"/>
  <item component="ComponentInfo{com.android.deskclock/com.android.deskclock.DeskClock}" drawable="clock"/>
  <item component="ComponentInfo{com.android.documentsui/com.android.documentsui.LauncherActivity}" drawable="folder"/>
  <item component="ComponentInfo{broken" drawable="missing_drawable"/>
  <item component="ComponentInfo{com.android.dialer/com.android.dialer.main.impl.MainActivity}" drawable="extra_star"/>
</resources>
X
echo '<resources><string name="app_name">QA Icons</string></resources>' > "$W/res/values/strings.xml"
cat > "$W/AndroidManifest.xml" <<X
<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="dev.better.qa.icons" android:versionCode="1" android:versionName="1">
  <uses-sdk android:minSdkVersion="29" android:targetSdkVersion="33"/>
  <application android:label="@string/app_name" android:hasCode="false">
    <activity android:name=".Theme" android:exported="true"><intent-filter><action android:name="org.adw.launcher.THEMES"/><category android:name="android.intent.category.DEFAULT"/></intent-filter></activity>
  </application>
</manifest>
X
"$BT/aapt2" compile --dir "$W/res" -o "$W/res.zip"
"$BT/aapt2" link -I "$JAR" --manifest "$W/AndroidManifest.xml" -o "$W/raw.apk" "$W/res.zip"
"$BT/zipalign" -f 4 "$W/raw.apk" "$W/aligned.apk"
KEY=$HOME/.android/debug.keystore
"$BT/apksigner" sign --ks "$KEY" --ks-pass pass:android --out "$W/icons.apk" "$W/aligned.apk"
"$SDK/platform-tools/adb" -s "${ADB_SERIAL:-emulator-5554}" install -r "$W/icons.apk"
