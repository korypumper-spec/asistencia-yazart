import React, { useCallback, useEffect, useMemo, useState } from 'react';
import {
  ArrowLeft,
  Ban,
  Check,
  CheckCheck,
  ClipboardCheck,
  Clock,
  Edit3,
  FileSpreadsheet,
  FileText,
  History,
  RotateCcw,
  Search,
  Share2,
  Trash2,
  UserCheck,
  UserPlus,
  UserX,
  X,
} from 'lucide-react';
import { useAttendance } from '../context/AttendanceContext';
import { AttendanceEvent, AttendanceRecord, AttendanceStatus } from '../types/attendance';
import {
  calculateEventStats,
  formatSpanishDate,
  formatSpanishDateTime,
  getEventLifecycleLabel,
  getEventLifecycleState,
  STATUS_LABELS,
} from '../utils/attendanceLogic';
import { downloadBlob, generateEventExcel } from '../services/excelExport';
import { generateEventPdfWithLogo } from '../services/pdfExport';
import {
  buildEventSummaryMessage,
  getWhatsAppShareUrl,
  shareFileOrFallback,
} from '../services/shareService';
import { ConfirmDialog } from './ConfirmDialog';

interface EventDetailViewProps {
  eventId: string;
  backAttemptId?: number;
  onSubModalChange?: (hasOpenSubModal: boolean) => void;
  onBack: () => void;
  onEditEvent: (event: AttendanceEvent) => void;
}

type StatusFilter = 'TODOS' | AttendanceStatus;

