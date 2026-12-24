# FetchCH Android project (v2.0 candidate)

This is source code, **not a compiled or tested APK**. Replace the previous GitHub project files with this project, then run Codemagic `android-debug` to build.

Features: user-visible enrollment and permissions, historical call-log import, optional saved contact names, HTTPS upload, offline SQLite queue, 15-minute WorkManager periodic sync, unique Android ID and company selection, deduplication on the server, stop sync button.

IMPORTANT DEPLOYMENT GATES:
- The existing server `ingest.php` accepts `contact_name` in payload but **ignores it**. Names are NOT stored/displayed until the backend is separately upgraded.
- The existing server uses ONE shared upload token. This prototype requires admin provisioning that token on each device; this is not secure for a large production fleet. Implement per-device credentials with revocation and server enrollment before mass rollout. Do not commit upload tokens or passwords to GitHub.
- This prototype caches pending phone numbers and names in private SQLite without encryption. Use Android Keystore-backed encryption before deploying to a fleet handling personal data.
- Android background work is best-effort and not immediate; the app may need to be opened after enrollment. Android may restrict READ_CALL_LOG permissions, especially on newer OS versions. Test managed permissions on one Hexnode device.
- Android app updates require consistent signing keys. Codemagic debug APKs are not appropriate for fleet production; configure release signing and Hexnode managed updates.
- Ensure lawful purpose, employee notice, retention, and access control before collecting historical calls and contacts.
- The current backend event dedup key is based on device/company/number/type/time/duration; identical calls can be merged. A call-log row identifier should be added to a future backend schema for stronger dedup.
