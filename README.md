# Call History Collector (Android Studio source)

This is a minimal native Android app. Open this folder in Android Studio, let Gradle sync, and build an APK using Build > Build APK(s). Android SDK 35 and Android Gradle Plugin 8.7.3 are required.

## Features
- Requests `READ_CALL_LOG` permission explicitly on user action.
- Scans existing call log entries and stores only distinct phone numbers in an on-device SQLite database.
- Repeated scans do not duplicate numbers. `occurrences` is tracked internally, but only unique numbers are exported.
- Uses Android's document picker to save a CSV compatible with Excel. No network permission and no automatic upload.

## Limitations and security
- Some Android devices, enterprise restrictions, and Google Play policies restrict `READ_CALL_LOG` even for sideloaded apps. Test on an authorized device.
- This is an Android Studio **source project**, not a prebuilt APK; no Android SDK is available in this environment.
- This version normalizes formatting but does not automatically merge local and international variants (e.g., 05... and +9665...). To deduplicate across devices, combine CSVs using a standardized E.164 normalization step.
- If exported CSVs are combined across phones, Excel or your server must deduplicate the combined data. This app deduplicates within each phone only.
- Use only on devices where you have authorization to access call logs, and secure the exported files.

## Single-button flow
Tap **Give All Permissions**. Android asks for Call Logs permission if needed. Once allowed, the app scans the device call log and opens the system file picker to save an Excel-compatible CSV containing unique phone numbers. Android permission consent and file destination selection cannot be silently bypassed.
