#!/usr/bin/env bash
# Offline verification of the Android-independent layers, for environments without the Android SDK.
#  1. cargo test + clippy for rust/tube-core
#  2. Compiles app/src/main/.../{core,nativecore} + app/src/test/.../{core,testing} with the Kotlin
#     compiler bundled in a local Gradle install, against a JUnit-4 shim, and runs the tests.
#  3. Runs the JNI contract check against the host build of libtube_core.
# This does NOT replace `./gradlew testDebugUnitTest` / `connectedDebugAndroidTest`.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
GRADLE_LIB="${GRADLE_LIB:-$(dirname "$(readlink -f "$(command -v gradle)")")/../lib}"
OUT="$(mktemp -d)"
CP="$(ls "$GRADLE_LIB"/kotlin-stdlib-*.jar "$GRADLE_LIB"/kotlinx-coroutines-core-jvm-*.jar \
       "$GRADLE_LIB"/kotlinx-serialization-core-jvm-*.jar "$GRADLE_LIB"/kotlinx-serialization-json-jvm-*.jar | tr '\n' ':')"
KC_CP="$(ls "$GRADLE_LIB"/kotlin-compiler-embeddable-*.jar "$GRADLE_LIB"/kotlin-stdlib-*.jar \
          "$GRADLE_LIB"/kotlin-reflect-*.jar "$GRADLE_LIB"/kotlin-script-runtime-*.jar \
          "$GRADLE_LIB"/kotlin-daemon-embeddable-*.jar "$GRADLE_LIB"/annotations-*.jar \
          "$GRADLE_LIB"/kotlinx-coroutines-core-jvm-*.jar "$GRADLE_LIB"/trove4j-*.jar | tr '\n' ':')"
SRC="$ROOT/app/src/main/java/com/patronhubdevs/tube"
TST="$ROOT/app/src/test/java/com/patronhubdevs/tube"

echo "== Rust core =="
( cd "$ROOT/rust/tube-core" && cargo test --locked -q && cargo clippy --locked --all-targets --features android -q -- -D warnings \
  && cargo build --locked --release --features android -q )

echo "== Kotlin compile (core + nativecore + ui/paging + models + tests) =="
java -cp "$KC_CP" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-stdlib -no-reflect -jvm-target 17 \
  -cp "$CP" -d "$OUT" \
  "$SRC/core" "$SRC/nativecore" "$SRC/ui/paging" "$SRC/data/youtube/Models.kt" "$TST/core" "$TST/testing" \
  "$ROOT/tools/jvm-verify/shim" "$ROOT/tools/jvm-verify/TestRunner.kt" "$ROOT/tools/jvm-verify/NativeContractCheck.kt"

echo "== JVM unit tests =="
TESTS="$(cd "$TST" && grep -ho '^class [A-Za-z]*Test\b' core/*.kt | awk '{print "com.patronhubdevs.tube.core." $2}' | sort | tr '\n' ' ')"
java -cp "$OUT:$CP" TestRunnerKt $TESTS

echo "== JNI contract =="
LIB="$ROOT/rust/tube-core/target/release/libtube_core.so"
java -cp "$OUT:$CP" NativeContractCheckKt "$LIB"
