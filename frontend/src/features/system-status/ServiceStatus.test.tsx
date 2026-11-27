import { render, screen } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { ServiceStatus } from './ServiceStatus';

describe('ServiceStatus', () => {
  afterEach(() => vi.restoreAllMocks());

  it('shows backend status when the API responds', async () => {
    vi.spyOn(globalThis, 'fetch').mockResolvedValue(
      new Response(
        JSON.stringify({
          data: {
            service: 'hello-service',
            version: '0.1.0',
            status: 'UP',
            database: 'hrms_hello',
            greeting: 'hi',
            serverTime: '',
          },
          traceId: 'test-trace',
        }),
        { status: 200 },
      ),
    );
    render(<ServiceStatus />);
    expect(await screen.findByText('hello-service')).toBeInTheDocument();
    expect(screen.getByText('hrms_hello')).toBeInTheDocument();
  });

  it('shows an error when the API fails', async () => {
    vi.spyOn(globalThis, 'fetch').mockResolvedValue(new Response('', { status: 503 }));
    render(<ServiceStatus />);
    expect(await screen.findByRole('alert')).toHaveTextContent('HTTP 503');
  });
});
