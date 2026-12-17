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

/**
 * A working copy. Its source is just a label; editing or restoring this object never
 * mutates a saved profile. Only [LabBook.saveDraft] can insert a copy into the book.
 */
internal data class LabDraft(val sourceName: String?, val working: LabProfile) {
    fun edit(id: String, value: String?) = copy(working = working.withValue(id, value))
    fun reset() = copy(working = working.copy(changes = emptyMap()))

    // Only the source and dummy sample values survive UI recreation. This is not a
    // persisted profile and remains absent from the profile picker until saved.
    fun entries() = listOf(sourceName.orEmpty()) + working.entries()

    companion object {
        fun restore(entries: List<String>): LabDraft? {
            val source = entries.firstOrNull() ?: return null
            return LabDraft(
                source.ifEmpty { null },
                LabProfile.restore(source.ifEmpty { "Draft" }, entries.drop(1).toSet())
            )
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

    fun startDraft(duplicate: Boolean): LabDraft? = if (profiles.size < MAX_LAB_PROFILES) {
        if (duplicate) LabDraft(active.name, active.copy())
        else LabDraft(null, LabProfile("Draft"))
    } else null

    fun suggestedName(draft: LabDraft): String {
        val root = draft.sourceName ?: "New profile"
        return (1..MAX_LAB_PROFILES + 1).firstNotNullOfOrNull { suffixNumber ->
            val suffix = when {
                draft.sourceName == null && suffixNumber == 1 -> ""
                draft.sourceName == null -> " $suffixNumber"
                suffixNumber == 1 -> " copy"
                else -> " copy $suffixNumber"
            }
            val stem = root.take(MAX_PROFILE_NAME - suffix.length)
                .let { if (it.lastOrNull()?.isHighSurrogate() == true) it.dropLast(1) else it }
            (stem.trimEnd() + suffix).takeIf(::canCreate)
        }.orEmpty()
    }

    /** Save under a unique name. No overwrite or automatic rename on collision. */
    fun saveDraft(draft: LabDraft, rawName: String): LabBook? {
        val name = rawName.trim()
        if (!canCreate(name)) return null
        return LabBook(listOf(draft.working.copy(name = name)) + profiles)
    }

    fun edit(id: String, value: String?) = LabBook(listOf(active.withValue(id, value)) + profiles.drop(1))
    fun reset() = LabBook(listOf(LabProfile(active.name)) + profiles.drop(1))
    fun delete() = if (profiles.size > 1) LabBook(profiles.drop(1)) else this
}

internal enum class LabOverrideKind(val label: String) {
    ADDED("Added"), CHANGED("Changed"), REMOVED("Removed")
}

internal data class LabOverrideDiff(val field: LabField, val current: String?, val compared: String?) {
    val kind get() = when {
        current == null -> LabOverrideKind.ADDED
        compared == null -> LabOverrideKind.REMOVED
        else -> LabOverrideKind.CHANGED
    }
}

/** Compare explicit dummy overrides from current → compared, never live/provider values. */
internal fun LabProfile.compareWith(compared: LabProfile): List<LabOverrideDiff> {
    val custom = (customKeys + compared.customKeys).distinct().sorted().map(::customLabField)
    val changed = (labCatalog + custom).filter { changes[it.id] != compared.changes[it.id] }
    return labSections(changed).flatMap { section ->
        section.fields.map { field -> LabOverrideDiff(field, changes[field.id], compared.changes[field.id]) }
    }
}

internal enum class LabPreviewSource(val label: String) {
    OVERRIDE("Profile override"), CUSTOM("Custom sample"), BASE("Unchanged catalog sample")
}

internal data class LabPreviewEntry(val field: LabField, val value: String, val source: LabPreviewSource)
internal data class LabPreviewGroup(val group: LabGroup, val entries: List<LabPreviewEntry>)

/** Read only local profile data and the static catalog. These are not effective sign-in values. */
internal fun LabProfile.previewGroups(includeBaseSamples: Boolean = false): List<LabPreviewGroup> =
    fields().mapNotNull { field ->
        val configured = changes[field.id]
        when {
            configured != null && field.group == LabGroup.CUSTOM -> LabPreviewEntry(field, configured, LabPreviewSource.CUSTOM)
            configured != null -> LabPreviewEntry(field, configured, LabPreviewSource.OVERRIDE)
            includeBaseSamples && field.example != null -> LabPreviewEntry(field, field.example, LabPreviewSource.BASE)
            else -> null
        }
    }.groupBy { it.field.group }.map { (group, entries) -> LabPreviewGroup(group, entries) }
