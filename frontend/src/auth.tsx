import { createContext, useContext, useState, type ReactNode } from 'react';
import api from './api';

export type User = { id: number; fullName: string; email: string; role: string };
type AuthResponse = { token: string; user: User };
type AuthContextType = {
  token: string | null;
  user: User | null;
  login: (email: string, password: string) => Promise<void>;
  register: (fullName: string, email: string, password: string) => Promise<void>;
  logout: () => void;
};

const AuthContext = createContext<AuthContextType | null>(null);

export function AuthProvider({ children }: { children: ReactNode }) {
  const [token, setToken] = useState(() => localStorage.getItem('leadscout_token'));
  const [user, setUser] = useState<User | null>(() => {
    const stored = localStorage.getItem('leadscout_user');
    return stored ? JSON.parse(stored) : null;
  });

  const save = (response: AuthResponse) => {
    localStorage.setItem('leadscout_token', response.token);
    localStorage.setItem('leadscout_user', JSON.stringify(response.user));
    setToken(response.token);
    setUser(response.user);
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
    void api.post('/auth/logout').catch(() => undefined).finally(() => {
    localStorage.removeItem('leadscout_token');
    localStorage.removeItem('leadscout_user');
    setToken(null);
    setUser(null);
    });
  };
  return <AuthContext.Provider value={{ token, user, login, register, logout }}>{children}</AuthContext.Provider>;
}

export function useAuth() {
  const context = useContext(AuthContext);
  if (!context) throw new Error('useAuth must be used inside AuthProvider');
  return context;
}
