# Release signing

Signing keys and passwords are **never** committed. `.gitignore` excludes `*.jks`, `*.keystore`, `*.p12`, `keystore.properties` and `signing.properties`.

## 1. Create an upload key (once)

```bash
keytool -genkeypair -v \
  -keystore ~/keys/gentlefit-upload.jks \
  -alias gentlefit-upload \
  -keyalg RSA -keysize 4096 -validity 10000
```

Store the `.jks` file and both passwords in a password manager, and keep an offline backup. Use **Play App Signing**: Google holds the app signing key, and this key is only your *upload* key, so Google can reset it if you lose it.

## 2. Point the build at it

**Option A: local file.** Create `keystore.properties` in the project root. It is git-ignored.

```properties
storeFile=/Users/you/keys/gentlefit-upload.jks
storePassword=••••••
keyAlias=gentlefit-upload
keyPassword=••••••
```

**Option B: environment variables** (good for CI):

```
GENTLEFIT_KEYSTORE_PATH, GENTLEFIT_KEYSTORE_PASSWORD, GENTLEFIT_KEY_ALIAS, GENTLEFIT_KEY_PASSWORD
```

## 3. Build

```bash
./gradlew :app:bundleRelease -PgentlefitCatalogUrl=https://your-host/catalog/
# -> app/build/outputs/bundle/release/app-release.aab  (upload this to Play Console)
```

If no signing details are found, the release build is produced **unsigned**, which is useful for checking that the build works.

## Signing in GitHub Actions (optional)

1. Base64-encode the keystore: `base64 -i gentlefit-upload.jks | pbcopy`
2. Add these repository secrets: `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`.
3. In a release job, decode the keystore to a temp file and export the env vars:

```yaml
- name: Decode keystore
  run: echo "${{ secrets.KEYSTORE_BASE64 }}" | base64 -d > $RUNNER_TEMP/upload.jks
- name: Build signed bundle
  env:
    GENTLEFIT_KEYSTORE_PATH: ${{ runner.temp }}/upload.jks
    GENTLEFIT_KEYSTORE_PASSWORD: ${{ secrets.KEYSTORE_PASSWORD }}
    GENTLEFIT_KEY_ALIAS: ${{ secrets.KEY_ALIAS }}
    GENTLEFIT_KEY_PASSWORD: ${{ secrets.KEY_PASSWORD }}
  run: ./gradlew :app:bundleRelease
```

Bump `versionCode` (and `versionName`) in `app/build.gradle.kts` for every upload.
