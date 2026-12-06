package com.controldeasis.app.share

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.controldeasis.app.data.local.AppSettingsEntity
import com.controldeasis.app.data.local.AttendanceEntity
import com.controldeasis.app.data.local.EventEntity
import com.controldeasis.app.data.local.PersonEntity
import com.controldeasis.app.domain.AttendanceDomain
import com.controldeasis.app.domain.EventReportScope
import java.io.File
import java.util.Locale

object ShareManager {

    fun buildSummaryText(
        event: EventEntity,
        attendances: List<AttendanceEntity>,
        settings: AppSettingsEntity,
        peopleMap: Map<String, PersonEntity> = emptyMap(),
        includeParticipantList: Boolean = false,
        scope: EventReportScope = EventReportScope.TODOS
    ): String {
        val stats = AttendanceDomain.calculateStats(attendances)
        val filtered = AttendanceDomain.filterAttendancesByScope(attendances, scope)
        val shouldIncludeList = scope != EventReportScope.TODOS || includeParticipantList

        return buildString {
            appendLine("*${settings.organizationName}*")
            appendLine("_${settings.commercialName}_")
            appendLine()
            appendLine("*Evento:* ${event.name}")
            appendLine("Fecha: ${AttendanceDomain.formatSpanishDate(event.date)}${if (event.time.isNotBlank()) " · ${event.time} hrs" else ""}")
            appendLine("Lugar: ${event.location.ifBlank { "No especificado" }}")
            if (scope != EventReportScope.TODOS) {
                appendLine("*Reporte:* ${scope.labelEs} (${filtered.size} de ${attendances.size})")
            }
            appendLine()
            appendLine("*Estadísticas de asistencia:*")
            appendLine("• Total: ${stats.total}")
            appendLine("• Confirmados (por registrar asist.): ${stats.confirmados}")
            appendLine("• Pendientes de confirmar: ${stats.pendientes}")
            appendLine("• Asistentes efectivos: ${stats.asistieron}")
            appendLine("• Faltantes (no asistieron): ${stats.noAsistieron}")
            appendLine("• Cancelados: ${stats.cancelados}")
            appendLine("• % Confirmación: ${String.format(Locale.US, "%.1f%%", stats.confirmationPercentage)}")
            appendLine("• % Asistencia efectiva: ${String.format(Locale.US, "%.1f%%", stats.effectiveAttendancePercentage)}")

            if (shouldIncludeList) {
                appendLine()
                val listHeading = if (scope == EventReportScope.TODOS) {
                    "*Lista de participantes (${filtered.size}):*"
                } else {
                    "*${scope.labelEs} (${filtered.size}):*"
                }
                appendLine(listHeading)
                if (filtered.isEmpty()) {
                    appendLine("Sin participantes en esta categoría.")
                } else {
                    val sorted = filtered.sortedBy { peopleMap[it.personId]?.fullName ?: "" }
                    sorted.forEachIndexed { idx, att ->
                        val person = peopleMap[att.personId]
                        val name = person?.fullName ?: "Sin nombre"
                        val phone = person?.phone?.takeIf { it.isNotBlank() }?.let { " · Tel: $it" } ?: ""
                        val shirt = person?.shirtSize?.takeIf { it.isNotBlank() }?.let { " · Talla: $it" } ?: ""
                        appendLine("${idx + 1}. $name$phone$shirt — ${att.status.labelEs}")
                    }
                }
            }
        }.trimEnd()
    }

    fun copyTextToClipboard(context: Context, text: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText("Resumen Control de Asistencia", text))
    }

    fun shareTextViaWhatsAppOrChooser(
        context: Context,
        summaryText: String,
        targetWhatsAppPackage: String? = null
    ) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, summaryText)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (!targetWhatsAppPackage.isNullOrBlank()) {
                setPackage(targetWhatsAppPackage)
            }
        }
        val chooser = Intent.createChooser(intent, "Enviar resumen por WhatsApp").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching {
            if (targetWhatsAppPackage != null) {
                context.startActivity(intent)
            } else {
                // Intentar WhatsApp primero o selector si hay ambos (WhatsApp / Business)
                context.startActivity(chooser)
            }
        }.onFailure {
            context.startActivity(chooser)
        }
    }

    fun shareFileViaSharesheet(
        context: Context,
        file: File,
        mimeType: String,
        summaryText: String,
        targetWhatsAppPackage: String? = null
    ) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, summaryText)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (!targetWhatsAppPackage.isNullOrBlank()) {
                setPackage(targetWhatsAppPackage)
            }
        }
        val chooser = Intent.createChooser(intent, "Compartir reporte").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching {
            context.startActivity(if (targetWhatsAppPackage != null) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) else chooser)
        }.onFailure {
            context.startActivity(chooser)
        }
    }
}
