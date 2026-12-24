#!/usr/bin/env bash
# JVM unit tests for the pure Kotlin parts (router, Jalali, decoder, repository) without Gradle.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
[ -f "$ROOT/local.properties.sh" ] && source "$ROOT/local.properties.sh"
: "${KOTLINC:?}"; : "${JUNIT_JAR:?}"; : "${HAMCREST_JAR:?}"; : "${JSON_JAR:?}"
STD="$(dirname "$KOTLINC")/../lib/kotlin-stdlib.jar"
S="$ROOT/app/src/main/java/com/mrt/jarvis"; T="$ROOT/app/src/test/java"
B="$ROOT/build/test"; rm -rf "$B"; mkdir -p "$B"
"$KOTLINC" -nowarn -cp "$JUNIT_JAR:$JSON_JAR" -d "$B/tests.jar" \
  "$S/dashboard/G.kt" "$S/dashboard/Persian.kt" "$S/dashboard/UiText.kt" \
  "$S/vehicle/VehicleModel.kt" "$S/vehicle/VehicleDataRepository.kt" "$S/vehicle/TripMath.kt" "$S/vehicle/DemoProvider.kt" \
  "$S/can/CanModel.kt" "$S/can/CanDecoder.kt" "$S/voice/CommandRouter.kt" "$S/ai/PromptBuilder.kt" \
  $(find "$T" -name '*.kt') 2>&1 | grep -v '^warning:' || true
cd "$ROOT"
java -cp "$B/tests.jar:$STD:$JUNIT_JAR:$HAMCREST_JAR:$JSON_JAR" org.junit.runner.JUnitCore \
  com.mrt.jarvis.voice.CommandRouterTest com.mrt.jarvis.dashboard.JalaliTest com.mrt.jarvis.can.CanDecoderTest com.mrt.jarvis.vehicle.RepositoryTest
