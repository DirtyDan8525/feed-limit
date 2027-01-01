#!/bin/bash
# Ubuntu: apt install default-jdk aapt apksigner zipalign dalvik-exchange libandroid-23-java libandroid-json-java
set -e
cd "$(dirname "$0")"; SDK=/usr/lib/android-sdk/platforms/android-23/android.jar
rm -rf out; mkdir -p out/gen out/cls out/tcls
# The screenshot setting is newer than the packaged Android 6 library, so a stand-in of the same
# type is compiled and then given the real ID (0x0101060f, from Android's public-final.xml).
aapt package -f -m -J out/gen -M AndroidManifest.xml -S res -I $SDK --min-sdk-version 26 --target-sdk-version 34 -0 arsc -F out/raw.apk
python3 set_screenshot_flag.py out/raw.apk
javac -nowarn -Xlint:-options -source 8 -target 8 -bootclasspath $SDK -d out/cls out/gen/app/feedlimit/R.java src/app/feedlimit/*.java
J=/usr/share/java/com.android.json.jar
javac -cp $J -d out/tcls src/app/feedlimit/{Feed,Budget,Screens,Patch,Release}.java test/Tests.java
java -cp out/tcls:$J app.feedlimit.Tests
dalvik-exchange --dex --min-sdk-version=26 --output=out/classes.dex out/cls
(cd out && aapt add raw.apk classes.dex >/dev/null)
zipalign -f 4 out/raw.apk out/aligned.apk
[ -f signing.jks ] && [ -f signing.pass ] || { echo "signing.jks and signing.pass are needed (kept out of GitHub)"; exit 1; }
apksigner sign --ks signing.jks --ks-pass file:signing.pass --min-sdk-version 26 --out out/FeedLimit.apk out/aligned.apk
apksigner verify --verbose --min-sdk-version 26 out/FeedLimit.apk | head -5
