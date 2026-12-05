package com.controldeasis.app.data.repository

import androidx.room.withTransaction
import com.controldeasis.app.data.local.*
import com.controldeasis.app.domain.AttendanceDomain
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

class AttendanceRepository(private val db: AppDatabase) {

    fun observeEvents(): Flow<List<EventEntity>> = db.eventDao().observeAllEvents()
    fun observePeople(): Flow<List<PersonEntity>> = db.personDao().observeAllPeople()
    fun observeAttendances(): Flow<List<AttendanceEntity>> = db.attendanceDao().observeAllAttendances()
    fun observeHistory(): Flow<List<AttendanceHistoryEntity>> = db.historyDao().observeAllHistory()
    fun observeSettings(): Flow<AppSettingsEntity> =
        db.settingsDao().observeSettings().map { it ?: AppSettingsEntity() }

    suspend fun saveEvent(
        id: String?,
        name: String,
        description: String,
        date: String,
        time: String,
        location: String,
        notes: String
    ): Result<EventEntity> {
        if (name.isBlank()) return Result.failure(IllegalArgumentException("El nombre del evento es obligatorio."))
        if (date.isBlank()) return Result.failure(IllegalArgumentException("La fecha es obligatoria."))

        val now = System.currentTimeMillis()
        val existing = id?.let { db.eventDao().getById(it) }
        val entity = EventEntity(
            id = existing?.id ?: "evt_${UUID.randomUUID()}",
            name = name.trim(),
            description = description.trim(),
            date = date.trim(),
            time = time.trim(),
            location = location.trim(),
            notes = notes.trim(),
            createdAt = existing?.createdAt ?: now,
            updatedAt = now
        )
        db.eventDao().upsert(entity)
        return Result.success(entity)
    }

    suspend fun duplicateEvent(sourceEventId: String, copyParticipants: Boolean): Result<EventEntity> {
        val source = db.eventDao().getById(sourceEventId)
            ?: return Result.failure(IllegalStateException("Evento no encontrado."))
        val now = System.currentTimeMillis()
        val newEvent = source.copy(
            id = "evt_${UUID.randomUUID()}",
            name = "${source.name} (Copia)",
            createdAt = now,
            updatedAt = now
        )
        db.withTransaction {
            db.eventDao().upsert(newEvent)
            if (copyParticipants) {
                val participants = db.attendanceDao().getByEvent(sourceEventId)
                val copies = participants.map {
                    AttendanceEntity(
                        id = "att_${UUID.randomUUID()}",
                        eventId = newEvent.id,
                        personId = it.personId,
                        status = AttendanceStatus.PENDIENTE,
                        confirmedAt = null,
                        attendedAt = null,
                        updatedAt = now,
                        notes = it.notes
                    )
                }
                val histories = copies.map { copyAtt ->
                    AttendanceHistoryEntity(
                        id = "hist_${UUID.randomUUID()}",
                        eventId = newEvent.id,
                        personId = copyAtt.personId,
                        attendanceId = copyAtt.id,
                        previousStatus = null,
                        newStatus = AttendanceStatus.PENDIENTE,
                        actionLabel = "Copiado desde evento original",
                        timestamp = now
                    )
                }
                db.attendanceDao().upsertAll(copies)
                db.historyDao().upsertAll(histories)
            }
        }
        return Result.success(newEvent)
    }

    suspend fun deleteEvent(event: EventEntity) {
        db.eventDao().delete(event)
    }

    suspend fun savePerson(
        id: String?,
        fullName: String,
        employeeNumber: String,
        phone: String,
        department: String,
        notes: String,
        idPhotoUri: String = "",
        gender: String = "",
        height: String = "",
        shirtSize: String = ""
    ): Result<PersonEntity> {
        val cleanName = fullName.trim().replace(Regex("\\s+"), " ")
        if (cleanName.isBlank()) {
            return Result.failure(IllegalArgumentException("El nombre completo es obligatorio."))
        }
        val normName = AttendanceDomain.normalizeName(cleanName)
        val normEmp = AttendanceDomain.normalizeEmployeeNumber(employeeNumber)

        val existingByName = db.personDao().findByNormalizedName(normName)
        if (existingByName != null && existingByName.id != id) {
            return Result.failure(IllegalStateException("Ya existe una persona registrada con ese nombre."))
        }
        if (normEmp.isNotEmpty()) {
            val existingByEmp = db.personDao().findByEmployeeNumber(normEmp)
            if (existingByEmp != null && existingByEmp.id != id) {
                return Result.failure(IllegalStateException("El número de empleado $normEmp ya está asignado."))
            }
        }

        val now = System.currentTimeMillis()
        val existingPerson = id?.let { db.personDao().getAllPeople().firstOrNull { p -> p.id == it } }
        val entity = PersonEntity(
            id = id ?: "per_${UUID.randomUUID()}",
            fullName = cleanName,
            normalizedName = normName,
            employeeNumber = normEmp,
            phone = phone.trim(),
            department = department.trim(),
            notes = notes.trim(),
            createdAt = existingPerson?.createdAt ?: now,
            updatedAt = now,
            idPhotoUri = idPhotoUri.trim(),
            gender = gender.trim(),
            height = height.trim(),
            shirtSize = shirtSize.trim().uppercase()
        )

        if (id == null) db.personDao().insert(entity) else db.personDao().update(entity)
        return Result.success(entity)
    }

