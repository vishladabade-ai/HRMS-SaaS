export interface HelloResponse {
  service: string;
  version: string;
  status: string;
  database: string;
  greeting: string;
  serverTime: string;
}

export async function fetchHello(signal?: AbortSignal): Promise<HelloResponse> {
  const res = await fetch('/api/v1/hello', { signal });
  if (!res.ok) throw new Error(`HTTP ${res.status}`);
  return (await res.json()) as HelloResponse;
}
