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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp

private const val LAB_PREFS = "fidobridge_offline_lab_v1"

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
    var panel by rememberSaveable { mutableStateOf("") }
    val profile = book.active
    val fields = remember(profile) { profile.fields() }
    val sections = remember(fields, query, category, changesOnly, profile) {
        val group = LabGroup.entries.firstOrNull { it.name == category }
        labSections(fields.filter { (!changesOnly || it.id in profile.changes) && it.matches(query) }, group)
    }
    val visibleCount = sections.sumOf { it.fields.size }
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
    }

    Box(Modifier.fillMaxSize()) {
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
                    FilledTonalButton(onClick = { panel = "profiles" }, modifier = Modifier.fillMaxWidth()) {
                        Text("Profile: ${profile.name}  ·  Switch or create")
                    }
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = changesOnly,
                            onClick = {
                                changesOnly = !changesOnly
                                category = ""
                                query = ""
                            },
                            label = { Text("Changes (${profile.changes.size})") }
                        )
                        TextButton(onClick = { panel = "custom" }, enabled = profile.customKeys.size < MAX_CUSTOM_FIELDS) {
                            Text("Add custom field")
                        }
                        TextButton(onClick = { panel = "reset" }, enabled = profile.changes.isNotEmpty()) { Text("Reset profile") }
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
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(category.isEmpty() && !changesOnly, onClick = { clearFilters() }, label = { Text("All") })
                        LabGroup.entries.forEach { group ->
                            if (group != LabGroup.CUSTOM || profile.customKeys.isNotEmpty()) {
                                FilterChip(category == group.name, onClick = {
                                    category = if (category == group.name) "" else group.name
                                }, label = { Text(group.title) })
                            }
                        }
                    }
                    Text(
                        "$visibleCount fields · Common use cases first. Tap a row for details.",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (sections.isEmpty()) {
                item(key = "empty") {
                    Text(if (changesOnly && profile.changes.isEmpty()) "This profile has no changes." else "No matching fields.")
                    TextButton(onClick = { clearFilters() }) { Text("Show full catalog") }
                }
            }
            sections.forEach { section ->
                item(key = "section:${section.title}") {
                    Text(section.title, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleMedium)
                }
                items(section.fields, key = { it.id }) { field ->
                    val override = profile.changes[field.id]
                    OutlinedCard(Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.fillMaxWidth()
                                .clickable(onClickLabel = "Explain and edit ${field.key}", role = Role.Button) { panel = field.id }
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(field.key, Modifier.weight(1f), fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.titleSmall)
                                Text("Info", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
                            }
                            Text(field.name, style = MaterialTheme.typography.bodyMedium)
                            Text(field.status.label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (override != null) {
                                Text("Sample: ${field.example ?: "omitted"} → $override", color = MaterialTheme.colorScheme.primary)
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
        "profiles" -> ProfilePicker(book, onSelect = { clearFilters(); save(it) },
            onDelete = { panel = "delete" }, close = { panel = "" })
        "delete", "reset" -> {
            val deleting = panel == "delete"
            AlertDialog(
                onDismissRequest = { panel = "" },
                title = { Text(if (deleting) "Delete profile?" else "Reset sample values?") },
                text = { Text("All changes in “${profile.name}” will be lost. Other profiles are unaffected.") },
                confirmButton = {
                    TextButton(onClick = {
                        clearFilters()
                        save(if (deleting) book.delete() else book.reset())
                    }) { Text(if (deleting) "Delete" else "Reset") }
                },
                dismissButton = { TextButton(onClick = { panel = "" }) { Text("Cancel") } }
            )
        }
        else -> {
            val field = fields.firstOrNull { it.id == panel }
            if (panel == "custom" || field != null) {
                LabFieldDialog(field, profile, onChange = { id, value ->
                    if (panel == "custom") {
                        clearFilters()
                        category = LabGroup.CUSTOM.name
                    } else if (field?.group == LabGroup.CUSTOM && value == null && profile.customKeys.size == 1) {
                        category = ""
                    }
                    save(book.edit(id, value))
                }, close = { panel = "" })
            }
        }
    }
}

@Composable
private fun ProfilePicker(book: LabBook, onSelect: (LabBook) -> Unit, onDelete: () -> Unit, close: () -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    val trimmed = name.trim()
    val canAdd = book.canCreate(trimmed)
    AlertDialog(
        onDismissRequest = close,
        title = { Text("Offline profiles") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Changes are saved on this device.")
                if (book.profiles.size < MAX_LAB_PROFILES) {
                    OutlinedTextField(
                        value = name, onValueChange = { name = it.take(MAX_PROFILE_NAME) },
                        label = { Text("New profile name") }, singleLine = true,
                        isError = name.isNotEmpty() && !canAdd
                    )
                    if (name.isNotEmpty() && !canAdd) {
                        Text("Choose a unique, non-empty name.", color = MaterialTheme.colorScheme.error)
                    }
                    Row(Modifier.horizontalScroll(rememberScrollState())) {
                        TextButton(enabled = canAdd, onClick = { onSelect(book.create(trimmed, false)) }) { Text("Create empty") }
                        TextButton(enabled = canAdd, onClick = { onSelect(book.create(trimmed, true)) }) { Text("Copy current") }
                    }
                } else {
                    Text("Delete a profile before creating another.")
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
private fun LabFieldDialog(
    field: LabField?,
    profile: LabProfile,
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
                    Text("${field.status.label}: ${field.status.detail}", style = MaterialTheme.typography.bodySmall)
                    if (field.group != LabGroup.CUSTOM) {
                        TextButton(onClick = {
                            linkFailed = runCatching { uriHandler.openUri(field.url) }.isFailure
                        }) { Text("Open ${field.reference} ↗") }
                        if (linkFailed) Text("No browser available.", color = MaterialTheme.colorScheme.error)
                    }
                    Text("Base sample: ${field.example ?: "omitted"}")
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
                    label = { Text("Sample value") }, singleLine = true,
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
                Text("Save sample")
            }
        },
        dismissButton = { TextButton(onClick = close) { Text("Cancel") } }
    )
}
