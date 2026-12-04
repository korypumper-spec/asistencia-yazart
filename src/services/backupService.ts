import JSZip from 'jszip';
import {
  AppSettings,
  AttendanceEvent,
  AttendanceHistoryEntry,
  AttendanceRecord,
  BackupInspectionResult,
  BackupPayload,
  BackupRestoreStrategy,
  Person,
} from '../types/attendance';
import { DEFAULT_SETTINGS } from '../db/indexedDb';
import {
  generateId,
  normalizeEmployeeNumber,
  normalizeText,
} from '../utils/attendanceLogic';
import { ExportFileResult } from './excelExport';

const BACKUP_SCHEMA_VERSION = 1;

// Implementación pura de SHA-256 para funcionar 100% offline incluso fuera de contextos HTTPS
function sha256Fallback(ascii: string): string {
  const rightRotate = (value: number, amount: number) =>
    (value >>> amount) | (value << (32 - amount));

  const mathPow = Math.pow;
  const maxWord = mathPow(2, 32);
  let result = '';

  const words: number[] = [];
  const asciiBitLength = ascii.length * 8;

  const hash: number[] = [];
  const k: number[] = [];
  let primeCounter = 0;

  const isComposite: Record<number, boolean> = {};
  for (let candidate = 2; primeCounter < 64; candidate++) {
    if (!isComposite[candidate]) {
      for (let i = 0; i < 313; i += candidate) {
        isComposite[i] = true;
      }
      hash[primeCounter] = (mathPow(candidate, 0.5) * maxWord) | 0;
      k[primeCounter++] = (mathPow(candidate, 1 / 3) * maxWord) | 0;
    }
  }

  ascii += '\x80';
  while ((ascii.length % 64) - 56) ascii += '\x00';
  for (let i = 0; i < ascii.length; i++) {
    const j = ascii.charCodeAt(i);
    words[i >> 2] |= j << (((3 - i) % 4) * 8);
  }
  words[words.length] = (asciiBitLength / maxWord) | 0;
  words[words.length] = asciiBitLength;

  for (let j = 0; j < words.length; ) {
    const w = words.slice(j, (j += 16));
    const oldHash = hash.slice(0);

    for (let i = 0; i < 64; i++) {
      const w15 = w[i - 15];
      const w2 = w[i - 2];

      const a = hash[0];
      const e = hash[4];
      const temp1 =
        hash[7] +
        (rightRotate(e, 6) ^ rightRotate(e, 11) ^ rightRotate(e, 25)) +
        ((e & hash[5]) ^ (~e & hash[6])) +
        k[i] +
        (w[i] =
          i < 16
            ? w[i]
            : (w[i - 16] +
                (rightRotate(w15, 7) ^ rightRotate(w15, 18) ^ (w15 >>> 3)) +
                w[i - 7] +
                (rightRotate(w2, 17) ^ rightRotate(w2, 19) ^ (w2 >>> 10))) |
              0);
      const temp2 =
        (rightRotate(a, 2) ^ rightRotate(a, 13) ^ rightRotate(a, 22)) +
        ((a & hash[1]) ^ (a & hash[2]) ^ (hash[1] & hash[2]));

      hash.unshift((temp1 + temp2) | 0);
      hash.pop();
      hash[4] = (hash[4] + temp1) | 0;
    }

    for (let i = 0; i < 8; i++) {
      hash[i] = (hash[i] + oldHash[i]) | 0;
    }
  }

  for (let i = 0; i < 8; i++) {
    for (let j = 3; j + 1; j--) {
      const b = (hash[i] >> (j * 8)) & 255;
      result += (b < 16 ? '0' : '') + b.toString(16);
    }
  }
  return result;
}

export async function computeSha256Hex(text: string): Promise<string> {
  const bytes = new TextEncoder().encode(text);
  if (typeof crypto !== 'undefined' && crypto.subtle && typeof crypto.subtle.digest === 'function') {
    try {
      const digest = await crypto.subtle.digest('SHA-256', bytes);
      return Array.from(new Uint8Array(digest))
        .map((b) => b.toString(16).padStart(2, '0'))
        .join('');
    } catch {
      // Fallback en entornos sin contexto seguro
    }
  }
  let binary = '';
  for (let i = 0; i < bytes.length; i++) {
    binary += String.fromCharCode(bytes[i]);
  }
  return sha256Fallback(binary);
}

