package com.puntokek.fidobridge

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp

private const val LAB_PREFS = "fidobridge_offline_lab_v1"
private val LabDraftSaver = listSaver<LabDraft?, String>(
    save = { it?.entries().orEmpty() }, restore = { LabDraft.restore(it) }
)

private fun SharedPreferences.readLabBook(): LabBook {
    val profiles = (0 until getInt("count", 0).coerceIn(0, MAX_LAB_PROFILES)).mapNotNull { i ->
        val name = getString("name:$i", null) ?: return@mapNotNull null
        if (!validLabText(name, MAX_PROFILE_NAME)) return@mapNotNull null
        LabProfile.restore(name, getStringSet("values:$i", null).orEmpty())
    }.distinctBy { it.name.lowercase() }
    return if (profiles.isEmpty()) LabBook() else LabBook(profiles)
}

private fun SharedPreferences.writeLabBook(book: LabBook) {
    // All keys belong exclusively to this preview store. Remove stale profile slots.
    val edit = edit().clear().putInt("count", book.profiles.size)
    book.profiles.forEachIndexed { index, profile ->
        edit.putString("name:$index", profile.name)
        edit.putStringSet("values:$index", profile.entries())
    }
    edit.apply()
}

@Composable
fun LabScreen() {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences(LAB_PREFS, Context.MODE_PRIVATE) }
    var book by remember(prefs) { mutableStateOf(prefs.readLabBook()) }
    var query by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf("") }
    var changesOnly by rememberSaveable { mutableStateOf(false) }
    var statusKey by rememberSaveable { mutableStateOf("") }
    var legendExpanded by rememberSaveable { mutableStateOf(false) }
    var panel by rememberSaveable { mutableStateOf("") }
    var draft by rememberSaveable(stateSaver = LabDraftSaver) { mutableStateOf<LabDraft?>(null) }
    val working = draft
    val profile = working?.working ?: book.active
    val fields = remember(profile) { profile.fields() }
    val filter = LabFilter(
        query = query,
        group = LabGroup.entries.firstOrNull { it.name == category },
        overridesOnly = changesOnly,
        status = LabStatus.entries.firstOrNull { it.name == statusKey }
    )
    val results = remember(fields, filter, profile.changes) { filter.results(fields, profile.changes.keys) }
    val list = rememberLazyListState()
    fun save(next: LabBook) {
        prefs.writeLabBook(next)
        book = next
        panel = ""
    }
    fun clearFilters() {
        changesOnly = false
        category = ""
        query = ""
        statusKey = ""
    }

    LabLayout(working, save = { panel = "save-draft" }, discard = { panel = "discard-draft" }) {
        LazyColumn(
            state = list,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxSize().imePadding()
        ) {
            item(key = "overview") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Developer Lab", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        "Preview capabilities offline. Profiles never change Connect, your password manager or a live sign-in.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    if (working == null) {
                        FilledTonalButton(onClick = { panel = "profiles" }, modifier = Modifier.fillMaxWidth()) {
                            Text("Profile: ${profile.name}  ·  Switch or create")
                        }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { panel = "profile-preview" }) { Text("Preview profile") }
                        TextButton(onClick = { panel = "custom" }, enabled = profile.customKeys.size < MAX_CUSTOM_FIELDS) {
                            Text("Add custom field")
                        }
                        TextButton(onClick = { panel = "reset" }, enabled = profile.changes.isNotEmpty()) {
                            Text(if (working == null) "Reset profile" else "Reset draft")
                        }
                    }
                    if (changesOnly) {
                        profile.warnings().forEach {
                            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it.take(100) },
                        label = { Text("Find by name, code or meaning") },
                        singleLine = true,
                        trailingIcon = if (query.isNotEmpty()) {
                            { TextButton(onClick = { query = "" }) { Text("Clear") } }
                        } else null,
                        modifier = Modifier.fillMaxWidth()
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = filter.group != null,
                            onClick = { panel = "category" },
                            label = { Text("Category: ${filter.group?.title ?: "All"}") }
                        )
                        FilterChip(
                            selected = filter.status != null,
                            onClick = { panel = "status" },
                            label = { Text("Status: ${filter.status?.label ?: "All"}") }
                        )
                        FilterChip(
                            selected = changesOnly,
                            onClick = { changesOnly = !changesOnly },
                            label = { Text("Overrides only") }
                        )
                        if (filter.isActive) {
                            TextButton(onClick = { clearFilters() }) { Text("Clear all filters") }
                        }
                    }
                    TextButton(
                        onClick = { legendExpanded = !legendExpanded },
                        modifier = Modifier.semantics {
                            stateDescription = if (legendExpanded) "Expanded" else "Collapsed"
                        }
                    ) {
                        Text(if (legendExpanded) "Hide catalog legend" else "Show catalog legend")
                    }
                    val resultCount = if (filter.isActive) "${results.shownCount} of ${fields.size}" else "${fields.size}"
                    Text(
                        "$resultCount fields · Common use cases first. Tap a row for details.",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (legendExpanded) item(key = "catalog-legend") { LabCatalogLegend() }
            if (results.sections.isEmpty()) {
                item(key = "empty") {
                    Text(if (changesOnly && profile.changes.isEmpty()) "No sample overrides." else "No matching fields.")
                    TextButton(onClick = { clearFilters() }) { Text("Show full catalog") }
                }
            }
            results.sections.forEach { section ->
                item(key = "section:${section.title}") {
                    Text(section.title, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleMedium)
                }
                items(section.fields, key = { it.id }) { field ->
                    val override = profile.changes[field.id]
                    OutlinedCard(Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.fillMaxWidth()
                                .clickable(onClickLabel = "Open details and edit offline sample", role = Role.Button) { panel = field.id }
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(field.key, Modifier.weight(1f), fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.titleSmall)
                                Text("Info", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
                            }
                            Text(field.name, style = MaterialTheme.typography.bodyMedium)
                            Text(
                                "Support status: ${field.status.label}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                if (field.group == LabGroup.CUSTOM) "Source: Custom offline field" else "Definition: ${field.reference}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (override != null) {
                                Text("Offline override: ${field.example ?: "omitted"} → $override", color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(48.dp)) }
        }

        val showTop by remember { derivedStateOf { list.firstVisibleItemIndex > 0 } }
        if (showTop) {
            FilledTonalButton(
                onClick = { list.requestScrollToItem(0) },
                modifier = Modifier.align(Alignment.BottomEnd).padding(10.dp)
            ) { Text("Back to filters") }
        }
    }

    when (panel) {
        "" -> Unit
        "category" -> LabCategoryPicker(
            group = filter.group,
            includeCustom = profile.customKeys.isNotEmpty(),
            choose = {
                category = it?.name.orEmpty()
                panel = ""
            },
            close = { panel = "" }
        )
        "status" -> LabStatusPicker(filter.status, results, choose = {
            statusKey = it?.name.orEmpty()
            panel = ""
        }, close = { panel = "" })
        "profiles" -> ProfilePicker(
            book, onSelect = { clearFilters(); save(it) },
            onDraft = { duplicate ->
                book.startDraft(duplicate)?.let {
                    draft = it
                    clearFilters()
                    list.requestScrollToItem(0)
                    panel = ""
                }
            },
            onCompare = { panel = "compare" }, onDelete = { panel = "delete" }, close = { panel = "" }
        )
        "compare" -> ProfileComparison(book, close = { panel = "profiles" })
        "profile-preview" -> ProfilePreview(profile, unsaved = working != null, close = { panel = "" })
        "save-draft" -> if (working != null) {
            SaveDraftDialog(book, working, onSave = { next ->
                draft = null
                save(next)
            }, close = { panel = "" })
        }
        "discard-draft" -> if (working != null) {
            AlertDialog(
                onDismissRequest = { panel = "" },
                title = { Text("Discard unsaved draft?") },
                text = { Text("The draft will be removed. Saved profiles will not change.") },
                confirmButton = {
                    TextButton(onClick = {
                        draft = null
                        clearFilters()
                        list.requestScrollToItem(0)
                        panel = ""
                    }) { Text("Discard draft") }
                },
                dismissButton = { TextButton(onClick = { panel = "" }) { Text("Keep editing") } }
            )
        }
        "delete", "reset" -> {
            val deleting = panel == "delete"
            AlertDialog(
                onDismissRequest = { panel = "" },
                title = { Text(if (deleting) "Delete profile?" else "Reset sample values?") },
                text = {
                    Text(
                        if (working != null) "Clear sample overrides in this draft only. Saved profiles will not change."
                        else "All changes in “${profile.name}” will be lost. Other profiles are unaffected."
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        clearFilters()
                        if (working != null) {
                            draft = working.reset()
                            panel = ""
                        } else {
                            save(if (deleting) book.delete() else book.reset())
                        }
                    }) { Text(if (deleting) "Delete" else "Reset") }
                },
                dismissButton = { TextButton(onClick = { panel = "" }) { Text("Cancel") } }
            )
        }
        else -> {
            val field = fields.firstOrNull { it.id == panel }
            if (panel == "custom" || field != null) {
                LabFieldDialog(field, profile, inDraft = working != null, onChange = { id, value ->
                    if (panel == "custom") {
                        clearFilters()
                        category = LabGroup.CUSTOM.name
                    } else if (field?.group == LabGroup.CUSTOM && value == null && profile.customKeys.size == 1) {
                        category = ""
                    }
                    if (working != null) {
                        draft = working.edit(id, value)
                        panel = ""
                    } else {
                        save(book.edit(id, value))
                    }
                }, close = { panel = "" })
            }
        }
    }
}

@Composable
private fun LabCatalogLegend() {
    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Catalog legend", Modifier.semantics { heading() }, style = MaterialTheme.typography.titleSmall)
            Text("Spec reference: The standard defines the field, not whether it works in a specific setup.")
            Text("Support status: Describes the bridge’s implementation or who handles the field. Android or the selected password manager can make the final decision.")
            Text("Offline sample: Base values, overrides and custom fields are examples. They never affect a sign-in.")
        }
    }
}

