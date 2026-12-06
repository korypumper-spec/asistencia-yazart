package com.controldeasis.app.export

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import com.controldeasis.app.data.local.*
import com.controldeasis.app.domain.AttendanceDomain
import com.controldeasis.app.domain.EventReportScope
import org.apache.poi.ss.usermodel.FillPatternType
import org.apache.poi.ss.usermodel.HorizontalAlignment
import org.apache.poi.ss.usermodel.IndexedColors
import org.apache.poi.ss.util.CellRangeAddress
import org.apache.poi.xssf.usermodel.XSSFWorkbook
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object ExcelExporter {
    private val dateTimeFmt = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale("es", "MX"))

    fun exportEventToXlsx(
        context: Context,
        event: EventEntity,
        attendances: List<AttendanceEntity>,
        peopleMap: Map<String, PersonEntity>,
        history: List<AttendanceHistoryEntity>,
        settings: AppSettingsEntity,
        scope: EventReportScope = EventReportScope.TODOS
    ): File {
        val workbook = XSSFWorkbook()
        val sheet = workbook.createSheet("Participantes")
        val statsSheet = workbook.createSheet("Estadísticas")

        val headerStyle = workbook.createCellStyle().apply {
            fillForegroundColor = IndexedColors.GREEN.index
            fillPattern = FillPatternType.SOLID_FOREGROUND
            alignment = HorizontalAlignment.CENTER
            val font = workbook.createFont().apply {
                bold = true
                color = IndexedColors.WHITE.index
            }
            setFont(font)
        }

        // Logotipo configurable o emblema oficial en esquina superior izquierda
        runCatching {
            val bitmap = if (!settings.logoBase64.isNullOrBlank()) {
                val rawB64 = settings.logoBase64.substringAfter("base64,", settings.logoBase64)
                val decoded = Base64.decode(rawB64, Base64.DEFAULT)
                BitmapFactory.decodeByteArray(decoded, 0, decoded.size)
            } else {
                BitmapFactory.decodeResource(
                    context.resources,
                    com.controldeasis.app.R.drawable.ic_yazart_emblem
                )
            }
            if (bitmap != null) {
                val baos = ByteArrayOutputStream()
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, baos)
                val picIdx = workbook.addPicture(
                    baos.toByteArray(),
                    org.apache.poi.ss.usermodel.Workbook.PICTURE_TYPE_PNG
                )
                val anchor = workbook.creationHelper.createClientAnchor().apply {
                    setCol1(0)
                    row1 = 0
                    setCol2(1)
                    row2 = 3
                }
                sheet.createDrawingPatriarch().createPicture(anchor, picIdx)
            }
        }

        val filteredAttendances = AttendanceDomain.filterAttendancesByScope(attendances, scope)
        val stats = AttendanceDomain.calculateStats(attendances)

        sheet.createRow(0).createCell(1).setCellValue("CONFIRMACION DE ASISTENCIA YAZART")
        sheet.createRow(1).createCell(1).setCellValue("Evento: ${event.name}")
        sheet.createRow(2).createCell(1).setCellValue("Lugar: ${event.location.ifBlank { "No especificado" }} · Fecha: ${event.date} ${event.time}")
        val scopeLabel = if (scope == EventReportScope.TODOS) {
            "Observaciones: ${event.notes}"
        } else {
            "Reporte: ${scope.labelEs} (${filteredAttendances.size} de ${attendances.size})"
        }
        sheet.createRow(3).createCell(1).setCellValue(scopeLabel)

        val headerRowIdx = 5
        val headers = listOf(
            "#", "Nombre completo", "N° Empleado", "Teléfono", "Departamento",
            "Talla de playera", "Estado", "Fecha confirmación", "Fecha asistencia efectiva",
            "Género", "Altura"
        )
        val headerRow = sheet.createRow(headerRowIdx)
        headers.forEachIndexed { idx, title ->
            headerRow.createCell(idx).apply {
                setCellValue(title)
                cellStyle = headerStyle
            }
        }

        val sorted = filteredAttendances.sortedBy { peopleMap[it.personId]?.fullName ?: "" }
        if (sorted.isEmpty()) {
            val emptyRow = sheet.createRow(headerRowIdx + 1)
            emptyRow.createCell(1).setCellValue("No hay participantes en la categoría \"${scope.labelEs}\".")
        } else {
            sorted.forEachIndexed { idx, att ->
                val person = peopleMap[att.personId]
                val row = sheet.createRow(headerRowIdx + 1 + idx)
                row.createCell(0).setCellValue((idx + 1).toDouble())
                row.createCell(1).setCellValue(person?.fullName ?: "Sin nombre")
                row.createCell(2).setCellValue(person?.employeeNumber?.ifBlank { "—" } ?: "—")
                row.createCell(3).setCellValue(person?.phone?.ifBlank { "—" } ?: "—")
                row.createCell(4).setCellValue(person?.department?.ifBlank { "—" } ?: "—")
                row.createCell(5).setCellValue(person?.shirtSize?.ifBlank { "—" } ?: "—")
                row.createCell(6).setCellValue(att.status.labelEs)
                row.createCell(7).setCellValue(att.confirmedAt?.let { dateTimeFmt.format(Date(it)) } ?: "—")
                row.createCell(8).setCellValue(att.attendedAt?.let { dateTimeFmt.format(Date(it)) } ?: "—")
                row.createCell(9).setCellValue(person?.gender?.ifBlank { "—" } ?: "—")
                row.createCell(10).setCellValue(person?.height?.ifBlank { "—" } ?: "—")
            }
        }

        val lastRowIdx = (headerRowIdx + sorted.size).coerceAtLeast(headerRowIdx + 1)
        sheet.setAutoFilter(CellRangeAddress(headerRowIdx, lastRowIdx, 0, headers.lastIndex))

        val summaryRow = sheet.createRow(lastRowIdx + 2)
        summaryRow.createCell(1).setCellValue(
            if (scope == EventReportScope.TODOS) "Totales del evento:"
            else "En reporte (${scope.shortLabelEs}): ${sorted.size}"
        )
        summaryRow.createCell(2).setCellValue("Total evento: ${stats.total}")
        summaryRow.createCell(3).setCellValue("Confirmados: ${stats.confirmados}")
        summaryRow.createCell(4).setCellValue("Asistieron: ${stats.asistieron}")
        summaryRow.createCell(5).setCellValue("% Conf.: ${String.format(Locale.US, "%.1f%%", stats.confirmationPercentage)}")
        summaryRow.createCell(6).setCellValue("% Efect.: ${String.format(Locale.US, "%.1f%%", stats.effectiveAttendancePercentage)}")

        headers.indices.forEach { col ->
            val width = when (col) {
                0 -> 1800
                1 -> 7500
                3 -> 4600
                5 -> 4400
                7, 8 -> 5200
                9, 10 -> 3600
                else -> 4800
            }
            sheet.setColumnWidth(col, width)
        }

        // Hoja de estadísticas automáticas
        val kpis = listOf(
            "Total participantes" to stats.total.toString(),
            "Confirmados" to stats.confirmados.toString(),
            "Pendientes" to stats.pendientes.toString(),
            "Asistentes efectivos" to stats.asistieron.toString(),
            "No asistentes" to stats.noAsistieron.toString(),
            "Cancelados" to stats.cancelados.toString(),
            "Porcentaje de confirmación" to String.format(Locale.US, "%.1f%%", stats.confirmationPercentage),
            "Porcentaje de asistencia efectiva" to String.format(Locale.US, "%.1f%%", stats.effectiveAttendancePercentage)
        )
        statsSheet.createRow(0).createCell(0).setCellValue("Estadísticas — ${event.name}")
        kpis.forEachIndexed { idx, (label, value) ->
            val r = statsSheet.createRow(idx + 2)
            r.createCell(0).setCellValue(label)
            r.createCell(1).setCellValue(value)
        }
        statsSheet.setColumnWidth(0, 8500)
        statsSheet.setColumnWidth(1, 4500)

        // Historial en la hoja 2
        val histStart = kpis.size + 4
        statsSheet.createRow(histStart).createCell(0).setCellValue("Historial de movimientos (${history.size})")
        history.take(500).forEachIndexed { idx, h ->
            val r = statsSheet.createRow(histStart + 1 + idx)
            r.createCell(0).setCellValue(dateTimeFmt.format(Date(h.timestamp)))
            r.createCell(1).setCellValue(peopleMap[h.personId]?.fullName ?: "Desconocido")
            r.createCell(2).setCellValue(h.actionLabel)
            r.createCell(3).setCellValue(h.newStatus.labelEs)
        }

        val outDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val safeName = event.name.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        val outFile = File(outDir, "Asistencia_${safeName}${scope.fileSuffix}_${event.date}.xlsx")
        FileOutputStream(outFile).use { workbook.write(it) }
        workbook.close()
        return outFile
    }
}
