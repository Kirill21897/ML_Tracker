// fetch() wrapper for the REST API from the browser: session cookie + CSRF header.
// X-Requested-With makes the server answer 401 without a Basic challenge,
// so the browser never shows its native credentials dialog.

const meta = (name) => document.querySelector(`meta[name="${name}"]`)?.content;

export class ApiError extends Error {
  constructor(status, message) {
    super(message);
    this.status = status;
  }
}

export async function api(path, { method = 'GET', body, headers = {}, signal } = {}) {
  const init = {
    method,
    signal,
    credentials: 'same-origin',
    headers: { 'X-Requested-With': 'XMLHttpRequest', Accept: 'application/json', ...headers },
  };

  if (method !== 'GET' && method !== 'HEAD') {
    const token = meta('csrf-token');
    if (token) init.headers[meta('csrf-header') || 'X-CSRF-TOKEN'] = token;
  }

  if (body instanceof FormData) {
    init.body = body;
  } else if (body !== undefined) {
    init.headers['Content-Type'] = 'application/json';
    init.body = JSON.stringify(body);
  }

  let response;
  try {
    response = await fetch(path, init);
  } catch (error) {
    throw new ApiError(0, 'Can’t reach the server');
  }

  if (response.status === 401) {
    window.location.assign('/session-expired');
    throw new ApiError(401, 'Your session has expired');
  }

  if (!response.ok) {
    let message = response.statusText;
    try {
      const payload = await response.json();
      message = payload.message || payload.error || message;
    } catch { /* not JSON */ }
    throw new ApiError(response.status, message);
  }

  if (response.status === 204) return null;
  const type = response.headers.get('Content-Type') || '';
  return type.includes('application/json') ? response.json() : response;
}
