import { describe, expect, it } from 'vitest';
import ExcelJS from 'exceljs';
import JSZip from 'jszip';
import {
  applyAttendanceTransition,
  calculateEventStats,
  detectDuplicatePerson,
  getEventLifecycleState,
  normalizeText,
  revertLastAttendanceOperation,
} from '../utils/attendanceLogic';
import { generateEventExcel } from '../services/excelExport';
import { generateEventPdf } from '../services/pdfExport';
import {
  createFullBackupZip,
  inspectBackupZip,
  mergeOrReplaceFromBackup,
} from '../services/backupService';
import { buildEventSummaryMessage, getWhatsAppShareUrl } from '../services/shareService';
import {
  AppSettings,
  AttendanceEvent,
  AttendanceHistoryEntry,
  AttendanceRecord,
  Person,
} from '../types/attendance';

const sampleSettings: AppSettings = {
  id: 'app_settings',
  commercialName: 'Control de Asistencia Pro',
  organizationName: 'Grupo Industrial Norte',
  logoDataUrl: null,
  updatedAt: '2026-12-04T09:00:00.000Z',
};

const samplePeople: Person[] = [
  {
    id: 'per_1',
    fullName: 'María José López',
    normalizedName: normalizeText('María José López'),
    employeeNumber: 'EMP-001',
    phone: '5511223344',
    department: 'Operaciones',
    notes: '',
    createdAt: '2026-12-01T10:00:00.000Z',
    updatedAt: '2026-12-01T10:00:00.000Z',
  },
  {
    id: 'per_2',
    fullName: 'Carlos Méndez',
    normalizedName: normalizeText('Carlos Méndez'),
    employeeNumber: 'EMP-002',
    phone: '5599887766',
    department: 'Seguridad',
    notes: '',
    createdAt: '2026-12-01T10:00:00.000Z',
    updatedAt: '2026-12-01T10:00:00.000Z',
  },
];

const sampleEvent: AttendanceEvent = {
  id: 'evt_1',
  name: 'Simulacro Anual 2026',
  description: 'Simulacro general de planta',
  date: '2026-12-04',
  time: '10:00',
  location: 'Patio Central',
  notes: 'Portar casco',
  createdAt: '2026-12-01T10:00:00.000Z',
  updatedAt: '2026-12-01T10:00:00.000Z',
};

