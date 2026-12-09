#!/usr/bin/env bash
# Jarvis Launcher: yig'ish + telefonga o'rnatish
set -e
cd "$(dirname "$0")"

command -v java >/dev/null || { echo "XATO: Java 17 kerak (java topilmadi)"; exit 1; }
if [ -z "$ANDROID_HOME" ] && [ -z "$ANDROID_SDK_ROOT" ]; then
  echo "XATO: ANDROID_HOME o'rnatilmagan (README.md ni ko'ring)"; exit 1
fi

if [ -x ./gradlew ]; then G=./gradlew
elif command -v gradle >/dev/null; then G=gradle
else echo "XATO: gradle topilmadi (README.md ni ko'ring)"; exit 1; fi

$G assembleDebug

APK=app/build/outputs/apk/debug/app-debug.apk
echo
echo "APK tayyor: $APK"

if command -v adb >/dev/null && adb devices | grep -qw device; then
  adb install -r "$APK"
  # Jarvisni bosh ekran qilib belgilashga urinish (ba'zi telefonlarda ishlamaydi)
  adb shell cmd package set-home-activity com.jarvis.launcher/.MainActivity 2>/dev/null || true
  adb shell am start -a android.intent.action.MAIN -c android.intent.category.HOME 2>/dev/null || true
  echo "O'rnatildi. Home tugmasini bosing va Jarvis -> 'Doim' ni tanlang."
else
  echo "Telefon ulanmagan. USB orqali ulab, USB debugging yoqing va qayta ishga tushiring,"
  echo "yoki APK ni telefonga o'zingiz yuborib o'rnating."
fi
