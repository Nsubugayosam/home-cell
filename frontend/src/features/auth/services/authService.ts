import { apiFetch, AuthUser, clearSession, setSession } from "@/lib/api-client";
import type { LoginInput, OtpVerifyInput } from "../schemas/auth.schema";

export interface LoginResponse {
  token?: string;
  accessToken?: string;
  tokenType?: string;
  expiresInMs?: number;
  sessionId?: string;
  expiresInSeconds?: number;
  message?: string;
  userId?: string;
  username?: string;
  email?: string;
  authorities?: string[];
}

function parseJwtClaims(token: string): Partial<AuthUser> {
  try {
    const payload = token.split(".")[1];
    const json = JSON.parse(atob(payload.replace(/-/g, "+").replace(/_/g, "/")));
    return {
      id: json.userId,
      email: json.sub,
      username: json.username,
      roles: Array.isArray(json.roles) ? json.roles : [],
      authorities: Array.isArray(json.authorities) ? json.authorities : [],
    };
  } catch {
    return {};
  }
}

export const authService = {
  async login(input: LoginInput): Promise<LoginResponse> {
    const res = await apiFetch<LoginResponse>("/api/v1/auth/login", {
      method: "POST",
      body: JSON.stringify(input),
    });
    const jwt = res.token ?? res.accessToken;
    if (jwt) {
      const claims = parseJwtClaims(jwt);
      setSession(jwt, {
        id: res.userId ?? claims.id,
        email: res.email ?? claims.email ?? input.email,
        username: res.username ?? claims.username,
        roles: claims.roles ?? [],
        authorities: res.authorities ?? claims.authorities ?? [],
      });
    }
    return res;
  },

  async verifyOtp(input: OtpVerifyInput, fallbackEmail?: string): Promise<LoginResponse> {
    const res = await apiFetch<LoginResponse>("/api/v1/auth/verify-otp", {
      method: "POST",
      body: JSON.stringify(input),
    });
    const jwt = res.token ?? res.accessToken;
    if (jwt) {
      const claims = parseJwtClaims(jwt);
      setSession(jwt, {
        id: res.userId ?? claims.id,
        email: res.email ?? claims.email ?? fallbackEmail ?? "",
        username: res.username ?? claims.username,
        roles: claims.roles ?? [],
        authorities: res.authorities ?? claims.authorities ?? [],
      });
    }
    return res;
  },

  async logout(): Promise<void> {
    try {
      await apiFetch<void>("/api/v1/auth/logout", { method: "POST" });
    } finally {
      clearSession();
    }
  },
};
