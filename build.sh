#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
SDK="${ANDROID_HOME:-$HOME/Library/Android/sdk}"
TOOLS="$SDK/build-tools/35.0.0"
ANDROID_JAR="$SDK/platforms/android-33/android.jar"
export JAVA_HOME="${JAVA_HOME:-/Library/Java/JavaVirtualMachines/microsoft-11.jdk/Contents/Home}"
VERSION_CODE=$(sed -n 's/^versionCode=//p' version.properties)
VERSION_NAME=$(sed -n 's/^versionName=//p' version.properties)
[[ "$VERSION_CODE" =~ ^[1-9][0-9]*$ && "$VERSION_NAME" =~ ^[0-9]+\.[0-9]+$ ]] || { echo 'Invalid version.properties' >&2; exit 1; }
SIGNING_KEYSTORE="${SIGNING_KEYSTORE:-../.local/release-signing.keystore}"
SIGNING_KEY_ALIAS="${SIGNING_KEY_ALIAS:-androiddebugkey}"
# Private maintainer convenience; a public checkout can set all values via environment.
SIGNING_PASSWORD_FILE="${SIGNING_PASSWORD_FILE:-../.local/launcher-signing.password}"
if [[ -z "${SIGNING_STORE_PASSWORD:-}" && -f "$SIGNING_PASSWORD_FILE" ]]; then
  IFS= read -r SIGNING_STORE_PASSWORD < "$SIGNING_PASSWORD_FILE"
