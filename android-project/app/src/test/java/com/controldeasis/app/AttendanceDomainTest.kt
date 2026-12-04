package com.controldeasis.app

import com.controldeasis.app.data.local.AttendanceEntity
import com.controldeasis.app.data.local.AttendanceStatus
import com.controldeasis.app.domain.AttendanceDomain
import org.junit.Assert.assertEquals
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
