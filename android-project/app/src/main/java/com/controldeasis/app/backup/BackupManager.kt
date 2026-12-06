package com.controldeasis.app.backup

import android.content.Context
import android.net.Uri
import android.os.Build
import androidx.room.withTransaction
import com.controldeasis.app.data.local.*
import com.controldeasis.app.storage.IdPhotoStorageManager
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

@Serializable
data class BackupManifest(
    val appName: String = "Control de Asistencia",
    val schemaVersion: Int = 1,
    val deviceLabel: String = "${Build.MANUFACTURER} ${Build.MODEL}".trim().ifBlank { "Dispositivo Android" },
    val exportedAt: Long,
    val eventsCount: Int,
    val peopleCount: Int,
    val attendancesCount: Int,
    val historyCount: Int,
    val checksumSha256: String,
    val idPhotosCount: Int = 0
)

@Serializable
data class BackupBody(
    val events: List<EventEntity>,
    val people: List<PersonEntity>,
    val attendances: List<AttendanceEntity>,
    val history: List<AttendanceHistoryEntity>,
    val settings: AppSettingsEntity,
    val idPhotoFiles: Map<String, String> = emptyMap()
)

data class BackupPreview(
    val validIntegrity: Boolean,
    val errorMessage: String? = null,
    val manifest: BackupManifest? = null,
    val body: BackupBody? = null,
    val duplicatePeopleCount: Int = 0,
    val duplicateEventsCount: Int = 0,
    val extractedPhotos: Map<String, File> = emptyMap(),
    val photosAvailableCount: Int = 0
)

enum class RestoreMode {
    MERGE_SKIP_DUPLICATES,
    MERGE_UPDATE,
    REPLACE_ALL
}

object BackupManager {
    private val json = Json { prettyPrint = true; ignoreUnknownKeys = true }
    private const val STAGING_PHOTOS_DIR = "restore_photos_tmp"

