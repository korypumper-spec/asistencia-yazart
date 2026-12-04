package com.controldeasis.app.domain

import com.controldeasis.app.data.local.AttendanceEntity
import com.controldeasis.app.data.local.AttendanceStatus
import java.text.Normalizer

data class EventStatistics(
    val total: Int,
    val pendientes: Int,
    val confirmados: Int,
    val asistieron: Int,
    val noAsistieron: Int,
    val cancelados: Int,
    val confirmationPercentage: Double,
    val effectiveAttendancePercentage: Double
)

object AttendanceDomain {
    fun normalizeName(raw: String): String {
        val collapsed = raw.trim().replace(Regex("\\s+"), " ")
        val decomposed = Normalizer.normalize(collapsed, Normalizer.Form.NFD)
        return decomposed
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
            .lowercase()
    }

    fun normalizeEmployeeNumber(raw: String): String {
        return raw.trim().replace(Regex("\\s+"), "").uppercase()
    }

    fun calculateStats(records: List<AttendanceEntity>): EventStatistics {
        val total = records.size
        var pendientes = 0
        var confirmados = 0
        var asistieron = 0
        var noAsistieron = 0
        var cancelados = 0
        var totalConfirmedEver = 0

        for (r in records) {
            when (r.status) {
                AttendanceStatus.PENDIENTE -> pendientes++
                AttendanceStatus.CONFIRMADO -> confirmados++
                AttendanceStatus.ASISTIO -> asistieron++
                AttendanceStatus.NO_ASISTIO -> noAsistieron++
                AttendanceStatus.CANCELADO -> cancelados++
            }
            if (r.status == AttendanceStatus.CONFIRMADO || (r.confirmedAt != null && r.status != AttendanceStatus.CANCELADO)) {
                totalConfirmedEver++
            }
        }

        val confPct = if (total > 0) (totalConfirmedEver.toDouble() / total) * 100.0 else 0.0
        val attPct = if (total > 0) (asistieron.toDouble() / total) * 100.0 else 0.0

        return EventStatistics(
            total = total,
            pendientes = pendientes,
            confirmados = confirmados,
            asistieron = asistieron,
            noAsistieron = noAsistieron,
            cancelados = cancelados,
            confirmationPercentage = confPct,
            effectiveAttendancePercentage = attPct
        )
    }
}
