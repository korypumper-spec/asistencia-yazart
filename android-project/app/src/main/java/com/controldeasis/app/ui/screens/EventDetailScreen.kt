package com.controldeasis.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.controldeasis.app.data.local.*
import com.controldeasis.app.domain.AttendanceDomain
import com.controldeasis.app.domain.EventReportScope
import com.controldeasis.app.ui.components.CardPanel
import com.controldeasis.app.ui.components.ConfirmActionDialog
import com.controldeasis.app.ui.components.KpiMetricTile
import com.controldeasis.app.ui.components.SegmentedToggleRow
import com.controldeasis.app.ui.theme.*
import kotlinx.coroutines.launch
import java.util.Locale

private enum class DetailSubTab { LISTA, HISTORIAL }
private enum class StatusFilterOption(val labelEs: String) {
    TODOS("Todos"),
    PENDIENTE("Pendiente"),
    CONFIRMADO("Confirmado"),
    ASISTIO("Asistió"),
    NO_ASISTIO("No asistió"),
    CANCELADO("Cancelado")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EventDetailScreen(
    event: EventEntity,
    people: List<PersonEntity>,
    attendances: List<AttendanceEntity>,
    history: List<AttendanceHistoryEntity>,
    settings: AppSettingsEntity,
    onBack: () -> Unit,
    onEditEvent: (EventEntity) -> Unit,
    onDownloadExcel: (EventEntity, EventReportScope) -> Unit,
    onDownloadPdf: (EventEntity, EventReportScope) -> Unit,
    onShareExcel: (EventEntity, EventReportScope) -> Unit,
    onSharePdf: (EventEntity, EventReportScope) -> Unit,
    onShareWhatsAppText: (String) -> Unit,
    onAddPeopleToEvent: (String, List<String>) -> Unit,
    onCreatePersonAndAdd: suspend (String, String, String, String, String, String, String, String) -> Result<PersonEntity>,
    onTransitionAttendance: (String, AttendanceStatus, String, String?) -> Unit,
    onRevertAttendance: (String) -> Unit,
    onRemoveAttendanceRecord: (String) -> Unit
) {
    val coroutineScope = rememberCoroutineScope()
    val peopleMap = remember(people) { people.associateBy { it.id } }
    val eventAttendances = remember(attendances, event.id) { attendances.filter { it.eventId == event.id } }
    val stats = remember(eventAttendances) { AttendanceDomain.calculateStats(eventAttendances) }
    val eventHistory = remember(history, event.id) {
        history.filter { it.eventId == event.id }.sortedByDescending { it.timestamp }
    }
    val enrolledPersonIds = remember(eventAttendances) { eventAttendances.map { it.personId }.toSet() }
    val lifecycle = AttendanceDomain.getEventLifecycleState(event)

    var subTab by remember { mutableStateOf(DetailSubTab.LISTA) }
    var search by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf(StatusFilterOption.TODOS) }

    var addModalOpen by remember { mutableStateOf(false) }
    var shareModalOpen by remember { mutableStateOf(false) }
    var excelMenuOpen by remember { mutableStateOf(false) }
    var pdfMenuOpen by remember { mutableStateOf(false) }
    var shareScope by remember { mutableStateOf(EventReportScope.TODOS) }
    var attModalRecord by remember { mutableStateOf<AttendanceEntity?>(null) }

