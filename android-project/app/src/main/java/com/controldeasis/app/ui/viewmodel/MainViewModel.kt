package com.controldeasis.app.ui.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.controldeasis.app.backup.BackupManager
import com.controldeasis.app.backup.BackupPreview
import com.controldeasis.app.backup.RestoreMode
import com.controldeasis.app.data.local.*
import com.controldeasis.app.data.repository.AttendanceRepository
import com.controldeasis.app.export.ExcelExporter
import com.controldeasis.app.export.PdfExporter
import com.controldeasis.app.export.PdfOrientation
import com.controldeasis.app.share.ShareManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val db = AppDatabase.getInstance(application)
    private val repo = AttendanceRepository(db)

    val events: StateFlow<List<EventEntity>> =
        repo.observeEvents().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val people: StateFlow<List<PersonEntity>> =
        repo.observePeople().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val attendances: StateFlow<List<AttendanceEntity>> =
        repo.observeAttendances().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val history: StateFlow<List<AttendanceHistoryEntity>> =
        repo.observeHistory().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val settings: StateFlow<AppSettingsEntity> =
        repo.observeSettings().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppSettingsEntity())

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _backupPreview = MutableStateFlow<BackupPreview?>(null)
    val backupPreview: StateFlow<BackupPreview?> = _backupPreview.asStateFlow()

    fun clearStatus() { _statusMessage.value = null }
    fun clearBackupPreview() { _backupPreview.value = null }

    fun saveEvent(id: String?, name: String, desc: String, date: String, time: String, location: String, notes: String) {
        viewModelScope.launch {
            val res = repo.saveEvent(id, name, desc, date, time, location, notes)
            _statusMessage.value = res.fold(
                onSuccess = { "Evento \"${it.name}\" guardado." },
                onFailure = { it.message ?: "Error al guardar evento." }
            )
        }
    }

    fun duplicateEvent(eventId: String, copyParticipants: Boolean) {
        viewModelScope.launch {
            val res = repo.duplicateEvent(eventId, copyParticipants)
            _statusMessage.value = res.fold(
                onSuccess = { "Evento duplicado como \"${it.name}\"." },
                onFailure = { it.message ?: "Error al duplicar." }
            )
        }
    }

    fun deleteEvent(event: EventEntity) {
        viewModelScope.launch {
            repo.deleteEvent(event)
            _statusMessage.value = "Evento eliminado."
        }
    }

    fun savePerson(id: String?, fullName: String, emp: String, phone: String, dept: String, notes: String) {
        viewModelScope.launch {
            val res = repo.savePerson(id, fullName, emp, phone, dept, notes)
            _statusMessage.value = res.fold(
                onSuccess = { "\"${it.fullName}\" guardado sin duplicados." },
                onFailure = { it.message ?: "Registro duplicado o inválido." }
            )
        }
    }

    fun deletePerson(person: PersonEntity) {
        viewModelScope.launch {
            repo.deletePerson(person)
            _statusMessage.value = "Persona eliminada del directorio."
        }
    }

    fun addPeopleToEvent(eventId: String, personIds: List<String>) {
        viewModelScope.launch {
            repo.addPeopleToEvent(eventId, personIds)
            _statusMessage.value = "Participantes agregados."
        }
    }

    fun confirmAttendance(attendanceId: String) {
        viewModelScope.launch {
            repo.transitionAttendance(attendanceId, AttendanceStatus.CONFIRMADO, "Confirmación de asistencia")
        }
    }

    fun markEffectiveAttendance(attendanceId: String) {
        viewModelScope.launch {
            repo.transitionAttendance(attendanceId, AttendanceStatus.ASISTIO, "Registro de asistencia efectiva")
        }
    }

    fun markNoShow(attendanceId: String) {
        viewModelScope.launch {
            repo.transitionAttendance(attendanceId, AttendanceStatus.NO_ASISTIO, "No asistió")
        }
    }

    fun cancelParticipation(attendanceId: String) {
        viewModelScope.launch {
            repo.transitionAttendance(attendanceId, AttendanceStatus.CANCELADO, "Participación cancelada")
        }
    }

    fun revertOperation(attendanceId: String) {
        viewModelScope.launch {
            val ok = repo.revertAttendance(attendanceId)
            if (!ok) _statusMessage.value = "No hay operación previa que revertir."
        }
    }

    fun exportAndShareExcel(event: EventEntity, targetPackage: String? = null) {
        viewModelScope.launch {
            val ctx = getApplication<Application>()
            val eventAtts = attendances.value.filter { it.eventId == event.id }
            val peopleMap = people.value.associateBy { it.id }
            val eventHist = history.value.filter { it.eventId == event.id }
            val file = withContext(Dispatchers.IO) {
                ExcelExporter.exportEventToXlsx(ctx, event, eventAtts, peopleMap, eventHist, settings.value)
            }
            val text = ShareManager.buildSummaryText(event, eventAtts, settings.value)
            ShareManager.shareFileViaSharesheet(
                ctx, file, "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", text, targetPackage
            )
        }
    }

    fun exportAndSharePdf(event: EventEntity, orientation: PdfOrientation, targetPackage: String? = null) {
        viewModelScope.launch {
            val ctx = getApplication<Application>()
            val eventAtts = attendances.value.filter { it.eventId == event.id }
            val peopleMap = people.value.associateBy { it.id }
            val file = withContext(Dispatchers.IO) {
                PdfExporter.exportEventToPdf(ctx, event, eventAtts, peopleMap, settings.value, orientation)
            }
            val text = ShareManager.buildSummaryText(event, eventAtts, settings.value)
            ShareManager.shareFileViaSharesheet(ctx, file, "application/pdf", text, targetPackage)
        }
    }

    fun exportFullBackupAndShare() {
        viewModelScope.launch {
            val ctx = getApplication<Application>()
            val zipFile = withContext(Dispatchers.IO) { BackupManager.exportFullBackupZip(ctx, db) }
            ShareManager.shareFileViaSharesheet(
                ctx, zipFile, "application/zip",
                "Respaldo completo de ${settings.value.commercialName}"
            )
        }
    }

    fun inspectBackupZip(uri: Uri) {
        viewModelScope.launch {
            val ctx = getApplication<Application>()
            val preview = withContext(Dispatchers.IO) { BackupManager.inspectBackupUri(ctx, uri, db) }
            _backupPreview.value = preview
        }
    }

    fun confirmRestoreBackup(mode: RestoreMode) {
        val body = _backupPreview.value?.body ?: return
        viewModelScope.launch {
            withContext(Dispatchers.IO) { BackupManager.restoreTransactional(db, body, mode) }
            _backupPreview.value = null
            _statusMessage.value = "Respaldo restaurado correctamente."
        }
    }

    fun saveBranding(commercialName: String, organizationName: String, logoBase64: String?) {
        viewModelScope.launch {
            repo.saveSettings(commercialName, organizationName, logoBase64)
            _statusMessage.value = "Identidad visual guardada."
        }
    }
}
