package com.puntokek.fidobridge

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.puntokek.fidobridge.ui.debug.DebugLogPanel

@Composable
fun TraceScreen() {
    var showStatus by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        if (BuildConfig.DEBUG) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(!showStatus, { showStatus = false }, label = { Text("Examples") })
                FilterChip(showStatus, { showStatus = true }, label = { Text("Session status") })
            }
        }
        // Never feed the status timeline into the fixture decoder.
        if (BuildConfig.DEBUG && showStatus) {
            DebugLogPanel(modifier = Modifier.fillMaxSize())
        } else {
            ExampleBrowser()
        }
    }
}

@Composable
private fun ExampleBrowser() {
    val indexState = rememberLazyListState()
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    val sample = TraceExamples.all.find { it.layer == selected }
    if (sample != null) {
        BackHandler { selected = null }
        SampleDetail(sample, onBack = { selected = null })
        return
    }

    LazyColumn(
        state = indexState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text("Protocol inspector", Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(6.dp))
            Text(
                "Explore fixed, offline examples. These bytes are not from your phone or password manager.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        items(TraceExamples.all, key = { it.layer }) { example ->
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
private fun SampleDetail(sample: TraceExample, onBack: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        TextButton(onClick = onBack, modifier = Modifier.padding(horizontal = 8.dp)) {
            Text("Back to examples")
        }
        LazyColumn(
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
                    }
                }
            }
            item {
                Text(
                    "Decoded fields", Modifier.semantics { heading() },
                    style = MaterialTheme.typography.titleMedium,
                )
                Text("Tap a field for its meaning.", style = MaterialTheme.typography.bodyMedium)
            }
            items(sample.fields, key = { it.name }) { field -> FieldDetails(field) }
        }
    }
}

@Composable
private fun FieldDetails(field: TraceField) {
    var expanded by rememberSaveable { mutableStateOf(false) }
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
                Text(field.meaning, style = MaterialTheme.typography.bodyMedium)
                field.children.forEach { child ->
                    HorizontalDivider()
                    Text("${child.name}: ${child.value}", style = MaterialTheme.typography.titleSmall)
                    Text(child.meaning, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}
