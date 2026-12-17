package com.puntokek.fidobridge

// Reference data only. Neither this model nor the local profiles feed the protocol stack.
internal enum class LabGroup(val title: String) {
    OPTIONS("Options"), EXTENSIONS("Extensions"), VERSIONS("Versions"), TRANSPORTS("Transports"),
    ALGORITHMS("Algorithms"), PIN("PIN protocols"), INFO("Device info"), FLAGS("Flags"),
    ATTESTATION("Attestation"), CUSTOM("Custom")
}

internal enum class LabStatus(val label: String, val detail: String) {
    BRIDGE("In bridge", "The bridge includes this path. Actual availability also depends on the device."),
    PROVIDER("Provider", "Android or your password manager decides whether this request is supported."),
    PARTIAL("Partial", "The bridge implements part of this feature, not the full specification."),
    CLIENT("Client", "This is handled by the browser or platform, not the bridge."),
    PREVIEW("Preview only", "No live implementation is claimed. You can model this field in a local profile.")
}

internal data class LabField(
    val group: LabGroup,
    val key: String,
    val name: String,
    val description: String,
    val status: LabStatus,
    val reference: String,
    val url: String,
    val example: String? = null,
    val toggle: Boolean = true
) {
    // Different namespaces intentionally contain some of the same wire names.
    val id get() = "${group.name}:$key"

    fun matches(query: String) = query.isBlank() ||
        listOf(key, name, description, group.title, status.label)
            .any { it.contains(query.trim(), ignoreCase = true) }
}

private const val CTAP = "https://fidoalliance.org/specs/fido-v2.3-ps-20260226/fido-client-to-authenticator-protocol-v2.3-ps-20260226.html"
private const val WEB = "https://www.w3.org/TR/2026/REC-webauthn-3-20260825/"
private const val COSE = "https://www.iana.org/assignments/cose/cose.xhtml#algorithms"
private const val GET_INFO = "CTAP 2.3 §6.4"
private val preview = LabStatus.PREVIEW
private val provider = LabStatus.PROVIDER

