package com.example.data

import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.example.model.AddonPair
import com.example.model.ExportedPack
import com.example.model.OutputExtension
import com.example.model.PackKind
import com.example.model.PackManifestInfo
import com.example.model.PackSubfolder
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class FolderScanResult(
  val folderName: String,
  val subfolders: List<PackSubfolder>,
  val permissionValid: Boolean,
)

private data class ArchiveEntry(
  val relativePath: String,
  val documentUri: Uri?,
  val isDirectory: Boolean,
  val sizeBytes: Long,
)

class SafStorageRepository(private val context: Context) {
  private val resolver: ContentResolver = context.contentResolver

  fun takePersistablePermission(treeUri: Uri) {
    val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
    try {
      resolver.takePersistableUriPermission(treeUri, flags)
    } catch (_: SecurityException) {
      try {
        resolver.takePersistableUriPermission(treeUri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
      } catch (_: SecurityException) {
        // Provider may only grant temporary permission; still usable in current session
      }
    }
  }

  fun getTreeDisplayName(treeUri: Uri): String {
    val docId = DocumentsContract.getTreeDocumentId(treeUri)
    val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
    resolver
      .query(
        docUri,
        arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
        null,
        null,
        null,
      )
      ?.use { cursor ->
        if (cursor.moveToFirst()) {
          val name = cursor.getString(0)
          if (!name.isNullOrBlank()) return name
        }
      }
    return docId.substringAfterLast('/').substringAfterLast(':').ifBlank { "Selected Folder" }
  }

  suspend fun scanPackFolder(treeUri: Uri, kind: PackKind): FolderScanResult =
    withContext(Dispatchers.IO) {
      val treeDocId = DocumentsContract.getTreeDocumentId(treeUri)
      val folderName = getTreeDisplayName(treeUri)
      val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, treeDocId)

      val subdirs = mutableListOf<Pair<String, String>>()
      try {
        resolver
          .query(
            childrenUri,
            arrayOf(
              DocumentsContract.Document.COLUMN_DOCUMENT_ID,
              DocumentsContract.Document.COLUMN_DISPLAY_NAME,
              DocumentsContract.Document.COLUMN_MIME_TYPE,
            ),
            null,
            null,
            null,
          )
          ?.use { cursor ->
            val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)

            while (cursor.moveToNext()) {
              val docId = if (idIdx >= 0) cursor.getString(idIdx) else continue
              val name = if (nameIdx >= 0) cursor.getString(nameIdx) else continue
              val mime = if (mimeIdx >= 0) cursor.getString(mimeIdx) else ""
              if (
                mime == DocumentsContract.Document.MIME_TYPE_DIR && !name.startsWith(".")
              ) {
                subdirs.add(docId to name)
              }
            }
          }
      } catch (_: SecurityException) {
        return@withContext FolderScanResult(
          folderName = folderName,
          subfolders = emptyList(),
          permissionValid = false,
        )
      }

      val scanned =
        subdirs
          .sortedBy { it.second.lowercase() }
          .map { (docId, name) ->
            val stats = inspectSubfolder(treeUri, docId)
            PackSubfolder(
              id = "${kind.name}:$docId",
              folderName = name,
              treeUriString = treeUri.toString(),
              documentId = docId,
              kind = kind,
              manifest = stats.manifest,
              fileCount = stats.fileCount,
              totalBytes = stats.totalBytes,
              isSelected = true,
            )
          }

