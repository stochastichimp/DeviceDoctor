# Verification and release gates

| Environment | Status |
|---|---|
| JVM rule and catalog assertions | 412 passed |
| Full-screen display tests | 8 passed with Robolectric 4.14.1 across API 32 and 35. See integration/DisplayTest.java. |
| Robolectric native graphics | 0.1.2 capture fixture passed with simulated touches and generated PCM on API 32 |
| Android build tools 35.0.0 | Packaged, v2 and v3 signatures verified |
| Android emulator / physical devices | No runs |
| Android 8–10 low RAM, current Pixel and AOSP without GMS | Pending |
| Samsung, Xiaomi, OnePlus, OPPO, Vivo, Realme, Motorola | Pending |
| Small screen, notched screen, tablet, folded and unfolded | Pending |
| Known-good and known-fault hardware, chargers, cables, OTG, BLE, NFC | Pending |

For each run record build hash, model, OS, posture, accessory type, ambient conditions, expected and observed outcomes, and a redacted export. Never use a visibly unsafe device to test thermal handling.

- [ ] Open offline. Deny, revoke and permanently deny permissions. Verify absent sensors, disabled services, timeouts and null measurements never cause a hardware failure verdict.
- [ ] Pause, cancel, background, lock, rotate and simulate a call during each active check. Verify resource release, interruption evidence, route and brightness restoration, safe restart, and no stale callbacks.
- [ ] Verify tap, trace, two pointers, cutouts and hinges. Test TalkBack, large fonts, alternate orientations and accessible skip controls.
- [ ] Verify low-volume speaker, receiver, mono, wired and Bluetooth routes, recording, silence, clipping, replay, route changes, camera orientation and flashlight cleanup.
- [ ] Exercise low storage, force stop during hashing, next launch cleanup, simulated digest corruption, provider denial and drive removal. Check that unrelated files remain untouched.
- [ ] Inject thermal events and invalid battery readings. Compare A/B/A under matched and mismatched conditions. Validate thresholds against references before shipping.
- [ ] Compare JSON, HTML and displayed counts, redaction, deletion, share grants and backup behavior. Test long histories.
- [ ] Add Android instrumentation coverage, review supported SDK and privacy requirements, complete store declarations and sign separately for release. Require no critical safety, data loss or crash issues.