@Composable
private fun LabCategoryPicker(group: LabGroup?, includeCustom: Boolean, choose: (LabGroup?) -> Unit, close: () -> Unit) {
    val groups = LabGroup.entries.filter { it != LabGroup.CUSTOM || includeCustom }
    AlertDialog(
        onDismissRequest = close,
        title = { Text("Catalog category") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()).selectableGroup()) {
                (listOf(null) + groups).forEach { candidate ->
                    LabChoiceRow(candidate?.title ?: "All categories", selected = candidate == group) { choose(candidate) }
                }
            }
        },
        confirmButton = { TextButton(onClick = close) { Text("Close") } }
    )
}

@Composable
private fun LabChoiceRow(label: String, detail: String? = null, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .selectable(selected = selected, onClick = onClick, role = Role.RadioButton)
            .heightIn(min = 48.dp)
            .padding(vertical = 8.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        RadioButton(selected = selected, onClick = null)
        Column(Modifier.weight(1f)) {
            Text(label)
            if (detail != null) Text(detail, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun LabStatusPicker(
    status: LabStatus?,
    results: LabFilterResults,
    choose: (LabStatus?) -> Unit,
    close: () -> Unit
) {
    AlertDialog(
        onDismissRequest = close,
        title = { Text("Capability status") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()).selectableGroup()) {
                Text("Counts include your current search, category and overrides filter.")
                (listOf(null) + LabStatus.entries).forEach { candidate ->
                    val count = if (candidate == null) results.allStatusesCount else results.countsByStatus[candidate] ?: 0
                    LabChoiceRow(
                        label = "${candidate?.label ?: "All statuses"} ($count)",
                        detail = candidate?.detail,
                        selected = candidate == status,
                        onClick = { choose(candidate) }
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = close) { Text("Close") } }
    )
}

@Composable
private fun ProfilePicker(
    book: LabBook,
    onSelect: (LabBook) -> Unit,
    onDraft: (duplicate: Boolean) -> Unit,
    onCompare: () -> Unit,
    onDelete: () -> Unit,
    close: () -> Unit
) {
    AlertDialog(
        onDismissRequest = close,
        title = { Text("Offline profiles") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Select a saved profile or edit an unsaved draft.")
                if (book.profiles.size < MAX_LAB_PROFILES) {
                    FilledTonalButton(modifier = Modifier.fillMaxWidth(), onClick = { onDraft(true) }) {
                        Text("Duplicate current as draft")
                    }
                    OutlinedButton(modifier = Modifier.fillMaxWidth(), onClick = { onDraft(false) }) {
                        Text("Start an empty draft")
                    }
                } else {
                    Text("Delete a profile before creating another.")
                }
                if (book.profiles.size > 1) {
                    OutlinedButton(modifier = Modifier.fillMaxWidth(), onClick = onCompare) {
                        Text("Compare saved profiles")
                    }
                }
                HorizontalDivider()
                book.profiles.forEach { item ->
                    TextButton(modifier = Modifier.fillMaxWidth(), onClick = { onSelect(book.select(item.name)) }) {
                        Text((if (book.active == item) "Current: " else "") + "${item.name} · ${item.changes.size} changes")
                    }
                }
                if (book.profiles.size > 1) {
                    TextButton(onClick = onDelete) { Text("Delete ${book.active.name}", color = MaterialTheme.colorScheme.error) }
                }
            }
        },
        confirmButton = { TextButton(onClick = close) { Text("Close") } }
    )
}

@Composable
private fun ProfilePreview(profile: LabProfile, unsaved: Boolean, close: () -> Unit) {
    var showBaseSamples by rememberSaveable { mutableStateOf(false) }
    val groups = remember(profile, showBaseSamples) { profile.previewGroups(showBaseSamples) }
    val warnings = remember(profile) { profile.warnings() }
    val scroll = rememberLazyListState()
    AlertDialog(
        onDismissRequest = close,
        title = { Text("Offline profile preview") },
        text = {
            LazyColumn(
                state = scroll,
                modifier = Modifier.fillMaxWidth().heightIn(max = 440.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item(key = "overview") {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(if (unsaved) "Unsaved draft" else "Profile: ${profile.name}", style = MaterialTheme.typography.titleSmall)
                        Text("Read-only samples from this profile. These are not live connection or password manager settings.")
                        if (profile.changes.isEmpty()) Text("No overrides or custom fields have been configured.")
                        FilterChip(
                            selected = showBaseSamples,
                            onClick = {
                                showBaseSamples = !showBaseSamples
                                scroll.requestScrollToItem(0)
                            },
                            label = { Text("Show unchanged catalog samples") }
                        )
                    }
                }
                if (warnings.isNotEmpty()) item(key = "sample-notes") {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Sample consistency notes", Modifier.semantics { heading() }, style = MaterialTheme.typography.titleSmall)
                        warnings.forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
                    }
                }
                groups.forEach { group ->
                    item(key = "group:${group.group.name}") {
                        Text(group.group.title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleSmall)
                    }
                    items(group.entries, key = { it.field.id }) { row ->
                        OutlinedCard(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("${row.field.name} (${row.field.key})", style = MaterialTheme.typography.titleSmall)
                                Text("${row.source.label}: ${row.value}", style = MaterialTheme.typography.bodyMedium)
                                if (row.source == LabPreviewSource.OVERRIDE) {
                                    Text(
                                        "Catalog sample: ${row.field.example ?: "Not preset"}",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = close) { Text("Close") } }
    )
}

@Composable
private fun ProfileComparison(book: LabBook, close: () -> Unit) {
    val current = book.active
    val choices = book.profiles.filterNot { it.name == current.name }
    var selected by rememberSaveable { mutableStateOf(choices.singleOrNull()?.name.orEmpty()) }
    val compared = choices.firstOrNull { it.name == selected }
    val differences = remember(current, compared) { compared?.let(current::compareWith).orEmpty() }
    val counts = remember(differences) { differences.groupingBy { it.kind }.eachCount() }
    val scroll = rememberLazyListState()
    fun select(name: String) {
        selected = name
        scroll.requestScrollToItem(0)
    }

    AlertDialog(
        onDismissRequest = close,
        title = { Text("Compare saved profiles") },
        text = {
            LazyColumn(
                state = scroll,
                modifier = Modifier.fillMaxWidth().heightIn(max = 440.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item(key = "overview") {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Current: ${current.name}")
                        if (compared == null) {
                            Text(if (choices.isEmpty()) "Save a second profile to compare." else "Choose another saved profile.")
                        } else {
                            Text("Compared: ${compared.name}")
                            Text(
                                "Added ${counts[LabOverrideKind.ADDED] ?: 0} · " +
                                    "Changed ${counts[LabOverrideKind.CHANGED] ?: 0} · " +
                                    "Removed ${counts[LabOverrideKind.REMOVED] ?: 0}",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text("Differences show current → compared. This view does not change either profile.")
                        }
                    }
                }
                if (compared == null) {
                    items(choices, key = { "profile:" + it.name }) { choice ->
                        OutlinedButton(onClick = { select(choice.name) }, modifier = Modifier.fillMaxWidth()) {
                            Text(choice.name)
                        }
                    }
                } else if (differences.isEmpty()) {
                    item(key = "empty") {
                        Text("These profiles have the same sample overrides.")
                    }
                } else {
                    items(differences, key = { it.field.id }) { row ->
                        OutlinedCard(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("${row.kind.label} · ${row.field.key}", style = MaterialTheme.typography.titleSmall)
                                Text(row.field.group.title + " / " + row.field.name, style = MaterialTheme.typography.bodySmall)
                                Text("Current: ${row.current ?: "No override"}", style = MaterialTheme.typography.bodyMedium)
                                Text("Compared: ${row.compared ?: "No override"}", style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = close) { Text("Done") } },
        dismissButton = if (compared != null && choices.size > 1) {
            { TextButton(onClick = { select("") }) { Text("Change profile") } }
        } else null
    )
}

@Composable
private fun LabLayout(
    draft: LabDraft?,
    save: () -> Unit,
    discard: () -> Unit,
    content: @Composable BoxScope.() -> Unit
) {
    Column(Modifier.fillMaxSize()) {
        if (draft != null) DraftBar(draft, save, discard)
        Box(Modifier.weight(1f).fillMaxWidth(), content = content)
    }
}

@Composable
private fun DraftBar(draft: LabDraft, save: () -> Unit, discard: () -> Unit) {
    Surface(Modifier.fillMaxWidth(), tonalElevation = 4.dp) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
            Text("Unsaved draft", style = MaterialTheme.typography.titleSmall)
            val source = draft.sourceName
            Text(
                if (source == null) "New profile · ${draft.working.changes.size} overrides"
                else "Copy of “$source” · ${draft.working.changes.size} overrides",
                style = MaterialTheme.typography.bodyMedium
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = save) { Text("Save as new profile") }
                TextButton(onClick = discard) { Text("Discard") }
            }
        }
    }
}

@Composable
private fun SaveDraftDialog(book: LabBook, draft: LabDraft, onSave: (LabBook) -> Unit, close: () -> Unit) {
    var name by rememberSaveable { mutableStateOf(book.suggestedName(draft)) }
    val canSave = book.canCreate(name.trim())
    val full = book.profiles.size >= MAX_LAB_PROFILES
    AlertDialog(
        onDismissRequest = close,
        title = { Text("Name this new profile") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("This creates a separate profile on this device. Existing profiles are not replaced.")
                OutlinedTextField(
                    value = name, onValueChange = { name = it.take(MAX_PROFILE_NAME) },
                    label = { Text("Profile name") }, singleLine = true, isError = !canSave,
                    supportingText = {
                        if (full) Text("The saved profile limit has been reached.")
                        else if (!canSave) Text("Enter a new, non-empty name.")
                    }
                )
            }
        },
        confirmButton = {
            TextButton(enabled = canSave, onClick = { book.saveDraft(draft, name)?.let(onSave) }) {
                Text("Save profile")
            }
        },
        dismissButton = { TextButton(onClick = close) { Text("Keep editing") } }
    )
}

@Composable
private fun LabFieldDialog(
    field: LabField?,
    profile: LabProfile,
    inDraft: Boolean,
    onChange: (String, String?) -> Unit,
    close: () -> Unit
) {
    val uriHandler = LocalUriHandler.current
    var linkFailed by remember { mutableStateOf(false) }
    var key by rememberSaveable { mutableStateOf("") }
    val current = field?.let { profile.changes[it.id] }
    var value by rememberSaveable { mutableStateOf(current ?: "") }
    val validKey = field != null || (labKeyPattern.matches(key) && key !in profile.customKeys)
    val canSave = validKey && validLabText(value.trim()) && current != value.trim()
    AlertDialog(
        onDismissRequest = close,
        title = { Text(field?.name ?: "New custom field") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (field == null) {
                    OutlinedTextField(
                        value = key, onValueChange = { key = it.take(64) }, singleLine = true,
                        isError = key.isNotEmpty() && !validKey, label = { Text("Custom field name") }
                    )
                    Text("Use a unique name: letters, digits, dot, dash or underscore. Custom entries have their own namespace.")
                } else {
                    Text("${field.group.title} / ${field.key}", fontFamily = FontFamily.Monospace)
                    Text(field.description)
                    Text("Support status: ${field.status.label}. ${field.status.detail}", style = MaterialTheme.typography.bodySmall)
                    if (field.group == LabGroup.CUSTOM) {
                        Text("Source: Custom offline field", style = MaterialTheme.typography.bodySmall)
                    } else {
                        TextButton(onClick = {
                            linkFailed = runCatching { uriHandler.openUri(field.url) }.isFailure
                        }) { Text("Open ${field.reference} ↗") }
                        if (linkFailed) Text("No browser available.", color = MaterialTheme.colorScheme.error)
                    }
                    Text("Offline base sample: ${field.example ?: "omitted"}")
                    if (field.toggle) {
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("true", "false", "omitted").forEach { choice ->
                                FilterChip(value == choice, onClick = { value = choice }, label = { Text(choice) })
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = value, onValueChange = { value = it.take(MAX_LAB_VALUE) },
                    label = { Text("Offline sample value") }, singleLine = true,
                    isError = value.isNotEmpty() && !validLabText(value.trim())
                )
                Text("Local preview only. Use dummy data, never PINs, keys or account details.", style = MaterialTheme.typography.bodySmall)
                if (field != null && current != null) {
                    TextButton(onClick = { onChange(field.id, null) }) {
                        Text(if (field.group == LabGroup.CUSTOM) "Remove custom field" else "Restore base sample")
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = canSave, onClick = { onChange(field?.id ?: customLabField(key).id, value.trim()) }) {
                Text(if (inDraft) "Apply to draft" else "Save sample")
            }
        },
        dismissButton = { TextButton(onClick = close) { Text("Cancel") } }
    )
}
