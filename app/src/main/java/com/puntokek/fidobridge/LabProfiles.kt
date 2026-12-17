package com.puntokek.fidobridge

// Only synthetic profile values live here. The lab has no dependency on app settings,
// Credential Manager, credential storage, the CTAP router or either transport.
internal const val MAX_LAB_PROFILES = 12
internal const val MAX_CUSTOM_FIELDS = 32
internal const val MAX_LAB_VALUE = 128
internal const val MAX_PROFILE_NAME = 40
internal val labKeyPattern = Regex("[A-Za-z0-9._-]{1,64}")

internal fun validLabText(text: String, max: Int = MAX_LAB_VALUE) =
    text.isNotBlank() && text.length <= max && text.none { it.isISOControl() }

internal data class LabProfile(
    val name: String = "Sandbox",
    val changes: Map<String, String> = emptyMap()
) {
    val customKeys: List<String>
        get() = changes.keys.filter { it.startsWith("CUSTOM:") }.map { it.substringAfter(':') }.sorted()

    fun fields(): List<LabField> = labCatalog + customKeys.map(::customLabField)

    fun withValue(id: String, value: String?): LabProfile {
        if (value == null) return copy(changes = changes - id)
        if (!validLabText(value)) return this
        if (id.startsWith("CUSTOM:")) {
            if (!labKeyPattern.matches(id.substringAfter(':'))) return this
            if (id !in changes && customKeys.size >= MAX_CUSTOM_FIELDS) return this
        } else if (labCatalog.none { it.id == id }) return this
        return copy(changes = changes + (id to value))
    }

    /** Preview warnings explain conflicting test cases without forbidding them. */
    fun warnings() = buildList {
        val enabled = { id: String -> changes[id] == "true" }
        if (enabled("FLAGS:BS") && !enabled("FLAGS:BE")) add("A backed-up credential (BS) must also be eligible for backup (BE).")
        if (enabled("OPTIONS:alwaysUv") && enabled("OPTIONS:makeCredUvNotRqd")) add("alwaysUv conflicts with makeCredUvNotRqd.")
        if (enabled("OPTIONS:largeBlobs") && enabled("EXTENSIONS:largeBlob")) add("Use either the largeBlobs command or the direct largeBlob extension.")
        if (enabled("OPTIONS:uvBioEnroll") && changes["OPTIONS:bioEnroll"] !in listOf("true", "false")) add("uvBioEnroll needs a bioEnroll capability.")
        if (enabled("OPTIONS:uvAcfg") && changes["OPTIONS:authnrCfg"] !in listOf("true", "false")) add("uvAcfg needs an authnrCfg capability.")
    }

    // SharedPreferences stores these as a string set. Keys never contain '='; values may.
    fun entries() = changes.map { (id, value) -> "$id=$value" }.toSet()

    companion object {
        fun restore(name: String, entries: Set<String>) = entries.fold(LabProfile(name)) { profile, entry ->
            profile.withValue(entry.substringBefore('='), entry.substringAfter('=', ""))
        }
    }
}

internal data class LabBook(val profiles: List<LabProfile> = listOf(LabProfile())) {
    // The active profile comes first. Inactive profiles are immutable snapshots.
    val active get() = profiles.first()

    fun select(name: String): LabBook {
        val selected = profiles.firstOrNull { it.name == name } ?: return this
        return LabBook(listOf(selected) + profiles.filterNot { it.name == name })
    }

    fun canCreate(name: String) = validLabText(name, MAX_PROFILE_NAME) &&
        profiles.size < MAX_LAB_PROFILES && profiles.none { it.name.equals(name, ignoreCase = true) }

    fun create(name: String, duplicate: Boolean) = if (canCreate(name)) {
        LabBook(listOf(if (duplicate) active.copy(name = name) else LabProfile(name)) + profiles)
    } else this

    fun edit(id: String, value: String?) = LabBook(listOf(active.withValue(id, value)) + profiles.drop(1))
    fun reset() = LabBook(listOf(LabProfile(active.name)) + profiles.drop(1))
    fun delete() = if (profiles.size > 1) LabBook(profiles.drop(1)) else this
}
