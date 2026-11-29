export class ApiError extends Error {
  status: number;
  code: string;
  detail: string;

  constructor(status: number, code: string, detail: string) {
    super(detail);
    this.status = status;
    this.code = code;
    this.detail = detail;
  }
}

function getCookie(name: string): string | null {
  const match = document.cookie.match(new RegExp('(?:^|; )' + name + '=([^;]*)'));
  return match ? decodeURIComponent(match[1]) : null;
}

async function ensureCsrfToken(): Promise<string | null> {
  let token = getCookie('XSRF-TOKEN');
  if (!token) {
    await fetch('/api/v1/auth/csrf', { credentials: 'include' });
    token = getCookie('XSRF-TOKEN');
  }
  return token;
}

export async function apiFetch<T>(path: string, init: RequestInit = {}): Promise<T> {
  const method = (init.method ?? 'GET').toUpperCase();
  const headers = new Headers(init.headers);
  if (init.body && !headers.has('Content-Type')) {
    headers.set('Content-Type', 'application/json');
  }
  if (method !== 'GET' && method !== 'HEAD' && method !== 'OPTIONS') {
    const csrf = await ensureCsrfToken();
    if (csrf) {
      headers.set('X-XSRF-TOKEN', csrf);
    }
  }

  const response = await fetch(path, {
    ...init,
    credentials: 'include',
    headers,
  });

  if (response.status === 401 && !path.includes('/auth/login') && !path.includes('/auth/me')) {
    window.dispatchEvent(new CustomEvent('infracare:unauthorized'));
  }

  if (!response.ok) {
    let code = 'HTTP_' + response.status;
    let detail = response.statusText || 'Request failed';
    try {
      const problem = (await response.json()) as {
        code?: string;
        detail?: string;
        title?: string;
      };
      if (problem.code) code = problem.code;
      if (problem.detail) detail = problem.detail;
      else if (problem.title) detail = problem.title;
    } catch {
      // ignore non-json error body
    }
    throw new ApiError(response.status, code, detail);
  }

  if (response.status === 204) {
    return undefined as T;
  }
  const contentType = response.headers.get('content-type') ?? '';
  if (contentType.includes('text/')) {
    return (await response.text()) as unknown as T;
  }
  return (await response.json()) as T;
}