    suspend fun deletePerson(person: PersonEntity) {
        db.personDao().delete(person)
    }

    suspend fun addPeopleToEvent(eventId: String, personIds: List<String>) {
        val now = System.currentTimeMillis()
        val existingIds = db.attendanceDao().getByEvent(eventId).map { it.personId }.toSet()
        val toAdd = personIds.filter { it !in existingIds }.map { pid ->
            AttendanceEntity(
                id = "att_${UUID.randomUUID()}",
                eventId = eventId,
                personId = pid,
                status = AttendanceStatus.PENDIENTE,
                confirmedAt = null,
                attendedAt = null,
                updatedAt = now
            )
        }
        if (toAdd.isEmpty()) return
        val histories = toAdd.map { att ->
            AttendanceHistoryEntity(
                id = "hist_${UUID.randomUUID()}",
                eventId = eventId,
                personId = att.personId,
                attendanceId = att.id,
                previousStatus = null,
                newStatus = AttendanceStatus.PENDIENTE,
                actionLabel = "Inscripción al evento",
                timestamp = now
            )
        }
        db.withTransaction {
            db.attendanceDao().upsertAll(toAdd)
            db.historyDao().upsertAll(histories)
        }
    }

    suspend fun removeAttendanceRecord(attendanceId: String) {
        db.attendanceDao().deleteById(attendanceId)
    }

    suspend fun transitionAttendance(
        attendanceId: String,
        targetStatus: AttendanceStatus,
        actionLabel: String,
        note: String? = null
    ) {
        val current = db.attendanceDao().getById(attendanceId) ?: return
        val now = System.currentTimeMillis()

        val confirmedAt = when (targetStatus) {
            AttendanceStatus.CONFIRMADO -> now
            AttendanceStatus.PENDIENTE -> null
            else -> current.confirmedAt
        }
        val attendedAt = when (targetStatus) {
            AttendanceStatus.ASISTIO -> now
            else -> null
        }

        val finalNote = note?.trim() ?: current.notes
        val updated = current.copy(
            status = targetStatus,
            confirmedAt = confirmedAt,
            attendedAt = attendedAt,
            updatedAt = now,
            notes = finalNote
        )
        val history = AttendanceHistoryEntity(
            id = "hist_${UUID.randomUUID()}",
            eventId = current.eventId,
            personId = current.personId,
            attendanceId = current.id,
            previousStatus = current.status,
            newStatus = targetStatus,
            actionLabel = actionLabel,
            timestamp = now,
            note = note?.trim() ?: ""
        )
        db.withTransaction {
            db.attendanceDao().upsert(updated)
            db.historyDao().insert(history)
        }
    }

    suspend fun revertAttendance(attendanceId: String): Boolean {
        val current = db.attendanceDao().getById(attendanceId) ?: return false
        val latest = db.historyDao().getLatestForAttendance(attendanceId) ?: return false
        val prevStatus = latest.previousStatus ?: return false
        val now = System.currentTimeMillis()

        val updated = current.copy(
            status = prevStatus,
            confirmedAt = if (prevStatus == AttendanceStatus.PENDIENTE) null else current.confirmedAt,
            attendedAt = if (prevStatus == AttendanceStatus.ASISTIO) current.attendedAt else null,
            updatedAt = now
        )
        val history = AttendanceHistoryEntity(
            id = "hist_${UUID.randomUUID()}",
            eventId = current.eventId,
            personId = current.personId,
            attendanceId = current.id,
            previousStatus = current.status,
            newStatus = prevStatus,
            actionLabel = "Operación revertida",
            timestamp = now
        )
        db.withTransaction {
            db.attendanceDao().upsert(updated)
            db.historyDao().insert(history)
        }
        return true
    }

    suspend fun saveSettings(commercialName: String, organizationName: String, logoBase64: String?) {
        db.settingsDao().upsert(
            AppSettingsEntity(
                commercialName = commercialName.ifBlank { "Control de Asistencia" },
                organizationName = organizationName.ifBlank { "Mi Organización" },
                logoBase64 = logoBase64,
                updatedAt = System.currentTimeMillis()
            )
        )
    }
}
