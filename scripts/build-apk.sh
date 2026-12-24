#!/usr/bin/env bash
# Builds MRT1 WITHOUT Gradle, using the official Android command-line pieces:
#   aapt2 (resources + manifest + R.java) -> javac (R) + kotlinc (app) -> R8 (shrink, dex, kotlin-stdlib bundled)
#   -> zipalign -> apksigner (v1+v2+v3).
# Required env (see scripts/env.example.sh):
#   ANDROID_JAR   platforms/android-29/android.jar
#   KOTLINC       kotlinc launcher (Kotlin 1.9+ / 2.x), KOTLIN_STDLIB its lib/kotlin-stdlib.jar
#   R8_JAR        com.android.tools:r8 jar
#   AAPT2, ZIPALIGN, APKSIGNER_JAR (build-tools)
#   KEY_PEM + CERT_PEM (PKCS#8 key + X.509 cert)  OR  KEYSTORE (+KS_PASS, KS_ALIAS) for signing
# Output: $OUT_APK (default build/MRT1-v1.0.0.apk)
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
[ -f "$ROOT/local.properties.sh" ] && source "$ROOT/local.properties.sh"
: "${ANDROID_JAR:?}"; : "${KOTLINC:?}"; : "${R8_JAR:?}"; : "${AAPT2:?}"; : "${ZIPALIGN:?}"; : "${APKSIGNER_JAR:?}"
KOTLIN_STDLIB="${KOTLIN_STDLIB:-$(dirname "$KOTLINC")/../lib/kotlin-stdlib.jar}"
VERSION_CODE=1; VERSION_NAME=1.0.0; PKG=com.mrt.jarvis; MIN_SDK=28; TARGET_SDK=29
OUT_APK="${OUT_APK:-$ROOT/build/MRT1-v$VERSION_NAME.apk}"
M="$ROOT/app/src/main"
W="$ROOT/build/apk"; rm -rf "$W"; mkdir -p "$W"/{gen,rclasses,dex} "$(dirname "$OUT_APK")"

echo "== aapt2"
sed "s|<manifest |<manifest package=\"$PKG\" |" "$M/AndroidManifest.xml" > "$W/AndroidManifest.xml"
"$AAPT2" compile --dir "$M/res" -o "$W/res.zip"
"$AAPT2" link -o "$W/base.apk" -I "$ANDROID_JAR" --manifest "$W/AndroidManifest.xml" -A "$M/assets" \
  --min-sdk-version $MIN_SDK --target-sdk-version $TARGET_SDK --version-code $VERSION_CODE --version-name $VERSION_NAME \
  --java "$W/gen" --proguard "$W/aapt-rules.pro" -0 ttf "$W/res.zip"

echo "== javac R + kotlinc"
javac --release 8 -nowarn -d "$W/rclasses" $(find "$W/gen" -name '*.java')
(cd "$W/rclasses" && jar cf "$W/r.jar" .)
"$KOTLINC" -nowarn -jvm-target 1.8 -no-reflect -cp "$ANDROID_JAR:$W/r.jar" -d "$W/app.jar" $(find "$M/java" -name '*.kt') 2>&1 | grep -v '^warning:' || true
[ -f "$W/app.jar" ] || { echo "kotlinc failed"; exit 1; }

echo "== R8 (shrink + dex, kotlin-stdlib bundled)"
java -cp "$R8_JAR" com.android.tools.r8.R8 --release --min-api $MIN_SDK --lib "$ANDROID_JAR" \
  --pg-conf "$ROOT/app/proguard-rules.pro" --pg-conf "$W/aapt-rules.pro" \
  --output "$W/dex" "$W/app.jar" "$W/r.jar" "$KOTLIN_STDLIB"
(cd "$W/dex" && zip -q -j "$W/base.apk" classes*.dex)

echo "== zipalign + sign"
"$ZIPALIGN" -f -p 4 "$W/base.apk" "$W/aligned.apk"
if [ -n "${KEY_PEM:-}" ]; then
  openssl pkcs12 -export -in "$CERT_PEM" -inkey "$KEY_PEM" -name mrt -out "$W/ks.p12" -passout pass:mrt1build
  KEYSTORE="$W/ks.p12"; KS_PASS=mrt1build; KS_TYPE=PKCS12
fi
: "${KEYSTORE:?set KEY_PEM+CERT_PEM or KEYSTORE}"
java -jar "$APKSIGNER_JAR" sign --ks "$KEYSTORE" --ks-type "${KS_TYPE:-PKCS12}" --ks-pass "pass:${KS_PASS:?}" ${KS_ALIAS:+--ks-key-alias "$KS_ALIAS"} \
  --v1-signing-enabled true --v2-signing-enabled true --v3-signing-enabled true --min-sdk-version $MIN_SDK \
  --out "$OUT_APK" "$W/aligned.apk"
rm -f "$W/ks.p12"
java -jar "$APKSIGNER_JAR" verify --min-sdk-version $MIN_SDK "$OUT_APK"
echo "Built $OUT_APK ($(stat -c %s "$OUT_APK") bytes)"
