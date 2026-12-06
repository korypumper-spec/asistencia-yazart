package com.controldeasis.app.ui.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.controldeasis.app.backup.BackupManager
import com.controldeasis.app.backup.BackupPreview
import com.controldeasis.app.backup.RestoreMode
import com.controldeasis.app.data.local.*
import com.controldeasis.app.data.repository.AttendanceRepository
import com.controldeasis.app.domain.EventReportScope
import com.controldeasis.app.export.ExcelExporter
import com.controldeasis.app.export.PdfExporter
import com.controldeasis.app.export.PdfOrientation
import com.controldeasis.app.share.ShareManager
import com.controldeasis.app.storage.IdPhotoStorageManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File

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

    private val _pendingExportFile = MutableStateFlow<File?>(null)
    val pendingExportFile: StateFlow<File?> = _pendingExportFile.asStateFlow()

    fun clearStatus() { _statusMessage.value = null }
    fun showMessage(msg: String) { _statusMessage.value = msg }
    fun clearBackupPreview() {
        _backupPreview.value = null
        BackupManager.clearStagingPhotos(getApplication())
    }

    suspend fun saveEventSync(
        id: String?,
        name: String,
        desc: String,
        date: String,
        time: String,
        location: String,
        notes: String
    ): Result<EventEntity> {
        val res = repo.saveEvent(id, name, desc, date, time, location, notes)
        res.onSuccess {
            _statusMessage.value = if (id == null) {
                "Evento \"${it.name}\" creado correctamente."
            } else {
                "Evento \"${it.name}\" actualizado."
            }
        }
        return res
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
            _statusMessage.value = "Evento \"${event.name}\" eliminado."
        }
    }

    suspend fun savePersonSync(
        id: String?,
        fullName: String,
        emp: String,
        phone: String,
        dept: String,
        notes: String,
        idPhotoUri: String = "",
        gender: String = "",
        height: String = "",
        shirtSize: String = ""
    ): Result<PersonEntity> {
        val res = repo.savePerson(id, fullName, emp, phone, dept, notes, idPhotoUri, gender, height, shirtSize)
        res.onSuccess {
            _statusMessage.value = if (id == null) {
                "\"${it.fullName}\" registrado en el directorio."
            } else {
                "Datos de \"${it.fullName}\" actualizados."
            }
        }
        return res
    }

    fun createTempIdCameraUri(): Pair<Uri, File> {
        return IdPhotoStorageManager.createTempCameraCaptureUri(getApplication())
    }

    suspend fun saveCapturedIdPhoto(tempUri: Uri, tempFile: File, personName: String): Result<String> {
        val ctx = getApplication<Application>()
        return withContext(Dispatchers.IO) {
            val result = IdPhotoStorageManager.savePhotoToRegistroPersonal(ctx, tempUri, personName)
            runCatching { tempFile.delete() }
            result
        }
    }

    suspend fun saveGalleryIdPhoto(galleryUri: Uri, personName: String): Result<String> {
        val ctx = getApplication<Application>()
        return withContext(Dispatchers.IO) {
            IdPhotoStorageManager.savePhotoToRegistroPersonal(ctx, galleryUri, personName)
        }
    }

    suspend fun createPersonAndAddToEvent(
        eventId: String,
        fullName: String,
        emp: String,
        phone: String,
        dept: String,
        gender: String = "",
        height: String = "",
        shirtSize: String = ""
    ): Result<PersonEntity> {
        val res = repo.savePerson(null, fullName, emp, phone, dept, "", "", gender, height, shirtSize)
        res.onSuccess { person ->
            repo.addPeopleToEvent(eventId, listOf(person.id))
            _statusMessage.value = "\"${person.fullName}\" registrado y agregado al evento."
        }
        return res
    }

    fun deletePerson(person: PersonEntity) {
        viewModelScope.launch {
            repo.deletePerson(person)
            _statusMessage.value = "\"${person.fullName}\" eliminado del directorio."
        }
    }

    fun addPeopleToEvent(eventId: String, personIds: List<String>) {
        if (personIds.isEmpty()) return
        viewModelScope.launch {
            repo.addPeopleToEvent(eventId, personIds)
            _statusMessage.value = "${personIds.size} participante(s) agregado(s) al evento."
        }
    }

    fun removeAttendanceRecord(attendanceId: String) {
        viewModelScope.launch {
            repo.removeAttendanceRecord(attendanceId)
            _statusMessage.value = "Participante quitado del evento."
        }
    }

    fun transitionAttendance(
        attendanceId: String,
        targetStatus: AttendanceStatus,
        actionLabel: String,
        note: String? = null
    ) {
        viewModelScope.launch {
            repo.transitionAttendance(attendanceId, targetStatus, actionLabel, note)
        }
    }

    fun confirmAttendance(attendanceId: String) =
        transitionAttendance(attendanceId, AttendanceStatus.CONFIRMADO, "Confirmación de asistencia")

    fun markEffectiveAttendance(attendanceId: String) =
        transitionAttendance(attendanceId, AttendanceStatus.ASISTIO, "Registro de asistencia efectiva")

    fun markNoShow(attendanceId: String) =
        transitionAttendance(attendanceId, AttendanceStatus.NO_ASISTIO, "Marcado como no asistió")

    fun cancelParticipation(attendanceId: String) =
        transitionAttendance(attendanceId, AttendanceStatus.CANCELADO, "Participación cancelada")

    fun revertOperation(attendanceId: String) {
        viewModelScope.launch {
            val ok = repo.revertAttendance(attendanceId)
            _statusMessage.value = if (ok) {
                "Última operación revertida."
            } else {
                "No hay operación previa que revertir."
            }
        }
    }

    suspend fun generateExcelFile(
        event: EventEntity,
        scope: EventReportScope = EventReportScope.TODOS
    ): File {
        val ctx = getApplication<Application>()
        val eventAtts = attendances.value.filter { it.eventId == event.id }
        val peopleMap = people.value.associateBy { it.id }
        val eventHist = history.value.filter { it.eventId == event.id }
        return withContext(Dispatchers.IO) {
            ExcelExporter.exportEventToXlsx(ctx, event, eventAtts, peopleMap, eventHist, settings.value, scope)
        }.also { _pendingExportFile.value = it }
    }

    suspend fun generatePdfFile(
        event: EventEntity,
        orientation: PdfOrientation,
        includeSignatureSpace: Boolean = true,
        scope: EventReportScope = EventReportScope.TODOS
    ): File {
        val ctx = getApplication<Application>()
        val eventAtts = attendances.value.filter { it.eventId == event.id }
        val peopleMap = people.value.associateBy { it.id }
        return withContext(Dispatchers.IO) {
            PdfExporter.exportEventToPdf(
                ctx, event, eventAtts, peopleMap, settings.value, orientation, includeSignatureSpace, scope
            )
        }.also { _pendingExportFile.value = it }
    }

    suspend fun generateBackupZipFile(): File {
        val ctx = getApplication<Application>()
        return withContext(Dispatchers.IO) {
            BackupManager.exportFullBackupZip(ctx, db)
        }.also { _pendingExportFile.value = it }
    }

    fun savePendingFileToUri(targetUri: Uri, successLabel: String) {
        val source = _pendingExportFile.value ?: return
        viewModelScope.launch {
            val ctx = getApplication<Application>()
            val ok = withContext(Dispatchers.IO) {
                BackupManager.copyFileToUri(ctx, source, targetUri)
            }
            _pendingExportFile.value = null
            _statusMessage.value = if (ok) successLabel else "No se pudo guardar el archivo en esa ubicación."
        }
    }

    fun clearPendingExportFile() {
        _pendingExportFile.value = null
    }

    fun exportAndShareExcel(
        event: EventEntity,
        scope: EventReportScope = EventReportScope.TODOS,
        targetPackage: String? = null
    ) {
        viewModelScope.launch {
            val ctx = getApplication<Application>()
            val eventAtts = attendances.value.filter { it.eventId == event.id }
            val peopleMap = people.value.associateBy { it.id }
            val file = generateExcelFile(event, scope)
            val text = ShareManager.buildSummaryText(
                event = event,
                attendances = eventAtts,
                settings = settings.value,
                peopleMap = peopleMap,
                includeParticipantList = scope != EventReportScope.TODOS,
                scope = scope
            )
            ShareManager.shareFileViaSharesheet(
                ctx, file, "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", text, targetPackage
            )
        }
    }

    fun exportAndSharePdf(
        event: EventEntity,
        orientation: PdfOrientation,
        includeSignatureSpace: Boolean = true,
        scope: EventReportScope = EventReportScope.TODOS,
        targetPackage: String? = null
    ) {
        viewModelScope.launch {
            val ctx = getApplication<Application>()
            val eventAtts = attendances.value.filter { it.eventId == event.id }
            val peopleMap = people.value.associateBy { it.id }
            val file = generatePdfFile(event, orientation, includeSignatureSpace, scope)
            val text = ShareManager.buildSummaryText(
                event = event,
                attendances = eventAtts,
                settings = settings.value,
                peopleMap = peopleMap,
                includeParticipantList = scope != EventReportScope.TODOS,
                scope = scope
            )
            ShareManager.shareFileViaSharesheet(ctx, file, "application/pdf", text, targetPackage)
        }
    }

    fun exportFullBackupAndShare() {
        viewModelScope.launch {
            val ctx = getApplication<Application>()
            val zipFile = generateBackupZipFile()
            ShareManager.shareFileViaSharesheet(
                ctx, zipFile, "application/zip",
                "Respaldo completo de ${settings.value.commercialName} (${events.value.size} eventos, ${people.value.size} personas)."
            )
        }
    }

    fun shareSummaryTextViaWhatsApp(text: String) {
        val ctx = getApplication<Application>()
        ShareManager.shareTextViaWhatsAppOrChooser(ctx, text)
    }

    fun copySummaryText(text: String) {
        val ctx = getApplication<Application>()
        ShareManager.copyTextToClipboard(ctx, text)
        _statusMessage.value = "Resumen copiado al portapapeles."
    }

    fun inspectBackupZip(uri: Uri) {
        viewModelScope.launch {
            val ctx = getApplication<Application>()
            val preview = withContext(Dispatchers.IO) { BackupManager.inspectBackupUri(ctx, uri, db) }
            _backupPreview.value = preview
        }
    }

    fun confirmRestoreBackup(mode: RestoreMode) {
        val preview = _backupPreview.value ?: return
        if (preview.body == null) return
        viewModelScope.launch {
            val ctx = getApplication<Application>()
            val restoredPhotos = withContext(Dispatchers.IO) {
                BackupManager.restoreTransactional(ctx, db, preview, mode)
            }
            _backupPreview.value = null
            _statusMessage.value = if (restoredPhotos > 0) {
                "Respaldo restaurado correctamente ($restoredPhotos foto${if (restoredPhotos == 1) "" else "s"} de ID enlazada${if (restoredPhotos == 1) "" else "s"})."
            } else {
                "Respaldo restaurado correctamente."
            }
        }
    }

    fun saveBranding(commercialName: String, organizationName: String, logoBase64: String?) {
        viewModelScope.launch {
            repo.saveSettings(commercialName, organizationName, logoBase64)
            _statusMessage.value = "Identidad visual guardada."
        }
    }

    suspend fun encodeImageUriToBase64(uri: Uri): String? = withContext(Dispatchers.IO) {
        runCatching {
            val ctx = getApplication<Application>()
            val bmp = ctx.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream)
            } ?: return@runCatching null

            val maxDim = 256
            val ratio = minOf(
                maxDim.toFloat() / bmp.width.coerceAtLeast(1),
                maxDim.toFloat() / bmp.height.coerceAtLeast(1),
                1f
            )
            val scaled = if (ratio < 1f) {
                Bitmap.createScaledBitmap(
                    bmp,
                    (bmp.width * ratio).toInt().coerceAtLeast(1),
                    (bmp.height * ratio).toInt().coerceAtLeast(1),
                    true
                )
            } else bmp

            val baos = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.PNG, 90, baos)
            Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
        }.getOrNull()
    }
}
