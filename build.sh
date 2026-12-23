#!/bin/bash
# Builds dist/EnvioCNSF-<version>-Windows.zip and dist/EnvioCNSF-<version>-Mac.zip.
# Each zip bundles its own Java runtime (built with jlink), so end users install nothing.
#
# Requirements: macOS, Temurin JDK 17.0.17 as the active JDK (its jmods must match the
# ones downloaded for the other targets), network on the first run (Temurin downloads are
# cached in build/cache and checked against the official SHA-256).
# Optional: ENVIOCNSF_TEST_PRIVATE_KEY=/path/to/private.asc also runs the real encryption test.
# The private key is never packaged.
set -euo pipefail
cd "$(dirname "$0")"

VERSION=$(tr -d '[:space:]' < VERSION)
LIBS=(PGPUIv3.jar bcprov-jdk16-140.jar bcpg-jdk14-140.jar LGoodDatePicker-11.2.1.jar)
JDK_VER="17.0.17_10"; JDK_TAG="jdk-17.0.17%2B10"; JDK_DIR="jdk-17.0.17+10"
BASE="https://github.com/adoptium/temurin17-binaries/releases/download/$JDK_TAG"
MODULES="java.base,java.desktop,java.naming,java.sql,jdk.localedata,jdk.crypto.ec"   # jdeps over the app and jars, plus jdk.localedata (without it Java only knows English month/day names) and jdk.crypto.ec (without it HTTPS to GitHub fails for the update check)
LOCALES="en,es"                                                          # keep only the languages the app needs (jdk.localedata ships ~30)

HOST_JDK="$(dirname "$(dirname "$(readlink -f "$(which jlink)")")")"
grep -q 'JAVA_VERSION="17.0.17"' "$HOST_JDK/release" || { echo "Active JDK must be 17.0.17 (found: $HOST_JDK)"; exit 1; }
CACHE=build/cache; mkdir -p $CACHE

# Verify vendor/ against its recorded hashes before building anything.
(cd vendor && shasum -a 256 -c SHA256SUMS >/dev/null) || { echo "vendor/ does not match vendor/SHA256SUMS"; exit 1; }

fetch() {  # fetch <file>: download from Temurin and verify the official sha256
  local f=$1
  [ -f "$CACHE/$f" ] || curl -fL --progress-bar -o "$CACHE/$f" "$BASE/$f"
  local want have
  want=$(curl -fsSL "$BASE/$f.sha256.txt" | awk '{print $1}')
  have=$(shasum -a 256 "$CACHE/$f" | awk '{print $1}')
  [ "$want" = "$have" ] || { echo "Bad checksum for $f"; rm -f "$CACHE/$f"; exit 1; }
}
runtime() {  # runtime <jmods> <output>: minimal Java runtime
  rm -rf "$2"
  jlink --module-path "$1" --add-modules "$MODULES" --include-locales="$LOCALES" --strip-debug --no-header-files --no-man-pages --compress=2 --output "$2"
}

# --- jmods for each target
WIN_ZIP="OpenJDK17U-jdk_x64_windows_hotspot_$JDK_VER.zip"
MACX_TGZ="OpenJDK17U-jdk_x64_mac_hotspot_$JDK_VER.tar.gz"
fetch "$WIN_ZIP"; fetch "$MACX_TGZ"
rm -rf build/jmods && mkdir -p build/jmods/win build/jmods/macx
unzip -q "$CACHE/$WIN_ZIP" "$JDK_DIR/jmods/*" -d build/jmods/win
tar -xzf "$CACHE/$MACX_TGZ" -C build/jmods/macx "$JDK_DIR/Contents/Home/jmods"

