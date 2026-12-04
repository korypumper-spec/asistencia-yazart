import { jsPDF } from 'jspdf';
import autoTable from 'jspdf-autotable';
import {
  AppSettings,
  AttendanceEvent,
  AttendanceRecord,
  Person,
} from '../types/attendance';
import {
  calculateEventStats,
  formatSpanishDate,
  formatSpanishDateTime,
  STATUS_LABELS,
} from '../utils/attendanceLogic';
import { ExportFileResult } from './excelExport';
import { resolveExportLogoDataUrl } from './emblemLoader';

export type PdfOrientation = 'portrait' | 'landscape';

function sanitizeFilename(name: string): string {
  return (
    name
      .trim()
      .normalize('NFD')
      .replace(/[\u0300-\u036f]/g, '')
      .replace(/[^a-zA-Z0-9_-]+/g, '_')
      .replace(/^_+|_+$/g, '') || 'Evento'
  );
}

function getImageFormat(dataUrl: string): 'PNG' | 'JPEG' | 'WEBP' {
  if (dataUrl.startsWith('data:image/jpeg') || dataUrl.startsWith('data:image/jpg')) return 'JPEG';
  if (dataUrl.startsWith('data:image/webp')) return 'WEBP';
  return 'PNG';
}

export async function generateEventPdfWithLogo(params: {
  event: AttendanceEvent;
  attendances: AttendanceRecord[];
  peopleMap: Map<string, Person>;
  settings: AppSettings;
  orientation: PdfOrientation;
  includeSignatureSpace?: boolean;
}): Promise<ExportFileResult> {
  const resolvedLogoDataUrl = await resolveExportLogoDataUrl(params.settings.logoDataUrl);
  return generateEventPdf({
    ...params,
    resolvedLogoDataUrl,
  });
}

