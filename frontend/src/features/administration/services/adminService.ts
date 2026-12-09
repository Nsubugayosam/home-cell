import { apiFetch } from "@/lib/api-client";
import type { PermissionItem, RoleItem, SessionItem } from "../types/admin.types";

export const adminService = {
  listRoles() {
    return apiFetch<RoleItem[]>("/api/v1/roles");
  },

  listPermissions() {
    return apiFetch<PermissionItem[]>("/api/v1/permissions");
  },

  listMySessions() {
    return apiFetch<SessionItem[]>("/api/v1/auth/sessions");
  },

  revokeSession(id: string) {
    return apiFetch<void>(`/api/v1/auth/sessions/${id}`, { method: "DELETE" });
  },
};