function canonicalBackupBodyString(data: {
  events: AttendanceEvent[];
  people: Person[];
  attendances: AttendanceRecord[];
  history: AttendanceHistoryEntry[];
  settings: AppSettings | null;
}): string {
  return JSON.stringify({
    events: data.events,
    people: data.people,
    attendances: data.attendances,
    history: data.history,
    settings: data.settings,
  });
}

export async function createFullBackupZip(params: {
  events: AttendanceEvent[];
  people: Person[];
  attendances: AttendanceRecord[];
  history: AttendanceHistoryEntry[];
  settings: AppSettings;
  deviceLabel?: string;
}): Promise<ExportFileResult> {
  const { events, people, attendances, history, settings } = params;
  const exportedAt = new Date().toISOString();
  const deviceLabel =
    params.deviceLabel ||
    (typeof navigator !== 'undefined' ? navigator.platform || 'Dispositivo Local' : 'Dispositivo');

  const bodyData = {
    events,
    people,
    attendances,
    history,
    settings,
  };

  const checksumSha256 = await computeSha256Hex(canonicalBackupBodyString(bodyData));

  const manifest: BackupPayload['manifest'] = {
    appName: 'Control de Asistencia',
    schemaVersion: BACKUP_SCHEMA_VERSION,
    exportedAt,
    deviceLabel,
    counts: {
      events: events.length,
      people: people.length,
      attendances: attendances.length,
      history: history.length,
    },
    checksumSha256,
  };

  const zip = new JSZip();
  zip.file('manifest.json', JSON.stringify(manifest, null, 2));
  zip.file('events.json', JSON.stringify(events, null, 2));
  zip.file('people.json', JSON.stringify(people, null, 2));
  zip.file('attendances.json', JSON.stringify(attendances, null, 2));
  zip.file('history.json', JSON.stringify(history, null, 2));
  zip.file('settings.json', JSON.stringify(settings, null, 2));

  const blob = await zip.generateAsync({
    type: 'blob',
    compression: 'DEFLATE',
    compressionOptions: { level: 6 },
  });

  const dateStamp = exportedAt.slice(0, 16).replace(/[:T]/g, '-');
  const filename = `Respaldo_Control_Asistencia_${dateStamp}.zip`;

  return { blob, filename };
}

