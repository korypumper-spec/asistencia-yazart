import {
  AppSettings,
  AttendanceEvent,
  AttendanceRecord,
  Person,
} from '../types/attendance';
import {
  calculateEventStats,
  formatSpanishDate,
  STATUS_LABELS,
} from '../utils/attendanceLogic';
import { downloadBlob } from './excelExport';

export function buildEventSummaryMessage(params: {
  event: AttendanceEvent;
  attendances: AttendanceRecord[];
  settings: AppSettings;
  peopleMap?: Map<string, Person>;
  includeParticipantList?: boolean;
}): string {
  const { event, attendances, settings, peopleMap, includeParticipantList = false } = params;
  const stats = calculateEventStats(attendances);

  const lines = [
    `*${settings.organizationName}*`,
    `_${settings.commercialName}_`,
    '',
    `*Evento:* ${event.name}`,
    `Fecha: ${formatSpanishDate(event.date)}${event.time ? ` · ${event.time} hrs` : ''}`,
    `Lugar: ${event.location || 'No especificado'}`,
    '',
    '*Resumen de asistencia:*',
    `• Total inscritos: ${stats.total}`,
    `• Confirmados: ${stats.confirmados}`,
    `• Asistentes efectivos: ${stats.asistieron}`,
    `• Pendientes: ${stats.pendientes}`,
    `• No asistieron: ${stats.noAsistieron}`,
    `• Cancelados: ${stats.cancelados}`,
    `• % Confirmación: ${stats.porcentajeConfirmacion.toFixed(1)}%`,
    `• % Asistencia efectiva: ${stats.porcentajeAsistenciaEfectiva.toFixed(1)}%`,
  ];

  if (includeParticipantList && peopleMap && attendances.length > 0) {
    lines.push('', '*Lista de participantes:*');
    const sorted = [...attendances].sort((a, b) => {
      const pA = peopleMap.get(a.personId)?.fullName ?? '';
      const pB = peopleMap.get(b.personId)?.fullName ?? '';
      return pA.localeCompare(pB, 'es');
    });
    sorted.forEach((att, idx) => {
      const p = peopleMap.get(att.personId);
      lines.push(
        `${idx + 1}. ${p?.fullName ?? 'Sin nombre'} — ${STATUS_LABELS[att.status]}`
      );
    });
  }

  return lines.join('\n');
}

export async function shareFileOrFallback(params: {
  blob: Blob;
  filename: string;
  mimeType: string;
  title: string;
  text: string;
}): Promise<{ method: 'native_share' | 'download_and_wa'; message: string }> {
  const { blob, filename, mimeType, title, text } = params;
  const file = new File([blob], filename, { type: mimeType });

  if (
    typeof navigator !== 'undefined' &&
    typeof navigator.share === 'function' &&
    typeof navigator.canShare === 'function' &&
    navigator.canShare({ files: [file] })
  ) {
    try {
      await navigator.share({
        title,
        text,
        files: [file],
      });
      return {
        method: 'native_share',
        message: 'Se abrió el menú nativo para compartir en WhatsApp o WhatsApp Business.',
      };
    } catch (err) {
      if (err instanceof Error && err.name === 'AbortError') {
        return {
          method: 'native_share',
          message: 'Operación cancelada por el usuario.',
        };
      }
    }
  }

  // Fallback seguro en navegadores de escritorio: descarga el archivo real y abre el enlace de texto para WhatsApp
  downloadBlob(blob, filename);
  return {
    method: 'download_and_wa',
    message: `Archivo "${filename}" descargado. Puedes adjuntarlo directamente en WhatsApp o WhatsApp Business.`,
  };
}

export function getWhatsAppShareUrl(text: string): string {
  return `https://wa.me/?text=${encodeURIComponent(text)}`;
}
