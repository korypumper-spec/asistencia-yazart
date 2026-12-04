import ExcelJS from 'exceljs';
import {
  AppSettings,
  AttendanceEvent,
  AttendanceHistoryEntry,
  AttendanceRecord,
  Person,
} from '../types/attendance';
import {
  calculateEventStats,
  formatSpanishDate,
  formatSpanishDateTime,
  STATUS_LABELS,
} from '../utils/attendanceLogic';

import { dataUrlToImageInfo, resolveExportLogoDataUrl } from './emblemLoader';

export interface ExportFileResult {
  blob: Blob;
  filename: string;
}

function sanitizeFilename(name: string): string {
  return name
    .trim()
    .normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '')
    .replace(/[^a-zA-Z0-9_-]+/g, '_')
    .replace(/^_+|_+$/g, '') || 'Evento';
}

export async function generateEventExcel(params: {
  event: AttendanceEvent;
  attendances: AttendanceRecord[];
  peopleMap: Map<string, Person>;
  history: AttendanceHistoryEntry[];
  settings: AppSettings;
}): Promise<ExportFileResult> {
  const { event, attendances, peopleMap, history, settings } = params;
  const stats = calculateEventStats(attendances);

  const workbook = new ExcelJS.Workbook();
  workbook.creator = settings.commercialName;
  workbook.created = new Date();

  const sheet = workbook.addWorksheet('Participantes', {
    views: [{ state: 'frozen', ySplit: 7 }],
  });

  sheet.columns = [
    { key: 'index', width: 11 },
    { key: 'fullName', width: 30 },
    { key: 'employeeNumber', width: 16 },
    { key: 'department', width: 22 },
    { key: 'phone', width: 16 },
    { key: 'status', width: 16 },
    { key: 'confirmedAt', width: 20 },
    { key: 'attendedAt', width: 20 },
    { key: 'updatedAt', width: 20 },
    { key: 'notes', width: 26 },
  ];

  // Logotipo en esquina superior izquierda (A1:A3)
  sheet.mergeCells('A1:A3');
  const logoCell = sheet.getCell('A1');
  logoCell.fill = { type: 'pattern', pattern: 'solid', fgColor: { argb: 'FF111827' } };

  const logoDataUrl = await resolveExportLogoDataUrl(settings.logoDataUrl);
  if (logoDataUrl) {
    const imgInfo = dataUrlToImageInfo(logoDataUrl);
    if (imgInfo) {
      const imageId = workbook.addImage({
        base64: imgInfo.base64,
        extension: imgInfo.extension,
      });
      sheet.addImage(imageId, {
        tl: { col: 0.15, row: 0.15 },
        ext: { width: 58, height: 58 },
      });
    }
  }

  // Encabezado oficial: leyenda, evento y lugar
  sheet.mergeCells('B1:J1');
  const titleCell = sheet.getCell('B1');
  titleCell.value = 'CONFIRMACION DE ASISTENCIA YAZART';
  titleCell.font = { name: 'Calibri', size: 14, bold: true, color: { argb: 'FFFFFFFF' } };
  titleCell.fill = { type: 'pattern', pattern: 'solid', fgColor: { argb: 'FF15803D' } };
  titleCell.alignment = { vertical: 'middle', horizontal: 'left', indent: 1 };
  sheet.getRow(1).height = 28;

  sheet.mergeCells('B2:J2');
  const eventCell = sheet.getCell('B2');
  eventCell.value = `Evento: ${event.name}`;
  eventCell.font = { name: 'Calibri', size: 12, bold: true, color: { argb: 'FF1F2937' } };
  eventCell.fill = { type: 'pattern', pattern: 'solid', fgColor: { argb: 'FFF3F4F6' } };
  eventCell.alignment = { vertical: 'middle', horizontal: 'left', indent: 1 };
  sheet.getRow(2).height = 22;

  sheet.mergeCells('B3:F3');
  sheet.getCell('B3').value = `Lugar: ${event.location || 'No especificado'}`;
  sheet.getCell('B3').alignment = { vertical: 'middle', horizontal: 'left', indent: 1 };
  sheet.mergeCells('G3:J3');
  sheet.getCell('G3').value = `Fecha y hora: ${formatSpanishDate(event.date)} · ${event.time || '—'}`;
  sheet.getCell('G3').alignment = { vertical: 'middle', horizontal: 'left' };
  sheet.getRow(3).height = 20;

  sheet.mergeCells('A4:J4');
  sheet.getCell('A4').value = `Descripción: ${event.description || '—'}`;

  sheet.mergeCells('A5:J5');
  sheet.getCell('A5').value = `Observaciones: ${event.notes || '—'}`;

  sheet.getRow(6).height = 10;

  const headerRowIndex = 7;
  const headerValues = [
    '#',
    'Nombre completo',
    'N° Empleado',
    'Departamento / Área',
    'Teléfono',
    'Estado',
    'Fecha confirmación',
    'Fecha asistencia efectiva',
    'Última modificación',
    'Observaciones',
  ];
  const headerRow = sheet.getRow(headerRowIndex);
  headerRow.values = headerValues;
  headerRow.height = 24;
  headerRow.eachCell((cell) => {
    cell.font = { name: 'Calibri', size: 11, bold: true, color: { argb: 'FFFFFFFF' } };
    cell.fill = { type: 'pattern', pattern: 'solid', fgColor: { argb: 'FF16A34A' } };
    cell.alignment = { vertical: 'middle', horizontal: 'center', wrapText: true };
    cell.border = {
      top: { style: 'thin', color: { argb: 'FF15803D' } },
      bottom: { style: 'thin', color: { argb: 'FF15803D' } },
      left: { style: 'thin', color: { argb: 'FF15803D' } },
      right: { style: 'thin', color: { argb: 'FF15803D' } },
    };
  });

  const sortedAttendances = [...attendances].sort((a, b) => {
    const pA = peopleMap.get(a.personId)?.fullName ?? '';
    const pB = peopleMap.get(b.personId)?.fullName ?? '';
    return pA.localeCompare(pB, 'es');
  });

  const startDataRow = headerRowIndex + 1;
  sortedAttendances.forEach((att, idx) => {
    const person = peopleMap.get(att.personId);
    const row = sheet.addRow([
      idx + 1,
      person?.fullName ?? 'Persona no encontrada',
      person?.employeeNumber || '—',
      person?.department || '—',
      person?.phone || '—',
      STATUS_LABELS[att.status],
      formatSpanishDateTime(att.confirmedAt),
      formatSpanishDateTime(att.attendedAt),
      formatSpanishDateTime(att.updatedAt),
      att.notes || person?.notes || '',
    ]);

    row.height = 20;
    const isEven = idx % 2 === 1;
    row.eachCell((cell, colNumber) => {
      cell.font = { name: 'Calibri', size: 10, color: { argb: 'FF374151' } };
      if (isEven) {
        cell.fill = { type: 'pattern', pattern: 'solid', fgColor: { argb: 'FFF9FAFB' } };
      }
      cell.alignment = {
        vertical: 'middle',
        horizontal: colNumber === 1 || colNumber === 6 ? 'center' : 'left',
      };
      cell.border = {
        top: { style: 'thin', color: { argb: 'FFE5E7EB' } },
        bottom: { style: 'thin', color: { argb: 'FFE5E7EB' } },
        left: { style: 'thin', color: { argb: 'FFE5E7EB' } },
        right: { style: 'thin', color: { argb: 'FFE5E7EB' } },
      };
    });
  });

  const endDataRow = Math.max(startDataRow, startDataRow + sortedAttendances.length - 1);

  sheet.autoFilter = {
    from: { row: headerRowIndex, column: 1 },
    to: { row: endDataRow, column: 10 },
  };

  // Totales al pie de la tabla
  const summaryStart = endDataRow + 2;
  const summaryRows: Array<[string, number | { formula: string }, string?]> = [
    [
      'Total participantes',
      sortedAttendances.length > 0
        ? { formula: `COUNTA(B${startDataRow}:B${endDataRow})` }
        : 0,
    ],
    [
      'Confirmados',
      sortedAttendances.length > 0
        ? { formula: `COUNTIF(F${startDataRow}:F${endDataRow},"Confirmado")` }
        : 0,
    ],
    [
      'Asistentes efectivos',
      sortedAttendances.length > 0
        ? { formula: `COUNTIF(F${startDataRow}:F${endDataRow},"Asistió")` }
        : 0,
    ],
    [
      'Pendientes',
      sortedAttendances.length > 0
        ? { formula: `COUNTIF(F${startDataRow}:F${endDataRow},"Pendiente")` }
        : 0,
    ],
    [
      'No asistieron',
      sortedAttendances.length > 0
        ? { formula: `COUNTIF(F${startDataRow}:F${endDataRow},"No asistió")` }
        : 0,
    ],
    [
      'Cancelados',
      sortedAttendances.length > 0
        ? { formula: `COUNTIF(F${startDataRow}:F${endDataRow},"Cancelado")` }
        : 0,
    ],
  ];

  summaryRows.forEach(([label, value], i) => {
    const r = sheet.getRow(summaryStart + i);
    r.getCell(2).value = label;
    r.getCell(2).font = { bold: true, color: { argb: 'FF374151' } };
    r.getCell(3).value = value;
    r.getCell(3).font = { bold: true, color: { argb: 'FF15803D' } };
    r.getCell(3).alignment = { horizontal: 'right' };
  });

  // Hoja 2: Estadísticas e Historial
  const statsSheet = workbook.addWorksheet('Estadísticas e Historial');
  statsSheet.columns = [
    { key: 'col1', width: 28 },
    { key: 'col2', width: 24 },
    { key: 'col3', width: 20 },
    { key: 'col4', width: 18 },
    { key: 'col5', width: 18 },
    { key: 'col6', width: 32 },
  ];

  statsSheet.mergeCells('A1:F1');
  const sTitle = statsSheet.getCell('A1');
  sTitle.value = `Estadísticas automáticas — ${event.name}`;
  sTitle.font = { name: 'Calibri', size: 13, bold: true, color: { argb: 'FFFFFFFF' } };
  sTitle.fill = { type: 'pattern', pattern: 'solid', fgColor: { argb: 'FF16A34A' } };
  statsSheet.getRow(1).height = 26;

  const kpiHeader = statsSheet.getRow(3);
  kpiHeader.values = ['Indicador', 'Valor', 'Observación'];
  kpiHeader.eachCell((cell) => {
    cell.font = { bold: true, color: { argb: 'FFFFFFFF' } };
    cell.fill = { type: 'pattern', pattern: 'solid', fgColor: { argb: 'FF374151' } };
  });

  const kpiRows: Array<[string, string | number, string]> = [
    ['Total de participantes', stats.total, 'Inscritos en el evento'],
    ['Confirmados (pendientes de asistir)', stats.confirmados, 'Estado Confirmado actual'],
    ['Pendientes', stats.pendientes, 'Sin confirmación ni registro'],
    ['Asistentes efectivos', stats.asistieron, 'Asistencia verificada en evento'],
    ['No asistentes', stats.noAsistieron, 'Ausencias registradas'],
    ['Cancelados', stats.cancelados, 'Participación cancelada'],
    ['Porcentaje de confirmación', `${stats.porcentajeConfirmacion.toFixed(1)}%`, 'Sobre el total inscrito'],
    ['Porcentaje de asistencia efectiva', `${stats.porcentajeAsistenciaEfectiva.toFixed(1)}%`, 'Asistentes efectivos / total'],
  ];

  kpiRows.forEach((rowVals, i) => {
    const r = statsSheet.getRow(4 + i);
    r.values = rowVals;
    r.getCell(1).font = { bold: true, color: { argb: 'FF374151' } };
    r.getCell(2).alignment = { horizontal: 'right' };
    r.eachCell((cell) => {
      cell.border = {
        top: { style: 'thin', color: { argb: 'FFE5E7EB' } },
        bottom: { style: 'thin', color: { argb: 'FFE5E7EB' } },
        left: { style: 'thin', color: { argb: 'FFE5E7EB' } },
        right: { style: 'thin', color: { argb: 'FFE5E7EB' } },
      };
    });
  });

  const histTitleRow = 14;
  statsSheet.mergeCells(`A${histTitleRow}:F${histTitleRow}`);
  const hTitle = statsSheet.getCell(`A${histTitleRow}`);
  hTitle.value = 'Historial de movimientos y confirmaciones';
  hTitle.font = { size: 12, bold: true, color: { argb: 'FFFFFFFF' } };
  hTitle.fill = { type: 'pattern', pattern: 'solid', fgColor: { argb: 'FF15803D' } };

  const histHeaders = statsSheet.getRow(histTitleRow + 1);
  histHeaders.values = ['Fecha y hora', 'Participante', 'Acción realizada', 'Estado anterior', 'Estado nuevo', 'Nota'];
  histHeaders.eachCell((c) => {
    c.font = { bold: true, color: { argb: 'FFFFFFFF' } };
    c.fill = { type: 'pattern', pattern: 'solid', fgColor: { argb: 'FF374151' } };
  });

  const eventHistory = [...history]
    .filter((h) => h.eventId === event.id)
    .sort((a, b) => b.timestamp.localeCompare(a.timestamp));

  eventHistory.forEach((h, idx) => {
    const p = peopleMap.get(h.personId);
    const r = statsSheet.getRow(histTitleRow + 2 + idx);
    r.values = [
      formatSpanishDateTime(h.timestamp),
      p?.fullName ?? 'Desconocido',
      h.actionLabel,
      h.previousStatus ? STATUS_LABELS[h.previousStatus] : '—',
      STATUS_LABELS[h.newStatus],
      h.note || '—',
    ];
  });

  const buffer = await workbook.xlsx.writeBuffer();
  const blob = new Blob([buffer], {
    type: 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet',
  });
  const filename = `Asistencia_${sanitizeFilename(event.name)}_${event.date || 'sin_fecha'}.xlsx`;

  return { blob, filename };
}

export function downloadBlob(blob: Blob, filename: string): void {
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = filename;
  document.body.appendChild(a);
  a.click();
  document.body.removeChild(a);
  setTimeout(() => URL.revokeObjectURL(url), 1000);
}