# --- the app (Java 8 bytecode, runs on any runtime >= 8)
rm -rf build/classes build/test-classes build/app dist && mkdir -p build/classes build/test-classes build/app/keys build/app/lib dist
CP=$(printf "vendor/%s:" "${LIBS[@]}")
javac --release 8 -Xlint:-options -cp "$CP" -d build/classes src/*.java
printf 'Main-Class: EnvioCNSF\nClass-Path: %s\n' "$(printf 'lib/%s ' "${LIBS[@]}")" > build/manifest.txt
printf '%s' "$VERSION" > build/version.txt
jar cfm build/app/EnvioCNSF.jar build/manifest.txt -C build/classes . -C assets logo.png -C assets icon.png -C build version.txt
for j in "${LIBS[@]}"; do cp "vendor/$j" build/app/lib/; done
cp vendor/CNSF.asc build/app/keys/CNSF.asc
cp assets/icon.png build/app/icon.png
mkdir -p build/app/licenses && cp vendor/LGoodDatePicker-LICENSE.txt licenses/BouncyCastle-LICENSE.txt build/app/licenses/   # MIT requires shipping the notices

# --- tests against the assembled app (temp user.home: real user data is never touched)
TEST_HOME=$(mktemp -d)
javac --release 8 -Xlint:-options -cp "build/app/EnvioCNSF.jar" -d build/test-classes test/*.java
java -Duser.home="$TEST_HOME" -cp "build/test-classes:build/app/EnvioCNSF.jar" CoreTest
rm -rf "$TEST_HOME"

# --- Windows
W=dist/EnvioCNSF-Windows/EnvioCNSF
mkdir -p "$W"; cp -R build/app "$W/app"
runtime "build/jmods/win/$JDK_DIR/jmods" "$W/runtime"
cp docs/user-guide-windows.pdf "$W/LEEME.pdf"
printf '@echo off\r\ncd /d "%%~dp0"\r\nstart "" "runtime\\bin\\javaw.exe" -jar "app\\EnvioCNSF.jar"\r\n' > "$W/Iniciar-EnvioCNSF.bat"
(cd dist/EnvioCNSF-Windows && zip -qrX "../EnvioCNSF-$VERSION-Windows.zip" EnvioCNSF)

# --- Mac: one .app with runtimes for Apple Silicon and Intel
A=dist/EnvioCNSF-Mac/EnvioCNSF.app/Contents
mkdir -p "$A/MacOS" "$A/Resources"; cp -R build/app "$A/Resources/app"
runtime "$HOST_JDK/jmods" "$A/Resources/runtime-arm64"
runtime "build/jmods/macx/$JDK_DIR/Contents/Home/jmods" "$A/Resources/runtime-x64"
# .icns for Finder, generated from the 1024px icon
IS=build/EnvioCNSF.iconset; rm -rf $IS; mkdir -p $IS
for sz in 16 32 64 128 256 512; do sips -z $sz $sz assets/icon.png --out $IS/icon_${sz}x${sz}.png >/dev/null; done
cp $IS/icon_32x32.png $IS/icon_16x16@2x.png; cp $IS/icon_64x64.png $IS/icon_32x32@2x.png
cp $IS/icon_256x256.png $IS/icon_128x128@2x.png; cp $IS/icon_512x512.png $IS/icon_256x256@2x.png
cp assets/icon.png $IS/icon_512x512@2x.png
rm $IS/icon_64x64.png
iconutil -c icns $IS -o "$A/Resources/EnvioCNSF.icns"
cat > "$A/Info.plist" <<EOF
<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
<plist version="1.0"><dict>
<key>CFBundleName</key><string>EnvioCNSF</string>
<key>CFBundleDisplayName</key><string>Envío CNSF</string>
<key>CFBundleIdentifier</key><string>local.enviocnsf</string>
<key>CFBundleExecutable</key><string>EnvioCNSF</string>
<key>CFBundleIconFile</key><string>EnvioCNSF</string>
<key>CFBundlePackageType</key><string>APPL</string>
<key>CFBundleVersion</key><string>$VERSION</string>
<key>CFBundleShortVersionString</key><string>$VERSION</string>
<key>LSMinimumSystemVersion</key><string>10.13</string>
<key>NSHighResolutionCapable</key><true/>
</dict></plist>
EOF
cat > "$A/MacOS/EnvioCNSF" <<'EOF'
#!/bin/bash
R="$(cd "$(dirname "$0")/../Resources" && pwd)"
[ "$(uname -m)" = "arm64" ] && RT=runtime-arm64 || RT=runtime-x64
exec "$R/$RT/bin/java" -Xdock:name="Envío CNSF" -Xdock:icon="$R/app/icon.png" -jar "$R/app/EnvioCNSF.jar"
EOF
chmod +x "$A/MacOS/EnvioCNSF"
cp docs/user-guide-mac.pdf dist/EnvioCNSF-Mac/LEEME.pdf
(cd dist/EnvioCNSF-Mac && zip -qrX "../EnvioCNSF-$VERSION-Mac.zip" .)

ls -lh dist/*.zip
