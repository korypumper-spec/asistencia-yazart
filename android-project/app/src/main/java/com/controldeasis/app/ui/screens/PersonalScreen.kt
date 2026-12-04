package com.controldeasis.app.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.controldeasis.app.data.local.AttendanceEntity
import com.controldeasis.app.data.local.EventEntity
import com.controldeasis.app.data.local.PersonEntity
import com.controldeasis.app.domain.AttendanceDomain
import com.controldeasis.app.domain.PersonSortOption
import com.controldeasis.app.ui.components.CardPanel
import com.controldeasis.app.ui.components.ConfirmActionDialog
import com.controldeasis.app.ui.theme.*
import kotlinx.coroutines.launch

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
    var search by remember { mutableStateOf("") }
    var sortBy by remember { mutableStateOf(PersonSortOption.NAME_ASC) }
    var sortDropdownOpen by remember { mutableStateOf(false) }

    var deleteTarget by remember { mutableStateOf<PersonEntity?>(null) }
    var historyTarget by remember { mutableStateOf<PersonEntity?>(null) }

    val eventMap = remember(events) { events.associateBy { it.id } }
    val participationCounts = remember(attendances) {
        attendances.groupingBy { it.personId }.eachCount()
    }

    val filteredPeople = remember(people, search, sortBy) {
        val q = search.trim().lowercase()
        people.filter { p ->
            q.isEmpty() ||
                p.fullName.lowercase().contains(q) ||
                p.employeeNumber.lowercase().contains(q) ||
                p.department.lowercase().contains(q) ||
                p.phone.lowercase().contains(q)
        }.let { list ->
            when (sortBy) {
                PersonSortOption.NAME_ASC -> list.sortedBy { it.fullName.lowercase() }
                PersonSortOption.NAME_DESC -> list.sortedByDescending { it.fullName.lowercase() }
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
                val eventCount = participationCounts[person.id] ?: 0
                CardPanel {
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
                            append(" · $eventCount ${if (eventCount == 1) "evento" else "eventos"}")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MutedGrayText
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

                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = { historyTarget = person },
                            colors = ButtonDefaults.buttonColors(containerColor = LightGraySurface, contentColor = DarkGrayText),
                            shape = RoundedCornerShape(12.dp),
                            elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                            modifier = Modifier.heightIn(min = 40.dp)
                        ) {
                            Icon(Icons.Default.EventAvailable, contentDescription = null, tint = GreenPrimary, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Eventos ($eventCount)", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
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

    // Modal Participación en Eventos de la Persona
    historyTarget?.let { target ->
        val personParticipations = remember(attendances, eventMap, target.id) {
            attendances.filter { it.personId == target.id }
                .mapNotNull { att -> eventMap[att.eventId]?.let { ev -> att to ev } }
                .sortedByDescending { it.second.date }
        }
        AlertDialog(
            onDismissRequest = { historyTarget = null },
            containerColor = PureWhite,
            title = {
                Column {
                    Text(target.fullName, fontWeight = FontWeight.Bold, color = DarkGrayText)
                    Text("Participaciones registradas en eventos", style = MaterialTheme.typography.labelSmall, color = MutedGrayText)
                }
            },
            text = {
                if (personParticipations.isEmpty()) {
                    Text(
                        text = "Esta persona aún no ha sido agregada a ningún evento.",
                        color = MutedGrayText,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 320.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(personParticipations, key = { it.first.id }) { (att, ev) ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, BorderGray),
                                color = PureWhite
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(ev.name, fontWeight = FontWeight.SemiBold, color = DarkGrayText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            text = "${AttendanceDomain.formatSpanishDate(ev.date)} · Estado: ${att.status.labelEs}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = GreenSecondary
                                        )
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    TextButton(onClick = {
                                        historyTarget = null
                                        onOpenEvent(ev.id)
                                    }) {
                                        Text("Ir al evento", color = GreenPrimary, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { historyTarget = null }) {
                    Text("Cerrar", color = DarkGrayText)
                }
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
    onDismiss: () -> Unit,
    onSave: suspend (
        id: String?,
        fullName: String,
        employeeNumber: String,
        phone: String,
        department: String,
        notes: String
    ) -> Result<PersonEntity>,
    coroutineScope: kotlinx.coroutines.CoroutineScope
) {
    val baseName = initialPerson?.fullName ?: ""
    val baseEmp = initialPerson?.employeeNumber ?: ""
    val basePhone = initialPerson?.phone ?: ""
    val baseDept = initialPerson?.department ?: ""
    val baseNotes = initialPerson?.notes ?: ""

    var fullName by remember(initialPerson) { mutableStateOf(baseName) }
    var employeeNumber by remember(initialPerson) { mutableStateOf(baseEmp) }
    var phone by remember(initialPerson) { mutableStateOf(basePhone) }
    var department by remember(initialPerson) { mutableStateOf(baseDept) }
    var notes by remember(initialPerson) { mutableStateOf(baseNotes) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var submitting by remember { mutableStateOf(false) }
    var showDiscardConfirm by remember { mutableStateOf(false) }

    val isDirty = fullName != baseName ||
        employeeNumber != baseEmp ||
        phone != basePhone ||
        department != baseDept ||
        notes != baseNotes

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
                                val res = onSave(initialPerson?.id, fullName, employeeNumber, phone, department, notes)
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
