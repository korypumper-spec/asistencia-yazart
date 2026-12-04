package com.controldeasis.app.share

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.controldeasis.app.data.local.AppSettingsEntity
import com.controldeasis.app.data.local.AttendanceEntity
import com.controldeasis.app.data.local.EventEntity
import com.controldeasis.app.domain.AttendanceDomain
import java.io.File
import java.util.Locale

object ShareManager {

    fun buildSummaryText(
        event: EventEntity,
        attendances: List<AttendanceEntity>,
        settings: AppSettingsEntity
    ): String {
        val stats = AttendanceDomain.calculateStats(attendances)
        return buildString {
            appendLine("*${settings.organizationName}*")
            appendLine("_${settings.commercialName}_")
            appendLine()
            appendLine("*Evento:* ${event.name}")
            appendLine("Fecha: ${event.date} ${event.time}")
            appendLine("Lugar: ${event.location.ifBlank { "No especificado" }}")
            appendLine()
            appendLine("*Estadísticas de asistencia:*")
            appendLine("• Total: ${stats.total}")
            appendLine("• Confirmados: ${stats.confirmados}")
            appendLine("• Asistentes efectivos: ${stats.asistieron}")
            appendLine("• Pendientes: ${stats.pendientes}")
            appendLine("• % Confirmación: ${String.format(Locale.US, "%.1f%%", stats.confirmationPercentage)}")
            appendLine("• % Asistencia efectiva: ${String.format(Locale.US, "%.1f%%", stats.effectiveAttendancePercentage)}")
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