export async function inspectBackupZip(
  input: Blob | ArrayBuffer | Uint8Array,
  existingEvents: AttendanceEvent[],
  existingPeople: Person[]
): Promise<BackupInspectionResult> {
  try {
    const zip = await JSZip.loadAsync(input);

    const requiredFiles = ['manifest.json', 'events.json', 'people.json', 'attendances.json', 'history.json'];
    for (const fileName of requiredFiles) {
      if (!zip.file(fileName)) {
        return {
          validIntegrity: false,
          errorMessage: `El archivo ZIP no contiene "${fileName}". No corresponde a un respaldo válido.`,
        };
      }
    }

    const manifestRaw = await zip.file('manifest.json')!.async('string');
    const eventsRaw = await zip.file('events.json')!.async('string');
    const peopleRaw = await zip.file('people.json')!.async('string');
    const attendancesRaw = await zip.file('attendances.json')!.async('string');
    const historyRaw = await zip.file('history.json')!.async('string');
    const settingsFile = zip.file('settings.json');
    const settingsRaw = settingsFile ? await settingsFile.async('string') : null;

    const manifest = JSON.parse(manifestRaw) as BackupPayload['manifest'];
    const events = JSON.parse(eventsRaw) as AttendanceEvent[];
    const people = JSON.parse(peopleRaw) as Person[];
    const attendances = JSON.parse(attendancesRaw) as AttendanceRecord[];
    const history = JSON.parse(historyRaw) as AttendanceHistoryEntry[];
    const settings = settingsRaw ? (JSON.parse(settingsRaw) as AppSettings) : null;

    if (!Array.isArray(events) || !Array.isArray(people) || !Array.isArray(attendances) || !Array.isArray(history)) {
      return {
        validIntegrity: false,
        errorMessage: 'La estructura interna de los registros JSON es inválida.',
      };
    }

    const calculatedChecksum = await computeSha256Hex(
      canonicalBackupBodyString({ events, people, attendances, history, settings })
    );

    if (manifest.checksumSha256 !== calculatedChecksum) {
      return {
        validIntegrity: false,
        errorMessage:
          'Falló la validación de integridad SHA-256. El respaldo pudo haber sido alterado o estar dañado.',
      };
    }

    // Detección de duplicados contra la base local
    const existingEventIds = new Set(existingEvents.map((e) => e.id));
    const existingEventSignatures = new Set(
      existingEvents.map((e) => `${normalizeText(e.name)}|${e.date}`)
    );

    let duplicateEvents = 0;
    for (const ev of events) {
      if (
        existingEventIds.has(ev.id) ||
        existingEventSignatures.has(`${normalizeText(ev.name)}|${ev.date}`)
      ) {
        duplicateEvents++;
      }
    }

    const existingPeopleIds = new Set(existingPeople.map((p) => p.id));
    const existingPeopleNames = new Set(existingPeople.map((p) => p.normalizedName));
    const existingEmpNums = new Set(
      existingPeople
        .map((p) => normalizeEmployeeNumber(p.employeeNumber))
        .filter(Boolean)
    );

    let duplicatePeople = 0;
    for (const p of people) {
      const normEmp = normalizeEmployeeNumber(p.employeeNumber);
      if (
        existingPeopleIds.has(p.id) ||
        existingPeopleNames.has(p.normalizedName || normalizeText(p.fullName)) ||
        (normEmp && existingEmpNums.has(normEmp))
      ) {
        duplicatePeople++;
      }
    }

    const payload: BackupPayload = {
      manifest,
      events,
      people,
      attendances,
      history,
      settings,
    };

    return {
      validIntegrity: true,
      payload,
      summary: {
        exportedAt: manifest.exportedAt,
        deviceLabel: manifest.deviceLabel,
        totalEvents: events.length,
        totalPeople: people.length,
        totalAttendances: attendances.length,
        totalHistory: history.length,
        duplicateEvents,
        duplicatePeople,
        newEvents: Math.max(0, events.length - duplicateEvents),
        newPeople: Math.max(0, people.length - duplicatePeople),
      },
    };
  } catch (err) {
    return {
      validIntegrity: false,
      errorMessage:
        err instanceof Error
          ? `No se pudo leer el archivo ZIP: ${err.message}`
          : 'No se pudo procesar el archivo de respaldo.',
    };
  }
}

