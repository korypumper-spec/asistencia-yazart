import React, { useCallback, useEffect, useMemo, useState } from 'react';
import { AlertTriangle, X } from 'lucide-react';
import { Person } from '../types/attendance';
import { detectDuplicatePerson } from '../utils/attendanceLogic';
import { ConfirmDialog } from './ConfirmDialog';

interface PersonFormModalProps {
  open: boolean;
  initialPerson?: Person | null;
  existingPeople: Person[];
  backAttemptId?: number;
  onClose: () => void;
  onSubmit: (values: {
    fullName: string;
    employeeNumber: string;
    phone: string;
    department: string;
    notes: string;
  }) => Promise<{ ok: boolean; error?: string }>;
}

export const PersonFormModal: React.FC<PersonFormModalProps> = ({
  open,
  initialPerson,
  existingPeople,
  backAttemptId = 0,
  onClose,
  onSubmit,
}) => {
  const [fullName, setFullName] = useState('');
  const [employeeNumber, setEmployeeNumber] = useState('');
  const [phone, setPhone] = useState('');
  const [department, setDepartment] = useState('');
  const [notes, setNotes] = useState('');
  const [error, setError] = useState('');
  const [submitting, setSubmitting] = useState(false);
  const [discardConfirmOpen, setDiscardConfirmOpen] = useState(false);

  const baseline = useMemo(() => {
    if (initialPerson) {
      return {
        fullName: initialPerson.fullName,
        employeeNumber: initialPerson.employeeNumber,
        phone: initialPerson.phone,
        department: initialPerson.department,
        notes: initialPerson.notes,
      };
    }
    return {
      fullName: '',
      employeeNumber: '',
      phone: '',
      department: '',
      notes: '',
    };
  }, [initialPerson]);

  useEffect(() => {
    if (!open) return;
    setError('');
    setDiscardConfirmOpen(false);
    setFullName(baseline.fullName);
    setEmployeeNumber(baseline.employeeNumber);
    setPhone(baseline.phone);
    setDepartment(baseline.department);
    setNotes(baseline.notes);
  }, [baseline, open]);

  const isDirty =
    fullName !== baseline.fullName ||
    employeeNumber !== baseline.employeeNumber ||
    phone !== baseline.phone ||
    department !== baseline.department ||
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

  const liveDuplicate = useMemo(() => {
    if (!fullName.trim() && !employeeNumber.trim()) return { isDuplicate: false };
    return detectDuplicatePerson(
      { fullName, employeeNumber },
      existingPeople,
      initialPerson?.id
    );
  }, [employeeNumber, existingPeople, fullName, initialPerson?.id]);

  if (!open) return null;

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setError('');
    setSubmitting(true);
    try {
      const res = await onSubmit({
        fullName,
        employeeNumber,
        phone,
        department,
        notes,
      });
      if (!res.ok) {
        setError(res.error || 'No se pudo guardar el registro.');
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
        aria-labelledby="person-modal-title"
      >
        <div className="bg-white w-full sm:max-w-lg rounded-t-3xl sm:rounded-2xl border border-gray-200 max-h-[92vh] flex flex-col overflow-hidden">
          <div className="px-5 py-4 border-b border-gray-200 flex items-center justify-between">
            <h3 id="person-modal-title" className="text-lg font-bold text-[#374151]">
              {initialPerson ? 'Editar persona' : 'Registrar personal'}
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
            {(error || liveDuplicate.isDuplicate) && (
              <div className="p-3 rounded-xl bg-amber-50 border border-amber-200 text-sm text-amber-900 flex items-start gap-2.5">
                <AlertTriangle className="w-4 h-4 text-amber-700 shrink-0 mt-0.5" />
                <span>{error || liveDuplicate.reason}</span>
              </div>
            )}

            <div>
              <label htmlFor="per-name" className="block text-sm font-semibold text-[#374151] mb-1">
                Nombre completo *
              </label>
              <input
                id="per-name"
                type="text"
                required
                value={fullName}
                onChange={(e) => setFullName(e.target.value)}
                placeholder="Ej. Laura Mendoza García"
                className="w-full px-3.5 py-2.5 rounded-xl border border-gray-300 text-sm focus:outline-none focus:ring-2 focus:ring-[#16A34A]"
              />
            </div>

            <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
              <div>
                <label htmlFor="per-emp" className="block text-sm font-semibold text-[#374151] mb-1">
                  Número de empleado (opcional)
                </label>
                <input
                  id="per-emp"
                  type="text"
                  value={employeeNumber}
                  onChange={(e) => setEmployeeNumber(e.target.value)}
                  placeholder="Ej. EMP-1042"
                  className="w-full px-3.5 py-2.5 rounded-xl border border-gray-300 text-sm font-mono focus:outline-none focus:ring-2 focus:ring-[#16A34A]"
                />
              </div>

              <div>
                <label htmlFor="per-phone" className="block text-sm font-semibold text-[#374151] mb-1">
                  Teléfono (opcional)
                </label>
                <input
                  id="per-phone"
                  type="tel"
                  value={phone}
                  onChange={(e) => setPhone(e.target.value)}
                  placeholder="Ej. 55 1234 5678"
                  className="w-full px-3.5 py-2.5 rounded-xl border border-gray-300 text-sm tabular-nums focus:outline-none focus:ring-2 focus:ring-[#16A34A]"
                />
              </div>
            </div>

            <div>
              <label htmlFor="per-dept" className="block text-sm font-semibold text-[#374151] mb-1">
                Departamento o área (opcional)
              </label>
              <input
                id="per-dept"
                type="text"
                value={department}
                onChange={(e) => setDepartment(e.target.value)}
                placeholder="Ej. Operaciones / Recursos Humanos"
                className="w-full px-3.5 py-2.5 rounded-xl border border-gray-300 text-sm focus:outline-none focus:ring-2 focus:ring-[#16A34A]"
              />
            </div>

            <div>
              <label htmlFor="per-notes" className="block text-sm font-semibold text-[#374151] mb-1">
                Observaciones
              </label>
              <textarea
                id="per-notes"
                rows={2}
                value={notes}
                onChange={(e) => setNotes(e.target.value)}
                placeholder="Notas adicionales del colaborador"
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
                disabled={submitting || liveDuplicate.isDuplicate}
                className="px-5 py-2.5 rounded-xl bg-[#16A34A] hover:bg-[#15803D] disabled:opacity-50 text-white text-sm font-semibold min-h-[44px]"
              >
                {submitting ? 'Guardando...' : initialPerson ? 'Guardar cambios' : 'Registrar'}
              </button>
            </div>
          </form>
        </div>
      </div>

      <ConfirmDialog
        open={discardConfirmOpen}
        title="¿Salir sin guardar cambios?"
        message="Tienes datos modificados en el registro de personal. Si sales ahora, se perderán los cambios."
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
