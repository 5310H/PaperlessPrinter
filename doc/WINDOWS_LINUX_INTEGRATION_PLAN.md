# Windows and Linux print integration plan

## Goal

Let a user choose PaperlessPrinter from Windows or Linux print dialogs and send the resulting
document to Paperless-ngx. Reuse the planned network IPP bridge rather than adding desktop printer
drivers to the Android application.

## Shared architecture

```text
Windows / Linux print dialog
        │ IPP over trusted local network
        ▼
PaperlessPrinter IPP bridge (always-on host)
        │ normalize supported document format to PDF if needed
        │ HTTPS + API token
        ▼
Paperless-ngx upload API
```

The bridge owns Paperless authentication and document upload. Client computers should only need
the bridge's local printer URI. The bridge should not expose its IPP port to the public internet.
The Paperless upload endpoint accepts a multipart `document` and optional `title`:
[Paperless-ngx REST API](https://docs.paperless-ngx.com/api/).

## Phase 1: finish the common IPP bridge

- Implement and deploy the bridge described in
  [CHROMEBOOK_INTEGRATION_PLAN.md](CHROMEBOOK_INTEGRATION_PLAN.md).
- Start with PDF input and a clear printer name, queue URI, and job status behavior.
- Add printer capability discovery and DNS-SD/mDNS advertisement only after direct-URI printing
  works; direct setup provides a simpler first milestone.
- Record each submitted job's title, input MIME type, size, upload outcome, and Paperless response
  identifier where available. Do not log file data, tokens, or authorization headers.
- Keep a failed print job available for retry, with retention limits and a way to remove it.

## Phase 2: Linux client

CUPS supports network printers using IPP Everywhere, so Linux should be the first desktop client.
[OpenPrinting CUPS](https://openprinting.github.io/cups/) supports AirPrint and IPP Everywhere
network printers.

- Add the bridge by its IPP URI in the distribution's printer settings or `lpadmin`.
- Confirm the queue appears in GTK and Qt print dialogs and from command-line printing.
- Check whether the installed CUPS filters submit PDF, PWG Raster, or another MIME type.
- Prefer driverless setup. If the system converts PDFs to PWG Raster, either teach the bridge to
  accept and convert PWG Raster to PDF or advertise a supported PDF path if client negotiation
  permits it.
- Document distribution-specific setup and firewall notes after validating on a Debian/Ubuntu
  system and one additional common desktop distribution.

## Phase 3: Windows compatibility spike

Windows includes the Microsoft IPP Class Driver for IPP printers. Microsoft positions it for
communication with Mopria-certified printers. The bridge must expose compatible IPP attributes and
document formats, so prove this path before building a Windows-specific driver.
[Microsoft IPP Class Driver overview](https://learn.microsoft.com/en-us/universal-print/fundamentals/universal-print-connector-with-ipp).

- Test on a clean Windows 11 machine using **Settings → Bluetooth & devices → Printers & scanners
  → Add device**, then add the bridge by IPP URI if automatic discovery does not find it.
- Capture which `document-format` Windows actually negotiates and sends for ordinary apps, Gmail
  in a browser, and **Microsoft Print to PDF** workflows.
- First target the Microsoft IPP Class Driver and driverless setup; do not begin with a custom
  kernel printer driver.
- If Windows sends PDF, add/enable the IPP attributes it needs and use the shared PDF upload path.
- If Windows sends PWG Raster, XPS/OXPS, or another format, add a maintained conversion step in
  the bridge and validate text, page size, color, duplex choices, and multi-page output.
- If Windows cannot use the bridge reliably as a standard IPP printer, stop and choose a separate
  Windows client: a signed virtual-printer integration that emits PDF, or a small desktop “Send to
  Paperless” utility that accepts a PDF from the Windows Share/print-to-file flow. Decide based on
  prototype results before committing to driver packaging and signing.

Microsoft's modern Windows print platform prefers IPP and its inbox class driver. Third-party
printer driver servicing rules are changing, which is another reason to validate the standard IPP
route before considering a custom driver:
[Windows printer driver servicing plan](https://learn.microsoft.com/en-us/windows-hardware/drivers/print/end-of-servicing-plan-for-third-party-printer-drivers-on-windows).

## Phase 4: shared metadata and reliability

- Support an optional configured default tag set in the bridge, applying Paperless metadata by
  resolving names to Paperless IDs or using documented API support.
- Use the print job title as the initial document title; sanitize filenames and cap title length.
- Make upload state visible through bridge logs/status endpoint and give clear client errors for
  invalid formats, authentication failures, and unavailable Paperless servers.
- Add bounded retries for transient network/server failures. Avoid duplicate uploads after an
  uncertain response by recording job IDs and request state.
- Protect the API token in environment secrets or a protected secrets file, and document rotation.

## Phase 5: packaging and release

- Ship the IPP bridge as a Docker service for the Paperless host and as a standalone Linux package
  only if users need it on another machine.
- Keep the Windows helper, if the compatibility spike requires one, in its own directory and
  release artifact; do not bundle it into the Android APK.
- Provide a single setup guide with separate Windows and Linux client steps and the bridge URI.
- Test app printing, browser printing, email messages, attachments, large PDFs, offline behavior,
  expired tokens, and bridge restarts on both desktop operating systems.

## Completion criteria

- Linux users can add the IPP queue without a vendor driver and print PDF documents successfully.
- Windows 11 users can add and print through the standard IPP path, or the project has a selected
  and documented Windows-specific fallback.
- Every accepted job appears in Paperless with a useful title; rejected jobs show a visible error
  and do not silently disappear.
- The Paperless API token remains on the bridge host and is never embedded in a client-side printer
  URI or repository file.