      FolderScanResult(
        folderName = folderName,
        subfolders = scanned,
        permissionValid = true,
      )
    }

  private data class SubfolderStats(
    val manifest: PackManifestInfo?,
    val fileCount: Int,
    val totalBytes: Long,
  )

  private fun inspectSubfolder(treeUri: Uri, rootDocId: String): SubfolderStats {
    var manifest: PackManifestInfo? = null
    var fileCount = 0
    var totalBytes = 0L

    val queue = ArrayDeque<Pair<String, Int>>()
    queue.add(rootDocId to 0)

    while (queue.isNotEmpty()) {
      val (currentDocId, depth) = queue.removeFirst()
      val childUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, currentDocId)
      resolver
        .query(
          childUri,
          arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE,
          ),
          null,
          null,
          null,
        )
        ?.use { cursor ->
          val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
          val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
          val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
          val sizeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)

          while (cursor.moveToNext()) {
            val docId = if (idIdx >= 0) cursor.getString(idIdx) else continue
            val name = if (nameIdx >= 0) cursor.getString(nameIdx) else continue
            val mime = if (mimeIdx >= 0) cursor.getString(mimeIdx) else ""
            val size = if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) cursor.getLong(sizeIdx) else 0L

            if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
              queue.add(docId to (depth + 1))
            } else {
              fileCount++
              totalBytes += size
              if (depth == 0 && name.equals("manifest.json", ignoreCase = true)) {
                val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                manifest = readManifest(docUri)
              }
            }
          }
        }
    }

    return SubfolderStats(manifest = manifest, fileCount = fileCount, totalBytes = totalBytes)
  }

  private fun readManifest(docUri: Uri): PackManifestInfo? {
    return try {
      resolver.openInputStream(docUri)?.bufferedReader()?.use { reader ->
        ManifestParser.parse(reader.readText())
      }
    } catch (_: Exception) {
      null
    }
  }

  suspend fun packagePairToMcpack(
    pair: AddonPair,
    outputTreeUri: Uri?,
    extension: OutputExtension,
    onProgress: (stage: String, filesDone: Int, totalFiles: Int) -> Unit,
  ): ExportedPack =
    withContext(Dispatchers.IO) {
      val rp = pair.resourcePack
      val bp = pair.behaviorPack
      require(rp != null || bp != null) {
        "Select at least one Resource Pack or Behavior Pack subfolder"
      }

      val soloPack = if (rp != null && bp == null) rp else if (rp == null && bp != null) bp else null
      val fallbackName = rp?.folderName ?: bp?.folderName ?: "MinecraftAddon"
      val sanitizedBaseName = sanitizeFileName(pair.outputName.ifBlank { fallbackName })
      val zipFileName = "$sanitizedBaseName.zip"
      val finalFileName = "$sanitizedBaseName${extension.ext}"

      onProgress("Collecting files from subfolders...", 0, 0)
      val allEntries =
        if (soloPack != null) {
          collectEntries(Uri.parse(soloPack.treeUriString), soloPack.documentId, "")
        } else {
          val nonNullRp = rp!!
          val nonNullBp = bp!!
          val rpEntries =
            collectEntries(Uri.parse(nonNullRp.treeUriString), nonNullRp.documentId, nonNullRp.folderName)
          val bpFolderPrefix =
            if (nonNullBp.folderName.equals(nonNullRp.folderName, ignoreCase = true)) {
              "${nonNullBp.folderName}_BP"
            } else {
              nonNullBp.folderName
            }
          val bpEntries =
            collectEntries(Uri.parse(nonNullBp.treeUriString), nonNullBp.documentId, bpFolderPrefix)
          rpEntries + bpEntries
        }
      val totalFiles = allEntries.count { !it.isDirectory }

      val stagingDir = File(context.cacheDir, "staging").apply { mkdirs() }
      val tempZipFile = File(stagingDir, "${UUID.randomUUID()}_$zipFileName")
      val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
      var filesDone = 0

      onProgress("Compressing subfolders into $zipFileName...", 0, totalFiles)
      val seenPaths = HashSet<String>(allEntries.size)
      ZipOutputStream(BufferedOutputStream(FileOutputStream(tempZipFile))).use { zos ->
        zos.setLevel(6)
        for (entry in allEntries) {
          if (entry.isDirectory) {
            val dirPath =
              if (entry.relativePath.endsWith("/")) entry.relativePath else "${entry.relativePath}/"
            if (!seenPaths.add(dirPath)) continue
            zos.putNextEntry(ZipEntry(dirPath))
            zos.closeEntry()
          } else {
            val docUri = entry.documentUri ?: continue
            if (!seenPaths.add(entry.relativePath)) continue
            zos.putNextEntry(ZipEntry(entry.relativePath))
            resolver.openInputStream(docUri)?.use { input ->
              while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                zos.write(buffer, 0, read)
              }
            }
            zos.closeEntry()
            filesDone++
            if (filesDone == totalFiles || filesDone % 5 == 0) {
              onProgress("Compressing $zipFileName ($filesDone/$totalFiles)...", filesDone, totalFiles)
            }
          }
        }
      }

      onProgress("Renaming $zipFileName to $finalFileName...", totalFiles, totalFiles)

      val exportsDir = File(context.filesDir, "exports").apply { mkdirs() }
      val localShareFile = uniqueLocalFile(exportsDir, finalFileName)
      if (!tempZipFile.renameTo(localShareFile)) {
        tempZipFile.copyTo(localShareFile, overwrite = true)
        tempZipFile.delete()
      }

      val shareUri =
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", localShareFile)

      val (displayLocation, destUri) =
        if (outputTreeUri != null) {
          writeZipAndRenameToSafFolder(
            outputTreeUri = outputTreeUri,
            sourceFile = localShareFile,
            zipFileName = zipFileName,
            finalFileName = finalFileName,
          )
        } else {
          writeZipAndRenameToDownloads(
            sourceFile = localShareFile,
            zipFileName = zipFileName,
            finalFileName = finalFileName,
          )
        }

      ExportedPack(
        id = UUID.randomUUID().toString(),
        fileName = destUri?.let { getFileDisplayName(it) } ?: finalFileName,
        displayLocation = displayLocation,
        shareUriString = shareUri.toString(),
        destinationUriString = destUri?.toString(),
        sizeBytes = localShareFile.length(),
        createdAtMillis = System.currentTimeMillis(),
        resourceFolderName = rp?.folderName,
        behaviorFolderName = bp?.folderName,
      )
    }

  private fun collectEntries(
    treeUri: Uri,
    rootDocId: String,
    rootFolderName: String,
  ): List<ArchiveEntry> {
    val entries = mutableListOf<ArchiveEntry>()
    val queue = ArrayDeque<Pair<String, String>>()
    queue.add(rootDocId to rootFolderName)

    while (queue.isNotEmpty()) {
      val (currentDocId, relativePrefix) = queue.removeFirst()
      val childUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, currentDocId)
      var hasChildren = false

      resolver
        .query(
          childUri,
          arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE,
          ),
          null,
          null,
          null,
        )
        ?.use { cursor ->
          val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
          val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
          val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
          val sizeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)

          while (cursor.moveToNext()) {
            hasChildren = true
            val docId = if (idIdx >= 0) cursor.getString(idIdx) else continue
            val name = if (nameIdx >= 0) cursor.getString(nameIdx) else continue
            val mime = if (mimeIdx >= 0) cursor.getString(mimeIdx) else ""
            val size = if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) cursor.getLong(sizeIdx) else 0L
            val childPath =
              if (relativePrefix.isEmpty()) name else "$relativePrefix/$name"

            if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
              queue.add(docId to childPath)
            } else {
              val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
              entries.add(
                ArchiveEntry(
                  relativePath = childPath,
                  documentUri = docUri,
                  isDirectory = false,
                  sizeBytes = size,
                )
              )
            }
          }
        }

      if (!hasChildren && relativePrefix.isNotEmpty()) {
        entries.add(
          ArchiveEntry(
            relativePath = relativePrefix,
            documentUri = null,
            isDirectory = true,
            sizeBytes = 0L,
          )
        )
      }
    }

    return entries
  }

  private fun writeZipAndRenameToSafFolder(
    outputTreeUri: Uri,
    sourceFile: File,
    zipFileName: String,
    finalFileName: String,
  ): Pair<String, Uri?> {
    val folderName = getTreeDisplayName(outputTreeUri)
    val parentDocUri =
      DocumentsContract.buildDocumentUriUsingTree(
        outputTreeUri,
        DocumentsContract.getTreeDocumentId(outputTreeUri),
      )

    // Create as .zip first, write compressed bytes, then rename to .mcpack
    val createdZipUri =
      DocumentsContract.createDocument(
        resolver,
        parentDocUri,
        "application/zip",
        zipFileName,
      )

    if (createdZipUri != null) {
      resolver.openOutputStream(createdZipUri)?.use { out ->
        FileInputStream(sourceFile).use { input -> input.copyTo(out) }
      }
      val renamedUri =
        try {
          DocumentsContract.renameDocument(resolver, createdZipUri, finalFileName) ?: createdZipUri
        } catch (_: Exception) {
          // Some SAF providers forbid renaming across MIME extensions; create final file directly
          try {
            DocumentsContract.deleteDocument(resolver, createdZipUri)
          } catch (_: Exception) {}
          val directUri =
            DocumentsContract.createDocument(
              resolver,
              parentDocUri,
              "application/octet-stream",
              finalFileName,
            )
          if (directUri != null) {
            resolver.openOutputStream(directUri)?.use { out ->
              FileInputStream(sourceFile).use { input -> input.copyTo(out) }
            }
          }
          directUri ?: createdZipUri
        }
      return folderName to renamedUri
    }

    return "App Storage" to null
  }

  private fun writeZipAndRenameToDownloads(
    sourceFile: File,
    zipFileName: String,
    finalFileName: String,
  ): Pair<String, Uri?> {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      val relativePath = "${Environment.DIRECTORY_DOWNLOADS}/PackPair"
      val initialValues =
        ContentValues().apply {
          put(MediaStore.Downloads.DISPLAY_NAME, zipFileName)
          put(MediaStore.Downloads.MIME_TYPE, "application/zip")
          put(MediaStore.Downloads.RELATIVE_PATH, relativePath)
          put(MediaStore.Downloads.IS_PENDING, 1)
        }

      val itemUri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, initialValues)
      if (itemUri != null) {
        resolver.openOutputStream(itemUri)?.use { out ->
          FileInputStream(sourceFile).use { input -> input.copyTo(out) }
        }
        val renameValues =
          ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, finalFileName)
            put(MediaStore.Downloads.MIME_TYPE, "application/octet-stream")
            put(MediaStore.Downloads.IS_PENDING, 0)
          }
        try {
          resolver.update(itemUri, renameValues, null, null)
        } catch (_: Exception) {
          resolver.update(
            itemUri,
            ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) },
            null,
            null,
          )
        }
        return "Downloads/PackPair" to itemUri
      }
    }

    return "App Exports" to null
  }

  private fun getFileDisplayName(uri: Uri): String? {
    return try {
      resolver
        .query(uri, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)
        ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
    } catch (_: Exception) {
      null
    }
  }

  private fun uniqueLocalFile(dir: File, fileName: String): File {
    val candidate = File(dir, fileName)
    if (!candidate.exists()) return candidate
    val dotIdx = fileName.lastIndexOf('.')
    val base = if (dotIdx > 0) fileName.substring(0, dotIdx) else fileName
    val ext = if (dotIdx > 0) fileName.substring(dotIdx) else ""
    var counter = 1
    while (true) {
      val next = File(dir, "${base}_$counter$ext")
      if (!next.exists()) return next
      counter++
    }
  }

  companion object {
    fun sanitizeFileName(raw: String): String {
      return raw
        .trim()
        .replace(Regex("[\\\\/:*?\"<>|]"), "_")
        .replace(Regex("\\s+"), " ")
        .trim('.')
        .ifBlank { "MinecraftAddon" }
    }
  }
}