internal val labCatalog = buildList {
    fun option(key: String, name: String, help: String, status: LabStatus = preview, sample: String? = null) {
        add(LabField(LabGroup.OPTIONS, key, name, help, status, GET_INFO, CTAP, sample))
    }

    option("rk", "Discoverable credentials", "Resident keys let the provider find an account without the site first sending a credential ID. This can enable username-free sign-in.", provider, "true")
    option("up", "User presence", "Checks that someone is interacting with the device. Presence alone does not establish who they are.", provider, "true")
    option("uv", "User verification", "A built-in check, such as a fingerprint, can confirm the user. False means available but not configured; omitted means unsupported.", provider, "true")
    option("plat", "Platform authenticator", "True means the authenticator is tied to the client device. A phone acting as a roaming key for another computer is not a platform authenticator for it.", preview, "false")
    option("clientPin", "Client PIN", "A client can collect a security key’s PIN. True means a PIN is set; false means one can be set. This is not the phone’s screen lock.")
    option("pinUvAuthToken", "Permission tokens", "A PIN or user verification can authorize limited operations with a temporary token. The setting does not contain a token.")
    option("noMcGaPermissionsWithClientPin", "Restrict PIN permissions", "A PIN token cannot authorize credential creation (MC) or sign-in (GA). This setting only applies when client PIN is supported.")
    option("largeBlobs", "Large blob storage command", "The authenticator can store an array of larger data objects. This is distinct from the direct largeBlob extension.")
    option("ep", "Enterprise attestation", "Allows managed deployments to request identifying attestation where policy permits. False means supported but disabled.")
    option("bioEnroll", "Biometric enrollment", "Reports enrollment through the authenticator’s management commands. True means at least one enrollment exists, not just that the phone has a sensor.")
    option("userVerificationMgmtPreview", "Preview biometric enrollment", "Legacy CTAP 2.1 preview form of biometric management. Modern implementations use bioEnroll.")
    option("uvBioEnroll", "Verify for enrollment", "A built-in verification method can authorize biometric enrollment management. Requires the bioEnroll capability.")
    option("authnrCfg", "Authenticator configuration", "The client can request changes to supported authenticator settings, separate from the phone’s system preferences.")
    option("uvAcfg", "Verify for configuration", "Built-in user verification can authorize the configuration command. Applies only with authnrCfg.")
    option("credMgmt", "Credential management", "The authenticator exposes commands for managing discoverable credentials. This differs from opening a password manager’s own UI.")
    option("perCredMgmtRO", "Read-only credential management", "Supports a persistent authorization for reading credential metadata without permission to modify it.")
    option("credentialMgmtPreview", "Preview credential management", "Older CTAP 2.1 preview interface for managing credentials. It predates credMgmt.")
    option("setMinPINLength", "Set minimum PIN length", "Allows the client to configure a minimum PIN length on the authenticator, not in this app.")
    option("makeCredUvNotRqd", "Non-discoverable key policy", "Indicates whether creation of a non-discoverable credential can omit verification. Incompatible with alwaysUv being on.")
    option("alwaysUv", "Always verify the user", "Requires verification even if a relying party does not ask for it. False means supported but disabled.")

    fun extension(key: String, name: String, help: String, section: String) {
        add(LabField(LabGroup.EXTENSIONS, key, name, help, preview, "CTAP 2.3 §12.$section", CTAP))
    }
    extension("credProtect", "Credential protection", "Controls when a credential can be discovered or used before user verification.", "1")
    extension("credBlob", "Small credential blob", "Associates a small application-defined byte string with a credential at registration.", "2")
    extension("largeBlobKey", "Large blob key", "Supplies a credential-specific key for a client to protect its larger stored object. It is not the object itself.", "3")
    extension("largeBlob", "Large blob", "Lets a client associate a larger object with one passkey. CTAP also defines a direct extension distinct from largeBlobs.", "4")
    extension("minPinLength", "Minimum PIN disclosure", "Authorized sites can learn the configured minimum PIN length, never the PIN itself.", "5")
    extension("pinComplexityPolicy", "PIN complexity disclosure", "Reports whether an additional PIN policy applies beyond minimum length.", "6")
    extension("hmac-secret", "Credential-bound secret", "Derives a repeatable result for a credential and supplied salt. This extension is separate from the signing key.", "7")
    extension("hmac-secret-mc", "Secret at registration", "Supports evaluating the HMAC extension when creating the credential, instead of only during sign-in.", "8")
    extension("thirdPartyPayment", "Third-party payment", "Marks a credential for compatible payment confirmation flows initiated outside the registering site.", "9")

    fun client(key: String, name: String, help: String, section: Int, anchor: String) {
        add(LabField(LabGroup.EXTENSIONS, key, name, help, LabStatus.CLIENT, "WebAuthn §10.1.$section", "$WEB#$anchor"))
    }
    client("appid", "Legacy application ID", "Allows a client to check credentials created under the older U2F application identifier.", 1, "sctn-appid-extension")
    client("appidExclude", "Legacy duplicate check", "Checks older U2F registrations when excluding existing credentials during registration.", 2, "sctn-appid-exclude-extension")
    client("credProps", "Credential properties", "Asks the client whether a newly created credential is discoverable.", 3, "sctn-authenticator-credential-properties-extension")
    client("prf", "Pseudo-random function", "Requests a repeatable result tied to a passkey and input. Browser support alone does not prove bridge support for hmac-secret.", 4, "prf-extension")

    fun version(key: String, name: String, help: String) {
        val current = key == "FIDO_2_0"
        add(LabField(LabGroup.VERSIONS, key, name, help, if (current) LabStatus.PARTIAL else preview,
            GET_INFO, CTAP, if (current) "true" else null))
    }
    version("FIDO_2_0", "CTAP 2.0", "The baseline bridge handles capability discovery, credential creation and sign-in. This is not a certification claim.")
    version("FIDO_2_1_PRE", "CTAP 2.1 preview", "A legacy identifier for prototype commands, not the final CTAP 2.1 behavior.")
    version("FIDO_2_1", "CTAP 2.1", "Adds capabilities including permission-scoped tokens and management commands. CTAP 2.2 did not introduce a separate version string.")
    version("FIDO_2_3", "CTAP 2.3", "A newer feature set with additional requirements, including hmac-secret. A profile label alone does not implement these operations.")
    version("U2F_V2", "Universal Second Factor", "Older CTAP1 protocol. Seeing this text during NFC selection alone does not mean legacy commands work.")

    fun transport(key: String, name: String, help: String, status: LabStatus = preview) {
        add(LabField(LabGroup.TRANSPORTS, key, name, help, status, "WebAuthn §5.8.4", "$WEB#enum-transport"))
    }
    transport("nfc", "Near-field communication", "Tap the phone on an NFC reader. Requires host card emulation on this phone.", LabStatus.BRIDGE)
    transport("hybrid", "Cross-device QR", "Scan a browser code. Bluetooth confirms proximity for the hybrid flow; NFC is not needed.", LabStatus.BRIDGE)
    transport("ble", "Bluetooth Low Energy", "A direct Bluetooth authenticator connection, distinct from Bluetooth’s role in QR hybrid.")
    transport("usb", "USB security key", "A wired roaming authenticator connected to the client’s USB port.")
    transport("internal", "Internal authenticator", "An authenticator built into the client device, not a separate phone acting as a key.")
    transport("smart-card", "Contact smart card", "The key connects through the electrical contacts of a compatible card reader.")

    fun algorithm(key: String, id: Int, method: String) {
        add(LabField(LabGroup.ALGORITHMS, key, "COSE $id", "$method. A site lists accepted signature algorithms; the provider selects one it supports.",
            provider, "IANA COSE algorithms", COSE, if (key == "ES256") "true" else null))
    }
    algorithm("ES256", -7, "Elliptic-curve signatures with SHA-256")
    algorithm("ES384", -35, "Elliptic-curve signatures with SHA-384")
    algorithm("ES512", -36, "Elliptic-curve signatures with SHA-512")
    algorithm("EdDSA", -8, "Edwards-curve digital signatures")
    algorithm("RS256", -257, "RSA PKCS#1 v1.5 signatures with SHA-256")
    algorithm("RS384", -258, "RSA PKCS#1 v1.5 signatures with SHA-384")
    algorithm("RS512", -259, "RSA PKCS#1 v1.5 signatures with SHA-512")
    algorithm("PS256", -37, "RSA-PSS signatures with SHA-256")
    algorithm("PS384", -38, "RSA-PSS signatures with SHA-384")
    algorithm("PS512", -39, "RSA-PSS signatures with SHA-512")

    add(LabField(LabGroup.PIN, "1", "PIN/UV protocol one", "First-generation protected exchange for PIN and verification authorization. This number is a protocol version, not a PIN.", preview, "CTAP 2.3 §6.5.6", CTAP))
    add(LabField(LabGroup.PIN, "2", "PIN/UV protocol two", "Second-generation exchange with separate encryption and authentication keys. This number is not a PIN.", preview, "CTAP 2.3 §6.5.7", CTAP))

    fun info(key: String, name: String, help: String, example: String? = null, toggle: Boolean = false) {
        add(LabField(LabGroup.INFO, key, name, help, if (key == "aaguid") LabStatus.BRIDGE else preview, GET_INFO, CTAP, example, toggle))
    }
    info("aaguid", "Authenticator model ID", "The authenticator attestation globally unique identifier identifies a model, not an individual user. Use a dummy label here.")
    info("maxMsgSize", "Maximum message size", "Largest CTAP message in bytes that a client should send.", "4096")
    info("maxCredentialCountInList", "Credential list limit", "Maximum number of credential IDs in one allow or exclude list.", "8")
    info("maxCredentialIdLength", "Credential ID size", "Largest accepted credential identifier in bytes.", "64")
    info("maxSerializedLargeBlobArray", "Large blob array capacity", "Maximum byte size of the stored array, including serialization overhead.")
    info("forcePINChange", "Require a PIN change", "Reports whether the authenticator requires a new PIN before a protected operation.", toggle = true)
    info("minPINLength", "Minimum PIN length", "Smallest accepted PIN length, measured in Unicode code points.")
    info("firmwareVersion", "Firmware version", "Numeric revision of the authenticator software, distinct from the CTAP protocol version.")
    info("maxCredBlobLength", "Credential blob limit", "Maximum size in bytes of the small data object bound to a credential.")
    info("maxRPIDsForSetMinPINLength", "PIN disclosure site limit", "Maximum number of relying party IDs that can be authorized to learn the PIN length policy.")
    info("preferredPlatformUvAttempts", "Preferred verification attempts", "How many built-in verification attempts a platform should allow before offering another method.")
    info("uvModality", "Verification methods", "A bitmask describing built-in verification methods, used to guide prompts.")
    info("certifications", "Certification metadata", "A list of model certifications. A value in a fixture is not certification evidence.")
    info("remainingDiscoverableCredentials", "Remaining credential slots", "Estimated count of additional discoverable credentials that can be stored.")
    info("vendorPrototypeConfigCommands", "Vendor configuration IDs", "Lists identifiers for experimental vendor configuration commands.")
    info("uvCountSinceLastPinEntry", "Verification attempt count", "Number of internal verification attempts, successful or not, since the last PIN entry.")
    info("longTouchForReset", "Long touch to reset", "Indicates that reset requires a sustained touch of at least five seconds.", toggle = true)
    info("encIdentifier", "Encrypted device identifier", "Protected device identifier used by credential management. Use a dummy label, not a real identifier.")
    info("transportsForReset", "Reset transports", "The subset of connection methods over which the authenticator allows reset.")
    info("pinComplexityPolicy", "Extra PIN policy", "Whether the authenticator enforces requirements beyond PIN length.", toggle = true)
    info("pinComplexityPolicyURL", "PIN policy documentation", "Location of additional policy information. This preview never opens custom URLs.")
    info("maxPINLength", "Maximum PIN length", "Largest accepted PIN length in Unicode code points, subject to the encoded byte limit.")
    info("encCredStoreState", "Encrypted store state", "A protected marker for detecting changes in a credential store. Use a placeholder only.")
    info("authenticatorConfigCommands", "Configuration commands", "Identifiers of supported authenticator configuration operations.")

    fun flag(key: String, name: String, help: String) {
        add(LabField(LabGroup.FLAGS, key, name, help, provider, "WebAuthn §6.1", "$WEB#sctn-authenticator-data"))
    }
    flag("UP", "User present", "The user interacted with the authenticator during this operation. This is a result, not a requested capability.")
    flag("UV", "User verified", "The credential operation included successful user verification.")
    flag("BE", "Backup eligible", "The credential is eligible for backup to another device. This does not mean it is backed up.")
    flag("BS", "Backup state", "The credential is currently backed up. This flag requires backup eligibility.")
    flag("AT", "Attested credential data", "The result includes attested credential data, normally during registration.")
    flag("ED", "Extension data", "Additional extension output is present in the authenticator data.")

    fun format(key: String, name: String, help: String, status: LabStatus = preview) {
        add(LabField(LabGroup.ATTESTATION, key, name, help, status, "WebAuthn §8", "$WEB#sctn-defined-attestation-formats"))
    }
    format("none", "No attestation", "The result contains no attestation statement identifying the authenticator.", LabStatus.PARTIAL)
    format("packed", "Packed attestation", "A compact statement carrying signed registration information. A preview is not evidence of hardware identity.", LabStatus.PARTIAL)
    format("tpm", "Trusted Platform Module", "Attestation using evidence from a trusted platform module.")
    format("android-key", "Android Key", "Attestation using Android’s key attestation certificate format.")
    format("android-safetynet", "Android SafetyNet", "Legacy Android device attestation format.")
    format("fido-u2f", "U2F attestation", "Legacy Universal Second Factor registration statement.")
    format("apple", "Apple anonymous attestation", "Attestation with a per-credential certificate on supported Apple platforms.")
    format("compound", "Compound attestation", "Combines multiple attestation statements for one registration.")
}

