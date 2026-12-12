# DeviceDoctor

Offline diagnostics for Android 8.0 and later. Check a used phone, investigate slow charging, or repeat a test after a repair. DeviceDoctor records what you tried, what it observed and what it could not test.

[Download the Android APK](https://github.com/stochastichimp/DeviceDoctor/releases/download/v0.1.2/DeviceDoctor-0.1.2.apk) · [Release notes](https://github.com/stochastichimp/DeviceDoctor/releases/tag/v0.1.2) · [Privacy](PRIVACY.md) · [Test coverage](QA.md) · [Sample report](sample-report.json) · [MIT license](LICENSE)

<p>
<img src="docs/screenshots/home.png" width="23%" alt="Home with Quick and Full checks">
<img src="docs/screenshots/pixel-red.png" width="23%" alt="Full-screen red test pattern">
<img src="docs/screenshots/touch-68.png" width="23%" alt="Partially completed touch grid">
<img src="docs/screenshots/multi-2.png" width="23%" alt="Two simultaneous touch contacts">
</p>

These v0.1.2 captures use the Android app code running in Robolectric with a simulated device profile. Readings are illustrative.

[Full-screen display and touch instructions](docs/v0.1.1.md)

## What you can check

| Area | Examples |
| --- | --- |
| Power and accessories | Battery telemetry, charger stability, matched A/B comparisons, USB discovery |
| Screen and controls | Color patterns, touch coverage, multitouch, buttons and vibration |
| Media | Microphone waveform and replay, audio routing, camera preview and capture |
| Storage and performance | Bounded private-file checks, SHA-256 verification, memory and thermal readings |
| Connectivity and sensors | Active network, BLE discovery, motion, foreground location accuracy, NFC and system biometrics |

Quick check covers nine steps. Full check adds guided interactions and optional accessories. History supports comparison, deletion and HTML or JSON sharing. Coverage is a count of executed checks. Missing permissions, accessories and OS restrictions are recorded separately from potential faults.

## Preview status

Native Android Java app, package `app.devicedoctor.local`, compile and target API 35. No account, analytics, bundled third-party runtime libraries, internet permission or Google Play Services dependency. This repository currently covers Android only. The APK is test-signed. Hardware behavior still needs validation on physical phones.

## Install and try

Use the [v0.1.2 preview APK](https://github.com/stochastichimp/DeviceDoctor/releases/download/v0.1.2/DeviceDoctor-0.1.2.apk) or compile a local build. Compare its SHA-256 digest with the release checksum, then open the APK on Android. If Android requires it, grant installation permission only to the file manager used for this APK, then turn that permission off. Do not bypass security warnings. Use Quick check in airplane mode first. Review the result, retry a single test, pause and resume another inspection, and try sharing both report formats. Uninstalling clears local app data. Keep exported copies separately if needed.

Stop using a hot, damaged or swollen device. Do not connect power or run load tests on it. Do not rely on the app to detect physical damage. Start with low audio volume. Use only a disposable local test folder and a known benign NDEF tag for optional accessory checks.

## Build

Use Bash, OpenJDK 17 or 21, zip, Android SDK platform android-35 and build-tools 35.0.0. Set ANDROID_HOME and run `bash build.sh`. A testing key is created in ~/.android by default. Keep that key private. The distributed APK was built with ECJ 3.39.0 on Java 21 using the ECJ, BUILD_TOOLS, ANDROID_JAR and TEST_KEY environment overrides. Set ECJ to the compiler JAR path to reproduce this compiler choice. The signing key is excluded. Builds with another key require uninstalling this test copy before installing and will lose its local data.

Run `bash test.sh` for the JVM assertions. This downloads org.json 20240303 from Maven Central for host tests unless JSON_JAR points to a local copy. No network is used by the app. Tests exercise the actual Rules, Catalog and Summary classes. They do not instantiate Android UI or hardware APIs.

## Implementation

- Main.java contains navigation, the foreground runner, Android integrations, SQLite persistence and export. SQLite v1 stores an atomic JSON session per row. Android preferences hold settings. Reopening an interrupted session restarts its unfinished step.
- Catalog.java defines quick and full plans and individual tests. Some accessory comparisons are targeted only. Three HTTPS entries are deliberately disabled. No endpoint or internet permission is configured.
- Rules.java implements touch, capacity and charging rules. All thresholds are provisional. The battery temperature guard uses 45 °C or Android severe thermal state. Battery power is signed net power. Cable comparisons require matched conditions. Missing temperature weakens evidence.
- Reports.java exposes individual cache files via temporary read grants. Print HTML using a browser or viewer. JSON includes readable evidence for every result and structured metrics for selected checks.

## Known gaps before release

Real-device behavior remains unverified. Camera preview uses the public legacy camera API, which can hide physical lenses or rotate previews. No optional video test. Android 12+ is required here for receiver selection and Android 9+ for system biometric prompts. Bluetooth counts advertisements without identifying the target. Network path checks are snapshots. Battery monitoring polls once per second and can miss short changes. Full inspection runs independent storage and CPU probes. File provider operations can outlive a timeout and leave a disposable file if the provider disconnects. OS permission handling, audio interruptions and routing restoration need phone testing. Fold hinges and posture are not detected, and Android can reserve touch gestures even in immersive mode. No automatic model baselines, accessory profiles, full localization, or production store submission. Some information is recorded as evidence text rather than typed metrics. See QA.md before making device-support claims.


## Contributing

Run `bash test.sh` and `bash build.sh` before submitting changes. Add a regression test for changed rules. For device-specific issues include Android version, model, test ID, steps, and expected and observed outcomes. Remove private information from reports and screenshots before sharing. Never post signing keys or raw personal recordings.

## License

Released under the [MIT License](LICENSE).
