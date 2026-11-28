import { Alert, Badge, Descriptions, Skeleton, Space, Typography } from 'antd';
import { useEffect, useState } from 'react';
import { fetchHello, type HelloResponse } from './api';

type State =
  | { kind: 'loading' }
  | { kind: 'ok'; data: HelloResponse }
  | { kind: 'error'; message: string };

export function ServiceStatus() {
  const [state, setState] = useState<State>({ kind: 'loading' });

  useEffect(() => {
    const controller = new AbortController();
    fetchHello(controller.signal)
      .then((data) => setState({ kind: 'ok', data }))
      .catch((err: unknown) => {
        if (controller.signal.aborted) return;
        setState({ kind: 'error', message: err instanceof Error ? err.message : String(err) });
      });
    return () => controller.abort();
  }, []);

  if (state.kind === 'loading') return <Skeleton active paragraph={{ rows: 2 }} title={false} />;
  if (state.kind === 'error')
    return (
      <Alert type="error" showIcon role="alert" title={`Backend unreachable: ${state.message}`} />
    );
  return (
    <Descriptions
      column={1}
      size="small"
      items={[
        {
          key: 'service',
          label: 'Service',
          children: (
            <Space size={8}>
              <Typography.Text strong>{state.data.service}</Typography.Text>
              <Typography.Text type="secondary">v{state.data.version}</Typography.Text>
              <Badge
                status={state.data.status === 'UP' ? 'success' : 'error'}
                text={state.data.status}
              />
            </Space>
          ),
        },
        {
          key: 'db',
          label: 'Database',
          children: (
            <>
              <Typography.Text code>{state.data.database}</Typography.Text> (MySQL)
            </>
          ),
        },
        { key: 'greeting', label: 'Greeting', children: state.data.greeting },
      ]}
    />
  );
}
