import React, { createContext, useCallback, useContext, useEffect, useMemo, useState } from 'react';
import {
  DEFAULT_SETTINGS,
  deleteEventCascade,
  deletePersonCascade,
  loadAllLocalData,
  putEvent,
  putPerson,
  putSettings,
  removeParticipantFromEvent,
  replaceAllLocalData,
  saveAttendanceChange,
  saveEventWithAttendances,
} from '../db/indexedDb';
import {
  AppSettings,
  AttendanceEvent,
  AttendanceHistoryEntry,
  AttendanceRecord,
  AttendanceStatus,
  BackupPayload,
  BackupRestoreStrategy,
  Person,
} from '../types/attendance';
import {
  applyAttendanceTransition,
  detectDuplicatePerson,
  generateId,
  normalizeEmployeeNumber,
  normalizeText,
  revertLastAttendanceOperation,
} from '../utils/attendanceLogic';
import { mergeOrReplaceFromBackup } from '../services/backupService';

export interface ToastMessage {
  id: string;
  type: 'success' | 'error' | 'info';
  text: string;
}

interface EventInput {
  name: string;
  description: string;
  date: string;
  time: string;
  location: string;
  notes: string;
}

interface PersonInput {
  fullName: string;
  employeeNumber: string;
  phone: string;
  department: string;
  notes: string;
}

interface ActionResult<T = undefined> {
  ok: boolean;
  error?: string;
  data?: T;
}

interface AttendanceContextValue {
  loading: boolean;
  events: AttendanceEvent[];
  people: Person[];
  attendances: AttendanceRecord[];
  history: AttendanceHistoryEntry[];
  settings: AppSettings;
  peopleMap: Map<string, Person>;
  toast: ToastMessage | null;
  dismissToast: () => void;
  notify: (type: ToastMessage['type'], text: string) => void;
  createEvent: (input: EventInput) => Promise<ActionResult<AttendanceEvent>>;
  updateEvent: (eventId: string, input: EventInput) => Promise<ActionResult<AttendanceEvent>>;
  duplicateEvent: (eventId: string, copyParticipants: boolean) => Promise<ActionResult<AttendanceEvent>>;
  deleteEvent: (eventId: string) => Promise<void>;
  createPerson: (input: PersonInput) => Promise<ActionResult<Person>>;
  updatePerson: (personId: string, input: PersonInput) => Promise<ActionResult<Person>>;
  deletePerson: (personId: string) => Promise<void>;
  addPeopleToEvent: (eventId: string, personIds: string[]) => Promise<number>;
  removeAttendanceRecord: (attendanceId: string) => Promise<void>;
  transitionAttendance: (
    attendanceId: string,
    targetStatus: AttendanceStatus,
    actionLabel: string,
    note?: string
  ) => Promise<void>;
  revertAttendance: (attendanceId: string) => Promise<ActionResult>;
  saveSettings: (partial: Partial<Omit<AppSettings, 'id' | 'updatedAt'>>) => Promise<void>;
  executeBackupRestore: (
    payload: BackupPayload,
    strategy: BackupRestoreStrategy
  ) => Promise<ActionResult>;
}

const AttendanceContext = createContext<AttendanceContextValue | null>(null);

