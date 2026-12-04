import React, { useMemo, useState } from 'react';
import {
  CalendarCheck,
  Edit3,
  Plus,
  Search,
  Trash2,
  Users,
  X,
} from 'lucide-react';
import { useAttendance } from '../context/AttendanceContext';
import { Person } from '../types/attendance';
import { formatSpanishDate, STATUS_LABELS } from '../utils/attendanceLogic';

interface PersonalViewProps {
  onCreatePerson: () => void;
  onEditPerson: (person: Person) => void;
  onOpenEvent: (eventId: string) => void;
}

type PersonSortOption = 'name_asc' | 'name_desc' | 'dept_asc' | 'emp_asc' | 'recent';

export const PersonalView: React.FC<PersonalViewProps> = ({
  onCreatePerson,
  onEditPerson,
  onOpenEvent,
}) => {
  const { people, attendances, events, deletePerson } = useAttendance();
  const [search, setSearch] = useState('');
  const [sortBy, setSortBy] = useState<PersonSortOption>('name_asc');
  const [deleteTarget, setDeleteTarget] = useState<Person | null>(null);
  const [historyTarget, setHistoryTarget] = useState<Person | null>(null);

  const eventMap = useMemo(() => {
    const map = new Map(events.map((e) => [e.id, e]));
    return map;
  }, [events]);

  const participationCounts = useMemo(() => {
    const counts = new Map<string, number>();
    for (const att of attendances) {
      counts.set(att.personId, (counts.get(att.personId) ?? 0) + 1);
    }
    return counts;
  }, [attendances]);

  const filteredPeople = useMemo(() => {
    const q = search.trim().toLowerCase();
    return people
      .filter((p) => {
        if (!q) return true;
        return (
          p.fullName.toLowerCase().includes(q) ||
          p.employeeNumber.toLowerCase().includes(q) ||
          p.department.toLowerCase().includes(q) ||
          p.phone.toLowerCase().includes(q)
        );
      })
      .sort((a, b) => {
        switch (sortBy) {
          case 'name_asc':
            return a.fullName.localeCompare(b.fullName, 'es');
          case 'name_desc':
            return b.fullName.localeCompare(a.fullName, 'es');
          case 'dept_asc':
            return (a.department || 'zzz').localeCompare(b.department || 'zzz', 'es');
          case 'emp_asc':
            return (a.employeeNumber || 'zzz').localeCompare(
              b.employeeNumber || 'zzz',
              'es'
            );
          case 'recent':
            return b.createdAt.localeCompare(a.createdAt);
        }
      });
  }, [people, search, sortBy]);

  const personParticipations = useMemo(() => {
    if (!historyTarget) return [];
    return attendances
      .filter((a) => a.personId === historyTarget.id)
      .map((a) => ({
        attendance: a,
        event: eventMap.get(a.eventId),
      }))
      .filter((item) => Boolean(item.event))
      .sort((a, b) => (b.event?.date ?? '').localeCompare(a.event?.date ?? ''));
  }, [attendances, eventMap, historyTarget]);

  const handleConfirmDelete = async () => {
    if (!deleteTarget) return;
    await deletePerson(deleteTarget.id);
    setDeleteTarget(null);
  };

  return (
    <div className="space-y-5">
      <section className="bg-white border border-gray-200 rounded-2xl p-4 md:p-5 space-y-4">
        <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3">
          <div>
            <h2 className="text-xl font-bold text-[#374151]">
              Directorio general de personal
            </h2>
            <p className="text-xs text-gray-500 mt-0.5 tabular-nums">
              {people.length} registro{people.length === 1 ? '' : 's'} único{people.length === 1 ? '' : 's'} · Sin duplicados
            </p>
          </div>
          <button
            type="button"
            onClick={onCreatePerson}
            className="inline-flex items-center justify-center gap-1.5 px-4 py-2.5 rounded-xl bg-[#16A34A] hover:bg-[#15803D] text-white text-sm font-semibold min-h-[44px] whitespace-nowrap"
          >
            <Plus className="w-4 h-4" />
            <span>Registrar personal</span>
          </button>
        </div>

        <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3">
          <div className="relative flex-1 max-w-md">
            <Search className="w-4 h-4 text-gray-400 absolute left-3.5 top-1/2 -translate-y-1/2 pointer-events-none" />
            <input
              type="search"
              value={search}
              onChange={(e) => setSearch(e.target.value)}
              placeholder="Buscar por nombre, N° empleado, área o teléfono..."
              className="w-full pl-10 pr-4 py-2.5 rounded-xl border border-gray-300 text-sm focus:outline-none focus:ring-2 focus:ring-[#16A34A]"
            />
          </div>

          <select
            aria-label="Ordenar personal"
            value={sortBy}
            onChange={(e) => setSortBy(e.target.value as PersonSortOption)}
            className="px-3 py-2.5 rounded-xl border border-gray-300 bg-white text-xs font-semibold text-[#374151] min-h-[44px] focus:outline-none focus:ring-2 focus:ring-[#16A34A]"
          >
            <option value="name_asc">Nombre (A-Z)</option>
            <option value="name_desc">Nombre (Z-A)</option>
            <option value="dept_asc">Departamento / Área</option>
            <option value="emp_asc">Número de empleado</option>
            <option value="recent">Más recientes</option>
          </select>
        </div>
      </section>

      {filteredPeople.length === 0 ? (
        <div className="bg-white border border-gray-200 rounded-2xl p-10 text-center">
          <Users className="w-10 h-10 text-gray-300 mx-auto" />
          <p className="text-base font-semibold text-[#374151] mt-3">
            {people.length === 0
              ? 'El directorio de personal está vacío'
              : 'No se encontraron coincidencias'}
          </p>
          <p className="text-sm text-gray-500 mt-1 max-w-md mx-auto">
            {people.length === 0
              ? 'Registra a cada persona una sola vez. Podrás asignarla a múltiples eventos sin volver a capturar sus datos.'
              : 'Prueba con otro nombre, número de empleado o departamento.'}
          </p>
          {people.length === 0 && (
            <button
              type="button"
              onClick={onCreatePerson}
              className="mt-4 inline-flex items-center gap-2 px-4 py-2.5 rounded-xl bg-[#16A34A] hover:bg-[#15803D] text-white text-sm font-semibold min-h-[44px]"
            >
              <Plus className="w-4 h-4" />
              <span>Registrar primera persona</span>
            </button>
          )}
        </div>
      ) : (
        <section className="bg-white border border-gray-200 rounded-2xl divide-y divide-gray-100">
          {filteredPeople.map((person) => {
            const eventCount = participationCounts.get(person.id) ?? 0;
            return (
              <div
                key={person.id}
                className="p-4 md:px-5 flex flex-col sm:flex-row sm:items-center justify-between gap-3"
              >
                <div className="min-w-0 space-y-0.5">
                  <p className="text-base font-bold text-[#374151] truncate">
                    {person.fullName}
                  </p>
                  <p className="text-xs text-gray-500 tabular-nums">
                    {person.department || 'Sin departamento'}
                    {person.employeeNumber ? ` · Emp. ${person.employeeNumber}` : ''}
                    {person.phone ? ` · Tel. ${person.phone}` : ''}
                    {` · ${eventCount} ${eventCount === 1 ? 'evento' : 'eventos'}`}
                  </p>
                  {person.notes && (
                    <p className="text-xs text-gray-600 truncate">{person.notes}</p>
                  )}
                </div>

                <div className="flex items-center gap-1.5 shrink-0">
                  <button
                    type="button"
                    onClick={() => setHistoryTarget(person)}
                    className="inline-flex items-center gap-1.5 px-3 py-2 rounded-xl bg-[#F3F4F6] hover:bg-gray-200 text-xs font-semibold text-[#374151] min-h-[40px]"
                  >
                    <CalendarCheck className="w-4 h-4 text-[#16A34A]" />
                    <span>Eventos ({eventCount})</span>
                  </button>
                  <button
                    type="button"
                    onClick={() => onEditPerson(person)}
                    aria-label={`Editar ${person.fullName}`}
                    className="p-2.5 rounded-xl text-gray-600 hover:bg-[#F3F4F6] min-h-[40px] min-w-[40px] flex items-center justify-center"
                  >
                    <Edit3 className="w-4 h-4" />
                  </button>
                  <button
                    type="button"
                    onClick={() => setDeleteTarget(person)}
                    aria-label={`Eliminar ${person.fullName}`}
                    className="p-2.5 rounded-xl text-red-600 hover:bg-red-50 min-h-[40px] min-w-[40px] flex items-center justify-center"
                  >
                    <Trash2 className="w-4 h-4" />
                  </button>
                </div>
              </div>
            );
          })}
        </section>
      )}

      {/* Modal Participación en Eventos */}
      {historyTarget && (
        <div
          className="fixed inset-0 z-50 bg-black/50 backdrop-blur-xs flex items-center justify-center p-4"
          role="dialog"
          aria-modal="true"
        >
          <div className="bg-white w-full max-w-lg rounded-2xl border border-gray-200 max-h-[85vh] flex flex-col overflow-hidden">
            <div className="px-5 py-4 border-b border-gray-200 flex items-center justify-between">
              <div>
                <h3 className="text-base font-bold text-[#374151]">
                  {historyTarget.fullName}
                </h3>
                <p className="text-xs text-gray-500">
                  Participaciones registradas en eventos
                </p>
              </div>
              <button
                type="button"
                onClick={() => setHistoryTarget(null)}
                className="p-2 rounded-lg text-gray-500 hover:bg-gray-100"
              >
                <X className="w-5 h-5" />
              </button>
            </div>

            <div className="p-5 overflow-y-auto">
              {personParticipations.length === 0 ? (
                <p className="text-sm text-gray-500 text-center py-6">
                  Esta persona aún no ha sido agregada a ningún evento.
                </p>
              ) : (
                <div className="divide-y divide-gray-100">
                  {personParticipations.map(({ attendance, event }) => {
                    if (!event) return null;
                    return (
                      <div
                        key={attendance.id}
                        className="py-3 flex items-center justify-between gap-3"
                      >
                        <div className="min-w-0">
                          <p className="text-sm font-semibold text-[#374151] truncate">
                            {event.name}
                          </p>
                          <p className="text-xs text-gray-500 tabular-nums">
                            {formatSpanishDate(event.date)} · Estado:{' '}
                            <strong className="text-[#15803D]">
                              {STATUS_LABELS[attendance.status]}
                            </strong>
                          </p>
                        </div>
                        <button
                          type="button"
                          onClick={() => {
                            setHistoryTarget(null);
                            onOpenEvent(event.id);
                          }}
                          className="px-3 py-1.5 rounded-lg bg-[#F3F4F6] hover:bg-[#16A34A] hover:text-white text-xs font-semibold shrink-0"
                        >
                          Ir al evento
                        </button>
                      </div>
                    );
                  })}
                </div>
              )}
            </div>
          </div>
        </div>
      )}

      {/* Modal Eliminar Persona */}
      {deleteTarget && (
        <div
          className="fixed inset-0 z-50 bg-black/50 backdrop-blur-xs flex items-center justify-center p-4"
          role="dialog"
          aria-modal="true"
        >
          <div className="bg-white w-full max-w-md rounded-2xl border border-gray-200 p-5 space-y-4">
            <h3 className="text-lg font-bold text-red-700">Eliminar del directorio</h3>
            <p className="text-sm text-gray-600">
              ¿Deseas eliminar a <strong>{deleteTarget.fullName}</strong>? También se eliminarán sus registros de participación asociados en los eventos.
            </p>
            <div className="flex justify-end gap-2.5">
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
                Eliminar registro
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
};
