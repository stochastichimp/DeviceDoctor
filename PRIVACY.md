# DeviceDoctor test build privacy

DeviceDoctor needs no account and includes no analytics or internet permission. Android and external apps or document providers may use their own services. Choose a local folder for offline file tests.

Session history contains the manufacturer and model, Android version, timestamps, outcomes, test evidence and selected measurements. It stays in the app sandbox. Android backup is disabled in the manifest. Manufacturer-specific device transfer behavior may vary. Delete individual inspections from History or clear app data to remove all history and settings.

Camera and microphone checks use temporary memory. Location checks retain age and accuracy only. Bluetooth discovery counts advertisements. NFC tests check for a readable NDEF message. Biometric checks use Android's prompt. No raw photos, recordings, coordinates, biometric templates, tag contents or device network identifiers are written to reports.

Private storage probes remove their own temporary files and retry cleanup at startup. A disconnected external provider may retain a DeviceDoctor test file. Reports are shared only through the Android chooser. Review reports before sharing. The model can be hidden in Settings. Cached exports are removed with the session or on a subsequent launch after 24 hours. Recipient copies are controlled by the recipient.
