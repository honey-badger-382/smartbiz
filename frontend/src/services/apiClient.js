async function parseJson(response) {
  const text = await response.text();
  return text ? JSON.parse(text) : {};
}

export async function apiRequest(url, token, options = {}) {
  const headers = {
    ...(options.body ? { 'Content-Type': 'application/json' } : {}),
    ...(token ? { Authorization: `Bearer ${token}` } : {}),
    ...(options.headers || {}),
  };

  const res = await fetch(url, {
    ...options,
    headers,
  });

  const data = await parseJson(res);
  if (!res.ok) {
    const fieldMsg = data.errors ? Object.values(data.errors).join(' ') : '';
    const err = new Error(fieldMsg || data.message || `Request failed (${res.status})`);
    err.status = res.status;
    err.fieldErrors = data.errors || null;
    throw err;
  }

  return data;
}
