package com.controldeasis.app

import com.controldeasis.app.backup.BackupBody
import com.controldeasis.app.backup.BackupManifest
import com.controldeasis.app.data.local.AppSettingsEntity
import com.controldeasis.app.data.local.AttendanceEntity
import com.controldeasis.app.data.local.AttendanceStatus
import com.controldeasis.app.data.local.EventEntity
import com.controldeasis.app.data.local.PersonEntity
import com.controldeasis.app.domain.AttendanceDomain
import com.controldeasis.app.domain.EventLifecycle
import com.controldeasis.app.domain.EventReportScope
import com.controldeasis.app.domain.PersonGender
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AttendanceDomainTest {

    @Test
    fun `normalizeName removes accents and collapses spaces`() {
        assertEquals(
            "maria jose lopez",
            AttendanceDomain.normalizeName("  María   José  López ")
        )
    }

    @Test
    fun `detectDuplicatePerson catches duplicate name and employee number`() {
        val existing = listOf(
            PersonEntity(
                id = "per_1",
                fullName = "Juan Pérez López",
                normalizedName = AttendanceDomain.normalizeName("Juan Pérez López"),
                employeeNumber = "EMP-001",
                phone = "",
                department = "Seguridad",
                notes = "",
                createdAt = 1L,
                updatedAt = 1L
            )
        )
        assertTrue(AttendanceDomain.detectDuplicatePerson("juan perez lopez", "", existing).isDuplicate)
        assertTrue(AttendanceDomain.detectDuplicatePerson("Ana Ruiz", "emp-001", existing).isDuplicate)
        assertFalse(AttendanceDomain.detectDuplicatePerson("Juan Pérez López", "EMP-001", existing, excludeId = "per_1").isDuplicate)
        assertFalse(AttendanceDomain.detectDuplicatePerson("Carlos Gómez", "EMP-002", existing).isDuplicate)
    }

    @Test
    fun `getEventLifecycleState classifies vigentes, proximos, and finalizados`() {
        val today = "2026-12-04"
        val base = EventEntity("e", "Evento", "", today, "09:00", "", "", 1L, 1L)
        assertEquals(EventLifecycle.VIGENTES, AttendanceDomain.getEventLifecycleState(base, today))
        assertEquals(EventLifecycle.PROXIMOS, AttendanceDomain.getEventLifecycleState(base.copy(date = "2026-12-10"), today))
        assertEquals(EventLifecycle.FINALIZADOS, AttendanceDomain.getEventLifecycleState(base.copy(date = "2026-11-30"), today))
    }

    @Test
    fun `calculateStats distinguishes confirmation from effective attendance`() {
        val records = listOf(
            AttendanceEntity("1", "e1", "p1", AttendanceStatus.PENDIENTE, null, null, 1L),
            AttendanceEntity("2", "e1", "p2", AttendanceStatus.CONFIRMADO, 100L, null, 2L),
            AttendanceEntity("3", "e1", "p3", AttendanceStatus.ASISTIO, 100L, 200L, 3L),
            AttendanceEntity("4", "e1", "p4", AttendanceStatus.NO_ASISTIO, 100L, null, 4L),
            AttendanceEntity("5", "e1", "p5", AttendanceStatus.CANCELADO, null, null, 5L)
        )
        val stats = AttendanceDomain.calculateStats(records)
        assertEquals(5, stats.total)
        assertEquals(1, stats.pendientes)
        assertEquals(1, stats.confirmados)
        assertEquals(1, stats.asistieron)
        assertEquals(1, stats.noAsistieron)
        assertEquals(1, stats.cancelados)
        assertEquals(60.0, stats.confirmationPercentage, 0.1)
        assertEquals(20.0, stats.effectiveAttendancePercentage, 0.1)
    }

    @Test
    fun `filterAttendancesByScope and countForReportScope match pending confirm, pending attendance, and missing`() {
        val records = listOf(
            AttendanceEntity("1", "e1", "p1", AttendanceStatus.PENDIENTE, null, null, 1L),
            AttendanceEntity("2", "e1", "p2", AttendanceStatus.PENDIENTE, null, null, 2L),
            AttendanceEntity("3", "e1", "p3", AttendanceStatus.CONFIRMADO, 100L, null, 3L),
            AttendanceEntity("4", "e1", "p4", AttendanceStatus.ASISTIO, 100L, 200L, 4L),
            AttendanceEntity("5", "e1", "p5", AttendanceStatus.NO_ASISTIO, 100L, null, 5L),
            AttendanceEntity("6", "e1", "p6", AttendanceStatus.CANCELADO, null, null, 6L)
        )

        assertEquals(6, AttendanceDomain.countForReportScope(records, EventReportScope.TODOS))
        assertEquals(listOf("1", "2"), AttendanceDomain.filterAttendancesByScope(records, EventReportScope.PENDIENTE_CONFIRMAR).map { it.id })
        assertEquals(2, AttendanceDomain.countForReportScope(records, EventReportScope.PENDIENTE_CONFIRMAR))
        assertEquals(listOf("3"), AttendanceDomain.filterAttendancesByScope(records, EventReportScope.POR_REGISTRAR_ASISTENCIA).map { it.id })
        assertEquals(1, AttendanceDomain.countForReportScope(records, EventReportScope.POR_REGISTRAR_ASISTENCIA))
        assertEquals(listOf("5"), AttendanceDomain.filterAttendancesByScope(records, EventReportScope.FALTANTE).map { it.id })
        assertEquals(1, AttendanceDomain.countForReportScope(records, EventReportScope.FALTANTE))

        assertEquals("", EventReportScope.TODOS.fileSuffix)
        assertEquals("_PendienteConfirmar", EventReportScope.PENDIENTE_CONFIRMAR.fileSuffix)
        assertEquals("_PorRegistrarAsistencia", EventReportScope.POR_REGISTRAR_ASISTENCIA.fileSuffix)
        assertEquals("_Faltante", EventReportScope.FALTANTE.fileSuffix)
    }

    @Test
    fun `calculatePersonAttendanceSummaries and getPersonAttendedEvents count and list only attended events`() {
        val e1 = EventEntity("e1", "Concierto Norte", "", "2026-12-01", "20:00", "Arena", "", 1L, 1L)
        val e2 = EventEntity("e2", "Festival Sur", "", "2026-12-10", "18:00", "Estadio", "", 2L, 2L)
        val e3 = EventEntity("e3", "Expo Centro", "", "2026-11-15", "10:00", "Centro", "", 3L, 3L)
        val eventMap = listOf(e1, e2, e3).associateBy { it.id }

        val attendances = listOf(
            AttendanceEntity("a1", "e1", "p1", AttendanceStatus.ASISTIO, 100L, 150L, 150L),
            AttendanceEntity("a2", "e2", "p1", AttendanceStatus.CONFIRMADO, 200L, null, 200L),
            AttendanceEntity("a3", "e3", "p1", AttendanceStatus.ASISTIO, 50L, 90L, 90L),
            AttendanceEntity("a4", "e1", "p2", AttendanceStatus.PENDIENTE, null, null, 100L),
            AttendanceEntity("a5", "e2", "p2", AttendanceStatus.NO_ASISTIO, 100L, null, 120L)
        )

        val summaries = AttendanceDomain.calculatePersonAttendanceSummaries(attendances)
        assertEquals(3, summaries["p1"]?.totalRegisteredEvents)
        assertEquals(2, summaries["p1"]?.attendedEventsCount)
        assertEquals(1, summaries["p1"]?.confirmedEventsCount)

        assertEquals(2, summaries["p2"]?.totalRegisteredEvents)
        assertEquals(0, summaries["p2"]?.attendedEventsCount)

        val p1Attended = AttendanceDomain.getPersonAttendedEvents("p1", attendances, eventMap)
        assertEquals(listOf("e1", "e3"), p1Attended.map { it.event.id })
        assertTrue(AttendanceDomain.getPersonAttendedEvents("p2", attendances, eventMap).isEmpty())
        assertEquals(3, AttendanceDomain.getPersonAllEventParticipations("p1", attendances, eventMap).size)
    }

    @Test
    fun `person gender and shirt size options cover masculino femenino and standard sizes`() {
        assertEquals(listOf("Masculino", "Femenino"), PersonGender.entries.map { it.labelEs })
        assertTrue(AttendanceDomain.SHIRT_SIZE_OPTIONS.containsAll(listOf("XS", "S", "M", "L", "XL", "XXL")))
        val person = PersonEntity(
            id = "p_test",
            fullName = "Ana Torres",
            normalizedName = "ana torres",
            employeeNumber = "EMP-200",
            phone = "5512345678",
            department = "Operaciones",
            notes = "",
            createdAt = 1L,
            updatedAt = 1L,
            gender = PersonGender.FEMENINO.labelEs,
            height = "1.68 m",
            shirtSize = "M"
        )
        assertEquals("Femenino", person.gender)
        assertEquals("1.68 m", person.height)
        assertEquals("M", person.shirtSize)
    }

    @Test
    fun `backup manifest and body serialize idPhotoFiles and preserve legacy compatibility`() {
        val person = PersonEntity(
            id = "per_10",
            fullName = "Carlos Ruiz",
            normalizedName = "carlos ruiz",
            employeeNumber = "EMP-10",
            phone = "5511223344",
            department = "Seguridad",
            notes = "",
            createdAt = 1L,
            updatedAt = 1L,
            idPhotoUri = "content://media/external/images/media/42"
        )
        val body = BackupBody(
            events = emptyList(),
            people = listOf(person),
            attendances = emptyList(),
            history = emptyList(),
            settings = AppSettingsEntity(updatedAt = 100L),
            idPhotoFiles = mapOf("per_10" to "photos/per_10.jpg")
        )
        val manifest = BackupManifest(
            exportedAt = 100L,
            eventsCount = 0,
            peopleCount = 1,
            attendancesCount = 0,
            historyCount = 0,
            checksumSha256 = "abc",
            idPhotosCount = 1
        )
        val json = Json { ignoreUnknownKeys = true }
        val decodedBody = json.decodeFromString<BackupBody>(json.encodeToString(body))
        val decodedManifest = json.decodeFromString<BackupManifest>(json.encodeToString(manifest))
        assertEquals("photos/per_10.jpg", decodedBody.idPhotoFiles["per_10"])
        assertEquals(1, decodedManifest.idPhotosCount)
    }
}
