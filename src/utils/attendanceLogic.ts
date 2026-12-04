import {
  AttendanceEvent,
  AttendanceHistoryEntry,
  AttendanceRecord,
  AttendanceStatus,
  EventLifecycleFilter,
  EventStatistics,
  Person,
} from '../types/attendance';

export const STATUS_LABELS: Record<AttendanceStatus, string> = {
  PENDIENTE: 'Pendiente',
  CONFIRMADO: 'Confirmado',
  ASISTIO: 'Asistió',
  NO_ASISTIO: 'No asistió',
  CANCELADO: 'Cancelado',
};

export function generateId(prefix = 'id'): string {
  if (typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function') {
    return `${prefix}_${crypto.randomUUID()}`;
  }
  const randomPart = Math.random().toString(36).slice(2, 10);
  return `${prefix}_${Date.now().toString(36)}_${randomPart}`;
}

export function normalizeText(value: string): string {
  return value
    .trim()
    .replace(/\s+/g, ' ')
    .normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '')
    .toLowerCase();
}

export function normalizeEmployeeNumber(value: string): string {
  return value.trim().replace(/\s+/g, '').toUpperCase();
}

export function detectDuplicatePerson(
  candidate: { fullName: string; employeeNumber?: string },
  existingPeople: Person[],
  ignorePersonId?: string
): { isDuplicate: boolean; reason?: string; matchedPerson?: Person } {
  const normName = normalizeText(candidate.fullName);
  const normEmp = normalizeEmployeeNumber(candidate.employeeNumber ?? '');

  for (const person of existingPeople) {
    if (ignorePersonId && person.id === ignorePersonId) continue;

    if (normEmp && normalizeEmployeeNumber(person.employeeNumber) === normEmp) {
      return {
        isDuplicate: true,
        reason: `Ya existe una persona registrada con el número de empleado "${person.employeeNumber}".`,
        matchedPerson: person,
      };
    }

    if (normName && person.normalizedName === normName) {
      return {
        isDuplicate: true,
        reason: `Ya existe una persona registrada con el nombre "${person.fullName}".`,
        matchedPerson: person,
      };
    }
  }

  return { isDuplicate: false };
}

export function calculateEventStats(attendances: AttendanceRecord[]): EventStatistics {
  const total = attendances.length;
  let pendientes = 0;
  let confirmados = 0;
  let asistieron = 0;
  let noAsistieron = 0;
  let cancelados = 0;
  let totalConfirmaron = 0;

  for (const record of attendances) {
    switch (record.status) {
      case 'PENDIENTE':
        pendientes += 1;
        break;
      case 'CONFIRMADO':
        confirmados += 1;
        break;
      case 'ASISTIO':
        asistieron += 1;
        break;
      case 'NO_ASISTIO':
        noAsistieron += 1;
        break;
      case 'CANCELADO':
        cancelados += 1;
        break;
    }

    if (record.status === 'CONFIRMADO' || (record.confirmedAt !== null && record.status !== 'CANCELADO')) {
      totalConfirmaron += 1;
    }
  }

  const porcentajeConfirmacion = total > 0 ? Math.round((totalConfirmaron / total) * 1000) / 10 : 0;
  const porcentajeAsistenciaEfectiva = total > 0 ? Math.round((asistieron / total) * 1000) / 10 : 0;

  return {
    total,
    pendientes,
    confirmados,
    asistieron,
    noAsistieron,
    cancelados,
    totalConfirmaron,
    porcentajeConfirmacion,
    porcentajeAsistenciaEfectiva,
  };
}

