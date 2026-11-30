#!/usr/bin/env bash
# Сценарій перевірки на емуляторі: запуск, проходження вкладок, скріншоти і лог падінь.
set -x
OUT=ui-out
mkdir -p $OUT
shot() { sleep "${2:-4}"; adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml "$OUT/$1.xml" >/dev/null 2>&1; adb shell am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS >/dev/null 2>&1; adb exec-out screencap -p > "$OUT/$1.png"; adb logcat -d -b crash > "$OUT/crash.txt"; }
tap() { python3 tools/ui/tap.py "$1"; }
adb install -r EfirUZ.apk
adb shell pm grant uz.efir.tv android.permission.POST_NOTIFICATIONS || true
adb logcat -c; adb logcat -b crash -c
adb shell am start -n uz.efir.tv/.ui.MainActivity
shot 01-splash 2
shot 02-home 50
adb shell input swipe 540 1800 540 700 400; shot 03-home-scroll 4
# Довге натискання на картку каналу: меню.
adb shell input swipe 200 1500 200 1500 900; shot 04-channel-menu 3
adb shell input keyevent KEYCODE_BACK; sleep 2
tap "Kanallar";   shot 05-channels 6
tap "Xususiy";    shot 06-channels-private 3
tap "Hududlar";   shot 07-regions 5
tap "Sevimlilar"; shot 08-favorites 4
tap "Yana";       shot 09-more 4
adb shell input swipe 540 1800 540 500 400; shot 10-more-scroll 3
tap "Asosiy"; shot 11-home-again 4
tap "Teledastur"; shot 12-guide 8
adb shell input keyevent KEYCODE_BACK; sleep 3
tap "Kanallar"; sleep 3; adb shell input tap 540 900; shot 13-player 20
adb shell input swipe 540 1800 540 1100 300; sleep 1; adb shell input tap 540 1300; shot 14-programme-sheet 3
adb shell input keyevent KEYCODE_BACK; sleep 2
adb shell settings put system accelerometer_rotation 0; adb shell settings put system user_rotation 1; shot 15-fullscreen 8
adb shell input tap 1200 500; shot 16-fullscreen-controls 1
adb shell settings put system user_rotation 0; shot 17-portrait-again 5
adb shell input keyevent KEYCODE_BACK; shot 18-back-home 4
# Планшет / телевізор: широкий екран.
adb shell wm size 2560x1600; adb shell wm density 320; shot 19-tablet 8
tap "Kanallar"; shot 20-tablet-channels 4
adb shell wm size reset; adb shell wm density reset; sleep 3
adb shell input keyevent KEYCODE_BACK; sleep 1; adb shell am start -n uz.efir.tv/.ui.MainActivity; sleep 4
# Перемикання на російську: додаток перезапускається.
tap "Yana"; sleep 2; tap "Русский"; sleep 3
adb shell am start -n uz.efir.tv/.ui.MainActivity
shot 21-ru-home 25
tap "Каналы"; shot 22-ru-channels 5
tap "Ещё"; shot 23-ru-more 4
# Тексти екранів у лог job-а (щоб переглянути без завантаження артефакту).
for f in $OUT/*.xml; do echo "=== $f"; grep -o 'text="[^"]*"' "$f" | sed 's/text="//;s/"$//' | grep . | head -60; done
adb logcat -d | grep -E "Efir|uz.efir|AndroidRuntime" | tail -300 > $OUT/app-log.txt
adb logcat -d -b crash > $OUT/crash.txt
exit 0
