package com.example.data.security

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.data.local.ObsidianDatabase
import com.example.data.prefs.VaultSettingsState
import com.example.domain.CsvImportPreview
import com.example.domain.CsvLedgerCodec
import com.example.domain.SetupConfigBackup
import com.example.domain.SetupConfigCodec
import com.example.domain.VaultSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

sealed class BackupResult {
  data class Success(val fileName: String, val sizeBytes: Long) : BackupResult()
  data class Failure(val message: String) : BackupResult()
}

sealed class RestoreResult {
  data class Success(val sizeBytes: Long, val fileName: String) : RestoreResult()
  data class Failure(val message: String) : RestoreResult()
}

sealed class CsvImportPreviewResult {
  data class Ready(val preview: CsvImportPreview) : CsvImportPreviewResult()
  data class Failure(val message: String) : CsvImportPreviewResult()
}

sealed class SetupConfigReadResult {
  data class Ready(val backup: SetupConfigBackup, val fileName: String) : SetupConfigReadResult()
  data class Failure(val message: String) : SetupConfigReadResult()
}

class CryptoBackupManager(private val context: Context) {

  companion object {
    private val MAGIC_HEADER = byteArrayOf('O'.code.toByte(), 'V'.code.toByte(), 'D'.code.toByte(), 'B'.code.toByte(), 2)
    private const val SALT_LENGTH = 16
    private const val IV_LENGTH = 12
    private const val GCM_TAG_BITS = 128
    private const val PBKDF2_ITERATIONS = 150_000
    private const val KEY_LENGTH_BITS = 256
    private val SQLITE_MAGIC = "SQLite format 3\u0000".toByteArray(Charsets.US_ASCII)
  }

