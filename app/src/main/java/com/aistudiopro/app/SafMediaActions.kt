package com.aistudiopro.app

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object SafMediaActions {
    suspend fun copyToTree(
        context: Context,
        sourceUri: Uri,
        treeUri: Uri,
        targetDisplayName: String,
        mimeType: String = "application/octet-stream"
    ): Uri? = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val treeDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, treeDocId)

        val safeName = targetDisplayName.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim().ifEmpty {
            "media_${System.currentTimeMillis()}"
        }
        val destUri = DocumentsContract.createDocument(resolver, parentDocUri, mimeType, safeName)
            ?: return@withContext null

        resolver.openInputStream(sourceUri)?.use { input ->
            resolver.openOutputStream(destUri)?.use { output ->
                input.copyTo(output)
            } ?: return@withContext null
        } ?: return@withContext null

        destUri
    }

    suspend fun renameDocument(
        context: Context,
        documentUri: Uri,
        newDisplayName: String
    ): Uri? = withContext(Dispatchers.IO) {
        val safeName = newDisplayName.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim()
        if (safeName.isEmpty()) return@withContext null
        DocumentsContract.renameDocument(context.contentResolver, documentUri, safeName)
    }
}
