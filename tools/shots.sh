#!/bin/bash
# Pictures of the real screens without a phone: starts MainActivity on the JVM (Robolectric) in a
# copy of the project, runs tools/shots/ScreensTest.kt and saves PNGs. Pages stay blank, as there
# is no WebView here. Usage: tools/shots.sh ["*ScreensTestTabs*"]
set -euo pipefail
ROOT=$(cd "$(dirname "$0")/.." && pwd)
export ANDROID_HOME=${ANDROID_HOME:-/opt/android}
WORK=${SHOTS_WORK:-${TMPDIR:-/tmp}/securify-shots}
export SHOTS=$WORK/pictures
mkdir -p "$WORK/project" "$SHOTS"
cd "$WORK/project"
# Only the sources are replaced, so the copy keeps its build folder and the next run is quick.
rm -rf app/src
tar -C "$ROOT" --exclude=./.git --exclude=./build --exclude=./app/build --exclude=./.gradle --exclude=./.kotlin -cf - . | tar -xf -
rm -rf app/src/test
mkdir -p app/src/test/java/com/zr/securify
cp "$ROOT/tools/shots/ScreensTest.kt" app/src/test/java/com/zr/securify/
# Robolectric can't tell which display a window is on, and asking stops Compose.
sed -i 's/Build.VERSION_CODES.R) display$/99) display/' app/src/main/java/com/zr/securify/MainActivity.kt
# It has no storage of its own to be allowed on either, so a test says whether the file browser is.
sed -i 's/Environment.isExternalStorageManager()/(System.getProperty("allFiles") == "yes")/' app/src/main/java/com/zr/securify/web/PhoneFiles.kt
cat >> app/build.gradle.kts <<'G'

android.testOptions.unitTests.isIncludeAndroidResources = true
android.testOptions.unitTests.all {
    it.systemProperty("robolectric.dependency.repo.url", "https://maven-central.storage-download.googleapis.com/maven2")
    it.systemProperty("shots", System.getenv("SHOTS"))
    it.maxHeapSize = "3g"
    it.maxParallelForks = 2
}
dependencies {
    testImplementation("org.robolectric:robolectric:4.16")
    testImplementation(platform("androidx.compose:compose-bom:2025.06.00"))
    testImplementation("androidx.compose.ui:ui-test-junit4")
}
G
r=0
./gradlew -I tools/mirror.init.gradle --console=plain testDebugUnitTest --tests "${1:-*ScreensTest*}" > "$WORK/log" 2>&1 || r=$?
grep -E "^e: |^BUILD|FAILED|went wrong" -A3 "$WORK/log" | head -60 || true
echo "Pictures in $SHOTS, whole log in $WORK/log"
exit $r