  suspend fun exportEncryptedDatabase(
    targetUri: Uri,
    passphrase: String,
    database: ObsidianDatabase,
  ): BackupResult = withContext(Dispatchers.IO) {
    if (passphrase.length < 4) {
      return@withContext BackupResult.Failure("Passphrase must be at least 4 characters.")
    }
    try {
      database.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(TRUNCATE)").use { cursor ->
        cursor.moveToFirst()
      }

      val dbFile = context.getDatabasePath(ObsidianDatabase.DATABASE_NAME)
      if (!dbFile.exists()) {
        return@withContext BackupResult.Failure("Local database file not found.")
      }
      val rawDbBytes = dbFile.readBytes()

      val salt = ByteArray(SALT_LENGTH).also { SecureRandom().nextBytes(it) }
      val iv = ByteArray(IV_LENGTH).also { SecureRandom().nextBytes(it) }
      val key = deriveKey(passphrase, salt)

      val cipher = Cipher.getInstance("AES/GCM/NoPadding")
      cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
      cipher.updateAAD(MAGIC_HEADER)
      val cipherBytes = cipher.doFinal(rawDbBytes)

      val outputStream = openWritableStream(targetUri)
        ?: return@withContext BackupResult.Failure("Unable to open destination file in Drive/Storage.")

      outputStream.use { out ->
        out.write(MAGIC_HEADER)
        out.write(salt)
        out.write(iv)
        out.write(cipherBytes)
        out.flush()
      }

      val totalBytes = (MAGIC_HEADER.size + SALT_LENGTH + IV_LENGTH + cipherBytes.size).toLong()
      val name = resolveDisplayName(targetUri) ?: "Tracker_Backup.enc"
      BackupResult.Success(fileName = name, sizeBytes = totalBytes)
    } catch (e: Exception) {
      BackupResult.Failure(e.localizedMessage ?: "Failed to encrypt and save database.")
    }
  }

  suspend fun restoreEncryptedDatabase(
    sourceUri: Uri,
    passphrase: String,
    onBeforeSwapCloseDb: () -> Unit,
  ): RestoreResult = withContext(Dispatchers.IO) {
    if (passphrase.isEmpty()) {
      return@withContext RestoreResult.Failure("Enter your backup encryption passphrase.")
    }
    try {
      val inputStream = context.contentResolver.openInputStream(sourceUri)
        ?: return@withContext RestoreResult.Failure("Unable to read selected backup file.")

      val envelope = inputStream.use { it.readBytes() }
      val minSize = MAGIC_HEADER.size + SALT_LENGTH + IV_LENGTH + 32
      if (envelope.size < minSize) {
        return@withContext RestoreResult.Failure("Selected file is not a valid Tracker backup.")
      }

      val header = envelope.copyOfRange(0, MAGIC_HEADER.size)
      if (!header.contentEquals(MAGIC_HEADER)) {
        return@withContext RestoreResult.Failure("Unrecognized backup header. Select a .enc file exported by Tracker.")
      }

      val saltStart = MAGIC_HEADER.size
      val ivStart = saltStart + SALT_LENGTH
      val cipherStart = ivStart + IV_LENGTH

      val salt = envelope.copyOfRange(saltStart, ivStart)
      val iv = envelope.copyOfRange(ivStart, cipherStart)
      val cipherBytes = envelope.copyOfRange(cipherStart, envelope.size)

      val key = deriveKey(passphrase, salt)
      val cipher = Cipher.getInstance("AES/GCM/NoPadding")
      cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
      cipher.updateAAD(MAGIC_HEADER)

      val decryptedBytes = try {
        cipher.doFinal(cipherBytes)
      } catch (_: Exception) {
        return@withContext RestoreResult.Failure("Incorrect passphrase or corrupted encrypted backup.")
      }

      if (decryptedBytes.size < SQLITE_MAGIC.size ||
        !decryptedBytes.copyOfRange(0, SQLITE_MAGIC.size).contentEquals(SQLITE_MAGIC)
      ) {
        return@withContext RestoreResult.Failure("Decrypted payload is not a valid SQLite database.")
      }

      val dbFile = context.getDatabasePath(ObsidianDatabase.DATABASE_NAME)
      val parentDir = dbFile.parentFile ?: context.filesDir
      if (!parentDir.exists()) parentDir.mkdirs()

      val stagingFile = File(parentDir, "${ObsidianDatabase.DATABASE_NAME}.staging")
      stagingFile.writeBytes(decryptedBytes)

      onBeforeSwapCloseDb()

      File(parentDir, "${ObsidianDatabase.DATABASE_NAME}-wal").delete()
      File(parentDir, "${ObsidianDatabase.DATABASE_NAME}-shm").delete()
      if (dbFile.exists()) dbFile.delete()
      if (!stagingFile.renameTo(dbFile)) {
        dbFile.writeBytes(decryptedBytes)
        stagingFile.delete()
      }

      val fileName = resolveDisplayName(sourceUri) ?: "Tracker_Backup.enc"
      RestoreResult.Success(sizeBytes = decryptedBytes.size.toLong(), fileName = fileName)
    } catch (e: Exception) {
      RestoreResult.Failure(e.localizedMessage ?: "Restore failed unexpectedly.")
    }
  }

  suspend fun exportCsv(
    targetUri: Uri,
    snapshot: VaultSnapshot,
    fromMillis: Long? = null,
    toMillis: Long? = null,
  ): BackupResult = withContext(Dispatchers.IO) {
    try {
      val csvContent = buildCsvContent(snapshot, fromMillis, toMillis)
      val out = openWritableStream(targetUri)
        ?: return@withContext BackupResult.Failure("Unable to open destination CSV file.")
      out.use {
        it.write(csvContent.toByteArray(Charsets.UTF_8))
        it.flush()
      }
      val name = resolveDisplayName(targetUri) ?: "tracker-export.csv"
      BackupResult.Success(name, csvContent.length.toLong())
    } catch (e: Exception) {
      BackupResult.Failure(e.localizedMessage ?: "Failed to export CSV.")
    }
  }

  suspend fun exportSetupConfig(
    targetUri: Uri,
    snapshot: VaultSnapshot,
    settings: VaultSettingsState,
  ): BackupResult = withContext(Dispatchers.IO) {
    try {
      val jsonText = SetupConfigCodec.encode(snapshot, settings)
      val out = openWritableStream(targetUri)
        ?: return@withContext BackupResult.Failure("Unable to open destination setup config file.")
      out.use {
        it.write(jsonText.toByteArray(Charsets.UTF_8))
        it.flush()
      }
      val name = resolveDisplayName(targetUri) ?: "tracker-setup.json"
      BackupResult.Success(name, jsonText.length.toLong())
    } catch (e: Exception) {
      BackupResult.Failure(e.localizedMessage ?: "Failed to export setup configuration.")
    }
  }

  suspend fun readSetupConfig(sourceUri: Uri): SetupConfigReadResult = withContext(Dispatchers.IO) {
    try {
      val inputStream = context.contentResolver.openInputStream(sourceUri)
        ?: return@withContext SetupConfigReadResult.Failure("Unable to open selected setup config file.")
      val rawText = inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
      val parsed = SetupConfigCodec.decode(rawText)
        ?: return@withContext SetupConfigReadResult.Failure("Invalid setup configuration JSON file.")
      val fileName = resolveDisplayName(sourceUri) ?: "setup.json"
      SetupConfigReadResult.Ready(parsed, fileName)
    } catch (e: Exception) {
      SetupConfigReadResult.Failure(e.localizedMessage ?: "Failed to read setup configuration file.")
    }
  }

  suspend fun exportSampleCsv(targetUri: Uri, snapshot: VaultSnapshot): BackupResult = withContext(Dispatchers.IO) {
    try {
      val csvContent = CsvLedgerCodec.buildSampleCsv(snapshot)
      val out = openWritableStream(targetUri)
        ?: return@withContext BackupResult.Failure("Unable to open destination sample CSV file.")
      out.use {
        it.write(csvContent.toByteArray(Charsets.UTF_8))
        it.flush()
      }
      val name = resolveDisplayName(targetUri) ?: "tracker-sample-template.csv"
      BackupResult.Success(name, csvContent.length.toLong())
    } catch (e: Exception) {
      BackupResult.Failure(e.localizedMessage ?: "Failed to export sample CSV.")
    }
  }

  private fun openWritableStream(uri: Uri) = runCatching {
    context.contentResolver.openOutputStream(uri, "wt")
  }.getOrNull() ?: runCatching {
    context.contentResolver.openOutputStream(uri, "w")
  }.getOrNull() ?: runCatching {
    context.contentResolver.openOutputStream(uri)
  }.getOrNull()

  fun buildCsvContent(
    snapshot: VaultSnapshot,
    fromMillis: Long? = null,
    toMillis: Long? = null,
  ): String = CsvLedgerCodec.buildCsv(snapshot, fromMillis, toMillis)

  suspend fun readCsvPreview(sourceUri: Uri, snapshot: VaultSnapshot): CsvImportPreviewResult =
    withContext(Dispatchers.IO) {
      try {
        val inputStream = context.contentResolver.openInputStream(sourceUri)
          ?: return@withContext CsvImportPreviewResult.Failure("Unable to open selected CSV file.")
        val rawText = inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        val fileName = resolveDisplayName(sourceUri) ?: "import.csv"
        val preview = CsvLedgerCodec.prepareImport(rawText, snapshot, fileName = fileName)
        CsvImportPreviewResult.Ready(preview)
      } catch (e: Exception) {
        CsvImportPreviewResult.Failure(e.localizedMessage ?: "Failed to read CSV file.")
      }
    }

  private fun deriveKey(passphrase: String, salt: ByteArray): SecretKeySpec {
    val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
    val spec = PBEKeySpec(passphrase.toCharArray(), salt, PBKDF2_ITERATIONS, KEY_LENGTH_BITS)
    val secret = factory.generateSecret(spec)
    return SecretKeySpec(secret.encoded, "AES")
  }

  private fun resolveDisplayName(uri: Uri): String? {
    return runCatching {
      context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
        ?.use { cursor ->
          if (cursor.moveToFirst()) {
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0) cursor.getString(idx) else null
          } else null
        }
    }.getOrNull()
  }
}
