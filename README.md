# FIDOBridge

FIDOBridge is an **Android developer tool** for exploring passkey registration and sign-in over NFC or a browser QR code. It routes requests to Android Credential Manager and the selected password manager. It is not a standalone passkey vault or a certified security key.

## Choose a workflow

| Screen | Use it to |
| --- | --- |
| **Connect** | Check what your phone supports and start a QR session, or prepare for an NFC tap. |
| **Developer Lab** | Look up protocol fields, try sample values and switch between offline profiles. |
| **Inspector** | Explore decoded example messages. Debug builds also show a separate, in-memory session timeline. |

You can use the catalog and examples without a reader, vault or second device. To try the bridge itself, use an authorized test site, a separate test account and a provider configured for testing.

## Build this branch

Use JDK 21 and Android SDK platform 36.1. From the repository root:

```bash
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`. A published APK from a different branch or tag may have a different UI.

## Connect a test device

Start with **Connect → Password manager setup**. For a test run on a clean install or upgrade, follow the [developer verification checklist](docs/developer-verification.md).

The phone running FIDOBridge needs **Android 14 or newer**. For live registration and sign-in, its credential provider must support passkeys and authorize the app to make requests for another origin. Installing the app does not grant that trust. Check the [Android guidance for privileged callers](https://developer.android.com/identity/sign-in/privileged-apps) and the provider’s documentation. If the provider rejects the caller, stop and check compatibility rather than dismissing a trust warning.

### Browser QR (hybrid)

1. On a nearby computer, start registration or sign-in on your test site and choose the option to use another device. Leave the browser’s QR code visible.
2. On the phone, open **Connect** and choose the QR scanner. Scanning needs camera access. If the camera is unavailable, you can enter a fresh code from your own test browser instead. Both paths need Nearby devices access.
3. Scan or enter the code. Review the site and operation in the password manager, approve only the expected request, and check the final result in the browser.

QR sign-in requires Bluetooth Low Energy advertising, proximity to the client and network access to the tunnel. NFC and host card emulation (HCE) are **optional**. If the scanner cannot start, check camera access, Bluetooth, Nearby devices and device capabilities before requesting a fresh QR code.

### NFC tap

1. Use a phone with NFC and [host card emulation](https://developer.android.com/develop/connectivity/nfc/hce). Turn NFC on and check readiness in **Connect**.
2. Start the security-key flow on an NFC-capable test reader and hold the phone near the reader.
3. Review the password manager prompt. Keep the phone in place during approval, then check the result on the reader.

The Android HCE service receives taps in the background. The scanner, camera and Bluetooth permissions are not required for this path.

## Explore the protocol

**Developer Lab** opens the full reference catalog, with common registration and sign-in fields first, then compatibility and diagnostics. Search by abbreviation or meaning, then select a field for its explanation, support status and reference. For example, `rk` refers to discoverable credentials. Use **Show catalog legend** to distinguish the spec definition, support label and offline sample. **In bridge**, **Provider**, **Partial**, **Client** and **Preview only** describe implementation scope, not the result of a compatibility test on this phone. Use **Clear all filters** to return to the full catalog.

Choose **Duplicate current as draft** or **Start an empty draft** from the profile picker. Edit a field or add a custom one, then use **Preview profile** to review configured values and, optionally, unchanged catalog samples. Save the draft under a new name or discard it. Draft edits leave the original profile untouched. Saved profiles stay on the device and are excluded from Android backup and device transfer. Use dummy values only. Profiles model examples; they do not change live requests, provider approval, advertised capabilities or the inspector’s built-in fixtures.

In **Inspector → Examples**, select a sample, search decoded fields by name, value or explanation, then choose **Show bytes** from a field to highlight its range in the sample. Use **Show all fields** (or **Clear search and close** from the byte view) to reset the search without leaving the example. The examples include NFC command and response envelopes (APDUs), CTAP status and CBOR fields, WebAuthn authenticator data and hybrid setup metadata. An NFC exchange can succeed while the credential operation fails: compare the two status fields in the error example. The examples are synthetic, not captured sessions or a general-purpose decoder for arbitrary packets.

Debug builds automatically keep the last 100 predefined events in memory, even when the Inspector is closed. Open **Inspector → Session status** to view them. **Clear** empties the list without turning off collection. The app does not record packet bytes, QR codes, provider responses, credentials or exception text in this timeline. Release builds do not collect it. A provider response or a closed tunnel does not mean the site accepted the sign-in.

## Coverage and limits

| Area | Current scope |
| --- | --- |
| `GetInfo` | Existing `FIDO_2_0` baseline, authenticator model ID (AAGUID) and the observed transport when known. Does not advertise optional provider features or arbitrary profile values. |
| `MakeCredential` / `GetAssertion` | Delegated to Android Credential Manager. Both request user verification; availability depends on the provider and platform. |
| Other commands and extensions | Catalog coverage is not protocol implementation. The router does not implement other commands such as authenticator reset, client PIN or credential management. |
| Hardware validation | Pending. Neither general phone/reader compatibility nor conformance is claimed. |

**Experimental compatibility:** Capability discovery deliberately does not advertise optional provider features such as discoverable credentials or built-in user verification. Some clients may therefore filter out this authenticator for requests that require those advertised features, before Android shows a prompt. Validate on a reference browser and provider before treating the branch as release-ready; enabling offline Lab settings will not change this.

**Upgrades:** older verification and capability overrides remain stored but are ignored for live requests and capability discovery. The bridge no longer rewrites presence, verification or backup flags. The older registration path still uses the bridge’s configured AAGUID and attestation format, including its existing local key and certificate for packed attestation. This is not a hardware provenance guarantee or a migration of that identity.

References for future coverage: [CTAP 2.3 Proposed Standard](https://fidoalliance.org/specs/fido-v2.3-ps-20260226/fido-client-to-authenticator-protocol-v2.3-ps-20260226.html) and [WebAuthn Level 3](https://www.w3.org/TR/2026/REC-webauthn-3-20260825/).

## Architecture

```
NFC Reader                          Compatible browser
    │                                     │
    ▼ (ISO 7816 APDUs)                    ▼ (QR code)
FidoNfcService (HCE)               CableQrScanScreen
    │                                     │
    │                                     ▼
    │                               CableSession
    │                                 ├── CableTunnel (WebSocket)
    │                                 ├── CableBleAdvertiser
    │                                 └── NoiseHandshake (KNpsk0)
    │                                     │
    ▼ (CTAP2 commands)                    ▼ (CTAP2 commands)
Ctap2CommandRouter ◄──────────────────────┘
    │
    ├── GetInfo → Ctap2Authenticator (immediate response)
    │
    └── MakeCredential / GetAssertion
            │
            ▼
        CredentialBridgeActivity
            │
            ▼ (WebAuthn JSON)
        Android CredentialManager
            │
            ▼
        Configured password manager
```

## License

This project is provided as-is for educational and personal use.
