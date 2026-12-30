package fr.lisiere.system

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate

/** Ajoute au dossier choisi une sauvegarde datée du jour ; `false` s'il n'est plus accessible. */
suspend fun writeBackup(context: Context, folder: Uri, text: String): Boolean = withContext(Dispatchers.IO) {
    runCatching {
        val parent = DocumentsContract.buildDocumentUriUsingTree(folder, DocumentsContract.getTreeDocumentId(folder))
        val file = checkNotNull(DocumentsContract.createDocument(context.contentResolver, parent, "application/json", "lisiere-${LocalDate.now()}.json"))
        checkNotNull(context.contentResolver.openOutputStream(file, "wt")).bufferedWriter().use { it.write(text) }
    }.isSuccess
}
