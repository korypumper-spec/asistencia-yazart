package com.controldeasis.app.ui.screens

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.controldeasis.app.R
import com.controldeasis.app.backup.RestoreMode
import com.controldeasis.app.data.local.AttendanceEntity
import com.controldeasis.app.data.local.AttendanceStatus
import com.controldeasis.app.domain.AttendanceDomain
import com.controldeasis.app.export.PdfOrientation
import com.controldeasis.app.ui.theme.GreenPrimary
import com.controldeasis.app.ui.theme.GreenSecondary
import com.controldeasis.app.ui.viewmodel.MainViewModel
import kotlinx.coroutines.delay

enum class BottomTab(val label: String) {
    INICIO("Inicio"),
    EVENTOS("Eventos"),
    PERSONAL("Personal"),
    REPORTES("Reportes"),
    CONFIG("Configuración")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainAppScaffold(viewModel: MainViewModel) {
    val context = LocalContext.current
    val events by viewModel.events.collectAsState()
    val people by viewModel.people.collectAsState()
    val attendances by viewModel.attendances.collectAsState()
    val settings by viewModel.settings.collectAsState()
    val statusMsg by viewModel.statusMessage.collectAsState()
    val backupPreview by viewModel.backupPreview.collectAsState()

    var showSplash by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        delay(1100)
        showSplash = false
    }

