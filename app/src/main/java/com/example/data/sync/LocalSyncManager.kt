package com.example.data.sync

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.core.content.FileProvider
import com.example.asm.model.CpuArchitecture
import com.example.data.local.AsmProjectEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest

data class SyncReport(
    val pushedCount: Int,
    val pulledCount: Int,
    val errorCount: Int,
    val summary: String
)

class LocalSyncManager(private val context: Context) {

    private val internalMirrorDir: File
        get() = File(context.filesDir, "local_sync_mirror").apply { mkdirs() }

    fun computeHash(source: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(source.toByteArray(Charsets.UTF_8))
        return digest.take(8).joinToString("") { "%02x".format(it) }
    }

    fun buildPortableAsmFilename(projectName: String): String =
        "${sanitizeFilename(projectName)}.asm"

    fun formatPortableAsmContent(sourceCode: String): String =
        if (sourceCode.isEmpty() || sourceCode.endsWith("\n")) sourceCode else "$sourceCode\n"

    suspend fun exportProjectToDocumentUri(uri: Uri, project: AsmProjectEntity): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val payload = formatPortableAsmContent(project.sourceCode).toByteArray(Charsets.UTF_8)
                val stream = try {
                    context.contentResolver.openOutputStream(uri, "wt")
                } catch (_: Exception) {
                    null
                } ?: context.contentResolver.openOutputStream(uri)
                stream?.use { os ->
                    os.write(payload)
                    os.flush()
                } ?: error("No se pudo abrir el flujo de escritura.")
                queryDisplayName(uri) ?: buildPortableAsmFilename(project.name)
            }
        }

    suspend fun prepareShareProjectIntent(
        project: AsmProjectEntity,
        chooserTitle: String
    ): Result<Intent> = withContext(Dispatchers.IO) {
        runCatching {
            val sharedDir = File(context.cacheDir, "shared").apply { mkdirs() }
            val filename = buildPortableAsmFilename(project.name)
            val content = formatPortableAsmContent(project.sourceCode)
            val outFile = File(sharedDir, filename)
            outFile.writeText(content, Charsets.UTF_8)
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                outFile
            )
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, filename)
                putExtra(Intent.EXTRA_TEXT, content)
                putExtra(Intent.EXTRA_STREAM, uri)
                clipData = ClipData.newUri(context.contentResolver, filename, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            Intent.createChooser(sendIntent, chooserTitle)
        }
    }

    suspend fun importSourceFromDocumentUri(uri: Uri): Result<Pair<String, String>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val fileName = queryDisplayName(uri) ?: "imported.asm"
                val content = context.contentResolver.openInputStream(uri)?.use {
                    it.bufferedReader(Charsets.UTF_8).readText()
                } ?: error("No se pudo leer el archivo.")
                fileName to content
            }
        }

    suspend fun syncProjectsWithFolder(
        treeUriString: String?,
        projects: List<AsmProjectEntity>,
        onPullDiscovered: suspend (name: String, arch: CpuArchitecture, code: String, hash: String) -> Unit,
        onMarkSynced: suspend (projectId: String, hash: String) -> Unit
    ): SyncReport = withContext(Dispatchers.IO) {
        var pushed = 0
        var pulled = 0
        var errors = 0

        // Always maintain internal local mirror workspace
        for (proj in projects) {
            val safeName = sanitizeFilename(proj.name)
            val asmFile = File(internalMirrorDir, "$safeName.asm")
            val metaFile = File(internalMirrorDir, "$safeName.asmproj.json")
            asmFile.writeText(formatPortableAsmContent(proj.sourceCode), Charsets.UTF_8)
            metaFile.writeText(serializeMetadata(proj), Charsets.UTF_8)
        }

        if (treeUriString.isNullOrBlank()) {
            for (proj in projects) {
                onMarkSynced(proj.id, computeHash(proj.sourceCode))
                pushed++
            }
            return@withContext SyncReport(
                pushedCount = pushed,
                pulledCount = 0,
                errorCount = 0,
                summary = "Sincronizado en almacén local interno ($pushed archivos)."
            )
        }

        val treeUri = Uri.parse(treeUriString)
        try {
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(
                treeUri,
                DocumentsContract.getTreeDocumentId(treeUri)
            )
            val existingDocs = mutableMapOf<String, Uri>()
            context.contentResolver.query(
                childrenUri,
                arrayOf(
                    DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                    DocumentsContract.Document.COLUMN_MIME_TYPE
                ),
                null,
                null,
                null
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)
                while (cursor.moveToNext()) {
                    val docId = cursor.getString(idIdx)
                    val name = cursor.getString(nameIdx) ?: continue
                    val mime = cursor.getString(mimeIdx) ?: ""
                    if (mime != DocumentsContract.Document.MIME_TYPE_DIR) {
                        existingDocs[name] = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                    }
                }
            }

            val treeDocUri = DocumentsContract.buildDocumentUriUsingTree(
                treeUri,
                DocumentsContract.getTreeDocumentId(treeUri)
            )

            // Push all projects to SAF folder as portable .asm files
            val knownFileNames = mutableSetOf<String>()
            for (proj in projects) {
                val asmFilename = buildPortableAsmFilename(proj.name)
                val metaFilename = "${sanitizeFilename(proj.name)}.asmproj.json"
                knownFileNames.add(asmFilename)
                knownFileNames.add(metaFilename)

                try {
                    writeSafFile(treeDocUri, existingDocs, asmFilename, "text/plain", formatPortableAsmContent(proj.sourceCode))
                    writeSafFile(treeDocUri, existingDocs, metaFilename, "application/json", serializeMetadata(proj))
                    onMarkSynced(proj.id, computeHash(proj.sourceCode))
                    pushed++
                } catch (_: Exception) {
                    errors++
                }
            }

            // Pull external .asm / .s files found in folder that aren't yet in DB
            for ((fileName, docUri) in existingDocs) {
                if (fileName !in knownFileNames && (fileName.endsWith(".asm", true) || fileName.endsWith(".s", true))) {
                    try {
                        val content = context.contentResolver.openInputStream(docUri)?.use {
                            it.bufferedReader(Charsets.UTF_8).readText()
                        } ?: continue
                        val baseName = fileName.substringBeforeLast(".")
                        val arch = if (fileName.endsWith(".s", true)) CpuArchitecture.ARM64 else CpuArchitecture.X86_64
                        onPullDiscovered(baseName, arch, content, computeHash(content))
                        pulled++
                    } catch (_: Exception) {
                        errors++
                    }
                }
            }
        } catch (e: Exception) {
            return@withContext SyncReport(
                pushedCount = pushed,
                pulledCount = pulled,
                errorCount = errors + 1,
                summary = "Error SAF: ${e.localizedMessage ?: "carpeta inaccesible"}"
            )
        }

        return@withContext SyncReport(
            pushedCount = pushed,
            pulledCount = pulled,
            errorCount = errors,
            summary = "Sync completado: $pushed exportados, $pulled importados."
        )
    }

    private fun writeSafFile(
        parentDocUri: Uri,
        existingDocs: MutableMap<String, Uri>,
        filename: String,
        mimeType: String,
        content: String
    ) {
        val targetUri = existingDocs[filename] ?: DocumentsContract.createDocument(
            context.contentResolver,
            parentDocUri,
            mimeType,
            filename
        )?.also { existingDocs[filename] = it } ?: error("No se pudo crear $filename")

        val stream = try {
            context.contentResolver.openOutputStream(targetUri, "wt")
        } catch (_: Exception) {
            null
        } ?: context.contentResolver.openOutputStream(targetUri)
        stream?.use { os ->
            os.write(content.toByteArray(Charsets.UTF_8))
            os.flush()
        } ?: error("No se pudo escribir $filename")
    }

    private fun serializeMetadata(project: AsmProjectEntity): String {
        return JSONObject().apply {
            put("id", project.id)
            put("name", project.name)
            put("architecture", project.architectureId)
            put("description", project.description)
            put("hash", computeHash(project.sourceCode))
            put("updatedAt", project.updatedAt)
        }.toString(2)
    }

    fun queryDisplayName(uri: Uri): String? {
        return context.contentResolver.query(uri, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }
    }

    private fun sanitizeFilename(name: String): String =
        name.trim().replace(Regex("[^A-Za-z0-9_\\-]"), "_").ifEmpty { "project" }
}
