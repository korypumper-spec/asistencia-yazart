package com.controldeasis.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.controldeasis.app.data.local.AppSettingsEntity
import com.controldeasis.app.data.local.AttendanceEntity
import com.controldeasis.app.data.local.EventEntity
import com.controldeasis.app.data.local.PersonEntity
import com.controldeasis.app.domain.AttendanceDomain
import com.controldeasis.app.domain.EventLifecycle
import com.controldeasis.app.ui.components.CardPanel
import com.controldeasis.app.ui.components.KpiMetricTile
import com.controldeasis.app.ui.theme.*
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InicioScreen(
    events: List<EventEntity>,
    people: List<PersonEntity>,
    attendances: List<AttendanceEntity>,
    settings: AppSettingsEntity,
    onNavigateTab: (BottomTab) -> Unit,
    onOpenEvent: (String) -> Unit,
    onCreateEvent: () -> Unit,
    onCreatePerson: () -> Unit
) {
    val todayStr = remember { AttendanceDomain.getTodayLocalDateString() }
    val todayLabel = remember { AttendanceDomain.formatTodayHeader() }

    val summary = remember(events, people, attendances, todayStr) {
        var activeOrUpcoming = 0
        for (ev in events) {
            if (AttendanceDomain.getEventLifecycleState(ev, todayStr) != EventLifecycle.FINALIZADOS) {
                activeOrUpcoming++
            }
        }
        val globalStats = AttendanceDomain.calculateStats(attendances)
        listOf(
            events.size,
            activeOrUpcoming,
            people.size,
            globalStats.asistieron
        )
    }

    val priorityEvents = remember(events, todayStr) {
        events
            .filter { AttendanceDomain.getEventLifecycleState(it, todayStr) != EventLifecycle.FINALIZADOS }
            .sortedBy { it.date }
            .take(5)
    }

    val recentPastEvents = remember(events, todayStr) {
        events
            .filter { AttendanceDomain.getEventLifecycleState(it, todayStr) == EventLifecycle.FINALIZADOS }
            .sortedByDescending { it.date }
            .take(3)
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        // Encabezado principal tipo Hero
        item {
            CardPanel(contentPadding = 20.dp) {
                Text(
                    text = "$todayLabel · ${settings.organizationName}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MutedGrayText
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Panel general de asistencia",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = DarkGrayText
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Administra eventos, confirma participaciones, registra asistencia efectiva y genera reportes sin depender de conexión a Internet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MutedGrayText
                )
                Spacer(modifier = Modifier.height(14.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onCreateEvent,
                        colors = ButtonDefaults.buttonColors(containerColor = GreenPrimary, contentColor = PureWhite),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.heightIn(min = 44.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Crear evento", fontWeight = FontWeight.SemiBold)
                    }
                    Button(
                        onClick = onCreatePerson,
                        colors = ButtonDefaults.buttonColors(containerColor = LightGraySurface, contentColor = DarkGrayText),
                        shape = RoundedCornerShape(12.dp),
                        elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                        modifier = Modifier.heightIn(min = 44.dp)
                    ) {
                        Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Registrar personal", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        // 4 Indicadores numéricos (2x2)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    KpiMetricTile(
                        label = "Eventos totales",
                        value = summary[0].toString(),
                        containerColor = PureWhite,
                        borderColor = BorderGray,
                        modifier = Modifier.weight(1f)
                    )
                    KpiMetricTile(
                        label = "Vigentes y próximos",
                        value = summary[1].toString(),
                        valueColor = GreenPrimary,
                        containerColor = PureWhite,
                        borderColor = BorderGray,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    KpiMetricTile(
                        label = "Directorio de personal",
                        value = summary[2].toString(),
                        containerColor = PureWhite,
                        borderColor = BorderGray,
                        modifier = Modifier.weight(1f)
                    )
                    KpiMetricTile(
                        label = "Asistencias efectivas",
                        value = summary[3].toString(),
                        valueColor = GreenSecondary,
                        containerColor = PureWhite,
                        borderColor = BorderGray,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Eventos vigentes y próximos
        item {
            CardPanel {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Eventos vigentes y próximos",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = DarkGrayText
                    )
                    TextButton(onClick = { onNavigateTab(BottomTab.EVENTOS) }) {
                        Text("Ver todos", color = GreenSecondary, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.width(4.dp))
                        Icon(Icons.Default.ArrowForward, contentDescription = null, tint = GreenSecondary, modifier = Modifier.size(16.dp))
                    }
                }
                HorizontalDivider(color = LightGraySurface)

                if (priorityEvents.isEmpty()) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp)
                    ) {
                        Icon(
                            Icons.Default.CalendarMonth,
                            contentDescription = null,
                            tint = BorderStrong,
                            modifier = Modifier.size(40.dp)
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = "No hay eventos vigentes ni próximos",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = DarkGrayText
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Crea tu primer evento para armar la lista de participantes y comenzar a confirmar asistencias.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MutedGrayText
                        )
                        Spacer(Modifier.height(14.dp))
                        Button(
                            onClick = onCreateEvent,
                            colors = ButtonDefaults.buttonColors(containerColor = GreenPrimary, contentColor = PureWhite),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.heightIn(min = 44.dp)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Crear primer evento", fontWeight = FontWeight.SemiBold)
                        }
                    }
                } else {
                    priorityEvents.forEachIndexed { idx, ev ->
                        val evAtts = attendances.filter { it.eventId == ev.id }
                        val stats = AttendanceDomain.calculateStats(evAtts)
                        val lifecycle = AttendanceDomain.getEventLifecycleState(ev, todayStr)

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = buildString {
                                    append(lifecycle.labelEs)
                                    append(" · ")
                                    append(AttendanceDomain.formatSpanishDate(ev.date))
                                    if (ev.time.isNotBlank()) append(" · ${ev.time} hrs")
                                    if (ev.location.isNotBlank()) append(" · ${ev.location}")
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MutedGrayText
                            )
                            Text(
                                text = ev.name,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = DarkGrayText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${stats.total} inscritos · ${stats.confirmados} confirmados · ${stats.asistieron} asistieron (${String.format(Locale.US, "%.0f", stats.effectiveAttendancePercentage)}%)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MutedGrayText
                            )
                            Button(
                                onClick = { onOpenEvent(ev.id) },
                                colors = ButtonDefaults.buttonColors(containerColor = LightGraySurface, contentColor = DarkGrayText),
                                shape = RoundedCornerShape(12.dp),
                                elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 44.dp)
                            ) {
                                Icon(Icons.Default.CheckCircleOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Pasar lista", fontWeight = FontWeight.SemiBold)
                            }
                        }
                        if (idx < priorityEvents.lastIndex) {
                            HorizontalDivider(color = LightGraySurface)
                        }
                    }
                }
            }
        }

        // Accesos directos
        item {
            CardPanel {
                Text(
                    text = "Accesos directos",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = DarkGrayText
                )
                Spacer(Modifier.height(10.dp))
                ShortcutRow(
                    label = "Exportar listas Excel y PDF",
                    icon = Icons.Default.Assessment,
                    iconTint = GreenSecondary,
                    onClick = { onNavigateTab(BottomTab.REPORTES) }
                )
                Spacer(Modifier.height(8.dp))
                ShortcutRow(
                    label = "Respaldar o migrar dispositivo",
                    icon = Icons.Default.Download,
                    iconTint = GreenPrimary,
                    onClick = { onNavigateTab(BottomTab.CONFIG) }
                )
                Spacer(Modifier.height(8.dp))
                ShortcutRow(
                    label = "Importar archivo ZIP de respaldo",
                    icon = Icons.Default.Upload,
                    iconTint = GreenSecondary,
                    onClick = { onNavigateTab(BottomTab.CONFIG) }
                )
            }
        }

        // Eventos finalizados recientes
        if (recentPastEvents.isNotEmpty()) {
            item {
                CardPanel {
                    Text(
                        text = "Eventos finalizados recientes",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = DarkGrayText
                    )
                    Spacer(Modifier.height(8.dp))
                    HorizontalDivider(color = LightGraySurface)
                    recentPastEvents.forEachIndexed { idx, ev ->
                        val stats = AttendanceDomain.calculateStats(attendances.filter { it.eventId == ev.id })
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenEvent(ev.id) }
                                .padding(vertical = 10.dp)
                        ) {
                            Text(
                                text = ev.name,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = DarkGrayText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${AttendanceDomain.formatSpanishDate(ev.date)} · ${stats.asistieron}/${stats.total} asistieron",
                                style = MaterialTheme.typography.labelSmall,
                                color = MutedGrayText
                            )
                        }
                        if (idx < recentPastEvents.lastIndex) {
                            HorizontalDivider(color = LightGraySurface)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ShortcutRow(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    iconTint: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = LightGraySurface,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(18.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = DarkGrayText
                )
            }
            Icon(Icons.Default.ArrowForward, contentDescription = null, tint = MutedGrayText, modifier = Modifier.size(16.dp))
        }
    }
}
