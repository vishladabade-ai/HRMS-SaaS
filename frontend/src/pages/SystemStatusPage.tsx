import { ServiceStatus } from '@/features/system-status/ServiceStatus';

export function SystemStatusPage() {
  return (
    <>
      <h1 className="page-title">System status</h1>
      <section className="card">
        <ServiceStatus />
      </section>
    </>
  );
}
