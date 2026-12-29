set -e
cd "$(dirname "$0")"
[ -f pack.jks ] || keytool -genkeypair -keystore pack.jks -storepass android -keypass android -alias pack -keyalg RSA -keysize 2048 -validity 10000 -dname CN=OMEGA 2>/dev/null
J=$(readlink -f /usr/lib/android-sdk/platforms/android-23/android.jar)
for d in 1 2 3; do
 rm -rf w; mkdir -p w/res/drawable-nodpi w/res/xml w/res/values w/assets
 cp png/$d/*.png w/res/drawable-nodpi/; cp omega.png w/res/drawable-nodpi/omega.png
 python3 filter.py w $d
 aapt2 compile --dir w/res -o w/r.zip
 aapt2 link -o w/u.apk -I $J --manifest w/AndroidManifest.xml -A w/assets --min-sdk-version 26 --target-sdk-version 36 --version-code 1 --version-name 1.0 w/r.zip
 zipalign -f 4 w/u.apk omega-glass-$d.apk
 apksigner sign --ks pack.jks --ks-pass pass:android omega-glass-$d.apk; rm -f *.idsig
 apksigner verify --min-sdk-version 26 omega-glass-$d.apk; aapt dump badging omega-glass-$d.apk | grep -E "^package|targetSdk|application-label:"
done
