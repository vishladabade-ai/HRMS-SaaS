import { ServiceStatus } from '@/features/system-status/ServiceStatus';

export function App() {
  return (
    <main className="app">
      <h1>HRMS</h1>
      <p>Sprint 1 skeleton. App shell, login and navigation arrive in Sprint 3.</p>
      <ServiceStatus />
    </main>
  );
}