    val filteredParticipants = remember(eventAttendances, peopleMap, search, statusFilter) {
        val q = search.trim().lowercase()
        eventAttendances.filter { att ->
            val matchesStatus = when (statusFilter) {
                StatusFilterOption.TODOS -> true
                StatusFilterOption.PENDIENTE -> att.status == AttendanceStatus.PENDIENTE
                StatusFilterOption.CONFIRMADO -> att.status == AttendanceStatus.CONFIRMADO
                StatusFilterOption.ASISTIO -> att.status == AttendanceStatus.ASISTIO
                StatusFilterOption.NO_ASISTIO -> att.status == AttendanceStatus.NO_ASISTIO
                StatusFilterOption.CANCELADO -> att.status == AttendanceStatus.CANCELADO
            }
            val person = peopleMap[att.personId] ?: return@filter false
            val matchesQuery = q.isEmpty() ||
                person.fullName.lowercase().contains(q) ||
                person.department.lowercase().contains(q) ||
                person.employeeNumber.lowercase().contains(q)
            matchesStatus && matchesQuery
        }.sortedBy { peopleMap[it.personId]?.fullName?.lowercase() ?: "" }
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        // Encabezado, acciones de exportación y estadísticas automáticas
        item {
            CardPanel {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Button(
                        onClick = onBack,
                        colors = ButtonDefaults.buttonColors(containerColor = LightGraySurface, contentColor = DarkGrayText),
                        shape = RoundedCornerShape(12.dp),
                        elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp)
                    ) {
                        Icon(Icons.Default.ArrowBack, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Volver a eventos", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    }
                    OutlinedButton(
                        onClick = { onEditEvent(event) },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, BorderGray)
                    ) {
                        Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp), tint = DarkGrayText)
                        Spacer(Modifier.width(4.dp))
                        Text("Editar", color = DarkGrayText, style = MaterialTheme.typography.labelMedium)
                    }
                    Box {
                        OutlinedButton(
                            onClick = { excelMenuOpen = true },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, BorderGray)
                        ) {
                            Icon(Icons.Default.TableView, contentDescription = null, modifier = Modifier.size(16.dp), tint = GreenSecondary)
                            Spacer(Modifier.width(4.dp))
                            Text("Excel", color = GreenSecondary, style = MaterialTheme.typography.labelMedium)
                            Icon(Icons.Default.ArrowDropDown, contentDescription = null, modifier = Modifier.size(16.dp), tint = GreenSecondary)
                        }
                        DropdownMenu(
                            expanded = excelMenuOpen,
                            onDismissRequest = { excelMenuOpen = false }
                        ) {
                            EventReportScope.entries.forEach { scope ->
                                val cnt = AttendanceDomain.countForReportScope(eventAttendances, scope)
                                DropdownMenuItem(
                                    text = { Text("${scope.labelEs} ($cnt)") },
                                    onClick = {
                                        excelMenuOpen = false
                                        onDownloadExcel(event, scope)
                                    }
                                )
                            }
                        }
                    }
                    Box {
                        OutlinedButton(
                            onClick = { pdfMenuOpen = true },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, BorderGray)
                        ) {
                            Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp), tint = DarkGrayText)
                            Spacer(Modifier.width(4.dp))
                            Text("PDF", color = DarkGrayText, style = MaterialTheme.typography.labelMedium)
                            Icon(Icons.Default.ArrowDropDown, contentDescription = null, modifier = Modifier.size(16.dp), tint = DarkGrayText)
                        }
                        DropdownMenu(
                            expanded = pdfMenuOpen,
                            onDismissRequest = { pdfMenuOpen = false }
                        ) {
                            EventReportScope.entries.forEach { scope ->
                                val cnt = AttendanceDomain.countForReportScope(eventAttendances, scope)
                                DropdownMenuItem(
                                    text = { Text("${scope.labelEs} ($cnt)") },
                                    onClick = {
                                        pdfMenuOpen = false
                                        onDownloadPdf(event, scope)
                                    }
                                )
                            }
                        }
                    }
                    Button(
                        onClick = { shareModalOpen = true },
                        colors = ButtonDefaults.buttonColors(containerColor = GreenPrimary, contentColor = PureWhite),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Compartir", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    }
                }

                Spacer(Modifier.height(14.dp))
                Text(
                    text = buildString {
                        append(lifecycle.labelEs)
                        append(" · ")
                        append(AttendanceDomain.formatSpanishDate(event.date))
                        if (event.time.isNotBlank()) append(" · ${event.time} hrs")
                        if (event.location.isNotBlank()) append(" · ${event.location}")
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MutedGrayText
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = event.name,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = DarkGrayText
                )
                if (event.description.isNotBlank() || event.notes.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = listOfNotNull(
                            event.description.takeIf { it.isNotBlank() },
                            event.notes.takeIf { it.isNotBlank() }?.let { "Obs.: $it" }
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MutedGrayText
                    )
                }

                Spacer(Modifier.height(14.dp))
                HorizontalDivider(color = LightGraySurface)
                Spacer(Modifier.height(12.dp))

                // 6 KPI tiles (2 rows of 3)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        KpiMetricTile("Total", stats.total.toString(), Modifier.weight(1f))
                        KpiMetricTile("Confirmados", stats.confirmados.toString(), Modifier.weight(1f), valueColor = GreenSecondary)
                        KpiMetricTile("Pendientes", stats.pendientes.toString(), Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        KpiMetricTile(
                            label = "Asistentes efectivos",
                            value = stats.asistieron.toString(),
                            modifier = Modifier.weight(1f),
                            valueColor = GreenPrimary,
                            containerColor = GreenSoftBg,
                            borderColor = GreenSoftBorder,
                            labelColor = GreenSecondary
                        )
                        KpiMetricTile("No asistió", stats.noAsistieron.toString(), Modifier.weight(1f), valueColor = AmberWarnText)
                        KpiMetricTile("Cancelados", stats.cancelados.toString(), Modifier.weight(1f), valueColor = RedDanger)
                    }
                }

                Spacer(Modifier.height(10.dp))

                // 2 barras de porcentaje automático
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    PercentageCard(
                        label = "% Confirmación",
                        pct = stats.confirmationPercentage,
                        barColor = GreenSecondary,
                        modifier = Modifier.weight(1f)
                    )
                    PercentageCard(
                        label = "% Asistencia efectiva",
                        pct = stats.effectiveAttendancePercentage,
                        barColor = GreenPrimary,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Selector Participantes / Historial + Agregar participantes
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SegmentedToggleRow(
                    options = listOf(
                        DetailSubTab.LISTA to "Participantes (${eventAttendances.size})",
                        DetailSubTab.HISTORIAL to "Historial (${eventHistory.size})"
                    ),
                    selected = subTab,
                    onSelect = { subTab = it },
                    backgroundColor = PureWhite
                )
                Button(
                    onClick = { addModalOpen = true },
                    colors = ButtonDefaults.buttonColors(containerColor = GreenPrimary, contentColor = PureWhite),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 44.dp)
                ) {
                    Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Agregar participantes", fontWeight = FontWeight.SemiBold)
                }
            }
        }

        if (subTab == DetailSubTab.LISTA) {
            item {
                CardPanel {
                    OutlinedTextField(
                        value = search,
                        onValueChange = { search = it },
                        placeholder = { Text("Buscar participante por nombre, área o número...", style = MaterialTheme.typography.bodySmall) },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = MutedGrayText) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                    ) {
                        SegmentedToggleRow(
                            options = StatusFilterOption.entries.map { it to it.labelEs },
                            selected = statusFilter,
                            onSelect = { statusFilter = it }
                        )
                    }
                }
            }

            if (filteredParticipants.isEmpty()) {
                item {
                    CardPanel(contentPadding = 24.dp) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = if (eventAttendances.isEmpty()) "Este evento aún no tiene participantes asignados" else "Ningún participante coincide con el filtro actual",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = DarkGrayText
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = if (eventAttendances.isEmpty()) "Agrega personal desde tu directorio único o registra una persona nueva sin duplicados." else "Ajusta el buscador o cambia el filtro de estado.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MutedGrayText
                            )
                        }
                    }
                }
            } else {
                items(filteredParticipants, key = { it.id }) { att ->
                    val person = peopleMap[att.personId] ?: return@items
                    val hasHistoryToRevert = history.any { it.attendanceId == att.id && it.previousStatus != null }
                    val statusColor = when (att.status) {
                        AttendanceStatus.CONFIRMADO -> GreenSecondary
                        AttendanceStatus.ASISTIO -> GreenPrimary
                        AttendanceStatus.NO_ASISTIO -> AmberWarnText
                        AttendanceStatus.CANCELADO -> RedDanger
                        AttendanceStatus.PENDIENTE -> MutedGrayText
                    }

                    CardPanel {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = when (att.status) {
                                    AttendanceStatus.PENDIENTE -> Icons.Default.Schedule
                                    AttendanceStatus.CONFIRMADO -> Icons.Default.HowToReg
                                    AttendanceStatus.ASISTIO -> Icons.Default.DoneAll
                                    AttendanceStatus.NO_ASISTIO -> Icons.Default.PersonOff
                                    AttendanceStatus.CANCELADO -> Icons.Default.Block
                                },
                                contentDescription = null,
                                tint = statusColor,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = att.status.labelEs,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = statusColor
                            )
                            Text("·", color = BorderStrong)
                            Text(
                                text = person.fullName,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = DarkGrayText
                            )
                        }

                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = buildString {
                                append(person.department.ifBlank { "Sin departamento" })
                                if (person.employeeNumber.isNotBlank()) append(" · Emp. ${person.employeeNumber}")
                                if (person.phone.isNotBlank()) append(" · Tel. ${person.phone}")
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MutedGrayText
                        )
                        Text(
                            text = "Confirmación: ${AttendanceDomain.formatSpanishDateTime(att.confirmedAt)} · Asist. efectiva: ${AttendanceDomain.formatSpanishDateTime(att.attendedAt)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MutedGrayText
                        )
                        if (att.notes.isNotBlank()) {
                            Text(
                                text = "Nota: ${att.notes}",
                                style = MaterialTheme.typography.labelSmall,
                                color = DarkGrayText
                            )
                        }

                        Spacer(Modifier.height(10.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (att.status != AttendanceStatus.CONFIRMADO && att.status != AttendanceStatus.ASISTIO) {
                                OutlinedButton(
                                    onClick = {
                                        onTransitionAttendance(att.id, AttendanceStatus.CONFIRMADO, "Confirmación de asistencia", null)
                                    },
                                    border = BorderStroke(1.dp, GreenPrimary),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        containerColor = GreenSoftBg,
                                        contentColor = GreenSecondary
                                    ),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.heightIn(min = 42.dp)
                                ) {
                                    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Confirmar", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                }
                            }

                            if (att.status != AttendanceStatus.ASISTIO) {
                                Button(
                                    onClick = {
                                        onTransitionAttendance(att.id, AttendanceStatus.ASISTIO, "Registro de asistencia efectiva", null)
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = GreenPrimary, contentColor = PureWhite),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.heightIn(min = 42.dp)
                                ) {
                                    Icon(Icons.Default.DoneAll, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Registrar asistencia", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                }
                            }

                            if (att.status == AttendanceStatus.PENDIENTE || att.status == AttendanceStatus.CONFIRMADO) {
                                Button(
                                    onClick = {
                                        onTransitionAttendance(att.id, AttendanceStatus.NO_ASISTIO, "Marcado como no asistió", null)
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = LightGraySurface, contentColor = DarkGrayText),
                                    shape = RoundedCornerShape(12.dp),
                                    elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                                    modifier = Modifier.heightIn(min = 42.dp)
                                ) {
                                    Icon(Icons.Default.PersonOff, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("No asistió", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                }
                            }

                            if (att.status != AttendanceStatus.CANCELADO) {
                                Button(
                                    onClick = {
                                        onTransitionAttendance(att.id, AttendanceStatus.CANCELADO, "Participación cancelada", null)
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = LightGraySurface, contentColor = DarkGrayText),
                                    shape = RoundedCornerShape(12.dp),
                                    elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                                    modifier = Modifier.heightIn(min = 42.dp)
                                ) {
                                    Icon(Icons.Default.Block, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Cancelar", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                }
                            }

                            OutlinedButton(
                                onClick = { attModalRecord = att },
                                border = BorderStroke(1.dp, BorderStrong),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.heightIn(min = 42.dp)
                            ) {
                                Icon(Icons.Default.AssignmentTurnedIn, contentDescription = null, tint = GreenPrimary, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Gestionar", color = DarkGrayText, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                            }

                            if (hasHistoryToRevert) {
                                OutlinedButton(
                                    onClick = { onRevertAttendance(att.id) },
                                    border = BorderStroke(1.dp, BorderStrong),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.heightIn(min = 42.dp)
                                ) {
                                    Icon(Icons.Default.Undo, contentDescription = null, tint = DarkGrayText, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Revertir", color = DarkGrayText, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                }
                            }

                            IconButton(onClick = { onRemoveAttendanceRecord(att.id) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Quitar participante", tint = MutedGrayText)
                            }
                        }
                    }
                }
            }
        } else {
            // Subpestaña Historial del evento
            item {
                CardPanel {
                    Text(
                        text = "Historial de movimientos del evento",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = DarkGrayText
                    )
                    Spacer(Modifier.height(8.dp))
                    HorizontalDivider(color = LightGraySurface)
                    if (eventHistory.isEmpty()) {
                        Text(
                            text = "Aún no se han registrado movimientos en este evento.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MutedGrayText,
                            modifier = Modifier.padding(vertical = 20.dp)
                        )
                    } else {
                        eventHistory.forEachIndexed { idx, h ->
                            val person = peopleMap[h.personId]
                            Column(modifier = Modifier.padding(vertical = 10.dp)) {
                                Text(
                                    text = "${person?.fullName ?: "Personal eliminado"} — ${h.actionLabel}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = DarkGrayText
                                )
                                Text(
                                    text = buildString {
                                        if (h.previousStatus != null) {
                                            append("${h.previousStatus.labelEs} -> ${h.newStatus.labelEs}")
                                        } else {
                                            append("Estado inicial: ${h.newStatus.labelEs}")
                                        }
                                        if (h.note.isNotBlank()) append(" · ${h.note}")
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MutedGrayText
                                )
                                Text(
                                    text = AttendanceDomain.formatSpanishDateTime(h.timestamp),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MutedGrayText
                                )
                            }
                            if (idx < eventHistory.lastIndex) {
                                HorizontalDivider(color = LightGraySurface)
                            }
                        }
                    }
                }
            }
        }
    }

    // Modal Agregar Participantes + Alta Rápida con guardia de cambios sin guardar
    if (addModalOpen) {
        AddParticipantsDialog(
            eventId = event.id,
            people = people,
            enrolledPersonIds = enrolledPersonIds,
            onDismiss = { addModalOpen = false },
            onAddSelected = { selected ->
                onAddPeopleToEvent(event.id, selected)
                addModalOpen = false
            },
            onCreateQuickPersonSync = onCreatePersonAndAdd
        )
    }

    // Modal Confirmación de Asistencia del Personal + Observaciones + guardia de cambios
    attModalRecord?.let { currentAtt ->
        AttendanceManageDialog(
            personName = peopleMap[currentAtt.personId]?.fullName ?: "Participante",
            record = currentAtt,
            onDismiss = { attModalRecord = null },
            onSave = { targetStatus, note ->
                val actionLabel = when (targetStatus) {
                    AttendanceStatus.PENDIENTE -> "Marcado como pendiente"
                    AttendanceStatus.CONFIRMADO -> "Confirmación de asistencia"
                    AttendanceStatus.ASISTIO -> "Registro de asistencia efectiva"
                    AttendanceStatus.NO_ASISTIO -> "Marcado como no asistió"
                    AttendanceStatus.CANCELADO -> "Participación cancelada"
                }
                onTransitionAttendance(currentAtt.id, targetStatus, actionLabel, note)
                attModalRecord = null
            }
        )
    }

    // Modal Compartir por WhatsApp / Sharesheet
    if (shareModalOpen) {
        AlertDialog(
            onDismissRequest = { shareModalOpen = false },
            containerColor = PureWhite,
            title = {
                Text("Compartir por WhatsApp / Sharesheet", fontWeight = FontWeight.Bold, color = DarkGrayText)
            },
            text = {
                val scopeCount = AttendanceDomain.countForReportScope(eventAttendances, shareScope)
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Elige el tipo de reporte para compartir en PDF, Excel o WhatsApp:",
                        style = MaterialTheme.typography.bodySmall,
                        color = MutedGrayText
                    )
                    ReportScopeSelectorGrid(
                        attendances = eventAttendances,
                        selectedScope = shareScope,
                        onSelectScope = { shareScope = it }
                    )
                    Button(
                        onClick = {
                            shareModalOpen = false
                            onSharePdf(event, shareScope)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = GreenPrimary, contentColor = PureWhite),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp)
                    ) {
                        Text("Compartir PDF (${shareScope.shortLabelEs}: $scopeCount)", fontWeight = FontWeight.SemiBold)
                    }
                    Button(
                        onClick = {
                            shareModalOpen = false
                            onShareExcel(event, shareScope)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = GreenSecondary, contentColor = PureWhite),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp)
                    ) {
                        Text("Compartir Excel (${shareScope.shortLabelEs}: $scopeCount)", fontWeight = FontWeight.SemiBold)
                    }
                    Button(
                        onClick = {
                            shareModalOpen = false
                            val msg = com.controldeasis.app.share.ShareManager.buildSummaryText(
                                event = event,
                                attendances = eventAttendances,
                                settings = settings,
                                peopleMap = peopleMap,
                                includeParticipantList = true,
                                scope = shareScope
                            )
                            onShareWhatsAppText(msg)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = LightGraySurface, contentColor = DarkGrayText),
                        shape = RoundedCornerShape(12.dp),
                        elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp)
                    ) {
                        Text("Enviar por WhatsApp (${shareScope.shortLabelEs})", fontWeight = FontWeight.SemiBold)
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { shareModalOpen = false }) {
                    Text("Cerrar", color = DarkGrayText)
                }
            }
        )
    }
}

@Composable
private fun PercentageCard(
    label: String,
    pct: Double,
    barColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = PureWhite,
        border = BorderStroke(1.dp, BorderGray)
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = DarkGrayText)
                Text("${String.format(Locale.US, "%.1f", pct)}%", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = barColor)
            }
            LinearProgressIndicator(
                progress = { (pct / 100.0).toFloat().coerceIn(0f, 1f) },
                color = barColor,
                trackColor = LightGraySurface,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(7.dp)
                    .clip(RoundedCornerShape(4.dp))
            )
        }
    }
}