describe('Control de Asistencia — Pruebas Funcionales y de Dominio', () => {
  it('1. Clasifica eventos en próximos, vigentes y finalizados correctamente', () => {
    expect(getEventLifecycleState({ ...sampleEvent, date: '2026-12-05' }, '2026-12-04')).toBe('proximos');
    expect(getEventLifecycleState({ ...sampleEvent, date: '2026-12-04' }, '2026-12-04')).toBe('vigentes');
    expect(getEventLifecycleState({ ...sampleEvent, date: '2026-12-03' }, '2026-12-04')).toBe('finalizados');
  });

  it('2. Detecta duplicados en el directorio por nombre normalizado o número de empleado', () => {
    const dupName = detectDuplicatePerson(
      { fullName: '  maria   jose lopez ', employeeNumber: 'EMP-999' },
      samplePeople
    );
    expect(dupName.isDuplicate).toBe(true);

    const dupEmp = detectDuplicatePerson(
      { fullName: 'Persona Nueva', employeeNumber: 'emp-002' },
      samplePeople
    );
    expect(dupEmp.isDuplicate).toBe(true);

    const uniquePerson = detectDuplicatePerson(
      { fullName: 'Ana Sofía Ruiz', employeeNumber: 'EMP-003' },
      samplePeople
    );
    expect(uniquePerson.isDuplicate).toBe(false);
  });

  it('3. Diferencia Confirmar asistencia de Asistencia efectiva y permite revertir operaciones', () => {
    const baseRecord: AttendanceRecord = {
      id: 'att_1',
      eventId: 'evt_1',
      personId: 'per_1',
      status: 'PENDIENTE',
      confirmedAt: null,
      attendedAt: null,
      updatedAt: '2026-12-04T08:00:00.000Z',
      notes: '',
    };

    const step1 = applyAttendanceTransition(
      baseRecord,
      'CONFIRMADO',
      'Confirmación de asistencia',
      '',
      '2026-12-04T09:00:00.000Z'
    );
    expect(step1.updatedRecord.status).toBe('CONFIRMADO');
    expect(step1.updatedRecord.confirmedAt).toBe('2026-12-04T09:00:00.000Z');
    expect(step1.updatedRecord.attendedAt).toBeNull();

    const step2 = applyAttendanceTransition(
      step1.updatedRecord,
      'ASISTIO',
      'Registro de asistencia efectiva',
      '',
      '2026-12-04T10:05:00.000Z'
    );
    expect(step2.updatedRecord.status).toBe('ASISTIO');
    expect(step2.updatedRecord.confirmedAt).toBe('2026-12-04T09:00:00.000Z');
    expect(step2.updatedRecord.attendedAt).toBe('2026-12-04T10:05:00.000Z');

    const reverted = revertLastAttendanceOperation(
      step2.updatedRecord,
      [step1.historyEntry, step2.historyEntry],
      '2026-12-04T10:06:00.000Z'
    );
    expect(reverted).not.toBeNull();
    expect(reverted!.updatedRecord.status).toBe('CONFIRMADO');
    expect(reverted!.updatedRecord.attendedAt).toBeNull();
  });

  it('4. Calcula estadísticas automáticas exactas', () => {
    const records: AttendanceRecord[] = [
      { id: '1', eventId: 'evt_1', personId: 'p1', status: 'PENDIENTE', confirmedAt: null, attendedAt: null, updatedAt: '', notes: '' },
      { id: '2', eventId: 'evt_1', personId: 'p2', status: 'CONFIRMADO', confirmedAt: '2026-12-04T08:00:00Z', attendedAt: null, updatedAt: '', notes: '' },
      { id: '3', eventId: 'evt_1', personId: 'p3', status: 'ASISTIO', confirmedAt: '2026-12-04T08:00:00Z', attendedAt: '2026-12-04T10:00:00Z', updatedAt: '', notes: '' },
      { id: '4', eventId: 'evt_1', personId: 'p4', status: 'NO_ASISTIO', confirmedAt: null, attendedAt: null, updatedAt: '', notes: '' },
      { id: '5', eventId: 'evt_1', personId: 'p5', status: 'CANCELADO', confirmedAt: null, attendedAt: null, updatedAt: '', notes: '' },
    ];
    const stats = calculateEventStats(records);
    expect(stats.total).toBe(5);
    expect(stats.pendientes).toBe(1);
    expect(stats.confirmados).toBe(1);
    expect(stats.asistieron).toBe(1);
    expect(stats.noAsistieron).toBe(1);
    expect(stats.cancelados).toBe(1);
    expect(stats.porcentajeConfirmacion).toBe(40);
    expect(stats.porcentajeAsistenciaEfectiva).toBe(20);
  });

  it('5. Genera archivo Excel XLSX real con dos hojas, participantes y autofiltro', async () => {
    const peopleMap = new Map(samplePeople.map((p) => [p.id, p]));
    const attendances: AttendanceRecord[] = [
      {
        id: 'att_1',
        eventId: 'evt_1',
        personId: 'per_1',
        status: 'ASISTIO',
        confirmedAt: '2026-12-04T08:30:00.000Z',
        attendedAt: '2026-12-04T10:00:00.000Z',
        updatedAt: '2026-12-04T10:00:00.000Z',
        notes: '',
      },
    ];
    const history: AttendanceHistoryEntry[] = [];

    const excelResult = await generateEventExcel({
      event: sampleEvent,
      attendances,
      peopleMap,
      history,
      settings: sampleSettings,
    });

    expect(excelResult.filename.endsWith('.xlsx')).toBe(true);
    const buf = await excelResult.blob.arrayBuffer();
    const wb = new ExcelJS.Workbook();
    await wb.xlsx.load(buf);

    expect(wb.worksheets.length).toBe(2);
    expect(wb.worksheets[0].name).toBe('Participantes');
    expect(wb.worksheets[0].getCell('B1').value).toBe('CONFIRMACION DE ASISTENCIA YAZART');
    expect(String(wb.worksheets[0].getCell('B2').value)).toContain(sampleEvent.name);
    expect(String(wb.worksheets[0].getCell('B3').value)).toContain(sampleEvent.location);
    expect(wb.worksheets[1].name).toBe('Estadísticas e Historial');
    expect(wb.worksheets[0].autoFilter).toBeDefined();
  });

  it('6. Genera archivo PDF imprimible válido en orientación vertical y horizontal', async () => {
    const peopleMap = new Map(samplePeople.map((p) => [p.id, p]));
    const attendances: AttendanceRecord[] = [
      {
        id: 'att_1',
        eventId: 'evt_1',
        personId: 'per_1',
        status: 'CONFIRMADO',
        confirmedAt: '2026-12-04T08:30:00.000Z',
        attendedAt: null,
        updatedAt: '2026-12-04T08:30:00.000Z',
        notes: '',
      },
    ];

    const pdfPortrait = generateEventPdf({
      event: sampleEvent,
      attendances,
      peopleMap,
      settings: sampleSettings,
      orientation: 'portrait',
      includeSignatureSpace: true,
    });

    const headerBytes = new Uint8Array(await pdfPortrait.blob.slice(0, 5).arrayBuffer());
    const magic = String.fromCharCode(...headerBytes);
    expect(magic).toBe('%PDF-');

    const pdfLandscape = generateEventPdf({
      event: sampleEvent,
      attendances,
      peopleMap,
      settings: sampleSettings,
      orientation: 'landscape',
      includeSignatureSpace: true,
    });
    expect(pdfLandscape.blob.size).toBeGreaterThan(500);
  });

  it('7. Exporta respaldo ZIP, valida integridad SHA-256, rechaza alteraciones y restaura en otro dispositivo', async () => {
    const attendances: AttendanceRecord[] = [
      {
        id: 'att_1',
        eventId: 'evt_1',
        personId: 'per_1',
        status: 'ASISTIO',
        confirmedAt: '2026-12-04T08:30:00.000Z',
        attendedAt: '2026-12-04T10:00:00.000Z',
        updatedAt: '2026-12-04T10:00:00.000Z',
        notes: '',
      },
    ];
    const history: AttendanceHistoryEntry[] = [
      {
        id: 'hist_1',
        eventId: 'evt_1',
        personId: 'per_1',
        attendanceId: 'att_1',
        previousStatus: 'CONFIRMADO',
        newStatus: 'ASISTIO',
        actionLabel: 'Registro de asistencia efectiva',
        timestamp: '2026-12-04T10:00:00.000Z',
        note: '',
      },
    ];

    const backupZip = await createFullBackupZip({
      events: [sampleEvent],
      people: samplePeople,
      attendances,
      history,
      settings: sampleSettings,
      deviceLabel: 'Teléfono Origen',
    });

    const zipBytes = await backupZip.blob.arrayBuffer();

    // Inspección en dispositivo nuevo vacío
    const cleanInspection = await inspectBackupZip(zipBytes, [], []);
    expect(cleanInspection.validIntegrity).toBe(true);
    expect(cleanInspection.summary?.totalEvents).toBe(1);
    expect(cleanInspection.summary?.totalPeople).toBe(2);
    expect(cleanInspection.summary?.duplicatePeople).toBe(0);

    // Restauración completa en nuevo dispositivo preservando relaciones
    const restoredDeviceData = mergeOrReplaceFromBackup(
      { events: [], people: [], attendances: [], history: [], settings: sampleSettings },
      cleanInspection.payload!,
      'replace_all'
    );
    expect(restoredDeviceData.events).toHaveLength(1);
    expect(restoredDeviceData.people).toHaveLength(2);
    expect(restoredDeviceData.attendances[0].status).toBe('ASISTIO');
    expect(restoredDeviceData.history).toHaveLength(1);

    // Inspección contra dispositivo con duplicados existentes
    const dupInspection = await inspectBackupZip(zipBytes, [sampleEvent], samplePeople);
    expect(dupInspection.summary?.duplicateEvents).toBe(1);
    expect(dupInspection.summary?.duplicatePeople).toBe(2);

    // Alterar un archivo JSON dentro del ZIP debe fallar la verificación SHA-256
    const tamperedZip = await JSZip.loadAsync(zipBytes);
    tamperedZip.file('events.json', '[]');
    const tamperedBytes = await tamperedZip.generateAsync({ type: 'uint8array' });
    const tamperedInspection = await inspectBackupZip(tamperedBytes, [], []);
    expect(tamperedInspection.validIntegrity).toBe(false);
  });

  it('8. Construye resumen automático y enlace compatible con WhatsApp', () => {
    const attendances: AttendanceRecord[] = [
      {
        id: 'att_1',
        eventId: 'evt_1',
        personId: 'per_1',
        status: 'ASISTIO',
        confirmedAt: '2026-12-04T08:30:00.000Z',
        attendedAt: '2026-12-04T10:00:00.000Z',
        updatedAt: '2026-12-04T10:00:00.000Z',
        notes: '',
      },
    ];
    const msg = buildEventSummaryMessage({
      event: sampleEvent,
      attendances,
      settings: sampleSettings,
    });
    expect(msg).toContain('Simulacro Anual 2026');
    expect(msg).toContain('Asistentes efectivos: 1');
    const url = getWhatsAppShareUrl(msg);
    expect(url.startsWith('https://wa.me/?text=')).toBe(true);
  });
});
