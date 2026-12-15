package io.github.simplelauncher.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.simplelauncher.R
import io.github.simplelauncher.search.AndroidEngineLauncher
import io.github.simplelauncher.search.EngineKind
import io.github.simplelauncher.search.EngineProblem
import io.github.simplelauncher.search.SearchEngine
import io.github.simplelauncher.search.problem

/** The message naming why an engine is refused. */
fun engineProblemText(p: EngineProblem): Int = when (p) {
    EngineProblem.NAME -> R.string.search_engine_error_name
    EngineProblem.TEMPLATE_MISSING_QUERY -> R.string.search_engine_error_missing_query
    EngineProblem.TEMPLATE_TOO_LONG -> R.string.search_engine_error_too_long
    EngineProblem.SCHEME -> R.string.search_engine_error_scheme
    EngineProblem.PACKAGE -> R.string.search_engine_error_package
}

/**
 * Edit or create a search engine. [initial] decides the kind (LINK or APP_SEARCH) and the starting
 * values. [appLabels] maps package names to app labels (a package without one shows its name).
 * Save stays disabled until the engine is valid and something on the device can open it.
 */
@Composable
fun EngineEditDialog(
    initial: SearchEngine,
    launcher: AndroidEngineLauncher,
    appLabels: Map<String, String>,
    onSave: (SearchEngine) -> Unit,
    onDismiss: () -> Unit,
) {
    val kind = initial.kind
    var name by rememberSaveable { mutableStateOf(initial.name) }
    var template by rememberSaveable { mutableStateOf(initial.template.orEmpty()) }
    var pkg by rememberSaveable { mutableStateOf(initial.packageName) }
    var picking by rememberSaveable { mutableStateOf(false) }

    val engine = SearchEngine(
        name = name.trim(),
        kind = kind,
        template = if (kind == EngineKind.LINK) template else null,
        packageName = pkg,
    )
    val problem = engine.problem()
    val canOpen = remember(engine) { problem == null && launcher.canOpen(engine) }
    val choices = remember(kind, template) {
        if (kind == EngineKind.LINK) launcher.linkHandlers(template) else launcher.searchApps()
    }
    val labelOf = { p: String -> appLabels[p] ?: p }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.search_engine_edit_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.search_engine_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (kind == EngineKind.LINK) {
                    OutlinedTextField(
                        value = template,
                        onValueChange = { template = it },
                        label = { Text(stringResource(R.string.search_engine_template)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                OutlinedButton(onClick = { picking = true }, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        stringResource(if (kind == EngineKind.LINK) R.string.search_engine_opened_by else R.string.search_engine_app) +
                            ": " + (pkg?.let(labelOf) ?: stringResource(R.string.search_engine_system_default)),
                    )
                }
                val error = problem?.let { stringResource(engineProblemText(it)) }
                    ?: if (!canOpen) stringResource(R.string.search_engine_cannot_open) else null
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(engine) }, enabled = problem == null && canOpen) {
                Text(stringResource(R.string.dialog_save))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.dialog_cancel)) } },
    )

    if (picking) {
        val options = buildList<Pair<String?, String>> {
            if (kind == EngineKind.LINK) add(null to stringResource(R.string.search_engine_system_default))
            // Keep a stored package that no longer shows up, so the choice isn't silently dropped.
            val all = (choices + listOfNotNull(pkg)).distinct()
            all.sortedBy { labelOf(it).lowercase() }.forEach { add(it to labelOf(it)) }
        }
        ChoiceDialog(
            title = stringResource(if (kind == EngineKind.LINK) R.string.search_engine_opened_by else R.string.search_engine_app),
            options = options,
            selected = pkg,
            onPick = {
                pkg = it
                picking = false
            },
            onDismiss = { picking = false },
        )
    }
}
