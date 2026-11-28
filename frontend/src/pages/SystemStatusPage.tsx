import { Card } from 'antd';
import { ServiceStatus } from '@/features/system-status/ServiceStatus';
import { PageHeader } from '@/shared/ui/PageHeader';

export function SystemStatusPage() {
  return (
    <>
      <PageHeader
        title="System status"
        subtitle="Health of the backend services behind the gateway."
        breadcrumb={[{ label: 'Platform' }, { label: 'System status' }]}
      />
      <Card title="Hello service">
        <ServiceStatus />
      </Card>
    </>
  );
}
