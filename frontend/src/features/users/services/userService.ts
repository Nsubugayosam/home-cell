import { apiFetch } from "@/lib/api-client";
import type { PageResponse } from "@/types/common.types";
import type { UserItem } from "../types/user.types";

export const userService = {
  search(params?: { query?: string; status?: string; page?: number; size?: number }) {
    const qs = new URLSearchParams();
    if (params?.query) qs.set("query", params.query);
    if (params?.status) qs.set("status", params.status);
    qs.set("page", String(params?.page ?? 0));
    qs.set("size", String(params?.size ?? 20));
    return apiFetch<PageResponse<UserItem>>(`/api/v1/users/search?${qs.toString()}`);
  },

  changeStatus(id: string, status: string, reason: string) {
    return apiFetch<UserItem>(`/api/v1/users/${id}/status`, {
      method: "POST",
      body: JSON.stringify({ status, reason }),
    });
  },
};
