import React, { useMemo } from 'react';
import {
  ArrowRight,
  CalendarDays,
  CheckCircle2,
  Download,
  Plus,
  Upload,
  UserPlus,
} from 'lucide-react';
import { useAttendance } from '../context/AttendanceContext';
import {
  calculateEventStats,
  formatSpanishDate,
  getEventLifecycleLabel,
  getEventLifecycleState,
  getTodayLocalDateString,
} from '../utils/attendanceLogic';
import { AppTab } from './LayoutShell';

interface InicioViewProps {
  onNavigateTab: (tab: AppTab) => void;
  onOpenEvent: (eventId: string) => void;
  onCreateEvent: () => void;
  onCreatePerson: () => void;
}

export const InicioView: React.FC<InicioViewProps> = ({
  onNavigateTab,
  onOpenEvent,
  onCreateEvent,
  onCreatePerson,
}) => {
  const { events, people, attendances, settings } = useAttendance();
  const todayStr = getTodayLocalDateString();

  const summary = useMemo(() => {
    let vigentes = 0;
    let proximos = 0;
    for (const ev of events) {
      const state = getEventLifecycleState(ev, todayStr);
      if (state === 'vigentes') vigentes++;
      if (state === 'proximos') proximos++;
    }
    const globalStats = calculateEventStats(attendances);
    return {
      totalEvents: events.length,
      activeOrUpcoming: vigentes + proximos,
      totalPeople: people.length,
      totalAsistenciasEfectivas: globalStats.asistieron,
    };
  }, [attendances, events, people.length, todayStr]);

  const priorityEvents = useMemo(() => {
    return [...events]
      .sort((a, b) => a.date.localeCompare(b.date))
      .filter((ev) => getEventLifecycleState(ev, todayStr) !== 'finalizados')
      .slice(0, 5);
  }, [events, todayStr]);

  const recentPastEvents = useMemo(() => {
    return [...events]
      .filter((ev) => getEventLifecycleState(ev, todayStr) === 'finalizados')
      .sort((a, b) => b.date.localeCompare(a.date))
      .slice(0, 3);
  }, [events, todayStr]);

  const formattedToday = new Intl.DateTimeFormat('es-MX', {
    weekday: 'long',
    day: 'numeric',
    month: 'long',
    year: 'numeric',
  }).format(new Date());

  return (
    <div className="space-y-6">
      {/* Encabezado principal */}
      <section className="bg-white border border-gray-200 rounded-2xl p-5 md:p-6 flex flex-col md:flex-row md:items-center md:justify-between gap-4">
        <div>
          <p className="text-xs font-medium text-gray-500 capitalize">
            {formattedToday} · {settings.organizationName}
          </p>
          <h2 className="text-2xl md:text-3xl font-bold text-[#374151] mt-1 tracking-tight text-balance">
            Panel general de asistencia
          </h2>
          <p className="text-sm text-gray-600 mt-1 max-w-2xl">
            Administra eventos, confirma participaciones, registra asistencia efectiva y genera reportes sin depender de conexión a Internet.
          </p>
        </div>
        <div className="flex flex-wrap gap-2.5 shrink-0">
          <button
            type="button"
            onClick={onCreateEvent}
            className="inline-flex items-center gap-2 px-4 py-2.5 rounded-xl bg-[#16A34A] hover:bg-[#15803D] text-white text-sm font-semibold transition-colors min-h-[44px] whitespace-nowrap"
          >
            <Plus className="w-4 h-4" />
            <span>Crear evento</span>
          </button>
          <button
            type="button"
            onClick={onCreatePerson}
            className="inline-flex items-center gap-2 px-4 py-2.5 rounded-xl bg-[#F3F4F6] hover:bg-gray-200 text-[#374151] text-sm font-semibold transition-colors min-h-[44px] whitespace-nowrap"
          >
            <UserPlus className="w-4 h-4" />
            <span>Registrar personal</span>
          </button>
        </div>
      </section>

      {/* Indicadores numéricos con tabular-nums */}
      <section className="grid grid-cols-2 lg:grid-cols-4 gap-3 md:gap-4">
        <div className="bg-white border border-gray-200 rounded-2xl p-4 md:p-5">
          <p className="text-xs font-medium text-gray-500">Eventos totales</p>
          <p className="text-2xl md:text-3xl font-bold text-[#374151] tabular-nums mt-1">
            {summary.totalEvents}
          </p>
        </div>
        <div className="bg-white border border-gray-200 rounded-2xl p-4 md:p-5">
          <p className="text-xs font-medium text-gray-500">Vigentes y próximos</p>
          <p className="text-2xl md:text-3xl font-bold text-[#16A34A] tabular-nums mt-1">
            {summary.activeOrUpcoming}
          </p>
        </div>
        <div className="bg-white border border-gray-200 rounded-2xl p-4 md:p-5">
          <p className="text-xs font-medium text-gray-500">Directorio de personal</p>
          <p className="text-2xl md:text-3xl font-bold text-[#374151] tabular-nums mt-1">
            {summary.totalPeople}
          </p>
        </div>
        <div className="bg-white border border-gray-200 rounded-2xl p-4 md:p-5">
          <p className="text-xs font-medium text-gray-500">Asistencias efectivas</p>
          <p className="text-2xl md:text-3xl font-bold text-[#15803D] tabular-nums mt-1">
            {summary.totalAsistenciasEfectivas}
          </p>
        </div>
      </section>

      {/* Contenido principal en dos columnas en escritorio */}
      <div className="grid grid-cols-1 lg:grid-cols-3 gap-6">
        {/* Próximos eventos y vigentes */}
        <section className="lg:col-span-2 bg-white border border-gray-200 rounded-2xl p-5">
          <div className="flex items-center justify-between gap-4 pb-4 border-b border-gray-100">
            <h3 className="text-base font-bold text-[#374151]">
              Eventos vigentes y próximos
            </h3>
            <button
              type="button"
              onClick={() => onNavigateTab('eventos')}
              className="inline-flex items-center gap-1 text-xs font-semibold text-[#15803D] hover:underline whitespace-nowrap min-h-[36px]"
            >
              <span>Ver todos</span>
              <ArrowRight className="w-3.5 h-3.5" />
            </button>
          </div>

          {priorityEvents.length === 0 ? (
            <div className="py-10 text-center">
              <CalendarDays className="w-10 h-10 text-gray-300 mx-auto" />
              <p className="text-sm font-semibold text-[#374151] mt-3">
                No hay eventos vigentes ni próximos
              </p>
              <p className="text-xs text-gray-500 mt-1 max-w-sm mx-auto">
                Crea tu primer evento para armar la lista de participantes y comenzar a confirmar asistencias.
              </p>
              <button
                type="button"
                onClick={onCreateEvent}
                className="mt-4 inline-flex items-center gap-2 px-4 py-2 rounded-xl bg-[#16A34A] hover:bg-[#15803D] text-white text-sm font-semibold min-h-[44px]"
              >
                <Plus className="w-4 h-4" />
                <span>Crear primer evento</span>
              </button>
            </div>
          ) : (
            <div className="divide-y divide-gray-100">
              {priorityEvents.map((ev) => {
                const evAttendances = attendances.filter((a) => a.eventId === ev.id);
                const stats = calculateEventStats(evAttendances);
                const lifecycle = getEventLifecycleState(ev, todayStr);

                return (
                  <div
                    key={ev.id}
                    className="py-4 flex flex-col sm:flex-row sm:items-center justify-between gap-3"
                  >
                    <div className="min-w-0">
                      <p className="text-xs text-gray-500 tabular-nums">
                        {getEventLifecycleLabel(lifecycle)} · {formatSpanishDate(ev.date)}
                        {ev.time ? ` · ${ev.time} hrs` : ''}
                        {ev.location ? ` · ${ev.location}` : ''}
                      </p>
                      <p className="text-base font-semibold text-[#374151] truncate mt-0.5">
                        {ev.name}
                      </p>
                      <p className="text-xs text-gray-600 tabular-nums mt-1">
                        {stats.total} inscritos · {stats.confirmados} confirmados ·{' '}
                        {stats.asistieron} asistieron ({stats.porcentajeAsistenciaEfectiva.toFixed(0)}%)
                      </p>
                    </div>
                    <button
                      type="button"
                      onClick={() => onOpenEvent(ev.id)}
                      className="inline-flex items-center justify-center gap-2 px-4 py-2 rounded-xl bg-[#F3F4F6] hover:bg-[#16A34A] hover:text-white text-[#374151] text-sm font-semibold transition-colors min-h-[44px] whitespace-nowrap shrink-0"
                    >
                      <CheckCircle2 className="w-4 h-4" />
                      <span>Pasar lista</span>
                    </button>
                  </div>
                );
              })}
            </div>
          )}
        </section>

        {/* Acciones rápidas y eventos anteriores */}
        <div className="space-y-6">
          <section className="bg-white border border-gray-200 rounded-2xl p-5 space-y-3">
            <h3 className="text-base font-bold text-[#374151]">Accesos directos</h3>
            <button
              type="button"
              onClick={() => onNavigateTab('reportes')}
              className="w-full flex items-center justify-between px-4 py-3 rounded-xl bg-[#F3F4F6] hover:bg-gray-200 text-sm font-medium text-[#374151] transition-colors min-h-[44px]"
            >
              <span>Exportar listas Excel y PDF</span>
              <ArrowRight className="w-4 h-4 text-gray-500" />
            </button>
            <button
              type="button"
              onClick={() => onNavigateTab('configuracion')}
              className="w-full flex items-center justify-between px-4 py-3 rounded-xl bg-[#F3F4F6] hover:bg-gray-200 text-sm font-medium text-[#374151] transition-colors min-h-[44px]"
            >
              <span className="flex items-center gap-2">
                <Download className="w-4 h-4 text-[#16A34A]" />
                <span>Respaldar o migrar dispositivo</span>
              </span>
              <ArrowRight className="w-4 h-4 text-gray-500" />
            </button>
            <button
              type="button"
              onClick={() => onNavigateTab('configuracion')}
              className="w-full flex items-center justify-between px-4 py-3 rounded-xl bg-[#F3F4F6] hover:bg-gray-200 text-sm font-medium text-[#374151] transition-colors min-h-[44px]"
            >
              <span className="flex items-center gap-2">
                <Upload className="w-4 h-4 text-[#15803D]" />
                <span>Importar archivo ZIP de respaldo</span>
              </span>
              <ArrowRight className="w-4 h-4 text-gray-500" />
            </button>
          </section>

          {recentPastEvents.length > 0 && (
            <section className="bg-white border border-gray-200 rounded-2xl p-5">
              <h3 className="text-base font-bold text-[#374151] pb-3 border-b border-gray-100">
                Eventos finalizados recientes
              </h3>
              <div className="divide-y divide-gray-100">
                {recentPastEvents.map((ev) => {
                  const stats = calculateEventStats(
                    attendances.filter((a) => a.eventId === ev.id)
                  );
                  return (
                    <button
                      key={ev.id}
                      type="button"
                      onClick={() => onOpenEvent(ev.id)}
                      className="w-full text-left py-3 hover:bg-gray-50 transition-colors rounded-lg px-1"
                    >
                      <p className="text-sm font-semibold text-[#374151] truncate">
                        {ev.name}
                      </p>
                      <p className="text-xs text-gray-500 tabular-nums mt-0.5">
                        {formatSpanishDate(ev.date)} · {stats.asistieron}/{stats.total} asistieron
                      </p>
                    </button>
                  );
                })}
              </div>
            </section>
          )}
        </div>
      </div>
    </div>
  );
};
