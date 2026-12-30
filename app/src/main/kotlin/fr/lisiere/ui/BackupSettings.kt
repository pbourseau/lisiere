package fr.lisiere.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.text.format.DateFormat
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import fr.lisiere.BACKUP_EVERY
import fr.lisiere.LauncherViewModel
import fr.lisiere.R
import fr.lisiere.config.LauncherConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Date

/** Enregistre les réglages dans un fichier choisi par l'utilisateur, ou les relit. */
@Composable
fun BackupSettings(viewModel: LauncherViewModel, config: LauncherConfig) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    fun say(message: Int) = Toast.makeText(context, message, Toast.LENGTH_SHORT).show()

    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { file ->
        if (file != null) scope.launch { say(if (write(context, file, viewModel.export())) R.string.backup_exported else R.string.backup_failed) }
    }
    val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { file ->
        if (file != null) {
            scope.launch {
                val text = read(context, file)
                say(
                    when {
                        text == null -> R.string.backup_failed
                        viewModel.import(text) -> R.string.backup_imported
                        else -> R.string.backup_invalid
                    },
                )
            }
        }
    }
    val folder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { chosen ->
        if (chosen != null) {
            context.contentResolver.takePersistableUriPermission(chosen, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            // La première sauvegarde part tout de suite : on voit aussitôt si le dossier convient.
            viewModel.update { it.copy(backupFolder = chosen.toString(), backupAt = 0) }
            viewModel.backUpIfDue()
        }
    }
    SheetCard {
        SheetRow(stringResource(R.string.backup_export), { export.launch("lisiere.json") }) { Chevron() }
        // Selon les téléphones, un .json n'est pas toujours reconnu comme tel : on laisse tout choisir.
        SheetRow(stringResource(R.string.backup_import), { import.launch(arrayOf("*/*")) }) { Chevron() }
    }
    Hint(stringResource(R.string.backup_text))
    SheetCard {
        Toggle(stringResource(R.string.backup_auto), config.backupFolder != null) { on ->
            if (on) folder.launch(null) else viewModel.update { it.copy(backupFolder = null, backupAt = 0) }
        }
    }
    if (config.backupFolder != null) {
        val last = config.backupAt
        // Un jour de marge : elle attend le prochain passage par l'accueil.
        val late = System.currentTimeMillis() - last > BACKUP_EVERY + 24 * 3_600_000L
        if (last > 0) Hint(stringResource(R.string.backup_last, DateFormat.getLongDateFormat(context).format(Date(last))))
        if (late) Hint(stringResource(R.string.backup_waiting), PanelAlert)
    }
}

private suspend fun write(context: Context, file: Uri, text: String): Boolean = withContext(Dispatchers.IO) {
    runCatching { checkNotNull(context.contentResolver.openOutputStream(file, "wt")).bufferedWriter().use { it.write(text) } }.isSuccess
}

private suspend fun read(context: Context, file: Uri): String? = withContext(Dispatchers.IO) {
    runCatching { context.contentResolver.openInputStream(file)?.bufferedReader()?.use { it.readText() } }.getOrNull()
}
