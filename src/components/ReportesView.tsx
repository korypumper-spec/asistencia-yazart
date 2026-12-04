import React, { useMemo, useState } from 'react';
import {
  Copy,
  Download,
  FileSpreadsheet,
  FileText,
  Share2,
} from 'lucide-react';
import { useAttendance } from '../context/AttendanceContext';
import { calculateEventStats, formatSpanishDate } from '../utils/attendanceLogic';
import { downloadBlob, generateEventExcel } from '../services/excelExport';
import { generateEventPdfWithLogo, PdfOrientation } from '../services/pdfExport';
import {
  buildEventSummaryMessage,
  getWhatsAppShareUrl,
  shareFileOrFallback,
} from '../services/shareService';

export const ReportesView: React.FC = () => {
  const { events, attendances, peopleMap, history, settings, notify } = useAttendance();

  const sortedEvents = useMemo(
    () => [...events].sort((a, b) => b.date.localeCompare(a.date)),
    [events]
  );

  const [selectedEventId, setSelectedEventId] = useState<string>(
    () => sortedEvents[0]?.id ?? ''
  );
  const [pdfOrientation, setPdfOrientation] = useState<PdfOrientation>('portrait');
  const [includeSignatureSpace, setIncludeSignatureSpace] = useState(true);
  const [includeParticipantsInWa, setIncludeParticipantsInWa] = useState(false);

  const activeEvent =
    sortedEvents.find((e) => e.id === selectedEventId) ?? sortedEvents[0] ?? null;

  const eventAttendances = useMemo(() => {
    if (!activeEvent) return [];
    return attendances.filter((a) => a.eventId === activeEvent.id);
  }, [activeEvent, attendances]);

  const stats = useMemo(
    () => calculateEventStats(eventAttendances),
    [eventAttendances]
  );

  const summaryMessage = useMemo(() => {
    if (!activeEvent) return '';
    return buildEventSummaryMessage({
      event: activeEvent,
      attendances: eventAttendances,
      settings,
      peopleMap,
      includeParticipantList: includeParticipantsInWa,
    });
  }, [activeEvent, eventAttendances, includeParticipantsInWa, peopleMap, settings]);

  const handleDownloadExcel = async () => {
    if (!activeEvent) return;
    const res = await generateEventExcel({
      event: activeEvent,
      attendances: eventAttendances,
      peopleMap,
      history,
      settings,
    });
    downloadBlob(res.blob, res.filename);
    notify('success', `Excel "${res.filename}" descargado.`);
  };

  const handleDownloadPdf = async () => {
    if (!activeEvent) return;
    const res = await generateEventPdfWithLogo({
      event: activeEvent,
      attendances: eventAttendances,
      peopleMap,
      settings,
      orientation: pdfOrientation,
      includeSignatureSpace,
    });
    downloadBlob(res.blob, res.filename);
    notify('success', `PDF "${res.filename}" descargado.`);
  };

  const handleSharePdf = async () => {
    if (!activeEvent) return;
    const file = await generateEventPdfWithLogo({
      event: activeEvent,
      attendances: eventAttendances,
      peopleMap,
      settings,
      orientation: pdfOrientation,
      includeSignatureSpace,
    });
    const result = await shareFileOrFallback({
      blob: file.blob,
      filename: file.filename,
      mimeType: 'application/pdf',
      title: `Reporte PDF - ${activeEvent.name}`,
      text: summaryMessage,
    });
    notify('info', result.message);
  };

  const handleShareExcel = async () => {
    if (!activeEvent) return;
    const file = await generateEventExcel({
      event: activeEvent,
      attendances: eventAttendances,
      peopleMap,
      history,
      settings,
    });
    const result = await shareFileOrFallback({
      blob: file.blob,
      filename: file.filename,
      mimeType: 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet',
      title: `Excel - ${activeEvent.name}`,
      text: summaryMessage,
    });
    notify('info', result.message);
  };

  const handleCopyMessage = async () => {
    if (!summaryMessage) return;
    try {
      await navigator.clipboard.writeText(summaryMessage);
      notify('success', 'Resumen copiado al portapapeles.');
    } catch {
      notify('error', 'No se pudo copiar automáticamente.');
    }
  };

  if (sortedEvents.length === 0) {
    return (
      <div className="bg-white border border-gray-200 rounded-2xl p-10 text-center">
        <FileSpreadsheet className="w-10 h-10 text-gray-300 mx-auto" />
        <p className="text-base font-semibold text-[#374151] mt-3">
          No hay eventos disponibles para reportar
        </p>
        <p className="text-sm text-gray-500 mt-1">
          Crea al menos un evento y registra participantes para generar reportes en Excel, PDF o compartir por WhatsApp.
        </p>
      </div>
    );
  }

  return (
    <div className="space-y-5">
      {/* Selector de evento */}
      <section className="bg-white border border-gray-200 rounded-2xl p-5 space-y-4">
        <div className="flex flex-col md:flex-row md:items-center justify-between gap-4">
          <div>
            <h2 className="text-xl font-bold text-[#374151]">
              Reportes, exportación y WhatsApp
            </h2>
            <p className="text-xs text-gray-500 mt-0.5">
              Genera archivos Excel (.xlsx), PDF imprimibles con firmas y comparte por WhatsApp / WhatsApp Business sin conexión previa.
            </p>
          </div>

          <div className="w-full md:w-80">
            <label htmlFor="report-event-select" className="sr-only">
              Seleccionar evento
            </label>
            <select
              id="report-event-select"
              value={activeEvent?.id ?? ''}
              onChange={(e) => setSelectedEventId(e.target.value)}
              className="w-full px-3.5 py-2.5 rounded-xl border border-gray-300 bg-white text-sm font-semibold text-[#374151] min-h-[44px] focus:outline-none focus:ring-2 focus:ring-[#16A34A]"
            >
              {sortedEvents.map((ev) => (
                <option key={ev.id} value={ev.id}>
                  {ev.name} ({formatSpanishDate(ev.date)})
                </option>
              ))}
            </select>
          </div>
        </div>

        {/* Estadísticas automáticas del evento seleccionado */}
        {activeEvent && (
          <div className="pt-4 border-t border-gray-100 grid grid-cols-2 sm:grid-cols-4 lg:grid-cols-8 gap-2.5">
            <div className="p-3 rounded-xl bg-[#F3F4F6]">
              <p className="text-[11px] text-gray-500">Total</p>
              <p className="text-lg font-bold text-[#374151] tabular-nums">{stats.total}</p>
            </div>
            <div className="p-3 rounded-xl bg-[#F3F4F6]">
              <p className="text-[11px] text-gray-500">Confirmados</p>
              <p className="text-lg font-bold text-[#15803D] tabular-nums">
                {stats.confirmados}
              </p>
            </div>
            <div className="p-3 rounded-xl bg-[#F3F4F6]">
              <p className="text-[11px] text-gray-500">Pendientes</p>
              <p className="text-lg font-bold text-gray-700 tabular-nums">
                {stats.pendientes}
              </p>
            </div>
            <div className="p-3 rounded-xl bg-green-50 border border-green-200">
              <p className="text-[11px] text-[#15803D]">Asistieron</p>
              <p className="text-lg font-bold text-[#16A34A] tabular-nums">
                {stats.asistieron}
              </p>
            </div>
            <div className="p-3 rounded-xl bg-[#F3F4F6]">
              <p className="text-[11px] text-gray-500">No asistió</p>
              <p className="text-lg font-bold text-amber-700 tabular-nums">
                {stats.noAsistieron}
              </p>
            </div>
            <div className="p-3 rounded-xl bg-[#F3F4F6]">
              <p className="text-[11px] text-gray-500">Cancelados</p>
              <p className="text-lg font-bold text-red-700 tabular-nums">
                {stats.cancelados}
              </p>
            </div>
            <div className="p-3 rounded-xl bg-[#F3F4F6]">
              <p className="text-[11px] text-gray-500">% Confirm.</p>
              <p className="text-lg font-bold text-[#15803D] tabular-nums">
                {stats.porcentajeConfirmacion.toFixed(1)}%
              </p>
            </div>
            <div className="p-3 rounded-xl bg-[#F3F4F6]">
              <p className="text-[11px] text-gray-500">% Efectiva</p>
              <p className="text-lg font-bold text-[#16A34A] tabular-nums">
                {stats.porcentajeAsistenciaEfectiva.toFixed(1)}%
              </p>
            </div>
          </div>
        )}
      </section>

      {/* Exportación Excel y PDF */}
      <div className="grid grid-cols-1 lg:grid-cols-2 gap-5">
        {/* Tarjeta Excel */}
        <section className="bg-white border border-gray-200 rounded-2xl p-5 flex flex-col justify-between gap-4">
          <div className="space-y-2">
            <div className="flex items-center gap-2.5">
              <FileSpreadsheet className="w-5 h-5 text-[#16A34A]" />
              <h3 className="text-base font-bold text-[#374151]">
                Exportación a Excel (.xlsx)
              </h3>
            </div>
            <p className="text-sm text-gray-600">
              Genera un libro XLSX real y editable con encabezados corporativos, autofiltros, fechas de confirmación y asistencia efectiva, fórmulas de totales y una segunda hoja con estadísticas e historial completo.
            </p>
          </div>

          <div className="flex flex-wrap gap-2.5 pt-2">
            <button
              type="button"
              onClick={handleDownloadExcel}
              className="inline-flex items-center gap-2 px-4 py-2.5 rounded-xl bg-[#16A34A] hover:bg-[#15803D] text-white text-sm font-semibold min-h-[44px]"
            >
              <Download className="w-4 h-4" />
              <span>Descargar Excel (.xlsx)</span>
            </button>
            <button
              type="button"
              onClick={handleShareExcel}
              className="inline-flex items-center gap-2 px-4 py-2.5 rounded-xl bg-[#F3F4F6] hover:bg-gray-200 text-[#374151] text-sm font-semibold min-h-[44px]"
            >
              <Share2 className="w-4 h-4" />
              <span>Compartir Excel</span>
            </button>
          </div>
        </section>

        {/* Tarjeta PDF */}
        <section className="bg-white border border-gray-200 rounded-2xl p-5 flex flex-col justify-between gap-4">
          <div className="space-y-3">
            <div className="flex items-center gap-2.5">
              <FileText className="w-5 h-5 text-[#15803D]" />
              <h3 className="text-base font-bold text-[#374151]">
                Exportación a PDF imprimible
              </h3>
            </div>
            <p className="text-sm text-gray-600">
              Incluye logotipo configurable, organización, evento, lista numerada, estadísticas, paginación automática y espacio para firmas.
            </p>

            <div className="flex flex-wrap items-center gap-4 pt-1">
              <div className="inline-flex p-1 bg-[#F3F4F6] rounded-xl">
                <button
                  type="button"
                  onClick={() => setPdfOrientation('portrait')}
                  className={`px-3 py-1.5 rounded-lg text-xs font-semibold min-h-[36px] ${
                    pdfOrientation === 'portrait'
                      ? 'bg-white text-[#15803D] shadow-xs'
                      : 'text-gray-600'
                  }`}
                >
                  Vertical
                </button>
                <button
                  type="button"
                  onClick={() => setPdfOrientation('landscape')}
                  className={`px-3 py-1.5 rounded-lg text-xs font-semibold min-h-[36px] ${
                    pdfOrientation === 'landscape'
                      ? 'bg-white text-[#15803D] shadow-xs'
                      : 'text-gray-600'
                  }`}
                >
                  Horizontal
                </button>
              </div>

              <label className="inline-flex items-center gap-2 text-xs font-semibold text-[#374151] cursor-pointer">
                <input
                  type="checkbox"
                  checked={includeSignatureSpace}
                  onChange={(e) => setIncludeSignatureSpace(e.target.checked)}
                  className="h-4 w-4 accent-[#16A34A]"
                />
                <span>Columna y líneas para firmas</span>
              </label>
            </div>
          </div>

          <div className="flex flex-wrap gap-2.5 pt-2">
            <button
              type="button"
              onClick={handleDownloadPdf}
              className="inline-flex items-center gap-2 px-4 py-2.5 rounded-xl bg-[#16A34A] hover:bg-[#15803D] text-white text-sm font-semibold min-h-[44px]"
            >
              <Download className="w-4 h-4" />
              <span>Descargar PDF</span>
            </button>
            <button
              type="button"
              onClick={handleSharePdf}
              className="inline-flex items-center gap-2 px-4 py-2.5 rounded-xl bg-[#F3F4F6] hover:bg-gray-200 text-[#374151] text-sm font-semibold min-h-[44px]"
            >
              <Share2 className="w-4 h-4" />
              <span>Compartir PDF</span>
            </button>
          </div>
        </section>
      </div>

      {/* Compartir por WhatsApp / WhatsApp Business */}
      <section className="bg-white border border-gray-200 rounded-2xl p-5 space-y-4">
        <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3">
          <div>
            <h3 className="text-base font-bold text-[#374151]">
              Compartir resumen por WhatsApp y WhatsApp Business
            </h3>
            <p className="text-xs text-gray-500 mt-0.5">
              Usa el menú nativo para adjuntar archivos o envía el resumen con estadísticas automáticas.
            </p>
          </div>
          <label className="inline-flex items-center gap-2 text-xs font-semibold text-[#374151] cursor-pointer">
            <input
              type="checkbox"
              checked={includeParticipantsInWa}
              onChange={(e) => setIncludeParticipantsInWa(e.target.checked)}
              className="h-4 w-4 accent-[#16A34A]"
            />
            <span>Incluir lista de participantes en el texto</span>
          </label>
        </div>

        <pre className="p-4 rounded-xl bg-[#F3F4F6] border border-gray-200 text-xs font-mono text-[#374151] whitespace-pre-wrap overflow-x-auto max-h-60">
          {summaryMessage}
        </pre>

        <div className="flex flex-wrap gap-2.5">
          <a
            href={getWhatsAppShareUrl(summaryMessage)}
            target="_blank"
            rel="noopener noreferrer"
            className="inline-flex items-center gap-2 px-4 py-2.5 rounded-xl bg-[#16A34A] hover:bg-[#15803D] text-white text-sm font-semibold min-h-[44px]"
          >
            <Share2 className="w-4 h-4" />
            <span>Abrir en WhatsApp / Business</span>
          </a>
          <button
            type="button"
            onClick={handleCopyMessage}
            className="inline-flex items-center gap-2 px-4 py-2.5 rounded-xl bg-[#F3F4F6] hover:bg-gray-200 text-[#374151] text-sm font-semibold min-h-[44px]"
          >
            <Copy className="w-4 h-4" />
            <span>Copiar mensaje</span>
          </button>
        </div>
      </section>
    </div>
  );
};
