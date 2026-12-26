export class PortalError extends Error {
  constructor(readonly status: number, message: string) {
    super(message);
  }
}

function messageFor(status: number, path: string) {
  switch (status) {
    case 400: return 'Check the entered information.';
    case 401: return path === '/auth/portal' ? 'Invalid username or password.' : 'Session expired. Sign in again.';
    case 403: return 'You do not have permission for this action.';
    case 409:
      if (path === '/auth/register' || path === '/management/add') return 'This username already exists.';
      if (path.endsWith('/transition')) return 'This grievance changed. Review its latest status before retrying.';
      return 'The record changed. Refresh and try again.';
    default: return 'Request failed (' + status + ').';
  }
}

export async function request<T = void>(
  path: string, method: 'GET' | 'POST' | 'PUT' | 'DELETE' = 'GET', body?: unknown
): Promise<T> {
  const headers: Record<string, string> = {};
  if (method !== 'GET') {
    const csrf = await fetch('/api/auth/csrf');
    if (!csrf.ok) throw new PortalError(csrf.status, 'Unable to establish secure session.');
    headers['X-XSRF-TOKEN'] = (await csrf.json()).token;
    headers['Content-Type'] = 'application/json';
  }
  const response = await fetch('/api' + path, { method, headers, body: JSON.stringify(body) });
  if (!response.ok) throw new PortalError(response.status, messageFor(response.status, path));
  const text = await response.text();
  return (text ? JSON.parse(text) : undefined) as T;
}
