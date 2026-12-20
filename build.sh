#!/usr/bin/env bash
# Build an aligned, unsigned APK. Usage: bash build.sh app [output-filename.apk]
set -euo pipefail
root=$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)
app=$(cd "${1:?supply a directory with AndroidManifest.xml, src/ and res/}" && pwd)
out=${2:-"$root/out/MistClock-unsigned.apk"}
[[ "$out" = /* ]] || out="$PWD/$out"
cd "$root"
mkdir -p "$root/out" "$(dirname "$out")"
tmp=$(mktemp -d "$root/out/.work.XXXXXXXX")
trap 'rm -rf -- "$tmp"' EXIT
export TMPDIR="$tmp"
b="$root/android-15"
platform="$root/platform/android.jar"
if [[ ! -r "$platform" ]]; then
  sdk=${ANDROID_SDK_ROOT:-${ANDROID_HOME:?set ANDROID_HOME for an installed Android SDK}}
  b="$sdk/build-tools/35.0.0"
  platform="$sdk/platforms/android-35/android.jar"
fi
[[ -r "$app/AndroidManifest.xml" && -r "$platform" && -x "$b/aapt2" ]]
args=()
if [[ -d "$app/assets" ]]; then args=(-A "$app/assets"); fi
mkdir "$tmp/gen" "$tmp/classes" "$tmp/dex"
"$b/aapt2" compile --dir "$app/res" -o "$tmp/res.zip"
"$b/aapt2" link --manifest "$app/AndroidManifest.xml" -I "$platform" --java "$tmp/gen" -o "$tmp/base.apk" "${args[@]}" "$tmp/res.zip"
mapfile -d '' sources < <(find "$app/src" "$tmp/gen" -name '*.java' -print0)
java -m jdk.compiler/com.sun.tools.javac.Main -encoding UTF-8 -source 8 -target 8 -Xlint:-options -bootclasspath "$platform:$b/core-lambda-stubs.jar" -d "$tmp/classes" "${sources[@]}"
(cd "$tmp/classes"; zip -q -r "$tmp/classes.jar" .)
minapi=$("$b/aapt" dump badging "$tmp/base.apk" | awk -F"'" '/^sdkVersion:/{print $2}')
java -cp "$b/lib/d8.jar" com.android.tools.r8.D8 --min-api "${minapi:-31}" --lib "$platform" --output "$tmp/dex" "$tmp/classes.jar"
(cd "$tmp/dex"; zip -q -0 "$tmp/base.apk" classes*.dex)
"$b/zipalign" -f 4 "$tmp/base.apk" "$tmp/aligned.apk"
"$b/zipalign" -c 4 "$tmp/aligned.apk"
cp "$tmp/aligned.apk" "$out"
