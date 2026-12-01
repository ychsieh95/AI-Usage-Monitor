#!/usr/bin/env bash
set -Eeuo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../../.." && pwd)"
APP_ID="cc.holey.aiusagemonitor"
COMPONENT="$APP_ID/.ScreenshotDemoActivity"
DEMO_PROCESS="$APP_ID:screenshot"
LOG_TAG="ScreenshotDemo"
ALL_SCENARIOS="dashboard,history,card-settings,settings,widget-settings,dark-theme"
SCENARIOS="$ALL_SCENARIOS"
LOCALE="all"
OUTPUT="$ROOT/docs/store-listing/screenshots/app"
AVD=""
SERIAL=""
NO_START=false
KEEP_EMULATOR=false
TIMEOUT=180
STARTED_PID=""
EMULATOR_LOG=""
OLD_ACCELEROMETER=""
OLD_ROTATION=""
OLD_SYSUI_DEMO=""
SYSUI_DEMO_ACTIVE=false

usage() {
    cat <<'EOF'
Usage: docs/store-listing/screenshots/capture.sh [options]
  --avd NAME             Start or select this existing AVD.
  --serial SERIAL        Use this already-running emulator (never a phone).
  --output DIRECTORY     PNG root (default: docs/store-listing/screenshots/app).
                         Each locale is written to its own subdirectory.
  --locale all|zh-TW|en-US
                         Capture both languages or one locale (default: all).
  --scenarios LIST       Comma-separated subset: dashboard,history,
                         card-settings,settings,widget-settings,dark-theme.
  --no-start             Do not start an emulator; requires --serial.
  --keep-emulator        Keep an emulator started by this script running.
  --timeout SECONDS      Boot/readiness timeout (default: 180).
  --help                 Show this help.

The script builds the debug app, installs it, opens fictional demo scenarios
in the isolated :screenshot process without tapping, waits for a logcat
readiness marker, and validates every PNG. The status bar uses Android's
System UI demo mode (09:41, full battery) and is restored afterwards. The
home-screen widget and the always-on notification are not captured: they
read the real repository, and the demo never feeds them fictional data.
EOF
}

die() { printf 'ERROR: %s\n' "$*" >&2; exit 1; }
cleanup() {
    local status=$?
    if [[ -n "$SERIAL" && "$SYSUI_DEMO_ACTIVE" == true ]]; then
        "$ADB" -s "$SERIAL" shell am broadcast -a com.android.systemui.demo -e command exit >/dev/null 2>&1 || true
        "$ADB" -s "$SERIAL" shell settings put global sysui_demo_allowed "${OLD_SYSUI_DEMO:-0}" >/dev/null 2>&1 || true
    fi
    if [[ -n "$SERIAL" && -n "$OLD_ACCELEROMETER" ]]; then
        "$ADB" -s "$SERIAL" shell settings put system accelerometer_rotation "$OLD_ACCELEROMETER" >/dev/null 2>&1 || true
        "$ADB" -s "$SERIAL" shell settings put system user_rotation "$OLD_ROTATION" >/dev/null 2>&1 || true
    fi
    if [[ -n "$SERIAL" ]]; then
        "$ADB" -s "$SERIAL" shell am force-stop "$APP_ID" >/dev/null 2>&1 || true
    fi
    if [[ -n "$STARTED_PID" && "$KEEP_EMULATOR" == false && -n "$SERIAL" ]]; then
        "$ADB" -s "$SERIAL" emu kill >/dev/null 2>&1 || true
        wait "$STARTED_PID" 2>/dev/null || true
    fi
    exit "$status"
}
trap cleanup EXIT INT TERM

