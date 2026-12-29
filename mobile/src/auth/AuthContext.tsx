import React, { createContext, useContext, useEffect, useState } from 'react';
import { ApiClientError } from '../services/apiClient';
import { authService } from '../services/authService';
import {
  AuthResponse,
  CustomerRegisterRequest,
  LoginRequest,
  PharmacyRegisterRequest,
  UserDto,
  UserRole,
} from '../types/api';
import { clearSession, loadSessionWithStatus, saveSession } from './tokenStorage';

interface AuthContextValue {
  user: UserDto | null;
  token: string | null;
  role: UserRole | null;
  isAuthenticated: boolean;
  isRestoring: boolean;
  sessionExpiredNotice: boolean;
  clearSessionExpiredNotice: () => void;
  login: (payload: LoginRequest, expectedRole?: UserRole) => Promise<AuthResponse>;
  registerCustomer: (payload: CustomerRegisterRequest) => Promise<AuthResponse>;
  registerPharmacy: (payload: PharmacyRegisterRequest) => Promise<AuthResponse>;
  signOut: () => Promise<void>;
}

const AuthContext = createContext<AuthContextValue | undefined>(undefined);

export function AuthProvider({ children }: { children: React.ReactNode }) {
  const [user, setUser] = useState<UserDto | null>(null);
  const [token, setToken] = useState<string | null>(null);
  const [isRestoring, setIsRestoring] = useState<boolean>(true);
  const [sessionExpiredNotice, setSessionExpiredNotice] = useState<boolean>(false);

  useEffect(() => {
    let mounted = true;
    (async () => {
      try {
        const { session, expired } = await loadSessionWithStatus();
        if (!mounted) {
          return;
        }
        if (session) {
          setUser(session.user);
          setToken(session.token);
          setSessionExpiredNotice(false);
        } else if (expired) {
          setSessionExpiredNotice(true);
        }
      } finally {
        if (mounted) {
          setIsRestoring(false);
        }
      }
    })();
    return () => {
      mounted = false;
    };
  }, []);

  const clearSessionExpiredNotice = () => {
    setSessionExpiredNotice(false);
  };

  const persistAuthResponse = async (res: AuthResponse): Promise<AuthResponse> => {
    const expiresAtEpochMs = Date.now() + res.expiresInSeconds * 1000;
    await saveSession({
      token: res.token,
      user: res.user,
      expiresAtEpochMs,
    });
    setSessionExpiredNotice(false);
    setToken(res.token);
    setUser(res.user);
    return res;
  };

  const login = async (
    payload: LoginRequest,
    expectedRole?: UserRole
  ): Promise<AuthResponse> => {
    const res = await authService.login(payload);
    if (expectedRole && res.user.role !== expectedRole) {
      const actualLabel = res.user.role === 'CUSTOMER' ? 'Customer' : 'Pharmacy';
      throw new ApiClientError(
        403,
        `This account is a ${actualLabel} account. Please use the ${actualLabel} Sign In screen.`
      );
    }
    return persistAuthResponse(res);
  };

  const registerCustomer = async (
    payload: CustomerRegisterRequest
  ): Promise<AuthResponse> => {
    const res = await authService.registerCustomer(payload);
    return persistAuthResponse(res);
  };

  const registerPharmacy = async (
    payload: PharmacyRegisterRequest
  ): Promise<AuthResponse> => {
    const res = await authService.registerPharmacy(payload);
    return persistAuthResponse(res);
  };

  const signOut = async (): Promise<void> => {
    await clearSession();
    setSessionExpiredNotice(false);
    setToken(null);
    setUser(null);
  };

  return (
    <AuthContext.Provider
      value={{
        user,
        token,
        role: user?.role ?? null,
        isAuthenticated: Boolean(token && user),
        isRestoring,
        sessionExpiredNotice,
        clearSessionExpiredNotice,
        login,
        registerCustomer,
        registerPharmacy,
        signOut,
      }}
    >
      {children}
    </AuthContext.Provider>
  );
}

export function useAuth(): AuthContextValue {
  const ctx = useContext(AuthContext);
  if (!ctx) {
    throw new Error('useAuth must be used within an AuthProvider');
  }
  return ctx;
}
