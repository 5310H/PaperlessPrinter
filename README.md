# PaperlessPrinter

An Android app that sends shared documents and system-printed PDFs to Paperless-ngx.
Minimum Android version: Android 8.0 (API 26).

## What it does

- Appears as a target in Android's Share menu and accepts one or multiple document URIs.
- Registers a virtual destination with Android's native print system. Android renders print jobs
  to PDF and passes that PDF to PaperlessPrinter.
- Queues uploads with WorkManager, retries recoverable network errors, and keeps failed files for
  retry or dismissal.
- Stores the API token encrypted with an AES key held in Android Keystore.
- Supports default tags, correspondent, document type, and an optional created date.
- Matches metadata by name against the Paperless API before submitting document IDs.

The Paperless API upload and metadata endpoints are based on the live OpenAPI schema available at
`/api/schema/`; the server checked during initial development reported API version 6.0.0.

## Configure

1. Install the APK and open PaperlessPrinter.
2. Enter the Paperless server URL and API token, then select **Test connection**.
3. Optionally enter default tags (comma-separated), correspondent, document type, and created date
   (`YYYY-MM-DD`). Names must already exist in Paperless.
4. Select **Save settings**.
5. To print from other apps, enable **PaperlessPrinter** under Android's **Settings > Connected
   devices > Printing** (the exact menu wording varies by device).
6. Share supported documents to PaperlessPrinter, or select PaperlessPrinter from the system print
   destination list.

The default server URL is `http://192.168.69.7:8077`. HTTP is permitted for the configured
self-hosted endpoint; use HTTPS when the server is available over HTTPS.

## Build

Requires JDK 17 and Android SDK platform 36:

```sh
./gradlew assembleDebug
```

The installable debug APK is written to
`app/build/outputs/apk/debug/app-debug.apk`. GitHub Actions builds this APK on pushes and pull
requests and publishes it as a workflow artifact. Pushing a `v*` tag also attaches the built APK
to a GitHub Release. No signing credentials are stored in the repository; release signing is not
configured.

For a Google Play upload, build an Android App Bundle with `./gradlew bundleRelease`. Configure
the upload key through the `PLAY_UPLOAD_STORE_FILE`, `PLAY_UPLOAD_STORE_PASSWORD`,
`PLAY_UPLOAD_KEY_ALIAS`, and `PLAY_UPLOAD_KEY_PASSWORD` environment variables. Without these
variables, Gradle creates an unsigned release bundle that cannot be uploaded to Play Console.
See [PLAY_STORE_RELEASE.md](PLAY_STORE_RELEASE.md) for the release checklist.

## Windows

This project is an Android application. It cannot be installed as a native Windows app or Windows
printer. Windows support would require a separate Windows client/print integration.