export const AttendanceProvider: React.FC<{ children: React.ReactNode }> = ({ children }) => {
  const [loading, setLoading] = useState(true);
  const [events, setEvents] = useState<AttendanceEvent[]>([]);
  const [people, setPeople] = useState<Person[]>([]);
  const [attendances, setAttendances] = useState<AttendanceRecord[]>([]);
  const [history, setHistory] = useState<AttendanceHistoryEntry[]>([]);
  const [settings, setSettings] = useState<AppSettings>(DEFAULT_SETTINGS);
  const [toast, setToast] = useState<ToastMessage | null>(null);

  const notify = useCallback((type: ToastMessage['type'], text: string) => {
    const id = generateId('toast');
    setToast({ id, type, text });
  }, []);

  const dismissToast = useCallback(() => setToast(null), []);

  useEffect(() => {
    if (!toast) return;
    const timer = setTimeout(() => {
      setToast((current) => (current?.id === toast.id ? null : current));
    }, 4500);
    return () => clearTimeout(timer);
  }, [toast]);

  useEffect(() => {
    let active = true;
    loadAllLocalData()
      .then((data) => {
        if (!active) return;
        setEvents(data.events);
        setPeople(data.people);
        setAttendances(data.attendances);
        setHistory(data.history);
        setSettings(data.settings);
      })
      .catch(() => {
        if (!active) return;
        notify('error', 'No se pudo inicializar la base de datos local.');
      })
      .finally(() => {
        if (active) setLoading(false);
      });
    return () => {
      active = false;
    };
  }, [notify]);

  const peopleMap = useMemo(() => {
    const map = new Map<string, Person>();
    for (const p of people) {
      map.set(p.id, p);
    }
    return map;
  }, [people]);

  const createEvent = useCallback(
    async (input: EventInput): Promise<ActionResult<AttendanceEvent>> => {
      if (!input.name.trim()) {
        return { ok: false, error: 'El nombre del evento es obligatorio.' };
      }
      if (!input.date) {
        return { ok: false, error: 'La fecha del evento es obligatoria.' };
      }
      const now = new Date().toISOString();
      const newEvent: AttendanceEvent = {
        id: generateId('evt'),
        name: input.name.trim(),
        description: input.description.trim(),
        date: input.date,
        time: input.time.trim(),
        location: input.location.trim(),
        notes: input.notes.trim(),
        createdAt: now,
        updatedAt: now,
      };
      await putEvent(newEvent);
      setEvents((prev) => [newEvent, ...prev]);
      notify('success', `Evento "${newEvent.name}" guardado.`);
      return { ok: true, data: newEvent };
    },
    [notify]
  );

  const updateEvent = useCallback(
    async (eventId: string, input: EventInput): Promise<ActionResult<AttendanceEvent>> => {
      const existing = events.find((e) => e.id === eventId);
      if (!existing) return { ok: false, error: 'Evento no encontrado.' };
      if (!input.name.trim()) return { ok: false, error: 'El nombre del evento es obligatorio.' };
      if (!input.date) return { ok: false, error: 'La fecha del evento es obligatoria.' };

      const updated: AttendanceEvent = {
        ...existing,
        name: input.name.trim(),
        description: input.description.trim(),
        date: input.date,
        time: input.time.trim(),
        location: input.location.trim(),
        notes: input.notes.trim(),
        updatedAt: new Date().toISOString(),
      };
      await putEvent(updated);
      setEvents((prev) => prev.map((e) => (e.id === eventId ? updated : e)));
      notify('success', `Evento "${updated.name}" actualizado.`);
      return { ok: true, data: updated };
    },
    [events, notify]
  );

  const duplicateEvent = useCallback(
    async (eventId: string, copyParticipants: boolean): Promise<ActionResult<AttendanceEvent>> => {
      const source = events.find((e) => e.id === eventId);
      if (!source) return { ok: false, error: 'Evento origen no encontrado.' };

      const now = new Date().toISOString();
      const newEvent: AttendanceEvent = {
        ...source,
        id: generateId('evt'),
        name: `${source.name} (Copia)`,
        createdAt: now,
        updatedAt: now,
      };

      const newAttendances: AttendanceRecord[] = [];
      const newHistory: AttendanceHistoryEntry[] = [];

      if (copyParticipants) {
        const sourceParticipants = attendances.filter((a) => a.eventId === eventId);
        for (const srcAtt of sourceParticipants) {
          const attId = generateId('att');
          newAttendances.push({
            id: attId,
            eventId: newEvent.id,
            personId: srcAtt.personId,
            status: 'PENDIENTE',
            confirmedAt: null,
            attendedAt: null,
            updatedAt: now,
            notes: srcAtt.notes,
          });
          newHistory.push({
            id: generateId('hist'),
            eventId: newEvent.id,
            personId: srcAtt.personId,
            attendanceId: attId,
            previousStatus: null,
            newStatus: 'PENDIENTE',
            actionLabel: 'Agregado desde evento duplicado',
            timestamp: now,
            note: `Copiado desde ${source.name}`,
          });
        }
      }

      await saveEventWithAttendances(newEvent, newAttendances, newHistory);
      setEvents((prev) => [newEvent, ...prev]);
      if (newAttendances.length > 0) {
        setAttendances((prev) => [...prev, ...newAttendances]);
        setHistory((prev) => [...prev, ...newHistory]);
      }
      notify('success', `Evento duplicado como "${newEvent.name}".`);
      return { ok: true, data: newEvent };
    },
    [attendances, events, notify]
  );

  const deleteEvent = useCallback(
    async (eventId: string) => {
      await deleteEventCascade(eventId);
      setEvents((prev) => prev.filter((e) => e.id !== eventId));
      setAttendances((prev) => prev.filter((a) => a.eventId !== eventId));
      setHistory((prev) => prev.filter((h) => h.eventId !== eventId));
      notify('info', 'Evento eliminado junto con su lista e historial.');
    },
    [notify]
  );

  const createPerson = useCallback(
    async (input: PersonInput): Promise<ActionResult<Person>> => {
      const fullName = input.fullName.trim().replace(/\s+/g, ' ');
      if (!fullName) {
        return { ok: false, error: 'El nombre completo es obligatorio.' };
      }

      const dup = detectDuplicatePerson(
        { fullName, employeeNumber: input.employeeNumber },
        people
      );
      if (dup.isDuplicate) {
        return { ok: false, error: dup.reason };
      }

      const now = new Date().toISOString();
      const newPerson: Person = {
        id: generateId('per'),
        fullName,
        normalizedName: normalizeText(fullName),
        employeeNumber: normalizeEmployeeNumber(input.employeeNumber),
        phone: input.phone.trim(),
        department: input.department.trim(),
        notes: input.notes.trim(),
        createdAt: now,
        updatedAt: now,
      };

      await putPerson(newPerson);
      setPeople((prev) => [...prev, newPerson]);
      notify('success', `"${newPerson.fullName}" registrado en el directorio.`);
      return { ok: true, data: newPerson };
    },
    [notify, people]
  );

  const updatePerson = useCallback(
    async (personId: string, input: PersonInput): Promise<ActionResult<Person>> => {
      const existing = people.find((p) => p.id === personId);
      if (!existing) return { ok: false, error: 'Registro no encontrado.' };

      const fullName = input.fullName.trim().replace(/\s+/g, ' ');
      if (!fullName) return { ok: false, error: 'El nombre completo es obligatorio.' };

      const dup = detectDuplicatePerson(
        { fullName, employeeNumber: input.employeeNumber },
        people,
        personId
      );
      if (dup.isDuplicate) {
        return { ok: false, error: dup.reason };
      }

      const updated: Person = {
        ...existing,
        fullName,
        normalizedName: normalizeText(fullName),
        employeeNumber: normalizeEmployeeNumber(input.employeeNumber),
        phone: input.phone.trim(),
        department: input.department.trim(),
        notes: input.notes.trim(),
        updatedAt: new Date().toISOString(),
      };

      await putPerson(updated);
      setPeople((prev) => prev.map((p) => (p.id === personId ? updated : p)));
      notify('success', `Datos de "${updated.fullName}" actualizados.`);
      return { ok: true, data: updated };
    },
    [notify, people]
  );

  const deletePerson = useCallback(
    async (personId: string) => {
      await deletePersonCascade(personId);
      setPeople((prev) => prev.filter((p) => p.id !== personId));
      setAttendances((prev) => prev.filter((a) => a.personId !== personId));
      setHistory((prev) => prev.filter((h) => h.personId !== personId));
      notify('info', 'Persona eliminada del directorio.');
    },
    [notify]
  );

  const addPeopleToEvent = useCallback(
    async (eventId: string, personIds: string[]): Promise<number> => {
      const targetEvent = events.find((e) => e.id === eventId);
      if (!targetEvent) return 0;

      const existingIds = new Set(
        attendances.filter((a) => a.eventId === eventId).map((a) => a.personId)
      );

      const now = new Date().toISOString();
      const newAttendances: AttendanceRecord[] = [];
      const newHistory: AttendanceHistoryEntry[] = [];

      for (const pid of personIds) {
        if (existingIds.has(pid)) continue;
        const attId = generateId('att');
        newAttendances.push({
          id: attId,
          eventId,
          personId: pid,
          status: 'PENDIENTE',
          confirmedAt: null,
          attendedAt: null,
          updatedAt: now,
          notes: '',
        });
        newHistory.push({
          id: generateId('hist'),
          eventId,
          personId: pid,
          attendanceId: attId,
          previousStatus: null,
          newStatus: 'PENDIENTE',
          actionLabel: 'Inscripción al evento',
          timestamp: now,
          note: '',
        });
      }

      if (newAttendances.length > 0) {
        await saveEventWithAttendances(targetEvent, newAttendances, newHistory);
        setAttendances((prev) => [...prev, ...newAttendances]);
        setHistory((prev) => [...prev, ...newHistory]);
        notify(
          'success',
          `${newAttendances.length} participante${newAttendances.length === 1 ? '' : 's'} agregado${newAttendances.length === 1 ? '' : 's'}.`
        );
      }

      return newAttendances.length;
    },
    [attendances, events, notify]
  );

  const removeAttendanceRecord = useCallback(
    async (attendanceId: string) => {
      await removeParticipantFromEvent(attendanceId);
      setAttendances((prev) => prev.filter((a) => a.id !== attendanceId));
      setHistory((prev) => prev.filter((h) => h.attendanceId !== attendanceId));
      notify('info', 'Participante retirado de la lista de este evento.');
    },
    [notify]
  );

  const transitionAttendance = useCallback(
    async (
      attendanceId: string,
      targetStatus: AttendanceStatus,
      actionLabel: string,
      note = ''
    ) => {
      const current = attendances.find((a) => a.id === attendanceId);
      if (!current) return;

      const { updatedRecord, historyEntry } = applyAttendanceTransition(
        current,
        targetStatus,
        actionLabel,
        note
      );

      await saveAttendanceChange(updatedRecord, historyEntry);
      setAttendances((prev) =>
        prev.map((a) => (a.id === attendanceId ? updatedRecord : a))
      );
      setHistory((prev) => [...prev, historyEntry]);
    },
    [attendances]
  );

  const revertAttendance = useCallback(
    async (attendanceId: string): Promise<ActionResult> => {
      const current = attendances.find((a) => a.id === attendanceId);
      if (!current) return { ok: false, error: 'Registro no encontrado.' };

      const recordHist = history.filter((h) => h.attendanceId === attendanceId);
      const reverted = revertLastAttendanceOperation(current, recordHist);
      if (!reverted) {
        return {
          ok: false,
          error: 'No hay una operación previa para revertir.',
        };
      }

      await saveAttendanceChange(reverted.updatedRecord, reverted.historyEntry);
      setAttendances((prev) =>
        prev.map((a) => (a.id === attendanceId ? reverted.updatedRecord : a))
      );
      setHistory((prev) => [...prev, reverted.historyEntry]);
      notify('info', 'Última operación revertida correctamente.');
      return { ok: true };
    },
    [attendances, history, notify]
  );

  const saveSettings = useCallback(
    async (partial: Partial<Omit<AppSettings, 'id' | 'updatedAt'>>) => {
      const updated: AppSettings = {
        ...settings,
        ...partial,
        id: 'app_settings',
        updatedAt: new Date().toISOString(),
      };
      await putSettings(updated);
      setSettings(updated);
      notify('success', 'Configuración guardada localmente.');
    },
    [notify, settings]
  );

  const executeBackupRestore = useCallback(
    async (
      payload: BackupPayload,
      strategy: BackupRestoreStrategy
    ): Promise<ActionResult> => {
      try {
        const merged = mergeOrReplaceFromBackup(
          { events, people, attendances, history, settings },
          payload,
          strategy
        );
        await replaceAllLocalData(merged);
        setEvents(merged.events);
        setPeople(merged.people);
        setAttendances(merged.attendances);
        setHistory(merged.history);
        setSettings(merged.settings);
        notify('success', 'Respaldo restaurado de forma transaccional y segura.');
        return { ok: true };
      } catch (err) {
        const message =
          err instanceof Error ? err.message : 'Error al restaurar el respaldo.';
        notify('error', message);
        return { ok: false, error: message };
      }
    },
    [attendances, events, history, notify, people, settings]
  );

  const value: AttendanceContextValue = {
    loading,
    events,
    people,
    attendances,
    history,
    settings,
    peopleMap,
    toast,
    dismissToast,
    notify,
    createEvent,
    updateEvent,
    duplicateEvent,
    deleteEvent,
    createPerson,
    updatePerson,
    deletePerson,
    addPeopleToEvent,
    removeAttendanceRecord,
    transitionAttendance,
    revertAttendance,
    saveSettings,
    executeBackupRestore,
  };

  return (
    <AttendanceContext.Provider value={value}>{children}</AttendanceContext.Provider>
  );
};

export function useAttendance(): AttendanceContextValue {
  const ctx = useContext(AttendanceContext);
  if (!ctx) {
    throw new Error('useAttendance debe usarse dentro de AttendanceProvider');
  }
  return ctx;
}
