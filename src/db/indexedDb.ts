import {
  AppSettings,
  AttendanceEvent,
  AttendanceHistoryEntry,
  AttendanceRecord,
  Person,
} from '../types/attendance';

const DB_NAME = 'control_asistencia_local_db';
const DB_VERSION = 1;

export const DEFAULT_SETTINGS: AppSettings = {
  id: 'app_settings',
  commercialName: 'Control de Asistencia',
  organizationName: 'Mi Organización',
  logoDataUrl: null,
  updatedAt: new Date().toISOString(),
};

let dbPromise: Promise<IDBDatabase> | null = null;

export function openDatabase(): Promise<IDBDatabase> {
  if (dbPromise) return dbPromise;

  dbPromise = new Promise((resolve, reject) => {
    const request = indexedDB.open(DB_NAME, DB_VERSION);

    request.onupgradeneeded = () => {
      const db = request.result;

      if (!db.objectStoreNames.contains('events')) {
        const eventsStore = db.createObjectStore('events', { keyPath: 'id' });
        eventsStore.createIndex('by_date', 'date', { unique: false });
      }

      if (!db.objectStoreNames.contains('people')) {
        const peopleStore = db.createObjectStore('people', { keyPath: 'id' });
        peopleStore.createIndex('by_normalized_name', 'normalizedName', { unique: true });
      }

      if (!db.objectStoreNames.contains('attendances')) {
        const attStore = db.createObjectStore('attendances', { keyPath: 'id' });
        attStore.createIndex('by_event', 'eventId', { unique: false });
        attStore.createIndex('by_person', 'personId', { unique: false });
      }

      if (!db.objectStoreNames.contains('history')) {
        const histStore = db.createObjectStore('history', { keyPath: 'id' });
        histStore.createIndex('by_event', 'eventId', { unique: false });
        histStore.createIndex('by_attendance', 'attendanceId', { unique: false });
      }

      if (!db.objectStoreNames.contains('settings')) {
        db.createObjectStore('settings', { keyPath: 'id' });
      }
    };

    request.onsuccess = () => resolve(request.result);
    request.onerror = () => reject(request.error ?? new Error('No se pudo abrir la base de datos local'));
  });

  return dbPromise;
}

function reqToPromise<T>(req: IDBRequest<T>): Promise<T> {
  return new Promise((resolve, reject) => {
    req.onsuccess = () => resolve(req.result);
    req.onerror = () => reject(req.error ?? new Error('Error en operación local'));
  });
}

function txDone(tx: IDBTransaction): Promise<void> {
  return new Promise((resolve, reject) => {
    tx.oncomplete = () => resolve();
    tx.onerror = () => reject(tx.error ?? new Error('Error en transacción local'));
    tx.onabort = () => reject(tx.error ?? new Error('Transacción abortada'));
  });
}

export async function loadAllLocalData(): Promise<{
  events: AttendanceEvent[];
  people: Person[];
  attendances: AttendanceRecord[];
  history: AttendanceHistoryEntry[];
  settings: AppSettings;
}> {
  const db = await openDatabase();
  const tx = db.transaction(['events', 'people', 'attendances', 'history', 'settings'], 'readonly');

  const [events, people, attendances, history, settingsRecord] = await Promise.all([
    reqToPromise<AttendanceEvent[]>(tx.objectStore('events').getAll()),
    reqToPromise<Person[]>(tx.objectStore('people').getAll()),
    reqToPromise<AttendanceRecord[]>(tx.objectStore('attendances').getAll()),
    reqToPromise<AttendanceHistoryEntry[]>(tx.objectStore('history').getAll()),
    reqToPromise<AppSettings | undefined>(tx.objectStore('settings').get('app_settings')),
  ]);

  await txDone(tx);

  return {
    events,
    people,
    attendances,
    history,
    settings: settingsRecord ?? DEFAULT_SETTINGS,
  };
}

export async function putEvent(event: AttendanceEvent): Promise<void> {
  const db = await openDatabase();
  const tx = db.transaction('events', 'readwrite');
  tx.objectStore('events').put(event);
  await txDone(tx);
}

