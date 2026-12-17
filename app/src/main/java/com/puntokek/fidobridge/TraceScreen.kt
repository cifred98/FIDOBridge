package com.puntokek.fidobridge

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.puntokek.fidobridge.ui.debug.DebugLogPanel

@Composable
fun TraceScreen() {
    var showStatus by rememberSaveable { mutableStateOf(false) }
    val paneState = rememberSaveableStateHolder()
    Column(Modifier.fillMaxSize()) {
        if (BuildConfig.DEBUG) {
            FlowRow(
                Modifier.fillMaxWidth().selectableGroup().padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(!showStatus, { showStatus = false }, label = { Text("Examples") })
                FilterChip(showStatus, { showStatus = true }, label = { Text("Session status") })
            }
        }
        // Never feed the status timeline into the fixture decoder.
        if (BuildConfig.DEBUG && showStatus) {
            paneState.SaveableStateProvider("status") {
                Column(Modifier.fillMaxSize().semantics { paneTitle = "Live session events" }) {
                    Text(
                        "Live events only. No packet bytes or credential contents.",
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    DebugLogPanel(modifier = Modifier.weight(1f).fillMaxWidth())
                }
            }
        } else {
            paneState.SaveableStateProvider("examples") {
                Box(Modifier.fillMaxSize().semantics { paneTitle = "Offline synthetic examples" }) {
                    ExampleBrowser()
                }
            }
        }
    }
}

@Composable
private fun ExampleBrowser() {
    val indexState = rememberLazyListState()
    var groupFilter by rememberSaveable { mutableStateOf<TraceGroup?>(null) }
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    val guide = traceGuides.find { it.id == selected }
    if (guide != null) {
        BackHandler { selected = null }
        GuideDetail(guide, onBack = { selected = null })
        return
    }
    val sample = TraceExamples.all.find { it.layer == selected }
    if (sample != null) {
        BackHandler { selected = null }
        SampleDetail(sample, onBack = { selected = null })
        return
    }

    LazyColumn(
        state = indexState,
        modifier = Modifier.fillMaxSize().testTag("traceExamplesList"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text("Protocol inspector", Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(6.dp))
            Text(
                "These offline examples use synthetic bytes, not data from your phone or password manager.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
            )
            DecoderLegendButton()
            Text(
                "Filter by protocol", Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleSmall,
            )
            GroupChooser(selected = groupFilter) { newGroup ->
                if (groupFilter != newGroup) {
                    groupFilter = newGroup
                    indexState.requestScrollToItem(0)
                }
            }
        }
        for (group in TraceGroup.entries.filter { groupFilter == null || it == groupFilter }) {
            item(key = group.name) {
                Text(group.title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
                Text(group.summary, style = MaterialTheme.typography.bodyMedium)
            }
            items(TraceExamples.all.filter { it.group == group }, key = { it.layer }) { example ->
                OutlinedCard(
                    onClick = { selected = example.layer },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        LayerLabel(example.layer)
                        Text(example.title, style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Inspect ${example.fields.size} fields",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            traceGuides.find { it.group == group }?.let { guide ->
                item(key = guide.id) {
                    OutlinedCard(onClick = { selected = guide.id }, modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            LayerLabel("Worked example · Outcomes")
                            Text(guide.title, style = MaterialTheme.typography.titleMedium)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GroupChooser(selected: TraceGroup?, onSelect: (TraceGroup?) -> Unit) {
    FlowRow(
        Modifier.fillMaxWidth().selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FilterChip(selected == null, { onSelect(null) }, label = { Text("All protocols") })
        FilterChip(selected == TraceGroup.NFC_CTAP, { onSelect(TraceGroup.NFC_CTAP) }, label = { Text("NFC / CTAP") })
        FilterChip(selected == TraceGroup.HYBRID, { onSelect(TraceGroup.HYBRID) }, label = { Text("Hybrid") })
        FilterChip(selected == TraceGroup.WEBAUTHN, { onSelect(TraceGroup.WEBAUTHN) }, label = { Text("WebAuthn only") })
    }
}

@Composable
private fun LayerLabel(name: String) {
    Text(
        name, style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
    )
}

@Composable
private fun GuideDetail(guide: TraceGuide, onBack: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        TextButton(onClick = onBack, modifier = Modifier.padding(horizontal = 8.dp)) {
            Text("Back to examples")
        }
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                LayerLabel("${guide.group.title} · Offline walkthrough")
                Text(guide.title, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall)
                Spacer(Modifier.height(6.dp))
                Text(guide.summary, style = MaterialTheme.typography.bodyMedium)
            }
            items(guide.outcomes, key = { it.title }) { outcome ->
                OutlinedCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            outcome.title, Modifier.semantics { heading() },
                            style = MaterialTheme.typography.titleMedium,
                        )
                        outcome.stages.forEachIndexed { index, stage ->
                            if (index > 0) HorizontalDivider()
                            LayerLabel("${index + 1} · ${stage.layer}")
                            Text(stage.title, style = MaterialTheme.typography.titleSmall)
                            Text(stage.explanation, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
            item { CoverageNote(guide.group) }
        }
    }
}

@Composable
private fun CoverageNote(group: TraceGroup) {
    val ink = MaterialTheme.colorScheme.primary
    val link = remember(group, ink) {
        buildAnnotatedString {
            withLink(LinkAnnotation.Url(
                url = group.referenceUrl,
                styles = TextLinkStyles(style = SpanStyle(color = ink, textDecoration = TextDecoration.Underline)),
            )) { append(group.reference) }
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("What’s covered", style = MaterialTheme.typography.labelLarge)
        Text(group.coverage, style = MaterialTheme.typography.bodyMedium)
        Text(link, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun SampleDetail(sample: TraceExample, onBack: () -> Unit) {
    var query by rememberSaveable(sample.layer) { mutableStateOf("") }
    var selectedField by rememberSaveable(sample.layer) { mutableStateOf<String?>(null) }
    val focusManager = LocalFocusManager.current
    val isSearching = query.isNotBlank()
    val results = remember(sample, query) { sample.findFields(query) }
    fun resetSearch() {
        focusManager.clearFocus()
        query = ""
        selectedField = null
    }
    val selected = sample.fields.firstNotNullOfOrNull { field ->
        if (field.name == selectedField) field else field.children.find { it.name == selectedField }
    }
    if (selected != null) {
        FieldBytesDialog(
            sample = sample,
            field = selected,
            onDismiss = { selectedField = null },
            onResetSearch = if (query.isNotEmpty()) ::resetSearch else null,
        )
    }
    Column(Modifier.fillMaxSize()) {
        TextButton(onClick = onBack, modifier = Modifier.padding(horizontal = 8.dp)) {
            Text("Back to examples")
        }
        LazyColumn(
            modifier = Modifier.testTag("traceFieldList"),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                LayerLabel(sample.layer)
                Text(
                    sample.title, Modifier.semantics { heading() },
                    style = MaterialTheme.typography.headlineSmall,
                )
                Spacer(Modifier.height(6.dp))
                Text(sample.summary, style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(10.dp))
                CoverageNote(sample.group)
            }
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "Example hex · ${sample.rawHex.count { it == ' ' } + 1} bytes",
                            style = MaterialTheme.typography.labelLarge,
                        )
                        Text(
                            sample.rawHex, fontFamily = FontFamily.Monospace,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        DecoderLegendButton()
                    }
                }
            }
            item {
                Text(
                    "Decoded fields", Modifier.semantics { heading() },
                    style = MaterialTheme.typography.titleMedium,
                )
                Text("Tap a field to read its explanation and view its bytes.", style = MaterialTheme.typography.bodyMedium)
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it.take(128) },
                    label = { Text("Search decoded fields") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                )
                if (query.isNotEmpty()) {
                    TextButton(onClick = ::resetSearch) { Text("Show all fields") }
                }
                if (isSearching) {
                    val summary = when (results.matches) {
                        0 -> "No fields match. Try a field name, value, or word from an explanation."
                        1 -> "1 matching field"
                        else -> "${results.matches} matching fields"
                    }
                    Text(
                        summary,
                        Modifier.padding(top = 6.dp).semantics { liveRegion = LiveRegionMode.Polite },
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            items(results.fields, key = { it.name }) { field ->
                FieldDetails(field, searching = isSearching, onShowBytes = {
                    focusManager.clearFocus()
                    selectedField = it.name
                })
            }
        }
    }
}

@Composable
private fun FieldDetails(
    field: TraceField,
    searching: Boolean,
    onShowBytes: (TraceField) -> Unit,
) {
    var expanded by rememberSaveable(searching) { mutableStateOf(searching) }
    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth()
                .semantics { stateDescription = if (expanded) "Expanded" else "Collapsed" }
                .clickable(
                    role = Role.Button,
                    onClickLabel = if (expanded) "Hide explanation" else "Explain field",
                ) { expanded = !expanded }
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(field.name, style = MaterialTheme.typography.titleSmall)
                Text(
                    field.value, style = MaterialTheme.typography.bodyMedium,
                    fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.primary,
                )
            }
            Text(
                if (expanded) "−" else "+",
                Modifier.padding(start = 12.dp).clearAndSetSemantics {},
                style = MaterialTheme.typography.titleLarge,
            )
        }
        if (expanded) {
            Column(
                Modifier.padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FieldExplanation(field, onShowBytes)
                field.children.forEach { child ->
                    HorizontalDivider()
                    Text("${child.name}: ${child.value}", style = MaterialTheme.typography.titleSmall)
                    FieldExplanation(child, onShowBytes)
                }
            }
        }
    }
}

@Composable
private fun FieldExplanation(field: TraceField, onShowBytes: (TraceField) -> Unit) {
    Text(field.meaning, style = MaterialTheme.typography.bodyMedium)
    TextButton(
        onClick = { onShowBytes(field) },
        modifier = Modifier.semantics {
            contentDescription = "Show bytes for ${field.name}. ${field.bytes.byteLabel()}."
        },
    ) {
        Text("Show bytes · ${field.bytes.byteLabel()}", Modifier.clearAndSetSemantics {})
    }
}

@Composable
private fun DecoderLegendButton() {
    var open by rememberSaveable { mutableStateOf(false) }
    TextButton(onClick = { open = true }) { Text("How to read the bytes") }
    if (!open) return

    AlertDialog(
        onDismissRequest = { open = false },
        title = { Text("Decoder legend") },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                LegendItem("Hex", "Two digits represent one byte. For example, 1D is 29 in decimal.")
                LegendItem("Offsets", "The first byte is offset 0. A range includes both the first and last offset.")
                LegendItem("Nested fields", "An item in a map or a flag in a byte can share its parent’s range. Bits within a byte are numbered from the right, starting at bit 0.")
                LegendItem("Missing fields", "An example might omit parts of the protocol or show only selected fields. An omitted or unsupported field is not the same as a decoded value of false.")
            }
        },
        confirmButton = { TextButton(onClick = { open = false }) { Text("Done") } },
    )
}

@Composable
private fun LegendItem(title: String, description: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall)
        Text(description, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun FieldBytesDialog(
    sample: TraceExample,
    field: TraceField,
    onDismiss: () -> Unit,
    onResetSearch: (() -> Unit)?,
) {
    val highlight = MaterialTheme.colorScheme.secondaryContainer
    val highlightInk = MaterialTheme.colorScheme.onSecondaryContainer
    val packet = remember(sample, field.bytes, highlight, highlightInk) {
        buildAnnotatedString {
            sample.byteTokens.forEachIndexed { index, token ->
                if (index > 0) append(' ')
                if (index in field.bytes) {
                    withStyle(SpanStyle(color = highlightInk, background = highlight, fontWeight = FontWeight.Bold)) {
                        append(token)
                    }
                } else {
                    append(token)
                }
            }
        }
    }
    val selectedHex = remember(sample, field.bytes) { sample.byteTokens.slice(field.bytes).joinToString(" ") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(field.name) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("${field.bytes.byteLabel()} · counted from zero", style = MaterialTheme.typography.labelLarge)
                Text(selectedHex, fontFamily = FontFamily.Monospace)
                field.bit?.let { bit ->
                    val binary = selectedHex.byteBinary()
                    val index = binary.lastIndex - bit
                    Text("Bit $bit from the right · ${field.value}", style = MaterialTheme.typography.labelLarge)
                    Text(
                        buildAnnotatedString {
                            append(binary.substring(0, index))
                            withStyle(SpanStyle(color = highlightInk, background = highlight, fontWeight = FontWeight.Bold)) {
                                append(binary[index])
                            }
                            append(binary.substring(index + 1))
                        },
                        fontFamily = FontFamily.Monospace,
                    )
                }
                Text("Highlighted in the full synthetic example", style = MaterialTheme.typography.labelLarge)
                Text(packet, fontFamily = FontFamily.Monospace)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
        dismissButton = if (onResetSearch != null) {
            { TextButton(onClick = onResetSearch) { Text("Clear search and close") } }
        } else null,
    )
}
