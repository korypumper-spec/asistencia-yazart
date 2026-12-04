import React, { useEffect, useRef, useState } from 'react';
import {
  AlertTriangle,
  Archive,
  CheckCircle2,
  Code2,
  Download,
  Image as ImageIcon,
  Share2,
  Smartphone,
  Trash2,
  Upload,
} from 'lucide-react';
import { useAttendance } from '../context/AttendanceContext';
import {
  BackupInspectionResult,
  BackupRestoreStrategy,
} from '../types/attendance';
import { formatSpanishDateTime } from '../utils/attendanceLogic';
import { createFullBackupZip, inspectBackupZip } from '../services/backupService';
import { downloadBlob } from '../services/excelExport';
import { shareFileOrFallback } from '../services/shareService';
import {
  bundleAndroidProjectZip,
  getAndroidProjectFileList,
} from '../services/androidProjectBundler';
import { DEFAULT_EMBLEM_URL } from '../constants/branding';

export const ConfiguracionView: React.FC = () => {
  const {
    events,
    people,
    attendances,
    history,
    settings,
    notify,
    saveSettings,
    executeBackupRestore,
  } = useAttendance();

  const [commercialName, setCommercialName] = useState(settings.commercialName);
  const [organizationName, setOrganizationName] = useState(settings.organizationName);
  const [logoDataUrl, setLogoDataUrl] = useState<string | null>(settings.logoDataUrl);

  const [inspection, setInspection] = useState<BackupInspectionResult | null>(null);
  const [restoreStrategy, setRestoreStrategy] =
    useState<BackupRestoreStrategy>('merge_skip_duplicates');
  const [restoring, setRestoring] = useState(false);

  const logoInputRef = useRef<HTMLInputElement>(null);
  const backupInputRef = useRef<HTMLInputElement>(null);

  const androidFiles = getAndroidProjectFileList();

  useEffect(() => {
    setCommercialName(settings.commercialName);
    setOrganizationName(settings.organizationName);
    setLogoDataUrl(settings.logoDataUrl);
  }, [settings]);

  const handleSaveIdentity = async (e: React.FormEvent) => {
    e.preventDefault();
    await saveSettings({
      commercialName: commercialName.trim() || 'Control de Asistencia',
      organizationName: organizationName.trim() || 'Mi Organización',
      logoDataUrl,
    });
  };

  const handleLogoFileChange = (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (!file) return;
    if (!file.type.startsWith('image/')) {
      notify('error', 'Selecciona una imagen válida (PNG, JPG o WEBP).');
      return;
    }
    const reader = new FileReader();
    reader.onload = () => {
      if (typeof reader.result === 'string') {
        setLogoDataUrl(reader.result);
      }
    };
    reader.readAsDataURL(file);
  };

  const handleExportBackup = async () => {
    const result = await createFullBackupZip({
      events,
      people,
      attendances,
      history,
      settings,
    });
    downloadBlob(result.blob, result.filename);
    notify('success', `Respaldo completo "${result.filename}" exportado.`);
  };

  const handleShareBackup = async () => {
    const result = await createFullBackupZip({
      events,
      people,
      attendances,
      history,
      settings,
    });
    const shareRes = await shareFileOrFallback({
      blob: result.blob,
      filename: result.filename,
      mimeType: 'application/zip',
      title: 'Respaldo Control de Asistencia',
      text: `Respaldo completo (${events.length} eventos, ${people.length} personas, ${attendances.length} registros).`,
    });
    notify('info', shareRes.message);
  };

  const handleSelectBackupZip = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (!file) return;
    const result = await inspectBackupZip(file, events, people);
    setInspection(result);
    e.target.value = '';
  };

  const handleConfirmRestore = async () => {
    if (!inspection?.validIntegrity || !inspection.payload) return;
    setRestoring(true);
    try {
      const res = await executeBackupRestore(inspection.payload, restoreStrategy);
      if (res.ok) {
        setInspection(null);
      }
    } finally {
      setRestoring(false);
    }
  };

  const handleDownloadAndroidProject = async () => {
    const zipResult = await bundleAndroidProjectZip();
    downloadBlob(zipResult.blob, zipResult.filename);
    notify('success', 'Proyecto Android Kotlin descargado en formato ZIP.');
  };

  return (
    <div className="space-y-6">
      {/* Identidad visual editable */}
      <section className="bg-white border border-gray-200 rounded-2xl p-5 md:p-6 space-y-5">
        <div>
          <h2 className="text-xl font-bold text-[#374151]">
            Configuración e identidad comercial
          </h2>
          <p className="text-xs text-gray-500 mt-0.5">
            Personaliza el nombre comercial, organización y logotipo que aparecen en la aplicación y en los reportes PDF/Excel.
          </p>
        </div>

        <form onSubmit={handleSaveIdentity} className="space-y-4">
          <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
            <div>
              <label
                htmlFor="cfg-commercial"
                className="block text-sm font-semibold text-[#374151] mb-1"
              >
                Nombre comercial de la aplicación
              </label>
              <input
                id="cfg-commercial"
                type="text"
                value={commercialName}
                onChange={(e) => setCommercialName(e.target.value)}
                className="w-full px-3.5 py-2.5 rounded-xl border border-gray-300 text-sm focus:outline-none focus:ring-2 focus:ring-[#16A34A]"
              />
            </div>

            <div>
              <label
                htmlFor="cfg-org"
                className="block text-sm font-semibold text-[#374151] mb-1"
              >
                Nombre de la organización
              </label>
              <input
                id="cfg-org"
                type="text"
                value={organizationName}
                onChange={(e) => setOrganizationName(e.target.value)}
                className="w-full px-3.5 py-2.5 rounded-xl border border-gray-300 text-sm focus:outline-none focus:ring-2 focus:ring-[#16A34A]"
              />
            </div>
          </div>

          <div className="flex flex-col sm:flex-row sm:items-center gap-4 p-4 rounded-xl bg-[#F3F4F6]">
            <img
              src={logoDataUrl || DEFAULT_EMBLEM_URL}
              alt="Logotipo actual"
              referrerPolicy="no-referrer"
              className="h-16 w-16 rounded-full object-cover border border-amber-500/40 bg-black shrink-0"
            />

            <div className="space-y-2 flex-1">
              <p className="text-sm font-semibold text-[#374151]">Logotipo editable</p>
              <p className="text-xs text-gray-500">
                Se almacena localmente en el dispositivo para incluirlo automáticamente en tus reportes PDF.
              </p>
              <div className="flex flex-wrap gap-2">
                <input
                  ref={logoInputRef}
                  type="file"
                  accept="image/png,image/jpeg,image/webp"
                  onChange={handleLogoFileChange}
                  className="hidden"
                />
                <button
                  type="button"
                  onClick={() => logoInputRef.current?.click()}
                  className="inline-flex items-center gap-1.5 px-3.5 py-2 rounded-xl bg-white border border-gray-300 hover:bg-gray-50 text-xs font-semibold text-[#374151] min-h-[40px]"
                >
                  <ImageIcon className="w-4 h-4" />
                  <span>Seleccionar imagen</span>
                </button>
                {logoDataUrl && (
                  <button
                    type="button"
                    onClick={() => setLogoDataUrl(null)}
                    className="inline-flex items-center gap-1.5 px-3.5 py-2 rounded-xl bg-white border border-red-200 hover:bg-red-50 text-xs font-semibold text-red-700 min-h-[40px]"
                  >
                    <Trash2 className="w-4 h-4" />
                    <span>Quitar logotipo</span>
                  </button>
                )}
              </div>
            </div>
          </div>

          <div className="flex justify-end">
            <button
              type="submit"
              className="px-5 py-2.5 rounded-xl bg-[#16A34A] hover:bg-[#15803D] text-white text-sm font-semibold min-h-[44px]"
            >
              Guardar identidad visual
            </button>
          </div>
        </form>
      </section>

      {/* Respaldos e importación + Recuperación entre dispositivos */}
      <section className="bg-white border border-gray-200 rounded-2xl p-5 md:p-6 space-y-5">
        <div className="flex items-start justify-between gap-4">
          <div>
            <h3 className="text-lg font-bold text-[#374151]">
              Respaldos ZIP y traslado a otro dispositivo
            </h3>
            <p className="text-xs text-gray-500 mt-0.5">
              Exporta e importa toda la información (eventos, directorio de personal, listas de asistencia, estados, estadísticas e historial) sin Internet ni nube.
            </p>
          </div>
          <Archive className="w-6 h-6 text-[#16A34A] shrink-0" />
        </div>

        <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
          <div className="p-4 rounded-xl border border-gray-200 space-y-3">
            <p className="text-sm font-bold text-[#374151]">
              1. Exportar respaldo completo (.zip)
            </p>
            <p className="text-xs text-gray-600">
              Genera un archivo ZIP con datos JSON y firma de integridad SHA-256 ({events.length} eventos · {people.length} personas · {attendances.length} registros).
            </p>
            <div className="flex flex-wrap gap-2">
              <button
                type="button"
                onClick={handleExportBackup}
                className="inline-flex items-center gap-2 px-4 py-2.5 rounded-xl bg-[#16A34A] hover:bg-[#15803D] text-white text-xs font-semibold min-h-[44px]"
              >
                <Download className="w-4 h-4" />
                <span>EXPORTAR RESPALDO COMPLETO</span>
              </button>
              <button
                type="button"
                onClick={handleShareBackup}
                className="inline-flex items-center gap-2 px-3.5 py-2.5 rounded-xl bg-[#F3F4F6] hover:bg-gray-200 text-[#374151] text-xs font-semibold min-h-[44px]"
              >
                <Share2 className="w-4 h-4" />
                <span>Compartir ZIP</span>
              </button>
            </div>
          </div>

          <div className="p-4 rounded-xl border border-gray-200 space-y-3">
            <p className="text-sm font-bold text-[#374151]">
              2. Importar y restaurar respaldo (.zip)
            </p>
            <p className="text-xs text-gray-600">
              Valida integridad, detecta duplicados y muestra un resumen detallado antes de confirmar cualquier cambio en la base local.
            </p>
            <input
              ref={backupInputRef}
              type="file"
              accept=".zip,application/zip"
              onChange={handleSelectBackupZip}
              className="hidden"
            />
            <button
              type="button"
              onClick={() => backupInputRef.current?.click()}
              className="inline-flex items-center gap-2 px-4 py-2.5 rounded-xl bg-[#15803D] hover:bg-[#16A34A] text-white text-xs font-semibold min-h-[44px]"
            >
              <Upload className="w-4 h-4" />
              <span>IMPORTAR RESPALDO (.zip)</span>
            </button>
          </div>
        </div>

        {/* Vista previa y validación transaccional del archivo ZIP seleccionado */}
        {inspection && (
          <div className="p-5 rounded-2xl border border-gray-300 bg-[#F9FAFB] space-y-4">
            {!inspection.validIntegrity ? (
              <div className="flex items-start gap-3 text-red-700">
                <AlertTriangle className="w-5 h-5 shrink-0 mt-0.5" />
                <div>
                  <p className="text-sm font-bold">Archivo de respaldo inválido</p>
                  <p className="text-xs mt-1">{inspection.errorMessage}</p>
                </div>
              </div>
            ) : (
              inspection.summary && (
                <>
                  <div className="flex items-start gap-3 text-[#15803D]">
                    <CheckCircle2 className="w-5 h-5 shrink-0 mt-0.5" />
                    <div>
                      <p className="text-sm font-bold">
                        Integridad SHA-256 verificada correctamente
                      </p>
                      <p className="text-xs text-gray-600 mt-0.5 tabular-nums">
                        Origen: {inspection.summary.deviceLabel} · Exportado:{' '}
                        {formatSpanishDateTime(inspection.summary.exportedAt)}
                      </p>
                    </div>
                  </div>

                  <div className="grid grid-cols-2 sm:grid-cols-4 gap-2.5">
                    <div className="p-3 rounded-xl bg-white border border-gray-200">
                      <p className="text-[11px] text-gray-500">Eventos en respaldo</p>
                      <p className="text-base font-bold text-[#374151] tabular-nums">
                        {inspection.summary.totalEvents}
                      </p>
                      <p className="text-[11px] text-gray-500 tabular-nums">
                        {inspection.summary.duplicateEvents} coincidentes
                      </p>
                    </div>
                    <div className="p-3 rounded-xl bg-white border border-gray-200">
                      <p className="text-[11px] text-gray-500">Personal en respaldo</p>
                      <p className="text-base font-bold text-[#374151] tabular-nums">
                        {inspection.summary.totalPeople}
                      </p>
                      <p className="text-[11px] text-gray-500 tabular-nums">
                        {inspection.summary.duplicatePeople} coincidentes
                      </p>
                    </div>
                    <div className="p-3 rounded-xl bg-white border border-gray-200">
                      <p className="text-[11px] text-gray-500">Asistencias</p>
                      <p className="text-base font-bold text-[#374151] tabular-nums">
                        {inspection.summary.totalAttendances}
                      </p>
                    </div>
                    <div className="p-3 rounded-xl bg-white border border-gray-200">
                      <p className="text-[11px] text-gray-500">Movimientos historial</p>
                      <p className="text-base font-bold text-[#374151] tabular-nums">
                        {inspection.summary.totalHistory}
                      </p>
                    </div>
                  </div>

                  <div className="space-y-2">
                    <p className="text-xs font-bold text-[#374151]">
                      Selecciona cómo aplicar la restauración:
                    </p>
                    <label className="flex items-start gap-2.5 p-3 rounded-xl bg-white border border-gray-200 cursor-pointer">
                      <input
                        type="radio"
                        name="restoreStrategy"
                        checked={restoreStrategy === 'merge_skip_duplicates'}
                        onChange={() => setRestoreStrategy('merge_skip_duplicates')}
                        className="mt-0.5 accent-[#16A34A]"
                      />
                      <span className="text-xs text-[#374151]">
                        <strong>Combinar sin sobrescribir duplicados</strong> — Agrega únicamente eventos, personal e historiales nuevos conservando intactos los registros actuales.
                      </span>
                    </label>
                    <label className="flex items-start gap-2.5 p-3 rounded-xl bg-white border border-gray-200 cursor-pointer">
                      <input
                        type="radio"
                        name="restoreStrategy"
                        checked={restoreStrategy === 'merge_update'}
                        onChange={() => setRestoreStrategy('merge_update')}
                        className="mt-0.5 accent-[#16A34A]"
                      />
                      <span className="text-xs text-[#374151]">
                        <strong>Combinar y actualizar coincidencias</strong> — Fusiona ambos dispositivos actualizando registros coincidentes con la versión del respaldo.
                      </span>
                    </label>
                    <label className="flex items-start gap-2.5 p-3 rounded-xl bg-white border border-gray-200 cursor-pointer">
                      <input
                        type="radio"
                        name="restoreStrategy"
                        checked={restoreStrategy === 'replace_all'}
                        onChange={() => setRestoreStrategy('replace_all')}
                        className="mt-0.5 accent-[#16A34A]"
                      />
                      <span className="text-xs text-[#374151]">
                        <strong>Restauración completa (Nuevo dispositivo)</strong> — Reemplaza la base local con una réplica exacta del dispositivo origen, conservando todas las relaciones, estadísticas e historial.
                      </span>
                    </label>
                  </div>

                  <div className="flex flex-wrap justify-end gap-2.5 pt-2">
                    <button
                      type="button"
                      onClick={() => setInspection(null)}
                      className="px-4 py-2 rounded-xl bg-white border border-gray-300 text-xs font-semibold text-[#374151] min-h-[40px]"
                    >
                      Cancelar
                    </button>
                    <button
                      type="button"
                      disabled={restoring}
                      onClick={handleConfirmRestore}
                      className="px-4 py-2 rounded-xl bg-[#16A34A] hover:bg-[#15803D] text-white text-xs font-semibold min-h-[40px]"
                    >
                      {restoring ? 'Restaurando...' : 'Confirmar restauración transaccional'}
                    </button>
                  </div>
                </>
              )
            )}
          </div>
        )}

        {/* Procedimiento guiado entre dispositivos */}
        <div className="p-4 rounded-xl bg-[#F3F4F6] space-y-2">
          <div className="flex items-center gap-2">
            <Smartphone className="w-4 h-4 text-[#15803D]" />
            <p className="text-xs font-bold text-[#374151]">
              Procedimiento de recuperación en otro teléfono Android
            </p>
          </div>
          <ol className="text-xs text-gray-600 list-decimal pl-5 space-y-1">
            <li>En el teléfono original selecciona <strong>EXPORTAR RESPALDO COMPLETO</strong> para crear el archivo ZIP.</li>
            <li>Guárdalo en el teléfono o envíalo por WhatsApp, cable USB o Bluetooth al nuevo dispositivo.</li>
            <li>Instala la aplicación en el nuevo dispositivo y abre <strong>Configuración → IMPORTAR RESPALDO</strong>.</li>
            <li>Selecciona el archivo ZIP, verifica la firma SHA-256 y el resumen previo, y confirma la restauración.</li>
          </ol>
        </div>
      </section>

      {/* Código fuente Android nativo (Kotlin + Compose + Room + Gradle + GitHub Actions) */}
      <section className="bg-white border border-gray-200 rounded-2xl p-5 md:p-6 space-y-4">
        <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3">
          <div className="flex items-start gap-3">
            <Code2 className="w-6 h-6 text-[#16A34A] shrink-0 mt-0.5" />
            <div>
              <h3 className="text-lg font-bold text-[#374151]">
                Proyecto Android nativo (Kotlin · Jetpack Compose · Room · Gradle)
              </h3>
              <p className="text-xs text-gray-500 mt-0.5">
                Código fuente completo listo para Android Studio y flujo CI/CD de GitHub Actions para compilar APK de depuración, APK de distribución y AAB de Google Play.
              </p>
            </div>
          </div>

          <button
            type="button"
            onClick={handleDownloadAndroidProject}
            disabled={androidFiles.length === 0}
            className="inline-flex items-center gap-2 px-4 py-2.5 rounded-xl bg-[#16A34A] hover:bg-[#15803D] disabled:opacity-50 text-white text-xs font-semibold min-h-[44px] whitespace-nowrap shrink-0"
          >
            <Download className="w-4 h-4" />
            <span>Descargar Proyecto Android (.zip)</span>
          </button>
        </div>

        {androidFiles.length > 0 && (
          <div className="p-4 rounded-xl bg-[#F3F4F6] border border-gray-200">
            <p className="text-xs font-semibold text-[#374151] mb-2 tabular-nums">
              {androidFiles.length} archivos incluidos en el paquete Android:
            </p>
            <div className="max-h-40 overflow-y-auto text-[11px] font-mono text-gray-600 grid grid-cols-1 md:grid-cols-2 gap-x-4 gap-y-1">
              {androidFiles.map((f) => (
                <div key={f} className="truncate">
                  {f}
                </div>
              ))}
            </div>
          </div>
        )}
      </section>
    </div>
  );
};
