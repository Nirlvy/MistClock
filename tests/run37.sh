#!/bin/bash
set -eu
root=$(cd "$(dirname "$0")/.." && pwd)
p="$root"
b=${BT_PATH:-${ANDROID_HOME:-}/build-tools/35.0.0}
platform=${PLATFORM_JAR:-${ANDROID_HOME:-}/platforms/android-35/android.jar}
sdk=37
r="$root/out/api37"
platforms="$r/libs"
if [[ $# -eq 0 ]]; then set -- StudioTest ArtTest ArchiveTest DataTest ThemeTest EditorRegressionTest ThemeRegressionTest; fi
[[ -f "$r/libs/robolectric-4.18.1.jar" ]] || { echo "Run python3 tests/fetch37.py first"; exit 1; }
a="$p/app"
export WUSHI_METEO_FIXTURES="$p/tests/fixtures"
path=${QA_PATH:-$p/out/qa-$sdk}
mkdir -p "$path"
path=$(cd "$path" && pwd)
mkdir -p "$path"/{classes,temp,gen}
cd "$path"
"$b/aapt2" compile --dir "$a/res" -o res.zip
"$b/aapt2" link --manifest "$a/AndroidManifest.xml" -I "$platform" --java gen -A "$a/assets" -o base.apk res.zip
mkdir -p classes/com/android/tools
printf "android_merged_manifest=%s\nandroid_resource_apk=%s\nandroid_custom_package=com.nirlvy.mistclock\nandroid_merged_assets=%s\n" "$a/AndroidManifest.xml" "$path/base.apk" "$a/assets" >classes/com/android/tools/test_config.properties
cp="classes:$platform:$(find "$r/libs" -name '*.jar' ! -name 'android-all*' -printf '%p:')"
files=()
for test in "$@"; do
  sed -E "s/sdk[[:space:]]*=[[:space:]]*35/sdk=$sdk/g" "$p/tests/$test.java" > "$test.java"
  files+=("$test.java")
done
mapfile -d '' sources < <(find "$a/src" gen -name '*.java' -print0)
java -m jdk.compiler/com.sun.tools.javac.Main -encoding UTF-8 -d classes -cp "$cp" "${files[@]}" "${sources[@]}"
tests=()
for test in "$@";do tests+=("com.nirlvy.mistclock.$test");done
java --add-opens java.base/java.io=ALL-UNNAMED -Xmx1550m -Djava.io.tmpdir="$PWD/temp" -Drobolectric.offline=true -Drobolectric.dependency.dir="$platforms" -cp "$cp" org.junit.runner.JUnitCore "${tests[@]}"