export function mergeOrReplaceFromBackup(
  existing: {
    events: AttendanceEvent[];
    people: Person[];
    attendances: AttendanceRecord[];
    history: AttendanceHistoryEntry[];
    settings: AppSettings;
  },
  payload: BackupPayload,
  strategy: BackupRestoreStrategy
): {
  events: AttendanceEvent[];
  people: Person[];
  attendances: AttendanceRecord[];
  history: AttendanceHistoryEntry[];
  settings: AppSettings;
} {
  if (strategy === 'replace_all') {
    return {
      events: payload.events,
      people: payload.people.map((p) => ({
        ...p,
        normalizedName: p.normalizedName || normalizeText(p.fullName),
      })),
      attendances: payload.attendances,
      history: payload.history,
      settings: payload.settings ?? existing.settings ?? DEFAULT_SETTINGS,
    };
  }

  // Estrategias transaccionales de fusión preservando relaciones y evitando duplicados
  const peopleById = new Map<string, Person>();
  const personIdRemap = new Map<string, string>();
  const nameToId = new Map<string, string>();
  const empToId = new Map<string, string>();

  for (const p of existing.people) {
    const norm = p.normalizedName || normalizeText(p.fullName);
    peopleById.set(p.id, { ...p, normalizedName: norm });
    nameToId.set(norm, p.id);
    const emp = normalizeEmployeeNumber(p.employeeNumber);
    if (emp) empToId.set(emp, p.id);
  }

  for (const bp of payload.people) {
    const norm = bp.normalizedName || normalizeText(bp.fullName);
    const emp = normalizeEmployeeNumber(bp.employeeNumber);
    const matchedId =
      (peopleById.has(bp.id) ? bp.id : undefined) ||
      (emp ? empToId.get(emp) : undefined) ||
      nameToId.get(norm);

    if (matchedId) {
      personIdRemap.set(bp.id, matchedId);
      if (strategy === 'merge_update') {
        peopleById.set(matchedId, {
          ...bp,
          id: matchedId,
          normalizedName: norm,
        });
      }
    } else {
      peopleById.set(bp.id, { ...bp, normalizedName: norm });
      personIdRemap.set(bp.id, bp.id);
      nameToId.set(norm, bp.id);
      if (emp) empToId.set(emp, bp.id);
    }
  }

  const eventsById = new Map<string, AttendanceEvent>();
  const eventIdRemap = new Map<string, string>();
  const eventSigToId = new Map<string, string>();

  for (const ev of existing.events) {
    eventsById.set(ev.id, ev);
    eventSigToId.set(`${normalizeText(ev.name)}|${ev.date}`, ev.id);
  }

  for (const bev of payload.events) {
    const sig = `${normalizeText(bev.name)}|${bev.date}`;
    const matchedId =
      (eventsById.has(bev.id) ? bev.id : undefined) || eventSigToId.get(sig);

    if (matchedId) {
      eventIdRemap.set(bev.id, matchedId);
      if (strategy === 'merge_update') {
        eventsById.set(matchedId, { ...bev, id: matchedId });
      }
    } else {
      eventsById.set(bev.id, bev);
      eventIdRemap.set(bev.id, bev.id);
      eventSigToId.set(sig, bev.id);
    }
  }

  const attendanceByComposite = new Map<string, AttendanceRecord>();
  const attendanceIdRemap = new Map<string, string>();

  for (const att of existing.attendances) {
    attendanceByComposite.set(`${att.eventId}|${att.personId}`, att);
    attendanceIdRemap.set(att.id, att.id);
  }

  for (const batt of payload.attendances) {
    const targetEventId = eventIdRemap.get(batt.eventId) ?? batt.eventId;
    const targetPersonId = personIdRemap.get(batt.personId) ?? batt.personId;
    const key = `${targetEventId}|${targetPersonId}`;
    const existingAtt = attendanceByComposite.get(key);

    if (existingAtt) {
      attendanceIdRemap.set(batt.id, existingAtt.id);
      if (strategy === 'merge_update') {
        attendanceByComposite.set(key, {
          ...batt,
          id: existingAtt.id,
          eventId: targetEventId,
          personId: targetPersonId,
        });
      }
    } else {
      const newId = attendanceIdRemap.has(batt.id) ? generateId('att') : batt.id;
      attendanceIdRemap.set(batt.id, newId);
      attendanceByComposite.set(key, {
        ...batt,
        id: newId,
        eventId: targetEventId,
        personId: targetPersonId,
      });
    }
  }

  const historyById = new Map<string, AttendanceHistoryEntry>();
  for (const h of existing.history) {
    historyById.set(h.id, h);
  }
  for (const bh of payload.history) {
    const targetEventId = eventIdRemap.get(bh.eventId) ?? bh.eventId;
    const targetPersonId = personIdRemap.get(bh.personId) ?? bh.personId;
    const targetAttId = attendanceIdRemap.get(bh.attendanceId) ?? bh.attendanceId;

    if (!historyById.has(bh.id)) {
      historyById.set(bh.id, {
        ...bh,
        eventId: targetEventId,
        personId: targetPersonId,
        attendanceId: targetAttId,
      });
    }
  }

  return {
    events: Array.from(eventsById.values()),
    people: Array.from(peopleById.values()),
    attendances: Array.from(attendanceByComposite.values()),
    history: Array.from(historyById.values()),
    settings:
      strategy === 'merge_update' && payload.settings
        ? payload.settings
        : existing.settings,
  };
}
