# movieverse

[تنزيل ملف التثبيت للتلفاز](https://github.com/awoadak-glitch/palma-tv/releases/latest/download/movieverse.apk) · [إصدارات movieverse](https://github.com/awoadak-glitch/palma-tv/releases)

تطبيق مستقل لأجهزة Android TV وGoogle TV. يستخدم واجهة movieverse ومشغّلها من [إصدار ويندوز 2.4.5](https://github.com/awoadak-glitch/palma-windos/tree/afde3d58c6f1d4a465697de2bcd01246e015eb68) مع دعم الريموت. يعمل على Android 7 أو أحدث مع Android System WebView حديث، ويدعم ARM ‏32 و64 بت وx86_64.

يحافظ هذا الإصدار على معرّف النسخة السابقة وتوقيعها. ثبّت التحديث مباشرة لتحتفظ بالمفضلة وموضع المشاهدة. روابط التنزيل السابقة تبقى صالحة.

## الاستخدام

افتح رابط التثبيت في Downloader، ثم اختر تثبيت. يظهر التطبيق باسم movieverse في قائمة تطبيقات التلفاز.

| زر الريموت | أثناء المشاهدة |
| --- | --- |
| OK | تشغيل أو إيقاف مؤقت |
| ضغط مطوّل على OK | سرعة مضاعفة حتى رفع الإصبع |
| يمين ويسار | تقديم أو إرجاع عشر ثوانٍ عند توفر التقديم |
| أعلى | إعدادات السيرفر والجودة والسرعة والترجمة حسب المصدر |
| أسفل | الوصول إلى شريط التشغيل |
| رجوع | إغلاق القائمة أو المشغّل ثم العودة للصفحة السابقة |

يحفظ التطبيق موضع المشاهدة والمفضلة على التلفاز. تعمل ملفات الفيديو المباشرة والبث المدعوم حسب إمكانات الجهاز وإتاحة المصدر. يقتصر التنزيل على روابط الملفات المباشرة. يُرجى إبقاء التطبيق مفتوحًا حتى اكتمال التنزيل.

من **الإعدادات ← فتح التحديثات ← التحقق من التحديث** يمكنك تنزيل إصدار جديد من هذا المستودع. يتحقق movieverse من بصمة الملف وحجم الحزمة واسمها وإصدارها وشهادة التوقيع قبل فتح مثبّت أندرويد.

## Build and verify

The Android host embeds the movieverse web UI, player libraries and source handlers from the exact commit in `version.json`. It serves local assets to WebView and routes the three API paths through a loopback listener with a random, per-process token. Device state is held in Android app-private storage. No signing key or preconfigured user session is included.

Use Linux with Android SDK 35, NDK 27.3.13750724, Java 17, Node 24 and Python 3. The Android build workflow installs the required SDK packages. Fetch the shared code and run the build from this directory.

```sh
git clone https://github.com/awoadak-glitch/palma-windos.git upstream
git -C upstream checkout --detach "$(node -p "require('./version.json').desktop")"
node --test upstream/tests/session.test.mjs upstream/tests/v3.test.mjs
bash scripts/ci-android.sh
```

The device test uses a disposable signing identity, a generated H.264 clip and Android D-pad events. The clip and instrumentation are kept out of the release. The separate media connectivity workflow checks the current source service. No media URLs, playback credentials or private device state belong in test reports.

The [notices](notices/) directory contains the license texts for [Node.js Mobile](https://github.com/fogtape/nodejs-mobile/tree/v24.22.1-0), [hls.js](https://github.com/video-dev/hls.js/tree/v1.6.15), dash.js, mpegts.js and the Cairo font. Android NDK attribution is bundled in the APK.

## Maintainer release procedure

1. Update the version, increment `versionCode`, and push the source changes. Wait for the Android build and device tests to pass.
2. Download the `palma-unsigned` artifact for that run and extract `PALMA-TV-unsigned.apk` into `build/`. Keep the original private keystore and its password outside the checkout.
3. Use Android SDK Build Tools to sign locally and record the public signature. Set `KEYDIR`, `RUN_ID` and `BUILD_COMMIT` to the private folder, successful run number shown in its URL, and its full source commit.
4. Commit only the resulting `release/signature.json` for publication. The release workflow checks the input digest, test result, source revision, Android signing certificate and version before publishing the APK and update manifest.

```sh
bt="$ANDROID_HOME/build-tools/35.0.0"
"$bt/apksigner" sign --ks "$KEYDIR/palma-tv-release.p12" --ks-key-alias palma-tv \
  --ks-pass "file:$KEYDIR/keystore-password.txt" --min-sdk-version 24 \
  --v1-signing-enabled false --v2-signing-enabled true --v3-signing-enabled true \
  --v4-signing-enabled false --out build/PALMA-TV.apk build/PALMA-TV-unsigned.apk
"$bt/apksigner" verify --verbose --print-certs build/PALMA-TV.apk
python3 release/package.py record build/PALMA-TV-unsigned.apk build/PALMA-TV.apk "$RUN_ID" "$BUILD_COMMIT"
```

The pinned certificate SHA-256 is `ffc88f77c3d45c7f8c1508de0b7c9c7fbcd38a9b81ccbb7d1ddf0adce4c6f0a7`.
