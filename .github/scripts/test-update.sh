#!/usr/bin/env bash
# Hosted CI only. Test copies never use the permanent signing identity.
set -euo pipefail
[[ "$GITHUB_ACTIONS" == true && "$RUNNER_ENVIRONMENT" == github-hosted ]]
work="$RUNNER_TEMP/upgrade"
tools="$ANDROID_HOME/build-tools/35.0.0"
export PATH="$ANDROID_HOME/emulator:$ANDROID_HOME/platform-tools:$PATH"
umask 077
export ALOEIL_TEST_PASS
ALOEIL_TEST_PASS=$(openssl rand -hex 24)
keytool -genkeypair -noprompt -keystore "$work/test.p12" -storetype PKCS12 \
  -storepass:env ALOEIL_TEST_PASS -alias ephemeral -dname "CN=Synthetic CI" \
  -keyalg RSA -keysize 2048 -validity 2
for name in baseline candidate fallback; do
  input="$work/$name.apk"
  if [[ "$name" == candidate ]]; then input=candidate/app-release-unsigned.apk; fi
  "$tools/apksigner" sign --ks "$work/test.p12" --ks-pass env:ALOEIL_TEST_PASS \
    --out "$work/$name-test.apk" "$input"
  "$tools/apksigner" verify "$work/$name-test.apk"
done
unset ALOEIL_TEST_PASS
rm "$work/test.p12"
(cd candidate && sha256sum -c app-release-unsigned.apk.sha256)

run_device() (
  api=$1
  image="system-images;android-$api;default;x86_64"
  sdkmanager "$image"
  export ANDROID_USER_HOME="$work/user-$api"
  export ANDROID_EMULATOR_HOME="$ANDROID_USER_HOME"
  export ANDROID_AVD_HOME="$ANDROID_USER_HOME/avd"
  mkdir -p "$ANDROID_AVD_HOME"
  name="aloeil$api"
  avd="$ANDROID_AVD_HOME/$name.avd"
  avdmanager create avd --name "$name" --package "$image" --path "$avd" --force <<< no
  test -s "$avd/config.ini"
  # Some tools index the AVD under a different user directory. Use the
  # absolute location of the profile actually created for this test.
  printf 'avd.ini.encoding=UTF-8\npath=%s\ntarget=android-%s\n' "$avd" "$api" > "$ANDROID_AVD_HOME/$name.ini"
  emulator -list-avds | grep -Fx "$name"
  emulator -avd "aloeil$api" -port 5580 -no-window -no-audio -no-boot-anim -memory 2048 -partition-size 2048 \
    -no-snapshot -gpu swiftshader_indirect -accel on >"$work/emulator-$api.log" 2>&1 &
  pid=$!
  trap 'kill "$pid" 2>/dev/null || true; wait "$pid" || true' EXIT
  for n in {1..150}; do
    if ! kill -0 "$pid" 2>/dev/null; then
      tail -40 "$work/emulator-$api.log"
      exit 1
    fi
    if [[ "$(adb -s emulator-5580 shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" == 1 ]]; then
      python3 .github/scripts/update-flow.py "$api" "$work"
      exit 0
    fi
    sleep 2
  done
  echo "Emulator did not finish booting on API $api" >&2
  exit 1
)

run_device 26
run_device 35