export function generateEventPdf(params: {
  event: AttendanceEvent;
  attendances: AttendanceRecord[];
  peopleMap: Map<string, Person>;
  settings: AppSettings;
  orientation: PdfOrientation;
  includeSignatureSpace?: boolean;
  resolvedLogoDataUrl?: string | null;
}): ExportFileResult {
  const {
    event,
    attendances,
    peopleMap,
    settings,
    orientation,
    includeSignatureSpace = true,
    resolvedLogoDataUrl,
  } = params;

  const doc = new jsPDF({
    orientation,
    unit: 'mm',
    format: 'letter',
  });

  const pageWidth = doc.internal.pageSize.getWidth();
  const pageHeight = doc.internal.pageSize.getHeight();
  const margin = 14;
  const stats = calculateEventStats(attendances);
  const generatedStr = formatSpanishDateTime(new Date().toISOString());

  // Encabezado superior con logotipo, leyenda oficial, evento y lugar
  const activeLogo = resolvedLogoDataUrl ?? settings.logoDataUrl;
  let textStartX = margin;
  if (activeLogo) {
    try {
      doc.addImage(
        activeLogo,
        getImageFormat(activeLogo),
        margin,
        10.5,
        17,
        17
      );
      textStartX = margin + 21;
    } catch {
      textStartX = margin;
    }
  } else {
    doc.setFillColor(17, 24, 39);
    doc.circle(margin + 8, 18.5, 8, 'F');
    doc.setTextColor(251, 191, 36);
    doc.setFont('helvetica', 'bold');
    doc.setFontSize(8.5);
    doc.text('YZ', margin + 8, 19.7, { align: 'center' });
    textStartX = margin + 20;
  }

  doc.setTextColor(21, 128, 61);
  doc.setFont('helvetica', 'bold');
  doc.setFontSize(11);
  doc.text('CONFIRMACION DE ASISTENCIA YAZART', textStartX, 14.5);

  doc.setTextColor(55, 65, 81);
  doc.setFont('helvetica', 'bold');
  doc.setFontSize(14.5);
  doc.text(`Evento: ${event.name}`, textStartX, 21);

  doc.setFont('helvetica', 'normal');
  doc.setFontSize(9);
  doc.setTextColor(75, 85, 99);
  doc.text(
    `Lugar: ${event.location || 'No especificado'}  |  Fecha: ${formatSpanishDate(event.date)}  |  Hora: ${event.time || '—'}`,
    textStartX,
    26.5
  );

  // Línea separadora
  doc.setDrawColor(22, 163, 74);
  doc.setLineWidth(0.6);
  doc.line(margin, 30.5, pageWidth - margin, 30.5);

  let currentY = 35.5;

  if (event.description || event.notes) {
    doc.setFontSize(8.5);
    doc.setTextColor(75, 85, 99);
    const metaText = [
      event.description ? `Descripción: ${event.description}` : '',
      event.notes ? `Observaciones: ${event.notes}` : '',
    ]
      .filter(Boolean)
      .join('   ·   ');
    const wrapped = doc.splitTextToSize(metaText, pageWidth - margin * 2);
    doc.text(wrapped, margin, currentY);
    currentY += wrapped.length * 4 + 3;
  }

  // Bloque resumen de estadísticas
  doc.setFillColor(243, 244, 246);
  doc.roundedRect(margin, currentY, pageWidth - margin * 2, 13, 1.5, 1.5, 'F');
  doc.setFont('helvetica', 'bold');
  doc.setFontSize(8.5);
  doc.setTextColor(55, 65, 81);
  const statsLine = `Total: ${stats.total}   |   Confirmados: ${stats.confirmados}   |   Asistieron: ${stats.asistieron}   |   Pendientes: ${stats.pendientes}   |   No asistió: ${stats.noAsistieron}   |   Cancelados: ${stats.cancelados}`;
  doc.text(statsLine, margin + 4, currentY + 5);

  doc.setTextColor(21, 128, 61);
  doc.text(
    `Confirmación: ${stats.porcentajeConfirmacion.toFixed(1)}%     ·     Asistencia efectiva: ${stats.porcentajeAsistenciaEfectiva.toFixed(1)}%`,
    margin + 4,
    currentY + 10
  );

  currentY += 17;

  const sortedAttendances = [...attendances].sort((a, b) => {
    const pA = peopleMap.get(a.personId)?.fullName ?? '';
    const pB = peopleMap.get(b.personId)?.fullName ?? '';
    return pA.localeCompare(pB, 'es');
  });

  const headRow = includeSignatureSpace
    ? ['#', 'Nombre completo', 'Departamento / Área', 'N° Empleado', 'Estado', 'Registro', 'Firma']
    : ['#', 'Nombre completo', 'Departamento / Área', 'N° Empleado', 'Estado', 'Confirmación / Asistencia'];

  const bodyRows = sortedAttendances.map((att, index) => {
    const person = peopleMap.get(att.personId);
    const timeSummary = att.attendedAt
      ? `Asistió: ${formatSpanishDateTime(att.attendedAt)}`
      : att.confirmedAt
        ? `Conf.: ${formatSpanishDateTime(att.confirmedAt)}`
        : '—';

    const row = [
      String(index + 1),
      person?.fullName ?? 'Persona no encontrada',
      person?.department || '—',
      person?.employeeNumber || '—',
      STATUS_LABELS[att.status],
      timeSummary,
    ];
    if (includeSignatureSpace) {
      row.push('');
    }
    return row;
  });

  autoTable(doc, {
    startY: currentY,
    head: [headRow],
    body: bodyRows.length > 0 ? bodyRows : [['—', 'Sin participantes registrados en este evento', '—', '—', '—', '—', ...(includeSignatureSpace ? [''] : [])]],
    margin: { left: margin, right: margin, bottom: 20 },
    styles: {
      font: 'helvetica',
      fontSize: 8.5,
      textColor: [55, 65, 81],
      cellPadding: 2.5,
      valign: 'middle',
      minCellHeight: includeSignatureSpace ? 10 : 7,
      lineColor: [229, 231, 235],
      lineWidth: 0.2,
    },
    headStyles: {
      fillColor: [22, 163, 74],
      textColor: [255, 255, 255],
      fontStyle: 'bold',
      halign: 'left',
    },
    alternateRowStyles: {
      fillColor: [249, 250, 251],
    },
    columnStyles: includeSignatureSpace
      ? {
          0: { halign: 'center', cellWidth: 10 },
          4: { halign: 'center', cellWidth: 24 },
          6: { cellWidth: orientation === 'landscape' ? 42 : 30 },
        }
      : {
          0: { halign: 'center', cellWidth: 10 },
          4: { halign: 'center', cellWidth: 26 },
        },
  });

  // Espacio de firmas finales al pie del reporte
  const finalY = (doc as unknown as { lastAutoTable?: { finalY?: number } }).lastAutoTable?.finalY ?? currentY + 20;
  let sigY = finalY + 14;
  if (sigY + 22 > pageHeight - 18) {
    doc.addPage();
    sigY = 26;
  }

  const colW = (pageWidth - margin * 2 - 20) / 2;
  doc.setDrawColor(156, 163, 175);
  doc.setLineWidth(0.4);
  doc.line(margin, sigY + 10, margin + colW, sigY + 10);
  doc.line(margin + colW + 20, sigY + 10, pageWidth - margin, sigY + 10);

  doc.setFontSize(8.5);
  doc.setTextColor(75, 85, 99);
  doc.text('Firma del administrador / responsable', margin + colW / 2, sigY + 15, { align: 'center' });
  doc.text('Vo. Bo. Organización', margin + colW + 20 + colW / 2, sigY + 15, { align: 'center' });

  // Numeración de páginas y pie de página en todas las páginas
  const totalPages = doc.getNumberOfPages();
  for (let p = 1; p <= totalPages; p++) {
    doc.setPage(p);
    doc.setFontSize(8);
    doc.setTextColor(107, 114, 128);
    doc.text(
      `Generado: ${generatedStr}  ·  ${settings.commercialName}`,
      margin,
      pageHeight - 8
    );
    doc.text(`Página ${p} de ${totalPages}`, pageWidth - margin, pageHeight - 8, {
      align: 'right',
    });
  }

  const blob = doc.output('blob');
  const filename = `Reporte_${sanitizeFilename(event.name)}_${event.date || 'sin_fecha'}.pdf`;

  return { blob, filename };
}
