#!/usr/bin/env bash
set -euo pipefail
cd -- "$(dirname -- "$0")"
mode="${1:-debug}"
case "$mode" in
    debug|release|unsigned) ;;
    *) printf '%s\n' 'Usage: android/build.sh [debug|release|unsigned]' >&2; exit 1 ;;
esac

sdk="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
: "${sdk:?Set ANDROID_HOME to your Android SDK directory}"
tools="$sdk/build-tools/35.0.0"
platform="$sdk/platforms/android-35/android.jar"
if [[ ! -f "$platform" || ! -x "$tools/apksigner" ]]; then
    printf '%s\n' 'Install platforms;android-35 and build-tools;35.0.0 using sdkmanager.' >&2
    exit 1
fi
if [[ -n "${JAVA_HOME:-}" ]]; then export PATH="$JAVA_HOME/bin:$PATH"; fi

mkdir -p build
work="$(mktemp -d "$PWD/build/work.XXXXXX")"
trap 'rm -rf -- "$work"' EXIT
mkdir -p "$work/classes" "$work/dex" "$work/generated"
"$tools/aapt2" compile --dir res -o "$work/resources.zip"
"$tools/aapt2" link -I "$platform" --manifest AndroidManifest.xml --java "$work/generated" \
    -o "$work/resources.apk" "$work/resources.zip"
javac --release 8 -Xlint:-options -classpath "$platform" -d "$work/classes" \
    "$work/generated/com/droidwebcam/R.java" src/com/droidwebcam/*.java
jar cf "$work/classes.jar" -C "$work/classes" .
"$tools/d8" --min-api 29 --lib "$platform" --output "$work/dex" "$work/classes.jar"
cp "$work/resources.apk" "$work/unsigned.apk"
(cd "$work/dex" && zip -q ../unsigned.apk classes.dex)
"$tools/zipalign" -f 4 "$work/unsigned.apk" build/aligned.apk
if [[ "$mode" == unsigned ]]; then
    printf '%s\n' "Built unsigned $PWD/build/aligned.apk"
    exit 0
fi
./sign-apk.sh "$mode" build/aligned.apk "build/DroidWebcam-$mode.apk"
