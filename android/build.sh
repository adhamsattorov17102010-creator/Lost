#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
sdk="${ANDROID_HOME:-$HOME/Android/Sdk}"
tools="${BUILD_TOOLS:-$sdk/build-tools/35.0.0}"
api="${ANDROID_JAR:-$sdk/platforms/android-34/android.jar}"
mkdir -p build
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
mkdir -p "$tmp"/{gen,classes,dex}
"$tools/aapt" package -f -M AndroidManifest.xml -I "$api" -S res -J "$tmp/gen" -F "$tmp/base.apk"
java -m jdk.compiler/com.sun.tools.javac.Main -source 8 -target 8 -classpath "$api" -d "$tmp/classes" src/*.java "$tmp"/gen/*.java
"$tools/d8" --min-api 26 --lib "$api" --output "$tmp/dex" "$tmp"/classes/app/lost/offline/*.class
(cd "$tmp/dex" && zip -q "$tmp/base.apk" classes.dex)
"$tools/zipalign" -f 4 "$tmp/base.apk" "$tmp/aligned.apk"
if [[ -n "${LOST_KEYSTORE:-}" ]]; then
    "$tools/apksigner" sign --ks "$LOST_KEYSTORE" --ks-pass "file:${LOST_PASSWORD_FILE:?Missing password file}" --out build/Lost.apk "$tmp/aligned.apk"
else
    keytool -genkeypair -alias debug -keyalg RSA -keysize 2048 -keystore "$tmp/debug.p12" -storepass android -dname 'CN=Local Debug' -validity 365
    "$tools/apksigner" sign --ks "$tmp/debug.p12" --ks-pass pass:android --out build/Lost.apk "$tmp/aligned.apk"
fi
"$tools/apksigner" verify build/Lost.apk
