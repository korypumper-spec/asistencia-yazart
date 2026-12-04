package com.controldeasis.app.export

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.pdf.PdfDocument
import android.util.Base64
import com.controldeasis.app.data.local.AppSettingsEntity
import com.controldeasis.app.data.local.AttendanceEntity
import com.controldeasis.app.data.local.EventEntity
import com.controldeasis.app.data.local.PersonEntity
import com.controldeasis.app.domain.AttendanceDomain
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class PdfOrientation { PORTRAIT, LANDSCAPE }

object PdfExporter {
    private val dateTimeFmt = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale("es", "MX"))

    fun exportEventToPdf(
        context: Context,
        event: EventEntity,
        attendances: List<AttendanceEntity>,
        peopleMap: Map<String, PersonEntity>,
        settings: AppSettingsEntity,
        orientation: PdfOrientation = PdfOrientation.PORTRAIT,
        includeSignatureSpace: Boolean = true
    ): File {
        val pageWidth = if (orientation == PdfOrientation.PORTRAIT) 595 else 842
        val pageHeight = if (orientation == PdfOrientation.PORTRAIT) 842 else 595
        val margin = 36f

        val pdf = PdfDocument()
        val stats = AttendanceDomain.calculateStats(attendances)
        val sorted = attendances.sortedBy { peopleMap[it.personId]?.fullName ?: "" }

        val titlePaint = Paint().apply {
            color = Color.parseColor("#15803D")
            textSize = 15f
            isFakeBoldText = true
            isAntiAlias = true
        }
        val bodyPaint = Paint().apply {
            color = Color.parseColor("#374151")
            textSize = 9.5f
            isAntiAlias = true
        }
        val headerBgPaint = Paint().apply {
            color = Color.parseColor("#16A34A")
        }
        val headerTextPaint = Paint().apply {
            color = Color.WHITE
            textSize = 9.5f
            isFakeBoldText = true
            isAntiAlias = true
        }
        val linePaint = Paint().apply {
            color = Color.parseColor("#D1D5DB")
            strokeWidth = 0.8f
        }

        val generatedAt = dateTimeFmt.format(Date())
        val rowHeight = 24f
        val rowsPerFirstPage = ((pageHeight - 230f) / rowHeight).toInt().coerceAtLeast(10)
        val rowsPerNextPage = ((pageHeight - 130f) / rowHeight).toInt().coerceAtLeast(12)

        val chunks = mutableListOf<List<Pair<Int, AttendanceEntity>>>()
        val indexed = sorted.mapIndexed { idx, att -> (idx + 1) to att }
        if (indexed.isEmpty()) {
            chunks.add(emptyList())
        } else {
            var cursor = 0
            val first = indexed.take(rowsPerFirstPage)
            chunks.add(first)
            cursor += first.size
            while (cursor < indexed.size) {
                val slice = indexed.drop(cursor).take(rowsPerNextPage)
                chunks.add(slice)
                cursor += slice.size
            }
        }

        val totalPages = chunks.size

        chunks.forEachIndexed { pageIdx, rows ->
            val pageNumber = pageIdx + 1
            val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
            val page = pdf.startPage(pageInfo)
            val canvas: Canvas = page.canvas

            var y = margin + 10f

            if (pageNumber == 1) {
                var textX = margin
                val bmp = if (!settings.logoBase64.isNullOrBlank()) {
                    runCatching {
                        val rawB64 = settings.logoBase64.substringAfter("base64,", settings.logoBase64)
                        val bytes = Base64.decode(rawB64, Base64.DEFAULT)
                        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                    }.getOrNull()
                } else {
                    BitmapFactory.decodeResource(context.resources, com.controldeasis.app.R.drawable.ic_yazart_emblem)
                }
                if (bmp != null) {
                    canvas.drawBitmap(bmp, null, Rect(margin.toInt(), margin.toInt(), (margin + 46).toInt(), (margin + 46).toInt()), null)
                    textX = margin + 56f
                }
                canvas.drawText("CONFIRMACION DE ASISTENCIA YAZART", textX, y, titlePaint)
                y += 16f
                canvas.drawText("Evento: ${event.name}", textX, y, titlePaint)
                y += 14f
                canvas.drawText("Lugar: ${event.location.ifBlank { "No especificado" }}  |  Fecha: ${event.date} ${event.time}", textX, y, bodyPaint)
                y += 18f

                val statsText = "Total: ${stats.total}  |  Confirmados: ${stats.confirmados}  |  Asistieron: ${stats.asistieron}  |  % Conf.: ${String.format(Locale.US, "%.1f%%", stats.confirmationPercentage)}  |  % Efectiva: ${String.format(Locale.US, "%.1f%%", stats.effectiveAttendancePercentage)}"
                canvas.drawText(statsText, margin, y, bodyPaint)
                y += 18f
            } else {
                canvas.drawText("${event.name} (Continuación)", margin, y, titlePaint)
                y += 18f
            }

            // Cabecera de tabla
            val isLandscape = orientation == PdfOrientation.LANDSCAPE
            val colNameX = margin + 32f
            val colDeptX = if (isLandscape) margin + 300f else margin + 215f
            val colStatusX = if (isLandscape) margin + 480f else margin + 335f
            val colSigX = if (isLandscape) margin + 610f else margin + 425f

            canvas.drawRect(margin, y, pageWidth - margin, y + 20f, headerBgPaint)
            canvas.drawText("#", margin + 8f, y + 13.5f, headerTextPaint)
            canvas.drawText("Nombre completo", colNameX, y + 13.5f, headerTextPaint)
            canvas.drawText("Departamento", colDeptX, y + 13.5f, headerTextPaint)
            canvas.drawText("Estado", colStatusX, y + 13.5f, headerTextPaint)
            if (includeSignatureSpace) {
                canvas.drawText("Firma", colSigX, y + 13.5f, headerTextPaint)
            }
            y += 22f

            rows.forEach { (num, att) ->
                val p = peopleMap[att.personId]
                canvas.drawText(num.toString(), margin + 8f, y + 15f, bodyPaint)
                canvas.drawText((p?.fullName ?: "—").take(if (isLandscape) 44 else 30), colNameX, y + 15f, bodyPaint)
                canvas.drawText((p?.department ?: "—").take(if (isLandscape) 28 else 18), colDeptX, y + 15f, bodyPaint)
                canvas.drawText(att.status.labelEs, colStatusX, y + 15f, bodyPaint)
                if (includeSignatureSpace) {
                    canvas.drawLine(colSigX, y + 17f, pageWidth - margin - 6f, y + 17f, linePaint)
                }
                y += rowHeight
                canvas.drawLine(margin, y, pageWidth - margin, y, linePaint)
            }

            if (includeSignatureSpace && pageNumber == totalPages) {
                val sigY = (y + 38f).coerceAtMost(pageHeight - 55f)
                canvas.drawLine(margin, sigY, margin + 180f, sigY, linePaint)
                canvas.drawText("Firma del Administrador", margin + 25f, sigY + 12f, bodyPaint)
            }

            // Pie de página con numeración
            canvas.drawText("Generado: $generatedAt · ${settings.commercialName}", margin, pageHeight - 18f, bodyPaint)
            canvas.drawText("Página $pageNumber de $totalPages", pageWidth - margin - 75f, pageHeight - 18f, bodyPaint)

            pdf.finishPage(page)
        }

        val outDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val safeName = event.name.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        val outFile = File(outDir, "Reporte_${safeName}_${event.date}.pdf")
        FileOutputStream(outFile).use { pdf.writeTo(it) }
        pdf.close()
        return outFile
    }
}
