package io.github.hadiazraq.acronome

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(library: Library, state: AppState, extra: (@Composable () -> Unit)? = null) {
    val ai = state.ai
    val s = ai.settings
    val cs = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val uri = LocalUriHandler.current
    val provider = s.provider
    var hasKey by remember(provider) { mutableStateOf(ai.secrets.read(provider) != null) }
    var draft by remember(provider) { mutableStateOf("") }
    var saveFailed by remember(provider) { mutableStateOf(false) }
    var testResult by remember(provider) { mutableStateOf<String?>(null) }
    var testing by remember { mutableStateOf(false) }
    var modelMenu by remember { mutableStateOf(false) }
    val fieldShape = RoundedCornerShape(12.dp)

    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), contentPadding = PaddingValues(top = 14.dp, bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { ScreenTitle("Settings") }
        item { SectionTitle("AI assistant") }
        item {
            CardSurface(padding = 0.dp) {
                Box(Modifier.padding(14.dp)) {
                    SegmentedCapsule(Provider.entries.map { it.assistant }, provider.ordinal, { s.useProvider(Provider.entries[it]) })
                }
                HairlineDivider(Modifier.padding(horizontal = 16.dp))
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (hasKey) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("API key", style = MaterialTheme.typography.titleSmall)
                                Text("Saved, ${ai.secrets.storageDescription}", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                            }
                            LinkText("Remove") { ai.secrets.delete(provider); hasKey = false; testResult = null }
                        }
                    } else {
                        OutlinedTextField(
                            value = draft, onValueChange = { draft = it; saveFailed = false }, shape = fieldShape,
                            label = { Text(if (provider == Provider.Gemini) "Google AI Studio key (AIza…)" else "Anthropic API key (sk-ant-…)") },
                            singleLine = true, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth(),
                        )
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            PillButton("Save key", {
                                val ok = ai.secrets.save(provider, draft.trim())
                                hasKey = ok; saveFailed = !ok; if (ok) draft = ""
                            }, style = PillStyle.Filled, enabled = draft.isNotBlank())
                            LinkText(if (provider == Provider.Gemini) "Get a free key" else "Get a key") {
                                uri.openUri(if (provider == Provider.Gemini) "https://aistudio.google.com/apikey" else "https://console.anthropic.com/settings/keys")
                            }
                        }
                        if (saveFailed) Text("Couldn’t save the key on this device.", color = cs.error, style = MaterialTheme.typography.bodySmall)
                    }
                }
                HairlineDivider(Modifier.padding(horizontal = 16.dp))
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box {
                        PillButton(
                            "Model: " + if (provider == Provider.Gemini) s.geminiModel.label else s.claudeModel.label,
                            { modelMenu = true }, Modifier.fillMaxWidth(), style = PillStyle.Outline,
                        )
                        DropdownMenu(expanded = modelMenu, onDismissRequest = { modelMenu = false }) {
                            if (provider == Provider.Gemini) for (m in GeminiModel.entries) DropdownMenuItem(text = { Text(m.label) }, onClick = { s.useGeminiModel(m); modelMenu = false })
                            else for (m in ClaudeModel.entries) DropdownMenuItem(text = { Text(m.label) }, onClick = { s.useClaudeModel(m); modelMenu = false })
                        }
                    }
                    if (provider == Provider.Gemini) {
                        OutlinedTextField(
                            value = s.geminiCustom, onValueChange = { s.useGeminiCustom(it) }, shape = fieldShape,
                            label = { Text("Model ID (optional)") }, placeholder = { Text("e.g. ${GeminiModel.Balanced.apiId}") },
                            supportingText = { Text("Overrides the model above. Google renames models often, so use any ID from AI Studio.") },
                            singleLine = true, modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                HairlineDivider(Modifier.padding(horizontal = 16.dp))
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    PillButton("Test connection", {
                        testing = true; testResult = null
                        scope.launch { testResult = ai.service.test(); testing = false }
                    }, icon = AppIcons.Sparkles, enabled = hasKey && !testing)
                    if (testing) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                }
                testResult?.let {
                    Text(it, Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp), style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
                }
            }
        }
        item {
            Text(
                "Used only when you tap Explain or Ask. The key is stored ${ai.secrets.storageDescription} and sent only to " +
                    "${provider.vendor}. The abbreviation, its meaning and field are sent with each request; on Google’s free tier, " +
                    "check Google’s terms on data use. Answers are marked as not verified.",
                style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
        extra?.let { e -> item { e() } }
        item { SectionTitle("Library") }
        item {
            CardSurface(padding = 0.dp) {
                val sources = listOf(Source.Core, Source.Hgnc, Source.Adam)
                sources.forEachIndexed { i, src ->
                    if (i > 0) HairlineDivider(Modifier.padding(start = 16.dp))
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
                        Text(src.longLabel, Modifier.weight(1f))
                        val n = library.counts[src] ?: 0
                        Text(if (n == 0 && src == Source.Adam) "Not installed" else formatCount(n), color = cs.onSurfaceVariant)
                    }
                }
            }
        }
        if (!state.medlineBundled) item { MedlineCard(state) }
        item { SectionTitle("About") }
        item {
            CardSurface {
                Text(
                    "Acronome — created by Hadi Azraq. Open source under the MIT licence. MEDLINE abbreviations come from ADAM (GPL) and " +
                        "gene symbols from HGNC (CC0); both are built locally and not redistributed.",
                    style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun MedlineCard(state: AppState) {
    val cs = MaterialTheme.colorScheme
    val uri = LocalUriHandler.current
    val status = state.medlineStatus
    var confirm by remember { mutableStateOf(false) }
    val busy = status is MedlineStatus.Downloading || status is MedlineStatus.Converting

    CardSurface {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("MEDLINE layer", style = MaterialTheme.typography.titleSmall)
            Text(
                if (state.medlineInstalled) "Installed on this device. Abbreviations from MEDLINE are searchable, with how often each meaning is used. They are marked as guesses to check."
                else "Adds tens of thousands of abbreviations mined from MEDLINE, with how often each meaning is used. It is not included in the app: it is downloaded to this device only when you ask (${Medline.SIZE_LABEL}).",
                style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant,
            )
            when (status) {
                is MedlineStatus.Downloading -> {
                    if (status.fraction != null) LinearProgressIndicator(progress = { status.fraction }, Modifier.fillMaxWidth())
                    else LinearProgressIndicator(Modifier.fillMaxWidth())
                    Text("Downloading…", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                }
                MedlineStatus.Converting -> {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                    Text("Checking and building the layer…", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                }
                is MedlineStatus.Failed -> Text(status.message, style = MaterialTheme.typography.bodySmall, color = cs.error)
                MedlineStatus.Idle -> {}
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (state.medlineInstalled) {
                    PillButton("Remove", { state.removeMedline() }, style = PillStyle.Outline, enabled = !busy)
                } else {
                    PillButton(if (status is MedlineStatus.Failed) "Try again" else "Download", { state.dismissMedlineError(); confirm = true }, style = PillStyle.Filled, enabled = !busy)
                }
                LinkText("About ADAM") { uri.openUri("https://doi.org/10.1093/bioinformatics/btl480") }
            }
        }
    }

    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("Download the MEDLINE layer?") },
            text = {
                Text(
                    "Acronome will download the ADAM abbreviation database (${Medline.SIZE_LABEL}) from GitHub, check it against a fixed checksum " +
                        "and build the layer on this device. ADAM is published under the GNU GPL by Zhou, Torvik & Smalheiser (2006) and the " +
                        "Medical Abbreviation Meta-Inventory; it stays separate from the app and is not redistributed by it. " +
                        "Nothing about you is sent.",
                )
            },
            confirmButton = { TextButton({ confirm = false; state.installMedline() }) { Text("Download") } },
            dismissButton = { TextButton({ confirm = false }) { Text("Cancel") } },
        )
    }
}
