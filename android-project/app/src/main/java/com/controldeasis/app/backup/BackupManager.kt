package com.controldeasis.app.backup

import android.content.Context
import android.net.Uri
import android.os.Build
import androidx.room.withTransaction
import com.controldeasis.app.data.local.*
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
    val checksumSha256: String
)

@Serializable
data class BackupBody(
    val events: List<EventEntity>,
    val people: List<PersonEntity>,
    val attendances: List<AttendanceEntity>,
    val history: List<AttendanceHistoryEntity>,
    val settings: AppSettingsEntity
)

data class BackupPreview(
    val validIntegrity: Boolean,
    val errorMessage: String? = null,
    val manifest: BackupManifest? = null,
    val body: BackupBody? = null,
    val duplicatePeopleCount: Int = 0,
    val duplicateEventsCount: Int = 0
)

enum class RestoreMode {
    MERGE_SKIP_DUPLICATES,
    MERGE_UPDATE,
    REPLACE_ALL
}

object BackupManager {
    private val json = Json { prettyPrint = true; ignoreUnknownKeys = true }

    private fun sha256(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    suspend fun exportFullBackupZip(context: Context, db: AppDatabase): File {
        val body = BackupBody(
            events = db.eventDao().getAllEvents(),
            people = db.personDao().getAllPeople(),
            attendances = db.attendanceDao().getAllAttendances(),
            history = db.historyDao().getAllHistory(),
            settings = db.settingsDao().getSettings() ?: AppSettingsEntity()
        )
        val bodyJson = json.encodeToString(body)
        val manifest = BackupManifest(
            exportedAt = System.currentTimeMillis(),
            eventsCount = body.events.size,
            peopleCount = body.people.size,
            attendancesCount = body.attendances.size,
            historyCount = body.history.size,
            checksumSha256 = sha256(bodyJson)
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

        context.contentResolver.openInputStream(uri)?.use { input ->
            ZipInputStream(input).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    when (entry.name) {
                        "manifest.json" -> manifestRaw = zis.readBytes().toString(Charsets.UTF_8)
                        "data.json" -> dataRaw = zis.readBytes().toString(Charsets.UTF_8)
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
        } ?: return BackupPreview(false, "No se pudo abrir el archivo ZIP seleccionado.")

        if (manifestRaw == null || dataRaw == null) {
            return BackupPreview(false, "El archivo ZIP no contiene un respaldo válido de Control de Asistencia.")
        }

        return runCatching {
            val manifest = json.decodeFromString<BackupManifest>(manifestRaw!!)
            val calculated = sha256(dataRaw!!)
            if (manifest.checksumSha256 != calculated) {
                return BackupPreview(false, "Error de integridad SHA-256: el respaldo está alterado o corrupto.")
            }
            val body = json.decodeFromString<BackupBody>(dataRaw!!)
            val existingPeople = db.personDao().getAllPeople().map { it.normalizedName }.toSet()
            val existingEvents = db.eventDao().getAllEvents().map { it.id }.toSet()

            BackupPreview(
                validIntegrity = true,
                manifest = manifest,
                body = body,
                duplicatePeopleCount = body.people.count { it.normalizedName in existingPeople },
                duplicateEventsCount = body.events.count { it.id in existingEvents }
            )
        }.getOrElse {
            BackupPreview(false, "Error al leer los datos del respaldo: ${it.message}")
        }
    }

    suspend fun restoreTransactional(db: AppDatabase, body: BackupBody, mode: RestoreMode) {
        db.withTransaction {
            when (mode) {
                RestoreMode.REPLACE_ALL -> {
                    db.historyDao().clearAll()
                    db.attendanceDao().clearAll()
                    db.eventDao().clearAll()
                    db.personDao().clearAll()

                    db.personDao().upsertAll(body.people)
                    db.eventDao().upsertAll(body.events)
                    db.attendanceDao().upsertAll(body.attendances)
                    db.historyDao().upsertAll(body.history)
                    db.settingsDao().upsert(body.settings)
                }

                RestoreMode.MERGE_UPDATE -> {
                    val existingPeopleByNorm = db.personDao().getAllPeople().associateBy { it.normalizedName }
                    val personIdMap = mutableMapOf<String, String>()
                    val peopleToUpsert = mutableListOf<PersonEntity>()

                    for (p in body.people) {
                        val existing = existingPeopleByNorm[p.normalizedName]
                        if (existing != null) {
                            personIdMap[p.id] = existing.id
                            peopleToUpsert.add(p.copy(id = existing.id))
                        } else {
                            personIdMap[p.id] = p.id
                            peopleToUpsert.add(p)
                        }
                    }
                    db.personDao().upsertAll(peopleToUpsert)
                    db.eventDao().upsertAll(body.events)

                    val mappedAttendances = body.attendances.map { att ->
                        att.copy(personId = personIdMap[att.personId] ?: att.personId)
                    }
                    db.attendanceDao().upsertAll(mappedAttendances)

                    val mappedHistory = body.history.map { h ->
                        h.copy(personId = personIdMap[h.personId] ?: h.personId)
                    }
                    db.historyDao().upsertAll(mappedHistory)
                }

                RestoreMode.MERGE_SKIP_DUPLICATES -> {
                    val existingPeople = db.personDao().getAllPeople().associateBy { it.normalizedName }
                    val personIdMap = mutableMapOf<String, String>()
                    val newPeople = mutableListOf<PersonEntity>()
                    for (p in body.people) {
                        val existing = existingPeople[p.normalizedName]
                        if (existing != null) {
                            personIdMap[p.id] = existing.id
                        } else {
                            personIdMap[p.id] = p.id
                            newPeople.add(p)
                        }
                    }
                    db.personDao().upsertAll(newPeople)

                    val existingEventIds = db.eventDao().getAllEvents().map { it.id }.toSet()
                    val newEvents = body.events.filter { it.id !in existingEventIds }
                    db.eventDao().upsertAll(newEvents)

                    val existingAttKeys = db.attendanceDao().getAllAttendances()
                        .map { "${it.eventId}_${it.personId}" }
                        .toSet()
                    val existingAttIds = db.attendanceDao().getAllAttendances().map { it.id }.toSet()
                    val newAttendances = body.attendances.map { att ->
                        att.copy(personId = personIdMap[att.personId] ?: att.personId)
                    }.filter { att ->
                        att.id !in existingAttIds && "${att.eventId}_${att.personId}" !in existingAttKeys
                    }
                    db.attendanceDao().upsertAll(newAttendances)

                    val existingHistIds = db.historyDao().getAllHistory().map { it.id }.toSet()
                    val newHist = body.history.map { h ->
                        h.copy(personId = personIdMap[h.personId] ?: h.personId)
                    }.filter { it.id !in existingHistIds }
                    db.historyDao().upsertAll(newHist)
                }
            }
        }
    }
}
