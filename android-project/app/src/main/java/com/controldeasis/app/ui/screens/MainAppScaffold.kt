package com.controldeasis.app.ui.screens

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.controldeasis.app.data.local.EventEntity
import com.controldeasis.app.data.local.PersonEntity
import com.controldeasis.app.domain.EventReportScope
import com.controldeasis.app.export.PdfOrientation
import com.controldeasis.app.ui.components.BrandEmblemImage
import com.controldeasis.app.ui.components.ConfirmActionDialog
import com.controldeasis.app.ui.theme.*
import com.controldeasis.app.ui.viewmodel.MainViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class BottomTab(val label: String) {
    INICIO("Inicio"),
    EVENTOS("Eventos"),
    PERSONAL("Personal"),
    REPORTES("Reportes"),
    CONFIG("Configuración")
}

@Composable
fun MainAppScaffold(viewModel: MainViewModel) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val isTablet = LocalConfiguration.current.screenWidthDp >= 600

    val events by viewModel.events.collectAsState()
    val people by viewModel.people.collectAsState()
    val attendances by viewModel.attendances.collectAsState()
    val history by viewModel.history.collectAsState()
    val settings by viewModel.settings.collectAsState()
    val statusMsg by viewModel.statusMessage.collectAsState()
    val backupPreview by viewModel.backupPreview.collectAsState()

    var showSplash by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        delay(900)
        showSplash = false
    }

    // Pantalla de carga inicial con el emblema oficial
    if (showSplash) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(DarkSplashBg),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.padding(24.dp)
            ) {
                BrandEmblemImage(
                    logoBase64 = settings.logoBase64,
                    size = 140.dp,
                    borderColor = AmberEmblemBorder.copy(alpha = 0.75f),
                    borderWidth = 2.dp,
                    contentDescription = "Emblema Seguridad en Espectáculos YAZART"
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "YAZART SEGURIDAD EN ESPECTACULOS",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = PureWhite,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = settings.commercialName.ifBlank { "Control de Asistencia" },
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color(0xFFD1D5DB),
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(6.dp))
                CircularProgressIndicator(color = GreenPrimary, strokeWidth = 3.dp)
                Text(
                    text = "Cargando base de datos local...",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF9CA3AF)
                )
            }
        }
        return
    }

    var currentTab by remember { mutableStateOf(BottomTab.INICIO) }
    val tabBackStack = remember { mutableStateListOf<BottomTab>() }
    var selectedEventId by remember { mutableStateOf<String?>(null) }

    // Modales globales de Evento y Personal (accesibles desde Inicio, Encabezado, Eventos, Detalle y Personal)
    var showEventModal by remember { mutableStateOf(false) }
    var editingEvent by remember { mutableStateOf<EventEntity?>(null) }
    var defaultEventDate by remember { mutableStateOf<String?>(null) }

    var showPersonModal by remember { mutableStateOf(false) }
    var editingPerson by remember { mutableStateOf<PersonEntity?>(null) }

    var showExitConfirmDialog by remember { mutableStateOf(false) }
    var pendingLogoOverride by remember { mutableStateOf<Pair<Boolean, String?>?>(null) }
    var pendingExportSuccessMsg by remember { mutableStateOf("Archivo guardado correctamente.") }

    fun navigateToTab(nextTab: BottomTab) {
        if (nextTab != currentTab) {
            tabBackStack.add(currentTab)
            currentTab = nextTab
            if (nextTab != BottomTab.EVENTOS) selectedEventId = null
        }
    }

    fun openEventDetail(eventId: String) {
        if (currentTab != BottomTab.EVENTOS) {
            tabBackStack.add(currentTab)
            currentTab = BottomTab.EVENTOS
        }
        selectedEventId = eventId
    }

    fun openNewEventModal(dateOverride: String? = null) {
        editingEvent = null
        defaultEventDate = dateOverride
        showEventModal = true
    }

    fun openEditEventModal(event: EventEntity) {
        editingEvent = event
        defaultEventDate = null
        showEventModal = true
    }

    fun openNewPersonModal() {
        editingPerson = null
        showPersonModal = true
    }

    fun openEditPersonModal(person: PersonEntity) {
        editingPerson = person
        showPersonModal = true
    }

    // Manejador centralizado del botón de retroceso del dispositivo Android
    BackHandler {
        when {
            showExitConfirmDialog -> showExitConfirmDialog = false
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

    // Launchers de archivos (SAF para guardar Excel/PDF/Backup ZIP e importar ZIP / Logo)
    val saveDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*")
    ) { uri ->
        if (uri != null) {
            viewModel.savePendingFileToUri(uri, pendingExportSuccessMsg)
        } else {
            viewModel.clearPendingExportFile()
        }
    }

    val zipPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.inspectBackupZip(uri)
    }

    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            coroutineScope.launch {
                val b64 = viewModel.encodeImageUriToBase64(uri)
                if (b64 != null) {
                    pendingLogoOverride = true to b64
                } else {
                    viewModel.showMessage("No se pudo leer la imagen seleccionada.")
                }
            }
        }
    }

    fun triggerDownloadExcel(ev: EventEntity, scope: EventReportScope = EventReportScope.TODOS) {
        coroutineScope.launch {
            val file = viewModel.generateExcelFile(ev, scope)
            pendingExportSuccessMsg = "Archivo Excel \"${file.name}\" guardado."
            saveDocumentLauncher.launch(file.name)
        }
    }

    fun triggerDownloadPdf(
        ev: EventEntity,
        orientation: PdfOrientation,
        includeSignatures: Boolean,
        scope: EventReportScope = EventReportScope.TODOS
    ) {
        coroutineScope.launch {
            val file = viewModel.generatePdfFile(ev, orientation, includeSignatures, scope)
            pendingExportSuccessMsg = "Reporte PDF \"${file.name}\" guardado."
            saveDocumentLauncher.launch(file.name)
        }
    }

    fun triggerDownloadBackupZip() {
        coroutineScope.launch {
            val file = viewModel.generateBackupZipFile()
            pendingExportSuccessMsg = "Respaldo completo \"${file.name}\" guardado."
            saveDocumentLauncher.launch(file.name)
        }
    }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(statusMsg) {
        statusMsg?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearStatus()
        }
    }

    Row(modifier = Modifier.fillMaxSize().background(BackgroundSlate)) {
        // Barra lateral permanente en tabletas (>= 600dp), igual al preview
        if (isTablet) {
            Surface(
                color = PureWhite,
                modifier = Modifier
                    .width(240.dp)
                    .fillMaxHeight()
            ) {
                Column(modifier = Modifier.fillMaxHeight()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(16.dp)
                    ) {
                        BrandEmblemImage(logoBase64 = settings.logoBase64, size = 40.dp)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = settings.commercialName,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = DarkGrayText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = settings.organizationName,
                                style = MaterialTheme.typography.labelSmall,
                                color = MutedGrayText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    HorizontalDivider(color = BorderGray)
                    Column(
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .weight(1f)
                            .padding(12.dp)
                    ) {
                        BottomTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationDrawerItem(
                                selected = selected,
                                onClick = { navigateToTab(tab) },
                                icon = { Icon(tabIcon(tab), contentDescription = tab.label) },
                                label = { Text(tab.label, fontWeight = FontWeight.Medium) },
                                colors = NavigationDrawerItemDefaults.colors(
                                    selectedContainerColor = GreenPrimary,
                                    selectedIconColor = PureWhite,
                                    selectedTextColor = PureWhite,
                                    unselectedContainerColor = Color.Transparent,
                                    unselectedIconColor = DarkGrayText,
                                    unselectedTextColor = DarkGrayText
                                ),
                                shape = RoundedCornerShape(12.dp)
                            )
                        }
                    }
                    HorizontalDivider(color = BorderGray)
                    Column(modifier = Modifier.padding(16.dp)) {
                        Button(
                            onClick = { openNewEventModal() },
                            colors = ButtonDefaults.buttonColors(containerColor = GreenSecondary, contentColor = PureWhite),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Nuevo evento", fontWeight = FontWeight.SemiBold)
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "Operación 100% sin conexión",
                            style = MaterialTheme.typography.labelSmall,
                            color = MutedGrayText,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
            VerticalDivider(color = BorderGray)
        }

        Scaffold(
            containerColor = BackgroundSlate,
            topBar = {
                Surface(color = PureWhite) {
                    Column {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .statusBarsPadding()
                                .height(60.dp)
                                .padding(horizontal = 12.dp)
                        ) {
                            // Izquierda: nombre comercial o botón Atrás si estamos en otro tab/detalle
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .align(Alignment.CenterStart)
                                    .fillMaxWidth(0.34f)
                            ) {
                                Text(
                                    text = if (isTablet) currentTab.label else settings.commercialName,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = DarkGrayText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            // Centro: Emblema centrado en la parte superior + leyenda "YAZART" sin obstruir botones
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.align(Alignment.Center)
                            ) {
                                BrandEmblemImage(
                                    logoBase64 = settings.logoBase64,
                                    size = 36.dp,
                                    contentDescription = "Emblema YAZART"
                                )
                                Text(
                                    text = "YAZART",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = DarkGrayText
                                )
                            }

                            // Derecha: botón rápido "+ Evento" / "+ Crear evento"
                            Button(
                                onClick = { openNewEventModal() },
                                colors = ButtonDefaults.buttonColors(containerColor = GreenPrimary, contentColor = PureWhite),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .align(Alignment.CenterEnd)
                                    .heightIn(min = 40.dp)
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = if (isTablet) "Crear evento" else "Evento",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                        HorizontalDivider(color = BorderGray)
                    }
                }
            },
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (!isTablet) {
                    Surface(color = PureWhite) {
                        Column {
                            HorizontalDivider(color = BorderGray)
                            NavigationBar(
                                containerColor = PureWhite,
                                tonalElevation = 0.dp
                            ) {
                                BottomTab.entries.forEach { tab ->
                                    val selected = currentTab == tab
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { navigateToTab(tab) },
                                        icon = { Icon(tabIcon(tab), contentDescription = tab.label) },
                                        label = {
                                            Text(
                                                text = tab.label,
                                                maxLines = 1,
                                                softWrap = false,
                                                overflow = TextOverflow.Ellipsis,
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                            )
                                        },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = GreenPrimary,
                                            selectedTextColor = GreenSecondary,
                                            indicatorColor = GreenSoftBg,
                                            unselectedIconColor = MutedGrayText,
                                            unselectedTextColor = MutedGrayText
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .padding(innerPadding)
                    .fillMaxSize()
            ) {
                when (currentTab) {
                    BottomTab.INICIO -> {
                        InicioScreen(
                            events = events,
                            people = people,
                            attendances = attendances,
                            settings = settings,
                            onNavigateTab = { navigateToTab(it) },
                            onOpenEvent = { openEventDetail(it) },
                            onCreateEvent = { openNewEventModal() },
                            onCreatePerson = { openNewPersonModal() }
                        )
                    }

                    BottomTab.EVENTOS -> {
                        val activeEvent = selectedEventId?.let { id -> events.find { it.id == id } }
                        if (activeEvent != null) {
                            EventDetailScreen(
                                event = activeEvent,
                                people = people,
                                attendances = attendances,
                                history = history,
                                settings = settings,
                                onBack = { selectedEventId = null },
                                onEditEvent = { openEditEventModal(it) },
                                onDownloadExcel = { ev, scope -> triggerDownloadExcel(ev, scope) },
                                onDownloadPdf = { ev, scope -> triggerDownloadPdf(ev, PdfOrientation.PORTRAIT, true, scope) },
                                onShareExcel = { ev, scope -> viewModel.exportAndShareExcel(ev, scope) },
                                onSharePdf = { ev, scope -> viewModel.exportAndSharePdf(ev, PdfOrientation.PORTRAIT, true, scope) },
                                onShareWhatsAppText = { viewModel.shareSummaryTextViaWhatsApp(it) },
                                onAddPeopleToEvent = { evId, ids -> viewModel.addPeopleToEvent(evId, ids) },
                                onCreatePersonAndAdd = { evId, fullName, emp, phone, dept, gender, height, shirtSize ->
                                    viewModel.createPersonAndAddToEvent(evId, fullName, emp, phone, dept, gender, height, shirtSize)
                                },
                                onTransitionAttendance = { attId, status, label, note ->
                                    viewModel.transitionAttendance(attId, status, label, note)
                                },
                                onRevertAttendance = { viewModel.revertOperation(it) },
                                onRemoveAttendanceRecord = { viewModel.removeAttendanceRecord(it) }
                            )
                        } else {
                            EventosScreen(
                                events = events,
                                attendances = attendances,
                                onOpenEvent = { openEventDetail(it) },
                                onCreateEvent = { date -> openNewEventModal(date) },
                                onEditEvent = { openEditEventModal(it) },
                                onDuplicateEvent = { evId, copy -> viewModel.duplicateEvent(evId, copy) },
                                onDeleteEvent = { viewModel.deleteEvent(it) }
                            )
                        }
                    }

                    BottomTab.PERSONAL -> {
                        PersonalScreen(
                            people = people,
                            attendances = attendances,
                            events = events,
                            onCreatePerson = { openNewPersonModal() },
                            onEditPerson = { openEditPersonModal(it) },
                            onDeletePerson = { viewModel.deletePerson(it) },
                            onOpenEvent = { openEventDetail(it) }
                        )
                    }

                    BottomTab.REPORTES -> {
                        ReportesScreen(
                            events = events,
                            people = people,
                            attendances = attendances,
                            settings = settings,
                            onDownloadExcel = { ev, scope -> triggerDownloadExcel(ev, scope) },
                            onShareExcel = { ev, scope -> viewModel.exportAndShareExcel(ev, scope) },
                            onDownloadPdf = { ev, orient, sig, scope -> triggerDownloadPdf(ev, orient, sig, scope) },
                            onSharePdf = { ev, orient, sig, scope -> viewModel.exportAndSharePdf(ev, orient, sig, scope) },
                            onOpenWhatsApp = { viewModel.shareSummaryTextViaWhatsApp(it) },
                            onCopySummary = { viewModel.copySummaryText(it) }
                        )
                    }

                    BottomTab.CONFIG -> {
                        ConfiguracionScreen(
                            settings = settings,
                            eventsCount = events.size,
                            peopleCount = people.size,
                            attendancesCount = attendances.size,
                            backupPreview = backupPreview,
                            onSelectLogoImage = { imagePickerLauncher.launch("image/*") },
                            pendingLogoOverride = pendingLogoOverride,
                            onResetPendingLogo = { pendingLogoOverride = null },
                            onSaveBranding = { comm, org, logo ->
                                viewModel.saveBranding(comm, org, logo)
                            },
                            onExportBackupDownload = { triggerDownloadBackupZip() },
                            onShareBackupZip = { viewModel.exportFullBackupAndShare() },
                            onPickBackupZip = { zipPickerLauncher.launch(arrayOf("application/zip", "*/*")) },
                            onCancelBackupPreview = { viewModel.clearBackupPreview() },
                            onConfirmRestore = { mode -> viewModel.confirmRestoreBackup(mode) }
                        )
                    }
                }
            }
        }
    }

    // Modal Crear / Editar Evento con confirmación al retroceder sin guardar
    if (showEventModal) {
        EventFormDialog(
            initialEvent = editingEvent,
            defaultDate = defaultEventDate,
            onDismiss = { showEventModal = false },
            onSave = { id, name, desc, date, time, location, notes ->
                viewModel.saveEventSync(id, name, desc, date, time, location, notes)
            },
            coroutineScope = coroutineScope
        )
    }

    // Modal Crear / Editar Persona con detección de duplicados, foto de ID y confirmación al retroceder sin guardar
    if (showPersonModal) {
        PersonFormDialog(
            initialPerson = editingPerson,
            existingPeople = people,
            attendances = attendances,
            events = events,
            onDismiss = { showPersonModal = false },
            onCreateTempCameraUri = { viewModel.createTempIdCameraUri() },
            onSaveCameraPhoto = { tempUri, tempFile, name ->
                viewModel.saveCapturedIdPhoto(tempUri, tempFile, name)
            },
            onSaveGalleryPhoto = { galleryUri, name ->
                viewModel.saveGalleryIdPhoto(galleryUri, name)
            },
            onSave = { id, fullName, emp, phone, dept, notes, idPhotoUri, gender, height, shirtSize ->
                viewModel.savePersonSync(id, fullName, emp, phone, dept, notes, idPhotoUri, gender, height, shirtSize)
            },
            coroutineScope = coroutineScope
        )
    }

    // Diálogo de confirmación de salida en la pantalla principal
    if (showExitConfirmDialog) {
        ConfirmActionDialog(
            title = "¿Salir de Control de Asistencia?",
            message = "¿Deseas salir de la aplicación? Todos tus eventos y registros permanecen guardados localmente.",
            cancelLabel = "Permanecer",
            confirmLabel = "Salir",
            onDismiss = { showExitConfirmDialog = false },
            onConfirm = {
                showExitConfirmDialog = false
                (context as? Activity)?.finish()
            }
        )
    }
}

private fun tabIcon(tab: BottomTab) = when (tab) {
    BottomTab.INICIO -> Icons.Default.Home
    BottomTab.EVENTOS -> Icons.Default.CalendarMonth
    BottomTab.PERSONAL -> Icons.Default.People
    BottomTab.REPORTES -> Icons.Default.TableView
    BottomTab.CONFIG -> Icons.Default.Settings
}
