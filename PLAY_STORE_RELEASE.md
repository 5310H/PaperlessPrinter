# Google Play release preparation

The Android project is configured to target API 36 and produce an Android App Bundle. Play
Console upload and publication require a developer account, a signed upload bundle, store listing
assets, and completion of Play Console's policy forms.

## Build a signed upload bundle

Create an upload key and keep the keystore and passwords outside this repository. Then set these
environment variables before running the release build:

```sh
export PLAY_UPLOAD_STORE_FILE=/secure/path/paperless-upload.jks
export PLAY_UPLOAD_STORE_PASSWORD='…'
export PLAY_UPLOAD_KEY_ALIAS='paperless-upload'
export PLAY_UPLOAD_KEY_PASSWORD='…'
./gradlew bundleRelease
```

The output is `app/build/outputs/bundle/release/app-release.aab`. If the signing variables are
missing, Gradle builds an unsigned bundle for local inspection; Play Console will reject it.
Enroll the app in Play App Signing when creating it in Play Console, and retain a secure backup of
the upload key. Never commit the keystore or passwords.

The application ID is `com.trahreg.paperlessprinter`. Google Play treats an uploaded package name
as permanent, so confirm that ID before creating the Play Console app.

## Store listing and policy work

- Choose the public app name, short and full descriptions, category, support email, and countries.
- Prepare a 512×512 PNG store icon, feature graphic, and phone screenshots. The in-app vector icon
  is not a complete set of Play listing assets.
- Host [the privacy policy](docs/PRIVACY_POLICY.md) at a publicly accessible HTTPS URL and enter
  that URL in Play Console.
- Complete the Data safety form, content rating, target audience, app access, and ads declarations
  based on the final release build and actual distribution plans.
- Upload the signed AAB to an internal testing track first. Confirm installation and the share and
  Android print flows on supported devices before requesting wider release.

## Chromebook expectations

Publishing makes the app installable from Google Play on compatible Chromebooks, subject to Play
device compatibility and the listing's availability settings. It does not register this Android
`PrintService` as a ChromeOS printer destination. ChromeOS print destinations use ChromeOS's own
printing integration; listing the Android app is not sufficient. The Chromebook path to validate
is opening/downloading a PDF and sharing it to the installed PaperlessPrinter Android app. This
needs to be confirmed on the user's Chromebook before promising it in the listing.

## Still needed before production

- A Play Console developer account and completed identity/account setup.
- Secure upload-key creation and backup.
- A public HTTPS privacy-policy URL and support contact.
- Store graphics, screenshots, final listing copy, and completed Play Console declarations.
- Chromebook and Android device validation, followed by Play's review and rollout.
