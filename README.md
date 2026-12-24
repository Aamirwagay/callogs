# FetchCH Arabic v3 — Android source (NOT a tested production APK)

Arabic RTL interface; one permission button; no rider-facing token or stop/pause/sync controls. Android WorkManager attempts sync periodically (minimum 15 minutes, not guaranteed). Existing call history is imported after permissions.

## Build
Upload all contents of this directory to the ROOT of the existing GitHub repo (app/, build.gradle, settings.gradle, gradle.properties, codemagic.yaml). Run android-debug in Codemagic and download the APK artifact. No APK is bundled.

## REQUIRED before successful uploads
Hexnode managed app configuration MUST provide `upload_token` and `company` (mutanawa or afaq). This is deliberately not entered by the rider or embedded in the APK. The current server uses a shared bearer token and does not provide per-device provisioning; do not deploy the shared master token to your fleet. Implement revocable device-specific credentials and matching backend validation first. This version is NOT zero-configuration without managed provisioning.

The existing PHP ingest endpoint may reject `contact_name` or ignore it; server schema/dashboard must be updated to support names. Local pending SQLite database contains sensitive data and is NOT encrypted: implement encryption at rest and an appropriate retention policy before production. Test first on one device with informed authorization. Android/Hexnode policies may limit call-log permission and background execution. No bypass of system permission controls is implemented.
