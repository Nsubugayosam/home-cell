"use client";

import React, { createContext, useCallback, useContext, useEffect, useState } from "react";
import { AuthUser, clearSession, getStoredUser } from "@/lib/api-client";
import { authService } from "../services/authService";

interface AuthContextValue {
  user: AuthUser | null;
  ready: boolean;
  hasAuthority: (authority: string) => boolean;
  refreshFromStorage: () => void;
  logout: () => Promise<void>;
}

const AuthContext = createContext<AuthContextValue | null>(null);

export function AuthProvider({ children }: { children: React.ReactNode }) {
  const [user, setUser] = useState<AuthUser | null>(null);
  const [ready, setReady] = useState(false);

  const refreshFromStorage = useCallback(() => {
    setUser(getStoredUser());
    setReady(true);
  }, []);

  useEffect(() => {
    refreshFromStorage();
  }, [refreshFromStorage]);

  const hasAuthority = useCallback(
    (authority: string) => Boolean(user?.authorities?.includes(authority)),
    [user]
  );

  const logout = useCallback(async () => {
    await authService.logout();
    clearSession();
    setUser(null);
  }, []);

  return (
    <AuthContext.Provider value={{ user, ready, hasAuthority, refreshFromStorage, logout }}>
      {children}
    </AuthContext.Provider>
  );
}

export function useAuth(): AuthContextValue {
  const ctx = useContext(AuthContext);
  if (!ctx) throw new Error("useAuth must be used inside AuthProvider");
  return ctx;
}
