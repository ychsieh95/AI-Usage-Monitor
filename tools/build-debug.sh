#!/usr/bin/env bash
# Builds the debug APK into app/build/outputs/apk/debug/.
set -euo pipefail
cd "$(dirname "$0")/.."
export JAVA_HOME="${JAVA_HOME:-/usr/lib/jvm/java-17-openjdk-amd64}"
./gradlew --no-daemon -q :app:assembleDebug
ls -l app/build/outputs/apk/debug/*.apk
