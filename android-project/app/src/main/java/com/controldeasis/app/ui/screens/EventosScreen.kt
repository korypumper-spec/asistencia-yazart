package com.controldeasis.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.launch
import com.controldeasis.app.data.local.AttendanceEntity
import com.controldeasis.app.data.local.EventEntity
import com.controldeasis.app.domain.*
import com.controldeasis.app.ui.components.CardPanel
import com.controldeasis.app.ui.components.ConfirmActionDialog
import com.controldeasis.app.ui.components.SegmentedToggleRow
import com.controldeasis.app.ui.theme.*
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

private enum class EventsViewMode { LIST, CALENDAR }

@Composable
fun EventosScreen(
    events: List<EventEntity>,
    attendances: List<AttendanceEntity>,
    onOpenEvent: (String) -> Unit,
    onCreateEvent: (String?) -> Unit,
    onEditEvent: (EventEntity) -> Unit,
    onDuplicateEvent: (String, Boolean) -> Unit,
    onDeleteEvent: (EventEntity) -> Unit
) {
    var search by remember { mutableStateOf("") }
    var lifecycleFilter by remember { mutableStateOf(EventLifecycleFilter.TODOS) }
    var sortBy by remember { mutableStateOf(EventSortOption.DATE_ASC) }
    var sortDropdownOpen by remember { mutableStateOf(false) }
    var viewMode by remember { mutableStateOf(EventsViewMode.LIST) }

    var dupTarget by remember { mutableStateOf<EventEntity?>(null) }
    var dupCopyParticipants by remember { mutableStateOf(true) }
    var deleteTarget by remember { mutableStateOf<EventEntity?>(null) }

    val todayStr = remember { AttendanceDomain.getTodayLocalDateString() }
    var currentMonth by remember { mutableStateOf(YearMonth.now()) }
    var selectedDayStr by remember { mutableStateOf(todayStr) }

    val filteredEvents = remember(events, search, lifecycleFilter, sortBy, todayStr) {
        val q = search.trim().lowercase()
        events.filter { ev ->
            val matchesLifecycle = when (lifecycleFilter) {
                EventLifecycleFilter.TODOS -> true
                EventLifecycleFilter.VIGENTES -> AttendanceDomain.getEventLifecycleState(ev, todayStr) == EventLifecycle.VIGENTES
                EventLifecycleFilter.PROXIMOS -> AttendanceDomain.getEventLifecycleState(ev, todayStr) == EventLifecycle.PROXIMOS
                EventLifecycleFilter.FINALIZADOS -> AttendanceDomain.getEventLifecycleState(ev, todayStr) == EventLifecycle.FINALIZADOS
            }
            val matchesQuery = q.isEmpty() ||
                ev.name.lowercase().contains(q) ||
                ev.location.lowercase().contains(q) ||
                ev.description.lowercase().contains(q)
            matchesLifecycle && matchesQuery
        }.let { list ->
            when (sortBy) {
                EventSortOption.DATE_ASC -> list.sortedBy { it.date }
                EventSortOption.DATE_DESC -> list.sortedByDescending { it.date }
                EventSortOption.NAME_ASC -> list.sortedBy { it.name.lowercase() }
            }
        }
    }

    val eventsByDateMap = remember(events) {
        events.groupBy { it.date }
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        // Barra superior de herramientas
        item {
            CardPanel {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Gestión de eventos",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = DarkGrayText
                        )
                        Text(
                            text = "${events.size} evento${if (events.size == 1) "" else "s"} registrado${if (events.size == 1) "" else "s"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MutedGrayText
                        )
                    }
                    Button(
                        onClick = { onCreateEvent(null) },
                        colors = ButtonDefaults.buttonColors(containerColor = GreenPrimary, contentColor = PureWhite),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.heightIn(min = 44.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Nuevo evento", fontWeight = FontWeight.SemiBold)
                    }
                }

                Spacer(Modifier.height(12.dp))

                SegmentedToggleRow(
                    options = listOf(
                        EventsViewMode.LIST to "Lista",
                        EventsViewMode.CALENDAR to "Calendario"
                    ),
                    selected = viewMode,
                    onSelect = { viewMode = it }
                )

                if (viewMode == EventsViewMode.LIST) {
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = search,
                        onValueChange = { search = it },
                        placeholder = { Text("Buscar por nombre, sede o descripción...", style = MaterialTheme.typography.bodySmall) },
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

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        SegmentedToggleRow(
                            options = EventLifecycleFilter.entries.map { it to it.labelEs },
                            selected = lifecycleFilter,
                            onSelect = { lifecycleFilter = it }
                        )
                    }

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
                            EventSortOption.entries.forEach { opt ->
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
        }

        if (viewMode == EventsViewMode.LIST) {
            if (filteredEvents.isEmpty()) {
                item {
                    CardPanel(contentPadding = 28.dp) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.CalendarToday, contentDescription = null, tint = BorderStrong, modifier = Modifier.size(40.dp))
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = if (events.isEmpty()) "Aún no hay eventos creados" else "Ningún evento coincide con el filtro actual",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = DarkGrayText
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = if (events.isEmpty()) "Crea tu primer evento con fecha, hora y lugar para comenzar el control de asistencia." else "Prueba cambiando la búsqueda o el filtro de estado.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MutedGrayText,
                                textAlign = TextAlign.Center
                            )
                            if (events.isEmpty()) {
                                Spacer(Modifier.height(14.dp))
                                Button(
                                    onClick = { onCreateEvent(null) },
                                    colors = ButtonDefaults.buttonColors(containerColor = GreenPrimary, contentColor = PureWhite),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Crear evento", fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }
            } else {
                items(filteredEvents, key = { it.id }) { ev ->
                    val evAtts = attendances.filter { it.eventId == ev.id }
                    val stats = AttendanceDomain.calculateStats(evAtts)
                    val lifecycle = AttendanceDomain.getEventLifecycleState(ev, todayStr)

                    CardPanel {
                        Text(
                            text = buildString {
                                append(lifecycle.labelEs)
                                append(" · ")
                                append(AttendanceDomain.formatSpanishDate(ev.date))
                                if (ev.time.isNotBlank()) append(" · ${ev.time} hrs")
                                if (ev.location.isNotBlank()) append(" · ${ev.location}")
                            },
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Medium,
                            color = when (lifecycle) {
                                EventLifecycle.VIGENTES -> GreenPrimary
                                EventLifecycle.PROXIMOS -> GreenSecondary
                                EventLifecycle.FINALIZADOS -> MutedGrayText
                            }
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = ev.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = DarkGrayText
                        )
                        if (ev.description.isNotBlank()) {
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = ev.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MutedGrayText,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Spacer(Modifier.height(12.dp))
                        HorizontalDivider(color = LightGraySurface)
                        Spacer(Modifier.height(10.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            EventStatCol("Inscritos", stats.total.toString(), DarkGrayText)
                            EventStatCol("Confirmados", stats.confirmados.toString(), GreenSecondary)
                            EventStatCol("Asistieron", stats.asistieron.toString(), GreenPrimary)
                            EventStatCol("% Asist.", "${String.format(Locale.US, "%.0f", stats.effectiveAttendancePercentage)}%", DarkGrayText)
                        }

                        Spacer(Modifier.height(10.dp))
                        HorizontalDivider(color = LightGraySurface)
                        Spacer(Modifier.height(10.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Button(
                                onClick = { onOpenEvent(ev.id) },
                                colors = ButtonDefaults.buttonColors(containerColor = GreenPrimary, contentColor = PureWhite),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.heightIn(min = 40.dp)
                            ) {
                                Icon(Icons.Default.People, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Administrar lista", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                IconButton(onClick = { onEditEvent(ev) }) {
                                    Icon(Icons.Default.Edit, contentDescription = "Editar evento", tint = MutedGrayText)
                                }
                                IconButton(onClick = {
                                    dupCopyParticipants = true
                                    dupTarget = ev
                                }) {
                                    Icon(Icons.Default.ContentCopy, contentDescription = "Duplicar evento", tint = MutedGrayText)
                                }
                                IconButton(onClick = { deleteTarget = ev }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Eliminar evento", tint = RedDanger)
                                }
                            }
                        }
                    }
                }
            }
        } else {
            // Vista Calendario Mensual
            item {
                val monthFmt = remember { DateTimeFormatter.ofPattern("MMMM yyyy", Locale("es", "MX")) }
                val monthLabel = remember(currentMonth) {
                    currentMonth.atDay(1).format(monthFmt).replaceFirstChar { it.uppercase() }
                }
                val firstOfMonth = currentMonth.atDay(1)
                val startOffset = (firstOfMonth.dayOfWeek.value - 1) // Lun=0..Dom=6
                val daysInMonth = currentMonth.lengthOfMonth()
                val totalCells = startOffset + daysInMonth
                val weeks = ((totalCells + 6) / 7)

                CardPanel {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = monthLabel,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = DarkGrayText
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedIconButton(onClick = { currentMonth = currentMonth.minusMonths(1) }) {
                                Icon(Icons.Default.ChevronLeft, contentDescription = "Mes anterior")
                            }
                            OutlinedButton(
                                onClick = {
                                    currentMonth = YearMonth.now()
                                    selectedDayStr = todayStr
                                },
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("Hoy", color = DarkGrayText, fontWeight = FontWeight.SemiBold)
                            }
                            OutlinedIconButton(onClick = { currentMonth = currentMonth.plusMonths(1) }) {
                                Icon(Icons.Default.ChevronRight, contentDescription = "Mes siguiente")
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    val weekdays = listOf("Lun", "Mar", "Mié", "Jue", "Vie", "Sáb", "Dom")
                    Row(modifier = Modifier.fillMaxWidth()) {
                        weekdays.forEach { wd ->
                            Text(
                                text = wd,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MutedGrayText,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))

                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        for (row in 0 until weeks) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                for (col in 0 until 7) {
                                    val cellIndex = row * 7 + col
                                    val dayNum = cellIndex - startOffset + 1
                                    if (dayNum < 1 || dayNum > daysInMonth) {
                                        Spacer(modifier = Modifier.weight(1f).height(52.dp))
                                    } else {
                                        val dateStr = currentMonth.atDay(dayNum).toString()
                                        val dayEvents = eventsByDateMap[dateStr].orEmpty()
                                        val isSelected = dateStr == selectedDayStr
                                        val isToday = dateStr == todayStr

                                        Surface(
                                            onClick = { selectedDayStr = dateStr },
                                            shape = RoundedCornerShape(10.dp),
                                            color = if (isSelected) GreenSoftBg else PureWhite,
                                            border = BorderStroke(
                                                width = if (isSelected || isToday) 1.5.dp else 1.dp,
                                                color = when {
                                                    isSelected -> GreenPrimary
                                                    isToday -> MutedGrayText
                                                    else -> LightGraySurface
                                                }
                                            ),
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(52.dp)
                                        ) {
                                            Column(
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.SpaceBetween,
                                                modifier = Modifier.padding(4.dp)
                                            ) {
                                                Text(
                                                    text = dayNum.toString(),
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = if (isSelected) GreenSecondary else DarkGrayText
                                                )
                                                if (dayEvents.isNotEmpty()) {
                                                    Text(
                                                        text = "${dayEvents.size} ev.",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.Bold,
                                                        color = GreenPrimary,
                                                        maxLines = 1
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Panel Eventos del día seleccionado
            item {
                val dayEvents = eventsByDateMap[selectedDayStr].orEmpty()
                CardPanel {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Eventos del día", style = MaterialTheme.typography.labelSmall, color = MutedGrayText)
                            Text(
                                text = AttendanceDomain.formatSpanishDate(selectedDayStr),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = DarkGrayText
                            )
                        }
                        Button(
                            onClick = { onCreateEvent(selectedDayStr) },
                            colors = ButtonDefaults.buttonColors(containerColor = GreenPrimary, contentColor = PureWhite),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.heightIn(min = 40.dp)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Crear aquí", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    HorizontalDivider(color = LightGraySurface)
                    Spacer(Modifier.height(10.dp))

                    if (dayEvents.isEmpty()) {
                        Text(
                            text = "No hay eventos programados para esta fecha.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MutedGrayText,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 16.dp)
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            dayEvents.forEach { ev ->
                                val stats = AttendanceDomain.calculateStats(attendances.filter { it.eventId == ev.id })
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, BorderGray),
                                    color = PureWhite,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = "${if (ev.time.isNotBlank()) "${ev.time} hrs" else "Hora por definir"}${if (ev.location.isNotBlank()) " · ${ev.location}" else ""}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MutedGrayText
                                        )
                                        Text(ev.name, fontWeight = FontWeight.Bold, color = DarkGrayText)
                                        Text(
                                            text = "${stats.total} inscritos · ${stats.confirmados} confirmados · ${stats.asistieron} asistieron",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MutedGrayText
                                        )
                                        Spacer(Modifier.height(4.dp))
                                        Button(
                                            onClick = { onOpenEvent(ev.id) },
                                            colors = ButtonDefaults.buttonColors(containerColor = LightGraySurface, contentColor = DarkGrayText),
                                            shape = RoundedCornerShape(10.dp),
                                            elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text("Abrir lista de asistencia", fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Modal Duplicar Evento
    dupTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { dupTarget = null },
            containerColor = PureWhite,
            title = { Text("Duplicar evento", fontWeight = FontWeight.Bold, color = DarkGrayText) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "Se creará una copia de \"${target.name}\" con toda su información base.",
                        color = MutedGrayText
                    )
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = LightGraySurface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { dupCopyParticipants = !dupCopyParticipants }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(10.dp)
                        ) {
                            Checkbox(
                                checked = dupCopyParticipants,
                                onCheckedChange = { dupCopyParticipants = it },
                                colors = CheckboxDefaults.colors(checkedColor = GreenPrimary)
                            )
                            Text(
                                text = "Copiar también la lista de participantes (se reiniciarán en estado Pendiente).",
                                style = MaterialTheme.typography.bodySmall,
                                color = DarkGrayText
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDuplicateEvent(target.id, dupCopyParticipants)
                        dupTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = GreenPrimary, contentColor = PureWhite),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Duplicar evento", fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { dupTarget = null }) {
                    Text("Cancelar", color = DarkGrayText)
                }
            }
        )
    }

    // Modal Eliminar Evento
    deleteTarget?.let { target ->
        ConfirmActionDialog(
            title = "Eliminar evento",
            message = "¿Deseas eliminar \"${target.name}\"? Se borrará su lista de asistencia e historial del evento. Las personas permanecerán intactas en el directorio general.",
            cancelLabel = "Cancelar",
            confirmLabel = "Sí, eliminar",
            destructive = true,
            onDismiss = { deleteTarget = null },
            onConfirm = {
                onDeleteEvent(target)
                deleteTarget = null
            }
        )
    }
}

@Composable
private fun EventStatCol(label: String, value: String, color: androidx.compose.ui.graphics.Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MutedGrayText)
        Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = color)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EventFormDialog(
    initialEvent: EventEntity?,
    defaultDate: String?,
    onDismiss: () -> Unit,
    onSave: suspend (
        id: String?,
        name: String,
        desc: String,
        date: String,
        time: String,
        location: String,
        notes: String
    ) -> Result<EventEntity>,
    coroutineScope: kotlinx.coroutines.CoroutineScope
) {
    val baseName = initialEvent?.name ?: ""
    val baseDesc = initialEvent?.description ?: ""
    val baseDate = initialEvent?.date ?: defaultDate ?: AttendanceDomain.getTodayLocalDateString()
    val baseTime = initialEvent?.time ?: "09:00"
    val baseLoc = initialEvent?.location ?: ""
    val baseNotes = initialEvent?.notes ?: ""

    var name by remember(initialEvent, defaultDate) { mutableStateOf(baseName) }
    var description by remember(initialEvent, defaultDate) { mutableStateOf(baseDesc) }
    var date by remember(initialEvent, defaultDate) { mutableStateOf(baseDate) }
    var time by remember(initialEvent, defaultDate) { mutableStateOf(baseTime) }
    var location by remember(initialEvent, defaultDate) { mutableStateOf(baseLoc) }
    var notes by remember(initialEvent, defaultDate) { mutableStateOf(baseNotes) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var submitting by remember { mutableStateOf(false) }

    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }
    var showDiscardConfirm by remember { mutableStateOf(false) }

    val isDirty = name != baseName ||
        description != baseDesc ||
        date != baseDate ||
        time != baseTime ||
        location != baseLoc ||
        notes != baseNotes

    fun attemptClose() {
        if (isDirty) showDiscardConfirm = true else onDismiss()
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
                        text = if (initialEvent != null) "Editar evento" else "Nuevo evento",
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
                    errorMsg?.let { err ->
                        Surface(
                            color = RedDangerBg,
                            border = BorderStroke(1.dp, RedDangerBorder),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = err,
                                color = RedDanger,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }

                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Nombre del evento *") },
                        placeholder = { Text("Ej. Capacitación de Seguridad Industrial") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedTextField(
                            value = date,
                            onValueChange = { date = it },
                            label = { Text("Fecha (YYYY-MM-DD) *") },
                            singleLine = true,
                            trailingIcon = {
                                IconButton(onClick = { showDatePicker = true }) {
                                    Icon(Icons.Default.CalendarMonth, contentDescription = "Elegir fecha", tint = GreenPrimary)
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1.2f)
                        )

                        OutlinedTextField(
                            value = time,
                            onValueChange = { time = it },
                            label = { Text("Hora") },
                            singleLine = true,
                            trailingIcon = {
                                IconButton(onClick = { showTimePicker = true }) {
                                    Icon(Icons.Default.Schedule, contentDescription = "Elegir hora", tint = GreenPrimary)
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(0.8f)
                        )
                    }

                    OutlinedTextField(
                        value = location,
                        onValueChange = { location = it },
                        label = { Text("Lugar / Sede") },
                        placeholder = { Text("Ej. Auditorio Principal, Planta Norte") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = description,
                        onValueChange = { description = it },
                        label = { Text("Descripción") },
                        placeholder = { Text("Objetivo o agenda breve del evento") },
                        minLines = 2,
                        maxLines = 3,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text("Observaciones") },
                        placeholder = { Text("Indicaciones adicionales para el control de acceso") },
                        minLines = 2,
                        maxLines = 3,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                HorizontalDivider(color = BorderGray)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = { attemptClose() }) {
                        Text("Cancelar", color = DarkGrayText, fontWeight = FontWeight.SemiBold)
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        enabled = !submitting,
                        onClick = {
                            errorMsg = null
                            submitting = true
                            coroutineScope.launchSaveEvent(
                                initialEvent = initialEvent,
                                name = name,
                                description = description,
                                date = date,
                                time = time,
                                location = location,
                                notes = notes,
                                onSave = onSave,
                                onError = { errorMsg = it; submitting = false },
                                onDone = { submitting = false; onDismiss() }
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = GreenPrimary, contentColor = PureWhite),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.heightIn(min = 44.dp)
                    ) {
                        Text(
                            text = if (submitting) "Guardando..." else if (initialEvent != null) "Guardar cambios" else "Crear evento",
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }

    if (showDatePicker) {
        val initialMillis = remember(date) {
            runCatching {
                LocalDate.parse(date).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
            }.getOrElse { System.currentTimeMillis() }
        }
        val state = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { millis ->
                        date = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate().toString()
                    }
                    showDatePicker = false
                }) { Text("Aceptar", color = GreenPrimary) }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Cancelar") }
            }
        ) {
            DatePicker(state = state)
        }
    }

    if (showTimePicker) {
        val parts = time.split(":")
        val initH = parts.getOrNull(0)?.toIntOrNull()?.coerceIn(0, 23) ?: 9
        val initM = parts.getOrNull(1)?.toIntOrNull()?.coerceIn(0, 59) ?: 0
        val timeState = rememberTimePickerState(initialHour = initH, initialMinute = initM, is24Hour = true)
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            containerColor = PureWhite,
            title = { Text("Seleccionar hora", fontWeight = FontWeight.Bold) },
            text = { TimePicker(state = timeState) },
            confirmButton = {
                TextButton(onClick = {
                    time = String.format(Locale.US, "%02d:%02d", timeState.hour, timeState.minute)
                    showTimePicker = false
                }) { Text("Aceptar", color = GreenPrimary) }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) { Text("Cancelar") }
            }
        )
    }

    if (showDiscardConfirm) {
        ConfirmActionDialog(
            title = "¿Salir sin guardar cambios?",
            message = "Tienes datos modificados en el formulario del evento. Si sales ahora, se perderán los cambios.",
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

private fun kotlinx.coroutines.CoroutineScope.launchSaveEvent(
    initialEvent: EventEntity?,
    name: String,
    description: String,
    date: String,
    time: String,
    location: String,
    notes: String,
    onSave: suspend (String?, String, String, String, String, String, String) -> Result<EventEntity>,
    onError: (String) -> Unit,
    onDone: () -> Unit
) {
    this.launch {
        val res = onSave(initialEvent?.id, name, description, date, time, location, notes)
        res.fold(
            onSuccess = { onDone() },
            onFailure = { onError(it.message ?: "No se pudo guardar el evento.") }
        )
    }
}
