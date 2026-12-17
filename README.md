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

The phone running FIDOBridge needs **Android 14 or newer**. For live registration and sign-in, its credential provider must support passkeys and authorize the app to make requests for another origin. Installing the app does not grant that trust. Check the [Android guidance for privileged callers](https://developer.android.com/identity/sign-in/privileged-apps) and the provider’s documentation. If the provider rejects the caller, stop and check compatibility rather than dismissing a trust warning.

### Browser QR (hybrid)

1. On a nearby computer, start registration or sign-in on your test site and choose the option to use another device. Leave the browser’s QR code visible.
2. On the phone, open **Connect** and choose the QR scanner. Allow camera and Nearby devices access when prompted.
3. Scan the code. Review the site and operation in the password manager, approve only the expected request, and check the final result in the browser.

This path requires a compatible camera, Bluetooth Low Energy advertising, proximity to the client and network access to the tunnel. NFC and host card emulation (HCE) are **optional**. If the scanner cannot start, check camera access, Bluetooth, Nearby devices and device capabilities before requesting a fresh QR code.

### NFC tap

1. Use a phone with NFC and [host card emulation](https://developer.android.com/develop/connectivity/nfc/hce). Turn NFC on and check readiness in **Connect**.
2. Start the security-key flow on an NFC-capable test reader and hold the phone near the reader.
3. Review the password manager prompt. Keep the phone in place during approval, then check the result on the reader.

The Android HCE service receives taps in the background. The scanner, camera and Bluetooth permissions are not required for this path.

## Explore the protocol

**Developer Lab** opens the full reference catalog. Search by abbreviation or meaning, then select a field for its explanation, support status and reference. For example, `rk` refers to discoverable credentials. The status distinguishes bridge code from provider-dependent, client-side, partially implemented and preview-only behavior. It is not a compatibility test of the installed password manager.

Create or copy a local sample profile, edit a field or add a custom one, and review **Changes**. Reset affects the selected profile, not the password manager. Profile data persists, so use dummy values only. Profiles model examples; they do not change live requests, provider approval, advertised capabilities or the inspector’s built-in fixtures.

In **Inspector**, select a sample and tap fields to see what they mean alongside the example bytes. The examples include NFC command and response envelopes (APDUs), CTAP status and CBOR fields, WebAuthn authenticator data and hybrid setup metadata. An NFC exchange can succeed while the credential operation fails: compare the two status fields in the error example. The examples are synthetic, not captured sessions or a general-purpose decoder for arbitrary packets.

In debug builds, **Inspector → Session status** shows the last 100 events, newest first. Entries contain a timestamp and a predefined stage or outcome, not raw commands, QR codes, provider responses, credentials or exception text. The timeline is process-local; use **Clear** to empty it. A provider response or a closed tunnel does not mean the site accepted the sign-in.

## Coverage and limits

| Area | Current scope |
| --- | --- |
| `GetInfo` | Existing `FIDO_2_0` baseline, authenticator model ID (AAGUID) and the observed transport when known. Does not advertise optional provider features or arbitrary profile values. |
| `MakeCredential` / `GetAssertion` | Delegated to Android Credential Manager. Both request user verification; availability depends on the provider and platform. |
| Other commands and extensions | Catalog coverage is not protocol implementation. The router does not implement other commands such as authenticator reset, client PIN or credential management. |
| Hardware validation | Pending. Neither general phone/reader compatibility nor conformance is claimed. |

**Upgrades:** older verification and capability overrides remain stored but are ignored for live requests and capability discovery. The bridge no longer rewrites presence, verification or backup flags. The older registration path still uses the bridge’s configured AAGUID and attestation format, including its existing local key and certificate for packed attestation. This is not a hardware provenance guarantee or a migration of that identity.

### Suggested verification

- Check that **Connect** permits QR setup on a phone without NFC, and that declining camera permission does not block NFC on an HCE-capable phone.
- On both paths, try registration, sign-in, cancellation, an interrupted connection and a fresh retry using test credentials. Confirm success on the test site, not just in the app.
- Compare a clean install with an upgrade. Inspect the active transport and verify that changing a Lab profile does not alter live requests. Confirm the status timeline clears and contains no payloads.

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
