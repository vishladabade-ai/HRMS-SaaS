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

  if (state.kind === 'loading') return <p>Checking backend…</p>;
  if (state.kind === 'error') return <p role="alert">Backend unreachable: {state.message}</p>;
  return (
    <dl className="status">
      <dt>Service</dt>
      <dd>
        <strong>{state.data.service}</strong> v{state.data.version} — {state.data.status}
      </dd>
      <dt>Database</dt>
      <dd>
        <code>{state.data.database}</code> (MySQL)
      </dd>
      <dt>Greeting</dt>
      <dd>{state.data.greeting}</dd>
    </dl>
  );
}
