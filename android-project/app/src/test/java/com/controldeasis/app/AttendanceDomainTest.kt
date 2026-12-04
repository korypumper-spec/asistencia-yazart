package com.controldeasis.app

import com.controldeasis.app.data.local.AttendanceEntity
import com.controldeasis.app.data.local.AttendanceStatus
import com.controldeasis.app.data.local.EventEntity
import com.controldeasis.app.data.local.PersonEntity
import com.controldeasis.app.domain.AttendanceDomain
import com.controldeasis.app.domain.EventLifecycle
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
}
