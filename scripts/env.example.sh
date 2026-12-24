# Copy to local.properties.sh (git-ignored) and adjust paths. Sourced by scripts/build-apk.sh and scripts/test.sh.
export JAVA_HOME=/path/to/jdk-17
export PATH=$JAVA_HOME/bin:$PATH
export ANDROID_JAR=$ANDROID_SDK_ROOT/platforms/android-29/android.jar
export AAPT2=$ANDROID_SDK_ROOT/build-tools/34.0.0/aapt2
export ZIPALIGN=$ANDROID_SDK_ROOT/build-tools/34.0.0/zipalign
export APKSIGNER_JAR=$ANDROID_SDK_ROOT/build-tools/34.0.0/lib/apksigner.jar
export R8_JAR=/path/to/r8.jar                  # https://maven.google.com com.android.tools:r8
export KOTLINC=/path/to/kotlinc/bin/kotlinc    # https://github.com/JetBrains/kotlin/releases
export JUNIT_JAR=/path/to/junit-4.13.2.jar HAMCREST_JAR=/path/to/hamcrest-core-1.3.jar JSON_JAR=/path/to/json-20231013.jar
# signing: either a PEM key pair ...
export KEY_PEM=/secure/path/release.key.pem CERT_PEM=/secure/path/release.cert.pem
# ... or a keystore
# export KEYSTORE=/secure/path/release.p12 KS_PASS=changeit KS_ALIAS=mrt
