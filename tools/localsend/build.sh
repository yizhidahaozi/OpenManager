#!/bin/sh
# Builds the code of the LocalSend plugin: code.jar, from the classes that were compiled with the tests
# of the app (./gradlew :app:compileDebugUnitTestKotlin), which it uses.
#   sh tools/localsend/build.sh <compiled classes> <new folder>
# The app only loads the one whose SHA-256 is in OmPluginCode.kt.
set -eu
here=$(cd "$(dirname "$0")" && pwd)
classes=$(cd "$1" && pwd)
[ ! -e "$2" ] || { echo "$2 already exists: give a new folder"; exit 1; }
mkdir -p "$2"; out=$(cd "$2" && pwd)
mkdir "$out/dex"
sdk=${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}
android=${ANDROID_JAR:-$(ls -d "$sdk"/platforms/android-[0-9]* | sort -V | tail -1)/android.jar}
if [ -n "${R8_JAR:-}" ]; then cp "$R8_JAR" "$out/r8.jar"; else
    grep '/r8-' "$here/../java-tools/libs.txt" | while read -r sum url; do
        curl -sSfL --retry 5 --retry-all-errors -o "$out/r8.jar" "$url"
        echo "$sum  $out/r8.jar" | sha256sum -c --quiet
    done
fi
python3 - "$classes" "$out" <<'PY'
import sys, zipfile
from pathlib import Path
classes, out = map(Path, sys.argv[1:])
package = "me/zhanghai/android/files/localsend/"
with zipfile.ZipFile(out / "impl.jar", "w") as jar:
    for file in sorted((classes / package).glob("*.class")):
        # What only tests it is in the same package.
        if "Test" not in file.name: jar.writestr(zipfile.ZipInfo(package + file.name, (1980, 1, 1, 0, 0, 0)), file.read_bytes())
PY
java -Xmx400m -cp "$out/r8.jar" com.android.tools.r8.R8 --release --min-api 24 --lib "$android" \
    --pg-conf "$here/rules.pro" --output "$out/dex" "$out/impl.jar" > "$out/r8.log" 2>&1 || { tail -40 "$out/r8.log"; exit 1; }
python3 - "$out" <<'PY'
import hashlib, sys, zipfile
from pathlib import Path
out = Path(sys.argv[1])
# Not compressed, which depends on the machine: the plugin around it is.
with zipfile.ZipFile(out / "code.jar", "w", zipfile.ZIP_STORED) as jar:
    for file in sorted((out / "dex").glob("classes*.dex")):
        info = zipfile.ZipInfo(file.name, (1980, 1, 1, 0, 0, 0))
        info.create_system = 3
        info.external_attr = 0o100644 << 16
        jar.writestr(info, file.read_bytes())
data = (out / "code.jar").read_bytes()
print("code.jar", len(data), hashlib.sha256(data).hexdigest())
PY