while (($#)); do
    case "$1" in
        --avd) [[ $# -ge 2 ]] || die "--avd needs a value"; AVD=$2; shift 2 ;;
        --serial) [[ $# -ge 2 ]] || die "--serial needs a value"; SERIAL=$2; shift 2 ;;
        --output) [[ $# -ge 2 ]] || die "--output needs a value"; OUTPUT=$2; shift 2 ;;
        --locale) [[ $# -ge 2 ]] || die "--locale needs a value"; LOCALE=$2; shift 2 ;;
        --scenarios) [[ $# -ge 2 ]] || die "--scenarios needs a value"; SCENARIOS=$2; shift 2 ;;
        --timeout) [[ $# -ge 2 ]] || die "--timeout needs a value"; TIMEOUT=$2; shift 2 ;;
        --no-start) NO_START=true; shift ;;
        --keep-emulator) KEEP_EMULATOR=true; shift ;;
        --help|-h) usage; exit 0 ;;
        *) die "unknown argument: $1 (use --help)" ;;
    esac
done

[[ "$LOCALE" == all || "$LOCALE" == zh-TW || "$LOCALE" == en-US ]] || die "unsupported locale: $LOCALE"
[[ "$TIMEOUT" =~ ^[1-9][0-9]*$ ]] || die "--timeout must be a positive integer"
[[ -n "$SCENARIOS" ]] || die "--scenarios cannot be empty"
IFS=',' read -r -a scenario_list <<< "$SCENARIOS"
declare -A filenames=( [dashboard]="01-dashboard.png" [history]="02-history.png"
    [card-settings]="03-card-settings.png" [settings]="04-settings.png"
    [widget-settings]="05-widget-settings.png" [dark-theme]="06-dark-theme.png" )
for scenario in "${scenario_list[@]}"; do
    [[ -n "${filenames[$scenario]:-}" ]] || die "unsupported scenario: $scenario"
done
[[ "$NO_START" == false || -n "$SERIAL" ]] || die "--no-start requires --serial"
[[ -z "$SERIAL" || -z "$AVD" ]] || die "use either --serial or --avd, not both"

SDK="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-$HOME/Android/Sdk}}"
ADB="$SDK/platform-tools/adb"
EMULATOR="$SDK/emulator/emulator"
[[ -x "$ADB" ]] || ADB="$(command -v adb || true)"
[[ -n "$ADB" && -x "$ADB" ]] || die "adb not found; set ANDROID_SDK_ROOT or ANDROID_HOME"
if [[ -z "$SERIAL" ]]; then
    [[ -n "$AVD" ]] || die "select an emulator explicitly with --avd or --serial"
    [[ -x "$EMULATOR" ]] || EMULATOR="$(command -v emulator || true)"
    [[ -n "$EMULATOR" && -x "$EMULATOR" ]] || die "emulator not found in the selected SDK or PATH"
    "$EMULATOR" -list-avds | grep -Fxq "$AVD" || die "AVD '$AVD' does not exist; list AVDs with: $EMULATOR -list-avds"
    mapfile -t adb_device_lines < <("$ADB" devices | tail -n +2)
    matching_serials=()
    for line in "${adb_device_lines[@]}"; do
        read -r candidate device_state _ <<< "$line"
        [[ "$candidate" == emulator-* && "$device_state" == device ]] || continue
        running_avd="$("$ADB" -s "$candidate" emu avd name 2>/dev/null | sed -n '1{s/\r$//;p;}')"
        if [[ "$running_avd" == "$AVD" ]]; then matching_serials+=("$candidate"); fi
    done
    if ((${#matching_serials[@]} > 1)); then
        die "multiple running emulators use AVD '$AVD'; select one with --serial"
    elif ((${#matching_serials[@]} == 1)); then
        SERIAL="${matching_serials[0]}"
        printf 'Using running AVD %s as %s.\n' "$AVD" "$SERIAL"
    else
        for port in $(seq 5554 2 5682); do
            candidate="emulator-$port"
            if ! printf '%s\n' "${adb_device_lines[@]}" | awk '{print $1}' | grep -Fxq "$candidate"; then SERIAL=$candidate; break; fi
        done
        [[ -n "$SERIAL" ]] || die "no free emulator console port is available"
        printf 'Starting AVD %s as %s...\n' "$AVD" "$SERIAL"
        EMULATOR_LOG="${TMPDIR:-/tmp}/ai-usage-monitor-emulator-${SERIAL}.log"
        "$EMULATOR" -avd "$AVD" -port "${SERIAL#emulator-}" -no-snapshot-save -no-boot-anim >"$EMULATOR_LOG" 2>&1 &
        STARTED_PID=$!
    fi
fi

deadline=$((SECONDS + TIMEOUT))
while ((SECONDS < deadline)); do
    if [[ -n "$STARTED_PID" ]] && ! kill -0 "$STARTED_PID" 2>/dev/null; then
        printf 'Emulator process exited before boot. Log: %s\n' "$EMULATOR_LOG" >&2
        tail -40 "$EMULATOR_LOG" >&2 || true
        die "AVD '$AVD' failed to start"
    fi
    state="$("$ADB" -s "$SERIAL" get-state 2>/dev/null || true)"
    boot="$("$ADB" -s "$SERIAL" shell getprop sys.boot_completed 2>/dev/null | tr -d '\r' || true)"
    [[ "$state" == device && "$boot" == 1 ]] && break
    sleep 2
done
[[ "${state:-}" == device && "${boot:-}" == 1 ]] || die "emulator $SERIAL did not finish booting in ${TIMEOUT}s"
[[ "$("$ADB" -s "$SERIAL" shell getprop ro.kernel.qemu | tr -d '\r')" == 1 ]] || die "$SERIAL is not an emulator; physical devices are never accepted"

printf 'Building debug APK...\n'
(cd "$ROOT" && bash tools/build-debug.sh)
APK="$ROOT/app/build/outputs/apk/debug/app-debug.apk"
[[ -s "$APK" ]] || die "debug APK was not created at $APK"
install_output="$("$ADB" -s "$SERIAL" install -r "$APK" 2>&1)" || die "APK installation failed on $SERIAL (an install signed with a different key must be removed manually): $install_output"
mkdir -p "$OUTPUT"
OLD_ACCELEROMETER="$("$ADB" -s "$SERIAL" shell settings get system accelerometer_rotation | tr -d '\r')"
OLD_ROTATION="$("$ADB" -s "$SERIAL" shell settings get system user_rotation | tr -d '\r')"
"$ADB" -s "$SERIAL" shell settings put system accelerometer_rotation 0 >/dev/null
"$ADB" -s "$SERIAL" shell settings put system user_rotation 0 >/dev/null

# A fixed, tidy status bar that matches the fixture clock. Restored by cleanup().
OLD_SYSUI_DEMO="$("$ADB" -s "$SERIAL" shell settings get global sysui_demo_allowed | tr -d '\r')"
[[ "$OLD_SYSUI_DEMO" == null ]] && OLD_SYSUI_DEMO=0
"$ADB" -s "$SERIAL" shell settings put global sysui_demo_allowed 1 >/dev/null
SYSUI_DEMO_ACTIVE=true
demo() { "$ADB" -s "$SERIAL" shell am broadcast -a com.android.systemui.demo -e command "$@" >/dev/null; }
demo enter
demo clock -e hhmm 0941
demo battery -e level 100 -e plugged false
demo network -e wifi show -e level 4 -e mobile hide
demo notifications -e visible false

if [[ "$LOCALE" == all ]]; then locales=(en-US zh-TW); else locales=("$LOCALE"); fi
captured=0
for locale in "${locales[@]}"; do
    locale_output="$OUTPUT/$locale"
    mkdir -p "$locale_output"
    for scenario in "${scenario_list[@]}"; do
        marker="screenshot-ready:$scenario"
        "$ADB" -s "$SERIAL" shell am force-stop "$APP_ID"
        "$ADB" -s "$SERIAL" logcat -c
        start_output="$("$ADB" -s "$SERIAL" shell am start -W -n "$COMPONENT" --es scenario "$scenario" --es locale "$locale" 2>&1)" || die "could not start '$locale/$scenario': $start_output"
        deadline=$((SECONDS + 30)); ready=false
        while ((SECONDS < deadline)); do
            log="$("$ADB" -s "$SERIAL" logcat -d -s "$LOG_TAG:*" 2>/dev/null || true)"
            if grep -Fq "$marker" <<< "$log"; then ready=true; break; fi
            if grep -Fq "Unsupported screenshot" <<< "$log"; then die "demo rejected '$locale/$scenario': $log"; fi
            sleep 1
        done
        [[ "$ready" == true ]] || die "scenario '$locale/$scenario' did not report ready state"
        process="$("$ADB" -s "$SERIAL" shell pidof "$DEMO_PROCESS" | tr -d '\r' || true)"
        [[ -n "$process" ]] || die "scenario '$locale/$scenario' is not running in the isolated $DEMO_PROCESS process"
        file="$locale_output/${filenames[$scenario]}"
        "$ADB" -s "$SERIAL" exec-out screencap -p > "$file"
        dimensions="$(python3 - "$file" <<'PY'
import struct, sys
p = open(sys.argv[1], 'rb').read(24)
if len(p) != 24 or p[:8] != b'\x89PNG\r\n\x1a\n' or p[12:16] != b'IHDR':
    raise SystemExit(1)
w, h = struct.unpack('>II', p[16:24])
if w < 1 or h < 1 or h <= w:
    raise SystemExit(2)
print(f'{w}x{h}')
PY
)" || die "invalid or non-portrait PNG for '$locale/$scenario': $file"
        printf 'OK  %-28s %s  %s\n' "$locale/$scenario" "$dimensions" "$file"
        captured=$((captured + 1))
    done
done

printf 'Captured %d screenshot(s) from %s with fictional %s fixtures.\n' "$captured" "$SERIAL" "$LOCALE"
