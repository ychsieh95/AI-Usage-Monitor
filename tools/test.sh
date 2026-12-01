#!/usr/bin/env bash
# Runs the JVM unit tests and the bilingual history checks.
set -euo pipefail
cd "$(dirname "$0")/.."
export JAVA_HOME="${JAVA_HOME:-/usr/lib/jvm/java-17-openjdk-amd64}"
python3 tools/check-history.py
./gradlew --no-daemon -q :app:testDebugUnitTest
echo "unit tests: OK"
