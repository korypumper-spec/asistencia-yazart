package com.controldeasis.app.domain

import com.controldeasis.app.data.local.AttendanceEntity
import com.controldeasis.app.data.local.AttendanceStatus
import com.controldeasis.app.data.local.EventEntity
import com.controldeasis.app.data.local.PersonEntity
import java.text.Normalizer
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale

enum class EventLifecycle(val labelEs: String) {
    VIGENTES("Hoy · Vigente"),
    PROXIMOS("Próximo"),
    FINALIZADOS("Finalizado")
}

enum class EventLifecycleFilter(val labelEs: String) {
    TODOS("Todos"),
    VIGENTES("Vigentes"),
    PROXIMOS("Próximos"),
    FINALIZADOS("Finalizados")
}

enum class EventSortOption(val labelEs: String) {
    DATE_ASC("Fecha (próximos primero)"),
    DATE_DESC("Fecha (más recientes)"),
    NAME_ASC("Nombre (A-Z)")
}

enum class PersonGender(val labelEs: String) {
    MASCULINO("Masculino"),
    FEMENINO("Femenino")
}

enum class EventReportScope(
    val labelEs: String,
    val shortLabelEs: String,
    val fileSuffix: String
) {
    TODOS(
        labelEs = "Todos los participantes",
        shortLabelEs = "Todos",
        fileSuffix = ""
    ),
    PENDIENTE_CONFIRMAR(
        labelEs = "Pendiente de confirmar",
        shortLabelEs = "Pendiente confirmar",
        fileSuffix = "_PendienteConfirmar"
    ),
    POR_REGISTRAR_ASISTENCIA(
        labelEs = "Por registrar asistencia",
        shortLabelEs = "Por registrar asist.",
        fileSuffix = "_PorRegistrarAsistencia"
    ),
    FALTANTE(
        labelEs = "Faltante",
        shortLabelEs = "Faltante",
        fileSuffix = "_Faltante"
    )
}

enum class PersonSortOption(val labelEs: String) {
    NAME_ASC("Nombre (A-Z)"),
    NAME_DESC("Nombre (Z-A)"),
    ATTENDED_DESC("Más eventos asistidos"),
    DEPT_ASC("Departamento / Área"),
    EMP_ASC("Número de empleado"),
    RECENT("Más recientes")
}

data class PersonAttendanceSummary(
    val totalRegisteredEvents: Int = 0,
    val attendedEventsCount: Int = 0,
    val confirmedEventsCount: Int = 0
)

data class PersonAttendedEventItem(
    val attendance: AttendanceEntity,
    val event: EventEntity
)

