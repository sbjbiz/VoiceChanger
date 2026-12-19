#!/usr/bin/env bash
# Compiles the voice engine to a classes.dex jar that ships inside the APK as
# an asset.
set -euo pipefail
SDK="${ANDROID_HOME:-$HOME/Library/Android/sdk}"
ANDROID_PLATFORM="${ANDROID_PLATFORM:-36}"
BUILD_TOOLS="${BUILD_TOOLS:-36.0.0}"
HERE="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ANDROID_JAR="$SDK/platforms/android-$ANDROID_PLATFORM/android.jar"
D8="$SDK/build-tools/$BUILD_TOOLS/d8"
OUT="$HERE/build"
JAR="$HERE/voicechanger-engine.jar"
[ -f "$ANDROID_JAR" ] || { echo "missing $ANDROID_JAR" >&2; exit 1; }
[ -x "$D8" ] || { echo "missing $D8" >&2; exit 1; }
JAVAC="${JAVA_HOME:+$JAVA_HOME/bin/}javac"
rm -rf "$OUT" "$JAR"
mkdir -p "$OUT/classes" "$OUT/gen/com/genymobile/scrcpy"
cat > "$OUT/gen/com/genymobile/scrcpy/BuildConfig.java" <<'EOF'
package com.genymobile.scrcpy;
public final class BuildConfig {
    public static final boolean DEBUG = false;
    private BuildConfig() {
    }
}
EOF
find "$HERE/src" "$OUT/gen" -name '*.java' > "$OUT/sources.txt"
"$JAVAC" --release 17 -nowarn -cp "$ANDROID_JAR" -d "$OUT/classes" "@$OUT/sources.txt"
# Every voice on a test tone; fails the build if one breaks (check/FxCheck.java).
mkdir -p "$OUT/check"
"$JAVAC" --release 17 -nowarn -d "$OUT/check" "$HERE/src/com/sbjbiz/voicechanger/engine/Fx.java" \
  "$HERE/check/com/sbjbiz/voicechanger/engine/FxCheck.java"
"${JAVA_HOME:+$JAVA_HOME/bin/}java" -cp "$OUT/check" com.sbjbiz.voicechanger.engine.FxCheck
find "$OUT/classes" -name '*.class' > "$OUT/classes.txt"
"$D8" --lib "$ANDROID_JAR" --min-api 31 --output "$JAR" @"$OUT/classes.txt"
echo "built $JAR ($(wc -c < "$JAR" | tr -d ' ') bytes)"
