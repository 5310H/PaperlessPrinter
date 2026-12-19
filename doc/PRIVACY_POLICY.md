# PaperlessPrinter Privacy Policy

Last updated: 2026-12-18

PaperlessPrinter is an Android client for sending documents to a Paperless-ngx server that you
configure. The app is maintained as open-source software. The app publisher does not operate a
document upload service and does not receive your documents or API token.

## Information handled by the app

- The Paperless server address, API token, and optional default metadata you enter are stored on
  your device. The API token is encrypted using Android Keystore-backed encryption.
- Documents you share or print are staged in app-private storage while they wait to upload. After
  a successful upload, the staged copy is deleted. Failed uploads may remain on the device so you
  can retry or dismiss them.
- The app sends the selected document, its title, your configured metadata, and the API token
  directly to the Paperless server address you configured. Your Paperless server processes and
  stores that information under its own policies.
- The app uses Android WorkManager to queue uploads and retry temporary failures. It does not
  include advertising or analytics SDKs.

## Sharing and retention

Only documents you explicitly share or print to PaperlessPrinter are queued. The app keeps failed
upload files until a successful retry or your dismissal of the failed item. Removing the app also
removes its app-private settings and staged files, subject to Android device backup behavior; app
backup is disabled in the manifest.

## Security

The API token is encrypted at rest on the device. Connections to an `https://` Paperless server use
TLS. The app also permits `http://` for users who choose a self-hosted server without HTTPS; HTTP
does not encrypt traffic between the device and that server. Configure the server address you
trust and protect access to your Paperless server.

## Your choices and contact

You control the server address, token, and documents submitted. You can change or clear the saved
settings in the app and remove failed queued files from its Uploads list. For questions or privacy
requests, contact the app publisher through the support contact listed on its Google Play page.

This policy must be reviewed and the contact details completed before publication. The public
version hosted for Play Console should match the app behavior and Play Console declarations.
