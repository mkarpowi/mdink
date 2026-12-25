#!/bin/bash
# Builds out/inkwell.apk (the package and the signing key keep the app's first name, mdink, so that updates install over it)
# without Gradle. Needs a JDK, aapt2, zipalign, D8 and apksigner, and the Android 13 library:
#   ANDROID_JAR  android.jar of API 33 (in https://dl.google.com/android/repository/platform-33-ext3_r03.zip)
#   D8, APKSIGNER  their .jar files        MDINK_KEY  a folder with key.p12 and pass, kept out of this project
set -euo pipefail; cd "$(dirname "$0")"
T=/data/data/com.termux/files/usr; D8=${D8:-$T/share/java/d8.jar}; APKSIGNER=${APKSIGNER:-$T/share/java/apksigner.jar}; KEY=${MDINK_KEY:-$HOME/.config/mdink}
: "${ANDROID_JAR:?set it to the android.jar of API 33}"; ALIGN=$(command -v zipalign || echo $T/bin/zipalign)
export JAVA_TOOL_OPTIONS="-XX:-UseContainerSupport -XX:ActiveProcessorCount=2 -Xmx640m"
if [ ! -f "$KEY/key.p12" ]; then
  (umask 077; mkdir -p "$KEY"; head -c 30 /dev/urandom | base64 | tr -d '/+=\n' > "$KEY/pass"
   keytool -genkeypair -keystore "$KEY/key.p12" -storetype PKCS12 -storepass:file "$KEY/pass" -alias mdink -keyalg RSA -keysize 3072 -validity 18250 -dname CN=mdink)
  echo "A new signing key is in $KEY. Keep a copy: updates only install over the app with the same key."
fi
rm -rf out/build; mkdir -p out/build/classes out/build/dex; O=out/build
javac -encoding UTF-8 -proc:none -source 8 -target 8 -Xlint:-options -cp "$ANDROID_JAR:$(ls libs/*.jar | tr '\n' ':')" -d $O/classes src/io/github/mkarpowi/mdink/*.java
for j in libs/*.jar; do unzip -qo "$j" 'org/*' -d $O/classes; done
java tools/Strip.java $O/classes
java -cp "$D8" com.android.tools.r8.D8 --release --min-api 33 --lib "$ANDROID_JAR" --output $O/dex $(find $O/classes -name '*.class')
aapt2 compile --dir res -o $O/res.zip
aapt2 link -0 arsc -I "$ANDROID_JAR" --manifest AndroidManifest.xml -A assets -o $O/a.apk $O/res.zip
(cd $O/dex && zip -q ../a.apk classes.dex)
(cd $O/classes && zip -q ../a.apk $(find org -type f ! -name '*.class'))  # the table of HTML entities that commonmark reads
"$ALIGN" -f 4 $O/a.apk $O/b.apk
P=$(cat "$KEY/pass") java -jar "$APKSIGNER" sign --ks "$KEY/key.p12" --ks-pass env:P --min-sdk-version 33 --out out/inkwell.apk $O/b.apk
java -jar "$APKSIGNER" verify --min-sdk-version 33 out/inkwell.apk && ls -l out/inkwell.apk