@Composable
private fun AddParticipantsDialog(
    eventId: String,
    people: List<PersonEntity>,
    enrolledPersonIds: Set<String>,
    onDismiss: () -> Unit,
    onAddSelected: (List<String>) -> Unit,
    onCreateQuickPersonSync: suspend (String, String, String, String, String, String, String, String) -> Result<PersonEntity>
) {
    val coroutineScope = rememberCoroutineScope()
    var modalSearch by remember { mutableStateOf("") }
    val selectedIds = remember { mutableStateListOf<String>() }
    var quickAddOpen by remember { mutableStateOf(false) }
    var qName by remember { mutableStateOf("") }
    var qEmp by remember { mutableStateOf("") }
    var qDept by remember { mutableStateOf("") }
    var qPhone by remember { mutableStateOf("") }
    var qGender by remember { mutableStateOf("") }
    var qHeight by remember { mutableStateOf("") }
    var qShirtSize by remember { mutableStateOf("") }
    var qError by remember { mutableStateOf<String?>(null) }
    var showDiscard by remember { mutableStateOf(false) }

    val isDirty = selectedIds.isNotEmpty() ||
        (quickAddOpen && (qName.isNotBlank() || qEmp.isNotBlank() || qDept.isNotBlank() || qPhone.isNotBlank() || qGender.isNotBlank() || qHeight.isNotBlank() || qShirtSize.isNotBlank()))

    fun attemptClose() {
        if (isDirty) showDiscard = true else onDismiss()
    }

    val availablePeople = remember(people, enrolledPersonIds, modalSearch) {
        val q = modalSearch.trim().lowercase()
        people.filter { it.id !in enrolledPersonIds }
            .filter { p ->
                q.isEmpty() ||
                    p.fullName.lowercase().contains(q) ||
                    p.department.lowercase().contains(q) ||
                    p.employeeNumber.lowercase().contains(q)
            }
            .sortedBy { it.fullName.lowercase() }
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
                .heightIn(max = 680.dp)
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
                        text = "Agregar participantes al evento",
                        style = MaterialTheme.typography.titleMedium,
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
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Selecciona personas del directorio sin duplicar.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MutedGrayText,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = { qError = null; quickAddOpen = !quickAddOpen }) {
                            Text(
                                text = if (quickAddOpen) "Ocultar alta rápida" else "+ Nueva persona",
                                color = GreenSecondary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    if (quickAddOpen) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = LightGraySurface,
                            border = BorderStroke(1.dp, BorderGray),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Registrar en directorio y agregar a este evento",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = DarkGrayText
                                )
                                qError?.let { err ->
                                    Text(err, style = MaterialTheme.typography.labelSmall, color = RedDanger)
                                }
                                OutlinedTextField(
                                    value = qName,
                                    onValueChange = { qName = it },
                                    label = { Text("Nombre completo *") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedTextField(
                                    value = qEmp,
                                    onValueChange = { qEmp = it },
                                    label = { Text("N° Empleado (opcional)") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedTextField(
                                    value = qDept,
                                    onValueChange = { qDept = it },
                                    label = { Text("Departamento / Área") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedTextField(
                                    value = qPhone,
                                    onValueChange = { qPhone = it },
                                    label = { Text("Teléfono (opcional)") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                GenderSelectorRow(
                                    selectedGender = qGender,
                                    onSelectGender = { qGender = it }
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(
                                        value = qHeight,
                                        onValueChange = { qHeight = it },
                                        label = { Text("Altura") },
                                        placeholder = { Text("1.75 m") },
                                        singleLine = true,
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedTextField(
                                        value = qShirtSize,
                                        onValueChange = { qShirtSize = it.uppercase() },
                                        label = { Text("Talla playera") },
                                        placeholder = { Text("M / L / XL") },
                                        singleLine = true,
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                ShirtSizeQuickSelector(
                                    selectedSize = qShirtSize,
                                    onSelectSize = { qShirtSize = it }
                                )
                                Button(
                                    onClick = {
                                        qError = null
                                        coroutineScope.launch {
                                            val res = onCreateQuickPersonSync(
                                                eventId,
                                                qName,
                                                qEmp,
                                                qPhone,
                                                qDept,
                                                qGender,
                                                qHeight,
                                                qShirtSize
                                            )
                                            res.fold(
                                                onSuccess = {
                                                    qName = ""; qEmp = ""; qDept = ""; qPhone = ""
                                                    qGender = ""; qHeight = ""; qShirtSize = ""
                                                    quickAddOpen = false
                                                },
                                                onFailure = { qError = it.message ?: "Registro duplicado o inválido." }
                                            )
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = GreenPrimary, contentColor = PureWhite),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.align(Alignment.End)
                                ) {
                                    Text("Registrar y agregar", fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = modalSearch,
                        onValueChange = { modalSearch = it },
                        placeholder = { Text("Buscar en directorio general...") },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = MutedGrayText) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (availablePeople.isEmpty()) {
                        Text(
                            text = if (people.isEmpty()) "El directorio está vacío. Usa \"+ Nueva persona\" arriba para registrar el primer elemento." else "No hay personas disponibles sin inscribir que coincidan con la búsqueda.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MutedGrayText,
                            modifier = Modifier.padding(vertical = 16.dp)
                        )
                    } else {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, BorderGray),
                            color = PureWhite
                        ) {
                            Column {
                                availablePeople.forEachIndexed { idx, p ->
                                    val checked = p.id in selectedIds
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                if (checked) selectedIds.remove(p.id) else selectedIds.add(p.id)
                                            }
                                            .padding(horizontal = 10.dp, vertical = 8.dp)
                                    ) {
                                        Checkbox(
                                            checked = checked,
                                            onCheckedChange = { isChecked ->
                                                if (isChecked) {
                                                    if (p.id !in selectedIds) selectedIds.add(p.id)
                                                } else {
                                                    selectedIds.remove(p.id)
                                                }
                                            },
                                            colors = CheckboxDefaults.colors(checkedColor = GreenPrimary)
                                        )
                                        Column {
                                            Text(p.fullName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = DarkGrayText)
                                            Text(
                                                text = "${p.department.ifBlank { "Sin departamento" }}${if (p.employeeNumber.isNotBlank()) " · Emp. ${p.employeeNumber}" else ""}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MutedGrayText
                                            )
                                        }
                                    }
                                    if (idx < availablePeople.lastIndex) {
                                        HorizontalDivider(color = LightGraySurface)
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
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${selectedIds.size} seleccionado(s)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MutedGrayText
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { attemptClose() }) {
                            Text("Cerrar", color = DarkGrayText)
                        }
                        Button(
                            enabled = selectedIds.isNotEmpty(),
                            onClick = { onAddSelected(selectedIds.toList()) },
                            colors = ButtonDefaults.buttonColors(containerColor = GreenPrimary, contentColor = PureWhite),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Agregar seleccionados", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }

    if (showDiscard) {
        ConfirmActionDialog(
            title = "¿Salir sin guardar cambios?",
            message = "Tienes participantes seleccionados o datos capturados sin agregar al evento. ¿Deseas salir sin guardar?",
            cancelLabel = "Seguir seleccionando",
            confirmLabel = "Salir sin guardar",
            destructive = true,
            onDismiss = { showDiscard = false },
            onConfirm = {
                showDiscard = false
                onDismiss()
            }
        )
    }
}

@Composable
private fun AttendanceManageDialog(
    personName: String,
    record: AttendanceEntity,
    onDismiss: () -> Unit,
    onSave: (AttendanceStatus, String) -> Unit
) {
    var draftStatus by remember(record) { mutableStateOf(record.status) }
    var draftNote by remember(record) { mutableStateOf(record.notes) }
    var showDiscard by remember { mutableStateOf(false) }

    val isDirty = draftStatus != record.status || draftNote != record.notes
    fun attemptClose() {
        if (isDirty) showDiscard = true else onDismiss()
    }

    val options = listOf(
        AttendanceStatus.CONFIRMADO to "Confirmar asistencia",
        AttendanceStatus.ASISTIO to "Registrar asistencia efectiva",
        AttendanceStatus.PENDIENTE to "Pendiente",
        AttendanceStatus.NO_ASISTIO to "No asistió",
        AttendanceStatus.CANCELADO to "Cancelar participación"
    )

    Dialog(
        onDismissRequest = { attemptClose() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = PureWhite,
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .heightIn(max = 640.dp)
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Confirmación de asistencia",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = DarkGrayText
                        )
                        Text(personName, style = MaterialTheme.typography.labelSmall, color = MutedGrayText)
                    }
                    IconButton(onClick = { attemptClose() }) {
                        Icon(Icons.Default.Close, contentDescription = "Cerrar", tint = MutedGrayText)
                    }
                }
                HorizontalDivider(color = BorderGray)

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Estado de participación",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = DarkGrayText
                    )
                    options.forEach { (status, label) ->
                        val selected = draftStatus == status
                        Surface(
                            onClick = { draftStatus = status },
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) GreenSoftBg else PureWhite,
                            border = BorderStroke(1.dp, if (selected) GreenPrimary else BorderGray),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = if (selected) GreenSecondary else DarkGrayText,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                            )
                        }
                    }

                    Spacer(Modifier.height(4.dp))
                    OutlinedTextField(
                        value = draftNote,
                        onValueChange = { draftNote = it },
                        label = { Text("Observaciones de asistencia") },
                        placeholder = { Text("Anota observaciones sobre puntualidad, gafete o motivo de cancelación...") },
                        minLines = 3,
                        maxLines = 4,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                HorizontalDivider(color = BorderGray)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = { attemptClose() }) {
                        Text("Cancelar", color = DarkGrayText, fontWeight = FontWeight.SemiBold)
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = { onSave(draftStatus, draftNote) },
                        colors = ButtonDefaults.buttonColors(containerColor = GreenPrimary, contentColor = PureWhite),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Guardar cambios", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }

    if (showDiscard) {
        ConfirmActionDialog(
            title = "¿Salir sin guardar cambios?",
            message = "Modificaste el estado o las observaciones de asistencia. Si retrocedes ahora, se perderán los cambios.",
            cancelLabel = "Seguir editando",
            confirmLabel = "Salir sin guardar",
            destructive = true,
            onDismiss = { showDiscard = false },
            onConfirm = {
                showDiscard = false
                onDismiss()
            }
        )
    }
}
