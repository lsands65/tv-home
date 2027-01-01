#!/usr/bin/env bash
# Starts an emulated TV without a window: tests/start_tv.sh <api level>. Needs ANDROID_HOME and KVM.
set -euo pipefail
api=$1
image="system-images;android-$api;android-tv;x86"
bin="$ANDROID_HOME/cmdline-tools/latest/bin"
# Said out loud, because avdmanager and the emulator do not always look in the same place.
export ANDROID_AVD_HOME="$HOME/.android/avd"
mkdir -p "$ANDROID_AVD_HOME"

# "yes" ends with an error once nobody listens any more, which is fine.
get() { (yes 2>/dev/null || true) | "$bin/sdkmanager" --install "$image" emulator platform-tools > /dev/null; }
# Google's download arrives broken now and then.
get || { sleep 10; get; } || { sleep 30; get; }
echo no | "$bin/avdmanager" create avd --force --name tv --package "$image" --device tv_1080p
# The TV trusts the key that is there when it starts, so that has to be made first.
adb="$ANDROID_HOME/platform-tools/adb"
"$adb" kill-server 2>/dev/null || true
[ -f "$HOME/.android/adbkey" ] || "$adb" keygen "$HOME/.android/adbkey"
[ -f "$HOME/.android/adbkey.pub" ] || "$adb" pubkey "$HOME/.android/adbkey" > "$HOME/.android/adbkey.pub"
"$adb" start-server
"$ANDROID_HOME/emulator/emulator" -avd tv -no-window -no-audio -no-boot-anim -no-snapshot \
  -gpu swiftshader_indirect -memory 3072 -partition-size 4096 > emulator.log 2>&1 &

for _ in $(seq 150); do
  if [ "$("$adb" shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = 1 ]; then
    echo "The TV is on: Android $("$adb" shell getprop ro.build.version.release)"
    exit 0
  fi
  sleep 2
done
echo "The TV did not start"
tail -50 emulator.log
exit 1
