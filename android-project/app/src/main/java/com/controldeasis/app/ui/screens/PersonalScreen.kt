package com.controldeasis.app.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import com.controldeasis.app.data.local.AttendanceEntity
import com.controldeasis.app.data.local.AttendanceStatus
import com.controldeasis.app.data.local.EventEntity
import com.controldeasis.app.data.local.PersonEntity
import com.controldeasis.app.domain.AttendanceDomain
import com.controldeasis.app.domain.PersonAttendanceSummary
import com.controldeasis.app.domain.PersonAttendedEventItem
import com.controldeasis.app.domain.PersonGender
import com.controldeasis.app.domain.PersonSortOption
import com.controldeasis.app.storage.IdPhotoStorageManager
import com.controldeasis.app.ui.components.CardPanel
import com.controldeasis.app.ui.components.ConfirmActionDialog
import com.controldeasis.app.ui.components.KpiMetricTile
import com.controldeasis.app.ui.components.SegmentedToggleRow
import com.controldeasis.app.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun PersonalScreen(
    people: List<PersonEntity>,
    attendances: List<AttendanceEntity>,
    events: List<EventEntity>,
    onCreatePerson: () -> Unit,
    onEditPerson: (PersonEntity) -> Unit,
    onDeletePerson: (PersonEntity) -> Unit,
    onOpenEvent: (String) -> Unit
) {
    val context = LocalContext.current
    var search by remember { mutableStateOf("") }
    var sortBy by remember { mutableStateOf(PersonSortOption.NAME_ASC) }
    var sortDropdownOpen by remember { mutableStateOf(false) }

    var deleteTarget by remember { mutableStateOf<PersonEntity?>(null) }
    var detailTarget by remember { mutableStateOf<PersonEntity?>(null) }
    var photoPreviewPerson by remember { mutableStateOf<PersonEntity?>(null) }

    val eventMap = remember(events) { events.associateBy { it.id } }
    val validAttendances = remember(attendances, eventMap) {
        attendances.filter { eventMap.containsKey(it.eventId) }
    }
    val personSummaries = remember(validAttendances) {
        AttendanceDomain.calculatePersonAttendanceSummaries(validAttendances)
    }

    val filteredPeople = remember(people, personSummaries, search, sortBy) {
        val q = search.trim().lowercase()
        people.filter { p ->
            q.isEmpty() ||
                p.fullName.lowercase().contains(q) ||
                p.employeeNumber.lowercase().contains(q) ||
                p.department.lowercase().contains(q) ||
                p.phone.lowercase().contains(q) ||
                p.gender.lowercase().contains(q) ||
                p.shirtSize.lowercase().contains(q)
        }.let { list ->
            when (sortBy) {
                PersonSortOption.NAME_ASC -> list.sortedBy { it.fullName.lowercase() }
                PersonSortOption.NAME_DESC -> list.sortedByDescending { it.fullName.lowercase() }
                PersonSortOption.ATTENDED_DESC -> list.sortedWith(
                    compareByDescending<PersonEntity> { personSummaries[it.id]?.attendedEventsCount ?: 0 }
                        .thenBy { it.fullName.lowercase() }
                )
                PersonSortOption.DEPT_ASC -> list.sortedBy { (it.department.ifBlank { "zzz" }).lowercase() }
                PersonSortOption.EMP_ASC -> list.sortedBy { (it.employeeNumber.ifBlank { "zzz" }).lowercase() }
                PersonSortOption.RECENT -> list.sortedByDescending { it.createdAt }
            }
        }
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            CardPanel {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Directorio general de personal",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = DarkGrayText
                        )
                        Text(
                            text = "${people.size} registro${if (people.size == 1) "" else "s"} único${if (people.size == 1) "" else "s"} · Sin duplicados",
                            style = MaterialTheme.typography.bodySmall,
                            color = MutedGrayText
                        )
                    }
                    Button(
                        onClick = onCreatePerson,
                        colors = ButtonDefaults.buttonColors(containerColor = GreenPrimary, contentColor = PureWhite),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.heightIn(min = 44.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Registrar personal", fontWeight = FontWeight.SemiBold)
                    }
                }

                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    placeholder = { Text("Buscar por nombre, N° empleado, área o teléfono...", style = MaterialTheme.typography.bodySmall) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = MutedGrayText) },
                    trailingIcon = {
                        if (search.isNotEmpty()) {
                            IconButton(onClick = { search = "" }) {
                                Icon(Icons.Default.Close, contentDescription = "Limpiar")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(Modifier.height(10.dp))
                Box {
                    OutlinedButton(
                        onClick = { sortDropdownOpen = true },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, BorderStrong),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Ordenar: ${sortBy.labelEs}", color = DarkGrayText, style = MaterialTheme.typography.labelLarge)
                            Icon(Icons.Default.ArrowDropDown, contentDescription = null, tint = DarkGrayText)
                        }
                    }
                    DropdownMenu(
                        expanded = sortDropdownOpen,
                        onDismissRequest = { sortDropdownOpen = false }
                    ) {
                        PersonSortOption.entries.forEach { opt ->
                            DropdownMenuItem(
                                text = { Text(opt.labelEs) },
                                onClick = {
                                    sortBy = opt
                                    sortDropdownOpen = false
                                }
                            )
                        }
                    }
                }
            }
        }

        if (filteredPeople.isEmpty()) {
            item {
                CardPanel(contentPadding = 28.dp) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.People, contentDescription = null, tint = BorderStrong, modifier = Modifier.size(40.dp))
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = if (people.isEmpty()) "El directorio de personal está vacío" else "No se encontraron coincidencias",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = DarkGrayText
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = if (people.isEmpty()) "Registra a cada persona una sola vez. Podrás asignarla a múltiples eventos sin volver a capturar sus datos." else "Prueba con otro nombre, número de empleado o departamento.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MutedGrayText,
                            textAlign = TextAlign.Center
                        )
                        if (people.isEmpty()) {
                            Spacer(Modifier.height(14.dp))
                            Button(
                                onClick = onCreatePerson,
                                colors = ButtonDefaults.buttonColors(containerColor = GreenPrimary, contentColor = PureWhite),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Registrar primera persona", fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        } else {
            items(filteredPeople, key = { it.id }) { person ->
                val summary = personSummaries[person.id] ?: PersonAttendanceSummary()
                val attendedCount = summary.attendedEventsCount
                val totalEvents = summary.totalRegisteredEvents
                val thumbBitmap by produceState<Bitmap?>(initialValue = null, key1 = person.idPhotoUri) {
                    value = if (person.idPhotoUri.isNotBlank()) {
                        withContext(Dispatchers.IO) {
                            IdPhotoStorageManager.loadScaledBitmap(context, person.idPhotoUri, 200)
                        }
                    } else null
                }

                CardPanel {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { detailTarget = person }
                    ) {
                        if (thumbBitmap != null) {
                            Image(
                                bitmap = thumbBitmap!!.asImageBitmap(),
                                contentDescription = "Identificación de ${person.fullName}",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(54.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { photoPreviewPerson = person }
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = person.fullName,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = DarkGrayText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = buildString {
                                    append(person.department.ifBlank { "Sin departamento" })
                                    if (person.employeeNumber.isNotBlank()) append(" · Emp. ${person.employeeNumber}")
                                    if (person.phone.isNotBlank()) append(" · Tel. ${person.phone}")
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MutedGrayText
                            )
                            val physicalMeta = buildList {
                                if (person.gender.isNotBlank()) add(person.gender)
                                if (person.height.isNotBlank()) add("Alt. ${person.height}")
                                if (person.shirtSize.isNotBlank()) add("Talla ${person.shirtSize}")
                            }
                            if (physicalMeta.isNotEmpty()) {
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = physicalMeta.joinToString(" · "),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MutedGrayText
                                )
                            }
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = if (totalEvents == 0) {
                                    "0 eventos asistidos · Sin inscripciones"
                                } else {
                                    "$attendedCount ${if (attendedCount == 1) "evento asistido" else "eventos asistidos"} · $totalEvents ${if (totalEvents == 1) "inscrito" else "inscritos"}"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = if (attendedCount > 0) GreenSecondary else MutedGrayText
                            )
                            if (person.notes.isNotBlank()) {
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = person.notes,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = DarkGrayText,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        // Contador visible de eventos asistidos por persona
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (attendedCount > 0) GreenSoftBg else LightGraySurface,
                            border = BorderStroke(1.dp, if (attendedCount > 0) GreenSoftBorder else BorderGray)
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = attendedCount.toString(),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (attendedCount > 0) GreenSecondary else MutedGrayText
                                )
                                Text(
                                    text = if (attendedCount == 1) "Asistido" else "Asistidos",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (attendedCount > 0) GreenSecondary else MutedGrayText
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Button(
                                onClick = { detailTarget = person },
                                colors = ButtonDefaults.buttonColors(containerColor = LightGraySurface, contentColor = DarkGrayText),
                                shape = RoundedCornerShape(12.dp),
                                elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                                modifier = Modifier.heightIn(min = 40.dp)
                            ) {
                                Icon(Icons.Default.EventAvailable, contentDescription = null, tint = GreenPrimary, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Ver info", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                            }
                            if (person.idPhotoUri.isNotBlank()) {
                                OutlinedButton(
                                    onClick = { photoPreviewPerson = person },
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, BorderGray),
                                    modifier = Modifier.heightIn(min = 40.dp)
                                ) {
                                    Icon(Icons.Default.Badge, contentDescription = null, tint = GreenSecondary, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Ver ID", style = MaterialTheme.typography.labelMedium, color = GreenSecondary, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }

                        Row {
                            IconButton(onClick = { onEditPerson(person) }) {
                                Icon(Icons.Default.Edit, contentDescription = "Editar persona", tint = MutedGrayText)
                            }
                            IconButton(onClick = { deleteTarget = person }) {
                                Icon(Icons.Default.Delete, contentDescription = "Eliminar persona", tint = RedDanger)
                            }
                        }
                    }
                }
            }
        }
    }

    // Visor ampliado de fotografía de identificación
    photoPreviewPerson?.let { person ->
        val fullBitmap by produceState<Bitmap?>(initialValue = null, key1 = person.idPhotoUri) {
            value = withContext(Dispatchers.IO) {
                IdPhotoStorageManager.loadScaledBitmap(context, person.idPhotoUri, 1400)
            }
        }
        AlertDialog(
            onDismissRequest = { photoPreviewPerson = null },
            containerColor = PureWhite,
            title = {
                Column {
                    Text("Identificación", fontWeight = FontWeight.Bold, color = DarkGrayText)
                    Text(person.fullName, style = MaterialTheme.typography.bodySmall, color = MutedGrayText)
                }
            },
            text = {
                if (fullBitmap != null) {
                    Image(
                        bitmap = fullBitmap!!.asImageBitmap(),
                        contentDescription = "Fotografía de identificación",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 360.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.Black)
                    )
                } else {
                    Text(
                        text = "No se encontró el archivo de imagen en la carpeta DCIM/${IdPhotoStorageManager.ID_FOLDER_NAME}.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MutedGrayText
                    )
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { photoPreviewPerson = null }) {
                    Text("Cerrar", color = DarkGrayText)
                }
            }
        )
    }

    // Modal de Información de Persona + Lista de Eventos a los que ha Asistido
    detailTarget?.let { target ->
        val summary = personSummaries[target.id] ?: PersonAttendanceSummary()
        val attendedEvents = remember(validAttendances, eventMap, target.id) {
            AttendanceDomain.getPersonAttendedEvents(target.id, validAttendances, eventMap)
        }
        val allParticipations = remember(validAttendances, eventMap, target.id) {
            AttendanceDomain.getPersonAllEventParticipations(target.id, validAttendances, eventMap)
        }
        PersonInfoDialog(
            person = target,
            summary = summary,
            attendedEvents = attendedEvents,
            allParticipations = allParticipations,
            onDismiss = { detailTarget = null },
            onEditPerson = {
                detailTarget = null
                onEditPerson(target)
            },
            onPreviewPhoto = { photoPreviewPerson = target },
            onOpenEvent = { eventId ->
                detailTarget = null
                onOpenEvent(eventId)
            }
        )
    }

    // Modal Eliminar Persona
    deleteTarget?.let { target ->
        ConfirmActionDialog(
            title = "Eliminar del directorio",
            message = "¿Deseas eliminar a \"${target.fullName}\"? También se eliminarán sus registros de participación asociados en los eventos.",
            cancelLabel = "Cancelar",
            confirmLabel = "Eliminar registro",
            destructive = true,
            onDismiss = { deleteTarget = null },
            onConfirm = {
                onDeletePerson(target)
                deleteTarget = null
            }
        )
    }
}

@Composable
fun PersonFormDialog(
    initialPerson: PersonEntity?,
    existingPeople: List<PersonEntity>,
    attendances: List<AttendanceEntity> = emptyList(),
    events: List<EventEntity> = emptyList(),
    onDismiss: () -> Unit,
    onCreateTempCameraUri: () -> Pair<Uri, File>,
    onSaveCameraPhoto: suspend (Uri, File, String) -> Result<String>,
    onSaveGalleryPhoto: suspend (Uri, String) -> Result<String>,
    onSave: suspend (
        id: String?,
        fullName: String,
        employeeNumber: String,
        phone: String,
        department: String,
        notes: String,
        idPhotoUri: String,
        gender: String,
        height: String,
        shirtSize: String
    ) -> Result<PersonEntity>,
    coroutineScope: kotlinx.coroutines.CoroutineScope
) {
    val context = LocalContext.current
    val baseName = initialPerson?.fullName ?: ""
    val baseEmp = initialPerson?.employeeNumber ?: ""
    val basePhone = initialPerson?.phone ?: ""
    val baseDept = initialPerson?.department ?: ""
    val baseNotes = initialPerson?.notes ?: ""
    val basePhotoUri = initialPerson?.idPhotoUri ?: ""
    val baseGender = initialPerson?.gender ?: ""
    val baseHeight = initialPerson?.height ?: ""
    val baseShirtSize = initialPerson?.shirtSize ?: ""

    var fullName by remember(initialPerson) { mutableStateOf(baseName) }
    var employeeNumber by remember(initialPerson) { mutableStateOf(baseEmp) }
    var phone by remember(initialPerson) { mutableStateOf(basePhone) }
    var department by remember(initialPerson) { mutableStateOf(baseDept) }
    var notes by remember(initialPerson) { mutableStateOf(baseNotes) }
    var idPhotoUri by remember(initialPerson) { mutableStateOf(basePhotoUri) }
    var gender by remember(initialPerson) { mutableStateOf(baseGender) }
    var height by remember(initialPerson) { mutableStateOf(baseHeight) }
    var shirtSize by remember(initialPerson) { mutableStateOf(baseShirtSize) }

    var pendingTempCapture by remember { mutableStateOf<Pair<Uri, File>?>(null) }
    var photoStatusMsg by remember { mutableStateOf<String?>(null) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var submitting by remember { mutableStateOf(false) }
    var showDiscardConfirm by remember { mutableStateOf(false) }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val temp = pendingTempCapture
        pendingTempCapture = null
        if (success && temp != null) {
            coroutineScope.launch {
                val saveRes = onSaveCameraPhoto(temp.first, temp.second, fullName)
                saveRes.fold(
                    onSuccess = { savedUri ->
                        idPhotoUri = savedUri
                        photoStatusMsg = "Identificación guardada en DCIM/${IdPhotoStorageManager.ID_FOLDER_NAME}."
                        errorMsg = null
                    },
                    onFailure = {
                        errorMsg = it.message ?: "No se pudo guardar la foto en Registro personal."
                    }
                )
            }
        } else {
            temp?.second?.let { runCatching { it.delete() } }
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            coroutineScope.launch {
                val saveRes = onSaveGalleryPhoto(uri, fullName)
                saveRes.fold(
                    onSuccess = { savedUri ->
                        idPhotoUri = savedUri
                        photoStatusMsg = "Imagen guardada en DCIM/${IdPhotoStorageManager.ID_FOLDER_NAME}."
                        errorMsg = null
                    },
                    onFailure = {
                        errorMsg = it.message ?: "No se pudo copiar la foto desde la galería."
                    }
                )
            }
        }
    }

    val cameraPermissionsNeeded = remember {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            arrayOf(Manifest.permission.CAMERA, Manifest.permission.WRITE_EXTERNAL_STORAGE)
        } else {
            arrayOf(Manifest.permission.CAMERA)
        }
    }

    val galleryPermissionsNeeded = remember {
        when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> arrayOf(Manifest.permission.READ_MEDIA_IMAGES)
            Build.VERSION.SDK_INT < Build.VERSION_CODES.Q -> arrayOf(
                Manifest.permission.READ_EXTERNAL_STORAGE,
                Manifest.permission.WRITE_EXTERNAL_STORAGE
            )
            else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
    }

    fun launchCameraNow() {
        val temp = onCreateTempCameraUri()
        pendingTempCapture = temp
        cameraLauncher.launch(temp.first)
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val allGranted = results.values.all { it }
        if (allGranted) {
            launchCameraNow()
        } else {
            errorMsg = "Se requiere permiso de cámara y almacenamiento para capturar y guardar la identificación en Registro personal."
        }
    }

    val galleryPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val allGranted = results.values.all { it }
        if (allGranted) {
            galleryLauncher.launch("image/*")
        } else {
            errorMsg = "Se requiere permiso para acceder a la galería del dispositivo."
        }
    }

    val previewBitmap by produceState<Bitmap?>(initialValue = null, key1 = idPhotoUri) {
        value = if (idPhotoUri.isNotBlank()) {
            withContext(Dispatchers.IO) {
                IdPhotoStorageManager.loadScaledBitmap(context, idPhotoUri, 700)
            }
        } else null
    }

    val isDirty = fullName != baseName ||
        employeeNumber != baseEmp ||
        phone != basePhone ||
        department != baseDept ||
        notes != baseNotes ||
        idPhotoUri != basePhotoUri ||
        gender != baseGender ||
        height != baseHeight ||
        shirtSize != baseShirtSize

    fun attemptClose() {
        if (isDirty) showDiscardConfirm = true else onDismiss()
    }

    val liveDuplicate = remember(fullName, employeeNumber, existingPeople, initialPerson?.id) {
        if (fullName.isBlank() && employeeNumber.isBlank()) {
            null
        } else {
            AttendanceDomain.detectDuplicatePerson(fullName, employeeNumber, existingPeople, initialPerson?.id)
                .takeIf { it.isDuplicate }
        }
    }

    Dialog(
        onDismissRequest = { attemptClose() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = PureWhite,
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .heightIn(max = 720.dp)
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (initialPerson != null) "Editar persona" else "Registrar personal",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = DarkGrayText
                    )
                    IconButton(onClick = { attemptClose() }) {
                        Icon(Icons.Default.Close, contentDescription = "Cerrar", tint = MutedGrayText)
                    }
                }
                HorizontalDivider(color = BorderGray)

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    val warning = errorMsg ?: liveDuplicate?.reason
                    if (warning != null) {
                        Surface(
                            color = AmberWarnBg,
                            border = BorderStroke(1.dp, AmberWarnBorder),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(12.dp)
                            ) {
                                Icon(Icons.Default.Warning, contentDescription = null, tint = AmberWarnText, modifier = Modifier.size(18.dp))
                                Text(warning, color = AmberWarnText, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }

                    OutlinedTextField(
                        value = fullName,
                        onValueChange = { fullName = it },
                        label = { Text("Nombre completo *") },
                        placeholder = { Text("Ej. Laura Mendoza García") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = employeeNumber,
                            onValueChange = { employeeNumber = it },
                            label = { Text("N° de empleado") },
                            placeholder = { Text("EMP-1042") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = phone,
                            onValueChange = { phone = it },
                            label = { Text("Teléfono") },
                            placeholder = { Text("55 1234 5678") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        )
                    }

                    OutlinedTextField(
                        value = department,
                        onValueChange = { department = it },
                        label = { Text("Departamento o área (opcional)") },
                        placeholder = { Text("Ej. Operaciones / Recursos Humanos") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    GenderSelectorRow(
                        selectedGender = gender,
                        onSelectGender = { gender = it }
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = height,
                            onValueChange = { height = it },
                            label = { Text("Altura") },
                            placeholder = { Text("Ej. 1.75 m") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = shirtSize,
                            onValueChange = { shirtSize = it.uppercase() },
                            label = { Text("Talla de playera") },
                            placeholder = { Text("Ej. M, L, XL") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        )
                    }

                    ShirtSizeQuickSelector(
                        selectedSize = shirtSize,
                        onSelectSize = { shirtSize = it }
                    )

                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text("Observaciones") },
                        placeholder = { Text("Notas adicionales del colaborador") },
                        minLines = 2,
                        maxLines = 3,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    // Sección de Fotografía de Identificación (Cámara y Galería -> DCIM/Registro personal)
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = LightGraySurface,
                        border = BorderStroke(1.dp, BorderGray),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Default.Badge, contentDescription = null, tint = GreenSecondary, modifier = Modifier.size(18.dp))
                                Text(
                                    text = "Fotografía de identificación",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = DarkGrayText
                                )
                            }
                            Text(
                                text = "Toma una foto a la identificación o selecciónala de la galería. Se guardará en DCIM/${IdPhotoStorageManager.ID_FOLDER_NAME} (junto a la carpeta de cámara).",
                                style = MaterialTheme.typography.labelSmall,
                                color = MutedGrayText
                            )

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Button(
                                    onClick = {
                                        val granted = cameraPermissionsNeeded.all {
                                            ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
                                        }
                                        if (granted) launchCameraNow() else cameraPermissionLauncher.launch(cameraPermissionsNeeded)
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = GreenPrimary, contentColor = PureWhite),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.weight(1f).heightIn(min = 42.dp)
                                ) {
                                    Icon(Icons.Default.PhotoCamera, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Tomar foto", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                }

                                OutlinedButton(
                                    onClick = {
                                        val granted = galleryPermissionsNeeded.all {
                                            ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
                                        }
                                        if (granted) galleryLauncher.launch("image/*") else galleryPermissionLauncher.launch(galleryPermissionsNeeded)
                                    },
                                    border = BorderStroke(1.dp, BorderStrong),
                                    colors = ButtonDefaults.outlinedButtonColors(containerColor = PureWhite, contentColor = DarkGrayText),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.weight(1f).heightIn(min = 42.dp)
                                ) {
                                    Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Galería", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                }
                            }

                            photoStatusMsg?.let { msg ->
                                Text(
                                    text = msg,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = GreenSecondary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }

                            if (idPhotoUri.isNotBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, BorderGray),
                                    color = PureWhite,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        if (previewBitmap != null) {
                                            Image(
                                                bitmap = previewBitmap!!.asImageBitmap(),
                                                contentDescription = "Vista previa de identificación",
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(150.dp)
                                                    .clip(RoundedCornerShape(8.dp))
                                            )
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "Carpeta: DCIM/${IdPhotoStorageManager.ID_FOLDER_NAME}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MutedGrayText,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            TextButton(
                                                onClick = {
                                                    idPhotoUri = ""
                                                    photoStatusMsg = null
                                                }
                                            ) {
                                                Icon(Icons.Default.Delete, contentDescription = null, tint = RedDanger, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("Quitar foto", color = RedDanger, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (initialPerson != null) {
                        val eventMap = remember(events) { events.associateBy { it.id } }
                        val attendedEvents = remember(attendances, eventMap, initialPerson.id) {
                            AttendanceDomain.getPersonAttendedEvents(initialPerson.id, attendances, eventMap)
                        }
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = GreenSoftBg,
                            border = BorderStroke(1.dp, GreenSoftBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Default.EventAvailable, contentDescription = null, tint = GreenSecondary, modifier = Modifier.size(18.dp))
                                    Text(
                                        text = "Eventos a los que ha asistido (${attendedEvents.size})",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = GreenSecondary
                                    )
                                }
                                if (attendedEvents.isEmpty()) {
                                    Text(
                                        text = "Aún no registra asistencias efectivas en eventos.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MutedGrayText
                                    )
                                } else {
                                    attendedEvents.forEach { item ->
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = PureWhite,
                                            border = BorderStroke(1.dp, GreenSoftBorder),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                                                Text(
                                                    text = item.event.name,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = DarkGrayText,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = buildString {
                                                        append(AttendanceDomain.formatSpanishDate(item.event.date))
                                                        if (item.event.time.isNotBlank()) append(" · ${item.event.time}")
                                                        if (item.event.location.isNotBlank()) append(" · ${item.event.location}")
                                                    },
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MutedGrayText
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = BorderGray)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = { attemptClose() }) {
                        Text("Cancelar", color = DarkGrayText, fontWeight = FontWeight.SemiBold)
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        enabled = !submitting && liveDuplicate == null,
                        onClick = {
                            errorMsg = null
                            submitting = true
                            coroutineScope.launch {
                                val res = onSave(
                                    initialPerson?.id,
                                    fullName,
                                    employeeNumber,
                                    phone,
                                    department,
                                    notes,
                                    idPhotoUri,
                                    gender,
                                    height,
                                    shirtSize
                                )
                                res.fold(
                                    onSuccess = {
                                        submitting = false
                                        onDismiss()
                                    },
                                    onFailure = {
                                        errorMsg = it.message ?: "No se pudo guardar el registro."
                                        submitting = false
                                    }
                                )
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = GreenPrimary, contentColor = PureWhite),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.heightIn(min = 44.dp)
                    ) {
                        Text(
                            text = if (submitting) "Guardando..." else if (initialPerson != null) "Guardar cambios" else "Registrar",
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }

    if (showDiscardConfirm) {
        ConfirmActionDialog(
            title = "¿Salir sin guardar cambios?",
            message = "Tienes datos modificados en el registro de personal. Si sales ahora, se perderán los cambios.",
            cancelLabel = "Seguir editando",
            confirmLabel = "Salir sin guardar",
            destructive = true,
            onDismiss = { showDiscardConfirm = false },
            onConfirm = {
                showDiscardConfirm = false
                onDismiss()
            }
        )
    }
}

private enum class PersonEventsTab { ASISTIDOS, TODOS }

@Composable
private fun PersonInfoDialog(
    person: PersonEntity,
    summary: PersonAttendanceSummary,
    attendedEvents: List<PersonAttendedEventItem>,
    allParticipations: List<PersonAttendedEventItem>,
    onDismiss: () -> Unit,
    onEditPerson: () -> Unit,
    onPreviewPhoto: () -> Unit,
    onOpenEvent: (String) -> Unit
) {
    val context = LocalContext.current
    var selectedTab by remember { mutableStateOf(PersonEventsTab.ASISTIDOS) }
    val thumbBitmap by produceState<Bitmap?>(initialValue = null, key1 = person.idPhotoUri) {
        value = if (person.idPhotoUri.isNotBlank()) {
            withContext(Dispatchers.IO) {
                IdPhotoStorageManager.loadScaledBitmap(context, person.idPhotoUri, 240)
            }
        } else null
    }
    val displayedEvents = if (selectedTab == PersonEventsTab.ASISTIDOS) attendedEvents else allParticipations

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = PureWhite,
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .heightIn(max = 740.dp)
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Información del personal",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = DarkGrayText
                        )
                        Text(
                            text = person.fullName,
                            style = MaterialTheme.typography.bodySmall,
                            color = MutedGrayText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Cerrar", tint = MutedGrayText)
                    }
                }
                HorizontalDivider(color = BorderGray)

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Datos generales del colaborador
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = LightGraySurface,
                        border = BorderStroke(1.dp, BorderGray),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (thumbBitmap != null) {
                                    Image(
                                        bitmap = thumbBitmap!!.asImageBitmap(),
                                        contentDescription = "Identificación de ${person.fullName}",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(64.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable { onPreviewPhoto() }
                                    )
                                } else {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = PureWhite,
                                        border = BorderStroke(1.dp, BorderGray),
                                        modifier = Modifier.size(56.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(Icons.Default.Person, contentDescription = null, tint = GreenPrimary, modifier = Modifier.size(28.dp))
                                        }
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = person.fullName,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = DarkGrayText
                                    )
                                    Text(
                                        text = person.department.ifBlank { "Sin departamento asignado" },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = GreenSecondary,
                                        fontWeight = FontWeight.Medium
                                    )
                                    if (person.idPhotoUri.isNotBlank()) {
                                        Text(
                                            text = "Toca la imagen para ampliar identificación",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MutedGrayText
                                        )
                                    }
                                }
                            }

                            HorizontalDivider(color = BorderGray)
                            PersonMetaRow(
                                label = "N° de empleado",
                                value = person.employeeNumber.ifBlank { "No registrado" }
                            )
                            PersonMetaRow(
                                label = "Teléfono",
                                value = person.phone.ifBlank { "No registrado" }
                            )
                            PersonMetaRow(
                                label = "Género",
                                value = person.gender.ifBlank { "No registrado" }
                            )
                            PersonMetaRow(
                                label = "Altura",
                                value = person.height.ifBlank { "No registrada" }
                            )
                            PersonMetaRow(
                                label = "Talla de playera",
                                value = person.shirtSize.ifBlank { "No registrada" }
                            )
                            if (person.notes.isNotBlank()) {
                                PersonMetaRow(
                                    label = "Observaciones",
                                    value = person.notes
                                )
                            }
                        }
                    }

                    // Resumen numérico de asistencias
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        KpiMetricTile(
                            label = "Asistidos",
                            value = summary.attendedEventsCount.toString(),
                            valueColor = GreenSecondary,
                            containerColor = GreenSoftBg,
                            borderColor = GreenSoftBorder,
                            labelColor = GreenSecondary,
                            modifier = Modifier.weight(1f)
                        )
                        KpiMetricTile(
                            label = "Confirmados",
                            value = summary.confirmedEventsCount.toString(),
                            valueColor = DarkGrayText,
                            modifier = Modifier.weight(1f)
                        )
                        KpiMetricTile(
                            label = "Total inscritos",
                            value = summary.totalRegisteredEvents.toString(),
                            valueColor = DarkGrayText,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // Lista de eventos a los que ha asistido
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Eventos a los que ha asistido (${attendedEvents.size})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = DarkGrayText
                        )
                        SegmentedToggleRow(
                            options = listOf(
                                PersonEventsTab.ASISTIDOS to "Asistidos (${attendedEvents.size})",
                                PersonEventsTab.TODOS to "Todos (${allParticipations.size})"
                            ),
                            selected = selectedTab,
                            onSelect = { selectedTab = it }
                        )
                    }

                    if (displayedEvents.isEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = LightGraySurface,
                            border = BorderStroke(1.dp, BorderGray),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.padding(18.dp)
                            ) {
                                Icon(Icons.Default.EventBusy, contentDescription = null, tint = MutedGrayText, modifier = Modifier.size(28.dp))
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = if (selectedTab == PersonEventsTab.ASISTIDOS) {
                                        if (allParticipations.isEmpty()) {
                                            "Esta persona aún no ha participado ni asistido a ningún evento."
                                        } else {
                                            "Aún no tiene asistencias efectivas registradas. Puedes revisar sus inscripciones en la pestaña \"Todos\"."
                                        }
                                    } else {
                                        "Esta persona aún no ha sido agregada a ningún evento."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MutedGrayText,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            displayedEvents.forEach { (att, ev) ->
                                val statusColors = when (att.status) {
                                    AttendanceStatus.ASISTIO -> Triple(GreenSoftBg, GreenSoftBorder, GreenSecondary)
                                    AttendanceStatus.CONFIRMADO -> Triple(AmberWarnBg, AmberWarnBorder, AmberWarnText)
                                    AttendanceStatus.NO_ASISTIO, AttendanceStatus.CANCELADO -> Triple(RedDangerBg, RedDangerBorder, RedDanger)
                                    AttendanceStatus.PENDIENTE -> Triple(LightGraySurface, BorderGray, MutedGrayText)
                                }
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, if (att.status == AttendanceStatus.ASISTIO) GreenSoftBorder else BorderGray),
                                    color = PureWhite,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = ev.name,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = DarkGrayText,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Spacer(Modifier.width(8.dp))
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = statusColors.first,
                                                border = BorderStroke(1.dp, statusColors.second)
                                            ) {
                                                Text(
                                                    text = att.status.labelEs,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = statusColors.third,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                                )
                                            }
                                        }

                                        Text(
                                            text = buildString {
                                                append(AttendanceDomain.formatSpanishDate(ev.date))
                                                if (ev.time.isNotBlank()) append(" · ${ev.time}")
                                                if (ev.location.isNotBlank()) append(" · ${ev.location}")
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MutedGrayText
                                        )

                                        if (att.status == AttendanceStatus.ASISTIO) {
                                            Text(
                                                text = "Asistencia registrada: ${AttendanceDomain.formatSpanishDateTime(att.attendedAt ?: att.updatedAt)}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = GreenSecondary,
                                                fontWeight = FontWeight.Medium
                                            )
                                        }

                                        if (att.notes.isNotBlank()) {
                                            Text(
                                                text = "Nota: ${att.notes}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = DarkGrayText
                                            )
                                        }

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.End
                                        ) {
                                            TextButton(
                                                onClick = { onOpenEvent(ev.id) },
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                            ) {
                                                Text("Ir al evento", color = GreenPrimary, fontWeight = FontWeight.SemiBold)
                                                Spacer(Modifier.width(4.dp))
                                                Icon(Icons.Default.ArrowForward, contentDescription = null, tint = GreenPrimary, modifier = Modifier.size(14.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = BorderGray)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = onEditPerson,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, BorderStrong)
                    ) {
                        Icon(Icons.Default.Edit, contentDescription = null, tint = DarkGrayText, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Editar datos", color = DarkGrayText, fontWeight = FontWeight.SemiBold)
                    }
                    Button(
                        onClick = onDismiss,
                        colors = ButtonDefaults.buttonColors(containerColor = GreenPrimary, contentColor = PureWhite),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Cerrar", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun PersonMetaRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MutedGrayText,
            modifier = Modifier.padding(end = 12.dp)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = DarkGrayText,
            textAlign = TextAlign.End
        )
    }
}

@Composable
internal fun GenderSelectorRow(
    selectedGender: String,
    onSelectGender: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = "Género",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = DarkGrayText
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            PersonGender.entries.forEach { option ->
                val isSelected = selectedGender.equals(option.labelEs, ignoreCase = true)
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isSelected) GreenSoftBg else PureWhite,
                    border = BorderStroke(
                        width = if (isSelected) 1.5.dp else 1.dp,
                        color = if (isSelected) GreenPrimary else BorderStrong
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            onSelectGender(if (isSelected) "" else option.labelEs)
                        }
                ) {
                    Row(
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp)
                    ) {
                        Icon(
                            imageVector = if (option == PersonGender.MASCULINO) Icons.Default.Male else Icons.Default.Female,
                            contentDescription = null,
                            tint = if (isSelected) GreenSecondary else MutedGrayText,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = option.labelEs,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = if (isSelected) GreenSecondary else DarkGrayText
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun ShirtSizeQuickSelector(
    selectedSize: String,
    onSelectSize: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = "Tallas rápidas de playera",
            style = MaterialTheme.typography.labelSmall,
            color = MutedGrayText
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            AttendanceDomain.SHIRT_SIZE_OPTIONS.forEach { size ->
                val isSelected = selectedSize.trim().equals(size, ignoreCase = true)
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (isSelected) GreenSoftBg else LightGraySurface,
                    border = BorderStroke(1.dp, if (isSelected) GreenPrimary else BorderGray),
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onSelectSize(if (isSelected) "" else size) }
                ) {
                    Text(
                        text = size,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                        color = if (isSelected) GreenSecondary else DarkGrayText,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                }
            }
        }
    }
}
