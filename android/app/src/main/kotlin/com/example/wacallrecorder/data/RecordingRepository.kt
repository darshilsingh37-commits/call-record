package com.example.wacallrecorder.data

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import com.example.wacallrecorder.model.RecorderRuntimeState
import com.example.wacallrecorder.model.RecordingItem
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext

object RecorderStateHolder {
  private val _state = MutableStateFlow(RecorderRuntimeState())
  val state: StateFlow<RecorderRuntimeState> = _state.asStateFlow()

  private val _recordingsVersion = MutableStateFlow(0L)
  val recordingsVersion: StateFlow<Long> = _recordingsVersion.asStateFlow()

  fun update(transform: (RecorderRuntimeState) -> RecorderRuntimeState) {
    _state.update(transform)
  }

  fun logEvent(message: String) {
    val time = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
    _state.update { current ->
      val updated = (listOf("$time • $message") + current.recentEvents).take(8)
      current.copy(recentEvents = updated)
    }
  }

  fun notifyRecordingsChanged() {
    _recordingsVersion.update { it + 1L }
  }
}

class RecordingRepository(context: Context) {
  private val appContext = context.applicationContext
  private val resolver = appContext.contentResolver

  fun createTempRecordingFile(): File =
    File(appContext.cacheDir, "rec_tmp_${System.currentTimeMillis()}.m4a")

  /**
   * Exports a finished local .m4a temp file cleanly into the user-selected SAF folder
   * or MediaStore Downloads/Call Record, then deletes the temp file.
   */
  fun exportTempRecording(
    tempFile: File,
    callerLabel: String,
    customTreeUriString: String?,
  ): Uri? {
    if (!tempFile.exists() || tempFile.length() < 1024L) {
      runCatching { tempFile.delete() }
      return null
    }

    val fileName = buildFileName(callerLabel)
    val savedUri =
      if (!customTreeUriString.isNullOrBlank()) {
        val treeUri = runCatching { Uri.parse(customTreeUriString) }.getOrNull()
        treeUri?.let { copyToTreeUri(tempFile, it, fileName) }
          ?: copyToDownloadsMediaStore(tempFile, fileName)
      } else {
        copyToDownloadsMediaStore(tempFile, fileName)
      }

    runCatching { tempFile.delete() }
    return savedUri
  }

  private fun copyToTreeUri(source: File, treeUri: Uri, fileName: String): Uri? {
    return try {
      val parentDocUri =
        DocumentsContract.buildDocumentUriUsingTree(
          treeUri,
          DocumentsContract.getTreeDocumentId(treeUri),
        )
      val docUri =
        DocumentsContract.createDocument(resolver, parentDocUri, "audio/mp4", fileName)
          ?: return null
      resolver.openOutputStream(docUri)?.use { out ->
        source.inputStream().use { input -> input.copyTo(out) }
      } ?: return null
      docUri
    } catch (_: Exception) {
      null
    }
  }