data class DuplicateCheckResult(
    val isDuplicate: Boolean,
    val reason: String? = null
)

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
    val SHIRT_SIZE_OPTIONS = listOf("XS", "S", "M", "L", "XL", "XXL")

    private val esLocale = Locale("es", "MX")
    private val spanishDateTimeFmt = SimpleDateFormat("dd/MM/yyyy HH:mm", esLocale)
    private val spanishDateOnlyFmt = DateTimeFormatter.ofPattern("d 'de' MMM yyyy", esLocale)
    private val spanishTodayHeaderFmt = DateTimeFormatter.ofPattern("EEEE, d 'de' MMMM 'de' yyyy", esLocale)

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

    fun getTodayLocalDateString(): String {
        return LocalDate.now().toString() // YYYY-MM-DD
    }

    fun formatTodayHeader(): String {
        val formatted = LocalDate.now().format(spanishTodayHeaderFmt)
        return formatted.replaceFirstChar { if (it.isLowerCase()) it.titlecase(esLocale) else it.toString() }
    }

    fun formatSpanishDate(dateStr: String): String {
        return runCatching {
            LocalDate.parse(dateStr).format(spanishDateOnlyFmt)
        }.getOrElse { dateStr }
    }

    fun formatSpanishDateTime(timestamp: Long?): String {
        if (timestamp == null) return "—"
        return spanishDateTimeFmt.format(Date(timestamp))
    }

    fun getEventLifecycleState(
        event: EventEntity,
        todayStr: String = getTodayLocalDateString()
    ): EventLifecycle {
        return when {
            event.date == todayStr -> EventLifecycle.VIGENTES
            event.date > todayStr -> EventLifecycle.PROXIMOS
            else -> EventLifecycle.FINALIZADOS
        }
    }

    fun detectDuplicatePerson(
        fullName: String,
        employeeNumber: String,
        existingPeople: List<PersonEntity>,
        excludeId: String? = null
    ): DuplicateCheckResult {
        val cleanName = fullName.trim().replace(Regex("\\s+"), " ")
        val normName = normalizeName(cleanName)
        val normEmp = normalizeEmployeeNumber(employeeNumber)

        if (normName.isNotEmpty()) {
            val matchName = existingPeople.firstOrNull {
                it.id != excludeId && it.normalizedName == normName
            }
            if (matchName != null) {
                return DuplicateCheckResult(
                    isDuplicate = true,
                    reason = "Ya existe una persona registrada con el nombre \"${matchName.fullName}\"."
                )
            }
        }

        if (normEmp.isNotEmpty()) {
            val matchEmp = existingPeople.firstOrNull {
                it.id != excludeId && it.employeeNumber.isNotBlank() &&
                    normalizeEmployeeNumber(it.employeeNumber) == normEmp
            }
            if (matchEmp != null) {
                return DuplicateCheckResult(
                    isDuplicate = true,
                    reason = "El número de empleado $normEmp ya pertenece a \"${matchEmp.fullName}\"."
                )
            }
        }

        return DuplicateCheckResult(isDuplicate = false)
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

    fun calculatePersonAttendanceSummaries(
        attendances: List<AttendanceEntity>
    ): Map<String, PersonAttendanceSummary> {
        val grouped = attendances.groupBy { it.personId }
        return grouped.mapValues { (_, records) ->
            PersonAttendanceSummary(
                totalRegisteredEvents = records.size,
                attendedEventsCount = records.count { it.status == AttendanceStatus.ASISTIO },
                confirmedEventsCount = records.count { it.status == AttendanceStatus.CONFIRMADO }
            )
        }
    }

    fun getPersonAttendedEvents(
        personId: String,
        attendances: List<AttendanceEntity>,
        eventMap: Map<String, EventEntity>
    ): List<PersonAttendedEventItem> {
        return attendances
            .asSequence()
            .filter { it.personId == personId && it.status == AttendanceStatus.ASISTIO }
            .mapNotNull { att -> eventMap[att.eventId]?.let { ev -> PersonAttendedEventItem(att, ev) } }
            .sortedWith(
                compareByDescending<PersonAttendedEventItem> { it.event.date }
                    .thenByDescending { it.event.time }
                    .thenByDescending { it.attendance.attendedAt ?: it.attendance.updatedAt }
            )
            .toList()
    }

    fun getPersonAllEventParticipations(
        personId: String,
        attendances: List<AttendanceEntity>,
        eventMap: Map<String, EventEntity>
    ): List<PersonAttendedEventItem> {
        return attendances
            .asSequence()
            .filter { it.personId == personId }
            .mapNotNull { att -> eventMap[att.eventId]?.let { ev -> PersonAttendedEventItem(att, ev) } }
            .sortedWith(
                compareByDescending<PersonAttendedEventItem> { it.event.date }
                    .thenByDescending { it.event.time }
                    .thenByDescending { it.attendance.updatedAt }
            )
            .toList()
    }

    fun filterAttendancesByScope(
        attendances: List<AttendanceEntity>,
        scope: EventReportScope
    ): List<AttendanceEntity> {
        return when (scope) {
            EventReportScope.TODOS -> attendances
            EventReportScope.PENDIENTE_CONFIRMAR -> attendances.filter { it.status == AttendanceStatus.PENDIENTE }
            EventReportScope.POR_REGISTRAR_ASISTENCIA -> attendances.filter { it.status == AttendanceStatus.CONFIRMADO }
            EventReportScope.FALTANTE -> attendances.filter { it.status == AttendanceStatus.NO_ASISTIO }
        }
    }

    fun countForReportScope(
        attendances: List<AttendanceEntity>,
        scope: EventReportScope
    ): Int = filterAttendancesByScope(attendances, scope).size
}
