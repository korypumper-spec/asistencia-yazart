import React, { useCallback, useEffect, useRef, useState } from 'react';
import { AttendanceProvider, useAttendance } from './context/AttendanceContext';
import { AppTab, LayoutShell } from './components/LayoutShell';
import { InicioView } from './components/InicioView';
import { EventosView } from './components/EventosView';
import { EventDetailView } from './components/EventDetailView';
import { EventFormModal } from './components/EventFormModal';
import { PersonalView } from './components/PersonalView';
import { PersonFormModal } from './components/PersonFormModal';
import { ReportesView } from './components/ReportesView';
import { ConfiguracionView } from './components/ConfiguracionView';
import { ConfirmDialog } from './components/ConfirmDialog';
import { AttendanceEvent, Person } from './types/attendance';
import { DEFAULT_EMBLEM_URL } from './constants/branding';

const AttendanceWorkspace: React.FC = () => {
  const { loading, people, settings, createEvent, updateEvent, createPerson, updatePerson } =
    useAttendance();

  const [splashVisible, setSplashVisible] = useState(true);
  const [activeTab, setActiveTab] = useState<AppTab>('inicio');
  const [tabHistory, setTabHistory] = useState<AppTab[]>([]);
  const [openedEventId, setOpenedEventId] = useState<string | null>(null);

  const [eventModalOpen, setEventModalOpen] = useState(false);
  const [editingEvent, setEditingEvent] = useState<AttendanceEvent | null>(null);
  const [defaultEventDate, setDefaultEventDate] = useState<string | undefined>(undefined);
  const [eventBackAttempt, setEventBackAttempt] = useState(0);

  const [personModalOpen, setPersonModalOpen] = useState(false);
  const [editingPerson, setEditingPerson] = useState<Person | null>(null);
  const [personBackAttempt, setPersonBackAttempt] = useState(0);

  const [detailSubModalOpen, setDetailSubModalOpen] = useState(false);
  const [detailBackAttempt, setDetailBackAttempt] = useState(0);

  const [exitConfirmOpen, setExitConfirmOpen] = useState(false);
  const [exitedState, setExitedState] = useState(false);

  // Pantalla de carga inicial con el emblema oficial
  useEffect(() => {
    const timer = setTimeout(() => {
      setSplashVisible(false);
    }, 850);
    return () => clearTimeout(timer);
  }, []);

  const handleSelectTab = useCallback(
    (tab: AppTab) => {
      if (tab !== activeTab) {
        setTabHistory((prev) => [...prev.slice(-10), activeTab]);
      }
      setActiveTab(tab);
      if (tab !== 'eventos') {
        setOpenedEventId(null);
      }
    },
    [activeTab]
  );

  const handleOpenEvent = useCallback(
    (eventId: string) => {
      if (activeTab !== 'eventos') {
        setTabHistory((prev) => [...prev.slice(-10), activeTab]);
      }
      setOpenedEventId(eventId);
      setActiveTab('eventos');
    },
    [activeTab]
  );

  const openNewEventModal = (defaultDate?: string) => {
    setEditingEvent(null);
    setDefaultEventDate(defaultDate);
    setEventModalOpen(true);
  };

  const openEditEventModal = (ev: AttendanceEvent) => {
    setEditingEvent(ev);
    setDefaultEventDate(undefined);
    setEventModalOpen(true);
  };

  const openNewPersonModal = () => {
    setEditingPerson(null);
    setPersonModalOpen(true);
  };

  const openEditPersonModal = (person: Person) => {
    setEditingPerson(person);
    setPersonModalOpen(true);
  };

  const handleHardwareBack = useCallback(() => {
    if (exitConfirmOpen) {
      setExitConfirmOpen(false);
      return;
    }
    if (eventModalOpen) {
      setEventBackAttempt((n) => n + 1);
      return;
    }
    if (personModalOpen) {
      setPersonBackAttempt((n) => n + 1);
      return;
    }
    if (activeTab === 'eventos' && openedEventId && detailSubModalOpen) {
      setDetailBackAttempt((n) => n + 1);
      return;
    }
    if (activeTab === 'eventos' && openedEventId) {
      setOpenedEventId(null);
      return;
    }
    if (activeTab !== 'inicio') {
      if (tabHistory.length > 0) {
        const previousTab = tabHistory[tabHistory.length - 1];
        setTabHistory((prev) => prev.slice(0, -1));
        setActiveTab(previousTab);
      } else {
        setActiveTab('inicio');
      }
      return;
    }
    // En pantalla principal: solicitar confirmación de salida
    setExitConfirmOpen(true);
  }, [
    activeTab,
    detailSubModalOpen,
    eventModalOpen,
    exitConfirmOpen,
    openedEventId,
    personModalOpen,
    tabHistory,
  ]);

  const backHandlerRef = useRef(handleHardwareBack);
  backHandlerRef.current = handleHardwareBack;

  // Integración con el botón de retroceso del dispositivo móvil / navegador
  useEffect(() => {
    if (loading || splashVisible || exitedState) return;

    if (!window.history.state?.caGuard) {
      window.history.pushState({ caGuard: true }, '', window.location.href);
    }

    const onPopState = () => {
      window.history.pushState({ caGuard: true }, '', window.location.href);
      backHandlerRef.current();
    };

    window.addEventListener('popstate', onPopState);
    return () => {
      window.removeEventListener('popstate', onPopState);
    };
  }, [exitedState, loading, splashVisible]);

  // Pantalla de carga (Splash)
  if (loading || splashVisible) {
    return (
      <div className="min-h-screen bg-[#111827] text-white flex flex-col items-center justify-center p-6 text-center">
        <img
          src={settings.logoDataUrl || DEFAULT_EMBLEM_URL}
          alt="Emblema de la aplicación"
          referrerPolicy="no-referrer"
          className="w-32 h-32 sm:w-36 sm:h-36 rounded-full object-cover bg-black border-2 border-amber-400/70 shadow-xl"
        />
        <h1 className="mt-6 text-xl sm:text-2xl font-bold tracking-wide text-white text-balance">
          YAZART SEGURIDAD EN ESPECTACULOS
        </h1>
        <p className="mt-1.5 text-sm text-gray-300">
          {settings.commercialName || 'Control de Asistencia'}
        </p>
        <div className="mt-6 w-8 h-8 border-3 border-[#16A34A] border-t-transparent rounded-full animate-spin" />
        <p className="mt-3 text-xs text-gray-400">Cargando base de datos local...</p>
      </div>
    );
  }

  // Pantalla tras confirmar salida en la vista web
  if (exitedState) {
    return (
      <div className="min-h-screen bg-[#F8FAFC] flex flex-col items-center justify-center p-6 text-center">
        <img
          src={settings.logoDataUrl || DEFAULT_EMBLEM_URL}
          alt="Emblema"
          referrerPolicy="no-referrer"
          className="w-24 h-24 rounded-full object-cover bg-black border border-amber-500/50"
        />
        <h2 className="mt-4 text-xl font-bold text-[#374151]">Sesión finalizada</h2>
        <p className="mt-1 text-sm text-gray-600 max-w-sm">
          Tus datos permanecen guardados de forma segura sin conexión en este dispositivo.
        </p>
        <button
          type="button"
          onClick={() => {
            setExitedState(false);
            setActiveTab('inicio');
            setOpenedEventId(null);
          }}
          className="mt-5 px-5 py-2.5 rounded-xl bg-[#16A34A] hover:bg-[#15803D] text-white text-sm font-semibold min-h-[44px]"
        >
          Volver a abrir aplicación
        </button>
      </div>
    );
  }

  return (
    <LayoutShell
      activeTab={activeTab}
      onSelectTab={handleSelectTab}
      onQuickCreateEvent={() => openNewEventModal()}
    >
      {activeTab === 'inicio' && (
        <InicioView
          onNavigateTab={handleSelectTab}
          onOpenEvent={handleOpenEvent}
          onCreateEvent={() => openNewEventModal()}
          onCreatePerson={openNewPersonModal}
        />
      )}

      {activeTab === 'eventos' &&
        (openedEventId ? (
          <EventDetailView
            eventId={openedEventId}
            backAttemptId={detailBackAttempt}
            onSubModalChange={setDetailSubModalOpen}
            onBack={() => setOpenedEventId(null)}
            onEditEvent={openEditEventModal}
          />
        ) : (
          <EventosView
            onOpenEvent={handleOpenEvent}
            onCreateEvent={openNewEventModal}
            onEditEvent={openEditEventModal}
          />
        ))}

      {activeTab === 'personal' && (
        <PersonalView
          onCreatePerson={openNewPersonModal}
          onEditPerson={openEditPersonModal}
          onOpenEvent={handleOpenEvent}
        />
      )}

      {activeTab === 'reportes' && <ReportesView />}

      {activeTab === 'configuracion' && <ConfiguracionView />}

      <EventFormModal
        open={eventModalOpen}
        initialEvent={editingEvent}
        defaultDate={defaultEventDate}
        backAttemptId={eventBackAttempt}
        onClose={() => setEventModalOpen(false)}
        onSubmit={(values) =>
          editingEvent
            ? updateEvent(editingEvent.id, values)
            : createEvent(values)
        }
      />

      <PersonFormModal
        open={personModalOpen}
        initialPerson={editingPerson}
        existingPeople={people}
        backAttemptId={personBackAttempt}
        onClose={() => setPersonModalOpen(false)}
        onSubmit={(values) =>
          editingPerson
            ? updatePerson(editingPerson.id, values)
            : createPerson(values)
        }
      />

      <ConfirmDialog
        open={exitConfirmOpen}
        title="¿Salir de Control de Asistencia?"
        message="¿Deseas salir de la aplicación? Todos tus eventos y registros permanecen guardados localmente."
        cancelLabel="Permanecer"
        confirmLabel="Salir"
        onCancel={() => setExitConfirmOpen(false)}
        onConfirm={() => {
          setExitConfirmOpen(false);
          setExitedState(true);
        }}
      />
    </LayoutShell>
  );
};

export default function App() {
  return (
    <AttendanceProvider>
      <AttendanceWorkspace />
    </AttendanceProvider>
  );
}
