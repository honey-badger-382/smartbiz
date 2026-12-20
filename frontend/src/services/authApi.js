const TOKEN_KEY = 'smartbiz_jwt_token';

export function getStoredToken() {
  return localStorage.getItem(TOKEN_KEY);
}

export function setStoredToken(token) {
  if (token) {
    localStorage.setItem(TOKEN_KEY, token);
  } else {
    localStorage.removeItem(TOKEN_KEY);
  }
}

async function parseJson(response) {
  const text = await response.text();
  return text ? JSON.parse(text) : {};
}

export async function registerOwner({
  fullName,
  email,
  password,
  mobileNumber,
  gender,
  dateOfBirth,
  preferredLanguage,
}) {
  const res = await fetch('/api/auth/register', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({
      fullName,
      email,
      password,
      mobileNumber: mobileNumber || null,
      gender: gender || null,
      dateOfBirth: dateOfBirth || null,
      preferredLanguage: preferredLanguage || 'en',
    }),
  });
  const data = await res.json().catch(() => ({}));
  if (!res.ok) {
    throw new Error(data.message || data.error || 'Registration failed');
  }
  return data;
}

export async function updateProfile(token, payload) {
  const res = await fetch('/api/auth/me', {
    method: 'PUT',
    headers: {
      'Content-Type': 'application/json',
      Authorization: `Bearer ${token}`,
    },
    body: JSON.stringify(payload),
  });
  const data = await res.json().catch(() => ({}));
  if (!res.ok) {
    throw new Error(data.message || data.error || 'Failed to update profile');
  }
  return data;
}

export async function changePassword(token, payload) {
  const res = await fetch('/api/auth/change-password', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
      Authorization: `Bearer ${token}`,
    },
    body: JSON.stringify(payload),
  });
  const data = await res.json().catch(() => ({}));
  if (!res.ok) {
    throw new Error(data.message || data.error || 'Failed to change password');
  }
  return data;
}

export async function deleteAccount(token, payload) {
  const res = await fetch('/api/auth/me', {
    method: 'DELETE',
    headers: {
      'Content-Type': 'application/json',
      Authorization: `Bearer ${token}`,
    },
    body: JSON.stringify(payload),
  });
  const data = await res.json().catch(() => ({}));
  if (!res.ok) {
    throw new Error(data.message || data.error || 'Failed to delete account');
  }
  return data;
}

export async function loginOwner({ email, password }) {
  const res = await fetch('/api/auth/login', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ email, password }),
  });
  const data = await parseJson(res);
  if (!res.ok) {
    const fieldMsg = data.errors ? Object.values(data.errors).join(' ') : '';
    throw new Error(fieldMsg || data.message || `Login failed (${res.status})`);
  }
  return data;
}

export async function fetchCurrentOwner(token) {
  const res = await fetch('/api/auth/me', {
    headers: { Authorization: `Bearer ${token}` },
  });
  const data = await parseJson(res);
  if (!res.ok) {
    throw new Error(data.message || `Unauthorized (${res.status})`);
  }
  return data;
}

export async function verifyProtectedEndpoint(token) {
  const res = await fetch('/api/owner/verify', {
    headers: token ? { Authorization: `Bearer ${token}` } : {},
  });
  const data = await parseJson(res);
  return { ok: res.ok, status: res.status, data };
}

export async function logoutOwner(token) {
  await fetch('/api/auth/logout', {
    method: 'POST',
    headers: token ? { Authorization: `Bearer ${token}` } : {},
  }).catch(() => {});
}
