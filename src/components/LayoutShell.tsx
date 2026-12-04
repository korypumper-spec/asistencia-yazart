import React from 'react';
import {
  CalendarDays,
  FileSpreadsheet,
  Home,
  Plus,
  Settings,
  Users,
  X,
} from 'lucide-react';
import { useAttendance } from '../context/AttendanceContext';
import { DEFAULT_EMBLEM_URL } from '../constants/branding';

export type AppTab = 'inicio' | 'eventos' | 'personal' | 'reportes' | 'configuracion';

interface LayoutShellProps {
  activeTab: AppTab;
  onSelectTab: (tab: AppTab) => void;
  onQuickCreateEvent: () => void;
  children: React.ReactNode;
}

const NAV_ITEMS: Array<{
  id: AppTab;
  label: string;
  icon: React.ComponentType<{ className?: string }>;
}> = [
  { id: 'inicio', label: 'Inicio', icon: Home },
  { id: 'eventos', label: 'Eventos', icon: CalendarDays },
  { id: 'personal', label: 'Personal', icon: Users },
  { id: 'reportes', label: 'Reportes', icon: FileSpreadsheet },
  { id: 'configuracion', label: 'Configuración', icon: Settings },
];

export const LayoutShell: React.FC<LayoutShellProps> = ({
  activeTab,
  onSelectTab,
  onQuickCreateEvent,
  children,
}) => {
  const { settings, toast, dismissToast } = useAttendance();
  const emblemSrc = settings.logoDataUrl || DEFAULT_EMBLEM_URL;

  const renderBrandEmblem = (sizeClass = 'h-10 w-10') => (
    <img
      src={emblemSrc}
      alt={settings.organizationName}
      referrerPolicy="no-referrer"
      className={`${sizeClass} rounded-full object-cover border border-amber-500/40 shrink-0 bg-black shadow-xs`}
    />
  );

  return (
    <div className="min-h-screen bg-[#F8FAFC] text-[#374151] flex flex-col md:flex-row">
      {/* Barra lateral en tabletas y escritorio */}
      <aside className="hidden md:flex md:flex-col md:w-64 lg:w-72 bg-white border-r border-gray-200 shrink-0 sticky top-0 h-screen">
        <div className="px-5 py-5 border-b border-gray-200 flex items-center gap-3">
          {renderBrandEmblem('h-10 w-10')}
          <div className="min-w-0">
            <p className="text-sm font-bold text-[#374151] truncate">
              {settings.commercialName}
            </p>
            <p className="text-xs text-gray-500 truncate">
              {settings.organizationName}
            </p>
          </div>
        </div>

        <nav className="flex-1 px-3 py-4 space-y-1" aria-label="Navegación principal">
          {NAV_ITEMS.map((item) => {
            const Icon = item.icon;
            const active = activeTab === item.id;
            return (
              <button
                key={item.id}
                type="button"
                onClick={() => onSelectTab(item.id)}
                className={`w-full flex items-center gap-3 px-3.5 py-2.5 rounded-xl text-sm font-medium transition-colors min-h-[44px] ${
                  active
                    ? 'bg-[#16A34A] text-white'
                    : 'text-[#374151] hover:bg-[#F3F4F6]'
                }`}
              >
                <Icon className="w-5 h-5 shrink-0" />
                <span className="whitespace-nowrap truncate">{item.label}</span>
              </button>
            );
          })}
        </nav>

        <div className="p-4 border-t border-gray-200">
          <button
            type="button"
            onClick={onQuickCreateEvent}
            className="w-full flex items-center justify-center gap-2 px-4 py-2.5 rounded-xl bg-[#15803D] hover:bg-[#16A34A] text-white text-sm font-semibold transition-colors min-h-[44px] whitespace-nowrap"
          >
            <Plus className="w-4 h-4 shrink-0" />
            <span>Nuevo evento</span>
          </button>
          <p className="mt-3 text-xs text-gray-500 text-center">
            Operación 100% sin conexión
          </p>
        </div>
      </aside>

      {/* Contenedor principal */}
      <div className="flex-1 flex flex-col min-w-0">
        {/* Encabezado compacto en móvil con emblema centrado arriba sin interferir en acciones */}
        <header className="md:hidden sticky top-0 z-30 h-14 bg-white/95 backdrop-blur-md border-b border-gray-200 px-3 grid grid-cols-[1fr_auto_1fr] items-center gap-2">
          <span className="text-xs sm:text-sm font-bold text-[#374151] truncate">
            {settings.commercialName}
          </span>

          <div className="flex items-center justify-center gap-2 pointer-events-none select-none">
            {renderBrandEmblem('h-9 w-9')}
            <span className="text-sm font-bold tracking-wide text-[#374151] whitespace-nowrap">
              YAZART
            </span>
          </div>

          <div className="flex justify-end">
            <button
              type="button"
              onClick={onQuickCreateEvent}
              className="inline-flex items-center gap-1 px-3 py-2 rounded-lg bg-[#16A34A] hover:bg-[#15803D] text-white text-xs font-semibold whitespace-nowrap shrink-0 min-h-[40px]"
            >
              <Plus className="w-4 h-4" />
              <span>Evento</span>
            </button>
          </div>
        </header>

        {/* Encabezado en escritorio con emblema centrado en la parte superior sin obstruir botones */}
        <header className="hidden md:grid md:grid-cols-[1fr_auto_1fr] items-center gap-6 px-8 py-3 bg-white border-b border-gray-200">
          <div className="min-w-0">
            <h1 className="text-lg font-bold text-[#374151] whitespace-nowrap truncate">
              {NAV_ITEMS.find((n) => n.id === activeTab)?.label ?? 'Inicio'}
            </h1>
          </div>

          <div className="flex items-center justify-center gap-2.5 pointer-events-none select-none">
            {renderBrandEmblem('h-11 w-11')}
            <span className="text-base font-bold tracking-wide text-[#374151] whitespace-nowrap">
              YAZART
            </span>
          </div>

          <div className="flex items-center justify-end gap-4">
            <button
              type="button"
              onClick={onQuickCreateEvent}
              className="inline-flex items-center gap-2 px-4 py-2 rounded-lg bg-[#16A34A] hover:bg-[#15803D] text-white text-sm font-semibold whitespace-nowrap shrink-0 transition-colors min-h-[40px]"
            >
              <Plus className="w-4 h-4" />
              <span>Crear evento</span>
            </button>
          </div>
        </header>

        {/* Notificación flotante accesible */}
        {toast && (
          <div className="fixed top-16 md:top-5 right-4 left-4 md:left-auto md:max-w-md z-50">
            <div
              role="status"
              className={`flex items-start justify-between gap-3 px-4 py-3 rounded-xl border shadow-sm text-sm font-medium ${
                toast.type === 'error'
                  ? 'bg-red-50 border-red-200 text-red-800'
                  : toast.type === 'success'
                    ? 'bg-green-50 border-green-200 text-[#15803D]'
                    : 'bg-white border-gray-200 text-[#374151]'
              }`}
            >
              <span>{toast.text}</span>
              <button
                type="button"
                onClick={dismissToast}
                aria-label="Cerrar aviso"
                className="p-0.5 rounded hover:bg-black/5 shrink-0"
              >
                <X className="w-4 h-4" />
              </button>
            </div>
          </div>
        )}

        {/* Área de contenido principal */}
        <main className="flex-1 w-full max-w-6xl mx-auto px-4 py-5 md:px-8 md:py-7 pb-24 md:pb-10">
          {children}
        </main>
      </div>

      {/* Navegación inferior fija para teléfonos Android */}
      <nav
        aria-label="Navegación inferior"
        className="md:hidden fixed bottom-0 left-0 right-0 z-40 h-16 bg-white/95 backdrop-blur-md border-t border-gray-200 grid grid-cols-5 items-center"
      >
        {NAV_ITEMS.map((item) => {
          const Icon = item.icon;
          const active = activeTab === item.id;
          return (
            <button
              key={item.id}
              type="button"
              onClick={() => onSelectTab(item.id)}
              className={`flex flex-col items-center justify-center h-full px-1 transition-colors ${
                active ? 'text-[#16A34A]' : 'text-gray-500 hover:text-[#374151]'
              }`}
            >
              <Icon className="w-5 h-5" />
              <span
                className={`text-[11px] mt-1 whitespace-nowrap truncate max-w-full ${
                  active ? 'font-bold text-[#15803D]' : 'font-medium'
                }`}
              >
                {item.label}
              </span>
            </button>
          );
        })}
      </nav>
    </div>
  );
};
