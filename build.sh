#!/bin/bash
set -eu
cd "$(dirname "$0")"
sdk=${ANDROID_HOME:-/tmp}
tools=${BUILD_TOOLS:-$sdk/build-tools/35.0.0}
jar=${ANDROID_JAR:-$sdk/platforms/android-35/android.jar}
out=$(mktemp -d)
mkdir "$out/classes"
if [ -n "${ECJ:-}" ]; then
 java -jar "$ECJ" -1.8 -proc:none -warn:none -classpath "$jar" -d "$out/classes" src/*.java
else
 javac -source 8 -target 8 -classpath "$jar" -d "$out/classes" src/*.java
fi
"$tools/d8" --min-api 26 --lib "$jar" --output "$out" "$out"/classes/app/devicedoctor/local/*.class
"$tools/aapt" package -M AndroidManifest.xml -S res -I "$jar" -F "$out/raw.apk"
(cd "$out"; zip -q raw.apk classes.dex)
"$tools/zipalign" -f 4 "$out/raw.apk" "$out/aligned.apk"
key=${TEST_KEY:-$HOME/.android/devicedoctor-test.jks}
mkdir -p "$(dirname "$key")"
[ -f "$key" ] || keytool -genkeypair -alias test -keystore "$key" -storepass android -keypass android -dname "CN=DeviceDoctor Testing" -keyalg RSA -validity 3650
"$tools/apksigner" sign --ks "$key" --ks-pass pass:android --out DeviceDoctor.apk "$out/aligned.apk"
"$tools/apksigner" verify --verbose DeviceDoctor.apk
