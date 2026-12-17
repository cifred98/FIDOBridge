# Developer verification

Use this checklist on a clean install and, where available, an upgrade from the previous UI. Record the app commit/build type, Android version, device and provider/browser versions, and the pass/fail outcome. Do not retain screenshots of provider prompts, QR codes, packet bytes from a session, or account details.

## Setup

- [ ] Follow the [build instructions](../README.md#build-this-branch). Use a debug build for **Inspector → Session status**.
- [ ] Use a dedicated test vault, test account and a site you administer or are authorized to test. In **Connect → Password manager setup**, verify **Open settings** leads to the provider picker or Android Settings. Use a provider that documents support for the bridge's credential requests. Stop if the provider marks the caller or request untrusted.
- [ ] Start only requests you intend to approve. The readiness labels describe the device, not provider trust or a successful sign-in.

## Connect

| Scenario | What to check on a device |
| --- | --- |
| **QR without NFC or HCE** | The app installs, **Connect** shows that NFC tap is unavailable, and **Browser QR** remains usable with compatible Bluetooth, camera, network and permissions. Register and sign in from the test browser. |
| **NFC available** | With NFC enabled on an HCE-capable phone, **Connect** indicates readiness even with camera and Nearby devices access denied. On a compatible reader, register and sign in. Disable NFC, return to **Connect**, and check that its status updates. |
| **Permission and radio changes** | Deny camera and Nearby devices separately. Manual entry should still be offered without camera access, but both QR paths still need Nearby devices access. Return from Android Settings and confirm the readiness labels refresh. |
| **Cancellation and recovery** | Cancel from the provider prompt and, separately, use **Cancel session** in Browser QR. Cancelling in Browser QR closes the connection; if the password manager is still open, cancel that prompt too. Closing the connection does not undo an approval. Start a fresh request and check that retry works. Compare a disconnected session with a completed one: the test browser or reader is the source of truth for the result. |

## Developer Lab and Inspector

- [ ] **Developer Lab** shows the full catalog, with **Common registration and sign-in** and **Compatibility and diagnostics** first. Tap **Show catalog legend**, search by code or meaning, then choose a label from **Status: All**. **Clear all filters** must restore the full list.
- [ ] From the profile picker, choose **Duplicate current as draft** or **Start an empty draft**. Edit dummy values, check **Preview profile**, and discard: saved profiles must not change. Repeat and save under a unique name: the original and new profile must remain distinct.
- [ ] In **Inspector → Examples**, open an NFC/CTAP, QR hybrid or WebAuthn example. Search decoded fields by name, value or explanation. Use **Show bytes** and then **Clear search and close**; all fields should return in the same example. Repeat with **Show all fields** on the sample itself.
- [ ] Start a test attempt from **Connect**. In a debug build, **Inspector → Session status** should show predefined events even if it wasn't open during the attempt. **Clear** empties the list. A live status event must not appear as an example, and release builds must not offer the timeline.
- [ ] Compare live capability claims before and after a Lab sample edit, using the test client's capability display if available. The edit must not change the live response or mark an unsupported feature as implemented. On upgrade, old capability and verification preferences should not reappear as live behavior.

- [ ] On a reference browser and provider, check a test registration that requires a discoverable credential or verification. Record whether the browser offers FIDOBridge and reaches the provider prompt; a client can filter out authenticators based on advertised capabilities before the provider runs. Do not treat an omitted capability as verified by the provider.

## What is verified

Focused JVM checks cover QR/NFC readiness rules, Lab catalog ordering and search, draft isolation and restore, Inspector decoding and byte ranges, bounded status history, and conservative capability responses. The [build instructions](../README.md#build-this-branch) include the complete unit-test command. The device checks above still need to be done; successful compilation or fixture tests do not establish interoperability with a browser, NFC reader or credential provider.
