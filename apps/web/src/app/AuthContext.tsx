import React, { createContext, useContext, useEffect, useState } from 'react';
import { apiFetch } from '../api/client';
import type { Role, UserSession } from '../types/api';

interface AuthContextValue {
  user: UserSession | null;
  loading: boolean;
  login: (username: string, password: string) => Promise<void>;
  logout: () => Promise<void>;
  hasAtLeast: (role: Role) => boolean;
}

const ROLE_RANK: Record<Role, number> = {
  VIEWER: 1,
  ENGINEER: 2,
  LEAD: 3,
  ADMIN: 4,
};

const AuthContext = createContext<AuthContextValue | null>(null);

export const AuthProvider: React.FC<{ children: React.ReactNode }> = ({ children }) => {
  const [user, setUser] = useState<UserSession | null>(null);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    let active = true;
    apiFetch<UserSession>('/api/v1/auth/me')
      .then((u) => {
        if (active) setUser(u);
      })
      .catch(() => {
        if (active) setUser(null);
      })
      .finally(() => {
        if (active) setLoading(false);
      });

    const onUnauthorized = () => setUser(null);
    window.addEventListener('infracare:unauthorized', onUnauthorized);
    return () => {
      active = false;
      window.removeEventListener('infracare:unauthorized', onUnauthorized);
    };
  }, []);

  const login = async (username: string, password: string) => {
    const session = await apiFetch<UserSession>('/api/v1/auth/login', {
      method: 'POST',
      body: JSON.stringify({ username, password }),
    });
    setUser(session);
  };

  const logout = async () => {
    await apiFetch<void>('/api/v1/auth/logout', { method: 'POST' });
    setUser(null);
  };

  const hasAtLeast = (role: Role) => {
    if (!user) return false;
    return ROLE_RANK[user.role] >= ROLE_RANK[role];
  };

  return (
    <AuthContext.Provider value={{ user, loading, login, logout, hasAtLeast }}>
      {children}
    </AuthContext.Provider>
  );
};

export function useAuth(): AuthContextValue {
  const ctx = useContext(AuthContext);
  if (!ctx) throw new Error('useAuth must be used within AuthProvider');
  return ctx;
}