export async function saveEventWithAttendances(
  event: AttendanceEvent,
  attendances: AttendanceRecord[],
  historyEntries: AttendanceHistoryEntry[]
): Promise<void> {
  const db = await openDatabase();
  const tx = db.transaction(['events', 'attendances', 'history'], 'readwrite');
  tx.objectStore('events').put(event);
  const attStore = tx.objectStore('attendances');
  for (const att of attendances) {
    attStore.put(att);
  }
  const histStore = tx.objectStore('history');
  for (const h of historyEntries) {
    histStore.put(h);
  }
  await txDone(tx);
}

export async function deleteEventCascade(eventId: string): Promise<void> {
  const db = await openDatabase();
  const tx = db.transaction(['events', 'attendances', 'history'], 'readwrite');
  tx.objectStore('events').delete(eventId);

  const attStore = tx.objectStore('attendances');
  const allAtt = await reqToPromise<AttendanceRecord[]>(attStore.getAll());
  for (const att of allAtt) {
    if (att.eventId === eventId) attStore.delete(att.id);
  }

  const histStore = tx.objectStore('history');
  const allHist = await reqToPromise<AttendanceHistoryEntry[]>(histStore.getAll());
  for (const h of allHist) {
    if (h.eventId === eventId) histStore.delete(h.id);
  }

  await txDone(tx);
}

export async function putPerson(person: Person): Promise<void> {
  const db = await openDatabase();
  const tx = db.transaction('people', 'readwrite');
  tx.objectStore('people').put(person);
  await txDone(tx);
}

export async function deletePersonCascade(personId: string): Promise<void> {
  const db = await openDatabase();
  const tx = db.transaction(['people', 'attendances', 'history'], 'readwrite');
  tx.objectStore('people').delete(personId);

  const attStore = tx.objectStore('attendances');
  const allAtt = await reqToPromise<AttendanceRecord[]>(attStore.getAll());
  for (const att of allAtt) {
    if (att.personId === personId) attStore.delete(att.id);
  }

  const histStore = tx.objectStore('history');
  const allHist = await reqToPromise<AttendanceHistoryEntry[]>(histStore.getAll());
  for (const h of allHist) {
    if (h.personId === personId) histStore.delete(h.id);
  }

  await txDone(tx);
}

export async function saveAttendanceChange(
  record: AttendanceRecord,
  historyEntry: AttendanceHistoryEntry
): Promise<void> {
  const db = await openDatabase();
  const tx = db.transaction(['attendances', 'history'], 'readwrite');
  tx.objectStore('attendances').put(record);
  tx.objectStore('history').put(historyEntry);
  await txDone(tx);
}

export async function removeParticipantFromEvent(attendanceId: string): Promise<void> {
  const db = await openDatabase();
  const tx = db.transaction(['attendances', 'history'], 'readwrite');
  tx.objectStore('attendances').delete(attendanceId);

  const histStore = tx.objectStore('history');
  const allHist = await reqToPromise<AttendanceHistoryEntry[]>(histStore.getAll());
  for (const h of allHist) {
    if (h.attendanceId === attendanceId) histStore.delete(h.id);
  }

  await txDone(tx);
}

export async function putSettings(settings: AppSettings): Promise<void> {
  const db = await openDatabase();
  const tx = db.transaction('settings', 'readwrite');
  tx.objectStore('settings').put(settings);
  await txDone(tx);
}

export async function replaceAllLocalData(data: {
  events: AttendanceEvent[];
  people: Person[];
  attendances: AttendanceRecord[];
  history: AttendanceHistoryEntry[];
  settings: AppSettings;
}): Promise<void> {
  const db = await openDatabase();
  const tx = db.transaction(['events', 'people', 'attendances', 'history', 'settings'], 'readwrite');

  const eventsStore = tx.objectStore('events');
  const peopleStore = tx.objectStore('people');
  const attStore = tx.objectStore('attendances');
  const histStore = tx.objectStore('history');
  const settingsStore = tx.objectStore('settings');

  eventsStore.clear();
  peopleStore.clear();
  attStore.clear();
  histStore.clear();
  settingsStore.clear();

  for (const ev of data.events) eventsStore.put(ev);
  for (const p of data.people) peopleStore.put(p);
  for (const a of data.attendances) attStore.put(a);
  for (const h of data.history) histStore.put(h);
  settingsStore.put(data.settings);

  await txDone(tx);
}
