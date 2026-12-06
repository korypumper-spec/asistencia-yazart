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
import com.controldeasis.app.domain.EventReportScope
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
        includeSignatureSpace: Boolean = true,
        scope: EventReportScope = EventReportScope.TODOS
    ): File {
        val pageWidth = if (orientation == PdfOrientation.PORTRAIT) 595 else 842
        val pageHeight = if (orientation == PdfOrientation.PORTRAIT) 842 else 595
        val margin = 36f

        val pdf = PdfDocument()
        val stats = AttendanceDomain.calculateStats(attendances)
        val filtered = AttendanceDomain.filterAttendancesByScope(attendances, scope)
        val sorted = filtered.sortedBy { peopleMap[it.personId]?.fullName ?: "" }

        val titlePaint = Paint().apply {
            color = Color.parseColor("#15803D")
            textSize = 15f
            isFakeBoldText = true
            isAntiAlias = true
        }
        val isLandscape = orientation == PdfOrientation.LANDSCAPE
        val bodyPaint = Paint().apply {
            color = Color.parseColor("#374151")
            textSize = if (isLandscape) 9.0f else 8.2f
            isAntiAlias = true
        }
        val headerBgPaint = Paint().apply {
            color = Color.parseColor("#16A34A")
        }
        val headerTextPaint = Paint().apply {
            color = Color.WHITE
            textSize = if (isLandscape) 9.0f else 8.2f
            isFakeBoldText = true
            isAntiAlias = true
        }
        val linePaint = Paint().apply {
            color = Color.parseColor("#D1D5DB")
            strokeWidth = 0.8f
        }

        val generatedAt = dateTimeFmt.format(Date())
        val rowHeight = 24f
        val rowsPerFirstPage = ((pageHeight - 245f) / rowHeight).toInt().coerceAtLeast(9)
        val rowsPerNextPage = ((pageHeight - 135f) / rowHeight).toInt().coerceAtLeast(12)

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
                y += 15f
                if (scope != EventReportScope.TODOS) {
                    canvas.drawText(
                        "Reporte: ${scope.labelEs} (${sorted.size} de ${attendances.size} participantes)",
                        margin,
                        y,
                        titlePaint
                    )
                    y += 15f
                }

                val statsText = "Total: ${stats.total}  |  Pend.: ${stats.pendientes}  |  Conf.: ${stats.confirmados}  |  Asist.: ${stats.asistieron}  |  Falt.: ${stats.noAsistieron}"
                canvas.drawText(statsText, margin, y, bodyPaint)
                y += 16f
            } else {
                val contLabel = if (scope == EventReportScope.TODOS) {
                    "${event.name} (Continuación)"
                } else {
                    "${event.name} — ${scope.labelEs} (Continuación)"
                }
                canvas.drawText(contLabel, margin, y, titlePaint)
                y += 18f
            }

            // Cabecera de tabla con Teléfono y Talla de playera
            val colNumX = margin + 5f
            val colNameX: Float
            val colNameMaxW: Float
            val colPhoneX: Float
            val colPhoneMaxW: Float
            val colDeptX: Float
            val colDeptMaxW: Float
            val colShirtX: Float
            val colShirtMaxW: Float
            val colStatusX: Float
            val colStatusMaxW: Float
            val colSigX: Float

            if (isLandscape) {
                colNameX = margin + 30f
                if (includeSignatureSpace) {
                    colNameMaxW = 214f
                    colPhoneX = margin + 250f
                    colPhoneMaxW = 94f
                    colDeptX = margin + 350f
                    colDeptMaxW = 134f
                    colShirtX = margin + 490f
                    colShirtMaxW = 50f
                    colStatusX = margin + 546f
                    colStatusMaxW = 86f
                    colSigX = margin + 638f
                } else {
                    colNameMaxW = 258f
                    colPhoneX = margin + 294f
                    colPhoneMaxW = 110f
                    colDeptX = margin + 410f
                    colDeptMaxW = 164f
                    colShirtX = margin + 580f
                    colShirtMaxW = 62f
                    colStatusX = margin + 648f
                    colStatusMaxW = 116f
                    colSigX = pageWidth - margin
                }
            } else {
                colNameX = margin + 24f
                if (includeSignatureSpace) {
                    colNameMaxW = 130f
                    colPhoneX = margin + 158f
                    colPhoneMaxW = 72f
                    colDeptX = margin + 234f
                    colDeptMaxW = 82f
                    colShirtX = margin + 320f
                    colShirtMaxW = 38f
                    colStatusX = margin + 362f
                    colStatusMaxW = 64f
                    colSigX = margin + 430f
                } else {
                    colNameMaxW = 160f
                    colPhoneX = margin + 190f
                    colPhoneMaxW = 80f
                    colDeptX = margin + 276f
                    colDeptMaxW = 110f
                    colShirtX = margin + 392f
                    colShirtMaxW = 44f
                    colStatusX = margin + 442f
                    colStatusMaxW = 75f
                    colSigX = pageWidth - margin
                }
            }

            canvas.drawRect(margin, y, pageWidth - margin, y + 20f, headerBgPaint)
            canvas.drawText("#", colNumX, y + 13.5f, headerTextPaint)
            canvas.drawText("Nombre completo", colNameX, y + 13.5f, headerTextPaint)
            canvas.drawText("Teléfono", colPhoneX, y + 13.5f, headerTextPaint)
            canvas.drawText("Departamento", colDeptX, y + 13.5f, headerTextPaint)
            canvas.drawText("Talla", colShirtX, y + 13.5f, headerTextPaint)
            canvas.drawText("Estado", colStatusX, y + 13.5f, headerTextPaint)
            if (includeSignatureSpace) {
                canvas.drawText("Firma", colSigX, y + 13.5f, headerTextPaint)
            }
            y += 22f

            if (rows.isEmpty()) {
                canvas.drawText(
                    "No hay participantes en la categoría \"${scope.labelEs}\".",
                    margin + 8f,
                    y + 15f,
                    bodyPaint
                )
                y += rowHeight
                canvas.drawLine(margin, y, pageWidth - margin, y, linePaint)
            } else {
                rows.forEach { (num, att) ->
                    val p = peopleMap[att.personId]
                    val nameStr = fitText(p?.fullName ?: "—", bodyPaint, colNameMaxW)
                    val phoneStr = fitText(p?.phone?.ifBlank { "—" } ?: "—", bodyPaint, colPhoneMaxW)
                    val deptStr = fitText(p?.department?.ifBlank { "—" } ?: "—", bodyPaint, colDeptMaxW)
                    val shirtStr = fitText(p?.shirtSize?.ifBlank { "—" } ?: "—", bodyPaint, colShirtMaxW)
                    val statusStr = fitText(att.status.labelEs, bodyPaint, colStatusMaxW)

                    canvas.drawText(num.toString(), colNumX, y + 15f, bodyPaint)
                    canvas.drawText(nameStr, colNameX, y + 15f, bodyPaint)
                    canvas.drawText(phoneStr, colPhoneX, y + 15f, bodyPaint)
                    canvas.drawText(deptStr, colDeptX, y + 15f, bodyPaint)
                    canvas.drawText(shirtStr, colShirtX, y + 15f, bodyPaint)
                    canvas.drawText(statusStr, colStatusX, y + 15f, bodyPaint)
                    if (includeSignatureSpace) {
                        canvas.drawLine(colSigX, y + 17f, pageWidth - margin - 6f, y + 17f, linePaint)
                    }
                    y += rowHeight
                    canvas.drawLine(margin, y, pageWidth - margin, y, linePaint)
                }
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
        val outFile = File(outDir, "Reporte_${safeName}${scope.fileSuffix}_${event.date}.pdf")
        FileOutputStream(outFile).use { pdf.writeTo(it) }
        pdf.close()
        return outFile
    }

    private fun fitText(text: String, paint: Paint, maxWidth: Float): String {
        if (text.isEmpty() || maxWidth <= 4f) return ""
        val count = paint.breakText(text, true, maxWidth, null)
        return if (count >= text.length) text else text.take((count - 1).coerceAtLeast(1)) + "…"
    }
}