  private fun copyToDownloadsMediaStore(source: File, fileName: String): Uri? {
    return try {
      val values =
        ContentValues().apply {
          put(MediaStore.Downloads.DISPLAY_NAME, fileName)
          put(MediaStore.Downloads.MIME_TYPE, "audio/mp4")
          put(MediaStore.Downloads.RELATIVE_PATH, DEFAULT_RELATIVE_PATH)
          put(MediaStore.Downloads.IS_PENDING, 1)
        }
      val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return null
      resolver.openOutputStream(uri)?.use { out ->
        source.inputStream().use { input -> input.copyTo(out) }
      }
      val doneValues = ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }
      resolver.update(uri, doneValues, null, null)
      uri
    } catch (_: Exception) {
      null
    }
  }

  suspend fun loadRecordings(customTreeUriString: String?): List<RecordingItem> =
    withContext(Dispatchers.IO) {
      val items = mutableListOf<RecordingItem>()
      if (!customTreeUriString.isNullOrBlank()) {
        val treeUri = runCatching { Uri.parse(customTreeUriString) }.getOrNull()
        if (treeUri != null) {
          items += queryTreeRecordings(treeUri)
        }
      } else {
        items += queryMediaStoreRecordings()
      }
      items.sortedByDescending { it.createdAtMs }
    }

  private fun queryTreeRecordings(treeUri: Uri): List<RecordingItem> {
    val results = mutableListOf<RecordingItem>()
    val childrenUri =
      try {
        DocumentsContract.buildChildDocumentsUriUsingTree(
          treeUri,
          DocumentsContract.getTreeDocumentId(treeUri),
        )
      } catch (_: Exception) {
        return emptyList()
      }

    val projection =
      arrayOf(
        DocumentsContract.Document.COLUMN_DOCUMENT_ID,
        DocumentsContract.Document.COLUMN_DISPLAY_NAME,
        DocumentsContract.Document.COLUMN_LAST_MODIFIED,
        DocumentsContract.Document.COLUMN_SIZE,
        DocumentsContract.Document.COLUMN_MIME_TYPE,
      )

    runCatching {
      resolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
        val idCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
        val nameCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
        val modCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
        val sizeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
        val mimeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)

        while (cursor.moveToNext()) {
          val docId = cursor.getString(idCol) ?: continue
          val name = cursor.getString(nameCol) ?: continue
          val mime = if (mimeCol >= 0) cursor.getString(mimeCol).orEmpty() else ""
          if (!isAudioRecordingName(name, mime)) continue
          val size = if (sizeCol >= 0) cursor.getLong(sizeCol) else 0L
          if (size <= 0L) continue
          val modified = if (modCol >= 0) cursor.getLong(modCol) else 0L
          val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
          results +=
            RecordingItem(
              uriString = docUri.toString(),
              fileName = name,
              displayName = formatDisplayName(name.substringBeforeLast('.')),
              createdAtMs = modified,
              durationMs = readDurationMs(docUri),
              sizeBytes = size,
              isTreeDocument = true,
            )
        }
      }
    }
    return results
  }

  private fun queryMediaStoreRecordings(): List<RecordingItem> {
    val results = mutableListOf<RecordingItem>()
    val projection =
      arrayOf(
        MediaStore.Downloads._ID,
        MediaStore.Downloads.DISPLAY_NAME,
        MediaStore.Downloads.DATE_MODIFIED,
        MediaStore.Downloads.SIZE,
        MediaStore.Downloads.MIME_TYPE,
        MediaStore.Downloads.RELATIVE_PATH,
      )
    val selection = "${MediaStore.Downloads.RELATIVE_PATH} LIKE ?"
    val selectionArgs = arrayOf("%Call Record%")

    runCatching {
      resolver.query(
        MediaStore.Downloads.EXTERNAL_CONTENT_URI,
        projection,
        selection,
        selectionArgs,
        "${MediaStore.Downloads.DATE_MODIFIED} DESC",
      )?.use { cursor ->
        val idCol = cursor.getColumnIndex(MediaStore.Downloads._ID)
        val nameCol = cursor.getColumnIndex(MediaStore.Downloads.DISPLAY_NAME)
        val modCol = cursor.getColumnIndex(MediaStore.Downloads.DATE_MODIFIED)
        val sizeCol = cursor.getColumnIndex(MediaStore.Downloads.SIZE)
        val mimeCol = cursor.getColumnIndex(MediaStore.Downloads.MIME_TYPE)

        while (cursor.moveToNext()) {
          val id = cursor.getLong(idCol)
          val name = cursor.getString(nameCol) ?: continue
          val mime = if (mimeCol >= 0) cursor.getString(mimeCol).orEmpty() else ""
          if (!isAudioRecordingName(name, mime)) continue
          val size = if (sizeCol >= 0) cursor.getLong(sizeCol) else 0L
          if (size <= 0L) continue
          val modifiedMs = (if (modCol >= 0) cursor.getLong(modCol) else 0L) * 1000L
          val contentUri = ContentUris.withAppendedId(MediaStore.Downloads.EXTERNAL_CONTENT_URI, id)
          results +=
            RecordingItem(
              uriString = contentUri.toString(),
              fileName = name,
              displayName = formatDisplayName(name.substringBeforeLast('.')),
              createdAtMs = modifiedMs,
              durationMs = readDurationMs(contentUri),
              sizeBytes = size,
              isTreeDocument = false,
            )
        }
      }
    }
    return results
  }

  suspend fun renameRecording(item: RecordingItem, newDisplayName: String): Boolean =
    withContext(Dispatchers.IO) {
      val sanitized = sanitizeForFilename(newDisplayName)
      if (sanitized.isBlank()) return@withContext false
      val ext = item.fileName.substringAfterLast('.', "m4a")
      val newFileName = "$sanitized.$ext"
      val uri = Uri.parse(item.uriString)
      val ok =
        try {
          if (item.isTreeDocument) {
            DocumentsContract.renameDocument(resolver, uri, newFileName) != null
          } else {
            val values = ContentValues().apply { put(MediaStore.Downloads.DISPLAY_NAME, newFileName) }
            resolver.update(uri, values, null, null) > 0
          }
        } catch (_: Exception) {
          false
        }
      if (ok) RecorderStateHolder.notifyRecordingsChanged()
      ok
    }

  suspend fun deleteRecording(item: RecordingItem): Boolean =
    withContext(Dispatchers.IO) {
      val uri = Uri.parse(item.uriString)
      val ok =
        try {
          if (item.isTreeDocument) {
            DocumentsContract.deleteDocument(resolver, uri)
          } else {
            resolver.delete(uri, null, null) > 0
          }
        } catch (_: Exception) {
          false
        }
      if (ok) RecorderStateHolder.notifyRecordingsChanged()
      ok
    }

  private fun readDurationMs(uri: Uri): Long {
    val retriever = MediaMetadataRetriever()
    return try {
      retriever.setDataSource(appContext, uri)
      retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
    } catch (_: Exception) {
      0L
    } finally {
      runCatching { retriever.release() }
    }
  }

  private fun isAudioRecordingName(name: String, mime: String): Boolean {
    val ext = name.substringAfterLast('.', "").lowercase(Locale.US)
    return ext in setOf("m4a", "mp4", "aac", "3gp", "wav") || mime.startsWith("audio/")
  }

  companion object {
    val DEFAULT_RELATIVE_PATH: String = "${Environment.DIRECTORY_DOWNLOADS}/Call Record"

    fun buildFileName(callerLabel: String): String {
      val safeCaller = sanitizeForFilename(callerLabel)
      val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
      return if (safeCaller.isBlank()) {
        "Call_${timestamp}_made_by_darshil.m4a"
      } else {
        "${safeCaller}_${timestamp}_made_by_darshil.m4a"
      }
    }

    fun sanitizeForFilename(raw: String): String =
      raw.trim()
        .replace(Regex("[^a-zA-Z0-9._ -]"), "")
        .replace(Regex("\\s+"), "_")
        .take(40)
        .trim('_', '.')

    fun formatDisplayName(fileNameWithoutExt: String): String =
      fileNameWithoutExt
        .removeSuffix("_made_by_darshil")
        .replace('_', ' ')
        .trim()
  }
}
