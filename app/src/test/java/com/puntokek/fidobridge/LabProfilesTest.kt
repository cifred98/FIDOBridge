package com.puntokek.fidobridge

import java.net.URI
import org.junit.Assert.*
import org.junit.Test

class LabProfilesTest {
    @Test
    fun fullCatalogStartsWithEverydayCapabilitiesAndPreservesRareFields() {
        val fields = LabProfile().withValue("CUSTOM:example", "sample").fields()
        val sections = labSections(fields)
        assertEquals("Common registration and sign-in", sections.first().title)
        assertEquals(listOf("OPTIONS:rk", "OPTIONS:uv", "OPTIONS:up"), sections.first().fields.take(3).map { it.id })
        assertTrue(sections.first().fields.any { it.id == "TRANSPORTS:hybrid" })
        assertEquals("Your custom fields", sections[2].title)
        val ordered = sections.flatMap { it.fields }
        assertEquals(fields.size, ordered.size)
        assertEquals(fields.toSet(), ordered.toSet())
        assertTrue(ordered.indexOfFirst { it.id == "EXTENSIONS:prf" } < ordered.indexOfFirst { it.id == "OPTIONS:ep" })
    }

    @Test
    fun categoryRetainsPriorityAndSearchCanFindRareFields() {
        val enhanced = labSections(labCatalog, LabGroup.EXTENSIONS).single()
        assertEquals("Extensions", enhanced.title)
        assertEquals("credProps", enhanced.fields.first().key)
        assertEquals(labCatalog.filter { it.group == LabGroup.EXTENSIONS }.toSet(), enhanced.fields.toSet())
        val search = labCatalog.filter { it.matches("thirdPartyPayment") }
        val found = labSections(search).single().fields.single()
        assertEquals("EXTENSIONS:thirdPartyPayment", found.id)
    }

    @Test
    fun statusStartsAtAllAndPreservesTheFullPriorityOrderedCatalog() {
        val filter = LabFilter()
        val results = filter.results(labCatalog, emptySet())
        assertFalse(filter.isActive)
        assertEquals(labCatalog.size, results.allStatusesCount)
        assertEquals(labCatalog.size, results.shownCount)
        assertEquals(labCatalog.size, results.countsByStatus.values.sum())
        assertEquals("OPTIONS:rk", results.sections.first().fields.first().id)
    }

    @Test
    fun statusIntersectsWithSearchCategoryAndOverridesAndReportsAccurateCounts() {
        val overrides = setOf("OPTIONS:rk", "OPTIONS:credMgmt", "EXTENSIONS:credProps")
        val filter = LabFilter(query = "cred", group = LabGroup.OPTIONS, overridesOnly = true, status = LabStatus.PROVIDER)
        val results = filter.results(labCatalog, overrides)

        assertTrue(filter.isActive)
        assertEquals(2, results.allStatusesCount)
        assertEquals(1, results.shownCount)
        assertEquals(1, results.countsByStatus[LabStatus.PROVIDER])
        assertEquals(1, results.countsByStatus[LabStatus.PREVIEW])
        assertEquals("OPTIONS:rk", results.sections.single().fields.single().id)

        val preview = filter.copy(status = LabStatus.PREVIEW).results(labCatalog, overrides)
        assertEquals(results.countsByStatus, preview.countsByStatus)
        assertEquals("OPTIONS:credMgmt", preview.sections.single().fields.single().id)

        val noMatches = filter.copy(status = LabStatus.CLIENT).results(labCatalog, overrides)
        assertTrue(noMatches.sections.isEmpty())
        assertEquals(0, noMatches.shownCount)
        assertEquals(2, noMatches.allStatusesCount)

        val clearingStatus = filter.copy(status = null).results(labCatalog, overrides)
        assertEquals(listOf("OPTIONS:rk", "OPTIONS:credMgmt"), clearingStatus.sections.single().fields.map { it.id })
    }

    @Test
    fun catalogUsesUniqueNamespacedKeysAndTrustedReferences() {
        assertEquals(labCatalog.size, labCatalog.map { it.id }.distinct().size)
        assertTrue(labCatalog.all { field ->
            val uri = URI(field.url)
            uri.scheme == "https" && uri.host in setOf("www.w3.org", "fidoalliance.org", "www.iana.org") &&
                field.description.isNotBlank() && field.reference.isNotBlank() && field.name.isNotBlank()
        })
        assertTrue(labCatalog.any { it.key == "rk" && it.matches("Username-Free") })
        assertTrue(labCatalog.any { it.id == "TRANSPORTS:hybrid" && it.matches("qr") })
        assertFalse(labCatalog.any { it.key == "FIDO_2_2" }) // No such GetInfo version string.
    }

    @Test
    fun catalogIncludesCtap23OptionAndExtensionIdentifiers() {
        fun keys(group: LabGroup) = labCatalog.filter { it.group == group }.map { it.key }.toSet()
        assertTrue(keys(LabGroup.OPTIONS).containsAll(setOf(
            "plat", "rk", "clientPin", "up", "uv", "pinUvAuthToken", "noMcGaPermissionsWithClientPin",
            "largeBlobs", "ep", "bioEnroll", "userVerificationMgmtPreview", "uvBioEnroll", "authnrCfg",
            "uvAcfg", "credMgmt", "perCredMgmtRO", "credentialMgmtPreview", "setMinPINLength",
            "makeCredUvNotRqd", "alwaysUv"
        )))
        assertTrue(keys(LabGroup.EXTENSIONS).containsAll(setOf(
            "credProtect", "credBlob", "largeBlobKey", "largeBlob", "minPinLength", "pinComplexityPolicy",
            "hmac-secret", "hmac-secret-mc", "thirdPartyPayment", "prf", "credProps", "appid", "appidExclude"
        )))
    }

