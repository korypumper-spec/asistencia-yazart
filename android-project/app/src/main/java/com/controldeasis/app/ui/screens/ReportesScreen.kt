package com.controldeasis.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.controldeasis.app.data.local.AppSettingsEntity
import com.controldeasis.app.data.local.AttendanceEntity
import com.controldeasis.app.data.local.EventEntity
import com.controldeasis.app.data.local.PersonEntity
import com.controldeasis.app.domain.AttendanceDomain
import com.controldeasis.app.export.PdfOrientation
import com.controldeasis.app.share.ShareManager
import com.controldeasis.app.ui.components.CardPanel
import com.controldeasis.app.ui.components.KpiMetricTile
import com.controldeasis.app.ui.components.SegmentedToggleRow
import com.controldeasis.app.ui.theme.*
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReportesScreen(
    events: List<EventEntity>,
    people: List<PersonEntity>,
    attendances: List<AttendanceEntity>,
    settings: AppSettingsEntity,
    onDownloadExcel: (EventEntity) -> Unit,
    onShareExcel: (EventEntity) -> Unit,
    onDownloadPdf: (EventEntity, PdfOrientation, Boolean) -> Unit,
    onSharePdf: (EventEntity, PdfOrientation, Boolean) -> Unit,
    onOpenWhatsApp: (String) -> Unit,
    onCopySummary: (String) -> Unit
) {
    val sortedEvents = remember(events) { events.sortedByDescending { it.date } }
    var selectedEventId by remember(sortedEvents) { mutableStateOf(sortedEvents.firstOrNull()?.id ?: "") }
    var eventDropdownOpen by remember { mutableStateOf(false) }

    var pdfOrientation by remember { mutableStateOf(PdfOrientation.PORTRAIT) }
    var includeSignatureSpace by remember { mutableStateOf(true) }
    var includeParticipantsInWa by remember { mutableStateOf(false) }

    val activeEvent = sortedEvents.find { it.id == selectedEventId } ?: sortedEvents.firstOrNull()

    if (activeEvent == null) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp)
        ) {
            CardPanel(contentPadding = 28.dp) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.TableView, contentDescription = null, tint = BorderStrong, modifier = Modifier.size(40.dp))
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "No hay eventos disponibles para reportar",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = DarkGrayText,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Crea al menos un evento y registra participantes para generar reportes en Excel, PDF o compartir por WhatsApp.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MutedGrayText,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
        return
    }

    val peopleMap = remember(people) { people.associateBy { it.id } }
    val eventAttendances = remember(attendances, activeEvent.id) {
        attendances.filter { it.eventId == activeEvent.id }
    }
    val stats = remember(eventAttendances) { AttendanceDomain.calculateStats(eventAttendances) }
    val summaryMessage = remember(activeEvent, eventAttendances, settings, peopleMap, includeParticipantsInWa) {
        ShareManager.buildSummaryText(
            event = activeEvent,
            attendances = eventAttendances,
            settings = settings,
            peopleMap = peopleMap,
            includeParticipantList = includeParticipantsInWa
        )
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        // Selector de evento + 8 KPIs automáticos
        item {
            CardPanel {
                Text(
                    text = "Reportes, exportación y WhatsApp",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = DarkGrayText
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "Genera archivos Excel (.xlsx), PDF imprimibles con firmas y comparte por WhatsApp / WhatsApp Business sin conexión previa.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MutedGrayText
                )

                Spacer(Modifier.height(12.dp))
                Box {
                    OutlinedButton(
                        onClick = { eventDropdownOpen = true },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, BorderStrong),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${activeEvent.name} (${AttendanceDomain.formatSpanishDate(activeEvent.date)})",
                                color = DarkGrayText,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
                            Icon(Icons.Default.ArrowDropDown, contentDescription = null, tint = DarkGrayText)
                        }
                    }
                    DropdownMenu(
                        expanded = eventDropdownOpen,
                        onDismissRequest = { eventDropdownOpen = false }
                    ) {
                        sortedEvents.forEach { ev ->
                            DropdownMenuItem(
                                text = { Text("${ev.name} (${AttendanceDomain.formatSpanishDate(ev.date)})") },
                                onClick = {
                                    selectedEventId = ev.id
                                    eventDropdownOpen = false
                                }
                            )
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
                HorizontalDivider(color = LightGraySurface)
                Spacer(Modifier.height(12.dp))

                // 8 KPI cards (4 rows of 2 on mobile)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        KpiMetricTile("Total", stats.total.toString(), Modifier.weight(1f))
                        KpiMetricTile("Confirmados", stats.confirmados.toString(), Modifier.weight(1f), valueColor = GreenSecondary)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        KpiMetricTile("Pendientes", stats.pendientes.toString(), Modifier.weight(1f))
                        KpiMetricTile(
                            label = "Asistieron",
                            value = stats.asistieron.toString(),
                            modifier = Modifier.weight(1f),
                            valueColor = GreenPrimary,
                            containerColor = GreenSoftBg,
                            borderColor = GreenSoftBorder,
                            labelColor = GreenSecondary
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        KpiMetricTile("No asistió", stats.noAsistieron.toString(), Modifier.weight(1f), valueColor = AmberWarnText)
                        KpiMetricTile("Cancelados", stats.cancelados.toString(), Modifier.weight(1f), valueColor = RedDanger)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        KpiMetricTile(
                            label = "% Confirm.",
                            value = "${String.format(Locale.US, "%.1f", stats.confirmationPercentage)}%",
                            modifier = Modifier.weight(1f),
                            valueColor = GreenSecondary
                        )
                        KpiMetricTile(
                            label = "% Efectiva",
                            value = "${String.format(Locale.US, "%.1f", stats.effectiveAttendancePercentage)}%",
                            modifier = Modifier.weight(1f),
                            valueColor = GreenPrimary
                        )
                    }
                }
            }
        }

        // Tarjeta Exportación a Excel (.xlsx)
        item {
            CardPanel {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.TableView, contentDescription = null, tint = GreenPrimary)
                    Text(
                        text = "Exportación a Excel (.xlsx)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = DarkGrayText
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Genera un libro XLSX real y editable con encabezados corporativos, autofiltros, teléfono, talla de playera, fechas de confirmación y asistencia efectiva, totales y una segunda hoja con estadísticas e historial completo.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MutedGrayText
                )
                Spacer(Modifier.height(12.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = { onDownloadExcel(activeEvent) },
                        colors = ButtonDefaults.buttonColors(containerColor = GreenPrimary, contentColor = PureWhite),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.heightIn(min = 44.dp)
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Descargar Excel (.xlsx)", fontWeight = FontWeight.SemiBold)
                    }
                    Button(
                        onClick = { onShareExcel(activeEvent) },
                        colors = ButtonDefaults.buttonColors(containerColor = LightGraySurface, contentColor = DarkGrayText),
                        shape = RoundedCornerShape(12.dp),
                        elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                        modifier = Modifier.heightIn(min = 44.dp)
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Compartir Excel", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        // Tarjeta Exportación a PDF imprimible
        item {
            CardPanel {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.PictureAsPdf, contentDescription = null, tint = GreenSecondary)
                    Text(
                        text = "Exportación a PDF imprimible",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = DarkGrayText
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Incluye logotipo configurable, organización, evento, lista numerada con teléfono y talla de playera, estadísticas, paginación automática y espacio para firmas.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MutedGrayText
                )
                Spacer(Modifier.height(12.dp))

                SegmentedToggleRow(
                    options = listOf(
                        PdfOrientation.PORTRAIT to "Vertical",
                        PdfOrientation.LANDSCAPE to "Horizontal"
                    ),
                    selected = pdfOrientation,
                    onSelect = { pdfOrientation = it }
                )

                Spacer(Modifier.height(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { includeSignatureSpace = !includeSignatureSpace }
                ) {
                    Checkbox(
                        checked = includeSignatureSpace,
                        onCheckedChange = { includeSignatureSpace = it },
                        colors = CheckboxDefaults.colors(checkedColor = GreenPrimary)
                    )
                    Text(
                        text = "Columna y líneas para firmas",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = DarkGrayText
                    )
                }

                Spacer(Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = { onDownloadPdf(activeEvent, pdfOrientation, includeSignatureSpace) },
                        colors = ButtonDefaults.buttonColors(containerColor = GreenPrimary, contentColor = PureWhite),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.heightIn(min = 44.dp)
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Descargar PDF", fontWeight = FontWeight.SemiBold)
                    }
                    Button(
                        onClick = { onSharePdf(activeEvent, pdfOrientation, includeSignatureSpace) },
                        colors = ButtonDefaults.buttonColors(containerColor = LightGraySurface, contentColor = DarkGrayText),
                        shape = RoundedCornerShape(12.dp),
                        elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                        modifier = Modifier.heightIn(min = 44.dp)
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Compartir PDF", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        // Tarjeta Compartir por WhatsApp / WhatsApp Business
        item {
            CardPanel {
                Text(
                    text = "Compartir resumen por WhatsApp y WhatsApp Business",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = DarkGrayText
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "Usa el menú nativo para adjuntar archivos o envía el resumen con estadísticas automáticas.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MutedGrayText
                )

                Spacer(Modifier.height(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { includeParticipantsInWa = !includeParticipantsInWa }
                ) {
                    Checkbox(
                        checked = includeParticipantsInWa,
                        onCheckedChange = { includeParticipantsInWa = it },
                        colors = CheckboxDefaults.colors(checkedColor = GreenPrimary)
                    )
                    Text(
                        text = "Incluir lista de participantes en el texto",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = DarkGrayText
                    )
                }

                Spacer(Modifier.height(8.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = LightGraySurface,
                    border = BorderStroke(1.dp, BorderGray),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = summaryMessage,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        color = DarkGrayText,
                        modifier = Modifier.padding(12.dp)
                    )
                }

                Spacer(Modifier.height(12.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = { onOpenWhatsApp(summaryMessage) },
                        colors = ButtonDefaults.buttonColors(containerColor = GreenPrimary, contentColor = PureWhite),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.heightIn(min = 44.dp)
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Abrir en WhatsApp / Business", fontWeight = FontWeight.SemiBold)
                    }
                    Button(
                        onClick = { onCopySummary(summaryMessage) },
                        colors = ButtonDefaults.buttonColors(containerColor = LightGraySurface, contentColor = DarkGrayText),
                        shape = RoundedCornerShape(12.dp),
                        elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                        modifier = Modifier.heightIn(min = 44.dp)
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Copiar mensaje", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}
