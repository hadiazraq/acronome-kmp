package io.github.hadiazraq.acronome

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(library: Library, ai: AiKit, extra: (@Composable () -> Unit)? = null) {
    val s = ai.settings
    val scope = rememberCoroutineScope()
    val uri = LocalUriHandler.current
    val provider = s.provider
    var hasKey by remember(provider) { mutableStateOf(ai.secrets.read(provider) != null) }
    var draft by remember(provider) { mutableStateOf("") }
    var saveFailed by remember(provider) { mutableStateOf(false) }
    var testResult by remember(provider) { mutableStateOf<String?>(null) }
    var testing by remember { mutableStateOf(false) }
    var modelMenu by remember { mutableStateOf(false) }

    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Spacer(Modifier.height(4.dp)); Text("Settings", style = MaterialTheme.typography.headlineMedium) }
        item { SectionLabel("AI assistant") }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (p in Provider.entries) FilterChip(selected = provider == p, onClick = { s.useProvider(p) }, label = { Text(p.label) })
            }
        }
        item {
            if (hasKey) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("API key")
                        Text("Saved, ${ai.secrets.storageDescription}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    TextButton(onClick = { ai.secrets.delete(provider); hasKey = false; testResult = null }) {
                        Text("Remove", color = MaterialTheme.colorScheme.error)
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = draft, onValueChange = { draft = it; saveFailed = false },
                        label = { Text(if (provider == Provider.Gemini) "Google AI Studio key (AIza…)" else "Anthropic API key (sk-ant-…)") },
                        singleLine = true, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth(),
                    )
                    Button(enabled = draft.isNotBlank(), onClick = {
                        val ok = ai.secrets.save(provider, draft.trim())
                        hasKey = ok; saveFailed = !ok; if (ok) draft = ""
                    }) { Text("Save key") }
                    if (saveFailed) Text("Couldn’t save the key on this device.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = {
                        uri.openUri(if (provider == Provider.Gemini) "https://aistudio.google.com/apikey" else "https://console.anthropic.com/settings/keys")
                    }) { Text(if (provider == Provider.Gemini) "Get a free key at Google AI Studio" else "Get a key at the Anthropic Console") }
                }
            }
        }
        item {
            if (provider == Provider.Gemini) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box {
                        OutlinedButton(onClick = { modelMenu = true }, modifier = Modifier.fillMaxWidth()) { Text("Model: ${s.geminiModel.label}") }
                        DropdownMenu(expanded = modelMenu, onDismissRequest = { modelMenu = false }) {
                            for (m in GeminiModel.entries) DropdownMenuItem(text = { Text(m.label) }, onClick = { s.useGeminiModel(m); modelMenu = false })
                        }
                    }
                    OutlinedTextField(
                        value = s.geminiCustom, onValueChange = { s.useGeminiCustom(it) },
                        label = { Text("Model ID (optional)") }, placeholder = { Text("e.g. ${GeminiModel.Balanced.apiId}") },
                        supportingText = { Text("Overrides the model above. Google renames models often, so use any ID from AI Studio.") },
                        singleLine = true, modifier = Modifier.fillMaxWidth(),
                    )
                }
            } else {
                Box {
                    OutlinedButton(onClick = { modelMenu = true }, modifier = Modifier.fillMaxWidth()) { Text("Model: ${s.claudeModel.label}") }
                    DropdownMenu(expanded = modelMenu, onDismissRequest = { modelMenu = false }) {
                        for (m in ClaudeModel.entries) DropdownMenuItem(text = { Text(m.label) }, onClick = { s.useClaudeModel(m); modelMenu = false })
                    }
                }
            }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                FilledTonalButton(enabled = hasKey && !testing, onClick = {
                    testing = true; testResult = null
                    scope.launch { testResult = ai.service.test(); testing = false }
                }) { Text("Test connection") }
                if (testing) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            }
        }
        testResult?.let { item { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) } }
        item {
            Text(
                "Used only when you tap Explain or Ask. The key is stored ${ai.secrets.storageDescription} and sent only to " +
                    "${provider.vendor}. The abbreviation, its meaning and field are sent with each request; on Google’s free tier, " +
                    "check Google’s terms on data use. Answers are marked as not verified.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        extra?.let { e -> item { e() } }
        item { SectionLabel("Library") }
        for (src in listOf(Source.Core, Source.Hgnc, Source.Adam)) {
            item {
                Row(Modifier.fillMaxWidth()) {
                    Text(src.longLabel, Modifier.weight(1f))
                    Text("${library.counts[src] ?: 0}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        item { SectionLabel("About") }
        item {
            Text(
                "Acronome — created by Hadi Azraq. Open source under the MIT licence. MEDLINE abbreviations come from ADAM (GPL) and " +
                    "gene symbols from HGNC (CC0); both are built locally and not redistributed.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}
