package fr.lisiere.ui

import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.lisiere.LauncherViewModel
import fr.lisiere.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Enregistre les réglages dans un fichier choisi par l'utilisateur, ou les relit. */
@Composable
fun BackupSettings(viewModel: LauncherViewModel) {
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
    Section(R.string.setting_backup) {
        Text(stringResource(R.string.backup_text), fontSize = 15.sp, lineHeight = 21.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PillButton(stringResource(R.string.backup_export), SettingsButton, Color.White) { export.launch("lisiere.json") }
            // Selon les téléphones, un .json n'est pas toujours reconnu comme tel : on laisse tout choisir.
            PillButton(stringResource(R.string.backup_import), SettingsButton, Color.White) { import.launch(arrayOf("*/*")) }
        }
    }
}

private suspend fun write(context: Context, file: Uri, text: String): Boolean = withContext(Dispatchers.IO) {
    runCatching { checkNotNull(context.contentResolver.openOutputStream(file, "wt")).bufferedWriter().use { it.write(text) } }.isSuccess
}

private suspend fun read(context: Context, file: Uri): String? = withContext(Dispatchers.IO) {
    runCatching { context.contentResolver.openInputStream(file)?.bufferedReader()?.use { it.readText() } }.getOrNull()
}
