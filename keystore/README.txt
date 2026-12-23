RELEASE SIGNING KEY
===================

Release builds are signed with a private key that is NOT part of this repository. To build your own signed APK, create two
files in this folder (both are git-ignored):

  my-release.jks           the keystore, e.g.
                           keytool -genkeypair -v -keystore my-release.jks -alias release \
                                   -keyalg RSA -keysize 4096 -validity 10000

  keystore.properties      storeFile=../keystore/my-release.jks
                           storePassword=...
                           keyAlias=release
                           keyPassword=...

Without them `assembleRelease` still works and produces an unsigned APK; debug builds are not affected.

Android only accepts an update signed with the same key as the installed version: back the key up somewhere safe.