export function applyAttendanceTransition(
  record: AttendanceRecord,
  targetStatus: AttendanceStatus,
  actionLabel: string,
  note = '',
  nowIso = new Date().toISOString()
): { updatedRecord: AttendanceRecord; historyEntry: AttendanceHistoryEntry } {
  const previousStatus = record.status;

  let confirmedAt = record.confirmedAt;
  let attendedAt = record.attendedAt;

  if (targetStatus === 'CONFIRMADO') {
    confirmedAt = nowIso;
    if (previousStatus === 'ASISTIO') {
      attendedAt = null;
    }
  } else if (targetStatus === 'ASISTIO') {
    attendedAt = nowIso;
  } else if (targetStatus === 'PENDIENTE') {
    confirmedAt = null;
    attendedAt = null;
  } else if (targetStatus === 'NO_ASISTIO' || targetStatus === 'CANCELADO') {
    if (previousStatus === 'ASISTIO') {
      attendedAt = null;
    }
  }

  const updatedRecord: AttendanceRecord = {
    ...record,
    status: targetStatus,
    confirmedAt,
    attendedAt,
    updatedAt: nowIso,
    notes: note ? note : record.notes,
  };

  const historyEntry: AttendanceHistoryEntry = {
    id: generateId('hist'),
    eventId: record.eventId,
    personId: record.personId,
    attendanceId: record.id,
    previousStatus,
    newStatus: targetStatus,
    actionLabel,
    timestamp: nowIso,
    note,
  };

  return { updatedRecord, historyEntry };
}

export function revertLastAttendanceOperation(
  record: AttendanceRecord,
  recordHistory: AttendanceHistoryEntry[],
  nowIso = new Date().toISOString()
): { updatedRecord: AttendanceRecord; historyEntry: AttendanceHistoryEntry } | null {
  if (recordHistory.length === 0) return null;

  const sorted = [...recordHistory].sort((a, b) => b.timestamp.localeCompare(a.timestamp));
  const latest = sorted[0];

  if (!latest.previousStatus) return null;

  const targetStatus = latest.previousStatus;
  let confirmedAt = record.confirmedAt;
  let attendedAt = record.attendedAt;

  if (targetStatus === 'PENDIENTE') {
    confirmedAt = null;
    attendedAt = null;
  } else if (targetStatus === 'CONFIRMADO') {
    attendedAt = null;
    if (!confirmedAt) {
      confirmedAt = nowIso;
    }
  } else if (targetStatus === 'NO_ASISTIO' || targetStatus === 'CANCELADO') {
    attendedAt = null;
  }

  const updatedRecord: AttendanceRecord = {
    ...record,
    status: targetStatus,
    confirmedAt,
    attendedAt,
    updatedAt: nowIso,
  };

  const historyEntry: AttendanceHistoryEntry = {
    id: generateId('hist'),
    eventId: record.eventId,
    personId: record.personId,
    attendanceId: record.id,
    previousStatus: record.status,
    newStatus: targetStatus,
    actionLabel: `Reversión a ${STATUS_LABELS[targetStatus]}`,
    timestamp: nowIso,
    note: `Revertido desde ${STATUS_LABELS[record.status]}`,
  };

  return { updatedRecord, historyEntry };
}

export function getTodayLocalDateString(referenceDate = new Date()): string {
  const year = referenceDate.getFullYear();
  const month = String(referenceDate.getMonth() + 1).padStart(2, '0');
  const day = String(referenceDate.getDate()).padStart(2, '0');
  return `${year}-${month}-${day}`;
}

export function getEventLifecycleState(
  event: AttendanceEvent,
  todayDateStr = getTodayLocalDateString()
): Exclude<EventLifecycleFilter, 'todos'> {
  if (event.date > todayDateStr) return 'proximos';
  if (event.date === todayDateStr) return 'vigentes';
  return 'finalizados';
}

export function getEventLifecycleLabel(state: Exclude<EventLifecycleFilter, 'todos'>): string {
  switch (state) {
    case 'proximos':
      return 'Próximo';
    case 'vigentes':
      return 'Vigente hoy';
    case 'finalizados':
      return 'Finalizado';
  }
}

export function formatSpanishDate(dateStr: string): string {
  if (!dateStr) return '—';
  const [y, m, d] = dateStr.split('-').map(Number);
  if (!y || !m || !d) return dateStr;
  const dt = new Date(y, m - 1, d);
  return new Intl.DateTimeFormat('es-MX', {
    day: '2-digit',
    month: 'short',
    year: 'numeric',
  }).format(dt);
}

export function formatSpanishDateTime(isoStr: string | null): string {
  if (!isoStr) return '—';
  const dt = new Date(isoStr);
  if (Number.isNaN(dt.getTime())) return isoStr;
  return new Intl.DateTimeFormat('es-MX', {
    day: '2-digit',
    month: '2-digit',
    year: 'numeric',
    hour: '2-digit',
    minute: '2-digit',
  }).format(dt);
}