internal fun customLabField(key: String) = LabField(
    LabGroup.CUSTOM, key, "Custom field", "A local label and sample value for comparing test cases. Never transmitted.",
    preview, GET_INFO, CTAP, toggle = false
)


internal data class LabSection(val title: String, val fields: List<LabField>)

// Keep routine debugging at the top even as the catalog grows. Explicit IDs avoid
// elevating a rarely used feature just because it has the same implementation status.
private val sessionFieldOrder = listOf(
    "OPTIONS:rk", "OPTIONS:uv", "OPTIONS:up",
    "TRANSPORTS:hybrid", "TRANSPORTS:nfc", "VERSIONS:FIDO_2_0",
    "ALGORITHMS:ES256", "INFO:aaguid", "FLAGS:UP", "FLAGS:UV", "FLAGS:BE", "FLAGS:BS"
)
private val interopFieldOrder = listOf(
    "OPTIONS:plat", "EXTENSIONS:credProps", "EXTENSIONS:credProtect", "EXTENSIONS:prf",
    "EXTENSIONS:hmac-secret", "EXTENSIONS:largeBlob", "FLAGS:AT", "FLAGS:ED",
    "ATTESTATION:none", "ATTESTATION:packed", "INFO:maxMsgSize",
    "INFO:maxCredentialCountInList", "INFO:maxCredentialIdLength", "INFO:firmwareVersion"
)

