# PaperlessPrinter master plan

## Project

- **Repository:** [5310H/PaperlessPrinter](https://github.com/5310H/PaperlessPrinter)
- **Android application ID:** `com.trahreg.paperlessprinter`
- **Platform:** Native Android, Kotlin, Gradle Kotlin DSL
- **Minimum Android version:** Android 8.0 (API 26)
- **Paperless server:** configured on-device; the initial URL is `http://192.168.69.7:8077`
- **Credentials:** entered by the user in the app; never put API tokens in source, logs, Actions, or APK configuration
- **Windows:** not supported by this Android app; a Windows client would be a separate project.

## Product goal

Send documents to Paperless-ngx without first opening Paperless:

1. Receive one or more content URIs from Android Share intents.
2. Register a native Android Print Service so the system print spooler can render documents as
   PDFs and offer PaperlessPrinter as a printer destination.
3. Store server settings and an encrypted API token, test the connection, and optionally apply
   default tags, correspondent, document type, and created date.
4. Queue reliable uploads, show their state and progress, retry recoverable or failed work, and
   preserve failed files until retry or dismissal.

## Current implementation status

- [x] Native Android/Gradle project scaffold and Android 8.0 minimum.
- [x] Android Share target for single and multiple document URIs.
- [x] Native Print Service registration and virtual printer discovery.
- [x] WorkManager upload queue, duplicate-content coalescing for pending work, progress, and
  retryable network failures.
- [x] Settings UI and AES-GCM API token encryption backed by Android Keystore.
- [x] API connection test and upload metadata lookup by name.
- [x] GitHub Actions debug APK build/artifact workflow; tagged `v*` builds attach the APK to a
  GitHub Release.
- [x] Project source and this plan pushed to the GitHub `main` branch.
- [x] Successful debug APK build on GitHub Actions; package metadata and debug signature verified.
- [x] Project documentation and this maintained master plan.
- [ ] Successful local APK build (the current ARM development environment lacks an accepted
  Android SDK Build Tools license; GitHub Actions builds successfully).
- [ ] Verify login with the user's API token and confirm a document appears in Paperless.
- [ ] Test Share, multiple-file Share, and system printing on Android devices.
- [ ] Test invalid-token and unavailable-server messages, retry, and settings persistence.
- [ ] Prepare a signed release APK after phone testing and release-signing setup.

The Paperless server's live OpenAPI schema was checked during initial development. It identified
Paperless-ngx API version 6.0.0 and confirmed `/api/documents/post_document/`, `PostDocumentRequest`,
and the correspondent, document type, tag, and created-date fields used by the client.

## Ordered development phases

### Phase 1 — Foundation

- Maintain the Android Studio-compatible project, Gradle wrapper, manifest, and build workflow.
- Build and resolve Android compile errors.

### Phase 2 — Paperless connection

- Save the URL and metadata preferences; encrypt the API token with Android Keystore.
- Test API authentication and report server errors clearly.

### Phase 3 — Share integration

- Accept supported Android content URIs, including multiple selections.
- Stage shared data in app-private storage before queuing uploads.

### Phase 4 — Print integration

- Appear in Android's system print destination list as a virtual printer.
- Receive the print spooler's rendered PDF, upload it, reflect progress, and handle cancellation.

### Phase 5 — Reliability and interface

- Show upload status, retain failures, support retry/dismissal, and expose useful errors.
- Apply configured metadata only after resolving names against the Paperless API.

### Phase 6 — Release

- Complete real-device tests, configure release signing, document installation, and publish the
  installable APK through GitHub Releases.

## Build and delivery

- Local build: `./gradlew assembleDebug` with JDK 17 and Android SDK platform 35.
- Pushes and pull requests build and upload `app-debug.apk` as a GitHub Actions artifact.
- Pushing a `v*` tag builds the APK and attaches it to a GitHub Release.
- No release keystore or signing secret is committed; release signing remains a later task.
