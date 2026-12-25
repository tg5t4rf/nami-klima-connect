# NAMI KLIMA CONNECT

Android companion app project for NAMI Klima scooters.

## Current implemented features

- Dashboard with explicit placeholders until real scooter telemetry is verified.
- Bluetooth Low Energy scanning with signal-strength labels.
- Read-only GATT connection and service/characteristic discovery.
- Automatic scan stop after 10 seconds and scan cleanup when the app leaves the foreground.
- Bluetooth inspection timeout and cleanup.
- Ride-history and navigation screens with clear capability disclosures.
- Persistent km/h and mph display preference.

## Build and tests

GitHub Actions runs:

1. `gradle testDebugUnitTest`
2. `gradle assembleDebug`
3. Uploads the debug APK as the `nami-klima-connect-debug` artifact.

## Important limitations

The app currently discovers Bluetooth services and characteristic capabilities only. It does not yet decode live speed, battery, range or ride data. No scooter-control commands are sent. A successful CI build does not replace testing on the actual scooter while stationary and with adult assistance.