internal fun labSections(fields: List<LabField>, selectedGroup: LabGroup? = null): List<LabSection> {
    val filtered = if (selectedGroup == null) fields else fields.filter { it.group == selectedGroup }
    val byId = filtered.associateBy { it.id }
    val common = sessionFieldOrder.mapNotNull(byId::get)
    val interop = interopFieldOrder.mapNotNull(byId::get)
    val promoted = (common + interop).mapTo(mutableSetOf()) { it.id }
    val remaining = filtered.filterNot { it.id in promoted }
    if (selectedGroup != null) {
        return listOf(LabSection(selectedGroup.title, common + interop + remaining)).filter { it.fields.isNotEmpty() }
    }

    return buildList {
        fun section(title: String, entries: List<LabField>) {
            if (entries.isNotEmpty()) add(LabSection(title, entries))
        }
        section("Common registration and sign-in", common)
        section("Compatibility and diagnostics", interop)
        section("Your custom fields", remaining.filter { it.group == LabGroup.CUSTOM })
        remaining.filterNot { it.group == LabGroup.CUSTOM }.groupBy { it.group }
            .forEach { (group, entries) -> section("More · " + group.title, entries) }
    }
}

internal data class LabFilter(
    val query: String = "",
    val group: LabGroup? = null,
    val overridesOnly: Boolean = false,
    val status: LabStatus? = null
) {
    val isActive get() = query.isNotBlank() || group != null || overridesOnly || status != null

    fun results(fields: List<LabField>, overriddenIds: Set<String>): LabFilterResults {
        // Count statuses after the other filters, so changing only the status can
        // never disagree with the count shown in the picker.
        val eligible = fields.filter {
            (group == null || it.group == group) &&
                (!overridesOnly || it.id in overriddenIds) && it.matches(query)
        }
        val shown = if (status == null) eligible else eligible.filter { it.status == status }
        return LabFilterResults(
            sections = labSections(shown, group),
            countsByStatus = eligible.groupingBy { it.status }.eachCount(),
            allStatusesCount = eligible.size
        )
    }
}

internal data class LabFilterResults(
    val sections: List<LabSection>,
    val countsByStatus: Map<LabStatus, Int>,
    val allStatusesCount: Int
) {
    val shownCount get() = sections.sumOf { it.fields.size }
}