export const EventDetailView: React.FC<EventDetailViewProps> = ({
  eventId,
  backAttemptId = 0,
  onSubModalChange,
  onBack,
  onEditEvent,
}) => {
  const {
    events,
    people,
    peopleMap,
    attendances,
    history,
    settings,
    notify,
    createPerson,
    addPeopleToEvent,
    removeAttendanceRecord,
    transitionAttendance,
    revertAttendance,
  } = useAttendance();

  const event = events.find((e) => e.id === eventId);

  const [detailTab, setDetailTab] = useState<'lista' | 'historial'>('lista');
  const [search, setSearch] = useState('');
  const [statusFilter, setStatusFilter] = useState<StatusFilter>('TODOS');
  const [addModalOpen, setAddModalOpen] = useState(false);
  const [modalSearch, setModalSearch] = useState('');
  const [selectedPersonIds, setSelectedPersonIds] = useState<string[]>([]);

  // Registro rápido de persona nueva sin salir del evento
  const [quickAddOpen, setQuickAddOpen] = useState(false);
  const [qName, setQName] = useState('');
  const [qEmp, setQEmp] = useState('');
  const [qDept, setQDept] = useState('');
  const [qPhone, setQPhone] = useState('');
  const [qError, setQError] = useState('');

  // Modal compartir rápido
  const [shareModalOpen, setShareModalOpen] = useState(false);

  // Modal de Confirmación / Edición de Asistencia del Personal con guardado y guardia de cambios
  const [attModalRecord, setAttModalRecord] = useState<AttendanceRecord | null>(null);
  const [attDraftStatus, setAttDraftStatus] = useState<AttendanceStatus>('PENDIENTE');
  const [attDraftNote, setAttDraftNote] = useState('');
  const [discardAttConfirmOpen, setDiscardAttConfirmOpen] = useState(false);
  const [discardAddConfirmOpen, setDiscardAddConfirmOpen] = useState(false);

  const isAttendanceDirty = Boolean(
    attModalRecord &&
      (attDraftStatus !== attModalRecord.status || attDraftNote !== attModalRecord.notes)
  );

  const isAddModalDirty =
    selectedPersonIds.length > 0 ||
    (quickAddOpen &&
      (qName.trim() !== '' ||
        qEmp.trim() !== '' ||
        qDept.trim() !== '' ||
        qPhone.trim() !== ''));

  useEffect(() => {
    onSubModalChange?.(Boolean(attModalRecord || addModalOpen || shareModalOpen));
  }, [addModalOpen, attModalRecord, onSubModalChange, shareModalOpen]);

  const openAttendanceEditor = (att: AttendanceRecord) => {
    setAttModalRecord(att);
    setAttDraftStatus(att.status);
    setAttDraftNote(att.notes);
    setDiscardAttConfirmOpen(false);
  };

  const attemptCloseAttModal = useCallback(() => {
    if (isAttendanceDirty) {
      setDiscardAttConfirmOpen(true);
    } else {
      setAttModalRecord(null);
    }
  }, [isAttendanceDirty]);

  const attemptCloseAddModal = useCallback(() => {
    if (isAddModalDirty) {
      setDiscardAddConfirmOpen(true);
    } else {
      setAddModalOpen(false);
    }
  }, [isAddModalDirty]);

  useEffect(() => {
    if (backAttemptId === 0) return;
    if (attModalRecord) {
      attemptCloseAttModal();
    } else if (addModalOpen) {
      attemptCloseAddModal();
    } else if (shareModalOpen) {
      setShareModalOpen(false);
    }
  }, [
    addModalOpen,
    attModalRecord,
    attemptCloseAddModal,
    attemptCloseAttModal,
    backAttemptId,
    shareModalOpen,
  ]);

  const eventAttendances = useMemo(
    () => attendances.filter((a) => a.eventId === eventId),
    [attendances, eventId]
  );

  const stats = useMemo(
    () => calculateEventStats(eventAttendances),
    [eventAttendances]
  );

  const eventHistory = useMemo(
    () =>
      history
        .filter((h) => h.eventId === eventId)
        .sort((a, b) => b.timestamp.localeCompare(a.timestamp)),
    [eventId, history]
  );

  const enrolledPersonIds = useMemo(
    () => new Set(eventAttendances.map((a) => a.personId)),
    [eventAttendances]
  );

  const filteredParticipants = useMemo(() => {
    const q = search.trim().toLowerCase();
    return eventAttendances
      .filter((att) => {
        if (statusFilter !== 'TODOS' && att.status !== statusFilter) return false;
        const p = peopleMap.get(att.personId);
        if (!p) return false;
        if (q) {
          return (
            p.fullName.toLowerCase().includes(q) ||
            p.department.toLowerCase().includes(q) ||
            p.employeeNumber.toLowerCase().includes(q)
          );
        }
        return true;
      })
      .sort((a, b) => {
        const pA = peopleMap.get(a.personId)?.fullName ?? '';
        const pB = peopleMap.get(b.personId)?.fullName ?? '';
        return pA.localeCompare(pB, 'es');
      });
  }, [eventAttendances, peopleMap, search, statusFilter]);

  const availableDirectoryPeople = useMemo(() => {
    const q = modalSearch.trim().toLowerCase();
    return people
      .filter((p) => !enrolledPersonIds.has(p.id))
      .filter((p) => {
        if (!q) return true;
        return (
          p.fullName.toLowerCase().includes(q) ||
          p.department.toLowerCase().includes(q) ||
          p.employeeNumber.toLowerCase().includes(q)
        );
      })
      .sort((a, b) => a.fullName.localeCompare(b.fullName, 'es'));
  }, [enrolledPersonIds, modalSearch, people]);

  if (!event) {
    return (
      <div className="bg-white border border-gray-200 rounded-2xl p-8 text-center space-y-3">
        <p className="text-base font-bold text-[#374151]">Evento no encontrado</p>
        <button
          type="button"
          onClick={onBack}
          className="inline-flex items-center gap-2 px-4 py-2 rounded-xl bg-[#16A34A] text-white text-sm font-semibold min-h-[44px]"
        >
          <ArrowLeft className="w-4 h-4" />
          <span>Volver a eventos</span>
        </button>
      </div>
    );
  }

  const lifecycle = getEventLifecycleState(event);

  const toggleSelectPerson = (id: string) => {
    setSelectedPersonIds((prev) =>
      prev.includes(id) ? prev.filter((item) => item !== id) : [...prev, id]
    );
  };

  const handleConfirmAddPeople = async () => {
    if (selectedPersonIds.length === 0) return;
    await addPeopleToEvent(event.id, selectedPersonIds);
    setSelectedPersonIds([]);
    setAddModalOpen(false);
  };

  const handleQuickCreatePerson = async (e: React.FormEvent) => {
    e.preventDefault();
    setQError('');
    const res = await createPerson({
      fullName: qName,
      employeeNumber: qEmp,
      department: qDept,
      phone: qPhone,
      notes: '',
    });
    if (!res.ok || !res.data) {
      setQError(res.error || 'No se pudo registrar la persona.');
      return;
    }
    await addPeopleToEvent(event.id, [res.data.id]);
    setQName('');
    setQEmp('');
    setQDept('');
    setQPhone('');
    setQuickAddOpen(false);
  };

  const handleExportExcel = async () => {
    const file = await generateEventExcel({
      event,
      attendances: eventAttendances,
      peopleMap,
      history,
      settings,
    });
    downloadBlob(file.blob, file.filename);
    notify('success', `Archivo Excel "${file.filename}" generado.`);
  };

  const handleExportPdf = async () => {
    const file = await generateEventPdfWithLogo({
      event,
      attendances: eventAttendances,
      peopleMap,
      settings,
      orientation: 'portrait',
      includeSignatureSpace: true,
    });
    downloadBlob(file.blob, file.filename);
    notify('success', `Reporte PDF "${file.filename}" generado.`);
  };

  const handleSharePdf = async () => {
    const file = await generateEventPdfWithLogo({
      event,
      attendances: eventAttendances,
      peopleMap,
      settings,
      orientation: 'portrait',
      includeSignatureSpace: true,
    });
    const text = buildEventSummaryMessage({
      event,
      attendances: eventAttendances,
      settings,
    });
    const res = await shareFileOrFallback({
      blob: file.blob,
      filename: file.filename,
      mimeType: 'application/pdf',
      title: `Reporte PDF - ${event.name}`,
      text,
    });
    notify('info', res.message);
  };

  const handleShareExcel = async () => {
    const file = await generateEventExcel({
      event,
      attendances: eventAttendances,
      peopleMap,
      history,
      settings,
    });
    const text = buildEventSummaryMessage({
      event,
      attendances: eventAttendances,
      settings,
    });
    const res = await shareFileOrFallback({
      blob: file.blob,
      filename: file.filename,
      mimeType: 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet',
      title: `Excel - ${event.name}`,
      text,
    });
    notify('info', res.message);
  };

  const renderStatusIcon = (status: AttendanceStatus) => {
    switch (status) {
      case 'PENDIENTE':
        return <Clock className="w-4 h-4 text-gray-500 shrink-0" />;
      case 'CONFIRMADO':
        return <UserCheck className="w-4 h-4 text-[#15803D] shrink-0" />;
      case 'ASISTIO':
        return <CheckCheck className="w-4 h-4 text-[#16A34A] shrink-0" />;
      case 'NO_ASISTIO':
        return <UserX className="w-4 h-4 text-amber-600 shrink-0" />;
      case 'CANCELADO':
        return <Ban className="w-4 h-4 text-red-600 shrink-0" />;
    }
  };

  const renderStatusTextClass = (status: AttendanceStatus) => {
    switch (status) {
      case 'CONFIRMADO':
        return 'text-[#15803D] font-semibold';
      case 'ASISTIO':
        return 'text-[#16A34A] font-bold';
      case 'NO_ASISTIO':
        return 'text-amber-700 font-semibold';
      case 'CANCELADO':
        return 'text-red-700 font-semibold';
      default:
        return 'text-gray-600 font-medium';
    }
  };

  return (
    <div className="space-y-5">
      {/* Encabezado de navegación y ficha del evento */}
      <section className="bg-white border border-gray-200 rounded-2xl p-5 space-y-4">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <button
            type="button"
            onClick={onBack}
            className="inline-flex items-center gap-2 px-3 py-2 rounded-xl bg-[#F3F4F6] hover:bg-gray-200 text-xs font-semibold text-[#374151] min-h-[40px]"
          >
            <ArrowLeft className="w-4 h-4" />
            <span>Volver a eventos</span>
          </button>

          <div className="flex flex-wrap items-center gap-2">
            <button
              type="button"
              onClick={() => onEditEvent(event)}
              className="inline-flex items-center gap-1.5 px-3 py-2 rounded-xl border border-gray-200 hover:bg-[#F3F4F6] text-xs font-semibold text-[#374151] min-h-[40px]"
            >
              <Edit3 className="w-4 h-4" />
              <span>Editar</span>
            </button>
            <button
              type="button"
              onClick={handleExportExcel}
              className="inline-flex items-center gap-1.5 px-3 py-2 rounded-xl border border-gray-200 hover:bg-[#F3F4F6] text-xs font-semibold text-[#15803D] min-h-[40px]"
            >
              <FileSpreadsheet className="w-4 h-4" />
              <span>Excel</span>
            </button>
            <button
              type="button"
              onClick={handleExportPdf}
              className="inline-flex items-center gap-1.5 px-3 py-2 rounded-xl border border-gray-200 hover:bg-[#F3F4F6] text-xs font-semibold text-[#374151] min-h-[40px]"
            >
              <FileText className="w-4 h-4" />
              <span>PDF</span>
            </button>
            <button
              type="button"
              onClick={() => setShareModalOpen(true)}
              className="inline-flex items-center gap-1.5 px-3.5 py-2 rounded-xl bg-[#16A34A] hover:bg-[#15803D] text-white text-xs font-semibold min-h-[40px]"
            >
              <Share2 className="w-4 h-4" />
              <span>Compartir</span>
            </button>
          </div>
        </div>

        <div>
          <p className="text-xs font-medium text-gray-500 tabular-nums">
            {getEventLifecycleLabel(lifecycle)} · {formatSpanishDate(event.date)}
            {event.time ? ` · ${event.time} hrs` : ''}
            {event.location ? ` · ${event.location}` : ''}
          </p>
          <h2 className="text-2xl font-bold text-[#374151] mt-1">{event.name}</h2>
          {(event.description || event.notes) && (
            <p className="text-sm text-gray-600 mt-1">
              {[event.description, event.notes ? `Obs.: ${event.notes}` : '']
                .filter(Boolean)
                .join(' · ')}
            </p>
          )}
        </div>

        {/* Estadísticas automáticas en vivo */}
        <div className="pt-4 border-t border-gray-100 space-y-3">
          <div className="grid grid-cols-3 sm:grid-cols-6 gap-2.5">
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
              <p className="text-[11px] text-[#15803D] font-medium">Asistentes efectivos</p>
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
          </div>

          <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
            <div className="p-3 rounded-xl border border-gray-200">
              <div className="flex items-center justify-between text-xs font-semibold text-[#374151] mb-1.5">
                <span>Porcentaje de confirmación</span>
                <span className="tabular-nums text-[#15803D]">
                  {stats.porcentajeConfirmacion.toFixed(1)}%
                </span>
              </div>
              <div className="h-2 w-full bg-[#F3F4F6] rounded-full overflow-hidden">
                <div
                  className="h-full bg-[#15803D] transition-all"
                  style={{ width: `${Math.min(100, stats.porcentajeConfirmacion)}%` }}
                />
              </div>
            </div>

            <div className="p-3 rounded-xl border border-gray-200">
              <div className="flex items-center justify-between text-xs font-semibold text-[#374151] mb-1.5">
                <span>Porcentaje de asistencia efectiva</span>
                <span className="tabular-nums text-[#16A34A]">
                  {stats.porcentajeAsistenciaEfectiva.toFixed(1)}%
                </span>
              </div>
              <div className="h-2 w-full bg-[#F3F4F6] rounded-full overflow-hidden">
                <div
                  className="h-full bg-[#16A34A] transition-all"
                  style={{
                    width: `${Math.min(100, stats.porcentajeAsistenciaEfectiva)}%`,
                  }}
                />
              </div>
            </div>
          </div>
        </div>
      </section>

      {/* Selector Participantes vs Historial del evento */}
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3">
        <div className="inline-flex p-1 bg-white border border-gray-200 rounded-xl w-fit">
          <button
            type="button"
            onClick={() => setDetailTab('lista')}
            className={`px-4 py-2 rounded-lg text-xs font-semibold min-h-[38px] transition-colors ${
              detailTab === 'lista'
                ? 'bg-[#16A34A] text-white'
                : 'text-gray-600 hover:text-[#374151]'
            }`}
          >
            Participantes ({eventAttendances.length})
          </button>
          <button
            type="button"
            onClick={() => setDetailTab('historial')}
            className={`inline-flex items-center gap-1.5 px-4 py-2 rounded-lg text-xs font-semibold min-h-[38px] transition-colors ${
              detailTab === 'historial'
                ? 'bg-[#16A34A] text-white'
                : 'text-gray-600 hover:text-[#374151]'
            }`}
          >
            <History className="w-3.5 h-3.5" />
            <span>Historial ({eventHistory.length})</span>
          </button>
        </div>

        <button
          type="button"
          onClick={() => {
            setSelectedPersonIds([]);
            setModalSearch('');
            setQuickAddOpen(false);
            setAddModalOpen(true);
          }}
          className="inline-flex items-center justify-center gap-2 px-4 py-2.5 rounded-xl bg-[#16A34A] hover:bg-[#15803D] text-white text-sm font-semibold min-h-[44px]"
        >
          <UserPlus className="w-4 h-4" />
          <span>Agregar participantes</span>
        </button>
      </div>

      {detailTab === 'lista' ? (
        <section className="bg-white border border-gray-200 rounded-2xl p-4 md:p-5 space-y-4">
          {/* Búsqueda y filtros de estado */}
          <div className="flex flex-col lg:flex-row lg:items-center justify-between gap-3">
            <div className="relative flex-1 max-w-md">
              <Search className="w-4 h-4 text-gray-400 absolute left-3.5 top-1/2 -translate-y-1/2 pointer-events-none" />
              <input
                type="search"
                value={search}
                onChange={(e) => setSearch(e.target.value)}
                placeholder="Buscar participante por nombre, área o número..."
                className="w-full pl-10 pr-4 py-2.5 rounded-xl border border-gray-300 text-sm focus:outline-none focus:ring-2 focus:ring-[#16A34A]"
              />
            </div>

            <div className="flex items-center gap-1 p-1 bg-[#F3F4F6] rounded-xl overflow-x-auto">
              {(
                [
                  ['TODOS', 'Todos'],
                  ['PENDIENTE', 'Pendiente'],
                  ['CONFIRMADO', 'Confirmado'],
                  ['ASISTIO', 'Asistió'],
                  ['NO_ASISTIO', 'No asistió'],
                  ['CANCELADO', 'Cancelado'],
                ] as Array<[StatusFilter, string]>
              ).map(([st, label]) => (
                <button
                  key={st}
                  type="button"
                  onClick={() => setStatusFilter(st)}
                  className={`px-3 py-1.5 rounded-lg text-xs font-semibold whitespace-nowrap min-h-[36px] ${
                    statusFilter === st
                      ? 'bg-white text-[#15803D] shadow-xs'
                      : 'text-gray-600 hover:text-[#374151]'
                  }`}
                >
                  {label}
                </button>
              ))}
            </div>
          </div>

          {filteredParticipants.length === 0 ? (
            <div className="py-10 text-center">
              <p className="text-sm font-semibold text-[#374151]">
                {eventAttendances.length === 0
                  ? 'Este evento aún no tiene participantes asignados'
                  : 'Ningún participante coincide con el filtro actual'}
              </p>
              <p className="text-xs text-gray-500 mt-1">
                {eventAttendances.length === 0
                  ? 'Agrega personal desde tu directorio único o registra una persona nueva sin duplicados.'
                  : 'Ajusta el buscador o cambia el filtro de estado.'}
              </p>
            </div>
          ) : (
            <div className="divide-y divide-gray-100">
              {filteredParticipants.map((att) => {
                const person = peopleMap.get(att.personId);
                if (!person) return null;

                const hasHistoryToRevert = history.some(
                  (h) => h.attendanceId === att.id && h.previousStatus !== null
                );

                return (
                  <div
                    key={att.id}
                    className="py-4 flex flex-col lg:flex-row lg:items-center justify-between gap-3"
                  >
                    <div className="min-w-0 space-y-1">
                      <div className="flex flex-wrap items-center gap-2">
                        {renderStatusIcon(att.status)}
                        <span className={`text-xs ${renderStatusTextClass(att.status)}`}>
                          {STATUS_LABELS[att.status]}
                        </span>
                        <span className="text-gray-300" aria-hidden="true">
                          ·
                        </span>
                        <span className="text-base font-bold text-[#374151]">
                          {person.fullName}
                        </span>
                      </div>

                      <p className="text-xs text-gray-500 tabular-nums">
                        {person.department || 'Sin departamento'}
                        {person.employeeNumber ? ` · Emp. ${person.employeeNumber}` : ''}
                        {person.phone ? ` · Tel. ${person.phone}` : ''}
                      </p>

                      <p className="text-xs text-gray-600 tabular-nums">
                        Confirmación: {formatSpanishDateTime(att.confirmedAt)} · Asistencia efectiva:{' '}
                        {formatSpanishDateTime(att.attendedAt)}
                      </p>
                    </div>

                    {/* Botones visibles de acción diferenciados */}
                    <div className="flex flex-wrap items-center gap-2 shrink-0">
                      {att.status !== 'CONFIRMADO' && att.status !== 'ASISTIO' && (
                        <button
                          type="button"
                          onClick={() =>
                            transitionAttendance(
                              att.id,
                              'CONFIRMADO',
                              'Confirmación de asistencia'
                            )
                          }
                          className="inline-flex items-center gap-1.5 px-3.5 py-2 rounded-xl bg-green-50 border border-[#16A34A] text-[#15803D] hover:bg-green-100 text-xs font-semibold min-h-[44px] whitespace-nowrap"
                        >
                          <Check className="w-4 h-4" />
                          <span>Confirmar</span>
                        </button>
                      )}

                      {att.status !== 'ASISTIO' && (
                        <button
                          type="button"
                          onClick={() =>
                            transitionAttendance(
                              att.id,
                              'ASISTIO',
                              'Registro de asistencia efectiva'
                            )
                          }
                          className="inline-flex items-center gap-1.5 px-3.5 py-2 rounded-xl bg-[#16A34A] hover:bg-[#15803D] text-white text-xs font-semibold min-h-[44px] whitespace-nowrap"
                        >
                          <CheckCheck className="w-4 h-4" />
                          <span>Registrar asistencia</span>
                        </button>
                      )}

                      {(att.status === 'PENDIENTE' || att.status === 'CONFIRMADO') && (
                        <button
                          type="button"
                          onClick={() =>
                            transitionAttendance(
                              att.id,
                              'NO_ASISTIO',
                              'Marcado como no asistió'
                            )
                          }
                          className="inline-flex items-center gap-1.5 px-3 py-2 rounded-xl bg-[#F3F4F6] hover:bg-amber-50 hover:text-amber-800 text-[#374151] text-xs font-semibold min-h-[44px] whitespace-nowrap"
                        >
                          <UserX className="w-4 h-4" />
                          <span>No asistió</span>
                        </button>
                      )}

                      {att.status !== 'CANCELADO' && (
                        <button
                          type="button"
                          onClick={() =>
                            transitionAttendance(
                              att.id,
                              'CANCELADO',
                              'Participación cancelada'
                            )
                          }
                          className="inline-flex items-center gap-1.5 px-3 py-2 rounded-xl bg-[#F3F4F6] hover:bg-red-50 hover:text-red-700 text-[#374151] text-xs font-semibold min-h-[44px] whitespace-nowrap"
                        >
                          <Ban className="w-4 h-4" />
                          <span>Cancelar</span>
                        </button>
                      )}

                      <button
                        type="button"
                        onClick={() => openAttendanceEditor(att)}
                        className="inline-flex items-center gap-1.5 px-3 py-2 rounded-xl border border-gray-300 bg-white hover:bg-[#F3F4F6] text-xs font-semibold text-[#374151] min-h-[44px] whitespace-nowrap"
                      >
                        <ClipboardCheck className="w-4 h-4 text-[#16A34A]" />
                        <span>Gestionar</span>
                      </button>

                      {hasHistoryToRevert && (
                        <button
                          type="button"
                          onClick={() => revertAttendance(att.id)}
                          title="Revertir última operación"
                          className="inline-flex items-center gap-1 px-3 py-2 rounded-xl border border-gray-300 hover:bg-[#F3F4F6] text-xs font-semibold text-[#374151] min-h-[44px] whitespace-nowrap"
                        >
                          <RotateCcw className="w-3.5 h-3.5" />
                          <span>Revertir</span>
                        </button>
                      )}

                      <button
                        type="button"
                        onClick={() => removeAttendanceRecord(att.id)}
                        title="Quitar participante de este evento"
                        aria-label={`Quitar a ${person.fullName} de este evento`}
                        className="p-2.5 rounded-xl text-gray-500 hover:text-red-700 hover:bg-red-50 min-h-[44px] min-w-[44px] flex items-center justify-center"
                      >
                        <Trash2 className="w-4 h-4" />
                      </button>
                    </div>
                  </div>
                );
              })}
            </div>
          )}
        </section>
      ) : (
        /* Historial del evento */
        <section className="bg-white border border-gray-200 rounded-2xl p-5">
          <h3 className="text-base font-bold text-[#374151] pb-3 border-b border-gray-100">
            Historial de movimientos del evento
          </h3>
          {eventHistory.length === 0 ? (
            <p className="text-sm text-gray-500 py-8 text-center">
              Aún no se han registrado movimientos en este evento.
            </p>
          ) : (
            <div className="divide-y divide-gray-100">
              {eventHistory.map((h) => {
                const person = peopleMap.get(h.personId);
                return (
                  <div
                    key={h.id}
                    className="py-3 flex flex-col sm:flex-row sm:items-center justify-between gap-2"
                  >
                    <div>
                      <p className="text-sm font-semibold text-[#374151]">
                        {person?.fullName ?? 'Personal eliminado'} — {h.actionLabel}
                      </p>
                      <p className="text-xs text-gray-500">
                        {h.previousStatus
                          ? `${STATUS_LABELS[h.previousStatus]} -> ${STATUS_LABELS[h.newStatus]}`
                          : `Estado inicial: ${STATUS_LABELS[h.newStatus]}`}
                        {h.note ? ` · ${h.note}` : ''}
                      </p>
                    </div>
                    <span className="text-xs font-mono text-gray-500 tabular-nums shrink-0">
                      {formatSpanishDateTime(h.timestamp)}
                    </span>
                  </div>
                );
              })}
            </div>
          )}
        </section>
      )}

      {/* Modal Agregar Participantes del Directorio */}
      {addModalOpen && (
        <div
          className="fixed inset-0 z-50 bg-black/50 backdrop-blur-xs flex items-end sm:items-center justify-center p-0 sm:p-4"
          role="dialog"
          aria-modal="true"
        >
          <div className="bg-white w-full sm:max-w-xl rounded-t-3xl sm:rounded-2xl border border-gray-200 max-h-[90vh] flex flex-col overflow-hidden">
            <div className="px-5 py-4 border-b border-gray-200 flex items-center justify-between">
              <h3 className="text-lg font-bold text-[#374151]">
                Agregar participantes al evento
              </h3>
              <button
                type="button"
                onClick={attemptCloseAddModal}
                aria-label="Cerrar"
                className="p-2 rounded-lg text-gray-500 hover:bg-gray-100 min-h-[44px] min-w-[44px] flex items-center justify-center"
              >
                <X className="w-5 h-5" />
              </button>
            </div>

            <div className="p-5 space-y-4 overflow-y-auto flex-1">
              <div className="flex items-center justify-between gap-2">
                <p className="text-xs text-gray-600">
                  Selecciona personas existentes del directorio general sin duplicar registros.
                </p>
                <button
                  type="button"
                  onClick={() => {
                    setQError('');
                    setQuickAddOpen((v) => !v);
                  }}
                  className="text-xs font-semibold text-[#15803D] hover:underline whitespace-nowrap shrink-0"
                >
                  {quickAddOpen ? 'Ocultar alta rápida' : '+ Nueva persona'}
                </button>
              </div>

              {quickAddOpen && (
                <form
                  onSubmit={handleQuickCreatePerson}
                  className="p-4 rounded-xl bg-[#F3F4F6] space-y-3 border border-gray-200"
                >
                  <p className="text-xs font-bold text-[#374151]">
                    Registrar en directorio y agregar a este evento
                  </p>
                  {qError && (
                    <p className="text-xs font-semibold text-red-700 bg-red-50 border border-red-200 p-2 rounded-lg">
                      {qError}
                    </p>
                  )}
                  <div className="grid grid-cols-1 sm:grid-cols-2 gap-2.5">
                    <input
                      type="text"
                      required
                      value={qName}
                      onChange={(e) => setQName(e.target.value)}
                      placeholder="Nombre completo *"
                      className="px-3 py-2 rounded-lg border border-gray-300 bg-white text-sm"
                    />
                    <input
                      type="text"
                      value={qEmp}
                      onChange={(e) => setQEmp(e.target.value)}
                      placeholder="N° Empleado (opcional)"
                      className="px-3 py-2 rounded-lg border border-gray-300 bg-white text-sm"
                    />
                    <input
                      type="text"
                      value={qDept}
                      onChange={(e) => setQDept(e.target.value)}
                      placeholder="Departamento / Área"
                      className="px-3 py-2 rounded-lg border border-gray-300 bg-white text-sm"
                    />
                    <input
                      type="tel"
                      value={qPhone}
                      onChange={(e) => setQPhone(e.target.value)}
                      placeholder="Teléfono (opcional)"
                      className="px-3 py-2 rounded-lg border border-gray-300 bg-white text-sm"
                    />
                  </div>
                  <div className="flex justify-end">
                    <button
                      type="submit"
                      className="px-4 py-2 rounded-lg bg-[#16A34A] hover:bg-[#15803D] text-white text-xs font-semibold min-h-[40px]"
                    >
                      Registrar y agregar
                    </button>
                  </div>
                </form>
              )}

              <div className="relative">
                <Search className="w-4 h-4 text-gray-400 absolute left-3.5 top-1/2 -translate-y-1/2" />
                <input
                  type="search"
                  value={modalSearch}
                  onChange={(e) => setModalSearch(e.target.value)}
                  placeholder="Buscar en directorio general..."
                  className="w-full pl-10 pr-4 py-2.5 rounded-xl border border-gray-300 text-sm focus:outline-none focus:ring-2 focus:ring-[#16A34A]"
                />
              </div>

              {availableDirectoryPeople.length === 0 ? (
                <p className="text-sm text-gray-500 py-6 text-center">
                  {people.length === 0
                    ? 'El directorio está vacío. Usa "+ Nueva persona" arriba para registrar el primer elemento.'
                    : 'No hay personas disponibles sin inscribir que coincidan con la búsqueda.'}
                </p>
              ) : (
                <div className="divide-y divide-gray-100 border border-gray-200 rounded-xl overflow-hidden">
                  {availableDirectoryPeople.map((p) => {
                    const checked = selectedPersonIds.includes(p.id);
                    return (
                      <label
                        key={p.id}
                        className="flex items-center gap-3 px-4 py-3 hover:bg-[#F3F4F6] cursor-pointer min-h-[52px]"
                      >
                        <input
                          type="checkbox"
                          checked={checked}
                          onChange={() => toggleSelectPerson(p.id)}
                          className="h-4 w-4 accent-[#16A34A]"
                        />
                        <div className="min-w-0 flex-1">
                          <p className="text-sm font-semibold text-[#374151] truncate">
                            {p.fullName}
                          </p>
                          <p className="text-xs text-gray-500 truncate tabular-nums">
                            {p.department || 'Sin departamento'}
                            {p.employeeNumber ? ` · Emp. ${p.employeeNumber}` : ''}
                          </p>
                        </div>
                      </label>
                    );
                  })}
                </div>
              )}
            </div>

            <div className="px-5 py-4 border-t border-gray-200 flex items-center justify-between gap-3">
              <span className="text-xs font-medium text-gray-500 tabular-nums">
                {selectedPersonIds.length} seleccionado{selectedPersonIds.length === 1 ? '' : 's'}
              </span>
              <div className="flex items-center gap-2">
                <button
                  type="button"
                  onClick={attemptCloseAddModal}
                  className="px-4 py-2 rounded-xl bg-[#F3F4F6] text-sm font-semibold text-[#374151] min-h-[44px]"
                >
                  Cerrar
                </button>
                <button
                  type="button"
                  disabled={selectedPersonIds.length === 0}
                  onClick={handleConfirmAddPeople}
                  className="px-4 py-2 rounded-xl bg-[#16A34A] hover:bg-[#15803D] disabled:opacity-50 text-white text-sm font-semibold min-h-[44px]"
                >
                  Agregar seleccionados
                </button>
              </div>
            </div>
          </div>
        </div>
      )}

      {/* Modal Confirmación de Asistencia del Personal */}
      {attModalRecord && (
        <div
          className="fixed inset-0 z-50 bg-black/50 backdrop-blur-xs flex items-end sm:items-center justify-center p-0 sm:p-4"
          role="dialog"
          aria-modal="true"
          aria-labelledby="att-confirm-modal-title"
        >
          <div className="bg-white w-full sm:max-w-lg rounded-t-3xl sm:rounded-2xl border border-gray-200 max-h-[90vh] flex flex-col overflow-hidden">
            <div className="px-5 py-4 border-b border-gray-200 flex items-center justify-between">
              <div>
                <h3 id="att-confirm-modal-title" className="text-lg font-bold text-[#374151]">
                  Confirmación de asistencia
                </h3>
                <p className="text-xs text-gray-500">
                  {peopleMap.get(attModalRecord.personId)?.fullName ?? 'Participante'}
                </p>
              </div>
              <button
                type="button"
                onClick={attemptCloseAttModal}
                aria-label="Cerrar"
                className="p-2 rounded-lg text-gray-500 hover:bg-gray-100 min-h-[44px] min-w-[44px] flex items-center justify-center"
              >
                <X className="w-5 h-5" />
              </button>
            </div>

            <div className="p-5 space-y-4 overflow-y-auto">
              <div className="space-y-2">
                <p className="text-sm font-semibold text-[#374151]">
                  Estado de participación
                </p>
                <div className="grid grid-cols-1 sm:grid-cols-2 gap-2">
                  {(
                    [
                      ['CONFIRMADO', 'Confirmar asistencia'],
                      ['ASISTIO', 'Registrar asistencia efectiva'],
                      ['PENDIENTE', 'Pendiente'],
                      ['NO_ASISTIO', 'No asistió'],
                      ['CANCELADO', 'Cancelar participación'],
                    ] as Array<[AttendanceStatus, string]>
                  ).map(([st, label]) => (
                    <button
                      key={st}
                      type="button"
                      onClick={() => setAttDraftStatus(st)}
                      className={`px-3.5 py-2.5 rounded-xl border text-left text-xs font-semibold min-h-[44px] transition-colors ${
                        attDraftStatus === st
                          ? 'border-[#16A34A] bg-green-50 text-[#15803D]'
                          : 'border-gray-200 bg-white text-[#374151] hover:bg-[#F3F4F6]'
                      }`}
                    >
                      {label}
                    </button>
                  ))}
                </div>
              </div>

              <div>
                <label
                  htmlFor="att-note-input"
                  className="block text-sm font-semibold text-[#374151] mb-1"
                >
                  Observaciones de asistencia
                </label>
                <textarea
                  id="att-note-input"
                  rows={3}
                  value={attDraftNote}
                  onChange={(e) => setAttDraftNote(e.target.value)}
                  placeholder="Anota observaciones sobre puntualidad, gafete, o motivo de cancelación..."
                  className="w-full px-3.5 py-2.5 rounded-xl border border-gray-300 text-sm focus:outline-none focus:ring-2 focus:ring-[#16A34A]"
                />
              </div>

              <div className="pt-2 flex items-center justify-end gap-2.5 border-t border-gray-100">
                <button
                  type="button"
                  onClick={attemptCloseAttModal}
                  className="px-4 py-2.5 rounded-xl bg-[#F3F4F6] hover:bg-gray-200 text-sm font-semibold text-[#374151] min-h-[44px]"
                >
                  Cancelar
                </button>
                <button
                  type="button"
                  onClick={async () => {
                    const actionLabels: Record<AttendanceStatus, string> = {
                      PENDIENTE: 'Marcado como pendiente',
                      CONFIRMADO: 'Confirmación de asistencia',
                      ASISTIO: 'Registro de asistencia efectiva',
                      NO_ASISTIO: 'Marcado como no asistió',
                      CANCELADO: 'Participación cancelada',
                    };
                    await transitionAttendance(
                      attModalRecord.id,
                      attDraftStatus,
                      actionLabels[attDraftStatus],
                      attDraftNote
                    );
                    notify('success', 'Asistencia actualizada y guardada.');
                    setAttModalRecord(null);
                  }}
                  className="px-5 py-2.5 rounded-xl bg-[#16A34A] hover:bg-[#15803D] text-white text-sm font-semibold min-h-[44px]"
                >
                  Guardar cambios
                </button>
              </div>
            </div>
          </div>
        </div>
      )}

      {/* Modal Compartir por WhatsApp / Sharesheet */}
      {shareModalOpen && (
        <div
          className="fixed inset-0 z-50 bg-black/50 backdrop-blur-xs flex items-center justify-center p-4"
          role="dialog"
          aria-modal="true"
        >
          <div className="bg-white w-full max-w-md rounded-2xl border border-gray-200 p-5 space-y-4">
            <div className="flex items-center justify-between">
              <h3 className="text-lg font-bold text-[#374151]">
                Compartir por WhatsApp / Sharesheet
              </h3>
              <button
                type="button"
                onClick={() => setShareModalOpen(false)}
                className="p-2 rounded-lg text-gray-500 hover:bg-gray-100"
              >
                <X className="w-5 h-5" />
              </button>
            </div>
            <p className="text-xs text-gray-600">
              Se prepara automáticamente el mensaje con el nombre del evento, fecha y estadísticas actuales para elegir WhatsApp o WhatsApp Business.
            </p>
            <div className="space-y-2.5">
              <button
                type="button"
                onClick={handleSharePdf}
                className="w-full flex items-center justify-between px-4 py-3 rounded-xl bg-[#16A34A] hover:bg-[#15803D] text-white text-sm font-semibold min-h-[44px]"
              >
                <span>Compartir Reporte PDF</span>
                <FileText className="w-4 h-4" />
              </button>
              <button
                type="button"
                onClick={handleShareExcel}
                className="w-full flex items-center justify-between px-4 py-3 rounded-xl bg-[#15803D] hover:bg-[#16A34A] text-white text-sm font-semibold min-h-[44px]"
              >
                <span>Compartir Archivo Excel (.xlsx)</span>
                <FileSpreadsheet className="w-4 h-4" />
              </button>
              <a
                href={getWhatsAppShareUrl(
                  buildEventSummaryMessage({
                    event,
                    attendances: eventAttendances,
                    settings,
                    peopleMap,
                    includeParticipantList: true,
                  })
                )}
                target="_blank"
                rel="noopener noreferrer"
                className="w-full flex items-center justify-between px-4 py-3 rounded-xl bg-[#F3F4F6] hover:bg-gray-200 text-[#374151] text-sm font-semibold min-h-[44px]"
              >
                <span>Enviar resumen y lista a WhatsApp</span>
                <Share2 className="w-4 h-4" />
              </a>
            </div>
          </div>
        </div>
      )}

      <ConfirmDialog
        open={discardAttConfirmOpen}
        title="¿Salir sin guardar cambios?"
        message="Modificaste el estado o las observaciones de asistencia del participante. Si sales ahora, se perderán los cambios."
        cancelLabel="Seguir editando"
        confirmLabel="Salir sin guardar"
        destructive
        onCancel={() => setDiscardAttConfirmOpen(false)}
        onConfirm={() => {
          setDiscardAttConfirmOpen(false);
          setAttModalRecord(null);
        }}
      />

      <ConfirmDialog
        open={discardAddConfirmOpen}
        title="¿Salir sin guardar?"
        message="Tienes participantes seleccionados o datos capturados sin agregar al evento. ¿Deseas salir sin guardar?"
        cancelLabel="Seguir aquí"
        confirmLabel="Salir sin guardar"
        destructive
        onCancel={() => setDiscardAddConfirmOpen(false)}
        onConfirm={() => {
          setDiscardAddConfirmOpen(false);
          setAddModalOpen(false);
        }}
      />
    </div>
  );
};
