package com.gentlefit.jigsaw.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.gentlefit.jigsaw.AppContainer
import com.gentlefit.jigsaw.BuildConfig
import com.gentlefit.jigsaw.data.catalog.BundledManifest
import com.gentlefit.jigsaw.data.catalog.CatalogJson
import com.gentlefit.jigsaw.data.settings.BoardBackground
import com.gentlefit.jigsaw.data.settings.Settings
import com.gentlefit.jigsaw.ui.appViewModel
import com.gentlefit.jigsaw.ui.components.ScreenHeader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class SettingsViewModel(private val c: AppContainer) : ViewModel() {
    val settings = c.settings.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Settings())
    val catalogSource = c.catalog.sourceDescription
    fun setBackground(b: BoardBackground) = viewModelScope.launch { c.settings.setBackground(b) }
    fun setSound(on: Boolean) = viewModelScope.launch { c.settings.setSound(on) }
    fun setVibration(on: Boolean) = viewModelScope.launch { c.settings.setVibration(on) }
    fun setTapToPlace(on: Boolean) = viewModelScope.launch { c.settings.setTapToPlace(on) }
}

@Composable
fun SettingsScreen(onOpenDocument: (String) -> Unit) {
    val vm = appViewModel { SettingsViewModel(it) }
    val s by vm.settings.collectAsStateWithLifecycle()

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        ScreenHeader("Settings")
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            SectionTitle("Playing")
            ToggleRow(
                "Tap-to-place",
                "Tap a piece, then tap the spot where it goes. Handy if dragging is difficult.",
                s.tapToPlace, vm::setTapToPlace,
            )
            ToggleRow("Sounds", "A soft click when a piece fits.", s.soundOn, vm::setSound)
            ToggleRow("Vibration", "A gentle buzz when a piece fits.", s.vibrationOn, vm::setVibration)
            Text(
                "Text size follows your phone's font size setting.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            SectionTitle("Board background")
            BoardBackground.entries.forEach { b ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .selectable(selected = s.background == b, role = Role.RadioButton) { vm.setBackground(b) },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = s.background == b, onClick = null)
                    Spacer(Modifier.width(12.dp))
                    Text(b.label, style = MaterialTheme.typography.bodyLarge)
                }
            }

            SectionTitle("About")
            LinkButton("Terms of Use") { onOpenDocument("terms") }
            LinkButton("Privacy Policy") { onOpenDocument("privacy") }
            LinkButton("Image credits & licences") { onOpenDocument("credits") }
            Text(
                "GentleFit Jigsaw ${BuildConfig.VERSION_NAME}\nNo account needed. No ads, no tracking, no purchases.\nPuzzle catalog: ${vm.catalogSource}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 12.dp),
            )
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleLarge,
        modifier = Modifier.padding(top = 16.dp, bottom = 4.dp).semantics { heading() },
    )
}

@Composable
private fun ToggleRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun LinkButton(text: String, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text(text) }
}

/** Shows the bundled Terms / Privacy text (Markdown-lite) or the generated credits list. */
@Composable
fun DocumentScreen(doc: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val content by produceState<String?>(null, doc) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                when (doc) {
                    "terms" -> context.assets.open("legal/terms.md").bufferedReader().use { it.readText() }
                    "privacy" -> context.assets.open("legal/privacy.md").bufferedReader().use { it.readText() }
                    else -> creditsText(context.assets.open("puzzles/manifest.json").bufferedReader().use { it.readText() })
                }
            }.getOrElse { "This document couldn't be opened." }
        }
    }
    val title = when (doc) {
        "terms" -> "Terms of Use"
        "privacy" -> "Privacy Policy"
        else -> "Image credits"
    }
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        ScreenHeader(title, onBack = onBack)
        HorizontalDivider()
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            content?.lines()?.forEach { line ->
                when {
                    line.startsWith("# ") -> Text(line.removePrefix("# "), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
                    line.startsWith("## ") -> Text(line.removePrefix("## "), style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
                    line.startsWith("**") && line.endsWith("**") -> Text(line.trim('*'), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                    line.startsWith("- ") -> Text("•  " + line.removePrefix("- ").replace("**", ""), style = MaterialTheme.typography.bodyLarge)
                    line.isBlank() -> Unit
                    else -> Text(line.replace("**", ""), style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
    }
}

private fun creditsText(manifestJson: String): String {
    val m = CatalogJson.decodeFromString(BundledManifest.serializer(), manifestJson)
    return buildString {
        appendLine("# Built-in pictures")
        appendLine("Every built-in picture was created for GentleFit Jigsaw and is dedicated to the public domain (CC0 1.0). Online puzzles show their own credit on the puzzle's page.")
        appendLine()
        m.puzzles.forEach { p ->
            val name = if (p.kind == "mystery") "Mystery picture (${p.id})" else p.title
            appendLine("- **$name** — ${p.author}, ${p.license}")
        }
        appendLine()
        appendLine("## Sounds")
        appendLine("The snap and completion sounds were synthesised for this app and are also CC0.")
    }
}
