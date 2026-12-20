import { createContext, useCallback, useContext, useEffect, useState } from 'react';
import {
  fetchCurrentOwner,
  getStoredToken,
  loginOwner,
  logoutOwner,
  registerOwner,
  setStoredToken,
} from '../services/authApi';

const AuthContext = createContext(null);

export function AuthProvider({ children }) {
  const [token, setToken] = useState(() => getStoredToken());
  const [user, setUser] = useState(null);
  const [loading, setLoading] = useState(Boolean(getStoredToken()));

  useEffect(() => {
    let active = true;
    async function restoreSession() {
      if (!token) {
        setLoading(false);
        return;
      }
      try {
        const currentUser = await fetchCurrentOwner(token);
        if (active) {
          setUser(currentUser);
        }
      } catch {
        if (active) {
          setStoredToken(null);
          setToken(null);
          setUser(null);
        }
      } finally {
        if (active) {
          setLoading(false);
        }
      }
    }
    restoreSession();
    return () => {
      active = false;
    };
  }, [token]);

  const register = useCallback(async (payload) => {
    const auth = await registerOwner(payload);
    setStoredToken(auth.token);
    setToken(auth.token);
    setUser(auth.user);
    return auth;
  }, []);

  const login = useCallback(async (payload) => {
    const auth = await loginOwner(payload);
    setStoredToken(auth.token);
    setToken(auth.token);
    setUser(auth.user);
    return auth;
  }, []);

  const logout = useCallback(async () => {
    const currentToken = token;
    setStoredToken(null);
    setToken(null);
    setUser(null);
    await logoutOwner(currentToken);
  }, [token]);

  async function refreshUser() {
    if (!token) return null;
    const res = await fetch('/api/auth/me', {
      headers: { Authorization: `Bearer ${token}` },
    });
    if (!res.ok) return null;
    const data = await res.json();
    setUser(data);
    return data;
  }

  async function updateUserProfile(payload) {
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
    setUser(data);
    return data;
  }

  async function changeUserPassword(payload) {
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

  async function deleteUserAccount(payload) {
    const res = await fetch('/api/auth/me', {
      method: 'DELETE',
      headers: {
        'Content-Type': 'application/json',
        Authorization: `Bearer ${token}`,
      },
      body: JSON.stringify(payload),
    });
    const data = await res.json().catch(() => ({}));
    if (res.status === 401) {
      setStoredToken(null);
      setToken(null);
      setUser(null);
      throw new Error('Your session expired. Please log in again and retry.');
    }
    if (!res.ok) {
      throw new Error(data.message || data.error || 'Failed to delete account');
    }
    await logout();
    return data;
  }

  return (
    <AuthContext.Provider
      value={{
        user,
        token,
        loading,
        isAuthenticated: Boolean(user && token),
        register,
        login,
        logout,
        refreshUser,
        updateUserProfile,
        changeUserPassword,
        deleteUserAccount,
      }}
    >
      {children}
    </AuthContext.Provider>
  );
}

export function useAuth() {
  const ctx = useContext(AuthContext);
  if (!ctx) {
    throw new Error('useAuth must be used inside AuthProvider');
  }
  return ctx;
}