    @Test
    fun duplicateEditsStayInDraftUntilSavedUnderANewName() {
        val base = LabBook().edit("OPTIONS:rk", "false")
        val starting = requireNotNull(base.startDraft(duplicate = true))
        assertEquals("false", starting.working.changes["OPTIONS:rk"])
        val draft = starting.edit("OPTIONS:rk", "true")
        assertEquals("false", base.active.changes["OPTIONS:rk"])
        assertEquals(1, base.profiles.size)
        assertNull(base.saveDraft(draft, "sandbox"))
        assertNull(base.saveDraft(draft, "   "))
        val copy = requireNotNull(base.saveDraft(draft, "  Comparison  "))
        assertEquals("Comparison", copy.active.name)
        assertEquals("true", copy.active.changes["OPTIONS:rk"])
        assertEquals(base.active, copy.select("Sandbox").active)
        assertTrue(copy.reset().active.changes.isEmpty())
        assertEquals(base.active, copy.reset().delete().active)
        assertEquals(base, base.delete())
    }

    @Test
    fun restoredDraftKeepsEditsWithoutChangingSavedProfiles() {
        val base = LabBook().edit("OPTIONS:rk", "false")
        val draft = requireNotNull(base.startDraft(duplicate = true))
            .edit("CUSTOM:note", "x=a=b")
        val restored = LabDraft.restore(draft.entries())
        assertEquals(draft, restored)
        assertEquals(setOf("OPTIONS:rk"), base.active.changes.keys)
        assertTrue(draft.reset().working.changes.isEmpty())
        assertEquals("false", base.active.changes["OPTIONS:rk"])
        assertNull(LabDraft.restore(emptyList()))
        val empty = requireNotNull(base.startDraft(duplicate = false))
        assertEquals(empty, LabDraft.restore(empty.entries()))
    }

    @Test
    fun suggestionsAvoidCollisionsAndTheSaveGuardRejectsAFullBook() {
        val base = LabBook().edit("OPTIONS:rk", "false")
        val draft = requireNotNull(base.startDraft(duplicate = true))
        assertEquals("Sandbox copy", base.suggestedName(draft))
        val next = requireNotNull(base.saveDraft(draft, "sAndbox copy"))
        assertEquals("Sandbox copy 2", next.suggestedName(draft))
        assertNull(next.saveDraft(draft, "Sandbox copy"))
        val full = LabBook(List(MAX_LAB_PROFILES) { LabProfile("Profile $it") })
        assertNull(full.startDraft(duplicate = true))
        assertNull(full.saveDraft(draft, "Unique"))

        val longBook = LabBook(listOf(LabProfile("abc".repeat(12) + "\ud83d\ude0a".repeat(2))))
        val suggestion = longBook.suggestedName(requireNotNull(longBook.startDraft(duplicate = true)))
        assertTrue(longBook.canCreate(suggestion))
        assertTrue(suggestion.endsWith(" copy"))
        assertFalse(suggestion.substringBefore(" copy").last().isHighSurrogate())
    }

    @Test
    fun roundTripRetainsCustomTextAndOverlappingNamespaces() {
        val values = LabBook().edit("EXTENSIONS:pinComplexityPolicy", "true")
            .edit("INFO:pinComplexityPolicy", "false")
            .edit("CUSTOM:pinComplexityPolicy", "x=a=b")
        val stored = LabProfile.restore("Sandbox", values.active.entries())
        assertEquals(values.active, stored)
        assertEquals(3, stored.fields().count { it.key == "pinComplexityPolicy" })
        assertTrue(values.edit("CUSTOM:pinComplexityPolicy", null).active.customKeys.isEmpty())
    }

    @Test
    fun invalidOrOversizedChangesAreIgnored() {
        val profile = LabBook()
        assertEquals(profile, profile.edit("CUSTOM:x=v", "false"))
        assertEquals(profile, profile.edit("OPTIONS:invented", "false"))
        assertEquals(profile, profile.edit("CUSTOM:demo", "x".repeat(MAX_LAB_VALUE + 1)))
        assertEquals(profile, profile.edit("CUSTOM:demo", "x\ny"))
        val full = (1..MAX_CUSTOM_FIELDS).fold(profile) { book, n -> book.edit("CUSTOM:item$n", "ok") }
        assertEquals(full, full.edit("CUSTOM:extra", "too many"))
        assertEquals("changed", full.edit("CUSTOM:item1", "changed").active.changes["CUSTOM:item1"])
        assertEquals(profile.active, LabProfile.restore("Sandbox", setOf("CUSTOM:empty", "obsolete=true", "CUSTOM:=")))
    }

    @Test
    fun conflictingSamplesShowActionableWarningsInsteadOfChangingOtherValues() {
        val book = LabBook().edit("FLAGS:BS", "true")
            .edit("OPTIONS:alwaysUv", "true").edit("OPTIONS:makeCredUvNotRqd", "true")
        assertEquals(2, book.active.warnings().size)
        assertEquals("true", book.active.changes["FLAGS:BS"])
        assertTrue(book.edit("FLAGS:BE", "true").edit("OPTIONS:makeCredUvNotRqd", "false").active.warnings().isEmpty())
    }
}