    private fun sha256(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun clearStagingPhotos(context: Context) {
        runCatching {
            File(context.cacheDir, STAGING_PHOTOS_DIR).deleteRecursively()
        }
    }

    suspend fun exportFullBackupZip(context: Context, db: AppDatabase): File {
        val people = db.personDao().getAllPeople()
        val photoEntries = mutableListOf<Pair<String, ByteArray>>()
        val idPhotoFiles = mutableMapOf<String, String>()

        for (person in people) {
            if (person.idPhotoUri.isNotBlank()) {
                val bytes = IdPhotoStorageManager.readPhotoBytes(context, person.idPhotoUri)
                if (bytes != null && bytes.isNotEmpty()) {
                    val safeId = person.id.replace(Regex("[^a-zA-Z0-9_-]"), "_")
                    val entryPath = "photos/${safeId}.jpg"
                    idPhotoFiles[person.id] = entryPath
                    photoEntries.add(entryPath to bytes)
                }
            }
        }

        val body = BackupBody(
            events = db.eventDao().getAllEvents(),
            people = people,
            attendances = db.attendanceDao().getAllAttendances(),
            history = db.historyDao().getAllHistory(),
            settings = db.settingsDao().getSettings() ?: AppSettingsEntity(),
            idPhotoFiles = idPhotoFiles
        )
        val bodyJson = json.encodeToString(body)
        val manifest = BackupManifest(
            exportedAt = System.currentTimeMillis(),
            eventsCount = body.events.size,
            peopleCount = body.people.size,
            attendancesCount = body.attendances.size,
            historyCount = body.history.size,
            checksumSha256 = sha256(bodyJson),
            idPhotosCount = photoEntries.size
        )

        val outDir = File(context.filesDir, "backups").apply { mkdirs() }
        val zipFile = File(outDir, "Respaldo_Control_Asistencia_${manifest.exportedAt}.zip")

        ZipOutputStream(FileOutputStream(zipFile)).use { zos ->
            zos.putNextEntry(ZipEntry("manifest.json"))
            zos.write(json.encodeToString(manifest).toByteArray(Charsets.UTF_8))
            zos.closeEntry()

            zos.putNextEntry(ZipEntry("data.json"))
            zos.write(bodyJson.toByteArray(Charsets.UTF_8))
            zos.closeEntry()

            for ((entryPath, bytes) in photoEntries) {
                zos.putNextEntry(ZipEntry(entryPath))
                zos.write(bytes)
                zos.closeEntry()
            }
        }
        return zipFile
    }

    fun copyFileToUri(context: Context, sourceFile: File, targetUri: Uri): Boolean {
        return runCatching {
            context.contentResolver.openOutputStream(targetUri)?.use { out ->
                FileInputStream(sourceFile).use { input ->
                    input.copyTo(out)
                }
            } != null
        }.getOrDefault(false)
    }

    suspend fun inspectBackupUri(context: Context, uri: Uri, db: AppDatabase): BackupPreview {
        var manifestRaw: String? = null
        var dataRaw: String? = null
        clearStagingPhotos(context)
        val stagingDir = File(context.cacheDir, STAGING_PHOTOS_DIR).apply { mkdirs() }
        val extractedPhotos = mutableMapOf<String, File>()

        context.contentResolver.openInputStream(uri)?.use { input ->
            ZipInputStream(input).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    if (!entry.isDirectory) {
                        when {
                            entry.name == "manifest.json" -> {
                                manifestRaw = zis.readBytes().toString(Charsets.UTF_8)
                            }
                            entry.name == "data.json" -> {
                                dataRaw = zis.readBytes().toString(Charsets.UTF_8)
                            }
                            entry.name.startsWith("photos/") -> {
                                val safeFileName = File(entry.name).name
                                if (safeFileName.isNotBlank() && !safeFileName.contains("..")) {
                                    val targetFile = File(stagingDir, safeFileName)
                                    FileOutputStream(targetFile).use { out ->
                                        zis.copyTo(out)
                                    }
                                    extractedPhotos["photos/$safeFileName"] = targetFile
                                }
                            }
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
        } ?: return BackupPreview(false, "No se pudo abrir el archivo ZIP seleccionado.")

        if (manifestRaw == null || dataRaw == null) {
            clearStagingPhotos(context)
            return BackupPreview(false, "El archivo ZIP no contiene un respaldo válido de Control de Asistencia.")
        }

        return runCatching {
            val manifest = json.decodeFromString<BackupManifest>(manifestRaw!!)
            val calculated = sha256(dataRaw!!)
            if (manifest.checksumSha256 != calculated) {
                clearStagingPhotos(context)
                return BackupPreview(false, "Error de integridad SHA-256: el respaldo está alterado o corrupto.")
            }
            val body = json.decodeFromString<BackupBody>(dataRaw!!)
            val existingPeople = db.personDao().getAllPeople().map { it.normalizedName }.toSet()
            val existingEvents = db.eventDao().getAllEvents().map { it.id }.toSet()
            val photosAvailable = body.people.count { p ->
                val entryPath = body.idPhotoFiles[p.id]
                entryPath != null && extractedPhotos.containsKey(entryPath)
            }

            BackupPreview(
                validIntegrity = true,
                manifest = manifest,
                body = body,
                duplicatePeopleCount = body.people.count { it.normalizedName in existingPeople },
                duplicateEventsCount = body.events.count { it.id in existingEvents },
                extractedPhotos = extractedPhotos,
                photosAvailableCount = photosAvailable
            )
        }.getOrElse {
            clearStagingPhotos(context)
            BackupPreview(false, "Error al leer los datos del respaldo: ${it.message}")
        }
    }

    suspend fun restoreTransactional(
        context: Context,
        db: AppDatabase,
        preview: BackupPreview,
        mode: RestoreMode
    ): Int {
        val body = preview.body ?: return 0
        val extractedPhotos = preview.extractedPhotos
        var restoredPhotosCount = 0

        fun resolveRestoredUri(person: PersonEntity, existingLocalUri: String? = null): String {
            val entryPath = body.idPhotoFiles[person.id]
            val tempFile = entryPath?.let { extractedPhotos[it] }?.takeIf { it.exists() && it.length() > 0 }
            if (tempFile != null) {
                val savedUri = IdPhotoStorageManager
                    .savePhotoFileToRegistroPersonal(context, tempFile, person.fullName)
                    .getOrNull()
                if (!savedUri.isNullOrBlank()) {
                    restoredPhotosCount++
                    return savedUri
                }
            }
            if (!existingLocalUri.isNullOrBlank() && IdPhotoStorageManager.canReadUri(context, existingLocalUri)) {
                return existingLocalUri
            }
            if (person.idPhotoUri.isNotBlank() && IdPhotoStorageManager.canReadUri(context, person.idPhotoUri)) {
                return person.idPhotoUri
            }
            return ""
        }

        when (mode) {
            RestoreMode.REPLACE_ALL -> {
                val resolvedPeople = body.people.map { p ->
                    p.copy(idPhotoUri = resolveRestoredUri(p))
                }
                db.withTransaction {
                    db.historyDao().clearAll()
                    db.attendanceDao().clearAll()
                    db.eventDao().clearAll()
                    db.personDao().clearAll()

                    db.personDao().upsertAll(resolvedPeople)
                    db.eventDao().upsertAll(body.events)
                    db.attendanceDao().upsertAll(body.attendances)
                    db.historyDao().upsertAll(body.history)
                    db.settingsDao().upsert(body.settings)
                }
            }

            RestoreMode.MERGE_UPDATE -> {
                val existingPeopleByNorm = db.personDao().getAllPeople().associateBy { it.normalizedName }
                val personIdMap = mutableMapOf<String, String>()
                val peopleToUpsert = mutableListOf<PersonEntity>()

                for (p in body.people) {
                    val existing = existingPeopleByNorm[p.normalizedName]
                    val targetId = existing?.id ?: p.id
                    personIdMap[p.id] = targetId
                    val linkedPhotoUri = resolveRestoredUri(p, existing?.idPhotoUri)
                    peopleToUpsert.add(p.copy(id = targetId, idPhotoUri = linkedPhotoUri))
                }
                val mappedAttendances = body.attendances.map { att ->
                    att.copy(personId = personIdMap[att.personId] ?: att.personId)
                }
                val mappedHistory = body.history.map { h ->
                    h.copy(personId = personIdMap[h.personId] ?: h.personId)
                }

                db.withTransaction {
                    db.personDao().upsertAll(peopleToUpsert)
                    db.eventDao().upsertAll(body.events)
                    db.attendanceDao().upsertAll(mappedAttendances)
                    db.historyDao().upsertAll(mappedHistory)
                }
            }

            RestoreMode.MERGE_SKIP_DUPLICATES -> {
                val existingPeople = db.personDao().getAllPeople().associateBy { it.normalizedName }
                val personIdMap = mutableMapOf<String, String>()
                val newPeople = mutableListOf<PersonEntity>()
                val existingPeopleToLinkPhoto = mutableListOf<PersonEntity>()

                for (p in body.people) {
                    val existing = existingPeople[p.normalizedName]
                    if (existing != null) {
                        personIdMap[p.id] = existing.id
                        // Si el registro actual no tiene foto legible y el respaldo sí trae su foto, enlazarla
                        if (!IdPhotoStorageManager.canReadUri(context, existing.idPhotoUri)) {
                            val entryPath = body.idPhotoFiles[p.id]
                            val tempFile = entryPath?.let { extractedPhotos[it] }?.takeIf { it.exists() && it.length() > 0 }
                            if (tempFile != null) {
                                val linkedUri = IdPhotoStorageManager
                                    .savePhotoFileToRegistroPersonal(context, tempFile, existing.fullName)
                                    .getOrNull()
                                if (!linkedUri.isNullOrBlank()) {
                                    restoredPhotosCount++
                                    existingPeopleToLinkPhoto.add(existing.copy(idPhotoUri = linkedUri))
                                }
                            }
                        }
                    } else {
                        personIdMap[p.id] = p.id
                        newPeople.add(p.copy(idPhotoUri = resolveRestoredUri(p)))
                    }
                }

                val existingEventIds = db.eventDao().getAllEvents().map { it.id }.toSet()
                val newEvents = body.events.filter { it.id !in existingEventIds }

                val existingAttKeys = db.attendanceDao().getAllAttendances()
                    .map { "${it.eventId}_${it.personId}" }
                    .toSet()
                val existingAttIds = db.attendanceDao().getAllAttendances().map { it.id }.toSet()
                val newAttendances = body.attendances.map { att ->
                    att.copy(personId = personIdMap[att.personId] ?: att.personId)
                }.filter { att ->
                    att.id !in existingAttIds && "${att.eventId}_${att.personId}" !in existingAttKeys
                }

                val existingHistIds = db.historyDao().getAllHistory().map { it.id }.toSet()
                val newHist = body.history.map { h ->
                    h.copy(personId = personIdMap[h.personId] ?: h.personId)
                }.filter { it.id !in existingHistIds }

                db.withTransaction {
                    db.personDao().upsertAll(newPeople + existingPeopleToLinkPhoto)
                    db.eventDao().upsertAll(newEvents)
                    db.attendanceDao().upsertAll(newAttendances)
                    db.historyDao().upsertAll(newHist)
                }
            }
        }

        clearStagingPhotos(context)
        return restoredPhotosCount
    }
}