    if (showSplash) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF111827)),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.padding(24.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_yazart_emblem),
                    contentDescription = "Emblema Seguridad en Espectáculos YAZART",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(140.dp)
                        .clip(CircleShape)
                        .background(Color.Black)
                        .border(2.dp, Color(0xFFFBBF24), CircleShape)
                )
                Text(
                    text = "YAZART SEGURIDAD EN ESPECTACULOS",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                Text(
                    text = settings.commercialName,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color(0xFFD1D5DB)
                )
                CircularProgressIndicator(color = GreenPrimary)
            }
        }
        return
    }

    var currentTab by remember { mutableStateOf(BottomTab.INICIO) }
    val tabBackStack = remember { mutableStateListOf<BottomTab>() }
    var selectedEventId by remember { mutableStateOf<String?>(null) }

    // Estados de formularios para validar cambios sin guardar al retroceder
    var showNewEventDialog by remember { mutableStateOf(false) }
    var evName by remember { mutableStateOf("") }
    var evDate by remember { mutableStateOf("2026-12-04") }
    var evLoc by remember { mutableStateOf("") }
    val isEventFormDirty = showNewEventDialog && (evName.isNotBlank() || evLoc.isNotBlank())

    var personFullName by remember { mutableStateOf("") }
    var personEmpNum by remember { mutableStateOf("") }
    var personDept by remember { mutableStateOf("") }
    val isPersonFormDirty = currentTab == BottomTab.PERSONAL &&
        (personFullName.isNotBlank() || personEmpNum.isNotBlank() || personDept.isNotBlank())

    var editingAttendance by remember { mutableStateOf<AttendanceEntity?>(null) }
    var draftAttStatus by remember { mutableStateOf(AttendanceStatus.PENDIENTE) }
    var draftAttNote by remember { mutableStateOf("") }
    val isAttendanceDirty = editingAttendance != null &&
        (draftAttStatus != editingAttendance!!.status || draftAttNote != editingAttendance!!.notes)

    var showDiscardChangesDialog by remember { mutableStateOf<(() -> Unit)?>(null) }
    var showExitConfirmDialog by remember { mutableStateOf(false) }
    var showAddParticipantsDialog by remember { mutableStateOf(false) }
    val selectedParticipantIds = remember { mutableStateListOf<String>() }

    fun navigateToTab(nextTab: BottomTab) {
        if (nextTab != currentTab) {
            tabBackStack.add(currentTab)
            currentTab = nextTab
            if (nextTab != BottomTab.EVENTOS) selectedEventId = null
        }
    }

    // Manejador centralizado del botón de retroceso del dispositivo Android
    BackHandler {
        when {
            showExitConfirmDialog -> showExitConfirmDialog = false
            showDiscardChangesDialog != null -> showDiscardChangesDialog = null
            showAddParticipantsDialog -> showAddParticipantsDialog = false
            editingAttendance != null -> {
                if (isAttendanceDirty) {
                    showDiscardChangesDialog = { editingAttendance = null }
                } else {
                    editingAttendance = null
                }
            }
            showNewEventDialog -> {
                if (isEventFormDirty) {
                    showDiscardChangesDialog = {
                        evName = ""; evLoc = ""; showNewEventDialog = false
                    }
                } else {
                    showNewEventDialog = false
                }
            }
            isPersonFormDirty -> {
                showDiscardChangesDialog = {
                    personFullName = ""; personEmpNum = ""; personDept = ""
                    if (tabBackStack.isNotEmpty()) {
                        currentTab = tabBackStack.removeAt(tabBackStack.lastIndex)
                    } else {
                        currentTab = BottomTab.INICIO
                    }
                }
            }
            selectedEventId != null -> selectedEventId = null
            currentTab != BottomTab.INICIO -> {
                currentTab = if (tabBackStack.isNotEmpty()) {
                    tabBackStack.removeAt(tabBackStack.lastIndex)
                } else {
                    BottomTab.INICIO
                }
            }
            else -> showExitConfirmDialog = true
        }
    }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(statusMsg) {
        statusMsg?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearStatus()
        }
    }

    val zipPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.inspectBackupZip(uri)
    }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                navigationIcon = {
                    if (selectedEventId != null || currentTab != BottomTab.INICIO) {
                        IconButton(onClick = {
                            when {
                                selectedEventId != null -> selectedEventId = null
                                isPersonFormDirty -> showDiscardChangesDialog = {
                                    personFullName = ""; personEmpNum = ""; personDept = ""
                                    currentTab = BottomTab.INICIO
                                }
                                tabBackStack.isNotEmpty() -> currentTab = tabBackStack.removeAt(tabBackStack.lastIndex)
                                else -> currentTab = BottomTab.INICIO
                            }
                        }) {
                            Icon(Icons.Default.ArrowBack, contentDescription = "Retroceder")
                        }
                    }
                },
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_yazart_emblem),
                            contentDescription = "Emblema",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(Color.Black)
                        )
                        Text(
                            text = "YAZART",
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = GreenPrimary,
                    titleContentColor = MaterialTheme.colorScheme.onPrimary,
                    navigationIconContentColor = MaterialTheme.colorScheme.onPrimary
                )
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            NavigationBar {
                BottomTab.entries.forEach { tab ->
                    val icon = when (tab) {
                        BottomTab.INICIO -> Icons.Default.Home
                        BottomTab.EVENTOS -> Icons.Default.Event
                        BottomTab.PERSONAL -> Icons.Default.People
                        BottomTab.REPORTES -> Icons.Default.Assessment
                        BottomTab.CONFIG -> Icons.Default.Settings
                    }
                    NavigationBarItem(
                        selected = currentTab == tab,
                        onClick = {
                            if (isPersonFormDirty && tab != BottomTab.PERSONAL) {
                                showDiscardChangesDialog = {
                                    personFullName = ""; personEmpNum = ""; personDept = ""
                                    navigateToTab(tab)
                                }
                            } else {
                                navigateToTab(tab)
                            }
                        },
                        icon = { Icon(icon, contentDescription = tab.label) },
                        label = { Text(tab.label, maxLines = 1) }
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(modifier = Modifier.padding(innerPadding).fillMaxSize()) {
            when (currentTab) {
                BottomTab.INICIO -> {
                    val globalStats = AttendanceDomain.calculateStats(attendances)
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item {
                            Text("Resumen general", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        }
                        item {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                StatCard("Eventos", events.size.toString(), Modifier.weight(1f))
                                StatCard("Personal", people.size.toString(), Modifier.weight(1f))
                                StatCard("Asistencias", globalStats.asistieron.toString(), Modifier.weight(1f))
                            }
                        }
                        items(events.take(5), key = { it.id }) { ev ->
                            Card(onClick = {
                                selectedEventId = ev.id
                                navigateToTab(BottomTab.EVENTOS)
                            }) {
                                Column(Modifier.padding(16.dp).fillMaxWidth()) {
                                    Text(ev.name, fontWeight = FontWeight.Bold)
                                    Text("${ev.date} ${ev.time} · ${ev.location}", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }

                BottomTab.EVENTOS -> {
                    val activeEvent = events.find { it.id == selectedEventId }
                    if (activeEvent == null) {
                        LazyColumn(
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            item {
                                Button(
                                    onClick = { showNewEventDialog = true },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = null)
                                    Spacer(Modifier.width(8.dp))
                                    Text("Crear nuevo evento")
                                }
                            }
                            items(events, key = { it.id }) { ev ->
                                Card(onClick = { selectedEventId = ev.id }) {
                                    Row(
                                        Modifier.padding(16.dp).fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(Modifier.weight(1f)) {
                                            Text(ev.name, fontWeight = FontWeight.Bold)
                                            Text("${ev.date} ${ev.time} · ${ev.location}", style = MaterialTheme.typography.bodySmall)
                                        }
                                        IconButton(onClick = { viewModel.duplicateEvent(ev.id, true) }) {
                                            Icon(Icons.Default.ContentCopy, contentDescription = "Duplicar")
                                        }
                                    }
                                }
                            }
                        }

                        if (showNewEventDialog) {
                            AlertDialog(
                                onDismissRequest = {
                                    if (isEventFormDirty) {
                                        showDiscardChangesDialog = {
                                            evName = ""; evLoc = ""; showNewEventDialog = false
                                        }
                                    } else {
                                        showNewEventDialog = false
                                    }
                                },
                                title = { Text("Nuevo evento") },
                                text = {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedTextField(evName, { evName = it }, label = { Text("Nombre") })
                                        OutlinedTextField(evDate, { evDate = it }, label = { Text("Fecha (YYYY-MM-DD)") })
                                        OutlinedTextField(evLoc, { evLoc = it }, label = { Text("Lugar") })
                                    }
                                },
                                confirmButton = {
                                    Button(onClick = {
                                        viewModel.saveEvent(null, evName, "", evDate, "09:00", evLoc, "")
                                        evName = ""; evLoc = ""; showNewEventDialog = false
                                    }) { Text("Guardar") }
                                },
                                dismissButton = {
                                    TextButton(onClick = {
                                        if (isEventFormDirty) {
                                            showDiscardChangesDialog = {
                                                evName = ""; evLoc = ""; showNewEventDialog = false
                                            }
                                        } else {
                                            showNewEventDialog = false
                                        }
                                    }) { Text("Cancelar") }
                                }
                            )
                        }
                    } else {
                        val eventAtts = attendances.filter { it.eventId == activeEvent.id }
                        val peopleMap = people.associateBy { it.id }
                        val stats = AttendanceDomain.calculateStats(eventAtts)
                        val assignedIds = eventAtts.map { it.personId }.toSet()
                        val availablePeople = people.filter { it.id !in assignedIds }

                        LazyColumn(
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            item {
                                TextButton(onClick = { selectedEventId = null }) {
                                    Icon(Icons.Default.ArrowBack, contentDescription = null)
                                    Spacer(Modifier.width(4.dp))
                                    Text("Volver a eventos")
                                }
                                Text(activeEvent.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                Text(
                                    "Total: ${stats.total} · Confirmados: ${stats.confirmados} · Asistieron: ${stats.asistieron} · ${String.format("%.1f%%", stats.effectiveAttendancePercentage)}",
                                    color = GreenSecondary,
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Spacer(Modifier.height(8.dp))
                                Button(
                                    onClick = {
                                        selectedParticipantIds.clear()
                                        showAddParticipantsDialog = true
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Default.PersonAdd, contentDescription = null)
                                    Spacer(Modifier.width(8.dp))
                                    Text("Agregar participantes del directorio")
                                }
                            }
                            items(eventAtts, key = { it.id }) { att ->
                                val person = peopleMap[att.personId]
                                Card {
                                    Column(Modifier.padding(12.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text("${person?.fullName ?: "Desconocido"} — ${att.status.labelEs}", fontWeight = FontWeight.SemiBold)
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            if (att.status != AttendanceStatus.CONFIRMADO && att.status != AttendanceStatus.ASISTIO) {
                                                OutlinedButton(onClick = { viewModel.confirmAttendance(att.id) }) {
                                                    Text("Confirmar")
                                                }
                                            }
                                            if (att.status != AttendanceStatus.ASISTIO) {
                                                Button(onClick = { viewModel.markEffectiveAttendance(att.id) }) {
                                                    Text("Asistió")
                                                }
                                            }
                                            OutlinedButton(onClick = {
                                                editingAttendance = att
                                                draftAttStatus = att.status
                                                draftAttNote = att.notes
                                            }) {
                                                Text("Gestionar")
                                            }
                                            IconButton(onClick = { viewModel.revertOperation(att.id) }) {
                                                Icon(Icons.Default.Undo, contentDescription = "Revertir")
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (showAddParticipantsDialog) {
                            AlertDialog(
                                onDismissRequest = { showAddParticipantsDialog = false },
                                title = { Text("Agregar participantes") },
                                text = {
                                    if (availablePeople.isEmpty()) {
                                        Text("Todo el personal registrado ya forma parte de este evento. Puedes registrar más personas en la pestaña Personal.")
                                    } else {
                                        LazyColumn(
                                            modifier = Modifier.heightIn(max = 320.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            items(availablePeople, key = { it.id }) { person ->
                                                val isChecked = person.id in selectedParticipantIds
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clickable {
                                                            if (isChecked) selectedParticipantIds.remove(person.id)
                                                            else selectedParticipantIds.add(person.id)
                                                        }
                                                        .padding(vertical = 4.dp)
                                                ) {
                                                    Checkbox(
                                                        checked = isChecked,
                                                        onCheckedChange = { checked ->
                                                            if (checked) {
                                                                if (person.id !in selectedParticipantIds) selectedParticipantIds.add(person.id)
                                                            } else {
                                                                selectedParticipantIds.remove(person.id)
                                                            }
                                                        }
                                                    )
                                                    Column {
                                                        Text(person.fullName, fontWeight = FontWeight.Medium)
                                                        if (person.department.isNotBlank() || person.employeeNumber.isNotBlank()) {
                                                            Text(
                                                                "${person.department.ifBlank { "Sin área" }} · ${person.employeeNumber.ifBlank { "Sin ID" }}",
                                                                style = MaterialTheme.typography.bodySmall
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                },
                                confirmButton = {
                                    if (availablePeople.isNotEmpty()) {
                                        Button(
                                            enabled = selectedParticipantIds.isNotEmpty(),
                                            onClick = {
                                                viewModel.addPeopleToEvent(activeEvent.id, selectedParticipantIds.toList())
                                                showAddParticipantsDialog = false
                                            }
                                        ) {
                                            Text("Agregar (${selectedParticipantIds.size})")
                                        }
                                    }
                                },
                                dismissButton = {
                                    TextButton(onClick = { showAddParticipantsDialog = false }) {
                                        Text("Cerrar")
                                    }
                                }
                            )
                        }
                    }
                }

                BottomTab.PERSONAL -> {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
                            Text("Directorio de personal sin duplicados", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            OutlinedTextField(personFullName, { personFullName = it }, label = { Text("Nombre completo") }, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(personEmpNum, { personEmpNum = it }, label = { Text("N° Empleado (opcional)") }, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(personDept, { personDept = it }, label = { Text("Departamento") }, modifier = Modifier.fillMaxWidth())
                            Spacer(Modifier.height(6.dp))
                            Button(onClick = {
                                viewModel.savePerson(null, personFullName, personEmpNum, "", personDept, "")
                                personFullName = ""; personEmpNum = ""; personDept = ""
                            }, modifier = Modifier.fillMaxWidth()) {
                                Text("Registrar personal")
                            }
                        }
                        items(people, key = { it.id }) { p ->
                            Card {
                                Row(
                                    Modifier.padding(14.dp).fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text(p.fullName, fontWeight = FontWeight.Bold)
                                        Text("${p.department.ifBlank { "Sin área" }} · ${p.employeeNumber.ifBlank { "Sin ID" }}", style = MaterialTheme.typography.bodySmall)
                                    }
                                    IconButton(onClick = { viewModel.deletePerson(p) }) {
                                        Icon(Icons.Default.Delete, contentDescription = "Eliminar")
                                    }
                                }
                            }
                        }
                    }
                }

                BottomTab.REPORTES -> {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item {
                            Text("Reportes Excel, PDF y WhatsApp", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        }
                        items(events, key = { it.id }) { ev ->
                            Card {
                                Column(Modifier.padding(16.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(ev.name, fontWeight = FontWeight.Bold)
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(onClick = { viewModel.exportAndShareExcel(ev) }) {
                                            Text("Excel XLSX")
                                        }
                                        OutlinedButton(onClick = { viewModel.exportAndSharePdf(ev, PdfOrientation.PORTRAIT) }) {
                                            Text("PDF")
                                        }
                                        OutlinedButton(onClick = { viewModel.exportAndSharePdf(ev, PdfOrientation.PORTRAIT, "com.whatsapp") }) {
                                            Text("WhatsApp")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                BottomTab.CONFIG -> {
                    var commName by remember(settings) { mutableStateOf(settings.commercialName) }
                    var orgName by remember(settings) { mutableStateOf(settings.organizationName) }

                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item {
                            Text("Identidad y Respaldos", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            OutlinedTextField(commName, { commName = it }, label = { Text("Nombre comercial") }, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(orgName, { orgName = it }, label = { Text("Organización") }, modifier = Modifier.fillMaxWidth())
                            Spacer(Modifier.height(6.dp))
                            Button(onClick = { viewModel.saveBranding(commName, orgName, settings.logoBase64) }, modifier = Modifier.fillMaxWidth()) {
                                Text("Guardar configuración")
                            }
                        }
                        item {
                            HorizontalDivider()
                            Spacer(Modifier.height(8.dp))
                            Button(onClick = { viewModel.exportFullBackupAndShare() }, modifier = Modifier.fillMaxWidth()) {
                                Text("EXPORTAR RESPALDO COMPLETO (.zip)")
                            }
                            Spacer(Modifier.height(8.dp))
                            OutlinedButton(onClick = { zipPickerLauncher.launch(arrayOf("application/zip", "*/*")) }, modifier = Modifier.fillMaxWidth()) {
                                Text("IMPORTAR RESPALDO (.zip)")
                            }
                        }
                    }

                    backupPreview?.let { preview ->
                        AlertDialog(
                            onDismissRequest = { viewModel.clearBackupPreview() },
                            title = { Text(if (preview.validIntegrity) "Resumen de respaldo" else "Respaldo inválido") },
                            text = {
                                if (!preview.validIntegrity) {
                                    Text(preview.errorMessage ?: "Error desconocido")
                                } else {
                                    val m = preview.manifest!!
                                    Text(
                                        "Eventos: ${m.eventsCount} (${preview.duplicateEventsCount} existentes)\n" +
                                        "Personal: ${m.peopleCount} (${preview.duplicatePeopleCount} existentes)\n" +
                                        "Asistencias: ${m.attendancesCount}\n" +
                                        "Historial: ${m.historyCount}"
                                    )
                                }
                            },
                            confirmButton = {
                                if (preview.validIntegrity) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        TextButton(onClick = { viewModel.confirmRestoreBackup(RestoreMode.MERGE_SKIP_DUPLICATES) }) {
                                            Text("Combinar")
                                        }
                                        Button(onClick = { viewModel.confirmRestoreBackup(RestoreMode.REPLACE_ALL) }) {
                                            Text("Restaurar todo")
                                        }
                                    }
                                }
                            },
                            dismissButton = {
                                TextButton(onClick = { viewModel.clearBackupPreview() }) { Text("Cerrar") }
                            }
                        )
                    }
                }
            }

            // Diálogo de confirmación de asistencia del personal con validación de cambios sin guardar
            editingAttendance?.let { currentAtt ->
                AlertDialog(
                    onDismissRequest = {
                        if (isAttendanceDirty) {
                            showDiscardChangesDialog = { editingAttendance = null }
                        } else {
                            editingAttendance = null
                        }
                    },
                    title = { Text("Confirmación de asistencia") },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            AttendanceStatus.entries.forEach { st ->
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    RadioButton(
                                        selected = draftAttStatus == st,
                                        onClick = { draftAttStatus = st }
                                    )
                                    Text(st.labelEs)
                                }
                            }
                            OutlinedTextField(
                                value = draftAttNote,
                                onValueChange = { draftAttNote = it },
                                label = { Text("Observaciones") },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    },
                    confirmButton = {
                        Button(onClick = {
                            when (draftAttStatus) {
                                AttendanceStatus.CONFIRMADO -> viewModel.confirmAttendance(currentAtt.id)
                                AttendanceStatus.ASISTIO -> viewModel.markEffectiveAttendance(currentAtt.id)
                                AttendanceStatus.NO_ASISTIO -> viewModel.markNoShow(currentAtt.id)
                                AttendanceStatus.CANCELADO -> viewModel.cancelParticipation(currentAtt.id)
                                AttendanceStatus.PENDIENTE -> viewModel.revertOperation(currentAtt.id)
                            }
                            editingAttendance = null
                        }) { Text("Guardar cambios") }
                    },
                    dismissButton = {
                        TextButton(onClick = {
                            if (isAttendanceDirty) {
                                showDiscardChangesDialog = { editingAttendance = null }
                            } else {
                                editingAttendance = null
                            }
                        }) { Text("Cancelar") }
                    }
                )
            }

            // Diálogo de confirmación: salir sin guardar cambios
            showDiscardChangesDialog?.let { discardAction ->
                AlertDialog(
                    onDismissRequest = { showDiscardChangesDialog = null },
                    title = { Text("¿Salir sin guardar cambios?") },
                    text = { Text("Hay modificaciones pendientes por guardar. Si retrocedes ahora, se perderán los cambios.") },
                    confirmButton = {
                        Button(onClick = {
                            showDiscardChangesDialog = null
                            discardAction()
                        }) { Text("Salir sin guardar") }
                    },
                    dismissButton = {
                        TextButton(onClick = { showDiscardChangesDialog = null }) { Text("Seguir editando") }
                    }
                )
            }

            // Diálogo de confirmación de salida en pantalla principal
            if (showExitConfirmDialog) {
                AlertDialog(
                    onDismissRequest = { showExitConfirmDialog = false },
                    title = { Text("¿Salir de Control de Asistencia?") },
                    text = { Text("¿Deseas cerrar la aplicación? Todos tus datos permanecen guardados en el dispositivo.") },
                    confirmButton = {
                        Button(onClick = {
                            showExitConfirmDialog = false
                            (context as? Activity)?.finish()
                        }) { Text("Salir") }
                    },
                    dismissButton = {
                        TextButton(onClick = { showExitConfirmDialog = false }) { Text("Cancelar") }
                    }
                )
            }
        }
    }
}

@Composable
private fun StatCard(label: String, value: String, modifier: Modifier = Modifier) {
    Card(modifier = modifier) {
        Column(Modifier.padding(12.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall)
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = GreenPrimary)
        }
    }
}