fi
[[ -f "$SIGNING_KEYSTORE" && -n "${SIGNING_STORE_PASSWORD:-}" ]] || { echo 'Set SIGNING_KEYSTORE and SIGNING_STORE_PASSWORD. No signing key is generated or substituted automatically.' >&2; exit 1; }
SIGNING_KEY_PASSWORD="${SIGNING_KEY_PASSWORD:-$SIGNING_STORE_PASSWORD}"
export SIGNING_STORE_PASSWORD SIGNING_KEY_PASSWORD
rm -rf build
mkdir -p build/{classes,tests,dex,resources,generated} dist .signing
"$JAVA_HOME/bin/javac" -d build/tests app/src/main/java/dev/vehicledashboard/Model.java app/src/main/java/dev/vehicledashboard/BatteryStatusState.java tests/BatteryStatusStateTest.java
"$JAVA_HOME/bin/java" -cp build/tests dev.vehicledashboard.BatteryStatusStateTest
"$JAVA_HOME/bin/javac" -d build/tests app/src/main/java/com/syu/launcher/dualpane/DrawerDismissGesture.java tests/DrawerDismissGestureTest.java
"$JAVA_HOME/bin/java" -cp build/tests com.syu.launcher.dualpane.DrawerDismissGestureTest
"$JAVA_HOME/bin/javac" -d build/tests app/src/main/java/com/syu/launcher/dualpane/PaneDpi.java tests/PaneDpiTest.java
"$JAVA_HOME/bin/java" -cp build/tests com.syu.launcher.dualpane.PaneDpiTest
"$JAVA_HOME/bin/javac" -d build/tests app/src/main/java/com/syu/launcher/dualpane/RailGesturePolicy.java tests/RailGesturePolicyTest.java
"$JAVA_HOME/bin/java" -cp build/tests com.syu.launcher.dualpane.RailGesturePolicyTest
"$JAVA_HOME/bin/javac" -d build/tests app/src/main/java/com/syu/launcher/dualpane/WorkGate.java app/src/main/java/com/syu/launcher/dualpane/CrashJournal.java tests/StabilityTest.java
"$JAVA_HOME/bin/java" -cp build/tests com.syu.launcher.dualpane.StabilityTest
"$JAVA_HOME/bin/javac" -d build/tests app/src/main/java/dev/vehicledashboard/BatteryAnimation.java tests/BatteryAnimationTest.java
"$JAVA_HOME/bin/java" -cp build/tests dev.vehicledashboard.BatteryAnimationTest
"$JAVA_HOME/bin/javac" -d build/tests app/src/main/java/com/syu/launcher/dualpane/CompactPaneLayout.java tests/CompactPaneLayoutTest.java
"$JAVA_HOME/bin/java" -cp build/tests com.syu.launcher.dualpane.CompactPaneLayoutTest
"$JAVA_HOME/bin/javac" -d build/tests app/src/main/java/com/syu/launcher/dualpane/DashboardDisplayPolicy.java tests/DashboardDisplayPolicyTest.java
"$JAVA_HOME/bin/java" -cp build/tests com.syu.launcher.dualpane.DashboardDisplayPolicyTest
"$JAVA_HOME/bin/javac" -d build/tests app/src/main/java/dev/vehicledashboard/Model.java app/src/main/java/dev/vehicledashboard/VehicleGeometry.java app/src/main/java/dev/vehicledashboard/CanLog.java tests/ModelTest.java tests/GeometryTest.java tests/CanLogTest.java
"$JAVA_HOME/bin/java" -cp build/tests dev.vehicledashboard.ModelTest
"$JAVA_HOME/bin/java" -cp build/tests dev.vehicledashboard.GeometryTest
"$JAVA_HOME/bin/java" -cp build/tests dev.vehicledashboard.CanLogTest
"$JAVA_HOME/bin/javac" -d build/tests app/src/main/java/com/syu/launcher/dualpane/PaneRouter.java tests/PaneRouterTest.java
"$JAVA_HOME/bin/java" -cp build/tests com.syu.launcher.dualpane.PaneRouterTest
"$JAVA_HOME/bin/javac" -d build/tests app/src/main/java/com/syu/launcher/dualpane/PaneRouter.java app/src/main/java/com/syu/launcher/dualpane/PaneLayout.java tests/PaneLayoutTest.java
"$JAVA_HOME/bin/java" -cp build/tests com.syu.launcher.dualpane.PaneLayoutTest
"$JAVA_HOME/bin/javac" -d build/tests app/src/main/java/com/syu/launcher/dualpane/TaskRestorePolicy.java tests/TaskRestorePolicyTest.java
"$JAVA_HOME/bin/java" -cp build/tests com.syu.launcher.dualpane.TaskRestorePolicyTest
"$JAVA_HOME/bin/javac" -d build/tests app/src/main/java/com/syu/launcher/dualpane/AppPickerOrder.java tests/AppPickerOrderTest.java
"$JAVA_HOME/bin/java" -cp build/tests com.syu.launcher.dualpane.AppPickerOrderTest
"$JAVA_HOME/bin/javac" -d build/tests app/src/main/java/com/syu/launcher/dualpane/AppDrawerPages.java tests/AppDrawerPagesTest.java
"$JAVA_HOME/bin/java" -cp build/tests com.syu.launcher.dualpane.AppDrawerPagesTest
"$JAVA_HOME/bin/javac" -d build/tests app/src/main/java/com/syu/launcher/dualpane/CameraPaneBounds.java tests/CameraPaneBoundsTest.java
"$JAVA_HOME/bin/java" -cp build/tests com.syu.launcher.dualpane.CameraPaneBoundsTest
"$JAVA_HOME/bin/javac" -d build/tests app/src/main/java/com/syu/launcher/dualpane/TurnCameraPolicy.java tests/TurnCameraPolicyTest.java
"$JAVA_HOME/bin/java" -cp build/tests com.syu.launcher.dualpane.TurnCameraPolicyTest
"$JAVA_HOME/bin/javac" -d build/tests app/src/main/java/com/syu/launcher/dualpane/DirectCameraSpec.java app/src/main/java/com/syu/launcher/dualpane/TurnCameraPolicy.java tests/DirectCameraSpecTest.java
"$JAVA_HOME/bin/java" -cp build/tests com.syu.launcher.dualpane.DirectCameraSpecTest
"$JAVA_HOME/bin/javac" -d build/tests app/src/main/java/com/syu/launcher/dualpane/AdbWire.java tests/AdbWireTest.java
"$JAVA_HOME/bin/java" -cp build/tests com.syu.launcher.dualpane.AdbWireTest
"$TOOLS/aapt2" compile --dir app/src/main/res -o build/resources/resources.zip
"$JAVA_HOME/bin/javac" -d build/tests app/src/main/java/com/syu/launcher/dualpane/UpdatePolicy.java tests/UpdatePolicyTest.java
"$JAVA_HOME/bin/java" -cp build/tests com.syu.launcher.dualpane.UpdatePolicyTest
"$TOOLS/aapt2" link -I "$ANDROID_JAR" --manifest app/src/main/AndroidManifest.xml --java build/generated --version-code "$VERSION_CODE" --version-name "$VERSION_NAME" -o build/resources.apk build/resources/resources.zip
sources=()
while IFS= read -r -d '' f; do sources+=("$f"); done < <(find app/src/main/java build/generated -name '*.java' -print0)
"$JAVA_HOME/bin/javac" --release 8 -encoding UTF-8 -cp "$ANDROID_JAR" -d build/classes "${sources[@]}"
"$JAVA_HOME/bin/jar" cf build/classes.jar -C build/classes .
"$TOOLS/d8" --lib "$ANDROID_JAR" --min-api 33 --output build/dex build/classes.jar
cp build/resources.apk build/unsigned.apk
(cd build/dex && zip -q -u ../unsigned.apk classes*.dex)
"$TOOLS/zipalign" -f -p 4 build/unsigned.apk build/aligned.apk
"$TOOLS/apksigner" sign --ks "$SIGNING_KEYSTORE" --ks-key-alias "$SIGNING_KEY_ALIAS" --ks-pass env:SIGNING_STORE_PASSWORD --key-pass env:SIGNING_KEY_PASSWORD --out "dist/DualPane-$VERSION_NAME.apk" build/aligned.apk
"$TOOLS/apksigner" verify --verbose --print-certs "dist/DualPane-$VERSION_NAME.apk"
