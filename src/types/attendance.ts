export type AttendanceStatus =
  | 'PENDIENTE'
  | 'CONFIRMADO'
  | 'ASISTIO'
  | 'NO_ASISTIO'
  | 'CANCELADO';

export type EventLifecycleFilter = 'todos' | 'proximos' | 'vigentes' | 'finalizados';

export interface AttendanceEvent {
  id: string;
  name: string;
  description: string;
  date: string; // YYYY-MM-DD
  time: string; // HH:mm
  location: string;
  notes: string;
  createdAt: string; // ISO 8601
  updatedAt: string; // ISO 8601
}

export interface Person {
  id: string;
  fullName: string;
  normalizedName: string;
  employeeNumber: string;
  phone: string;
  department: string;
  notes: string;
  createdAt: string;
  updatedAt: string;
}

export interface AttendanceRecord {
  id: string;
  eventId: string;
  personId: string;
  status: AttendanceStatus;
  confirmedAt: string | null;
  attendedAt: string | null;
  updatedAt: string;
  notes: string;
}

export interface AttendanceHistoryEntry {
  id: string;
  eventId: string;
  personId: string;
  attendanceId: string;
  previousStatus: AttendanceStatus | null;
  newStatus: AttendanceStatus;
  actionLabel: string;
  timestamp: string;
  note: string;
}

export interface AppSettings {
  id: 'app_settings';
  commercialName: string;
  organizationName: string;
  logoDataUrl: string | null;
  updatedAt: string;
}

export interface EventStatistics {
  total: number;
  pendientes: number;
  confirmados: number;
  asistieron: number;
  noAsistieron: number;
  cancelados: number;
  totalConfirmaron: number;
  porcentajeConfirmacion: number;
  porcentajeAsistenciaEfectiva: number;
}

export interface EnrichedParticipant {
  attendance: AttendanceRecord;
  person: Person;
  latestHistory: AttendanceHistoryEntry | null;
}

export type BackupRestoreStrategy = 'merge_skip_duplicates' | 'merge_update' | 'replace_all';

export interface BackupPayload {
  manifest: {
    appName: string;
    schemaVersion: number;
    exportedAt: string;
    deviceLabel: string;
    counts: {
      events: number;
      people: number;
      attendances: number;
      history: number;
    };
    checksumSha256: string;
  };
  events: AttendanceEvent[];
  people: Person[];
  attendances: AttendanceRecord[];
  history: AttendanceHistoryEntry[];
  settings: AppSettings | null;
}

export interface BackupInspectionResult {
  validIntegrity: boolean;
  errorMessage?: string;
  payload?: BackupPayload;
  summary?: {
    exportedAt: string;
    deviceLabel: string;
    totalEvents: number;
    totalPeople: number;
    totalAttendances: number;
    totalHistory: number;
    duplicateEvents: number;
    duplicatePeople: number;
    newEvents: number;
    newPeople: number;
  };
}
