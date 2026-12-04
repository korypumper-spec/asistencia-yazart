import React, { useMemo, useState } from 'react';
import {
  Calendar as CalendarIcon,
  ChevronLeft,
  ChevronRight,
  Copy,
  Edit3,
  List,
  Plus,
  Search,
  Trash2,
  Users,
} from 'lucide-react';
import { useAttendance } from '../context/AttendanceContext';
import { AttendanceEvent, EventLifecycleFilter } from '../types/attendance';
import {
  calculateEventStats,
  formatSpanishDate,
  getEventLifecycleLabel,
  getEventLifecycleState,
  getTodayLocalDateString,
} from '../utils/attendanceLogic';

interface EventosViewProps {
  onOpenEvent: (eventId: string) => void;
  onCreateEvent: (defaultDate?: string) => void;
  onEditEvent: (event: AttendanceEvent) => void;
}

type EventSortOption = 'date_asc' | 'date_desc' | 'name_asc';

const WEEKDAYS = ['Lun', 'Mar', 'Mié', 'Jue', 'Vie', 'Sáb', 'Dom'];

export const EventosView: React.FC<EventosViewProps> = ({
  onOpenEvent,
  onCreateEvent,
  onEditEvent,
}) => {
  const { events, attendances, duplicateEvent, deleteEvent } = useAttendance();
  const [search, setSearch] = useState('');
  const [lifecycleFilter, setLifecycleFilter] = useState<EventLifecycleFilter>('todos');
  const [sortBy, setSortBy] = useState<EventSortOption>('date_asc');
  const [viewMode, setViewMode] = useState<'list' | 'calendar'>('list');

  // Estado para duplicación y eliminación segura
  const [dupTarget, setDupTarget] = useState<AttendanceEvent | null>(null);
  const [dupCopyParticipants, setDupCopyParticipants] = useState(true);
  const [deleteTarget, setDeleteTarget] = useState<AttendanceEvent | null>(null);

  // Estado del calendario mensual
  const todayStr = getTodayLocalDateString();
  const [calYear, setCalYear] = useState(() => new Date().getFullYear());
  const [calMonth, setCalMonth] = useState(() => new Date().getMonth());
  const [selectedDayStr, setSelectedDayStr] = useState<string>(todayStr);

  const filteredEvents = useMemo(() => {
    const q = search.trim().toLowerCase();
    return events
      .filter((ev) => {
        if (lifecycleFilter !== 'todos') {
          if (getEventLifecycleState(ev, todayStr) !== lifecycleFilter) return false;
        }
        if (q) {
          const matches =
            ev.name.toLowerCase().includes(q) ||
            ev.location.toLowerCase().includes(q) ||
            ev.description.toLowerCase().includes(q);
          if (!matches) return false;
        }
        return true;
      })
      .sort((a, b) => {
        if (sortBy === 'date_asc') return a.date.localeCompare(b.date);
        if (sortBy === 'date_desc') return b.date.localeCompare(a.date);
        return a.name.localeCompare(b.name, 'es');
      });
  }, [events, lifecycleFilter, search, sortBy, todayStr]);

  const eventsByDateMap = useMemo(() => {
    const map = new Map<string, AttendanceEvent[]>();
    for (const ev of events) {
      const list = map.get(ev.date) ?? [];
      list.push(ev);
      map.set(ev.date, list);
    }
    return map;
  }, [events]);

  const calendarCells = useMemo(() => {
    const firstOfMonth = new Date(calYear, calMonth, 1);
    const daysInMonth = new Date(calYear, calMonth + 1, 0).getDate();
    // Convertir domingo=0..sábado=6 a lunes=0..domingo=6
    const startOffset = (firstOfMonth.getDay() + 6) % 7;

    const cells: Array<{ dateStr: string; dayNum: number } | null> = [];
    for (let i = 0; i < startOffset; i++) cells.push(null);

    for (let d = 1; d <= daysInMonth; d++) {
      const mm = String(calMonth + 1).padStart(2, '0');
      const dd = String(d).padStart(2, '0');
      cells.push({
        dateStr: `${calYear}-${mm}-${dd}`,
        dayNum: d,
      });
    }
    return cells;
  }, [calMonth, calYear]);

  const monthLabel = useMemo(() => {
    return new Intl.DateTimeFormat('es-MX', {
      month: 'long',
      year: 'numeric',
    }).format(new Date(calYear, calMonth, 1));
  }, [calMonth, calYear]);

  const selectedDayEvents = useMemo(
    () => eventsByDateMap.get(selectedDayStr) ?? [],
    [eventsByDateMap, selectedDayStr]
  );

  const prevMonth = () => {
    if (calMonth === 0) {
      setCalMonth(11);
      setCalYear((y) => y - 1);
    } else {
      setCalMonth((m) => m - 1);
    }
  };

  const nextMonth = () => {
    if (calMonth === 11) {
      setCalMonth(0);
      setCalYear((y) => y + 1);
    } else {
      setCalMonth((m) => m + 1);
    }
  };

  const handleConfirmDuplicate = async () => {
    if (!dupTarget) return;
    await duplicateEvent(dupTarget.id, dupCopyParticipants);
    setDupTarget(null);
  };

  const handleConfirmDelete = async () => {
    if (!deleteTarget) return;
    await deleteEvent(deleteTarget.id);
    setDeleteTarget(null);
  };

  return (
    <div className="space-y-5">
      {/* Barra superior de herramientas */}
      <section className="bg-white border border-gray-200 rounded-2xl p-4 md:p-5 space-y-4">
        <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3">
          <div>
            <h2 className="text-xl font-bold text-[#374151]">Gestión de eventos</h2>
            <p className="text-xs text-gray-500 mt-0.5 tabular-nums">
              {events.length} evento{events.length === 1 ? '' : 's'} registrado{events.length === 1 ? '' : 's'}
            </p>
          </div>
          <div className="flex items-center gap-2">
            <div className="inline-flex p-1 bg-[#F3F4F6] rounded-xl">
              <button
                type="button"
                onClick={() => setViewMode('list')}
                className={`inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg text-xs font-semibold transition-colors min-h-[36px] ${
                  viewMode === 'list'
                    ? 'bg-white text-[#15803D] shadow-xs'
                    : 'text-gray-600 hover:text-[#374151]'
                }`}
              >
                <List className="w-4 h-4" />
                <span>Lista</span>
              </button>
              <button
                type="button"
                onClick={() => setViewMode('calendar')}
                className={`inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg text-xs font-semibold transition-colors min-h-[36px] ${
                  viewMode === 'calendar'
                    ? 'bg-white text-[#15803D] shadow-xs'
                    : 'text-gray-600 hover:text-[#374151]'
                }`}
              >
                <CalendarIcon className="w-4 h-4" />
                <span>Calendario</span>
              </button>
            </div>
            <button
              type="button"
              onClick={() => onCreateEvent()}
              className="inline-flex items-center gap-1.5 px-4 py-2 rounded-xl bg-[#16A34A] hover:bg-[#15803D] text-white text-sm font-semibold min-h-[44px] whitespace-nowrap"
            >
              <Plus className="w-4 h-4" />
              <span>Nuevo evento</span>
            </button>
          </div>
        </div>

        {viewMode === 'list' && (
          <div className="flex flex-col lg:flex-row lg:items-center justify-between gap-3 pt-1">
            <div className="relative flex-1 max-w-md">
              <Search className="w-4 h-4 text-gray-400 absolute left-3.5 top-1/2 -translate-y-1/2 pointer-events-none" />
              <input
                type="search"
                value={search}
                onChange={(e) => setSearch(e.target.value)}
                placeholder="Buscar por nombre, sede o descripción..."
                className="w-full pl-10 pr-4 py-2.5 rounded-xl border border-gray-300 text-sm focus:outline-none focus:ring-2 focus:ring-[#16A34A]"
              />
            </div>

            <div className="flex flex-wrap items-center gap-2">
              <div className="flex items-center gap-1 p-1 bg-[#F3F4F6] rounded-xl overflow-x-auto">
                {(
                  [
                    ['todos', 'Todos'],
                    ['vigentes', 'Vigentes'],
                    ['proximos', 'Próximos'],
                    ['finalizados', 'Finalizados'],
                  ] as Array<[EventLifecycleFilter, string]>
                ).map(([value, label]) => (
                  <button
                    key={value}
                    type="button"
                    onClick={() => setLifecycleFilter(value)}
                    className={`px-3 py-1.5 rounded-lg text-xs font-semibold whitespace-nowrap transition-colors min-h-[36px] ${
                      lifecycleFilter === value
                        ? 'bg-white text-[#15803D] shadow-xs'
                        : 'text-gray-600 hover:text-[#374151]'
                    }`}
                  >
                    {label}
                  </button>
                ))}
              </div>

              <select
                aria-label="Ordenar eventos"
                value={sortBy}
                onChange={(e) => setSortBy(e.target.value as EventSortOption)}
                className="px-3 py-2 rounded-xl border border-gray-300 bg-white text-xs font-semibold text-[#374151] min-h-[40px] focus:outline-none focus:ring-2 focus:ring-[#16A34A]"
              >
                <option value="date_asc">Fecha (próximos primero)</option>
                <option value="date_desc">Fecha (más recientes)</option>
                <option value="name_asc">Nombre (A-Z)</option>
              </select>
            </div>
          </div>
        )}
      </section>

      {/* Vista Lista */}
      {viewMode === 'list' ? (
        filteredEvents.length === 0 ? (
          <div className="bg-white border border-gray-200 rounded-2xl p-10 text-center">
            <CalendarIcon className="w-10 h-10 text-gray-300 mx-auto" />
            <p className="text-base font-semibold text-[#374151] mt-3">
              {events.length === 0
                ? 'Aún no hay eventos creados'
                : 'Ningún evento coincide con el filtro actual'}
            </p>
            <p className="text-sm text-gray-500 mt-1">
              {events.length === 0
                ? 'Crea tu primer evento con fecha, hora y lugar para comenzar el control de asistencia.'
                : 'Prueba cambiando la búsqueda o el filtro de estado.'}
            </p>
            {events.length === 0 && (
              <button
                type="button"
                onClick={() => onCreateEvent()}
                className="mt-4 inline-flex items-center gap-2 px-4 py-2.5 rounded-xl bg-[#16A34A] hover:bg-[#15803D] text-white text-sm font-semibold min-h-[44px]"
              >
                <Plus className="w-4 h-4" />
                <span>Crear evento</span>
              </button>
            )}
          </div>
        ) : (
          <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
            {filteredEvents.map((ev) => {
              const evAttendances = attendances.filter((a) => a.eventId === ev.id);
              const stats = calculateEventStats(evAttendances);
              const lifecycle = getEventLifecycleState(ev, todayStr);

              return (
                <article
                  key={ev.id}
                  className="bg-white border border-gray-200 rounded-2xl p-5 flex flex-col justify-between gap-4 hover:border-gray-300 transition-colors"
                >
                  <div>
                    <p className="text-xs font-medium text-gray-500 tabular-nums">
                      <span
                        className={
                          lifecycle === 'vigentes'
                            ? 'text-[#16A34A] font-semibold'
                            : lifecycle === 'proximos'
                              ? 'text-[#15803D]'
                              : 'text-gray-500'
                        }
                      >
                        {getEventLifecycleLabel(lifecycle)}
                      </span>{' '}
                      · {formatSpanishDate(ev.date)}
                      {ev.time ? ` · ${ev.time} hrs` : ''}
                      {ev.location ? ` · ${ev.location}` : ''}
                    </p>
                    <h3 className="text-lg font-bold text-[#374151] mt-1">{ev.name}</h3>
                    {ev.description && (
                      <p className="text-sm text-gray-600 mt-1 line-clamp-2">
                        {ev.description}
                      </p>
                    )}

                    <div className="mt-4 pt-3 border-t border-gray-100 grid grid-cols-4 gap-2 text-center">
                      <div>
                        <p className="text-[11px] text-gray-500">Inscritos</p>
                        <p className="text-sm font-bold text-[#374151] tabular-nums">
                          {stats.total}
                        </p>
                      </div>
                      <div>
                        <p className="text-[11px] text-gray-500">Confirmados</p>
                        <p className="text-sm font-bold text-[#15803D] tabular-nums">
                          {stats.confirmados}
                        </p>
                      </div>
                      <div>
                        <p className="text-[11px] text-gray-500">Asistieron</p>
                        <p className="text-sm font-bold text-[#16A34A] tabular-nums">
                          {stats.asistieron}
                        </p>
                      </div>
                      <div>
                        <p className="text-[11px] text-gray-500">% Asist.</p>
                        <p className="text-sm font-bold text-[#374151] tabular-nums">
                          {stats.porcentajeAsistenciaEfectiva.toFixed(0)}%
                        </p>
                      </div>
                    </div>
                  </div>

                  <div className="flex flex-wrap items-center justify-between gap-2 pt-3 border-t border-gray-100">
                    <button
                      type="button"
                      onClick={() => onOpenEvent(ev.id)}
                      className="inline-flex items-center gap-1.5 px-4 py-2 rounded-xl bg-[#16A34A] hover:bg-[#15803D] text-white text-xs font-semibold min-h-[40px]"
                    >
                      <Users className="w-4 h-4" />
                      <span>Administrar lista</span>
                    </button>

                    <div className="flex items-center gap-1">
                      <button
                        type="button"
                        onClick={() => onEditEvent(ev)}
                        title="Editar evento"
                        aria-label={`Editar ${ev.name}`}
                        className="p-2.5 rounded-xl text-gray-600 hover:bg-[#F3F4F6] min-h-[40px] min-w-[40px] flex items-center justify-center"
                      >
                        <Edit3 className="w-4 h-4" />
                      </button>
                      <button
                        type="button"
                        onClick={() => {
                          setDupCopyParticipants(true);
                          setDupTarget(ev);
                        }}
                        title="Duplicar evento"
                        aria-label={`Duplicar ${ev.name}`}
                        className="p-2.5 rounded-xl text-gray-600 hover:bg-[#F3F4F6] min-h-[40px] min-w-[40px] flex items-center justify-center"
                      >
                        <Copy className="w-4 h-4" />
                      </button>
                      <button
                        type="button"
                        onClick={() => setDeleteTarget(ev)}
                        title="Eliminar evento"
                        aria-label={`Eliminar ${ev.name}`}
                        className="p-2.5 rounded-xl text-red-600 hover:bg-red-50 min-h-[40px] min-w-[40px] flex items-center justify-center"
                      >
                        <Trash2 className="w-4 h-4" />
                      </button>
                    </div>
                  </div>
                </article>
              );
            })}
          </div>
        )
      ) : (
        /* Vista Calendario */
        <div className="grid grid-cols-1 lg:grid-cols-3 gap-5">
          <section className="lg:col-span-2 bg-white border border-gray-200 rounded-2xl p-4 md:p-5">
            <div className="flex items-center justify-between gap-3 mb-4">
              <h3 className="text-base font-bold text-[#374151] capitalize">{monthLabel}</h3>
              <div className="flex items-center gap-1.5">
                <button
                  type="button"
                  onClick={prevMonth}
                  aria-label="Mes anterior"
                  className="p-2 rounded-xl border border-gray-200 hover:bg-[#F3F4F6] min-h-[40px] min-w-[40px] flex items-center justify-center"
                >
                  <ChevronLeft className="w-4 h-4" />
                </button>
                <button
                  type="button"
                  onClick={() => {
                    const now = new Date();
                    setCalYear(now.getFullYear());
                    setCalMonth(now.getMonth());
                    setSelectedDayStr(todayStr);
                  }}
                  className="px-3 py-2 rounded-xl border border-gray-200 hover:bg-[#F3F4F6] text-xs font-semibold min-h-[40px]"
                >
                  Hoy
                </button>
                <button
                  type="button"
                  onClick={nextMonth}
                  aria-label="Mes siguiente"
                  className="p-2 rounded-xl border border-gray-200 hover:bg-[#F3F4F6] min-h-[40px] min-w-[40px] flex items-center justify-center"
                >
                  <ChevronRight className="w-4 h-4" />
                </button>
              </div>
            </div>

            <div className="grid grid-cols-7 gap-1 text-center mb-2">
              {WEEKDAYS.map((wd) => (
                <div key={wd} className="text-xs font-semibold text-gray-500 py-1">
                  {wd}
                </div>
              ))}
            </div>

            <div className="grid grid-cols-7 gap-1">
              {calendarCells.map((cell, idx) => {
                if (!cell) {
                  return <div key={`empty_${idx}`} className="h-14 md:h-16" />;
                }
                const dayEvents = eventsByDateMap.get(cell.dateStr) ?? [];
                const isSelected = cell.dateStr === selectedDayStr;
                const isToday = cell.dateStr === todayStr;

                return (
                  <button
                    key={cell.dateStr}
                    type="button"
                    onClick={() => setSelectedDayStr(cell.dateStr)}
                    className={`h-14 md:h-16 rounded-xl border p-1.5 flex flex-col items-center justify-between transition-colors ${
                      isSelected
                        ? 'border-[#16A34A] bg-green-50 text-[#15803D]'
                        : isToday
                          ? 'border-gray-400 bg-white text-[#374151]'
                          : 'border-gray-100 hover:border-gray-300 bg-white text-[#374151]'
                    }`}
                  >
                    <span className="text-xs font-semibold tabular-nums">
                      {cell.dayNum}
                    </span>
                    {dayEvents.length > 0 && (
                      <span className="text-[10px] font-bold text-[#16A34A] tabular-nums">
                        {dayEvents.length} {dayEvents.length === 1 ? 'evento' : 'eventos'}
                      </span>
                    )}
                  </button>
                );
              })}
            </div>
          </section>

          <section className="bg-white border border-gray-200 rounded-2xl p-5 space-y-4">
            <div className="flex items-center justify-between gap-2 pb-3 border-b border-gray-100">
              <div>
                <p className="text-xs text-gray-500">Eventos del día</p>
                <h3 className="text-base font-bold text-[#374151] tabular-nums">
                  {formatSpanishDate(selectedDayStr)}
                </h3>
              </div>
              <button
                type="button"
                onClick={() => onCreateEvent(selectedDayStr)}
                className="inline-flex items-center gap-1 px-3 py-2 rounded-xl bg-[#16A34A] hover:bg-[#15803D] text-white text-xs font-semibold min-h-[40px]"
              >
                <Plus className="w-3.5 h-3.5" />
                <span>Crear aquí</span>
              </button>
            </div>

            {selectedDayEvents.length === 0 ? (
              <p className="text-sm text-gray-500 py-6 text-center">
                No hay eventos programados para esta fecha.
              </p>
            ) : (
              <div className="space-y-3">
                {selectedDayEvents.map((ev) => {
                  const stats = calculateEventStats(
                    attendances.filter((a) => a.eventId === ev.id)
                  );
                  return (
                    <div
                      key={ev.id}
                      className="p-3.5 rounded-xl border border-gray-200 space-y-2"
                    >
                      <p className="text-xs text-gray-500 tabular-nums">
                        {ev.time ? `${ev.time} hrs` : 'Hora por definir'}
                        {ev.location ? ` · ${ev.location}` : ''}
                      </p>
                      <p className="text-sm font-bold text-[#374151]">{ev.name}</p>
                      <p className="text-xs text-gray-600 tabular-nums">
                        {stats.total} inscritos · {stats.confirmados} confirmados ·{' '}
                        {stats.asistieron} asistieron
                      </p>
                      <button
                        type="button"
                        onClick={() => onOpenEvent(ev.id)}
                        className="w-full py-2 rounded-lg bg-[#F3F4F6] hover:bg-[#16A34A] hover:text-white text-xs font-semibold text-[#374151] transition-colors min-h-[40px]"
                      >
                        Abrir lista de asistencia
                      </button>
                    </div>
                  );
                })}
              </div>
            )}
          </section>
        </div>
      )}

      {/* Modal Duplicar Evento */}
      {dupTarget && (
        <div
          className="fixed inset-0 z-50 bg-black/50 backdrop-blur-xs flex items-center justify-center p-4"
          role="dialog"
          aria-modal="true"
        >
          <div className="bg-white w-full max-w-md rounded-2xl border border-gray-200 p-5 space-y-4">
            <h3 className="text-lg font-bold text-[#374151]">Duplicar evento</h3>
            <p className="text-sm text-gray-600">
              Se creará una copia de <strong>{dupTarget.name}</strong> con toda su información base.
            </p>
            <label className="flex items-start gap-3 p-3 rounded-xl bg-[#F3F4F6] cursor-pointer">
              <input
                type="checkbox"
                checked={dupCopyParticipants}
                onChange={(e) => setDupCopyParticipants(e.target.checked)}
                className="mt-1 h-4 w-4 accent-[#16A34A]"
              />
              <span className="text-sm text-[#374151]">
                Copiar también la lista de participantes (se reiniciarán en estado <strong>Pendiente</strong>).
              </span>
            </label>
            <div className="flex justify-end gap-2.5 pt-2">
              <button
                type="button"
                onClick={() => setDupTarget(null)}
                className="px-4 py-2.5 rounded-xl bg-[#F3F4F6] hover:bg-gray-200 text-sm font-semibold min-h-[44px]"
              >
                Cancelar
              </button>
              <button
                type="button"
                onClick={handleConfirmDuplicate}
                className="px-4 py-2.5 rounded-xl bg-[#16A34A] hover:bg-[#15803D] text-white text-sm font-semibold min-h-[44px]"
              >
                Duplicar evento
              </button>
            </div>
          </div>
        </div>
      )}

      {/* Modal Eliminar Evento */}
      {deleteTarget && (
        <div
          className="fixed inset-0 z-50 bg-black/50 backdrop-blur-xs flex items-center justify-center p-4"
          role="dialog"
          aria-modal="true"
        >
          <div className="bg-white w-full max-w-md rounded-2xl border border-gray-200 p-5 space-y-4">
            <h3 className="text-lg font-bold text-red-700">Eliminar evento</h3>
            <p className="text-sm text-gray-600">
              ¿Deseas eliminar <strong>{deleteTarget.name}</strong>? Se borrará su lista de asistencia e historial del evento. Las personas permanecerán intactas en el directorio general.
            </p>
            <div className="flex justify-end gap-2.5 pt-2">
              <button
                type="button"
                onClick={() => setDeleteTarget(null)}
                className="px-4 py-2.5 rounded-xl bg-[#F3F4F6] hover:bg-gray-200 text-sm font-semibold min-h-[44px]"
              >
                Cancelar
              </button>
              <button
                type="button"
                onClick={handleConfirmDelete}
                className="px-4 py-2.5 rounded-xl bg-red-600 hover:bg-red-700 text-white text-sm font-semibold min-h-[44px]"
              >
                Sí, eliminar
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
};
