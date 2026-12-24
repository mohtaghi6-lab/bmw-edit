#!/usr/bin/env bash
# QA only: compiles the pure renderer sources + Java2D G and writes PNG screenshots.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
: "${KOTLINC:=$ROOT/../tools/kotlinc/bin/kotlinc}"
OUT="${1:-/workspace/work/qa}"; W="${2:-1080}"; H="${3:-600}"
B="$ROOT/build/qa"; rm -rf "$B"; mkdir -p "$B"
S="$ROOT/app/src/main/java/com/mrt/jarvis"
"$KOTLINC" -nowarn -d "$B/qa.jar" \
  "$S/dashboard/G.kt" "$S/dashboard/Persian.kt" "$S/dashboard/UiText.kt" "$S/dashboard/DisplayState.kt" "$S/dashboard/DashboardRenderer.kt" \
  "$S/vehicle/VehicleModel.kt" "$S/vehicle/VehicleDataRepository.kt" "$S/vehicle/DemoProvider.kt" "$S/vehicle/TripMath.kt" \
  "$S/can/CanModel.kt" "$S/voice/CommandRouter.kt" "$S/diagnostics/DiagnosticsRenderer.kt" \
  "$ROOT/app/src/test/java/com/mrt/jarvis/StringsXml.kt" "$ROOT/qa/J2DG.kt" "$ROOT/qa/Shot.kt" 2>&1 | grep -v '^warning' || true
java -Djava.awt.headless=true -cp "$B/qa.jar:$(dirname "$KOTLINC")/../lib/kotlin-stdlib.jar" ShotKt "$OUT" "$W" "$H"
