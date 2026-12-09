import { apiFetch, AuthUser, clearSession, setSession } from "@/lib/api-client";
import type { LoginInput, OtpVerifyInput } from "../schemas/auth.schema";

export interface LoginResponse {
  accessToken?: string;
  tokenType?: string;
  expiresIn?: number;
  requiresOtp?: boolean;
  message?: string;
  user?: AuthUser;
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
    if (res.accessToken) {
      const claims = parseJwtClaims(res.accessToken);
      setSession(res.accessToken, {
        id: claims.id,
        email: claims.email ?? input.email,
        username: claims.username,
        roles: claims.roles ?? [],
        authorities: claims.authorities ?? [],
      });
    }
    return res;
  },

  async verifyOtp(input: OtpVerifyInput): Promise<LoginResponse> {
    const res = await apiFetch<LoginResponse>("/api/v1/auth/verify-otp", {
      method: "POST",
      body: JSON.stringify(input),
    });
    if (res.accessToken) {
      const claims = parseJwtClaims(res.accessToken);
      setSession(res.accessToken, {
        id: claims.id,
        email: claims.email ?? input.email,
        username: claims.username,
        roles: claims.roles ?? [],
        authorities: claims.authorities ?? [],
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
