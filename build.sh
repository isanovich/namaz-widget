#!/usr/bin/env bash
# Builds and signs the APK with the official Android SDK found in ANDROID_HOME. No Gradle, no libraries.
# Runs in GitHub Actions (ubuntu-latest has the SDK, JDK 17 and Node preinstalled); same scheme as dom-phone.
# Result: build/out/namaz.apk, version.json (what "Обновить" in the app reads) and version.txt.
set -uo pipefail
cd "$(dirname "$0")"

SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
if [ -z "$SDK" ] || [ ! -d "$SDK/build-tools" ]; then
  echo "::error title=sdk::ANDROID_HOME is not set or has no build-tools"
  exit 1
fi
BT="$(ls -d "$SDK"/build-tools/*/ | sort -V | tail -1)"
BT="${BT%/}"
JAR=""
for v in 35 36 34; do
  if [ -f "$SDK/platforms/android-$v/android.jar" ]; then JAR="$SDK/platforms/android-$v/android.jar"; break; fi
done
if [ -z "$JAR" ]; then
  echo "::error title=sdk::no android.jar for API 34-36 in $SDK/platforms"
  exit 1
fi
NAME="$(sed -n 's/.*android:versionName="\([^"]*\)".*/\1/p' AndroidManifest.xml | head -1)"
CODE="$(sed -n 's/.*android:versionCode="\([^"]*\)".*/\1/p' AndroidManifest.xml | head -1)"
MIN="$(sed -n 's/.*android:minSdkVersion="\([^"]*\)".*/\1/p' AndroidManifest.xml | head -1)"
echo "build-tools: $BT"
echo "platform:    $JAR"
echo "version:     $NAME ($CODE), minSdk $MIN"

rm -rf build
mkdir -p build/gen build/classes build/dex build/out

# step <title> <command...>: runs the command; on failure shows its output as an error note of the run
step() {
  local title="$1"
  shift
  echo "== $title"
  if "$@" > build/step.log 2>&1; then
    cat build/step.log
    return 0
  fi
  cat build/step.log
  local msg
  msg="$(tail -c 3000 build/step.log)"
  msg="${msg//'%'/'%25'}"
  msg="${msg//$'\r'/'%0D'}"
  msg="${msg//$'\n'/'%0A'}"
  echo "::error title=$title::$msg"
  exit 1
}

# the theme copies (name_d / name_l) are made in a copy of res: the sources stay as they are
cp -r res build/res
step "check" node tools/check.mjs .
step "themes" node tools/make_themes.mjs build/res
step "resources: compile" "$BT/aapt2" compile --dir build/res -o build/res.zip
step "resources: link" "$BT/aapt2" link -o build/unsigned.apk -I "$JAR" --manifest AndroidManifest.xml --java build/gen \
  --min-sdk-version "$MIN" build/res.zip
find src build/gen -name '*.java' > build/sources.txt
step "java" javac -encoding UTF-8 --release 8 -proc:none -Xlint:-options -cp "$JAR" -d build/classes @build/sources.txt
mapfile -t CLASSES < <(find build/classes -name '*.class')
step "dex" "$BT/d8" --min-api "$MIN" --lib "$JAR" --output build/dex "${CLASSES[@]}"
step "pack" zip -q -j build/unsigned.apk build/dex/classes.dex
step "align" "$BT/zipalign" -f -p 4 build/unsigned.apk build/aligned.apk
# The signing key is not in the repository: the workflow takes it from the KEYSTORE_B64 secret and passes its path
# in KEYSTORE. Every build must be signed with the same key or Android refuses to install the update.
if [ -z "${KEYSTORE:-}" ] || [ ! -s "$KEYSTORE" ]; then
  echo "::warning title=sign::no signing key (KEYSTORE_B64 secret is empty): the build was checked, nothing is published"
  ls -l build/aligned.apk
  exit 0
fi
step "sign" "$BT/apksigner" sign --ks "$KEYSTORE" --ks-type PKCS12 --ks-key-alias namaz --ks-pass pass:namazwidget --key-pass pass:namazwidget \
  --out build/out/namaz.apk build/aligned.apk
step "verify" "$BT/apksigner" verify --print-certs build/out/namaz.apk
rm -f build/out/*.idsig
printf '{"code": %s, "name": "%s"}\n' "$CODE" "$NAME" > build/out/version.json
echo "$NAME" > build/out/version.txt
ls -l build/out
