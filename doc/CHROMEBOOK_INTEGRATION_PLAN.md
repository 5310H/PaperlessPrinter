# Chromebook print integration plan

## Goal

Make PaperlessPrinter selectable from the ChromeOS print destination list. The Android app's
`PrintService` works with Android's print framework; installing that app from Google Play does not
register it as a ChromeOS printer. ChromeOS supports manually adding a network printer by address
and IPP queue, so the Chromebook path will use a small IPP-to-Paperless bridge on the local
network.

## Proposed architecture

```text
Gmail / ChromeOS app
        │ ChromeOS print dialog (IPP over local network)
        ▼
PaperlessPrinter IPP bridge
  - receives PDF print jobs
  - applies/derives a document title
  - holds Paperless API token outside the Chromebook
        │ HTTPS + Paperless API token
        ▼
Paperless-ngx /api/documents/post_document/
```

Run the bridge on the same always-on machine or LAN as the Paperless server. It can be packaged as
a separate Docker service in this repository; it should not be hosted by the Android app. The
Chromebook and bridge must be able to reach each other on the local network.

## Implementation phases

### 1. Confirm the deployment target

- Identify where Paperless-ngx runs and whether Docker Compose is available there.
- Choose a stable LAN hostname or IP for the bridge and reserve a TCP port for IPP.
- Keep the printer endpoint limited to the trusted LAN. Do not expose unauthenticated IPP to the
  public internet.

### 2. Implement the IPP bridge

- Add a separate `chromebook-bridge/` service with a small, maintained IPP server implementation.
- Provide an IPP printer endpoint at a documented queue path (for example `/ipp/print`).
- Advertise PDF (`application/pdf`) as the supported document format and provide the basic
  printer attributes ChromeOS needs to add and use the printer.
- Accept print jobs, validate that the payload is a PDF, and derive a safe title from the IPP job
  name or submitted filename.
- Return a successful IPP job response only after Paperless accepts the upload. Return a clear
  failed job response if validation or upload fails.
- Avoid logging document content, API tokens, or authorization headers.

### 3. Upload to Paperless-ngx

- Configure the Paperless base URL and API token through environment variables or a protected
  secrets file excluded from version control.
- Upload the PDF as the multipart `document` field to
  `/api/documents/post_document/`, with the print job name as the optional title.
- Use HTTPS to Paperless whenever available; never put the API token in source code or the
  Chromebook printer URI.
- Set reasonable upload limits and timeouts, and retain a failed job temporarily only if needed
  for retry or diagnosis. Provide a way to inspect bridge logs without exposing credentials.

### 4. Package and document deployment

- Add a Dockerfile and an example Compose service that exposes the IPP port only on the LAN.
- Document required settings, port/firewall needs, startup behavior, update steps, and token
  rotation.
- Do not couple bridge deployment to the Android Play Store build; the bridge must run even when
  no phone or Chromebook app is open.

### 5. Add the printer on ChromeOS

- Open **Settings → Device → Printers and scanners → Add printer manually**.
- Enter the bridge host/IP and port, select IPP, and use the bridge queue path.
- Add it once as a saved printer, then select PaperlessPrinter from the print dialog instead of
  **Save as PDF** or a physical printer.

Google's Chromebook instructions say manual setup takes the printer's network address, protocol,
and queue; IPP and `ipp/print` are common values. The exact URI will depend on the bridge's chosen
port and path: [Chromebook printer setup](https://support.google.com/chromebook/answer/7225252?hl=en-EN).

### 6. Validate end to end

- Print a Gmail message to the bridge and verify the resulting document appears in Paperless.
- Test an email attachment, a multi-page PDF, a long title, and a large PDF.
- Test invalid input, unavailable Paperless, expired token, and bridge restart behavior.
- Confirm the Chromebook reports failures and that failed uploads do not disappear silently.
- Verify logs and temporary files do not retain secrets or documents longer than intended.

Paperless-ngx documents its upload endpoint and supported `document` and `title` fields here:
[Paperless-ngx REST API](https://docs.paperless-ngx.com/api/).

## Out of scope for this phase

- The Play Store listing does not itself make an Android `PrintService` appear in ChromeOS's
  print destination list.
- Windows printer support remains a separate follow-up project after Chromebook printing works.
- This bridge handles print-to-Paperless. A Gmail toolbar button or automatic mailbox ingestion
  would be separate features.
