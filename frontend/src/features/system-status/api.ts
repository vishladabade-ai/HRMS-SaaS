export interface HelloResponse {
  service: string;
  version: string;
  status: string;
  database: string;
  greeting: string;
  serverTime: string;
}

/** Standard success envelope from the backend (ADR 0004). Moves to src/shared/api in Sprint 3. */
interface ApiResponse<T> {
  data: T;
  traceId?: string;
}

export async function fetchHello(signal?: AbortSignal): Promise<HelloResponse> {
  const res = await fetch('/api/v1/hello', { signal });
  if (!res.ok) throw new Error(`HTTP ${res.status}`);
  const body = (await res.json()) as ApiResponse<HelloResponse>;
  return body.data;
}
