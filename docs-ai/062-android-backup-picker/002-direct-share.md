# 062.002 — Import backups from the Android share sheet

## Context

On the reported Android 17 device, DocumentsUI lists the AndroMeld transfer
folder as empty while MT Manager shows the transferred JSON in that folder.
The GET_CONTENT fallback did not open a chooser on this device.

## Decision

Keep the standard picker and replace the GET_CONTENT fallback with direct
sharing from a file manager. A dedicated receiver accepts a single readable
content URI and asks before merging the backup using the existing importer.
Provider MIME labels help Android resolve the share target. The importer
continues to identify ZIP and JSON from the incoming bytes.

## Evidence

The Android debug build and all 45 JVM tests passed. The 0.1.29 APK retains
the signing certificate used for 0.1.28. MT Manager reported a successful
installation on the affected device, and the user subsequently confirmed
they completed the import but found the process cumbersome.

## Open issues

DocumentsUI may still show a blank transfer folder. The 0.1.29 workaround
depends on sharing an openable file from a file manager. During reproduction,
MT Manager displayed the JSON but its Share command did not surface a share
sheet on one attempt. The exact provider-side cause and equivalent device
results for both file formats were not independently confirmed.
