#!/usr/bin/env bash
# Builds the APK without Gradle or the Google SDK download.
# Needs: JDK 17+, and from Ubuntu: aapt android-framework-res aidl zipalign apksigner dalvik-exchange dexdump
# TC must hold (from Maven Central): android-all-15-robolectric-12650502.jar and the
# Kotlin 2.1.0 compiler jars (kotlin-compiler-embeddable, kotlin-stdlib, kotlin-script-runtime,
# kotlin-daemon-embeddable, kotlin-reflect-1.6.10, kotlinx-coroutines-core-jvm-1.6.4, annotations-13.0, trove4j-1.0.20200330),
# plus rt19/kotlin-stdlib-1.9.24.jar.
# Usage: TC=/path/to/jars KEYSTORE=/path/key.p12 KEYPASS_FILE=/path/pass ./build.sh /path/to/build out.apk
set -euo pipefail
SRC="$(cd "$(dirname "$0")" && pwd)/app/src/main"
B="$1"; OUT="$2"
STD="$TC/rt19/kotlin-stdlib-1.9.24.jar"  # packed library: 2.x uses invokedynamic, which Android cannot run without D8
SDK="$TC/android-all-15-robolectric-12650502.jar"
FWRES=/usr/share/android-framework-res/framework-res.apk
mkdir -p "$B"/{gen,res,cls,dex,apk}

printf 'parcelable android.os.Bundle;\nparcelable android.view.WindowManager.LayoutParams;\nparcelable android.content.ComponentName;\n' > "$B/framework.aidl"
find "$SRC/aidl" -name '*.aidl' | while read -r f; do aidl -p"$B/framework.aidl" -I"$SRC/aidl" -o"$B/gen" "$f"; done

aapt2 compile --dir "$SRC/res" -o "$B/res/res.zip"
aapt2 link -I "$FWRES" --manifest "$SRC/AndroidManifest.xml" --custom-package com.custom.glassdiscover \
  --java "$B/gen" -A "$SRC/assets" --min-sdk-version 31 --target-sdk-version 34 -o "$B/apk/base.apk" "$B/res/res.zip"

CP="$(find "$TC" -maxdepth 1 -name '*.jar' ! -name 'android-all*' | paste -sd: -)"
java -Xmx2g -cp "$CP" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-stdlib -no-reflect -jvm-target 1.8 \
  -Xlambdas=class -Xsam-conversions=class -Xstring-concat=inline -Xno-call-assertions \
  -language-version 1.9 -api-version 1.9 -cp "$SDK:$STD" -d "$B/cls" "$SRC/java" "$B/gen"
javac -nowarn --release 8 -cp "$SDK:$B/cls:$STD" -d "$B/cls" $(find "$B/gen" -name '*.java')

mkdir -p "$B/std"; (cd "$B/std" && unzip -qo "$STD" 'kotlin/*.class')
rm -rf "$B/std/kotlin/streams"  # unused here, and still using invokedynamic
rm "$B/std/kotlin/comparisons/ComparisonsKt__ComparisonsKt.class"  # the same, but sorting needs it, so src/std has another one
javac -nowarn --release 8 -cp "$B/std" -d "$B/std" $(find "$SRC/../std" -name '*.java')
dalvik-exchange -JXmx3g --dex --min-sdk-version=28 --output="$B/dex/classes.dex" "$B/cls" "$B/std"
[ "$(dexdump -d "$B/dex/classes.dex" 2>/dev/null | grep -cE "invoke-(custom|polymorphic)" || true)" = 0 ] || { echo "dex uses invokedynamic"; exit 1; }

# A class that is used but not packed only shows up as an error on the phone, so stop here instead
dexdump -d "$B/dex/classes.dex" 2>/dev/null > "$B/dex/dump.txt"
grep -oE "Class descriptor  : '[^']+'" "$B/dex/dump.txt" | cut -d"'" -f2 | sort -u > "$B/dex/packed.txt"
grep -oE 'L(kotlin|com/custom|amirz|org/jetbrains)/[A-Za-z0-9_/$]*;' "$B/dex/dump.txt" | sort -u | comm -23 - "$B/dex/packed.txt" > "$B/dex/missing.txt"
[ ! -s "$B/dex/missing.txt" ] || { echo "error: used but not packed:"; cat "$B/dex/missing.txt"; exit 1; }

cp "$B/apk/base.apk" "$B/apk/u.apk"; (cd "$B/dex" && zip -q "$B/apk/u.apk" classes.dex)
mkdir -p "$B/lic/assets"; cp "$(dirname "$SRC")/../../LICENSE" "$B/lic/assets/LICENSE.txt"; (cd "$B/lic" && zip -q "$B/apk/u.apk" assets/LICENSE.txt)
zipalign -f -p 4 "$B/apk/u.apk" "$B/apk/a.apk"
apksigner sign --ks "$KEYSTORE" --ks-pass "file:$KEYPASS_FILE" --min-sdk-version 31 --out "$OUT" "$B/apk/a.apk"
apksigner verify --verbose --min-sdk-version 31 "$OUT" | head -6
sha256sum "$OUT"

