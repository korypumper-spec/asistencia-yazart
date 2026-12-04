import React, { useCallback, useEffect, useMemo, useState } from 'react';
import { X } from 'lucide-react';
import { AttendanceEvent } from '../types/attendance';
import { getTodayLocalDateString } from '../utils/attendanceLogic';
import { ConfirmDialog } from './ConfirmDialog';

interface EventFormModalProps {
  open: boolean;
  initialEvent?: AttendanceEvent | null;
  defaultDate?: string;
  backAttemptId?: number;
  onClose: () => void;
  onSubmit: (values: {
    name: string;
    description: string;
    date: string;
    time: string;
    location: string;
    notes: string;
  }) => Promise<{ ok: boolean; error?: string }>;
}

export const EventFormModal: React.FC<EventFormModalProps> = ({
  open,
  initialEvent,
  defaultDate,
  backAttemptId = 0,
  onClose,
  onSubmit,
}) => {
  const [name, setName] = useState('');
  const [description, setDescription] = useState('');
  const [date, setDate] = useState(getTodayLocalDateString());
  const [time, setTime] = useState('09:00');
  const [location, setLocation] = useState('');
  const [notes, setNotes] = useState('');
  const [error, setError] = useState('');
  const [submitting, setSubmitting] = useState(false);
  const [discardConfirmOpen, setDiscardConfirmOpen] = useState(false);

  const baseline = useMemo(() => {
    if (initialEvent) {
      return {
        name: initialEvent.name,
        description: initialEvent.description,
        date: initialEvent.date,
        time: initialEvent.time,
        location: initialEvent.location,
        notes: initialEvent.notes,
      };
    }
    return {
      name: '',
      description: '',
      date: defaultDate || getTodayLocalDateString(),
      time: '09:00',
      location: '',
      notes: '',
    };
  }, [defaultDate, initialEvent]);

  useEffect(() => {
    if (!open) return;
    setError('');
    setDiscardConfirmOpen(false);
    setName(baseline.name);
    setDescription(baseline.description);
    setDate(baseline.date);
    setTime(baseline.time);
    setLocation(baseline.location);
    setNotes(baseline.notes);
  }, [baseline, open]);

  const isDirty =
    name !== baseline.name ||
    description !== baseline.description ||
    date !== baseline.date ||
    time !== baseline.time ||
    location !== baseline.location ||
    notes !== baseline.notes;

  const attemptClose = useCallback(() => {
    if (isDirty) {
      setDiscardConfirmOpen(true);
    } else {
      onClose();
    }
  }, [isDirty, onClose]);

  useEffect(() => {
    if (!open || backAttemptId === 0) return;
    attemptClose();
  }, [backAttemptId, open, attemptClose]);

  if (!open) return null;

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setError('');
    setSubmitting(true);
    try {
      const res = await onSubmit({
        name,
        description,
        date,
        time,
        location,
        notes,
      });
      if (!res.ok) {
        setError(res.error || 'No se pudo guardar el evento.');
      } else {
        onClose();
      }
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <>
      <div
        className="fixed inset-0 z-50 bg-black/50 backdrop-blur-xs flex items-end sm:items-center justify-center p-0 sm:p-4"
        role="dialog"
        aria-modal="true"
        aria-labelledby="event-modal-title"
      >
        <div className="bg-white w-full sm:max-w-lg rounded-t-3xl sm:rounded-2xl border border-gray-200 max-h-[92vh] flex flex-col overflow-hidden">
          <div className="px-5 py-4 border-b border-gray-200 flex items-center justify-between">
            <h3 id="event-modal-title" className="text-lg font-bold text-[#374151]">
              {initialEvent ? 'Editar evento' : 'Nuevo evento'}
            </h3>
            <button
              type="button"
              onClick={attemptClose}
              aria-label="Cerrar"
              className="p-2 rounded-lg text-gray-500 hover:bg-gray-100 min-h-[44px] min-w-[44px] flex items-center justify-center"
            >
              <X className="w-5 h-5" />
            </button>
          </div>

          <form onSubmit={handleSubmit} className="p-5 space-y-4 overflow-y-auto">
            {error && (
              <div className="p-3 rounded-xl bg-red-50 border border-red-200 text-sm text-red-700 font-medium">
                {error}
              </div>
            )}

            <div>
              <label htmlFor="ev-name" className="block text-sm font-semibold text-[#374151] mb-1">
                Nombre del evento *
              </label>
              <input
                id="ev-name"
                type="text"
                required
                value={name}
                onChange={(e) => setName(e.target.value)}
                placeholder="Ej. Capacitación de Seguridad Industrial"
                className="w-full px-3.5 py-2.5 rounded-xl border border-gray-300 text-sm focus:outline-none focus:ring-2 focus:ring-[#16A34A] focus:border-[#16A34A]"
              />
            </div>

            <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
              <div>
                <label htmlFor="ev-date" className="block text-sm font-semibold text-[#374151] mb-1">
                  Fecha *
                </label>
                <input
                  id="ev-date"
                  type="date"
                  required
                  value={date}
                  onChange={(e) => setDate(e.target.value)}
                  className="w-full px-3.5 py-2.5 rounded-xl border border-gray-300 text-sm tabular-nums focus:outline-none focus:ring-2 focus:ring-[#16A34A]"
                />
              </div>
              <div>
                <label htmlFor="ev-time" className="block text-sm font-semibold text-[#374151] mb-1">
                  Hora
                </label>
                <input
                  id="ev-time"
                  type="time"
                  value={time}
                  onChange={(e) => setTime(e.target.value)}
                  className="w-full px-3.5 py-2.5 rounded-xl border border-gray-300 text-sm tabular-nums focus:outline-none focus:ring-2 focus:ring-[#16A34A]"
                />
              </div>
            </div>

            <div>
              <label htmlFor="ev-location" className="block text-sm font-semibold text-[#374151] mb-1">
                Lugar / Sede
              </label>
              <input
                id="ev-location"
                type="text"
                value={location}
                onChange={(e) => setLocation(e.target.value)}
                placeholder="Ej. Auditorio Principal, Planta Norte"
                className="w-full px-3.5 py-2.5 rounded-xl border border-gray-300 text-sm focus:outline-none focus:ring-2 focus:ring-[#16A34A]"
              />
            </div>

            <div>
              <label htmlFor="ev-desc" className="block text-sm font-semibold text-[#374151] mb-1">
                Descripción
              </label>
              <textarea
                id="ev-desc"
                rows={2}
                value={description}
                onChange={(e) => setDescription(e.target.value)}
                placeholder="Objetivo o agenda breve del evento"
                className="w-full px-3.5 py-2.5 rounded-xl border border-gray-300 text-sm focus:outline-none focus:ring-2 focus:ring-[#16A34A]"
              />
            </div>

            <div>
              <label htmlFor="ev-notes" className="block text-sm font-semibold text-[#374151] mb-1">
                Observaciones
              </label>
              <textarea
                id="ev-notes"
                rows={2}
                value={notes}
                onChange={(e) => setNotes(e.target.value)}
                placeholder="Indicaciones adicionales para el control de acceso"
                className="w-full px-3.5 py-2.5 rounded-xl border border-gray-300 text-sm focus:outline-none focus:ring-2 focus:ring-[#16A34A]"
              />
            </div>

            <div className="pt-2 flex items-center justify-end gap-3 border-t border-gray-100">
              <button
                type="button"
                onClick={attemptClose}
                className="px-4 py-2.5 rounded-xl bg-[#F3F4F6] hover:bg-gray-200 text-sm font-semibold text-[#374151] min-h-[44px]"
              >
                Cancelar
              </button>
              <button
                type="submit"
                disabled={submitting}
                className="px-5 py-2.5 rounded-xl bg-[#16A34A] hover:bg-[#15803D] disabled:opacity-60 text-white text-sm font-semibold min-h-[44px]"
              >
                {submitting ? 'Guardando...' : initialEvent ? 'Guardar cambios' : 'Crear evento'}
              </button>
            </div>
          </form>
        </div>
      </div>

      <ConfirmDialog
        open={discardConfirmOpen}
        title="¿Salir sin guardar cambios?"
        message="Tienes datos modificados en el formulario del evento. Si sales ahora, se perderán los cambios."
        cancelLabel="Seguir editando"
        confirmLabel="Salir sin guardar"
        destructive
        onCancel={() => setDiscardConfirmOpen(false)}
        onConfirm={() => {
          setDiscardConfirmOpen(false);
          onClose();
        }}
      />
    </>
  );
};
