import { createContext, useContext, useEffect, useState, type ReactNode } from 'react';
import api from './api';

export type User = { id: number; fullName: string; email: string; role: string };
type AuthResponse = { token: string; user: User };
type AuthContextType = {
  token: string | null;
  user: User | null;
  loading: boolean;
  login: (email: string, password: string) => Promise<void>;
  register: (fullName: string, email: string, password: string) => Promise<void>;
  logout: () => void;
};

const AuthContext = createContext<AuthContextType | null>(null);

export function AuthProvider({ children }: { children: ReactNode }) {
  const [token, setToken] = useState(() => localStorage.getItem('leadscout_token'));
  const [user, setUser] = useState<User | null>(null);
  const [loading, setLoading] = useState(() => Boolean(localStorage.getItem('leadscout_token')));

  const clearSession = () => {
    localStorage.removeItem('leadscout_token');
    localStorage.removeItem('leadscout_user');
    setToken(null);
    setUser(null);
    setLoading(false);
  };

  useEffect(() => {
    const handleUnauthorized = () => clearSession();
    window.addEventListener('leadscout:unauthorized', handleUnauthorized);
    return () => window.removeEventListener('leadscout:unauthorized', handleUnauthorized);
  }, []);

  useEffect(() => {
    if (!token) return;

    let active = true;
    api.get<User>('/auth/me')
      .then(({ data }) => {
        if (active) {
          setUser(data);
          localStorage.setItem('leadscout_user', JSON.stringify(data));
        }
      })
      .catch(() => {
        if (active) clearSession();
      })
      .finally(() => {
        if (active) setLoading(false);
      });
    return () => { active = false; };
  }, [token]);

  const save = (response: AuthResponse) => {
    localStorage.setItem('leadscout_token', response.token);
    localStorage.setItem('leadscout_user', JSON.stringify(response.user));
    setToken(response.token);
    setUser(response.user);
    setLoading(false);
  };

  const login = async (email: string, password: string) => {
    const { data } = await api.post<AuthResponse>('/auth/login', { email, password });
    save(data);
  };
  const register = async (fullName: string, email: string, password: string) => {
    const { data } = await api.post<AuthResponse>('/auth/register', { fullName, email, password });
    save(data);
  };
  const logout = () => {
    const currentToken = token;
    clearSession();
    if (currentToken) {
      void api.post('/auth/logout', {}, {
        headers: { Authorization: `Bearer ${currentToken}` },
      }).catch(() => undefined);
    }
  };
  return <AuthContext.Provider value={{ token, user, loading, login, register, logout }}>{children}</AuthContext.Provider>;
}

export function useAuth() {
  const context = useContext(AuthContext);
  if (!context) throw new Error('useAuth must be used inside AuthProvider');
  return context;
}
